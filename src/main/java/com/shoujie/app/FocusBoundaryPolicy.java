package com.shoujie.app;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Pure rules for the gentle boundaries around distracting apps.
 * Kept free of Android framework classes so they can be tested on the host.
 */
public final class FocusBoundaryPolicy {
    public static final int PAUSE_SECONDS_DEFAULT = 5;

    private FocusBoundaryPolicy() {
    }

    public static int normalizePauseSeconds(int seconds) {
        return seconds == 3 ? 3 : PAUSE_SECONDS_DEFAULT;
    }

    public static boolean inQuietHours(int minuteOfDay) {
        return minuteOfDay >= 22 * 60 || minuteOfDay < 7 * 60;
    }

    public static boolean shouldPause(boolean enabled, String pkg, String packagesCsv,
                                      long graceUntilMs, long nowMs, int pauseMinute,
                                      boolean respectQuietHours) {
        if (!enabled || pkg == null || pkg.isEmpty()
                || !containsPackage(packagesCsv, pkg)) {
            return false;
        }
        if (nowMs < graceUntilMs) return false;
        return !(respectQuietHours && inQuietHours(pauseMinute));
    }

    public static boolean containsPackage(String csv, String pkg) {
        if (csv == null || csv.trim().isEmpty() || pkg == null) return false;
        for (String part : csv.split(",")) {
            if (part.trim().equals(pkg)) return true;
        }
        return false;
    }

    public static int dayBit(Calendar c) {
        switch (c.get(Calendar.DAY_OF_WEEK)) {
            case Calendar.MONDAY: return 0;
            case Calendar.TUESDAY: return 1;
            case Calendar.WEDNESDAY: return 2;
            case Calendar.THURSDAY: return 3;
            case Calendar.FRIDAY: return 4;
            case Calendar.SATURDAY: return 5;
            default: return 6;
        }
    }

    /** Next occurrence of a wall-clock rule, or -1 if no day is selected. */
    public static long nextTrigger(long nowMillis, int minuteOfDay, int daysMask, TimeZone tz) {
        if (daysMask == 0) return -1L;
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(nowMillis);
        c.set(Calendar.HOUR_OF_DAY, Math.max(0, Math.min(23, minuteOfDay / 60)));
        c.set(Calendar.MINUTE, Math.max(0, Math.min(59, minuteOfDay % 60)));
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 8; i++) {
            long candidate = c.getTimeInMillis();
            if (candidate > nowMillis && ((daysMask >>> dayBit(c)) & 1) == 1) {
                return candidate;
            }
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return -1L;
    }

    public static int daysMask(int... dayBits) {
        int mask = 0;
        if (dayBits != null) {
            for (int bit : dayBits) {
                if (bit >= 0 && bit < 7) mask |= 1 << bit;
            }
        }
        return mask;
    }

    public static String maskLabel(int mask) {
        if (mask == 0) return "";
        if (mask == 127) return "每天";
        if (mask == 31) return "工作日";
        if (mask == 96) return "周末";
        String letters = "一二三四五六日";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if (((mask >> i) & 1) == 1) out.append(letters.charAt(i));
        }
        return out.toString();
    }

    /**
     * Returns null when the app is still inside its allowance; otherwise
     * OPENS or MINUTES. The third open of a 3-open allowance is still allowed.
     */
    public static String quotaReason(int minutesLimit, int opensLimit,
                                     int openedToday, long usedMs) {
        if (opensLimit > 0 && openedToday > opensLimit) return "OPENS";
        if (minutesLimit > 0 && usedMs >= minutesLimit * 60000L) return "MINUTES";
        return null;
    }

    public static int sessionExp(long seconds) {
        if (seconds < 60L) return 0;
        return Math.max(1, (int) (seconds / 300L));
    }
}
