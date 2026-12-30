package com.shoujie.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.List;

/** 1080×1350 growth weekly/monthly share card, with the same visual language as the focus report. */
public final class GrowthReportCard {
    public static final int WIDTH = 1080;
    public static final int HEIGHT = 1350;
    private static final float LEFT = 64f;
    private static final float RIGHT = 1016f;
    private static final float RADIUS = 40f;

    private GrowthReportCard() {}

    public static String title(boolean month) {
        return title(month ? 1 : 0);
    }

    public static String title(int mode) {
        if (mode >= 2) return Lang.t("守界 · 小羊成长年报");
        return Lang.t(mode == 1 ? "守界 · 小羊成长月报" : "守界 · 小羊成长周报");
    }

    public static Bitmap render(Context context, boolean month) {
        return render(context, Growth.period(context, month ? 1 : 0));
    }

    public static Bitmap render(Context context, int mode) {
        return render(context, Growth.period(context, mode));
    }

    public static Bitmap render(Context context, Growth.Period report) {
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

        Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0, 0, WIDTH, HEIGHT,
                dark ? 0xFF0E1A17 : 0xFFF5F7F5,
                dark ? 0xFF0A1210 : 0xFFE6EFEA, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, WIDTH, HEIGHT, bg);
        Paint deco = new Paint(Paint.ANTI_ALIAS_FLAG);
        deco.setColor(Skin.withAlpha(accentFill, dark ? 0x22 : 0x16));
        canvas.drawCircle(1010f, 60f, 300f, deco);
        deco.setColor(Skin.withAlpha(accentFill, dark ? 0x18 : 0x10));
        canvas.drawCircle(30f, 1300f, 250f, deco);

        drawFit(canvas, report.title, paint(58f, ink, true, Paint.Align.LEFT), LEFT, 140f, RIGHT - LEFT, 36f);
        drawFit(canvas, report.rangeLabel, paint(30f, muted, false, Paint.Align.LEFT), LEFT, 198f, RIGHT - LEFT, 22f);

        // Header: sheep, name, level and lifetime XP progress.
        drawCard(canvas, LEFT, 236f, RIGHT, 472f, cardFill, cardBorder, shadow);
        drawFit(canvas, report.name, paint(46f, ink, true, Paint.Align.LEFT), 108f, 318f, 660f, 30f);
        drawFit(canvas, Lang.t("等级") + " Lv." + report.level + "  ·  "
                        + Growth.title(context) + "  ·  "
                        + Growth.personalityLabel(Growth.personality(context)),
                paint(27f, accent, true, Paint.Align.LEFT), 108f, 382f, 660f, 18f);
        float barLeft = 108f, barRight = 700f, barTop = 414f, barH = 14f;
        Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG); trackP.setColor(track);
        canvas.drawRoundRect(new RectF(barLeft, barTop, barRight, barTop + barH), 7f, 7f, trackP);
        float frac = Math.max(0f, Math.min(1f, report.levelProgress));
        if (frac > 0f) {
            Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG); fillP.setColor(accentFill);
            canvas.drawRoundRect(new RectF(barLeft, barTop, barLeft + (barRight - barLeft) * frac,
                    barTop + barH), 7f, 7f, fillP);
        }
        canvas.drawText(Lang.t("经验") + " " + report.totalExp + " / " + report.nextLevelExp,
                108f, 456f, paint(24f, muted, false, Paint.Align.LEFT));
        drawAvatar(context, canvas, 806f, 272f, 150f, 34f);

        // This period's four numbers.
        drawCard(canvas, LEFT, 494f, RIGHT, 734f, cardFill, cardBorder, shadow);
        drawMetric(canvas, 175f, 548f, 638f, Lang.t("专注时长"), Util.formatDuration(report.focusSeconds),
                ink, muted, accent);
        drawMetric(canvas, 415f, 548f, 638f, Lang.t("计划完成"), String.valueOf(report.planDone),
                ink, muted, accent);
        drawMetric(canvas, 655f, 548f, 638f, Lang.t("打卡完成"), String.valueOf(report.checkinDone),
                ink, muted, accent);
        drawMetric(canvas, 895f, 548f, 638f, Lang.t("获得经验"), String.valueOf(report.periodExp),
                ink, muted, accent);

        // Overall growth state.
        drawCard(canvas, LEFT, 758f, RIGHT, 990f, cardFill, cardBorder, shadow);
        drawMetric(canvas, 175f, 812f, 902f, Lang.t("活跃天数"), report.activeDays + " " + Lang.t("天"),
                ink, muted, accent);
        drawMetric(canvas, 415f, 812f, 902f, Lang.t("连续成长"), report.streakDays + " " + Lang.t("天"),
                ink, muted, accent);
        drawMetric(canvas, 655f, 812f, 902f, Lang.t("当前等级"), "Lv." + report.level,
                ink, muted, accent);
        drawMetric(canvas, 895f, 812f, 902f, Lang.t("累计经验"), String.valueOf(report.totalExp),
                ink, muted, accent);

        // Recent milestones, if any.
        drawCard(canvas, LEFT, 1014f, RIGHT, 1238f, cardFill, cardBorder, shadow);
        canvas.drawText(Lang.t("最近的里程碑"), 108f, 1070f, paint(30f, ink, true, Paint.Align.LEFT));
        List<Growth.Milestone> milestones = Growth.milestones(context);
        if (milestones == null || milestones.isEmpty()) {
            canvas.drawText(Lang.t("这个周期还没有成长记录"), 108f, 1136f,
                    paint(26f, muted, false, Paint.Align.LEFT));
            canvas.drawText(Lang.t("完成一次专注或计划，小羊就会记下来"), 108f, 1178f,
                    paint(24f, muted, false, Paint.Align.LEFT));
        } else {
            int count = Math.min(3, milestones.size());
            for (int i = 0; i < count; i++) {
                Growth.Milestone m = milestones.get(i);
                float y = 1120f + i * 40f;
                String date = m.date == null || m.date.isEmpty() ? "" : Util.dateLabel(m.date);
                drawFit(canvas, date, paint(22f, muted, false, Paint.Align.LEFT), 108f, y, 230f, 16f);
                drawFit(canvas, m.title, paint(25f, ink, false, Paint.Align.LEFT), 356f, y, 600f, 18f);
            }
        }

        Paint foot = paint(24f, muted, false, Paint.Align.LEFT);
        canvas.drawText(Lang.t("本地生成 · 不联网"), LEFT, 1302f, foot);
        foot.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(Lang.t("数据截至") + " " + report.to.substring(5), RIGHT, 1302f, foot);
        return bitmap;
    }

    private static void drawMetric(Canvas canvas, float cx, float labelY, float valueY,
                                   String label, String value, int ink, int muted, int accent) {
        Paint lp = paint(25f, muted, false, Paint.Align.CENTER);
        Paint vp = paint(42f, ink, true, Paint.Align.CENTER);
        canvas.drawText(label, cx, labelY, lp);
        drawFit(canvas, value, vp, cx, valueY, 200f, 26f);
    }

    private static void drawAvatar(Context context, Canvas canvas, float left, float top,
                                   float size, float radius) {
        Bitmap bmp = Growth.loadAssetBitmap(context,
                "growth/card/" + Growth.periodKey(Growth.period(context)) + ".png");
        if (bmp == null) return;
        RectF dst = new RectF(left, top, left + size, top + size);
        Path clip = new Path();
        clip.addRoundRect(dst, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        int sw = Math.min(bmp.getWidth(), bmp.getHeight());
        Rect src = new Rect((bmp.getWidth() - sw) / 2, (bmp.getHeight() - sw) / 2,
                (bmp.getWidth() + sw) / 2, (bmp.getHeight() + sw) / 2);
        canvas.drawBitmap(bmp, src, dst, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
        canvas.restore();
        Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(4f);
        border.setColor(Skin.withAlpha(Skin.isDarkMode(context) ? 0xFFFFFFFF : 0xFFFFFFFF, 0xB0));
        canvas.drawRoundRect(dst, radius, radius, border);
    }

    private static Paint paint(float size, int color, boolean bold, Paint.Align align) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setTextSize(size);
        p.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        p.setTextAlign(align);
        return p;
    }

    private static void drawCard(Canvas canvas, float left, float top, float right, float bottom,
                                 int fill, int border, int shadow) {
        Paint shadowP = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowP.setColor(shadow);
        canvas.drawRoundRect(new RectF(left, top + 8f, right, bottom + 8f), RADIUS, RADIUS, shadowP);
        Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillP.setColor(fill);
        canvas.drawRoundRect(new RectF(left, top, right, bottom), RADIUS, RADIUS, fillP);
        Paint borderP = new Paint(Paint.ANTI_ALIAS_FLAG);
        borderP.setStyle(Paint.Style.STROKE);
        borderP.setStrokeWidth(2f);
        borderP.setColor(border);
        canvas.drawRoundRect(new RectF(left + 1f, top + 1f, right - 1f, bottom - 1f),
                RADIUS - 1f, RADIUS - 1f, borderP);
    }

    private static void drawFit(Canvas canvas, String text, Paint paint, float x, float y,
                                float maxWidth, float minSize) {
        if (text == null) text = "";
        float size = paint.getTextSize();
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size -= 1f;
            paint.setTextSize(size);
        }
        if (paint.measureText(text) > maxWidth) {
            while (text.length() > 1 && paint.measureText(text + "…") > maxWidth) {
                text = text.substring(0, text.length() - 1);
            }
            text = text + "…";
        }
        canvas.drawText(text, x, y, paint);
    }
}
