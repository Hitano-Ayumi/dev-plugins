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

public class TopSectGui {

    private static final int[] CONTENT_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };

    private final Main plugin;

    public TopSectGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player, int page) {
        List<Sect> top = plugin.getSectManager().getTopByPower();
        int pageSize = CONTENT_SLOTS.length;
        int totalPages = Math.max(1, (int) Math.ceil((double) top.size() / pageSize));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));
        boolean hasSect = plugin.getSectManager().getSectByPlayer(player.getUniqueId()) != null;

        SectGui gui = new SectGui("<grad:#FFD700:#48FB6A>&l✦ THIÊN BẢNG TÔNG MÔN (" + (safePage + 1) + "/" + totalPages + ") ✦</grad>", 6, SectGui.Theme.GOLD);

        int start = safePage * pageSize;
        for (int i = 0; i < pageSize && (start + i) < top.size(); i++) {
            int rank = start + i + 1;
            Sect s = top.get(start + i);
            ConfigManager.LevelSpec lv = plugin.getConfigManager().getLevel(s.getLevel());

            String rankColor = switch (rank) {
                case 1 -> "&#FFD700&l#1 ";
                case 2 -> "&#E2E8F0&l#2 ";
                case 3 -> "&#F59E0B&l#3 ";
                default -> "&7#" + rank + " ";
            };

            List<String> lore = new ArrayList<>();
            lore.add("&7" + s.getDescription());
            lore.add("");
            lore.add("&#67E8F9▸ &7Tông Chủ: &#FFD700" + s.getLeaderName());
            lore.add("&#67E8F9▸ &7Cấp Độ: &eCấp " + s.getLevel() + " &8(" + lv.name() + "&8)");
            lore.add("&#67E8F9▸ &7Chiến Lực: &#FF8FA3" + TextUtil.formatLong(s.getPower()));
            lore.add("&#67E8F9▸ &7Thành Viên: &a" + plugin.getSectManager().countOnline(s) + "&7/" + s.getMembers().size()
                    + "&8 (Tối đa " + plugin.getSectManager().getMaxMembers(s) + ")");
            lore.add("&#67E8F9▸ &7Chiến Tích: &a" + s.getWarWins() + " Thắng &8| &c" + s.getWarLosses() + " Bại");
            if (!hasSect) {
                lore.add("");
                lore.add("&#48FB6A➜ &fClick để gửi đơn xin bái sư nhập môn!");
            }

            gui.setButton(CONTENT_SLOTS[i], ItemUtil.skull(s.getLeaderUuid())
                    .name(rankColor + "&#48FB6A&l" + s.getName() + " &8[&e" + s.getTag() + "&8]")
                    .lore(lore).build(), e -> {
                if (!hasSect) {
                    plugin.getSectManager().requestJoin(player, s);
                    player.closeInventory();
                }
            });
        }

        if (safePage > 0) {
            gui.setButton(48, ItemUtil.of(Material.SPECTRAL_ARROW).name("&e◀ Trang Trước").build(), e -> open(player, safePage - 1));
        }
        if (safePage + 1 < totalPages) {
            gui.setButton(50, ItemUtil.of(Material.SPECTRAL_ARROW).name("&eTrang Sau ▶").build(), e -> open(player, safePage + 1));
        }

        gui.addBackButton(45, () -> plugin.getGuiManager().openMain(player));
        gui.addCloseButton(49);
        gui.open(player);
    }
}
