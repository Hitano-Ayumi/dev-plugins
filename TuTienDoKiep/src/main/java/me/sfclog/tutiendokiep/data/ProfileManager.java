package me.sfclog.tutiendokiep.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import me.sfclog.protocolbasedata.api.KeyValueStore;
import me.sfclog.protocolbasedata.api.ProtocolBaseData;
import me.sfclog.tutiendokiep.Main;
import org.bukkit.Bukkit;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * RAM-cached, async-durable profile store backed by ProtocolBaseData ("tutiendokiep" namespace).
 */
public class ProfileManager {

    private static final String NAMESPACE = "tutiendokiep";

    private final Main plugin;
    private final Gson gson = new GsonBuilder().serializeNulls().create();
    private final Map<UUID, DoKiepProfile> cache = new ConcurrentHashMap<>();
    private KeyValueStore store;

    public ProfileManager(Main plugin) {
        this.plugin = plugin;
    }

    public void init() {
        try {
            if (ProtocolBaseData.isAvailable()) {
                this.store = ProtocolBaseData.store(NAMESPACE);
                plugin.getLogger().info("Hooked ProtocolBaseData KeyValueStore namespace '" + NAMESPACE + "' (" + store.size() + " profiles).");
            } else {
                plugin.getLogger().warning("ProtocolBaseData is not available yet; profiles will remain in RAM until available.");
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed to initialize ProtocolBaseData store: " + t.getMessage());
        }
    }

    public boolean isUsingBaseData() {
        return store != null;
    }

    public DoKiepProfile get(UUID uuid) {
        if (uuid == null) return null;
        return cache.computeIfAbsent(uuid, this::loadFromStore);
    }

    public void preloadAsync(UUID uuid, Runnable onLoadedMainThread) {
        if (uuid == null) return;
        if (cache.containsKey(uuid)) {
            if (onLoadedMainThread != null) onLoadedMainThread.run();
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            DoKiepProfile profile = loadFromStore(uuid);
            cache.put(uuid, profile);
            if (onLoadedMainThread != null) {
                Bukkit.getScheduler().runTask(plugin, onLoadedMainThread);
            }
        });
    }

    private DoKiepProfile loadFromStore(UUID uuid) {
        if (store != null) {
            try {
                String json = store.getJson(uuid.toString(), null);
                if (json == null || json.isBlank()) {
                    json = store.getString(uuid.toString(), null);
                }
                if (json != null && !json.isBlank()) {
                    DoKiepProfile parsed = gson.fromJson(json, DoKiepProfile.class);
                    if (parsed != null) {
                        if (parsed.uuid == null || parsed.uuid.isBlank()) parsed.uuid = uuid.toString();
                        parsed.clamp();
                        return parsed;
                    }
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Failed reading profile for " + uuid + ": " + t.getMessage());
            }
        }
        return new DoKiepProfile(uuid);
    }

    public void saveAsync(DoKiepProfile profile) {
        if (profile == null || profile.uuid == null) return;
        profile.clamp();
        String key = profile.uuid;
        String json = gson.toJson(profile);
        if (store == null) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                store.setJson(key, json);
            } catch (Throwable t) {
                plugin.getLogger().warning("Failed async save for profile " + key + ": " + t.getMessage());
            }
        });
    }

    public void saveSync(DoKiepProfile profile) {
        if (profile == null || profile.uuid == null || store == null) return;
        profile.clamp();
        try {
            store.setJson(profile.uuid, gson.toJson(profile));
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed sync save for profile " + profile.uuid + ": " + t.getMessage());
        }
    }

    public void unload(UUID uuid) {
        if (uuid == null) return;
        DoKiepProfile p = cache.remove(uuid);
        if (p != null) {
            saveAsync(p);
        }
    }

    public void flushAllSync() {
        if (store == null) return;
        for (DoKiepProfile p : cache.values()) {
            saveSync(p);
        }
        try {
            store.flush();
        } catch (Throwable ignored) {}
    }
}
