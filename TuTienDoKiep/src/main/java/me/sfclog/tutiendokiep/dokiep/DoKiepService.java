package me.sfclog.tutiendokiep.dokiep;

import dev.geco.gsit.api.GSitAPI;
import dev.geco.gsit.model.Seat;
import dev.geco.gsit.model.StopReason;
import me.sfclog.tutiencore.dokiep.DoKiepManage;
import me.sfclog.tutiencore.tutien.canhgioi.CanhGioi;
import me.sfclog.tutiencore.tutien.canhgioi.meta.CanhGioiUpgrade;
import me.sfclog.tutiendokiep.Main;
import me.sfclog.tutiendokiep.config.ItemsConfig;
import me.sfclog.tutiendokiep.config.MainConfig;
import me.sfclog.tutiendokiep.data.DoKiepProfile;
import me.sfclog.tutiendokiep.hook.TuTienHook;
import me.sfclog.tutiendokiep.utils.EffectUtils;
import me.sfclog.tutiendokiep.utils.FormatUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Core orchestration for major-realm breakthroughs (Độ Kiếp), preconditions, lightning trial,
 * success/fail resolution, protection hooks, and anti-relog enforcement.
 */
public class DoKiepService implements Listener {

    public record EligibilityResult(
            boolean eligible,
            String primaryReason,
            List<String> missingReasons,
            CanhGioi currentRealm,
            CanhGioi nextRealm,
            CanhGioiUpgrade currentUpgrade,
            long currentLinhKhi,
            long requiredLinhKhi
    ) {}

    private final Main plugin;
    private final Map<UUID, DoKiepSession> activeSessions = new ConcurrentHashMap<>();
    private final boolean gsitReady;

    public DoKiepService(Main plugin) {
        this.plugin = plugin;
        this.gsitReady = Bukkit.getPluginManager().getPlugin("GSit") != null;
    }

    public boolean isInSession(Player player) {
        return player != null && activeSessions.containsKey(player.getUniqueId());
    }

    public RateCalculator.RateBreakdown calculateRate(Player player, DoKiepProfile profile) {
        return RateCalculator.calculate(plugin, player, profile);
    }

    /**
     * Evaluates all 7 mandatory preconditions from spec §3.2.
     */
    public EligibilityResult checkEligibility(Player player, DoKiepProfile profile) {
        TuTienHook hook = plugin.getTuTienHook();
        MainConfig cfg = plugin.getMainConfig();
        List<String> missing = new ArrayList<>();

        CanhGioi current = hook.getCurrentCanhGioi(player);
        CanhGioi next = hook.getNextCanhGioi(player);
        CanhGioiUpgrade curUpg = hook.getCurrentUpgrade(player);
        CanhGioiUpgrade nextUpg = hook.getNextUpgrade(player);
        long curLk = hook.getLinhKhi(player);
        long reqLk = curUpg != null ? Math.max(0L, curUpg.exp) : 0L;

        // 7. Not already in a session
        if (isInSession(player) || isInTuTienCoreDoKiep(player)) {
            missing.add(plugin.getMessagesConfig().raw("deny.already_in_session"));
        }

        // 1. Must be at final stage of current realm
        if (curUpg == null || nextUpg != null) {
            missing.add(plugin.getMessagesConfig().raw("deny.not_final_stage"));
        }

        // 2. Must have 100% Linh Khi of final stage (anti-exploit!)
        if (curUpg != null && curLk < reqLk) {
            missing.add(plugin.getMessagesConfig().raw("deny.not_enough_linhkhi",
                    "current", FormatUtils.formatExactLong(curLk),
                    "required", FormatUtils.formatExactLong(reqLk)));
        }

        // 3. Must have valid next realm and not in blocked_target_realms (e.g. 17_phenhan)
        if (next == null) {
            missing.add(plugin.getMessagesConfig().raw("deny.max_realm"));
        } else if (cfg.isBlockedTargetRealm(next.weight)) {
            missing.add(plugin.getMessagesConfig().raw("deny.blocked_target_realm",
                    "realm", next.name != null ? next.name : ("#" + next.weight)));
        }

        // 4. Must stand in valid WorldGuard region (dokiep / dokiep1 / dokiep2)
        if (!player.hasPermission("tutiendokiep.bypass.region")
                && !plugin.getWorldGuardHook().isInAnyRegion(player.getLocation(), cfg.getDoKiepRegions())) {
            missing.add(plugin.getMessagesConfig().raw("deny.wrong_region",
                    "regions", String.join(", ", cfg.getDoKiepRegions())));
        }

        // 5. Not under Dao Thuong cooldown
        if (profile != null && profile.isOnDaoThuong()) {
            missing.add(plugin.getMessagesConfig().raw("deny.on_dao_thuong",
                    "time", FormatUtils.formatDuration(profile.getRemainingDaoThuongSec())));
        }

        // 6. Tam Ma below lock threshold (< 100)
        if (profile != null && profile.tamMa >= cfg.getTamMaLockThreshold()) {
            missing.add(plugin.getMessagesConfig().raw("deny.tamma_locked",
                    "tamma", profile.tamMa,
                    "max", cfg.getTamMaLockThreshold()));
        }

        String primary = missing.isEmpty() ? "" : missing.get(0);
        return new EligibilityResult(missing.isEmpty(), primary, missing, current, next, curUpg, curLk, reqLk);
    }

    public boolean attemptStart(Player player) {
        if (player == null || !player.isOnline()) return false;
        DoKiepProfile profile = plugin.getProfileManager().get(player.getUniqueId());
        EligibilityResult check = checkEligibility(player, profile);
        if (!check.eligible()) {
            plugin.getMessagesConfig().sendNoPrefix(player, "deny.header");
            for (String reason : check.missingReasons()) {
                player.sendMessage(FormatUtils.comp(" &c✘ &f" + reason));
            }
            EffectUtils.play(plugin, player, "dokiep_deny");
            return false;
        }

        RateCalculator.RateBreakdown rate = calculateRate(player, profile);

        // Consume held DoKiep support pill upfront (anti-drop exploit)
        if (rate.heldPill() != null) {
            if (!plugin.getTuTienHook().consumeHeldPill(player, rate.heldPill())) {
                plugin.getMessagesConfig().send(player, "deny.pill_missing");
                EffectUtils.play(plugin, player, "dokiep_deny");
                return false;
            }
            plugin.getMessagesConfig().send(player, "dokiep.pill_consumed",
                    "bonus", FormatUtils.formatPercent(rate.pillBonus()));
        }

        int durationSec = plugin.getMainConfig().getDoKiepDurationSeconds();
        int intervalTicks = plugin.getMainConfig().getLightningIntervalTicks();
        String fromName = check.currentRealm() != null ? check.currentRealm().name : ("Cảnh Giới " + plugin.getTuTienHook().getRealmWeight(player));
        int fromWeight = check.currentRealm() != null ? check.currentRealm().weight : plugin.getTuTienHook().getRealmWeight(player);

        DoKiepSession session = new DoKiepSession(
                player.getUniqueId(),
                player.getLocation(),
                fromWeight,
                fromName,
                check.nextRealm(),
                rate,
                durationSec
        );
        activeSessions.put(player.getUniqueId(), session);

        // Seat player cleanly if GSit is available & enabled
        if (gsitReady && plugin.getMainConfig().isSitDuringDoKiep()) {
            trySitForTrial(player, session);
        }

        String targetName = check.nextRealm().name != null ? check.nextRealm().name : ("Cảnh Giới " + check.nextRealm().weight);
        plugin.getMessagesConfig().sendLines(player, "dokiep.start",
                "target", targetName,
                "rate", FormatUtils.formatPercent(rate.finalRate()),
                "duration", durationSec);
        EffectUtils.play(plugin, player, "dokiep_start",
                "target", targetName,
                "rate", FormatUtils.formatPercent(rate.finalRate()));

        final int totalTicks = Math.max(1, (durationSec * 20) / intervalTicks);
        final int[] strikeStep = {0};

        session.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (session.finished) {
                session.cancelTask();
                return;
            }
            Player p = Bukkit.getPlayer(session.playerUuid);
            if (p == null || !p.isOnline()) {
                handleAbnormalAbort(session, null);
                return;
            }

            strikeStep[0]++;
            int remainSec = Math.max(0, (int) Math.ceil(((totalTicks - strikeStep[0]) * intervalTicks) / 20.0));

            // Harmless visual lightning strike + particle + ActionBar progress
            Location strikeLoc = p.getLocation();
            if (strikeLoc.getWorld() != null) {
                strikeLoc.getWorld().strikeLightningEffect(strikeLoc);
            }
            EffectUtils.play(plugin, p, "dokiep_lightning_tick",
                    "step", strikeStep[0],
                    "total", totalTicks,
                    "remain", remainSec);
            String bar = FormatUtils.buildBar(strikeStep[0], totalTicks, 10, "&#55D6FF", "&7");
            p.sendActionBar(FormatUtils.comp("&#55D6FF⚡ Đang chịu Thiên Kiếp " + bar
                    + " &e" + strikeStep[0] + "/" + totalTicks + " &8| &fTỉ lệ: &#48FB6A" + FormatUtils.formatPercent(session.rateBreakdown.finalRate())));

            if (strikeStep[0] >= totalTicks) {
                resolveSession(session, p);
            }
        }, intervalTicks, intervalTicks);

        return true;
    }

    private void resolveSession(DoKiepSession session, Player player) {
        if (session.finished) return;
        session.finished = true;
        session.cancelTask();
        activeSessions.remove(session.playerUuid);
        releaseSeatIfSeated(player, session);

        double roll = ThreadLocalRandom.current().nextDouble(100.0);
        boolean success = session.rateBreakdown.pityGuaranteed() || (roll < session.rateBreakdown.finalRate());

        if (success) {
            applySuccess(session, player);
        } else {
            applyFailure(session, player, false);
        }
    }

    private void applySuccess(DoKiepSession session, Player player) {
        DoKiepProfile profile = plugin.getProfileManager().get(session.playerUuid);
        CanhGioi target = session.targetRealm;
        String targetName = target.name != null ? target.name : ("Cảnh Giới " + target.weight);

        plugin.getTuTienHook().promoteToNextRealm(player, target);

        // Reset Tam Ma, Ngo Dao, Protection, and Dao Thuong
        profile.tamMa = 0;
        profile.ngoDao = 0;
        profile.activeProtectionId = null;
        profile.daoThuongEndEpochMs = 0L;
        profile.daoThuongTotalDurationSec = 0L;
        profile.cooldownReducedThisCycle = false;
        profile.totalSuccess++;

        plugin.getTuTienHook().syncProfileToScoreMeta(player, profile);
        plugin.getTuTienHook().saveTuTienCore(player);
        plugin.getProfileManager().saveAsync(profile);

        EffectUtils.play(plugin, player, "dokiep_success",
                "target", targetName,
                "player", player.getName());
        plugin.getMessagesConfig().sendLines(player, "dokiep.success",
                "target", targetName,
                "rate", FormatUtils.formatPercent(session.rateBreakdown.finalRate()));

        if (plugin.getMainConfig().isBroadcastSuccess()) {
            plugin.getMessagesConfig().broadcast("dokiep.broadcast_success",
                    "player", player.getName(),
                    "target", targetName);
        }
    }

    private void applyFailure(DoKiepSession session, Player player, boolean syncSave) {
        DoKiepProfile profile = plugin.getProfileManager().get(session.playerUuid);
        MainConfig cfg = plugin.getMainConfig();
        MainConfig.RealmConfig realmCfg = cfg.getRealmConfig(session.fromRealmWeight);

        double lkLossPct = realmCfg.linhKhiLossPercent;
        int tmGain = realmCfg.tamMaGain;
        int ndGain = realmCfg.ngoDaoGain;
        long dtSeconds = realmCfg.daoThuongSeconds;

        // Check active Protection Item buff (items.yml)
        boolean protTriggered = false;
        String protName = "";
        ItemsConfig.ProtectionItemRule prot = plugin.getItemsConfig().getProtectionById(profile.activeProtectionId);
        if (prot != null) {
            protTriggered = true;
            protName = prot.displayName();
            lkLossPct = Math.max(0.0, lkLossPct * (1.0 - prot.linhKhiLossReductionPercent() / 100.0));
            tmGain = Math.max(0, (int) Math.round(tmGain * (1.0 - prot.tamMaGainReductionPercent() / 100.0)));
            dtSeconds = Math.max(0L, Math.round(dtSeconds * (1.0 - prot.daoThuongReductionPercent() / 100.0)));
            profile.activeProtectionId = null;
        }

        // Deduct Linh Khi floored at 0 (never negative, never drops realm)
        long lkLost = player != null ? plugin.getTuTienHook().deductLinhKhiPercent(player, lkLossPct) : 0L;

        int oldTamMa = profile.tamMa;
        int lockThresh = cfg.getTamMaLockThreshold();

        profile.tamMa = Math.min(100, profile.tamMa + tmGain);
        profile.ngoDao = Math.min(100, profile.ngoDao + ndGain);
        profile.daoThuongTotalDurationSec = dtSeconds;
        profile.daoThuongEndEpochMs = dtSeconds > 0L ? (System.currentTimeMillis() + dtSeconds * 1000L) : 0L;
        profile.cooldownReducedThisCycle = false;
        profile.totalFail++;
        profile.clamp();

        if (player != null && player.isOnline()) {
            plugin.getTuTienHook().syncProfileToScoreMeta(player, profile);
            plugin.getTuTienHook().saveTuTienCore(player);
        }

        if (syncSave) {
            plugin.getProfileManager().saveSync(profile);
        } else {
            plugin.getProfileManager().saveAsync(profile);
        }

        if (player != null && player.isOnline()) {
            if (protTriggered) {
                EffectUtils.play(plugin, player, "item_protection_trigger", "item", protName);
                plugin.getMessagesConfig().send(player, "items.protection_triggered", "item", protName);
            }

            String targetName = session.targetRealm.name != null ? session.targetRealm.name : ("Cảnh Giới " + session.targetRealm.weight);
            double penaltyPct = cfg.getLinhKhiPenaltyPercent(profile.tamMa);
            EffectUtils.play(plugin, player, "dokiep_fail",
                    "target", targetName,
                    "tamma", profile.tamMa,
                    "ngodao", profile.ngoDao);
            plugin.getMessagesConfig().sendLines(player, "dokiep.fail",
                    "target", targetName,
                    "linhkhi_lost", FormatUtils.formatExactLong(lkLost),
                    "linhkhi_loss_pct", FormatUtils.formatPercent(lkLossPct),
                    "tamma_gain", tmGain,
                    "tamma", profile.tamMa,
                    "ngodao_gain", ndGain,
                    "ngodao", profile.ngoDao,
                    "cooldown", FormatUtils.formatDuration(dtSeconds),
                    "penalty", FormatUtils.formatPercent(penaltyPct));

            // Special Tau Hoa Nhap Ma effect when reaching 100 Tam Ma
            if (profile.tamMa >= lockThresh && oldTamMa < lockThresh) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (player.isOnline()) {
                        EffectUtils.play(plugin, player, "tau_hoa_nhap_ma", "tamma", profile.tamMa);
                        plugin.getMessagesConfig().send(player, "dokiep.tau_hoa_nhap_ma");
                    }
                }, 40L);
                if (cfg.isBroadcastTauHoa()) {
                    plugin.getMessagesConfig().broadcast("dokiep.broadcast_tau_hoa", "player", player.getName());
                }
            }
        }
    }

    private void handleAbnormalAbort(DoKiepSession session, Player player) {
        if (session.finished) return;
        session.finished = true;
        session.cancelTask();
        activeSessions.remove(session.playerUuid);
        if (player != null) {
            releaseSeatIfSeated(player, session);
        }

        String action = plugin.getMainConfig().getQuitDuringDoKiepAction();
        if ("FAIL".equalsIgnoreCase(action)) {
            applyFailure(session, player, true);
        }
    }

    public void abortAllOnDisable() {
        for (DoKiepSession s : new ArrayList<>(activeSessions.values())) {
            s.finished = true;
            s.cancelTask();
            Player p = Bukkit.getPlayer(s.playerUuid);
            if (p != null) {
                releaseSeatIfSeated(p, s);
            }
        }
        activeSessions.clear();
    }

    private void trySitForTrial(Player player, DoKiepSession session) {
        try {
            if (GSitAPI.isEntitySitting(player)) return;
            Block below = player.getLocation().clone().add(0.0, -0.25, 0.0).getBlock();
            if (!below.getType().isSolid()) {
                below = player.getLocation().clone().add(0.0, -1.0, 0.0).getBlock();
            }
            if (below.getType().isSolid()) {
                Seat seat = GSitAPI.createSeat(below, player, true, 0.0f, true);
                if (seat != null || GSitAPI.isEntitySitting(player)) {
                    session.seatedByPlugin = true;
                }
            }
        } catch (Throwable ignored) {}
    }

    private void releaseSeatIfSeated(Player player, DoKiepSession session) {
        if (!gsitReady || !session.seatedByPlugin || player == null) return;
        try {
            Seat seat = GSitAPI.getSeatByEntity(player);
            if (seat != null) {
                GSitAPI.removeSeat(seat, StopReason.PLUGIN, true);
            }
        } catch (Throwable ignored) {}
    }

    private boolean isInTuTienCoreDoKiep(Player player) {
        try {
            return DoKiepManage.isDoKiep(player);
        } catch (Throwable t) {
            return false;
        }
    }

    // ==================== ANTI-EXPLOIT & LIFECYCLE LISTENERS ====================

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        plugin.getProfileManager().preloadAsync(p.getUniqueId(), () -> {
            if (!p.isOnline()) return;
            DoKiepProfile profile = plugin.getProfileManager().get(p.getUniqueId());
            // Delay 10 ticks so TuTienCore finishes loading PlayerData first
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    plugin.getTuTienHook().syncProfileToScoreMeta(p, profile);
                }
            }, 10L);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        DoKiepSession session = activeSessions.get(p.getUniqueId());
        if (session != null) {
            handleAbnormalAbort(session, p);
        }
        plugin.getProfileManager().unload(p.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        DoKiepSession session = activeSessions.get(p.getUniqueId());
        if (session != null) {
            handleAbnormalAbort(session, p);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!plugin.getMainConfig().isFreezeMovementDuringDoKiep()) return;
        Player p = event.getPlayer();
        DoKiepSession session = activeSessions.get(p.getUniqueId());
        if (session == null || session.finished) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) return;
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            // Allow looking around (yaw/pitch) while freezing position at anchor
            Location lock = session.anchorLocation.clone();
            lock.setYaw(to.getYaw());
            lock.setPitch(to.getPitch());
            event.setTo(lock);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player p = event.getPlayer();
        DoKiepSession session = activeSessions.get(p.getUniqueId());
        if (session == null || session.finished) return;
        if (event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN) return;
        event.setCancelled(true);
        plugin.getMessagesConfig().send(p, "dokiep.cannot_teleport_during_trial");
    }
}
