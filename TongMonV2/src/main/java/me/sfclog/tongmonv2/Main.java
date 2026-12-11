package me.sfclog.tongmonv2;

import me.sfclog.tongmonv2.command.TongMonAdminCommand;
import me.sfclog.tongmonv2.command.TongMonCommand;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.gui.GuiManager;
import me.sfclog.tongmonv2.hook.PlaceholderHook;
import me.sfclog.tongmonv2.hook.ScoreHook;
import me.sfclog.tongmonv2.hook.TuTienHook;
import me.sfclog.tongmonv2.hook.VaultHook;
import me.sfclog.tongmonv2.listener.ProtocolChatHookListener;
import me.sfclog.tongmonv2.listener.SectListener;
import me.sfclog.tongmonv2.manager.BuffManager;
import me.sfclog.tongmonv2.manager.ChatManager;
import me.sfclog.tongmonv2.manager.MissionManager;
import me.sfclog.tongmonv2.manager.SectManager;
import me.sfclog.tongmonv2.manager.VaultManager;
import me.sfclog.tongmonv2.manager.WarManager;
import me.sfclog.tongmonv2.storage.SectStorage;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class Main extends JavaPlugin {

    private static Main instance;

    private ConfigManager configManager;
    private VaultHook vaultHook;
    private ScoreHook scoreHook;
    private TuTienHook tuTienHook;
    private SectStorage storage;

    private SectManager sectManager;
    private BuffManager buffManager;
    private VaultManager vaultManager;
    private MissionManager missionManager;
    private WarManager warManager;
    private ChatManager chatManager;
    private GuiManager guiManager;
    private boolean protocolChatHooked = false;

    @Override
    public void onEnable() {
        instance = this;

        this.configManager = new ConfigManager(this);
        this.configManager.loadAll();

        // Setup external/internal hooks gracefully
        this.vaultHook = new VaultHook();
        this.vaultHook.setup();

        this.scoreHook = new ScoreHook();
        this.scoreHook.setup();

        this.tuTienHook = new TuTienHook();
        this.tuTienHook.setup();

        // Post-startup 1-tick retry in case Economy provider (e.g., XConomy) registers late
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!vaultHook.isReady() && vaultHook.setup()) {
                getLogger().info("Hooked Vault Economy provider after startup.");
            }
            if (!tuTienHook.isReady() && tuTienHook.setup()) {
                getLogger().info("Hooked TuTienCore after startup.");
            }
        }, 20L);

        // Storage & Managers
        this.storage = new SectStorage(this);
        this.storage.init();

        this.sectManager = new SectManager(this);
        this.buffManager = new BuffManager(this);
        this.vaultManager = new VaultManager(this);
        this.missionManager = new MissionManager(this);
        this.warManager = new WarManager(this);
        this.chatManager = new ChatManager(this);
        this.guiManager = new GuiManager(this);

        this.sectManager.load();

        // Commands
        PluginCommand mainCmd = getCommand("tongmonv2");
        if (mainCmd != null) {
            TongMonCommand exec = new TongMonCommand(this);
            mainCmd.setExecutor(exec);
            mainCmd.setTabCompleter(exec);
        }
        PluginCommand adminCmd = getCommand("tongmonv2admin");
        if (adminCmd != null) {
            TongMonAdminCommand exec = new TongMonAdminCommand(this);
            adminCmd.setExecutor(exec);
            adminCmd.setTabCompleter(exec);
        }

        // Listeners
        getServer().getPluginManager().registerEvents(new SectListener(this), this);
        if (Bukkit.getPluginManager().getPlugin("ProtocolChat") != null) {
            try {
                getServer().getPluginManager().registerEvents(new ProtocolChatHookListener(this), this);
                this.protocolChatHooked = true;
                getLogger().info("Hooked ProtocolChat PublicChatEvent for Sect/Ally chat!");
            } catch (Throwable t) {
                getLogger().warning("Could not hook ProtocolChat: " + t.getMessage());
            }
        }

        // PlaceholderAPI
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new PlaceholderHook(this).register();
            getLogger().info("Registered PlaceholderAPI expansion: %tongmonv2_*%");
        }

        // Background Tasks
        this.buffManager.applyAllOnline();
        this.buffManager.startTasks();
        this.missionManager.startPlaytimeTask();
        this.warManager.startTask();
        this.guiManager.startAnimationTask();

        long autoSaveSec = Math.max(60L, configManager.getConfig().getLong("Storage.AutoSaveSeconds", 300L));
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            vaultManager.saveAllLoadedVaults();
            Bukkit.getScheduler().runTaskAsynchronously(this, () -> storage.saveAllSync(sectManager.getAllSects()));
        }, autoSaveSec * 20L, autoSaveSec * 20L);

        getLogger().info("TongMonV2 v" + getPluginMeta().getVersion() + " enabled! (Vault=" + vaultHook.isReady()
                + ", Score2=" + scoreHook.isReady() + ", TuTienCore=" + tuTienHook.isReady()
                + ", ProtocolChat=" + protocolChatHooked + ", BaseData=" + storage.isUsingBaseData() + ")");
    }

    @Override
    public void onDisable() {
        if (buffManager != null) buffManager.removeAllOnline();
        if (warManager != null) {
            for (var w : new java.util.ArrayList<>(warManager.getActiveWars())) {
                warManager.endWar(w, false);
            }
        }
        if (sectManager != null) sectManager.saveAllSync();
        getLogger().info("TongMonV2 disabled cleanly.");
        instance = null;
    }

    public static Main getInstance() { return instance; }
    public ConfigManager getConfigManager() { return configManager; }
    public VaultHook getVaultHook() { return vaultHook; }
    public ScoreHook getScoreHook() { return scoreHook; }
    public TuTienHook getTuTienHook() { return tuTienHook; }
    public SectStorage getStorage() { return storage; }
    public SectManager getSectManager() { return sectManager; }
    public BuffManager getBuffManager() { return buffManager; }
    public VaultManager getVaultManager() { return vaultManager; }
    public MissionManager getMissionManager() { return missionManager; }
    public WarManager getWarManager() { return warManager; }
    public ChatManager getChatManager() { return chatManager; }
    public GuiManager getGuiManager() { return guiManager; }
    public boolean isProtocolChatHooked() { return protocolChatHooked; }
}
