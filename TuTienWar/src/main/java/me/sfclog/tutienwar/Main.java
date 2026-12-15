package me.sfclog.tutienwar;

import me.sfclog.tutienwar.command.WarAdminCommand;
import me.sfclog.tutienwar.command.WarCommand;
import me.sfclog.tutienwar.gui.WarMenuManager;
import me.sfclog.tutienwar.hook.EconomyHooks;
import me.sfclog.tutienwar.hook.LinhMachHooks;
import me.sfclog.tutienwar.hook.PlaceholderHook;
import me.sfclog.tutienwar.hook.TuTienBridge;
import me.sfclog.tutienwar.hook.WorldGuardHook;
import me.sfclog.tutienwar.listener.LinhMachListener;
import me.sfclog.tutienwar.listener.WarListener;
import me.sfclog.tutienwar.manager.LangManager;
import me.sfclog.tutienwar.manager.LinhMachManager;
import me.sfclog.tutienwar.manager.OverlordBuffManager;
import me.sfclog.tutienwar.manager.WarEventManager;
import me.sfclog.tutienwar.model.WarData;
import me.sfclog.tutienwar.storage.WarStorage;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class Main extends JavaPlugin {

    private LangManager lang;
    private TuTienBridge tuTienBridge;
    private WorldGuardHook worldGuardHook;
    private EconomyHooks economyHooks;
    private LinhMachHooks linhMachHooks;
    private WarStorage storage;
    private WarData warData;

    private OverlordBuffManager overlordBuffManager;
    private WarEventManager warManager;
    private LinhMachManager linhMachManager;
    private WarMenuManager menuManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        mergeMissingConfigDefaults();

        this.lang = new LangManager(this);
        this.lang.load();

        this.tuTienBridge = new TuTienBridge();
        this.worldGuardHook = new WorldGuardHook();
        this.worldGuardHook.setup();

        this.economyHooks = new EconomyHooks();
        this.economyHooks.setup();

        this.linhMachHooks = new LinhMachHooks();
        this.linhMachHooks.setup();

        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!economyHooks.hasVault() && economyHooks.setupVault()) {
                getLogger().info("Hooked Vault Economy provider after startup.");
            }
        }, 20L);

        this.storage = new WarStorage(this);
        this.storage.init();
        this.warData = this.storage.load();

        this.overlordBuffManager = new OverlordBuffManager(this);
        this.warManager = new WarEventManager(this);
        this.linhMachManager = new LinhMachManager(this);
        this.menuManager = new WarMenuManager(this);

        PluginCommand cmd = getCommand("tmwar");
        if (cmd != null) {
            WarCommand exec = new WarCommand(this);
            cmd.setExecutor(exec);
            cmd.setTabCompleter(exec);
        }
        PluginCommand adminCmd = getCommand("tmwaradmin");
        if (adminCmd != null) {
            WarAdminCommand exec = new WarAdminCommand(this);
            adminCmd.setExecutor(exec);
            adminCmd.setTabCompleter(exec);
        }

        WarListener warListener = new WarListener(this);
        getServer().getPluginManager().registerEvents(warListener, this);
        warListener.startNoFlyTask();

        LinhMachListener linhMachListener = new LinhMachListener(this);
        getServer().getPluginManager().registerEvents(linhMachListener, this);
        linhMachListener.startShiftTask();

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new PlaceholderHook(this).register();
            getLogger().info("Registered PlaceholderAPI expansion: %tmwar_*%");
        }

        this.overlordBuffManager.refreshAllOnline();
        this.overlordBuffManager.startTasks();
        this.warManager.startTickTask();
        this.menuManager.startAnimation();

        // Auto-sync TuTienCore max_linh_luc_regen & linh_khi_regen after breakthrough / setcanhgioi
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (getConfig().getBoolean("FixTuTienCoreStatsSync", true)) {
                tuTienBridge.syncOnlinePlayerStats();
            }
        }, 40L, 40L);

        getLogger().info("TuTienWar v" + getPluginMeta().getVersion() + " enabled! Hooked into TuTienCore ("
                + tuTienBridge.getAllGuilds().size() + " guilds, WG=" + worldGuardHook.isReady()
                + ", Vault=" + economyHooks.hasVault() + ", Score2=" + economyHooks.hasScore2()
                + ", GSit=" + linhMachHooks.isGsitReady()
                + ", MythicLib=" + linhMachHooks.isMythicLibReady()
                + ", PvPToggle=" + linhMachHooks.isPvpToggleReady()
                + ", LinhMachSpots=" + linhMachManager.getSpots().size() + ")");
    }

    @Override
    public void onDisable() {
        if (linhMachManager != null) linhMachManager.stopOnDisable();
        if (warManager != null) warManager.stopAllOnDisable();
        if (overlordBuffManager != null) overlordBuffManager.removeAllOnline();
        if (storage != null && warData != null) storage.saveSync(warData);
        getLogger().info("TuTienWar disabled cleanly.");
    }

    private void mergeMissingConfigDefaults() {
        File cfgFile = new File(getDataFolder(), "config.yml");
        if (!cfgFile.exists()) return;
        try (InputStream is = getResource("config.yml")) {
            if (is == null) return;
            YamlConfiguration disk = YamlConfiguration.loadConfiguration(cfgFile);
            YamlConfiguration def = YamlConfiguration.loadConfiguration(new InputStreamReader(is, StandardCharsets.UTF_8));
            boolean hadSpots = disk.isConfigurationSection("LinhMach.Spots")
                    && !disk.getConfigurationSection("LinhMach.Spots").getKeys(false).isEmpty();
            boolean changed = false;
            for (String key : def.getKeys(true)) {
                if (def.isConfigurationSection(key)) continue;
                if (hadSpots && key.startsWith("LinhMach.Spots.")) continue;
                if (!disk.isSet(key)) {
                    disk.set(key, def.get(key));
                    changed = true;
                }
            }
            if (changed) {
                disk.save(cfgFile);
                reloadConfig();
                getLogger().info("Merged missing default keys into config.yml (including LinhMach & PvP settings).");
            }
        } catch (Exception ex) {
            getLogger().warning("Failed to merge default config.yml keys: " + ex.getMessage());
        }
    }

    public LangManager getLang() { return lang; }
    public TuTienBridge getTuTienBridge() { return tuTienBridge; }
    public WorldGuardHook getWorldGuardHook() { return worldGuardHook; }
    public EconomyHooks getEconomyHooks() { return economyHooks; }
    public LinhMachHooks getLinhMachHooks() { return linhMachHooks; }
    public WarStorage getStorage() { return storage; }
    public WarData getWarData() { return warData; }
    public OverlordBuffManager getOverlordBuffManager() { return overlordBuffManager; }
    public WarEventManager getWarManager() { return warManager; }
    public LinhMachManager getLinhMachManager() { return linhMachManager; }
    public WarMenuManager getMenuManager() { return menuManager; }
}
