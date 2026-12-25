package com.shoujie.app;

import android.app.Activity;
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
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One place to check every permission the guardian needs. */
public class SelfCheckActivity extends ShoujieActivity {
    private LinearLayout column;
    private TextView summary;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Skin.applySecondaryWindow(this);
        Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        column.setPadding(pad, dp(12), pad, dp(30));
        scroll.addView(column, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText(Lang.t("返回"));
        back.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_back_arrow, 0, 0, 0);
        back.setCompoundDrawablePadding(dp(2));
        back.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(p.accentText));
        back.setTextColor(p.accentText);
        back.setTextSize(15);
        back.setPadding(0, dp(8), dp(18), dp(8));
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = new TextView(this);
        title.setText(Lang.t("守护权限自检"));
        title.setTextColor(p.ink);
        title.setTextSize(22);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        column.addView(header);

        summary = new TextView(this);
        summary.setTextSize(13f);
        summary.setTextColor(p.muted);
        summary.setPadding(0, dp(2), 0, dp(12));
        column.addView(summary);

        addRow(p, "无障碍服务",
                "锁机悬浮层需要无障碍服务；请开启“守界/专注锁机”的无障碍权限。",
                () -> runSafe(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addRow(p, "悬浮窗",
                "用于显示锁机拦截层，以及在锁机页打开白名单应用。",
                () -> runSafe(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()))));
        addRow(p, "通知",
                "专注进行中、计划提醒和更新提示需要通知权限。",
                this::openNotificationSettings);
        addRow(p, "精确闹钟",
                "用于按计划时间准时提醒和结束专注；部分系统会默认关闭。",
                this::openExactAlarmSettings);
        addRow(p, "电池优化",
                "关闭对守界的电池优化可减少后台计时和提醒被系统限制。",
                () -> runSafe(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        addRow(p, "Shizuku 自动恢复",
                "可用 Shizuku 在系统重启/更新后自动补回无障碍服务。",
                this::openShizuku);
        scroll.setClipToPadding(false);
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

    private void addRow(Skin.Palette p, String title, String desc, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(Ui.roundRect(p.cardFill, dp(18), p.cardBorder, dp(1)));
        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = new TextView(this);
        titleView.setText(Lang.t(title));
        titleView.setTextSize(15);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setTextColor(p.ink);
        textCol.addView(titleView);
        TextView descView = new TextView(this);
        descView.setText(Lang.t(desc));
        descView.setTextSize(13);
        descView.setTextColor(p.muted);
        descView.setLineSpacing(dp(2), 1f);
        descView.setPadding(0, dp(3), 0, 0);
        textCol.addView(descView);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        card.addView(textCol, tp);
        if (action != null) {
            TextView button = new TextView(this);
            button.setText(Lang.t("去设置"));
            button.setTextSize(13f);
            button.setTextColor(p.accentText);
            button.setPadding(dp(10), dp(8), 0, dp(8));
            button.setOnClickListener(v -> action.run());
            card.addView(button);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(9);
        column.addView(card, lp);
    }

    private void refresh() {
        if (column == null) return;
        Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        boolean acc = Util.isAccessibilityEnabled(this);
        boolean connected = LockAccessibilityService.connected;
        boolean overlay = Settings.canDrawOverlays(this);
        boolean notif = Util.notificationsEnabled(this);
        boolean exact = exactAlarmAllowed();
        boolean battery = batteryIgnoring();
        boolean shizuku = ShizukuAutoRestore.isSupported()
                && ShizukuAutoRestore.isEnabled(this)
                && ShizukuAutoRestore.isBinderReady()
                && ShizukuAutoRestore.isPermissionGranted();
        int ok = 0, total = 6;
        if (acc) ok++;
        if (overlay) ok++;
        if (notif) ok++;
        if (exact) ok++;
        if (battery) ok++;
        if (shizuku) ok++;
        StringBuilder sb = new StringBuilder();
        sb.append(Lang.t("上次检查：")).append(new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
                .format(new Date())).append("\n");
        sb.append(Lang.t("已就绪 ")).append(ok).append("/").append(total);
        if (connected) {
            sb.append(Lang.t(" · 无障碍服务已连接"));
        }
        summary.setText(sb.toString());
        summary.setTextColor(ok >= 5 ? p.accentText : p.warnText);
    }

    private boolean exactAlarmAllowed() {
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

    private void openNotificationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            runSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        }
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        runSafe(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    private void openShizuku() {
        if (!ShizukuAutoRestore.isSupported()) {
            Toast.makeText(this, Lang.t("需要 Android 8.0 及以上"), Toast.LENGTH_SHORT).show();
            return;
        }
        if (!ShizukuAutoRestore.isBinderReady()) {
            try {
                Intent launch = getPackageManager().getLaunchIntentForPackage("moe.shizuku.manager");
                if (launch != null) {
                    startActivity(launch);
                    return;
                }
            } catch (Exception ignored) {
            }
            Toast.makeText(this, Lang.t("请先启动 Shizuku"), Toast.LENGTH_SHORT).show();
            return;
        }
        ShizukuAutoRestore.setEnabled(this, true);
        if (!ShizukuAutoRestore.isPermissionGranted()) {
            ShizukuAutoRestore.requestPermission();
            Toast.makeText(this, Lang.t("请在 Shizuku 授权弹窗中允许守界"), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, Lang.t("Shizuku 自动恢复已开启"), Toast.LENGTH_SHORT).show();
        }
    }

    private void runSafe(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, Lang.t("无法打开系统设置"), Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {
        return Util.dp(this, value);
    }
}
