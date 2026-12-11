package me.sfclog.tongmonv2.hook;

import me.sfclog.protocolscore2.api.ScoreAPI;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

public class ScoreHook {

    private boolean available;

    public boolean setup() {
        this.available = Bukkit.getPluginManager().getPlugin("ProtocolScore2") != null;
        return available;
    }

    public boolean isReady() {
        return available;
    }

    public long get(OfflinePlayer player, String scoreId) {
        if (!available || player == null) return 0L;
        try {
            return ScoreAPI.get_amount_api(player, scoreId);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public boolean has(OfflinePlayer player, String scoreId, long amount) {
        if (!available || player == null) return false;
        try {
            return ScoreAPI.has_api(player, scoreId, amount);
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean take(OfflinePlayer player, String scoreId, long amount) {
        if (!available || player == null || amount <= 0) return false;
        try {
            return ScoreAPI.buy_silent_api(player, scoreId, amount);
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean give(OfflinePlayer player, String scoreId, long amount) {
        if (!available || player == null || amount <= 0) return false;
        try {
            return ScoreAPI.give_silent_api(player, scoreId, amount);
        } catch (Throwable t) {
            return false;
        }
    }
}
