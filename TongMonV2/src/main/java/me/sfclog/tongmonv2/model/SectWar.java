package me.sfclog.tongmonv2.model;

import net.kyori.adventure.bossbar.BossBar;

public class SectWar {
    private final String sectAId;
    private final String sectBId;
    private int scoreA;
    private int scoreB;
    private final long startTime;
    private final long endTime;
    private final BossBar bossBar;

    public SectWar(String sectAId, String sectBId, long durationMillis, BossBar bossBar) {
        this.sectAId = sectAId;
        this.sectBId = sectBId;
        this.startTime = System.currentTimeMillis();
        this.endTime = this.startTime + durationMillis;
        this.bossBar = bossBar;
    }

    public String getSectAId() { return sectAId; }
    public String getSectBId() { return sectBId; }
    public int getScoreA() { return scoreA; }
    public int getScoreB() { return scoreB; }
    public void addScore(String sectId, int pts) {
        if (sectAId.equals(sectId)) scoreA += pts;
        else if (sectBId.equals(sectId)) scoreB += pts;
    }
    public long getStartTime() { return startTime; }
    public long getEndTime() { return endTime; }
    public BossBar getBossBar() { return bossBar; }

    public boolean involves(String sectId) {
        return sectAId.equals(sectId) || sectBId.equals(sectId);
    }

    public String getOpponent(String sectId) {
        if (sectAId.equals(sectId)) return sectBId;
        if (sectBId.equals(sectId)) return sectAId;
        return null;
    }
}
