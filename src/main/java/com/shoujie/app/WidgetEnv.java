package com.shoujie.app;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.os.Bundle;

/** Widget size snapshot taken from the launcher's current widget options. */
public final class WidgetEnv {
    public static final int SMALL = 0;
    public static final int MEDIUM = 1;
    public static final int LARGE = 2;

    public static final class Spec {
        public int widthDp;
        public int heightDp;
        public int widthPx;
        public int heightPx;
        public int sizeClass;
    }

    private WidgetEnv() {
    }

    public static Spec of(Context c, int widgetId, int type) {
        Spec s = new Spec();
        int w = 0;
        int h = 0;
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(c);
            Bundle options = manager.getAppWidgetOptions(widgetId);
            if (options != null) {
                w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
            }
        } catch (Exception ignored) {
        }
        if (w <= 0 || h <= 0) {
            int[] fallback = fallback(type);
            if (w <= 0) w = fallback[0];
            if (h <= 0) h = fallback[1];
        }
        s.widthDp = w;
        s.heightDp = h;
        float density = c.getResources().getDisplayMetrics().density;
        // RemoteViews travels through Binder. Keep the ARGB bitmap under ~480 KB
        // while preserving the widget aspect ratio instead of clamping each axis at 360px.
        int pw = Math.max(120, Math.round(w * density));
        int ph = Math.max(120, Math.round(h * density));
        final long maxPixels = 120_000L;
        long pixels = (long) pw * ph;
        if (pixels > maxPixels) {
            double scale = Math.sqrt((double) maxPixels / pixels);
            pw = Math.max(120, (int) Math.round(pw * scale));
            ph = Math.max(120, (int) Math.round(ph * scale));
        }
        s.widthPx = pw;
        s.heightPx = ph;
        if (w < 180) s.sizeClass = SMALL;
        else if (h >= 210) s.sizeClass = LARGE;
        else s.sizeClass = MEDIUM;
        return s;
    }

    private static int[] fallback(int type) {
        switch (type) {
            case WidgetSupport.TYPE_QUICK:
                return new int[]{250, 110};
            case WidgetSupport.TYPE_COUNTDOWN:
                return new int[]{110, 110};
            case WidgetSupport.TYPE_TODAY:
                return new int[]{250, 170};
            case WidgetSupport.TYPE_FOCUS:
                return new int[]{110, 110};
            case WidgetSupport.TYPE_FUTURE:
                return new int[]{250, 110};
            case WidgetSupport.TYPE_COMBINED:
                return new int[]{250, 230};
            case WidgetSupport.TYPE_GROWTH:
                return new int[]{250, 170};
            default:
                return new int[]{250, 170};
        }
    }
}
