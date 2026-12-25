package com.shoujie.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class FocusBarChartView extends View {
    private String[] labels = new String[0];
    private long[] values = new long[0];
    private int[] colors = new int[0];
    private float progress = 1f;
    private ValueAnimator animator;
    private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint emptyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public FocusBarChartView(Context context) {
        super(context);
        init();
    }

    public FocusBarChartView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public FocusBarChartView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        int accent = getResources().getColor(R.color.accent);
        gridPaint.setColor(Color.argb(31, Color.red(accent), Color.green(accent), Color.blue(accent)));
        gridPaint.setStrokeWidth(dp(1));
        textPaint.setColor(getResources().getColor(R.color.muted));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        emptyPaint.setColor(getResources().getColor(R.color.muted));
        emptyPaint.setTextAlign(Paint.Align.CENTER);
        emptyPaint.setTextSize(sp(13));
        emptyPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
    }

    public void setData(String[] labels, long[] values, int[] colors, boolean animate) {
        this.labels = labels == null ? new String[0] : labels;
        this.values = values == null ? new long[0] : values;
        this.colors = colors == null ? new int[0] : colors;
        if (animator != null) animator.cancel();
        int level = Anim.level(getContext());
        if (!animate || level <= Anim.SMOOTH) {
            progress = 1f;
            invalidate();
            return;
        }
        progress = 0f;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(Anim.duration(getContext(), 700));
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || labels.length == 0) return;
        int n = Math.min(labels.length, values.length);
        float padL = dp(4);
        float padR = dp(4);
        float top = dp(30);
        float bottom = dp(34);
        float chartTop = top;
        float baseY = h - bottom;
        float chartH = baseY - chartTop;
        if (chartH <= 0) return;
        long max = 1;
        boolean any = false;
        for (int i = 0; i < n; i++) {
            if (values[i] > 0) any = true;
            max = Math.max(max, values[i]);
        }
        for (int i = 1; i <= 4; i++) {
            float y = baseY - chartH * i / 4f;
            canvas.drawLine(padL, y, w - padR, y, gridPaint);
        }
        float slot = (w - padL - padR) / (float) n;
        float barW = Math.min(dp(26), slot * 0.52f);
        for (int i = 0; i < n; i++) {
            float cx = padL + slot * (i + 0.5f);
            float ratio = values[i] / (float) max;
            float barH = chartH * ratio * progress;
            if (barH > 0) {
                barPaint.setColor(colors.length == 0 ? getResources().getColor(R.color.accent) : colors[i % colors.length]);
                float topY = baseY - Math.max(barH, dp(2));
                RectF rect = new RectF(cx - barW / 2f, topY, cx + barW / 2f, baseY);
                canvas.drawRoundRect(rect, barW / 2f, barW / 2f, barPaint);
                if (values[i] > 0 && progress > 0.6f) {
                    textPaint.setTextSize(sp(10));
                    String v = Util.formatDurationShort(values[i]);
                    canvas.drawText(v, cx, topY - dp(5), textPaint);
                }
            }
            textPaint.setTextSize(sp(11));
            textPaint.setColor(getResources().getColor(R.color.muted));
            canvas.drawText(labels[i], cx, baseY + dp(20), textPaint);
        }
        if (!any) {
            emptyPaint.setTextSize(sp(13));
            canvas.drawText(Lang.t("还没有专注记录"), w / 2f, chartTop + chartH * 0.45f, emptyPaint);
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return value * getResources().getDisplayMetrics().scaledDensity;
    }
}
