package me.sfclog.smpitemsync;

import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.api.event.item.ConsumableConsumedEvent;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.ItemStack;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BlockedConsumableListener implements Listener {

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");

    private final Main plugin;
    private final Set<String> blockedIds = new HashSet<>();
    private final Map<UUID, Long> notifyCooldown = new ConcurrentHashMap<>();
    private boolean enabled = true;
    private String blockedMessage = "&8(&#48FB6A&lᴛᴜ ᴛɪêɴ&8) &cVật phẩm đan dược tăng Linh Khí này đã bị khóa sử dụng!";

    public BlockedConsumableListener(Main plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        blockedIds.clear();
        enabled = plugin.getConfig().getBoolean("BlockedConsumables.Enabled", true);
        String prefix = plugin.getConfig().getString("Prefix", "&8(&#48FB6A&lᴛᴜ ᴛɪêɴ&8) &f");
        String msg = plugin.getConfig().getString("Messages.BlockedConsumable",
                "&cĐan dược tăng Linh Khí này hiện đã bị khóa sử dụng!");
        blockedMessage = colorize(prefix + msg);
        List<String> list = plugin.getConfig().getStringList("BlockedConsumables.ItemIDs");
        for (String id : list) {
            if (id != null && !id.isBlank()) {
                blockedIds.add(id.trim().toUpperCase(Locale.ROOT));
            }
        }
        plugin.getLogger().info("BlockedConsumables loaded: enabled=" + enabled + ", count=" + blockedIds.size() + " " + blockedIds);
    }

    public int getBlockedCount() {
        return blockedIds.size();
    }

    private boolean isBlockedItem(ItemStack item) {
        if (!enabled || item == null || item.getType().isAir() || blockedIds.isEmpty()) {
            return false;
        }
        String mmoId = MMOItems.getID(item);
        if (mmoId == null || mmoId.isEmpty()) {
            return false;
        }
        return blockedIds.contains(mmoId.toUpperCase(Locale.ROOT));
    }

    private void notifyPlayer(Player player) {
        if (player == null) return;
        long now = System.currentTimeMillis();
        Long last = notifyCooldown.get(player.getUniqueId());
        if (last != null && (now - last) < 1000L) {
            return;
        }
        notifyCooldown.put(player.getUniqueId(), now);
        player.sendMessage(blockedMessage);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (!enabled) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("smpitemsync.bypass")) {
            return;
        }
        ItemStack item = event.getItem();
        if (isBlockedItem(item)) {
            event.setCancelled(true);
            event.setUseItemInHand(Event.Result.DENY);
            event.setUseInteractedBlock(Event.Result.DENY);
            notifyPlayer(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (player.hasPermission("smpitemsync.bypass")) {
            return;
        }
        if (isBlockedItem(event.getItem())) {
            event.setCancelled(true);
            notifyPlayer(player);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onMMOItemConsume(ConsumableConsumedEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        if (player != null && player.hasPermission("smpitemsync.bypass")) {
            return;
        }
        if (event.getMMOItem() != null) {
            String id = event.getMMOItem().getId();
            if (id != null && blockedIds.contains(id.toUpperCase(Locale.ROOT))) {
                event.setCancelled(true);
                event.setConsume(false);
                notifyPlayer(player);
            }
        }
    }

    @SuppressWarnings("deprecation")
    public static String colorize(String text) {
        if (text == null) return "";
        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String hex = matcher.group(1);
            StringBuilder rep = new StringBuilder("§x");
            for (char c : hex.toCharArray()) {
                rep.append('§').append(c);
            }
            matcher.appendReplacement(sb, rep.toString());
        }
        matcher.appendTail(sb);
        return ChatColor.translateAlternateColorCodes('&', sb.toString());
    }
}
