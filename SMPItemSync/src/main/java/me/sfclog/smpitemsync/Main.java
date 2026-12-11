package me.sfclog.smpitemsync;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

public class Main extends JavaPlugin {

    private static Main instance;
    private BlockedConsumableListener blockedConsumableListener;
    private AntiVanillaCustomMobListener antiVanillaListener;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        if (Bukkit.getPluginManager().isPluginEnabled("ParadoxEnchant")) {
            Bukkit.getPluginManager().registerEvents(new ReforgeSyncListener(this), this);
            getLogger().info("SMPItemSync v" + getPluginMeta().getVersion() + " enabled (ParadoxEnchant revision-sync hook active).");
        } else {
            getLogger().warning("ParadoxEnchant not found; revision-sync hook skipped.");
        }

        blockedConsumableListener = new BlockedConsumableListener(this);
        Bukkit.getPluginManager().registerEvents(blockedConsumableListener, this);
        getLogger().info("SMPItemSync v" + getPluginMeta().getVersion() + " consumable blocker active (" + blockedConsumableListener.getBlockedCount() + " blocked IDs).");

        antiVanillaListener = new AntiVanillaCustomMobListener(this);
        Bukkit.getPluginManager().registerEvents(antiVanillaListener, this);
        getLogger().info("SMPItemSync v" + getPluginMeta().getVersion() + " anti-vanilla custom mob protection active (enabled=" + antiVanillaListener.isEnabled() + ").");
    }

    @Override
    public void onDisable() {
        instance = null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("smpitemsync.admin")) {
            sender.sendMessage(BlockedConsumableListener.colorize(
                getConfig().getString("Prefix", "") + getConfig().getString("Messages.NoPermission", "&cBạn không có quyền!")));
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            if (blockedConsumableListener != null) {
                blockedConsumableListener.reload();
            }
            if (antiVanillaListener != null) {
                antiVanillaListener.reload();
            }
            sender.sendMessage(BlockedConsumableListener.colorize(
                getConfig().getString("Prefix", "") + getConfig().getString("Messages.Reloaded", "&aĐã tải lại cấu hình!")));
            return true;
        }
        sender.sendMessage(BlockedConsumableListener.colorize(
            getConfig().getString("Prefix", "") + "&fDùng &e/smpitemsync reload &fđể tải lại cấu hình (" +
            (blockedConsumableListener != null ? blockedConsumableListener.getBlockedCount() : 0) + " đan bị chặn, AntiVanilla=" +
            (antiVanillaListener != null && antiVanillaListener.isEnabled() ? "&aBẬT" : "&cTẮT") + "&f)."));
        return true;
    }

    public static Main getInstance() {
        return instance;
    }
}
