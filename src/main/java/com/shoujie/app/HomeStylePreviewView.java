package com.shoujie.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Small, style-accurate home render used by the skin picker instead of static preset backgrounds. */
public final class HomeStylePreviewView extends View {
    private final int style;
    private final int tone;
    private final Skin.Palette p;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public HomeStylePreviewView(Context context, int style) {
        super(context);
        this.style = style;
        this.tone = Skin.homeTone(context);
        this.p = Skin.palette(context, tone);
        Drawable bg = Skin.thumbnailDrawable(context, Skin.effectiveBgKey(context));
        if (bg != null) {
            setBackground(bg);
        } else {
            setBackgroundColor(p.dark ? 0xFF0E1A17 : 0xFFF4F1E7);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        int[] scrim = Skin.homeScrim(style, tone);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0f, 0f, 0f, h, scrim[0], scrim[1], Shader.TileMode.CLAMP));
        canvas.drawRect(0f, 0f, w, h, paint);
        paint.setShader(null);

        float dateSize = w * 0.040f;
        if (dateSize > 4f) {
            text(canvas, Util.dateLabel(Util.today()), w * 0.055f, h * 0.065f,
                    dateSize, p.ink, Typeface.DEFAULT_BOLD, Paint.Align.LEFT);
        }
        float top = h * 0.14f;
        boolean tall = h > w * 1.10f;
        switch (style) {
            case Skin.STYLE_B:
                drawB(canvas, w, h, top, tall);
                break;
            case Skin.STYLE_C:
                drawC(canvas, w, h, top, tall);
                break;
            default:
                drawA(canvas, w, h, top, tall);
                break;
        }
        drawBottom(canvas, w, h, tall);
    }

    private void drawA(Canvas canvas, int w, int h, float top, boolean tall) {
        float cx = w / 2f;
        float cy = h * (tall ? 0.37f : 0.42f);
        float r = Math.min(w * 0.43f, h * (tall ? 0.27f : 0.32f));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.glassFill);
        canvas.drawCircle(cx, cy, r, paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, w * 0.004f));
        stroke.setColor(p.glassBorder);
        canvas.drawCircle(cx, cy, r, stroke);

        float pillW = r * 1.34f;
        float pillH = Math.max(8f, r * 0.19f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.chipFill);
        canvas.drawRoundRect(new RectF(cx - pillW / 2f, cy - r * 0.76f,
                cx + pillW / 2f, cy - r * 0.76f + pillH), pillH / 2f, pillH / 2f, paint);
        String[] labels = {Lang.t("正计时"), Lang.t("倒计时"), Lang.t("时间段")};
        float modeSize = Math.max(6f, w * 0.028f);
        for (int i = 0; i < 3; i++) {
            float mx = cx - pillW / 2f + pillW * (i + 0.5f) / 3f;
            if (i == 1) {
                paint.setColor(p.accent);
                canvas.drawRoundRect(new RectF(mx - pillW / 6f + 1f,
                        cy - r * 0.76f + 1f, mx + pillW / 6f - 1f,
                        cy - r * 0.76f + pillH - 1f),
                        pillH / 2f, pillH / 2f, paint);
            }
            text(canvas, labels[i], mx, cy - r * 0.76f + pillH * 0.68f,
                    modeSize, i == 1 ? p.onAccent : p.soft, Typeface.DEFAULT,
                    Paint.Align.CENTER);
        }
        text(canvas, "25:00", cx, cy + r * 0.12f, w * 0.13f, p.ink,
                Typeface.DEFAULT_BOLD, Paint.Align.CENTER);
        text(canvas, Lang.t("倒计时") + " · " + Lang.t("25 分钟"), cx,
                cy + r * 0.34f, Math.max(6f, w * 0.032f), p.muted,
                Typeface.DEFAULT, Paint.Align.CENTER);
        float bw = r * 0.92f;
        float bh = Math.max(10f, r * 0.24f);
        float by = cy + r * 0.49f;
        drawStartButton(canvas, cx - bw / 2f, by, cx + bw / 2f, by + bh,
                Math.max(6f, w * 0.032f), Lang.t("开始专注"));
        canvas.save();
        canvas.clipRect(0f, 0f, w, h);
        float chipY = cy + r + h * 0.045f;
        chip(canvas, cx - w * 0.20f, chipY, w * 0.15f, h * 0.032f, Lang.t("学习"));
        chip(canvas, cx + w * 0.02f, chipY, w * 0.24f, h * 0.032f, Lang.t("白名单锁机"));
        canvas.restore();
    }

    private void drawB(Canvas canvas, int w, int h, float top, boolean tall) {
        float left = w * 0.06f;
        float right = w * 0.94f;
        float cardTop = h * (tall ? 0.18f : 0.21f);
        float cardBottom = h * (tall ? 0.66f : 0.73f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.cardFill);
        canvas.drawRoundRect(new RectF(left, cardTop, right, cardBottom),
                w * 0.055f, w * 0.055f, paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, w * 0.004f));
        stroke.setColor(p.cardBorder);
        canvas.drawRoundRect(new RectF(left, cardTop, right, cardBottom),
                w * 0.055f, w * 0.055f, stroke);

        String[] modes = {Lang.t("正计时"), Lang.t("倒计时"), Lang.t("时间段")};
        float mSize = Math.max(6f, w * 0.030f);
        for (int i = 0; i < 3; i++) {
            float mx = left + (right - left) * (i + 0.5f) / 3f;
            text(canvas, modes[i], mx, cardTop + (cardBottom - cardTop) * 0.16f,
                    mSize, i == 1 ? p.accentText : p.muted,
                    i == 1 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT, Paint.Align.CENTER);
            if (i == 1) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(p.accent);
                canvas.drawRoundRect(new RectF(mx - w * 0.035f,
                        cardTop + (cardBottom - cardTop) * 0.20f,
                        mx + w * 0.035f,
                        cardTop + (cardBottom - cardTop) * 0.20f + Math.max(1.5f, w * 0.005f)),
                        w * 0.003f, w * 0.003f, paint);
            }
        }
        float timeSize = w * 0.145f;
        text(canvas, "25:00", left + w * 0.045f,
                cardTop + (cardBottom - cardTop) * 0.53f, timeSize, p.ink,
                Typeface.DEFAULT_BOLD, Paint.Align.LEFT);
        text(canvas, Lang.t("倒计时") + " · " + Lang.t("25 分钟"),
                left + w * 0.05f, cardTop + (cardBottom - cardTop) * 0.66f,
                Math.max(6f, w * 0.030f), p.muted, Typeface.DEFAULT, Paint.Align.LEFT);
        float cr = w * 0.080f;
        float ccx = right - w * 0.16f;
        float ccy = cardTop + (cardBottom - cardTop) * 0.42f;
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(ccx - cr, ccy - cr, ccx + cr, ccy + cr,
                p.buttonStart, p.buttonEnd, Shader.TileMode.CLAMP));
        canvas.drawCircle(ccx, ccy, cr, paint);
        paint.setShader(null);
        Path triangle = new Path();
        triangle.moveTo(ccx - cr * 0.22f, ccy - cr * 0.28f);
        triangle.lineTo(ccx + cr * 0.30f, ccy);
        triangle.lineTo(ccx - cr * 0.22f, ccy + cr * 0.28f);
        triangle.close();
        paint.setColor(p.onAccent);
        canvas.drawPath(triangle, paint);
        text(canvas, Lang.t("开始"), ccx, ccy + cr * 1.45f,
                Math.max(6f, w * 0.028f), p.accentText, Typeface.DEFAULT, Paint.Align.CENTER);

        float barTop = cardTop + (cardBottom - cardTop) * 0.75f;
        float barLeft = left + w * 0.05f;
        float barRight = right - w * 0.05f;
        float segGap = w * 0.012f;
        float segW = (barRight - barLeft - segGap * 4f) / 5f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.accent);
        for (int i = 0; i < 5; i++) {
            float sx = barLeft + i * (segW + segGap);
            canvas.drawRoundRect(new RectF(sx, barTop, sx + segW,
                    barTop + Math.max(2f, h * 0.009f)), 3f, 3f, paint);
        }
        text(canvas, "0", barLeft, barTop + h * 0.035f, Math.max(5f, w * 0.023f),
                p.muted, Typeface.DEFAULT, Paint.Align.LEFT);
        text(canvas, "25" + Lang.t("分"), barRight, barTop + h * 0.035f,
                Math.max(5f, w * 0.023f), p.muted, Typeface.DEFAULT, Paint.Align.RIGHT);
        text(canvas, Lang.t("学习") + " · " + Lang.t("白名单锁机"), left + w * 0.05f,
                cardBottom - h * 0.028f, Math.max(6f, w * 0.028f), p.muted,
                Typeface.DEFAULT, Paint.Align.LEFT);
    }

    private void drawC(Canvas canvas, int w, int h, float top, boolean tall) {
        float cy = h * (tall ? 0.26f : 0.30f);
        float r = w * 0.085f;
        float[] centers = {w * 0.29f, w * 0.5f, w * 0.71f};
        String[] labels = {Lang.t("正计时"), Lang.t("倒计时"), Lang.t("时间段")};
        for (int i = 0; i < 3; i++) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(i == 1 ? p.accent : p.glassFill);
            canvas.drawCircle(centers[i], cy, r, paint);
            if (i != 1) {
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeWidth(Math.max(1f, w * 0.004f));
                stroke.setColor(p.glassBorder);
                canvas.drawCircle(centers[i], cy, r, stroke);
            }
            text(canvas, labels[i], centers[i], cy + r + h * 0.035f,
                    Math.max(5.5f, w * 0.028f), i == 1 ? p.accentText : p.muted,
                    i == 1 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT, Paint.Align.CENTER);
        }
        float timeY = h * (tall ? 0.47f : 0.49f);
        text(canvas, "25:00", w / 2f, timeY, w * 0.16f, p.ink,
                Typeface.DEFAULT_BOLD, Paint.Align.CENTER);
        text(canvas, Lang.t("倒计时") + " · " + Lang.t("25 分钟"), w / 2f,
                timeY + h * 0.065f, Math.max(6f, w * 0.032f), p.muted,
                Typeface.DEFAULT, Paint.Align.CENTER);
        float bw = w * 0.40f;
        float bh = h * 0.055f;
        float by = timeY + h * 0.105f;
        drawStartButton(canvas, w / 2f - bw / 2f, by, w / 2f + bw / 2f, by + bh,
                Math.max(6f, w * 0.032f), Lang.t("开始专注"));
        text(canvas, Lang.t("学习") + " · " + Lang.t("白名单锁机"), w / 2f,
                by + bh + h * 0.050f, Math.max(6f, w * 0.028f), p.muted,
                Typeface.DEFAULT, Paint.Align.CENTER);
    }

    private void drawBottom(Canvas canvas, int w, int h, boolean tall) {
        if (!tall) return;
        float left = w * 0.08f;
        float right = w * 0.92f;
        float top = h * 0.755f;
        float bottom = h * 0.845f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.cardFill);
        canvas.drawRoundRect(new RectF(left, top, right, bottom), w * 0.04f, w * 0.04f, paint);
        paint.setColor(p.accentSoft);
        canvas.drawRoundRect(new RectF(left + w * 0.035f, top + (bottom - top) * 0.20f,
                left + w * 0.185f, top + (bottom - top) * 0.80f), w * 0.03f, w * 0.03f, paint);
        text(canvas, Lang.t("未来倒计时") + " · 2027", left + w * 0.23f, top + (bottom - top) * 0.40f,
                Math.max(5f, w * 0.026f), p.muted, Typeface.DEFAULT, Paint.Align.LEFT);
        text(canvas, Lang.t("元旦"), left + w * 0.23f, top + (bottom - top) * 0.74f,
                Math.max(7f, w * 0.045f), p.ink, Typeface.DEFAULT_BOLD, Paint.Align.LEFT);
        text(canvas, Lang.t("还有 ") + 9 + Lang.t(" 天"), right - w * 0.045f, top + (bottom - top) * 0.52f,
                Math.max(5.5f, w * 0.030f), p.accentText, Typeface.DEFAULT_BOLD, Paint.Align.RIGHT);

        float navLeft = w * 0.05f;
        float navRight = w * 0.95f;
        float navTop = h * 0.895f;
        float navBottom = h * 0.965f;
        paint.setColor(p.navFill);
        canvas.drawRoundRect(new RectF(navLeft, navTop, navRight, navBottom),
                w * 0.04f, w * 0.04f, paint);
        for (int i = 0; i < 4; i++) {
            float nx = navLeft + (navRight - navLeft) * (i < 2 ? (i + 1) : (i + 2)) / 5f;
            paint.setColor(p.navMuted);
            canvas.drawCircle(nx, (navTop + navBottom) / 2f, Math.max(2f, w * 0.013f), paint);
        }
        float centerX = (navLeft + navRight) / 2f;
        float centerY = (navTop + navBottom) / 2f;
        paint.setColor(p.centerBg);
        canvas.drawCircle(centerX, centerY, w * 0.065f, paint);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Math.max(1f, w * 0.009f));
        stroke.setColor(p.centerIcon);
        canvas.drawArc(new RectF(centerX - w * 0.035f, centerY - w * 0.030f,
                centerX + w * 0.035f, centerY + w * 0.030f), 200f, 140f, false, stroke);
        canvas.save();
        canvas.rotate(180f, centerX, centerY);
        stroke.setColor(p.centerIcon);
        canvas.drawArc(new RectF(centerX - w * 0.035f, centerY - w * 0.030f,
                centerX + w * 0.035f, centerY + w * 0.030f), 200f, 140f, false, stroke);
        canvas.restore();
    }

    private void drawStartButton(Canvas canvas, float left, float top, float right, float bottom,
                                 float textSize, String label) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(left, top, right, bottom,
                p.buttonStart, p.buttonEnd, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(new RectF(left, top, right, bottom),
                (bottom - top) / 2f, (bottom - top) / 2f, paint);
        paint.setShader(null);
        text(canvas, label, (left + right) / 2f, bottom - (bottom - top) * 0.28f,
                textSize, p.onAccent, Typeface.DEFAULT_BOLD, Paint.Align.CENTER);
    }

    private void chip(Canvas canvas, float left, float top, float width, float height, String label) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(p.chipFill);
        canvas.drawRoundRect(new RectF(left, top, left + width, top + height),
                height / 2f, height / 2f, paint);
        text(canvas, label, left + width / 2f, top + height * 0.70f,
                Math.max(5f, width * 0.18f), p.chipText, Typeface.DEFAULT, Paint.Align.CENTER);
    }

    private void text(Canvas canvas, String text, float x, float y, float size, int color,
                      Typeface typeface, Paint.Align align) {
        if (text == null || text.isEmpty()) return;
        textPaint.setTextSize(Math.max(4f, size));
        textPaint.setColor(color);
        textPaint.setTypeface(typeface);
        textPaint.setTextAlign(align);
        canvas.drawText(text, x, y, textPaint);
    }
}
