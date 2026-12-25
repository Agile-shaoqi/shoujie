package com.shoujie.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.List;

/** Automatic pixel festival skins: fixed, lunar, and birthday rules. */
public final class Festival {
    public static final String PREFIX = "festival:";
    public static final String[] THEME_KEYS = {
            "christmas", "halloween", "newyear", "spring", "midautumn",
            "dragonboat", "qixi", "nationalday", "birthday"
    };
    public static final String[] THEME_NAMES = {
            "圣诞", "万圣", "元旦", "春节", "中秋", "端午", "七夕", "国庆", "生日"
    };
    private static final String PREF = "shoujie";
    private static final String K_AUTO = "festival_auto";
    private static final String K_MANUAL_DATE = "festival_manual_bg_date";

    // Lunar festivals, 2026..2035. Generated from the Chinese lunar calendar.
    private static final String[] SPRING = {
            "2026-02-17", "2027-02-06", "2028-01-26", "2029-02-13", "2030-02-03",
            "2031-01-23", "2032-02-11", "2033-01-31", "2034-02-19", "2035-02-08"
    };
    private static final String[] DRAGON = {
            "2026-06-19", "2027-06-09", "2028-05-28", "2029-06-16", "2030-06-05",
            "2031-06-24", "2032-06-12", "2033-06-01", "2034-06-20", "2035-06-10"
    };
    private static final String[] QIXI = {
            "2026-08-19", "2027-08-08", "2028-08-26", "2029-08-16", "2030-08-05",
            "2031-08-24", "2032-08-12", "2033-08-01", "2034-08-20", "2035-08-10"
    };
    private static final String[] MIDAUTUMN = {
            "2026-09-25", "2027-09-15", "2028-10-03", "2029-09-22", "2030-09-12",
            "2031-10-01", "2032-09-19", "2033-09-08", "2034-09-27", "2035-09-16"
    };

    private static String cachedToday;
    private static String cachedTheme;

    private Festival() {
    }

    public static boolean autoEnabled(Context c) {
        return prefs(c).getBoolean(K_AUTO, true);
    }

    public static void setAutoEnabled(Context c, boolean on) {
        boolean was = autoEnabled(c);
        SharedPreferences.Editor editor = prefs(c).edit().putBoolean(K_AUTO, on);
        // Re-enabling is an explicit request to show today's festival again.
        if (on && !was) editor.putString(K_MANUAL_DATE, "");
        editor.apply();
        WidgetSupport.updateAll(c);
    }

    /** Any manual background selection wins for the rest of that day. */
    public static void markManualBackground(Context c) {
        prefs(c).edit().putString(K_MANUAL_DATE, Util.today()).apply();
    }

    public static boolean manualOverrideToday(Context c) {
        return Util.today().equals(prefs(c).getString(K_MANUAL_DATE, ""));
    }

    public static String activeTheme(Context c) {
        if (!autoEnabled(c) || manualOverrideToday(c)) return null;
        return todayTheme(c);
    }

    public static String todayTheme(Context c) {
        String today = Util.today();
        if (today.equals(cachedToday)) return cachedTheme;
        String theme = themeForDate(c, today);
        cachedToday = today;
        cachedTheme = theme;
        return theme;
    }

    public static void invalidateCache() {
        cachedToday = null;
        cachedTheme = null;
    }

    public static String themeForDate(Context c, String date) {
        if (c == null || date == null || date.length() < 10) return null;
        int month;
        int day;
        try {
            month = Integer.parseInt(date.substring(5, 7));
            day = Integer.parseInt(date.substring(8, 10));
        } catch (Exception e) {
            return null;
        }
        if (Birthday.has(c) && Birthday.month(c) == month && Birthday.day(c) == day) {
            return "birthday";
        }
        if (hasBirthdayEvent(c, date)) return "birthday";
        String lunar = lunarTheme(date);
        if (lunar != null) return lunar;
        if (month == 1 && day == 1) return "newyear";
        if (month == 10 && day == 1) return "nationalday";
        if (month == 10 && day == 31) return "halloween";
        if (month == 12 && day == 25) return "christmas";
        String solarTerm = SolarTerms.themeForDate(date);
        if (solarTerm != null) return solarTerm;
        return null;
    }

    private static boolean hasBirthdayEvent(Context c, String date) {
        List<Db.FutureEvent> events = Db.get(c).futureEvents();
        for (Db.FutureEvent e : events) {
            if (e == null || e.archived) continue;
            if (!FutureCalc.CAT_BIRTHDAY.equals(e.category)) continue;
            if (FutureCalc.occursOnDate(e, date)) return true;
        }
        return false;
    }

    private static String lunarTheme(String date) {
        int year;
        try {
            year = Integer.parseInt(date.substring(0, 4));
        } catch (Exception e) {
            return null;
        }
        int i = year - 2026;
        if (i < 0 || i >= SPRING.length) return null;
        if (date.equals(SPRING[i])) return "spring";
        if (date.equals(DRAGON[i])) return "dragonboat";
        if (date.equals(QIXI[i])) return "qixi";
        if (date.equals(MIDAUTUMN[i])) return "midautumn";
        return null;
    }

    public static String effectiveKey(Context c, String theme) {
        if (theme == null) return null;
        return PREFIX + theme + ":" + (Skin.isDarkMode(c) ? "dark" : "bright");
    }

    public static boolean isFestivalKey(String key) {
        return key != null && key.startsWith(PREFIX);
    }

    public static String themeOfKey(String key) {
        if (!isFestivalKey(key)) return null;
        String rest = key.substring(PREFIX.length());
        int colon = rest.indexOf(':');
        return colon >= 0 ? rest.substring(0, colon) : rest;
    }

    public static String title(Context c, String theme) {
        int idx = indexOfTheme(theme);
        if (idx >= 0) return Lang.t(THEME_NAMES[idx]);
        int term = SolarTerms.indexOfKey(theme);
        if (term >= 0) return Lang.t(SolarTerms.NAMES[term]);
        return Lang.t("节日像素");
    }

    public static String titleForKey(Context c, String key) {
        return title(c, themeOfKey(key));
    }

    public static int indexOfTheme(String theme) {
        if (theme == null) return -1;
        for (int i = 0; i < THEME_KEYS.length; i++) {
            if (THEME_KEYS[i].equals(theme)) return i;
        }
        return -1;
    }

    /** True for the nine festival themes and the 24 solar-term themes. */
    public static boolean isKnownTheme(String theme) {
        return indexOfTheme(theme) >= 0 || SolarTerms.isSolarTermTheme(theme);
    }

    /** Legacy pixel festival background. */
    public static int backgroundRes(String key) {
        String theme = themeOfKey(key);
        if (theme == null) return 0;
        boolean dark = key.endsWith(":dark");
        switch (theme) {
            case "christmas":
                return dark ? R.drawable.festival_christmas_dark : R.drawable.festival_christmas_bright;
            case "halloween":
                return dark ? R.drawable.festival_halloween_dark : R.drawable.festival_halloween_bright;
            case "newyear":
                return dark ? R.drawable.festival_newyear_dark : R.drawable.festival_newyear_bright;
            case "spring":
                return dark ? R.drawable.festival_spring_dark : R.drawable.festival_spring_bright;
            case "midautumn":
                return dark ? R.drawable.festival_midautumn_dark : R.drawable.festival_midautumn_bright;
            case "dragonboat":
                return dark ? R.drawable.festival_dragonboat_dark : R.drawable.festival_dragonboat_bright;
            case "qixi":
                return dark ? R.drawable.festival_qixi_dark : R.drawable.festival_qixi_bright;
            case "nationalday":
                return dark ? R.drawable.festival_nationalday_dark : R.drawable.festival_nationalday_bright;
            case "birthday":
                return dark ? R.drawable.festival_birthday_dark : R.drawable.festival_birthday_bright;
            default:
                int termRes = SolarTerms.backgroundRes(theme, dark);
                return termRes == 0 ? 0 : termRes;
        }
    }

    public static String statusText(Context c) {
        String theme = todayTheme(c);
        if (theme == null) return "";
        String name = title(c, theme);
        if (!autoEnabled(c)) return Lang.t("今天是") + name + Lang.t("，节日/节气自动切换已关闭。");
        if (manualOverrideToday(c)) {
            return Lang.t("今天是") + name + Lang.t("，今天已手动更换背景，节日/节气皮肤不再自动覆盖。");
        }
        return Lang.t("今天是") + name + Lang.t("，正在使用节日/节气像素皮肤；手动更换背景后，今天不再自动切换。");
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }
}
