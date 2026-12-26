package com.shoujie.app;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.Map;

/** First-run setup and live fault check: why, status, fallback and a visible lock demo. */
public class SetupWizardActivity extends ShoujieActivity {
    private final Map<String, TextView> badges = new LinkedHashMap<>();
    private TextView summary;
    private Skin.Palette p;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = Skin.palette(this, Skin.currentTone(this));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        col.setPadding(pad, dp(12), pad, dp(30));

        TextView back = new TextView(this);
        back.setText("←  " + Lang.t("返回"));
        back.setTextColor(p.accentText);
        back.setTextSize(15);
        back.setPadding(0, dp(8), 0, dp(8));
        back.setOnClickListener(v -> finish());
        col.addView(back);
        TextView title = new TextView(this);
        title.setText(Lang.t("首次设置与故障自检"));
        title.setTextColor(p.ink);
        title.setTextSize(24);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        col.addView(title);
        TextView intro = new TextView(this);
        intro.setText(Lang.t("每项权限做一件事。没有全部开启也能用，下面会告诉你少了什么。"));
        intro.setTextColor(p.muted);
        intro.setTextSize(13f);
        intro.setLineSpacing(dp(2), 1f);
        intro.setPadding(0, dp(4), 0, dp(10));
        col.addView(intro);
        summary = new TextView(this);
        summary.setTextSize(15f);
        summary.setTypeface(Typeface.DEFAULT_BOLD);
        summary.setPadding(0, dp(2), 0, dp(8));
        col.addView(summary);
        TextView brand = new TextView(this);
        brand.setText(Lang.t("品牌设置路径：")
                + SetupGuidePolicy.brandHint(Build.MANUFACTURER, Build.MODEL));
        brand.setTextSize(12.5f);
        brand.setTextColor(p.muted);
        brand.setLineSpacing(dp(2), 1f);
        brand.setPadding(dp(12), dp(10), dp(12), dp(10));
        brand.setBackground(Ui.roundRect(p.cardFill, dp(14), p.cardBorder, dp(1)));
        col.addView(brand);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(10), 0, dp(4));
        TextView check = pill(Lang.t("重新自检"), true);
        check.setOnClickListener(v -> {
            refresh();
            Toast.makeText(this, Lang.t("已重新检查各项状态。"), Toast.LENGTH_SHORT).show();
        });
        TextView demo = pill(Lang.t("自检演示"), false);
        demo.setOnClickListener(v -> startActivity(new Intent(this, GuardDemoActivity.class)));
        actions.addView(check, weighted());
        LinearLayout.LayoutParams dLp = weighted();
        dLp.leftMargin = dp(8);
        actions.addView(demo, dLp);
        col.addView(actions);

        addCard(col, "accessibility", Lang.t("无障碍服务"),
                () -> openSafe(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)), false);
        addCard(col, "overlay", Lang.t("悬浮窗"), this::openOverlay, false);
        addCard(col, "notification", Lang.t("通知"), this::openNotifications, false);
        addCard(col, "exact", Lang.t("精确闹钟"), this::openExactAlarm, false);
        addCard(col, "battery", Lang.t("电池优化"), () -> openSafe(new Intent(
                Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)), false);
        addCard(col, "shizuku", Lang.t("Shizuku 自动恢复"), () ->
                openSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()))), true);
        scroll.addView(col);
        setContentView(scroll);
        Ui.bindPressAnimations(scroll);
        Skin.applyAccentToView(this, scroll);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void addCard(LinearLayout col, String key, String title, Runnable action, boolean optional) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(11), dp(14), dp(11));
        card.setBackground(Ui.roundRect(p.cardFill, dp(18), p.cardBorder, dp(1)));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextColor(p.ink);
        tv.setTextSize(16f);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView badge = new TextView(this);
        badge.setTextSize(12f);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        badges.put(key, badge);
        top.addView(badge);
        card.addView(top);
        TextView why = new TextView(this);
        why.setText(Lang.t(SetupGuidePolicy.why(key)) + "\n" + Lang.t(SetupGuidePolicy.fallback(key)));
        why.setTextColor(p.muted);
        why.setTextSize(13f);
        why.setLineSpacing(dp(2), 1f);
        why.setPadding(0, dp(5), 0, dp(6));
        card.addView(why);
        TextView go = pill(Lang.t("去设置"), false);
        go.setOnClickListener(v -> action.run());
        card.addView(go);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(9);
        col.addView(card, lp);
        final String k = key;
        final boolean opt = optional;
        card.post(() -> updateBadge(k, opt));
    }

    private void refresh() {
        if (summary == null) return;
        boolean acc = Util.isAccessibilityEnabled(this);
        boolean overlay = Settings.canDrawOverlays(this);
        boolean notif = Util.notificationsEnabled(this);
        boolean exact = exactAllowed();
        boolean battery = batteryIgnoring();
        boolean shizuku = ShizukuAutoRestore.isSupported()
                && ShizukuAutoRestore.isEnabled(this)
                && ShizukuAutoRestore.isBinderReady()
                && ShizukuAutoRestore.isPermissionGranted();
        int ok = (acc ? 1 : 0) + (overlay ? 1 : 0) + (notif ? 1 : 0)
                + (exact ? 1 : 0) + (battery ? 1 : 0);
        summary.setText(Lang.t("核心权限已就绪 ") + ok + "/5"
                + (acc ? (LockAccessibilityService.connected ? Lang.t(" · 无障碍已连接") : Lang.t(" · 无障碍已开启"))
                : Lang.t(" · 先开启前两项，锁机才会生效")));
        summary.setTextColor(ok >= 4 ? p.accentText : p.warnText);
        for (Map.Entry<String, TextView> e : badges.entrySet()) updateBadge(e.getKey(), "shizuku".equals(e.getKey()));
    }

    private void updateBadge(String key, boolean optional) {
        boolean ready;
        if ("accessibility".equals(key)) ready = Util.isAccessibilityEnabled(this);
        else if ("overlay".equals(key)) ready = Settings.canDrawOverlays(this);
        else if ("notification".equals(key)) ready = Util.notificationsEnabled(this);
        else if ("exact".equals(key)) ready = exactAllowed();
        else if ("battery".equals(key)) ready = batteryIgnoring();
        else ready = ShizukuAutoRestore.isSupported() && ShizukuAutoRestore.isEnabled(this)
                    && ShizukuAutoRestore.isBinderReady() && ShizukuAutoRestore.isPermissionGranted();
        TextView badge = badges.get(key);
        if (badge == null) return;
        badge.setText(SetupGuidePolicy.readyLabel(ready, optional));
        badge.setTextColor(ready ? p.accentText : p.warnText);
        badge.setBackgroundResource(ready ? R.drawable.bg_button_soft : R.drawable.bg_pill);
    }

    private boolean exactAllowed() {
        if (Build.VERSION.SDK_INT < 31) return true;
        try {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            return am == null || am.canScheduleExactAlarms();
        } catch (Exception e) {
            return false;
        }
    }

    private boolean batteryIgnoring() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Exception e) {
            return false;
        }
    }

    private void openOverlay() {
        openSafe(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private void openNotifications() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            openSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private void openExactAlarm() {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName())));
                return;
            } catch (Exception ignored) {
            }
        }
        openSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    private void openSafe(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, Lang.t("无法打开系统设置"), Toast.LENGTH_SHORT).show();
        }
    }

    private TextView pill(String text, boolean primary) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(14f);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(12), dp(9), dp(12), dp(9));
        v.setTextColor(primary ? android.graphics.Color.WHITE : p.accentText);
        v.setBackgroundResource(primary ? R.drawable.bg_button_primary : R.drawable.bg_button_soft);
        return v;
    }

    private LinearLayout.LayoutParams weighted() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }
}
