package com.shoujie.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** A compact four-column animation preview used by the animation level dialog. */
public final class AnimPreviewView extends View {
    private final Paint panelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint samplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private ValueAnimator animator;
    private float phase;
    private int selected = Anim.STANDARD;
    private final String[] labels = {Lang.t("关"), Lang.t("流畅"), Lang.t("标准"), Lang.t("优雅")};

    public AnimPreviewView(Context context) {
        super(context);
        setWillNotDraw(false);
        panelPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        samplePaint.setStyle(Paint.Style.FILL);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
    }

    public void setSelectedLevel(int level) {
        selected = Math.max(Anim.OFF, Math.min(Anim.ELEGANT, level));
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(900L);
            animator.setRepeatMode(ValueAnimator.REVERSE);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(a -> {
                phase = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = Util.dp(getContext(), 128);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float pad = Util.dp(getContext(), 4);
        float gap = Util.dp(getContext(), 6);
        float colW = (w - pad * 2 - gap * 3) / 4f;
        float top = pad;
        float labelH = Util.dp(getContext(), 28);
        float bottom = h - labelH;
        float radius = Util.dp(getContext(), 14);
        labelPaint.setTextSize(Util.dp(getContext(), 11));
        for (int i = 0; i < 4; i++) {
            float left = pad + i * (colW + gap);
            float right = left + colW;
            rect.set(left, top, right, bottom);
            boolean sel = i == selected;
            panelPaint.setColor(sel ? 0xFFE7F0EC : 0xFFF5F2E9);
            canvas.drawRoundRect(rect, radius, radius, panelPaint);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(Util.dp(getContext(), 1));
            borderPaint.setColor(sel ? 0xFF2F6F5E : 0x333B5A78);
            canvas.drawRoundRect(rect, radius, radius, borderPaint);
            // sample card
            float sw = colW * 0.64f;
            float sh = Util.dp(getContext(), 28);
            float cx = (left + right) / 2f;
            float cy = (top + bottom) / 2f;
            float t = phase;
            float alpha = 1f;
            float ty = 0f;
            float scale = 1f;
            if (i == 1) {
                alpha = 0.35f + 0.65f * t;
            } else if (i == 2) {
                alpha = 0.2f + 0.8f * t;
                ty = (1f - t) * Util.dp(getContext(), 9);
            } else if (i == 3) {
                alpha = 0.2f + 0.8f * t;
                ty = (1f - t) * Util.dp(getContext(), 14);
                scale = 0.86f + 0.14f * t + 0.06f * (float) Math.sin(t * Math.PI);
            }
            float drawW = sw * scale;
            float drawH = sh * scale;
            rect.set(cx - drawW / 2f, cy - drawH / 2f + ty,
                    cx + drawW / 2f, cy + drawH / 2f + ty);
            samplePaint.setColor(0xFF2F6F5E);
            samplePaint.setAlpha(Math.round(alpha * 255f));
            canvas.drawRoundRect(rect, Util.dp(getContext(), 8), Util.dp(getContext(), 8), samplePaint);
            labelPaint.setColor(sel ? 0xFF245548 : 0xFF6E7A78);
            float labelBaseline = h - Util.dp(getContext(), 8);
            canvas.drawText(labels[i], cx, labelBaseline, labelPaint);
        }
    }
}
