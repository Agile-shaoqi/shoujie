package com.shoujie.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

import java.util.WeakHashMap;

/**
 * Height/opacity fold that only changes the panel itself. A new toggle cancels the
 * running value animation and starts from the current height and alpha, so rapid taps
 * reverse smoothly instead of snapping the whole scrolling page.
 */
final class FoldAnim {
    private static final WeakHashMap<View, FoldAnim> ACTIVE = new WeakHashMap<>();

    private final View view;
    private ValueAnimator animator;
    private boolean expanded;

    private FoldAnim(View view) {
        this.view = view;
    }

    static void setExpanded(View view, boolean expand, boolean animate, long durationMs) {
        if (view == null) return;
        FoldAnim fold = ACTIVE.get(view);
        if (fold == null) {
            fold = new FoldAnim(view);
            ACTIVE.put(view, fold);
        }
        fold.move(expand, animate, durationMs);
    }

    /** Stops any running fold without changing the panel's current geometry. */
    static void cancel(View view) {
        if (view == null) return;
        FoldAnim fold = ACTIVE.remove(view);
        if (fold != null) {
            ValueAnimator running = fold.animator;
            fold.animator = null;
            if (running != null) running.cancel();
        }
    }

    private void move(boolean expand, boolean animate, long durationMs) {
        if (animator != null) {
            ValueAnimator running = animator;
            animator = null;
            running.cancel();
        }
        expanded = expand;

        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp == null) return;
        boolean wasVisible = view.getVisibility() == View.VISIBLE;
        int startHeight = 0;
        if (wasVisible) {
            if (lp.height >= 0) startHeight = lp.height;
            if (startHeight <= 0) startHeight = Math.max(0, view.getHeight());
        }
        float startAlpha = wasVisible ? view.getAlpha() : 0f;
        float targetAlpha = expand ? 1f : 0f;
        view.setVisibility(View.VISIBLE);

        int targetHeight = expand ? measureHeight(view) : 0;
        if (targetHeight < 0) targetHeight = 0;

        if (expand) view.setAlpha(startAlpha);
        if (!animate || durationMs <= 0 || (startHeight == targetHeight
                && Math.abs(startAlpha - targetAlpha) < 0.001f)) {
            finish(lp, expand);
            ACTIVE.remove(view);
            return;
        }

        lp.height = startHeight;
        view.setAlpha(startAlpha);
        view.requestLayout();

        final int fromHeight = startHeight;
        final int toHeight = targetHeight;
        final float fromAlpha = startAlpha;
        final float toAlpha = targetAlpha;
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(durationMs);
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(a -> {
            float fraction = (float) a.getAnimatedValue();
            lp.height = Math.round(fromHeight + (toHeight - fromHeight) * fraction);
            view.setAlpha(fromAlpha + (toAlpha - fromAlpha) * fraction);
            view.requestLayout();
        });
        anim.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                if (animator != a) return;
                animator = null;
                ACTIVE.remove(view);
                finish(lp, expanded);
            }
        });
        animator = anim;
        anim.start();
    }

    private int measureHeight(View panel) {
        int width = panel.getWidth();
        if (width <= 0 && panel.getParent() instanceof View) {
            View parent = (View) panel.getParent();
            width = parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();
            ViewGroup.LayoutParams lp = panel.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) lp;
                width -= margins.leftMargin + margins.rightMargin;
            }
        }
        if (width <= 0) {
            width = panel.getResources().getDisplayMetrics().widthPixels;
        }
        int widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        panel.measure(widthSpec, heightSpec);
        return panel.getMeasuredHeight();
    }

    private void finish(ViewGroup.LayoutParams lp, boolean expand) {
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        view.setAlpha(expand ? 1f : 0f);
        view.setVisibility(expand ? View.VISIBLE : View.GONE);
        view.requestLayout();
    }
}
