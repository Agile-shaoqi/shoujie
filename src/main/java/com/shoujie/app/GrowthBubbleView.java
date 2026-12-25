package com.shoujie.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** 成长卡上的像素气泡：靠在小羊头像右侧，阶梯像素框 + 逐字弹出。 */
public class GrowthBubbleView extends View {
    private static final long CHAR_MS = 55L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint textPaint = new Paint();
    private final Paint fillPaint = new Paint();
    private final Paint borderPaint = new Paint();
    private final Paint shadowPaint = new Paint();
    private final float density;
    private final float pxUnit;
    private final float paddingX;
    private final float paddingY;
    private final float lineHeight;
    private final float textSize;

    private String text = "";
    private List<String> lines;
    private long start;
    private boolean attached;
    private boolean tickRunning;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tickRunning = false;
            invalidate();
            if (attached && !isComplete()) {
                tickRunning = true;
                handler.postDelayed(this, 40L);
            }
        }
    };

    public GrowthBubbleView(Context context) { this(context, null); }
    public GrowthBubbleView(Context context, AttributeSet attrs) { this(context, attrs, 0); }
    public GrowthBubbleView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        density = getResources().getDisplayMetrics().scaledDensity;
        pxUnit = Math.max(1.5f, 2f * getResources().getDisplayMetrics().density);
        textSize = 11f * density;
        paddingX = 8f * getResources().getDisplayMetrics().density;
        paddingY = 6f * getResources().getDisplayMetrics().density;
        lineHeight = textSize * 1.25f;
        textPaint.setAntiAlias(false);
        textPaint.setSubpixelText(false);
        textPaint.setDither(false);
        textPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        textPaint.setTextSize(textSize);
        textPaint.setColor(PixelBubble.TEXT);
        fillPaint.setAntiAlias(false);
        fillPaint.setColor(PixelBubble.FILL);
        borderPaint.setAntiAlias(false);
        borderPaint.setColor(PixelBubble.BORDER);
        shadowPaint.setAntiAlias(false);
        shadowPaint.setColor(PixelBubble.SHADOW);
    }

    public void setText(String value) {
        value = value == null ? "" : value.trim();
        if (value.equals(text)) return;
        text = value;
        lines = null;
        start = SystemClock.uptimeMillis();
        startTicker();
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        if (!text.isEmpty() && !isComplete()) startTicker();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        handler.removeCallbacks(ticker);
        tickRunning = false;
        super.onDetachedFromWindow();
    }

    private void startTicker() {
        if (!attached) return;
        handler.removeCallbacks(ticker);
        tickRunning = true;
        handler.postDelayed(ticker, 40L);
    }

    private boolean isComplete() {
        if (lines == null) return false;
        return (SystemClock.uptimeMillis() - start) / CHAR_MS >= PixelBubble.totalChars(lines);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (text.isEmpty()) return;
        float boxX = 7f * getResources().getDisplayMetrics().density;
        float boxY = 2f * getResources().getDisplayMetrics().density;
        float boxW = getWidth() - boxX - 2f * getResources().getDisplayMetrics().density;
        float boxH = getHeight() - 8f * getResources().getDisplayMetrics().density;
        if (boxW <= pxUnit * 4f || boxH <= pxUnit * 4f) return;
        if (lines == null) {
            lines = PixelBubble.wrap(text, textPaint, Math.max(20f, boxW - paddingX * 2f));
        }
        if (lines.isEmpty()) return;
        int maxLines = Math.max(1, (int) ((boxH - paddingY * 2f) / lineHeight));
        List<String> drawLines = lines;
        if (drawLines.size() > maxLines) {
            drawLines = new ArrayList<>(drawLines.subList(0, maxLines));
            String last = drawLines.get(maxLines - 1) + "…";
            drawLines.set(maxLines - 1, last);
        }

        PixelBubble.drawBox(canvas, boxX, boxY, boxW, boxH, pxUnit,
                fillPaint, borderPaint, shadowPaint);

        // 气泡尾巴朝左，指向小羊头像。
        float tailY = boxY + boxH * 0.42f;
        canvas.drawRect(boxX - pxUnit * 3f, tailY, boxX, tailY + pxUnit * 2f, borderPaint);
        canvas.drawRect(boxX - pxUnit * 2f, tailY + pxUnit * 0.65f, boxX, tailY + pxUnit * 1.35f, fillPaint);

        int visible = (int) ((SystemClock.uptimeMillis() - start) / CHAR_MS);
        if (visible < 1) visible = 1;
        PixelBubble.drawText(canvas, drawLines, boxX + paddingX,
                boxY + paddingY + textSize * 0.86f, lineHeight, visible, textPaint);
    }
}
