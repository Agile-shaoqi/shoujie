package com.shoujie.app;

/** Small pure pacing rules so idle screens/services do not wake every second. */
public final class PowerPolicy {
    private PowerPolicy() {}

    /** MainActivity is resumed: only a live focus session or the Me status card needs fast polls. */
    public static long liveTickerDelayMs(int tab, boolean activeFocusSession) {
        if (tab == 0) return activeFocusSession ? 1000L : 5000L;
        if (tab == 4) return 2000L;
        return 5000L;
    }

    /** Accessibility fallback polling: use 2s only when the lock is actually relevant. */
    public static long accessibilityTickDelayMs(boolean activeLockSession, boolean overlayShowing) {
        return activeLockSession || overlayShowing ? 2000L : 5000L;
    }
}
