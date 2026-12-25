package com.shoujie.app;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * .ics（iCalendar）读写工具：不依赖 Android API，方便单独测试。
 *
 * <p>解析：支持 VCALENDAR / VEVENT、SUMMARY、DESCRIPTION、DTSTART、DTEND、UID、
 * RRULE 标记（不展开重复）、行折叠与 TEXT 反转义；DTSTART / DTEND 支持
 * 本地浮动时间、UTC（Z 结尾）与 TZID（转成本机时区）。</p>
 *
 * <p>导出：只输出标准 VEVENT。时间段计划用本地浮动时间 + 可选 RRULE；
 * 未来倒计时统一导出为全天事件（DTSTART;VALUE=DATE），有时分时把时间写进备注。</p>
 */
public final class IcsCodec {
    private IcsCodec() {
    }

    public static final String PRODID = "-//Shoujie//Calendar Export//ZH";
    public static final String UID_DOMAIN = "@shoujie.app";

    private static final int FOLD_LIMIT = 75;
    private static final int MAX_DIAGNOSTIC_VALUE = 48;

    private static final Pattern DATE_BASIC =
            Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})$");
    private static final Pattern DATETIME_BASIC =
            Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})[Tt](\\d{2})(\\d{2})(\\d{2})?$");
    private static final Pattern DATETIME_EXT =
            Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})[T ](\\d{2}):(\\d{2})(?::(\\d{2}))?$");
    private static final Pattern ISO_DATE =
            Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})$");
    private static final Pattern FRACTION = Pattern.compile("\\.\\d+");

    /** 导入时文件格式不合法（或内容超出限制）时抛出；调用方据此不写入任何数据。 */
    public static class IcsException extends Exception {
        public IcsException(String message) {
            super(message);
        }
    }

    /** 解析出的单个 VEVENT。 */
    public static class Event {
        public String uid = "";
        public String summary = "";
        public String description = "";
        public boolean hasStart;
        public boolean startAllDay;
        public int startYear;
        public int startMonth;
        public int startDay;
        public int startMinute;
        public boolean hasEnd;
        public boolean endAllDay;
        public int endYear;
        public int endMonth;
        public int endDay;
        public int endMinute;
        /** 带 RRULE 的事件：这里只记录标记，导入时仅取 DTSTART 首次日期。 */
        public boolean hasRrule;

        public int startMinuteOfDay() {
            return startMinute;
        }

        public int endMinuteOfDay() {
            return endMinute;
        }

        public String startDate() {
            return formatDate(startYear, startMonth, startDay);
        }

        public String endDate() {
            return formatDate(endYear, endMonth, endDay);
        }
    }

    /** 导出用：一个启用的时间段计划模板。 */
    public static class PlanItem {
        public long id;
        public String title = "";
        public String category = "";
        /** yyyy-MM-dd */
        public String startDate = "";
        /** 从当天 0 点起的分钟数。 */
        public int startMin;
        public int endMin;
        public String repeatType = "NONE";
        public int repeatInterval = 1;
        public int repeatWeekdays;
        public int repeatMonthDay = -1;
    }

    /** 导出用：一个未来倒计时。 */
    public static class CountdownItem {
        public long id;
        public String title = "";
        public String note = "";
        /** yyyy-MM-dd */
        public String date = "";
        /** HH:mm，空表示没有指定时间。 */
        public String time = "";
    }

    public static class BuildResult {
        public String ics = "";
        public int planCount;
        public int countdownCount;
        public int skippedPlans;
        public int skippedCountdowns;
        /** 重复方式无法用 RRULE 表达、只导出了首次日期的计划数。 */
        public int singleOnlyRepeats;
    }

    private static class ParsedTime {
        int year;
        int month;
        int day;
        int minute;
        boolean allDay;
    }

    // ------------------------------------------------------------------ 解析

    /**
     * 先完整解析并校验，全部通过才返回事件列表；任何结构或日期错误都会抛出
     * {@link IcsException}，不会返回部分结果。
     */
    public static List<Event> parse(String text) throws IcsException {
        if (text == null) throw new IcsException("文件内容为空。");
        String src = text;
        if (src.length() > 0 && src.charAt(0) == '\uFEFF') src = src.substring(1);
        if (src.indexOf('\0') >= 0) throw new IcsException("文件不是有效的文本文件。");
        if (src.trim().isEmpty()) throw new IcsException("文件内容为空。");

        List<String> lines = unfold(src);
        List<Event> events = new ArrayList<>();
        List<String> stack = new ArrayList<>();
        Event current = null;
        boolean sawCalendar = false;
        boolean endedCalendar = false;

        for (String line : lines) {
            if (line.trim().isEmpty()) continue;
            int colon = findColon(line);
            if (colon < 0) {
                throw new IcsException("文件格式有误：存在无法识别的行。");
            }
            String head = line.substring(0, colon);
            String value = line.substring(colon + 1);
            List<String> parts = splitParams(head);
            String name = parts.get(0).trim();
            int dot = name.lastIndexOf('.');
            if (dot >= 0) name = name.substring(dot + 1);
            name = name.toUpperCase(Locale.US);
            String tzid = null;
            for (int i = 1; i < parts.size(); i++) {
                String prm = parts.get(i);
                int eq = prm.indexOf('=');
                if (eq <= 0) continue;
                String pk = prm.substring(0, eq).trim().toUpperCase(Locale.US);
                String pv = prm.substring(eq + 1).trim();
                if (pv.length() >= 2 && pv.startsWith("\"") && pv.endsWith("\"")) {
                    pv = pv.substring(1, pv.length() - 1);
                }
                if ("TZID".equals(pk)) tzid = pv;
            }

            if ("BEGIN".equals(name)) {
                String comp = value.trim().toUpperCase(Locale.US);
                if (comp.isEmpty()) {
                    throw new IcsException("文件格式有误：BEGIN 缺少组件名。");
                }
                if ("VEVENT".equals(comp)) {
                    if (current != null) {
                        throw new IcsException("文件格式有误：事件不能嵌套。");
                    }
                    current = new Event();
                } else if ("VCALENDAR".equals(comp)) {
                    sawCalendar = true;
                }
                stack.add(comp);
                continue;
            }
            if ("END".equals(name)) {
                String comp = value.trim().toUpperCase(Locale.US);
                if (stack.isEmpty() || !stack.get(stack.size() - 1).equals(comp)) {
                    throw new IcsException("文件格式有误：BEGIN / END 不匹配。");
                }
                stack.remove(stack.size() - 1);
                if ("VEVENT".equals(comp)) {
                    Event finished = current;
                    current = null;
                    if (finished == null) {
                        throw new IcsException("文件格式有误：VEVENT 结构不完整。");
                    }
                    validateEvent(finished, events.size() + 1);
                    events.add(finished);
                } else if ("VCALENDAR".equals(comp)) {
                    endedCalendar = true;
                }
                continue;
            }

            if (current == null || stack.isEmpty()
                    || !"VEVENT".equals(stack.get(stack.size() - 1))) {
                // 只读取直接位于 VEVENT 内的属性；VTIMEZONE / VALARM 之类的属性忽略。
                continue;
            }

            try {
                if ("SUMMARY".equals(name)) {
                    current.summary = unescapeText(value).trim();
                } else if ("DESCRIPTION".equals(name)) {
                    current.description = unescapeText(value).trim();
                } else if ("UID".equals(name)) {
                    current.uid = value.trim();
                } else if ("DTSTART".equals(name)) {
                    ParsedTime t = parseDateTime(value, tzid, "DTSTART");
                    current.hasStart = true;
                    current.startAllDay = t.allDay;
                    current.startYear = t.year;
                    current.startMonth = t.month;
                    current.startDay = t.day;
                    current.startMinute = t.minute;
                } else if ("DTEND".equals(name)) {
                    ParsedTime t = parseDateTime(value, tzid, "DTEND");
                    current.hasEnd = true;
                    current.endAllDay = t.allDay;
                    current.endYear = t.year;
                    current.endMonth = t.month;
                    current.endDay = t.day;
                    current.endMinute = t.minute;
                } else if ("RRULE".equals(name)) {
                    if (!value.trim().isEmpty()) current.hasRrule = true;
                }
            } catch (IcsException e) {
                throw e;
            }
        }

        if (!stack.isEmpty()) {
            throw new IcsException("日历文件不完整：缺少 END:" + stack.get(stack.size() - 1) + "。");
        }
        if (!sawCalendar || !endedCalendar) {
            throw new IcsException("不是有效的日历文件：缺少 VCALENDAR。");
        }
        if (events.isEmpty()) {
            throw new IcsException("日历文件中没有事件（VEVENT）。");
        }
        return events;
    }

    private static void validateEvent(Event ev, int index) throws IcsException {
        if (!ev.hasStart) {
            throw new IcsException("文件格式有误：第 " + index + " 个事件缺少 DTSTART。");
        }
        if (ev.hasEnd) {
            long start = momentKey(ev.startAllDay, ev.startYear, ev.startMonth, ev.startDay,
                    ev.startMinute);
            long end = momentKey(ev.endAllDay, ev.endYear, ev.endMonth, ev.endDay,
                    ev.endMinute);
            if (end < start) {
                throw new IcsException("文件格式有误：第 " + index + " 个事件的结束时间早于开始时间。");
            }
        }
    }

    private static long momentKey(boolean allDay, int year, int month, int day, int minute) {
        Calendar c = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        c.clear();
        c.set(year, month - 1, day);
        long days = c.getTimeInMillis() / 86400000L;
        return days * 1440L + (allDay ? 0 : minute);
    }

    private static ParsedTime parseDateTime(String raw, String tzid, String label)
            throws IcsException {
        String v = raw == null ? "" : raw.trim();
        if (v.isEmpty()) {
            throw new IcsException("文件格式有误：" + label + " 为空。");
        }
        Matcher fraction = FRACTION.matcher(v);
        if (fraction.find()) v = fraction.replaceAll("");
        boolean utc = false;
        if (v.endsWith("Z") || v.endsWith("z")) {
            utc = true;
            v = v.substring(0, v.length() - 1);
        }

        int year;
        int month;
        int day;
        int hour = 0;
        int minute = 0;
        int second = 0;
        boolean allDay = false;
        Matcher m;
        if ((m = DATE_BASIC.matcher(v)).matches()) {
            year = Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2));
            day = Integer.parseInt(m.group(3));
            allDay = true;
        } else if ((m = ISO_DATE.matcher(v)).matches()) {
            year = Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2));
            day = Integer.parseInt(m.group(3));
            allDay = true;
        } else if ((m = DATETIME_BASIC.matcher(v)).matches()) {
            year = Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2));
            day = Integer.parseInt(m.group(3));
            hour = Integer.parseInt(m.group(4));
            minute = Integer.parseInt(m.group(5));
            second = m.group(6) == null ? 0 : Integer.parseInt(m.group(6));
        } else if ((m = DATETIME_EXT.matcher(v)).matches()) {
            year = Integer.parseInt(m.group(1));
            month = Integer.parseInt(m.group(2));
            day = Integer.parseInt(m.group(3));
            hour = Integer.parseInt(m.group(4));
            minute = Integer.parseInt(m.group(5));
            second = m.group(6) == null ? 0 : Integer.parseInt(m.group(6));
        } else {
            throw new IcsException("文件格式有误：" + label + " 无法识别（"
                    + shorten(raw.trim()) + "）。");
        }

        if (!validDate(year, month, day)) {
            throw new IcsException("文件格式有误：" + label + " 的日期无效（"
                    + shorten(raw.trim()) + "）。");
        }
        if (allDay) {
            ParsedTime p = new ParsedTime();
            p.year = year;
            p.month = month;
            p.day = day;
            p.minute = 0;
            p.allDay = true;
            return p;
        }
        if (hour > 23 || minute > 59 || second > 60) {
            throw new IcsException("文件格式有误：" + label + " 的时间无效（"
                    + shorten(raw.trim()) + "）。");
        }
        if (second == 60) second = 59;

        if (utc || (tzid != null && !tzid.trim().isEmpty())) {
            TimeZone zone = utc ? TimeZone.getTimeZone("UTC") : resolveTimeZone(tzid);
            if (zone != null) {
                Calendar source = new GregorianCalendar(zone);
                source.clear();
                source.set(year, month - 1, day, hour, minute, second);
                source.setLenient(true);
                long millis = source.getTimeInMillis();
                Calendar local = Calendar.getInstance();
                local.setTimeInMillis(millis);
                year = local.get(Calendar.YEAR);
                month = local.get(Calendar.MONTH) + 1;
                day = local.get(Calendar.DAY_OF_MONTH);
                hour = local.get(Calendar.HOUR_OF_DAY);
                minute = local.get(Calendar.MINUTE);
            }
            // 无法识别的 TZID 按本地浮动时间处理，不抛弃事件。
        }

        ParsedTime p = new ParsedTime();
        p.year = year;
        p.month = month;
        p.day = day;
        p.minute = hour * 60 + minute;
        p.allDay = false;
        return p;
    }

    private static TimeZone resolveTimeZone(String tzid) {
        String id = tzid == null ? "" : tzid.trim();
        if (id.length() >= 2 && id.startsWith("\"") && id.endsWith("\"")) {
            id = id.substring(1, id.length() - 1);
        }
        if (id.startsWith("/")) id = id.substring(1);
        if (id.isEmpty()) return null;
        TimeZone tz = TimeZone.getTimeZone(id);
        if ("GMT".equals(tz.getID())
                && !"GMT".equalsIgnoreCase(id)
                && !"UTC".equalsIgnoreCase(id)
                && !"Etc/GMT".equalsIgnoreCase(id)) {
            boolean known = false;
            for (String available : TimeZone.getAvailableIDs()) {
                if (available.equalsIgnoreCase(id)) {
                    known = true;
                    break;
                }
            }
            if (!known) return null;
        }
        return tz;
    }

    private static String shorten(String s) {
        if (s == null) return "";
        if (s.length() <= MAX_DIAGNOSTIC_VALUE) return s;
        return s.substring(0, MAX_DIAGNOSTIC_VALUE) + "…";
    }

    private static List<String> unfold(String text) {
        List<String> out = new ArrayList<>();
        int n = text.length();
        int start = 0;
        while (start < n) {
            int end = start;
            while (end < n && text.charAt(end) != '\n' && text.charAt(end) != '\r') end++;
            String line = text.substring(start, end);
            if (end < n) {
                if (text.charAt(end) == '\r' && end + 1 < n && text.charAt(end + 1) == '\n') {
                    end += 2;
                } else {
                    end += 1;
                }
            }
            boolean continuation = !line.isEmpty()
                    && (line.charAt(0) == ' ' || line.charAt(0) == '\t');
            if (continuation && !out.isEmpty()) {
                int last = out.size() - 1;
                out.set(last, out.get(last) + line.substring(1));
            } else if (!line.isEmpty()) {
                out.add(line);
            }
            if (end <= start) break;
            start = end;
        }
        return out;
    }

    private static int findColon(String line) {
        boolean inQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                inQuote = !inQuote;
            } else if (ch == ':' && !inQuote) {
                return i;
            }
        }
        return -1;
    }

    private static List<String> splitParams(String head) {
        List<String> parts = new ArrayList<>();
        boolean inQuote = false;
        int start = 0;
        for (int i = 0; i < head.length(); i++) {
            char ch = head.charAt(i);
            if (ch == '"') {
                inQuote = !inQuote;
            } else if (ch == ';' && !inQuote) {
                parts.add(head.substring(start, i));
                start = i + 1;
            }
        }
        parts.add(head.substring(start));
        return parts;
    }

    private static String unescapeText(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                if (next == 'n' || next == 'N') out.append('\n');
                else if (next == '\\') out.append('\\');
                else if (next == ',') out.append(',');
                else if (next == ';') out.append(';');
                else if (next == ':') out.append(':');
                else out.append('\\').append(next);
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean validDate(int year, int month, int day) {
        if (year < 1 || year > 9999 || month < 1 || month > 12 || day < 1) return false;
        int max;
        switch (month) {
            case 2:
                max = isLeap(year) ? 29 : 28;
                break;
            case 4:
            case 6:
            case 9:
            case 11:
                max = 30;
                break;
            default:
                max = 31;
        }
        return day <= max;
    }

    private static boolean isLeap(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }

    private static String formatDate(int year, int month, int day) {
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day);
    }

    // ------------------------------------------------------------------ 导出

    /**
     * 生成 UTF-8 字节流可用的 .ics 文本：CRLF 换行、75 字节折行、TEXT 转义。
     *
     * @param nowMillis 用于 DTSTAMP 的时间戳（UTC 输出）
     */
    public static BuildResult build(List<PlanItem> plans, List<CountdownItem> countdowns,
                                    long nowMillis) {
        BuildResult result = new BuildResult();
        StringBuilder sb = new StringBuilder(1024);
        String stamp = formatUtcStamp(nowMillis);
        appendLine(sb, "BEGIN:VCALENDAR");
        appendLine(sb, "VERSION:2.0");
        appendLine(sb, "PRODID:" + PRODID);
        appendLine(sb, "CALSCALE:GREGORIAN");
        appendLine(sb, "METHOD:PUBLISH");
        appendLine(sb, "X-WR-CALNAME:" + escapeText("守界"));

        int planIndex = 0;
        if (plans != null) {
            for (PlanItem plan : plans) {
                planIndex++;
                if (plan == null) continue;
                int[] date = parseLocalDate(plan.startDate);
                if (date == null || plan.startMin < 0 || plan.startMin >= 1440
                        || plan.endMin <= plan.startMin) {
                    result.skippedPlans++;
                    continue;
                }
                int startHour = plan.startMin / 60;
                int startMinute = plan.startMin % 60;
                int endDayOffset = plan.endMin / 1440;
                int endMinuteOfDay = plan.endMin % 1440;
                Calendar start = new GregorianCalendar(date[0], date[1] - 1, date[2],
                        startHour, startMinute, 0);
                Calendar endDay = new GregorianCalendar(date[0], date[1] - 1, date[2]);
                endDay.add(Calendar.DAY_OF_MONTH, endDayOffset);
                Calendar end = new GregorianCalendar(
                        endDay.get(Calendar.YEAR), endDay.get(Calendar.MONTH),
                        endDay.get(Calendar.DAY_OF_MONTH),
                        endMinuteOfDay / 60, endMinuteOfDay % 60, 0);

                String repeat = plan.repeatType == null ? "" : plan.repeatType.trim()
                        .toUpperCase(Locale.US);
                String rrule = rruleFor(plan, repeat);
                boolean hasRepeat = !repeat.isEmpty() && !"NONE".equals(repeat);
                if (hasRepeat && rrule == null) result.singleOnlyRepeats++;

                String title = plan.title == null ? "" : plan.title.trim();
                if (title.isEmpty()) title = "未命名事件";

                appendLine(sb, "BEGIN:VEVENT");
                appendLine(sb, "UID:" + planUid(plan.id, planIndex));
                appendLine(sb, "DTSTAMP:" + stamp);
                appendLine(sb, "DTSTART:" + formatLocal(start));
                appendLine(sb, "DTEND:" + formatLocal(end));
                if (rrule != null) appendLine(sb, "RRULE:" + rrule);
                appendLine(sb, "SUMMARY:" + escapeText(title));
                if (plan.category != null && !plan.category.trim().isEmpty()) {
                    appendLine(sb, "CATEGORIES:" + escapeText(plan.category.trim()));
                }
                appendLine(sb, "END:VEVENT");
                result.planCount++;
            }
        }

        int countdownIndex = 0;
        if (countdowns != null) {
            for (CountdownItem item : countdowns) {
                countdownIndex++;
                if (item == null) continue;
                int[] date = parseLocalDate(item.date);
                if (date == null) {
                    result.skippedCountdowns++;
                    continue;
                }
                Calendar day = new GregorianCalendar(date[0], date[1] - 1, date[2]);
                Calendar next = new GregorianCalendar(date[0], date[1] - 1, date[2]);
                next.add(Calendar.DAY_OF_MONTH, 1);

                String title = item.title == null ? "" : item.title.trim();
                if (title.isEmpty()) title = "未命名事件";
                String note = item.note == null ? "" : item.note.trim();
                String time = item.time == null ? "" : item.time.trim();
                if (!time.isEmpty()) {
                    String timeLine = "时间：" + time;
                    note = note.isEmpty() ? timeLine : note + "\n" + timeLine;
                }

                appendLine(sb, "BEGIN:VEVENT");
                appendLine(sb, "UID:" + countdownUid(item.id, countdownIndex));
                appendLine(sb, "DTSTAMP:" + stamp);
                appendLine(sb, "DTSTART;VALUE=DATE:" + formatDateCompact(day));
                appendLine(sb, "DTEND;VALUE=DATE:" + formatDateCompact(next));
                appendLine(sb, "SUMMARY:" + escapeText(title));
                if (!note.isEmpty()) {
                    appendLine(sb, "DESCRIPTION:" + escapeText(note));
                }
                appendLine(sb, "END:VEVENT");
                result.countdownCount++;
            }
        }

        appendLine(sb, "END:VCALENDAR");
        result.ics = sb.toString();
        return result;
    }

    /** 把守界的重复类型映射成 RRULE；新增重复类型时在这里扩展即可。 */
    private static String rruleFor(PlanItem plan, String repeatType) {
        if (repeatType == null) return null;
        String r = repeatType.trim().toUpperCase(Locale.US);
        if ("DAILY".equals(r)) return "FREQ=DAILY";
        if ("WEEKDAYS".equals(r)) return "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR";
        if ("INTERVAL".equals(r)) {
            int n = plan == null ? 1 : Math.max(1, plan.repeatInterval);
            return n <= 1 ? "FREQ=DAILY" : "FREQ=DAILY;INTERVAL=" + n;
        }
        if ("WEEKLY".equals(r)) {
            String[] days = {"MO", "TU", "WE", "TH", "FR", "SA", "SU"};
            int mask = plan == null ? 0 : plan.repeatWeekdays;
            StringBuilder sb = new StringBuilder("FREQ=WEEKLY;BYDAY=");
            boolean any = false;
            for (int i = 0; i < 7; i++) {
                if ((mask & (1 << i)) != 0) {
                    if (any) sb.append(',');
                    sb.append(days[i]);
                    any = true;
                }
            }
            return any ? sb.toString() : null;
        }
        if ("MONTHLY".equals(r)) {
            int day = plan == null ? -1 : plan.repeatMonthDay;
            if (day < 1 || day > 31) return null;
            return "FREQ=MONTHLY;BYMONTHDAY=" + day;
        }
        return null;
    }

    private static String planUid(long id, int index) {
        return "shoujie-plan-" + (id > 0 ? String.valueOf(id) : "x" + index) + UID_DOMAIN;
    }

    private static String countdownUid(long id, int index) {
        return "shoujie-future-" + (id > 0 ? String.valueOf(id) : "x" + index) + UID_DOMAIN;
    }

    private static int[] parseLocalDate(String date) {
        if (date == null) return null;
        Matcher m = ISO_DATE.matcher(date.trim());
        if (!m.matches()) return null;
        int y = Integer.parseInt(m.group(1));
        int mo = Integer.parseInt(m.group(2));
        int d = Integer.parseInt(m.group(3));
        if (!validDate(y, mo, d)) return null;
        return new int[]{y, mo, d};
    }

    private static String formatUtcStamp(long millis) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US);
        c.setTimeInMillis(millis);
        return String.format(Locale.US, "%04d%02d%02dT%02d%02d%02dZ",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND));
    }

    private static String formatLocal(Calendar c) {
        return String.format(Locale.US, "%04d%02d%02dT%02d%02d%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), c.get(Calendar.SECOND));
    }

    private static String formatDateCompact(Calendar c) {
        return String.format(Locale.US, "%04d%02d%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private static String escapeText(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\') out.append("\\\\");
            else if (c == '\n') out.append("\\n");
            else if (c == '\r') {
                // \r\n 的 \n 会输出成 \n；单独的 \r 忽略，保持单行语义。
            } else if (c == ',') out.append("\\,");
            else if (c == ';') out.append("\\;");
            else out.append(c);
        }
        return out.toString();
    }

    /** 追加一行并折行：首行最多 75 字节，续行（带一个前导空格）总长最多 75 字节。 */
    private static void appendLine(StringBuilder sb, String line) {
        byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
        if (bytes.length == 0) {
            sb.append("\r\n");
            return;
        }
        int offset = 0;
        boolean first = true;
        while (offset < bytes.length) {
            int limit = first ? FOLD_LIMIT : FOLD_LIMIT - 1;
            int take = 0;
            int cursor = offset;
            while (cursor < bytes.length) {
                int len = utf8Length(bytes[cursor]);
                if (take + len > limit) break;
                take += len;
                cursor += len;
            }
            if (cursor == offset) {
                cursor = offset + 1;
            }
            if (!first) sb.append(' ');
            sb.append(new String(bytes, offset, cursor - offset, StandardCharsets.UTF_8));
            sb.append("\r\n");
            offset = cursor;
            first = false;
        }
    }

    private static int utf8Length(byte b) {
        int v = b & 0xFF;
        if (v < 0x80) return 1;
        if ((v & 0xE0) == 0xC0) return 2;
        if ((v & 0xF0) == 0xE0) return 3;
        if ((v & 0xF8) == 0xF0) return 4;
        return 1;
    }
}
