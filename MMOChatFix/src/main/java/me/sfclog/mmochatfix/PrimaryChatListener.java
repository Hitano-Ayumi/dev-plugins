package me.sfclog.mmochatfix;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PrimaryChatListener implements Listener {

    private final MMOInputDispatcher dispatcher;

    public PrimaryChatListener(MMOInputDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPaperAsyncChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());

        if (this.dispatcher.wasRecentlyIntercepted(player.getUniqueId(), message)) {
            event.setCancelled(true);
            return;
        }

        if (this.dispatcher.tryDispatch(player, message)) {
            event.setCancelled(true);
        }
    }

    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLegacyAsyncPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        String message = event.getMessage();

        if (this.dispatcher.wasRecentlyIntercepted(player.getUniqueId(), message)) {
            event.setCancelled(true);
            return;
        }

        if (this.dispatcher.tryDispatch(player, message)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        this.dispatcher.clearPlayer(event.getPlayer().getUniqueId());
    }
}
