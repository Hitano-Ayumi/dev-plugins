package me.sfclog.tutienwar;

import me.sfclog.tutienwar.command.WarAdminCommand;
import me.sfclog.tutienwar.command.WarCommand;
import me.sfclog.tutienwar.gui.WarMenuManager;
import me.sfclog.tutienwar.hook.EconomyHooks;
import me.sfclog.tutienwar.hook.PlaceholderHook;
import me.sfclog.tutienwar.hook.TuTienBridge;
import me.sfclog.tutienwar.hook.WorldGuardHook;
import me.sfclog.tutienwar.listener.WarListener;
import me.sfclog.tutienwar.manager.LangManager;
import me.sfclog.tutienwar.manager.OverlordBuffManager;
import me.sfclog.tutienwar.manager.WarEventManager;
import me.sfclog.tutienwar.model.WarData;
import me.sfclog.tutienwar.storage.WarStorage;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class Main extends JavaPlugin {

    private LangManager lang;
    private TuTienBridge tuTienBridge;
    private WorldGuardHook worldGuardHook;
    private EconomyHooks economyHooks;
    private WarStorage storage;
    private WarData warData;

    private OverlordBuffManager overlordBuffManager;
    private WarEventManager warManager;
    private WarMenuManager menuManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();

        this.lang = new LangManager(this);
        this.lang.load();

        this.tuTienBridge = new TuTienBridge();
        this.worldGuardHook = new WorldGuardHook();
        this.worldGuardHook.setup();

        this.economyHooks = new EconomyHooks();
        this.economyHooks.setup();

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

        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new PlaceholderHook(this).register();
            getLogger().info("Registered PlaceholderAPI expansion: %tmwar_*%");
        }

        this.overlordBuffManager.refreshAllOnline();
        this.overlordBuffManager.startTasks();
        this.warManager.startTickTask();
        this.menuManager.startAnimation();

        getLogger().info("TuTienWar v" + getPluginMeta().getVersion() + " enabled! Hooked into TuTienCore ("
                + tuTienBridge.getAllGuilds().size() + " guilds, WG=" + worldGuardHook.isReady()
                + ", Vault=" + economyHooks.hasVault() + ", Score2=" + economyHooks.hasScore2() + ")");
    }

    @Override
    public void onDisable() {
        if (warManager != null) warManager.stopAllOnDisable();
        if (overlordBuffManager != null) overlordBuffManager.removeAllOnline();
        if (storage != null && warData != null) storage.saveSync(warData);
        getLogger().info("TuTienWar disabled cleanly.");
    }

    public LangManager getLang() { return lang; }
    public TuTienBridge getTuTienBridge() { return tuTienBridge; }
    public WorldGuardHook getWorldGuardHook() { return worldGuardHook; }
    public EconomyHooks getEconomyHooks() { return economyHooks; }
    public WarStorage getStorage() { return storage; }
    public WarData getWarData() { return warData; }
    public OverlordBuffManager getOverlordBuffManager() { return overlordBuffManager; }
    public WarEventManager getWarManager() { return warManager; }
    public WarMenuManager getMenuManager() { return menuManager; }
}
