package com.shoujie.app;

import android.content.Context;

/**
 * User-controlled gentle companionship. Essential focus/lock alarms are never muted:
 * gentle mode only stops cycling speech bubbles and keeps end notifications factual.
 */
public final class QuietMode {
    private static final String PREFS = "shoujie_quiet";
    private static final String KEY = "gentle";

    private QuietMode() {}

    public static boolean gentle(Context c) {
        return c != null && c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false);
    }

    public static void setGentle(Context c, boolean on) {
        if (c == null) return;
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply();
    }

    /** Factual summary when gentle; otherwise prefer the sheep's short letter if available. */
    public static String endNotificationText(boolean gentle, String factual, String letter) {
        if (gentle || letter == null || letter.trim().isEmpty()) return factual == null ? "" : factual;
        return letter;
    }

    public static boolean shouldCycleBubbles(boolean gentle) {
        return !gentle;
    }
}
