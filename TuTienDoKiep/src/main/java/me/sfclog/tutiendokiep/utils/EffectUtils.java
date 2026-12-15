package me.sfclog.tutiendokiep.utils;

import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.EffectsConfig;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.time.Duration;

/**
 * Plays configurable Title, Sound, and UniverseSpigot-safe Particles from effects.yml.
 */
public final class EffectUtils {

    private EffectUtils() {}

    public static void play(Main plugin, Player player, String effectKey, Object... kv) {
        if (plugin == null || player == null || !player.isOnline()) return;
        EffectsConfig.EffectSpec spec = plugin.getEffectsConfig().get(effectKey);
        if (spec == null || !spec.enabled()) return;

        // 1. Title & Subtitle
        if ((spec.title() != null && !spec.title().isEmpty())
                || (spec.subtitle() != null && !spec.subtitle().isEmpty())) {
            String t = FormatUtils.applyPlaceholders(spec.title(), kv);
            String s = FormatUtils.applyPlaceholders(spec.subtitle(), kv);
            Title title = Title.title(
                    FormatUtils.comp(t),
                    FormatUtils.comp(s),
                    Title.Times.times(
                            Duration.ofMillis(spec.fadeInMs()),
                            Duration.ofMillis(spec.stayMs()),
                            Duration.ofMillis(spec.fadeOutMs())
                    )
            );
            player.showTitle(title);
        }

        // 2. Sound
        Location loc = player.getLocation();
        if (spec.sound() != null) {
            player.playSound(loc, spec.sound(), spec.volume(), spec.pitch());
        }

        // 3. UniverseSpigot-safe Particle
        if (spec.particle() != null && spec.particleCount() > 0 && loc.getWorld() != null) {
            Location center = loc.clone().add(0.0, 1.0, 0.0);
            try {
                spec.particle().builder()
                        .location(center)
                        .allPlayers()
                        .force(true)
                        .count(spec.particleCount())
                        .offset(spec.spreadX(), spec.spreadY(), spec.spreadZ())
                        .extra(spec.speed())
                        .spawn();
            } catch (Throwable ignored) {}
        }
    }
}
