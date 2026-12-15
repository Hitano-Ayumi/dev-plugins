package me.sfclog.tutiendokiep.config;

import me.sfclog.tutiendokiep.Main;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class EffectsConfig {

    public record EffectSpec(
            boolean enabled,
            String title,
            String subtitle,
            int fadeInMs,
            int stayMs,
            int fadeOutMs,
            Sound sound,
            float volume,
            float pitch,
            Particle particle,
            int particleCount,
            double spreadX,
            double spreadY,
            double spreadZ,
            double speed
    ) {}

    private final Main plugin;
    private final Map<String, EffectSpec> effects = new HashMap<>();

    public EffectsConfig(Main plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "effects.yml");
        if (!file.exists()) {
            plugin.saveResource("effects.yml", false);
        }
        MainConfig.mergeMissingDefaults(file, "effects.yml");
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);

        effects.clear();
        for (String key : cfg.getKeys(false)) {
            ConfigurationSection sec = cfg.getConfigurationSection(key);
            if (sec == null) continue;
            boolean enabled = sec.getBoolean("enabled", true);
            String title = sec.getString("title", "");
            String subtitle = sec.getString("subtitle", "");
            int fadeIn = Math.max(0, sec.getInt("fade_in_ms", 300));
            int stay = Math.max(0, sec.getInt("stay_ms", 2500));
            int fadeOut = Math.max(0, sec.getInt("fade_out_ms", 500));

            Sound sound = parseSound(sec.getString("sound", ""));
            float vol = (float) sec.getDouble("volume", 0.9);
            float pitch = (float) sec.getDouble("pitch", 1.0);

            Particle particle = parseParticle(sec.getString("particle", ""));
            int count = Math.max(0, sec.getInt("particle_count", 20));
            double sx = sec.getDouble("spread_x", 0.6);
            double sy = sec.getDouble("spread_y", 0.8);
            double sz = sec.getDouble("spread_z", 0.6);
            double speed = sec.getDouble("speed", 0.05);

            effects.put(key.toLowerCase(Locale.ROOT), new EffectSpec(
                    enabled, title, subtitle, fadeIn, stay, fadeOut,
                    sound, vol, pitch, particle, count, sx, sy, sz, speed));
        }
    }

    public EffectSpec get(String key) {
        if (key == null) return null;
        return effects.get(key.toLowerCase(Locale.ROOT));
    }

    private Sound parseSound(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.trim().toLowerCase(Locale.ROOT);
        // Support both minecraft key format ("ui.button.click") and legacy enum format ("UI_BUTTON_CLICK")
        String keyStr = clean.contains(".") ? clean : clean.replace('_', '.');
        NamespacedKey key = NamespacedKey.minecraft(keyStr);
        Sound byKey = Registry.SOUNDS.get(key);
        if (byKey != null) return byKey;
        // Fallback: try exact field lookup on Sound interface (handles multi-word sound names like block.note_block.pling)
        try {
            var field = Sound.class.getField(raw.trim().toUpperCase(Locale.ROOT));
            if (field.get(null) instanceof Sound s) return s;
        } catch (Throwable ignored) {}
        return null;
    }

    private Particle parseParticle(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Particle.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
