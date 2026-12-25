package com.shoujie.app;

import android.content.Context;
import android.provider.Settings;

/** Central switch for the four app animation levels. */
public final class Anim {
    public static final int OFF = 0;
    public static final int SMOOTH = 1;
    public static final int STANDARD = 2;
    public static final int ELEGANT = 3;

    private static final String PREF = "shoujie";
    private static final String KEY = "animation_level";
    private static Boolean systemAnimationsOff;

    private Anim() {
    }

    public static int rawLevel(Context context) {
        int value = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY, STANDARD);
        return Math.max(OFF, Math.min(ELEGANT, value));
    }

    /** Re-read the system animation scales so the app can follow "remove animations". */
    public static void refreshSystem(Context context) {
        try {
            float animator = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            float window = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.WINDOW_ANIMATION_SCALE, 1f);
            float transition = Settings.Global.getFloat(context.getContentResolver(),
                    Settings.Global.TRANSITION_ANIMATION_SCALE, 1f);
            systemAnimationsOff = animator <= 0.01f || window <= 0.01f || transition <= 0.01f;
        } catch (Exception e) {
            systemAnimationsOff = false;
        }
    }

    public static boolean systemAnimationsOff(Context context) {
        if (systemAnimationsOff == null) refreshSystem(context);
        return Boolean.TRUE.equals(systemAnimationsOff);
    }

    public static int level(Context context) {
        if (systemAnimationsOff(context)) return OFF;
        return rawLevel(context);
    }

    public static void setLevel(Context context, int level) {
        int value = Math.max(OFF, Math.min(ELEGANT, level));
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY, value).apply();
    }

    public static String label(Context context, int level) {
        switch (level) {
            case OFF:
                return Lang.t("关");
            case SMOOTH:
                return Lang.t("流畅");
            case ELEGANT:
                return Lang.t("优雅");
            default:
                return Lang.t("标准");
        }
    }

    public static String label(Context context) {
        return label(context, level(context));
    }

    public static String summaryLabel(Context context) {
        if (systemAnimationsOff(context) && rawLevel(context) != OFF) {
            return Lang.t("关") + "（" + Lang.t("跟随系统") + "）";
        }
        return label(context);
    }

    public static boolean off(Context context) {
        return level(context) == OFF;
    }

    public static boolean smooth(Context context) {
        return level(context) == SMOOTH;
    }

    public static boolean standard(Context context) {
        return level(context) == STANDARD;
    }

    public static boolean elegant(Context context) {
        return level(context) == ELEGANT;
    }

    /** True for the two motion-rich levels that keep the custom ink/splash transitions. */
    public static boolean motion(Context context) {
        return level(context) >= STANDARD;
    }

    /** Scale a normal duration; Off means instant, Smooth trims long tails. */
    public static long duration(Context context, long standardMs) {
        int level = level(context);
        if (level == OFF) return 0L;
        if (level == SMOOTH) return Math.min(160L, standardMs);
        if (level == ELEGANT) return Math.round(standardMs * 1.3f);
        return standardMs;
    }

    /** Staggered list entrances are removed in Smooth and stronger in Elegant. */
    public static long entryDelay(Context context, long standardDelay) {
        int level = level(context);
        if (level <= SMOOTH) return 0L;
        if (level == ELEGANT) return Math.round(standardDelay * 1.35f);
        return standardDelay;
    }

    public static float entryOffset(Context context, float standardDp) {
        int level = level(context);
        if (level <= SMOOTH) return 0f;
        if (level == ELEGANT) return standardDp * 1.8f;
        return standardDp;
    }
}
