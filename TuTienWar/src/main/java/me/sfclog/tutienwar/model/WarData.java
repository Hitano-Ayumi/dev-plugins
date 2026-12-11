package me.sfclog.tutienwar.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WarData {

    public static class GuildRecord {
        public int wins;
        public int losses;
        public int totalKills;
    }

    public static class HistoryEntry {
        public long timestamp;
        public String mode;
        public String winnerGuild;
        public String summary;
        public String mvpPlayer;
        public int mvpKills;

        public HistoryEntry() {}

        public HistoryEntry(long timestamp, String mode, String winnerGuild, String summary, String mvpPlayer, int mvpKills) {
            this.timestamp = timestamp;
            this.mode = mode;
            this.winnerGuild = winnerGuild;
            this.summary = summary;
            this.mvpPlayer = mvpPlayer;
            this.mvpKills = mvpKills;
        }
    }

    public String overlordGuildUuid = "";
    public String overlordGuildName = "";
    public long overlordExpiresAt = 0L;

    // guildUuid -> stats
    public Map<String, GuildRecord> guildStats = new HashMap<>();
    // playerName -> total war kills
    public Map<String, Integer> killerLeaderboard = new HashMap<>();
    // newest first (max 30)
    public List<HistoryEntry> history = new ArrayList<>();

    public GuildRecord getRecord(String guildUuid) {
        if (guildStats == null) guildStats = new HashMap<>();
        return guildStats.computeIfAbsent(guildUuid, k -> new GuildRecord());
    }

    public void addHistory(HistoryEntry entry) {
        if (history == null) history = new ArrayList<>();
        history.add(0, entry);
        while (history.size() > 30) history.remove(history.size() - 1);
    }

    public boolean isOverlordActive() {
        return overlordGuildUuid != null && !overlordGuildUuid.isEmpty() && System.currentTimeMillis() < overlordExpiresAt;
    }
}
