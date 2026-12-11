package me.sfclog.tongmonv2.model;

public enum SectRole {
    TONG_CHU(5, "Tông Chủ", "&#FFD700[Tông Chủ]"),
    PHO_TONG_CHU(4, "Phó Tông Chủ", "&#FFA500[Phó Tông Chủ]"),
    TRUONG_LAO(3, "Trưởng Lão", "&#C9BAFF[Trưởng Lão]"),
    NOI_MON(2, "Đệ Tử Nội Môn", "&#48FB6A[Nội Môn]"),
    NGOAI_MON(1, "Đệ Tử Ngoại Môn", "&#D9D5E8[Ngoại Môn]");

    private final int weight;
    private final String displayName;
    private final String prefix;

    SectRole(int weight, String displayName, String prefix) {
        this.weight = weight;
        this.displayName = displayName;
        this.prefix = prefix;
    }

    public int getWeight() { return weight; }
    public String getDisplayName() { return displayName; }
    public String getPrefix() { return prefix; }

    public boolean isAtLeast(SectRole other) {
        return this.weight >= other.weight;
    }

    public boolean canInvite() { return weight >= TRUONG_LAO.weight; }
    public boolean canAcceptRequest() { return weight >= TRUONG_LAO.weight; }
    public boolean canKick(SectRole target) { return weight >= TRUONG_LAO.weight && this.weight > target.weight; }
    public boolean canManageRoles() { return weight >= PHO_TONG_CHU.weight; }
    public boolean canWithdrawBank() { return weight >= PHO_TONG_CHU.weight; }
    public boolean canUpgradeSect() { return weight >= PHO_TONG_CHU.weight; }
    public boolean canUpgradeBuff() { return weight >= PHO_TONG_CHU.weight; }
    public boolean canStartArray() { return weight >= PHO_TONG_CHU.weight; }
    public boolean canDepositVault() { return weight >= NOI_MON.weight; }
    public boolean canWithdrawVault() { return weight >= TRUONG_LAO.weight; }
    public boolean canManageDiplomacy() { return weight >= PHO_TONG_CHU.weight; }
    public boolean canTogglePvp() { return weight >= PHO_TONG_CHU.weight; }
    public boolean canEditInfo() { return weight >= PHO_TONG_CHU.weight; }
    public boolean canDisband() { return this == TONG_CHU; }

    public SectRole promoteNext() {
        return switch (this) {
            case NGOAI_MON -> NOI_MON;
            case NOI_MON -> TRUONG_LAO;
            case TRUONG_LAO -> PHO_TONG_CHU;
            default -> this;
        };
    }

    public SectRole demotePrev() {
        return switch (this) {
            case PHO_TONG_CHU -> TRUONG_LAO;
            case TRUONG_LAO -> NOI_MON;
            case NOI_MON -> NGOAI_MON;
            default -> this;
        };
    }

    public static SectRole parse(String raw, SectRole fallback) {
        if (raw == null) return fallback;
        try {
            return SectRole.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
