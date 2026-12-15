package me.sfclog.tutiendokiep.gui;

import me.sfclog.magicmenu.api.MagicMenuApi;
import me.sfclog.magicmenu.api.builder.ItemBuilder;
import me.sfclog.magicmenu.api.component.GuiItem;
import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.ItemsConfig;
import me.sfclog.tutiendokiep.config.MainConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.dokiep.DoKiepService;
import me.sfclog.tutiendokiep.dokiep.RateCalculator;
import me.sfclog.tutiendokiep.utils.EffectUtils;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * 3-row central /dokiep Hub GUI powered by MagicMenuApi (spec §5.2).
 */
public class DoKiepHubGui {

    private final Main plugin;

    public DoKiepHubGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        if (player == null || !player.isOnline()) return;

        DoKiepProfile profile = plugin.getProfileManager().get(player.getUniqueId());
        plugin.getTuTienHook().syncProfileToScoreMeta(player, profile);

        DoKiepService.EligibilityResult elig = plugin.getDoKiepService().checkEligibility(player, profile);
        RateCalculator.RateBreakdown rate = plugin.getDoKiepService().calculateRate(player, profile);

        int realmWeight = plugin.getTuTienHook().getRealmWeight(player);
        MainConfig.RealmConfig realmCfg = plugin.getMainConfig().getRealmConfig(realmWeight);
        double penaltyPct = plugin.getMainConfig().getLinhKhiPenaltyPercent(profile.tamMa);
        int lockThresh = plugin.getMainConfig().getTamMaLockThreshold();

        GuiItem filler = GuiItem.of(ItemBuilder.of(Material.BLACK_STAINED_GLASS_PANE)
                .name(FormatUtils.comp("&r"))
                .build());
        GuiItem accent = GuiItem.of(ItemBuilder.of(Material.GRAY_STAINED_GLASS_PANE)
                .name(FormatUtils.comp("&r"))
                .build());

        // Slot 4: Player Cultivation Profile
        ItemStack profileHead = ItemBuilder.of(Material.PLAYER_HEAD)
                .name(FormatUtils.comp(plugin.getMessagesConfig().raw("gui.hub.profile_name", "player", player.getName())))
                .lore(FormatUtils.compList(buildProfileLore(player, profile, elig, rate, penaltyPct, lockThresh)))
                .editMeta(meta -> {
                    if (meta instanceof SkullMeta sm) {
                        sm.setOwningPlayer(player);
                    }
                })
                .build();

        // Slot 11: Thanh Tay Tam Ma button
        List<String> ttLore = new ArrayList<>();
        ttLore.add("&7Dùng kinh tế (&a$&7 / &#8CC9FBLinh Thạch&7 / &#F699FBKẹo&7)");
        ttLore.add("&7để thanh tẩy &#FF6B6BTâm Ma&7, khôi phục tốc độ tu luyện.");
        ttLore.add("");
        ttLore.add("&#67E8F9▸ &7Tâm Ma hiện tại: " + FormatUtils.buildTamMaBar(profile.tamMa) + " &e" + profile.tamMa + "/100");
        ttLore.add("&#67E8F9▸ &7Giảm hấp thụ Linh Khí: &c-" + FormatUtils.formatPercent(penaltyPct));
        ttLore.add("&#9BE8B0✦ &7Lưu ý: Thanh tẩy &aKHÔNG &7làm mất điểm Ngộ Đạo!");
        ttLore.add("");
        ttLore.add("&#48FB6A➜ &fClick để mở bảng Thanh Tẩy");
        ItemStack ttItem = ItemBuilder.of(Material.AMETHYST_SHARD)
                .name(FormatUtils.comp(plugin.getMessagesConfig().raw("gui.hub.thanhtay_name")))
                .lore(FormatUtils.compList(ttLore))
                .glow(profile.tamMa > 0)
                .hideAll()
                .build();

        // Slot 13: Start Do Kiep button (Green/Glowing when ready, Red barrier/redstone when blocked)
        List<String> dkLore = new ArrayList<>();
        String targetName = elig.nextRealm() != null && elig.nextRealm().name != null
                ? elig.nextRealm().name : "&7Không có";
        dkLore.add("&#67E8F9▸ &7Cảnh Giới kế tiếp: " + targetName);
        dkLore.add("");
        dkLore.add("&fChi tiết tỉ lệ Độ Kiếp:");
        dkLore.add(" &8• &7Thiên Phú (&e" + rate.thienPhuName() + "&7): &a+" + FormatUtils.formatPercent(rate.baseRate()));
        dkLore.add(" &8• &7Đan Dược cầm tay: " + (rate.pillBonus() > 0 ? "&a+" + FormatUtils.formatPercent(rate.pillBonus()) : "&7+0%"));
        if (rate.protectionBonus() > 0) {
            dkLore.add(" &8• &7Bùa Bảo Hộ: &a+" + FormatUtils.formatPercent(rate.protectionBonus()));
        }
        dkLore.add(" &8• &7Ngộ Đạo (&b" + profile.ngoDao + "/100&7): &b+" + FormatUtils.formatPercent(rate.ngoDaoRate())
                + (rate.pityGuaranteed() ? " &#FFD700&l(BẢO HIỂM 100%!)" : ""));
        dkLore.add(" &#FFD700▸ &fTỔNG TỈ LỆ THÀNH CÔNG: "
                + (rate.finalRate() >= 80.0 ? "&#48FB6A&l" : (rate.finalRate() >= 50.0 ? "&#FFD700&l" : "&#FF8FA3&l"))
                + FormatUtils.formatPercent(rate.finalRate()));
        dkLore.add("");
        dkLore.add("&#FF8FA3⚠ Cảnh báo rủi ro nếu THẤT BẠI:");
        dkLore.add(" &8• &cHao tổn &e" + FormatUtils.formatPercent(realmCfg.linhKhiLossPercent) + " &cLinh Khí &7(không tụt cảnh giới)");
        dkLore.add(" &8• &cTăng &e+" + realmCfg.tamMaGain + " Tâm Ma &8| &bTích lũy &e+" + realmCfg.ngoDaoGain + " Ngộ Đạo");
        dkLore.add(" &8• &cĐạo Thương khóa /dokiep: &e" + FormatUtils.formatDuration(realmCfg.daoThuongSeconds));
        dkLore.add("");
        if (elig.eligible()) {
            dkLore.add("&#48FB6A&l✔ ĐỦ ĐIỀU KIỆN — Click để Bắt Đầu Độ Kiếp!");
        } else {
            dkLore.add("&#FF4D6D&l✘ CHƯA ĐỦ ĐIỀU KIỆN:");
            for (String m : elig.missingReasons()) {
                dkLore.add(" &c• &f" + m);
            }
        }
        ItemStack dkItem = ItemBuilder.of(elig.eligible() ? Material.NETHER_STAR : Material.REDSTONE_BLOCK)
                .name(FormatUtils.comp(plugin.getMessagesConfig().raw(
                        elig.eligible() ? "gui.hub.start_ready_name" : "gui.hub.start_blocked_name")))
                .lore(FormatUtils.compList(dkLore))
                .glow(elig.eligible())
                .hideAll()
                .build();

        // Slot 15: Hoi Thuong Dao Thuong button
        List<String> htLore = new ArrayList<>();
        htLore.add("&7Rút ngắn thời gian chờ &cĐạo Thương &7bằng kinh tế.");
        htLore.add("&7Chỉ sử dụng được &e1 lần duy nhất &7cho mỗi đợt thất bại.");
        htLore.add("");
        if (profile.isOnDaoThuong()) {
            htLore.add("&#67E8F9▸ &7Thời gian còn lại: &c" + FormatUtils.formatDuration(profile.getRemainingDaoThuongSec()));
            htLore.add("&#67E8F9▸ &7Mức rút ngắn bậc này: &a-" + FormatUtils.formatPercent(realmCfg.daoThuongReducePercent));
            htLore.add("&#67E8F9▸ &7Trạng thái lượt rút: " + (profile.cooldownReducedThisCycle ? "&cĐã dùng lượt đợt này" : "&aCòn 1 lượt khả dụng"));
        } else {
            htLore.add("&#48FB6A✔ &fBạn hiện không bị Đạo Thương!");
        }
        htLore.add("");
        htLore.add("&#48FB6A➜ &fClick để mở bảng Hồi Phục Đạo Thương");
        ItemStack htItem = ItemBuilder.of(Material.CLOCK)
                .name(FormatUtils.comp(plugin.getMessagesConfig().raw("gui.hub.hoithuong_name")))
                .lore(FormatUtils.compList(htLore))
                .glow(profile.isOnDaoThuong() && !profile.cooldownReducedThisCycle)
                .hideAll()
                .build();

        // Slot 22: Tru Ma Guide filtered by player's current realmWeight
        ItemStack truMaItem = ItemBuilder.of(Material.DIAMOND_SWORD)
                .name(FormatUtils.comp(plugin.getMessagesConfig().raw("gui.hub.truma_name")))
                .lore(FormatUtils.compList(buildTruMaGuideLore(realmWeight)))
                .hideAll()
                .build();

        // Slot 26: Close button
        ItemStack closeItem = ItemBuilder.of(Material.BARRIER)
                .name(FormatUtils.comp("&#FF8FA3&l✖ Đóng"))
                .build();

        MagicMenuApi.chest()
                .rows(3)
                .title(FormatUtils.comp(plugin.getMessagesConfig().raw("gui.hub.title")))
                .fill(filler)
                .item(accent, 3, 5, 10, 12, 14, 16, 21, 23)
                .item(4, GuiItem.of(profileHead))
                .item(11, GuiItem.of(ttItem).onClick(e -> plugin.getThanhTayGui().open(player)))
                .item(13, GuiItem.of(dkItem).onClick(e -> {
                    player.closeInventory();
                    plugin.getDoKiepService().attemptStart(player);
                }))
                .item(15, GuiItem.of(htItem).onClick(e -> plugin.getHoiThuongGui().open(player)))
                .item(22, GuiItem.of(truMaItem))
                .item(26, GuiItem.of(closeItem).onClick(e -> player.closeInventory()))
                .build()
                .open(player);

        EffectUtils.play(plugin, player, "gui_open");
    }

    private List<String> buildProfileLore(Player player, DoKiepProfile profile,
                                          DoKiepService.EligibilityResult elig,
                                          RateCalculator.RateBreakdown rate,
                                          double penaltyPct, int lockThresh) {
        String realm = plugin.getTuTienHook().getRealmDisplayName(player);
        String stage = plugin.getTuTienHook().getStageDisplayName(player);
        ItemsConfig.ProtectionItemRule prot = plugin.getItemsConfig().getProtectionById(profile.activeProtectionId);

        List<String> lore = new ArrayList<>();
        lore.add("&#67E8F9▸ &7Cảnh Giới: " + realm + (stage.isEmpty() ? "" : " &8- " + stage));
        lore.add("&#67E8F9▸ &7Linh Khí: &b" + FormatUtils.formatExactLong(elig.currentLinhKhi())
                + " &7/ &e" + FormatUtils.formatExactLong(elig.requiredLinhKhi()));
        lore.add("&#67E8F9▸ &7Tâm Ma: " + FormatUtils.buildTamMaBar(profile.tamMa)
                + " &e" + profile.tamMa + "/" + lockThresh
                + (profile.tamMa >= lockThresh ? " &#FF3355&l(KHÓA)" : ""));
        lore.add("&#67E8F9▸ &7Phạt tốc độ tu luyện: " + (penaltyPct > 0 ? "&c-" + FormatUtils.formatPercent(penaltyPct) : "&a0%"));
        lore.add("&#67E8F9▸ &7Ngộ Đạo (Pity): " + FormatUtils.buildNgoDaoBar(profile.ngoDao)
                + " &b" + profile.ngoDao + "/100 &8(&a+" + FormatUtils.formatPercent(rate.ngoDaoRate()) + "&8)");
        lore.add("&#67E8F9▸ &7Đạo Thương: " + (profile.isOnDaoThuong()
                ? "&c" + FormatUtils.formatDuration(profile.getRemainingDaoThuongSec())
                : "&aKhông có"));
        lore.add("&#67E8F9▸ &7Bảo Hộ Độ Kiếp: " + (prot != null ? "&#FFD700" + prot.displayName() : "&7Chưa kích hoạt"));
        lore.add("");
        lore.add("&8Thống kê: &a" + profile.totalSuccess + " thành công &8| &c" + profile.totalFail + " thất bại");
        return lore;
    }

    private List<String> buildTruMaGuideLore(int playerRealmWeight) {
        List<String> lore = new ArrayList<>();
        lore.add("&7Tiêu diệt yêu quái / Boss có bậc &e>= cảnh giới hiện tại");
        lore.add("&7để hóa giải &cTâm Ma &7(không tốn tiền) & tích luyện chiến ý!");
        lore.add("");

        lore.add("&#48FB6A▸ Quái Trừ Ma phù hợp bậc bạn:");
        int mobShown = 0;
        for (MainConfig.TruMaMobRule r : plugin.getMainConfig().getMyThatMobRules()) {
            if (r.tierWeight() >= playerRealmWeight) {
                lore.add(" &8• &f" + r.displayName() + " &8(Bậc " + r.tierWeight() + ") &a-" + r.tamMaReduce() + " Tâm Ma");
                mobShown++;
                if (mobShown >= 5) break;
            }
        }
        if (mobShown == 0) {
            lore.add(" &7(Chưa có nhóm quái bậc " + playerRealmWeight + "+ trong config)");
        }

        lore.add("");
        lore.add("&#FFD700▸ Boss Trừ Ma (giảm mạnh Tâm Ma + cắt Đạo Thương):");
        int bossShown = 0;
        for (MainConfig.TruMaBossRule b : plugin.getMainConfig().getMythicBossRules()) {
            if (b.tierWeight() >= playerRealmWeight) {
                lore.add(" &8• &e" + b.displayName() + " &a-" + b.tamMaReduce() + " TM &8| &b-" + FormatUtils.formatDuration(b.cooldownReduceSec()) + " ĐT");
                bossShown++;
                if (bossShown >= 4) break;
            }
        }
        if (bossShown == 0) {
            lore.add(" &7(Đánh các Boss bậc cao để trừ ma nhanh hơn)");
        }

        lore.add("");
        lore.add("&#9BE8B0✦ Tĩnh Tâm tự nhiên: &7Online mỗi &e"
                + FormatUtils.formatDuration(plugin.getMainConfig().getTinhTamIntervalSeconds())
                + " &7giảm &a-" + plugin.getMainConfig().getTinhTamStandingReduce()
                + " TM &7(ngồi &e/tuluyen &7giảm &a-" + plugin.getMainConfig().getTinhTamSittingReduce() + " TM&7)");
        return lore;
    }
}
