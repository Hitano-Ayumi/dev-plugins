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
import java.util.concurrent.ConcurrentLinkedQueue;

public class AntiVanillaCustomMobListener implements Listener {

    private static final String BYPASS_PERM = "smpitemsync.bypass.antivanilla";
    private static final String PVP_BYPASS_PERM = "smpitemsync.bypass.antivanillapvp";
    private static final long WARN_COOLDOWN_MS = 1500L;
    private static final long HITBOX_RECORD_TTL_MS = 500L;
    private static final byte SRC_VANILLA = 0;
    private static final byte SRC_MMO = 1;

    private record HitboxAttackRecord(UUID playerUuid, boolean blocked, long expireAtMs) {}

    private final Main plugin;
    private final NamespacedKey projMmoKey;
    private final Map<UUID, Long> warnCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, ConcurrentLinkedQueue<HitboxAttackRecord>> hitboxQueues = new ConcurrentHashMap<>();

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

    // AntiVanillaWarPvP settings
    private boolean pvpEnabled;
    private boolean pvpAllWorlds;
    private final Set<String> pvpProtectedWorlds = new HashSet<>();
    private boolean pvpAllowUnarmed;
    private boolean pvpBlockWhenWearingVanillaArmor;
    private boolean pvpBlockExplosions;
    private boolean pvpBlockVanillaPets;
    private boolean pvpBlockVanillaPotions;
    private boolean pvpBlockVanillaFishingRod;
    private String pvpBlockMessage;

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
            cfgWorlds = Arrays.asList("*");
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

        // Load AntiVanillaWarPvP config
        pvpEnabled = plugin.getConfig().getBoolean("AntiVanillaWarPvP.Enabled", true);
        pvpAllowUnarmed = plugin.getConfig().getBoolean("AntiVanillaWarPvP.AllowUnarmed", false);
        pvpBlockWhenWearingVanillaArmor = plugin.getConfig().getBoolean("AntiVanillaWarPvP.BlockWhenWearingVanillaArmor", false);
        pvpBlockExplosions = plugin.getConfig().getBoolean("AntiVanillaWarPvP.BlockExplosions", true);
        pvpBlockVanillaPets = plugin.getConfig().getBoolean("AntiVanillaWarPvP.BlockVanillaPets", true);
        pvpBlockVanillaPotions = plugin.getConfig().getBoolean("AntiVanillaWarPvP.BlockVanillaPotions", true);
        pvpBlockVanillaFishingRod = plugin.getConfig().getBoolean("AntiVanillaWarPvP.BlockVanillaFishingRod", true);

        pvpProtectedWorlds.clear();
        pvpAllWorlds = false;
        List<String> cfgPvpWorlds = plugin.getConfig().getStringList("AntiVanillaWarPvP.Worlds");
        if (cfgPvpWorlds.isEmpty() && !plugin.getConfig().contains("AntiVanillaWarPvP.Worlds")) {
            cfgPvpWorlds = Arrays.asList("biCanh");
        }
        for (String w : cfgPvpWorlds) {
            if (w == null) continue;
            String trimmed = w.trim();
            if (trimmed.equals("*")) {
                pvpAllWorlds = true;
            } else if (!trimmed.isEmpty()) {
                pvpProtectedWorlds.add(trimmed.toLowerCase(Locale.ROOT));
            }
        }

        String pvpMsg = plugin.getConfig().getString(
            "Messages.BlockedVanillaPvP",
            "&cKhông thể dùng vật phẩm thường (Vanilla) để đánh người chơi khác tại khu War! Hãy dùng vũ khí Tu Tiên."
        );
        pvpBlockMessage = BlockedConsumableListener.colorize(prefix + pvpMsg);

        plugin.getLogger().info(
            "AntiVanillaCustomMob loaded: enabled=" + enabled +
            ", worlds=" + (allWorlds ? "[*]" : protectedWorlds) +
            ", blockedMMOTypes=" + blockedMmoTypes.size() +
            ", hooks=[MyThatMobs2=" + (mtmGetStorage != null) + ", MythicMobs=" + (mythicIsMob != null) + "]" +
            " | AntiVanillaWarPvP: enabled=" + pvpEnabled +
            ", worlds=" + (pvpAllWorlds ? "[*]" : pvpProtectedWorlds)
        );
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isPvpEnabled() {
        return pvpEnabled;
    }

    public int getProtectedWorldCount() {
        return allWorlds ? -1 : protectedWorlds.size();
    }

    private boolean isProtectedWorld(World world) {
        if (world == null) return false;
        return allWorlds || protectedWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private boolean isPvpProtectedWorld(World world) {
        if (world == null) return false;
        return pvpAllWorlds || pvpProtectedWorlds.contains(world.getName().toLowerCase(Locale.ROOT));
    }

    private boolean isProtectedPvpTarget(Entity entity) {
        if (!pvpEnabled || !(entity instanceof Player)) return false;
        return isPvpProtectedWorld(entity.getWorld());
    }

    private boolean isProtectedAnyTarget(Entity entity) {
        return isProtectedCustomMob(entity) || isProtectedPvpTarget(entity);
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

    boolean isProtectedCustomMob(Entity entity) {
        if (!enabled || entity == null) return false;
        if (!isProtectedWorld(entity.getWorld())) return false;
        return isCustomMobEntity(entity);
    }

    boolean canPlayerMeleeCustomMob(Player player) {
        if (player == null) return false;
        if (hasBypass(player)) return true;
        if (!isAllowedMMOItem(player.getInventory().getItemInMainHand())) {
            return false;
        }
        return !blockWhenWearingVanillaArmor || !isWearingVanillaArmor(player);
    }

    void recordHitboxAttack(UUID mobUuid, UUID playerUuid, boolean blocked) {
        long expire = System.currentTimeMillis() + HITBOX_RECORD_TTL_MS;
        ConcurrentLinkedQueue<HitboxAttackRecord> q = hitboxQueues.computeIfAbsent(mobUuid, k -> new ConcurrentLinkedQueue<>());
        q.add(new HitboxAttackRecord(playerUuid, blocked, expire));
        while (q.size() > 32) {
            q.poll();
        }
    }

    void warnPlayer(Player player) {
        warn(player);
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

    private boolean hasBypassFor(Player player, boolean isPvp) {
        if (player == null) return false;
        return isPvp ? player.hasPermission(PVP_BYPASS_PERM) : player.hasPermission(BYPASS_PERM);
    }

    private void warn(Player player) {
        warn(player, false);
    }

    private void warn(Player player, boolean isPvp) {
        if (player == null || !player.isOnline()) return;
        long now = System.currentTimeMillis();
        Long last = warnCooldowns.get(player.getUniqueId());
        if (last != null && (now - last) < WARN_COOLDOWN_MS) {
            return;
        }
        warnCooldowns.put(player.getUniqueId(), now);
        player.sendMessage(isPvp ? pvpBlockMessage : blockMessage);
        player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.7f, 1.0f);
    }

    // ==================== PROJECTILE & POTION TAGGING ====================

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBowShoot(EntityShootBowEvent event) {
        if (!enabled && !pvpEnabled) return;
        if (!(event.getEntity() instanceof Player)) return;
        Entity proj = event.getProjectile();
        byte tag = isAllowedMMOItem(event.getBow()) ? SRC_MMO : SRC_VANILLA;
        proj.getPersistentDataContainer().set(projMmoKey, PersistentDataType.BYTE, tag);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!enabled && !pvpEnabled) return;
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
        if (!enabled && !pvpEnabled) return;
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
        } else if (isProtectedAnyTarget(event.getEntity())) {
            boolean isPvp = event.getEntity() instanceof Player;
            // Ensure cancelled vanilla hits never leak non-zero damage to listeners lacking ignoreCancelled
            if (shouldBlockDamageByEntity(event, false, isPvp)) {
                event.setDamage(0.0);
            }
        }
    }

    private void handleEntityDamageByEntity(EntityDamageByEntityEvent event, boolean notifyPlayer) {
        Entity target = event.getEntity();
        boolean isPvp = isProtectedPvpTarget(target);
        boolean isMob = !isPvp && isProtectedCustomMob(target);
        if (!isPvp && !isMob) return;

        if (shouldBlockDamageByEntity(event, notifyPlayer, isPvp)) {
            event.setDamage(0.0);
            event.setCancelled(true);
        }
    }

    private boolean shouldBlockDamageByEntity(EntityDamageByEntityEvent event, boolean notifyPlayer, boolean isPvp) {
        LivingEntity target = (LivingEntity) event.getEntity();
        Entity damager = event.getDamager();
        EntityDamageEvent.DamageCause cause = event.getCause();

        boolean wearVanillaArmorBlock = isPvp ? pvpBlockWhenWearingVanillaArmor : blockWhenWearingVanillaArmor;
        boolean explosionsBlock = isPvp ? pvpBlockExplosions : blockExplosions;
        boolean petsBlock = isPvp ? pvpBlockVanillaPets : blockVanillaPets;
        boolean potionsBlock = isPvp ? pvpBlockVanillaPotions : blockVanillaPotions;

        // 1. Direct Player Attack (melee, sweep, mace, thorns, skill, etc.)
        if (damager instanceof Player player) {
            if (isPvp && player.getUniqueId().equals(target.getUniqueId())) return false;
            if (hasBypassFor(player, isPvp)) return false;

            // Allow MythicLib registered skill/magic abilities (from MMOItems / ParadoxEnchant)
            if (isRegisteredSkillDamage(target)) {
                if (wearVanillaArmorBlock && isWearingVanillaArmor(player)) {
                    if (notifyPlayer) warn(player, isPvp);
                    return true;
                }
                return false;
            }

            if (cause == EntityDamageEvent.DamageCause.THORNS) {
                if (hasVanillaThornsArmor(player)) {
                    if (notifyPlayer) warn(player, isPvp);
                    return true;
                }
                return false;
            }

            ItemStack mainHand = player.getInventory().getItemInMainHand();
            if (isPvp && pvpAllowUnarmed && (mainHand == null || mainHand.getType().isAir())) {
                if (wearVanillaArmorBlock && isWearingVanillaArmor(player)) {
                    if (notifyPlayer) warn(player, true);
                    return true;
                }
                return false;
            }
            if (!isAllowedMMOItem(mainHand)) {
                if (notifyPlayer) warn(player, isPvp);
                return true;
            }

            if (wearVanillaArmorBlock && isWearingVanillaArmor(player)) {
                if (notifyPlayer) warn(player, isPvp);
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
            // Never block self-damage (e.g. Ender Pearl landing damage)
            if (isPvp && player.getUniqueId().equals(target.getUniqueId())) return false;
            if (hasBypassFor(player, isPvp)) return false;

            Byte tag = proj.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
            if (tag != null) {
                if (tag == SRC_VANILLA) {
                    if (notifyPlayer) warn(player, isPvp);
                    return true;
                }
                if (wearVanillaArmorBlock && isWearingVanillaArmor(player)) {
                    if (notifyPlayer) warn(player, isPvp);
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
                    if (notifyPlayer) warn(player, isPvp);
                    return true;
                }
                return false;
            }
            if (proj instanceof ThrownPotion potion) {
                if (!isAnyMMOItem(potion.getItem())) {
                    if (notifyPlayer) warn(player, isPvp);
                    return true;
                }
                return false;
            }
            PlayerInventory inv = player.getInventory();
            if (!isAllowedMMOItem(inv.getItemInMainHand()) && !isAllowedMMOItem(inv.getItemInOffHand())) {
                if (notifyPlayer) warn(player, isPvp);
                return true;
            }
            return false;
        }

        // 3. Lingering Potion AreaEffectCloud
        if (damager instanceof AreaEffectCloud cloud) {
            if (!potionsBlock) return false;
            if (cloud.getSource() instanceof Player player) {
                if (isPvp && player.getUniqueId().equals(target.getUniqueId())) return false;
                if (hasBypassFor(player, isPvp)) return false;
                Byte tag = cloud.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
                if (tag == null || tag == SRC_VANILLA) {
                    if (notifyPlayer) warn(player, isPvp);
                    return true;
                }
            }
            return false;
        }

        // 4. Explosives (TNT, TNT Minecart, End Crystal)
        if (damager instanceof TNTPrimed || damager instanceof ExplosiveMinecart || damager instanceof EnderCrystal) {
            if (!explosionsBlock) return false;
            if (isRegisteredSkillDamage(target)) return false;
            if (damager instanceof TNTPrimed tnt && tnt.getSource() instanceof Player player) {
                if (hasBypassFor(player, isPvp)) return false;
                if (notifyPlayer) warn(player, isPvp);
            }
            return true;
        }

        // 5. Vanilla Tamed Pets (Wolves, etc.) & Player-Created Vanilla Iron Golems
        if (petsBlock) {
            if (damager instanceof Tameable tameable && tameable.isTamed() && !isCustomMobEntity(damager)) {
                if (tameable.getOwner() instanceof Player owner) {
                    if (isPvp && owner.getUniqueId().equals(target.getUniqueId())) return false;
                    if (hasBypassFor(owner, isPvp)) return false;
                    if (notifyPlayer) warn(owner, isPvp);
                }
                return true;
            }
            if (damager instanceof IronGolem golem && golem.isPlayerCreated() && !isCustomMobEntity(damager)) {
                return true;
            }
        }

        return false;
    }

    // Block Bed / Respawn Anchor explosions AND MagicPack3 3D-hitbox vanilla damage(2.0) against custom mobs
    @EventHandler(priority = EventPriority.LOWEST)
    public void onEntityDamageLow(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        boolean isPvp = isProtectedPvpTarget(entity);
        boolean isMob = !isPvp && isProtectedCustomMob(entity);
        if (!isPvp && !isMob) return;

        EntityDamageEvent.DamageCause cause = event.getCause();
        if (((isPvp && pvpBlockExplosions) || (isMob && blockExplosions))
                && cause == EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) {
            event.setDamage(0.0);
            event.setCancelled(true);
            return;
        }

        if (!isMob) return;

        // Intercept MagicPack3 HitboxPacketListener's baseEntity.damage(2.0) (DamageCause.CUSTOM, no attacker entity)
        if (cause == EntityDamageEvent.DamageCause.CUSTOM && !(event instanceof EntityDamageByEntityEvent)) {
            ConcurrentLinkedQueue<HitboxAttackRecord> q = hitboxQueues.get(entity.getUniqueId());
            if (q != null) {
                long now = System.currentTimeMillis();
                HitboxAttackRecord rec;
                while ((rec = q.poll()) != null) {
                    if (rec.expireAtMs() >= now) {
                        if (rec.blocked()) {
                            event.setDamage(0.0);
                            event.setCancelled(true);
                            warn(Bukkit.getPlayer(rec.playerUuid()), false);
                        }
                        break;
                    }
                }
                if (q.isEmpty()) {
                    hitboxQueues.remove(entity.getUniqueId(), q);
                }
            }
        }
    }

    // ==================== KNOCKBACK, FIRE, POTION & INTERACTION BLOCKING ====================

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        Entity hit = event.getHitEntity();
        boolean isPvp = isProtectedPvpTarget(hit);
        boolean isMob = !isPvp && isProtectedCustomMob(hit);
        if (!isPvp && !isMob) return;

        Projectile proj = event.getEntity();
        if (!(proj.getShooter() instanceof Player player)) return;
        if (isPvp && player.getUniqueId().equals(hit.getUniqueId())) return;
        if (hasBypassFor(player, isPvp)) return;

        Byte tag = proj.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
        boolean isVanilla = (tag != null && tag == SRC_VANILLA)
            || (tag == null && proj instanceof Trident t && !isAllowedMMOItem(t.getItemStack()))
            || (tag == null && proj instanceof ThrownPotion p && !isAnyMMOItem(p.getItem()));

        if (isVanilla) {
            event.setCancelled(true);
            if (!(proj instanceof Trident)) {
                proj.remove();
            }
            warn(player, isPvp);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCombustByEntity(EntityCombustByEntityEvent event) {
        Entity target = event.getEntity();
        boolean isPvp = isProtectedPvpTarget(target);
        boolean isMob = !isPvp && isProtectedCustomMob(target);
        if (!isPvp && !isMob) return;

        Entity combuster = event.getCombuster();
        if (combuster instanceof Player player) {
            if (isPvp && player.getUniqueId().equals(target.getUniqueId())) return;
            if (!hasBypassFor(player, isPvp) && !isAllowedMMOItem(player.getInventory().getItemInMainHand())) {
                event.setCancelled(true);
            }
        } else if (combuster instanceof Projectile proj && proj.getShooter() instanceof Player player) {
            if (isPvp && player.getUniqueId().equals(target.getUniqueId())) return;
            if (!hasBypassFor(player, isPvp)) {
                Byte tag = proj.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
                if (tag != null && tag == SRC_VANILLA) {
                    event.setCancelled(true);
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPotionSplash(PotionSplashEvent event) {
        if ((!enabled || !blockVanillaPotions) && (!pvpEnabled || !pvpBlockVanillaPotions)) return;
        ThrownPotion potion = event.getEntity();
        if (!(potion.getShooter() instanceof Player player)) return;

        Byte tag = potion.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
        if (tag != null && tag == SRC_MMO) return;
        if (tag == null && isAnyMMOItem(potion.getItem())) return;

        boolean blockedMob = false;
        boolean blockedPvp = false;
        for (LivingEntity affected : event.getAffectedEntities()) {
            if (enabled && blockVanillaPotions && isProtectedCustomMob(affected) && !hasBypass(player)) {
                event.setIntensity(affected, 0.0);
                blockedMob = true;
            } else if (pvpEnabled && pvpBlockVanillaPotions && isProtectedPvpTarget(affected)
                    && !affected.getUniqueId().equals(player.getUniqueId())
                    && !hasBypassFor(player, true)) {
                event.setIntensity(affected, 0.0);
                blockedPvp = true;
            }
        }
        if (blockedPvp) {
            warn(player, true);
        } else if (blockedMob) {
            warn(player, false);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAreaEffectCloudApply(AreaEffectCloudApplyEvent event) {
        if ((!enabled || !blockVanillaPotions) && (!pvpEnabled || !pvpBlockVanillaPotions)) return;
        AreaEffectCloud cloud = event.getEntity();
        if (!(cloud.getSource() instanceof Player player)) return;

        Byte tag = cloud.getPersistentDataContainer().get(projMmoKey, PersistentDataType.BYTE);
        if (tag != null && tag == SRC_MMO) return;

        boolean blockedMob = false;
        boolean blockedPvp = false;
        Iterator<LivingEntity> it = event.getAffectedEntities().iterator();
        while (it.hasNext()) {
            LivingEntity affected = it.next();
            if (enabled && blockVanillaPotions && isProtectedCustomMob(affected) && !hasBypass(player)) {
                it.remove();
                blockedMob = true;
            } else if (pvpEnabled && pvpBlockVanillaPotions && isProtectedPvpTarget(affected)
                    && !affected.getUniqueId().equals(player.getUniqueId())
                    && !hasBypassFor(player, true)) {
                it.remove();
                blockedPvp = true;
            }
        }
        if (blockedPvp) {
            warn(player, true);
        } else if (blockedMob) {
            warn(player, false);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPlayerFish(PlayerFishEvent event) {
        Entity caught = event.getCaught();
        boolean isPvp = pvpEnabled && pvpBlockVanillaFishingRod && isProtectedPvpTarget(caught);
        boolean isMob = !isPvp && enabled && blockVanillaInteract && isProtectedCustomMob(caught);
        if (!isPvp && !isMob) return;

        Player player = event.getPlayer();
        if (isPvp && player.getUniqueId().equals(caught.getUniqueId())) return;
        if (hasBypassFor(player, isPvp)) return;

        PlayerInventory inv = player.getInventory();
        if (!isAllowedMMOItem(inv.getItemInMainHand()) && !isAllowedMMOItem(inv.getItemInOffHand())) {
            event.setCancelled(true);
            event.getHook().remove();
            warn(player, isPvp);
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
