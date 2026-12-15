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
 * 3-row Hoi Phuc Dao Thuong sub-GUI supporting Money ($), Linh Thach, and Candy (1 use per failed cycle).
 */
public class HoiThuongGui {

    private final Main plugin;

    public HoiThuongGui(Main plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        if (player == null || !player.isOnline()) return;

        DoKiepProfile profile = plugin.getProfileManager().get(player.getUniqueId());
        int realmWeight = plugin.getTuTienHook().getRealmWeight(player);
        MainConfig.RealmConfig realmCfg = plugin.getMainConfig().getRealmConfig(realmWeight);

        GuiItem filler = GuiItem.of(ItemBuilder.of(Material.BLACK_STAINED_GLASS_PANE)
                .name(FormatUtils.comp("&r")).build());

        // Slot 4: Current Dao Thuong Status
        List<String> statusLore = new ArrayList<>();
        statusLore.add("&#67E8F9▸ &7Cảnh Giới: " + plugin.getTuTienHook().getRealmDisplayName(player));
        if (profile.isOnDaoThuong()) {
            statusLore.add("&#67E8F9▸ &7Thời gian Đạo Thương còn: &c" + FormatUtils.formatDuration(profile.getRemainingDaoThuongSec()));
            statusLore.add("&#67E8F9▸ &7Tỉ lệ rút ngắn bậc này: &a-" + FormatUtils.formatPercent(realmCfg.daoThuongReducePercent));
            statusLore.add("&#67E8F9▸ &7Lượt rút đợt này: " + (profile.cooldownReducedThisCycle
                    ? "&c0/1 (Đã sử dụng)" : "&a1/1 (Khả dụng)"));
        } else {
            statusLore.add("&#48FB6A✔ &fĐạo Thương đã hoàn toàn bình phục!");
        }
        statusLore.add("");
        statusLore.add("&7Lưu ý: Đạo Thương tự đếm ngược kể cả khi offline.");

        ItemStack status = ItemBuilder.of(Material.CLOCK)
                .name(FormatUtils.comp("&#FFD700&l✦ Trạng Thái Đạo Thương ✦"))
                .lore(FormatUtils.compList(statusLore))
                .glow(profile.isOnDaoThuong())
                .build();

        GuiItem moneyBtn = buildCurrencyButton(player, profile, realmCfg, MainConfig.CurrencyType.MONEY,
                Material.GOLD_INGOT, "&a&lRút Ngắn Bằng Tiền ($)");
        GuiItem ltBtn = buildCurrencyButton(player, profile, realmCfg, MainConfig.CurrencyType.LINHTHACH,
                Material.DIAMOND, "&#8CC9FB&lRút Ngắn Bằng Linh Thạch");
        GuiItem candyBtn = buildCurrencyButton(player, profile, realmCfg, MainConfig.CurrencyType.CANDY,
                Material.AMETHYST_CLUSTER, "&#F699FB&lRút Ngắn Bằng Kẹo");

        ItemStack back = ItemBuilder.of(Material.ARROW)
                .name(FormatUtils.comp("&#8CC9FB&l◀ Quay Lại Trung Tâm Độ Kiếp"))
                .build();

        MagicMenuApi.chest()
                .rows(3)
                .title(FormatUtils.comp(plugin.getMessagesConfig().raw("gui.hoithuong.title")))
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
        MainConfig.HoiThuongOption opt = realmCfg.hoiThuongOptions.get(currency);
        boolean enabled = opt != null && opt.enabled();
        boolean canUse = enabled && profile.isOnDaoThuong() && !profile.cooldownReducedThisCycle;
        boolean canAfford = canUse && plugin.getTammaService().hasCurrency(player, currency, opt.cost());

        List<String> lore = new ArrayList<>();
        if (!enabled) {
            lore.add("&cPhương thức này hiện đang tắt ở cảnh giới này.");
        } else {
            lore.add("&#67E8F9▸ &7Chi phí: " + TammaService.formatCurrencyCost(currency, opt.cost()));
            lore.add("&#67E8F9▸ &7Hiệu quả: &a-" + FormatUtils.formatPercent(realmCfg.daoThuongReducePercent) + " &7thời gian còn lại");
            lore.add("&#67E8F9▸ &7Số dư của bạn: " + plugin.getTammaService().getPlayerBalanceText(player, currency));
            lore.add("");
            if (!profile.isOnDaoThuong()) {
                lore.add("&#48FB6A✔ &7Không đang chịu Đạo Thương!");
            } else if (profile.cooldownReducedThisCycle) {
                lore.add("&#FF4D6D✘ &fBạn đã dùng lượt rút ngắn của đợt này rồi!");
            } else if (canAfford) {
                lore.add("&#48FB6A➜ &fClick để Rút Ngắn Đạo Thương!");
            } else {
                lore.add("&#FF4D6D✘ &fBạn không đủ số dư!");
            }
        }

        ItemStack stack = ItemBuilder.of(enabled ? mat : Material.GRAY_DYE)
                .name(FormatUtils.comp(title))
                .lore(FormatUtils.compList(lore))
                .glow(canAfford)
                .hideAll()
                .build();

        return GuiItem.of(stack).onClick(e -> {
            if (plugin.getDaoThuongService().reduceWithCurrency(player, currency)) {
                open(player);
            }
        });
    }
}
