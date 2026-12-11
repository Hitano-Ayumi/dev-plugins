package me.sfclog.tutienwar.storage;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import me.sfclog.protocolbasedata.api.KeyValueStore;
import me.sfclog.protocolbasedata.api.ProtocolBaseData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.model.WarData;
import org.bukkit.Bukkit;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class WarStorage {

    private static final String KV_NAMESPACE = "tutienwar_data";
    private static final String KV_KEY = "global_war_state";

    private final Main plugin;
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final File backupFile;
    private boolean usingBaseData = false;
    private KeyValueStore kvStore;

    public WarStorage(Main plugin) {
        this.plugin = plugin;
        this.backupFile = new File(plugin.getDataFolder(), "data/war_data.json");
    }

    public void init() {
        boolean want = plugin.getConfig().getBoolean("Storage.UseProtocolBaseData", true);
        if (want && Bukkit.getPluginManager().getPlugin("ProtocolBaseData") != null) {
            try {
                if (ProtocolBaseData.isAvailable() && ProtocolBaseData.get() != null) {
                    this.kvStore = ProtocolBaseData.get().store(KV_NAMESPACE);
                    this.usingBaseData = true;
                }
            } catch (Throwable ignored) {
                this.usingBaseData = false;
            }
        }
    }

    public WarData load() {
        if (usingBaseData && kvStore != null) {
            try {
                String json = kvStore.getJson(KV_KEY, null);
                if (json != null && !json.isBlank()) {
                    WarData d = gson.fromJson(json, WarData.class);
                    if (d != null) return d;
                }
            } catch (Throwable ignored) {}
        }
        if (backupFile.exists()) {
            try {
                String raw = Files.readString(backupFile.toPath(), StandardCharsets.UTF_8);
                WarData d = gson.fromJson(raw, WarData.class);
                if (d != null) return d;
            } catch (Exception ignored) {}
        }
        return new WarData();
    }

    public void saveAsync(WarData data) {
        String json = gson.toJson(data);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> writeRaw(json));
    }

    public void saveSync(WarData data) {
        writeRaw(gson.toJson(data));
        if (usingBaseData && kvStore != null) {
            try { kvStore.flush(); } catch (Throwable ignored) {}
        }
    }

    private void writeRaw(String json) {
        if (usingBaseData && kvStore != null) {
            try { kvStore.setJson(KV_KEY, json); } catch (Throwable ignored) {}
        }
        try {
            File parent = backupFile.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            Files.writeString(backupFile.toPath(), json, StandardCharsets.UTF_8);
        } catch (IOException ignored) {}
    }

    public boolean isUsingBaseData() {
        return usingBaseData;
    }
}
