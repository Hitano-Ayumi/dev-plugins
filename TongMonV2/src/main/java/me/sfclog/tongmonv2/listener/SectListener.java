package me.sfclog.tongmonv2.listener;

import io.papermc.paper.event.player.AsyncChatEvent;
import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.gui.SectGui;
import me.sfclog.tongmonv2.manager.VaultManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.TextUtil;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.InventoryHolder;

public class SectListener implements Listener {

    private final Main plugin;

    public SectListener(Main plugin) {
        this.plugin = plugin;
    }

    /**
     * Unifies /tongmon (from legacy TuTienCore) cleanly into TongMonV2 when enabled in config.yml.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLegacyCommand(PlayerCommandPreprocessEvent e) {
        if (!plugin.getConfigManager().getConfig().getBoolean("Commands.InterceptLegacyTongMon", true)) return;
        String raw = e.getMessage();
        if (raw == null) return;
        String lower = raw.toLowerCase();
        if (lower.equals("/tongmon") || lower.equals("/tutiencore:tongmon")) {
            e.setMessage("/tongmonv2");
        } else if (lower.startsWith("/tongmon ")) {
            e.setMessage("/tongmonv2 " + raw.substring(9));
        } else if (lower.startsWith("/tutiencore:tongmon ")) {
            e.setMessage("/tongmonv2 " + raw.substring(20));
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Sect sect = plugin.getSectManager().getSectByPlayer(p.getUniqueId());
        if (sect != null) {
            SectMember m = sect.getMember(p.getUniqueId());
            if (m != null && !p.getName().equals(m.getName())) {
                m.setName(p.getName());
                plugin.getSectManager().save(sect);
            }
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) plugin.getBuffManager().applyBuffs(p);
            }, 10L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        plugin.getBuffManager().removeBuffs(p);
        plugin.getBuffManager().hideBossBarsFor(p);
        plugin.getWarManager().hideWarBossBarsFor(p);
        plugin.getChatManager().clearMode(p.getUniqueId());
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        InventoryHolder holder = e.getInventory().getHolder();
        if (holder instanceof SectGui gui) {
            gui.handleClick(e);
        } else if (holder instanceof VaultManager.VaultHolder vh) {
            plugin.getVaultManager().handleVaultClick(e, vh);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent e) {
        InventoryHolder holder = e.getInventory().getHolder();
        if (holder instanceof SectGui) {
            e.setCancelled(true);
        } else if (holder instanceof VaultManager.VaultHolder vh) {
            plugin.getVaultManager().handleVaultDrag(e, vh);
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent e) {
        InventoryHolder holder = e.getInventory().getHolder();
        if (holder instanceof VaultManager.VaultHolder vh) {
            plugin.getVaultManager().saveVault(vh);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = null;
        if (e.getDamager() instanceof Player p) {
            attacker = p;
        } else if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player p) {
            attacker = p;
        }
        if (attacker == null || attacker.getUniqueId().equals(victim.getUniqueId())) return;

        if (plugin.getWarManager().shouldBlockFriendlyFire(attacker, victim)) {
            e.setCancelled(true);
            plugin.getConfigManager().send(attacker, "Diplomacy.FriendlyFireBlocked");
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player victim = e.getEntity();
        Sect vSect = plugin.getSectManager().getSectByPlayer(victim.getUniqueId());
        if (vSect != null && plugin.getWarManager().getActiveWar(vSect.getId()) != null
                && plugin.getConfigManager().getConfig().getBoolean("War.KeepInventoryInWar", true)) {
            e.setKeepInventory(true);
            e.getDrops().clear();
            e.setKeepLevel(true);
            e.setDroppedExp(0);
            victim.sendMessage(TextUtil.comp(plugin.getConfigManager().getPrefix()
                    + "&#48FB6A✦ &fHộ Mệnh Pháp Trận đã bảo vệ toàn bộ vật phẩm khi tử trận trong Tông Môn Chiến!"));
        }

        Player killer = victim.getKiller();
        if (killer != null && !killer.getUniqueId().equals(victim.getUniqueId())) {
            plugin.getWarManager().recordWarKill(killer, victim);
        }
    }

    /**
     * Fallback chat listener used ONLY when ProtocolChat is not installed.
     * When ProtocolChat IS installed, ProtocolChatHookListener handles PublicChatEvent cleanly.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        if (plugin.isProtocolChatHooked()) return;
        String plain = PlainTextComponentSerializer.plainText().serialize(e.message());
        if (plugin.getChatManager().handleIncomingChat(e.getPlayer(), plain)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMobKill(EntityDeathEvent e) {
        if (e.getEntity() instanceof Player) return;
        Player killer = e.getEntity().getKiller();
        if (killer != null) {
            plugin.getMissionManager().recordProgress(killer, "KILL_MOB", 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent e) {
        plugin.getMissionManager().recordProgress(e.getPlayer(), "MINE_BLOCK", 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            plugin.getMissionManager().recordProgress(e.getPlayer(), "FISH", 1);
        }
    }
}
