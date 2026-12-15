package me.sfclog.tutiendokiep;

import me.sfclog.magicmenu.api.MagicMenuApi;
import me.sfclog.tutiendokiep.command.DoKiepAdminCommand;
import me.sfclog.tutiendokiep.command.DoKiepCommand;
import me.sfclog.tutiendokiep.config.EffectsConfig;
import me.sfclog.tutiendokiep.config.ItemsConfig;
import me.sfclog.tutiendokiep.config.MainConfig;
import me.sfclog.tutiendokiep.config.MessagesConfig;
import me.sfclog.tutiendokiep.data.ProfileManager;
import me.sfclog.tutiendokiep.dokiep.DoKiepService;
import me.sfclog.tutiendokiep.gui.DoKiepHubGui;
import me.sfclog.tutiendokiep.gui.HoiThuongGui;
import me.sfclog.tutiendokiep.gui.ThanhTayGui;
import me.sfclog.tutiendokiep.hook.EconomyHook;
import me.sfclog.tutiendokiep.hook.MMOItemsHook;
import me.sfclog.tutiendokiep.hook.MobHook;
import me.sfclog.tutiendokiep.hook.PapiExpansion;
import me.sfclog.tutiendokiep.hook.ScoreHook;
import me.sfclog.tutiendokiep.hook.TuTienHook;
import me.sfclog.tutiendokiep.hook.WorldGuardHook;
import me.sfclog.tutiendokiep.recovery.DaoThuongService;
import me.sfclog.tutiendokiep.recovery.ItemHookListener;
import me.sfclog.tutiendokiep.recovery.MythicTruMaListener;
import me.sfclog.tutiendokiep.recovery.TammaService;
import me.sfclog.tutiendokiep.recovery.TinhTamTask;
import me.sfclog.tutiendokiep.recovery.TruMaListener;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class Main extends JavaPlugin {

    private static Main instance;

    private MainConfig mainConfig;
    private ItemsConfig itemsConfig;
    private EffectsConfig effectsConfig;
    private MessagesConfig messagesConfig;

    private ProfileManager profileManager;
    private TuTienHook tuTienHook;
    private EconomyHook economyHook;
    private ScoreHook scoreHook;
    private WorldGuardHook worldGuardHook;
    private MMOItemsHook mmoItemsHook;
    private MobHook mobHook;

    private DoKiepService doKiepService;
    private TammaService tammaService;
    private DaoThuongService daoThuongService;
    private TinhTamTask tinhTamTask;

    private DoKiepHubGui doKiepHubGui;
    private ThanhTayGui thanhTayGui;
    private HoiThuongGui hoiThuongGui;

    @Override
    public void onEnable() {
        instance = this;

        if (!MagicMenuApi.initialized()) {
            MagicMenuApi.init(this);
        }

        // Load all 4 independent config files
        this.mainConfig = new MainConfig(this);
        this.itemsConfig = new ItemsConfig(this);
        this.effectsConfig = new EffectsConfig(this);
        this.messagesConfig = new MessagesConfig(this);
        reloadAllConfigsInternal();

        // Hooks
        this.tuTienHook = new TuTienHook(this);
        this.economyHook = new EconomyHook();
        this.economyHook.setup();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!economyHook.isReady() && economyHook.setup()) {
                getLogger().info("Hooked Vault Economy provider after startup.");
            }
        }, 20L);

        this.scoreHook = new ScoreHook();
        this.scoreHook.setup();

        this.worldGuardHook = new WorldGuardHook();
        this.worldGuardHook.setup();

        this.mmoItemsHook = new MMOItemsHook();
        this.mmoItemsHook.setup();

        this.mobHook = new MobHook();
        this.mobHook.setup();

        // Storage & Services
        this.profileManager = new ProfileManager(this);
        this.profileManager.init();

        this.tammaService = new TammaService(this);
        this.daoThuongService = new DaoThuongService(this);
        this.doKiepService = new DoKiepService(this);
        this.tinhTamTask = new TinhTamTask(this);

        // GUIs
        this.doKiepHubGui = new DoKiepHubGui(this);
        this.thanhTayGui = new ThanhTayGui(this);
        this.hoiThuongGui = new HoiThuongGui(this);

        // Listeners
        var pm = getServer().getPluginManager();
        pm.registerEvents(new DoKiepCommand(this), this);
        pm.registerEvents(this.doKiepService, this);
        pm.registerEvents(new TruMaListener(this), this);
        pm.registerEvents(new ItemHookListener(this), this);
        if (this.mobHook.isMythicMobsReady()) {
            pm.registerEvents(new MythicTruMaListener(this), this);
        }

        // Admin command
        PluginCommand adminCmd = getCommand("tdk");
        if (adminCmd != null) {
            DoKiepAdminCommand exec = new DoKiepAdminCommand(this);
            adminCmd.setExecutor(exec);
            adminCmd.setTabCompleter(exec);
        }

        // PlaceholderAPI
        if (pm.getPlugin("PlaceholderAPI") != null) {
            new PapiExpansion(this).register();
            getLogger().info("Registered PlaceholderAPI expansion: %tutiendokiep_*%");
        }

        // Start background sync & Tinh Tam tasks
        this.tinhTamTask.start();

        getLogger().info("TuTienDoKiep v" + getPluginMeta().getVersion() + " enabled! Hooks: "
                + "BaseData=" + profileManager.isUsingBaseData()
                + ", Vault=" + economyHook.isReady()
                + ", Score2=" + scoreHook.isReady()
                + ", WG=" + worldGuardHook.isReady()
                + ", MMOItems=" + mmoItemsHook.isReady()
                + ", MyThatMobs2=" + mobHook.isMyThatMobsReady()
                + ", MythicMobs=" + mobHook.isMythicMobsReady());
    }

    @Override
    public void onDisable() {
        if (tinhTamTask != null) tinhTamTask.stop();
        if (doKiepService != null) doKiepService.abortAllOnDisable();
        if (profileManager != null) profileManager.flushAllSync();
        instance = null;
        getLogger().info("TuTienDoKiep disabled cleanly.");
    }

    public void reloadAllConfigs() {
        reloadAllConfigsInternal();
        if (tinhTamTask != null) {
            tinhTamTask.start();
        }
    }

    private void reloadAllConfigsInternal() {
        mainConfig.load();
        itemsConfig.load();
        effectsConfig.load();
        messagesConfig.load();
    }

    public static Main getInstance() { return instance; }
    public MainConfig getMainConfig() { return mainConfig; }
    public ItemsConfig getItemsConfig() { return itemsConfig; }
    public EffectsConfig getEffectsConfig() { return effectsConfig; }
    public MessagesConfig getMessagesConfig() { return messagesConfig; }
    public ProfileManager getProfileManager() { return profileManager; }
    public TuTienHook getTuTienHook() { return tuTienHook; }
    public EconomyHook getEconomyHook() { return economyHook; }
    public ScoreHook getScoreHook() { return scoreHook; }
    public WorldGuardHook getWorldGuardHook() { return worldGuardHook; }
    public MMOItemsHook getMMOItemsHook() { return mmoItemsHook; }
    public MobHook getMobHook() { return mobHook; }
    public DoKiepService getDoKiepService() { return doKiepService; }
    public TammaService getTammaService() { return tammaService; }
    public DaoThuongService getDaoThuongService() { return daoThuongService; }
    public DoKiepHubGui getDoKiepHubGui() { return doKiepHubGui; }
    public ThanhTayGui getThanhTayGui() { return thanhTayGui; }
    public HoiThuongGui getHoiThuongGui() { return hoiThuongGui; }
}
