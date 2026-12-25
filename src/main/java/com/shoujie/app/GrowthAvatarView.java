package com.shoujie.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** 我的页成长卡的头像：保持像素边缘，不做平滑缩放。 */
public class GrowthAvatarView extends View {
    private final Paint paint = new Paint();
    private final Paint bg = new Paint();
    private final RectF dst = new RectF();
    private Bitmap image;

    public GrowthAvatarView(Context context) { this(context, null); }
    public GrowthAvatarView(Context context, AttributeSet attrs) { this(context, attrs, 0); }
    public GrowthAvatarView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        paint.setAntiAlias(false);
        paint.setFilterBitmap(false);
        bg.setColor(Color.parseColor("#E7F0EC"));
        bg.setAntiAlias(true);
    }

    public void setImageBitmap(Bitmap bitmap) {
        image = bitmap;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (image == null) {
            canvas.drawRect(0, 0, w, h, bg);
            return;
        }
        dst.set(0, 0, w, h);
        canvas.drawBitmap(image, null, dst, paint);
    }
}
