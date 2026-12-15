package me.sfclog.smpitemsync;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class Main extends JavaPlugin {

    private static Main instance;
    private BlockedConsumableListener blockedConsumableListener;
    private AntiVanillaCustomMobListener antiVanillaListener;
    private BlockedVanillaElytraListener blockedElytraListener;
    private BlockedWarMobilityListener blockedWarMobilityListener;
    private MagicPackHitboxBridge magicPackHitboxBridge;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        mergeMissingConfigDefaults();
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
        getLogger().info("SMPItemSync v" + getPluginMeta().getVersion() + " anti-vanilla protection active (Mob="
                + antiVanillaListener.isEnabled() + ", WarPvP=" + antiVanillaListener.isPvpEnabled() + ").");

        if (Bukkit.getPluginManager().isPluginEnabled("MagicPacks") && Bukkit.getPluginManager().isPluginEnabled("packetevents")) {
            try {
                magicPackHitboxBridge = new MagicPackHitboxBridge(this, antiVanillaListener);
            } catch (Throwable t) {
                getLogger().warning("Could not initialize MagicPack3 hitbox bridge: " + t.getMessage());
            }
        }

        blockedElytraListener = new BlockedVanillaElytraListener(this);
        Bukkit.getPluginManager().registerEvents(blockedElytraListener, this);
        getLogger().info("SMPItemSync v" + getPluginMeta().getVersion() + " elytra blocker active (enabled=" + blockedElytraListener.isEnabled() + ").");

        blockedWarMobilityListener = new BlockedWarMobilityListener(this);
        Bukkit.getPluginManager().registerEvents(blockedWarMobilityListener, this);
        getLogger().info("SMPItemSync v" + getPluginMeta().getVersion() + " war mobility (Spear/Lunge/Riptide) blocker active (enabled=" + blockedWarMobilityListener.isEnabled() + ").");
    }

    @Override
    public void onDisable() {
        if (blockedWarMobilityListener != null) {
            blockedWarMobilityListener.shutdown();
            blockedWarMobilityListener = null;
        }
        if (magicPackHitboxBridge != null) {
            magicPackHitboxBridge.unregister();
            magicPackHitboxBridge = null;
        }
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
            if (blockedElytraListener != null) {
                blockedElytraListener.reload();
            }
            if (blockedWarMobilityListener != null) {
                blockedWarMobilityListener.reload();
            }
            sender.sendMessage(BlockedConsumableListener.colorize(
                getConfig().getString("Prefix", "") + getConfig().getString("Messages.Reloaded", "&aĐã tải lại cấu hình!")));
            return true;
        }
        sender.sendMessage(BlockedConsumableListener.colorize(
            getConfig().getString("Prefix", "") + "&fDùng &e/smpitemsync reload &fđể tải lại cấu hình (" +
            (blockedConsumableListener != null ? blockedConsumableListener.getBlockedCount() : 0) + " đan bị chặn, AntiVanillaMob=" +
            (antiVanillaListener != null && antiVanillaListener.isEnabled() ? "&aBẬT" : "&cTẮT") + "&f, AntiVanillaPvP=" +
            (antiVanillaListener != null && antiVanillaListener.isPvpEnabled() ? "&aBẬT" : "&cTẮT") + "&f, ChặnElytra=" +
            (blockedElytraListener != null && blockedElytraListener.isEnabled() ? "&aBẬT" : "&cTẮT") + "&f, ChặnGiáo=" +
            (blockedWarMobilityListener != null && blockedWarMobilityListener.isEnabled() ? "&aBẬT" : "&cTẮT") + "&f)."));
        return true;
    }

    private void mergeMissingConfigDefaults() {
        File cfgFile = new File(getDataFolder(), "config.yml");
        if (!cfgFile.exists()) return;
        try (InputStream is = getResource("config.yml")) {
            if (is == null) return;
            YamlConfiguration disk = YamlConfiguration.loadConfiguration(cfgFile);
            YamlConfiguration def = YamlConfiguration.loadConfiguration(new InputStreamReader(is, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String key : def.getKeys(true)) {
                if (def.isConfigurationSection(key)) continue;
                if (!disk.isSet(key)) {
                    disk.set(key, def.get(key));
                    changed = true;
                }
            }
            if (changed) {
                disk.save(cfgFile);
                reloadConfig();
                getLogger().info("Merged missing default keys into SMPItemSync config.yml (including AntiVanillaWarPvP).");
            }
        } catch (Exception ex) {
            getLogger().warning("Failed to merge default config.yml keys: " + ex.getMessage());
        }
    }

    public static Main getInstance() {
        return instance;
    }
}
