package com.shoujie.app;

import android.content.Context;
import android.media.AudioManager;
import android.media.SoundPool;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Optional light sound/haptic feedback for sheep interactions and growth rewards. */
public final class GrowthFeedback {
    private static SoundPool pool;
    private static int soundId;
    private static boolean loaded;

    private GrowthFeedback() {}

    private static boolean enabled(Context c) {
        if (c == null || !Growth.feedbackEnabled(c)) return false;
        // The interaction animations and extra feedback follow the app's animation level.
        return Anim.level(c) != Anim.OFF;
    }

    public static void sound(Context c) {
        if (!enabled(c)) return;
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null && am.getRingerMode() == AudioManager.RINGER_MODE_SILENT) return;
            ensure(c);
            if (pool != null && loaded) pool.play(soundId, 0.55f, 0.55f, 1, 0, 1f);
        } catch (Exception ignored) {
        }
    }

    public static void haptic(View view, boolean strong) {
        if (view == null || !enabled(view.getContext())) return;
        try {
            view.performHapticFeedback(strong
                    ? HapticFeedbackConstants.LONG_PRESS
                    : HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Exception ignored) {
        }
    }

    private static void ensure(Context c) {
        if (pool != null) return;
        try {
            SoundPool p = new SoundPool.Builder().setMaxStreams(2).build();
            p.setOnLoadCompleteListener((soundPool, sampleId, status) -> {
                if (status == 0) loaded = true;
            });
            soundId = p.load(c.getApplicationContext(), R.raw.growth_chime, 1);
            pool = p;
        } catch (Exception ignored) {
        }
    }
}
