package me.sfclog.smpitemsync;

import io.lumine.mythic.lib.MythicLib;
import io.lumine.mythic.lib.damage.AttackMetadata;
import io.lumine.mythic.lib.damage.DamageType;
import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.api.Type;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.entity.Trident;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.AreaEffectCloudApplyEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.LingeringPotionSplashEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.projectiles.ProjectileSource;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AntiVanillaCustomMobListener implements Listener {

    private static final String BYPASS_PERM = "smpitemsync.bypass.antivanilla";
    private static final long WARN_COOLDOWN_MS = 1500L;
    private static final byte SRC_VANILLA = 0;
    private static final byte SRC_MMO = 1;

    private final Main plugin;
    private final NamespacedKey projMmoKey;
    private final Map<UUID, Long> warnCooldowns = new ConcurrentHashMap<>();

    // Cached reflection hooks for MyThatMobs2 & MythicMobs (zero hard classloader crash if absent)
    private Method mtmGetStorage;
    private Object mythicMobManager;
    private Method mythicIsMob;

    private boolean enabled;
    private boolean allWorlds;
    private final Set<String> protectedWorlds = new HashSet<>();
    private final Set<String> blockedMmoTypes = new HashSet<>();
    private boolean blockWhenWearingVanillaArmor;
    private boolean blockExplosions;
    private boolean blockVanillaPets;
    private boolean blockVanillaPotions;
    private boolean blockVanillaInteract;
    private String blockMessage;

    public AntiVanillaCustomMobListener(Main plugin) {
        this.plugin = plugin;
        this.projMmoKey = new NamespacedKey(plugin, "mmo_src");
        initMobHooks();
        reload();
    }

    private void initMobHooks() {
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("MyThatMobs2")) {
                Class<?> storageCls = Class.forName("me.sfclog.mythatmobs2.pdc.CustomEntityStorage");
                mtmGetStorage = storageCls.getMethod("getStorage", LivingEntity.class);
                plugin.getLogger().info("AntiVanillaCustomMob hooked into MyThatMobs2.");
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not hook MyThatMobs2: " + t.getMessage());
        }

        try {
            if (Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) {
                Class<?> mbCls = Class.forName("io.lumine.mythic.bukkit.MythicBukkit");
                Object inst = mbCls.getMethod("inst").invoke(null);
                if (inst != null) {
                    mythicMobManager = inst.getClass().getMethod("getMobManager").invoke(inst);
                    if (mythicMobManager != null) {
                        mythicIsMob = mythicMobManager.getClass().getMethod("isMythicMob", Entity.class);
                        plugin.getLogger().info("AntiVanillaCustomMob hooked into MythicMobs.");
                    }
                }
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Could not hook MythicMobs: " + t.getMessage());
        }
    }

    public void reload() {
        enabled = plugin.getConfig().getBoolean("AntiVanillaCustomMob.Enabled", true);
        blockWhenWearingVanillaArmor = plugin.getConfig().getBoolean("AntiVanillaCustomMob.BlockWhenWearingVanillaArmor", false);
        blockExplosions = plugin.getConfig().getBoolean("AntiVanillaCustomMob.BlockExplosions", true);
        blockVanillaPets = plugin.getConfig().getBoolean("AntiVanillaCustomMob.BlockVanillaPets", true);
        blockVanillaPotions = plugin.getConfig().getBoolean("AntiVanillaCustomMob.BlockVanillaPotions", true);
        blockVanillaInteract = plugin.getConfig().getBoolean("AntiVanillaCustomMob.BlockVanillaInteract", true);

        protectedWorlds.clear();
        allWorlds = false;
        List<String> cfgWorlds = plugin.getConfig().getStringList("AntiVanillaCustomMob.Worlds");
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

        blockedMmoTypes.clear();
        List<String> cfgTypes = plugin.getConfig().getStringList("AntiVanillaCustomMob.BlockedMMOTypes");
        if (cfgTypes.isEmpty() && !plugin.getConfig().contains("AntiVanillaCustomMob.BlockedMMOTypes")) {
            cfgTypes = Arrays.asList("MATERIAL", "MATERIAL_SUKIEN", "MISCELLANEOUS", "GEM_STONE", "CONSUMABLE", "BLOCK", "SKIN");
        }
        for (String t : cfgTypes) {
            if (t != null && !t.trim().isEmpty()) {
                blockedMmoTypes.add(t.trim().toUpperCase(Locale.ROOT));
            }
        }

        String prefix = plugin.getConfig().getString("Prefix", "&8(&#48FB6A&lᴛᴜ ᴛɪêɴ&8) &f");
        String msg = plugin.getConfig().getString(
            "Messages.BlockedVanillaMob",
            "&cKhông thể dùng vật phẩm thường (Vanilla) để tác động lên quái Tu Tiên! Hãy dùng vũ khí Tu Tiên."
        );
        blockMessage = BlockedConsumableListener.colorize(prefix + msg);

        plugin.getLogger().info(
            "AntiVanillaCustomMob loaded: enabled=" + enabled +
            ", worlds=" + (allWorlds ? "[*]" : protectedWorlds) +
            ", blockedMMOTypes=" + blockedMmoTypes.size() +
            ", hooks=[MyThatMobs2=" + (mtmGetStorage != null) + ", MythicMobs=" + (mythicIsMob != null) + "]"
        );
    }

    public boolean isEnabled() {
        return enabled;
    }

    public int getProtectedWorldCount() {
        return allWorlds ? -1 : protectedWorlds.size();
    }

    private boolean isProtectedWorld(World world) {
        if (world == null) return false;
        return allWorlds || protectedWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private boolean isCustomMobEntity(Entity entity) {
        if (!(entity instanceof LivingEntity living) || entity instanceof Player) {
            return false;
        }
        if (mtmGetStorage != null) {
            try {
                if (mtmGetStorage.invoke(null, living) != null) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        if (mythicIsMob != null && mythicMobManager != null) {
            try {
                Object res = mythicIsMob.invoke(mythicMobManager, entity);
                if (Boolean.TRUE.equals(res)) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private boolean isProtectedCustomMob(Entity entity) {
        if (!enabled || entity == null) return false;
        if (!isProtectedWorld(entity.getWorld())) return false;
        return isCustomMobEntity(entity);
    }

    private boolean isAllowedMMOItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        Type type = MMOItems.getType(item);
        if (type == null) {
            return false;
        }
        return !blockedMmoTypes.contains(type.getId().toUpperCase(Locale.ROOT));
    }

    private boolean isAnyMMOItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return false;
        }
        return MMOItems.getType(item) != null;
    }

    private boolean isWearingVanillaArmor(Player player) {
        PlayerInventory inv = player.getInventory();
        for (ItemStack armor : inv.getArmorContents()) {
            if (armor != null && !armor.getType().isAir() && !isAnyMMOItem(armor)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasVanillaThornsArmor(Player player) {
        boolean hasAnyMmoArmor = false;
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (armor == null || armor.getType().isAir()) continue;
            if (isAnyMMOItem(armor)) {
                hasAnyMmoArmor = true;
            } else if (armor.containsEnchantment(Enchantment.THORNS)) {
                return true;
            }
        }
        return !hasAnyMmoArmor;
    }

    private boolean isRegisteredSkillDamage(LivingEntity target) {
        try {
            AttackMetadata meta = MythicLib.plugin.getDamage().getRegisteredAttackMetadata(target);
            if (meta != null && meta.getDamage() != null) {
                return meta.getDamage().hasType(DamageType.SKILL) || meta.getDamage().hasType(DamageType.MAGIC);
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean hasBypass(Player player) {
        return player != null && player.hasPermission(BYPASS_PERM);
    }

    private void warn(Player player) {
        if (player == null || !player.isOnline()) return;
        long now = System.currentTimeMillis();
        Long last = warnCooldowns.get(player.getUniqueId());
        if (last != null && (now - last) < WARN_COOLDOWN_MS) {
            return;
        }
        warnCooldowns.put(player.getUniqueId(), now);
        player.sendMessage(blockMessage);
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
    }

    // ==================== PROJECTILE & POTION TAGGING ====================

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBowShoot(EntityShootBowEvent event) {
        if (!enabled) return;
        if (!(event.getEntity() instanceof Player)) return;
        Entity proj = event.getProjectile();
        byte tag = isAllowedMMOItem(event.getBow()) ? SRC_MMO : SRC_VANILLA;
        proj.getPersistentDataContainer().set(projMmoKey, PersistentDataType.BYTE, tag);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!enabled) return;
        Projectile proj = event.getEntity();
        ProjectileSource shooter = proj.getShooter();
        if (!(shooter instanceof Player player)) return;

        PersistentDataContainer pdc = proj.getPersistentDataContainer();
        if (pdc.has(projMmoKey, PersistentDataType.BYTE)) {
            return; // Already tagged accurately by EntityShootBowEvent
        }

        boolean allowed;
        if (proj instanceof Trident trident) {
            allowed = isAllowedMMOItem(trident.getItemStack());
        } else if (proj instanceof ThrownPotion potion) {
            allowed = isAnyMMOItem(potion.getItem());
        } else {
            PlayerInventory inv = player.getInventory();
            allowed = isAllowedMMOItem(inv.getItemInMainHand()) || isAllowedMMOItem(inv.getItemInOffHand());
        }
        pdc.set(projMmoKey, PersistentDataType.BYTE, allowed ? SRC_MMO : SRC_VANILLA);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLingeringSplash(LingeringPotionSplashEvent event) {
        if (!enabled) return;
        ThrownPotion potion = event.getEntity();
        AreaEffectCloud cloud = event.getAreaEffectCloud();
        Byte tag = potion.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
        if (tag == null) {
            tag = isAnyMMOItem(potion.getItem()) ? SRC_MMO : SRC_VANILLA;
        }
        cloud.getPersistentDataContainer().set(projMmoKey, PersistentDataType.BYTE, tag);
    }

    // ==================== CORE DAMAGE BLOCKING (LOWEST + HIGHEST GUARD) ====================

    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDamageByEntityLowest(EntityDamageByEntityEvent event) {
        handleEntityDamageByEntity(event, true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamageByEntityHighest(EntityDamageByEntityEvent event) {
        if (!event.isCancelled()) {
            handleEntityDamageByEntity(event, false);
        } else if (enabled && isProtectedCustomMob(event.getEntity())) {
            // Ensure cancelled vanilla hits never leak non-zero damage to listeners lacking ignoreCancelled
            if (shouldBlockDamageByEntity(event, false)) {
                event.setDamage(0.0);
            }
        }
    }

    private void handleEntityDamageByEntity(EntityDamageByEntityEvent event, boolean notifyPlayer) {
        if (!enabled) return;
        if (!isProtectedCustomMob(event.getEntity())) return;

        if (shouldBlockDamageByEntity(event, notifyPlayer)) {
            event.setDamage(0.0);
            event.setCancelled(true);
        }
    }

    private boolean shouldBlockDamageByEntity(EntityDamageByEntityEvent event, boolean notifyPlayer) {
        LivingEntity target = (LivingEntity) event.getEntity();
        Entity damager = event.getDamager();
        EntityDamageEvent.DamageCause cause = event.getCause();

        // 1. Direct Player Attack (melee, sweep, mace, thorns, skill, etc.)
        if (damager instanceof Player player) {
            if (hasBypass(player)) return false;

            // Allow MythicLib registered skill/magic abilities (from MMOItems / ParadoxEnchant)
            if (isRegisteredSkillDamage(target)) {
                if (blockWhenWearingVanillaArmor && isWearingVanillaArmor(player)) {
                    if (notifyPlayer) warn(player);
                    return true;
                }
                return false;
            }

            if (cause == EntityDamageEvent.DamageCause.THORNS) {
                if (hasVanillaThornsArmor(player)) {
                    if (notifyPlayer) warn(player);
                    return true;
                }
                return false;
            }

            ItemStack mainHand = player.getInventory().getItemInMainHand();
            if (!isAllowedMMOItem(mainHand)) {
                if (notifyPlayer) warn(player);
                return true;
            }

            if (blockWhenWearingVanillaArmor && isWearingVanillaArmor(player)) {
                if (notifyPlayer) warn(player);
                return true;
            }
            return false;
        }

        // 2. Projectile (Arrow, Crossbow, Trident, WindCharge, Firework, Snowball, Egg, ThrownPotion...)
        if (damager instanceof Projectile proj) {
            ProjectileSource shooter = proj.getShooter();
            if (!(shooter instanceof Player player)) {
                return false;
            }
            if (hasBypass(player)) return false;

            Byte tag = proj.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
            if (tag != null) {
                if (tag == SRC_VANILLA) {
                    if (notifyPlayer) warn(player);
                    return true;
                }
                if (blockWhenWearingVanillaArmor && isWearingVanillaArmor(player)) {
                    if (notifyPlayer) warn(player);
                    return true;
                }
                return false;
            }

            // Untagged projectile fallback
            if (isRegisteredSkillDamage(target)) {
                return false;
            }
            if (proj instanceof Trident trident) {
                if (!isAllowedMMOItem(trident.getItemStack())) {
                    if (notifyPlayer) warn(player);
                    return true;
                }
                return false;
            }
            if (proj instanceof ThrownPotion potion) {
                if (!isAnyMMOItem(potion.getItem())) {
                    if (notifyPlayer) warn(player);
                    return true;
                }
                return false;
            }
            PlayerInventory inv = player.getInventory();
            if (!isAllowedMMOItem(inv.getItemInMainHand()) && !isAllowedMMOItem(inv.getItemInOffHand())) {
                if (notifyPlayer) warn(player);
                return true;
            }
            return false;
        }

        // 3. Lingering Potion AreaEffectCloud
        if (damager instanceof AreaEffectCloud cloud) {
            if (!blockVanillaPotions) return false;
            if (cloud.getSource() instanceof Player player) {
                if (hasBypass(player)) return false;
                Byte tag = cloud.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
                if (tag == null || tag == SRC_VANILLA) {
                    if (notifyPlayer) warn(player);
                    return true;
                }
            }
            return false;
        }

        // 4. Explosives (TNT, TNT Minecart, End Crystal)
        if (damager instanceof TNTPrimed || damager instanceof ExplosiveMinecart || damager instanceof EnderCrystal) {
            if (!blockExplosions) return false;
            if (isRegisteredSkillDamage(target)) return false;
            if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player player) {
                if (hasBypass(player)) return false;
                if (notifyPlayer) warn(player);
            }
            return true;
        }

        // 5. Vanilla Tamed Pets (Wolves, etc.) & Player-Created Vanilla Iron Golems
        if (blockVanillaPets) {
            if (damager instanceof Tameable tameable && tameable.isTamed() && !isCustomMobEntity(damager)) {
                if (tameable.getOwner() instanceof Player owner) {
                    if (hasBypass(owner)) return false;
                    if (notifyPlayer) warn(owner);
                }
                return true;
            }
            if (damager instanceof IronGolem golem && golem.isPlayerCreated() && !isCustomMobEntity(damager)) {
                return true;
            }
        }

        return false;
    }

    // Block Bed / Respawn Anchor explosions against custom mobs
    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDamageBlockExplosion(EntityDamageEvent event) {
        if (!enabled || !blockExplosions) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) return;
        if (isProtectedCustomMob(event.getEntity())) {
            event.setDamage(0.0);
            event.setCancelled(true);
        }
    }

    // ==================== KNOCKBACK, FIRE, POTION & INTERACTION BLOCKING ====================

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (!enabled) return;
        Entity hit = event.getHitEntity();
        if (!isProtectedCustomMob(hit)) return;

        Projectile proj = event.getEntity();
        if (!(proj.getShooter() instanceof Player player)) return;
        if (hasBypass(player)) return;

        Byte tag = proj.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
        boolean isVanilla = (tag != null && tag == SRC_VANILLA)
            || (tag == null && proj instanceof Trident t && !isAllowedMMOItem(t.getItemStack()))
            || (tag == null && proj instanceof ThrownPotion p && !isAnyMMOItem(p.getItem()));

        if (isVanilla) {
            event.setCancelled(true);
            if (!(proj instanceof Trident)) {
                proj.remove();
            }
            warn(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCombustByEntity(EntityCombustByEntityEvent event) {
        if (!enabled) return;
        if (!isProtectedCustomMob(event.getEntity())) return;

        Entity combuster = event.getCombuster();
        if (combuster instanceof Player player) {
            if (!hasBypass(player) && !isAllowedMMOItem(player.getInventory().getItemInMainHand())) {
                event.setCancelled(true);
            }
        } else if (combuster instanceof Projectile proj && proj.getShooter() instanceof Player player) {
            if (!hasBypass(player)) {
                Byte tag = proj.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
                if (tag != null && tag == SRC_VANILLA) {
                    event.setCancelled(true);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPotionSplash(PotionSplashEvent event) {
        if (!enabled || !blockVanillaPotions) return;
        ThrownPotion potion = event.getEntity();
        if (!(potion.getShooter() instanceof Player player)) return;
        if (hasBypass(player)) return;

        Byte tag = potion.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
        if (tag != null && tag == SRC_MMO) return;
        if (tag == null && isAnyMMOItem(potion.getItem())) return;

        boolean blockedAny = false;
        for (LivingEntity affected : event.getAffectedEntities()) {
            if (isProtectedCustomMob(affected)) {
                event.setIntensity(affected, 0.0);
                blockedAny = true;
            }
        }
        if (blockedAny) {
            warn(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAreaEffectCloudApply(AreaEffectCloudApplyEvent event) {
        if (!enabled || !blockVanillaPotions) return;
        AreaEffectCloud cloud = event.getEntity();
        if (!(cloud.getSource() instanceof Player player)) return;
        if (hasBypass(player)) return;

        Byte tag = cloud.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
        if (tag != null && tag == SRC_MMO) return;

        boolean blockedAny = false;
        Iterator<LivingEntity> it = event.getAffectedEntities().iterator();
        while (it.hasNext()) {
            if (isProtectedCustomMob(it.next())) {
                it.remove();
                blockedAny = true;
            }
        }
        if (blockedAny) {
            warn(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerFish(PlayerFishEvent event) {
        if (!enabled || !blockVanillaInteract) return;
        if (!isProtectedCustomMob(event.getCaught())) return;

        Player player = event.getPlayer();
        if (hasBypass(player)) return;

        PlayerInventory inv = player.getInventory();
        if (!isAllowedMMOItem(inv.getItemInMainHand()) && !isAllowedMMOItem(inv.getItemInOffHand())) {
            event.setCancelled(true);
            warn(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (!enabled || !blockVanillaInteract) return;
        if (!isProtectedCustomMob(event.getRightClicked())) return;

        Player player = event.getPlayer();
        if (hasBypass(player)) return;

        ItemStack held = event.getHand() == EquipmentSlot.OFF_HAND
            ? player.getInventory().getItemInOffHand()
            : player.getInventory().getItemInMainHand();

        if (held != null && !held.getType().isAir() && !isAnyMMOItem(held) && !held.getType().isEdible()) {
            event.setCancelled(true);
            warn(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        warnCooldowns.remove(event.getPlayer().getUniqueId());
    }
}
