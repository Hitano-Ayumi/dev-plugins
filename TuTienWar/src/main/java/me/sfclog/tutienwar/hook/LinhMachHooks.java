package me.sfclog.tutienwar.hook;

import dev.geco.gsit.api.GSitAPI;
import dev.geco.gsit.model.Seat;
import dev.geco.gsit.model.StopReason;
import io.lumine.mythic.lib.MythicLib;
import io.lumine.mythic.lib.damage.AttackMetadata;
import io.lumine.mythic.lib.damage.DamageMetadata;
import io.lumine.mythic.lib.damage.DamageType;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffectType;
import org.lushplugins.pvptoggle.api.PvPToggleAPI;
import org.lushplugins.pvptoggle.data.PvPUser;

import java.util.List;

/**
 * Optional runtime bridges for GSit, MythicLib, PvPToggle, and SmallEssentials2 Vanish.
 */
public class LinhMachHooks {

    private boolean gsitReady;
    private boolean mythicLibReady;
    private boolean pvpToggleReady;
    private NamespacedKey smallEssentialsVanishKey;

    public void setup() {
        this.gsitReady = Bukkit.getPluginManager().getPlugin("GSit") != null;
        this.mythicLibReady = Bukkit.getPluginManager().getPlugin("MythicLib") != null;
        this.pvpToggleReady = Bukkit.getPluginManager().getPlugin("PvPToggle") != null;

        Plugin se2 = Bukkit.getPluginManager().getPlugin("SmallEssentials2");
        if (se2 != null) {
            this.smallEssentialsVanishKey = new NamespacedKey(se2, "smallessentials2.vanish");
        } else {
            this.smallEssentialsVanishKey = null;
        }
    }

    public boolean isGsitReady() { return gsitReady; }
    public boolean isMythicLibReady() { return mythicLibReady; }
    public boolean isPvpToggleReady() { return pvpToggleReady; }

    // ==================== GSIT ====================

    public boolean isSitting(Player player) {
        if (!gsitReady || player == null || !player.isOnline()) return false;
        try {
            return GSitAPI.isEntitySitting(player);
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean createSeat(Player player, Block supportBlock) {
        if (!gsitReady || player == null || supportBlock == null) return false;
        try {
            if (GSitAPI.isEntitySitting(player)) return true;
            Seat seat = GSitAPI.createSeat(supportBlock, player, true, 0.0f, true);
            return seat != null || GSitAPI.isEntitySitting(player);
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean unseat(Player player) {
        if (!gsitReady || player == null) return false;
        try {
            Seat seat = GSitAPI.getSeatByEntity(player);
            if (seat == null) return false;
            return GSitAPI.removeSeat(seat, StopReason.PLUGIN, true);
        } catch (Throwable t) {
            return false;
        }
    }

    // ==================== MYTHICLIB DAMAGE CHECK ====================

    /**
     * Returns true if the damage event is tagged by MythicLib as SKILL / MAGIC / PROJECTILE / MINION / DOT.
     * Pure melee physical attacks return false.
     */
    public boolean isSkillOrMagicDamage(EntityDamageByEntityEvent event) {
        if (!mythicLibReady || event == null) return false;
        try {
            if (MythicLib.plugin == null || MythicLib.plugin.getDamage() == null) return false;
            AttackMetadata atk = MythicLib.plugin.getDamage().getRegisteredAttackMetadata(event.getEntity());
            if (atk == null) {
                atk = MythicLib.plugin.getDamage().findAttack(event);
            }
            if (atk == null || atk.getDamage() == null) return false;
            DamageMetadata dm = atk.getDamage();
            return dm.hasType(DamageType.SKILL)
                    || dm.hasType(DamageType.MAGIC)
                    || dm.hasType(DamageType.PROJECTILE)
                    || dm.hasType(DamageType.MINION)
                    || dm.hasType(DamageType.DOT);
        } catch (Throwable t) {
            return false;
        }
    }

    // ==================== PVPTOGGLE ====================

    public boolean isWorldIgnoredByPvPToggle(String worldName) {
        if (!pvpToggleReady || worldName == null) return true;
        try {
            Plugin pt = Bukkit.getPluginManager().getPlugin("PvPToggle");
            if (pt == null) return true;
            List<String> ignored = pt.getConfig().getStringList("ignored-worlds");
            for (String w : ignored) {
                if (w != null && w.equalsIgnoreCase(worldName)) return true;
            }
            return false;
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * Returns true ONLY if PvPToggle is active in player's current world AND player has PvP turned OFF.
     */
    public boolean isPvPDisabledInWorld(Player player) {
        if (!pvpToggleReady || player == null) return false;
        if (isWorldIgnoredByPvPToggle(player.getWorld().getName())) return false;
        try {
            return !PvPToggleAPI.isPvPEnabled(player);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Returns true if PvPToggle would block PvP between attacker and victim (either toggled off or /pvp block).
     */
    public boolean isBlockedByPvPToggle(Player attacker, Player victim) {
        if (!pvpToggleReady || attacker == null || victim == null) return false;
        try {
            PvPUser ua = PvPToggleAPI.getPvPUser(attacker);
            PvPUser uv = PvPToggleAPI.getPvPUser(victim);
            if (ua == null || uv == null) return false;
            if (!ua.isPvPEnabled() || !uv.isPvPEnabled()) return true;
            return ua.hasBlockedUser(victim.getUniqueId()) || uv.hasBlockedUser(attacker.getUniqueId());
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Force-enables PvPToggle state on a player if their current world is not ignored.
     */
    public void forceEnablePvP(Player player) {
        if (!pvpToggleReady || player == null) return;
        try {
            PvPUser u = PvPToggleAPI.getPvPUser(player);
            if (u != null && !u.isPvPEnabled()) {
                u.setPvPEnabled(true);
            }
        } catch (Throwable ignored) {}
    }

    // ==================== INVISIBILITY & VANISH ====================

    public boolean isInvisibleOrVanished(Player player) {
        if (player == null) return false;
        if (player.hasPotionEffect(PotionEffectType.INVISIBILITY) || player.isInvisible()) {
            return true;
        }
        if (smallEssentialsVanishKey != null) {
            try {
                if (player.getPersistentDataContainer().has(smallEssentialsVanishKey, PersistentDataType.BYTE)) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        for (MetadataValue mv : player.getMetadata("vanished")) {
            if (mv != null && mv.asBoolean()) return true;
        }
        return false;
    }
}
