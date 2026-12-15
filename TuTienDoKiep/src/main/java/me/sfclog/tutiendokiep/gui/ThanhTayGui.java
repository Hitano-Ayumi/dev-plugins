package me.sfclog.tutiendokiep.gui;

import me.sfclog.magicmenu.api.MagicMenuApi;
import me.sfclog.magicmenu.api.builder.ItemBuilder;
import me.sfclog.magicmenu.api.component.GuiItem;
import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.MainConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.recovery.TammaService;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 3-row Thanh Tay Tam Ma sub-GUI supporting Money ($), Linh Thach, and Candy.
 */
public class ThanhTayGui {

    private final Main plugin;

    public ThanhTayGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        if (player == null || !player.isOnline()) return;

        DoKiepProfile profile = plugin.getProfileManager().get(player.getUniqueId());
        int realmWeight = plugin.getTuTienHook().getRealmWeight(player);
        MainConfig.RealmConfig realmCfg = plugin.getMainConfig().getRealmConfig(realmWeight);
        double penaltyPct = plugin.getMainConfig().getLinhKhiPenaltyPercent(profile.tamMa);

        GuiItem filler = GuiItem.of(ItemBuilder.of(Material.BLACK_STAINED_GLASS_PANE)
                .name(FormatUtils.comp("&r")).build());

        // Slot 4: Current Tam Ma Status
        ItemStack status = ItemBuilder.of(Material.HEART_OF_THE_SEA)
                .name(FormatUtils.comp("&#FF8FA3&l✦ Trạng Thái Tâm Ma ✦"))
                .lore(FormatUtils.compList(List.of(
                        "&#67E8F9▸ &7Cảnh Giới: " + plugin.getTuTienHook().getRealmDisplayName(player),
                        "&#67E8F9▸ &7Tâm Ma hiện tại: " + FormatUtils.buildTamMaBar(profile.tamMa) + " &e" + profile.tamMa + "/100",
                        "&#67E8F9▸ &7Giảm tốc độ tu luyện: &c-" + FormatUtils.formatPercent(penaltyPct),
                        "",
                        "&#9BE8B0✦ &fThanh tẩy Tâm Ma &aKHÔNG làm mất điểm Ngộ Đạo&f!"
                )))
                .glow(profile.tamMa > 0)
                .build();

        GuiItem moneyBtn = buildCurrencyButton(player, profile, realmCfg, MainConfig.CurrencyType.MONEY,
                Material.GOLD_INGOT, "&a&lThanh Tẩy Bằng Tiền ($)");
        GuiItem ltBtn = buildCurrencyButton(player, profile, realmCfg, MainConfig.CurrencyType.LINHTHACH,
                Material.DIAMOND, "&#8CC9FB&lThanh Tẩy Bằng Linh Thạch");
        GuiItem candyBtn = buildCurrencyButton(player, profile, realmCfg, MainConfig.CurrencyType.CANDY,
                Material.AMETHYST_CLUSTER, "&#F699FB&lThanh Tẩy Bằng Kẹo");

        ItemStack back = ItemBuilder.of(Material.ARROW)
                .name(FormatUtils.comp("&#8CC9FB&l◀ Quay Lại Trung Tâm Độ Kiếp"))
                .build();

        MagicMenuApi.chest()
                .rows(3)
                .title(FormatUtils.comp(plugin.getMessagesConfig().raw("gui.thanhtay.title")))
                .fill(filler)
                .item(4, GuiItem.of(status))
                .item(11, moneyBtn)
                .item(13, ltBtn)
                .item(15, candyBtn)
                .item(22, GuiItem.of(back).onClick(e -> plugin.getDoKiepHubGui().open(player)))
                .build()
                .open(player);
    }

    private GuiItem buildCurrencyButton(Player player, DoKiepProfile profile, MainConfig.RealmConfig realmCfg,
                                        MainConfig.CurrencyType currency, Material mat, String title) {
        MainConfig.ThanhTayOption opt = realmCfg.thanhTayOptions.get(currency);
        boolean enabled = opt != null && opt.enabled();
        boolean canAfford = enabled && plugin.getTammaService().hasCurrency(player, currency, opt.cost());

        List<String> lore = new ArrayList<>();
        if (!enabled) {
            lore.add("&cPhương thức này hiện đang tắt ở cảnh giới này.");
        } else {
            lore.add("&#67E8F9▸ &7Chi phí: " + TammaService.formatCurrencyCost(currency, opt.cost()));
            lore.add("&#67E8F9▸ &7Hiệu quả: &a-" + opt.reduceAmount() + " điểm Tâm Ma");
            lore.add("&#67E8F9▸ &7Số dư của bạn: " + plugin.getTammaService().getPlayerBalanceText(player, currency));
            lore.add("");
            if (profile.tamMa <= 0) {
                lore.add("&#48FB6A✔ &7Tâm Ma đã sạch (0/100)!");
            } else if (canAfford) {
                lore.add("&#48FB6A➜ &fClick để Thanh Tẩy ngay!");
            } else {
                lore.add("&#FF4D6D✘ &fBạn không đủ số dư!");
            }
        }

        ItemStack stack = ItemBuilder.of(enabled ? mat : Material.GRAY_DYE)
                .name(FormatUtils.comp(title))
                .lore(FormatUtils.compList(lore))
                .glow(enabled && profile.tamMa > 0 && canAfford)
                .hideAll()
                .build();

        return GuiItem.of(stack).onClick(e -> {
            if (plugin.getTammaService().cleanseWithCurrency(player, currency)) {
                open(player);
            }
        });
    }
}
