package me.sfclog.tongmonv2.manager;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.model.SectRelation;
import me.sfclog.tongmonv2.model.SectWar;
import me.sfclog.tongmonv2.util.TextUtil;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class WarManager {

    public record WarChallenge(String attackerId, String defenderId, long expiresAt) {}

    private final Main plugin;
    // defenderSectId -> attackerSectId
    private final Map<String, WarChallenge> warChallenges = new ConcurrentHashMap<>();
    // targetSectId -> requesterSectId
    private final Map<String, String> allyRequests = new ConcurrentHashMap<>();
    private final List<SectWar> activeWars = new ArrayList<>();

    public WarManager(Main plugin) {
        this.plugin = plugin;
    }

    public void startTask() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickWars, 20L, 20L);
    }

    public boolean isSameOrAlly(Sect a, Sect b) {
        if (a == null || b == null) return false;
        if (a.getId().equals(b.getId())) return true;
        return a.getRelation(b.getId()) == SectRelation.ALLY && b.getRelation(a.getId()) == SectRelation.ALLY;
    }

    public boolean shouldBlockFriendlyFire(Player attacker, Player victim) {
        Sect sA = plugin.getSectManager().getSectByPlayer(attacker.getUniqueId());
        Sect sV = plugin.getSectManager().getSectByPlayer(victim.getUniqueId());
        if (sA == null || sV == null) return false;
        if (!isSameOrAlly(sA, sV)) return false;

        List<String> forced = plugin.getConfigManager().getForceAllowFriendlyFireWorlds();
        if (forced.contains(victim.getWorld().getName())) return false;

        return sA.isFriendlyFireProtection() || sV.isFriendlyFireProtection();
    }

    public void toggleFriendlyFire(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canTogglePvp()) { cfg.send(player, "Common.NoRolePerm"); return; }

        sect.setFriendlyFireProtection(!sect.isFriendlyFireProtection());
        plugin.getSectManager().save(sect);
        String state = sect.isFriendlyFireProtection() ? "&#9BE8B0&lBẬT (Bảo vệ đồng môn)" : "&#FF8FA3&lTẮT (Cho phép giao đấu)";
        plugin.getSectManager().broadcastSect(sect, cfg.formatLang("Diplomacy.FriendlyFireToggle", "state", state));
    }

    public void requestOrAcceptAlly(Player player, Sect target) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canManageDiplomacy()) { cfg.send(player, "Common.NoRolePerm"); return; }
        if (sect.getId().equals(target.getId())) return;

        // Check if target already requested us
        String incoming = allyRequests.get(sect.getId());
        if (target.getId().equals(incoming)) {
            int maxAllies = cfg.getLevel(sect.getLevel()).maxAllies();
            long curAllies = sect.getRelations().values().stream().filter(r -> r == SectRelation.ALLY).count();
            if (curAllies >= maxAllies) {
                player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FF8FA3✘ &fTông Môn đã đạt tối đa &e" + maxAllies + " &fLiên Minh!"));
                return;
            }
            allyRequests.remove(sect.getId());
            sect.getRelations().put(target.getId(), SectRelation.ALLY);
            target.getRelations().put(sect.getId(), SectRelation.ALLY);
            plugin.getSectManager().save(sect);
            plugin.getSectManager().save(target);
            plugin.getSectManager().broadcastSect(sect, cfg.formatLang("Diplomacy.RelationChanged", "target", target.getName(), "relation", SectRelation.ALLY.getDisplay()));
            plugin.getSectManager().broadcastSect(target, cfg.formatLang("Diplomacy.RelationChanged", "target", sect.getName(), "relation", SectRelation.ALLY.getDisplay()));
            return;
        }

        allyRequests.put(target.getId(), sect.getId());
        cfg.send(player, "Diplomacy.AllyRequestSent", "target", target.getName());
        plugin.getSectManager().broadcastSect(target, cfg.formatLang("Diplomacy.AllyRequestReceived", "sender", sect.getName()));
    }

    public void setEnemy(Player player, Sect target) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canManageDiplomacy()) { cfg.send(player, "Common.NoRolePerm"); return; }
        if (sect.getId().equals(target.getId())) return;

        sect.getRelations().put(target.getId(), SectRelation.ENEMY);
        if (target.getRelation(sect.getId()) == SectRelation.ALLY) {
            target.getRelations().put(sect.getId(), SectRelation.NEUTRAL);
            plugin.getSectManager().save(target);
        }
        plugin.getSectManager().save(sect);
        plugin.getSectManager().broadcastSect(sect, cfg.formatLang("Diplomacy.RelationChanged", "target", target.getName(), "relation", SectRelation.ENEMY.getDisplay()));
    }

    public void setNeutral(Player player, Sect target) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canManageDiplomacy()) { cfg.send(player, "Common.NoRolePerm"); return; }

        sect.getRelations().remove(target.getId());
        if (target.getRelation(sect.getId()) == SectRelation.ALLY) {
            target.getRelations().remove(sect.getId());
            plugin.getSectManager().save(target);
        }
        plugin.getSectManager().save(sect);
        plugin.getSectManager().broadcastSect(sect, cfg.formatLang("Diplomacy.RelationChanged", "target", target.getName(), "relation", SectRelation.NEUTRAL.getDisplay()));
    }

    public void challengeWar(Player player, Sect target) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canManageDiplomacy()) { cfg.send(player, "Common.NoRolePerm"); return; }
        if (sect.getId().equals(target.getId())) return;

        if (getActiveWar(sect.getId()) != null || getActiveWar(target.getId()) != null) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FF8FA3✘ &fMột trong hai Tông Môn đang trong Tông Môn Chiến!"));
            return;
        }
        long now = System.currentTimeMillis();
        if (now < sect.getWarCooldownEnd()) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FF8FA3✘ &fTông Môn đang hồi chiến ý, chờ &e"
                    + TextUtil.formatDuration((sect.getWarCooldownEnd() - now) / 1000L) + "&f!"));
            return;
        }
        int minOnline = cfg.getConfig().getInt("War.MinOnlinePerSide", 1);
        if (plugin.getSectManager().countOnline(sect) < minOnline || plugin.getSectManager().countOnline(target) < minOnline) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FF8FA3✘ &fMỗi bên cần ít nhất &e" + minOnline + " &fđệ tử trực tuyến để khai chiến!"));
            return;
        }

        long expireMs = cfg.getConfig().getLong("War.ChallengeExpireSeconds", 120L) * 1000L;
        warChallenges.put(target.getId(), new WarChallenge(sect.getId(), target.getId(), now + expireMs));
        Bukkit.broadcast(TextUtil.comp(cfg.formatLang("Diplomacy.WarChallenged", "attacker", sect.getName(), "defender", target.getName())));
    }

    public void acceptWar(Player player, Sect attacker) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect defender = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (defender == null) { cfg.send(player, "Common.NotInSect"); return; }
        SectMember m = defender.getMember(player.getUniqueId());
        if (m == null || !m.getRole().canManageDiplomacy()) { cfg.send(player, "Common.NoRolePerm"); return; }

        WarChallenge ch = warChallenges.get(defender.getId());
        if (ch == null || !ch.attackerId().equals(attacker.getId()) || ch.expiresAt() < System.currentTimeMillis()) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FF8FA3✘ &fKhông có Chiến Thư hợp lệ nào từ &e" + attacker.getName() + "&f!"));
            return;
        }
        warChallenges.remove(defender.getId());

        long durationSec = cfg.getConfig().getLong("War.DurationSeconds", 900L);
        BossBar bar = BossBar.bossBar(
                TextUtil.comp("&#FF8FA3⚔ &a" + attacker.getName() + " &e0 &8- &e0 &c" + defender.getName()),
                1.0f, BossBar.Color.RED, BossBar.Overlay.NOTCHED_10);
        SectWar war = new SectWar(attacker.getId(), defender.getId(), durationSec * 1000L, bar);
        activeWars.add(war);

        attacker.getRelations().put(defender.getId(), SectRelation.ENEMY);
        defender.getRelations().put(attacker.getId(), SectRelation.ENEMY);
        plugin.getSectManager().save(attacker);
        plugin.getSectManager().save(defender);

        Bukkit.broadcast(TextUtil.comp(cfg.formatLang("Diplomacy.WarStarted",
                "sectA", attacker.getName(), "sectB", defender.getName(), "time", TextUtil.formatDuration(durationSec))));
        for (Player p : plugin.getSectManager().getOnlineMembers(attacker)) {
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 1.0f);
        }
        for (Player p : plugin.getSectManager().getOnlineMembers(defender)) {
            p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.7f, 1.0f);
        }
    }

    public SectWar getActiveWar(String sectId) {
        if (sectId == null) return null;
        for (SectWar w : activeWars) {
            if (w.involves(sectId)) return w;
        }
        return null;
    }

    public List<SectWar> getActiveWars() {
        return activeWars;
    }

    public void recordWarKill(Player killer, Player victim) {
        Sect sK = plugin.getSectManager().getSectByPlayer(killer.getUniqueId());
        Sect sV = plugin.getSectManager().getSectByPlayer(victim.getUniqueId());
        if (sK == null || sV == null || sK.getId().equals(sV.getId())) return;

        SectWar war = getActiveWar(sK.getId());
        if (war == null || !war.involves(sV.getId())) return;

        int pts = plugin.getConfigManager().getConfig().getInt("War.KillScore", 10);
        war.addScore(sK.getId(), pts);
        SectMember km = sK.getMember(killer.getUniqueId());
        if (km != null) km.addContribution(pts);

        String killMsg = "&8[&#FF8FA3&lᴄʜɪếɴ ᴛíᴄʜ&8] &e" + killer.getName() + " &8(&a" + sK.getTag() + "&8) &fđã trảm &c"
                + victim.getName() + " &8(&c" + sV.getTag() + "&8) &e+" + pts + " điểm!";
        plugin.getSectManager().broadcastSect(sK, killMsg);
        plugin.getSectManager().broadcastSect(sV, killMsg);
    }

    private void tickWars() {
        long now = System.currentTimeMillis();
        for (SectWar war : new ArrayList<>(activeWars)) {
            Sect sA = plugin.getSectManager().getSectById(war.getSectAId());
            Sect sB = plugin.getSectManager().getSectById(war.getSectBId());
            if (sA == null || sB == null) {
                endWar(war, false);
                continue;
            }
            long remain = war.getEndTime() - now;
            if (remain <= 0) {
                endWar(war, true);
                continue;
            }
            long total = Math.max(1L, war.getEndTime() - war.getStartTime());
            war.getBossBar().progress((float) Math.max(0.0, Math.min(1.0, (double) remain / total)));
            war.getBossBar().name(TextUtil.comp(
                    "&#FF8FA3⚔ &#48FB6A" + sA.getName() + " &e" + war.getScoreA()
                            + " &8- &e" + war.getScoreB() + " &#FF8FA3" + sB.getName()
                            + " &8| &f" + TextUtil.formatDuration(remain / 1000L)));
            for (Player p : plugin.getSectManager().getOnlineMembers(sA)) p.showBossBar(war.getBossBar());
            for (Player p : plugin.getSectManager().getOnlineMembers(sB)) p.showBossBar(war.getBossBar());
        }
    }

    public void endWar(SectWar war, boolean reward) {
        activeWars.remove(war);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.hideBossBar(war.getBossBar());
        }
        if (!reward) return;

        Sect sA = plugin.getSectManager().getSectById(war.getSectAId());
        Sect sB = plugin.getSectManager().getSectById(war.getSectBId());
        if (sA == null || sB == null) return;

        ConfigManager cfg = plugin.getConfigManager();
        long cd = cfg.getConfig().getLong("War.CooldownSeconds", 3600L) * 1000L;
        long now = System.currentTimeMillis();
        sA.setWarCooldownEnd(now + cd);
        sB.setWarCooldownEnd(now + cd);

        if (war.getScoreA() == war.getScoreB()) {
            Bukkit.broadcast(TextUtil.comp(cfg.formatLang("Diplomacy.WarDraw",
                    "sectA", sA.getName(), "sectB", sB.getName(),
                    "scoreA", war.getScoreA(), "scoreB", war.getScoreB())));
        } else {
            Sect winner = war.getScoreA() > war.getScoreB() ? sA : sB;
            Sect loser = winner == sA ? sB : sA;
            int scoreW = Math.max(war.getScoreA(), war.getScoreB());
            int scoreL = Math.min(war.getScoreA(), war.getScoreB());

            winner.setWarWins(winner.getWarWins() + 1);
            winner.addPower(cfg.getConfig().getLong("War.WinPowerReward", 150));
            winner.addExp(cfg.getConfig().getLong("War.WinExpReward", 500));
            winner.setBankLinhThach(winner.getBankLinhThach() + cfg.getConfig().getLong("War.WinLinhThachBankReward", 100));

            loser.setWarLosses(loser.getWarLosses() + 1);
            loser.addPower(-cfg.getConfig().getLong("War.LosePowerPenalty", 30));

            Bukkit.broadcast(TextUtil.comp(cfg.formatLang("Diplomacy.WarEnded",
                    "winner", winner.getName(), "loser", loser.getName(),
                    "scoreW", scoreW, "scoreL", scoreL)));
        }
        plugin.getSectManager().save(sA);
        plugin.getSectManager().save(sB);
    }

    public void forceEndWarsInvolving(String sectId) {
        for (SectWar w : new ArrayList<>(activeWars)) {
            if (w.involves(sectId)) endWar(w, false);
        }
    }

    public void hideWarBossBarsFor(Player player) {
        for (SectWar w : activeWars) {
            player.hideBossBar(w.getBossBar());
        }
    }
}
