package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.model.AuditEntry;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public class BankGui {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("dd/MM HH:mm");

    private final Main plugin;

    public BankGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        SectMember me = sect.getMember(player.getUniqueId());

        SectGui gui = new SectGui("<grad:#FFD700:#48FB6A>&l✦ TÔNG KHỐ & SAO KÊ ✦</grad>", 5, SectGui.Theme.GOLD);

        // Balance overview
        gui.setButton(4, ItemUtil.of(Material.GOLD_BLOCK)
                .name("&#FFD700&l✦ Tổng Tài Sản Tông Khố ✦")
                .glow(true)
                .lore(
                        "&#67E8F9▸ &7Tiền Quỹ: &a" + TextUtil.formatMoney(sect.getBankMoney()) + "$",
                        "&#67E8F9▸ &7Linh Thạch Quỹ: &#8CC9FB" + TextUtil.formatLong(sect.getBankLinhThach()) + " Linh Thạch",
                        "",
                        "&7Đóng góp quỹ để nhận ngay &#48FB6AĐiểm Cống Hiến",
                        "&7và &bEXP Tông Môn &7để đột phá cấp độ!"
                ).build(), e -> {});

        // Quick Money deposits
        addMoneyBtn(gui, 19, player, 10_000, Material.GOLD_NUGGET);
        addMoneyBtn(gui, 20, player, 100_000, Material.GOLD_INGOT);
        addMoneyBtn(gui, 21, player, 1_000_000, Material.RAW_GOLD_BLOCK);

        // Quick Linh Thach deposits
        addLtBtn(gui, 23, player, 10, Material.AMETHYST_SHARD);
        addLtBtn(gui, 24, player, 50, Material.AMETHYST_CLUSTER);
        addLtBtn(gui, 25, player, 200, Material.BUDDING_AMETHYST);

        // Custom deposit/withdraw via chat input
        gui.setButton(30, ItemUtil.of(Material.EMERALD)
                .name("&a&lNạp Tiền ($) Tùy Chọn")
                .lore("&7Nhập số Tiền muốn đóng góp từ Ví.", "", "&#48FB6A➜ &fClick để nhập số")
                .build(), e -> plugin.getChatManager().promptInput(player, "Nhập &asố Tiền ($) &fmuốn cống nạp:", txt -> {
            try {
                double val = Double.parseDouble(txt.replace(",", ""));
                plugin.getSectManager().depositMoney(player, val);
            } catch (NumberFormatException ex) {
                plugin.getConfigManager().send(player, "Common.InvalidNumber");
            }
        }));

        gui.setButton(32, ItemUtil.of(Material.DIAMOND)
                .name("&#8CC9FB&lNạp Linh Thạch Tùy Chọn")
                .lore("&7Nhập số Linh Thạch muốn đóng góp.", "", "&#48FB6A➜ &fClick để nhập số")
                .build(), e -> plugin.getChatManager().promptInput(player, "Nhập &bsố Linh Thạch &fmuốn cống nạp:", txt -> {
            try {
                long val = Long.parseLong(txt.replace(",", ""));
                plugin.getSectManager().depositLinhThach(player, val);
            } catch (NumberFormatException ex) {
                plugin.getConfigManager().send(player, "Common.InvalidNumber");
            }
        }));

        // Officer withdraw button
        if (me != null && me.getRole().canWithdrawBank()) {
            gui.setButton(34, ItemUtil.of(Material.HOPPER)
                    .name("&#FFC98A&lXuất Quỹ (Phó Tông Chủ+)")
                    .lore(
                            "&aClick Trái: &fRút Tiền ($)",
                            "&bClick Phải: &fRút Linh Thạch"
                    ).build(), e -> {
                if (e.isRightClick()) {
                    plugin.getChatManager().promptInput(player, "Nhập &bsố Linh Thạch &fmuốn xuất quỹ:", txt -> {
                        try {
                            plugin.getSectManager().withdrawLinhThach(player, Long.parseLong(txt.replace(",", "")));
                        } catch (NumberFormatException ex) {
                            plugin.getConfigManager().send(player, "Common.InvalidNumber");
                        }
                    });
                } else {
                    plugin.getChatManager().promptInput(player, "Nhập &asố Tiền ($) &fmuốn xuất quỹ:", txt -> {
                        try {
                            plugin.getSectManager().withdrawMoney(player, Double.parseDouble(txt.replace(",", "")));
                        } catch (NumberFormatException ex) {
                            plugin.getConfigManager().send(player, "Common.InvalidNumber");
                        }
                    });
                }
            });
        }

        // Audit Log (Sao Ke)
        List<String> logLore = new ArrayList<>();
        List<AuditEntry> logs = sect.getAuditLogs();
        if (logs.isEmpty()) {
            logLore.add("&7Chưa có lịch sử giao dịch nào.");
        } else {
            int limit = Math.min(12, logs.size());
            for (int i = 0; i < limit; i++) {
                AuditEntry a = logs.get(i);
                String t = Instant.ofEpochMilli(a.getTimestamp())
                        .atZone(plugin.getConfigManager().getZoneId()).format(TIME_FMT);
                logLore.add("&8[" + t + "] &e" + a.getActor() + " &8▸ &f" + a.getDetail());
            }
        }
        gui.setButton(28, ItemUtil.of(Material.BOOK)
                .name("&#C9BAFF&l✦ Sổ Sao Kê Tông Môn ✦")
                .lore(logLore).build(), e -> {});

        gui.addBackButton(36, () -> plugin.getGuiManager().openMain(player));
        gui.addCloseButton(40);
        gui.open(player);
    }

    private void addMoneyBtn(SectGui gui, int slot, Player player, double amount, Material mat) {
        gui.setButton(slot, ItemUtil.of(mat)
                .name("&a&lNạp " + TextUtil.formatMoney(amount) + "$")
                .lore("&7Cống nạp nhanh &a" + TextUtil.formatMoney(amount) + "$ &7vào Tông Khố.", "", "&#48FB6A➜ &fClick để nạp")
                .build(), e -> {
            plugin.getSectManager().depositMoney(player, amount);
            open(player);
        });
    }

    private void addLtBtn(SectGui gui, int slot, Player player, long amount, Material mat) {
        gui.setButton(slot, ItemUtil.of(mat)
                .name("&#8CC9FB&lNạp " + amount + " Linh Thạch")
                .lore("&7Cống nạp nhanh &#8CC9FB" + amount + " Linh Thạch &7vào Tông Khố.", "", "&#48FB6A➜ &fClick để nạp")
                .build(), e -> {
            plugin.getSectManager().depositLinhThach(player, amount);
            open(player);
        });
    }
}
