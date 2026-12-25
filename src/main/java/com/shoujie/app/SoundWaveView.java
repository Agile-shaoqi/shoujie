package com.shoujie.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

public class SoundWaveView extends View {
    private boolean active = false;
    private int waveColor = 0xFFB9E3D5;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public SoundWaveView(Context context) {
        super(context);
        init();
    }

    public SoundWaveView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public SoundWaveView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(4));
        paint.setColor(waveColor);
        dotPaint.setStyle(Paint.Style.FILL);
    }

    public void setActive(boolean active, int color) {
        this.active = active;
        this.waveColor = color;
        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        int count = 27;
        float step = w / (float) count;
        float center = h / 2f;
        double t = SystemClock.uptimeMillis() / 1000.0;
        boolean animate = Anim.level(getContext()) >= Anim.STANDARD;
        for (int i = 0; i < count; i++) {
            float x = step * (i + 0.5f);
            float phase = i * 0.82f;
            double wave = active
                    ? (animate
                    ? Math.abs(Math.sin(t * 2.4 + phase)) * 0.78 + 0.14
                    : 0.55 + 0.10f * Math.abs((float) Math.sin(phase)))
                    : 0.18 + 0.08 * Math.abs(Math.sin(phase));
            float half = (float) (h * 0.40f * wave);
            paint.setAlpha(active ? 230 : 90);
            canvas.drawLine(x, center - half, x, center + half, paint);
        }
        if (active && animate) postInvalidateOnAnimation();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
