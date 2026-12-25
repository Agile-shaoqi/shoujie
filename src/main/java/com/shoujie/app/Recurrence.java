package com.shoujie.app;

import java.util.Calendar;

/** Shared due-date calculation for every repeat type, including China holiday skipping. */
public final class Recurrence {
    public static final String NONE = "NONE";
    public static final String DAILY = "DAILY";
    public static final String WEEKDAYS = "WEEKDAYS";
    public static final String INTERVAL = "INTERVAL";
    public static final String WEEKLY = "WEEKLY";
    public static final String MONTHLY = "MONTHLY";

    private Recurrence() {
    }

    public static boolean isRepeating(String type) {
        return DAILY.equals(type) || WEEKDAYS.equals(type) || INTERVAL.equals(type)
                || WEEKLY.equals(type) || MONTHLY.equals(type);
    }

    public static boolean isRepeating(Db.Template t) {
        return t != null && isRepeating(t.repeatType);
    }

    public static boolean isDue(Db.Template t, String date) {
        if (t == null || date == null || !isRepeating(t) || t.startDate == null) return false;
        if (date.compareTo(t.startDate) < 0) return false;
        if (t.repeatEndDate != null && !t.repeatEndDate.isEmpty()
                && date.compareTo(t.repeatEndDate) > 0) return false;
        if (t.holidaySkip && ChinaHolidays.isHoliday(date)) return false;
        boolean due = nominal(t, date);
        if (t.weekendShift && MONTHLY.equals(t.repeatType)) {
            if (ChinaHolidays.isWeekendOff(date)) {
                if (nominal(t, date)) return false;
            } else if (isMonday(date)) {
                String sun = Util.shiftDate(date, -1);
                String sat = Util.shiftDate(date, -2);
                if (ChinaHolidays.isWeekendOff(sun) && nominal(t, sun)) due = true;
                if (ChinaHolidays.isWeekendOff(sat) && nominal(t, sat)) due = true;
            }
        }
        return due;
    }

    private static boolean nominal(Db.Template t, String date) {
        String type = t.repeatType;
        if (DAILY.equals(type)) return true;
        if (WEEKDAYS.equals(type)) return Util.isWorkday(date);
        if (INTERVAL.equals(type)) {
            long days = daysBetween(t.startDate, date);
            int interval = Math.max(1, t.repeatInterval);
            return days >= 0 && days % interval == 0;
        }
        if (WEEKLY.equals(type)) {
            int bit = weekdayBit(date);
            return (t.repeatWeekdays & (1 << bit)) != 0;
        }
        if (MONTHLY.equals(type)) {
            if (t.repeatMonthDay < 1) return false;
            Calendar c = Util.parseDate(date);
            return c.get(Calendar.DAY_OF_MONTH) == t.repeatMonthDay;
        }
        return false;
    }

    /** 0=Monday ... 6=Sunday. */
    public static int weekdayBit(String date) {
        int dow = Util.parseDate(date).get(Calendar.DAY_OF_WEEK);
        return dow == Calendar.SUNDAY ? 6 : dow - Calendar.MONDAY;
    }

    private static boolean isMonday(String date) {
        return Util.parseDate(date).get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY;
    }

    private static long daysBetween(String from, String to) {
        long a = Util.parseDate(from).getTimeInMillis();
        long b = Util.parseDate(to).getTimeInMillis();
        return Math.round((b - a) / 86400000d);
    }

    public static String label(Db.Template t) {
        if (t == null) return Lang.t("不重复");
        String type = t.repeatType;
        if (DAILY.equals(type)) return Lang.t("每天");
        if (WEEKDAYS.equals(type)) return Lang.t("工作日");
        if (INTERVAL.equals(type)) return Lang.t("每 ") + Math.max(1, t.repeatInterval) + Lang.t(" 天");
        if (WEEKLY.equals(type)) {
            String[] names = {Lang.t("周一"), Lang.t("周二"), Lang.t("周三"), Lang.t("周四"),
                    Lang.t("周五"), Lang.t("周六"), Lang.t("周日")};
            StringBuilder sb = new StringBuilder(Lang.t("每周"));
            for (int i = 0; i < 7; i++) {
                if ((t.repeatWeekdays & (1 << i)) != 0) sb.append(names[i]);
            }
            return sb.toString();
        }
        if (MONTHLY.equals(type)) {
            String s = Lang.t("每月 ") + t.repeatMonthDay + Lang.t(" 日");
            if (t.weekendShift) s += Lang.t("（周末顺延）");
            return s;
        }
        return Lang.t("不重复");
    }
}
