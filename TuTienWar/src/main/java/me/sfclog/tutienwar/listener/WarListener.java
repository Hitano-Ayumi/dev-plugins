package me.sfclog.tutienwar.listener;

import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.gui.WarGui;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.InventoryHolder;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class WarListener implements Listener {

    private final Main plugin;
    private final Map<UUID, Long> projectileWarnCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, Long> flyWarnCooldown = new ConcurrentHashMap<>();

    public WarListener(Main plugin) {
        this.plugin = plugin;
    }

    public void startNoFlyTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::enforceNoFlyAll, 20L, 20L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) plugin.getOverlordBuffManager().applyIfEligible(p);
        }, 15L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) plugin.getOverlordBuffManager().applyIfEligible(p);
        }, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        projectileWarnCooldown.remove(p.getUniqueId());
        flyWarnCooldown.remove(p.getUniqueId());
        plugin.getOverlordBuffManager().removeBuffs(p);
        plugin.getWarManager().hideBossBars(p);
        plugin.getLinhMachManager().handleQuit(p);
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent e) {
        InventoryHolder h = e.getInventory().getHolder();
        if (h instanceof WarGui wg) {
            wg.handleClick(e);
        }
    }

    @EventHandler
    public void onGuiDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof WarGui) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        String blockedRegion = findBlockedProjectileRegion(p);
        if (blockedRegion == null) return;

        e.setCancelled(true);
        e.setConsumeItem(false);
        p.updateInventory();
        warnProjectileBlocked(p, blockedRegion);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player p)) return;
        String blockedRegion = findBlockedProjectileRegion(p);
        if (blockedRegion == null) return;

        e.setCancelled(true);
        warnProjectileBlocked(p, blockedRegion);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent e) {
        if (!e.isFlying()) return;
        Player p = e.getPlayer();
        String blockedRegion = findBlockedFlyRegion(p);
        if (blockedRegion == null) return;

        e.setCancelled(true);
        p.setFlying(false);
        p.setAllowFlight(false);
        warnFlyBlocked(p, blockedRegion);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (e.getDamager() instanceof Player p) attacker = p;
        else if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) attacker = p;
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) return;

        // Also block any projectile/damage originating from a NoProjectileRegion (extra safety layer)
        String shooterSafe = findBlockedProjectileRegion(attacker);
        if (shooterSafe != null && e.getDamager() instanceof Projectile) {
            e.setCancelled(true);
            warnProjectileBlocked(attacker, shooterSafe);
            return;
        }

        boolean blockAlways = plugin.getConfig().getBoolean("PvP.BlockFriendlyFireAlways", true);
        if ((blockAlways || plugin.getWarManager().isPlayerInActiveWar(victim))
                && plugin.getTuTienBridge().isSameGuild(attacker, victim)) {
            e.setCancelled(true);
            plugin.getLang().send(attacker, "Common.FriendlyFireBlocked");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        boolean inWar = plugin.getWarManager().isPlayerInActiveWar(victim);

        if (inWar && plugin.getConfig().getBoolean("PvP.KeepInventoryInWar", true)) {
            e.setKeepInventory(true);
            e.getDrops().clear();
            e.setKeepLevel(true);
            e.setDroppedExp(0);
            plugin.getLang().send(victim, "Common.KeepInvSaved");
        }

        Player killer = victim.getKiller();
        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId())) {
            boolean isBowKill = false;
            if (victim.getLastDamageCause() instanceof EntityDamageByEntityEvent dbe
                    && dbe.getDamager() instanceof AbstractArrow) {
                isBowKill = true;
            }
            if (!isBowKill) {
                Material main = killer.getInventory().getItemInMainHand().getType();
                Material off = killer.getInventory().getItemInOffHand().getType();
                if (main == Material.BOW || main == Material.CROSSBOW
                        || off == Material.BOW || off == Material.CROSSBOW) {
                    isBowKill = true;
                }
            }
            plugin.getWarManager().handleKill(killer, victim, isBowKill);
            plugin.getLinhMachManager().handleKill(killer, victim);
        }
    }

    private void enforceNoFlyAll() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isFlying() && !p.getAllowFlight()) continue;
            String blockedRegion = findBlockedFlyRegion(p);
            if (blockedRegion == null) continue;
            boolean wasFlying = p.isFlying();
            p.setFlying(false);
            p.setAllowFlight(false);
            if (wasFlying) {
                warnFlyBlocked(p, blockedRegion);
            }
        }
    }

    private String findBlockedProjectileRegion(Player p) {
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return null;
        if (p.hasPermission("tutienwar.bypass.safezone")) return null;

        List<String> regions = plugin.getConfig().getStringList("PvP.NoProjectileRegions");
        if (regions.isEmpty()) return null;

        List<String> worlds = plugin.getConfig().getStringList("PvP.NoProjectileWorlds");
        if (!worlds.isEmpty() && worlds.stream().noneMatch(w -> w.equalsIgnoreCase(p.getWorld().getName()))) {
            return null;
        }

        return matchRegion(p, regions);
    }

    private String findBlockedFlyRegion(Player p) {
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return null;
        if (p.hasPermission("tutienwar.bypass.fly")) return null;

        List<String> regions = plugin.getConfig().getStringList("PvP.NoFlyRegions");
        if (!regions.isEmpty()) {
            List<String> worlds = plugin.getConfig().getStringList("PvP.NoFlyWorlds");
            boolean worldOk = worlds.isEmpty() || worlds.stream().anyMatch(w -> w.equalsIgnoreCase(p.getWorld().getName()));
            if (worldOk) {
                String hit = matchRegion(p, regions);
                if (hit != null) return hit;
            }
        }

        if (plugin.getConfig().getBoolean("PvP.NoFlyInActiveWar", true)
                && plugin.getWarManager().isPlayerInActiveWar(p)) {
            return p.getWorld().getName();
        }
        return null;
    }

    private String matchRegion(Player p, List<String> configuredRegions) {
        if (!plugin.getWorldGuardHook().isReady()) return null;
        List<String> standing = plugin.getWorldGuardHook().getRegionNamesAt(p.getLocation());
        if (standing.isEmpty()) return null;
        for (String target : configuredRegions) {
            if (target == null || target.isBlank()) continue;
            for (String cur : standing) {
                if (cur.equalsIgnoreCase(target.trim())) {
                    return cur;
                }
            }
        }
        return null;
    }

    private void warnProjectileBlocked(Player p, String region) {
        long now = System.currentTimeMillis();
        Long last = projectileWarnCooldown.get(p.getUniqueId());
        if (last != null && now - last < 1500L) return;
        projectileWarnCooldown.put(p.getUniqueId(), now);
        plugin.getLang().send(p, "Common.NoProjectileBlocked", "region", region);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
    }

    private void warnFlyBlocked(Player p, String region) {
        long now = System.currentTimeMillis();
        Long last = flyWarnCooldown.get(p.getUniqueId());
        if (last != null && now - last < 2000L) return;
        flyWarnCooldown.put(p.getUniqueId(), now);
        plugin.getLang().send(p, "Common.NoFlyBlocked", "region", region);
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
    }
}
