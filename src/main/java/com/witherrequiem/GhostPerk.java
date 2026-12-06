package com.witherrequiem;

public enum GhostPerk {
    DEAD_HARD("dead_hard", 300, "witherrequiem.deadHardReadyAt"),
    POSSESSION("possession", 600, "witherrequiem.possessionReadyAt"),
    DECOY("decoy", 600, "witherrequiem.decoyReadyAt"),
    NEURALIZED("neuralized", 180, "witherrequiem.neuralizedReadyAt");

    public final String id, timerKey;
    public final int cooldown;
    GhostPerk(String id, int seconds, String timerKey) {
        this.id = id;
        this.cooldown = seconds;
        this.timerKey = timerKey;
    }
}
