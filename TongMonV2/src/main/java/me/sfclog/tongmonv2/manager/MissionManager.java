package me.sfclog.tongmonv2.manager;

import me.sfclog.tongmonv2.Main;
import me.sfclog.tongmonv2.config.ConfigManager;
import me.sfclog.tongmonv2.model.MissionProgress;
import me.sfclog.tongmonv2.model.Sect;
import me.sfclog.tongmonv2.model.SectMember;
import me.sfclog.tongmonv2.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class MissionManager {

    private final Main plugin;

    public MissionManager(Main plugin) {
        this.plugin = plugin;
    }

    public void startPlaytimeTask() {
        // Every 60 seconds, count +1 playtime minute for online members toward PLAYTIME_MIN missions
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                recordProgress(p, "PLAYTIME_MIN", 1);
            }
        }, 1200L, 1200L);
    }

    public void ensureDailyReset(Sect sect) {
        String today = plugin.getConfigManager().todayKey();
        if (!today.equals(sect.getCheckInDate())) {
            sect.setCheckInDate(today);
            sect.getCheckInMembers().clear();
            sect.getMilestoneClaimed().clear();
        }
        if (!today.equals(sect.getMissionDate())) {
            sect.setMissionDate(today);
            sect.getMissionProgress().clear();
        }
    }

    public boolean checkIn(Player player) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }

        ensureDailyReset(sect);
        if (sect.getCheckInMembers().contains(player.getUniqueId())) {
            cfg.send(player, "CheckIn.AlreadyDone");
            return false;
        }

        long contrib = cfg.getMissionsCfg().getLong("CheckIn.RewardContribution", 25);
        long exp = cfg.getMissionsCfg().getLong("CheckIn.RewardSectExp", 40);
        long lk = cfg.getMissionsCfg().getLong("CheckIn.RewardLinhKhi", 50);
        long lt = cfg.getMissionsCfg().getLong("CheckIn.RewardLinhThach", 2);

        if (sect.isArrayActive()) {
            double mult = cfg.getBuffsCfg().getDouble("TuLinhTran.ContributionMultiplier", 1.5);
            contrib = Math.round(contrib * mult);
        }

        sect.getCheckInMembers().add(player.getUniqueId());
        sect.addExp(exp);
        SectMember m = sect.getMember(player.getUniqueId());
        if (m != null) {
            m.addContribution(contrib);
            m.setLastCheckInDate(cfg.todayKey());
        }

        if (lk > 0) plugin.getTuTienHook().giveLinhKhi(player, lk);
        if (lt > 0) plugin.getScoreHook().give(player, "linhthach", lt);

        plugin.getSectManager().save(sect);
        cfg.send(player, "CheckIn.Success", "contrib", contrib, "lk", lk, "lt", lt);
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.3f);
        return true;
    }

    public boolean claimMilestone(Player player, String milestoneId) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return false;
        ensureDailyReset(sect);

        ConfigManager.MilestoneSpec spec = cfg.getMilestones().get(milestoneId);
        if (spec == null) return false;
        if (sect.getCheckInMembers().size() < spec.requiredCount()) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FF8FA3✘ &fChưa đủ &e" + spec.requiredCount() + " &fđệ tử điểm danh hôm nay!"));
            return false;
        }
        Set<UUID> claimed = sect.getMilestoneClaimed().computeIfAbsent(milestoneId, k -> new HashSet<>());
        if (claimed.contains(player.getUniqueId())) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FFC98Aℹ &fĐạo hữu đã nhận mốc phúc lợi này hôm nay rồi!"));
            return false;
        }

        boolean firstClaim = claimed.isEmpty();
        claimed.add(player.getUniqueId());
        if (firstClaim && spec.rewardSectExp() > 0) {
            sect.addExp(spec.rewardSectExp());
        }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m != null) m.addContribution(spec.rewardContribution());
        if (spec.rewardLinhThach() > 0) plugin.getScoreHook().give(player, "linhthach", spec.rewardLinhThach());

        plugin.getSectManager().save(sect);
        cfg.send(player, "CheckIn.MilestoneClaimed",
                "milestone", spec.name(), "contrib", spec.rewardContribution(), "lt", spec.rewardLinhThach());
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
        return true;
    }

    public void recordProgress(Player player, String type, long delta) {
        if (player == null || delta <= 0) return;
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return;
        ensureDailyReset(sect);

        boolean dirty = false;
        for (ConfigManager.MissionSpec spec : plugin.getConfigManager().getMissions().values()) {
            if (!spec.type().equalsIgnoreCase(type)) continue;
            MissionProgress mp = sect.getMissionProgress().computeIfAbsent(spec.id(), k -> new MissionProgress());
            if (mp.isCompleted()) continue;

            mp.setProgress(Math.min(spec.target(), mp.getProgress() + delta));
            mp.getParticipants().add(player.getUniqueId());
            dirty = true;

            if (mp.getProgress() >= spec.target()) {
                mp.setCompleted(true);
                sect.addExp(spec.rewardSectExp());
                sect.addPower(spec.rewardPower());
                plugin.getSectManager().broadcastSect(sect,
                        plugin.getConfigManager().formatLang("CheckIn.MissionComplete", "mission", spec.name()));
            }
        }
        if (dirty) {
            plugin.getSectManager().save(sect);
        }
    }

    public boolean claimMissionReward(Player player, String missionId) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) return false;
        ensureDailyReset(sect);

        ConfigManager.MissionSpec spec = cfg.getMissions().get(missionId);
        if (spec == null) return false;
        MissionProgress mp = sect.getMissionProgress().get(missionId);
        if (mp == null || !mp.isCompleted()) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FF8FA3✘ &fNhiệm vụ Tông Môn này chưa hoàn thành!"));
            return false;
        }
        if (mp.getClaimedBy().contains(player.getUniqueId())) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix() + "&#FFC98Aℹ &fĐạo hữu đã nhận thưởng nhiệm vụ này hôm nay rồi!"));
            return false;
        }

        mp.getClaimedBy().add(player.getUniqueId());
        SectMember m = sect.getMember(player.getUniqueId());
        if (m != null) m.addContribution(spec.rewardContribution());
        if (spec.rewardLinhThach() > 0) plugin.getScoreHook().give(player, "linhthach", spec.rewardLinhThach());

        plugin.getSectManager().save(sect);
        player.sendMessage(TextUtil.comp(cfg.getPrefix()
                + "&#9BE8B0✔ &fĐã nhận thưởng " + spec.name() + "&f: &a+" + spec.rewardContribution()
                + " Cống Hiến&f, &#8CC9FB+" + spec.rewardLinhThach() + " Linh Thạch&f!"));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.3f);
        return true;
    }

    public boolean buyShopItem(Player player, String itemId) {
        ConfigManager cfg = plugin.getConfigManager();
        Sect sect = plugin.getSectManager().getSectByPlayer(player.getUniqueId());
        if (sect == null) { cfg.send(player, "Common.NotInSect"); return false; }
        SectMember m = sect.getMember(player.getUniqueId());
        if (m == null) return false;

        ConfigManager.ShopItemSpec item = cfg.getShopItems().get(itemId);
        if (item == null) return false;

        if (sect.getLevel() < item.requiredSectLevel()) {
            cfg.send(player, "Buff.NeedSectLevel", "level", item.requiredSectLevel());
            return false;
        }
        if (!m.getRole().isAtLeast(item.requiredRole())) {
            player.sendMessage(TextUtil.comp(cfg.getPrefix()
                    + "&#FF8FA3✘ &fVật phẩm yêu cầu chức vị " + item.requiredRole().getPrefix() + " &ftrở lên!"));
            return false;
        }
        String today = cfg.todayKey();
        if (item.dailyLimit() > 0 && m.getDailyShopCount(today, item.id()) >= item.dailyLimit()) {
            cfg.send(player, "Shop.DailyLimitReached");
            return false;
        }
        if (m.getContribution() < item.costContribution()) {
            cfg.send(player, "Shop.NotEnoughContrib", "cost", item.costContribution());
            return false;
        }

        m.addContribution(-item.costContribution());
        m.incrementDailyShopCount(today, item.id());
        plugin.getSectManager().save(sect);

        if (item.giveLinhKhi() > 0) {
            plugin.getTuTienHook().giveLinhKhi(player, item.giveLinhKhi());
        }
        for (String rawCmd : item.commands()) {
            if (rawCmd == null || rawCmd.isBlank()) continue;
            String cmd = rawCmd
                    .replace("%player_name%", player.getName())
                    .replace("%sect_name%", sect.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd);
        }

        cfg.send(player, "Shop.Purchased", "item", item.name(), "cost", item.costContribution());
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.4f);
        return true;
    }
}
