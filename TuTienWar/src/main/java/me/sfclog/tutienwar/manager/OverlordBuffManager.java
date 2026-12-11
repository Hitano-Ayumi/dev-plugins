package me.sfclog.tutienwar.manager;

import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.model.WarData;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class OverlordBuffManager {

    public enum AuraStyle {
        BLOOD_LOTUS("Huyết Hỏa Liên Hoa", Color.fromRGB(0xFF, 0x1E, 0x3C), Color.fromRGB(0x8B, 0x00, 0x00), NamedTextColor.RED),
        CRIMSON_SPIRAL("Xích Long Cuộn Khí", Color.fromRGB(0xFF, 0x1E, 0x3C), Color.fromRGB(0xFF, 0xD7, 0x00), NamedTextColor.RED),
        BLOOD_CROWN("Huyết Đế Hào Quang", Color.fromRGB(0xE6, 0x00, 0x26), Color.fromRGB(0xFF, 0x55, 0x55), NamedTextColor.DARK_RED),
        IMPERIAL_GOLD("Kim Long Đế Tôn", Color.fromRGB(0xFF, 0xD7, 0x00), Color.fromRGB(0xFF, 0xF3, 0xB0), NamedTextColor.GOLD),
        SOVEREIGN_SPARK("Sát Thần Lôi Vực", Color.fromRGB(0xFF, 0x1E, 0x3C), Color.fromRGB(0xFF, 0x8F, 0xA3), NamedTextColor.RED),
        CELESTIAL_JADE("Thanh Long Linh Khí (3FMC)", Color.fromRGB(0x48, 0xFB, 0x6A), Color.fromRGB(0xA6, 0xFB, 0x8C), NamedTextColor.GREEN),
        NONE("Chỉ viền phát sáng (Tắt particle)", Color.fromRGB(0xFF, 0x1E, 0x3C), Color.fromRGB(0xFF, 0x1E, 0x3C), NamedTextColor.RED);

        public final String displayName;
        public final Color defaultPrimary;
        public final Color defaultSecondary;
        public final NamedTextColor defaultGlow;

        AuraStyle(String displayName, Color defaultPrimary, Color defaultSecondary, NamedTextColor defaultGlow) {
            this.displayName = displayName;
            this.defaultPrimary = defaultPrimary;
            this.defaultSecondary = defaultSecondary;
            this.defaultGlow = defaultGlow;
        }

        public static AuraStyle parse(String raw, AuraStyle fallback) {
            if (raw == null || raw.isBlank()) return fallback;
            String norm = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
            for (AuraStyle s : values()) {
                if (s.name().equals(norm)) return s;
            }
            return fallback;
        }
    }

    public static final List<String> GLOW_COLOR_NAMES = List.of(
            "RED", "DARK_RED", "GOLD", "YELLOW", "GREEN", "DARK_GREEN",
            "AQUA", "DARK_AQUA", "BLUE", "LIGHT_PURPLE", "DARK_PURPLE", "WHITE"
    );

    private record PreviewSession(AuraStyle style, NamedTextColor glowColor, long expiresAt) {}

    private final Main plugin;
    private final NamespacedKey keyHealth;
    private final NamespacedKey keyDamage;

    // Players whose glowing state is managed by TuTienWar (either via Overlord Buff or Admin Preview)
    private final Set<UUID> glowingPlayers = ConcurrentHashMap.newKeySet();
    // Saved original ProtocolTab / MainScoreboard team color so we restore cleanly when glow ends
    private final Map<UUID, SavedTeamColor> savedTeamColors = new ConcurrentHashMap<>();
    // Live Admin Preview sessions (do NOT grant combat buffs, visual only)
    private final Map<UUID, PreviewSession> previewSessions = new ConcurrentHashMap<>();

    private double auraPhase = 0.0;
    private int auraTaskId = -1;

    private static final class SavedTeamColor {
        final String teamName;
        final NamedTextColor originalColor; // null means originally unset / reset
        final boolean isFallbackTeam;

        SavedTeamColor(String teamName, NamedTextColor originalColor, boolean isFallbackTeam) {
            this.teamName = teamName;
            this.originalColor = originalColor;
            this.isFallbackTeam = isFallbackTeam;
        }
    }

    public OverlordBuffManager(Main plugin) {
        this.plugin = plugin;
        this.keyHealth = new NamespacedKey(plugin, "overlord_max_health");
        this.keyDamage = new NamespacedKey(plugin, "overlord_attack_damage");
    }

    public void startTasks() {
        long pulseSec = Math.max(15L, plugin.getConfig().getLong("OverlordBuff.LinhKhiPulseSeconds", 60L));
        Bukkit.getScheduler().runTaskTimer(plugin, this::pulseLinhKhi, pulseSec * 20L, pulseSec * 20L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::checkExpiry, 60L, 60L);
        restartAuraTask();
    }

    public void restartAuraTask() {
        if (auraTaskId != -1) {
            Bukkit.getScheduler().cancelTask(auraTaskId);
            auraTaskId = -1;
        }
        long interval = Math.max(2L, Math.min(20L, plugin.getConfig().getLong("OverlordBuff.Aura.TickInterval", 4L)));
        auraTaskId = Bukkit.getScheduler().runTaskTimer(plugin, this::tickAuras, interval, interval).getTaskId();
    }

    // ==================== OVERLORD STATE ====================

    public void setOverlord(GuildData guild) {
        if (guild == null || !plugin.getConfig().getBoolean("OverlordBuff.Enabled", true)) return;
        WarData data = plugin.getWarData();
        long durSec = plugin.getConfig().getLong("OverlordBuff.DurationSeconds", 7200L);
        data.overlordGuildUuid = guild.uuid;
        data.overlordGuildName = plugin.getTuTienBridge().cleanName(guild);
        data.overlordExpiresAt = System.currentTimeMillis() + durSec * 1000L;
        plugin.getStorage().saveAsync(data);
        refreshAllOnline();
    }

    public void clearOverlord() {
        WarData data = plugin.getWarData();
        data.overlordGuildUuid = "";
        data.overlordGuildName = "";
        data.overlordExpiresAt = 0L;
        plugin.getStorage().saveAsync(data);
        removeAllOnline();
    }

    public void refreshAllOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            applyIfEligible(p);
        }
    }

    public boolean isEligibleForBuff(Player player) {
        if (!plugin.getConfig().getBoolean("OverlordBuff.Enabled", true)) return false;
        WarData data = plugin.getWarData();
        if (!data.isOverlordActive()) return false;
        GuildData g = plugin.getTuTienBridge().getGuild(player);
        return g != null && data.overlordGuildUuid.equals(g.uuid);
    }

    public void applyIfEligible(Player player) {
        boolean hasBuff = isEligibleForBuff(player);
        PreviewSession preview = getActivePreview(player.getUniqueId());

        if (hasBuff) {
            double hp = plugin.getConfig().getDouble("OverlordBuff.BonusMaxHealth", 6.0);
            double dmg = plugin.getConfig().getDouble("OverlordBuff.BonusAttackDamage", 2.5);
            ensureModifier(player, Attribute.MAX_HEALTH, keyHealth, hp);
            ensureModifier(player, Attribute.ATTACK_DAMAGE, keyDamage, dmg);
        } else {
            removeModifier(player, Attribute.MAX_HEALTH, keyHealth);
            removeModifier(player, Attribute.ATTACK_DAMAGE, keyDamage);
        }

        // Visual glowing priority: Admin Preview > Active Overlord Buff
        if (preview != null) {
            applyGlow(player, preview.glowColor());
        } else if (hasBuff && plugin.getConfig().getBoolean("OverlordBuff.Glowing", true)) {
            applyGlow(player, getConfiguredGlowColor());
        } else {
            removeGlow(player);
        }
    }

    public void removeBuffs(Player player) {
        previewSessions.remove(player.getUniqueId());
        removeModifier(player, Attribute.MAX_HEALTH, keyHealth);
        removeModifier(player, Attribute.ATTACK_DAMAGE, keyDamage);
        removeGlow(player);
    }

    public void removeAllOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            removeBuffs(p);
        }
        cleanupFallbackTeams();
    }

    // ==================== PREVIEW & CONFIG HELPERS ====================

    public void startPreview(Player player, AuraStyle style, NamedTextColor glowColor, long durationSeconds) {
        NamedTextColor color = glowColor != null ? glowColor : style.defaultGlow;
        long durMs = Math.max(5L, Math.min(600L, durationSeconds)) * 1000L;
        previewSessions.put(player.getUniqueId(), new PreviewSession(style, color, System.currentTimeMillis() + durMs));
        applyGlow(player, color);
    }

    public boolean stopPreview(Player player) {
        PreviewSession removed = previewSessions.remove(player.getUniqueId());
        applyIfEligible(player); // Reverts to real Overlord Buff if eligible, or cleanly removes glow
        return removed != null;
    }

    public AuraStyle getConfiguredStyle() {
        return AuraStyle.parse(plugin.getConfig().getString("OverlordBuff.Aura.Style", "CRIMSON_SPIRAL"), AuraStyle.CRIMSON_SPIRAL);
    }

    public NamedTextColor getConfiguredGlowColor() {
        String raw = plugin.getConfig().getString("OverlordBuff.GlowColor", "RED");
        NamedTextColor parsed = parseGlowColor(raw);
        return parsed != null ? parsed : NamedTextColor.RED;
    }

    public static NamedTextColor parseGlowColor(String raw) {
        if (raw == null || raw.isBlank()) return null;
        return switch (raw.trim().toUpperCase(Locale.ROOT).replace('-', '_')) {
            case "RED", "DO" -> NamedTextColor.RED;
            case "DARK_RED", "DO_DAM" -> NamedTextColor.DARK_RED;
            case "GOLD", "VANG", "VANG_KIM" -> NamedTextColor.GOLD;
            case "YELLOW", "VANG_NHAT" -> NamedTextColor.YELLOW;
            case "GREEN", "XANH_LA" -> NamedTextColor.GREEN;
            case "DARK_GREEN" -> NamedTextColor.DARK_GREEN;
            case "AQUA", "XANH_NGOC" -> NamedTextColor.AQUA;
            case "DARK_AQUA" -> NamedTextColor.DARK_AQUA;
            case "BLUE", "XANH_DUONG" -> NamedTextColor.BLUE;
            case "LIGHT_PURPLE", "HONG", "TIM_NHAT" -> NamedTextColor.LIGHT_PURPLE;
            case "DARK_PURPLE", "TIM" -> NamedTextColor.DARK_PURPLE;
            case "WHITE", "TRANG" -> NamedTextColor.WHITE;
            default -> null;
        };
    }

    public static String glowColorName(NamedTextColor color) {
        if (color == null) return "RED";
        for (String name : GLOW_COLOR_NAMES) {
            if (color.equals(parseGlowColor(name))) return name;
        }
        return color.toString().toUpperCase(Locale.ROOT);
    }

    public static List<String> styleNames() {
        return Arrays.stream(AuraStyle.values()).map(Enum::name).toList();
    }

    private PreviewSession getActivePreview(UUID uuid) {
        PreviewSession s = previewSessions.get(uuid);
        if (s == null) return null;
        if (System.currentTimeMillis() >= s.expiresAt()) {
            previewSessions.remove(uuid);
            return null;
        }
        return s;
    }

    // ==================== GLOWING COLOR (PROTOCOLTAB-SAFE) ====================

    private void applyGlow(Player player, NamedTextColor color) {
        if (!player.isGlowing()) {
            player.setGlowing(true);
        }
        glowingPlayers.add(player.getUniqueId());

        Scoreboard mainBoard = Bukkit.getScoreboardManager().getMainScoreboard();
        Team current = mainBoard.getEntryTeam(player.getName());

        if (current != null && !current.getName().startsWith("tmwar_g_")) {
            // Player already belongs to a ProtocolTab sorting team (e.g. a_PlayerName):
            // Save original color once, then override color without touching prefix/sorting!
            SavedTeamColor prev = savedTeamColors.get(player.getUniqueId());
            if (prev == null || prev.isFallbackTeam || !prev.teamName.equals(current.getName())) {
                NamedTextColor orig = current.hasColor() ? NamedTextColor.nearestTo(current.color()) : null;
                savedTeamColors.put(player.getUniqueId(), new SavedTeamColor(current.getName(), orig, false));
            }
            if (!current.hasColor() || !color.equals(NamedTextColor.nearestTo(current.color()))) {
                current.color(color);
            }
        } else {
            // Fallback team if no ProtocolTab team exists for this player
            String teamName = "tmwar_g_" + glowColorName(color).toLowerCase(Locale.ROOT);
            if (teamName.length() > 16) teamName = teamName.substring(0, 16);
            if (current != null && !current.getName().equals(teamName)) {
                current.removeEntry(player.getName());
            }
            Team fallback = mainBoard.getTeam(teamName);
            if (fallback == null) {
                fallback = mainBoard.registerNewTeam(teamName);
                fallback.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            }
            fallback.color(color);
            if (!fallback.hasEntry(player.getName())) {
                fallback.addEntry(player.getName());
            }
            savedTeamColors.put(player.getUniqueId(), new SavedTeamColor(teamName, null, true));
        }
    }

    private void removeGlow(Player player) {
        if (glowingPlayers.remove(player.getUniqueId())) {
            player.setGlowing(false);
        }
        SavedTeamColor saved = savedTeamColors.remove(player.getUniqueId());
        if (saved == null) return;

        Scoreboard mainBoard = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = mainBoard.getTeam(saved.teamName);
        if (team == null) return;

        if (saved.isFallbackTeam) {
            team.removeEntry(player.getName());
        } else {
            // Restore ProtocolTab team's original color
            team.color(saved.originalColor);
        }
    }

    private void cleanupFallbackTeams() {
        Scoreboard mainBoard = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Team t : mainBoard.getTeams()) {
            if (t.getName().startsWith("tmwar_g_") && t.getEntries().isEmpty()) {
                try { t.unregister(); } catch (Throwable ignored) {}
            }
        }
    }

    // ==================== PARTICLE AURA RENDERER ====================

    private void tickAuras() {
        auraPhase = (auraPhase + 0.28) % (Math.PI * 2.0);
        boolean globalAuraEnabled = plugin.getConfig().getBoolean("OverlordBuff.Aura.Enabled", true);
        boolean globalGlowEnabled = plugin.getConfig().getBoolean("OverlordBuff.Glowing", true);
        AuraStyle configStyle = getConfiguredStyle();
        NamedTextColor configGlow = getConfiguredGlowColor();
        Color customPrimary = parseHexColor(plugin.getConfig().getString("OverlordBuff.Aura.PrimaryHex", ""));
        Color customSecondary = parseHexColor(plugin.getConfig().getString("OverlordBuff.Aura.SecondaryHex", ""));

        WarData data = plugin.getWarData();
        boolean overlordActive = plugin.getConfig().getBoolean("OverlordBuff.Enabled", true) && data.isOverlordActive();

        for (Player p : Bukkit.getOnlinePlayers()) {
            PreviewSession preview = getActivePreview(p.getUniqueId());
            boolean hasRealBuff = overlordActive && isEligibleForBuff(p);

            if (preview == null && !hasRealBuff) {
                if (glowingPlayers.contains(p.getUniqueId())) {
                    removeGlow(p);
                }
                continue;
            }

            // Re-assert glow color gently (keeps red glow intact even if ProtocolTab refreshes team)
            if (preview != null) {
                applyGlow(p, preview.glowColor());
            } else if (globalGlowEnabled) {
                applyGlow(p, configGlow);
            }

            // Skip particle spawn if player is Spectator, dead, or invisible (avoid revealing vanish)
            if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.isInvisible()) {
                continue;
            }

            AuraStyle style = preview != null ? preview.style() : (globalAuraEnabled ? configStyle : AuraStyle.NONE);
            if (style == AuraStyle.NONE) continue;

            // For preview, always show each style's signature colors so testing styles is instant & obvious;
            // For real Overlord Buff, respect optional PrimaryHex / SecondaryHex overrides from config.yml!
            Color primary = (preview == null && customPrimary != null) ? customPrimary : style.defaultPrimary;
            Color secondary = (preview == null && customSecondary != null) ? customSecondary : style.defaultSecondary;

            renderAura(p, style, primary, secondary);
        }
    }

    private void renderAura(Player player, AuraStyle style, Color primary, Color secondary) {
        Location base = player.getLocation();
        World world = base.getWorld();
        if (world == null) return;

        switch (style) {
            case BLOOD_LOTUS -> {
                // Rotating crimson lotus ring at feet + gentle rising flame embers
                Particle.DustOptions redDust = new Particle.DustOptions(primary, 1.05f);
                Particle.DustOptions darkDust = new Particle.DustOptions(secondary, 0.9f);
                double r = 0.85;
                for (int i = 0; i < 6; i++) {
                    double angle = auraPhase + (i * Math.PI / 3.0);
                    double wave = Math.sin(angle * 3.0) * 0.14;
                    double x = base.getX() + Math.cos(angle) * (r + wave);
                    double z = base.getZ() + Math.sin(angle) * (r + wave);
                    world.spawnParticle(Particle.DUST, x, base.getY() + 0.12, z, 1, 0, 0, 0, 0,
                            (i % 2 == 0) ? redDust : darkDust);
                }
                // 2 subtle rising flame sparks around body
                double fAngle = -auraPhase * 1.5;
                world.spawnParticle(Particle.FLAME,
                        base.getX() + Math.cos(fAngle) * 0.65,
                        base.getY() + 0.35 + (Math.sin(auraPhase) + 1.0) * 0.45,
                        base.getZ() + Math.sin(fAngle) * 0.65,
                        1, 0.02, 0.05, 0.02, 0.01);
                world.spawnParticle(Particle.CRIMSON_SPORE,
                        base.getX(), base.getY() + 0.9, base.getZ(), 2, 0.45, 0.5, 0.45, 0.01);
            }
            case CRIMSON_SPIRAL -> {
                // Double helix coiling from feet to shoulders with color transition (Red -> Gold)
                Particle.DustTransition trans = new Particle.DustTransition(primary, secondary, 1.1f);
                double radius = 0.72;
                double h1 = (auraPhase / (Math.PI * 2.0)) * 1.85;
                double h2 = ((auraPhase + Math.PI) % (Math.PI * 2.0)) / (Math.PI * 2.0) * 1.85;

                double a1 = auraPhase * 2.0;
                double a2 = a1 + Math.PI;
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                        base.getX() + Math.cos(a1) * radius, base.getY() + 0.1 + h1, base.getZ() + Math.sin(a1) * radius,
                        2, 0.02, 0.02, 0.02, 0, trans);
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                        base.getX() + Math.cos(a2) * radius, base.getY() + 0.1 + h2, base.getZ() + Math.sin(a2) * radius,
                        2, 0.02, 0.02, 0.02, 0, trans);

                // Base accent ring (3 points)
                Particle.DustOptions baseDust = new Particle.DustOptions(primary, 0.85f);
                for (int i = 0; i < 3; i++) {
                    double ba = -auraPhase + (i * Math.PI * 2.0 / 3.0);
                    world.spawnParticle(Particle.DUST,
                            base.getX() + Math.cos(ba) * 0.8, base.getY() + 0.1, base.getZ() + Math.sin(ba) * 0.8,
                            1, 0, 0, 0, 0, baseDust);
                }
            }
            case BLOOD_CROWN -> {
                // Sovereign crimson crown halo above head + subtle ground aura
                Particle.DustOptions crownDust = new Particle.DustOptions(primary, 0.95f);
                Particle.DustOptions subDust = new Particle.DustOptions(secondary, 0.85f);
                double crownY = base.getY() + 2.18;
                double cr = 0.42;
                for (int i = 0; i < 6; i++) {
                    double a = auraPhase + (i * Math.PI / 3.0);
                    world.spawnParticle(Particle.DUST,
                            base.getX() + Math.cos(a) * cr, crownY, base.getZ() + Math.sin(a) * cr,
                            1, 0, 0, 0, 0, crownDust);
                }
                // Ground pulse ring (4 points)
                for (int i = 0; i < 4; i++) {
                    double a = -auraPhase + (i * Math.PI / 2.0);
                    world.spawnParticle(Particle.DUST,
                            base.getX() + Math.cos(a) * 0.85, base.getY() + 0.12, base.getZ() + Math.sin(a) * 0.85,
                            1, 0, 0, 0, 0, subDust);
                }
            }
            case IMPERIAL_GOLD -> {
                // Golden formation ring + orbiting END_ROD starlight
                Particle.DustTransition goldTrans = new Particle.DustTransition(primary, secondary, 1.05f);
                for (int i = 0; i < 5; i++) {
                    double a = auraPhase + (i * Math.PI * 2.0 / 5.0);
                    world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                            base.getX() + Math.cos(a) * 0.82, base.getY() + 0.12, base.getZ() + Math.sin(a) * 0.82,
                            1, 0, 0, 0, 0, goldTrans);
                }
                double orbAngle = -auraPhase * 1.6;
                world.spawnParticle(Particle.END_ROD,
                        base.getX() + Math.cos(orbAngle) * 0.78,
                        base.getY() + 1.05 + Math.sin(auraPhase * 2.0) * 0.35,
                        base.getZ() + Math.sin(orbAngle) * 0.78,
                        1, 0, 0, 0, 0);
            }
            case SOVEREIGN_SPARK -> {
                // Crimson domain ring + crackling lightning sparks around torso
                Particle.DustOptions redDust = new Particle.DustOptions(primary, 1.05f);
                for (int i = 0; i < 5; i++) {
                    double a = auraPhase * 1.4 + (i * Math.PI * 2.0 / 5.0);
                    world.spawnParticle(Particle.DUST,
                            base.getX() + Math.cos(a) * 0.85, base.getY() + 0.12, base.getZ() + Math.sin(a) * 0.85,
                            1, 0, 0, 0, 0, redDust);
                }
                double s1 = auraPhase * 2.3;
                world.spawnParticle(Particle.ELECTRIC_SPARK,
                        base.getX() + Math.cos(s1) * 0.65,
                        base.getY() + 0.85 + Math.cos(auraPhase) * 0.4,
                        base.getZ() + Math.sin(s1) * 0.65,
                        2, 0.12, 0.15, 0.12, 0.02);
                world.spawnParticle(Particle.FLAME,
                        base.getX() - Math.cos(s1) * 0.6,
                        base.getY() + 0.65,
                        base.getZ() - Math.sin(s1) * 0.6,
                        1, 0.02, 0.04, 0.02, 0.01);
            }
            case CELESTIAL_JADE -> {
                // 3FMC signature Jade-Green cultivation ring + rising spiritual wisps
                Particle.DustTransition jadeTrans = new Particle.DustTransition(primary, secondary, 1.05f);
                for (int i = 0; i < 6; i++) {
                    double a = auraPhase + (i * Math.PI / 3.0);
                    world.spawnParticle(Particle.DUST_COLOR_TRANSITION,
                            base.getX() + Math.cos(a) * 0.82, base.getY() + 0.15, base.getZ() + Math.sin(a) * 0.82,
                            1, 0, 0, 0, 0, jadeTrans);
                }
                double wa = -auraPhase * 1.3;
                world.spawnParticle(Particle.END_ROD,
                        base.getX() + Math.cos(wa) * 0.68,
                        base.getY() + 0.4 + ((auraPhase / (Math.PI * 2.0)) * 1.4),
                        base.getZ() + Math.sin(wa) * 0.68,
                        1, 0, 0, 0, 0);
            }
            case NONE -> {}
        }
    }

    private static Color parseHexColor(String hex) {
        if (hex == null || hex.isBlank()) return null;
        String clean = hex.trim();
        if (clean.startsWith("#")) clean = clean.substring(1);
        if (clean.length() != 6) return null;
        try {
            int rgb = Integer.parseInt(clean, 16);
            return Color.fromRGB((rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    // ==================== ATTRIBUTES & PERIODIC TASKS ====================

    private void ensureModifier(Player p, Attribute attr, NamespacedKey key, double amount) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        AttributeModifier existing = inst.getModifier(key);
        if (amount <= 0) {
            if (existing != null) removeModifier(p, attr, key);
            return;
        }
        if (existing != null && Math.abs(existing.getAmount() - amount) < 0.0001) {
            return;
        }
        if (existing != null) inst.removeModifier(key);
        inst.addModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void removeModifier(Player p, Attribute attr, NamespacedKey key) {
        AttributeInstance inst = p.getAttribute(attr);
        if (inst == null) return;
        inst.removeModifier(key);
        if (attr == Attribute.MAX_HEALTH && p.getHealth() > inst.getValue()) {
            p.setHealth(Math.max(1.0, inst.getValue()));
        }
    }

    private void pulseLinhKhi() {
        if (!plugin.getConfig().getBoolean("OverlordBuff.Enabled", true)) return;
        WarData data = plugin.getWarData();
        if (!data.isOverlordActive()) return;
        long bonus = plugin.getConfig().getLong("OverlordBuff.BonusLinhKhiPerPulse", 35L);
        if (bonus <= 0) return;

        GuildData g = plugin.getTuTienBridge().getGuildByUuid(data.overlordGuildUuid);
        if (g == null) return;
        for (Player p : plugin.getTuTienBridge().getOnlineMembers(g)) {
            plugin.getTuTienBridge().giveLinhKhi(p, bonus);
        }
    }

    private void checkExpiry() {
        WarData data = plugin.getWarData();
        if (data.overlordGuildUuid != null && !data.overlordGuildUuid.isEmpty() && !data.isOverlordActive()) {
            clearOverlord();
            return;
        }
        // Clean up expired previews and refresh active buffs
        long now = System.currentTimeMillis();
        previewSessions.entrySet().removeIf(e -> now >= e.getValue().expiresAt());
        refreshAllOnline();
    }
}
