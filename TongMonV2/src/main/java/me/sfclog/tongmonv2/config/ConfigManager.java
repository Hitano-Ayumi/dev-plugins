package me.sfclog.tongmonv2.config;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.model.SectRole;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Sound;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class ConfigManager {

    public record LevelSpec(
            int level, String name, long requiredExp, double costMoney, long costLinhThach,
            int maxMembers, int vaultPages, int maxBuffLevel, int maxAllies, long powerBonus
    ) {}

    public record BuffSpec(
            String id, String name, String icon, String type, List<String> description,
            List<Double> values, List<Double> costMoney, List<Long> costLinhThach
    ) {
        public int maxLevels() { return values.size(); }
        public double valueAt(int lv) { return (lv <= 0 || lv > values.size()) ? 0.0 : values.get(lv - 1); }
        public double nextCostMoney(int currentLv) { return currentLv >= costMoney.size() ? 0.0 : costMoney.get(currentLv); }
        public long nextCostLt(int currentLv) { return currentLv >= costLinhThach.size() ? 0L : costLinhThach.get(currentLv); }
    }

    public record MilestoneSpec(
            String id, int requiredCount, String name, long rewardContribution, long rewardLinhThach, long rewardSectExp
    ) {}

    public record MissionSpec(
            String id, String name, String icon, String type, long target,
            long rewardSectExp, long rewardPower, long rewardContribution, long rewardLinhThach,
            List<String> description
    ) {}

    public record ShopItemSpec(
            String id, int slot, String material, boolean glow, String name,
            long costContribution, int requiredSectLevel, SectRole requiredRole, int dailyLimit,
            List<String> lore, long giveLinhKhi, List<String> commands
    ) {}

    private final Main plugin;
    private FileConfiguration config;
    private FileConfiguration levelsCfg;
    private FileConfiguration buffsCfg;
    private FileConfiguration missionsCfg;
    private FileConfiguration shopCfg;
    private FileConfiguration langCfg;

    private ZoneId zoneId = ZoneId.of("Asia/Ho_Chi_Minh");
    private final TreeMap<Integer, LevelSpec> levels = new TreeMap<>();
    private final Map<String, BuffSpec> buffs = new LinkedHashMap<>();
    private final Map<String, MilestoneSpec> milestones = new LinkedHashMap<>();
    private final Map<String, MissionSpec> missions = new LinkedHashMap<>();
    private final Map<String, ShopItemSpec> shopItems = new LinkedHashMap<>();

    public ConfigManager(Main plugin) {
        this.plugin = plugin;
    }

    public void loadAll() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        this.config = plugin.getConfig();
        this.levelsCfg = loadYaml("levels.yml");
        this.buffsCfg = loadYaml("buffs.yml");
        this.missionsCfg = loadYaml("missions.yml");
        this.shopCfg = loadYaml("shop.yml");
        this.langCfg = loadYaml("lang.yml");

        try {
            this.zoneId = ZoneId.of(config.getString("Timezone", "Asia/Ho_Chi_Minh"));
        } catch (Exception e) {
            this.zoneId = ZoneId.of("Asia/Ho_Chi_Minh");
        }

        parseLevels();
        parseBuffs();
        parseMissions();
        parseShop();
    }

    private FileConfiguration loadYaml(String name) {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) {
            plugin.saveResource(name, false);
        }
        return YamlConfiguration.loadConfiguration(file);
    }

    private void parseLevels() {
        levels.clear();
        ConfigurationSection sec = levelsCfg.getConfigurationSection("Levels");
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            try {
                int lv = Integer.parseInt(key);
                ConfigurationSection c = sec.getConfigurationSection(key);
                if (c == null) continue;
                levels.put(lv, new LevelSpec(
                        lv,
                        c.getString("Name", "&7Cấp " + lv),
                        c.getLong("RequiredExp", 0),
                        c.getDouble("CostMoney", 0.0),
                        c.getLong("CostLinhThach", 0),
                        c.getInt("MaxMembers", 8),
                        c.getInt("VaultPages", 1),
                        c.getInt("MaxBuffLevel", 1),
                        c.getInt("MaxAllies", 1),
                        c.getLong("PowerBonus", 10)
                ));
            } catch (NumberFormatException ignored) {}
        }
        if (levels.isEmpty()) {
            levels.put(1, new LevelSpec(1, "&7Bất Nhập Lưu", 0, 0, 0, 8, 1, 1, 1, 10));
        }
    }

    private void parseBuffs() {
        buffs.clear();
        ConfigurationSection sec = buffsCfg.getConfigurationSection("TamPhap");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection c = sec.getConfigurationSection(id);
            if (c == null) continue;
            buffs.put(id, new BuffSpec(
                    id,
                    c.getString("Name", id),
                    c.getString("Icon", "BOOK"),
                    c.getString("Type", "MAX_HEALTH"),
                    c.getStringList("Description"),
                    c.getDoubleList("Values"),
                    c.getDoubleList("CostMoney"),
                    c.getLongList("CostLinhThach")
            ));
        }
    }

    private void parseMissions() {
        milestones.clear();
        ConfigurationSection ms = missionsCfg.getConfigurationSection("CheckIn.Milestones");
        if (ms != null) {
            for (String id : ms.getKeys(false)) {
                ConfigurationSection c = ms.getConfigurationSection(id);
                if (c == null) continue;
                milestones.put(id, new MilestoneSpec(
                        id,
                        c.getInt("RequiredCount", 3),
                        c.getString("Name", id),
                        c.getLong("RewardContribution", 20),
                        c.getLong("RewardLinhThach", 5),
                        c.getLong("RewardSectExp", 100)
                ));
            }
        }

        missions.clear();
        ConfigurationSection mSec = missionsCfg.getConfigurationSection("Missions");
        if (mSec != null) {
            for (String id : mSec.getKeys(false)) {
                ConfigurationSection c = mSec.getConfigurationSection(id);
                if (c == null) continue;
                missions.put(id, new MissionSpec(
                        id,
                        c.getString("Name", id),
                        c.getString("Icon", "BOOK"),
                        c.getString("Type", "KILL_MOB").toUpperCase(),
                        c.getLong("Target", 100),
                        c.getLong("RewardSectExp", 200),
                        c.getLong("RewardPower", 10),
                        c.getLong("RewardContribution", 50),
                        c.getLong("RewardLinhThach", 5),
                        c.getStringList("Description")
                ));
            }
        }
    }

    private void parseShop() {
        shopItems.clear();
        ConfigurationSection sec = shopCfg.getConfigurationSection("Items");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection c = sec.getConfigurationSection(id);
            if (c == null) continue;
            shopItems.put(id, new ShopItemSpec(
                    id,
                    c.getInt("Slot", 10),
                    c.getString("Material", "PAPER"),
                    c.getBoolean("Glow", false),
                    c.getString("Name", id),
                    c.getLong("CostContribution", 50),
                    c.getInt("RequiredSectLevel", 1),
                    SectRole.parse(c.getString("RequiredRole", "NGOAI_MON"), SectRole.NGOAI_MON),
                    c.getInt("DailyLimit", 0),
                    c.getStringList("Lore"),
                    c.getLong("GiveLinhKhi", 0),
                    c.getStringList("Commands")
            ));
        }
    }

    public FileConfiguration getConfig() { return config; }
    public FileConfiguration getBuffsCfg() { return buffsCfg; }
    public FileConfiguration getMissionsCfg() { return missionsCfg; }
    public FileConfiguration getLangCfg() { return langCfg; }
    public ZoneId getZoneId() { return zoneId; }

    public String todayKey() {
        return LocalDate.now(zoneId).toString();
    }

    public String getPrefix() {
        return langCfg.getString("Prefix", "&8(&#48FB6A&lᴛôɴɢ ᴍôɴ&8) &f");
    }

    public String rawLang(String path, String def) {
        return langCfg.getString(path, def);
    }

    public void send(CommandSender sender, String path, Object... kv) {
        String text = rawLang(path, "&cMissing lang: " + path);
        if (kv != null) {
            for (int i = 0; i + 1 < kv.length; i += 2) {
                text = text.replace("<" + kv[i] + ">", String.valueOf(kv[i + 1]));
            }
        }
        sender.sendMessage(TextUtil.comp(getPrefix() + text));
        if (sender instanceof Player p) {
            if (text.contains("✘")) {
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
            } else if (text.contains("✔") || text.contains("✦")) {
                p.playSound(p.getLocation(), Sound.BLOCK_BAMBOO_WOOD_BUTTON_CLICK_ON, 0.8f, 1.25f);
            }
        }
    }

    public String formatLang(String path, Object... kv) {
        String text = rawLang(path, "");
        if (kv != null) {
            for (int i = 0; i + 1 < kv.length; i += 2) {
                text = text.replace("<" + kv[i] + ">", String.valueOf(kv[i + 1]));
            }
        }
        return text;
    }

    public LevelSpec getLevel(int level) {
        LevelSpec exact = levels.get(level);
        if (exact != null) return exact;
        Map.Entry<Integer, LevelSpec> floor = levels.floorEntry(level);
        return floor != null ? floor.getValue() : levels.firstEntry().getValue();
    }

    public LevelSpec getNextLevel(int currentLevel) {
        return levels.get(currentLevel + 1);
    }

    public int getMaxLevel() {
        return levels.lastKey();
    }

    public Map<Integer, LevelSpec> getAllLevels() {
        return Collections.unmodifiableMap(levels);
    }

    public Map<String, BuffSpec> getBuffs() {
        return Collections.unmodifiableMap(buffs);
    }

    public BuffSpec getBuff(String id) {
        return buffs.get(id);
    }

    public Map<String, MilestoneSpec> getMilestones() {
        return Collections.unmodifiableMap(milestones);
    }

    public Map<String, MissionSpec> getMissions() {
        return Collections.unmodifiableMap(missions);
    }

    public Map<String, ShopItemSpec> getShopItems() {
        return Collections.unmodifiableMap(shopItems);
    }

    public List<String> getForceAllowFriendlyFireWorlds() {
        List<String> list = config.getStringList("War.ForceAllowFriendlyFireWorlds");
        return list == null ? new ArrayList<>() : list;
    }
}
