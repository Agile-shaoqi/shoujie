package com.shoujie.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Two small daily check-ins kept apart from the task checklist so existing
 * streak calculations and totals are untouched. Times are local wall-clock
 * epoch millis; only the date of the mark is used for streaks.
 */
public final class RoutineCheckins {
    public static final String WAKE = "wake";
    public static final String SLEEP = "sleep";
    private static final String PREFIX = "routine_";

    private RoutineCheckins() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("shoujie", Context.MODE_PRIVATE);
    }

    public static String key(String kind, String date) {
        return PREFIX + kind + "_" + date;
    }

    public static long time(Context c, String kind, String date) {
        if (c == null || date == null) return 0L;
        try {
            return prefs(c).getLong(key(kind, date), 0L);
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    public static long mark(Context c, String kind, String date) {
        return mark(c, kind, date, System.currentTimeMillis());
    }

    public static long mark(Context c, String kind, String date, long when) {
        if (c == null || date == null || when <= 0L) return 0L;
        prefs(c).edit().putLong(key(kind, date), when).apply();
        return when;
    }

    public static void clear(Context c, String kind, String date) {
        if (c == null || date == null) return;
        prefs(c).edit().remove(key(kind, date)).apply();
    }

    public static Set<String> markedDates(Context c, String kind, int year) {
        Set<String> out = new TreeSet<>();
        if (c == null) return out;
        String prefix = PREFIX + kind + "_" + year + "-";
        try {
            String yearPrefix = year + "-";
            for (String k : prefs(c).getAll().keySet()) {
                if (k == null || !k.startsWith(prefix)) continue;
                String date = k.substring(PREFIX.length() + kind.length() + 1);
                if (date.startsWith(yearPrefix) && YearBookPolicy.dayOfYear(date) >= 0) out.add(date);
            }
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    public static int countYear(Context c, String kind, int year) {
        return markedDates(c, kind, year).size();
    }

    public static int countInLastDays(Context c, String kind, String today, int days) {
        if (today == null) return 0;
        Set<String> marked = markedDates(c, kind, parseYear(today));
        int n = 0;
        String d = today;
        for (int i = 0; i < Math.max(1, days); i++) {
            if (marked.contains(d)) n++;
            d = Util.shiftDate(d, -1);
        }
        return n;
    }

    private static int parseYear(String date) {
        try {
            return Integer.parseInt(date.substring(0, 4));
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Consecutive marked days ending today, or yesterday if today is still open. */
    public static int streak(Set<String> dates, String today) {
        if (dates == null || today == null || dates.isEmpty()) return 0;
        String d = dates.contains(today) ? today : Util.shiftDate(today, -1);
        int n = 0;
        while (dates.contains(d)) {
            n++;
            d = Util.shiftDate(d, -1);
            if (n > 10000) break;
        }
        return n;
    }

    public static int currentStreak(Context c, String kind, String today) {
        if (today == null) return 0;
        return streak(markedDates(c, kind, parseYear(today)), today);
    }

    public static int longestStreakInYear(Set<String> dates, int year) {
        if (dates == null || dates.isEmpty()) return 0;
        String end = String.format(Locale.ROOT, "%04d-12-31", year);
        String d = String.format(Locale.ROOT, "%04d-01-01", year);
        int best = 0;
        int run = 0;
        while (d.compareTo(end) <= 0) {
            if (dates.contains(d)) {
                run++;
                if (run > best) best = run;
            } else {
                run = 0;
            }
            d = Util.shiftDate(d, 1);
        }
        return best;
    }

    public static String formatTime(long epochMillis) {
        if (epochMillis <= 0L) return "";
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(epochMillis));
    }
}
