package me.sfclog.tongmonv2.listener;

import me.sfclog.protocolchat.api.PublicChatEvent;
import me.sfclog.tongmonv2.Main;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/**
 * Hooks ProtocolChat's PublicChatEvent (just like TuTienCore) so Sect/Ally chat
 * and interactive GUI chat prompts cleanly suppress global broadcasts.
 */
public class ProtocolChatHookListener implements Listener {

    private final Main plugin;

    public ProtocolChatHookListener(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProtocolPublicChat(PublicChatEvent e) {
        if (e.getSender() == null || e.getMessage() == null) return;
        if (plugin.getChatManager().handleIncomingChat(e.getSender(), e.getMessage())) {
            e.setCancelled(true);
        }
    }
}
