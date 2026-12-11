package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class UpgradeGui {

    private static final int[] LEVEL_SLOTS = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};

    private final Main plugin;

    public UpgradeGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        ConfigManager cfg = plugin.getConfigManager();

        SectGui gui = new SectGui("<grad:#FFD700:#FF8FA3>&l✦ ĐỘT PHÁ CẤP ĐỘ TÔNG MÔN ✦</grad>", 5, SectGui.Theme.GOLD);

        int idx = 0;
        for (ConfigManager.LevelSpec spec : cfg.getAllLevels().values()) {
            if (idx >= LEVEL_SLOTS.length) break;
            boolean unlocked = sect.getLevel() >= spec.level();
            boolean isNext = spec.level() == sect.getLevel() + 1;

            Material mat = unlocked ? Material.LIME_CONCRETE
                    : (isNext ? Material.GOLD_BLOCK : Material.GRAY_CONCRETE);

            List<String> lore = new ArrayList<>();
            lore.add("&#67E8F9▸ &7Danh hiệu: " + spec.name());
            lore.add("&#67E8F9▸ &7Tối đa Đệ Tử: &a" + spec.maxMembers());
            lore.add("&#67E8F9▸ &7Kho Tông Môn: &d" + spec.vaultPages() + " trang");
            lore.add("&#67E8F9▸ &7Giới hạn Tâm Pháp: &bCấp " + spec.maxBuffLevel());
            lore.add("&#67E8F9▸ &7Tối đa Liên Minh: &e" + spec.maxAllies());
            lore.add("&#67E8F9▸ &7Thưởng Chiến Lực: &#FF8FA3+" + spec.powerBonus());
            lore.add("");

            if (unlocked) {
                lore.add("&#9BE8B0✔ Đã Đột Phá");
            } else {
                lore.add("&fĐiều kiện Đột Phá:");
                lore.add(" &8• &7EXP Tông Môn: " + (sect.getExp() >= spec.requiredExp() ? "&a" : "&c")
                        + TextUtil.formatLong(sect.getExp()) + "&7/&b" + TextUtil.formatLong(spec.requiredExp()));
                lore.add(" &8• &7Quỹ Tiền: " + (sect.getBankMoney() >= spec.costMoney() ? "&a" : "&c")
                        + TextUtil.formatMoney(spec.costMoney()) + "$");
                lore.add(" &8• &7Quỹ Linh Thạch: " + (sect.getBankLinhThach() >= spec.costLinhThach() ? "&a" : "&c")
                        + TextUtil.formatLong(spec.costLinhThach()) + " LT");
                if (isNext) {
                    lore.add("");
                    lore.add("&#FFD700➜ &fClick để Đột Phá lên Cấp " + spec.level() + "!");
                }
            }

            gui.setButton(LEVEL_SLOTS[idx], ItemUtil.of(mat)
                    .name((unlocked ? "&#9BE8B0&lCấp " : (isNext ? "&#FFD700&l✦ Cấp " : "&7Cấp ")) + spec.level() + " &8- " + spec.name())
                    .glow(isNext)
                    .lore(lore).build(), e -> {
                if (isNext) {
                    plugin.getSectManager().upgradeSect(player);
                    open(player);
                }
            });
            idx++;
        }

        gui.addBackButton(36, () -> plugin.getGuiManager().openMain(player));
        gui.addCloseButton(40);
        gui.open(player);
    }
}
