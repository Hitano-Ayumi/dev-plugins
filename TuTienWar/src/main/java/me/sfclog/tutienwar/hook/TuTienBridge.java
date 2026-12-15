package me.sfclog.tutienwar.hook;

import me.sfclog.tutiencore.data.PlayerData;
import me.sfclog.tutiencore.data.PlayerDataManage;
import me.sfclog.tutiencore.guild.GuidManage;
import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutiencore.perm.PremissionManage;
import me.sfclog.tutiencore.perm.imp.LinhKhiRegen;
import me.sfclog.tutiencore.perm.imp.LinhLucRegen;
import me.sfclog.tutiencore.tutien.canhgioi.CanhGioi;
import me.sfclog.tutiencore.tutien.canhgioi.meta.CanhGioiUpgrade;
import me.sfclog.tutienwar.util.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Direct bridge to TuTienCore's existing /tongmon guild system and cultivation stats.
 */
public class TuTienBridge {

    public GuildData getGuild(Player player) {
        if (player == null) return null;
        try {
            return GuidManage.getGuild(player);
        } catch (Throwable t) {
            return null;
        }
    }

    public GuildData getGuildByUuid(String uuid) {
        if (uuid == null || uuid.isBlank()) return null;
        for (GuildData g : getAllGuilds()) {
            if (uuid.equals(g.uuid)) return g;
        }
        return null;
    }

    public GuildData findGuild(String query) {
        if (query == null || query.isBlank()) return null;
        String cleanQuery = TextUtil.stripColor(query).trim();
        for (GuildData g : getAllGuilds()) {
            if (g.uuid != null && g.uuid.equalsIgnoreCase(cleanQuery)) return g;
            if (g.name != null && TextUtil.stripColor(g.name).trim().equalsIgnoreCase(cleanQuery)) return g;
            if (g.owner != null && g.owner.equalsIgnoreCase(cleanQuery)) return g;
        }
        // Partial prefix fallback
        String lower = cleanQuery.toLowerCase();
        for (GuildData g : getAllGuilds()) {
            if (g.name != null && TextUtil.stripColor(g.name).trim().toLowerCase().contains(lower)) return g;
        }
        return null;
    }

    public List<GuildData> getAllGuilds() {
        try {
            List<GuildData> list = GuidManage.getGuilds();
            return list == null ? List.of() : new ArrayList<>(list);
        } catch (Throwable t) {
            return List.of();
        }
    }

    public List<GuildData> getTopGuildsByPower() {
        List<GuildData> list = getAllGuilds();
        list.sort(Comparator.comparingLong((GuildData g) -> g.stats != null ? g.stats.getPower() : 0L).reversed()
                .thenComparing(g -> TextUtil.stripColor(g.name == null ? "" : g.name), String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    public boolean isSameGuild(Player a, Player b) {
        if (a == null || b == null) return false;
        GuildData ga = getGuild(a);
        GuildData gb = getGuild(b);
        return ga != null && gb != null && ga.uuid != null && ga.uuid.equals(gb.uuid);
    }

    public boolean isOfficer(GuildData guild, Player player) {
        if (guild == null || guild.member == null || player == null) return false;
        return guild.member.isLeader(player) || guild.member.isCoLeader(player);
    }

    public List<Player> getOnlineMembers(GuildData guild) {
        List<Player> out = new ArrayList<>();
        if (guild == null || guild.member == null) return out;
        var names = guild.member.getNameMembers();
        if (names == null) return out;
        for (String name : names) {
            if (name == null) continue;
            Player p = Bukkit.getPlayerExact(name);
            if (p != null && p.isOnline()) out.add(p);
        }
        return out;
    }

    public int countOnline(GuildData guild) {
        return getOnlineMembers(guild).size();
    }

    public int getMemberCount(GuildData guild) {
        return (guild == null || guild.member == null) ? 0 : guild.member.size();
    }

    public long getPower(GuildData guild) {
        return (guild == null || guild.stats == null) ? 0L : guild.stats.getPower();
    }

    public void addPower(GuildData guild, long delta) {
        if (guild == null || guild.stats == null) return;
        long next = Math.max(0L, guild.stats.getPower() + delta);
        guild.stats.power = next;
        guild.save();
    }

    public String cleanName(GuildData guild) {
        if (guild == null || guild.name == null) return "Không rõ";
        return TextUtil.stripColor(guild.name).trim();
    }

    public void notifyGuild(GuildData guild, String message, Sound sound) {
        if (guild == null) return;
        var comp = TextUtil.comp(message);
        for (Player p : getOnlineMembers(guild)) {
            p.sendMessage(comp);
            if (sound != null) p.playSound(p.getLocation(), sound, 0.8f, 1.1f);
        }
    }

    public void giveLinhKhi(Player player, long amount) {
        if (player == null || amount <= 0) return;
        try {
            PlayerData pd = PlayerDataManage.getData(player);
            if (pd != null) pd.giveLinhKhi(amount);
        } catch (Throwable ignored) {}
    }

    public long getBaseLinhKhiHapThu(Player player) {
        if (player == null) return 1L;
        try {
            PlayerData pd = PlayerDataManage.getData(player);
            if (pd != null && pd.score != null) {
                var cg = pd.score.getCanhGioi();
                if (cg != null && cg.getLinhKhiHapThu() > 0) {
                    return cg.getLinhKhiHapThu();
                }
                long regen = pd.score.getLinhKhiHapThu();
                if (regen > 0) return regen;
            }
        } catch (Throwable ignored) {}
        return 1L;
    }

    /**
     * Fixes a TuTienCore bug where breakthrough (/dotpha) and /tutienadmin setcanhgioi do not refresh
     * ScoreMeta.max_linh_luc_regen and ScoreMeta.linh_khi_regen until relog (leaving Linh Lực stuck at 0).
     */
    public int syncOnlinePlayerStats() {
        int synced = 0;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.isOnline()) continue;
            try {
                PlayerData pd = PlayerDataManage.getData(p);
                if (pd == null || pd.score == null) continue;

                boolean changed = false;
                CanhGioiUpgrade upg = pd.score.getCanhGioiUpgrade();
                if (upg != null && pd.score.max_linh_luc_regen != upg.linhluc) {
                    pd.score.max_linh_luc_regen = upg.linhluc;
                    changed = true;
                }

                CanhGioi cg = pd.score.getCanhGioi();
                if (cg != null && cg.getLinhKhiHapThu() > 0 && pd.score.linh_khi_regen != cg.getLinhKhiHapThu()) {
                    pd.score.linh_khi_regen = cg.getLinhKhiHapThu();
                    changed = true;
                }

                LinhLucRegen llr = PremissionManage.getLinhLucRegen(p);
                if (llr != null && llr.amount > 0) {
                    if (pd.score.linh_luc_regen != llr.amount) {
                        pd.score.linh_luc_regen = llr.amount;
                        changed = true;
                    }
                } else if (pd.score.max_linh_luc_regen > 0 && pd.score.linh_luc_regen <= 0) {
                    pd.score.linh_luc_regen = 1L;
                    changed = true;
                }

                LinhKhiRegen lkr = PremissionManage.getLinhKhiRegen(p);
                if (lkr != null && lkr.tick > 0 && pd.score.linh_khi_max_tick != lkr.tick) {
                    pd.score.linh_khi_max_tick = lkr.tick;
                    changed = true;
                }

                if (changed) synced++;
            } catch (Throwable ignored) {}
        }
        return synced;
    }
}
