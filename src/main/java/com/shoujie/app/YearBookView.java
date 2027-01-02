package com.shoujie.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.io.InputStream;
import java.util.Calendar;
import java.util.Locale;
import java.util.Random;

/**
 * A self-contained, swipeable annual report drawn directly on one canvas. It
 * deliberately uses the app's sheep, green, cream and gold instead of copying
 * any third-party layout.
 */
public final class YearBookView extends View {
    public interface Listener {
        void onClose();
        void onClaim();
        void onShare();
        void onReplay();
    }

    private static final float PAGE_H = 2400f;
    private static final float W = 1080f;
    private static final int INK = 0xFF162D25;
    private static final int DEEP = 0xFF08241E;
    private static final int GREEN = 0xFF205746;
    private static final int GREEN_LIGHT = 0xFF4E9F84;
    private static final int GOLD = 0xFFD9A44E;
    private static final int GOLD_DARK = 0xFF8C662D;
    private static final int GOLD_LIGHT = 0xFFF4DCA4;
    private static final int CORAL = 0xFFC9705A;
    private static final int MUTED = 0xFF62756A;
    private static final int PAPER = 0xFFFFFBF3;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface serif = Typeface.create("serif", Typeface.BOLD);
    private final Typeface sans = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface sansBold = Typeface.create("sans-serif", Typeface.BOLD);
    private final YearBookPolicy.Recap recap;
    private final Bitmap sheep;
    private boolean claimed;
    private Listener listener;

    private float scrollYBase;
    private float downY;
    private float startScroll;
    private boolean moved;
    private final float density;
    private final float touchSlop;
    private VelocityTracker velocity;
    private ValueAnimator animator;

    public YearBookView(Context context, YearBookPolicy.Recap recap, boolean claimed) {
        super(context);
        this.recap = recap;
        this.claimed = claimed;
        density = context.getResources().getDisplayMetrics().density;
        touchSlop = 8f * density;
        setBackgroundColor(0xFFF7F2E7);
        sheep = loadSheep(context);
    }

    private static Bitmap loadSheep(Context c) {
        try (InputStream in = c.getAssets().open("growth/stages/level_10/idle/left/00.png")) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            return null;
        }
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public void setClaimed(boolean value) {
        claimed = value;
        invalidate();
    }

    public void goFirst() {
        animateTo(0f);
    }

    /** Used when sharing: renders one page without chrome into an RGB image. */
    public Bitmap renderPage(int page) {
        Bitmap bmp = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        drawPage(c, Math.max(0, Math.min(3, page)));
        return bmp;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float sx = getWidth() / W;
        float sy = getHeight() / PAGE_H;
        canvas.save();
        canvas.scale(sx, sy);
        canvas.clipRect(0, 0, W, PAGE_H);
        float yoff = -scrollYBase;
        for (int i = 0; i < 4; i++) {
            float top = yoff + i * PAGE_H;
            if (top >= PAGE_H || top + PAGE_H <= 0) continue;
            canvas.save();
            canvas.translate(0, top);
            drawPage(canvas, i);
            canvas.restore();
        }
        canvas.restore();
        drawChrome(canvas, sx, sy);
    }

    private void drawChrome(Canvas canvas, float sx, float sy) {
        canvas.save();
        canvas.scale(sx, sy);
        float pos = Math.max(0f, Math.min(3f, scrollYBase / PAGE_H));
        int nearest = Math.round(pos);
        boolean dark = nearest == 1 || nearest == 3;
        float left = 70f, right = 1010f, gap = 10f;
        float segW = (right - left - gap * 3f) / 4f;
        for (int i = 0; i < 4; i++) {
            float a = left + i * (segW + gap);
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(dark ? 0x55FFFFFF : 0x556C7D73);
            canvas.drawRoundRect(new RectF(a, 44f, a + segW, 52f), 4f, 4f, p);
            float fill = Math.max(0f, Math.min(1f, pos - i));
            if (fill > 0f) {
                p.setColor(GOLD);
                canvas.drawRoundRect(new RectF(a, 44f, a + Math.max(8f, segW * fill), 52f), 4f, 4f, p);
            }
        }
        // Close affordance, always reachable without leaving the current page.
        p.setStyle(Paint.Style.FILL);
        p.setColor(dark ? 0x33FFFFFF : 0x22000000);
        canvas.drawCircle(1004f, 126f, 44f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(dark ? 0xFFF7F0E2 : INK);
        canvas.drawLine(989f, 111f, 1019f, 141f, p);
        canvas.drawLine(1019f, 111f, 989f, 141f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        canvas.restore();
    }

    private void drawPage(Canvas c, int page) {
        if (page == 0) drawYearPage(c);
        else if (page == 1) drawFootprintPage(c);
        else if (page == 2) drawRhythmPage(c);
        else drawBadgePage(c);
    }

    // ------------------------------------------------------------------ page 1
    private void drawYearPage(Canvas c) {
        gradient(c, 0, PAGE_H, 0xFFF9F4EA, 0xFFEDF2E5);
        halo(c, 910, 170, 440, 0x66E9C57C);
        halo(c, 130, 1800, 390, 0x443D9B81);
        brand(c, INK, "守界 · 年度生长册");
        smallCaps(c, Lang.t("年度回顾 · ") + recap.year, 74f, 220f, GOLD_DARK);

        text(c, Lang.t("这一年，"), 70f, 345f, 104f, INK, serif);
        text(c, Lang.t("每一步"), 70f, 458f, 104f, INK, serif);
        text(c, Lang.t("都算数。"), 70f, 571f, 116f, GREEN, serif);
        fitted(c, Lang.t("时间没有消失，它变成了你的日常。"), 76f, 628f, 860f, 34f, MUTED, sans);

        // Twelve-month heat map card.
        p.setShader(null);
        card(c, 50f, 674f, 1030f, 1418f, 38f, 0xF5FFFFFF, 0xFFE7DDCB);
        text(c, Lang.t("12 个月，365 个日子"), 82f, 745f, 36f, INK, sansBold);
        // Compact legend.
        text(c, Lang.t("越深越投入"), 996f, 744f, 25f, MUTED, sans, Paint.Align.RIGHT);
        heatDots(c, 880f, 724f);
        drawHeatMap(c, 82f, 786f);
        fitted(c, Lang.t("颜色越深，那一天留给专注的时间越长。"), 76f, 1467f, 900f, 28f, MUTED, sans);

        smallCaps(c, recap.year + Lang.t(" 年的关键词"), 76f, 1536f, GOLD_DARK);
        fitted(c, Lang.t(recap.keyword), 72f, 1640f, 920f, 102f, GREEN, serif);
        fitted(c, Lang.t(recap.keywordNote), 76f, 1711f, 900f, 35f, INK, sans);
        line(c, 76f, 1777f, 1004f, 1777f, 0x33756552);

        float[] cols = {218f, 540f, 862f};
        String[] values = {String.valueOf(recap.activeDays), YearBookPolicy.hoursText(recap.totalSeconds),
                String.valueOf(recap.longestStreak)};
        String[] labels = {Lang.t("专注天数"), Lang.t("专注小时"), Lang.t("最长连续")};
        for (int i = 0; i < 3; i++) {
            fittedCenter(c, values[i], cols[i], 1915f, 260f, 94f, INK, serif);
            fittedCenter(c, labels[i], cols[i], 1974f, 265f, 30f, MUTED, sans);
        }
        footer(c, 2220f, INK, MUTED, "01");
    }

    private void heatDots(Canvas c, float x, float y) {
        int[] colors = {0xFFEFE5D3, 0xFFBBDAC7, 0xFF75B698, 0xFF3D8B70, 0xFFD39B4F};
        for (int i = 0; i < 5; i++) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(colors[i]);
            c.drawRoundRect(new RectF(x + i * 23f, y - 14f, x + i * 23f + 15f, y + 1f), 4f, 4f, p);
        }
    }

    private void drawHeatMap(Canvas c, float left, float top) {
        int[] colors = {0xFFEFE5D3, 0xFFBBDAC7, 0xFF75B698, 0xFF3D8B70, 0xFFD39B4F};
        Calendar cal = Calendar.getInstance(Locale.ROOT);
        float colW = 233f;
        float cell = 21f;
        float gap = 4f;
        float gridW = cell * 6f + gap * 5f;
        for (int m = 0; m < 12; m++) {
            int col = m % 4;
            int row = m / 4;
            float baseX = left + col * colW;
            float baseY = top + row * 198f;
            text(c, String.format(Locale.ROOT, "%02d", m + 1), baseX + 4f, baseY + 26f,
                    25f, MUTED, sansBold);
            cal.clear();
            cal.set(recap.year, m, 1);
            int firstDow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            int days = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
            float gx = baseX + (colW - 14f - gridW) / 2f;
            float gy = baseY + 36f;
            for (int d = 1; d <= days; d++) {
                String date = String.format(Locale.ROOT, "%04d-%02d-%02d", recap.year, m + 1, d);
                int di = YearBookPolicy.dayOfYear(date);
                int level = di >= 0 && di < recap.dailySeconds.length
                        ? YearBookPolicy.heatLevel(recap.dailySeconds[di]) : 0;
                int slot = firstDow + d - 1;
                float x = gx + (slot / 7) * (cell + gap);
                float y = gy + (slot % 7) * (cell + gap);
                p.setStyle(Paint.Style.FILL);
                p.setColor(colors[level]);
                c.drawRoundRect(new RectF(x, y, x + cell, y + cell), 5f, 5f, p);
            }
        }
    }

    // ------------------------------------------------------------------ page 2
    private void drawFootprintPage(Canvas c) {
        gradient(c, 0, PAGE_H, 0xFF0B2A23, 0xFF163F35);
        halo(c, 850, 370, 460, 0x44D9A44E);
        halo(c, 180, 2050, 460, 0x334C9C82);
        stars(c, 2026, 0xFFF4DCA4);
        brand(c, 0xFFF8F1E2, "守界 · 年度生长册");
        smallCaps(c, recap.year + Lang.t(" · 专注足迹"), 74f, 214f, GOLD_LIGHT);
        text(c, Lang.t("每一次坐下，"), 70f, 330f, 88f, 0xFFFFF8EA, serif);
        text(c, Lang.t("都在这里亮过。"), 70f, 433f, 88f, GOLD_LIGHT, serif);
        fitted(c, Lang.t("一年的专注轨迹，按日期落在时间轴上。"), 76f, 498f, 890f, 31f, 0xFFB8CEC3, sans);

        float left = 96f, right = 984f, base = 1160f, top = 620f;
        for (int m = 0; m < 12; m++) {
            float x = left + (right - left) * m / 11.5f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f);
            p.setColor(0x22FFFFFF);
            c.drawLine(x, top, x, base, p);
        }
        p.setColor(0x66FFFFFF);
        p.setStrokeWidth(2f);
        c.drawLine(left, base, right, base, p);
        float[] ticks = {left, left + (right - left) * 0.27f, left + (right - left) * 0.54f, left + (right - left) * 0.82f};
        String[] tickLabels = {"01", "04", "07", "10"};
        for (int i = 0; i < ticks.length; i++) {
            text(c, tickLabels[i], ticks[i], base + 38f, 24f, 0x99B8CEC3, sansBold);
        }
        if (recap.entries.isEmpty()) {
            text(c, Lang.t("这一页，还在等第一颗星。"), 540f, 860f, 42f, 0xFFF8F1E2, serif, Paint.Align.CENTER);
            text(c, Lang.t("完成一次专注，它就会亮起来。"), 540f, 922f, 30f, 0xFFB8CEC3, sans, Paint.Align.CENTER);
        } else {
            long max = Math.max(1L, recap.longestSessionSeconds);
            int daysInYear = YearBookPolicy.daysInYear(recap.year);
            for (YearBookPolicy.Entry e : recap.entries) {
                int day = YearBookPolicy.dayOfYear(e.date);
                if (day < 0) continue;
                float x = left + (right - left) * Math.min(1f, (day + e.hour / 24f) / daysInYear);
                float ratio = (float) Math.sqrt(Math.min(1f, e.seconds / (float) max));
                float y = base - 44f - ratio * (base - top - 70f);
                int col = e.completed ? 0xFF69C2A4 : (e.seconds >= max * 0.55f ? 0xFFE5B35D : 0xFFE0866F);
                float radius = 5.5f + ratio * 5f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(withAlpha(col, 36));
                c.drawCircle(x, y, radius + 10f, p);
                p.setColor(withAlpha(col, 235));
                c.drawCircle(x, y, radius, p);
                p.setColor(0xAAFFFFFF);
                c.drawCircle(x - radius * 0.25f, y - radius * 0.25f, radius * 0.24f, p);
            }
            text(c, Lang.t("每一颗，都是你认真坐下来的片刻。"), 540f, 1238f, 27f, 0x99B8CEC3, sans, Paint.Align.CENTER);
        }

        float[] divider = {1372f, 1608f, 1842f};
        for (float y : divider) line(c, 76f, y, 1004f, y, 0x33FFFFFF);
        bigStatRow(c, 1482f, String.valueOf(recap.completionPercent), "%",
                Lang.t("的专注，"), Lang.t(recap.completionPercent >= 100
                        ? "你都稳稳坚持到了最后" : "按自己的节奏走到了收尾"));
        bigStatRow(c, 1716f, String.valueOf(Math.round(recap.longestSessionSeconds / 60f)), Lang.t("分钟"),
                Lang.t("是你最长的一次专注，"), Lang.t("一口气没有停"));
        bigStatRow(c, 1950f, String.valueOf(recap.totalSessions), Lang.t("次"),
                Lang.t("专注，"), Lang.t("每一次都是你自己按下的开始"));
        fitted(c, Lang.t("不催你更快，只愿你每一次开始，都更靠近自己。"),
                76f, 2082f, 920f, 30f, 0xFFB8CEC3, sans);
        footerDark(c, "02");
    }

    private void bigStatRow(Canvas c, float baseline, String number, String suffix,
                            String line1, String line2) {
        text(c, number, 76f, baseline, 82f, 0xFFF8F1E2, serif);
        float nw = p.measureText(number);
        text(c, suffix, 76f + nw + 14f, baseline - 4f, 32f, GOLD_LIGHT, sansBold);
        float rx = 400f;
        fitted(c, line1, rx, baseline - 26f, 580f, 35f, 0xFFD5E1D9, sans);
        fitted(c, line2, rx, baseline + 23f, 580f, 35f, 0xFFFFF8EA, sansBold);
    }

    // ------------------------------------------------------------------ page 3
    private void drawRhythmPage(Canvas c) {
        gradient(c, 0, PAGE_H, 0xFFF0F7F1, 0xFFF8F1E5);
        halo(c, 870, 720, 430, 0x33E8C57C);
        halo(c, 130, 1770, 440, 0x333B9A80);
        brand(c, INK, "守界 · 年度生长册");
        smallCaps(c, recap.year + Lang.t(" · 昼夜与作息"), 74f, 214f, GOLD_DARK);
        text(c, Lang.t("你的每一小时，"), 70f, 330f, 88f, INK, serif);
        text(c, Lang.t("都有自己的光。"), 70f, 433f, 88f, GREEN, serif);
        fitted(c, Lang.t("把专注放回一天的节律里，找到更适合自己的时刻。"), 76f, 500f, 910f, 31f, MUTED, sans);
        drawHourDial(c, 540f, 856f);

        card(c, 50f, 1205f, 1030f, 1690f, 36f, 0xF2FFFFFF, 0xFFE6DBC8);
        text(c, Lang.t("早起与晚安，也在认真生活。"), 82f, 1280f, 37f, INK, sansBold);
        fitted(c, recap.year + Lang.t(" 年，你用两个小仪式，把日子轻轻框住。"), 82f, 1334f, 900f, 28f, MUTED, sans);
        drawRoutineHours(c, 82f, 1372f, 440f, 270f, true);
        drawRoutineHours(c, 558f, 1372f, 440f, 270f, false);

        text(c, Lang.t("今年的投入高峰"), 76f, 1770f, 30f, MUTED, sansBold);
        String focusPeak = recap.peakHour < 0 ? Lang.t("还没有记录")
                : String.format(Locale.ROOT, "%02d:00", recap.peakHour);
        String monthPeak = recap.peakMonth < 0 ? Lang.t("还没有记录")
                : String.format(Locale.ROOT, "%02d", recap.peakMonth + 1) + Lang.t(" 月");
        String dayPeak = dayPeakText();
        text(c, focusPeak, 76f, 1862f, 65f, INK, serif);
        text(c, Lang.t("最常开始专注"), 76f, 1912f, 27f, MUTED, sans);
        text(c, monthPeak, 405f, 1862f, 65f, GREEN, serif);
        text(c, Lang.t("最投入的月份"), 405f, 1912f, 27f, MUTED, sans);
        fitted(c, dayPeak, 738f, 1862f, 270f, 65f, GOLD_DARK, serif);
        text(c, Lang.t("最专注的一天"), 738f, 1912f, 27f, MUTED, sans);
        line(c, 76f, 1952f, 1004f, 1952f, 0x33756552);
        fitted(c, Lang.t("早起 ") + recap.routineWakeDays + Lang.t(" 天 · 最长连续 ")
                + recap.routineWakeLongest + Lang.t(" 天    晚安 ") + recap.routineSleepDays
                + Lang.t(" 天 · 最长连续 ") + recap.routineSleepLongest + Lang.t(" 天"),
                76f, 2022f, 920f, 32f, INK, sansBold);
        fitted(c, Lang.t("作息打卡是这一年新长出来的小习惯，不算进任务完成率。"),
                76f, 2080f, 920f, 28f, MUTED, sans);
        footer(c, 2220f, INK, MUTED, "03");
    }

    private void drawHourDial(Canvas c, float cx, float cy) {
        float r = 210f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFDDECE3);
        c.drawCircle(cx, cy, r, p);
        long max = 1L;
        for (long s : recap.hourSeconds) if (s > max) max = s;
        RectF box = new RectF(cx - r, cy - r, cx + r, cy + r);
        for (int h = 0; h < 24; h++) {
            long sec = recap.hourSeconds[h];
            if (sec <= 0L) continue;
            float ratio = (float) Math.sqrt(sec / (float) max);
            int base = h < 6 ? 0xFF6275A8 : h < 12 ? 0xFFD6A04D : h < 18 ? 0xFF4C9C80 : 0xFFCF7A62;
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(base, 60 + Math.round(195 * ratio)));
            c.drawArc(box, -90f + h * 15f + 0.8f, 13.4f, true, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFAF6EC);
        c.drawCircle(cx, cy, 136f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(0x337D8E80);
        c.drawCircle(cx, cy, 138f, p);
        String peak = recap.peakHour < 0 ? "--:--" : String.format(Locale.ROOT, "%02d:00", recap.peakHour);
        fittedCenter(c, peak, cx, cy + 13f, 220f, 53f, INK, serif);
        fittedCenter(c, Lang.t("最常开始专注"), cx, cy + 56f, 230f, 25f, MUTED, sans);
        text(c, "00", cx, cy - r - 18f, 25f, MUTED, sansBold, Paint.Align.CENTER);
        text(c, "06", cx + r + 20f, cy + 9f, 25f, MUTED, sansBold);
        text(c, "12", cx, cy + r + 44f, 25f, MUTED, sansBold, Paint.Align.CENTER);
        text(c, "18", cx - r - 20f, cy + 9f, 25f, MUTED, sansBold, Paint.Align.RIGHT);
    }

    private void drawRoutineHours(Canvas c, float l, float t, float w, float h, boolean wake) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(wake ? 0xFFFFF3DD : 0xFF203650);
        c.drawRoundRect(new RectF(l, t, l + w, t + h), 24f, 24f, p);
        int titleColor = wake ? 0xFF805F2F : 0xFFE6CF97;
        int valueColor = wake ? 0xFF32281C : 0xFFFFF8EA;
        int subColor = wake ? 0xFF806845 : 0xFFBDCCE0;
        text(c, Lang.t(wake ? "早起" : "晚安"), l + 26f, t + 44f, 29f, titleColor, sansBold);
        text(c, String.valueOf(wake ? recap.routineWakeDays : recap.routineSleepDays),
                l + 24f, t + 130f, 76f, valueColor, serif);
        float nw = p.measureText(String.valueOf(wake ? recap.routineWakeDays : recap.routineSleepDays));
        text(c, Lang.t("天"), l + 34f + nw, t + 127f, 29f, subColor, sansBold);
        int longest = wake ? recap.routineWakeLongest : recap.routineSleepLongest;
        text(c, Lang.t("最长连续 ") + longest + Lang.t(" 天"), l + 26f, t + 199f, 27f, subColor, sans);
        text(c, Lang.t("每一次记录，都是认真生活的证据。"), l + 26f, t + 243f, 24f, subColor, sans);
    }

    // ------------------------------------------------------------------ page 4
    private void drawBadgePage(Canvas c) {
        gradient(c, 0, PAGE_H, 0xFF0B2821, 0xFF051612);
        stars(c, 2027, 0xFFF4DCA4);
        halo(c, 540f, 816f, 430f, 0x66E2B15B);
        brand(c, 0xFFF8F1E2, "守界 · 年度生长册");
        smallCaps(c, recap.year + Lang.t(" · 年度纪念章"), 74f, 212f, GOLD_LIGHT);
        text(c, Lang.t("把这一年，"), 70f, 310f, 82f, 0xFFFFF8EA, serif);
        text(c, Lang.t("收进一枚徽章里。"), 70f, 400f, 82f, GOLD_LIGHT, serif);
        drawMedallion(c, 540f, 822f);
        fitted(c, Lang.t(claimed ? "已收下 · 它会在你的年度回顾里一直亮着。"
                : "收下它，提醒自己：认真生活过的日子，会留下光。"),
                540f, 1180f, 900f, 34f, 0xFFF4E3C1, sans, Paint.Align.CENTER);
        fitted(c, recap.year + Lang.t(" 年的关键词 · ") + Lang.t(recap.keyword),
                540f, 1242f, 900f, 32f, GOLD_LIGHT, sansBold, Paint.Align.CENTER);

        roundButton(c, 130f, 1320f, 950f, 1456f, claimed ? 0x221E5B49 : 0xFFE1B25C,
                claimed ? GOLD_LIGHT : 0xFF1C2A23, claimed ? GOLD : 0x00000000,
                claimed ? Lang.t("已收下 · ") + recap.year + Lang.t(" 年度徽章")
                        : Lang.t("收下 ") + recap.year + Lang.t(" 年度徽章"), 42f);
        roundButton(c, 130f, 1498f, 526f, 1608f, 0x221E5B49, 0xFFFFF8EA, 0xAA7D9A88,
                Lang.t("生成分享卡"), 34f);
        roundButton(c, 554f, 1498f, 950f, 1608f, 0x221E5B49, 0xFFFFF8EA, 0xAA7D9A88,
                Lang.t("再看一遍"), 34f);
        fitted(c, Lang.t(claimed ? "已收下 · 可按上滑回到第一页" : "别急着跳过，先把这一页留给自己。"),
                540f, 1692f, 900f, 27f, 0x99C5D8CC, sans, Paint.Align.CENTER);
        footerDark(c, "last");
    }

    private void drawMedallion(Canvas c, float cx, float cy) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFE7C377);
        c.drawCircle(cx, cy, 256f, p);
        p.setColor(0xFFF7E8C4);
        c.drawCircle(cx, cy, 242f, p);
        p.setColor(0xFF123A30);
        c.drawCircle(cx, cy, 218f, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4f);
        p.setColor(0xFFD6A653);
        c.drawCircle(cx, cy, 205f, p);
        p.setStrokeWidth(2f);
        p.setColor(0x88E7C377);
        c.drawCircle(cx, cy, 236f, p);
        if (sheep != null) {
            float sw = 257f;
            float sh = sw * sheep.getHeight() / sheep.getWidth();
            RectF dst = new RectF(cx - sw / 2f, cy - sh / 2f - 26f, cx + sw / 2f, cy + sh / 2f - 26f);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x33F7E8C4);
            c.drawOval(new RectF(cx - 108f, cy + 82f, cx + 108f, cy + 106f), p);
            p.setAlpha(255);
            c.drawBitmap(sheep, null, dst, p);
        }
        text(c, recap.year + Lang.t(" · 生长纪念"), cx, cy + 132f, 29f, GOLD_LIGHT, sansBold, Paint.Align.CENTER);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8.0 + 0.39;
            float x = cx + (float) Math.cos(a) * 228f;
            float y = cy + (float) Math.sin(a) * 228f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(i % 2 == 0 ? GOLD_LIGHT : GOLD);
            c.drawCircle(x, y, i % 2 == 0 ? 4.5f : 3.2f, p);
        }
    }

    // ------------------------------------------------------------------ helpers
    private String dayPeakText() {
        if (recap.peakDayOfYear < 0) return "--";
        try {
            Calendar c = Calendar.getInstance(Locale.ROOT);
            c.clear();
            c.set(recap.year, Calendar.JANUARY, 1);
            c.add(Calendar.DAY_OF_YEAR, recap.peakDayOfYear);
            return String.format(Locale.ROOT, "%02d.%02d", c.get(Calendar.MONTH) + 1,
                    c.get(Calendar.DAY_OF_MONTH));
        } catch (RuntimeException e) {
            return "--";
        }
    }

    private void gradient(Canvas c, float top, float bottom, int c1, int c2) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(0f, top, 0f, bottom, c1, c2, Shader.TileMode.CLAMP));
        c.drawRect(0f, top, W, bottom, p);
        p.setShader(null);
    }

    private void halo(Canvas c, float cx, float cy, float radius, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(cx, cy, radius,
                new int[]{color, withAlpha(color & 0xFFFFFF, 0)}, new float[]{0f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, radius, p);
        p.setShader(null);
    }

    private void stars(Canvas c, long seed, int color) {
        Random r = new Random(seed);
        for (int i = 0; i < 56; i++) {
            float x = r.nextFloat() * W;
            float y = 90f + r.nextFloat() * 2100f;
            float rad = 1.5f + r.nextFloat() * 3.4f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(withAlpha(color, 20 + r.nextInt(70)));
            c.drawCircle(x, y, rad, p);
        }
    }

    private void card(Canvas c, float l, float t, float r, float b, float radius,
                      int fill, int stroke) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(fill);
        c.drawRoundRect(new RectF(l, t, r, b), radius, radius, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(stroke);
        c.drawRoundRect(new RectF(l, t, r, b), radius, radius, p);
    }

    private void roundButton(Canvas c, float l, float t, float r, float b, int fill,
                             int textColor, int stroke, String label, float size) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(fill);
        c.drawRoundRect(new RectF(l, t, r, b), 68f, 68f, p);
        if (stroke != 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(stroke);
            c.drawRoundRect(new RectF(l, t, r, b), 68f, 68f, p);
        }
        fittedCenter(c, label, (l + r) / 2f, (t + b) / 2f + size * 0.35f, r - l - 40f, size, textColor, sansBold);
    }

    private void brand(Canvas c, int color, String s) {
        text(c, s, 76f, 126f, 31f, color, serif);
    }

    private void smallCaps(Canvas c, String s, float x, float y, int color) {
        fitted(c, s, x, y, 850f, 32f, color, sansBold);
    }

    private void footer(Canvas c, float baseline, int brandColor, int hintColor, String page) {
        text(c, "守界 · " + Lang.t("每一次专注，都算数。"), 76f, baseline, 28f, brandColor, serif);
        String tail = "last".equals(page) ? Lang.t("留住这一页") : Lang.t("上滑继续");
        String shown = "last".equals(page) ? "04" : page;
        text(c, shown + " / 04  ·  " + tail, 1004f, baseline, 25f, hintColor, sans, Paint.Align.RIGHT);
    }

    private void footerDark(Canvas c, String page) {
        text(c, "守界 · " + Lang.t("每一次专注，都算数。"), 76f, 2220f, 28f, 0xFFE7D9BD, serif);
        String tail = "last".equals(page) ? Lang.t("留住这一页") : Lang.t("上滑继续");
        String shown = "last".equals(page) ? "04" : page;
        text(c, shown + " / 04  ·  " + tail, 1004f, 2220f, 25f, 0xFF9DB9AC, sans, Paint.Align.RIGHT);
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2, int color) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setColor(color);
        c.drawLine(x1, y1, x2, y2, p);
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, Typeface tf) {
        text(c, s, x, y, size, color, tf, Paint.Align.LEFT);
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, Typeface tf, Paint.Align align) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(color);
        p.setTextSize(size);
        p.setTypeface(tf);
        p.setTextAlign(align);
        c.drawText(s, x, y, p);
    }

    private void fitted(Canvas c, String s, float x, float y, float maxWidth, float size,
                        int color, Typeface tf) {
        fitted(c, s, x, y, maxWidth, size, color, tf, Paint.Align.LEFT);
    }

    private void fitted(Canvas c, String s, float x, float y, float maxWidth, float size,
                        int color, Typeface tf, Paint.Align align) {
        float actual = size;
        p.setTypeface(tf);
        p.setTextSize(actual);
        float width = p.measureText(s);
        if (width > maxWidth && width > 0f) {
            actual = Math.max(18f, actual * maxWidth / width);
        }
        text(c, s, x, y, actual, color, tf, align);
    }

    private void fittedCenter(Canvas c, String s, float cx, float baseline, float maxWidth,
                              float size, int color, Typeface tf) {
        float actual = size;
        p.setTypeface(tf);
        p.setTextSize(actual);
        float width = p.measureText(s);
        if (width > maxWidth && width > 0f) actual = Math.max(16f, actual * maxWidth / width);
        text(c, s, cx, baseline, actual, color, tf, Paint.Align.CENTER);
    }

    private static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ touch
    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        float sy = getHeight() / PAGE_H;
        if (sy <= 0f) return false;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (animator != null) animator.cancel();
                if (velocity != null) velocity.recycle();
                velocity = VelocityTracker.obtain();
                velocity.addMovement(ev);
                downY = ev.getY();
                startScroll = scrollYBase;
                moved = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (velocity != null) velocity.addMovement(ev);
                if (Math.abs(ev.getY() - downY) > touchSlop) moved = true;
                if (moved) {
                    scrollYBase = clamp(startScroll + (downY - ev.getY()) / sy, 0f, PAGE_H * 3f);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (velocity != null) {
                    velocity.addMovement(ev);
                    float vy = velocity.getYVelocity();
                    velocity.recycle();
                    velocity = null;
                    if (!moved) {
                        performClick();
                        handleTap(ev.getX(), ev.getY());
                    } else {
                        float delta = scrollYBase - startScroll;
                        int basePage = Math.round(startScroll / PAGE_H);
                        if (delta > PAGE_H * 0.16f || vy < -850f) basePage++;
                        else if (delta < -PAGE_H * 0.16f || vy > 850f) basePage--;
                        animateTo(clamp(basePage, 0, 3) * PAGE_H);
                    }
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (velocity != null) {
                    velocity.recycle();
                    velocity = null;
                }
                animateTo(clamp(Math.round(scrollYBase / PAGE_H), 0, 3) * PAGE_H);
                return true;
            default:
                return super.onTouchEvent(ev);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void handleTap(float x, float y) {
        float sx = getWidth() / W;
        float sy = getHeight() / PAGE_H;
        float bx = x / sx;
        float by = y / sy;
        int page = clamp(Math.round(scrollYBase / PAGE_H), 0, 3);
        if (Math.hypot(bx - 1004f, by - 126f) < 64f) {
            if (listener != null) listener.onClose();
            return;
        }
        if (page == 3) {
            if (bx >= 130f && bx <= 950f && by >= 1320f && by <= 1456f) {
                if (listener != null) listener.onClaim();
            } else if (bx >= 130f && bx <= 526f && by >= 1498f && by <= 1608f) {
                if (listener != null) listener.onShare();
            } else if (bx >= 554f && bx <= 950f && by >= 1498f && by <= 1608f) {
                if (listener != null) listener.onReplay();
            }
        }
    }

    private void animateTo(float target) {
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(scrollYBase, target);
        animator.setDuration(300);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            scrollYBase = (Float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
