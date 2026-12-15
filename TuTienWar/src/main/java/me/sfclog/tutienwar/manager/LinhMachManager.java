package me.sfclog.tutienwar.manager;

import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.hook.LinhMachHooks;
import me.sfclog.tutienwar.model.WarData;
import me.sfclog.tutienwar.util.TextUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Mode 4: Linh Mạch Giáng Thế (Cultivation Vein Event).
 * Fully config-driven & hot-reloadable via /tmwaradmin reload.
 */
public class LinhMachManager {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static final class Spot {
        public final String id;
        public final String displayName;
        public final String world;
        public final double x;
        public final double y;
        public final double z;
        public final double radius;
        public final String region;

        public Spot(String id, String displayName, String world, double x, double y, double z, double radius, String region) {
            this.id = id;
            this.displayName = (displayName == null || displayName.isBlank()) ? id : displayName;
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.radius = Math.max(2.0, radius);
            this.region = region == null ? "" : region.trim();
        }

        public String coordsText() {
            return String.format(Locale.US, "%d, %d, %d", (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        }

        public Location toLocation() {
            World w = Bukkit.getWorld(world);
            return w != null ? new Location(w, x, y, z) : null;
        }
    }

    public static final class QualitySpec {
        public final String key;
        public final String displayName;
        public final double multiplier;
        public final String colorHex;
        public final Color bukkitColor;
        public final BossBar.Color bossBarColor;

        public QualitySpec(String key, String displayName, double multiplier, String colorHex, BossBar.Color bossBarColor) {
            this.key = key;
            this.displayName = displayName;
            this.multiplier = multiplier;
            this.colorHex = normalizeHexTag(colorHex, "&#48FB6A");
            this.bukkitColor = parseHexColor(colorHex, Color.fromRGB(0x48, 0xFB, 0x6A));
            this.bossBarColor = bossBarColor;
        }
    }

    public static final class Session {
        public final long startTime;
        public final long endTime;
        public final int totalWaves;
        public final long waveDurationSec;
        public final BossBar bossBar;

        public int currentWave = 1;
        public long waveStartTime;
        public long waveEndTime;
        public Spot currentSpot;
        public String previousSpotId = "";
        public QualitySpec currentQuality;
        public boolean warnedPreShift = false;

        public boolean contested = false;
        public int activeSitters = 0;
        public double currentEfficiency = 1.0;

        public final Map<UUID, Integer> sitStreakSeconds = new ConcurrentHashMap<>();
        public final Map<UUID, Long> sitStartEpoch = new ConcurrentHashMap<>();
        public final Map<UUID, Integer> playerPulses = new ConcurrentHashMap<>();
        public final Map<UUID, Integer> playerDefenderKills = new ConcurrentHashMap<>();
        public final Map<UUID, Long> playerTotalBonusLinhKhi = new ConcurrentHashMap<>();
        public final Map<UUID, Integer> playerScores = new ConcurrentHashMap<>();
        public final Map<UUID, String> playerNames = new ConcurrentHashMap<>();
        public final Map<String, Long> defenderAntiFarm = new ConcurrentHashMap<>();

        public Session(long startTime, long endTime, int totalWaves, long waveDurationSec, BossBar bossBar) {
            this.startTime = startTime;
            this.endTime = endTime;
            this.totalWaves = totalWaves;
            this.waveDurationSec = waveDurationSec;
            this.bossBar = bossBar;
        }
    }

    private final Main plugin;
    private final NamespacedKey visualEntityKey;
    private final Map<String, Spot> spots = new LinkedHashMap<>();
    private final Map<UUID, Long> sitCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> dailyPulses = new ConcurrentHashMap<>();
    private LocalDate dailyTrackerDate = LocalDate.now(VN_ZONE);

    private Session activeSession;
    private BukkitTask logicTask;
    private BukkitTask particleTask;
    private double particlePhase = 0.0;

    // Live 3D Beacon Beam & Floating Marker entities (non-persistent, zero world block edits)
    private BlockDisplay beamCore;
    private BlockDisplay beamOuter;
    private BlockDisplay beamBase;
    private TextDisplay floatingLabel;
    private String lastRenderedVisualState = "";

    public LinhMachManager(Main plugin) {
        this.plugin = plugin;
        this.visualEntityKey = new NamespacedKey(plugin, "linhmach_visual");
        sweepLeftoverVisuals();
        loadSpots();
    }

    public void reloadConfigValues() {
        loadSpots();
        // If a session is running and its current spot was updated in config, refresh the reference
        Session s = this.activeSession;
        if (s != null && s.currentSpot != null) {
            Spot updated = spots.get(s.currentSpot.id.toLowerCase(Locale.ROOT));
            if (updated != null) {
                s.currentSpot = updated;
            }
            s.currentQuality = readQualitySpec(s.currentQuality != null ? s.currentQuality.key : "THUONG");
            despawnVisualEntities();
            syncVisualEntities(s);
        }
    }

    // ==================== SPOT POOL ====================

    public void loadSpots() {
        spots.clear();
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("LinhMach.Spots");
        if (sec == null) return;
        String defWorld = plugin.getConfig().getString("LinhMach.World", "biCanh");
        for (String id : sec.getKeys(false)) {
            ConfigurationSection sub = sec.getConfigurationSection(id);
            if (sub == null) continue;
            String name = sub.getString("DisplayName", id);
            String world = sub.getString("World", defWorld);
            double x = sub.getDouble("X", 0.0);
            double y = sub.getDouble("Y", 64.0);
            double z = sub.getDouble("Z", 0.0);
            double radius = sub.getDouble("Radius", plugin.getConfig().getDouble("LinhMach.DefaultRadius", 7.0));
            String region = sub.getString("Region", "");
            spots.put(id.toLowerCase(Locale.ROOT), new Spot(id, name, world, x, y, z, radius, region));
        }
    }

    public Spot addSpot(String id, String displayName, Location loc, double radius, String region) {
        String cleanId = id.trim().replaceAll("[^a-zA-Z0-9_-]", "");
        if (cleanId.isEmpty() || loc == null || loc.getWorld() == null) return null;
        double safeRadius = Math.max(2.0, radius);
        String name = (displayName == null || displayName.isBlank()) ? cleanId : displayName.trim();
        String base = "LinhMach.Spots." + cleanId;
        plugin.getConfig().set(base + ".DisplayName", name);
        plugin.getConfig().set(base + ".World", loc.getWorld().getName());
        plugin.getConfig().set(base + ".X", Math.floor(loc.getX()) + 0.5);
        plugin.getConfig().set(base + ".Y", Math.floor(loc.getY()));
        plugin.getConfig().set(base + ".Z", Math.floor(loc.getZ()) + 0.5);
        plugin.getConfig().set(base + ".Radius", safeRadius);
        plugin.getConfig().set(base + ".Region", region == null ? "" : region.trim());
        plugin.saveConfig();
        loadSpots();
        return spots.get(cleanId.toLowerCase(Locale.ROOT));
    }

    public boolean removeSpot(String id) {
        if (id == null) return false;
        Spot found = spots.get(id.toLowerCase(Locale.ROOT));
        if (found == null) return false;
        plugin.getConfig().set("LinhMach.Spots." + found.id, null);
        plugin.saveConfig();
        loadSpots();
        return true;
    }

    public List<Spot> getSpots() {
        return new ArrayList<>(spots.values());
    }

    public Spot getSpot(String id) {
        return id == null ? null : spots.get(id.toLowerCase(Locale.ROOT));
    }

    // ==================== LIFECYCLE ====================

    public boolean isActive() {
        return activeSession != null;
    }

    public Session getActiveSession() {
        return activeSession;
    }

    public boolean isPlayerInActiveWorld(Player player) {
        Session s = activeSession;
        if (s == null || player == null) return false;
        String w = s.currentSpot != null ? s.currentSpot.world : plugin.getConfig().getString("LinhMach.World", "biCanh");
        return player.getWorld().getName().equalsIgnoreCase(w);
    }

    public boolean isInsideSpot(Location loc, Spot spot) {
        if (loc == null || loc.getWorld() == null || spot == null) return false;
        if (!loc.getWorld().getName().equalsIgnoreCase(spot.world)) return false;
        if (!spot.region.isEmpty() && plugin.getWorldGuardHook().isReady()
                && plugin.getWorldGuardHook().isInRegion(loc, spot.region)) {
            return true;
        }
        double dx = loc.getX() - spot.x;
        double dz = loc.getZ() - spot.z;
        double vTol = plugin.getConfig().getDouble("LinhMach.VerticalTolerance", 6.0);
        return (dx * dx + dz * dz) <= (spot.radius * spot.radius)
                && Math.abs(loc.getY() - spot.y) <= vTol;
    }

    public boolean isInsideActiveSpot(Player player) {
        Session s = activeSession;
        if (s == null || s.currentSpot == null || player == null) return false;
        return isInsideSpot(player.getLocation(), s.currentSpot);
    }

    public boolean isWithinDefenderRadius(Location loc) {
        Session s = activeSession;
        if (s == null || s.currentSpot == null || loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().getName().equalsIgnoreCase(s.currentSpot.world)) return false;
        double defRadius = plugin.getConfig().getDouble("LinhMach.DefenderKillBonus.Radius", 25.0);
        double dx = loc.getX() - s.currentSpot.x;
        double dz = loc.getZ() - s.currentSpot.z;
        return (dx * dx + dz * dz) <= (defRadius * defRadius);
    }

    public enum StartResult {
        STARTED,
        ALREADY_RUNNING,
        OTHER_EVENT_RUNNING,
        NO_SPOTS,
        NOT_ENOUGH_ONLINE,
        DISABLED
    }

    public StartResult start(long customTotalSec, boolean force) {
        if (!plugin.getConfig().getBoolean("LinhMach.Enabled", true)) return StartResult.DISABLED;
        if (activeSession != null) return StartResult.ALREADY_RUNNING;
        if (!plugin.getConfig().getBoolean("LinhMach.AllowOverlapWithWar", false)
                && plugin.getWarManager().getActiveEvent() != null) {
            return StartResult.OTHER_EVENT_RUNNING;
        }
        loadSpots();
        if (spots.isEmpty()) return StartResult.NO_SPOTS;

        if (!force) {
            int minOnline = plugin.getConfig().getInt("LinhMach.MinOnlineToStart", 2);
            int eligibleOnline = plugin.getLang().getAudience().size();
            if (eligibleOnline < minOnline) {
                plugin.getLogger().info("[LinhMach] Bỏ qua tự động mở sự kiện vì chỉ có " + eligibleOnline
                        + "/" + minOnline + " người chơi online.");
                return StartResult.NOT_ENOUGH_ONLINE;
            }
        }

        int totalWaves = Math.max(1, plugin.getConfig().getInt("LinhMach.TotalWaves", 3));
        long totalSec = customTotalSec > 0
                ? customTotalSec
                : plugin.getConfig().getLong("LinhMach.DurationSeconds", 900L);
        long waveSec = Math.max(15L, totalSec / totalWaves);
        totalSec = waveSec * totalWaves;

        long now = System.currentTimeMillis();
        BossBar bar = BossBar.bossBar(
                TextUtil.comp("&#48FB6A✦ Linh Mạch Giáng Thế &8| &e" + TextUtil.formatDuration(totalSec)),
                1.0f, BossBar.Color.GREEN, BossBar.Overlay.NOTCHED_10);

        Session s = new Session(now, now + totalSec * 1000L, totalWaves, waveSec, bar);
        s.currentWave = 1;
        s.waveStartTime = now;
        s.waveEndTime = now + waveSec * 1000L;
        s.currentSpot = pickNextSpot("");
        s.currentQuality = rollQualityForWave(1);
        this.activeSession = s;

        syncVisualEntities(s);
        startTasks();
        announceStart(s);
        return StartResult.STARTED;
    }

    public boolean nextSpot(boolean manual) {
        Session s = activeSession;
        if (s == null) return false;
        long now = System.currentTimeMillis();
        s.previousSpotId = s.currentSpot != null ? s.currentSpot.id : "";
        if (!manual) {
            s.currentWave++;
        } else if (s.currentWave < s.totalWaves) {
            s.currentWave++;
        }
        s.waveStartTime = now;
        s.waveEndTime = Math.min(s.endTime, now + s.waveDurationSec * 1000L);
        s.warnedPreShift = false;
        s.currentSpot = pickNextSpot(s.previousSpotId);
        s.currentQuality = rollQualityForWave(s.currentWave);
        s.sitStreakSeconds.clear();
        s.sitStartEpoch.clear();

        despawnVisualEntities();
        syncVisualEntities(s);
        announceSpotShift(s);
        return true;
    }

    public void stop(boolean awardRewards) {
        Session s = this.activeSession;
        if (s == null) return;
        this.activeSession = null;

        if (logicTask != null) { logicTask.cancel(); logicTask = null; }
        if (particleTask != null) { particleTask.cancel(); particleTask = null; }
        despawnVisualEntities();

        for (Player p : Bukkit.getOnlinePlayers()) {
            p.hideBossBar(s.bossBar);
        }

        if (!awardRewards) return;

        List<Map.Entry<UUID, Integer>> ranked = new ArrayList<>(s.playerScores.entrySet());
        ranked.sort(Map.Entry.<UUID, Integer>comparingByValue().reversed());

        if (ranked.isEmpty()) {
            plugin.getLang().broadcast("LinhMach.EndNoParticipant");
            return;
        }

        plugin.getLang().broadcastLines("LinhMach.EndHeader");
        String winnerName = "";
        int winnerScore = 0;
        int winnerKills = 0;

        for (int i = 0; i < Math.min(3, ranked.size()); i++) {
            UUID uid = ranked.get(i).getKey();
            int score = ranked.get(i).getValue();
            String pName = s.playerNames.getOrDefault(uid, "Đạo hữu");
            int pulses = s.playerPulses.getOrDefault(uid, 0);
            int kills = s.playerDefenderKills.getOrDefault(uid, 0);
            long totalLk = s.playerTotalBonusLinhKhi.getOrDefault(uid, 0L);

            if (i == 0) {
                winnerName = pName;
                winnerScore = score;
                winnerKills = kills;
            }

            String tierKey = "LinhMach.Rewards.Top" + (i + 1);
            grantTopReward(uid, pName, tierKey);

            plugin.getLang().broadcast("LinhMach.EndTopRow",
                    "rank", (i + 1),
                    "player", pName,
                    "score", score,
                    "pulses", pulses,
                    "kills", kills,
                    "linhkhi", TextUtil.formatLong(totalLk));
        }
        plugin.getLang().broadcastLines("LinhMach.EndFooter");

        if (!winnerName.isEmpty()) {
            plugin.getLang().showTitleGlobal("Titles.LinhMachEnd",
                    "<grad:#48FB6A:#FFD700>&l✦ LINH MẠCH KHÉP LẠI ✦</grad>",
                    "&fĐệ Nhất Tu Sĩ: &#FFD700&l<player> &8(&e<score> điểm&8)",
                    "player", winnerName, "score", winnerScore);
            playGlobalSound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.85f, 1.05f);

            plugin.getWarData().addHistory(new WarData.HistoryEntry(
                    System.currentTimeMillis(),
                    "Linh Mạch Giáng Thế",
                    winnerName,
                    winnerScore + "đ (" + ranked.size() + " tu sĩ tham gia)",
                    winnerName,
                    winnerKills));
            plugin.getStorage().saveAsync(plugin.getWarData());
        }
    }

    public void stopOnDisable() {
        stop(false);
    }

    // ==================== SIT COOLDOWN & UNSEAT HOOKS ====================

    public long getSitCooldownRemainingMs(Player player) {
        if (player == null) return 0L;
        Long until = sitCooldowns.get(player.getUniqueId());
        if (until == null) return 0L;
        long rem = until - System.currentTimeMillis();
        if (rem <= 0L) {
            sitCooldowns.remove(player.getUniqueId());
            return 0L;
        }
        return rem;
    }

    public void onMeleeUnseated(Player victim, Player attacker) {
        if (victim == null) return;
        Session s = activeSession;
        if (s != null) {
            s.sitStreakSeconds.remove(victim.getUniqueId());
            s.sitStartEpoch.remove(victim.getUniqueId());
        }
        long cdSec = Math.max(0L, plugin.getConfig().getLong("LinhMach.MeleeUnseatCooldownSeconds", 6L));
        if (cdSec > 0) {
            sitCooldowns.put(victim.getUniqueId(), System.currentTimeMillis() + cdSec * 1000L);
        }
        plugin.getLang().send(victim, "LinhMach.MeleeUnseatedVictim",
                "attacker", attacker != null ? attacker.getName() : "Đối thủ",
                "sec", cdSec);
        victim.sendActionBar(TextUtil.comp("&#FF4D6D⚔ Bị &e" + (attacker != null ? attacker.getName() : "đối thủ")
                + " &#FF4D6Dđánh bật tọa thiền! Chờ &e" + cdSec + "s &fđể ngồi lại!"));
        victim.playSound(victim.getLocation(), Sound.ITEM_SHIELD_BREAK, 0.9f, 0.9f);

        if (attacker != null) {
            attacker.sendActionBar(TextUtil.comp("&#48FB6A⚔ Đã phá tọa thiền của &e" + victim.getName() + "&f!"));
            attacker.playSound(attacker.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 0.8f, 1.1f);
        }
    }

    public void resetSitProgress(UUID uuid) {
        Session s = activeSession;
        if (s != null) {
            s.sitStreakSeconds.remove(uuid);
            s.sitStartEpoch.remove(uuid);
        }
    }

    public void handleQuit(Player player) {
        if (player == null) return;
        UUID uid = player.getUniqueId();
        sitCooldowns.remove(uid);
        Session s = activeSession;
        if (s != null) {
            s.sitStreakSeconds.remove(uid);
            s.sitStartEpoch.remove(uid);
            player.hideBossBar(s.bossBar);
        }
    }

    // ==================== DEFENDER KILL BONUS ====================

    public void handleKill(Player killer, Player victim) {
        Session s = activeSession;
        if (s == null || s.currentSpot == null || killer == null || victim == null) return;
        if (killer.getUniqueId().equals(victim.getUniqueId())) return;
        if (!plugin.getConfig().getBoolean("LinhMach.DefenderKillBonus.Enabled", true)) return;
        if (!plugin.getLang().isAllowedParticipant(killer) || !plugin.getLang().isAllowedParticipant(victim)) return;

        // Same-guild check
        if (plugin.getConfig().getBoolean("PvP.BlockFriendlyFireAlways", true)
                && plugin.getTuTienBridge().isSameGuild(killer, victim)) {
            return;
        }
        // Within defender radius of active Linh Mạch
        if (!isWithinDefenderRadius(victim.getLocation()) && !isWithinDefenderRadius(killer.getLocation())) {
            return;
        }

        long now = System.currentTimeMillis();
        long antiFarmMs = plugin.getConfig().getLong("LinhMach.DefenderKillBonus.AntiFarmSeconds", 60L) * 1000L;
        String pairKey = killer.getUniqueId() + ":" + victim.getUniqueId();
        Long last = s.defenderAntiFarm.get(pairKey);
        if (antiFarmMs > 0 && last != null && (now - last) < antiFarmMs) {
            long rem = Math.max(1L, (antiFarmMs - (now - last)) / 1000L);
            killer.sendActionBar(TextUtil.comp("&#FFC98A⏳ Chống farm bảo kê: chờ &c" + rem + "s &fhoặc hạ đối thủ khác!"));
            return;
        }
        s.defenderAntiFarm.put(pairKey, now);

        double pulseEquiv = plugin.getConfig().getDouble("LinhMach.DefenderKillBonus.PulseEquivalent", 2.0);
        long base = plugin.getTuTienBridge().getBaseLinhKhiHapThu(killer);
        double rankPerPulse = resolveRankBonusPer15s(killer);
        long bonusLk = Math.max(1L, Math.round(base * rankPerPulse * pulseEquiv));

        plugin.getTuTienBridge().giveLinhKhi(killer, bonusLk);
        s.playerNames.put(killer.getUniqueId(), killer.getName());
        s.playerDefenderKills.merge(killer.getUniqueId(), 1, Integer::sum);
        s.playerTotalBonusLinhKhi.merge(killer.getUniqueId(), bonusLk, Long::sum);
        int killPts = plugin.getConfig().getInt("LinhMach.Scoring.PointsPerDefenderKill", 25);
        s.playerScores.merge(killer.getUniqueId(), killPts, Integer::sum);

        plugin.getLang().send(killer, "LinhMach.DefenderKillReward",
                "victim", victim.getName(),
                "linhkhi", TextUtil.formatLong(bonusLk),
                "pts", killPts);
        killer.sendActionBar(TextUtil.comp("&#48FB6A⚔ Bảo kê Linh Mạch! Hạ &e" + victim.getName()
                + " &8» &#55D6FF+" + TextUtil.formatLong(bonusLk) + " Linh Khí &8(&e+" + killPts + "đ&8)"));
        killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.9f, 1.35f);
    }

    // ==================== TICK LOOPS ====================

    private void startTasks() {
        if (logicTask != null) logicTask.cancel();
        if (particleTask != null) particleTask.cancel();
        logicTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickSecond, 20L, 20L);
        long pInterval = Math.max(2L, plugin.getConfig().getLong("LinhMach.Visuals.ParticleTickInterval", 4L));
        particleTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickParticles, 4L, pInterval);
    }

    private void tickSecond() {
        Session s = activeSession;
        if (s == null) return;

        long now = System.currentTimeMillis();
        // Reset daily pulse tracker at midnight VN
        LocalDate today = LocalDate.now(VN_ZONE);
        if (!today.equals(dailyTrackerDate)) {
            dailyTrackerDate = today;
            dailyPulses.clear();
        }
        // Prune expired sit cooldowns & anti-farm
        sitCooldowns.entrySet().removeIf(e -> e.getValue() <= now);
        long defAntiFarmMs = plugin.getConfig().getLong("LinhMach.DefenderKillBonus.AntiFarmSeconds", 60L) * 1000L;
        s.defenderAntiFarm.entrySet().removeIf(e -> (now - e.getValue()) > defAntiFarmMs);

        // End of event?
        if (now >= s.endTime) {
            stop(true);
            return;
        }

        // Wave shift check
        long waveRemainSec = Math.max(0L, (s.waveEndTime - now) / 1000L);
        long preWarnSec = Math.min(
                plugin.getConfig().getLong("LinhMach.PreShiftWarningSeconds", 30L),
                Math.max(5L, s.waveDurationSec - 5L));

        if (s.currentWave < s.totalWaves) {
            if (now >= s.waveEndTime) {
                nextSpot(false);
                return;
            }
            if (!s.warnedPreShift && waveRemainSec <= preWarnSec && waveRemainSec > 0) {
                s.warnedPreShift = true;
                announcePreShiftWarning(s, waveRemainSec);
            }
        }

        Spot spot = s.currentSpot;
        QualitySpec quality = s.currentQuality;
        if (spot == null || quality == null) return;

        LinhMachHooks hooks = plugin.getLinhMachHooks();
        Set<String> factionsInCircle = new HashSet<>();
        List<Player> validSitters = new ArrayList<>();
        Set<UUID> stillSittingInside = new HashSet<>();

        for (Player p : plugin.getLang().getAudience()) {
            if (!p.isOnline() || p.isDead()) {
                s.sitStreakSeconds.remove(p.getUniqueId());
                s.sitStartEpoch.remove(p.getUniqueId());
                continue;
            }
            if (!isInsideSpot(p.getLocation(), spot)) {
                s.sitStreakSeconds.remove(p.getUniqueId());
                s.sitStartEpoch.remove(p.getUniqueId());
                continue;
            }

            // Inside active Linh Mạch!
            boolean invisOrVanish = hooks.isInvisibleOrVanished(p);
            boolean sitting = hooks.isSitting(p);

            if (invisOrVanish) {
                if (sitting) {
                    hooks.unseat(p);
                    plugin.getLang().send(p, "LinhMach.InvisibilityUnseated");
                    p.sendActionBar(TextUtil.comp("&#FF4D6D✘ Tàng hình / Vanish bị buộc đứng dậy khỏi Linh Mạch!"));
                    p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.9f, 1.0f);
                }
                s.sitStreakSeconds.remove(p.getUniqueId());
                s.sitStartEpoch.remove(p.getUniqueId());
                continue;
            }

            // Count every visible player inside the circle for Contested check
            GuildData g = plugin.getTuTienBridge().getGuild(p);
            String factionKey = (g != null && g.uuid != null && !g.uuid.isBlank())
                    ? ("G:" + g.uuid)
                    : ("S:" + p.getUniqueId());
            factionsInCircle.add(factionKey);

            if (!sitting) {
                s.sitStreakSeconds.remove(p.getUniqueId());
                s.sitStartEpoch.remove(p.getUniqueId());
                continue;
            }

            // If PvPToggle is NOT ignoring this world and player has PvP disabled -> try force-enable or block bonus
            if (hooks.isPvPDisabledInWorld(p)) {
                if (plugin.getConfig().getBoolean("LinhMach.ForceEnablePvPToggle", true)) {
                    hooks.forceEnablePvP(p);
                }
                if (hooks.isPvPDisabledInWorld(p)) {
                    p.sendActionBar(TextUtil.comp("&#FF4D6D✘ PvP đang bị tắt — không thể nhận Linh Khí Linh Mạch!"));
                    s.sitStreakSeconds.remove(p.getUniqueId());
                    continue;
                }
            }

            stillSittingInside.add(p.getUniqueId());
            s.sitStartEpoch.putIfAbsent(p.getUniqueId(), now);
            validSitters.add(p);
        }

        // Cleanup stale streak entries for players no longer sitting inside
        s.sitStreakSeconds.keySet().removeIf(uid -> !stillSittingInside.contains(uid));
        s.sitStartEpoch.keySet().removeIf(uid -> !stillSittingInside.contains(uid));

        // Sort validSitters by earliest sitStartEpoch for deterministic Anti-Clone IP priority
        validSitters.sort(Comparator.comparingLong(p -> s.sitStartEpoch.getOrDefault(p.getUniqueId(), now)));

        int maxPerIp = Math.max(0, plugin.getConfig().getInt("LinhMach.MaxAccountsPerIp", 1));
        Map<String, Integer> ipCounts = new HashMap<>();
        List<Player> eligibleSitters = new ArrayList<>();
        List<Player> ipBlockedSitters = new ArrayList<>();

        for (Player p : validSitters) {
            if (maxPerIp <= 0) {
                eligibleSitters.add(p);
                continue;
            }
            String ip = canonicalIp(p);
            int cur = ipCounts.getOrDefault(ip, 0);
            if (cur < maxPerIp) {
                ipCounts.put(ip, cur + 1);
                eligibleSitters.add(p);
            } else {
                ipBlockedSitters.add(p);
            }
        }

        for (Player blocked : ipBlockedSitters) {
            s.sitStreakSeconds.remove(blocked.getUniqueId());
            blocked.sendActionBar(TextUtil.comp("&#FF4D6D✘ Chống treo clone IP: tối đa &e" + maxPerIp
                    + " &ftài khoản/IP được nhận Linh Khí trong vòng!"));
        }

        // Contested & Dilution multipliers
        boolean contested = factionsInCircle.size() >= 2;
        double contestedMult = contested
                ? plugin.getConfig().getDouble("LinhMach.ContestedMultiplier", 0.50)
                : 1.0;

        int maxOptimal = Math.max(1, plugin.getConfig().getInt("LinhMach.Dilution.MaxOptimalSitters", 4));
        double perExtra = Math.max(0.0, plugin.getConfig().getDouble("LinhMach.Dilution.PerExtraSitter", 0.10));
        double minDilution = Math.max(0.05, plugin.getConfig().getDouble("LinhMach.Dilution.MinMultiplier", 0.40));
        int extraSitters = Math.max(0, eligibleSitters.size() - maxOptimal);
        double dilutionMult = Math.max(minDilution, 1.0 - (extraSitters * perExtra));

        double totalEfficiency = quality.multiplier * contestedMult * dilutionMult;
        s.contested = contested;
        s.activeSitters = eligibleSitters.size();
        s.currentEfficiency = totalEfficiency;

        int pulseSec = Math.max(3, plugin.getConfig().getInt("LinhMach.PulseSeconds", 15));
        int dailyCap = Math.max(0, plugin.getConfig().getInt("LinhMach.DailyMaxBonusPulses", 0));
        int pulseScore = plugin.getConfig().getInt("LinhMach.Scoring.PointsPerPulse", 10);

        for (Player p : eligibleSitters) {
            UUID uid = p.getUniqueId();
            if (dailyCap > 0 && dailyPulses.getOrDefault(uid, 0) >= dailyCap) {
                p.sendActionBar(TextUtil.comp("&#FFC98A⚠ Bạn đã đạt giới hạn &e" + dailyCap
                        + " nhịp &fLinh Mạch trong ngày hôm nay!"));
                continue;
            }

            int streak = s.sitStreakSeconds.merge(uid, 1, Integer::sum);
            if (streak >= pulseSec) {
                s.sitStreakSeconds.put(uid, 0);
                long base = plugin.getTuTienBridge().getBaseLinhKhiHapThu(p);
                double rankPer15s = resolveRankBonusPer15s(p);
                long bonus = Math.max(1L, Math.round(base * rankPer15s * totalEfficiency));

                plugin.getTuTienBridge().giveLinhKhi(p, bonus);
                s.playerNames.put(uid, p.getName());
                s.playerPulses.merge(uid, 1, Integer::sum);
                s.playerTotalBonusLinhKhi.merge(uid, bonus, Long::sum);
                s.playerScores.merge(uid, pulseScore, Integer::sum);
                if (dailyCap > 0) dailyPulses.merge(uid, 1, Integer::sum);

                int effPct = (int) Math.round(totalEfficiency * 100.0);
                String pulseMsg = quality.colorHex + "✦ Hấp thụ thành công! &#48FB6A+" + TextUtil.formatLong(bonus)
                        + " Linh Khí &8| &7Hiệu suất: " + (contested ? "&#FF4D6D" : "&e") + effPct + "%"
                        + (contested ? " &8(&cTRANH CHẤP&8)" : "");
                p.sendActionBar(TextUtil.comp(pulseMsg));
                p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.85f, 1.3f);
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.45f, 1.25f);
            } else {
                int effPct = (int) Math.round(totalEfficiency * 100.0);
                String barStr = buildProgressBar(streak, pulseSec, 10, contested ? "&#FF4D6D" : quality.colorHex);
                String ab = quality.colorHex + "✦ " + quality.displayName
                        + " &8| " + barStr + " &f" + streak + "/" + pulseSec + "s"
                        + " &8| &7Hiệu suất: " + (contested ? "&#FF4D6D&l" : "&e") + effPct + "%"
                        + (contested ? " &#FF4D6D⚔ TRANH CHẤP!" : (extraSitters > 0 ? " &7(Loãng " + eligibleSitters.size() + " người)" : ""));
                p.sendActionBar(TextUtil.comp(ab));
            }
        }

        // Update BossBar for all eligible online players
        long totalRemainSec = Math.max(0L, (s.endTime - now) / 1000L);
        long shiftRemainSec = (s.currentWave < s.totalWaves) ? waveRemainSec : totalRemainSec;
        long totalMs = Math.max(1L, s.endTime - s.startTime);
        float progress = (float) Math.max(0.0, Math.min(1.0, (double) (s.endTime - now) / totalMs));
        int effPct = (int) Math.round(totalEfficiency * 100.0);

        String stateTag = contested
                ? "&#FF4D6D&l⚔ TRANH CHẤP"
                : (quality.colorHex + "&l" + quality.displayName);
        String shiftLabel = (s.currentWave < s.totalWaves) ? "Đổi vị trí" : "Kết thúc";

        s.bossBar.color(contested ? BossBar.Color.RED : quality.bossBarColor);
        s.bossBar.progress(progress);
        s.bossBar.name(TextUtil.comp(
                stateTag
                        + " &8[&fĐợt " + s.currentWave + "/" + s.totalWaves + "&8] "
                        + "&7Tại &e" + spot.displayName + " &8(&b" + spot.coordsText() + "&8) "
                        + "&8| &7" + shiftLabel + ": &a" + TextUtil.formatDuration(shiftRemainSec)
                        + " &8| &7Hiệu suất: " + (contested ? "&#FF4D6D" : "&#48FB6A") + effPct + "%"));

        for (Player p : plugin.getLang().getAudience()) {
            p.showBossBar(s.bossBar);
        }

        // Sync 3D Beacon Beam & Floating Marker (handles lazy chunk load, TesterOnly visibility & live Contested color switch)
        syncVisualEntities(s);
    }

    // ==================== 3D BEACON BEAM & FLOATING MARKER ====================

    private void sweepLeftoverVisuals() {
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntitiesByClasses(BlockDisplay.class, TextDisplay.class)) {
                if (e.getPersistentDataContainer().has(visualEntityKey, PersistentDataType.BYTE)) {
                    e.remove();
                }
            }
        }
    }

    private void despawnVisualEntities() {
        if (beamCore != null) { if (beamCore.isValid()) beamCore.remove(); beamCore = null; }
        if (beamOuter != null) { if (beamOuter.isValid()) beamOuter.remove(); beamOuter = null; }
        if (beamBase != null) { if (beamBase.isValid()) beamBase.remove(); beamBase = null; }
        if (floatingLabel != null) { if (floatingLabel.isValid()) floatingLabel.remove(); floatingLabel = null; }
        lastRenderedVisualState = "";
    }

    private void syncVisualEntities(Session s) {
        if (s == null || s.currentSpot == null || s.currentQuality == null) {
            despawnVisualEntities();
            return;
        }
        if (!plugin.getConfig().getBoolean("LinhMach.Visuals.Enabled", true)) {
            despawnVisualEntities();
            return;
        }
        Spot spot = s.currentSpot;
        World w = Bukkit.getWorld(spot.world);
        if (w == null) return;
        int chunkX = ((int) Math.floor(spot.x)) >> 4;
        int chunkZ = ((int) Math.floor(spot.z)) >> 4;
        if (!w.isChunkLoaded(chunkX, chunkZ)) return;

        boolean testerOnly = plugin.getConfig().getBoolean("Testing.TesterOnlyMode", false);
        boolean beamEnabled = plugin.getConfig().getBoolean("LinhMach.Visuals.BeamEnabled", true);
        boolean labelEnabled = plugin.getConfig().getBoolean("LinhMach.Visuals.FloatingLabelEnabled", true);
        float beamHeight = (float) Math.max(20.0, plugin.getConfig().getDouble("LinhMach.Visuals.BeamHeight", 90.0));
        double labelHeight = plugin.getConfig().getDouble("LinhMach.Visuals.FloatingLabelHeight", 5.5);
        Color activeColor = s.contested
                ? parseHexColor(plugin.getConfig().getString("LinhMach.ContestedColorHex", "#FF4D6D"), Color.fromRGB(0xFF, 0x4D, 0x6D))
                : s.currentQuality.bukkitColor;
        Material outerMat = resolveBeamGlassMaterial(s);

        Location center = new Location(w, spot.x, spot.y, spot.z);
        Display.Brightness fullBright = new Display.Brightness(15, 15);

        if (beamEnabled) {
            if (beamCore == null || !beamCore.isValid()) {
                beamCore = w.spawn(center, BlockDisplay.class, bd -> {
                    bd.setBlock(Material.WHITE_STAINED_GLASS.createBlockData());
                    bd.setTransformation(new Transformation(
                            new Vector3f(-0.17f, 0.0f, -0.17f),
                            new AxisAngle4f(0f, 0f, 1f, 0f),
                            new Vector3f(0.34f, beamHeight, 0.34f),
                            new AxisAngle4f(0f, 0f, 1f, 0f)));
                    bd.setBrightness(fullBright);
                    bd.setViewRange(5.0f);
                    bd.setShadowRadius(0.0f);
                    bd.setGlowing(true);
                    bd.setGlowColorOverride(activeColor);
                    bd.setPersistent(false);
                    bd.setVisibleByDefault(!testerOnly);
                    bd.getPersistentDataContainer().set(visualEntityKey, PersistentDataType.BYTE, (byte) 1);
                });
            }
            if (beamOuter == null || !beamOuter.isValid()) {
                beamOuter = w.spawn(center, BlockDisplay.class, bd -> {
                    bd.setBlock(outerMat.createBlockData());
                    bd.setTransformation(new Transformation(
                            new Vector3f(-0.40f, 0.0f, -0.40f),
                            new AxisAngle4f(0f, 0f, 1f, 0f),
                            new Vector3f(0.80f, beamHeight, 0.80f),
                            new AxisAngle4f(0f, 0f, 1f, 0f)));
                    bd.setBrightness(fullBright);
                    bd.setViewRange(5.0f);
                    bd.setShadowRadius(0.0f);
                    bd.setPersistent(false);
                    bd.setVisibleByDefault(!testerOnly);
                    bd.getPersistentDataContainer().set(visualEntityKey, PersistentDataType.BYTE, (byte) 1);
                });
            }
            if (beamBase == null || !beamBase.isValid()) {
                beamBase = w.spawn(center, BlockDisplay.class, bd -> {
                    bd.setBlock(Material.BEACON.createBlockData());
                    bd.setTransformation(new Transformation(
                            new Vector3f(-0.45f, 0.05f, -0.45f),
                            new AxisAngle4f(0f, 0f, 1f, 0f),
                            new Vector3f(0.90f, 0.90f, 0.90f),
                            new AxisAngle4f(0f, 0f, 1f, 0f)));
                    bd.setBrightness(fullBright);
                    bd.setViewRange(4.0f);
                    bd.setShadowRadius(0.0f);
                    bd.setGlowing(true);
                    bd.setGlowColorOverride(activeColor);
                    bd.setPersistent(false);
                    bd.setVisibleByDefault(!testerOnly);
                    bd.getPersistentDataContainer().set(visualEntityKey, PersistentDataType.BYTE, (byte) 1);
                });
            }

            String stateKey = outerMat.name() + ":" + activeColor.asRGB();
            if (!stateKey.equals(lastRenderedVisualState)) {
                lastRenderedVisualState = stateKey;
                beamOuter.setBlock(outerMat.createBlockData());
                beamCore.setGlowColorOverride(activeColor);
                beamBase.setGlowColorOverride(activeColor);
            }
        } else {
            if (beamCore != null) { if (beamCore.isValid()) beamCore.remove(); beamCore = null; }
            if (beamOuter != null) { if (beamOuter.isValid()) beamOuter.remove(); beamOuter = null; }
            if (beamBase != null) { if (beamBase.isValid()) beamBase.remove(); beamBase = null; }
        }

        if (labelEnabled) {
            Location labelLoc = new Location(w, spot.x, spot.y + labelHeight, spot.z);
            if (floatingLabel == null || !floatingLabel.isValid()) {
                floatingLabel = w.spawn(labelLoc, TextDisplay.class, td -> {
                    td.setBillboard(Display.Billboard.CENTER);
                    td.setSeeThrough(true);
                    td.setShadowed(true);
                    td.setAlignment(TextDisplay.TextAlignment.CENTER);
                    td.setLineWidth(260);
                    td.setBackgroundColor(Color.fromARGB(130, 12, 16, 24));
                    td.setBrightness(fullBright);
                    td.setViewRange(4.0f);
                    td.setTransformation(new Transformation(
                            new Vector3f(0f, 0f, 0f),
                            new AxisAngle4f(0f, 0f, 1f, 0f),
                            new Vector3f(2.0f, 2.0f, 2.0f),
                            new AxisAngle4f(0f, 0f, 1f, 0f)));
                    td.setPersistent(false);
                    td.setVisibleByDefault(!testerOnly);
                    td.getPersistentDataContainer().set(visualEntityKey, PersistentDataType.BYTE, (byte) 1);
                });
            }
            int effPct = (int) Math.round(s.currentEfficiency * 100.0);
            String line1 = s.contested
                    ? "&#FF4D6D&l⚔ ĐANG TRANH CHẤP (" + effPct + "%) ⚔"
                    : (s.currentQuality.colorHex + "&l✦ " + s.currentQuality.displayName.toUpperCase(Locale.ROOT)
                            + " (" + String.format(Locale.US, "%.2fx", s.currentQuality.multiplier) + ") ✦");
            String line2 = "&e" + spot.displayName + " &8• &fĐợt " + s.currentWave + "/" + s.totalWaves
                    + " &8• &7Hiệu suất: " + (s.contested ? "&#FF4D6D" : "&#48FB6A") + effPct + "%";
            String line3 = "&7Vào vòng gõ &e/tuluyen &7hoặc &egiữ Shift 2s &7để tọa thiền";
            floatingLabel.text(TextUtil.comp(line1 + "\n" + line2 + "\n" + line3));
        } else if (floatingLabel != null) {
            if (floatingLabel.isValid()) floatingLabel.remove();
            floatingLabel = null;
        }

        // In TesterOnlyMode, reveal Display entities ONLY to eligible participants
        if (testerOnly) {
            for (Player p : plugin.getLang().getAudience()) {
                if (!p.getWorld().equals(w)) continue;
                if (beamCore != null && beamCore.isValid()) p.showEntity(plugin, beamCore);
                if (beamOuter != null && beamOuter.isValid()) p.showEntity(plugin, beamOuter);
                if (beamBase != null && beamBase.isValid()) p.showEntity(plugin, beamBase);
                if (floatingLabel != null && floatingLabel.isValid()) p.showEntity(plugin, floatingLabel);
            }
        }
    }

    private Material resolveBeamGlassMaterial(Session s) {
        if (s.contested) return Material.RED_STAINED_GLASS;
        if (s.currentQuality == null) return Material.LIME_STAINED_GLASS;
        return switch (s.currentQuality.key) {
            case "TINH_KHIET" -> Material.LIGHT_BLUE_STAINED_GLASS;
            case "THIEN_DIA" -> Material.YELLOW_STAINED_GLASS;
            default -> Material.LIME_STAINED_GLASS;
        };
    }

    /**
     * UniverseSpigot-safe visuals ONLY: DUST, END_ROD, ENCHANT, PORTAL, SOUL_FIRE_FLAME.
     * Uses Paper ParticleBuilder.force(true) (longDistance=true) so ring & pillar are visible from 160-180 blocks away!
     */
    private void tickParticles() {
        Session s = activeSession;
        if (s == null || s.currentSpot == null || s.currentQuality == null) return;
        if (!plugin.getConfig().getBoolean("LinhMach.Visuals.Enabled", true)) return;

        Spot spot = s.currentSpot;
        World w = Bukkit.getWorld(spot.world);
        if (w == null) return;

        double viewDist = Math.max(48.0, plugin.getConfig().getDouble("LinhMach.Visuals.ViewDistance", 180.0));
        double viewDistSq = viewDist * viewDist;
        List<Player> viewers = new ArrayList<>();
        for (Player p : w.getPlayers()) {
            if (!plugin.getLang().isAllowedParticipant(p)) continue;
            double dx = p.getLocation().getX() - spot.x;
            double dz = p.getLocation().getZ() - spot.z;
            if (dx * dx + dz * dz <= viewDistSq) {
                viewers.add(p);
            }
        }
        if (viewers.isEmpty()) return;

        particlePhase += 0.28;
        Color activeColor = s.contested
                ? parseHexColor(plugin.getConfig().getString("LinhMach.ContestedColorHex", "#FF4D6D"), Color.fromRGB(0xFF, 0x4D, 0x6D))
                : s.currentQuality.bukkitColor;
        Particle.DustOptions ringDust = new Particle.DustOptions(activeColor, 2.0f);
        Particle.DustOptions upperRingDust = new Particle.DustOptions(activeColor, 1.5f);
        Particle.DustOptions pillarDust = new Particle.DustOptions(activeColor, 2.2f);

        // 1. Vòng Trận Pháp mặt đất (2 tầng + force=true để nhìn rõ ranh giới vòng từ trên cao & từ xa)
        int ringPoints = Math.max(28, (int) Math.round(spot.radius * 6.5));
        double step = (Math.PI * 2.0) / ringPoints;
        double ringY = spot.y + 0.30;
        for (int i = 0; i < ringPoints; i++) {
            double angle = i * step + particlePhase * 0.22;
            double px = spot.x + Math.cos(angle) * spot.radius;
            double pz = spot.z + Math.sin(angle) * spot.radius;
            Particle.DUST.builder()
                    .location(w, px, ringY, pz)
                    .receivers(viewers)
                    .force(true)
                    .count(1)
                    .data(ringDust)
                    .spawn();
            if (i % 2 == 0) {
                Particle.DUST.builder()
                        .location(w, px, ringY + 1.15, pz)
                        .receivers(viewers)
                        .force(true)
                        .count(1)
                        .data(upperRingDust)
                        .spawn();
            }
            if (i % 6 == 0) {
                Particle accent = s.contested ? Particle.SOUL_FIRE_FLAME : Particle.ENCHANT;
                accent.builder()
                        .location(w, px, ringY + 0.55, pz)
                        .receivers(viewers)
                        .force(true)
                        .count(1)
                        .offset(0.08, 0.2, 0.08)
                        .extra(0.01)
                        .spawn();
            }
        }

        // Inner mystic rune ring (50% radius, 4 cardinal points rotating)
        double innerR = Math.max(1.2, spot.radius * 0.48);
        for (int k = 0; k < 4; k++) {
            double a = particlePhase * 0.8 + k * (Math.PI / 2.0);
            double ix = spot.x + Math.cos(a) * innerR;
            double iz = spot.z + Math.sin(a) * innerR;
            Particle.PORTAL.builder()
                    .location(w, ix, ringY + 0.25, iz)
                    .receivers(viewers)
                    .force(true)
                    .count(1)
                    .offset(0.04, 0.08, 0.04)
                    .extra(0.02)
                    .spawn();
        }

        // 2. Trụ Thiên Quang xoắn ốc quanh cột Beacon (force=true -> thấy từ xa 180 block)
        double pillarHeight = Math.max(20.0, plugin.getConfig().getDouble("LinhMach.Visuals.PillarHeight", 48.0));
        double pillarRadius = plugin.getConfig().getDouble("LinhMach.Visuals.PillarSpiralRadius", 1.35);
        for (double h = 0.8; h <= pillarHeight; h += 1.6) {
            double angle1 = particlePhase * 1.3 + h * 0.38;
            double angle2 = angle1 + Math.PI;
            double x1 = spot.x + Math.cos(angle1) * pillarRadius;
            double z1 = spot.z + Math.sin(angle1) * pillarRadius;
            double x2 = spot.x + Math.cos(angle2) * pillarRadius;
            double z2 = spot.z + Math.sin(angle2) * pillarRadius;
            double py = spot.y + h;
            Particle.DUST.builder()
                    .location(w, x1, py, z1)
                    .receivers(viewers)
                    .force(true)
                    .count(1)
                    .data(pillarDust)
                    .spawn();
            Particle.DUST.builder()
                    .location(w, x2, py, z2)
                    .receivers(viewers)
                    .force(true)
                    .count(1)
                    .data(pillarDust)
                    .spawn();
        }

        // Center celestial beam sparks (END_ROD + SOUL_FIRE_FLAME)
        for (double h = 2.0; h <= pillarHeight; h += 5.0) {
            double py = spot.y + ((h + particlePhase * 2.5) % pillarHeight);
            Particle.END_ROD.builder()
                    .location(w, spot.x, py, spot.z)
                    .receivers(viewers)
                    .force(true)
                    .count(1)
                    .offset(0.18, 0.12, 0.18)
                    .extra(0.01)
                    .spawn();
        }
        Particle.SOUL_FIRE_FLAME.builder()
                .location(w, spot.x, spot.y + 1.2, spot.z)
                .receivers(viewers)
                .force(true)
                .count(2)
                .offset(0.3, 0.4, 0.3)
                .extra(0.01)
                .spawn();
    }

    // ==================== RANK & QUALITY RESOLUTION ====================

    public double resolveRankBonusPer15s(Player player) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("LinhMach.RankBonusPer15s");
        double defVal = sec != null ? sec.getDouble("default", 0.1283) : 0.1283;
        if (player == null || sec == null) return defVal;

        double bestExplicit = -1.0;
        for (String rankKey : sec.getKeys(false)) {
            if (rankKey.equalsIgnoreCase("default")) continue;
            String perm = "tutien.linhkhi." + rankKey.toLowerCase(Locale.ROOT);
            if (player.isPermissionSet(perm) && player.hasPermission(perm)) {
                double val = sec.getDouble(rankKey, defVal);
                if (val > bestExplicit) bestExplicit = val;
            }
        }
        if (bestExplicit > 0.0) return bestExplicit;

        // Secondary check for non-OP players whose permission plugin might not report isPermissionSet=true
        if (!player.isOp()) {
            double bestPerm = -1.0;
            for (String rankKey : sec.getKeys(false)) {
                if (rankKey.equalsIgnoreCase("default")) continue;
                String perm = "tutien.linhkhi." + rankKey.toLowerCase(Locale.ROOT);
                if (player.hasPermission(perm)) {
                    double val = sec.getDouble(rankKey, defVal);
                    if (val > bestPerm) bestPerm = val;
                }
            }
            if (bestPerm > 0.0) return bestPerm;
        }
        return defVal;
    }

    private QualitySpec readQualitySpec(String key) {
        String k = key == null ? "THUONG" : key.toUpperCase(Locale.ROOT);
        String base = "LinhMach.Qualities." + k;
        return switch (k) {
            case "TINH_KHIET" -> new QualitySpec(
                    "TINH_KHIET",
                    plugin.getConfig().getString(base + ".DisplayName", "Linh Mạch Tinh Khiết"),
                    plugin.getConfig().getDouble(base + ".Multiplier", 1.15),
                    plugin.getConfig().getString(base + ".ColorHex", "#55D6FF"),
                    parseBarColor(plugin.getConfig().getString(base + ".BossBarColor", "BLUE"), BossBar.Color.BLUE));
            case "THIEN_DIA" -> new QualitySpec(
                    "THIEN_DIA",
                    plugin.getConfig().getString(base + ".DisplayName", "Thiên Địa Linh Mạch"),
                    plugin.getConfig().getDouble(base + ".Multiplier", 1.40),
                    plugin.getConfig().getString(base + ".ColorHex", "#FFD700"),
                    parseBarColor(plugin.getConfig().getString(base + ".BossBarColor", "YELLOW"), BossBar.Color.YELLOW));
            default -> new QualitySpec(
                    "THUONG",
                    plugin.getConfig().getString(base + ".DisplayName", "Linh Mạch Thường"),
                    plugin.getConfig().getDouble(base + ".Multiplier", 1.00),
                    plugin.getConfig().getString(base + ".ColorHex", "#48FB6A"),
                    parseBarColor(plugin.getConfig().getString(base + ".BossBarColor", "GREEN"), BossBar.Color.GREEN));
        };
    }

    private QualitySpec rollQualityForWave(int wave) {
        String path = "LinhMach.WaveWeights.Wave" + wave;
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection(path);
        if (sec == null) {
            sec = plugin.getConfig().getConfigurationSection("LinhMach.WaveWeights.Default");
        }
        if (sec == null) {
            return readQualitySpec(wave >= 3 ? "THIEN_DIA" : "THUONG");
        }

        int wThuong = Math.max(0, sec.getInt("THUONG", 50));
        int wTinhKhiet = Math.max(0, sec.getInt("TINH_KHIET", 50));
        int wThienDia = Math.max(0, sec.getInt("THIEN_DIA", 0));
        int total = wThuong + wTinhKhiet + wThienDia;
        if (total <= 0) return readQualitySpec("THUONG");

        int roll = ThreadLocalRandom.current().nextInt(total);
        if (roll < wThuong) return readQualitySpec("THUONG");
        if (roll < wThuong + wTinhKhiet) return readQualitySpec("TINH_KHIET");
        return readQualitySpec("THIEN_DIA");
    }

    private Spot pickNextSpot(String excludeId) {
        List<Spot> list = new ArrayList<>(spots.values());
        if (list.isEmpty()) return null;
        if (list.size() == 1) return list.get(0);
        List<Spot> filtered = new ArrayList<>();
        for (Spot sp : list) {
            if (!sp.id.equalsIgnoreCase(excludeId)) filtered.add(sp);
        }
        List<Spot> pool = filtered.isEmpty() ? list : filtered;
        return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    // ==================== ANNOUNCEMENTS & REWARDS ====================

    private void announceStart(Session s) {
        Spot sp = s.currentSpot;
        QualitySpec q = s.currentQuality;
        String totalTime = TextUtil.formatDuration((s.endTime - s.startTime) / 1000L);
        String warp = plugin.getConfig().getString("WarpCommand", "warp war");

        plugin.getLang().broadcastLines("LinhMach.Start",
                "wave", s.currentWave,
                "totalWaves", s.totalWaves,
                "quality", q.colorHex + "&l" + q.displayName,
                "mult", String.format(Locale.US, "%.2fx", q.multiplier),
                "spot", sp.displayName,
                "world", sp.world,
                "coords", sp.coordsText(),
                "time", totalTime,
                "warp", warp);
        plugin.getLang().showTitleGlobal("Titles.LinhMachStart",
                "<grad:#48FB6A:#55D6FF>&l✦ LINH MẠCH GIÁNG THẾ ✦</grad>",
                q.colorHex + "<quality> &8| &fTọa độ: &e<coords>",
                "quality", q.displayName,
                "spot", sp.displayName,
                "coords", sp.coordsText(),
                "time", totalTime);
        playGlobalSound(Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 1.0f);
        playGlobalSound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.45f, 1.15f);
    }

    private void announcePreShiftWarning(Session s, long remainSec) {
        plugin.getLang().broadcast("LinhMach.PreShiftWarning",
                "sec", remainSec,
                "nextWave", Math.min(s.totalWaves, s.currentWave + 1),
                "totalWaves", s.totalWaves);
        plugin.getLang().showTitleGlobal("Titles.LinhMachPreShift",
                "<grad:#FFD700:#FF8FA3>&l⏳ LINH MẠCH SẮP DỊCH CHUYỂN ⏳</grad>",
                "&fCòn &e<sec> giây &fsẽ xuất hiện Linh Mạch Đợt &b<nextWave>/<totalWaves>&f!",
                "sec", remainSec,
                "nextWave", Math.min(s.totalWaves, s.currentWave + 1),
                "totalWaves", s.totalWaves);
        for (Player p : plugin.getLang().getAudience()) {
            p.sendActionBar(TextUtil.comp("&#FFD700⏳ Linh Mạch sắp dịch chuyển sau &e" + remainSec + "s&f!"));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.85f, 1.3f);
        }
    }

    private void announceSpotShift(Session s) {
        Spot sp = s.currentSpot;
        QualitySpec q = s.currentQuality;
        plugin.getLang().broadcastLines("LinhMach.SpotShifted",
                "wave", s.currentWave,
                "totalWaves", s.totalWaves,
                "quality", q.colorHex + "&l" + q.displayName,
                "mult", String.format(Locale.US, "%.2fx", q.multiplier),
                "spot", sp.displayName,
                "world", sp.world,
                "coords", sp.coordsText());
        plugin.getLang().showTitleGlobal("Titles.LinhMachShift",
                q.colorHex + "&l✦ ĐỢT " + s.currentWave + ": " + q.displayName.toUpperCase(Locale.ROOT) + " ✦",
                "&fVị trí mới: &e<spot> &8(&b<coords>&8)",
                "spot", sp.displayName,
                "coords", sp.coordsText());
        playGlobalSound(Sound.ITEM_TRIDENT_THUNDER, 0.65f, 1.1f);
        playGlobalSound(Sound.BLOCK_BEACON_POWER_SELECT, 0.9f, 1.2f);
    }

    private void grantTopReward(UUID uid, String playerName, String path) {
        OfflinePlayer op = Bukkit.getPlayer(uid);
        if (op == null) op = Bukkit.getOfflinePlayer(uid);

        long guildPower = plugin.getConfig().getLong(path + ".GuildPower", 0L);
        double money = plugin.getConfig().getDouble(path + ".Money", 0.0);
        long lt = plugin.getConfig().getLong(path + ".LinhThach", 0L);
        long lk = plugin.getConfig().getLong(path + ".LinhKhi", 0L);
        List<String> cmds = plugin.getConfig().getStringList(path + ".Commands");

        if (money > 0) plugin.getEconomyHooks().giveMoney(op, money);
        if (lt > 0) plugin.getEconomyHooks().giveLinhThach(op, lt);

        Player online = Bukkit.getPlayer(uid);
        if (online != null && online.isOnline()) {
            if (lk > 0) plugin.getTuTienBridge().giveLinhKhi(online, lk);
            if (guildPower > 0) {
                GuildData g = plugin.getTuTienBridge().getGuild(online);
                if (g != null) plugin.getTuTienBridge().addPower(g, guildPower);
            }
            online.playSound(online.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.15f);
        }

        for (String c : cmds) {
            if (c != null && !c.isBlank()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("%player_name%", playerName));
            }
        }
    }

    // ==================== HELPERS ====================

    private void playGlobalSound(Sound sound, float vol, float pitch) {
        for (Player p : plugin.getLang().getAudience()) {
            p.playSound(p.getLocation(), sound, vol, pitch);
        }
    }

    private static String canonicalIp(Player p) {
        InetSocketAddress addr = p.getAddress();
        if (addr == null || addr.getAddress() == null) return p.getUniqueId().toString();
        return addr.getAddress().getHostAddress();
    }

    public static String buildProgressBar(int current, int max, int segments, String fillColor) {
        int filled = max <= 0 ? 0 : (int) Math.round(((double) Math.min(current, max) / max) * segments);
        StringBuilder sb = new StringBuilder("&8[");
        for (int i = 0; i < segments; i++) {
            sb.append(i < filled ? (fillColor + "■") : "&7□");
        }
        sb.append("&8]");
        return sb.toString();
    }

    private static String normalizeHexTag(String hex, String fallback) {
        if (hex == null) return fallback;
        String clean = hex.trim().replace("&#", "").replace("#", "");
        if (clean.length() != 6) return fallback;
        return "&#" + clean.toUpperCase(Locale.ROOT);
    }

    private static Color parseHexColor(String hex, Color fallback) {
        if (hex == null) return fallback;
        String clean = hex.trim().replace("&#", "").replace("#", "");
        if (clean.length() != 6) return fallback;
        try {
            return Color.fromRGB(Integer.parseInt(clean, 16));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static BossBar.Color parseBarColor(String name, BossBar.Color fallback) {
        if (name == null) return fallback;
        try {
            return BossBar.Color.valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
