package me.sfclog.tongmonv2.gui;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.ItemUtil;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class ShopGui {

    private final Main plugin;

    public ShopGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        SectMember me = sect.getMember(player.getUniqueId());
        ConfigManager cfg = plugin.getConfigManager();
        String today = cfg.todayKey();

        SectGui gui = new SectGui("<grad:#9BE8B0:#8CC9FB>&l✦ TÀNG KINH CÁC - BẢO KHỐ ✦</grad>", 5, SectGui.Theme.CYAN);

        gui.setButton(4, ItemUtil.of(Material.EMERALD)
                .name("&#48FB6A&l✦ Điểm Cống Hiến Của Bạn ✦")
                .glow(true)
                .lore(
                        "&#67E8F9▸ &7Hiện có: &#48FB6A" + (me != null ? TextUtil.formatLong(me.getContribution()) : "0") + " Cống Hiến",
                        "&#67E8F9▸ &7Cấp Tông Môn: &eCấp " + sect.getLevel(),
                        "&#67E8F9▸ &7Chức vị: " + (me != null ? me.getRole().getPrefix() : "")
                ).build(), e -> {});

        for (ConfigManager.ShopItemSpec item : cfg.getShopItems().values()) {
            List<String> lore = new ArrayList<>(item.lore());
            if (me != null && item.dailyLimit() > 0) {
                int used = me.getDailyShopCount(today, item.id());
                lore.add("&#67E8F9▸ &7Đã đổi hôm nay: &e" + used + "&7/&a" + item.dailyLimit());
            }
            lore.add("");
            lore.add("&#48FB6A➜ &fClick để đổi vật phẩm này!");

            gui.setButton(item.slot(), ItemUtil.ofName(item.material(), Material.PAPER)
                    .name(item.name())
                    .glow(item.glow())
                    .hideAll()
                    .lore(lore).build(), e -> {
                plugin.getMissionManager().buyShopItem(player, item.id());
                open(player);
            });
        }

        gui.addBackButton(36, () -> plugin.getGuiManager().openMain(player));
        gui.addCloseButton(40);
        gui.open(player);
    }
}
