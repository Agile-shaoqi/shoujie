package com.shoujie.app;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.PowerManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public final class SoundManager {
    public static final int RAIN = 0;
    public static final int FOREST = 1;
    public static final int CAFE = 2;
    public static final int WAVES = 3;
    public static final int FIRE = 4;
    public static final int WIND = 5;
    public static final int THUNDER = 6;
    public static final int STREAM = 7;
    private static final String[] LABELS = {
            "雨声", "森林", "咖啡馆", "海浪", "篝火", "风", "远雷", "溪流"
    };
    private static final String[] DESCRIPTIONS = {
            "细雨敲窗", "风过树梢", "低语与杯碟", "潮汐起落",
            "木柴噼啪", "旷野风声", "远处闷雷", "潺潺流水"
    };
    private static final String[] FILES = {
            "rain.ogg", "forest.ogg", "cafe.ogg", "waves.ogg",
            "fire.ogg", "wind.ogg", "thunder.ogg", "stream.ogg"
    };
    private static final SoundManager INSTANCE = new SoundManager();

    private MediaPlayer player;
    private int currentId = -1;

    private SoundManager() {
    }

    public static SoundManager get() {
        return INSTANCE;
    }

    public static String label(int id) {
        if (id < 0 || id >= LABELS.length) return "";
        return Lang.t(LABELS[id]);
    }

    public static String description(int id) {
        if (id < 0 || id >= DESCRIPTIONS.length) return "";
        return Lang.t(DESCRIPTIONS[id]);
    }

    public static int count() {
        return FILES.length;
    }

    public int currentId() {
        return currentId;
    }

    public boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    public boolean toggle(Context context, int id) {
        if (isPlaying() && currentId == id) {
            stop();
            return false;
        }
        return play(context, id);
    }

    public boolean play(Context context, int id) {
        if (id < 0 || id >= FILES.length) return false;
        stop();
        Context app = context.getApplicationContext();
        MediaPlayer mp = new MediaPlayer();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build());
            }
            try {
                AssetFileDescriptor afd = app.getAssets().openFd("sounds/" + FILES[id]);
                mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                afd.close();
            } catch (Exception compressedAsset) {
                // Robust fallback if an asset was packaged compressed.
                File dir = new File(app.getCacheDir(), "sounds");
                if (!dir.exists()) dir.mkdirs();
                File out = new File(dir, FILES[id]);
                try (InputStream in = app.getAssets().open("sounds/" + FILES[id]);
                     FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                }
                mp.setDataSource(out.getAbsolutePath());
            }
            mp.setLooping(true);
            mp.setVolume(0.85f, 0.85f);
            try {
                mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
            } catch (Exception ignored) {
            }
            mp.setOnErrorListener((mediaPlayer, what, extra) -> {
                release();
                return true;
            });
            mp.prepare();
            mp.start();
            player = mp;
            currentId = id;
            return true;
        } catch (Exception e) {
            try {
                mp.release();
            } catch (Exception ignored) {
            }
            player = null;
            return false;
        }
    }

    public void stop() {
        release();
    }

    private void release() {
        if (player != null) {
            try {
                if (player.isPlaying()) player.stop();
            } catch (Exception ignored) {
            }
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
    }
}
