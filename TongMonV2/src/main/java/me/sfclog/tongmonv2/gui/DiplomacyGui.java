package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.model.SectRelation;
import me.sfclog.tongmonv2.model.SectWar;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class DiplomacyGui {

    private final Main plugin;

    public DiplomacyGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        SectMember me = sect.getMember(player.getUniqueId());
        SectWar war = plugin.getWarManager().getActiveWar(sect.getId());

        SectGui gui = new SectGui("<grad:#FF8FA3:#C9BAFF>&l✦ NGOẠI GIAO & TÔNG MÔN CHIẾN ✦</grad>", 5, SectGui.Theme.CRIMSON);

        // Slot 11: Friendly Fire Toggle
        gui.setButton(11, ItemUtil.of(sect.isFriendlyFireProtection() ? Material.SHIELD : Material.IRON_SWORD)
                .name("&#8CC9FB&l✦ Bảo Vệ Đồng Môn (Friendly-Fire) ✦")
                .glow(sect.isFriendlyFireProtection())
                .hideAll()
                .lore(
                        "&7Ngăn không cho thành viên cùng Tông Môn",
                        "&7và Liên Minh gây sát thương lẫn nhau.",
                        "",
                        "&#67E8F9▸ &7Trạng thái: " + (sect.isFriendlyFireProtection() ? "&#9BE8B0&lĐANG BẬT" : "&#FF8FA3&lĐANG TẮT"),
                        "",
                        "&#48FB6A➜ &fClick để bật/tắt &7(Phó Tông Chủ+)"
                ).build(), e -> {
            plugin.getWarManager().toggleFriendlyFire(player);
            open(player);
        });

        // Slot 13: Active War Status / Send War Challenge
        List<String> warLore = new ArrayList<>();
        if (war != null) {
            Sect opp = plugin.getSectManager().getSectById(war.getOpponent(sect.getId()));
            int myScore = war.getSectAId().equals(sect.getId()) ? war.getScoreA() : war.getScoreB();
            int oppScore = war.getSectAId().equals(sect.getId()) ? war.getScoreB() : war.getScoreA();
            long rem = Math.max(0L, (war.getEndTime() - System.currentTimeMillis()) / 1000L);
            warLore.add("&#FF8FA3&l⚔ ĐANG TRONG TÔNG MÔN CHIẾN!");
            warLore.add("&#67E8F9▸ &7Đối thủ: &c" + (opp != null ? opp.getName() : "Không rõ"));
            warLore.add("&#67E8F9▸ &7Tỉ số hiện tại: &a" + myScore + " &8- &c" + oppScore);
            warLore.add("&#67E8F9▸ &7Thời gian còn lại: &e" + TextUtil.formatDuration(rem));
        } else {
            warLore.add("&7Gửi Chiến Thư tuyên chiến với Tông Môn khác.");
            warLore.add("&7Thắng trận nhận Chiến Lực, EXP & Linh Thạch quỹ!");
            warLore.add("");
            warLore.add("&#67E8F9▸ &7Thành tích: &a" + sect.getWarWins() + " Thắng &8| &c" + sect.getWarLosses() + " Bại");
            warLore.add("");
            warLore.add("&#FF8FA3➜ &fClick Trái: &fGửi Chiến Thư");
            warLore.add("&#FFD700➜ &fClick Phải: &fChấp nhận Chiến Thư");
        }
        gui.setButton(13, ItemUtil.of(Material.NETHERITE_SWORD)
                .name("&#FF8FA3&l⚔ Tông Môn Chiến ⚔")
                .glow(war != null)
                .hideAll()
                .lore(warLore).build(), e -> {
            if (war != null) return;
            if (e.isRightClick()) {
                plugin.getChatManager().promptInput(player, "Nhập &atên/tag Tông Môn &fđã gửi Chiến Thư để nghênh chiến:", q -> {
                    Sect attacker = plugin.getSectManager().findSect(q);
                    if (attacker == null) plugin.getConfigManager().send(player, "Common.SectNotFound", "sect", q);
                    else plugin.getWarManager().acceptWar(player, attacker);
                });
            } else {
                plugin.getChatManager().promptInput(player, "Nhập &atên/tag Tông Môn &fmuốn gửi Chiến Thư:", q -> {
                    Sect target = plugin.getSectManager().findSect(q);
                    if (target == null) plugin.getConfigManager().send(player, "Common.SectNotFound", "sect", q);
                    else plugin.getWarManager().challengeWar(player, target);
                });
            }
        });

        // Slot 15: Manage Relations (Ally / Enemy / Neutral)
        gui.setButton(15, ItemUtil.of(Material.WRITABLE_BOOK)
                .name("&#C9BAFF&l✦ Thiết Lập Ngoại Giao ✦")
                .lore(
                        "&7Kết giao Liên Minh hoặc tuyên bố Đối Địch",
                        "&7với các Tông Môn khác trên server.",
                        "",
                        "&bClick Trái: &fMời / Chấp nhận Liên Minh",
                        "&cClick Phải: &fĐặt Đối Địch",
                        "&7Shift + Click: &fHủy về Trung Lập"
                ).build(), e -> {
            if (me == null || !me.getRole().canManageDiplomacy()) {
                plugin.getConfigManager().send(player, "Common.NoRolePerm");
                return;
            }
            if (e.isShiftClick()) {
                plugin.getChatManager().promptInput(player, "Nhập &atên/tag Tông Môn &fmuốn đặt về Trung Lập:", q -> {
                    Sect target = plugin.getSectManager().findSect(q);
                    if (target == null) plugin.getConfigManager().send(player, "Common.SectNotFound", "sect", q);
                    else plugin.getWarManager().setNeutral(player, target);
                });
            } else if (e.isRightClick()) {
                plugin.getChatManager().promptInput(player, "Nhập &atên/tag Tông Môn &fmuốn đặt Đối Địch:", q -> {
                    Sect target = plugin.getSectManager().findSect(q);
                    if (target == null) plugin.getConfigManager().send(player, "Common.SectNotFound", "sect", q);
                    else plugin.getWarManager().setEnemy(player, target);
                });
            } else {
                plugin.getChatManager().promptInput(player, "Nhập &atên/tag Tông Môn &fmuốn kết Liên Minh:", q -> {
                    Sect target = plugin.getSectManager().findSect(q);
                    if (target == null) plugin.getConfigManager().send(player, "Common.SectNotFound", "sect", q);
                    else plugin.getWarManager().requestOrAcceptAlly(player, target);
                });
            }
        });

        // Row 3: List current relations
        List<String> allyList = new ArrayList<>();
        List<String> enemyList = new ArrayList<>();
        for (Map.Entry<String, SectRelation> entry : sect.getRelations().entrySet()) {
            Sect other = plugin.getSectManager().getSectById(entry.getKey());
            if (other == null) continue;
            if (entry.getValue() == SectRelation.ALLY) {
                allyList.add("&#8CC9FB• &f" + other.getName() + " &8[&b" + other.getTag() + "&8]");
            } else if (entry.getValue() == SectRelation.ENEMY) {
                enemyList.add("&#FF8FA3• &f" + other.getName() + " &8[&c" + other.getTag() + "&8]");
            }
        }
        if (allyList.isEmpty()) allyList.add("&7Chưa có Tông Môn Liên Minh nào.");
        if (enemyList.isEmpty()) enemyList.add("&7Chưa có Tông Môn Đối Địch nào.");

        gui.setButton(29, ItemUtil.of(Material.LIGHT_BLUE_BANNER)
                .name("&#8CC9FB&lDanh Sách Liên Minh")
                .hideAll()
                .lore(allyList).build(), e -> {});

        gui.setButton(33, ItemUtil.of(Material.RED_BANNER)
                .name("&#FF8FA3&lDanh Sách Đối Địch")
                .hideAll()
                .lore(enemyList).build(), e -> {});

        gui.addBackButton(36, () -> plugin.getGuiManager().openMain(player));
        gui.addCloseButton(40);
        gui.open(player);
    }
}
