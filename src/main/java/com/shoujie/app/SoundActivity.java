package com.shoujie.app;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

public class SoundActivity extends ShoujieActivity {
    private final int[] ids = {
            R.id.tile_rain, R.id.tile_forest, R.id.tile_cafe, R.id.tile_waves,
            R.id.tile_fire, R.id.tile_wind, R.id.tile_thunder, R.id.tile_stream
    };
    private final int[] sounds = {
            SoundManager.RAIN, SoundManager.FOREST, SoundManager.CAFE, SoundManager.WAVES,
            SoundManager.FIRE, SoundManager.WIND, SoundManager.THUNDER, SoundManager.STREAM
    };
    private TextView status;
    private TextView toggle;
    private TextView focus;
    private SoundWaveView wave;
    private View background;
    private ObjectAnimator bgAnimator;
    private ObjectAnimator bgAnimatorY;
    private boolean lastPlaying = false;
    private int lastCurrent = -2;
    private int[] colors;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            SoundManager manager = SoundManager.get();
            if (manager.isPlaying() != lastPlaying || manager.currentId() != lastCurrent) {
                updateUi();
            } else {
                Db.Session session = Db.get(SoundActivity.this).activeSession();
                focus.setText(session == null ? Lang.t("让声音陪你静下来") : Lang.t("专注中：") + session.title);
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sound);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        colors = new int[]{
                getColor(R.color.chart_4), getColor(R.color.chart_1),
                getColor(R.color.chart_2), getColor(R.color.chart_5),
                getColor(R.color.danger), getColor(R.color.chart_3),
                getColor(R.color.chart_8), getColor(R.color.chart_7)};
        status = (TextView) findViewById(R.id.sound_status);
        toggle = (TextView) findViewById(R.id.sound_toggle);
        focus = (TextView) findViewById(R.id.sound_focus);
        wave = (SoundWaveView) findViewById(R.id.sound_wave);
        background = findViewById(R.id.sound_bg);

        findViewById(R.id.sound_back).setOnClickListener(v -> finish());
        for (int i = 0; i < ids.length; i++) {
            final int soundId = sounds[i];
            findViewById(ids[i]).setOnClickListener(v -> {
                SoundManager.get().toggle(SoundActivity.this, soundId);
                updateUi();
            });
        }
        toggle.setOnClickListener(v -> {
            SoundManager manager = SoundManager.get();
            int selected = manager.currentId() >= 0 ? manager.currentId() : SoundManager.RAIN;
            if (manager.isPlaying()) manager.stop();
            else manager.play(SoundActivity.this, selected);
            updateUi();
        });
        int level = Anim.level(this);
        if (level >= Anim.STANDARD) {
            float zoom = level == Anim.ELEGANT ? 1.12f : 1.08f;
            long duration = level == Anim.ELEGANT ? 21000L : 26000L;
            bgAnimator = ObjectAnimator.ofFloat(background, "scaleX", 1f, zoom);
            bgAnimator.setDuration(duration);
            bgAnimator.setRepeatMode(ValueAnimator.REVERSE);
            bgAnimator.setRepeatCount(ValueAnimator.INFINITE);
            bgAnimator.setInterpolator(new DecelerateInterpolator());
            bgAnimator.start();
            bgAnimatorY = ObjectAnimator.ofFloat(background, "scaleY", 1f, zoom);
            bgAnimatorY.setDuration(duration);
            bgAnimatorY.setRepeatMode(ValueAnimator.REVERSE);
            bgAnimatorY.setRepeatCount(ValueAnimator.INFINITE);
            bgAnimatorY.setInterpolator(new DecelerateInterpolator());
            bgAnimatorY.start();
        }
        updateUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (bgAnimator != null) bgAnimator.cancel();
        if (bgAnimatorY != null) bgAnimatorY.cancel();
        super.onDestroy();
    }

    private void updateUi() {
        SoundManager manager = SoundManager.get();
        boolean playing = manager.isPlaying();
        int current = manager.currentId();
        lastPlaying = playing;
        lastCurrent = current;
        int selected = current >= 0 ? current : SoundManager.RAIN;
        status.setText(playing ? Lang.t("正在播放：") + SoundManager.label(current) : Lang.t("选一种声音，陪你静下来"));
        toggle.setText(playing ? Lang.t("停止播放") : Lang.t("播放") + SoundManager.label(selected));
        wave.setActive(playing, colors[selected % colors.length]);

        Db.Session session = Db.get(this).activeSession();
        focus.setText(session == null ? Lang.t("让声音陪你静下来") : Lang.t("专注中：") + session.title);

        for (int i = 0; i < ids.length; i++) {
            View tile = findViewById(ids[i]);
            boolean isSelected = selected == sounds[i];
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.RECTANGLE);
            gd.setCornerRadius(dp(22));
            if (isSelected) {
                gd.setColor((0x40 << 24) | (colors[i] & 0x00FFFFFF));
                gd.setStroke(dp(2), colors[i]);
            } else if (Skin.isDarkMode(this)) {
                gd.setColor(0xCC1B2A26);
                gd.setStroke(dp(1), 0x33FFFFFF);
            } else {
                gd.setColor(0xCCFFFFFF);
                gd.setStroke(dp(1), 0x99FFFFFF);
            }
            tile.setBackground(gd);
            float alpha = isSelected || !playing ? 1f : 0.76f;
            if (Anim.level(this) == Anim.OFF) {
                tile.setAlpha(alpha);
            } else {
                tile.animate().alpha(alpha)
                        .setDuration(Anim.duration(this, 160)).start();
            }
        }
    }

    private int dp(int value) {
        return Util.dp(this, value);
    }
}
