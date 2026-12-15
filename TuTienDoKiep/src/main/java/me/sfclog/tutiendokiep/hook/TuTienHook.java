package me.sfclog.tutiendokiep.hook;

import me.sfclog.tutiencore.data.PlayerData;
import me.sfclog.tutiencore.data.PlayerDataManage;
import me.sfclog.tutiencore.data.PlayerDataSave;
import me.sfclog.tutiencore.data.meta.ScoreMeta;
import me.sfclog.tutiencore.tutien.canhgioi.CanhGioi;
import me.sfclog.tutiencore.tutien.canhgioi.meta.CanhGioiUpgrade;
import me.sfclog.tutiencore.tutien.canhgioi.meta.DoKiepItem;
import me.sfclog.tutiencore.tutien.thienphu.ThienPhu;
import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Direct API bridge to TuTienCore without modifying TuTienCore-1.0-SNAPSHOT.jar.
 */
public class TuTienHook {

    public record HeldPill(DoKiepItem item, EquipmentSlot slot, ItemStack stack) {}

    private final Main plugin;

    public TuTienHook(Main plugin) {
        this.plugin = plugin;
    }

    public PlayerData getData(Player player) {
        if (player == null) return null;
        try {
            return PlayerDataManage.getData(player);
        } catch (Throwable t) {
            return null;
        }
    }

    public ScoreMeta getScore(Player player) {
        PlayerData pd = getData(player);
        return pd != null ? pd.score : null;
    }

    public int getRealmWeight(Player player) {
        ScoreMeta s = getScore(player);
        if (s == null) return 1;
        CanhGioi cg = s.getCanhGioi();
        return cg != null ? cg.weight : s.canh_gioi;
    }

    public String getRealmDisplayName(Player player) {
        ScoreMeta s = getScore(player);
        if (s == null) return "Chưa rõ";
        CanhGioi cg = s.getCanhGioi();
        return (cg != null && cg.name != null && !cg.name.isBlank()) ? cg.name : ("Cảnh Giới " + s.canh_gioi);
    }

    public String getStageDisplayName(Player player) {
        ScoreMeta s = getScore(player);
        if (s == null) return "";
        CanhGioiUpgrade upg = s.getCanhGioiUpgrade();
        return (upg != null && upg.name != null) ? upg.name : "";
    }

    public CanhGioi getCurrentCanhGioi(Player player) {
        ScoreMeta s = getScore(player);
        return s != null ? s.getCanhGioi() : null;
    }

    public CanhGioi getNextCanhGioi(Player player) {
        ScoreMeta s = getScore(player);
        return s != null ? s.getNextCanhGioi() : null;
    }

    public CanhGioiUpgrade getCurrentUpgrade(Player player) {
        ScoreMeta s = getScore(player);
        return s != null ? s.getCanhGioiUpgrade() : null;
    }

    public CanhGioiUpgrade getNextUpgrade(Player player) {
        ScoreMeta s = getScore(player);
        return s != null ? s.getNextCanhGioiUpgrade() : null;
    }

    public ThienPhu getThienPhu(Player player) {
        ScoreMeta s = getScore(player);
        return s != null ? s.getThienPhu() : null;
    }

    public long getLinhKhi(Player player) {
        ScoreMeta s = getScore(player);
        return s != null ? s.linh_khi : 0L;
    }

    /**
     * Checks main hand then off hand for a TuTienCore DoKiep support pill matching nextCanhGioi.
     */
    public HeldPill findHeldDoKiepPill(Player player, CanhGioi nextRealm) {
        if (player == null || nextRealm == null) return null;
        try {
            ItemStack main = player.getInventory().getItemInMainHand();
            if (main != null && !main.getType().isAir()) {
                DoKiepItem item = nextRealm.getDoKiepItem(main);
                if (item != null && main.getAmount() >= item.amount) {
                    return new HeldPill(item, EquipmentSlot.HAND, main);
                }
            }
            ItemStack off = player.getInventory().getItemInOffHand();
            if (off != null && !off.getType().isAir()) {
                DoKiepItem item = nextRealm.getDoKiepItem(off);
                if (item != null && off.getAmount() >= item.amount) {
                    return new HeldPill(item, EquipmentSlot.OFF_HAND, off);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public boolean consumeHeldPill(Player player, HeldPill pill) {
        if (player == null || pill == null || pill.item() == null) return false;
        ItemStack stack = pill.slot() == EquipmentSlot.OFF_HAND
                ? player.getInventory().getItemInOffHand()
                : player.getInventory().getItemInMainHand();
        if (stack == null || stack.getType().isAir() || stack.getAmount() < pill.item().amount) {
            return false;
        }
        int remaining = stack.getAmount() - pill.item().amount;
        if (remaining <= 0) {
            if (pill.slot() == EquipmentSlot.OFF_HAND) {
                player.getInventory().setItemInOffHand(null);
            } else {
                player.getInventory().setItemInMainHand(null);
            }
        } else {
            stack.setAmount(remaining);
        }
        return true;
    }

    /**
     * Base Linh Khi absorption speed from TuTienCore's CanhGioi before Tam Ma penalty.
     */
    public long getBaseLinhKhiRegen(Player player) {
        ScoreMeta s = getScore(player);
        if (s == null) return 1L;
        CanhGioi cg = s.getCanhGioi();
        if (cg != null && cg.getLinhKhiHapThu() > 0) {
            return cg.getLinhKhiHapThu();
        }
        return Math.max(1L, s.getLinhKhiHapThu());
    }

    /**
     * Syncs Tam Ma, Ngo Dao, and penalized linh_khi_regen into TuTienCore's ScoreMeta.
     */
    public void syncProfileToScoreMeta(Player player, DoKiepProfile profile) {
        if (player == null || !player.isOnline() || profile == null) return;
        ScoreMeta s = getScore(player);
        if (s == null) return;

        s.tam_ma = profile.tamMa;
        s.ngo_dao = profile.ngoDao;

        long baseRegen = getBaseLinhKhiRegen(player);
        double penaltyRatio = plugin.getMainConfig().getLinhKhiPenaltyRatio(profile.tamMa);
        long effectiveRegen = Math.max(1L, Math.round(baseRegen * (1.0 - penaltyRatio)));
        s.linh_khi_regen = effectiveRegen;

        // Also keep max_linh_luc_regen aligned with current stage
        CanhGioiUpgrade upg = s.getCanhGioiUpgrade();
        if (upg != null && s.max_linh_luc_regen != upg.linhluc) {
            s.max_linh_luc_regen = upg.linhluc;
        }
    }

    /**
     * Deducts percentage of current Linh Khi floored at 0 (never negative, never drops realm).
     * Returns actual amount lost.
     */
    public long deductLinhKhiPercent(Player player, double lossPercent) {
        ScoreMeta s = getScore(player);
        if (s == null || lossPercent <= 0.0 || s.linh_khi <= 0L) return 0L;
        long before = s.linh_khi;
        long loss = Math.round(before * (lossPercent / 100.0));
        loss = Math.max(0L, Math.min(before, loss));
        s.linh_khi = Math.max(0L, before - loss);
        saveTuTienCore(player);
        return loss;
    }

    /**
     * Promotes player to next major realm (stage 0), syncs stats, and saves TuTienCore data.
     */
    public boolean promoteToNextRealm(Player player, CanhGioi nextRealm) {
        PlayerData pd = getData(player);
        if (pd == null || pd.score == null || nextRealm == null) return false;
        CanhGioiUpgrade firstStage = nextRealm.getUpgrade(0);
        if (firstStage == null) return false;

        pd.setCanhGioi(nextRealm, firstStage);
        pd.score.max_linh_luc_regen = firstStage.linhluc;
        if (nextRealm.getLinhKhiHapThu() > 0) {
            pd.score.linh_khi_regen = nextRealm.getLinhKhiHapThu();
        }
        saveTuTienCore(player);
        return true;
    }

    public void saveTuTienCore(Player player) {
        if (player == null) return;
        try {
            PlayerDataSave.save(player);
        } catch (Throwable ignored) {}
    }
}
