package me.sfclog.tongmonv2.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import me.sfclog.protocolbasedata.api.BaseDataAPI;
import me.sfclog.protocolbasedata.api.KeyValueStore;
import me.sfclog.protocolbasedata.api.LeaderboardStore;
import me.sfclog.protocolbasedata.api.ProtocolBaseData;
import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.model.Sect;
import org.bukkit.Bukkit;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public class SectStorage {

    private static final String KV_NAMESPACE = "tongmonv2_sects";
    private static final String LB_NAMESPACE = "tongmonv2";

    private final Main plugin;
    private final Gson gson;
    private final File backupFile;

    private boolean usingBaseData = false;
    private KeyValueStore kvStore;
    private LeaderboardStore lbStore;

    public SectStorage(Main plugin) {
        this.plugin = plugin;
        this.gson = new GsonBuilder().setPrettyPrinting().create();
        this.backupFile = new File(plugin.getDataFolder(), "data/sects.json");
    }

    public void init() {
        boolean wantBaseData = plugin.getConfigManager().getConfig().getBoolean("Storage.UseProtocolBaseData", true);
        if (wantBaseData && Bukkit.getPluginManager().getPlugin("ProtocolBaseData") != null) {
            try {
                if (ProtocolBaseData.isAvailable()) {
                    BaseDataAPI api = ProtocolBaseData.get();
                    if (api != null) {
                        this.kvStore = api.store(KV_NAMESPACE);
                        this.lbStore = api.leaderboard(LB_NAMESPACE);
                        this.usingBaseData = true;
                        plugin.getLogger().info("Connected to ProtocolBaseData (SQLite WAL) for TongMonV2 storage.");
                    }
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("ProtocolBaseData unavailable, falling back to local JSON storage: " + t.getMessage());
                this.usingBaseData = false;
            }
        }
        if (!usingBaseData) {
            plugin.getLogger().info("Using local JSON storage: " + backupFile.getPath());
        }
    }

    public Map<String, Sect> loadAll() {
        Map<String, Sect> result = new LinkedHashMap<>();

        if (usingBaseData && kvStore != null) {
            try {
                for (String key : kvStore.keys()) {
                    String json = kvStore.getJson(key, null);
                    if (json == null || json.isEmpty()) continue;
                    Sect sect = gson.fromJson(json, Sect.class);
                    if (sect != null && sect.getId() != null) {
                        result.put(sect.getId(), sect);
                    }
                }
                if (!result.isEmpty()) {
                    return result;
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Failed reading from ProtocolBaseData, checking JSON backup: " + t.getMessage());
            }
        }

        if (backupFile.exists()) {
            try {
                String content = Files.readString(backupFile.toPath(), StandardCharsets.UTF_8);
                Type mapType = new TypeToken<Map<String, Sect>>() {}.getType();
                Map<String, Sect> loaded = gson.fromJson(content, mapType);
                if (loaded != null) {
                    result.putAll(loaded);
                }
            } catch (Exception e) {
                plugin.getLogger().severe("Failed reading local sects.json: " + e.getMessage());
            }
        }

        return result;
    }

    public void saveSectAsync(Sect sect) {
        if (sect == null) return;
        String id = sect.getId();
        String name = sect.getName();
        long power = sect.getPower();
        long level = sect.getLevel();
        String json = gson.toJson(sect);

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            if (usingBaseData && kvStore != null) {
                try {
                    kvStore.setJson(id, json);
                    if (lbStore != null) {
                        lbStore.set("power", id, name, power);
                        lbStore.set("level", id, name, level);
                    }
                } catch (Throwable t) {
                    plugin.getLogger().warning("Async save failed for sect " + id + ": " + t.getMessage());
                }
            }
        });
    }

    public void deleteSectAsync(String sectId) {
        if (sectId == null) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            if (usingBaseData && kvStore != null) {
                try {
                    kvStore.remove(sectId);
                    if (lbStore != null) {
                        lbStore.remove("power", sectId);
                        lbStore.remove("level", sectId);
                    }
                } catch (Throwable t) {
                    plugin.getLogger().warning("Async delete failed for sect " + sectId + ": " + t.getMessage());
                }
            }
        });
    }

    public void saveAllSync(Collection<Sect> sects) {
        Map<String, Sect> snapshot = new LinkedHashMap<>();
        for (Sect s : sects) {
            snapshot.put(s.getId(), s);
            if (usingBaseData && kvStore != null) {
                try {
                    kvStore.setJson(s.getId(), gson.toJson(s));
                    if (lbStore != null) {
                        lbStore.set("power", s.getId(), s.getName(), s.getPower());
                        lbStore.set("level", s.getId(), s.getName(), s.getLevel());
                    }
                } catch (Throwable t) {
                    plugin.getLogger().warning("Sync save failed for sect " + s.getId() + ": " + t.getMessage());
                }
            }
        }

        if (usingBaseData && kvStore != null) {
            try {
                kvStore.flush();
                if (lbStore != null) lbStore.flush();
            } catch (Throwable ignored) {}
        }

        // Always maintain a clean JSON backup file as safety net
        try {
            File parent = backupFile.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            Files.writeString(backupFile.toPath(), gson.toJson(snapshot), StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().warning("Failed writing JSON backup: " + e.getMessage());
        }
    }

    public boolean isUsingBaseData() {
        return usingBaseData;
    }
}
