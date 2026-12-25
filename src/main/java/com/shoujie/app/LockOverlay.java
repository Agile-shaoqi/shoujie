package com.shoujie.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public final class LockOverlay {
    private static final long TICK_MS = 500L;
    private static LockOverlay sCurrent;

    private final AccessibilityService service;
    private final Context themed;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final WindowManager windowManager;
    private final FrameLayout root;
    private final TextView titleView;
    private final TextView taskView;
    private final TextView messageView;
    private final TextView returnButton;
    private final String blockedLabel;
    private final String blockedPackage;
    private View panel;
    private TextView panelCountdown;
    private TextView panelMessage;
    private LinearLayout panelOptions;
    private Runnable cooldownRunnable;
    private boolean attached;
    private long lastHomeCheck = 0L;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (sCurrent != LockOverlay.this) return;
            try {
                LockManager.tickActive(service);
                if (sCurrent != LockOverlay.this) return;
                long now = SystemClock.elapsedRealtime();
                if (now - lastHomeCheck >= 1000L) {
                    lastHomeCheck = now;
                    if (Util.isHomePackage(service, activeWindowPackage(service))) {
                        hide();
                        return;
                    }
                }
                Db.Session s = Db.get(service).activeSession();
                if (!isValidLockSession(s)) {
                    hide();
                    return;
                }
                bindSession(s);
                applyImmersive();
            } catch (Exception ignored) {
            }
            if (sCurrent == LockOverlay.this) {
                handler.postDelayed(this, TICK_MS);
            }
        }
    };

    private LockOverlay(AccessibilityService service, String blockedPackage) {
        this.service = service;
        this.themed = new ContextThemeWrapper(service, R.style.AppTheme);
        this.windowManager = (WindowManager) service.getSystemService(Context.WINDOW_SERVICE);
        root = (FrameLayout) LayoutInflater.from(themed).inflate(R.layout.activity_lock, null);
        root.setBackground(Skin.lockWindowDrawable(service));
        titleView = (TextView) root.findViewById(R.id.lock_title);
        taskView = (TextView) root.findViewById(R.id.lock_task);
        messageView = (TextView) root.findViewById(R.id.lock_message);
        returnButton = (TextView) root.findViewById(R.id.lock_return);
        this.blockedPackage = blockedPackage == null ? "" : blockedPackage;
        blockedLabel = applicationLabel(service, blockedPackage);
        Skin.Quote quote = Skin.randomQuote();
        ((TextView) root.findViewById(R.id.lock_quote)).setText(quote.text);
        ((TextView) root.findViewById(R.id.lock_quote_source)).setText(quote.source);
        returnButton.setOnClickListener(v -> openTimer());
        root.findViewById(R.id.lock_whitelist).setOnClickListener(v -> showAppPanel());
        root.findViewById(R.id.lock_sound).setOnClickListener(v -> showSoundPanel());
        root.findViewById(R.id.lock_emergency).setOnClickListener(v -> showEmergencyPanel());
        root.findViewById(R.id.lock_help).setOnClickListener(v -> showHelpPanel());
        Lang.localizeTree(root);
        Ui.bindPressAnimations(root);
    }

    private static String applicationLabel(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return Lang.t("这个应用");
        try {
            ApplicationInfo ai = c.getPackageManager().getApplicationInfo(pkg, 0);
            CharSequence label = c.getPackageManager().getApplicationLabel(ai);
            if (label != null && label.length() > 0) return label.toString();
        } catch (Exception ignored) {
        }
        return pkg;
    }

    private static boolean isValidLockSession(Db.Session s) {
        return s != null
                && "ACTIVE".equals(s.status)
                && Util.isLockMode(s.lockMode)
                && (s.plannedEnd <= 0L || System.currentTimeMillis() < s.plannedEnd);
    }

    public static boolean isShowing() {
        return sCurrent != null && sCurrent.attached;
    }

    public static void hide() {
        final LockOverlay current = sCurrent;
        if (current == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            current.release();
        } else {
            current.handler.post(current::release);
        }
    }

    public static boolean show(AccessibilityService service, String blockedPackage) {
        if (isShowing()) return true;
        if (service == null || !LockAccessibilityService.connected) return false;
        if (Util.isHomePackage(service, blockedPackage)) return false;
        Db.Session s = Db.get(service).activeSession();
        if (!isValidLockSession(s)) return false;
        LockOverlay overlay = null;
        try {
            overlay = new LockOverlay(service, blockedPackage);
            sCurrent = overlay;
            if (!overlay.attach()) {
                if (sCurrent == overlay) sCurrent = null;
                return false;
            }
            overlay.bindSession(s);
            overlay.handler.post(overlay.ticker);
            return true;
        } catch (Exception e) {
            if (overlay != null && sCurrent == overlay) sCurrent = null;
            return false;
        }
    }

    private boolean attach() {
        if (windowManager == null) return false;
        int type;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && Settings.canDrawOverlays(service)) {
            type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        }
        if (root instanceof FluidRevealFrame) {
            ((FluidRevealFrame) root).prepareReveal(null, Skin.fluidInkColor(service));
        }
        try {
            windowManager.addView(root, overlayParams(type));
        } catch (Exception first) {
            if (type == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) return false;
            try {
                windowManager.addView(root, overlayParams(
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY));
            } catch (Exception second) {
                return false;
            }
        }
        attached = true;
        root.post(() -> {
            applyImmersive();
            if (sCurrent == this && root instanceof FluidRevealFrame) {
                ((FluidRevealFrame) root).startReveal();
            }
        });
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                applyImmersive();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
            }
        });
        return true;
    }

    private WindowManager.LayoutParams overlayParams(int type) {
        int flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                flags,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = 0;
        lp.y = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            lp.setFitInsetsTypes(0);
        }
        return lp;
    }

    private void applyImmersive() {
        if (!attached || root == null) return;
        root.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = root.getWindowInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        }
    }

    private void bindSession(Db.Session s) {
        titleView.setText(String.format(Lang.t("已拦截 %s"), blockedLabel));
        taskView.setText(Lang.t("正在专注  ·  ") + s.title);
        messageView.setText(blockedLabel + Lang.t(" 尚未加入本次白名单，已被拦截。\n")
                + Lang.t("请点下方「白名单」打开允许的应用；\n")
                + Lang.t("回到桌面不会被拦截。\n")
                + Lang.t("拦截页会一直保留，点「回到计时」才返回。\n")
                + Lang.t("想使用") + blockedLabel + Lang.t("，请在计时结束后调整白名单。"));
    }

    private void release() {
        if (sCurrent != this) return;
        sCurrent = null;
        handler.removeCallbacks(ticker);
        closePanel();
        if (attached) {
            attached = false;
            try {
                windowManager.removeView(root);
            } catch (Exception ignored) {
            }
        }
    }

    private void goHome() {
        LockAccessibilityService.suppressBlocking(1200L);
        try {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
        } catch (Exception ignored) {
        }
        hide();
    }

    /** 拦截层还显示时，主动看一眼当前是否是桌面，避免桌面事件漏发导致停留。 */
    private static String activeWindowPackage(AccessibilityService service) {
        try {
            List<AccessibilityWindowInfo> windows = service.getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    if (w == null || !w.isActive()) continue;
                    AccessibilityNodeInfo root = w.getRoot();
                    if (root == null) continue;
                    try {
                        CharSequence pkg = root.getPackageName();
                        if (pkg != null && pkg.length() > 0) return pkg.toString();
                    } finally {
                        root.recycle();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void openTimer() {
        Db.Session s = Db.get(service).activeSession();
        if (root instanceof FluidRevealFrame) {
            ((FluidRevealFrame) root).cancelReveal();
        }
        if (s != null) {
            try {
                android.graphics.Bitmap snap = ScreenSnapshot.captureRoot(root);
                if (snap != null) TransitionSnapshot.store(snap);
            } catch (Exception ignored) {
            }
        }
        // 先收起锁机层再启动计时页，确保计时页的水墨转场能在前台正常显示。
        hide();
        LockAccessibilityService.suppressBlocking(1500L);
        try {
            Intent intent = new Intent(service,
                    s == null ? MainActivity.class : CountdownActivity.class);
            if (s != null) {
                intent.putExtra(CountdownActivity.EXTRA_FLUID_REVEAL, true);
                intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
            }
            // 复用已有计时页/主页，并按单实例语义清理上面的重复页面。
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            service.startActivity(intent);
        } catch (Exception ignored) {
            if (s != null) hide();
        }
    }

    private void openMain() {
        try {
            Intent main = new Intent(service, MainActivity.class);
            main.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            service.startActivity(main);
            LockAccessibilityService.suppressBlocking(1500L);
            hide();
        } catch (Exception e) {
            goHome();
        }
    }

    private void launchApp(Ui.WhitelistApp app) {
        try {
            Intent launch = new Intent(app.launch);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            service.startActivity(launch);
            LockAccessibilityService.suppressBlocking(1500L);
            hide();
        } catch (Exception e) {
            Toast.makeText(service, Lang.t("无法打开这个应用。"), Toast.LENGTH_SHORT).show();
        }
    }

    private static final class Option {
        final String label;
        final boolean danger;
        final Runnable action;

        Option(String label, boolean danger, Runnable action) {
            this.label = label;
            this.danger = danger;
            this.action = action;
        }
    }

    private void showHelpPanel() {
        showPanel(Lang.t("帮助"),
                Lang.t("桌面、通知栏、最近任务和系统界面不会被拦截。\n")
                        + String.format(Lang.t("当前被拦截的是 %s。\n"), blockedLabel)
                        + Lang.t("拦截页会一直保留，点「回到计时」才返回全屏计时；\n")
                        + Lang.t("也可以直接按 Home 回桌面，不会自动拉回。\n")
                        + Lang.t("被拦截包名：") + blockedPackage + "\n"
                        + Lang.t("想使用它：结束专注，或把它加入白名单。"),
                Lang.t("返回"), new ArrayList<>(), false);
    }

    private void showSoundPanel() {
        ArrayList<Option> options = new ArrayList<>();
        options.add(new Option(Lang.t("停止播放"), false, () -> SoundManager.get().stop()));
        for (int i = 0; i < SoundManager.count(); i++) {
            final int sound = i;
            options.add(new Option(SoundManager.label(sound), false, () -> {
                if (!SoundManager.get().play(service, sound)) {
                    Toast.makeText(service, Lang.t("声音播放失败。"), Toast.LENGTH_SHORT).show();
                }
            }));
        }
        showPanel(Lang.t("白噪音"), Lang.t("选择环境声；锁机期间会继续播放。"), Lang.t("返回专注"), options, false);
    }

    private void showAppPanel() {
        ArrayList<Ui.WhitelistApp> apps = Ui.whitelistApps(service);
        if (apps.isEmpty()) {
            showPanel(Lang.t("白名单应用"),
                    Lang.t("还没有可快速打开的应用。\n可以在 我的 → 专注设置 → 应用白名单 添加。"),
                    Lang.t("返回专注"), new ArrayList<>(), false);
            return;
        }
        ArrayList<Option> options = new ArrayList<>();
        for (final Ui.WhitelistApp app : apps) {
            options.add(new Option(app.label, false, () -> launchApp(app)));
        }
        showPanel(Lang.t("白名单应用"),
                Lang.t("电话、短信、全局白名单和本计划额外允许的应用。\n打开后计时会继续。"),
                Lang.t("返回专注"), options, false);
    }

    private void showEmergencyPanel() {
        Db.Session s = Db.get(service).activeSession();
        if (s == null) return;
        if (Util.isOpenEnded(s)) {
            ArrayList<Option> options = new ArrayList<>();
            options.add(new Option(Lang.t("确认结束"), true,
                    () -> LockManager.emergencyEnd(service, Lang.t("正计时结束"))));
            showPanel(Lang.t("结束正计时？"),
                    Lang.t("结束后会记录本次专注时长，并算作本次完成。"),
                    Lang.t("继续计时"), options, false);
            return;
        }
        int cooldown = Util.emergencyCooldown(service, s.lockMode);
        if (cooldown <= 0) {
            ArrayList<Option> options = new ArrayList<>();
            options.add(new Option(Lang.t("确认结束"), true,
                    () -> LockManager.emergencyEnd(service, Lang.t("紧急结束"))));
            showPanel(Lang.t("结束本次专注？"),
                    Lang.t("现在结束会记为提前结束。\n原本还剩 ")
                            + Util.formatRemaining(s.plannedEnd - System.currentTimeMillis()),
                    Lang.t("继续专注"), options, false);
            return;
        }
        showPanel(Lang.t("冷静时间"),
                Lang.t("原本还剩 ") + Util.formatRemaining(
                        s.plannedEnd - System.currentTimeMillis())
                        + Lang.t("\n冷静结束后才能结束本次专注。"),
                Lang.t("取消"), new ArrayList<>(), true);
        if (panel == null || panelCountdown == null) return;
        final long endAt = System.currentTimeMillis() + cooldown * 1000L;
        cooldownRunnable = new Runnable() {
            @Override
            public void run() {
                if (panel == null || sCurrent != LockOverlay.this) return;
                long left = Math.max(0L, (endAt - System.currentTimeMillis() + 999L) / 1000L);
                panelCountdown.setText(String.valueOf(left));
                if (left <= 0L) {
                    panelCountdown.setText("0");
                    if (panelMessage != null) {
                        panelMessage.setText(Lang.t("冷静结束。现在可以结束本次专注。"));
                    }
                    addOption(Lang.t("仍然结束"), true,
                            () -> LockManager.emergencyEnd(service, Lang.t("紧急结束")));
                    cooldownRunnable = null;
                    return;
                }
                handler.postDelayed(this, 1000L);
            }
        };
        panelCountdown.setText(String.valueOf(cooldown));
        handler.post(cooldownRunnable);
    }

    private void showPanel(String title, String message, String closeLabel,
                           ArrayList<Option> options, boolean showCountdown) {
        closePanel();
        View view = LayoutInflater.from(themed).inflate(R.layout.view_lock_panel, root, false);
        panel = view;
        panelMessage = (TextView) view.findViewById(R.id.lock_panel_message);
        panelCountdown = (TextView) view.findViewById(R.id.lock_panel_countdown);
        panelOptions = (LinearLayout) view.findViewById(R.id.lock_panel_options);
        TextView titleView = (TextView) view.findViewById(R.id.lock_panel_title);
        TextView close = (TextView) view.findViewById(R.id.lock_panel_close);
        titleView.setText(title);
        panelMessage.setText(message);
        close.setText(closeLabel);
        Lang.localizeTree(view);
        close.setOnClickListener(v -> closePanel());
        panelCountdown.setVisibility(showCountdown ? View.VISIBLE : View.GONE);
        panelOptions.removeAllViews();
        if (options != null) {
            for (Option option : options) {
                addOptionView(panelOptions, option);
            }
        }
        root.addView(view, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        Ui.bindPressAnimations(view);
        applyImmersive();
    }

    private void addOption(String label, boolean danger, Runnable action) {
        if (panelOptions == null) return;
        addOptionView(panelOptions, new Option(label, danger, action));
    }

    private void addOptionView(LinearLayout container, final Option option) {
        int layout = option.danger
                ? R.layout.item_lock_panel_danger : R.layout.item_lock_panel_button;
        TextView button = (TextView) LayoutInflater.from(themed)
                .inflate(layout, container, false);
        button.setText(option.label);
        button.setOnClickListener(v -> {
            closePanel();
            if (option.action != null) option.action.run();
        });
        container.addView(button);
        Ui.bindPressAnimations(button);
    }

    private void closePanel() {
        if (cooldownRunnable != null) {
            handler.removeCallbacks(cooldownRunnable);
            cooldownRunnable = null;
        }
        if (panel != null) {
            root.removeView(panel);
            panel = null;
            panelMessage = null;
            panelCountdown = null;
            panelOptions = null;
        }
    }
}
