package com.shoujie.app;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** 未来倒计时的重复、下一次日期、周年和列表选择规则。 */
public final class FutureCalc {
    public static final String REPEAT_NONE = "NONE";
    public static final String REPEAT_YEARLY = "YEARLY";
    public static final String REPEAT_MONTHLY = "MONTHLY";
    public static final String REPEAT_WEEKLY = "WEEKLY";

    public static final String CAT_BIRTHDAY = "BIRTHDAY";
    public static final String CAT_ANNIVERSARY = "ANNIVERSARY";
    public static final String CAT_EXAM = "EXAM";
    public static final String CAT_DEADLINE = "DEADLINE";
    public static final String CAT_TRAVEL = "TRAVEL";
    public static final String CAT_MEET = "MEET";
    public static final String CAT_GOAL = "GOAL";
    public static final String CAT_OTHER = "OTHER";

    public static final String[] CATEGORY_KEYS = {
            CAT_BIRTHDAY, CAT_ANNIVERSARY, CAT_EXAM, CAT_DEADLINE,
            CAT_TRAVEL, CAT_MEET, CAT_GOAL, CAT_OTHER
    };
    public static final String[] CATEGORY_NAMES = {
            "生日", "纪念日", "考试", "截止日", "旅行", "见面", "目标", "其他"
    };
    public static final int[] CATEGORY_COLORS = {
            0xFFD86C7A, 0xFFB07AD9, 0xFFE18A3A, 0xFFD25B4A,
            0xFF3B9C9C, 0xFF4C9A6A, 0xFF4A78C2, 0xFF7A8A86
    };
    public static final String[] REPEAT_KEYS = {
            REPEAT_NONE, REPEAT_YEARLY, REPEAT_MONTHLY, REPEAT_WEEKLY
    };
    public static final String[] REPEAT_NAMES = {
            "不重复", "每年", "每月", "每周"
    };
    public static final int[] REMINDER_PRESETS = {7, 3, 1, 0};

    private FutureCalc() {
    }

    public static boolean isRepeating(Db.FutureEvent e) {
        return e != null && e.repeatRule != null && !e.repeatRule.isEmpty()
                && !REPEAT_NONE.equals(e.repeatRule);
    }

    public static int categoryIndex(String key) {
        if (key != null) {
            for (int i = 0; i < CATEGORY_KEYS.length; i++) {
                if (CATEGORY_KEYS[i].equals(key)) return i;
            }
        }
        return CATEGORY_KEYS.length - 1;
    }

    public static String categoryLabel(String key) {
        return Lang.t(CATEGORY_NAMES[categoryIndex(key)]);
    }

    public static int categoryColor(String key) {
        return CATEGORY_COLORS[categoryIndex(key)];
    }

    public static String repeatLabel(String rule) {
        if (REPEAT_YEARLY.equals(rule)) return Lang.t("每年");
        if (REPEAT_MONTHLY.equals(rule)) return Lang.t("每月");
        if (REPEAT_WEEKLY.equals(rule)) return Lang.t("每周");
        return Lang.t("不重复");
    }

    public static int timeMinutes(Db.FutureEvent e) {
        if (e == null || e.time == null || e.time.isEmpty()) return 0;
        try {
            String[] p = e.time.split(":");
            if (p.length != 2) return 0;
            int h = Integer.parseInt(p[0]);
            int m = Integer.parseInt(p[1]);
            if (h < 0 || h > 23 || m < 0 || m > 59) return 0;
            return h * 60 + m;
        } catch (Exception ex) {
            return 0;
        }
    }

    public static int occurrenceMinuteForReminder(Db.FutureEvent e) {
        return e != null && e.time != null && !e.time.isEmpty() ? timeMinutes(e) : 9 * 60;
    }

    /** 指定日期发生的一刻（不含重复判断）。 */
    public static long occurrenceStart(Db.FutureEvent e, String occurrenceDate) {
        int minutes = e != null && e.time != null && !e.time.isEmpty() ? timeMinutes(e) : 0;
        return Util.dateToEpoch(occurrenceDate, minutes);
    }

    /** 提醒实际触发时间：定时事件按事件时刻，全天事件按 09:00，再提前若干天。 */
    public static long reminderAt(Db.FutureEvent e, String occurrenceDate, int daysBefore) {
        Calendar c = Util.parseDate(occurrenceDate);
        int minutes = occurrenceMinuteForReminder(e);
        c.set(Calendar.HOUR_OF_DAY, minutes / 60);
        c.set(Calendar.MINUTE, minutes % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, -daysBefore);
        return c.getTimeInMillis();
    }

    private static boolean occurrenceIsUpcoming(Db.FutureEvent e, Calendar date) {
        Calendar today = Util.parseDate(Util.today());
        int cmp = date.compareTo(today);
        if (cmp > 0) return true;
        if (cmp < 0) return false;
        if (e == null || e.time == null || e.time.isEmpty()) return true;
        return timeMinutes(e) > Util.nowMinutes();
    }

    /** 用于列表/主页展示的“下一次发生日期”；不重复事件返回原日期（可能已过去）。 */
    public static String nextOccurrenceDate(Db.FutureEvent e) {
        if (e == null || e.date == null || e.date.isEmpty()) return "";
        if (!isRepeating(e)) return e.date;
        String today = Util.today();
        String d = occurrenceOnOrAfter(e, today);
        if (d.isEmpty()) return "";
        if (e.time != null && !e.time.isEmpty() && d.equals(today)
                && timeMinutes(e) <= Util.nowMinutes()) {
            d = occurrenceOnOrAfter(e, Util.shiftDate(d, 1));
        }
        return d;
    }

    /**
     * 第一个不早于 startDate 且不早于原始日期的重复发生日。
     * startDate 可以是过去、今天或未来；不重复事件只有原始日期符合时才返回。
     */
    public static String occurrenceOnOrAfter(Db.FutureEvent e, String startDate) {
        if (e == null || e.date == null || e.date.isEmpty()
                || startDate == null || startDate.isEmpty()) return "";
        if (!isRepeating(e)) {
            return e.date.compareTo(startDate) >= 0 ? e.date : "";
        }
        Calendar anchor = Util.parseDate(e.date);
        Calendar start = Util.parseDate(startDate);
        String rule = e.repeatRule;
        if (REPEAT_YEARLY.equals(rule)) {
            int startYear = Math.max(anchor.get(Calendar.YEAR), start.get(Calendar.YEAR));
            int anchorMonth = anchor.get(Calendar.MONTH);
            int anchorDay = anchor.get(Calendar.DAY_OF_MONTH);
            for (int year = startYear; year <= startYear + 8; year++) {
                Calendar c = clampedYear(anchor, year);
                if (c.before(anchor) || c.before(start)) continue;
                return Util.formatDate(c);
            }
            return "";
        }
        if (REPEAT_MONTHLY.equals(rule)) {
            Calendar cursor = (Calendar) anchor.clone();
            cursor.set(Calendar.DAY_OF_MONTH, 1);
            Calendar startMonth = (Calendar) start.clone();
            startMonth.set(Calendar.DAY_OF_MONTH, 1);
            if (cursor.before(startMonth)) cursor = startMonth;
            int anchorDay = anchor.get(Calendar.DAY_OF_MONTH);
            for (int i = 0; i < 24; i++) {
                Calendar c = (Calendar) cursor.clone();
                c.set(Calendar.DAY_OF_MONTH,
                        Math.min(anchorDay, c.getActualMaximum(Calendar.DAY_OF_MONTH)));
                if (!c.before(anchor) && !c.before(start)) return Util.formatDate(c);
                cursor.add(Calendar.MONTH, 1);
            }
            return "";
        }
        if (REPEAT_WEEKLY.equals(rule)) {
            if (!start.after(anchor)) return e.date;
            long days = (utcDayMillis(start) - utcDayMillis(anchor)) / 86_400_000L;
            long weeks = (days + 6L) / 7L;
            Calendar c = (Calendar) anchor.clone();
            c.add(Calendar.DAY_OF_MONTH, (int) (weeks * 7L));
            while (c.before(start)) c.add(Calendar.DAY_OF_MONTH, 7);
            return Util.formatDate(c);
        }
        return "";
    }

    /** 某个具体日期是否是这次重复的一次发生（用于日历标记）。 */
    public static boolean occursOnDate(Db.FutureEvent e, String date) {
        if (e == null || e.date == null || e.date.isEmpty()
                || date == null || date.isEmpty()) return false;
        if (!isRepeating(e)) return date.equals(e.date);
        Calendar anchor = Util.parseDate(e.date);
        Calendar target = Util.parseDate(date);
        if (target.before(anchor)) return false;
        if (REPEAT_YEARLY.equals(e.repeatRule)) {
            if (target.get(Calendar.YEAR) < anchor.get(Calendar.YEAR)) return false;
            Calendar c = clampedYear(anchor, target.get(Calendar.YEAR));
            return Util.formatDate(c).equals(date);
        }
        if (REPEAT_MONTHLY.equals(e.repeatRule)) {
            Calendar targetMonth = (Calendar) target.clone();
            targetMonth.set(Calendar.DAY_OF_MONTH, 1);
            Calendar anchorMonth = (Calendar) anchor.clone();
            anchorMonth.set(Calendar.DAY_OF_MONTH, 1);
            if (targetMonth.before(anchorMonth)) return false;
            Calendar c = (Calendar) target.clone();
            c.set(Calendar.DAY_OF_MONTH,
                    Math.min(anchor.get(Calendar.DAY_OF_MONTH),
                            c.getActualMaximum(Calendar.DAY_OF_MONTH)));
            return Util.formatDate(c).equals(date);
        }
        if (REPEAT_WEEKLY.equals(e.repeatRule)) {
            return target.get(Calendar.DAY_OF_WEEK) == anchor.get(Calendar.DAY_OF_WEEK);
        }
        return false;
    }

    /** 年度重复的某一年：先落到当月 1 日再改变年份，避免 2 月 29 日被 Calendar 宽松进位。 */
    private static Calendar clampedYear(Calendar anchor, int year) {
        Calendar c = (Calendar) anchor.clone();
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.YEAR, year);
        c.set(Calendar.MONTH, anchor.get(Calendar.MONTH));
        c.set(Calendar.DAY_OF_MONTH,
                Math.min(anchor.get(Calendar.DAY_OF_MONTH),
                        c.getActualMaximum(Calendar.DAY_OF_MONTH)));
        return c;
    }

    private static long utcDayMillis(Calendar c) {
        GregorianCalendar g = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        g.clear();
        g.set(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        return g.getTimeInMillis();
    }

    /** 年度重复的周年/岁数标签；不适用时返回空字符串。 */
    public static String yearBadge(Db.FutureEvent e, String occurrenceDate) {
        if (e == null || occurrenceDate == null || occurrenceDate.isEmpty()
                || !REPEAT_YEARLY.equals(e.repeatRule)) return "";
        if (e.birthNoYear) return "";
        try {
            int n = Util.parseDate(occurrenceDate).get(Calendar.YEAR)
                    - Util.parseDate(e.date).get(Calendar.YEAR);
            if (n <= 0) return "";
            String key;
            if (CAT_BIRTHDAY.equals(e.category)) key = "即将 %d 岁";
            else if (CAT_ANNIVERSARY.equals(e.category)) key = "第 %d 周年";
            else key = "第 %d 年";
            return String.format(Locale.CHINA, Lang.t(key), n);
        } catch (Exception ex) {
            return "";
        }
    }

    public static String formatOccurrenceDateTime(Db.FutureEvent e, String occurrenceDate) {
        if (occurrenceDate == null || occurrenceDate.isEmpty()) return "";
        String s = Util.dateLabel(occurrenceDate);
        if (e != null && e.time != null && !e.time.isEmpty()) s += " " + e.time;
        return s;
    }

    public static String countdownText(String occurrenceDate) {
        if (occurrenceDate == null || occurrenceDate.isEmpty()) return "";
        int days = Util.daysFromToday(occurrenceDate);
        if (days > 0) return Lang.t("还有 ") + days + Lang.t(" 天");
        if (days == 0) return Lang.t("就是今天");
        return Lang.t("已过去 ") + Math.abs(days) + Lang.t(" 天");
    }

    public static boolean isUpcoming(Db.FutureEvent e) {
        String next = nextOccurrenceDate(e);
        if (next.isEmpty()) return false;
        return isRepeating(e) || next.compareTo(Util.today()) >= 0;
    }

    /** 首页/日期组件：优先首页主事件；否则最近未来事件；否则最近过去事件。 */
    public static Db.FutureEvent selectHomeEvent(List<Db.FutureEvent> events) {
        if (events == null || events.isEmpty()) return null;
        Db.FutureEvent featured = null;
        Db.FutureEvent next = null;
        Db.FutureEvent lastPast = null;
        String today = Util.today();
        for (Db.FutureEvent e : events) {
            if (e == null || e.archived) continue;
            if (e.featured && (featured == null || compareOccurrence(e, featured) < 0)) {
                featured = e;
            }
            String nextDate = nextOccurrenceDate(e);
            if (!nextDate.isEmpty() && (isRepeating(e) || nextDate.compareTo(today) >= 0)) {
                if (next == null || compareOccurrence(e, next) < 0) next = e;
            } else if (!isRepeating(e) && !nextDate.isEmpty() && nextDate.compareTo(today) < 0) {
                if (lastPast == null || nextDate.compareTo(nextOccurrenceDate(lastPast)) > 0) {
                    lastPast = e;
                }
            }
        }
        if (featured != null) return featured;
        return next != null ? next : lastPast;
    }

    private static int compareOccurrence(Db.FutureEvent a, Db.FutureEvent b) {
        String da = nextOccurrenceDate(a);
        String db = nextOccurrenceDate(b);
        int c = da.compareTo(db);
        if (c != 0) return c;
        int ta = a.time == null || a.time.isEmpty() ? -1 : timeMinutes(a);
        int tb = b.time == null || b.time.isEmpty() ? -1 : timeMinutes(b);
        return Integer.compare(ta, tb);
    }

    /** 未来列表/日期组件的候选：排除归档和已过去的一次性事件，置顶优先，再按下一次日期。 */
    public static List<Db.FutureEvent> upcomingForList(List<Db.FutureEvent> events) {
        List<Db.FutureEvent> result = new ArrayList<>();
        if (events == null) return result;
        for (Db.FutureEvent e : events) {
            if (e == null || e.archived) continue;
            String next = nextOccurrenceDate(e);
            if (next.isEmpty()) continue;
            if (isRepeating(e) || next.compareTo(Util.today()) >= 0) result.add(e);
        }
        sortListOrder(result);
        return result;
    }

    public static void sortListOrder(List<Db.FutureEvent> list) {
        Collections.sort(list, new Comparator<Db.FutureEvent>() {
            @Override
            public int compare(Db.FutureEvent a, Db.FutureEvent b) {
                if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
                return compareOccurrence(a, b);
            }
        });
    }
}
