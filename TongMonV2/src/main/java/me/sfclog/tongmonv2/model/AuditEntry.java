package me.sfclog.tongmonv2.model;

public class AuditEntry {
    private long timestamp;
    private String actor;
    private String action;
    private String detail;

    public AuditEntry() {}

    public AuditEntry(long timestamp, String actor, String action, String detail) {
        this.timestamp = timestamp;
        this.actor = actor;
        this.action = action;
        this.detail = detail;
    }

    public long getTimestamp() { return timestamp; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public String getDetail() { return detail; }
}
