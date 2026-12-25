package com.shoujie.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** 成长卡与详情页共用的细圆角进度条。 */
public class GrowthBarView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float fraction;
    private int trackColor = 0xFFE3E9E6;
    private int fillColor = 0xFF2F6F5E;

    public GrowthBarView(Context context) { this(context, null); }
    public GrowthBarView(Context context, AttributeSet attrs) { this(context, attrs, 0); }
    public GrowthBarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
    }

    public void setProgress(float value) {
        fraction = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    public void setBarColors(int track, int fill) {
        trackColor = track;
        fillColor = fill;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;
        float r = h / 2f;
        rect.set(0f, 0f, w, h);
        paint.setColor(trackColor);
        canvas.drawRoundRect(rect, r, r, paint);
        if (fraction > 0f) {
            rect.set(0f, 0f, Math.max(h, w * fraction), h);
            paint.setColor(fillColor);
            canvas.drawRoundRect(rect, r, r, paint);
        }
    }
}
