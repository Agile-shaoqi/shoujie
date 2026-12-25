package com.shoujie.app;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;

/** 把真实窗口背景 + 当前页面画成截图，供开屏和三处流体转场使用。 */
public final class ScreenSnapshot {
    private ScreenSnapshot() {}

    /** 窗口级截图（包含状态栏背景区域，不包含系统图标），用于进入全屏计时页的上一屏。 */
    public static Bitmap captureWindow(Activity activity, View root, Drawable windowBackground) {
        if (activity == null || root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return null;
        View decor = activity.getWindow().getDecorView();
        int dw = decor.getWidth();
        int dh = decor.getHeight();
        if (dw <= 0 || dh <= 0) return null;
        int[] rootLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        Bitmap bitmap = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawBackground(canvas, windowBackground, 0, 0, dw, dh);
        canvas.save();
        canvas.translate(rootLoc[0], rootLoc[1]);
        root.draw(canvas);
        canvas.restore();
        return bitmap;
    }

    /** 根视图区域截图（含后面的窗口背景），用于开屏展示。 */
    public static Bitmap captureContent(Activity activity, View root, Drawable windowBackground) {
        if (activity == null || root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return null;
        View decor = activity.getWindow().getDecorView();
        int dw = decor.getWidth();
        int dh = decor.getHeight();
        int[] rootLoc = new int[2];
        root.getLocationInWindow(rootLoc);
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawBackground(canvas, windowBackground, -rootLoc[0], -rootLoc[1], dw, dh);
        root.draw(canvas);
        return bitmap;
    }

    /** 悬浮层自身（例如锁机页）截图；根视图本身包含背景。 */
    public static Bitmap captureRoot(View root) {
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return null;
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        root.draw(canvas);
        return bitmap;
    }

    private static void drawBackground(Canvas canvas, Drawable bg, int left, int top, int right, int bottom) {
        if (bg == null) return;
        try {
            bg.setBounds(left, top, right, bottom);
            bg.draw(canvas);
        } catch (Exception ignored) {
        }
    }

    public static View firstChild(Activity activity) {
        View content = activity.findViewById(android.R.id.content);
        if (content instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) content;
            if (g.getChildCount() > 0) return g.getChildAt(0);
        }
        return null;
    }
}
