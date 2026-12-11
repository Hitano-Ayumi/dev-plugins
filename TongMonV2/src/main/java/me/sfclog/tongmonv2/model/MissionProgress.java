package me.sfclog.tongmonv2.model;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class MissionProgress {
    private long progress;
    private boolean completed;
    private Set<UUID> participants = new HashSet<>();
    private Set<UUID> claimedBy = new HashSet<>();

    public MissionProgress() {}

    public long getProgress() { return progress; }
    public void setProgress(long progress) { this.progress = progress; }
    public boolean isCompleted() { return completed; }
    public void setCompleted(boolean completed) { this.completed = completed; }

    public Set<UUID> getParticipants() {
        if (participants == null) participants = new HashSet<>();
        return participants;
    }

    public Set<UUID> getClaimedBy() {
        if (claimedBy == null) claimedBy = new HashSet<>();
        return claimedBy;
    }
}
