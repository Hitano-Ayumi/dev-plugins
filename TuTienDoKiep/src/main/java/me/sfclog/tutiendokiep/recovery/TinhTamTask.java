package me.sfclog.tutiendokiep.recovery;

import dev.geco.gsit.api.GSitAPI;
import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.utils.EffectUtils;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Branch C — Tinh Tam (natural online Tam Ma decay, slightly faster while sitting via /tuluyen)
 * plus periodic ScoreMeta regen sync & Dao Thuong natural expiration notification.
 */
public class TinhTamTask {

    private final Main plugin;
    private final boolean gsitReady;
    private final Set<UUID> activeDaoThuongNotified = ConcurrentHashMap.newKeySet();

    private BukkitTask syncTask;
    private BukkitTask tinhTamTask;

    public TinhTamTask(Main plugin) {
        this.plugin = plugin;
        this.gsitReady = Bukkit.getPluginManager().getPlugin("GSit") != null;
    }

    public void start() {
        stop();

        // 1. Periodic ScoreMeta sync & Dao Thuong expiry check (every 5s)
        syncTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickSyncAndExpiry, 60L, 100L);

        // 2. Natural Tinh Tam decay task
        if (plugin.getMainConfig().isTinhTamEnabled()) {
            long intervalTicks = plugin.getMainConfig().getTinhTamIntervalSeconds() * 20L;
            tinhTamTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickTinhTam, intervalTicks, intervalTicks);
        }
    }

    public void stop() {
        if (syncTask != null) { syncTask.cancel(); syncTask = null; }
        if (tinhTamTask != null) { tinhTamTask.cancel(); tinhTamTask = null; }
    }

    private void tickSyncAndExpiry() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isOnline()) continue;
            DoKiepProfile profile = plugin.getProfileManager().get(p.getUniqueId());
            if (profile == null) continue;

            // Keep TuTienCore ScoreMeta.linh_khi_regen & tam_ma/ngo_dao synced even if TuTienCore.setup() ran
            plugin.getTuTienHook().syncProfileToScoreMeta(p, profile);

            // Detect natural expiration of Dao Thuong
            if (profile.isOnDaoThuong()) {
                activeDaoThuongNotified.add(p.getUniqueId());
            } else if (activeDaoThuongNotified.remove(p.getUniqueId())) {
                EffectUtils.play(plugin, p, "dao_thuong_expired");
                plugin.getMessagesConfig().send(p, "recovery.dao_thuong_expired");
            }
        }
    }

    private void tickTinhTam() {
        if (!plugin.getMainConfig().isTinhTamEnabled()) return;
        int standingReduce = plugin.getMainConfig().getTinhTamStandingReduce();
        int sittingReduce = plugin.getMainConfig().getTinhTamSittingReduce();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isOnline() || p.isDead()) continue;
            if (plugin.getDoKiepService().isInSession(p)) continue;
            DoKiepProfile profile = plugin.getProfileManager().get(p.getUniqueId());
            if (profile == null || profile.tamMa <= 0) continue;

            boolean sitting = isPlayerSitting(p);
            int reduce = sitting ? sittingReduce : standingReduce;
            if (reduce <= 0) continue;

            int actual = plugin.getTammaService().reduceTamMa(p, profile, reduce);
            if (actual > 0) {
                EffectUtils.play(plugin, p, "tinh_tam_tick",
                        "reduced", actual,
                        "tamma", profile.tamMa);
                p.sendActionBar(FormatUtils.comp(plugin.getMessagesConfig().raw(
                        sitting ? "recovery.tinh_tam_sitting_actionbar" : "recovery.tinh_tam_standing_actionbar",
                        "reduced", actual,
                        "tamma", profile.tamMa)));
            }
        }
    }

    private boolean isPlayerSitting(Player player) {
        if (!gsitReady) return false;
        try {
            return GSitAPI.isEntitySitting(player);
        } catch (Throwable t) {
            return false;
        }
    }
}
