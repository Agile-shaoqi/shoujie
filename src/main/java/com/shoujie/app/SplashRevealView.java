package com.shoujie.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** 冷启动开屏：三块飞入组装，沉入底部公羊按钮，再以墨滴铺开露出真实主页。 */
public class SplashRevealView extends View {
    private static final float TOTAL = 2.80f;
    private static final float FLY_END = 0.64f;
    private static final float SINK_START = 0.86f;
    private static final float SINK_END = 1.36f;
    private static final float FLUID_START = 1.40f;
    private static final float FLUID_END = 2.30f;

    private Bitmap sharp;
    private Bitmap softSmall;
    private Bitmap partLeft, partRight, partFace, full;
    private boolean hasContent;
    private boolean finished;
    private int splashTop = 0xFFF9F6ED;
    private int splashBottom = 0xFFE7F0EA;
    private int headColor = 0xFF245548;
    private int inkColor = 0xFF13231E;
    private int ringColor = 0xFFD2B26E;
    private int veilColor = 0x5CFFF9EC;
    private final int animLevel;
    private float targetX, targetY, targetRadius;
    private float assemblyX, assemblyY;
    private float headSize;
    private float finalHeadSize;
    private float time;
    private ValueAnimator animator;
    private Runnable onFinished;
    private final Paint bitmapPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint partPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint splashPaint = new Paint();
    private final Rect srcRect = new Rect();
    private final RectF dstRect = new RectF();
    private final RectF softDst = new RectF();
    private final Path circlePath = new Path();
    private LinearGradient gradient;
    private int gradientW, gradientH;

    public SplashRevealView(Context context) {
        super(context);
        animLevel = Anim.level(context);
        setClickable(true);
        setFocusable(true);
        partPaint.setFilterBitmap(true);
        strokePaint.setStyle(Paint.Style.STROKE);
    }

    public void setOnFinishedListener(Runnable listener) {
        onFinished = listener;
    }

    public void setSplashColors(int top, int bottom) {
        splashTop = top;
        splashBottom = bottom;
        gradient = null;
        invalidate();
    }

    /** 在主页面布局完成后于 preDraw 中调用；sharp 是包含窗口背景的主页真实截图。 */
    public void setContent(Bitmap sharpBitmap, float targetCenterX, float targetCenterY,
                           float targetCropRadius, int colorHead, int colorInk, int colorVeil,
                           int colorRing) {
        releaseBitmaps();
        sharp = sharpBitmap;
        targetX = targetCenterX;
        targetY = targetCenterY;
        targetRadius = Math.max(16f, targetCropRadius);
        headColor = colorHead;
        inkColor = colorInk;
        veilColor = colorVeil;
        ringColor = colorRing;
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            finish(true);
            return;
        }
        assemblyX = w / 2f;
        assemblyY = h * 0.487f;
        headSize = Math.min(w * 0.611f, h * 0.32f);
        finalHeadSize = targetRadius * 2f * 0.88f;
        softSmall = makeSoft(sharp, veilColor);
        try {
            partLeft = BitmapFactory.decodeResource(getResources(), R.drawable.anim_ram_left);
            partRight = BitmapFactory.decodeResource(getResources(), R.drawable.anim_ram_right);
            partFace = BitmapFactory.decodeResource(getResources(), R.drawable.anim_ram_face);
            full = BitmapFactory.decodeResource(getResources(), R.drawable.anim_ram_full);
        } catch (Exception ignored) {
        }
        hasContent = softSmall != null;
        startAnimator();
    }

    public void finish(boolean notify) {
        if (finished) return;
        finished = true;
        if (animator != null) {
            try { animator.cancel(); } catch (Exception ignored) {}
            animator = null;
        }
        if (notify && onFinished != null) {
            Runnable r = onFinished;
            onFinished = null;
            r.run();
        }
    }

    /** 立即跳过并释放。 */
    public void releaseNow() {
        finish(true);
        releaseBitmaps();
    }

    private void releaseBitmaps() {
        recycle(sharp);
        sharp = null;
        recycle(softSmall);
        softSmall = null;
        recycle(partLeft);
        partLeft = null;
        recycle(partRight);
        partRight = null;
        recycle(partFace);
        partFace = null;
        recycle(full);
        full = null;
        hasContent = false;
    }

    private static void recycle(Bitmap b) {
        if (b != null) {
            try { if (!b.isRecycled()) b.recycle(); } catch (Exception ignored) {}
        }
    }

    private void startAnimator() {
        if (animator != null) return;
        animator = ValueAnimator.ofFloat(0f, TOTAL);
        animator.setDuration((long) (TOTAL * 1000f)
                + (animLevel == Anim.ELEGANT ? 450L : 0L));
        animator.addUpdateListener(animation -> {
            time = (float) animation.getAnimatedValue();
            postInvalidateOnAnimation();
        });
        animator.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;
            @Override
            public void onAnimationCancel(Animator animation) { cancelled = true; }
            @Override
            public void onAnimationEnd(Animator animation) {
                if (cancelled) return;
                finish(true);
            }
        });
        animator.start();
    }

    public long startDelayForColdStart() {
        return 0L;
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            try { animator.cancel(); } catch (Exception ignored) {}
            animator = null;
        }
        releaseBitmaps();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            finish(true);
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (!hasContent) {
            drawSplash(canvas, w, h);
            return;
        }
        float fade = FluidBlob.easeOutCubic(FluidBlob.clamp01(time / 0.74f));
        if (time < FLUID_START) {
            drawSplash(canvas, w, h);
            if (fade > 0f) {
                drawSoft(canvas, fade);
                drawTargetCrop(canvas, fade);
            }
            if (time >= 0.92f && time <= 1.40f) {
                drawTargetRing(canvas, FluidBlob.clamp01((time - 0.92f) / 0.48f));
            }
            if (time < FLY_END) {
                drawFlyingParts(canvas, w, h);
            } else if (time < SINK_START) {
                float pulse = 1f + 0.042f * (float) Math.sin(Math.PI * FluidBlob.clamp01((time - FLY_END) / 0.22f));
                drawFullHead(canvas, assemblyX, assemblyY, headSize * pulse, 1f);
            } else if (time < SINK_END) {
                float p = FluidBlob.easeInOutCubic(FluidBlob.clamp01((time - SINK_START) / 0.50f));
                float y = assemblyY + (targetY - assemblyY) * p;
                float scale = 1f - (1f - finalHeadSize / headSize) * p;
                float alpha = 1f - FluidBlob.smoothStep(0.74f, 1f, p);
                drawFullHead(canvas, assemblyX, y, headSize * scale, alpha);
            }
        } else {
            if (time >= FLUID_END) {
                bitmapPaint.setAlpha(255);
                bitmapPaint.setColorFilter(null);
                canvas.drawBitmap(sharp, 0f, 0f, bitmapPaint);
                return;
            }
            drawSoft(canvas, 1f);
            drawTargetCrop(canvas, 1f);
            drawFluidReveal(canvas, targetX, targetY, w, h);
        }
    }

    private void drawSplash(Canvas canvas, int w, int h) {
        if (gradient == null || gradientW != w || gradientH != h) {
            gradientW = w;
            gradientH = h;
            gradient = new LinearGradient(0f, 0f, 0f, h, splashTop, splashBottom, Shader.TileMode.CLAMP);
            splashPaint.setShader(gradient);
        }
        canvas.drawRect(0f, 0f, w, h, splashPaint);
    }

    private void drawSoft(Canvas canvas, float alpha) {
        if (softSmall == null || softSmall.isRecycled()) return;
        bitmapPaint.setColorFilter(null);
        bitmapPaint.setAlpha((int) (255 * FluidBlob.clamp01(alpha)));
        srcRect.set(0, 0, softSmall.getWidth(), softSmall.getHeight());
        dstRect.set(0f, 0f, getWidth(), getHeight());
        canvas.drawBitmap(softSmall, srcRect, dstRect, bitmapPaint);
    }

    private void drawTargetCrop(Canvas canvas, float alpha) {
        if (sharp == null || sharp.isRecycled()) return;
        circlePath.reset();
        circlePath.addCircle(targetX, targetY, targetRadius, Path.Direction.CW);
        bitmapPaint.setColorFilter(null);
        bitmapPaint.setAlpha((int) (255 * FluidBlob.clamp01(alpha)));
        canvas.save();
        canvas.clipPath(circlePath);
        canvas.drawBitmap(sharp, 0f, 0f, bitmapPaint);
        canvas.restore();
    }

    private void drawTargetRing(Canvas canvas, float p) {
        float e = FluidBlob.easeOutCubic(p);
        float base = targetRadius;
        float expand = getWidth() * 0.15f;
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(2f, getWidth() * 0.007f));
        strokePaint.setColor(ringColor);
        strokePaint.setAlpha((int) (205 * (1f - p)));
        canvas.drawCircle(targetX, targetY, base + expand * e, strokePaint);
        strokePaint.setColor(Color.WHITE);
        strokePaint.setAlpha((int) (165 * (1f - p)));
        canvas.drawCircle(targetX, targetY, base + expand * 0.55f * e, strokePaint);
    }

    private void drawFlyingParts(Canvas canvas, int w, int h) {
        float[] leftOffset = {-w * 0.889f, -h * 0.321f};
        float[] rightOffset = {w * 0.889f, -h * 0.321f};
        float[] faceOffset = {0f, h * 0.538f};
        if (partLeft != null) drawPart(canvas, partLeft, leftOffset, -34f, 0f, w, h);
        if (partRight != null) drawPart(canvas, partRight, rightOffset, 34f, 0f, w, h);
        if (partFace != null) drawPart(canvas, partFace, faceOffset, 12f, 0.04f, w, h);
    }

    private void drawPart(Canvas canvas, Bitmap part, float[] offset, float rotation, float delay, int w, int h) {
        float p = FluidBlob.easeOutCubic(FluidBlob.clamp01((time - delay) / 0.58f));
        if (p <= 0f) return;
        float cx = assemblyX + offset[0] * (1f - p);
        float cy = assemblyY + offset[1] * (1f - p);
        float scale = 0.78f + 0.22f * p;
        float alpha = FluidBlob.clamp01(p * 3.6f);
        drawTintedBitmap(canvas, part, cx, cy, headSize * scale, rotation * (1f - p), alpha);
    }

    private void drawFullHead(Canvas canvas, float cx, float cy, float imageSize, float alpha) {
        if (full == null || alpha <= 0f) return;
        drawTintedBitmap(canvas, full, cx, cy, imageSize, 0f, alpha);
    }

    private void drawTintedBitmap(Canvas canvas, Bitmap bmp, float cx, float cy, float imageSize, float rotation, float alpha) {
        if (bmp == null || bmp.isRecycled() || imageSize <= 0f || alpha <= 0f) return;
        partPaint.setColorFilter(new PorterDuffColorFilter(headColor, PorterDuff.Mode.SRC_IN));
        partPaint.setAlpha((int) (255 * FluidBlob.clamp01(alpha)));
        float s = imageSize / bmp.getWidth();
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(rotation);
        canvas.scale(s, s);
        canvas.drawBitmap(bmp, -bmp.getWidth() / 2f, -bmp.getHeight() / 2f, partPaint);
        canvas.restore();
    }

    private void drawFluidReveal(Canvas canvas, float ox, float oy, int w, int h) {
        float raw = FluidBlob.clamp01((time - FLUID_START) / (FLUID_END - FLUID_START));
        float e = FluidBlob.easeInOutCubic(raw);
        float maxDist = 0f;
        float[][] corners = {{0f, 0f}, {w, 0f}, {0f, h}, {w, h}};
        for (float[] c : corners) {
            float d = (float) Math.hypot(c[0] - ox, c[1] - oy);
            if (d > maxDist) maxDist = d;
        }
        boolean elegant = animLevel == Anim.ELEGANT;
        float radius = maxDist * (elegant ? 1.30f : 1.16f) * e;
        float phase = raw * 4.2f;
        Path main = FluidBlob.buildPath(ox, oy, radius, phase);
        float rim = Math.max(4f, w * 0.016f) * (elegant ? 1.35f : 1f);
        shapePaint.setStyle(Paint.Style.FILL);
        shapePaint.setColor(inkColor);
        if (raw > 0f) {
            if (elegant) {
                shapePaint.setAlpha(28);
                canvas.drawPath(FluidBlob.buildPath(ox, oy, radius + rim * 3.2f, phase), shapePaint);
            }
            shapePaint.setAlpha(45);
            canvas.drawPath(FluidBlob.buildPath(ox, oy, radius + rim * 2f, phase), shapePaint);
            shapePaint.setAlpha(130);
            canvas.drawPath(FluidBlob.buildPath(ox, oy, radius + rim, phase), shapePaint);
        }
        canvas.save();
        canvas.clipPath(main);
        bitmapPaint.setColorFilter(null);
        bitmapPaint.setAlpha(255);
        canvas.drawBitmap(sharp, 0f, 0f, bitmapPaint);
        canvas.restore();
        if (raw > 0f) {
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(Math.max(2f, rim * (elegant ? 0.75f : 0.55f)));
            strokePaint.setColor(inkColor);
            strokePaint.setAlpha(elegant ? 90 : 70);
            canvas.drawPath(main, strokePaint);
        }
    }

    // ------------------------------------------------------------------ soft blur

    private static Bitmap makeSoft(Bitmap source, int veilColor) {
        int sw = Math.max(64, source.getWidth() / 6);
        int sh = Math.max(64, Math.round(source.getHeight() * (sw / (float) source.getWidth())));
        Bitmap small = Bitmap.createScaledBitmap(source, sw, sh, true);
        Bitmap blurred = boxBlur(small, 2);
        if (blurred == null) blurred = small;
        Bitmap soft = blurred.copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(soft);
        Paint p = new Paint();
        p.setColor(veilColor);
        c.drawRect(0, 0, sw, sh, p);
        if (small != blurred && !small.isRecycled()) small.recycle();
        if (blurred != null && blurred != soft && !blurred.isRecycled()) blurred.recycle();
        return soft;
    }

    private static Bitmap boxBlur(Bitmap src, int radius) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] in = new int[w * h];
        int[] tmp = new int[w * h];
        int[] out = new int[w * h];
        src.getPixels(in, 0, w, 0, 0, w, h);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = 0, r = 0, g = 0, b = 0, n = 0;
                for (int dx = -radius; dx <= radius; dx++) {
                    int xx = x + dx;
                    if (xx < 0 || xx >= w) continue;
                    int c = in[y * w + xx];
                    a += (c >>> 24) & 0xff;
                    r += (c >> 16) & 0xff;
                    g += (c >> 8) & 0xff;
                    b += c & 0xff;
                    n++;
                }
                tmp[y * w + x] = ((a / n) << 24) | ((r / n) << 16) | ((g / n) << 8) | (b / n);
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = 0, r = 0, g = 0, b = 0, n = 0;
                for (int dy = -radius; dy <= radius; dy++) {
                    int yy = y + dy;
                    if (yy < 0 || yy >= h) continue;
                    int c = tmp[yy * w + x];
                    a += (c >>> 24) & 0xff;
                    r += (c >> 16) & 0xff;
                    g += (c >> 8) & 0xff;
                    b += c & 0xff;
                    n++;
                }
                out[y * w + x] = ((a / n) << 24) | ((r / n) << 16) | ((g / n) << 8) | (b / n);
            }
        }
        Bitmap result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        result.setPixels(out, 0, w, 0, 0, w, h);
        return result;
    }
}
