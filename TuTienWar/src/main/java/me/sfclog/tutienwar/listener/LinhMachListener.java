package me.sfclog.tutienwar.listener;

import dev.geco.gsit.api.event.EntityStopSitEvent;
import dev.geco.gsit.api.event.PreEntitySitEvent;
import dev.geco.gsit.api.event.PreEntityStopSitEvent;
import dev.geco.gsit.model.StopReason;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.hook.LinhMachHooks;
import me.sfclog.tutienwar.manager.LinhMachManager;
import me.sfclog.tutienwar.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.WindCharge;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffectType;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles all Mode 4 (Linh Mạch Giáng Thế) mechanics & War Map PvP Item Cooldowns:
 * - /tuluyen bypass inside active Linh Mạch (outside remains blocked by WG)
 * - Hold Shift 2s to auto-sit via GSitAPI
 * - Block Invisibility & Vanish from sitting / force unseat immediately
 * - Pure physical melee-only unseat + sit cooldown (ignores bows, rods, wind charges, MMOItems/MythicLib skills)
 * - Block Fishing Rod pulling sitting players inside Linh Mạch
 * - Disable /pvp & /pvptoggle in War Worlds + override PvPToggle blocks inside active Linh Mạch
 * - Configurable War Map Item Cooldowns (ENDER_PEARL: 15s default, WIND_CHARGE / CHORUS_FRUIT / ENCHANTED_GOLDEN_APPLE optional)
 * - Block Ender Pearl teleporting across SafeZone <-> WarZone boundary
 */
public class LinhMachListener implements Listener {

    private final Main plugin;
    // playerUuid -> continuous sneak ticks inside active Linh Mạch
    private final Map<UUID, Integer> shiftHoldTicks = new ConcurrentHashMap<>();
    // playerUuid -> grace lock epoch ms preventing held-Shift from immediately dismounting GSit seat
    private final Map<UUID, Long> shiftSitGraceUntil = new ConcurrentHashMap<>();
    // playerUuid -> epoch ms when shift-to-sit was triggered (prevents premature unlock within first 250ms)
    private final Map<UUID, Long> shiftSitStartedAt = new ConcurrentHashMap<>();
    // playerUuid -> epoch ms until which a teleport into BlockBackToWorlds is treated as /back and blocked
    private final Map<UUID, Long> recentBackCommandUntil = new ConcurrentHashMap<>();
    // "playerUuid:MATERIAL" -> cooldown end epoch ms
    private final Map<String, Long> itemCooldowns = new ConcurrentHashMap<>();
    // playerUuid -> last warning epoch ms
    private final Map<UUID, Long> warnThrottle = new ConcurrentHashMap<>();

    public LinhMachListener(Main plugin) {
        this.plugin = plugin;
    }

    public void startShiftTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickShiftToSit, 2L, 2L);
    }

    // ==================== 1. SHIFT-TO-SIT (2s HOLD) ====================

    private void tickShiftToSit() {
        LinhMachManager lm = plugin.getLinhMachManager();
        if (!lm.isActive()) {
            if (!shiftHoldTicks.isEmpty()) shiftHoldTicks.clear();
            return;
        }
        double reqSec = plugin.getConfig().getDouble("LinhMach.ShiftToSitSeconds", 2.0);
        if (reqSec <= 0.0) return;
        int reqTicks = Math.max(4, (int) Math.round(reqSec * 20.0));
        LinhMachHooks hooks = plugin.getLinhMachHooks();

        for (Player p : plugin.getLang().getAudience()) {
            UUID uid = p.getUniqueId();
            if (!p.isOnline() || p.isDead() || !p.isSneaking()
                    || hooks.isSitting(p)
                    || !lm.isInsideActiveSpot(p)) {
                shiftHoldTicks.remove(uid);
                continue;
            }

            // Check invisibility / vanish
            if (hooks.isInvisibleOrVanished(p)) {
                shiftHoldTicks.remove(uid);
                warnOnce(p, "&#FF4D6D✘ Không thể vận công ngồi tu luyện khi đang tàng hình / Vanish!");
                continue;
            }

            // Check melee-unseat sit cooldown
            long cdMs = lm.getSitCooldownRemainingMs(p);
            if (cdMs > 0) {
                shiftHoldTicks.remove(uid);
                double rem = Math.ceil(cdMs / 100.0) / 10.0;
                p.sendActionBar(TextUtil.comp("&#FF4D6D⏳ Vừa bị phá tọa thiền! Chờ &e" + rem + "s &fđể ngồi lại!"));
                continue;
            }

            // Validate solid ground, not flying, not in liquid
            if (!canSafelySitHere(p)) {
                shiftHoldTicks.remove(uid);
                continue;
            }

            int ticks = shiftHoldTicks.merge(uid, 2, Integer::sum);
            if (ticks >= reqTicks) {
                shiftHoldTicks.remove(uid);
                // Lock Shift-dismount briefly until player lifts finger off Shift (max 3s cap)
                long now = System.currentTimeMillis();
                shiftSitStartedAt.put(uid, now);
                shiftSitGraceUntil.put(uid, now + 3000L);
                if (!attemptSit(p, true)) {
                    shiftSitStartedAt.remove(uid);
                    shiftSitGraceUntil.remove(uid);
                }
            } else {
                String bar = LinhMachManager.buildProgressBar(ticks, reqTicks, 10, "&#48FB6A");
                String curSec = String.format(Locale.US, "%.1f", ticks / 20.0);
                String maxSec = String.format(Locale.US, "%.1f", reqTicks / 20.0);
                p.sendActionBar(TextUtil.comp("&#48FB6A✦ Đang vận công tọa thiền " + bar + " &f" + curSec + "/" + maxSec + "s"));
            }
        }
    }

    // ==================== 2. /TULUYEN BYPASS & /PVP BLOCK ====================

    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        String msg = e.getMessage().trim();
        if (!msg.startsWith("/")) return;
        String baseCmd = msg.substring(1).split("\\s+")[0].toLowerCase(Locale.ROOT);
        int colon = baseCmd.indexOf(':');
        String stripped = colon >= 0 ? baseCmd.substring(colon + 1) : baseCmd;

        // A. Allow /tuluyen ONLY when standing inside an active Linh Mạch (bypasses WG biCanh/__global__ blocked-cmds)
        if (stripped.equals("tuluyen")) {
            LinhMachManager lm = plugin.getLinhMachManager();
            if (lm.isActive() && plugin.getLang().isAllowedParticipant(p) && lm.isInsideActiveSpot(p)) {
                e.setCancelled(true);
                attemptSit(p, false);
            }
            return;
        }

        // C. Track /back command so teleporting back into restricted War worlds (e.g. biCanh) is hard-blocked
        if (stripped.equals("back")
                && plugin.getConfig().getBoolean("PvP.BlockBackToWarWorlds", true)
                && !p.hasPermission("tutienwar.admin")) {
            recentBackCommandUntil.put(p.getUniqueId(), System.currentTimeMillis() + 4500L);
            return;
        } else {
            // Any other command (e.g. /warp war, /tmwar) clears pending /back tracking immediately
            recentBackCommandUntil.remove(p.getUniqueId());
        }

        // B. Block /pvp & /pvptoggle inside War Worlds or Active Linh Mạch
        if ((stripped.equals("pvp") || stripped.equals("pvptoggle"))
                && plugin.getConfig().getBoolean("PvP.BlockPvPToggleCommands", true)
                && !p.hasPermission("tutienwar.admin")) {
            if (isInWarOrLinhMachWorld(p)) {
                e.setCancelled(true);
                plugin.getLang().send(p, "LinhMach.PvPToggleBlocked");
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            }
        }
    }

    private boolean attemptSit(Player p, boolean fromShift) {
        LinhMachHooks hooks = plugin.getLinhMachHooks();
        LinhMachManager lm = plugin.getLinhMachManager();
        if (!hooks.isGsitReady()) {
            p.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#FF8FA3✘ &fGSit chưa sẵn sàng trên server!"));
            return false;
        }
        if (hooks.isSitting(p)) {
            p.sendActionBar(TextUtil.comp("&#48FB6A✦ Bạn đang ngồi tọa thiền hấp thụ Linh Khí!"));
            return true;
        }
        if (hooks.isInvisibleOrVanished(p)) {
            plugin.getLang().send(p, "LinhMach.CannotSitInvisible");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        long cdMs = lm.getSitCooldownRemainingMs(p);
        if (cdMs > 0) {
            long sec = Math.max(1L, (long) Math.ceil(cdMs / 1000.0));
            plugin.getLang().send(p, "LinhMach.SitOnCooldown", "sec", sec);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (!canSafelySitHere(p)) {
            plugin.getLang().send(p, "LinhMach.CannotSitUnsafe");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return false;
        }
        if (hooks.isPvPDisabledInWorld(p) && plugin.getConfig().getBoolean("LinhMach.ForceEnablePvPToggle", true)) {
            hooks.forceEnablePvP(p);
        }

        Block support = findSupportBlock(p);
        if (support == null) {
            plugin.getLang().send(p, "LinhMach.CannotSitUnsafe");
            return false;
        }
        if (hooks.createSeat(p, support)) {
            p.sendActionBar(TextUtil.comp(fromShift
                    ? "&#48FB6A✦ Đã ngồi tọa thiền! &e(Thả phím Shift để giữ tư thế)"
                    : "&#48FB6A✦ Bắt đầu tọa thiền hấp thụ Linh Mạch!"));
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.7f, 1.25f);
            return true;
        }
        return false;
    }

    private boolean isInShiftSitGrace(Player p) {
        if (p == null) return false;
        Long until = shiftSitGraceUntil.get(p.getUniqueId());
        if (until == null) return false;
        if (System.currentTimeMillis() >= until) {
            shiftSitGraceUntil.remove(p.getUniqueId());
            return false;
        }
        return true;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreStopSitGrace(PreEntityStopSitEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getReason() == StopReason.GET_UP && isInShiftSitGrace(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDismountGrace(EntityDismountEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (isInShiftSitGrace(p) && plugin.getLinhMachHooks().isSitting(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerInput(PlayerInputEvent e) {
        Player p = e.getPlayer();
        UUID uid = p.getUniqueId();
        if (!e.getInput().isSneak() && shiftSitGraceUntil.containsKey(uid)) {
            long started = shiftSitStartedAt.getOrDefault(uid, 0L);
            if (System.currentTimeMillis() - started >= 250L) {
                // Player genuinely released Shift -> unlock immediately so pressing Shift again later stands up cleanly
                shiftSitGraceUntil.remove(uid);
                shiftSitStartedAt.remove(uid);
            }
        }
    }

    private boolean canSafelySitHere(Player p) {
        if (p.isFlying() || p.isGliding() || p.isSwimming() || p.isInWater() || p.isInsideVehicle()) return false;
        Material feet = p.getLocation().getBlock().getType();
        if (feet == Material.WATER || feet == Material.LAVA) return false;
        return findSupportBlock(p) != null;
    }

    private Block findSupportBlock(Player p) {
        Block below = p.getLocation().clone().add(0.0, -0.25, 0.0).getBlock();
        if (below.getType().isSolid() && !below.isLiquid()) return below;
        Block belowFull = p.getLocation().clone().add(0.0, -1.0, 0.0).getBlock();
        if (belowFull.getType().isSolid() && !belowFull.isLiquid()) return belowFull;
        return null;
    }

    // ==================== 3. BLOCK INVISIBILITY / COOLDOWN ON GSIT ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPreSit(PreEntitySitEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        LinhMachManager lm = plugin.getLinhMachManager();
        if (!lm.isActive() || !lm.isInsideActiveSpot(p)) return;

        if (plugin.getLinhMachHooks().isInvisibleOrVanished(p)) {
            e.setCancelled(true);
            plugin.getLang().send(p, "LinhMach.CannotSitInvisible");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
            return;
        }
        long cdMs = lm.getSitCooldownRemainingMs(p);
        if (cdMs > 0) {
            e.setCancelled(true);
            long sec = Math.max(1L, (long) Math.ceil(cdMs / 1000.0));
            plugin.getLang().send(p, "LinhMach.SitOnCooldown", "sec", sec);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.0f);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onStopSit(EntityStopSitEvent e) {
        if (e.getEntity() instanceof Player p) {
            plugin.getLinhMachManager().resetSitProgress(p.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionEffect(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getModifiedType() == null || !e.getModifiedType().equals(PotionEffectType.INVISIBILITY)) return;
        if (e.getAction() != EntityPotionEffectEvent.Action.ADDED
                && e.getAction() != EntityPotionEffectEvent.Action.CHANGED) return;

        LinhMachManager lm = plugin.getLinhMachManager();
        if (!lm.isActive() || !lm.isInsideActiveSpot(p)) return;
        if (!plugin.getLinhMachHooks().isSitting(p)) return;

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && plugin.getLinhMachHooks().isSitting(p)) {
                plugin.getLinhMachHooks().unseat(p);
                lm.resetSitProgress(p.getUniqueId());
                plugin.getLang().send(p, "LinhMach.InvisibilityUnseated");
                p.sendActionBar(TextUtil.comp("&#FF4D6D✘ Đã kích hoạt Tàng Hình — buộc đứng dậy khỏi Linh Mạch!"));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
            }
        });
    }

    // ==================== 4. PVPTOGGLE OVERRIDE & PURE MELEE UNSEAT ====================

    /**
     * Override PvPToggle cancellation inside active Linh Mạch (never overrides safezones or same-guild friendly fire).
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDamagePvPToggleOverride(EntityDamageByEntityEvent e) {
        if (!e.isCancelled()) return;
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = resolvePlayerAttacker(e);
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) return;

        LinhMachManager lm = plugin.getLinhMachManager();
        if (!lm.isActive()) return;
        if (!lm.isInsideActiveSpot(victim) && !lm.isWithinDefenderRadius(victim.getLocation())) return;

        // Never override safezone or friendly fire
        if (isInNoProjectileRegion(victim.getLocation()) || isInNoProjectileRegion(attacker.getLocation())) return;
        if (plugin.getConfig().getBoolean("PvP.BlockFriendlyFireAlways", true)
                && plugin.getTuTienBridge().isSameGuild(attacker, victim)) {
            return;
        }

        if (plugin.getLinhMachHooks().isBlockedByPvPToggle(attacker, victim)) {
            e.setCancelled(false);
        }
    }

    /**
     * Enhanced Option B: ONLY pure direct physical melee attacks unseat sitting players in Linh Mạch.
     * Bows, crossbows, tridents, snowballs, eggs, splash potions, wind charges, and MMOItems/MythicLib skills DO NOT unseat.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMeleeHitSitter(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        LinhMachManager lm = plugin.getLinhMachManager();
        if (!lm.isActive() || !lm.isInsideActiveSpot(victim)) return;

        LinhMachHooks hooks = plugin.getLinhMachHooks();
        if (!hooks.isSitting(victim)) return;

        // Must be direct Player entity damager (rules out all projectiles, area clouds, potions, wind charges, etc.)
        if (!(e.getDamager() instanceof Player attacker)) return;
        if (attacker.getUniqueId().equals(victim.getUniqueId())) return;

        // Same-guild friendly fire does not unseat
        if (plugin.getConfig().getBoolean("PvP.BlockFriendlyFireAlways", true)
                && plugin.getTuTienBridge().isSameGuild(attacker, victim)) {
            return;
        }

        // Must be pure ENTITY_ATTACK with positive damage
        if (e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (e.getFinalDamage() <= 0.0) return;

        // Must be within melee reach (<= 6.5 blocks default)
        double maxDist = plugin.getConfig().getDouble("LinhMach.MeleeUnseatMaxDistance", 6.5);
        if (!attacker.getWorld().equals(victim.getWorld())
                || attacker.getLocation().distanceSquared(victim.getLocation()) > (maxDist * maxDist)) {
            return;
        }

        // Must NOT be an MMOItems / MythicLib skill, magic, projectile, minion, or DOT attack
        if (hooks.isSkillOrMagicDamage(e)) return;

        // All pure melee criteria passed -> clear any shift grace and immediately unseat + apply sit cooldown!
        shiftSitGraceUntil.remove(victim.getUniqueId());
        shiftSitStartedAt.remove(victim.getUniqueId());
        if (hooks.unseat(victim)) {
            lm.onMeleeUnseated(victim, attacker);
        }
    }

    // ==================== 5. BLOCK FISHING ROD PULLING SITTERS ====================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerFish(PlayerFishEvent e) {
        if (!(e.getCaught() instanceof Player caught)) return;
        LinhMachManager lm = plugin.getLinhMachManager();
        if (!lm.isActive()) return;
        if (lm.isInsideActiveSpot(caught) && plugin.getLinhMachHooks().isSitting(caught)) {
            e.setCancelled(true);
            e.getHook().remove();
            warnOnce(e.getPlayer(), "&#FF4D6D✘ Không thể dùng cần câu kéo người đang tọa thiền trong Linh Mạch!");
        }
    }

    // ==================== 6. WAR MAP ITEM COOLDOWNS & SAFE-ZONE PEARL GUARD ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractCooldownItem(PlayerInteractEvent e) {
        Action act = e.getAction();
        if (act != Action.RIGHT_CLICK_AIR && act != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        if (item == null || item.getType().isAir()) return;

        Player p = e.getPlayer();
        if (shouldBypassCooldown(p) || !isInItemCooldownWorld(p)) return;
        Material mat = item.getType();
        int cdSec = getConfiguredItemCooldown(mat);
        if (cdSec <= 0) return;

        long remMs = getItemCooldownRemainingMs(p, mat);
        if (remMs > 0) {
            e.setCancelled(true);
            notifyItemCooldown(p, mat, remMs);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onProjectileLaunchCooldown(ProjectileLaunchEvent e) {
        if (!(e.getEntity().getShooter() instanceof Player p)) return;
        if (shouldBypassCooldown(p) || !isInItemCooldownWorld(p)) return;

        Material mat = null;
        if (e.getEntity() instanceof EnderPearl) mat = Material.ENDER_PEARL;
        else if (e.getEntity() instanceof WindCharge) mat = Material.WIND_CHARGE;
        if (mat == null) return;

        int cdSec = getConfiguredItemCooldown(mat);
        if (cdSec <= 0) return;

        long remMs = getItemCooldownRemainingMs(p, mat);
        if (remMs > 0) {
            e.setCancelled(true);
            notifyItemCooldown(p, mat, remMs);
            return;
        }
        applyItemCooldown(p, mat, cdSec);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onItemConsumeCooldown(PlayerItemConsumeEvent e) {
        Player p = e.getPlayer();
        if (shouldBypassCooldown(p) || !isInItemCooldownWorld(p)) return;
        Material mat = e.getItem().getType();
        int cdSec = getConfiguredItemCooldown(mat);
        if (cdSec <= 0) return;

        long remMs = getItemCooldownRemainingMs(p, mat);
        if (remMs > 0) {
            e.setCancelled(true);
            notifyItemCooldown(p, mat, remMs);
            return;
        }
        applyItemCooldown(p, mat, cdSec);
    }

    /**
     * Block /back teleports returning into War worlds (e.g. biCanh) even if an older death/last position was stored in HuskHomes DB.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBackTeleportToWar(PlayerTeleportEvent e) {
        if (!plugin.getConfig().getBoolean("PvP.BlockBackToWarWorlds", true)) return;
        Player p = e.getPlayer();
        if (p.hasPermission("tutienwar.admin")) return;
        Long until = recentBackCommandUntil.get(p.getUniqueId());
        if (until == null) return;
        long now = System.currentTimeMillis();
        if (now > until) {
            recentBackCommandUntil.remove(p.getUniqueId());
            return;
        }
        if (e.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN
                && e.getCause() != PlayerTeleportEvent.TeleportCause.COMMAND) {
            return;
        }
        Location to = e.getTo();
        if (to == null || to.getWorld() == null) return;
        List<String> blockedWorlds = plugin.getConfig().getStringList("PvP.BlockBackToWorlds");
        if (blockedWorlds.isEmpty()) {
            blockedWorlds = List.of(plugin.getConfig().getString("LinhMach.World", "biCanh"));
        }
        String destWorld = to.getWorld().getName();
        boolean isBlockedDest = blockedWorlds.stream().anyMatch(w -> w != null && w.equalsIgnoreCase(destWorld));
        if (isBlockedDest) {
            e.setCancelled(true);
            recentBackCommandUntil.remove(p.getUniqueId());
            plugin.getLang().send(p, "LinhMach.BackToWarBlocked", "world", destWorld);
            p.sendActionBar(TextUtil.comp("&#FF4D6D✘ Cấm dùng /back quay lại khu War (&e" + destWorld + "&#FF4D6D)!"));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 1.0f);
        }
    }

    /**
     * Block Ender Pearl teleporting across SafeZone (spawn/safe) <-> WarZone boundary.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnderPearlTeleport(PlayerTeleportEvent e) {
        if (e.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL) return;
        if (!plugin.getConfig().getBoolean("PvP.BlockPearlAcrossSafeZone", true)) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        if (p.hasPermission("tutienwar.bypass.safezone")) return;

        Location from = e.getFrom();
        if (e.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN
                && e.getCause() != PlayerTeleportEvent.TeleportCause.COMMAND) {
            return;
        }
        Location to = e.getTo();
        if (to == null || from.getWorld() == null || to.getWorld() == null) return;

        List<String> worlds = plugin.getConfig().getStringList("PvP.NoProjectileWorlds");
        boolean worldOk = worlds.isEmpty() || worlds.stream().anyMatch(w -> w.equalsIgnoreCase(from.getWorld().getName()));
        if (!worldOk) return;

        boolean fromSafe = isInNoProjectileRegion(from);
        boolean toSafe = isInNoProjectileRegion(to);
        if (fromSafe != toSafe) {
            e.setCancelled(true);
            plugin.getLang().send(p, "LinhMach.PearlSafeZoneBlocked");
            p.sendActionBar(TextUtil.comp("&#FF4D6D✘ Cấm ném Ngọc Ender qua lại giữa Khu An Toàn và Khu War!"));
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 1.0f);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        UUID uid = e.getPlayer().getUniqueId();
        shiftHoldTicks.remove(uid);
        shiftSitGraceUntil.remove(uid);
        shiftSitStartedAt.remove(uid);
        recentBackCommandUntil.remove(uid);
        warnThrottle.remove(uid);
        String prefix = uid + ":";
        itemCooldowns.keySet().removeIf(k -> k.startsWith(prefix));
    }

    // ==================== HELPERS ====================

    private Player resolvePlayerAttacker(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player p) return p;
        if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) return p;
        return null;
    }

    private boolean isInWarOrLinhMachWorld(Player p) {
        String world = p.getWorld().getName();
        String lmWorld = plugin.getConfig().getString("LinhMach.World", "biCanh");
        if (world.equalsIgnoreCase(lmWorld)) return true;
        List<String> warWorlds = plugin.getConfig().getStringList("PvP.WarWorlds");
        for (String w : warWorlds) {
            if (w != null && w.equalsIgnoreCase(world)) return true;
        }
        return plugin.getLinhMachManager().isPlayerInActiveWorld(p);
    }

    private boolean isInItemCooldownWorld(Player p) {
        List<String> worlds = plugin.getConfig().getStringList("PvP.ItemCooldownWorlds");
        if (worlds.isEmpty()) return p.getWorld().getName().equalsIgnoreCase(plugin.getConfig().getString("LinhMach.World", "biCanh"));
        for (String w : worlds) {
            if (w != null && w.equalsIgnoreCase(p.getWorld().getName())) return true;
        }
        return false;
    }

    private boolean shouldBypassCooldown(Player p) {
        return p.getGameMode() == GameMode.CREATIVE
                || p.getGameMode() == GameMode.SPECTATOR
                || p.hasPermission("tutienwar.bypass.itemcooldown");
    }

    private int getConfiguredItemCooldown(Material mat) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("PvP.ItemCooldowns");
        if (sec == null) return 0;
        return Math.max(0, sec.getInt(mat.name(), 0));
    }

    private long getItemCooldownRemainingMs(Player p, Material mat) {
        String key = p.getUniqueId() + ":" + mat.name();
        Long end = itemCooldowns.get(key);
        if (end == null) return 0L;
        long rem = end - System.currentTimeMillis();
        if (rem <= 0L) {
            itemCooldowns.remove(key);
            return 0L;
        }
        return rem;
    }

    private void applyItemCooldown(Player p, Material mat, int seconds) {
        String key = p.getUniqueId() + ":" + mat.name();
        itemCooldowns.put(key, System.currentTimeMillis() + seconds * 1000L);
        int ticks = seconds * 20;
        // Apply visual cooldown sweep on item icon (run next tick as well so vanilla launch doesn't overwrite)
        p.setCooldown(mat, ticks);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) p.setCooldown(mat, ticks);
        });
    }

    private void notifyItemCooldown(Player p, Material mat, long remMs) {
        double rem = Math.ceil(remMs / 100.0) / 10.0;
        String label = switch (mat) {
            case ENDER_PEARL -> "Ngọc Ender";
            case WIND_CHARGE -> "Wind Charge";
            case CHORUS_FRUIT -> "Quả Chorus";
            case ENCHANTED_GOLDEN_APPLE -> "Táo Vàng Phù Phép";
            default -> mat.name();
        };
        p.sendActionBar(TextUtil.comp("&#FFC98A⏳ " + label + " đang hồi chiêu tại khu War: &e" + rem + "s&f!"));
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.55f, 1.2f);
    }

    private boolean isInNoProjectileRegion(Location loc) {
        if (!plugin.getWorldGuardHook().isReady() || loc == null || loc.getWorld() == null) return false;
        List<String> regions = plugin.getConfig().getStringList("PvP.NoProjectileRegions");
        if (regions.isEmpty()) return false;
        List<String> at = plugin.getWorldGuardHook().getRegionNamesAt(loc);
        for (String target : regions) {
            if (target == null || target.isBlank()) continue;
            for (String cur : at) {
                if (cur.equalsIgnoreCase(target.trim())) return true;
            }
        }
        return false;
    }

    private void warnOnce(Player p, String msg) {
        long now = System.currentTimeMillis();
        Long last = warnThrottle.get(p.getUniqueId());
        if (last != null && now - last < 1500L) return;
        warnThrottle.put(p.getUniqueId(), now);
        p.sendActionBar(TextUtil.comp(msg));
        p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
    }
}
