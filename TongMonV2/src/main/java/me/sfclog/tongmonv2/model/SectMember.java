package me.sfclog.tongmonv2.model;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class SectMember {
    private UUID uuid;
    private String name;
    private SectRole role;
    private long contribution;
    private double totalDonatedMoney;
    private long totalDonatedLinhThach;
    private long joinedAt;
    private String lastCheckInDate;
    private String shopDate;
    private Map<String, Integer> dailyShopCounts = new HashMap<>();

    public SectMember() {}

    public SectMember(UUID uuid, String name, SectRole role) {
        this.uuid = uuid;
        this.name = name;
        this.role = role;
        this.joinedAt = System.currentTimeMillis();
    }

    public UUID getUuid() { return uuid; }
    public void setUuid(UUID uuid) { this.uuid = uuid; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public SectRole getRole() { return role == null ? SectRole.NGOAI_MON : role; }
    public void setRole(SectRole role) { this.role = role; }
    public long getContribution() { return contribution; }
    public void setContribution(long contribution) { this.contribution = Math.max(0, contribution); }
    public void addContribution(long delta) { this.contribution = Math.max(0, this.contribution + delta); }
    public double getTotalDonatedMoney() { return totalDonatedMoney; }
    public void addDonatedMoney(double money) { this.totalDonatedMoney += money; }
    public long getTotalDonatedLinhThach() { return totalDonatedLinhThach; }
    public void addDonatedLinhThach(long lt) { this.totalDonatedLinhThach += lt; }
    public long getJoinedAt() { return joinedAt; }
    public String getLastCheckInDate() { return lastCheckInDate; }
    public void setLastCheckInDate(String lastCheckInDate) { this.lastCheckInDate = lastCheckInDate; }

    public int getDailyShopCount(String today, String itemId) {
        if (dailyShopCounts == null) dailyShopCounts = new HashMap<>();
        if (!today.equals(shopDate)) {
            shopDate = today;
            dailyShopCounts.clear();
        }
        return dailyShopCounts.getOrDefault(itemId, 0);
    }

    public void incrementDailyShopCount(String today, String itemId) {
        int current = getDailyShopCount(today, itemId);
        dailyShopCounts.put(itemId, current + 1);
    }
}
