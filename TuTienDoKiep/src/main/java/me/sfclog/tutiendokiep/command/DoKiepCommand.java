package me.sfclog.tutiendokiep.command;

import me.sfclog.tutiendokiep.Main;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Locale;

/**
 * Intercepts /dokiep and /tutiencore:dokiep (plus configured aliases like /loikiep) at HIGHEST priority
 * and routes cleanly to TuTienDoKiep's Hub GUI / sub-GUIs without touching TuTienCore's /tutien small-stage upgrades.
 */
public class DoKiepCommand implements Listener {

    private final Main plugin;

    public DoKiepCommand(Main plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        String raw = event.getMessage().trim();
        if (!raw.startsWith("/")) return;

        String[] parts = raw.substring(1).split("\\s+");
        if (parts.length == 0) return;

        String cmd = parts[0].toLowerCase(Locale.ROOT);
        int colon = cmd.indexOf(':');
        String stripped = colon >= 0 ? cmd.substring(colon + 1) : cmd;
        String ns = colon >= 0 ? cmd.substring(0, colon) : "";

        // Intercept /dokiep, /tutiencore:dokiep, and configured aliases
        if (!plugin.getMainConfig().isInterceptedCommand(stripped)) return;
        if (!ns.isEmpty() && !ns.equals("tutiencore") && !ns.equals("tutiendokiep")) return;

        Player player = event.getPlayer();
        event.setCancelled(true);

        if (!player.hasPermission("tutiendokiep.use")) {
            plugin.getMessagesConfig().send(player, "common.no_permission");
            return;
        }

        if (parts.length >= 2) {
            String sub = parts[1].toLowerCase(Locale.ROOT);
            switch (sub) {
                case "thanhtay", "tamma", "cleanse" -> {
                    plugin.getThanhTayGui().open(player);
                    return;
                }
                case "hoithuong", "daothuong", "cooldown" -> {
                    plugin.getHoiThuongGui().open(player);
                    return;
                }
                case "start", "batdau" -> {
                    plugin.getDoKiepService().attemptStart(player);
                    return;
                }
                default -> {
                    // Fall through to open Hub GUI
                }
            }
        }

        plugin.getDoKiepHubGui().open(player);
    }
}
