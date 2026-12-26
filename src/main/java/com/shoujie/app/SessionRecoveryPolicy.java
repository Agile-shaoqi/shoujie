package com.shoujie.app;

/** Pure decision table for restoring focus timers after reboot, upgrade or clock changes. */
public final class SessionRecoveryPolicy {
    public static final int NONE = 0;
    public static final int END_NOW = 1;
    public static final int SCHEDULE_END = 2;
    public static final int PAUSED = 3;

    private SessionRecoveryPolicy() {}

    public static int decide(String status, long plannedEnd, long now) {
        if (LockManager.STATUS_ACTIVE.equals(status)) {
            if (plannedEnd <= 0L) return NONE;
            return now >= plannedEnd ? END_NOW : SCHEDULE_END;
        }
        if (LockManager.STATUS_PAUSED.equals(status)) return PAUSED;
        return NONE;
    }
}
