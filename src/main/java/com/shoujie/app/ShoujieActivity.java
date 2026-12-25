package com.shoujie.app;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;

/**
 * 所有界面 Activity 的基类。
 * 在系统创建界面之前套用应用内深浅模式配置，使 XML 资源与主题一致。
 */
public abstract class ShoujieActivity extends Activity {
    private int appliedThemeGeneration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int level = Anim.level(this);
        if (level == Anim.OFF) {
            getWindow().setWindowAnimations(R.style.ActivityAnimationOff);
        } else if (level == Anim.SMOOTH) {
            getWindow().setWindowAnimations(R.style.ActivityAnimationSmooth);
        } else if (level == Anim.ELEGANT) {
            getWindow().setWindowAnimations(R.style.ActivityAnimationElegant);
        } else {
            // Do not fall back to the device's window animation (which may slide or
            // zoom the entire page). Standard uses a short fade in place.
            getWindow().setWindowAnimations(R.style.ActivityAnimationStandard);
        }
    }

    @Override
    protected void attachBaseContext(Context newBase) {
        Context wrapped = Skin.wrapNightContext(newBase);
        super.attachBaseContext(wrapped);
        appliedThemeGeneration = Skin.themeGeneration();
    }

    /** 如果深浅模式在后台发生变化，在回到该界面前重建一次。 */
    boolean ensureThemeCurrent() {
        if (appliedThemeGeneration == Skin.themeGeneration()) return false;
        appliedThemeGeneration = Skin.themeGeneration();
        recreate();
        return true;
    }
}
