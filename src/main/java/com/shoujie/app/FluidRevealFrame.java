package com.shoujie.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

/**
 * 锁机页出现、全屏计时进入时使用的墨滴揭示容器。
 * 有上一屏截图时，先铺上一屏，再用有机墨滴从中心揭示当前内容；
 * 没有上一屏时，直接在当前窗口透明区域内揭示当前内容。
 */
public class FluidRevealFrame extends FrameLayout {
    private Bitmap previous;
    private boolean revealActive;
    private boolean prepared;
    private boolean started;
    private float progress;
    private ValueAnimator animator;
    private int inkColor = 0xFF13231E;
    private int animLevel = Anim.STANDARD;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint inkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect dstRect = new Rect();
    private final Rect srcRect = new Rect();
    private Runnable onFinished;

    public FluidRevealFrame(Context context) {
        super(context);
    }

    public FluidRevealFrame(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public FluidRevealFrame(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setOnRevealFinished(Runnable r) {
        onFinished = r;
    }

    /** 设置上一屏截图并进入准备状态（第一帧只显示上一屏）。 */
    public void prepareReveal(Bitmap previousBitmap, int color) {
        cancelInternal(true);
        previous = previousBitmap;
        inkColor = color;
        animLevel = Anim.level(getContext());
        revealActive = true;
        prepared = true;
        started = false;
        progress = 0f;
        invalidate();
    }

    public boolean isPrepared() {
        return prepared;
    }

    public boolean isRevealing() {
        return revealActive;
    }

    public void startReveal() {
        if (!revealActive || !prepared || started) return;
        int level = animLevel;
        if (level == Anim.OFF) {
            finishReveal();
            return;
        }
        if (getWidth() <= 0 || getHeight() <= 0) {
            post(this::startReveal);
            return;
        }
        started = true;
        progress = 0f;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(level == Anim.SMOOTH ? 160L
                : Anim.duration(getContext(), 900L));
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                progress = (float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;
            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }
            @Override
            public void onAnimationEnd(Animator animation) {
                if (cancelled) return;
                finishReveal();
            }
        });
        animator.start();
    }

    private void finishReveal() {
        revealActive = false;
        prepared = false;
        started = false;
        progress = 0f;
        recyclePrevious();
        invalidate();
        if (onFinished != null) {
            Runnable r = onFinished;
            onFinished = null;
            r.run();
        }
    }

    public void cancelReveal() {
        cancelInternal(true);
        invalidate();
    }

    private void cancelInternal(boolean recycle) {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        revealActive = false;
        prepared = false;
        started = false;
        progress = 0f;
        if (recycle) recyclePrevious();
    }

    private void recyclePrevious() {
        if (previous != null) {
            try {
                if (!previous.isRecycled()) previous.recycle();
            } catch (Exception ignored) {
            }
            previous = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelInternal(true);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (revealActive) return true;
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void draw(Canvas canvas) {
        if (!revealActive) {
            super.draw(canvas);
            return;
        }
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (previous != null && !previous.isRecycled()) {
            drawCenterCrop(canvas, previous, w, h);
        }
        int level = animLevel;
        if (level == Anim.SMOOTH) {
            int save = canvas.saveLayerAlpha(0f, 0f, w, h,
                    Math.round(255f * FluidBlob.clamp01(progress)));
            super.draw(canvas);
            canvas.restoreToCount(save);
            return;
        }
        boolean elegant = level == Anim.ELEGANT;
        float e = FluidBlob.easeInOutCubic(progress);
        float maxRadius = (float) Math.hypot(w / 2f, h / 2f) * (elegant ? 1.32f : 1.18f);
        float radius = maxRadius * e;
        float phase = progress * 4.2f;
        float cx = w / 2f;
        float cy = h / 2f;
        Path main = FluidBlob.buildPath(cx, cy, radius, phase);
        float rim = Math.max(2f, Math.min(w, h) * 0.022f) * (elegant ? 1.35f : 1f);
        inkPaint.setStyle(Paint.Style.FILL);
        inkPaint.setColor(inkColor);
        if (progress > 0f) {
            if (elegant) {
                inkPaint.setAlpha(24);
                canvas.drawPath(FluidBlob.buildPath(cx, cy, radius + rim * 3.1f, phase), inkPaint);
            }
            inkPaint.setAlpha(45);
            canvas.drawPath(FluidBlob.buildPath(cx, cy, radius + rim * 2.0f, phase), inkPaint);
            inkPaint.setAlpha(130);
            canvas.drawPath(FluidBlob.buildPath(cx, cy, radius + rim, phase), inkPaint);
        }
        canvas.save();
        canvas.clipPath(main);
        super.draw(canvas);
        canvas.restore();
        if (progress > 0f) {
            inkPaint.setStyle(Paint.Style.STROKE);
            inkPaint.setStrokeWidth(rim * (elegant ? 0.85f : 0.7f));
            inkPaint.setAlpha(elegant ? 95 : 70);
            canvas.drawPath(main, inkPaint);
        }
    }

    private void drawCenterCrop(Canvas canvas, Bitmap bitmap, int w, int h) {
        dstRect.set(0, 0, w, h);
        float bw = bitmap.getWidth();
        float bh = bitmap.getHeight();
        float targetRatio = (float) w / h;
        float imageRatio = bw / bh;
        if (imageRatio > targetRatio) {
            float sw = bh * targetRatio;
            float left = (bw - sw) / 2f;
            srcRect.set(Math.round(left), 0, Math.round(left + sw), Math.round(bh));
        } else {
            float sh = bw / targetRatio;
            float top = (bh - sh) / 2f;
            srcRect.set(0, Math.round(top), Math.round(bw), Math.round(top + sh));
        }
        canvas.drawBitmap(bitmap, srcRect, dstRect, bitmapPaint);
    }
}
