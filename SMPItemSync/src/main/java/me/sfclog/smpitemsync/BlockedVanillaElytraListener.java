package me.sfclog.smpitemsync;

import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BlockedVanillaElytraListener implements Listener {

    private static final String BYPASS_PERM = "smpitemsync.bypass.elytra";
    private static final long WARN_COOLDOWN_MS = 1500L;

    private final Main plugin;
    private final Map<UUID, Long> warnCooldowns = new ConcurrentHashMap<>();

    private boolean enabled;
    private boolean allWorlds;
    private final Set<String> protectedWorlds = new HashSet<>();
    private final Set<String> blockAllElytraWorlds = new HashSet<>();
    private String blockMessage;
    private String blockWarAllMessage;

    public BlockedVanillaElytraListener(Main plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        enabled = plugin.getConfig().getBoolean("BlockedVanillaElytra.Enabled", true);
        protectedWorlds.clear();
        allWorlds = false;

        List<String> cfgWorlds = plugin.getConfig().getStringList("BlockedVanillaElytra.Worlds");
        if (cfgWorlds.isEmpty()) {
            cfgWorlds = Arrays.asList("mapChinh", "biCanh");
        }
        for (String w : cfgWorlds) {
            if (w == null) continue;
            String trimmed = w.trim();
            if (trimmed.equals("*")) {
                allWorlds = true;
            } else if (!trimmed.isEmpty()) {
                protectedWorlds.add(trimmed.toLowerCase(Locale.ROOT));
            }
        }

        blockAllElytraWorlds.clear();
        List<String> cfgAllElytraWorlds = plugin.getConfig().getStringList("BlockedVanillaElytra.BlockAllElytraWorlds");
        if (cfgAllElytraWorlds.isEmpty() && !plugin.getConfig().contains("BlockedVanillaElytra.BlockAllElytraWorlds")) {
            cfgAllElytraWorlds = Arrays.asList("biCanh");
        }
        for (String w : cfgAllElytraWorlds) {
            if (w != null && !w.trim().isEmpty()) {
                blockAllElytraWorlds.add(w.trim().toLowerCase(Locale.ROOT));
            }
        }

        String prefix = plugin.getConfig().getString("Prefix", "&8(&#48FB6A&lᴛᴜ ᴛɪêɴ&8) &f");
        String msg = plugin.getConfig().getString(
            "Messages.BlockedVanillaElytra",
            "&cKhông thể dùng Cánh Cứng (Elytra Vanilla) tại thế giới này!"
        );
        blockMessage = BlockedConsumableListener.colorize(prefix + msg);
        String allMsg = plugin.getConfig().getString(
            "Messages.BlockedWarElytra",
            "&cKhông thể lượn Cánh (Elytra) tại khu vực Chiến Trường!"
        );
        blockWarAllMessage = BlockedConsumableListener.colorize(prefix + allMsg);

        plugin.getLogger().info(
            "BlockedVanillaElytra loaded: enabled=" + enabled +
            ", vanillaWorlds=" + (allWorlds ? "[*]" : protectedWorlds) +
            ", blockAllElytraWorlds=" + blockAllElytraWorlds
        );
    }

    public boolean isEnabled() {
        return enabled;
    }

    private boolean isProtectedWorld(World world) {
        if (world == null) return false;
        return allWorlds || protectedWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private boolean isBlockAllElytraWorld(World world) {
        if (world == null) return false;
        return blockAllElytraWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private boolean hasBypass(Player player) {
        return player != null && player.hasPermission(BYPASS_PERM);
    }

    private boolean isAnyElytra(ItemStack item) {
        return item != null && item.getType() == Material.ELYTRA;
    }

    private boolean isVanillaElytra(ItemStack item) {
        if (item == null || item.getType() != Material.ELYTRA) {
            return false;
        }
        return MMOItems.getType(item) == null;
    }

    private boolean isBlockedGlideChestplate(Player player) {
        ItemStack chest = player.getInventory().getChestplate();
        if (isBlockAllElytraWorld(player.getWorld())) {
            return isAnyElytra(chest);
        }
        return isProtectedWorld(player.getWorld()) && isVanillaElytra(chest);
    }

    private void warn(Player player, boolean allElytraMode) {
        if (player == null || !player.isOnline()) return;
        long now = System.currentTimeMillis();
        Long last = warnCooldowns.get(player.getUniqueId());
        if (last != null && (now - last) < WARN_COOLDOWN_MS) {
            return;
        }
        warnCooldowns.put(player.getUniqueId(), now);
        player.sendMessage(allElytraMode ? blockWarAllMessage : blockMessage);
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
    }

    // 1. Block starting Elytra glide (Vanilla in mapChinh; ALL Elytra including MMOItems in biCanh)
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onToggleGlide(EntityToggleGlideEvent event) {
        if (!enabled || !event.isGliding()) return;
        if (!(event.getEntity() instanceof Player player)) return;
        if (hasBypass(player)) return;

        boolean allMode = isBlockAllElytraWorld(player.getWorld());
        if (!allMode && !isProtectedWorld(player.getWorld())) return;

        if (isBlockedGlideChestplate(player)) {
            event.setCancelled(true);
            player.setGliding(false);
            warn(player, allMode);
        }
    }

    // 2. Stop gliding immediately if player enters a protected world already gliding
    @EventHandler(priority = EventPriority.LOWEST)
    public void onChangeWorld(PlayerChangedWorldEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (hasBypass(player)) return;

        boolean allMode = isBlockAllElytraWorld(player.getWorld());
        if (!allMode && !isProtectedWorld(player.getWorld())) return;

        if (player.isGliding() && isBlockedGlideChestplate(player)) {
            player.setGliding(false);
            warn(player, allMode);
        }
    }

    // 3. Safety check: if already gliding inside protected world, force stop
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMoveGliding(PlayerMoveEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (!player.isGliding()) return;
        if (hasBypass(player)) return;

        boolean allMode = isBlockAllElytraWorld(player.getWorld());
        if (!allMode && !isProtectedWorld(player.getWorld())) return;

        if (isBlockedGlideChestplate(player)) {
            player.setGliding(false);
            warn(player, allMode);
        }
    }

    // 4. Block right-clicking Vanilla Elytra to equip OR boosting with Firework Rocket while wearing blocked Elytra
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (hasBypass(player)) return;

        boolean allMode = isBlockAllElytraWorld(player.getWorld());
        boolean vanillaMode = isProtectedWorld(player.getWorld());
        if (!allMode && !vanillaMode) return;

        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) return;

        if (vanillaMode && isVanillaElytra(item)) {
            event.setCancelled(true);
            warn(player, false);
            return;
        }

        if (item.getType() == Material.FIREWORK_ROCKET && isBlockedGlideChestplate(player)) {
            event.setCancelled(true);
            player.setGliding(false);
            warn(player, allMode);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        warnCooldowns.remove(event.getPlayer().getUniqueId());
    }
}
