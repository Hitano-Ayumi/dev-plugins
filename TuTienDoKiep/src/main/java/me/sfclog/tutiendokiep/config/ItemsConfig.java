package me.sfclog.tutiendokiep.config;

import me.sfclog.tutiendokiep.Main;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Loads MMOItems recovery/protection item hooks from items.yml (Phase 1 ready, empty by default).
 */
public class ItemsConfig {

    public record CleansingItemRule(String id, String displayName, String mmoType, String mmoId,
                                    int reduceTamMa, boolean allowWhenZero) {}

    public record CooldownItemRule(String id, String displayName, String mmoType, String mmoId,
                                   double reducePercent, long flatReduceSeconds, boolean bypassOnePerCycle) {}

    public record ProtectionItemRule(String id, String displayName, String mmoType, String mmoId,
                                     double linhKhiLossReductionPercent, double tamMaGainReductionPercent,
                                     double daoThuongReductionPercent, double extraSuccessRate) {}

    private final Main plugin;
    private YamlConfiguration cfg;

    private final Map<String, CleansingItemRule> cleansingItems = new LinkedHashMap<>();
    private final Map<String, CooldownItemRule> cooldownItems = new LinkedHashMap<>();
    private final Map<String, ProtectionItemRule> protectionItems = new LinkedHashMap<>();

    public ItemsConfig(Main plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "items.yml");
        if (!file.exists()) {
            plugin.saveResource("items.yml", false);
        }
        this.cfg = YamlConfiguration.loadConfiguration(file);

        cleansingItems.clear();
        ConfigurationSection cSec = cfg.getConfigurationSection("cleansing_items");
        if (cSec != null) {
            for (String key : cSec.getKeys(false)) {
                ConfigurationSection sub = cSec.getConfigurationSection(key);
                if (sub == null || !sub.getBoolean("enabled", true)) continue;
                String mmoType = sub.getString("mmo_type", "").trim().toUpperCase(Locale.ROOT);
                String mmoId = sub.getString("mmo_id", key).trim().toUpperCase(Locale.ROOT);
                String name = sub.getString("display_name", key);
                int red = Math.max(1, sub.getInt("reduce_tamma", 30));
                boolean allowZero = sub.getBoolean("allow_when_zero", false);
                cleansingItems.put(key.toUpperCase(Locale.ROOT), new CleansingItemRule(key, name, mmoType, mmoId, red, allowZero));
            }
        }

        cooldownItems.clear();
        ConfigurationSection cdSec = cfg.getConfigurationSection("cooldown_items");
        if (cdSec != null) {
            for (String key : cdSec.getKeys(false)) {
                ConfigurationSection sub = cdSec.getConfigurationSection(key);
                if (sub == null || !sub.getBoolean("enabled", true)) continue;
                String mmoType = sub.getString("mmo_type", "").trim().toUpperCase(Locale.ROOT);
                String mmoId = sub.getString("mmo_id", key).trim().toUpperCase(Locale.ROOT);
                String name = sub.getString("display_name", key);
                double pct = Math.max(0.0, Math.min(100.0, sub.getDouble("reduce_percent", 50.0)));
                long flat = Math.max(0L, sub.getLong("flat_reduce_seconds", 0L));
                boolean bypassCycle = sub.getBoolean("bypass_one_per_cycle", true);
                cooldownItems.put(key.toUpperCase(Locale.ROOT), new CooldownItemRule(key, name, mmoType, mmoId, pct, flat, bypassCycle));
            }
        }

        protectionItems.clear();
        ConfigurationSection pSec = cfg.getConfigurationSection("protection_items");
        if (pSec != null) {
            for (String key : pSec.getKeys(false)) {
                ConfigurationSection sub = pSec.getConfigurationSection(key);
                if (sub == null || !sub.getBoolean("enabled", true)) continue;
                String mmoType = sub.getString("mmo_type", "").trim().toUpperCase(Locale.ROOT);
                String mmoId = sub.getString("mmo_id", key).trim().toUpperCase(Locale.ROOT);
                String name = sub.getString("display_name", key);
                double lkRed = Math.max(0.0, Math.min(100.0, sub.getDouble("linh_khi_loss_reduction_percent", 50.0)));
                double tmRed = Math.max(0.0, Math.min(100.0, sub.getDouble("tam_ma_gain_reduction_percent", 50.0)));
                double dtRed = Math.max(0.0, Math.min(100.0, sub.getDouble("dao_thuong_reduction_percent", 50.0)));
                double rate = Math.max(0.0, Math.min(100.0, sub.getDouble("extra_success_rate", 0.0)));
                protectionItems.put(key.toUpperCase(Locale.ROOT), new ProtectionItemRule(key, name, mmoType, mmoId, lkRed, tmRed, dtRed, rate));
            }
        }
    }

    public CleansingItemRule findCleansing(String mmoType, String mmoId) {
        if (mmoId == null || mmoId.isBlank()) return null;
        for (CleansingItemRule r : cleansingItems.values()) {
            if (matches(r.mmoType(), r.mmoId(), mmoType, mmoId)) return r;
        }
        return null;
    }

    public CooldownItemRule findCooldown(String mmoType, String mmoId) {
        if (mmoId == null || mmoId.isBlank()) return null;
        for (CooldownItemRule r : cooldownItems.values()) {
            if (matches(r.mmoType(), r.mmoId(), mmoType, mmoId)) return r;
        }
        return null;
    }

    public ProtectionItemRule findProtection(String mmoType, String mmoId) {
        if (mmoId == null || mmoId.isBlank()) return null;
        for (ProtectionItemRule r : protectionItems.values()) {
            if (matches(r.mmoType(), r.mmoId(), mmoType, mmoId)) return r;
        }
        return null;
    }

    public ProtectionItemRule getProtectionById(String id) {
        if (id == null || id.isBlank()) return null;
        return protectionItems.get(id.toUpperCase(Locale.ROOT));
    }

    private boolean matches(String ruleType, String ruleId, String itemType, String itemId) {
        if (!ruleId.equalsIgnoreCase(itemId)) return false;
        return ruleType.isEmpty() || ruleType.equalsIgnoreCase(itemType);
    }

    public Map<String, CleansingItemRule> getCleansingItems() { return Collections.unmodifiableMap(cleansingItems); }
    public Map<String, CooldownItemRule> getCooldownItems() { return Collections.unmodifiableMap(cooldownItems); }
    public Map<String, ProtectionItemRule> getProtectionItems() { return Collections.unmodifiableMap(protectionItems); }
}
