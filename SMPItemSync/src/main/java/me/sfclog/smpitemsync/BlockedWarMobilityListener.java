package me.sfclog.smpitemsync;

import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Blocks Minecraft 1.21.11 Spears (Lunge spam in no-hunger War maps) and Riptide Tridents in War worlds.
 */
public class BlockedWarMobilityListener implements Listener {

    private static final String BYPASS_PERM = "smpitemsync.bypass.mobility";
    private static final long WARN_COOLDOWN_MS = 1500L;
    private static final int LOCK_COOLDOWN_TICKS = 40;

    private final Main plugin;
    private final Map<UUID, Long> warnCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCombatDamageMs = new ConcurrentHashMap<>();

    private boolean enabled;
    private boolean allWorlds;
    private final Set<String> protectedWorlds = new HashSet<>();
    private boolean blockSpears;
    private boolean blockRiptideTrident;
    private String blockMessage;
    private BukkitTask lockTask;

    public BlockedWarMobilityListener(Main plugin) {
        this.plugin = plugin;
        reload();
        startCooldownLockTask();
    }

    public void reload() {
        enabled = plugin.getConfig().getBoolean("BlockedWarMobility.Enabled", true);
        blockSpears = plugin.getConfig().getBoolean("BlockedWarMobility.BlockSpears", true);
        blockRiptideTrident = plugin.getConfig().getBoolean("BlockedWarMobility.BlockRiptideTrident", true);

        protectedWorlds.clear();
        allWorlds = false;
        List<String> cfgWorlds = plugin.getConfig().getStringList("BlockedWarMobility.Worlds");
        if (cfgWorlds.isEmpty() && !plugin.getConfig().contains("BlockedWarMobility.Worlds")) {
            cfgWorlds = Arrays.asList("biCanh");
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

        String prefix = plugin.getConfig().getString("Prefix", "&8(&#48FB6A&lᴛᴜ ᴛɪêɴ&8) &f");
        String msg = plugin.getConfig().getString(
            "Messages.BlockedWarMobility",
            "&cKhông thể sử dụng Cây Giáo (Lunge) hoặc Đinh Ba Riptide để lướt tại khu War!"
        );
        blockMessage = BlockedConsumableListener.colorize(prefix + msg);

        plugin.getLogger().info(
            "BlockedWarMobility loaded: enabled=" + enabled +
            ", worlds=" + (allWorlds ? "[*]" : protectedWorlds) +
            ", blockSpears=" + blockSpears + ", blockRiptide=" + blockRiptideTrident
        );
    }

    public void shutdown() {
        if (lockTask != null) {
            lockTask.cancel();
            lockTask = null;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    private void startCooldownLockTask() {
        if (lockTask != null) lockTask.cancel();
        lockTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!enabled) return;
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!isProtectedWorld(p.getWorld()) || hasBypass(p)) continue;
                applyLockIfHoldingBlocked(p, p.getInventory().getItemInMainHand());
                applyLockIfHoldingBlocked(p, p.getInventory().getItemInOffHand());
            }
        }, 10L, 10L);
    }

    private boolean isProtectedWorld(World world) {
        if (world == null) return false;
        return allWorlds || protectedWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private boolean hasBypass(Player player) {
        return player != null && player.hasPermission(BYPASS_PERM);
    }

    private boolean isSpearMaterial(Material mat) {
        if (mat == null) return false;
        return mat.name().endsWith("_SPEAR");
    }

    private boolean isBlockedSpearOrLunge(ItemStack item) {
        if (!blockSpears || item == null || item.getType().isAir()) return false;
        // Block all 1.21.11 Vanilla Spears (*_SPEAR) and any non-MMO item carrying LUNGE
        if (isSpearMaterial(item.getType())) {
            return MMOItems.getType(item) == null;
        }
        try {
            if (item.getEnchantmentLevel(Enchantment.LUNGE) > 0 && MMOItems.getType(item) == null) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean isBlockedRiptide(ItemStack item) {
        if (!blockRiptideTrident || item == null || item.getType() != Material.TRIDENT) return false;
        return item.getEnchantmentLevel(Enchantment.RIPTIDE) > 0;
    }

    private boolean isBlockedMobilityItem(ItemStack item) {
        return isBlockedSpearOrLunge(item) || isBlockedRiptide(item);
    }

    private void applyLockIfHoldingBlocked(Player player, ItemStack item) {
        if (isBlockedMobilityItem(item)) {
            player.setCooldown(item.getType(), LOCK_COOLDOWN_TICKS);
        }
    }

    private void clearMobilityCooldowns(Player player) {
        for (Material m : Material.values()) {
            if (m.name().endsWith("_SPEAR") || m == Material.TRIDENT) {
                if (player.getCooldown(m) > 0) {
                    player.setCooldown(m, 0);
                }
            }
        }
    }

    private void warn(Player player) {
        if (player == null || !player.isOnline()) return;
        long now = System.currentTimeMillis();
        Long last = warnCooldowns.get(player.getUniqueId());
        if (last != null && (now - last) < WARN_COOLDOWN_MS) return;
        warnCooldowns.put(player.getUniqueId(), now);
        player.sendMessage(blockMessage);
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (!isProtectedWorld(player.getWorld()) || hasBypass(player)) return;

        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) {
            item = player.getInventory().getItemInMainHand();
        }
        if (isBlockedMobilityItem(item)) {
            event.setCancelled(true);
            player.setCooldown(item.getType(), LOCK_COOLDOWN_TICKS);
            warn(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onItemHeld(PlayerItemHeldEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (!isProtectedWorld(player.getWorld()) || hasBypass(player)) return;
        ItemStack next = player.getInventory().getItem(event.getNewSlot());
        applyLockIfHoldingBlocked(player, next);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (!isProtectedWorld(player.getWorld()) || hasBypass(player)) return;
        applyLockIfHoldingBlocked(player, event.getMainHandItem());
        applyLockIfHoldingBlocked(player, event.getOffHandItem());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (isProtectedWorld(player.getWorld()) && !hasBypass(player)) {
            applyLockIfHoldingBlocked(player, player.getInventory().getItemInMainHand());
            applyLockIfHoldingBlocked(player, player.getInventory().getItemInOffHand());
        } else {
            // Left War world -> remove lock immediately so Spear/Trident works normally in SMP
            clearMobilityCooldowns(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerDamaged(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p) {
            lastCombatDamageMs.put(p.getUniqueId(), System.currentTimeMillis());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (!isProtectedWorld(player.getWorld()) || hasBypass(player)) return;

        ItemStack main = player.getInventory().getItemInMainHand();
        ItemStack off = player.getInventory().getItemInOffHand();
        if (!isBlockedMobilityItem(main) && !isBlockedMobilityItem(off)) return;

        // Do not interfere with real combat knockback
        long lastDmg = lastCombatDamageMs.getOrDefault(player.getUniqueId(), 0L);
        if (System.currentTimeMillis() - lastDmg < 250L) return;

        // Cancel Spear Lunge / Riptide velocity boost
        event.setCancelled(true);
        applyLockIfHoldingBlocked(player, main);
        applyLockIfHoldingBlocked(player, off);
        warn(player);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onRiptide(PlayerRiptideEvent event) {
        if (!enabled || !blockRiptideTrident) return;
        Player player = event.getPlayer();
        if (!isProtectedWorld(player.getWorld()) || hasBypass(player)) return;
        if (isBlockedRiptide(event.getItem())) {
            player.setCooldown(Material.TRIDENT, LOCK_COOLDOWN_TICKS);
            player.setVelocity(new Vector(0, 0, 0));
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) player.setVelocity(new Vector(0, 0, 0));
            });
            warn(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uid = event.getPlayer().getUniqueId();
        warnCooldowns.remove(uid);
        lastCombatDamageMs.remove(uid);
    }
}
