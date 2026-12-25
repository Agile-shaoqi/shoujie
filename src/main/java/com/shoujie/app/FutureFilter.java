package com.shoujie.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 未来倒计时的搜索与筛选规则（纯逻辑，不读写数据库、不操作视图）。 */
public final class FutureFilter {
    public static final int STATUS_ALL = 0;
    public static final int STATUS_ACTIVE = 1;
    public static final int STATUS_ARCHIVED = 2;

    public static final int DATE_ALL = 0;
    public static final int DATE_FUTURE = 1;
    public static final int DATE_THIS_YEAR = 2;
    public static final int DATE_PAST = 3;

    private FutureFilter() {
    }

    public static boolean isActive(String keyword, String categoryKey, int status, int dateRange) {
        return (keyword != null && !keyword.trim().isEmpty())
                || (categoryKey != null && !categoryKey.isEmpty())
                || status != STATUS_ALL
                || dateRange != DATE_ALL;
    }

    public static List<Db.FutureEvent> apply(List<Db.FutureEvent> source, String keyword,
                                             String categoryKey, int status, int dateRange,
                                             String today, int year) {
        List<Db.FutureEvent> result = new ArrayList<>();
        if (source == null) return result;
        String q = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        for (Db.FutureEvent e : source) {
            if (e != null && matches(e, q, categoryKey, status, dateRange, today, year)) {
                result.add(e);
            }
        }
        return result;
    }

    public static boolean matches(Db.FutureEvent e, String keyword, String categoryKey,
                                  int status, int dateRange, String today, int year) {
        if (e == null) return false;
        String q = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (!q.isEmpty() && !searchableText(e).contains(q)) return false;
        if (categoryKey != null && !categoryKey.isEmpty()
                && FutureCalc.categoryIndex(e.category) != FutureCalc.categoryIndex(categoryKey)) {
            return false;
        }
        if (status == STATUS_ACTIVE && e.archived) return false;
        if (status == STATUS_ARCHIVED && !e.archived) return false;
        if (dateRange != DATE_ALL) {
            String display = displayDate(e);
            if (display.isEmpty()) return false;
            if (dateRange == DATE_FUTURE) {
                if (today != null && !today.isEmpty() && display.compareTo(today) < 0) return false;
            } else if (dateRange == DATE_PAST) {
                if (today == null || today.isEmpty() || display.compareTo(today) >= 0) return false;
            } else if (dateRange == DATE_THIS_YEAR) {
                if (!display.startsWith(year + "-")) return false;
            }
        }
        return true;
    }

    /** 列表展示使用的日期：重复事件取下一次发生日，其余取原始日期。 */
    public static String displayDate(Db.FutureEvent e) {
        if (e == null) return "";
        String next = FutureCalc.nextOccurrenceDate(e);
        if (next != null && !next.isEmpty()) return next;
        return e.date == null ? "" : e.date;
    }

    private static String searchableText(Db.FutureEvent e) {
        StringBuilder sb = new StringBuilder();
        append(sb, e.title);
        append(sb, e.note);
        append(sb, e.date);
        append(sb, displayDate(e));
        append(sb, e.time);
        append(sb, e.category);
        append(sb, FutureCalc.categoryLabel(e.category));
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private static void append(StringBuilder sb, String value) {
        if (value == null || value.isEmpty()) return;
        if (sb.length() > 0) sb.append(' ');
        sb.append(value);
    }
}
