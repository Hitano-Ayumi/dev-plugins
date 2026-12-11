package me.sfclog.mmochatfix;

import me.sfclog.protocolchat.api.PublicChatEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Layer 2 fallback in case ProtocolChat is dynamically reloaded and ends up
 * registered ahead of MMOChatFix on AsyncChatEvent / AsyncPlayerChatEvent.
 */
public final class ProtocolChatFallbackListener implements Listener {

    private final MMOInputDispatcher dispatcher;

    public ProtocolChatFallbackListener(MMOInputDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProtocolPublicChat(PublicChatEvent event) {
        Player sender = event.getSender();
        if (sender == null) {
            return;
        }
        String message = event.getMessage();
        if (message == null) {
            return;
        }

        if (this.dispatcher.wasRecentlyIntercepted(sender.getUniqueId(), message)) {
            event.setCancelled(true);
            return;
        }

        if (this.dispatcher.tryDispatch(sender, message)) {
            event.setCancelled(true);
        }
    }
}
