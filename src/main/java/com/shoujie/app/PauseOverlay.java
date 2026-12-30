package com.shoujie.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/** Full-screen breathing pause and soft quota boundary shown just before an app opens. */
public final class PauseOverlay {
    private static final long FRAME_MS = 100L;
    private static PauseOverlay sCurrent;

    private final AccessibilityService service;
    private final Context themed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final WindowManager windowManager;
    private final FrameLayout root;
    private final TextView kicker;
    private final TextView title;
    private final TextView appView;
    private final TextView countdown;
    private final ProgressBar progress;
    private final TextView body;
    private final TextView primary;
    private final TextView secondary;
    private final TextView continueView;
    private final TextView footer;
    private final String pkg;
    private final boolean quotaMode;
    private final int pauseSeconds;
    private final long deadlineElapsed;
    private final int hitsToday;
    private boolean attached;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (sCurrent != PauseOverlay.this) return;
            if (quotaMode) return;
            long leftMs = deadlineElapsed - SystemClock.elapsedRealtime();
            int total = pauseSeconds * 1000;
            int elapsed = total - (int) Math.max(0L, leftMs);
            progress.setProgress(Math.max(0, Math.min(100, elapsed * 100 / total)));
            if (leftMs > 0L) {
                countdown.setText(String.valueOf((leftMs + 999L) / 1000L));
                handler.postDelayed(this, FRAME_MS);
            } else {
                countdown.setVisibility(View.GONE);
                progress.setVisibility(View.GONE);
                revealChoices();
            }
        }
    };

    private PauseOverlay(AccessibilityService service, String pkg, boolean quotaMode,
                         QuotaGuard.Verdict verdict) {
        this.service = service;
        this.pkg = pkg == null ? "" : pkg;
        this.quotaMode = quotaMode;
        this.themed = new ContextThemeWrapper(service, R.style.AppTheme);
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
        root = (FrameLayout) LayoutInflater.from(themed).inflate(R.layout.view_pause_overlay, null);
        kicker = root.findViewById(R.id.pause_kicker);
        title = root.findViewById(R.id.pause_title);
        appView = root.findViewById(R.id.pause_app);
        countdown = root.findViewById(R.id.pause_countdown);
        progress = root.findViewById(R.id.pause_progress);
        body = root.findViewById(R.id.pause_body);
        primary = root.findViewById(R.id.pause_primary);
        secondary = root.findViewById(R.id.pause_secondary);
        continueView = root.findViewById(R.id.pause_continue);
        footer = root.findViewById(R.id.pause_footer);

        String label = applicationLabel(service, pkg);
        if (quotaMode && verdict != null) {
            pauseSeconds = 0;
            deadlineElapsed = 0L;
            hitsToday = 0;
            title.setText(Lang.t("今天的边界到了"));
            appView.setText(Lang.t("你正要打开 ") + label);
            countdown.setVisibility(View.GONE);
            progress.setVisibility(View.GONE);
            body.setText(QuotaGuard.describe(service, verdict));
            primary.setText(Lang.t("放下，回桌面"));
            secondary.setText(Lang.t("再给 5 分钟"));
            continueView.setText(Lang.t("查看我的额度规则"));
            footer.setText(Lang.t("先离开一下，不代表你失败了。"));
            revealChoices();
            primary.setOnClickListener(v -> goHome());
            secondary.setOnClickListener(v -> grantQuotaGrace());
            continueView.setOnClickListener(v -> openRules());
        } else {
            pauseSeconds = FocusBoundaryStore.pauseSeconds(service);
            deadlineElapsed = SystemClock.elapsedRealtime() + pauseSeconds * 1000L;
            SharedPreferences prefs = service.getSharedPreferences("shoujie_focus_boundary", Context.MODE_PRIVATE);
            String key = "pause_hits_" + Util.today();
            hitsToday = prefs.getInt(key, 0) + 1;
            prefs.edit().putInt(key, hitsToday).apply();
            title.setText(Lang.t("先慢三秒"));
            appView.setText(Lang.t("在打开 ") + label + Lang.t(" 之前"));
            countdown.setText(String.valueOf(pauseSeconds));
            progress.setMax(100);
            progress.setProgress(0);
            body.setText(Lang.t("在打开之前，先把这一口气留给自己。\n决定权，还在你手里。"));
            primary.setText(Lang.t("先专注 10 分钟"));
            secondary.setText(Lang.t("只是回条消息"));
            continueView.setText(Lang.t("我知道，继续打开"));
            footer.setText(String.format(Lang.t("今天已经在分心入口停下 %d 次。"), hitsToday));
            countdown.setVisibility(View.VISIBLE);
            progress.setVisibility(View.VISIBLE);
            primary.setVisibility(View.INVISIBLE);
            secondary.setVisibility(View.INVISIBLE);
            continueView.setVisibility(View.INVISIBLE);
            primary.setOnClickListener(v -> startTenMinutes());
            secondary.setOnClickListener(v -> replyOnly());
            continueView.setOnClickListener(v -> continueAnyway());
        }
        Lang.localizeTree(root);
    }

    private void revealChoices() {
        primary.setVisibility(View.VISIBLE);
        secondary.setVisibility(View.VISIBLE);
        continueView.setVisibility(View.VISIBLE);
    }

    private static String applicationLabel(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return Lang.t("这个应用");
        try {
            android.content.pm.ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            CharSequence label = c.getPackageManager().getApplicationLabel(ai);
            if (label != null && label.length() > 0) return label.toString();
        } catch (Exception ignored) {
        }
        return pkg;
    }

    public static boolean isShowing() {
        return sCurrent != null && sCurrent.attached;
    }

    public static void hide() {
        final PauseOverlay current = sCurrent;
        if (current == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) current.release();
        else current.handler.post(current::release);
    }

    public static boolean showPause(AccessibilityService service, String pkg) {
        if (isShowing() || service == null || !LockAccessibilityService.connected) return false;
        PauseOverlay overlay = null;
        try {
            overlay = new PauseOverlay(service, pkg, false, null);
            sCurrent = overlay;
            if (!overlay.attach()) {
                if (sCurrent == overlay) sCurrent = null;
                return false;
            }
            overlay.handler.post(overlay.ticker);
            return true;
        } catch (Exception e) {
            if (overlay != null && sCurrent == overlay) sCurrent = null;
            return false;
        }
    }

    public static boolean showQuota(AccessibilityService service, QuotaGuard.Verdict verdict, String pkg) {
        if (isShowing() || service == null || !LockAccessibilityService.connected || verdict == null) return false;
        PauseOverlay overlay = null;
        try {
            overlay = new PauseOverlay(service, pkg, true, verdict);
            sCurrent = overlay;
            if (!overlay.attach()) {
                if (sCurrent == overlay) sCurrent = null;
                return false;
            }
            return true;
        } catch (Exception e) {
            if (overlay != null && sCurrent == overlay) sCurrent = null;
            return false;
        }
    }

    private boolean attach() {
        if (windowManager == null) return false;
        int type;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Settings.canDrawOverlays(service)) {
            type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        }
        try {
            windowManager.addView(root, overlayParams(type));
        } catch (Exception first) {
            if (type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) return false;
            try {
                windowManager.addView(root, overlayParams(WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY));
            } catch (Exception second) {
                return false;
            }
        }
        attached = true;
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        return true;
    }

    private static WindowManager.LayoutParams overlayParams(int type) {
        int flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                type, flags, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) lp.setFitInsetsTypes(0);
        return lp;
    }

    private void release() {
        if (sCurrent != this) return;
        sCurrent = null;
        handler.removeCallbacks(ticker);
        if (attached) {
            attached = false;
            try {
                windowManager.removeView(root);
            } catch (Exception ignored) {
            }
        }
    }

    private void startTenMinutes() {
        hide();
        LockAccessibilityService.suppressBlocking(3000L);
        try {
            FocusBoundaryStore.Rule r = new FocusBoundaryStore.Rule();
            r.title = Lang.t("先专注 10 分钟");
            r.durationMin = 10;
            service.startActivity(FocusAutomation.quickStartIntent(service, r));
        } catch (Exception ignored) {
        }
    }

    private void replyOnly() {
        closeWithGrace(2L * 60L * 1000L, "已回来。处理完这条消息，就把手机放下吧。");
    }

    private void continueAnyway() {
        closeWithGrace(10L * 60L * 1000L, "好，这次由你决定。");
    }

    private void closeWithGrace(long graceMs, String toast) {
        hide();
        FocusBoundaryStore.grantPauseGrace(service, graceMs);
        LockAccessibilityService.suppressBlocking(2500L);
        try {
            Toast.makeText(service, Lang.t(toast), Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
        }
    }

    private void goHome() {
        hide();
        LockAccessibilityService.suppressBlocking(1500L);
        try {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
        } catch (Exception ignored) {
        }
    }

    private void grantQuotaGrace() {
        QuotaGuard.grantGrace(service, pkg, QuotaGuard.GRACE_MS);
        hide();
        LockAccessibilityService.suppressBlocking(2000L);
        try {
            Toast.makeText(service, Lang.t("再给你 5 分钟，到时我会轻轻提醒。"), Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
        }
    }

    private void openRules() {
        hide();
        LockAccessibilityService.suppressBlocking(2500L);
        try {
            service.startActivity(new Intent(service, FocusRulesActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }
}
