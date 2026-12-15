package me.sfclog.smpitemsync;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.SimplePacketListenerAbstract;
import com.github.retrooper.packetevents.event.simple.PacketPlayReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.sfclog.magicpacks.api.events.ModelEntityDamageEvent;
import me.sfclog.magicpacks.bbench.javamodels.mns.HitboxRegistry;
import me.sfclog.magicpacks.entity.model.ModelEntity;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.UUID;

/**
 * Intercepts MagicPack3 3D-model hitbox attacks (HitboxPacketListener calls baseEntity.damage(2.0)
 * without passing the attacking Player, bypassing Bukkit EntityDamageByEntityEvent).
 */
public class MagicPackHitboxBridge implements Listener {

    private final Main plugin;
    private final AntiVanillaCustomMobListener antiVanilla;
    private PacketListenerCommon registeredPacketListener;

    public MagicPackHitboxBridge(Main plugin, AntiVanillaCustomMobListener antiVanilla) {
        this.plugin = plugin;
        this.antiVanilla = antiVanilla;
        register();
    }

    private void register() {
        Bukkit.getPluginManager().registerEvents(this, plugin);

        SimplePacketListenerAbstract pktListener = new SimplePacketListenerAbstract(PacketListenerPriority.NORMAL) {
            @Override
            public void onPacketPlayReceive(PacketPlayReceiveEvent event) {
                if (!antiVanilla.isEnabled()) return;
                if (event.getPacketType() != PacketType.Play.Client.INTERACT_ENTITY) return;

                int entityId;
                WrapperPlayClientInteractEntity.InteractAction action;
                try {
                    WrapperPlayClientInteractEntity wrapper = new WrapperPlayClientInteractEntity(event);
                    entityId = wrapper.getEntityId();
                    action = wrapper.getAction();
                } catch (Throwable ignored) {
                    return;
                }

                if (action != WrapperPlayClientInteractEntity.InteractAction.ATTACK) return;

                HitboxRegistry.Entry entry = HitboxRegistry.get(entityId);
                if (entry == null || entry.entity() == null) return;

                ModelEntity modelEntity = entry.entity();
                Entity base = modelEntity.getBaseEntity();
                if (base == null) return;

                UUID playerUuid = event.getUser().getUUID();
                if (playerUuid == null) return;
                Player player = Bukkit.getPlayer(playerUuid);
                if (player == null) return;

                if (!antiVanilla.isProtectedCustomMob(base)) return;

                boolean allowed = antiVanilla.canPlayerMeleeCustomMob(player);
                antiVanilla.recordHitboxAttack(base.getUniqueId(), playerUuid, !allowed);
            }
        };

        registeredPacketListener = PacketEvents.getAPI().getEventManager().registerListener(pktListener);
        plugin.getLogger().info("AntiVanillaCustomMob hooked into MagicPack3 3D HitboxPacketListener.");
    }

    public void unregister() {
        if (registeredPacketListener != null) {
            try {
                PacketEvents.getAPI().getEventManager().unregisterListener(registeredPacketListener);
            } catch (Throwable ignored) {}
            registeredPacketListener = null;
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onModelEntityDamage(ModelEntityDamageEvent event) {
        if (!antiVanilla.isEnabled()) return;
        Entity base = event.getBaseEntity();
        Player attacker = event.getAttacker();
        if (base == null || attacker == null) return;
        if (!antiVanilla.isProtectedCustomMob(base)) return;

        if (!antiVanilla.canPlayerMeleeCustomMob(attacker)) {
            event.setCancelled(true);
            antiVanilla.warnPlayer(attacker);
        }
    }
}
