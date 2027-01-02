package com.shoujie.app;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

public final class Util {
    private Util() {}

    public static final String MODE_LIGHT = "LIGHT";
    public static final String MODE_WHITE = "WHITE";
    public static final String MODE_DEEP = "DEEP";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_DONE = "DONE";
    public static final String STATUS_EARLY = "EARLY";

    public static final String TIME_RANGE = "RANGE";
    public static final String TIME_COUNTDOWN = "COUNTDOWN";
    public static final String TIME_STOPWATCH = "STOPWATCH";
    public static final String TIME_CHECKIN = "CHECKIN";

    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("HH:mm", Locale.CHINA);
    /** 作息打卡按凌晨 4 点换日；计划/日程仍按真实时钟，避免跨午夜计划错位。 */
    public static final int ROUTINE_DAY_START_HOUR = 4;

    public static String today() {
        return DATE_FMT.format(new Date());
    }

    /** 作息与年度总结使用的“生活日”，凌晨 0–3 点仍算前一天。 */
    public static String routineToday() {
        return routineDateAt(System.currentTimeMillis());
    }

    public static String routineDateAt(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.HOUR_OF_DAY, -ROUTINE_DAY_START_HOUR);
        return DATE_FMT.format(c.getTime());
    }

    /** 早起 04:00–10:59；晚安 18:00–03:59。minuteOfDay 为 0..1439。 */
    public static boolean routineWindowOpen(int kind, int minuteOfDay) {
        return kind == 0 ? (minuteOfDay >= 240 && minuteOfDay < 660)
                : (minuteOfDay >= 1080 || minuteOfDay < 240);
    }

    public static int nowMinuteOfDay() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    public static boolean canBackfill(String occurrenceDate) {
        return occurrenceDate != null && occurrenceDate.equals(shiftDate(routineToday(), -1));
    }

    /** 年度总结仅在 12/16–12/31 展示当年，在 01/01–01/15 展示上一年；其余日期为 0。 */
    public static int reviewYear() {
        return reviewYear(routineToday());
    }

    public static int reviewYear(String logicalDate) {
        if (logicalDate == null || logicalDate.length() < 10) return 0;
        try {
            int y = Integer.parseInt(logicalDate.substring(0, 4));
            int m = Integer.parseInt(logicalDate.substring(5, 7));
            int d = Integer.parseInt(logicalDate.substring(8, 10));
            if (m == 12 && d >= 16) return y;
            if (m == 1 && d <= 15) return y - 1;
        } catch (Exception ignored) {
        }
        return 0;
    }

    public static String nowTime() {
        return TIME_FMT.format(new Date());
    }

    public static Calendar parseDate(String date) {
        try {
            Date d = DATE_FMT.parse(date);
            Calendar c = Calendar.getInstance();
            c.setTime(d);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c;
        } catch (Exception e) {
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            return c;
        }
    }

    public static String formatDate(Calendar c) {
        return DATE_FMT.format(c.getTime());
    }

    public static String shiftDate(String date, int days) {
        Calendar c = parseDate(date);
        c.add(Calendar.DAY_OF_MONTH, days);
        return formatDate(c);
    }

    public static String dateLabel(String date) {
        Calendar c = parseDate(date);
        if (Lang.isEnglish()) {
            return new SimpleDateFormat("EEE, MMM d", Locale.ENGLISH).format(c.getTime());
        }
        SimpleDateFormat f = new SimpleDateFormat("M月d日 E", Locale.CHINA);
        return f.format(c.getTime());
    }

    public static int daysFromToday(String date) {
        try {
            Calendar target = parseDate(date);
            Calendar base = parseDate(today());
            return (int) ((utcDayMillis(target) - utcDayMillis(base)) / 86_400_000L);
        } catch (Exception e) {
            return 0;
        }
    }

    private static long utcDayMillis(Calendar c) {
        GregorianCalendar g = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        g.clear();
        g.set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        return g.getTimeInMillis();
    }

    public static int minutes(int hour, int minute) {
        return hour * 60 + minute;
    }

    public static int nowMinutes() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    public static int versionCode(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String versionName(Context context) {
        try {
            String v = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            return v == null || v.isEmpty() ? "2.5.0" : v;
        } catch (Exception e) {
            return "2.5.0";
        }
    }

    public static String formatTime(int minutes) {
        return String.format(Locale.CHINA, "%02d:%02d", minutes / 60, minutes % 60);
    }

    public static String formatClock(long millis) {
        if (millis <= 0L) return "";
        return new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(millis));
    }

    public static long dateToEpoch(String date, int minuteOfDay) {
        Calendar c = parseDate(date);
        c.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
        c.set(Calendar.MINUTE, minuteOfDay % 60);
        return c.getTimeInMillis();
    }

    public static String weekStart(String date) {
        Calendar c = parseDate(date);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        int back = (dow == Calendar.SUNDAY) ? 6 : dow - Calendar.MONDAY;
        c.add(Calendar.DAY_OF_MONTH, -back);
        return formatDate(c);
    }

    public static String monthStart(String date) {
        Calendar c = parseDate(date);
        c.set(Calendar.DAY_OF_MONTH, 1);
        return formatDate(c);
    }

    public static boolean isWorkday(String date) {
        int dow = parseDate(date).get(Calendar.DAY_OF_WEEK);
        return dow != Calendar.SATURDAY && dow != Calendar.SUNDAY;
    }

    public static String formatDuration(long seconds) {
        if (seconds <= 0) return "0s";
        if (seconds < 60) return seconds + "s";
        long minutes = seconds / 60;
        long rem = seconds % 60;
        if (minutes < 60) {
            return rem == 0 ? minutes + "m" : minutes + "m " + rem + "s";
        }
        return (minutes / 60) + "h" + String.format(Locale.CHINA, "%02d", minutes % 60) + "m";
    }

    public static String formatDurationShort(long seconds) {
        if (seconds <= 0) return "0s";
        if (seconds < 60) return seconds + "s";
        long minutes = seconds / 60;
        if (minutes < 60) return minutes + "m";
        long hours = minutes / 60;
        long mm = minutes % 60;
        return mm == 0 ? hours + "h" : hours + "h" + mm + "m";
    }

    public static long liveSessionSeconds(Db.Session s, long now) {
        if (s == null) return 0;
        long ms = s.accumulated;
        if ("ACTIVE".equals(s.status) && s.segmentStart > 0) {
            ms += Math.max(0, now - s.segmentStart);
        }
        return Math.max(0, ms / 1000L);
    }

    public static String formatRemaining(long ms) {
        if (ms < 0) ms = 0;
        long total = ms / 1000;
        long h = total / 3600;
        long m = (total % 3600) / 60;
        long s = total % 60;
        if (h > 0) {
            return String.format(Locale.CHINA, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.CHINA, "%02d:%02d", m, s);
    }

    public static String repeatLabel(String repeat) {
        if ("DAILY".equals(repeat)) return Lang.t("每天");
        if ("WEEKDAYS".equals(repeat)) return Lang.t("工作日");
        if (Recurrence.INTERVAL.equals(repeat)) return Lang.t("每 N 天");
        if (Recurrence.WEEKLY.equals(repeat)) return Lang.t("每周");
        if (Recurrence.MONTHLY.equals(repeat)) return Lang.t("每月");
        return Lang.t("不重复");
    }

    public static String repeatLabel(Db.Template t) {
        if (t == null) return Lang.t("不重复");
        return Recurrence.label(t);
    }

    public static String weekdayShort(String date) {
        try {
            Locale locale = Lang.isEnglish() ? Locale.ENGLISH : Locale.CHINA;
            return new SimpleDateFormat("EEE", locale).format(parseDate(date).getTime());
        } catch (Exception e) {
            return "";
        }
    }

    public static String modeLabel(String mode) {
        if (MODE_LIGHT.equals(mode)) return Lang.t("不锁机");
        if (MODE_DEEP.equals(mode)) return Lang.t("深度锁");
        return Lang.t("白名单锁机");
    }

    public static boolean isLockMode(String mode) {
        return !MODE_LIGHT.equals(mode);
    }

    /** 带锁机的专注进行中（含暂停、暂离）时，专注设置不可修改。 */
    public static boolean isFocusSettingsLocked(Context context) {
        Db.Session session = Db.get(context).activeSession();
        return session != null && isLockMode(session.lockMode);
    }

    public static boolean isCooldownEnabled(Context context) {
        return context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getBoolean("cooldown_enabled", true);
    }

    public static void setCooldownEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putBoolean("cooldown_enabled", enabled).apply();
    }

    public static boolean isWarmSplashEnabled(Context context) {
        return context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getBoolean("warm_splash_enabled", true);
    }

    public static void setWarmSplashEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putBoolean("warm_splash_enabled", enabled).apply();
    }

    public static boolean isSystemComponentAutoAllowEnabled(Context context) {
        return context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getBoolean("auto_allow_system_components", true);
    }

    public static void setSystemComponentAutoAllowEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putBoolean("auto_allow_system_components", enabled).apply();
    }

    public static int emergencyCooldown(Context context, String mode) {
        if (!isLockMode(mode) || !isCooldownEnabled(context)) return 0;
        return MODE_DEEP.equals(mode) ? 60 : 30;
    }

    public static boolean isQuickLockEnabled(Context context) {
        return context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getBoolean("quick_lock_enabled", false);
    }

    public static void setQuickLockEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putBoolean("quick_lock_enabled", enabled).apply();
    }

    public static boolean isQuickDeepLockEnabled(Context context) {
        return context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getBoolean("quick_deep_lock", false);
    }

    public static void setQuickDeepLockEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putBoolean("quick_deep_lock", enabled).apply();
    }

    public static long getLastCategoryId(Context context, long fallback) {
        return context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getLong("last_category_id", fallback);
    }

    public static void setLastCategoryId(Context context, long id) {
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putLong("last_category_id", id).apply();
    }

    public static String getLastWhitelist(Context context) {
        return context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getString("last_whitelist", "");
    }

    public static void setLastWhitelist(Context context, String whitelist) {
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putString("last_whitelist", whitelist == null ? "" : whitelist).apply();
    }

    public static String timeLabel(String timeType, int startMin, int endMin) {
        if (TIME_COUNTDOWN.equals(timeType)) {
            return Lang.t("倒计时 ") + minutesLabel(Math.max(0, endMin - startMin));
        }
        if (TIME_STOPWATCH.equals(timeType)) return Lang.t("正计时");
        if (TIME_CHECKIN.equals(timeType)) return Lang.t("打卡");
        return formatTime(startMin) + "–" + formatTime(endMin);
    }

    /**
     * Clock time for a plan card. Time-range plans use their scheduled window;
     * stopwatch/countdown plans use the actual start/end of their sessions.
     */
    public static String occurrenceTimeText(Db db, Db.Occurrence o) {
        if (o == null) return "";
        if (TIME_RANGE.equals(o.timeType)) {
            return timeLabel(o.timeType, o.startMin, o.endMin);
        }
        if (TIME_STOPWATCH.equals(o.timeType) || TIME_COUNTDOWN.equals(o.timeType)) {
            long start = 0L;
            long end = 0L;
            if (db != null) {
                long[] range = db.occurrenceTimeRange(o.id);
                start = range[0];
                end = range[1];
            }
            if (start > 0L) {
                String from = formatClock(start);
                if (end > start) {
                    String to = formatClock(end);
                    if (!from.equals(to)) return from + "–" + to;
                }
                return from;
            }
        }
        return timeLabel(o.timeType, o.startMin, o.endMin);
    }

    public static String minutesLabel(int minutes) {
        if (minutes <= 0) return Lang.t("0 分钟");
        int hours = minutes / 60;
        int rest = minutes % 60;
        if (hours == 0) return minutes + Lang.t(" 分钟");
        if (rest == 0) return hours + Lang.t(" 小时");
        return hours + Lang.t(" 小时 ") + rest + Lang.t(" 分钟");
    }

    public static boolean isCountdown(String timeType) {
        return TIME_COUNTDOWN.equals(timeType);
    }

    public static boolean isOpenEnded(Db.Session s) {
        return s != null && s.plannedEnd <= 0L;
    }

    public static String formatElapsed(Db.Session s, long now) {
        return formatRemaining(liveSessionSeconds(s, now) * 1000L);
    }

    public static int checkinStreak(java.util.List<String> dates) {
        if (dates == null || dates.isEmpty()) return 0;
        Set<String> set = new HashSet<>(dates);
        String cursor = today();
        if (!set.contains(cursor)) cursor = shiftDate(today(), -1);
        int streak = 0;
        while (set.contains(cursor)) {
            streak++;
            cursor = shiftDate(cursor, -1);
        }
        return streak;
    }

    /**
     * 单个重复打卡任务的坚持天数。
     * 中断后重新开始时只数当前连续完成的应打卡日；关闭重置时数累计完成天数。
     */
    public static int checkinTemplateStreak(Db.Template t, Set<String> completedDates, String today) {
        if (t == null || completedDates == null || today == null || t.startDate == null) return 0;
        if (!Recurrence.isRepeating(t)) return 0;
        if (today.compareTo(t.startDate) < 0) return 0;
        if (!t.streakReset) {
            int count = 0;
            for (String date : completedDates) {
                if (date != null && Recurrence.isDue(t, date)) count++;
            }
            return count;
        }
        String cursor = today;
        if (!Recurrence.isDue(t, cursor) || !completedDates.contains(cursor)) {
            cursor = previousScheduledDay(t, cursor);
        }
        int streak = 0;
        while (cursor != null && cursor.compareTo(t.startDate) >= 0) {
            if (!completedDates.contains(cursor)) break;
            streak++;
            cursor = previousScheduledDay(t, cursor);
        }
        return streak;
    }

    private static String previousScheduledDay(Db.Template t, String date) {
        String prev = shiftDate(date, -1);
        int guard = 0;
        while (guard++ < 3660) {
            if (Recurrence.isDue(t, prev)) return prev;
            prev = shiftDate(prev, -1);
        }
        return null;
    }

    /** 重复打卡卡片/组件上的“已坚持 N 天”文案。 */
    public static String checkinTemplateStreakText(Db.Template t, Set<String> completedDates, String today) {
        int days = checkinTemplateStreak(t, completedDates, today);
        return String.format(Locale.CHINA,
                t != null && t.streakReset ? Lang.t("已坚持 %d 天") : Lang.t("累计坚持 %d 天"), days);
    }

    private static boolean isCheckinDay(String date, boolean weekdays) {
        return !weekdays || isWorkday(date);
    }

    private static String previousCheckinDay(String date, boolean weekdays) {
        String prev = shiftDate(date, -1);
        if (weekdays) {
            int guard = 0;
            while (!isWorkday(prev) && guard++ < 10) prev = shiftDate(prev, -1);
        }
        return prev;
    }

    public static String statusLabel(String status, String date, int endMin,
                                     String mode, String timeType) {
        if (TIME_CHECKIN.equals(timeType)) {
            if (STATUS_DONE.equals(status)) return Lang.t("已打卡");
            if (date.compareTo(today()) < 0) return Lang.t("已过期");
            return Lang.t("待打卡");
        }
        if (STATUS_DONE.equals(status)) return Lang.t("已完成");
        if (STATUS_IN_PROGRESS.equals(status)) return Lang.t("专注中");
        if (STATUS_EARLY.equals(status)) return Lang.t("已提前结束");
        String today = today();
        boolean noClockExpiry = isCountdown(timeType) || TIME_STOPWATCH.equals(timeType);
        if (date.compareTo(today) < 0
                || (date.equals(today) && !noClockExpiry && nowMinutes() >= endMin)) {
            return Lang.t("已过期");
        }
        if (MODE_LIGHT.equals(mode)) return Lang.t("不锁机");
        return Lang.t("待开始");
    }

    public static Set<String> baseAllowedPackages(Context context) {
        Set<String> set = new HashSet<>();
        set.add(context.getPackageName());
        set.add("com.android.systemui");
        set.add("com.android.settings");
        set.add("android");
        set.add("com.android.permissioncontroller");
        set.add("com.google.android.permissioncontroller");
        set.add("com.android.packageinstaller");
        set.add("com.google.android.packageinstaller");
        set.add("com.android.incallui");
        set.add("com.android.server.telecom");
        set.add("com.android.phone");
        set.addAll(homePackages(context));
        addSystemAssistantPackages(context, set);
        if (isSystemComponentAutoAllowEnabled(context)) {
            for (String pkg : CORE_SYSTEM_COMPONENT_PACKAGES) set.add(pkg);
            set.addAll(automaticallyAllowedComponents(context));
        }
        try {
            InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                    if (info != null && info.getPackageName() != null) {
                        set.add(info.getPackageName());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        PackageManager pm = context.getPackageManager();
        addResolved(pm, set, new Intent(Intent.ACTION_DIAL));
        addResolved(pm, set, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")));
        addResolved(pm, set, new Intent("android.intent.action.SHOW_ALARMS"));
        addResolved(pm, set, new Intent(Settings.ACTION_SETTINGS));
        return set;
    }

    private static volatile Set<String> HOME_CACHE;
    private static volatile long HOME_CACHE_AT = 0L;
    private static volatile Set<String> SYSTEM_COMPONENT_CACHE;
    private static volatile long SYSTEM_COMPONENT_CACHE_AT = 0L;

    /** 系统界面/权限流程的核心包；即使它们有桌面入口也自动放行。 */
    private static final String[] CORE_SYSTEM_COMPONENT_PACKAGES = {
            "miui.systemui.plugin", "com.miui.systemui", "com.miui.systemui.plugin",
            "com.android.systemui", "com.lbe.security.miui", "com.miui.securitycore",
            "com.miui.guardprovider", "com.android.role.controller",
            "com.google.android.role.controller"
    };

    /**
     * 自动放行所有没有桌面入口的应用，以及系统界面/权限核心组件。
     * 有桌面图标的普通系统 App（浏览器、视频等）仍按白名单拦截。
     */
    private static Set<String> automaticallyAllowedComponents(Context context) {
        long now = SystemClock.elapsedRealtime();
        Set<String> cached = SYSTEM_COMPONENT_CACHE;
        if (cached != null && now - SYSTEM_COMPONENT_CACHE_AT < 60000L) return cached;
        Set<String> result = new HashSet<>();
        try {
            PackageManager pm = context.getPackageManager();
            Set<String> launcherPackages = new HashSet<>();
            Intent launcher = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
                if (ri != null && ri.activityInfo != null
                        && ri.activityInfo.packageName != null) {
                    launcherPackages.add(ri.activityInfo.packageName);
                }
            }
            String self = context.getPackageName();
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (ai == null || ai.packageName == null || self.equals(ai.packageName)) continue;
                String pkg = ai.packageName;
                if (launcherPackages.contains(pkg) && !isCoreSystemComponent(pkg)) continue;
                result.add(pkg);
            }
        } catch (Exception ignored) {
            // On some ROMs package enumeration can fail; fall back to the original base rules.
        }
        SYSTEM_COMPONENT_CACHE = result;
        SYSTEM_COMPONENT_CACHE_AT = now;
        return result;
    }

    private static boolean isCoreSystemComponent(String pkg) {
        if (pkg == null) return false;
        for (String core : CORE_SYSTEM_COMPONENT_PACKAGES) {
            if (core.equals(pkg)) return true;
        }
        String lower = pkg.toLowerCase(Locale.ROOT);
        return lower.contains("systemui")
                || lower.contains("permissioncontroller")
                || lower.contains("packageinstaller")
                || lower.contains("role.controller")
                || lower.contains("securitycore")
                || lower.contains("guardprovider");
    }

    /** 所有桌面 launcher 包：预设名单 + 系统 HOME 查询结果；缓存 60 秒。 */
    public static Set<String> homePackages(Context context) {
        long now = SystemClock.elapsedRealtime();
        Set<String> cached = HOME_CACHE;
        if (cached != null && now - HOME_CACHE_AT < 60000L) return cached;
        Set<String> set = new HashSet<>();
        String[] known = {
                "com.android.launcher", "com.android.launcher2", "com.android.launcher3",
                "com.google.android.apps.nexuslauncher", "com.google.android.launcher",
                "com.huawei.android.launcher", "com.hihonor.android.launcher",
                "com.huawei.android.launcher3",
                "com.sec.android.app.launcher", "com.samsung.android.launcher",
                "com.miui.home", "com.oppo.launcher", "com.coloros.launcher",
                "com.oplus.launcher", "com.vivo.launcher", "com.bbk.launcher2",
                "com.oneplus.launcher", "com.oneplus.home", "com.realme.launcher",
                "com.transsion.hilauncher", "com.transsion.XOSLauncher",
                "com.zui.launcher", "com.meizu.flymelauncher", "com.nubia.launcher",
                "com.ape.launcher3", "com.teslacoilsw.launcher",
                "com.anddoes.launcher", "com.mobint.hololauncher"
        };
        for (String pkg : known) set.add(pkg);
        try {
            PackageManager pm = context.getPackageManager();
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            addAllResolved(pm, set, home);
            addResolved(pm, set, home);
        } catch (Exception ignored) {
        }
        HOME_CACHE = set;
        HOME_CACHE_AT = now;
        return set;
    }

    public static boolean isHomePackage(Context context, String pkg) {
        return pkg != null && !pkg.isEmpty() && homePackages(context).contains(pkg);
    }

    /**
     * 系统桌面会拉起各种“智能助手/智能助理/小爱/负一屏”组件，它们通常没有可启动的桌面图标，
     * 用户无法在应用列表里找到。这里自动放行常见系统助手，并额外读取系统当前默认助手。
     */
    private static void addSystemAssistantPackages(Context context, Set<String> set) {
        String[] known = {
                // 小米 / Redmi：智能助理、智能助手模块、小爱语音、负一屏 / App Vault
                "com.miui.personalassistant",
                "com.miui.aiaction",
                "com.miui.voiceassist",
                "com.miui.voiceassist.xiaomi",
                "com.xiaomi.voiceassist",
                "com.miui.aiassistant",
                "com.miui.smartassistant",
                "com.miui.assistant",
                "com.xiaomi.assistant",
                "com.miui.touchassistant",
                "com.miui.mibrain.speech",
                "com.xiaomi.mibrain.speech",
                "com.xiaomi.aiasst",
                "com.xiaomi.aiasst.service",
                "com.mi.android.globalminusscreen",
                "com.mi.android.globalpersonalassistant",
                // 其他常见系统助手 / 智能助手
                "com.google.android.googlequicksearchbox",
                "com.google.android.as",
                "com.google.android.as.oss",
                "com.samsung.android.bixby.agent",
                "com.samsung.android.app.spage",
                "com.huawei.hiassistantoversea",
                "com.huawei.vassistant",
                "com.huawei.intelligent",
                "com.hihonor.assistant",
                "com.heytap.speechassist",
                "com.coloros.assistantscreen",
                "com.oplus.assistantscreen",
                "com.oplus.assistant",
                "com.vivo.assistant",
                "com.vivo.ai"
        };
        for (String pkg : known) set.add(pkg);
        // 系统里作为默认助手/语音交互服务配置的包，也一并放行。
        String[] keys = {"assistant", "voice_interaction_service"};
        for (String key : keys) {
            try {
                String value = Settings.Secure.getString(context.getContentResolver(), key);
                if (value == null || value.isEmpty()) continue;
                int slash = value.indexOf('/');
                String pkg = slash > 0 ? value.substring(0, slash) : value;
                pkg = pkg.trim();
                if (pkg.contains(".")) set.add(pkg);
            } catch (Exception ignored) {
            }
        }
    }

    public static boolean isTransientWindowPackage(Context context, String pkg) {
        if (pkg == null) return false;
        if ("com.android.systemui".equals(pkg)) return true;
        try {
            InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
                    if (info != null && pkg.equals(info.getPackageName())) return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static void addResolved(PackageManager pm, Set<String> set, Intent intent) {
        try {
            ResolveInfo ri = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && ri.activityInfo.packageName != null) {
                set.add(ri.activityInfo.packageName);
            }
        } catch (Exception ignored) {
            // Some ROMs throw for missing system handlers.
        }
    }

    private static void addAllResolved(PackageManager pm, Set<String> set, Intent intent) {
        try {
            for (ResolveInfo ri : pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)) {
                if (ri != null && ri.activityInfo != null
                        && ri.activityInfo.packageName != null) {
                    set.add(ri.activityInfo.packageName);
                }
            }
        } catch (Exception ignored) {
            // Some ROMs throw for missing system handlers.
        }
    }

    public static boolean isAllowed(Context context, String pkg, String whitelistCsv) {
        if (pkg == null || pkg.isEmpty()) return true;
        if (baseAllowedPackages(context).contains(pkg)) return true;
        if (csvContains(getGlobalWhitelist(context), pkg)) return true;
        if (whitelistCsv != null && !whitelistCsv.isEmpty()) {
            for (String p : whitelistCsv.split(",")) {
                if (p.trim().equals(pkg)) return true;
            }
        }
        return false;
    }

    private static boolean csvContains(String csv, String pkg) {
        if (csv == null || csv.isEmpty()) return false;
        for (String p : csv.split(",")) {
            if (p.trim().equals(pkg)) return true;
        }
        return false;
    }

    public static String getGlobalWhitelist(Context context) {
        return context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getString("global_whitelist", "");
    }

    public static void setGlobalWhitelist(Context context, String csv) {
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putString("global_whitelist", csv == null ? "" : csv).apply();
    }

    public static ArrayList<String> csvToList(String csv) {
        ArrayList<String> list = new ArrayList<>();
        if (csv == null) return list;
        for (String p : csv.split(",")) {
            String pkg = p.trim();
            if (!pkg.isEmpty() && !list.contains(pkg)) list.add(pkg);
        }
        return list;
    }

    public static boolean isAccessibilityEnabled(Context context) {
        try {
            String enabled = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null || enabled.isEmpty()) return false;
            ComponentName cn = new ComponentName(context, LockAccessibilityService.class);
            return enabled.contains(cn.flattenToString()) || enabled.contains(cn.flattenToShortString());
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean notificationsEnabled(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                if (context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
                    return false;
                }
            }
            if (Build.VERSION.SDK_INT >= 24) {
                NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                return nm != null && nm.areNotificationsEnabled();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
