package me.sfclog.tutiendokiep.data;

import java.util.UUID;

/**
 * Persistent player cultivation breakthrough profile stored in ProtocolBaseData ("tutiendokiep" namespace).
 */
public class DoKiepProfile {

    public String uuid;
    public int tamMa;
    public int ngoDao;
    public long daoThuongEndEpochMs;
    public long daoThuongTotalDurationSec;
    public boolean cooldownReducedThisCycle;
    public String activeProtectionId;
    public long lastMobTruMaEpochMs;
    public int totalSuccess;
    public int totalFail;

    public DoKiepProfile() {}

    public DoKiepProfile(UUID uuid) {
        this.uuid = uuid.toString();
        this.tamMa = 0;
        this.ngoDao = 0;
        this.daoThuongEndEpochMs = 0L;
        this.daoThuongTotalDurationSec = 0L;
        this.cooldownReducedThisCycle = false;
        this.activeProtectionId = null;
        this.lastMobTruMaEpochMs = 0L;
        this.totalSuccess = 0;
        this.totalFail = 0;
    }

    public long getRemainingDaoThuongMs() {
        long rem = daoThuongEndEpochMs - System.currentTimeMillis();
        return Math.max(0L, rem);
    }

    public long getRemainingDaoThuongSec() {
        long ms = getRemainingDaoThuongMs();
        return ms <= 0L ? 0L : (long) Math.ceil(ms / 1000.0);
    }

    public boolean isOnDaoThuong() {
        return getRemainingDaoThuongMs() > 0L;
    }

    public void clamp() {
        this.tamMa = Math.max(0, Math.min(100, this.tamMa));
        this.ngoDao = Math.max(0, Math.min(100, this.ngoDao));
        if (this.daoThuongEndEpochMs < 0L) this.daoThuongEndEpochMs = 0L;
        if (this.daoThuongTotalDurationSec < 0L) this.daoThuongTotalDurationSec = 0L;
        if (this.activeProtectionId != null && this.activeProtectionId.isBlank()) {
            this.activeProtectionId = null;
        }
    }
}
