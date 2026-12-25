package com.shoujie.app;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

/** Built-in China statutory holiday days and adjusted workdays (2026-2027). */
public final class ChinaHolidays {
    private static final Set<String> HOLIDAYS = new HashSet<>();
    private static final Set<String> MAKEUP_WORKDAYS = new HashSet<>();

    static {
        // 2026 国务院办公厅通知（国办发明电〔2025〕7号）
        addRange(HOLIDAYS, "2026-01-01", "2026-01-03");
        addRange(HOLIDAYS, "2026-02-15", "2026-02-23");
        addRange(HOLIDAYS, "2026-04-04", "2026-04-06");
        addRange(HOLIDAYS, "2026-05-01", "2026-05-05");
        addRange(HOLIDAYS, "2026-06-19", "2026-06-21");
        addRange(HOLIDAYS, "2026-09-25", "2026-09-27");
        addRange(HOLIDAYS, "2026-10-01", "2026-10-07");
        addAll(MAKEUP_WORKDAYS, "2026-01-04", "2026-02-14", "2026-02-28",
                "2026-05-09", "2026-09-20", "2026-10-10");
        // 2027 国务院办公厅通知（国办发明电〔2026〕10号）
        addRange(HOLIDAYS, "2027-01-01", "2027-01-03");
        addRange(HOLIDAYS, "2027-02-05", "2027-02-13");
        addRange(HOLIDAYS, "2027-04-03", "2027-04-05");
        addRange(HOLIDAYS, "2027-05-01", "2027-05-05");
        addAll(HOLIDAYS, "2027-06-09", "2027-09-15");
        addRange(HOLIDAYS, "2027-10-01", "2027-10-07");
        addAll(MAKEUP_WORKDAYS, "2027-01-31", "2027-02-14",
                "2027-05-08", "2027-09-26", "2027-10-09");
    }

    private ChinaHolidays() {
    }

    public static boolean isHoliday(String date) {
        return date != null && HOLIDAYS.contains(date);
    }

    public static boolean isMakeupWorkday(String date) {
        return date != null && MAKEUP_WORKDAYS.contains(date);
    }

    public static boolean isWeekend(String date) {
        int dow = Util.parseDate(date).get(Calendar.DAY_OF_WEEK);
        return dow == Calendar.SATURDAY || dow == Calendar.SUNDAY;
    }

    /** Saturday/Sunday that is not an official adjusted working day. */
    public static boolean isWeekendOff(String date) {
        return isWeekend(date) && !isMakeupWorkday(date);
    }

    public static boolean coversYear(int year) {
        return year == 2026 || year == 2027;
    }

    private static void addRange(Set<String> target, String from, String to) {
        String d = from;
        int guard = 0;
        while (d.compareTo(to) <= 0 && guard++ < 1000) {
            target.add(d);
            d = Util.shiftDate(d, 1);
        }
    }

    private static void addAll(Set<String> target, String... dates) {
        for (String d : dates) target.add(d);
    }
}
