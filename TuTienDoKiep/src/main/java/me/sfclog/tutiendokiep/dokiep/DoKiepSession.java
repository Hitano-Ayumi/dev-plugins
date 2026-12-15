package me.sfclog.tutiendokiep.dokiep;

import me.sfclog.tutiencore.tutien.canhgioi.CanhGioi;
import org.bukkit.Location;
import org.bukkit.scheduler.BukkitTask;

import java.util.UUID;

/**
 * Active lightning breakthrough session for one player.
 */
public class DoKiepSession {

    public final UUID playerUuid;
    public final Location anchorLocation;
    public final int fromRealmWeight;
    public final String fromRealmName;
    public final CanhGioi targetRealm;
    public final RateCalculator.RateBreakdown rateBreakdown;
    public final int totalSeconds;
    public int elapsedSeconds;
    public boolean seatedByPlugin;
    public boolean finished;
    public BukkitTask task;

    public DoKiepSession(UUID playerUuid, Location anchorLocation,
                         int fromRealmWeight, String fromRealmName,
                         CanhGioi targetRealm, RateCalculator.RateBreakdown rateBreakdown,
                         int totalSeconds) {
        this.playerUuid = playerUuid;
        this.anchorLocation = anchorLocation.clone();
        this.fromRealmWeight = fromRealmWeight;
        this.fromRealmName = fromRealmName;
        this.targetRealm = targetRealm;
        this.rateBreakdown = rateBreakdown;
        this.totalSeconds = totalSeconds;
        this.elapsedSeconds = 0;
        this.seatedByPlugin = false;
        this.finished = false;
    }

    public void cancelTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
