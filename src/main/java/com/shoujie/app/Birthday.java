package com.shoujie.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.List;

/** "我的"生日设置：月/日必填，年份可选；保存后自动生成每年重复的未来倒计时事件。 */
public final class Birthday {
    private static final String PREF = "shoujie";
    private static final String K_MONTH = "birthday_month";
    private static final String K_DAY = "birthday_day";
    private static final String K_YEAR = "birthday_year";
    private static final String PREF_EVENT_ID = "birthday_event_id";

    private Birthday() {
    }

    public static int month(Context c) {
        int v = prefs(c).getInt(K_MONTH, 0);
        return v >= 1 && v <= 12 ? v : 0;
    }

    public static int day(Context c) {
        int m = month(c);
        int v = prefs(c).getInt(K_DAY, 0);
        if (m == 0 || v < 1 || v > 31) return 0;
        return v;
    }

    public static int year(Context c) {
        int v = prefs(c).getInt(K_YEAR, 0);
        return v > 0 ? v : 0;
    }

    public static boolean has(Context c) {
        return month(c) > 0 && day(c) > 0;
    }

    public static boolean isToday(Context c) {
        if (!has(c)) return false;
        Calendar now = Calendar.getInstance();
        return now.get(Calendar.MONTH) + 1 == month(c)
                && now.get(Calendar.DAY_OF_MONTH) == day(c);
    }

    public static boolean isValid(int month, int day, int year) {
        if (month < 1 || month > 12 || day < 1 || day > 31) return false;
        Calendar c = Calendar.getInstance();
        c.clear();
        int checkYear = year > 0 ? year : 2024; // leap year for validating 2/29 when year is unknown
        c.set(checkYear, month - 1, 1);
        return day <= c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    public static void set(Context c, int month, int day, int year) {
        if (!isValid(month, day, year)) return;
        if (year < 0 || year > Calendar.getInstance().get(Calendar.YEAR)) year = 0;
        prefs(c).edit()
                .putInt(K_MONTH, month)
                .putInt(K_DAY, day)
                .putInt(K_YEAR, year)
                .apply();
        Festival.invalidateCache();
        ensureFutureEvent(c);
    }

    /**
     * Ensure a yearly birthday countdown event exists. A same-month/day birthday event
     * already present in Future is treated as the duplicate guard.
     */
    public static long ensureFutureEvent(Context c) {
        if (!has(c)) return 0;
        Db db = Db.get(c);
        int m = month(c), d = day(c);
        List<Db.FutureEvent> events = db.futureEvents();
        for (Db.FutureEvent e : events) {
            if (e == null || e.archived) continue;
            if (!FutureCalc.CAT_BIRTHDAY.equals(e.category)) continue;
            try {
                Calendar cal = Util.parseDate(e.date);
                if (cal.get(Calendar.MONTH) + 1 == m
                        && cal.get(Calendar.DAY_OF_MONTH) == d) {
                    return e.id;
                }
            } catch (Exception ignored) {
            }
        }
        int y = year(c);
        if (y <= 0) {
            y = Calendar.getInstance().get(Calendar.YEAR);
            if (m == 2 && d == 29) {
                while (y > 2000 && !isLeap(y)) y--;
            }
        }
        Db.FutureEvent e = new Db.FutureEvent();
        e.title = Lang.t("我的生日");
        e.note = Lang.t("来自“我的”生日设置");
        e.date = String.format(java.util.Locale.CHINA, "%04d-%02d-%02d", y, m, d);
        e.repeatRule = FutureCalc.REPEAT_YEARLY;
        e.category = FutureCalc.CAT_BIRTHDAY;
        e.birthNoYear = year(c) <= 0;
        e.pinned = false;
        e.featured = false;
        e.createdAt = System.currentTimeMillis();
        long id = db.saveFutureEvent(e);
        prefs(c).edit().putLong(PREF_EVENT_ID, id).apply();
        FutureReminders.rescheduleAll(c);
        WidgetSupport.updateAll(c);
        return id;
    }

    public static long autoEventId(Context c) {
        return prefs(c).getLong(PREF_EVENT_ID, 0L);
    }

    private static boolean isLeap(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
}
