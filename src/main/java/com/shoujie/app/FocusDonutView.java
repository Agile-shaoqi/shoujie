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

public class FocusDonutView extends View {
    private String[] labels = new String[0];
    private long[] values = new long[0];
    private int[] colors = new int[0];
    private float progress = 1f;
    private ValueAnimator animator;
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public FocusDonutView(Context context) {
        super(context);
        init();
    }

    public FocusDonutView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public FocusDonutView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        int accent = getResources().getColor(R.color.accent);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(22));
        ringPaint.setColor(Color.argb(31, Color.red(accent), Color.green(accent), Color.blue(accent)));
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(dp(22));
        arcPaint.setStrokeCap(Paint.Cap.BUTT);
        centerPaint.setColor(getResources().getColor(R.color.ink));
        centerPaint.setTextAlign(Paint.Align.CENTER);
        centerPaint.setTextSize(sp(24));
        centerPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        subPaint.setColor(getResources().getColor(R.color.muted));
        subPaint.setTextAlign(Paint.Align.CENTER);
        subPaint.setTextSize(sp(11));
        subPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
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
        animator.setDuration(Anim.duration(getContext(), 800));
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
        if (w <= 0 || h <= 0) return;
        float size = Math.min(w, h) - dp(32);
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = size / 2f - dp(13);
        if (radius <= 0) return;
        canvas.drawCircle(cx, cy, radius, ringPaint);
        long total = 0;
        for (long v : values) total += Math.max(0, v);
        if (total > 0 && colors.length > 0) {
            float start = -90f;
            int n = Math.min(values.length, colors.length);
            for (int i = 0; i < n; i++) {
                long v = Math.max(0, values[i]);
                if (v <= 0) continue;
                float sweep = 360f * v / (float) total * progress;
                arcPaint.setColor(colors[i % colors.length]);
                if (sweep > 0.3f) {
                    float gap = Math.min(2.0f, sweep / 5f);
                    canvas.drawArc(new RectF(cx - radius, cy - radius, cx + radius, cy + radius),
                            start + gap / 2f, Math.max(0f, sweep - gap), false, arcPaint);
                }
                start += sweep;
            }
        }
        String center = total > 0 ? Util.formatDurationShort(total) : Lang.t("暂无记录");
        centerPaint.setTextSize(sp(total > 0 ? 24 : 15));
        canvas.drawText(center, cx, cy + (total > 0 ? dp(3) : dp(5)), centerPaint);
        if (total > 0) {
            canvas.drawText(Lang.t("专注时长"), cx, cy + dp(25), subPaint);
        }
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private float sp(float value) {
        return value * getResources().getDisplayMetrics().scaledDensity;
    }
}
