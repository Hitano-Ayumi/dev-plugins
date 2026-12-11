package me.sfclog.tongmonv2.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class Sect {
    private String id;
    private String name;
    private String tag;
    private String description;
    private String announcement;
    private UUID leaderUuid;
    private long createdAt;

    private int level = 1;
    private long exp = 0;
    private long power = 10;

    private double bankMoney = 0.0;
    private long bankLinhThach = 0L;

    // true = protect teammates (no friendly fire)
    private boolean friendlyFireProtection = true;

    private Map<UUID, SectMember> members = new LinkedHashMap<>();
    private Map<UUID, String> joinRequests = new LinkedHashMap<>();
    private Map<String, SectRelation> relations = new HashMap<>();
    private Map<String, Integer> buffLevels = new HashMap<>();

    // Tu Linh Tran active buff
    private long arrayEndTime = 0L;
    private long arrayCooldownEnd = 0L;

    // Daily Check-in & Milestones
    private String checkInDate = "";
    private Set<UUID> checkInMembers = new HashSet<>();
    private Map<String, Set<UUID>> milestoneClaimed = new HashMap<>();

    // Daily Sect Missions
    private String missionDate = "";
    private Map<String, MissionProgress> missionProgress = new HashMap<>();

    // Shared Vault Pages (page index 1..3 -> Base64 bytes)
    private Map<Integer, String> vaultPages = new HashMap<>();

    // Audit Log (newest first)
    private List<AuditEntry> auditLogs = new ArrayList<>();

    // War stats
    private int warWins = 0;
    private int warLosses = 0;
    private long warCooldownEnd = 0L;

    public Sect() {}

    public Sect(String id, String name, String tag, UUID leaderUuid, String leaderName) {
        this.id = id;
        this.name = name;
        this.tag = tag;
        this.description = "&7Tông Môn đang trên con đường vấn đỉnh tu tiên.";
        this.announcement = "&fChào mừng các đạo hữu gia nhập Tông Môn!";
        this.leaderUuid = leaderUuid;
        this.createdAt = System.currentTimeMillis();
        this.members.put(leaderUuid, new SectMember(leaderUuid, leaderName, SectRole.TONG_CHU));
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }
    public String getDescription() { return description == null ? "" : description; }
    public void setDescription(String description) { this.description = description; }
    public String getAnnouncement() { return announcement == null ? "" : announcement; }
    public void setAnnouncement(String announcement) { this.announcement = announcement; }
    public UUID getLeaderUuid() { return leaderUuid; }
    public void setLeaderUuid(UUID leaderUuid) { this.leaderUuid = leaderUuid; }
    public long getCreatedAt() { return createdAt; }

    public int getLevel() { return Math.max(1, level); }
    public void setLevel(int level) { this.level = Math.max(1, level); }
    public long getExp() { return exp; }
    public void setExp(long exp) { this.exp = Math.max(0, exp); }
    public void addExp(long delta) { this.exp = Math.max(0, this.exp + delta); }
    public long getPower() { return power; }
    public void setPower(long power) { this.power = Math.max(0, power); }
    public void addPower(long delta) { this.power = Math.max(0, this.power + delta); }

    public double getBankMoney() { return bankMoney; }
    public void setBankMoney(double bankMoney) { this.bankMoney = Math.max(0.0, bankMoney); }
    public long getBankLinhThach() { return bankLinhThach; }
    public void setBankLinhThach(long bankLinhThach) { this.bankLinhThach = Math.max(0L, bankLinhThach); }

    public boolean isFriendlyFireProtection() { return friendlyFireProtection; }
    public void setFriendlyFireProtection(boolean friendlyFireProtection) { this.friendlyFireProtection = friendlyFireProtection; }

    public Map<UUID, SectMember> getMembers() {
        if (members == null) members = new LinkedHashMap<>();
        return members;
    }

    public SectMember getMember(UUID uuid) {
        return getMembers().get(uuid);
    }

    public Map<UUID, String> getJoinRequests() {
        if (joinRequests == null) joinRequests = new LinkedHashMap<>();
        return joinRequests;
    }

    public Map<String, SectRelation> getRelations() {
        if (relations == null) relations = new HashMap<>();
        return relations;
    }

    public SectRelation getRelation(String otherSectId) {
        if (otherSectId == null) return SectRelation.NEUTRAL;
        return getRelations().getOrDefault(otherSectId, SectRelation.NEUTRAL);
    }

    public Map<String, Integer> getBuffLevels() {
        if (buffLevels == null) buffLevels = new HashMap<>();
        return buffLevels;
    }

    public int getBuffLevel(String buffId) {
        return getBuffLevels().getOrDefault(buffId, 0);
    }

    public long getArrayEndTime() { return arrayEndTime; }
    public void setArrayEndTime(long arrayEndTime) { this.arrayEndTime = arrayEndTime; }
    public long getArrayCooldownEnd() { return arrayCooldownEnd; }
    public void setArrayCooldownEnd(long arrayCooldownEnd) { this.arrayCooldownEnd = arrayCooldownEnd; }
    public boolean isArrayActive() { return System.currentTimeMillis() < arrayEndTime; }

    public String getCheckInDate() { return checkInDate == null ? "" : checkInDate; }
    public void setCheckInDate(String checkInDate) { this.checkInDate = checkInDate; }
    public Set<UUID> getCheckInMembers() {
        if (checkInMembers == null) checkInMembers = new HashSet<>();
        return checkInMembers;
    }

    public Map<String, Set<UUID>> getMilestoneClaimed() {
        if (milestoneClaimed == null) milestoneClaimed = new HashMap<>();
        return milestoneClaimed;
    }

    public String getMissionDate() { return missionDate == null ? "" : missionDate; }
    public void setMissionDate(String missionDate) { this.missionDate = missionDate; }
    public Map<String, MissionProgress> getMissionProgress() {
        if (missionProgress == null) missionProgress = new HashMap<>();
        return missionProgress;
    }

    public Map<Integer, String> getVaultPages() {
        if (vaultPages == null) vaultPages = new HashMap<>();
        return vaultPages;
    }

    public List<AuditEntry> getAuditLogs() {
        if (auditLogs == null) auditLogs = new ArrayList<>();
        return auditLogs;
    }

    public void addAuditLog(String actor, String action, String detail, int maxEntries) {
        List<AuditEntry> list = getAuditLogs();
        list.add(0, new AuditEntry(System.currentTimeMillis(), actor, action, detail));
        while (list.size() > maxEntries) {
            list.remove(list.size() - 1);
        }
    }

    public int getWarWins() { return warWins; }
    public void setWarWins(int warWins) { this.warWins = warWins; }
    public int getWarLosses() { return warLosses; }
    public void setWarLosses(int warLosses) { this.warLosses = warLosses; }
    public long getWarCooldownEnd() { return warCooldownEnd; }
    public void setWarCooldownEnd(long warCooldownEnd) { this.warCooldownEnd = warCooldownEnd; }

    public String getLeaderName() {
        SectMember leader = getMember(leaderUuid);
        return leader != null ? leader.getName() : "Không rõ";
    }
}
