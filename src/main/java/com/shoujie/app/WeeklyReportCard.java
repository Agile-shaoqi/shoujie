package com.shoujie.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 周报 / 月报分享卡：从本机 Db 汇总真实专注数据，并用 Canvas 生成 1080×1350 的 PNG。
 *
 * 统计口径：
 * - 总专注时长：周期内（本周一至今天 / 本月 1 日至今天）每日 actual_seconds 之和，
 *   并把当前正在进行的专注实时时长计入今天（与复盘页一致）；
 * - 活跃天数：周期内专注时长 > 0 的天数；
 * - 连续专注：截至今天（今天尚未专注时算到昨天）连续专注天数，最多回看 365 天，可跨出报告周期；
 * - 分类占比：按各分类的专注时长排序，前 4 类单独展示，其余合并为「其他」；
 * - 日均：总专注时长 ÷ 周期已过天数（含今天）。
 * 不联网、不读外部数据，全部来自本机数据库。
 */
public final class WeeklyReportCard {
    public static final int WIDTH = 1080;
    public static final int HEIGHT = 1350;
    private static final String FONT = "sans-serif";
    private static final float CARD_LEFT = 64f;
    private static final float CARD_RIGHT = 1016f;
    private static final float CARD_RADIUS = 40f;

    private WeeklyReportCard() {
    }

    public static final class Day {
        public String date;
        public String label;
        public int dayOfMonth;
        public long seconds;
        public boolean today;
    }

    public static final class Category {
        public String name;
        public long seconds;
        public float percent;
        public int colorIndex;
        public boolean other;
    }

    public static final class Report {
        public boolean month;
        public String title;
        public String periodName;
        public String from;
        public String to;
        public String periodEnd;
        public String rangeLabel;
        public long totalSeconds;
        public long averageSeconds;
        public int activeDays;
        public int streakDays;
        public int elapsedDays;
        public List<Category> categories = new ArrayList<>();
        public List<Day> days = new ArrayList<>();

        public boolean hasData() {
            return totalSeconds > 0L;
        }
    }

    public static String title(boolean month) {
        return Lang.t(month ? "守界 · 本月专注" : "守界 · 本周专注");
    }

    /** 读取本机数据并汇总成一张分享卡所需的数据。 */
    public static Report collect(Context context, boolean month) {
        Report r = new Report();
        r.month = month;
        String today = Util.today();
        String from = month ? Util.monthStart(today) : Util.weekStart(today);
        String periodEnd;
        if (month) {
            Calendar end = Util.parseDate(from);
            end.add(Calendar.MONTH, 1);
            end.add(Calendar.DAY_OF_MONTH, -1);
            periodEnd = Util.formatDate(end);
        } else {
            periodEnd = Util.shiftDate(from, 6);
        }
        r.from = from;
        r.to = today;
        r.periodEnd = periodEnd;
        r.title = title(month);
        r.periodName = month ? Lang.t("本月") : Lang.t("本周");
        r.rangeLabel = rangeLabel(from, periodEnd);
        r.elapsedDays = Math.max(1, -Util.daysFromToday(from) + 1);

        Db db = Db.get(context);
        Map<String, Long> daily = new HashMap<>();
        try {
            List<Db.DayTotal> totals = db.dailyLocked(from, today);
            if (totals != null) {
                for (Db.DayTotal dt : totals) {
                    if (dt == null || dt.date == null) continue;
                    daily.put(dt.date, Math.max(0L, dt.lockedSeconds));
                }
            }
        } catch (Exception ignored) {
        }

        // 进行中的专注：实时秒数并入今天（与复盘页口径一致），结束后会由数据库落库。
        long liveSeconds = 0L;
        Db.Occurrence liveOccurrence = null;
        try {
            Db.Session active = db.activeSession();
            if (active != null) {
                long live = Util.liveSessionSeconds(active, System.currentTimeMillis());
                if (live > 0L) {
                    Db.Occurrence occ = db.getOccurrence(active.occurrenceId);
                    if (occ != null && occ.date != null
                            && occ.date.compareTo(from) >= 0 && occ.date.compareTo(today) <= 0) {
                        long old = daily.containsKey(occ.date) ? daily.get(occ.date) : 0L;
                        daily.put(occ.date, old + live);
                        liveSeconds = live;
                        liveOccurrence = occ;
                    }
                }
            }
        } catch (Exception ignored) {
        }

        // 补齐周期内每一天（未来日期为 0），同时得到总时长与活跃天数。
        Calendar cur = Util.parseDate(from);
        Calendar end = Util.parseDate(periodEnd);
        int guard = 0;
        while (!cur.after(end) && guard < 40) {
            String date = Util.formatDate(cur);
            Day d = new Day();
            d.date = date;
            d.seconds = daily.containsKey(date) ? daily.get(date) : 0L;
            d.today = date.equals(today);
            d.dayOfMonth = cur.get(Calendar.DAY_OF_MONTH);
            if (month) {
                d.label = String.valueOf(d.dayOfMonth);
            } else {
                d.label = d.today ? Lang.t("今天") : Util.weekdayShort(date);
            }
            r.days.add(d);
            r.totalSeconds += d.seconds;
            if (d.seconds > 0L) r.activeDays++;
            cur.add(Calendar.DAY_OF_MONTH, 1);
            guard++;
        }
        r.averageSeconds = r.totalSeconds / Math.max(1, r.elapsedDays);

        // 连续专注：截至今天（今天没有则从昨天起算）连续有专注记录的天数。
        Map<String, Long> history = new HashMap<>();
        try {
            String streakFrom = Util.shiftDate(today, -365);
            List<Db.DayTotal> totals = db.dailyLocked(streakFrom, today);
            if (totals != null) {
                for (Db.DayTotal dt : totals) {
                    if (dt != null && dt.date != null) {
                        history.put(dt.date, Math.max(0L, dt.lockedSeconds));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (liveOccurrence != null && liveSeconds > 0L) {
            long old = history.containsKey(liveOccurrence.date) ? history.get(liveOccurrence.date) : 0L;
            history.put(liveOccurrence.date, old + liveSeconds);
        }
        String cursor = today;
        if (!hasPositive(history, cursor)) cursor = Util.shiftDate(today, -1);
        int streak = 0;
        while (streak < 365 && hasPositive(history, cursor)) {
            streak++;
            cursor = Util.shiftDate(cursor, -1);
        }
        r.streakDays = streak;

        // 分类分布：按专注时长排序，只保留 > 0 的分类；超过 5 类时前 4 类 + 其他。
        List<Category> cats = new ArrayList<>();
        try {
            List<Db.CategorySummary> rows = db.categorySummary(from, today, Util.nowMinutes());
            boolean liveApplied = false;
            if (rows != null) {
                for (Db.CategorySummary s : rows) {
                    if (s == null) continue;
                    long sec = Math.max(0L, s.lockedSeconds);
                    if (liveOccurrence != null && liveSeconds > 0L
                            && s.categoryId == liveOccurrence.categoryId) {
                        sec += liveSeconds;
                        liveApplied = true;
                    }
                    if (sec <= 0L) continue;
                    Category c = new Category();
                    c.name = Lang.t(s.name == null ? "" : s.name);
                    c.seconds = sec;
                    cats.add(c);
                }
            }
            if (liveOccurrence != null && liveSeconds > 0L && !liveApplied) {
                Category c = new Category();
                c.name = db.categoryName(liveOccurrence.categoryId);
                c.seconds = liveSeconds;
                cats.add(c);
            }
        } catch (Exception ignored) {
        }
        Collections.sort(cats, new Comparator<Category>() {
            @Override
            public int compare(Category a, Category b) {
                if (b.seconds != a.seconds) return b.seconds > a.seconds ? 1 : -1;
                String an = a.name == null ? "" : a.name;
                String bn = b.name == null ? "" : b.name;
                return an.compareTo(bn);
            }
        });
        if (cats.size() > 5) {
            List<Category> top = new ArrayList<>();
            long otherSeconds = 0L;
            for (int i = 0; i < cats.size(); i++) {
                if (i < 4) top.add(cats.get(i));
                else otherSeconds += cats.get(i).seconds;
            }
            if (otherSeconds > 0L) {
                Category other = new Category();
                other.name = Lang.t("其他");
                other.seconds = otherSeconds;
                other.other = true;
                top.add(other);
            }
            cats = top;
        }
        for (int i = 0; i < cats.size(); i++) {
            Category c = cats.get(i);
            c.colorIndex = c.other ? 7 : Math.min(i, 6);
            c.percent = r.totalSeconds > 0L ? c.seconds / (float) r.totalSeconds : 0f;
        }
        r.categories = cats;
        return r;
    }

    private static boolean hasPositive(Map<String, Long> map, String date) {
        if (map == null || date == null) return false;
        Long v = map.get(date);
        return v != null && v > 0L;
    }

    private static String md(String date) {
        if (date == null) return "";
        Calendar c = Util.parseDate(date);
        return (c.get(Calendar.MONTH) + 1) + "月" + c.get(Calendar.DAY_OF_MONTH) + "日";
    }

    private static String rangeLabel(String from, String to) {
        Calendar a = Util.parseDate(from);
        Calendar b = Util.parseDate(to);
        int ya = a.get(Calendar.YEAR);
        int yb = b.get(Calendar.YEAR);
        String left = ya + "年" + (a.get(Calendar.MONTH) + 1) + "月"
                + a.get(Calendar.DAY_OF_MONTH) + "日";
        String right = (ya == yb ? "" : yb + "年")
                + (b.get(Calendar.MONTH) + 1) + "月" + b.get(Calendar.DAY_OF_MONTH) + "日";
        return left + " – " + right;
    }

    /** 直接按当前周期生成 1080×1350 的 PNG 位图（调用方负责在不需要时 recycle）。 */
    public static Bitmap render(Context context, boolean month) {
        return render(context, collect(context, month));
    }

    /** 把已汇总的数据绘制成 1080×1350 位图；全部文字按可用宽度自适应。 */
    public static Bitmap render(Context context, Report report) {
        if (context == null || report == null) return null;
        Skin.Palette p = Skin.palette(context, Skin.currentTone(context));
        boolean dark = p.dark;
        int ink = p.ink;
        int muted = p.muted;
        int accent = p.accentText;
        int accentFill = p.accent;
        int cardFill = dark ? 0xFF14221E : 0xFFFFFFFF;
        int cardBorder = dark ? 0x33FFFFFF : 0x141E2926;
        int track = dark ? 0x26FFFFFF : 0x121E2926;
        int shadow = dark ? 0x40000000 : 0x14000000;
        int gridColor = dark ? 0x1FFFFFFF : 0x141E2926;
        int axisColor = dark ? 0x55FFFFFF : 0x401E2926;
        int[] chartColors = {
                context.getColor(R.color.chart_1), context.getColor(R.color.chart_2),
                context.getColor(R.color.chart_3), context.getColor(R.color.chart_4),
                context.getColor(R.color.chart_5), context.getColor(R.color.chart_6),
                context.getColor(R.color.chart_7), context.getColor(R.color.chart_8)
        };

        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        // 背景：跟随应用深浅模式与强调色，带两处很淡的装饰圆。
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(0f, 0f, WIDTH, HEIGHT,
                dark ? 0xFF0E1A17 : 0xFFF5F7F5,
                dark ? 0xFF0A1210 : 0xFFE6EFEA, Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, WIDTH, HEIGHT, bgPaint);
        Paint deco = new Paint(Paint.ANTI_ALIAS_FLAG);
        deco.setColor(Skin.withAlpha(accentFill, dark ? 0x22 : 0x16));
        canvas.drawCircle(1010f, 60f, 300f, deco);
        deco.setColor(Skin.withAlpha(accentFill, dark ? 0x18 : 0x10));
        canvas.drawCircle(30f, 1300f, 250f, deco);

        // 标题与日期范围。
        drawFit(canvas, report.title, textPaint(60f, ink, true, Paint.Align.LEFT),
                CARD_LEFT, 140f, CARD_RIGHT - CARD_LEFT, 38f);
        drawFit(canvas, report.rangeLabel, textPaint(30f, muted, false, Paint.Align.LEFT),
                CARD_LEFT, 198f, CARD_RIGHT - CARD_LEFT, 22f);

        // 总览卡片：总专注时长 + 日均 + 活跃天数 / 连续专注。
        drawCard(canvas, CARD_LEFT, 236f, CARD_RIGHT, 460f, cardFill, cardBorder, shadow);
        canvas.drawText(Lang.t("总专注时长"), 108f, 294f,
                textPaint(28f, muted, false, Paint.Align.LEFT));
        drawFit(canvas, Util.formatDuration(report.totalSeconds),
                textPaint(86f, accent, true, Paint.Align.LEFT), 108f, 392f, 500f, 44f);
        canvas.drawText(Lang.t("日均") + " " + Util.formatDuration(report.averageSeconds),
                108f, 438f, textPaint(26f, muted, false, Paint.Align.LEFT));
        Paint divider = new Paint(Paint.ANTI_ALIAS_FLAG);
        divider.setColor(p.hairline);
        divider.setStrokeWidth(2f);
        canvas.drawLine(648f, 278f, 648f, 420f, divider);
        Paint statLabel = textPaint(24f, muted, false, Paint.Align.CENTER);
        Paint statValue = textPaint(48f, ink, true, Paint.Align.CENTER);
        canvas.drawText(Lang.t("活跃天数"), 729f, 306f, statLabel);
        drawFit(canvas, report.activeDays + " " + Lang.t("天"), statValue, 729f, 384f, 140f, 28f);
        canvas.drawText(Lang.t("连续专注"), 891f, 306f, statLabel);
        drawFit(canvas, report.streakDays + " " + Lang.t("天"), statValue, 891f, 384f, 140f, 28f);

        // 分类分布卡片：横向条，最多 5 行（前 4 + 其他）。
        final float catTop = 484f;
        final float catBottom = 892f;
        drawCard(canvas, CARD_LEFT, catTop, CARD_RIGHT, catBottom, cardFill, cardBorder, shadow);
        canvas.drawText(Lang.t("分类专注"), 108f, catTop + 64f,
                textPaint(34f, ink, true, Paint.Align.LEFT));
        canvas.drawText(Lang.t("按时长占比"), 972f, catTop + 62f,
                textPaint(24f, muted, false, Paint.Align.RIGHT));
        float listTop = catTop + 98f;
        float listBottom = catBottom - 20f;
        if (report.categories.isEmpty()) {
            float mid = (listTop + listBottom) / 2f;
            canvas.drawText(Lang.t("这个周期还没有专注记录"), 540f, mid - 6f,
                    textPaint(28f, muted, false, Paint.Align.CENTER));
            canvas.drawText(Lang.t("完成一次专注后，这里会出现分类分布"), 540f, mid + 40f,
                    textPaint(24f, muted, false, Paint.Align.CENTER));
        } else {
            int rows = report.categories.size();
            float listH = listBottom - listTop;
            float rowH = Math.min(60f, listH / rows);
            float startY = listTop + (listH - rowH * rows) / 2f;
            Paint namePaint = textPaint(27f, ink, false, Paint.Align.LEFT);
            Paint rightPaint = textPaint(24f, muted, false, Paint.Align.RIGHT);
            Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            trackPaint.setColor(track);
            Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            float barLeft = 108f;
            float barRight = 972f;
            for (int i = 0; i < rows; i++) {
                Category c = report.categories.get(i);
                float rowTop = startY + i * rowH;
                int pct = c.seconds > 0L ? Math.max(1, Math.round(c.percent * 100f)) : 0;
                if (pct > 100) pct = 100;
                String rightText = Util.formatDuration(c.seconds) + " · " + pct + "%";
                float rightW = rightPaint.measureText(rightText);
                canvas.drawText(rightText, barRight, rowTop + 21f, rightPaint);
                float nameMax = Math.max(80f, barRight - rightW - 28f - barLeft);
                String name = ellipsize(namePaint, c.name == null ? "" : c.name, nameMax);
                canvas.drawText(name, barLeft, rowTop + 21f, namePaint);
                float barTop = rowTop + 31f;
                float barH = 13f;
                canvas.drawRoundRect(new RectF(barLeft, barTop, barRight, barTop + barH),
                        6.5f, 6.5f, trackPaint);
                float ratio = Math.max(0f, Math.min(1f, c.percent));
                float fillW = (barRight - barLeft) * ratio;
                if (c.seconds > 0L && fillW < 14f) fillW = 14f;
                if (fillW > 0f) {
                    barPaint.setColor(chartColors[Math.max(0, c.colorIndex) % chartColors.length]);
                    canvas.drawRoundRect(new RectF(barLeft, barTop, barLeft + fillW, barTop + barH),
                            6.5f, 6.5f, barPaint);
                }
            }
        }

        // 每日专注卡片：本周 7 根柱（带数值），本月按天细柱（带日期刻度）。
        final float dayTop = 916f;
        final float dayBottom = 1192f;
        drawCard(canvas, CARD_LEFT, dayTop, CARD_RIGHT, dayBottom, cardFill, cardBorder, shadow);
        canvas.drawText(Lang.t("每日专注"), 108f, dayTop + 62f,
                textPaint(34f, ink, true, Paint.Align.LEFT));
        long maxDay = 0L;
        for (Day d : report.days) maxDay = Math.max(maxDay, d.seconds);
        if (maxDay > 0L) {
            canvas.drawText(Lang.t("单日最高") + " " + Util.formatDurationShort(maxDay), 972f, dayTop + 60f,
                    textPaint(24f, muted, false, Paint.Align.RIGHT));
        }
        float plotLeft = 108f;
        float plotRight = 972f;
        float plotTop = dayTop + 112f;
        float baseY = dayTop + 214f;
        float chartH = baseY - plotTop;
        Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        gridPaint.setColor(gridColor);
        gridPaint.setStrokeWidth(2f);
        for (int i = 1; i <= 3; i++) {
            float y = baseY - chartH * i / 3f;
            canvas.drawLine(plotLeft, y, plotRight, y, gridPaint);
        }
        Paint axisPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        axisPaint.setColor(axisColor);
        axisPaint.setStrokeWidth(3f);
        canvas.drawLine(plotLeft, baseY, plotRight, baseY, axisPaint);
        if (maxDay <= 0L) {
            canvas.drawText(Lang.t("这个周期还没有专注记录"), 540f, plotTop + chartH / 2f + 8f,
                    textPaint(28f, muted, false, Paint.Align.CENTER));
        } else if (!report.month) {
            drawWeekBars(canvas, report, maxDay, plotLeft, plotRight, plotTop, baseY, chartH,
                    accentFill, accent, muted, track, dark);
        } else {
            drawMonthBars(canvas, report, maxDay, plotLeft, plotRight, plotTop, baseY, chartH,
                    accentFill, accent, muted, track, dark);
        }

        // 底部小字。
        Paint foot = textPaint(25f, muted, false, Paint.Align.LEFT);
        canvas.drawText(Lang.t("本地生成 · 不联网"), CARD_LEFT, 1302f, foot);
        foot.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(Lang.t("数据截至") + " " + md(report.to), CARD_RIGHT, 1302f, foot);
        return bitmap;
    }

    private static void drawWeekBars(Canvas canvas, Report report, long maxDay,
                                     float plotLeft, float plotRight, float plotTop,
                                     float baseY, float chartH, int accentFill, int accentText,
                                     int muted, int trackColor, boolean dark) {
        int n = report.days.size();
        if (n <= 0) return;
        float slot = (plotRight - plotLeft) / n;
        float barW = 58f;
        Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setColor(trackColor);
        Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint valuePaint = textPaint(22f, muted, false, Paint.Align.CENTER);
        Paint labelPaint = textPaint(24f, muted, false, Paint.Align.CENTER);
        for (int i = 0; i < n; i++) {
            Day d = report.days.get(i);
            float cx = plotLeft + slot * (i + 0.5f);
            canvas.drawRoundRect(new RectF(cx - barW / 2f, baseY - 8f, cx + barW / 2f, baseY),
                    4f, 4f, trackPaint);
            if (d.seconds > 0L) {
                float h = chartH * (d.seconds / (float) maxDay);
                if (h < 12f) h = 12f;
                float topY = baseY - h;
                barPaint.setColor(d.today ? accentFill : Skin.withAlpha(accentFill, dark ? 0xB0 : 0xCC));
                float r = Math.min(16f, Math.min(barW / 2f, h / 2f));
                canvas.drawRoundRect(new RectF(cx - barW / 2f, topY, cx + barW / 2f, baseY),
                        r, r, barPaint);
                drawFit(canvas, Util.formatDurationShort(d.seconds), valuePaint, cx,
                        Math.max(plotTop - 8f, topY - 12f), slot - 12f, 16f);
            }
            labelPaint.setColor(d.today ? accentText : muted);
            labelPaint.setTypeface(Typeface.create(FONT, d.today ? Typeface.BOLD : Typeface.NORMAL));
            drawFit(canvas, d.label == null ? "" : d.label, labelPaint, cx, baseY + 36f, slot - 8f, 16f);
        }
    }

    private static void drawMonthBars(Canvas canvas, Report report, long maxDay,
                                      float plotLeft, float plotRight, float plotTop,
                                      float baseY, float chartH, int accentFill, int accentText,
                                      int muted, int trackColor, boolean dark) {
        int n = report.days.size();
        if (n <= 0) return;
        float slot = (plotRight - plotLeft) / n;
        float barW = Math.max(6f, Math.min(18f, slot * 0.62f));
        Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setColor(trackColor);
        Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint labelPaint = textPaint(20f, muted, false, Paint.Align.CENTER);
        for (int i = 0; i < n; i++) {
            Day d = report.days.get(i);
            float cx = plotLeft + slot * (i + 0.5f);
            canvas.drawRoundRect(new RectF(cx - barW / 2f, baseY - 6f, cx + barW / 2f, baseY),
                    3f, 3f, trackPaint);
            if (d.seconds > 0L) {
                float h = chartH * (d.seconds / (float) maxDay);
                if (h < 6f) h = 6f;
                float topY = baseY - h;
                barPaint.setColor(d.today ? accentFill : Skin.withAlpha(accentFill, dark ? 0xB0 : 0xCC));
                float r = Math.min(6f, Math.min(barW / 2f, h / 2f));
                canvas.drawRoundRect(new RectF(cx - barW / 2f, topY, cx + barW / 2f, baseY),
                        r, r, barPaint);
            }
            if (d.dayOfMonth == 1 || d.dayOfMonth % 5 == 0) {
                labelPaint.setColor(d.today ? accentText : muted);
                labelPaint.setTypeface(Typeface.create(FONT, d.today ? Typeface.BOLD : Typeface.NORMAL));
                drawFit(canvas, String.valueOf(d.dayOfMonth), labelPaint, cx, baseY + 36f, slot * 2.4f, 14f);
            }
        }
    }

    private static Paint textPaint(float size, int color, boolean bold, Paint.Align align) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setTextSize(size);
        p.setTypeface(Typeface.create(FONT, bold ? Typeface.BOLD : Typeface.NORMAL));
        p.setTextAlign(align);
        return p;
    }

    private static void drawCard(Canvas canvas, float left, float top, float right, float bottom,
                                 int fill, int border, int shadowColor) {
        Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadow.setColor(shadowColor);
        canvas.drawRoundRect(new RectF(left, top + 8f, right, bottom + 8f),
                CARD_RADIUS, CARD_RADIUS, shadow);
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setColor(fill);
        canvas.drawRoundRect(new RectF(left, top, right, bottom), CARD_RADIUS, CARD_RADIUS, f);
        Paint b = new Paint(Paint.ANTI_ALIAS_FLAG);
        b.setStyle(Paint.Style.STROKE);
        b.setStrokeWidth(2f);
        b.setColor(border);
        canvas.drawRoundRect(new RectF(left + 1f, top + 1f, right - 1f, bottom - 1f),
                CARD_RADIUS - 1f, CARD_RADIUS - 1f, b);
    }

    /**
     * 单行文字自适应：先缩小字号到 minSize，仍放不下再水平压缩，最多压到刚好铺满。
     * 绘制后恢复画笔原字号与缩放，方便复用。
     */
    private static void drawFit(Canvas canvas, String text, Paint paint, float x, float y,
                                float maxWidth, float minSize) {
        if (text == null) text = "";
        float size = paint.getTextSize();
        paint.setTextScaleX(1f);
        float w = paint.measureText(text);
        if (w > maxWidth && w > 0f && maxWidth > 0f) {
            float newSize = Math.max(minSize, size * maxWidth / w);
            paint.setTextSize(newSize);
            w = paint.measureText(text);
            if (w > maxWidth && w > 0f) paint.setTextScaleX(maxWidth / w);
        }
        canvas.drawText(text, x, y, paint);
        paint.setTextSize(size);
        paint.setTextScaleX(1f);
    }

    private static String ellipsize(Paint paint, String text, float maxWidth) {
        if (text == null) text = "";
        if (paint.measureText(text) <= maxWidth) return text;
        String ell = "…";
        int end = text.length();
        while (end > 0) {
            end--;
            String candidate = text.substring(0, end) + ell;
            if (paint.measureText(candidate) <= maxWidth) return candidate;
        }
        return ell;
    }
}
