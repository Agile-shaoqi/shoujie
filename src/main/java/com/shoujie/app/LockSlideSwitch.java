package com.shoujie.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.OvershootInterpolator;

/** 直观的滑杆样式“锁机 / 不锁机”开关。 */
public class LockSlideSwitch extends View {
    public interface OnCheckedChangeListener {
        void onCheckedChanged(LockSlideSwitch view, boolean isChecked);
    }

    private final boolean compact;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private Skin.Palette palette;
    private OnCheckedChangeListener listener;
    private boolean checked;
    private float fraction;
    private ValueAnimator animator;

    public LockSlideSwitch(Context context, boolean compact) {
        super(context);
        this.compact = compact;
        init();
    }

    public LockSlideSwitch(Context context, AttributeSet attrs) {
        super(context, attrs);
        compact = false;
        init();
    }

    public LockSlideSwitch(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        compact = false;
        init();
    }

    private void init() {
        setClickable(true);
        setFocusable(true);
        setWillNotDraw(false);
    }

    public void setPalette(Skin.Palette p) {
        palette = p;
        applyBackground();
        updateDescription();
        invalidate();
    }

    public void setOnCheckedChangeListener(OnCheckedChangeListener l) {
        listener = l;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value) {
        if (checked == value) {
            applyBackground();
            updateDescription();
            invalidate();
            return;
        }
        checked = value;
        animateThumb();
        applyBackground();
        updateDescription();
        invalidate();
    }

    private void animateThumb() {
        float target = checked ? 1f : 0f;
        if (animator != null) animator.cancel();
        int level = Anim.level(getContext());
        if (level == Anim.OFF) {
            fraction = target;
            invalidate();
            return;
        }
        animator = ValueAnimator.ofFloat(fraction, target);
        animator.setDuration(Anim.duration(getContext(), 180L));
        if (level == Anim.ELEGANT) {
            animator.setInterpolator(new OvershootInterpolator(0.7f));
        }
        animator.addUpdateListener(a -> {
            fraction = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        checked = !checked;
        animateThumb();
        applyBackground();
        updateDescription();
        invalidate();
        if (listener != null) listener.onCheckedChanged(this, checked);
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setCheckable(true);
        info.setChecked(checked);
        info.setClassName("android.widget.Switch");
    }

    private void updateDescription() {
        setContentDescription(checked
                ? Lang.t("锁机已开启，点击切换为不锁机")
                : Lang.t("当前不锁机，点击开启锁机"));
    }

    private void applyBackground() {
        if (palette == null) return;
        if (compact) {
            setBackground(null);
        } else {
            setBackground(Ui.roundRect(checked ? palette.accentSoft : palette.chipFill,
                    dp(18), checked ? palette.accent : palette.cardBorder, dp(1)));
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int desiredW = compact ? dp(62) : dp(260);
        int desiredH = compact ? dp(32) : dp(58);
        setMeasuredDimension(resolveSize(desiredW, widthMeasureSpec),
                resolveSize(desiredH, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (palette == null) return;
        int w = getWidth();
        int h = getHeight();
        if (compact) {
            float left = dp(2);
            float top = dp(2);
            float right = w - dp(2);
            float bottom = h - dp(2);
            drawSwitch(canvas, left, top, right, bottom);
            return;
        }
        float trackH = Math.min(dp(32), h - dp(12));
        float trackW = dp(56);
        float right = w - dp(14);
        float left = right - trackW;
        float top = (h - trackH) / 2f;
        float bottom = top + trackH;
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(sp(14f));
        paint.setColor(palette.ink);
        canvas.drawText(checked ? Lang.t("锁机 · 已开启") : Lang.t("不锁机 · 未开启"), dp(14), h * 0.43f, paint);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(sp(11.5f));
        paint.setColor(palette.muted);
        canvas.drawText(checked ? Lang.t("非白名单应用会被拦截") : Lang.t("只记录专注，不拦截其他应用"), dp(14), h * 0.76f, paint);
        drawSwitch(canvas, left, top, right, bottom);
    }

    private void drawSwitch(Canvas canvas, float left, float top, float right, float bottom) {
        float trackH = bottom - top;
        rect.set(left, top, right, bottom);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(checked ? palette.accent : palette.chipFill);
        canvas.drawRoundRect(rect, trackH / 2f, trackH / 2f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, dp(1)));
        paint.setColor(checked ? palette.accent : palette.cardBorder);
        canvas.drawRoundRect(rect, trackH / 2f, trackH / 2f, paint);
        float radius = trackH / 2f - dp(3);
        float travel = Math.max(0f, rect.width() - radius * 2f - dp(6));
        float cx = left + dp(3) + radius + travel * fraction;
        float cy = (top + bottom) / 2f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(checked ? palette.onAccent : palette.ink);
        canvas.drawCircle(cx, cy, radius, paint);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private float sp(float v) {
        return v * getResources().getDisplayMetrics().scaledDensity;
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        super.onDetachedFromWindow();
    }
}
