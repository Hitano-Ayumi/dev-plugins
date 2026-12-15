package me.sfclog.tutiendokiep.hook;

import me.sfclog.protocolscore2.api.ScoreAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Bridge to ProtocolScore2 currencies ("linhthach" and "candy").
 */
public class ScoreHook {

    private boolean ready;

    public boolean setup() {
        this.ready = Bukkit.getPluginManager().getPlugin("ProtocolScore2") != null;
        return ready;
    }

    public boolean isReady() {
        return ready;
    }

    public long getAmount(Player player, String scoreId) {
        if (!ready || player == null || scoreId == null) return 0L;
        try {
            return ScoreAPI.get_amount_api(player, scoreId);
        } catch (Throwable t) {
            return 0L;
        }
    }

    public boolean has(Player player, String scoreId, long amount) {
        if (amount <= 0L) return true;
        if (!ready || player == null || scoreId == null) return false;
        try {
            return ScoreAPI.has_api(player, scoreId, amount);
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean buy(Player player, String scoreId, long amount) {
        if (amount <= 0L) return true;
        if (!ready || player == null || scoreId == null) return false;
        try {
            return ScoreAPI.buy_api(player, scoreId, amount);
        } catch (Throwable t) {
            return false;
        }
    }
}
