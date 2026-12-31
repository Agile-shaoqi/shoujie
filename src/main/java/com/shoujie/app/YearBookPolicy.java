package com.shoujie.app;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Pure yearly-report aggregation. No Android or Lang dependency so the facts can
 * be tested on the host JVM as well as reused by the custom canvas view.
 */
public final class YearBookPolicy {
    public static final int HEAT_LEVELS = 5;
    public static final int KEYWORD_EMPTY = 0;
    public static final int KEYWORD_ROOTED = 1;
    public static final int KEYWORD_FLOW = 2;
    public static final int KEYWORD_FINISH = 3;
    public static final int KEYWORD_SPROUT = 4;

    private YearBookPolicy() {
    }

    public static final class Entry {
        public final String date;
        public final long seconds;
        public final boolean completed;
        public final int hour;

        public Entry(String date, long seconds, boolean completed, int hour) {
            this.date = date;
            this.seconds = seconds;
            this.completed = completed;
            this.hour = Math.max(0, Math.min(23, hour));
        }
    }

    public static final class Recap {
        public int year;
        public long totalSeconds;
        public int totalSessions;
        public int activeDays;
        public int longestStreak;
        public int completedSessions;
        public int completionPercent;
        public long longestSessionSeconds;
        public int peakMonth = -1;
        public int peakDayOfYear = -1;
        public int peakHour = -1;
        public long[] dailySeconds = new long[365];
        public long[] hourSeconds = new long[24];
        public long[] monthSeconds = new long[12];
        public int routineWakeDays;
        public int routineSleepDays;
        public int routineWakeLongest;
        public int routineSleepLongest;
        public int keywordKind = KEYWORD_EMPTY;
        public String keyword = "等待新芽";
        public String keywordNote = "新一年的第一笔，会从这里开始。";
        public final List<Entry> entries = new ArrayList<>();

        public boolean hasData() {
            return totalSessions > 0;
        }
    }

    public static boolean isLeap(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }

    public static int daysInYear(int year) {
        return isLeap(year) ? 366 : 365;
    }

    /** 0-based day index for a yyyy-MM-dd date, or -1 when malformed. */
    public static int dayOfYear(String date) {
        if (date == null) return -1;
        String[] p = date.split("-");
        if (p.length != 3) return -1;
        try {
            int y = Integer.parseInt(p[0]);
            int m = Integer.parseInt(p[1]);
            int d = Integer.parseInt(p[2]);
            if (m < 1 || m > 12 || d < 1 || d > 31) return -1;
            Calendar c = Calendar.getInstance(Locale.ROOT);
            c.clear();
            c.set(y, m - 1, d);
            if (c.get(Calendar.YEAR) != y || c.get(Calendar.MONTH) != m - 1
                    || c.get(Calendar.DAY_OF_MONTH) != d) return -1;
            return c.get(Calendar.DAY_OF_YEAR) - 1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** 0..4; 0 means no minutes, 4 means at least two hours. */
    public static int heatLevel(long seconds) {
        if (seconds <= 0) return 0;
        if (seconds < 20 * 60L) return 1;
        if (seconds < 40 * 60L) return 2;
        if (seconds < 60 * 60L) return 3;
        return 4;
    }

    /**
     * Hours are shown as integers once the total is at least ten hours; smaller
     * totals keep one decimal so a new user's first focus still feels visible.
     */
    public static String hoursText(long seconds) {
        if (seconds <= 0) return "0";
        if (seconds < 10 * 3600L) return String.format(Locale.ROOT, "%.1f", seconds / 3600.0);
        return String.valueOf(Math.round(seconds / 3600.0));
    }

    public static Recap summarize(int year, List<Entry> source) {
        Recap r = new Recap();
        r.year = year;
        r.dailySeconds = new long[daysInYear(year)];
        if (source == null) return r;
        String prefix = year + "-";
        for (Entry e : source) {
            if (e == null || e.seconds <= 0 || e.date == null || !e.date.startsWith(prefix)) continue;
            int day = dayOfYear(e.date);
            if (day < 0 || day >= r.dailySeconds.length) continue;
            r.entries.add(e);
            r.totalSeconds += e.seconds;
            r.totalSessions++;
            r.dailySeconds[day] += e.seconds;
            r.hourSeconds[e.hour] += e.seconds;
            String[] p = e.date.split("-");
            int month;
            try {
                month = Integer.parseInt(p[1]) - 1;
            } catch (RuntimeException ex) {
                month = 0;
            }
            if (month >= 0 && month < 12) r.monthSeconds[month] += e.seconds;
            if (e.completed) r.completedSessions++;
            if (e.seconds > r.longestSessionSeconds) r.longestSessionSeconds = e.seconds;
        }
        int run = 0;
        long peakDaySeconds = 0;
        for (int i = 0; i < r.dailySeconds.length; i++) {
            long sec = r.dailySeconds[i];
            if (sec > 0) {
                r.activeDays++;
                run++;
                if (run > r.longestStreak) r.longestStreak = run;
                if (sec > peakDaySeconds) {
                    peakDaySeconds = sec;
                    r.peakDayOfYear = i;
                }
            } else {
                run = 0;
            }
        }
        long peakMonthSeconds = 0;
        for (int i = 0; i < 12; i++) {
            if (r.monthSeconds[i] > peakMonthSeconds) {
                peakMonthSeconds = r.monthSeconds[i];
                r.peakMonth = i;
            }
        }
        long peakHourSeconds = 0;
        for (int i = 0; i < 24; i++) {
            if (r.hourSeconds[i] > peakHourSeconds) {
                peakHourSeconds = r.hourSeconds[i];
                r.peakHour = i;
            }
        }
        r.completionPercent = r.totalSessions == 0 ? 0
                : Math.round(r.completedSessions * 100f / r.totalSessions);
        chooseKeyword(r);
        return r;
    }

    private static void chooseKeyword(Recap r) {
        if (r.totalSessions == 0) {
            r.keywordKind = KEYWORD_EMPTY;
            r.keyword = "等待新芽";
            r.keywordNote = "新一年的第一笔，会从这里开始。";
        } else if (r.completionPercent >= 85 && r.activeDays >= 20) {
            r.keywordKind = KEYWORD_ROOTED;
            r.keyword = "稳稳扎根";
            r.keywordNote = "你把专注过成了日常，而不是偶尔的冲刺。";
        } else if (r.longestStreak >= 7) {
            r.keywordKind = KEYWORD_FLOW;
            r.keyword = "细水长流";
            r.keywordNote = "断断续续也没关系，你总能重新坐回桌前。";
        } else if (r.completionPercent >= 80) {
            r.keywordKind = KEYWORD_FINISH;
            r.keyword = "从容收尾";
            r.keywordNote = "你答应自己的事，大多都认真走到了最后。";
        } else if (r.activeDays >= 5) {
            r.keywordKind = KEYWORD_SPROUT;
            r.keyword = "慢慢拔节";
            r.keywordNote = "每一次重新开始，都把你带回想去的地方。";
        } else {
            r.keywordKind = KEYWORD_SPROUT;
            r.keyword = "刚刚发芽";
            r.keywordNote = "每一次坐下来的片刻，都算数。";
        }
    }
}
