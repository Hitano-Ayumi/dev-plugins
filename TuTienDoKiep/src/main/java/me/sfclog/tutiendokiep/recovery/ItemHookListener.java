package me.sfclog.tutiendokiep.recovery;

import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.ItemsConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.utils.EffectUtils;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Branch B — Ready-to-use MMOItems hook listener driven by items.yml:
 * - cleansing_items (reduce Tam Ma)
 * - cooldown_items (reduce Dao Thuong cooldown)
 * - protection_items (activate single-use protection buff for next Do Kiep)
 */
public class ItemHookListener implements Listener {

    private final Main plugin;

    public ItemHookListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onRightClickItem(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (!plugin.getMMOItemsHook().isReady()) return;

        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) return;

        String mmoType = plugin.getMMOItemsHook().getTypeId(item);
        String mmoId = plugin.getMMOItemsHook().getItemId(item);
        if (mmoId == null) return;

        Player player = event.getPlayer();
        DoKiepProfile profile = plugin.getProfileManager().get(player.getUniqueId());

        // 1. Cleansing Item
        ItemsConfig.CleansingItemRule cleanRule = plugin.getItemsConfig().findCleansing(mmoType, mmoId);
        if (cleanRule != null) {
            event.setCancelled(true);
            if (profile.tamMa <= 0 && !cleanRule.allowWhenZero()) {
                plugin.getMessagesConfig().send(player, "recovery.tamma_already_zero");
                EffectUtils.play(plugin, player, "dokiep_deny");
                return;
            }
            if (!consumeOne(player, item)) return;
            int reduced = plugin.getTammaService().reduceTamMa(player, profile, cleanRule.reduceTamMa());
            EffectUtils.play(plugin, player, "thanh_tay_success",
                    "reduced", reduced,
                    "tamma", profile.tamMa);
            plugin.getMessagesConfig().send(player, "items.cleansing_used",
                    "item", cleanRule.displayName(),
                    "reduced", reduced,
                    "tamma", profile.tamMa);
            return;
        }

        // 2. Cooldown Reduction Item
        ItemsConfig.CooldownItemRule cdRule = plugin.getItemsConfig().findCooldown(mmoType, mmoId);
        if (cdRule != null) {
            event.setCancelled(true);
            if (!profile.isOnDaoThuong()) {
                plugin.getMessagesConfig().send(player, "recovery.no_dao_thuong");
                EffectUtils.play(plugin, player, "dokiep_deny");
                return;
            }
            if (!cdRule.bypassOnePerCycle() && profile.cooldownReducedThisCycle) {
                plugin.getMessagesConfig().send(player, "recovery.already_reduced_cycle");
                EffectUtils.play(plugin, player, "dokiep_deny");
                return;
            }
            if (!consumeOne(player, item)) return;
            long remain = profile.getRemainingDaoThuongSec();
            long cut = Math.round(remain * (cdRule.reducePercent() / 100.0)) + cdRule.flatReduceSeconds();
            long actual = plugin.getDaoThuongService().reduceCooldownSeconds(profile, Math.max(1L, cut));
            if (!cdRule.bypassOnePerCycle()) {
                profile.cooldownReducedThisCycle = true;
                plugin.getProfileManager().saveAsync(profile);
            }
            EffectUtils.play(plugin, player, "hoi_thuong_success",
                    "reduced", FormatUtils.formatDuration(actual),
                    "remain", FormatUtils.formatDuration(profile.getRemainingDaoThuongSec()));
            plugin.getMessagesConfig().send(player, "items.cooldown_used",
                    "item", cdRule.displayName(),
                    "reduced", FormatUtils.formatDuration(actual),
                    "remain", FormatUtils.formatDuration(profile.getRemainingDaoThuongSec()));
            return;
        }

        // 3. Protection Item
        ItemsConfig.ProtectionItemRule protRule = plugin.getItemsConfig().findProtection(mmoType, mmoId);
        if (protRule != null) {
            event.setCancelled(true);
            if (profile.activeProtectionId != null && !profile.activeProtectionId.isBlank()) {
                plugin.getMessagesConfig().send(player, "items.protection_already_active");
                EffectUtils.play(plugin, player, "dokiep_deny");
                return;
            }
            if (!consumeOne(player, item)) return;
            profile.activeProtectionId = protRule.id();
            plugin.getProfileManager().saveAsync(profile);
            EffectUtils.play(plugin, player, "item_protection_activate", "item", protRule.displayName());
            plugin.getMessagesConfig().send(player, "items.protection_activated", "item", protRule.displayName());
        }
    }

    private boolean consumeOne(Player player, ItemStack stack) {
        if (stack == null || stack.getAmount() <= 0) return false;
        if (stack.getAmount() == 1) {
            player.getInventory().setItemInMainHand(null);
        } else {
            stack.setAmount(stack.getAmount() - 1);
        }
        return true;
    }
}
