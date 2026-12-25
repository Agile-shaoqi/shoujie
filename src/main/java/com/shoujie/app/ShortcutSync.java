package com.shoujie.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the long-press launcher shortcuts in the app's chosen accent color.
 * Static shortcuts in shortcuts.xml have no theme state, so they are overridden by
 * dynamic shortcuts with the same ids once the app has started (or accent changes).
 */
final class ShortcutSync {
    private static final String[] IDS = {
            "start_focus", "new_plan", "new_future", "new_checkin", "growth"
    };
    private static final int[] ICONS = {
            R.drawable.ic_ram_dark, R.drawable.ic_nav_plan, R.drawable.ic_nav_calendar,
            R.drawable.ic_nav_checkin, R.drawable.ic_ram_dark
    };
    private static final String[] LABELS = {
            "开始专注", "新建计划", "新建倒计时", "新建打卡", "小羊成长"
    };

    private ShortcutSync() {}

    static void sync(Context context) {
        if (context == null || Build.VERSION.SDK_INT < 25) return;
        Context c = context.getApplicationContext();
        try {
            ShortcutManager manager = (ShortcutManager) c.getSystemService(Context.SHORTCUT_SERVICE);
            if (manager == null) return;
            int limit = manager.getMaxShortcutCountPerActivity();
            if (limit <= 0) return;
            int accent = Skin.getAccentColor(c);
            int size = Math.max(1, Math.round(48f * c.getResources().getDisplayMetrics().density));
            List<ShortcutInfo> shortcuts = new ArrayList<>();
            int count = Math.min(IDS.length, limit);
            for (int i = 0; i < count; i++) {
                String label = Lang.t(LABELS[i]);
                Drawable drawable = c.getDrawable(ICONS[i]);
                if (drawable == null) continue;
                drawable = drawable.mutate();
                drawable.setTint(accent);
                Bitmap icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(icon);
                drawable.setBounds(0, 0, size, size);
                drawable.draw(canvas);
                Intent intent = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("shoujie://shortcut/" + IDS[i]));
                intent.setClass(c, ShortcutActivity.class);
                shortcuts.add(new ShortcutInfo.Builder(c, IDS[i])
                        .setShortLabel(label)
                        .setLongLabel(label)
                        .setIcon(Icon.createWithBitmap(icon))
                        .setIntent(intent)
                        .setRank(i)
                        .build());
            }
            if (!shortcuts.isEmpty()) manager.setDynamicShortcuts(shortcuts);
        } catch (Exception ignored) {
            // Some launchers do not support dynamic shortcuts; the static ones still work.
        }
    }
}
