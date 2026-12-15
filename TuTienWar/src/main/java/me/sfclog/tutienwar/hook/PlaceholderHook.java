package me.sfclog.tutienwar.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.sfclog.tutiencore.guild.GuildData;
import me.sfclog.tutienwar.Main;
import me.sfclog.tutienwar.manager.LinhMachManager;
import me.sfclog.tutienwar.manager.WarEventManager;
import me.sfclog.tutienwar.model.WarData;
import me.sfclog.tutienwar.util.TextUtil;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class PlaceholderHook extends PlaceholderExpansion {

    private final Main plugin;

    public PlaceholderHook(Main plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() { return "tmwar"; }

    @Override
    public @NotNull String getAuthor() { return "SMP-Dev"; }

    @Override
    public @NotNull String getVersion() { return plugin.getPluginMeta().getVersion(); }

    @Override
    public boolean persist() { return true; }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        String key = params.toLowerCase();
        WarEventManager wm = plugin.getWarManager();
        WarData data = plugin.getWarData();
        WarEventManager.ServerEvent ev = wm.getActiveEvent();
        LinhMachManager.Session lm = plugin.getLinhMachManager().getActiveSession();

        if (key.equals("status")) {
            return (ev != null || lm != null) ? "Đang diễn ra" : "Chưa bắt đầu";
        }
        if (key.equals("active_mode")) {
            if (ev != null) {
                return ev.mode == WarEventManager.ServerEventMode.CAPTURE ? "Chiếm Linh Mạch" : "Loạn Chiến Tông Môn";
            }
            if (lm != null) return "Linh Mạch Giáng Thế";
            return "Không có";
        }
        if (key.equals("time_left")) {
            if (ev != null) return TextUtil.formatDuration(Math.max(0L, (ev.endTime - System.currentTimeMillis()) / 1000L));
            if (lm != null) return TextUtil.formatDuration(Math.max(0L, (lm.endTime - System.currentTimeMillis()) / 1000L));
            return "0s";
        }

        // ==================== LINH MACH PLACEHOLDERS ====================
        if (key.equals("linhmach_active")) return lm != null ? "true" : "false";
        if (key.equals("linhmach_spot")) return (lm != null && lm.currentSpot != null) ? lm.currentSpot.displayName : "Chưa mở";
        if (key.equals("linhmach_coords")) return (lm != null && lm.currentSpot != null) ? lm.currentSpot.coordsText() : "---";
        if (key.equals("linhmach_quality")) return (lm != null && lm.currentQuality != null) ? lm.currentQuality.displayName : "---";
        if (key.equals("linhmach_wave")) return lm != null ? (lm.currentWave + "/" + lm.totalWaves) : "0/0";
        if (key.equals("linhmach_time")) return lm != null ? TextUtil.formatDuration(Math.max(0L, (lm.endTime - System.currentTimeMillis()) / 1000L)) : "0s";
        if (key.equals("linhmach_shift_time")) return lm != null ? TextUtil.formatDuration(Math.max(0L, (lm.waveEndTime - System.currentTimeMillis()) / 1000L)) : "0s";
        if (key.equals("linhmach_contested")) return lm != null ? (lm.contested ? "Đang tranh chấp" : "Ổn định") : "---";
        if (key.equals("linhmach_sitters")) return lm != null ? String.valueOf(lm.activeSitters) : "0";
        if (key.equals("linhmach_efficiency")) return lm != null ? (Math.round(lm.currentEfficiency * 100.0) + "%") : "0%";
        if (key.equals("overlord_sect")) {
            return data.isOverlordActive() ? data.overlordGuildName : "Chưa có Bá Chủ";
        }
        if (key.equals("overlord_time")) {
            return data.isOverlordActive()
                    ? TextUtil.formatDuration(Math.max(0L, (data.overlordExpiresAt - System.currentTimeMillis()) / 1000L))
                    : "0s";
        }

        // ==================== LIVE RUNNING EVENT PLACEHOLDERS (FOR GHOLO) ====================
        if (key.equals("event_holder")) {
            if (ev == null) return "Chưa mở";
            if (ev.mode != WarEventManager.ServerEventMode.CAPTURE) return "Loạn Chiến";
            if ("CONTESTED".equals(ev.holdingGuildUuid)) return "Đang tranh chấp";
            if (ev.holdingGuildUuid == null || ev.holdingGuildUuid.isEmpty()) return "Trống";
            GuildData holder = plugin.getTuTienBridge().getGuildByUuid(ev.holdingGuildUuid);
            return holder != null ? plugin.getTuTienBridge().cleanName(holder) : "Trống";
        }
        if (key.equals("event_hold_time")) {
            if (ev == null || ev.mode != WarEventManager.ServerEventMode.CAPTURE) return "0s";
            int instantCap = plugin.getConfig().getInt("Capture.InstantCaptureSeconds", 180);
            return instantCap > 0 ? (ev.consecutiveHoldSeconds + "/" + instantCap + "s") : (ev.consecutiveHoldSeconds + "s");
        }
        if (key.equals("event_mvp_name") || key.equals("event_mvp_kills")) {
            if (ev == null || ev.playerKills.isEmpty()) {
                return key.equals("event_mvp_name") ? "---" : "0";
            }
            String bestName = "---";
            int bestKills = 0;
            for (Map.Entry<String, Integer> entry : ev.playerKills.entrySet()) {
                if (entry.getValue() > bestKills) {
                    bestKills = entry.getValue();
                    bestName = entry.getKey();
                }
            }
            return key.equals("event_mvp_name") ? bestName : String.valueOf(bestKills);
        }
        // Live event Top 1..10: event_top_guild_<N>, event_top_score_<N>, event_top_line_<N>
        if (key.startsWith("event_top_guild_") || key.startsWith("event_top_score_") || key.startsWith("event_top_line_")) {
            try {
                int idx = Integer.parseInt(key.substring(key.lastIndexOf('_') + 1)) - 1;
                if (ev == null || ev.guildScores.isEmpty() || idx < 0) {
                    if (key.startsWith("event_top_score_")) return "0";
                    return "---";
                }
                List<Map.Entry<String, Integer>> ranked = new ArrayList<>(ev.guildScores.entrySet());
                ranked.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
                if (idx >= ranked.size()) {
                    if (key.startsWith("event_top_score_")) return "0";
                    return "---";
                }
                Map.Entry<String, Integer> row = ranked.get(idx);
                GuildData g = plugin.getTuTienBridge().getGuildByUuid(row.getKey());
                String gName = g != null ? plugin.getTuTienBridge().cleanName(g) : "---";
                int score = row.getValue();
                if (key.startsWith("event_top_guild_")) return gName;
                if (key.startsWith("event_top_score_")) return String.valueOf(score);
                return gName + " (" + score + "đ)";
            } catch (NumberFormatException ignored) {
                return "";
            }
        }

        // ==================== ALL-TIME LEADERBOARDS ====================
        // Top guild by TuTienCore power: top_guild_name_1..10, top_guild_power_1..10
        if (key.startsWith("top_guild_name_") || key.startsWith("top_guild_power_")) {
            boolean isName = key.startsWith("top_guild_name_");
            try {
                int idx = Integer.parseInt(key.substring(key.lastIndexOf('_') + 1)) - 1;
                List<GuildData> top = plugin.getTuTienBridge().getTopGuildsByPower();
                if (idx < 0 || idx >= top.size()) return "---";
                GuildData g = top.get(idx);
                return isName ? plugin.getTuTienBridge().cleanName(g) : TextUtil.formatLong(plugin.getTuTienBridge().getPower(g));
            } catch (NumberFormatException ignored) { return ""; }
        }

        // Top killer: top_killer_name_1..10, top_killer_kills_1..10
        if (key.startsWith("top_killer_name_") || key.startsWith("top_killer_kills_")) {
            boolean isName = key.startsWith("top_killer_name_");
            try {
                int idx = Integer.parseInt(key.substring(key.lastIndexOf('_') + 1)) - 1;
                List<Map.Entry<String, Integer>> list = new ArrayList<>(data.killerLeaderboard.entrySet());
                list.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
                if (idx < 0 || idx >= list.size()) return "---";
                return isName ? list.get(idx).getKey() : String.valueOf(list.get(idx).getValue());
            } catch (NumberFormatException ignored) { return ""; }
        }

        if (player == null) return "";
        if (key.equals("player_kills")) {
            return String.valueOf(data.killerLeaderboard.getOrDefault(player.getName(), 0));
        }

        GuildData g = player.isOnline() ? plugin.getTuTienBridge().getGuild(player.getPlayer()) : null;
        if (g == null) {
            return switch (key) {
                case "guild_power", "guild_wins", "guild_losses", "guild_event_score" -> "0";
                case "guild_event_rank" -> "---";
                default -> "";
            };
        }
        if (key.equals("guild_event_score")) {
            return ev != null ? String.valueOf(ev.guildScores.getOrDefault(g.uuid, 0)) : "0";
        }
        if (key.equals("guild_event_rank")) {
            if (ev == null || !ev.guildScores.containsKey(g.uuid)) return "---";
            List<Map.Entry<String, Integer>> ranked = new ArrayList<>(ev.guildScores.entrySet());
            ranked.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
            for (int i = 0; i < ranked.size(); i++) {
                if (ranked.get(i).getKey().equals(g.uuid)) return "#" + (i + 1);
            }
            return "---";
        }

        WarData.GuildRecord rec = data.getRecord(g.uuid);
        return switch (key) {
            case "guild_power" -> TextUtil.formatLong(plugin.getTuTienBridge().getPower(g));
            case "guild_wins" -> String.valueOf(rec.wins);
            case "guild_losses" -> String.valueOf(rec.losses);
            default -> "";
        };
    }
}
