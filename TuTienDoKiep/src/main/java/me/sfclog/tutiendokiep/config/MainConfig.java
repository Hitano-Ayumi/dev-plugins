package me.sfclog.tutiendokiep.config;

import me.sfclog.tutiendokiep.Main;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;

public class MainConfig {

    public enum CurrencyType {
        MONEY,
        LINHTHACH,
        CANDY;

        public static CurrencyType parse(String s) {
            if (s == null) return null;
            return switch (s.trim().toUpperCase(Locale.ROOT)) {
                case "MONEY", "VAULT", "TIEN", "$" -> MONEY;
                case "LINHTHACH", "LINH_THACH", "LT" -> LINHTHACH;
                case "CANDY", "KEO" -> CANDY;
                default -> null;
            };
        }
    }

    public record ThanhTayOption(boolean enabled, double cost, int reduceAmount) {}

    public record HoiThuongOption(boolean enabled, double cost) {}

    public static final class RealmConfig {
        public final int weight;
        public final String displayName;
        public final double linhKhiLossPercent;
        public final int tamMaGain;
        public final int ngoDaoGain;
        public final long daoThuongSeconds;
        public final double daoThuongReducePercent;
        public final Map<CurrencyType, ThanhTayOption> thanhTayOptions = new LinkedHashMap<>();
        public final Map<CurrencyType, HoiThuongOption> hoiThuongOptions = new LinkedHashMap<>();

        public RealmConfig(int weight, String displayName, double linhKhiLossPercent,
                           int tamMaGain, int ngoDaoGain, long daoThuongSeconds, double daoThuongReducePercent) {
            this.weight = weight;
            this.displayName = displayName;
            this.linhKhiLossPercent = linhKhiLossPercent;
            this.tamMaGain = tamMaGain;
            this.ngoDaoGain = ngoDaoGain;
            this.daoThuongSeconds = daoThuongSeconds;
            this.daoThuongReducePercent = daoThuongReducePercent;
        }
    }

    public record TruMaMobRule(String id, String prefix, String displayName, int tierWeight,
                               int tamMaReduce, long killCooldownSec) {}

    public record TruMaBossRule(String id, String internalName, String displayName, int tierWeight,
                                int tamMaReduce, long cooldownReduceSec) {}

    private final Main plugin;
    private YamlConfiguration cfg;

    // General
    private final List<String> dokiepRegions = new ArrayList<>();
    private final Set<Integer> blockedTargetRealms = new HashSet<>();
    private final Set<String> interceptCommands = new HashSet<>();
    private int dokiepDurationSeconds = 8;
    private int lightningIntervalTicks = 20;
    private boolean sitDuringDoKiep = true;
    private boolean freezeMovementDuringDoKiep = true;
    private String quitDuringDoKiepAction = "FAIL";
    private boolean broadcastSuccess = true;
    private boolean broadcastTauHoa = true;

    // Ngo Dao & Tam Ma
    private double ngoDaoRateMultiplier = 0.5;
    private int ngoDaoPityThreshold = 100;
    private int tamMaLockThreshold = 100;
    private final NavigableMap<Integer, Double> tamMaPenaltyThresholds = new TreeMap<>();

    // Tinh Tam
    private boolean tinhTamEnabled = true;
    private int tinhTamIntervalSeconds = 120;
    private int tinhTamStandingReduce = 1;
    private int tinhTamSittingReduce = 2;

    // Realms
    private RealmConfig defaultRealm;
    private final Map<Integer, RealmConfig> realms = new LinkedHashMap<>();

    // Tru Ma
    private boolean truMaEnabled = true;
    private final List<TruMaMobRule> myThatMobRules = new ArrayList<>();
    private final List<TruMaBossRule> mythicBossRules = new ArrayList<>();

    public MainConfig(Main plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "config.yml");
        if (!file.exists()) {
            plugin.saveResource("config.yml", false);
        }
        mergeMissingDefaults(file, "config.yml");
        this.cfg = YamlConfiguration.loadConfiguration(file);
        parse();
    }

    static void mergeMissingDefaults(File diskFile, String resourceName) {
        if (!diskFile.exists()) return;
        try (InputStream is = Main.getInstance().getResource(resourceName)) {
            if (is == null) return;
            YamlConfiguration disk = YamlConfiguration.loadConfiguration(diskFile);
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
                disk.save(diskFile);
            }
        } catch (Exception ignored) {}
    }

    private void parse() {
        dokiepRegions.clear();
        for (String r : cfg.getStringList("general.dokiep_regions")) {
            if (r != null && !r.isBlank()) dokiepRegions.add(r.trim());
        }
        if (dokiepRegions.isEmpty()) {
            dokiepRegions.addAll(List.of("dokiep", "dokiep1", "dokiep2"));
        }

        blockedTargetRealms.clear();
        for (int w : cfg.getIntegerList("general.blocked_target_realms")) {
            blockedTargetRealms.add(w);
        }

        interceptCommands.clear();
        for (String c : cfg.getStringList("general.intercept_commands")) {
            if (c != null && !c.isBlank()) interceptCommands.add(c.trim().toLowerCase(Locale.ROOT));
        }
        if (interceptCommands.isEmpty()) {
            interceptCommands.add("dokiep");
            interceptCommands.add("loikiep");
        }

        dokiepDurationSeconds = Math.max(2, cfg.getInt("general.dokiep_duration_seconds", 8));
        lightningIntervalTicks = Math.max(5, cfg.getInt("general.lightning_interval_ticks", 20));
        sitDuringDoKiep = cfg.getBoolean("general.sit_during_dokiep", true);
        freezeMovementDuringDoKiep = cfg.getBoolean("general.freeze_movement_during_dokiep", true);
        quitDuringDoKiepAction = cfg.getString("general.quit_during_dokiep_action", "FAIL").trim().toUpperCase(Locale.ROOT);
        broadcastSuccess = cfg.getBoolean("general.broadcast_success", true);
        broadcastTauHoa = cfg.getBoolean("general.broadcast_tau_hoa", true);

        ngoDaoRateMultiplier = cfg.getDouble("ngo_dao.rate_multiplier", 0.5);
        ngoDaoPityThreshold = Math.max(1, cfg.getInt("ngo_dao.pity_guaranteed_threshold", 100));
        tamMaLockThreshold = Math.max(1, cfg.getInt("tam_ma.lock_threshold", 100));

        tamMaPenaltyThresholds.clear();
        ConfigurationSection penSec = cfg.getConfigurationSection("tam_ma.linhkhi_penalty_thresholds");
        if (penSec != null) {
            for (String key : penSec.getKeys(false)) {
                try {
                    int thresh = Integer.parseInt(key.trim());
                    double pct = Math.max(0.0, Math.min(95.0, penSec.getDouble(key, 0.0)));
                    tamMaPenaltyThresholds.put(thresh, pct);
                } catch (NumberFormatException ignored) {}
            }
        }
        if (tamMaPenaltyThresholds.isEmpty()) {
            tamMaPenaltyThresholds.put(0, 0.0);
            tamMaPenaltyThresholds.put(20, 20.0);
            tamMaPenaltyThresholds.put(40, 40.0);
            tamMaPenaltyThresholds.put(60, 55.0);
            tamMaPenaltyThresholds.put(80, 70.0);
            tamMaPenaltyThresholds.put(100, 80.0);
        }

        tinhTamEnabled = cfg.getBoolean("tinh_tam.enabled", true);
        tinhTamIntervalSeconds = Math.max(10, cfg.getInt("tinh_tam.interval_seconds", 120));
        tinhTamStandingReduce = Math.max(0, cfg.getInt("tinh_tam.standing_reduce", 1));
        tinhTamSittingReduce = Math.max(0, cfg.getInt("tinh_tam.sitting_reduce", 2));

        // Realms
        realms.clear();
        ConfigurationSection defSec = cfg.getConfigurationSection("realms.default");
        defaultRealm = parseRealm(0, defSec);

        ConfigurationSection realmSec = cfg.getConfigurationSection("realms");
        if (realmSec != null) {
            for (String key : realmSec.getKeys(false)) {
                if (key.equalsIgnoreCase("default")) continue;
                try {
                    int w = Integer.parseInt(key.trim());
                    realms.put(w, parseRealm(w, realmSec.getConfigurationSection(key)));
                } catch (NumberFormatException ignored) {}
            }
        }

        // Tru Ma
        truMaEnabled = cfg.getBoolean("tru_ma.enabled", true);
        myThatMobRules.clear();
        ConfigurationSection mobSec = cfg.getConfigurationSection("tru_ma.mythatmobs2");
        if (mobSec != null) {
            for (String id : mobSec.getKeys(false)) {
                ConfigurationSection sub = mobSec.getConfigurationSection(id);
                if (sub == null) continue;
                String prefix = sub.getString("prefix", id).trim().toLowerCase(Locale.ROOT);
                String name = sub.getString("display_name", id);
                int tier = sub.getInt("tier_weight", 1);
                int reduce = Math.max(1, sub.getInt("tamma_reduce", 2));
                long cd = Math.max(0L, sub.getLong("kill_cooldown_seconds", 15L));
                myThatMobRules.add(new TruMaMobRule(id, prefix, name, tier, reduce, cd));
            }
        }

        mythicBossRules.clear();
        ConfigurationSection bossSec = cfg.getConfigurationSection("tru_ma.mythicmobs");
        if (bossSec != null) {
            for (String id : bossSec.getKeys(false)) {
                ConfigurationSection sub = bossSec.getConfigurationSection(id);
                if (sub == null) continue;
                String internal = sub.getString("internal_name", id).trim();
                String name = sub.getString("display_name", internal);
                int tier = sub.getInt("tier_weight", 1);
                int reduce = Math.max(1, sub.getInt("tamma_reduce", 15));
                long cdRed = Math.max(0L, sub.getLong("cooldown_reduce_seconds", 120L));
                mythicBossRules.add(new TruMaBossRule(id, internal, name, tier, reduce, cdRed));
            }
        }
    }

    private RealmConfig parseRealm(int weight, ConfigurationSection sec) {
        if (sec == null) {
            RealmConfig fallback = new RealmConfig(weight, "Cảnh Giới " + weight, 25.0, 25, 15, 600L, 40.0);
            fallback.thanhTayOptions.put(CurrencyType.MONEY, new ThanhTayOption(true, 1_000_000.0, 25));
            fallback.thanhTayOptions.put(CurrencyType.LINHTHACH, new ThanhTayOption(true, 15.0, 25));
            fallback.thanhTayOptions.put(CurrencyType.CANDY, new ThanhTayOption(true, 20.0, 25));
            fallback.hoiThuongOptions.put(CurrencyType.MONEY, new HoiThuongOption(true, 1_000_000.0));
            fallback.hoiThuongOptions.put(CurrencyType.LINHTHACH, new HoiThuongOption(true, 15.0));
            fallback.hoiThuongOptions.put(CurrencyType.CANDY, new HoiThuongOption(true, 20.0));
            return fallback;
        }
        String name = sec.getString("display_name", "Cảnh Giới " + weight);
        double loss = Math.max(0.0, Math.min(100.0, sec.getDouble("linh_khi_loss_percent", 25.0)));
        int tmGain = Math.max(0, sec.getInt("tam_ma_gain", 25));
        int ndGain = Math.max(0, sec.getInt("ngo_dao_gain", 15));
        long dtSec = Math.max(0L, sec.getLong("dao_thuong_seconds", 600L));
        double dtReduce = Math.max(0.0, Math.min(95.0, sec.getDouble("dao_thuong_reduce_percent", 40.0)));

        RealmConfig rc = new RealmConfig(weight, name, loss, tmGain, ndGain, dtSec, dtReduce);

        ConfigurationSection ttSec = sec.getConfigurationSection("thanh_tay");
        for (CurrencyType ct : CurrencyType.values()) {
            ConfigurationSection cSec = ttSec != null ? ttSec.getConfigurationSection(ct.name()) : null;
            if (cSec != null) {
                rc.thanhTayOptions.put(ct, new ThanhTayOption(
                        cSec.getBoolean("enabled", true),
                        Math.max(0.0, cSec.getDouble("cost", 0.0)),
                        Math.max(1, cSec.getInt("reduce_amount", 25))
                ));
            } else {
                rc.thanhTayOptions.put(ct, new ThanhTayOption(false, 0.0, 25));
            }
        }

        ConfigurationSection htSec = sec.getConfigurationSection("hoi_thuong");
        for (CurrencyType ct : CurrencyType.values()) {
            ConfigurationSection cSec = htSec != null ? htSec.getConfigurationSection(ct.name()) : null;
            if (cSec != null) {
                rc.hoiThuongOptions.put(ct, new HoiThuongOption(
                        cSec.getBoolean("enabled", true),
                        Math.max(0.0, cSec.getDouble("cost", 0.0))
                ));
            } else {
                rc.hoiThuongOptions.put(ct, new HoiThuongOption(false, 0.0));
            }
        }
        return rc;
    }

    public RealmConfig getRealmConfig(int realmWeight) {
        return realms.getOrDefault(realmWeight, defaultRealm);
    }

    public double getLinhKhiPenaltyPercent(int tamMa) {
        Map.Entry<Integer, Double> entry = tamMaPenaltyThresholds.floorEntry(Math.max(0, tamMa));
        return entry != null ? entry.getValue() : 0.0;
    }

    public double getLinhKhiPenaltyRatio(int tamMa) {
        return getLinhKhiPenaltyPercent(tamMa) / 100.0;
    }

    public List<String> getDoKiepRegions() { return Collections.unmodifiableList(dokiepRegions); }
    public boolean isBlockedTargetRealm(int weight) { return blockedTargetRealms.contains(weight); }
    public boolean isInterceptedCommand(String cmd) { return interceptCommands.contains(cmd.toLowerCase(Locale.ROOT)); }
    public int getDoKiepDurationSeconds() { return dokiepDurationSeconds; }
    public int getLightningIntervalTicks() { return lightningIntervalTicks; }
    public boolean isSitDuringDoKiep() { return sitDuringDoKiep; }
    public boolean isFreezeMovementDuringDoKiep() { return freezeMovementDuringDoKiep; }
    public String getQuitDuringDoKiepAction() { return quitDuringDoKiepAction; }
    public boolean isBroadcastSuccess() { return broadcastSuccess; }
    public boolean isBroadcastTauHoa() { return broadcastTauHoa; }
    public double getNgoDaoRateMultiplier() { return ngoDaoRateMultiplier; }
    public int getNgoDaoPityThreshold() { return ngoDaoPityThreshold; }
    public int getTamMaLockThreshold() { return tamMaLockThreshold; }
    public boolean isTinhTamEnabled() { return tinhTamEnabled; }
    public int getTinhTamIntervalSeconds() { return tinhTamIntervalSeconds; }
    public int getTinhTamStandingReduce() { return tinhTamStandingReduce; }
    public int getTinhTamSittingReduce() { return tinhTamSittingReduce; }
    public boolean isTruMaEnabled() { return truMaEnabled; }
    public List<TruMaMobRule> getMyThatMobRules() { return Collections.unmodifiableList(myThatMobRules); }
    public List<TruMaBossRule> getMythicBossRules() { return Collections.unmodifiableList(mythicBossRules); }
}
