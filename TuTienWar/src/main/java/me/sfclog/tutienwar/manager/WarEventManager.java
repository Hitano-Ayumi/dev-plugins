package me.sfclog.tutienwar.manager;

import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.model.WarData;
import me.sfclog.tutienwar.util.TextUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class WarEventManager {

    public enum ServerEventMode { NONE, CAPTURE, FFA }

    public static final class ServerEvent {
        public final ServerEventMode mode;
        public final String worldName;
        public final String regionName;
        public final String arenaRegion;
        public final long startTime;
        public final long endTime;
        public final BossBar bossBar;
        public final Map<String, Integer> guildScores = new ConcurrentHashMap<>();
        public final Map<String, Integer> playerKills = new ConcurrentHashMap<>();
        public final Map<String, String> playerGuildName = new ConcurrentHashMap<>();
        public final Set<String> participants = ConcurrentHashMap.newKeySet();
        public String holdingGuildUuid = "";
        public int consecutiveHoldSeconds = 0;

        public ServerEvent(ServerEventMode mode, String worldName, String regionName, String arenaRegion, long durationMs, BossBar bar) {
            this.mode = mode;
            this.worldName = worldName;
            this.regionName = regionName == null ? "" : regionName;
            this.arenaRegion = arenaRegion == null ? "" : arenaRegion;
            this.startTime = System.currentTimeMillis();
            this.endTime = this.startTime + durationMs;
            this.bossBar = bar;
        }
    }

    public record DuelChallenge(
            String attackerUuid, String defenderUuid,
            UUID attackerLeader, double wagerMoney, long wagerLt, long expiresAt
    ) {}

    public static final class ActiveDuel {
        public final String guildAUuid;
        public final String guildBUuid;
        public final UUID leaderAUuid;
        public final UUID leaderBUuid;
        public final double wagerMoneyEach;
        public final long wagerLtEach;
        public final long startTime;
        public final long endTime;
        public final BossBar bossBar;
        public int scoreA;
        public int scoreB;
        public final Map<String, Integer> playerKills = new ConcurrentHashMap<>();

        public ActiveDuel(String a, String b, UUID lA, UUID lB, double wm, long wlt, long durMs, BossBar bar) {
            this.guildAUuid = a;
            this.guildBUuid = b;
            this.leaderAUuid = lA;
            this.leaderBUuid = lB;
            this.wagerMoneyEach = wm;
            this.wagerLtEach = wlt;
            this.startTime = System.currentTimeMillis();
            this.endTime = this.startTime + durMs;
            this.bossBar = bar;
        }

        public boolean involves(String guildUuid) {
            return guildAUuid.equals(guildUuid) || guildBUuid.equals(guildUuid);
        }
    }

    private final Main plugin;
    private ServerEvent activeEvent;
    private final List<ActiveDuel> activeDuels = new ArrayList<>();
    // defenderGuildUuid -> challenge
    private final Map<String, DuelChallenge> pendingDuels = new ConcurrentHashMap<>();
    // guildUuid -> cooldown end epoch ms
    private final Map<String, Long> duelCooldowns = new ConcurrentHashMap<>();
    // "killerUuid:victimUuid" -> last kill epoch ms (anti-farm)
    private final Map<String, Long> antiFarm = new ConcurrentHashMap<>();
    // playerUuid -> current kill streak
    private final Map<UUID, Integer> killStreaks = new ConcurrentHashMap<>();

    public WarEventManager(Main plugin) {
        this.plugin = plugin;
    }

    public void startTickTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 20L, 20L);
    }

    // ==================== SERVER EVENTS (CAPTURE / FFA) ====================

    public boolean startCapture(String customRegion, long customDurationSec) {
        if (activeEvent != null) return false;
        if (!plugin.getConfig().getBoolean("LinhMach.AllowOverlapWithWar", false)
                && plugin.getLinhMachManager().isActive()) return false;
        String world = plugin.getConfig().getString("Capture.World", "biCanh");
        String region = (customRegion != null && !customRegion.isBlank())
                ? customRegion : plugin.getConfig().getString("Capture.Region", "chiemtongmon");
        long durSec = customDurationSec > 0 ? customDurationSec : plugin.getConfig().getLong("Capture.DurationSeconds", 900L);

        BossBar bar = BossBar.bossBar(
                TextUtil.comp("&#FFD700⚔ Chiếm Linh Mạch &8| &e" + TextUtil.formatDuration(durSec)),
                1.0f, BossBar.Color.YELLOW, BossBar.Overlay.NOTCHED_10);
        this.activeEvent = new ServerEvent(ServerEventMode.CAPTURE, world, region, "", durSec * 1000L, bar);

        plugin.getLang().broadcastLines("Event.CaptureStart",
                "world", world, "region", region,
                "time", TextUtil.formatDuration(durSec),
                "warp", plugin.getConfig().getString("WarpCommand", "warp war"));
        plugin.getLang().showTitleGlobal("Titles.CaptureStart",
                "<grad:#FF8FA3:#FFD700>&l⚔ CHIẾM LINH MẠCH ⚔</grad>",
                "&fSự kiện đã bắt đầu! Dùng &a/tmwar &fđể tham chiến! &8(&e<time>&8)",
                "world", world, "region", region,
                "time", TextUtil.formatDuration(durSec),
                "warp", plugin.getConfig().getString("WarpCommand", "warp war"));
        playGlobalSound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.1f);
        return true;
    }

    public boolean startFFA(long customDurationSec) {
        if (activeEvent != null) return false;
        if (!plugin.getConfig().getBoolean("LinhMach.AllowOverlapWithWar", false)
                && plugin.getLinhMachManager().isActive()) return false;
        String world = plugin.getConfig().getString("FFA.World", "biCanh");
        String arenaRegion = plugin.getConfig().getString("FFA.ArenaRegion", "");
        String bonusRegion = plugin.getConfig().getString("FFA.BonusRegion", "hotzone");
        long durSec = customDurationSec > 0 ? customDurationSec : plugin.getConfig().getLong("FFA.DurationSeconds", 900L);

        BossBar bar = BossBar.bossBar(
                TextUtil.comp("&#FF8FA3⚔ Loạn Chiến Tông Môn &8| &e" + TextUtil.formatDuration(durSec)),
                1.0f, BossBar.Color.PURPLE, BossBar.Overlay.NOTCHED_10);
        this.activeEvent = new ServerEvent(ServerEventMode.FFA, world, bonusRegion, arenaRegion, durSec * 1000L, bar);

        String arenaLabel = arenaRegion.isBlank() ? world : (world + " / " + arenaRegion);
        plugin.getLang().broadcastLines("Event.FFAStart",
                "world", arenaLabel, "region", bonusRegion.isEmpty() ? "Không có" : bonusRegion,
                "time", TextUtil.formatDuration(durSec));
        plugin.getLang().showTitleGlobal("Titles.FFAStart",
                "<grad:#FF8FA3:#C9BAFF>&l⚔ LOẠN CHIẾN TÔNG MÔN ⚔</grad>",
                "&fSự kiện đã bắt đầu tại &e<world>&f! &8(&e<time>&8)",
                "world", arenaLabel, "region", bonusRegion.isEmpty() ? "Không có" : bonusRegion,
                "time", TextUtil.formatDuration(durSec));
        playGlobalSound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.5f, 1.0f);
        return true;
    }

    public void stopServerEvent(boolean awardRewards) {
        ServerEvent ev = this.activeEvent;
        if (ev == null) return;
        this.activeEvent = null;
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.hideBossBar(ev.bossBar);
        }
        killStreaks.clear();
        if (!awardRewards) return;

        String modeLabel = ev.mode == ServerEventMode.CAPTURE ? "Chiếm Linh Mạch" : "Loạn Chiến Tông Môn";
        String rewardSection = ev.mode == ServerEventMode.CAPTURE ? "Rewards.Capture" : "Rewards.FFA";

        List<Map.Entry<String, Integer>> ranked = new ArrayList<>(ev.guildScores.entrySet());
        ranked.sort(Map.Entry.<String, Integer>comparingByValue().reversed());

        if (ranked.isEmpty()) {
            plugin.getLang().broadcast("Event.EventEndNoWinner", "mode", modeLabel);
            return;
        }

        // Distribute Top 1, Top 2, Top 3 rewards
        GuildData winnerGuild = null;
        int winnerScore = 0;
        for (int i = 0; i < Math.min(3, ranked.size()); i++) {
            String gUuid = ranked.get(i).getKey();
            int score = ranked.get(i).getValue();
            GuildData g = plugin.getTuTienBridge().getGuildByUuid(gUuid);
            if (g == null) continue;

            String tierKey = rewardSection + ".Top" + (i + 1);
            long powerAdd = plugin.getConfig().getLong(tierKey + ".GuildPower", i == 0 ? 150 : 50);
            plugin.getTuTienBridge().addPower(g, powerAdd);
            grantGuildMemberRewards(g, tierKey);

            WarData.GuildRecord rec = plugin.getWarData().getRecord(g.uuid);
            if (i == 0) {
                winnerGuild = g;
                winnerScore = score;
                rec.wins++;
                plugin.getOverlordBuffManager().setOverlord(g);
                plugin.getLang().broadcast("Event.CaptureEndWinner",
                        "guild", plugin.getTuTienBridge().cleanName(g),
                        "mode", modeLabel, "score", score, "power", powerAdd);
                plugin.getLang().showTitleGlobal("Titles.Victory",
                        "<grad:#FFD700:#48FB6A>&l✦ BÁ CHỦ TÔNG MÔN ✦</grad>",
                        "&#48FB6A&l<guild> &fđại thắng &e<mode>&f!",
                        "guild", plugin.getTuTienBridge().cleanName(g),
                        "mode", modeLabel);
            }
        }

        // MVP Killer
        String mvpName = "";
        int mvpKills = 0;
        for (Map.Entry<String, Integer> e : ev.playerKills.entrySet()) {
            if (e.getValue() > mvpKills) {
                mvpKills = e.getValue();
                mvpName = e.getKey();
            }
        }
        if (!mvpName.isEmpty() && mvpKills > 0) {
            grantMvpReward(mvpName);
            plugin.getLang().broadcast("Event.MVPBroadcast",
                    "player", mvpName,
                    "guild", ev.playerGuildName.getOrDefault(mvpName, "Không rõ"),
                    "kills", mvpKills);
        }

        if (winnerGuild != null) {
            playGlobalSound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.0f);
            playGlobalSound(Sound.ITEM_TRIDENT_THUNDER, 0.65f, 1.0f);
            playGlobalSound(Sound.ENTITY_ENDER_DRAGON_GROWL, 0.45f, 1.1f);
            plugin.getWarData().addHistory(new WarData.HistoryEntry(
                    System.currentTimeMillis(), modeLabel,
                    plugin.getTuTienBridge().cleanName(winnerGuild),
                    winnerScore + " điểm (" + ranked.size() + " tông môn tham chiến)",
                    mvpName, mvpKills));
            plugin.getStorage().saveAsync(plugin.getWarData());
        }
    }

    // ==================== 1v1 DUELS (CHIEN THU) ====================

    public void sendDuelChallenge(Player challenger, GuildData targetGuild, double wagerMoney, long wagerLt) {
        GuildData myGuild = plugin.getTuTienBridge().getGuild(challenger);
        if (myGuild == null) { plugin.getLang().send(challenger, "Common.NotInGuild"); return; }
        if (!plugin.getTuTienBridge().isOfficer(myGuild, challenger)) { plugin.getLang().send(challenger, "Common.LeaderOnly"); return; }
        if (myGuild.uuid.equals(targetGuild.uuid)) { plugin.getLang().send(challenger, "Duel.SameGuild"); return; }

        if (getDuelForGuild(myGuild.uuid) != null || getDuelForGuild(targetGuild.uuid) != null) {
            plugin.getLang().send(challenger, "Duel.InDuelAlready");
            return;
        }
        long now = System.currentTimeMillis();
        long cdEnd = duelCooldowns.getOrDefault(myGuild.uuid, 0L);
        if (now < cdEnd) {
            plugin.getLang().send(challenger, "Duel.OnCooldown", "time", TextUtil.formatDuration((cdEnd - now) / 1000L));
            return;
        }

        int minOnline = plugin.getConfig().getInt("Duel.MinOnlinePerSide", 1);
        if (plugin.getTuTienBridge().countOnline(myGuild) < minOnline || plugin.getTuTienBridge().countOnline(targetGuild) < minOnline) {
            plugin.getLang().send(challenger, "Duel.NotEnoughOnline", "min", minOnline);
            return;
        }

        boolean allowWager = plugin.getConfig().getBoolean("Duel.AllowWager", true);
        double money = allowWager ? Math.max(0.0, Math.min(wagerMoney, plugin.getConfig().getDouble("Duel.MaxWagerMoney", 5_000_000.0))) : 0.0;
        long lt = allowWager ? Math.max(0L, Math.min(wagerLt, plugin.getConfig().getLong("Duel.MaxWagerLinhThach", 2000L))) : 0L;

        if (!plugin.getEconomyHooks().hasMoney(challenger, money) || !plugin.getEconomyHooks().hasLinhThach(challenger, lt)) {
            plugin.getLang().send(challenger, "Duel.NotEnoughWager", "money", TextUtil.formatMoney(money), "lt", lt);
            return;
        }

        long expireSec = plugin.getConfig().getLong("Duel.ChallengeExpireSeconds", 120L);
        pendingDuels.put(targetGuild.uuid, new DuelChallenge(myGuild.uuid, targetGuild.uuid, challenger.getUniqueId(), money, lt, now + expireSec * 1000L));

        String wagerTxt = (money > 0 || lt > 0)
                ? "&8[&eCược: &a" + TextUtil.formatMoney(money) + "$ &8| &#8CC9FB" + lt + " LT&8] " : "";
        plugin.getLang().broadcast("Duel.Sent",
                "attacker", plugin.getTuTienBridge().cleanName(myGuild),
                "defender", plugin.getTuTienBridge().cleanName(targetGuild),
                "wager", wagerTxt, "sec", expireSec);
    }

    public void acceptDuelChallenge(Player acceptor, GuildData attackerGuild) {
        GuildData defender = plugin.getTuTienBridge().getGuild(acceptor);
        if (defender == null) { plugin.getLang().send(acceptor, "Common.NotInGuild"); return; }
        if (!plugin.getTuTienBridge().isOfficer(defender, acceptor)) { plugin.getLang().send(acceptor, "Common.LeaderOnly"); return; }

        DuelChallenge ch = pendingDuels.get(defender.uuid);
        if (ch == null || !ch.attackerUuid().equals(attackerGuild.uuid) || ch.expiresAt() < System.currentTimeMillis()) {
            plugin.getLang().send(acceptor, "Duel.NoChallenge", "attacker", plugin.getTuTienBridge().cleanName(attackerGuild));
            return;
        }
        if (getDuelForGuild(defender.uuid) != null || getDuelForGuild(attackerGuild.uuid) != null) {
            plugin.getLang().send(acceptor, "Duel.InDuelAlready");
            return;
        }

        OfflinePlayer attackerLeader = Bukkit.getOfflinePlayer(ch.attackerLeader());
        // Escrow wagers from both leaders atomically
        if (!plugin.getEconomyHooks().hasMoney(acceptor, ch.wagerMoney()) || !plugin.getEconomyHooks().hasLinhThach(acceptor, ch.wagerLt())) {
            plugin.getLang().send(acceptor, "Duel.NotEnoughWager", "money", TextUtil.formatMoney(ch.wagerMoney()), "lt", ch.wagerLt());
            return;
        }
        if (!plugin.getEconomyHooks().hasMoney(attackerLeader, ch.wagerMoney()) || !plugin.getEconomyHooks().hasLinhThach(attackerLeader, ch.wagerLt())) {
            acceptor.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#FF8FA3✘ &fBên thách đấu không còn đủ tiền cược!"));
            pendingDuels.remove(defender.uuid);
            return;
        }

        // Atomic wager escrow with full rollback if any debit fails
        boolean tookAM = plugin.getEconomyHooks().takeMoney(attackerLeader, ch.wagerMoney());
        boolean tookAL = tookAM && plugin.getEconomyHooks().takeLinhThach(attackerLeader, ch.wagerLt());
        boolean tookBM = tookAL && plugin.getEconomyHooks().takeMoney(acceptor, ch.wagerMoney());
        boolean tookBL = tookBM && plugin.getEconomyHooks().takeLinhThach(acceptor, ch.wagerLt());
        if (!tookBL) {
            if (tookAM) plugin.getEconomyHooks().giveMoney(attackerLeader, ch.wagerMoney());
            if (tookAL) plugin.getEconomyHooks().giveLinhThach(attackerLeader, ch.wagerLt());
            if (tookBM) plugin.getEconomyHooks().giveMoney(acceptor, ch.wagerMoney());
            acceptor.sendMessage(TextUtil.comp(plugin.getLang().prefix() + "&#FF8FA3✘ &fGiao dịch cược thất bại! Không có tiền/Linh Thạch nào bị trừ."));
            return;
        }
        pendingDuels.remove(defender.uuid);

        long durSec = plugin.getConfig().getLong("Duel.DurationSeconds", 600L);
        String nameA = plugin.getTuTienBridge().cleanName(attackerGuild);
        String nameB = plugin.getTuTienBridge().cleanName(defender);
        BossBar bar = BossBar.bossBar(
                TextUtil.comp("&#FF8FA3⚔ &#48FB6A" + nameA + " &e0 &8- &e0 &#FF8FA3" + nameB + " &8| &f" + TextUtil.formatDuration(durSec)),
                1.0f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
        ActiveDuel duel = new ActiveDuel(attackerGuild.uuid, defender.uuid, ch.attackerLeader(), acceptor.getUniqueId(),
                ch.wagerMoney(), ch.wagerLt(), durSec * 1000L, bar);
        activeDuels.add(duel);

        plugin.getLang().broadcast("Duel.Started", "guildA", nameA, "guildB", nameB, "time", TextUtil.formatDuration(durSec));
        plugin.getLang().showTitleToGuild(attackerGuild, "Titles.DuelStart",
                "<grad:#FF8FA3:#FFD700>&l⚔ TÔNG MÔN CHIẾN 1v1 ⚔</grad>",
                "&#48FB6A<guildA> &fVS &#FF8FA3<guildB> &8(&e<time>&8)",
                "guildA", nameA, "guildB", nameB, "time", TextUtil.formatDuration(durSec));
        plugin.getLang().showTitleToGuild(defender, "Titles.DuelStart",
                "<grad:#FF8FA3:#FFD700>&l⚔ TÔNG MÔN CHIẾN 1v1 ⚔</grad>",
                "&#48FB6A<guildA> &fVS &#FF8FA3<guildB> &8(&e<time>&8)",
                "guildA", nameA, "guildB", nameB, "time", TextUtil.formatDuration(durSec));
        plugin.getTuTienBridge().notifyGuild(attackerGuild, plugin.getLang().prefix() + "&#FF8FA3⚔ &fTrận Thách Đấu 1v1 đã bắt đầu!", Sound.ENTITY_ENDER_DRAGON_GROWL);
        plugin.getTuTienBridge().notifyGuild(defender, plugin.getLang().prefix() + "&#FF8FA3⚔ &fTrận Thách Đấu 1v1 đã bắt đầu!", Sound.ENTITY_ENDER_DRAGON_GROWL);
    }

    public void endDuel(ActiveDuel duel, boolean award) {
        activeDuels.remove(duel);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.hideBossBar(duel.bossBar);
        }

        GuildData gA = plugin.getTuTienBridge().getGuildByUuid(duel.guildAUuid);
        GuildData gB = plugin.getTuTienBridge().getGuildByUuid(duel.guildBUuid);
        String nameA = gA != null ? plugin.getTuTienBridge().cleanName(gA) : "Tông Môn A";
        String nameB = gB != null ? plugin.getTuTienBridge().cleanName(gB) : "Tông Môn B";

        // Refund wagers on cancel or draw
        if (!award || duel.scoreA == duel.scoreB) {
            OfflinePlayer lA = Bukkit.getOfflinePlayer(duel.leaderAUuid);
            OfflinePlayer lB = Bukkit.getOfflinePlayer(duel.leaderBUuid);
            plugin.getEconomyHooks().giveMoney(lA, duel.wagerMoneyEach);
            plugin.getEconomyHooks().giveLinhThach(lA, duel.wagerLtEach);
            plugin.getEconomyHooks().giveMoney(lB, duel.wagerMoneyEach);
            plugin.getEconomyHooks().giveLinhThach(lB, duel.wagerLtEach);
            if (award) {
                plugin.getLang().broadcast("Duel.DrawBroadcast",
                        "guildA", nameA, "guildB", nameB, "scoreA", duel.scoreA, "scoreB", duel.scoreB);
            }
            return;
        }

        boolean aWon = duel.scoreA > duel.scoreB;
        GuildData winner = aWon ? gA : gB;
        GuildData loser = aWon ? gB : gA;
        UUID winnerLeaderUuid = aWon ? duel.leaderAUuid : duel.leaderBUuid;
        int scoreW = Math.max(duel.scoreA, duel.scoreB);
        int scoreL = Math.min(duel.scoreA, duel.scoreB);

        long cdMs = plugin.getConfig().getLong("Duel.CooldownSeconds", 1800L) * 1000L;
        long now = System.currentTimeMillis();
        duelCooldowns.put(duel.guildAUuid, now + cdMs);
        duelCooldowns.put(duel.guildBUuid, now + cdMs);

        // Payout full pot (2x wager) to winning leader
        OfflinePlayer winLeader = Bukkit.getOfflinePlayer(winnerLeaderUuid);
        plugin.getEconomyHooks().giveMoney(winLeader, duel.wagerMoneyEach * 2.0);
        plugin.getEconomyHooks().giveLinhThach(winLeader, duel.wagerLtEach * 2L);

        long winPower = plugin.getConfig().getLong("Rewards.Duel.WinGuildPower", 120L);
        long losePower = plugin.getConfig().getLong("Rewards.Duel.LoseGuildPower", -25L);
        if (winner != null) {
            plugin.getTuTienBridge().addPower(winner, winPower);
            plugin.getWarData().getRecord(winner.uuid).wins++;
            grantDuelWinMemberRewards(winner);
        }
        if (loser != null) {
            plugin.getTuTienBridge().addPower(loser, losePower);
            plugin.getWarData().getRecord(loser.uuid).losses++;
        }

        String winName = winner != null ? plugin.getTuTienBridge().cleanName(winner) : (aWon ? nameA : nameB);
        String loseName = loser != null ? plugin.getTuTienBridge().cleanName(loser) : (aWon ? nameB : nameA);

        plugin.getLang().broadcast("Duel.WinBroadcast",
                "winner", winName, "loser", loseName, "scoreW", scoreW, "scoreL", scoreL, "power", winPower);

        String mvpName = "";
        int mvpKills = 0;
        for (Map.Entry<String, Integer> e : duel.playerKills.entrySet()) {
            if (e.getValue() > mvpKills) { mvpKills = e.getValue(); mvpName = e.getKey(); }
        }
        plugin.getWarData().addHistory(new WarData.HistoryEntry(
                now, "Thách Đấu 1v1", winName, winName + " " + scoreW + " - " + scoreL + " " + loseName, mvpName, mvpKills));
        plugin.getStorage().saveAsync(plugin.getWarData());
    }

    // ==================== COMBAT & KILL TRACKING ====================

    public void handleKill(Player killer, Player victim) {
        handleKill(killer, victim, false);
    }

    public void handleKill(Player killer, Player victim, boolean isBowKill) {
        GuildData kGuild = plugin.getTuTienBridge().getGuild(killer);
        GuildData vGuild = plugin.getTuTienBridge().getGuild(victim);
        if (kGuild == null || vGuild == null || kGuild.uuid.equals(vGuild.uuid)) return;

        // Reset victim's streak
        killStreaks.remove(victim.getUniqueId());

        // Anti-farm cooldown check
        long cdMs = plugin.getConfig().getLong("PvP.AntiFarmKillCooldownSeconds", 60L) * 1000L;
        String pairKey = killer.getUniqueId() + ":" + victim.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = antiFarm.get(pairKey);
        if (cdMs > 0 && last != null && (now - last) < cdMs) {
            long rem = Math.max(1L, (cdMs - (now - last)) / 1000L);
            plugin.getLang().send(killer, "Event.AntiFarmBlocked", "victim", victim.getName(), "time", rem);
            killer.sendActionBar(TextUtil.comp("&#FFC98A⏳ Chống farm mạng: chờ &c" + rem + "s &fhoặc hạ đối thủ khác!"));
            killer.playSound(killer.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1.1f);
            return;
        }

        boolean scored = false;
        int awardedPoints = 0;

        // 1. Check Active Server Event (Capture / FFA)
        ServerEvent ev = this.activeEvent;
        if (ev != null && victim.getWorld().getName().equalsIgnoreCase(ev.worldName)) {
            boolean eligibleKill = true;
            int pts = 0;
            if (ev.mode == ServerEventMode.CAPTURE) {
                boolean inZone = plugin.getWorldGuardHook().isInRegion(victim.getLocation(), ev.regionName);
                pts = inZone
                        ? plugin.getConfig().getInt("Capture.PointsPerKillInZone", 15)
                        : plugin.getConfig().getInt("Capture.PointsPerKillOutsideZone", 5);
            } else {
                boolean inBonus = !ev.regionName.isBlank() && plugin.getWorldGuardHook().isInRegion(victim.getLocation(), ev.regionName);
                boolean killerInBonus = !ev.regionName.isBlank() && plugin.getWorldGuardHook().isInRegion(killer.getLocation(), ev.regionName);
                boolean inArena = ev.arenaRegion.isBlank() || plugin.getWorldGuardHook().isInRegion(victim.getLocation(), ev.arenaRegion);
                // Block Bow/Crossbow points when killer stands inside FFA Hotzone
                if (isBowKill && killerInBonus && plugin.getConfig().getBoolean("FFA.NoBowPointsInHotzone", true)) {
                    plugin.getLang().send(killer, "Event.FFAHotzoneBowBlocked");
                    killer.sendActionBar(TextUtil.comp("&#FFC98A⚠ Đứng trong Hotzone bắn Cung/Nỏ không được tính điểm!"));
                    killer.playSound(killer.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.85f, 1.0f);
                    eligibleKill = false;
                } else if (!inArena && !inBonus) {
                    // If FFA.ArenaRegion is configured, require kill inside ArenaRegion OR inside BonusRegion
                    eligibleKill = false;
                } else {
                    pts = inBonus
                            ? plugin.getConfig().getInt("FFA.PointsPerKillInBonusRegion", 20)
                            : plugin.getConfig().getInt("FFA.PointsPerKill", 10);
                }
            }
            if (eligibleKill) {
                ev.guildScores.merge(kGuild.uuid, pts, Integer::sum);
                ev.playerKills.merge(killer.getName(), 1, Integer::sum);
                ev.playerGuildName.put(killer.getName(), plugin.getTuTienBridge().cleanName(kGuild));
                ev.participants.add(killer.getName());
                awardedPoints += pts;
                scored = true;
            }
        }

        // 2. Check Active 1v1 Duel
        ActiveDuel duel = getDuelBetween(kGuild.uuid, vGuild.uuid);
        if (duel != null) {
            int pts = plugin.getConfig().getInt("Duel.PointsPerKill", 10);
            if (duel.guildAUuid.equals(kGuild.uuid)) duel.scoreA += pts;
            else duel.scoreB += pts;
            duel.playerKills.merge(killer.getName(), 1, Integer::sum);
            awardedPoints += pts;
            scored = true;
        }

        if (!scored) return;
        antiFarm.put(pairKey, now);

        // Update global killer leaderboard & guild kill stats
        plugin.getWarData().getRecord(kGuild.uuid).totalKills++;
        plugin.getWarData().killerLeaderboard.merge(killer.getName(), 1, Integer::sum);

        plugin.getLang().broadcast("Event.KillBroadcast",
                "killer", killer.getName(), "kguild", plugin.getTuTienBridge().cleanName(kGuild),
                "victim", victim.getName(), "vguild", plugin.getTuTienBridge().cleanName(vGuild),
                "pts", awardedPoints);

        // Kill Streak check
        int streak = killStreaks.merge(killer.getUniqueId(), 1, Integer::sum);
        ConfigurationSection ks = plugin.getConfig().getConfigurationSection("KillStreak.Milestones." + streak);
        if (ks != null) {
            String title = ks.getString("Title", "&eLIÊN TRẢM");
            int bonus = ks.getInt("BonusPoints", 5);
            if (ev != null) ev.guildScores.merge(kGuild.uuid, bonus, Integer::sum);
            if (duel != null) {
                if (duel.guildAUuid.equals(kGuild.uuid)) duel.scoreA += bonus;
                else duel.scoreB += bonus;
            }
            plugin.getLang().broadcast("Event.KillStreakBroadcast",
                    "player", killer.getName(), "guild", plugin.getTuTienBridge().cleanName(kGuild),
                    "title", title, "streak", streak, "bonus", bonus);
        }
    }

    public boolean isPlayerInActiveWar(Player player) {
        if (player == null) return false;
        if (plugin.getLinhMachManager() != null
                && plugin.getLinhMachManager().isActive()
                && plugin.getLinhMachManager().isPlayerInActiveWorld(player)) {
            return true;
        }
        GuildData g = plugin.getTuTienBridge().getGuild(player);
        if (g == null) return false;
        if (activeEvent != null && player.getWorld().getName().equalsIgnoreCase(activeEvent.worldName)) {
            if (activeEvent.mode == ServerEventMode.FFA && !activeEvent.arenaRegion.isBlank()) {
                return plugin.getWorldGuardHook().isInRegion(player.getLocation(), activeEvent.arenaRegion);
            }
            return true;
        }
        return getDuelForGuild(g.uuid) != null;
    }

    // ==================== TICK LOOP ====================

    private void tickAll() {
        long now = System.currentTimeMillis();

        // Periodically prune expired entries to avoid unbounded map growth on long-running servers
        long antiFarmMs = plugin.getConfig().getLong("PvP.AntiFarmKillCooldownSeconds", 60L) * 1000L;
        antiFarm.entrySet().removeIf(e -> (now - e.getValue()) > antiFarmMs);
        pendingDuels.entrySet().removeIf(e -> e.getValue().expiresAt() < now);
        duelCooldowns.entrySet().removeIf(e -> e.getValue() < now);

        // Tick Server Event
        ServerEvent ev = this.activeEvent;
        if (ev != null) {
            long remain = ev.endTime - now;
            if (remain <= 0) {
                stopServerEvent(true);
            } else {
                if (ev.mode == ServerEventMode.CAPTURE) {
                    tickCaptureZone(ev, remain);
                } else {
                    tickFFA(ev, remain);
                }
            }
        }

        // Tick Active 1v1 Duels
        for (ActiveDuel duel : new ArrayList<>(activeDuels)) {
            long remain = duel.endTime - now;
            if (remain <= 0) {
                endDuel(duel, true);
                continue;
            }
            long total = Math.max(1L, duel.endTime - duel.startTime);
            duel.bossBar.progress((float) Math.max(0.0, Math.min(1.0, (double) remain / total)));
            GuildData gA = plugin.getTuTienBridge().getGuildByUuid(duel.guildAUuid);
            GuildData gB = plugin.getTuTienBridge().getGuildByUuid(duel.guildBUuid);
            String nA = gA != null ? plugin.getTuTienBridge().cleanName(gA) : "A";
            String nB = gB != null ? plugin.getTuTienBridge().cleanName(gB) : "B";
            duel.bossBar.name(TextUtil.comp("&#FF8FA3⚔ &#48FB6A" + nA + " &e" + duel.scoreA
                    + " &8- &e" + duel.scoreB + " &#FF8FA3" + nB + " &8| &f" + TextUtil.formatDuration(remain / 1000L)));
            if (gA != null) for (Player p : plugin.getTuTienBridge().getOnlineMembers(gA)) p.showBossBar(duel.bossBar);
            if (gB != null) for (Player p : plugin.getTuTienBridge().getOnlineMembers(gB)) p.showBossBar(duel.bossBar);
        }
    }

    private void tickCaptureZone(ServerEvent ev, long remainMs) {
        Set<String> guildsInZone = new HashSet<>();
        List<Player> capturersInZone = new ArrayList<>();
        List<Player> guildlessInZone = new ArrayList<>();

        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!plugin.getLang().isAllowedParticipant(p)) continue;
            if (!p.getWorld().getName().equalsIgnoreCase(ev.worldName)) continue;
            if (p.isDead()) continue;
            if (!plugin.getWorldGuardHook().isInRegion(p.getLocation(), ev.regionName)) continue;
            GuildData g = plugin.getTuTienBridge().getGuild(p);
            if (g != null) {
                guildsInZone.add(g.uuid);
                ev.participants.add(p.getName());
                capturersInZone.add(p);
            } else {
                guildlessInZone.add(p);
            }
        }

        // Notify players inside the zone who don't have a guild yet
        for (Player p : guildlessInZone) {
            p.sendActionBar(TextUtil.comp("&#FF8FA3✘ &fBạn chưa có Tông Môn (&e/tongmon&f) nên không thể chiếm Linh Mạch!"));
        }

        int instantCap = plugin.getConfig().getInt("Capture.InstantCaptureSeconds", 180);
        int ptsPerSec = plugin.getConfig().getInt("Capture.PointsPerHoldSecond", 2);
        String statusText;

        if (guildsInZone.size() == 1) {
            String holderUuid = guildsInZone.iterator().next();
            boolean newlyTaken = !holderUuid.equals(ev.holdingGuildUuid);
            if (newlyTaken) {
                ev.holdingGuildUuid = holderUuid;
                ev.consecutiveHoldSeconds = 1;
            } else {
                ev.consecutiveHoldSeconds++;
            }
            ev.guildScores.merge(holderUuid, ptsPerSec, Integer::sum);
            GuildData g = plugin.getTuTienBridge().getGuildByUuid(holderUuid);
            String gName = g != null ? plugin.getTuTienBridge().cleanName(g) : "...";
            int score = ev.guildScores.getOrDefault(holderUuid, 0);

            if (newlyTaken) {
                plugin.getLang().broadcastRaw(
                        "&8[&#FFD700&lᴄʜɪếᴍ ʟɪɴʜ ᴍạᴄʜ&8] &fTông Môn &#48FB6A&l" + gName
                                + " &fđang chiếm giữ Trụ Linh Mạch &e(" + ev.regionName + ")&f!");
                for (Player wp : plugin.getLang().getAudience()) {
                    if (wp.getWorld().getName().equalsIgnoreCase(ev.worldName)) {
                        wp.playSound(wp.getLocation(), Sound.ITEM_TRIDENT_THUNDER, 0.75f, 1.05f);
                        wp.playSound(wp.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.9f, 1.0f);
                    }
                }
                for (Player cp : capturersInZone) {
                    cp.playSound(cp.getLocation(), Sound.ENTITY_WARDEN_SONIC_BOOM, 0.35f, 1.35f);
                }
            } else {
                double progress = instantCap > 0 ? Math.min(1.0, (double) ev.consecutiveHoldSeconds / instantCap) : 0.0;
                int remainToCap = instantCap > 0 ? (instantCap - ev.consecutiveHoldSeconds) : 9999;
                for (Player cp : capturersInZone) {
                    if (instantCap > 0 && remainToCap <= 10 && remainToCap > 0) {
                        // Dramatic final 10-second capture countdown
                        cp.playSound(cp.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.4f, 1.35f);
                        cp.playSound(cp.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.9f, (float) (1.2 + progress * 0.65));
                    } else if (ev.consecutiveHoldSeconds % 10 == 0) {
                        // Punchy power-surge every 10s of uninterrupted hold
                        cp.playSound(cp.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.85f, (float) (0.85 + progress * 0.6));
                        cp.playSound(cp.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 1.15f);
                    } else if (ev.consecutiveHoldSeconds % 2 == 0) {
                        // Deep war drum heartbeat every 2s
                        cp.playSound(cp.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.75f, (float) (0.75 + progress * 0.45));
                    }
                }
            }

            String actionBar = "&#48FB6A✦ Đang chiếm Linh Mạch: &e+" + ptsPerSec + "đ/s &8| &eTổng: " + score + "đ"
                    + (instantCap > 0 ? " &8| &bGiữ trụ: " + ev.consecutiveHoldSeconds + "/" + instantCap + "s" : "");
            for (Player cp : capturersInZone) {
                cp.sendActionBar(TextUtil.comp(actionBar));
            }

            statusText = "&#48FB6A" + gName + " &7đang chiếm (&e" + score + "đ&7)"
                    + (instantCap > 0 ? " &8[&b" + ev.consecutiveHoldSeconds + "/" + instantCap + "s&8]" : "");
            if (instantCap > 0 && ev.consecutiveHoldSeconds >= instantCap) {
                int maxOther = ev.guildScores.values().stream().mapToInt(Integer::intValue).max().orElse(0);
                ev.guildScores.put(holderUuid, Math.max(score, maxOther + 50));
                stopServerEvent(true);
                return;
            }
        } else if (guildsInZone.size() > 1) {
            if (!"CONTESTED".equals(ev.holdingGuildUuid)) {
                ev.holdingGuildUuid = "CONTESTED";
                plugin.getLang().broadcastRaw(
                        "&8[&#FF8FA3&lᴛʀᴀɴʜ ᴄʜấᴘ&8] &fTrụ Linh Mạch đang bị tranh chấp bởi &e" + guildsInZone.size() + " Tông Môn&f!");
                for (Player cp : capturersInZone) {
                    cp.playSound(cp.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.6f, 1.15f);
                    cp.playSound(cp.getLocation(), Sound.ITEM_SHIELD_BREAK, 0.9f, 0.9f);
                }
            } else if ((remainMs / 1000L) % 3 == 0) {
                for (Player cp : capturersInZone) {
                    cp.playSound(cp.getLocation(), Sound.BLOCK_ANVIL_PLACE, 0.45f, 0.85f);
                }
            }
            ev.consecutiveHoldSeconds = 0;
            for (Player cp : capturersInZone) {
                cp.sendActionBar(TextUtil.comp("&#FF8FA3⚔ ĐANG TRANH CHẤP (" + guildsInZone.size() + " Tông Môn)! Đẩy lui đối thủ để chiếm!"));
            }
            statusText = "&#FF8FA3&lĐANG TRANH CHẤP (" + guildsInZone.size() + " Tông Môn)";
        } else {
            ev.holdingGuildUuid = "";
            ev.consecutiveHoldSeconds = 0;
            statusText = "&7Trụ Linh Mạch đang trống";
        }

        long total = Math.max(1L, ev.endTime - ev.startTime);
        ev.bossBar.progress((float) Math.max(0.0, Math.min(1.0, (double) remainMs / total)));
        ev.bossBar.name(TextUtil.comp("&#FFD700⚔ Chiếm Linh Mạch &8| " + statusText + " &8| &e" + TextUtil.formatDuration(remainMs / 1000L)));
        for (Player p : plugin.getLang().getAudience()) {
            p.showBossBar(ev.bossBar);
        }
    }

    private void tickFFA(ServerEvent ev, long remainMs) {
        List<Map.Entry<String, Integer>> top = new ArrayList<>(ev.guildScores.entrySet());
        top.sort(Map.Entry.<String, Integer>comparingByValue().reversed());

        String leaderTxt;
        if (top.isEmpty()) {
            leaderTxt = "&7Chưa có Tông Môn ghi điểm";
        } else {
            GuildData g1 = plugin.getTuTienBridge().getGuildByUuid(top.get(0).getKey());
            leaderTxt = "&#FFD700#1 " + (g1 != null ? plugin.getTuTienBridge().cleanName(g1) : "?") + " &e(" + top.get(0).getValue() + "đ)";
        }
        long total = Math.max(1L, ev.endTime - ev.startTime);
        ev.bossBar.progress((float) Math.max(0.0, Math.min(1.0, (double) remainMs / total)));
        ev.bossBar.name(TextUtil.comp("&#FF8FA3⚔ Loạn Chiến &8| " + leaderTxt + " &8| &e" + TextUtil.formatDuration(remainMs / 1000L)));
        for (Player p : plugin.getLang().getAudience()) {
            p.showBossBar(ev.bossBar);
        }
    }

    private void grantGuildMemberRewards(GuildData guild, String path) {
        double money = plugin.getConfig().getDouble(path + ".MemberMoney", 0.0);
        long lt = plugin.getConfig().getLong(path + ".MemberLinhThach", 0L);
        long lk = plugin.getConfig().getLong(path + ".MemberLinhKhi", 0L);
        List<String> cmds = plugin.getConfig().getStringList(path + ".Commands");

        for (Player p : plugin.getTuTienBridge().getOnlineMembers(guild)) {
            if (money > 0) plugin.getEconomyHooks().giveMoney(p, money);
            if (lt > 0) plugin.getEconomyHooks().giveLinhThach(p, lt);
            if (lk > 0) plugin.getTuTienBridge().giveLinhKhi(p, lk);
            for (String c : cmds) {
                if (c != null && !c.isBlank()) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("%player_name%", p.getName()));
                }
            }
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
        }
    }

    private void grantDuelWinMemberRewards(GuildData guild) {
        double money = plugin.getConfig().getDouble("Rewards.Duel.WinMemberMoney", 0.0);
        long lt = plugin.getConfig().getLong("Rewards.Duel.WinMemberLinhThach", 0L);
        long lk = plugin.getConfig().getLong("Rewards.Duel.WinMemberLinhKhi", 0L);
        List<String> cmds = plugin.getConfig().getStringList("Rewards.Duel.WinCommands");

        for (Player p : plugin.getTuTienBridge().getOnlineMembers(guild)) {
            if (money > 0) plugin.getEconomyHooks().giveMoney(p, money);
            if (lt > 0) plugin.getEconomyHooks().giveLinhThach(p, lt);
            if (lk > 0) plugin.getTuTienBridge().giveLinhKhi(p, lk);
            for (String c : cmds) {
                if (c != null && !c.isBlank()) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("%player_name%", p.getName()));
                }
            }
        }
    }

    private void grantMvpReward(String playerName) {
        OfflinePlayer target = Bukkit.getPlayerExact(playerName);
        if (target == null) target = Bukkit.getOfflinePlayerIfCached(playerName);
        if (target == null) return;

        double money = plugin.getConfig().getDouble("Rewards.MVP.Money", 0.0);
        long lt = plugin.getConfig().getLong("Rewards.MVP.LinhThach", 0L);
        long lk = plugin.getConfig().getLong("Rewards.MVP.LinhKhi", 0L);
        if (money > 0) plugin.getEconomyHooks().giveMoney(target, money);
        if (lt > 0) plugin.getEconomyHooks().giveLinhThach(target, lt);
        if (lk > 0 && target.isOnline() && target.getPlayer() != null) {
            plugin.getTuTienBridge().giveLinhKhi(target.getPlayer(), lk);
        }
        for (String c : plugin.getConfig().getStringList("Rewards.MVP.Commands")) {
            if (c != null && !c.isBlank()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("%player_name%", playerName));
            }
        }
    }

    public ServerEvent getActiveEvent() { return activeEvent; }
    public List<ActiveDuel> getActiveDuels() { return activeDuels; }
    public DuelChallenge getIncomingChallenge(String guildUuid) {
        DuelChallenge ch = pendingDuels.get(guildUuid);
        if (ch != null && ch.expiresAt() < System.currentTimeMillis()) {
            pendingDuels.remove(guildUuid);
            return null;
        }
        return ch;
    }

    public ActiveDuel getDuelForGuild(String guildUuid) {
        for (ActiveDuel d : activeDuels) if (d.involves(guildUuid)) return d;
        return null;
    }

    public ActiveDuel getDuelBetween(String a, String b) {
        for (ActiveDuel d : activeDuels) if (d.involves(a) && d.involves(b)) return d;
        return null;
    }

    public void hideBossBars(Player p) {
        if (activeEvent != null) p.hideBossBar(activeEvent.bossBar);
        for (ActiveDuel d : activeDuels) p.hideBossBar(d.bossBar);
    }

    public void clearPlayerActiveKills(String playerName) {
        if (playerName == null || playerName.isBlank()) return;
        if (activeEvent != null) {
            activeEvent.playerKills.entrySet().removeIf(e -> e.getKey().equalsIgnoreCase(playerName));
        }
        for (ActiveDuel d : activeDuels) {
            d.playerKills.entrySet().removeIf(e -> e.getKey().equalsIgnoreCase(playerName));
        }
        Player online = Bukkit.getPlayerExact(playerName);
        if (online != null) {
            killStreaks.remove(online.getUniqueId());
        }
    }

    public void clearAllActiveKills() {
        if (activeEvent != null) {
            activeEvent.playerKills.clear();
        }
        for (ActiveDuel d : activeDuels) {
            d.playerKills.clear();
        }
        killStreaks.clear();
    }

    public int clearAntiFarm() {
        int size = antiFarm.size();
        antiFarm.clear();
        return size;
    }

    public void stopAllOnDisable() {
        stopServerEvent(false);
        for (ActiveDuel d : new ArrayList<>(activeDuels)) endDuel(d, false);
    }

    private void playGlobalSound(Sound sound, float vol, float pitch) {
        for (Player p : plugin.getLang().getAudience()) {
            p.playSound(p.getLocation(), sound, vol, pitch);
        }
    }
}
