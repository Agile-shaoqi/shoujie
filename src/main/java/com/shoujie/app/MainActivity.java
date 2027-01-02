package com.shoujie.app;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.InputType;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MainActivity extends ShoujieActivity {
    public static final String EXTRA_OPEN_TAB = "open_tab";
    public static final String EXTRA_FLUID_RETURN = "fluid_return";
    public static final int TAB_HOME = 0;
    public static final int TAB_PLAN = 1;
    public static final int TAB_CALENDAR = 2;
    public static final int TAB_CHECKIN = 3;
    public static final int TAB_ME = 4;
    private static final int REQUEST_BACKUP_EXPORT = 401;
    private static final int REQUEST_BACKUP_IMPORT = 402;
    private static final int REQUEST_BACKUP_EXPORT_ENC = 403;
    private static final int REQUEST_BACKUP_IMPORT_ENC = 404;
    private static final int REQUEST_BACKUP_MERGE = 405;
    private FrameLayout content;
    private View todayView;
    private View planView;
    private View calendarView;
    private View reviewView;
    private View meView;
    private boolean meLegacyExpanded;
    private ValueAnimator calendarFoldAnim;
    private Runnable growthRewardHide;
    private int currentTab = 0;
    private View homeView;
    private LinearLayout homeTimerSlot;
    private LinearLayout homeFutureSlot;
    private TextView homeDateView;
    private TextView homeQuoteView;
    private TextView homeQuoteSourceView;
    private TextView homeStatsView;
    private TextView homeTaskChipsView;
    private LinearLayout homePermissionCard;
    private TextView homePermissionTextView;
    private Skin.Palette homePalette;
    private int homeTone = Skin.TONE_LIGHT;
    private int homeStyle = Skin.STYLE_A;
    private boolean homeNeedsRefresh;
    private AppDialog backupDialog;
    private boolean backupBusy;
    private int quickMinutes = 25;
    private String quickTitleText = "";
    private long quickCategoryId = -1;
    private boolean quickLockEnabled;
    private boolean quickDeepLockEnabled;
    private TextView activeLabelView;
    private TextView activeTitleView;
    private TextView activeRemainingView;
    private TextView activeHintView;
    private TextView activePauseView;
    private TextView activeEndView;
    private TextView activeFullscreenView;
    private TextView activeWhitelistView;
    private TextView activeAwayView;
    private View activeCardView;
    private LinearLayout activeActionsRow;
    private View checkinView;
    private int calendarYear = -1;
    private int calendarMonth = -1;
    private String calendarSelectedDate;
    private boolean calendarExpanded;
    private final List<View> calendarWeekRows = new ArrayList<>();
    private int calendarSelectedRow;
    private View calendarWeekFooter;
    private LinearLayout calendarGrid;
    private long lastSessionId = -2;
    private boolean focusSettingsLockedShown;
    private String reviewPeriod = "day";
    private int[] chartColors;
    private EditText quickTitle;
    private Spinner quickCategory;
    private LockSlideSwitch quickLockSwitch;
    private TextView quickRangeStartView;
    private TextView quickRangeEndView;
    private int quickMode = -1;
    private int quickRangeStart = -1;
    private int quickRangeEnd = -1;
    private static boolean skipSplashOnNextCreate;

    /** Theme/language recreation should not replay the launcher splash. */
    public static void suppressNextSplash() {
        skipSplashOnNextCreate = true;
    }
    private SplashRevealView splashOverlay;
    private FluidRevealFrame returnRevealFrame;
    private View returnRevealRoot;
    private boolean activityResumed;
    private boolean splashActive;
    private boolean suppressHomeEntrance;
    private boolean guidePromptShowing;
    private boolean guidePromptPending;
    private boolean resumePermissionRequest;
    private boolean updateNotesChecked;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private View mainUndoBar;
    private TextView mainUndoText;
    private final List<Long> pendingUndoIds = new ArrayList<>();
    private long pendingUndoTemplateId;
    private boolean pendingUndoTemplateCheckin;
    private Runnable pendingUndoAction;
    private boolean skipNextEntrance;
    private final Runnable undoPurgeRunnable = () -> finalizePendingUndo();
    private final Runnable liveTicker = new Runnable() {
        @Override
        public void run() {
            boolean activeFocus = false;
            if (currentTab == 0 && homeView != null) {
                LockManager.tickActive(MainActivity.this);
                Db db = Db.get(MainActivity.this);
                Db.Session s = db.activeSession();
                activeFocus = s != null && LockManager.STATUS_ACTIVE.equals(s.status);
                long sid = s == null ? -1 : s.id;
                if (sid != lastSessionId) {
                    refreshHomeData();
                } else if (s != null) {
                    updateHomeActiveViews(db, s);
                    refreshHomeStats(db, s);
                }
            } else if (currentTab == 4 && meView != null
                    && Util.isFocusSettingsLocked(MainActivity.this) != focusSettingsLockedShown) {
                refreshMe();
            }
            handler.postDelayed(this, PowerPolicy.liveTickerDelayMs(currentTab, activeFocus));
        }
    };
    private final ShizukuAutoRestore.Callback shizukuCallback = new ShizukuAutoRestore.Callback() {
        @Override
        public void onShizukuStateChanged() {
            refreshShizukuRow();
        }

        @Override
        public void onShizukuPermissionResult(boolean granted) {
            if (granted) {
                ShizukuAutoRestore.setEnabled(MainActivity.this, true);
                refreshShizukuRow();
                toast(Lang.t("已开启 Shizuku 自动恢复"));
                ShizukuAutoRestore.maybeAutoRestore(true);
            } else {
                refreshShizukuRow();
                toast(Lang.t("未获得 Shizuku 授权"));
            }
        }

        @Override
        public void onShizukuRepairFinished(boolean success, boolean userInitiated) {
            if (isFinishing() || isDestroyed()) return;
            refreshShizukuRow();
            refreshMe();
            if (currentTab == 0) refreshHomeData();
            if (success) {
                toast(Lang.t("已通过 Shizuku 自动恢复无障碍服务"));
                handler.postDelayed(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    refreshMe();
                    if (currentTab == 0) refreshHomeData();
                }, 1200L);
            } else if (userInitiated) {
                toast(Lang.t("Shizuku 自动恢复失败，请确认 Shizuku 正在运行并已授权"));
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        content = (FrameLayout) findViewById(R.id.content);
        mainUndoBar = findViewById(R.id.main_undo_bar);
        mainUndoText = (TextView) findViewById(R.id.main_undo_text);
        View mainUndoBtn = findViewById(R.id.main_undo_btn);
        if (mainUndoBtn != null) {
            mainUndoBtn.setOnClickListener(v -> undoMainDelete());
        }
        chartColors = new int[]{
                getColor(R.color.chart_1), getColor(R.color.chart_2),
                getColor(R.color.chart_3), getColor(R.color.chart_4),
                getColor(R.color.chart_5), getColor(R.color.chart_6),
                getColor(R.color.chart_7)};
        quickMode = getSharedPreferences("shoujie", MODE_PRIVATE).getInt("quick_mode", 1);
        if (quickMode < 0 || quickMode > 2) quickMode = 1;
        quickMinutes = getSharedPreferences("shoujie", MODE_PRIVATE)
                .getInt("quick_minutes", 25);
        if (quickMinutes < 1 || quickMinutes > 1440) quickMinutes = 25;
        quickLockEnabled = Util.isQuickLockEnabled(this);
        quickDeepLockEnabled = Util.isQuickDeepLockEnabled(this);
        quickCategoryId = Util.getLastCategoryId(this, -1);
        findViewById(R.id.nav_center).setOnClickListener(v -> selectTab(0));
        findViewById(R.id.nav_plan).setOnClickListener(v -> selectTab(1));
        findViewById(R.id.nav_calendar).setOnClickListener(v -> selectTab(2));
        findViewById(R.id.nav_checkin).setOnClickListener(v -> selectTab(3));
        findViewById(R.id.nav_me).setOnClickListener(v -> selectTab(4));
        Ui.bindPressAnimations(findViewById(R.id.bottom_nav));
        Ui.bindPressAnimations(findViewById(R.id.nav_center));

        ShizukuAutoRestore.init(this);
        ShizukuAutoRestore.setCallback(shizukuCallback);

        Intent launchIntent = getIntent();
        boolean launcherEntry = isLauncherEntry(launchIntent);
        boolean skipForRecreate = skipSplashOnNextCreate;
        skipSplashOnNextCreate = false;
        boolean configChangeRecreate = getChangingConfigurations() != 0;
        boolean playSplash = launcherEntry && !skipForRecreate && !configChangeRecreate
                && Anim.motion(this);
        boolean returnReveal = launchIntent.getBooleanExtra(EXTRA_FLUID_RETURN, false);
        if (returnReveal) {
            launchIntent.removeExtra(EXTRA_FLUID_RETURN);
            if (playSplash) {
                returnReveal = false;
                TransitionSnapshot.clear();
            }
        }
        int openTab = launchIntent.getIntExtra(EXTRA_OPEN_TAB, -1);
        launchIntent.removeExtra(EXTRA_OPEN_TAB);
        if (!playSplash && openTab < 0 && savedInstanceState != null) {
            int savedTab = savedInstanceState.getInt("saved_tab", -1);
            if (savedTab >= 0 && savedTab <= 4) openTab = savedTab;
        }
        if (playSplash) openTab = 0;
        boolean guideSeen = isGuideIntroSeen();
        guidePromptPending = !guideSeen;
        suppressHomeEntrance = playSplash || returnReveal;
        switchTab(openTab >= 0 && openTab <= 4 ? openTab : 0);
        handleStartPromptIntent(getIntent());
        if (returnReveal) {
            suppressHomeEntrance = false;
            installReturnReveal();
        }
        if (playSplash) {
            showSplashOverlay();
        } else if (guideSeen) {
            requestNotificationPermissionIfNeeded();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("saved_tab", currentTab);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        boolean launcherEntry = isLauncherEntry(intent);
        boolean returnReveal = intent != null && intent.getBooleanExtra(EXTRA_FLUID_RETURN, false);
        if (returnReveal && intent != null) intent.removeExtra(EXTRA_FLUID_RETURN);
        setIntent(intent);
        boolean previousSuppress = suppressHomeEntrance;
        if (returnReveal) suppressHomeEntrance = true;
        handleOpenTabIntent(intent);
        handleStartPromptIntent(intent);
        if (returnReveal) {
            suppressHomeEntrance = previousSuppress;
            installReturnReveal();
            if (activityResumed && returnRevealFrame != null) {
                returnRevealFrame.startReveal();
            }
        }
        if (launcherEntry) {
            showLauncherSplashFromWarmStart();
        }
        ShizukuAutoRestore.maybeAutoRestore(false);
    }

    private void handleOpenTabIntent(Intent intent) {
        if (intent == null) return;
        int tab = intent.getIntExtra(EXTRA_OPEN_TAB, -1);
        if (tab >= 0 && tab <= 4) {
            intent.removeExtra(EXTRA_OPEN_TAB);
            selectTab(tab);
        }
    }

    private void handleStartPromptIntent(Intent intent) {
        if (intent == null) return;
        long occurrenceId = intent.getLongExtra(LockManager.EXTRA_START_OCCURRENCE, -1L);
        if (occurrenceId <= 0) return;
        intent.removeExtra(LockManager.EXTRA_START_OCCURRENCE);
        LockManager.cancelPromptNotification(this, occurrenceId);
        Db db = Db.get(this);
        if (db.activeSession() != null) {
            openCountdownWithFluid();
            return;
        }
        Db.Occurrence o = db.getOccurrence(occurrenceId);
        if (o == null) {
            toast(Lang.t("这个计划不存在或已删除。"));
            return;
        }
        StartConfirmDialog.showForOccurrence(this, o,
                this::openCountdownWithFluid, () -> selectTab(4));
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        LockOverlay.hide();
        try {
            Db.Session active = Db.get(this).activeSession();
            if (active != null && !Util.MODE_LIGHT.equals(active.lockMode)
                    && !LockAccessibilityService.connected) {
                toast(Lang.t("无障碍服务未连接，锁机暂时失效，请重新开启无障碍。"));
            }
        } catch (Exception ignored) {
        }
        quickLockEnabled = Util.isQuickLockEnabled(this);
        quickDeepLockEnabled = Util.isQuickDeepLockEnabled(this);
        quickCategoryId = Util.getLastCategoryId(this, quickCategoryId);
        renderHomeLockButton();
        if (currentTab == 0) {
            if (homeNeedsRefresh || homeView == null) {
                switchTab(0);
            } else {
                refreshHomeData();
                applyChromeForTab(0);
            }
        } else {
            applyChromeForTab(currentTab);
            refreshCurrentTab();
        }
        WidgetSupport.updateAll(this);
        // 回到前台时重排提醒并补发一次错过的提醒（日期切换/关机/进程被杀后）；
        // 内部按 remind_fired / reminded 去重，不会重复通知。
        PlanReminders.catchUp(this);
        AutoBackup.maybeRun(this);
        handler.removeCallbacks(liveTicker);
        handler.post(liveTicker);
        if (!splashActive) {
            if (guidePromptPending && !guidePromptShowing && !isGuideIntroSeen()) {
                showGuideIntro();
            } else if (resumePermissionRequest) {
                resumePermissionRequest = false;
                requestNotificationPermissionIfNeeded();
            }
            maybeShowUpdateNotes();
            UpdateManager.autoCheck(this);
            UpdateManager.retryPendingInstall(this);
            UpdateManager.refreshStatusView(this);
        }
        ShizukuAutoRestore.maybeAutoRestore(false);
        if (returnRevealFrame != null && returnRevealFrame.isPrepared()) {
            returnRevealFrame.startReveal();
        }
        maybeAskPendingPlan();
    }

    /** After a focus session ends, ask once whether its linked plan was completed. */
    private void maybeAskPendingPlan() {
        if (splashActive) return;
        final long id = LockManager.takePendingPlanConfirm(this);
        if (id <= 0L) return;
        final Db db = Db.get(this);
        final Db.Occurrence o = db.getOccurrence(id);
        if (o == null || !Util.STATUS_PENDING.equals(o.status)) return;
        new AppDialog.Builder(this)
                .setTitle(Lang.t("这段专注结束了"))
                .setMessage(o.title + "\n\n" + Lang.t("这段专注完成了吗？可以如实选，不会自动替你勾上。"))
                .setPositiveButton(Lang.t("完成了"), (d, w) -> {
                    db.markDone(id);
                    toast(Lang.t("已标记为完成。"));
                    refreshCurrentTab();
                    WidgetSupport.updateAll(this);
                })
                .setNeutralButton(Lang.t("还差一点"), (d, w) ->
                        toast(Lang.t("已保留为未完成，下次可以接着做。")))
                .setNegativeButton(Lang.t("不再进行"), (d, w) ->
                        toast(Lang.t("已保留记录，不再追问。")))
                .show();
    }


    /** 我的页顶部“小羊成长”大卡；整卡点击进入详情页。 */
    private void bindGrowthCard() {
        if (meView == null) return;
        View card = meView.findViewById(R.id.growth_card);
        if (card == null) return;
        card.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, GrowthActivity.class)));
        Growth.Snapshot s = Growth.snapshot(this);
        GrowthAvatarView avatar = (GrowthAvatarView) meView.findViewById(R.id.growth_avatar);
        if (avatar != null) {
            avatar.setImageBitmap(Growth.loadAssetBitmap(this,
                    "growth/card/" + Growth.periodKey(Growth.period(this)) + ".png"));
            Ui.roundClip(avatar, Util.dp(this, 18));
        }
        TextView pill = (TextView) meView.findViewById(R.id.growth_level_pill);
        if (pill != null) pill.setText("Lv." + s.level);
        TextView focusValue = (TextView) meView.findViewById(R.id.growth_focus_value);
        if (focusValue != null) {
            focusValue.setText((int) (s.todayFocusSeconds / 60L) + "/60 " + Lang.t("分钟"));
        }
        GrowthBarView focusBar = (GrowthBarView) meView.findViewById(R.id.growth_focus_bar);
        if (focusBar != null) {
            focusBar.setBarColors(getColor(R.color.line), getColor(R.color.accent));
            focusBar.setProgress(s.todayFocusSeconds / 3600f);
        }
        int tasksDone = s.todayPlanDone + s.todayCheckinDone;
        int tasksTotal = s.todayPlanTotal + s.todayCheckinTotal;
        TextView tasksValue = (TextView) meView.findViewById(R.id.growth_tasks_value);
        if (tasksValue != null) tasksValue.setText(tasksDone + "/" + tasksTotal);
        GrowthBarView tasksBar = (GrowthBarView) meView.findViewById(R.id.growth_tasks_bar);
        if (tasksBar != null) {
            tasksBar.setBarColors(getColor(R.color.line), getColor(R.color.accent));
            tasksBar.setProgress(tasksTotal <= 0 ? 0f : (float) tasksDone / tasksTotal);
        }
        SheepVoiceView bubble = (SheepVoiceView) meView.findViewById(R.id.growth_bubble);
        if (bubble != null) {
            bubble.setPalette(AppDialog.paletteFor(this));
            bubble.setText(Growth.contextLine(this, s));
        }
        TextView expText = (TextView) meView.findViewById(R.id.growth_exp_text);
        if (expText != null) expText.setText(s.totalExp + " / " + s.nextLevelExp);
        GrowthBarView expBar = (GrowthBarView) meView.findViewById(R.id.growth_exp_bar);
        if (expBar != null) {
            expBar.setBarColors(getColor(R.color.line), getColor(R.color.accent));
            expBar.setProgress(s.levelProgress);
        }
        showGrowthRewardIfAny(s);
    }

    /** Show a small XP feedback chip when returning to Me after new growth events. */
    private void showGrowthRewardIfAny(Growth.Snapshot s) {
        if (currentTab != TAB_ME || meView == null) return;
        TextView rewardView = meView.findViewById(R.id.growth_reward);
        if (rewardView == null) return;
        SheepVoiceView letterView = meView.findViewById(R.id.growth_letter);
        if (letterView != null) letterView.setPalette(AppDialog.paletteFor(this));
        Growth.Reward reward = Growth.takeReward(this);
        if (reward == null) {
            String unread = Growth.takeUnreadLetter(this);
            if (letterView != null && unread != null && !unread.isEmpty()) {
                letterView.setText(unread);
                letterView.setVisibility(View.VISIBLE);
                letterView.setAlpha(0f);
                letterView.animate().alpha(1f).setDuration(Anim.duration(this, 200)).start();
                if (growthRewardHide != null) handler.removeCallbacks(growthRewardHide);
                growthRewardHide = () -> {
                    if (letterView.getVisibility() == View.VISIBLE) {
                        letterView.animate().alpha(0f).setDuration(Anim.duration(this, 220))
                                .withEndAction(() -> letterView.setVisibility(View.GONE)).start();
                    }
                };
                handler.postDelayed(growthRewardHide, 3200L);
            }
            refreshGrowthUnreadBadge();
            return;
        }
        String kind = reward.kind == null ? "focus" : reward.kind;
        String kindText = Growth.KIND_PLAN.equals(kind) ? Lang.t("计划完成")
                : Growth.KIND_CHECKIN.equals(kind) ? Lang.t("打卡完成") : Lang.t("专注完成");
        String text;
        if (reward.levelUp) {
            text = Lang.t("升级到") + " Lv." + reward.level + "  ·  +" + reward.exp + " " + Lang.t("经验");
        } else {
            text = kindText + "  ·  +" + reward.exp + " " + Lang.t("经验");
        }
        rewardView.setText(text);
        rewardView.setVisibility(View.VISIBLE);
        rewardView.setAlpha(0f);
        rewardView.animate().alpha(1f).setDuration(Anim.duration(this, 200)).start();
        if (letterView != null) {
            String letter = Growth.takeUnreadLetter(this);
            if (letter == null || letter.isEmpty()) letter = Growth.letter(this, reward);
            refreshGrowthUnreadBadge();
            if (letter == null || letter.isEmpty()) {
                letterView.setVisibility(View.GONE);
            } else {
                letterView.setText(letter);
                letterView.setVisibility(View.VISIBLE);
                letterView.setAlpha(0f);
                letterView.animate().alpha(1f).setDuration(Anim.duration(this, 200)).start();
            }
        }
        GrowthFeedback.sound(this);
        GrowthFeedback.haptic(rewardView, true);

        GrowthAvatarView avatar = (GrowthAvatarView) meView.findViewById(R.id.growth_avatar);
        if (avatar != null) {
            avatar.animate().cancel();
            avatar.setTranslationY(0f);
            avatar.animate().translationY(-Util.dp(this, 9))
                    .setDuration(Anim.duration(this, 150))
                    .withEndAction(() -> {
                        if (!isFinishing() && !isDestroyed()) {
                            avatar.animate().translationY(0f)
                                    .setDuration(Anim.duration(this, 240)).start();
                        }
                    }).start();
        }
        if (growthRewardHide != null) handler.removeCallbacks(growthRewardHide);
        growthRewardHide = () -> {
            if (rewardView.getVisibility() == View.VISIBLE) {
                rewardView.animate().alpha(0f).setDuration(Anim.duration(this, 220))
                        .withEndAction(() -> rewardView.setVisibility(View.GONE)).start();
            }
            if (letterView != null && letterView.getVisibility() == View.VISIBLE) {
                letterView.animate().alpha(0f).setDuration(Anim.duration(this, 220))
                        .withEndAction(() -> letterView.setVisibility(View.GONE)).start();
            }
        };
        handler.postDelayed(growthRewardHide, 3200L);
    }

    private void refreshGrowthUnreadBadge() {
        View badge = findViewById(R.id.nav_me_badge);
        if (badge != null) {
            badge.setVisibility(Growth.hasUnreadLetter(this) ? View.VISIBLE : View.GONE);
        }
    }

    /** Expand/collapse the settings stack in place, without pushing the page around. */
    private void applyLegacySettingsExpanded(boolean animate) {
        if (meView == null) return;
        View legacySettings = meView.findViewById(R.id.me_legacy_settings);
        TextView legacyToggle = meView.findViewById(R.id.btn_me_settings_toggle);
        if (legacySettings == null || legacyToggle == null) return;

        boolean expand = meLegacyExpanded;
        legacyToggle.setText(expand
                ? Lang.t("收起全部设置")
                : Lang.t("展开全部设置"));
        legacyToggle.setCompoundDrawablesWithIntrinsicBounds(0, 0,
                expand ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_right, 0);
        legacyToggle.setCompoundDrawableTintList(
                ColorStateList.valueOf(getColor(R.color.accent)));
        FoldAnim.setExpanded(legacySettings, expand, animate, Anim.duration(this, 240));
    }

    private int withAlpha(int color, float alpha) {
        return (color & 0x00FFFFFF) | (Math.round(255f * Math.max(0f, Math.min(1f, alpha))) << 24);
    }

    @Override
    protected void onPause() {
        super.onPause();
        activityResumed = false;
        if (currentTab == 0) homeNeedsRefresh = true;
        WidgetSupport.updateAll(this);
        handler.removeCallbacks(liveTicker);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            SharedPreferences prefs = getSharedPreferences("shoujie", MODE_PRIVATE);
            if (!prefs.getBoolean("notif_asked", false)) {
                prefs.edit().putBoolean("notif_asked", true).apply();
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 202);
            }
        }
    }

    private boolean isGuideIntroSeen() {
        return getSharedPreferences("shoujie", MODE_PRIVATE)
                .getBoolean("guide_intro_seen", false);
    }

    private void markGuideIntroSeen() {
        getSharedPreferences("shoujie", MODE_PRIVATE)
                .edit().putBoolean("guide_intro_seen", true).apply();
    }

    private boolean maybeShowUpdateNotes() {
        if (updateNotesChecked || splashActive || guidePromptShowing
                || isFinishing() || isDestroyed()) {
            return false;
        }
        int current = Util.versionCode(this);
        if (current <= 0) return false;
        SharedPreferences prefs = getSharedPreferences("shoujie", MODE_PRIVATE);
        int last = prefs.getInt("update_notes_version_code", 0);
        if (last == current) {
            updateNotesChecked = true;
            return false;
        }
        String[] note = UpdateNotes.latest(this);
        if (note == null) {
            prefs.edit().putInt("update_notes_version_code", current).apply();
            updateNotesChecked = true;
            return false;
        }
        updateNotesChecked = true;
        prefs.edit().putInt("update_notes_version_code", current).apply();
        String body = note[1] == null || note[1].isEmpty() ? note[0] : note[1];
        AppDialog dialog = new AppDialog.Builder(this)
                .setTitle(Lang.t("更新内容") + " · " + note[0])
                .setMessage(body)
                .setNegativeButton(Lang.t("查看全部"), (d, which) ->
                        startActivity(new Intent(MainActivity.this, ChangelogActivity.class)))
                .setPositiveButton(Lang.t("知道了"), null)
                .create();
        dialog.setOnDismissListener(d -> requestNotificationPermissionIfNeeded());
        dialog.show();
        return true;
    }

    private void showGuideIntro() {
        if (guidePromptShowing) return;
        if (isGuideIntroSeen()) {
            guidePromptPending = false;
            requestNotificationPermissionIfNeeded();
            return;
        }
        guidePromptShowing = true;
        new AppDialog.Builder(this)
                .setTitle(Lang.t("第一次使用守界"))
                .setMessage(Lang.t("先花一分钟完成首次设置：每项权限做什么、没开会怎样，都写在向导里。"))
                .setCancelable(false)
                .setPositiveButton(Lang.t("开始首次设置"), (dialog, which) -> {
                    markGuideIntroSeen();
                    guidePromptPending = false;
                    guidePromptShowing = false;
                    resumePermissionRequest = true;
                    startActivity(new Intent(this, SetupWizardActivity.class));
                })
                .setNegativeButton(Lang.t("稍后再说"), (dialog, which) -> {
                    markGuideIntroSeen();
                    guidePromptPending = false;
                    guidePromptShowing = false;
                    if (!maybeShowUpdateNotes()) requestNotificationPermissionIfNeeded();
                })
                .show();
    }

    private void openGuideManually() {
        markGuideIntroSeen();
        guidePromptPending = false;
        resumePermissionRequest = true;
        startActivity(new Intent(this, GuideActivity.class));
    }

    /** 只认从桌面图标进入主页的启动 Intent，通知/提醒/小组件等入口不触发开屏。 */
    private boolean isLauncherEntry(Intent intent) {
        if (intent == null) return false;
        if (!Intent.ACTION_MAIN.equals(intent.getAction())) return false;
        Set<String> categories = intent.getCategories();
        if (categories == null || !categories.contains(Intent.CATEGORY_LAUNCHER)) return false;
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false;
        if (intent.hasExtra(EXTRA_OPEN_TAB)) return false;
        if (intent.hasExtra(LockManager.EXTRA_START_OCCURRENCE)) return false;
        return true;
    }

    /** 从桌面图标热启动：先回主页，再在内容快照上重播开屏。 */
    private void showLauncherSplashFromWarmStart() {
        if (splashActive || isFinishing() || isDestroyed()) return;
        if (guidePromptShowing) return;
        boolean playSplash = Util.isWarmSplashEnabled(this) && Anim.motion(this);
        suppressHomeEntrance = playSplash;
        if (currentTab != 0 || homeView == null) {
            switchTab(0);
        } else {
            refreshHomeData();
        }
        if (playSplash) showSplashOverlay();
    }

    private void showSplashOverlay() {
        final ViewGroup contentFrame = (ViewGroup) findViewById(android.R.id.content);
        if (contentFrame == null || contentFrame.getChildCount() == 0) {
            suppressHomeEntrance = false;
            if (!guidePromptPending) requestNotificationPermissionIfNeeded();
            return;
        }
        final View root = contentFrame.getChildAt(0);
        final View navCenter = findViewById(R.id.nav_center);
        if (navCenter == null) {
            suppressHomeEntrance = false;
            if (!guidePromptPending) requestNotificationPermissionIfNeeded();
            return;
        }
        Skin.Palette p = homePalette != null ? homePalette : Skin.palette(this, Skin.homeTone(this));
        final SplashRevealView overlay = new SplashRevealView(this);
        overlay.setSplashColors(p.dark ? 0xFF13231E : 0xFFF9F6EE,
                p.dark ? 0xFF07130F : 0xFFE7F0E9);
        overlay.setOnFinishedListener(this::onSplashFinished);
        contentFrame.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        splashOverlay = overlay;
        splashActive = true;
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                if (!splashActive) {
                    root.getViewTreeObserver().removeOnPreDrawListener(this);
                    return true;
                }
                int w = root.getWidth();
                int h = root.getHeight();
                int nw = navCenter.getWidth();
                if (w <= 0 || h <= 0 || nw <= 0) return true;
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                boolean contentSet = false;
                Bitmap sharp = null;
                try {
                    Skin.Palette palette = homePalette != null
                            ? homePalette : Skin.palette(MainActivity.this, Skin.homeTone(MainActivity.this));
                    sharp = ScreenSnapshot.captureContent(MainActivity.this, root,
                            Skin.homeWindowDrawable(MainActivity.this));
                    if (sharp != null) {
                        int[] rootLoc = new int[2];
                        int[] navLoc = new int[2];
                        root.getLocationInWindow(rootLoc);
                        navCenter.getLocationInWindow(navLoc);
                        float tx = navLoc[0] - rootLoc[0] + navCenter.getWidth() / 2f;
                        float ty = navLoc[1] - rootLoc[1] + navCenter.getHeight() / 2f;
                        int veil = palette.dark ? 0x66000000 : 0x5CFFF9EC;
                        int headColor = palette.dark ? 0xFFFFFFFF : palette.centerBg;
                        int inkColor = palette.dark ? 0xFFF3F1E7 : palette.centerBg;
                        overlay.setContent(sharp, tx, ty, nw / 2f, headColor,
                                inkColor, veil, 0xFFD2B26E);
                        contentSet = true;
                        sharp = null;
                    }
                } catch (Exception e) {
                    if (sharp != null && !sharp.isRecycled()) sharp.recycle();
                }
                suppressHomeEntrance = false;
                if (sharp != null && !sharp.isRecycled()) sharp.recycle();
                if (!contentSet && splashActive) finishSplash();
                return true;
            }
        });
    }

    private void finishSplash() {
        if (!splashActive) return;
        if (splashOverlay != null) {
            splashOverlay.finish(true);
        } else {
            onSplashFinished();
        }
    }

    private void onSplashFinished() {
        if (!splashActive) return;
        splashActive = false;
        suppressHomeEntrance = false;
        SplashRevealView overlay = splashOverlay;
        splashOverlay = null;
        if (overlay != null) {
            overlay.setOnFinishedListener(null);
            ViewGroup parent = (ViewGroup) overlay.getParent();
            if (parent != null) parent.removeView(overlay);
            overlay.releaseNow();
        }
        if (isFinishing() || isDestroyed()) return;
        if (guidePromptPending) {
            showGuideIntro();
        } else if (!maybeShowUpdateNotes()) {
            requestNotificationPermissionIfNeeded();
        }
    }

    private void openCountdownWithFluid() {
        handler.removeCallbacks(liveTicker);
        try {
            View root = ScreenSnapshot.firstChild(this);
            if (root != null && !splashActive) {
                Drawable bg = currentTab == 0
                        ? Skin.homeWindowDrawable(this) : Skin.secondaryWindowDrawable(this);
                Bitmap snap = ScreenSnapshot.captureWindow(this, root, bg);
                if (snap != null) TransitionSnapshot.store(snap);
            }
        } catch (Exception ignored) {
        }
        try {
            Intent intent = new Intent(this, CountdownActivity.class);
            intent.putExtra(CountdownActivity.EXTRA_FLUID_REVEAL, true);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION);
            startActivity(intent);
            overridePendingTransition(0, 0);
        } catch (Exception e) {
            TransitionSnapshot.clear();
            handler.post(liveTicker);
            toast(Lang.t("无法打开计时页。"));
        }
    }

    /** 从全屏计时点“返回主页”时，用倒计时页截图反向揭开主页。 */
    private void installReturnReveal() {
        Bitmap previous = TransitionSnapshot.consume();
        if (previous == null) return;
        ViewGroup contentFrame = (ViewGroup) findViewById(android.R.id.content);
        if (contentFrame == null || contentFrame.getChildCount() == 0) {
            if (!previous.isRecycled()) previous.recycle();
            return;
        }
        if (returnRevealFrame != null) {
            returnRevealFrame.setOnRevealFinished(null);
            returnRevealFrame.cancelReveal();
            detachReturnReveal();
        }
        View root = contentFrame.getChildAt(0);
        if (root instanceof FluidRevealFrame) {
            FluidRevealFrame oldFrame = (FluidRevealFrame) root;
            oldFrame.setOnRevealFinished(null);
            oldFrame.cancelReveal();
            if (oldFrame.getChildCount() > 0) {
                View inner = oldFrame.getChildAt(0);
                ViewGroup.LayoutParams innerLp = inner.getLayoutParams();
                oldFrame.removeViewAt(0);
                contentFrame.removeViewAt(0);
                contentFrame.addView(inner, 0, innerLp);
                root = inner;
            }
        }
        ViewGroup.LayoutParams rootLp = root.getLayoutParams();
        contentFrame.removeViewAt(0);
        FluidRevealFrame frame = new FluidRevealFrame(this);
        frame.setBackground(Skin.homeWindowDrawable(this));
        frame.addView(root, rootLp);
        frame.setOnRevealFinished(() -> {
            if (returnRevealFrame == frame) detachReturnReveal();
        });
        contentFrame.addView(frame, 0, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        returnRevealFrame = frame;
        returnRevealRoot = root;
        frame.prepareReveal(previous, Skin.fluidInkColor(this));
    }

    /** 动画结束后恢复原来的主页视图层级。 */
    private void detachReturnReveal() {
        FluidRevealFrame frame = returnRevealFrame;
        View root = returnRevealRoot;
        returnRevealFrame = null;
        returnRevealRoot = null;
        if (frame == null) return;
        ViewGroup contentFrame = (ViewGroup) findViewById(android.R.id.content);
        if (contentFrame == null) return;
        if (frame.getParent() == contentFrame) contentFrame.removeView(frame);
        if (root != null && root.getParent() == frame) {
            frame.removeView(root);
            contentFrame.addView(root, 0, root.getLayoutParams());
        }
    }

    @Override
    public void onBackPressed() {
        if (splashActive) {
            finishSplash();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        ShizukuAutoRestore.setCallback(null);
        cancelCalendarFoldAnim();
        if (calendarGrid != null) calendarGrid.animate().cancel();
        for (View row : calendarWeekRows) FoldAnim.cancel(row);
        if (calendarWeekFooter != null) FoldAnim.cancel(calendarWeekFooter);
        if (meView != null) {
            FoldAnim.cancel(meView.findViewById(R.id.me_legacy_settings));
        }
        if (returnRevealFrame != null) {
            returnRevealFrame.setOnRevealFinished(null);
            returnRevealFrame.cancelReveal();
            returnRevealFrame = null;
            returnRevealRoot = null;
        }
        if (splashOverlay != null) {
            splashOverlay.setOnFinishedListener(null);
            ViewGroup parent = (ViewGroup) splashOverlay.getParent();
            if (parent != null) parent.removeView(splashOverlay);
            splashOverlay.releaseNow();
            splashOverlay = null;
            splashActive = false;
            suppressHomeEntrance = false;
        }
        super.onDestroy();
    }

    /** 底栏/页面按钮跳转：已经在目标页时不重建页面，避免闪一下。 */
    private void selectTab(int tab) {
        if (tab == currentTab && content != null && content.getChildCount() > 0) return;
        switchTab(tab);
    }

    private void switchTab(int tab) {
        currentTab = tab;
        if (activityResumed && handler != null) {
            handler.removeCallbacks(liveTicker);
            handler.post(liveTicker);
        }
        View old = null;
        if (content.getChildCount() > 0) {
            while (content.getChildCount() > 1) content.removeViewAt(0);
            old = content.getChildAt(0);
            old.animate().cancel();
        }
        View v;
        if (tab == 0) {
            homeStyle = Skin.getStyle(this);
            homeTone = Skin.homeTone(this);
            homePalette = Skin.palette(this, homeTone);
            homeNeedsRefresh = false;
            Skin.applyHomeWindow(this);
            homeView = buildHomeView();
            v = homeView;
        } else if (tab == 1) {
            planView = inflate(R.layout.view_plan);
            v = planView;
            refreshPlan();
        } else if (tab == 2) {
            calendarView = inflate(R.layout.view_calendar);
            v = calendarView;
            refreshCalendar();
        } else if (tab == 3) {
            checkinView = inflate(R.layout.view_checkin);
            v = checkinView;
            refreshCheckin();
        } else {
            meView = inflate(R.layout.view_me);
            v = meView;
            refreshMe();
        }
        applyChromeForTab(tab);
        Skin.applyAccentToView(this, v);
        int animLevel = Anim.level(this);
        if (suppressHomeEntrance || old == null || animLevel == Anim.OFF) {
            content.removeAllViews();
            content.addView(v);
            if (old == null && !suppressHomeEntrance && animLevel == Anim.SMOOTH) {
                v.setAlpha(0f);
                v.animate().alpha(1f)
                        .setDuration(Anim.duration(this, 230)).start();
            }
        } else {
            // Cross-fade both pages in place. The outgoing page stays put until it
            // has faded out, so switching tabs never slides or zooms the whole screen.
            v.setAlpha(0f);
            v.setTranslationY(0f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            content.addView(v);
            final View oldPage = old;
            oldPage.animate().alpha(0f)
                    .setDuration(Anim.duration(this, 180)).start();
            v.animate().alpha(1f)
                    .setDuration(Anim.duration(this, 230)).start();
            oldPage.postDelayed(() -> {
                if (oldPage.getParent() == content) content.removeView(oldPage);
            }, Anim.duration(this, 230) + 10L);
        }
        updateNav(tab);
        if (tab == 4) UpdateManager.refreshStatusView(this);
    }

    private View inflate(int layout) {
        return LayoutInflater.from(this).inflate(layout, content, false);
    }

    private void updateNav(int tab) {
        Skin.Palette p = tab == 0 && homePalette != null
                ? homePalette : Skin.palette(this, Skin.currentTone(this));
        View bar = findViewById(R.id.bottom_nav);
        if (bar != null) {
            bar.setBackground(Ui.roundRect(p.navFill, dp(38), p.navBorder, dp(1)));
        }
        int[] itemIds = {R.id.nav_plan, R.id.nav_calendar, R.id.nav_checkin, R.id.nav_me};
        int[] iconIds = {R.id.nav_plan_icon, R.id.nav_calendar_icon,
                R.id.nav_checkin_icon, R.id.nav_me_icon};
        int[] labelIds = {R.id.nav_plan_label, R.id.nav_calendar_label,
                R.id.nav_checkin_label, R.id.nav_me_label};
        int[] tabs = {1, 2, 3, 4};
        for (int i = 0; i < itemIds.length; i++) {
            boolean active = tab == tabs[i];
            ImageView icon = (ImageView) findViewById(iconIds[i]);
            TextView label = (TextView) findViewById(labelIds[i]);
            if (icon != null) {
                icon.setImageTintList(ColorStateList.valueOf(active ? p.navActive : p.navMuted));
            }
            if (label != null) {
                label.setTextColor(active ? p.navActive : p.navMuted);
                label.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            }
        }
        View center = findViewById(R.id.nav_center);
        ImageView centerIcon = (ImageView) findViewById(R.id.nav_center_icon);
        if (center != null) {
            center.setBackground(Ui.oval(tab == 0 ? p.centerBg : p.topButtonFill,
                    p.centerRing, dp(2)));
            center.setElevation(dp(tab == 0 ? 12 : 6));
        }
        if (centerIcon != null) {
            // Dark mode uses a white ram on a dark center button; non-home light tabs keep a dark ram.
            boolean useDarkRam = tab != 0 && !p.dark;
            centerIcon.setImageResource(useDarkRam ? R.drawable.ic_ram_dark : R.drawable.ic_ram_white);
        }
    }

    // ------------------------------------------------------------------ Home / skin

    private void applyChromeForTab(int tab) {
        if (tab == 0) {
            homeStyle = Skin.getStyle(this);
            homeTone = Skin.homeTone(this);
            homePalette = Skin.palette(this, homeTone);
            Skin.applyHomeWindow(this);
        } else {
            Skin.applySecondaryWindow(this);
        }
        updateNav(tab);
    }

    /** 弹窗跟随当前标签页的深浅：深色主页用深色玻璃，其他页面用浅色玻璃。 */
    public Skin.Palette dialogPalette() {
        return currentTab == 0 && homePalette != null
                ? homePalette : Skin.palette(this, Skin.currentTone(this));
    }

    private void refreshCurrentTab() {
        if (currentTab == 0) refreshHomeData();
        else if (currentTab == 1) refreshPlan();
        else if (currentTab == 2) refreshCalendar();
        else if (currentTab == 3) refreshCheckin();
        else if (currentTab == 4) refreshMe();
    }

    private ImageView homeIconButton(int iconRes, Skin.Palette p) {
        ImageView b = new ImageView(this);
        b.setImageResource(iconRes);
        b.setImageTintList(ColorStateList.valueOf(p.ink));
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setBackground(Ui.oval(p.topButtonFill, p.topButtonBorder, dp(1)));
        b.setPadding(dp(11), dp(11), dp(11), dp(11));
        b.setClickable(true);
        b.setFocusable(true);
        b.setElevation(dp(2));
        return b;
    }

    private View buildHomeView() {
        final Skin.Palette p = homePalette != null
                ? homePalette : Skin.palette(this, homeTone);
        ensureQuickCategory();

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(8), dp(18), dp(26));
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        homeDateView = new TextView(this);
        homeDateView.setTextColor(p.ink);
        homeDateView.setTextSize(17);
        homeDateView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        homeDateView.setLetterSpacing(0.01f);
        homeDateView.setMaxLines(2);
        homeDateView.setLineSpacing(dp(2), 1f);
        header.addView(homeDateView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView sound = homeIconButton(R.drawable.ic_sound, p);
        sound.setContentDescription(Lang.t("白噪音"));
        LinearLayout.LayoutParams soundLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        soundLp.rightMargin = dp(8);
        header.addView(sound, soundLp);
        ImageView skin = homeIconButton(R.drawable.ic_shirt, p);
        skin.setContentDescription(Lang.t("皮肤"));
        header.addView(skin, new LinearLayout.LayoutParams(dp(48), dp(48)));
        sound.setOnClickListener(v -> startActivity(new Intent(this, SoundActivity.class)));
        skin.setOnClickListener(v -> startActivity(new Intent(this, SkinActivity.class)));
        col.addView(header);

        LinearLayout quoteRow = new LinearLayout(this);
        quoteRow.setOrientation(LinearLayout.HORIZONTAL);
        quoteRow.setPadding(0, dp(12), 0, 0);
        LinearLayout quoteCol = new LinearLayout(this);
        quoteCol.setOrientation(LinearLayout.VERTICAL);
        homeQuoteView = new TextView(this);
        homeQuoteView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        homeQuoteView.setTextColor(p.soft);
        homeQuoteView.setTextSize(15);
        homeQuoteView.setLineSpacing(dp(3), 1.22f);
        quoteCol.addView(homeQuoteView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        homeQuoteSourceView = new TextView(this);
        homeQuoteSourceView.setTextColor(p.muted);
        homeQuoteSourceView.setTextSize(12);
        homeQuoteSourceView.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams sourceLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sourceLp.topMargin = dp(5);
        quoteCol.addView(homeQuoteSourceView, sourceLp);
        quoteRow.addView(quoteCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(quoteRow);

        homePermissionCard = new LinearLayout(this);
        homePermissionCard.setOrientation(LinearLayout.HORIZONTAL);
        homePermissionCard.setGravity(Gravity.CENTER_VERTICAL);
        homePermissionCard.setBackground(Ui.roundRect(p.warnBg, dp(16), 0, 0));
        homePermissionCard.setPadding(dp(12), dp(10), dp(10), dp(10));
        homePermissionCard.setClickable(true);
        homePermissionCard.setFocusable(true);
        homePermissionCard.setVisibility(View.GONE);
        homePermissionTextView = new TextView(this);
        homePermissionTextView.setTextColor(p.warnText);
        homePermissionTextView.setTextSize(13);
        homePermissionTextView.setLineSpacing(dp(2), 1f);
        homePermissionCard.addView(homePermissionTextView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView permArrow = new TextView(this);
        permArrow.setText("");
        permArrow.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_chevron_right, 0, 0, 0);
        permArrow.setCompoundDrawableTintList(ColorStateList.valueOf(p.warnText));
        homePermissionCard.addView(permArrow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        homePermissionCard.setOnClickListener(v -> selectTab(4));
        LinearLayout.LayoutParams permLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        permLp.topMargin = dp(12);
        col.addView(homePermissionCard, permLp);

        homeTimerSlot = new LinearLayout(this);
        homeTimerSlot.setOrientation(LinearLayout.VERTICAL);
        homeTimerSlot.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams timerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timerLp.topMargin = dp(6);
        col.addView(homeTimerSlot, timerLp);

        homeStatsView = new TextView(this);
        homeStatsView.setTextColor(p.muted);
        homeStatsView.setTextSize(13);
        homeStatsView.setGravity(Gravity.CENTER);
        homeStatsView.setMaxLines(2);
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsLp.topMargin = dp(8);
        col.addView(homeStatsView, statsLp);

        homeFutureSlot = new LinearLayout(this);
        homeFutureSlot.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams futureLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        futureLp.topMargin = dp(18);
        col.addView(homeFutureSlot, futureLp);

        homeView = scroll;
        refreshHomeData();
        Ui.bindPressAnimations(homeView);
        return homeView;
    }

    private void ensureQuickCategory() {
        List<Db.Category> cats = Db.get(this).categories();
        if (cats.isEmpty()) {
            quickCategoryId = -1;
            return;
        }
        boolean found = false;
        if (quickCategoryId > 0) {
            for (Db.Category c : cats) if (c.id == quickCategoryId) found = true;
        }
        if (!found) {
            long last = Util.getLastCategoryId(this, cats.get(0).id);
            quickCategoryId = last;
            for (Db.Category c : cats) if (c.id == last) {
                quickCategoryId = c.id;
                found = true;
                break;
            }
            if (!found) quickCategoryId = cats.get(0).id;
        }
    }

    private void refreshHomeData() {
        if (homeView == null || homeTimerSlot == null) return;
        skipNextEntrance = false;
        Skin.Palette p = homePalette != null
                ? homePalette : Skin.palette(this, homeTone);
        Db db = Db.get(this);
        String today = Util.today();
        db.ensureDay(today);
        if (homeDateView != null) homeDateView.setText(Util.dateLabel(today));
        Skin.Quote quote = Skin.randomQuote();
        if (homeQuoteView != null) homeQuoteView.setText(quote.text);
        if (homeQuoteSourceView != null) homeQuoteSourceView.setText(quote.source);

        boolean acc = LockManager.canLock(this);
        boolean notif = Util.notificationsEnabled(this);
        if (homePermissionCard != null) {
            if (!acc || !notif) {
                homePermissionCard.setVisibility(View.VISIBLE);
                if (!acc && !notif) {
                    homePermissionTextView.setText(Lang.t("无障碍服务和通知未开启；到点询问和拦截会失效。点这里去开启。"));
                } else if (!acc) {
                    homePermissionTextView.setText(Lang.t("无障碍服务未开启；到点询问和拦截会失效。点这里去开启。"));
                } else {
                    homePermissionTextView.setText(Lang.t("通知未开启；到点询问和专注提示可能收不到。点这里去开启。"));
                }
            } else {
                homePermissionCard.setVisibility(View.GONE);
            }
        }

        Db.Session session = db.activeSession();
        refreshHomeStats(db, session);
        renderHomeTimer();
        refreshHomeFuture();
        lastSessionId = session == null ? -1 : session.id;
        if (homeFutureSlot != null) Ui.bindPressAnimations(homeFutureSlot);
        if (homeTimerSlot != null) Ui.bindPressAnimations(homeTimerSlot);
    }

    private void refreshHomeStats(Db db, Db.Session session) {
        if (homeStatsView == null) return;
        long seconds = 0;
        String today = Util.today();
        for (Db.Occurrence o : db.occurrencesForDate(today)) {
            seconds += o.actualSeconds;
        }
        if (session != null) {
            Db.Occurrence active = db.getOccurrence(session.occurrenceId);
            if (active != null && today.equals(active.date)) {
                seconds += Util.liveSessionSeconds(session, System.currentTimeMillis());
            }
        }
        homeStatsView.setText(seconds > 0
                ? Lang.t("今日已专注  ") + Util.formatDuration(seconds)
                : Lang.t("今天，慢慢开始"));
    }

    private String futureCountText(String date, boolean compact) {
        int days = Util.daysFromToday(date);
        if (days > 0) return Lang.t("还有 ") + days + Lang.t(" 天");
        if (days == 0) return Lang.t("就是今天");
        return Lang.t("已过去 ") + Math.abs(days) + Lang.t(" 天");
    }

    private void refreshHomeFuture() {
        if (homeFutureSlot == null) return;
        Skin.Palette p = homePalette;
        if (p == null) return;
        homeFutureSlot.removeAllViews();
        Db db = Db.get(this);
        List<Db.FutureEvent> events = db.futureEvents();
        Db.FutureEvent show = FutureCalc.selectHomeEvent(events);
        String occ = show != null ? FutureCalc.nextOccurrenceDate(show) : "";
        if (show != null && (occ == null || occ.isEmpty())) occ = show.date;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.roundRect(p.cardFill, dp(24), p.cardBorder, dp(1)));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setClickable(true);
        card.setFocusable(true);
        card.setElevation(dp(2));
        card.setOnClickListener(v -> startActivity(new Intent(this, FutureActivity.class)));

        ImageView thumb = new ImageView(this);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap cover = show == null ? null : FutureCovers.load(this, show.cover, 240);
        if (cover != null) {
            thumb.setImageBitmap(cover);
            thumb.setBackgroundColor(p.cardFill);
        } else {
            Drawable thumbDrawable = Skin.thumbnailDrawable(this, Skin.effectiveBgKey(this));
            if (thumbDrawable != null) thumb.setImageDrawable(thumbDrawable);
            else thumb.setImageResource(R.drawable.bg_app);
            thumb.setBackgroundColor(p.cardFill);
        }
        Ui.roundClip(thumb, dp(18));
        LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dp(78), dp(78));
        thumbLp.rightMargin = dp(12);
        card.addView(thumb, thumbLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView label = new TextView(this);
        String labelText;
        if (show == null) {
            labelText = Lang.t("未来倒计时");
        } else if (show.featured) {
            labelText = Lang.t("首页主事件");
        } else if (occ != null && Util.daysFromToday(occ) < 0) {
            labelText = Lang.t("上一件值得记住的事");
        } else {
            labelText = Lang.t("下一件值得期待的事");
        }
        if (show != null) {
            String yearBadge = FutureCalc.yearBadge(show, occ);
            if (!yearBadge.isEmpty()) labelText += " · " + yearBadge;
        }
        label.setText(labelText);
        label.setTextColor(p.muted);
        label.setTextSize(11.5f);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(label);
        TextView title = new TextView(this);
        title.setText(show == null ? Lang.t("添加一件期待的事") : show.title);
        title.setTextColor(p.ink);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(dp(1), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(2);
        info.addView(title, tlp);
        TextView note = new TextView(this);
        CharSequence noteText = Lang.t("点这里添加日期、标题和备注");
        if (show != null) {
            String nt = show.note == null ? "" : show.note.trim();
            String category = FutureCalc.categoryLabel(show.category);
            SpannableStringBuilder sb = new SpannableStringBuilder(category);
            sb.setSpan(new ForegroundColorSpan(FutureCalc.categoryColor(show.category)),
                    0, category.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (!nt.isEmpty()) sb.append(" · ").append(nt);
            noteText = sb;
        }
        note.setText(noteText);
        note.setTextColor(p.soft);
        note.setTextSize(11.5f);
        note.setMaxLines(1);
        note.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(2);
        info.addView(note, nlp);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = dp(8);
        card.addView(right, rlp);
        if (show != null) {
            int days = Util.daysFromToday(occ);
            TextView big = new TextView(this);
            big.setTextColor(p.accentText);
            big.setTypeface(Typeface.DEFAULT_BOLD);
            big.setGravity(Gravity.END);
            big.setMaxLines(1);
            if (days == 0) {
                big.setText(Lang.t("今天"));
                big.setTextSize(22);
                right.addView(big);
            } else {
                big.setText(String.valueOf(Math.abs(days)));
                big.setTextSize(31);
                right.addView(big);
                TextView unit = new TextView(this);
                unit.setText(days > 0 ? Lang.t("天") : Lang.t("天前"));
                unit.setTextColor(p.muted);
                unit.setTextSize(11.5f);
                unit.setGravity(Gravity.END);
                right.addView(unit);
            }
            TextView date = new TextView(this);
            String dateText = occ;
            if (show.time != null && !show.time.isEmpty()) dateText += " " + show.time;
            date.setText(dateText);
            date.setMaxLines(2);
            date.setEllipsize(TextUtils.TruncateAt.END);
            date.setTextColor(p.muted);
            date.setTextSize(11.5f);
            date.setGravity(Gravity.END);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = dp(2);
            right.addView(date, dlp);
        } else {
            TextView plus = new TextView(this);
            plus.setText("＋");
            plus.setTextColor(p.accentText);
            plus.setTextSize(28);
            plus.setGravity(Gravity.CENTER);
            plus.setPadding(dp(4), 0, dp(4), 0);
            right.addView(plus);
        }
        homeFutureSlot.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void ensureQuickRangeDefaults() {
        if (quickRangeStart >= 0 && quickRangeEnd > quickRangeStart) return;
        int now = Util.nowMinutes();
        quickRangeStart = now + 5;
        quickRangeEnd = quickRangeStart + 30;
        if (quickRangeEnd >= 1440) {
            quickRangeStart = 1410;
            quickRangeEnd = 1435;
        }
    }

    private String homeTimeText() {
        if (quickMode == 0) return "00:00";
        if (quickMode == 1) return Util.formatRemaining(quickMinutes * 60_000L);
        ensureQuickRangeDefaults();
        return Util.formatTime(quickRangeStart) + "\n" + Util.formatTime(quickRangeEnd);
    }

    private String homeSubText() {
        if (quickMode == 0) return Lang.t("正计时 · 随时可以结束");
        if (quickMode == 1) return Lang.t("倒计时 · ") + Util.minutesLabel(quickMinutes) + Lang.t(" · 点击修改");
        return Lang.t("时间段 · 点击调整");
    }

    private String homeStartLabel() {
        if (quickMode == 0) return Lang.t("开始正计时");
        if (quickMode == 1) return Lang.t("开始专注");
        ensureQuickRangeDefaults();
        int now = Util.nowMinutes();
        if (quickRangeEnd <= quickRangeStart) return Lang.t("结束时间需晚于开始");
        if (quickRangeEnd <= now) return Lang.t("结束时间已过");
        if (quickRangeStart <= now) return Lang.t("立即开始");
        return Lang.t("加入今日，到点询问");
    }

    private boolean homeStartEnabled() {
        if (quickMode != 2) return true;
        ensureQuickRangeDefaults();
        int now = Util.nowMinutes();
        return quickRangeEnd > quickRangeStart && quickRangeEnd > now;
    }

    private String quickCategoryName() {
        ensureQuickCategory();
        return quickCategoryId > 0 ? Db.get(this).categoryName(quickCategoryId) : Lang.t("未分类");
    }

    private String homeTaskChipsText() {
        String t = quickTitleText == null ? "" : quickTitleText.trim();
        String base = quickCategoryName();
        String head = t.isEmpty() ? base : t + " · " + base;
        return head + " · " + (quickLockEnabled ? Lang.t("锁机") : Lang.t("不锁机"));
    }

    private TextView homeTimeView(Skin.Palette p, int maxWidthPx) {
        TextView time = new TextView(this);
        time.setTextColor(p.ink);
        time.setGravity(Gravity.CENTER);
        time.setTypeface(Typeface.DEFAULT_BOLD);
        time.setMaxLines(2);
        if (quickMode == 2) {
            time.setTextSize(33);
            time.setLineSpacing(dp(2), 1f);
            time.setText(homeTimeText());
            Ui.tabularNumbers(time);
        } else {
            time.setText(homeTimeText());
            Ui.fitTextSize(time, 30, 52, maxWidthPx);
        }
        time.setClickable(true);
        time.setFocusable(true);
        time.setOnClickListener(v -> {
            if (quickMode == 1) showQuickDurationPicker();
            else if (quickMode == 2) showQuickRangeSettings();
            else showQuickTaskSettings();
        });
        return time;
    }

    private TextView homeStartButton(Skin.Palette p, boolean small) {
        TextView b = new TextView(this);
        b.setText(homeStartLabel());
        b.setTextColor(p.onAccent);
        b.setTextSize(small ? 14 : 15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setLetterSpacing(0.01f);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{p.buttonStart, p.buttonEnd});
        bg.setCornerRadius(dp(small ? 22 : 25));
        b.setBackground(bg);
        b.setPadding(dp(22), dp(small ? 10 : 12), dp(22), dp(small ? 10 : 12));
        b.setMinHeight(dp(48));
        b.setMinWidth(dp(152));
        b.setMaxWidth(dp(238));
        b.setMaxLines(1);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_play, 0, 0, 0);
        b.setCompoundDrawableTintList(ColorStateList.valueOf(p.onAccent));
        b.setCompoundDrawablePadding(dp(6));
        Ui.fitTextSize(b, 11, small ? 14 : 15, dp(238));
        b.setClickable(true);
        b.setFocusable(true);
        boolean enabled = homeStartEnabled();
        b.setAlpha(enabled ? 1f : 0.45f);
        b.setEnabled(enabled);
        if (enabled) b.setOnClickListener(v -> startHomeCurrent());
        return b;
    }

    /** 主页任务标签右侧的紧凑滑杆开关，只切换锁机/不锁机，不重建整个计时模块。 */
    private LockSlideSwitch homeLockPill(Skin.Palette p) {
        LockSlideSwitch s = Ui.compactLockToggle(this, p, quickLockEnabled);
        s.setOnCheckedChangeListener((view, isChecked) -> {
            quickLockEnabled = isChecked;
            Util.setQuickLockEnabled(this, quickLockEnabled);
            if (homeTaskChipsView != null) {
                homeTaskChipsView.setText(homeTaskChipsText());
            }
        });
        return s;
    }

    private LinearLayout homeTaskRow(Skin.Palette p, int maxWidthPx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView chips = homeTaskChips(p, maxWidthPx);
        row.addView(chips, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LockSlideSwitch lock = homeLockPill(p);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.leftMargin = dp(7);
        row.addView(lock, llp);
        return row;
    }

    private TextView homeTaskChips(Skin.Palette p, int maxWidthPx) {
        TextView chips = new TextView(this);
        homeTaskChipsView = chips;
        chips.setText(homeTaskChipsText());
        chips.setTextColor(p.chipText);
        chips.setTextSize(11.5f);
        chips.setMaxLines(1);
        chips.setEllipsize(TextUtils.TruncateAt.END);
        chips.setMaxWidth(maxWidthPx);
        chips.setBackground(Ui.roundRect(p.chipFill, dp(999), 0, 0));
        chips.setPadding(dp(13), dp(6), dp(13), dp(6));
        chips.setClickable(true);
        chips.setFocusable(true);
        chips.setOnClickListener(v -> showQuickTaskSettings());
        return chips;
    }

    private View labelBox(String label, boolean selected, Skin.Palette p) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setClickable(true);
        box.setFocusable(true);
        box.setPadding(dp(4), dp(4), dp(4), dp(3));
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13f);
        tv.setTextColor(selected ? p.accentText : p.soft);
        tv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        box.addView(tv);
        View bar = new View(this);
        bar.setBackgroundColor(selected ? p.accent : Color.TRANSPARENT);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(20), dp(2));
        blp.topMargin = dp(4);
        box.addView(bar, blp);
        return box;
    }

    private TextView homeModePillButton(String label, boolean selected, Skin.Palette p, final int mode) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setTextSize(13f);
        tv.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setTextColor(selected ? p.onAccent : p.soft);
        tv.setBackground(Ui.roundRect(selected ? p.accent : Color.TRANSPARENT,
                dp(17), 0, 0));
        tv.setPadding(dp(4), dp(7), dp(4), dp(7));
        tv.setMaxLines(1);
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(v -> setHomeMode(mode));
        return tv;
    }

    private void setHomeMode(int mode) {
        if (mode < 0 || mode > 2) mode = 1;
        if (mode == 2) ensureQuickRangeDefaults();
        quickMode = mode;
        getSharedPreferences("shoujie", MODE_PRIVATE).edit()
                .putInt("quick_mode", mode).apply();
        renderHomeTimer();
    }

    private View buildHomeIdle() {
        Skin.Palette p = homePalette;
        int screen = getResources().getDisplayMetrics().widthPixels;
        if (homeStyle == Skin.STYLE_A) {
            return buildHomeIdleA(p, Math.min(dp(310), screen - dp(36)));
        } else if (homeStyle == Skin.STYLE_B) {
            return buildHomeIdleB(p, Math.min(dp(310), screen - dp(36)));
        }
        return buildHomeIdleC(p, screen - dp(36));
    }

    private LinearLayout homeIdleColumn(Skin.Palette p) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        return col;
    }

    private FrameLayout homeDisc(int size, Skin.Palette p, boolean ringAccent) {
        FrameLayout disc = new FrameLayout(this);
        disc.setBackground(Ui.oval(p.glassFill, ringAccent ? p.accent : p.glassBorder, dp(1)));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(size, ViewGroup.LayoutParams.WRAP_CONTENT);
        disc.setLayoutParams(dlp);
        disc.setMinimumHeight(size);
        ImageView ram = new ImageView(this);
        ram.setImageResource(p.dark ? R.drawable.ic_ram_white : R.drawable.ic_ram_dark);
        ram.setAlpha(0.045f);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(
                (int) (size * 0.68f), (int) (size * 0.68f), Gravity.CENTER);
        ram.setLayoutParams(rlp);
        disc.addView(ram);
        return disc;
    }

    private View buildHomeIdleA(Skin.Palette p, int size) {
        LinearLayout wrapper = homeIdleColumn(p);
        wrapper.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout disc = homeDisc(size, p, false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(16));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        disc.addView(content, clp);

        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(Ui.roundRect(p.chipFill, dp(18), 0, 0));
        pill.setPadding(dp(3), dp(3), dp(3), dp(3));
        String[] labels = {Lang.t("正计时"), Lang.t("倒计时"), Lang.t("时间段")};
        for (int i = 0; i < 3; i++) {
            TextView tab = homeModePillButton(labels[i], quickMode == i, p, i);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            pill.addView(tab, tlp);
        }
        content.addView(pill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView time = homeTimeView(p, size - dp(40));
        LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timeLp.topMargin = dp(8);
        content.addView(time, timeLp);

        TextView sub = new TextView(this);
        sub.setText(homeSubText());
        sub.setTextColor(p.muted);
        sub.setTextSize(11.5f);
        sub.setGravity(Gravity.CENTER);
        sub.setMaxLines(2);
        sub.setClickable(true);
        sub.setOnClickListener(v -> {
            if (quickMode == 1) showQuickDurationPicker();
            else if (quickMode == 2) showQuickRangeSettings();
        });
        content.addView(sub);

        TextView start = homeStartButton(p, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(12);
        content.addView(start, slp);

        LinearLayout taskRow = homeTaskRow(p, size - dp(40));
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chlp.topMargin = dp(10);
        content.addView(taskRow, chlp);
        wrapper.addView(disc);
        return wrapper;
    }

    private View buildHomeIdleB(Skin.Palette p, int size) {
        LinearLayout wrapper = homeIdleColumn(p);
        wrapper.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.roundRect(p.cardFill, dp(26), p.cardBorder, dp(1)));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setElevation(dp(1));

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.HORIZONTAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        String[] modeLabels = {Lang.t("正计时"), Lang.t("倒计时"), Lang.t("时间段")};
        for (int i = 0; i < 3; i++) {
            View box = labelBox(modeLabels[i], quickMode == i, p);
            final int mode = i;
            box.setOnClickListener(v -> setHomeMode(mode));
            labels.addView(box, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(labels, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout mainRow = new LinearLayout(this);
        mainRow.setOrientation(LinearLayout.HORIZONTAL);
        mainRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mainLp.topMargin = dp(8);
        card.addView(mainRow, mainLp);

        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        leftCol.setGravity(Gravity.CENTER_VERTICAL);
        mainRow.addView(leftCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView time = homeTimeView(p, dp(190));
        time.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        time.setIncludeFontPadding(false);
        leftCol.addView(time, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView sub = new TextView(this);
        sub.setText(homeSubText());
        sub.setTextColor(p.muted);
        sub.setTextSize(11.5f);
        sub.setGravity(Gravity.START);
        sub.setMaxLines(2);
        sub.setClickable(true);
        sub.setOnClickListener(v -> {
            if (quickMode == 1) showQuickDurationPicker();
            else if (quickMode == 2) showQuickRangeSettings();
        });
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        leftCol.addView(sub, subLp);

        LinearLayout startCol = new LinearLayout(this);
        startCol.setOrientation(LinearLayout.VERTICAL);
        startCol.setGravity(Gravity.CENTER_HORIZONTAL);
        startCol.setClickable(true);
        startCol.setFocusable(true);
        startCol.setContentDescription(homeStartLabel());
        boolean canStart = homeStartEnabled();
        startCol.setAlpha(canStart ? 1f : 0.45f);
        startCol.setOnClickListener(v -> {
            if (homeStartEnabled()) startHomeCurrent();
        });
        FrameLayout circle = new FrameLayout(this);
        GradientDrawable circleBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{p.buttonStart, p.buttonEnd});
        circleBg.setShape(GradientDrawable.OVAL);
        circle.setBackground(circleBg);
        ImageView play = new ImageView(this);
        play.setImageResource(R.drawable.ic_play);
        play.setImageTintList(ColorStateList.valueOf(p.onAccent));
        circle.addView(play, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        startCol.addView(circle, new LinearLayout.LayoutParams(dp(58), dp(58)));
        TextView startLabel = new TextView(this);
        startLabel.setText(Lang.t("开始"));
        startLabel.setTextColor(p.accentText);
        startLabel.setTextSize(11.5f);
        startLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(4);
        startCol.addView(startLabel, slp);
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        startLp.leftMargin = dp(10);
        mainRow.addView(startCol, startLp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(10));
        barLp.topMargin = dp(10);
        for (int i = 0; i < 5; i++) {
            View segment = new View(this);
            segment.setBackground(Ui.roundRect(p.accent, dp(5), 0, 0));
            LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) segLp.leftMargin = dp(3);
            bar.addView(segment, segLp);
        }
        card.addView(bar, barLp);

        LinearLayout barLabels = new LinearLayout(this);
        barLabels.setOrientation(LinearLayout.HORIZONTAL);
        TextView zero = new TextView(this);
        zero.setText("0");
        zero.setTextColor(p.muted);
        zero.setTextSize(9.5f);
        barLabels.addView(zero, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView endLabel = new TextView(this);
        if (quickMode == 0) endLabel.setText("∞");
        else if (quickMode == 1) endLabel.setText(Util.minutesLabel(quickMinutes));
        else endLabel.setText(Lang.t("时间段"));
        endLabel.setTextColor(p.muted);
        endLabel.setTextSize(9.5f);
        barLabels.addView(endLabel);
        LinearLayout.LayoutParams blLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blLp.topMargin = dp(3);
        card.addView(barLabels, blLp);

        LinearLayout taskRow = homeTaskRow(p, dp(220));
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chlp.topMargin = dp(10);
        card.addView(taskRow, chlp);
        wrapper.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrapper;
    }

    private View buildHomeIdleC(Skin.Palette p, int availableWidth) {
        LinearLayout wrapper = homeIdleColumn(p);
        wrapper.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int gap = dp(10);
        int circle = Math.min(dp(92), Math.max(dp(64), (availableWidth - gap * 2) / 3));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        int[] icons = {R.drawable.ic_stopwatch, R.drawable.ic_hourglass, R.drawable.ic_range};
        String[] labels = {Lang.t("正计时"), Lang.t("倒计时"), Lang.t("时间段")};
        for (int i = 0; i < 3; i++) {
            final int mode = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setFocusable(true);
            item.setBackground(Ui.oval(quickMode == i ? p.accent : p.glassFill,
                    p.glassBorder, dp(1)));
            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            icon.setImageTintList(ColorStateList.valueOf(quickMode == i ? p.onAccent : p.ink));
            int is = dp(25);
            item.addView(icon, new LinearLayout.LayoutParams(is, is));
            TextView lv = new TextView(this);
            lv.setText(labels[i]);
            lv.setTextSize(11.5f);
            lv.setTextColor(quickMode == i ? p.onAccent : p.ink);
            lv.setMaxLines(1);
            lv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.topMargin = dp(4);
            item.addView(lv, llp);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(circle, circle);
            if (i > 0) ilp.leftMargin = gap;
            item.setLayoutParams(ilp);
            item.setOnClickListener(v -> setHomeMode(mode));
            row.addView(item);
        }
        wrapper.addView(row);

        TextView time = homeTimeView(p, availableWidth - dp(30));
        LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        timeLp.topMargin = dp(10);
        wrapper.addView(time, timeLp);
        TextView sub = new TextView(this);
        sub.setText(homeSubText());
        sub.setTextColor(p.muted);
        sub.setTextSize(11.5f);
        sub.setGravity(Gravity.CENTER);
        sub.setMaxLines(2);
        sub.setClickable(true);
        sub.setOnClickListener(v -> {
            if (quickMode == 1) showQuickDurationPicker();
            else if (quickMode == 2) showQuickRangeSettings();
        });
        wrapper.addView(sub);
        TextView start = homeStartButton(p, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(12);
        wrapper.addView(start, slp);
        LinearLayout taskRow = homeTaskRow(p, availableWidth);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chlp.topMargin = dp(10);
        wrapper.addView(taskRow, chlp);
        return wrapper;
    }

    private void setQuickMinutes(int minutes) {
        if (minutes < 1) minutes = 1;
        if (minutes > 1440) minutes = 1440;
        quickMinutes = minutes;
        getSharedPreferences("shoujie", MODE_PRIVATE).edit()
                .putInt("quick_minutes", minutes).apply();
    }

    private void showQuickDurationPicker() {
        final int[] values = {5, 10, 15, 25, 45, 60};
        String[] items = new String[values.length + 1];
        int checked = values.length;
        for (int i = 0; i < values.length; i++) {
            items[i] = values[i] + Lang.t(" 分钟");
            if (quickMinutes == values[i]) checked = i;
        }
        items[values.length] = Lang.t("自定义…");
        new AppDialog.Builder(this)
                .setTitle(Lang.t("倒计时时长（当前 ") + quickMinutes + Lang.t(" 分钟）"))
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    if (which < values.length) {
                        setQuickMinutes(values[which]);
                        renderHomeTimer();
                    } else {
                        showCustomMinutesDialog();
                    }
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showCustomMinutesDialog() {
        final Skin.Palette p = AppDialog.paletteFor(this);
        final EditText input = AppDialog.input(this, p, "1–1440");
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(quickMinutes));
        input.setSelectAllOnFocus(true);
        new AppDialog.Builder(this)
                .setTitle(Lang.t("自定义倒计时"))
                .setView(input)
                .setPositiveButton(Lang.t("确定"), (dialog, which) -> {
                    try {
                        int v = Integer.parseInt(input.getText().toString().trim());
                        if (v < 1 || v > 1440) {
                            toast(Lang.t("请输入 1–1440 分钟。"));
                            return;
                        }
                        setQuickMinutes(v);
                        renderHomeTimer();
                        dialog.dismiss();
                    } catch (Exception e) {
                        toast(Lang.t("请输入 1–1440 分钟。"));
                    }
                }, false)
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showQuickRangeSettings() {
        ensureQuickRangeDefaults();
        final Skin.Palette p = AppDialog.paletteFor(this);
        final TextView start = AppDialog.field(this, p, Util.formatTime(quickRangeStart));
        final TextView end = AppDialog.field(this, p, Util.formatTime(quickRangeEnd));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(AppDialog.label(this, p, Lang.t("开始时间")));
        box.addView(start, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(10);
        box.addView(AppDialog.label(this, p, Lang.t("结束时间")), elp);
        box.addView(end, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView hintTv = AppDialog.note(this, p,
                Lang.t("开始时间未到时会先加入今日，到点先询问是否开始；当前时段内则立即开始。"));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(10);
        box.addView(hintTv, hlp);

        start.setOnClickListener(v -> DateTimePicker.showTime(this, quickRangeStart, minutes -> {
            quickRangeStart = minutes;
            start.setText(Util.formatTime(quickRangeStart));
            renderHomeTimer();
        }));
        end.setOnClickListener(v -> DateTimePicker.showTime(this, quickRangeEnd, minutes -> {
            quickRangeEnd = minutes;
            end.setText(Util.formatTime(quickRangeEnd));
            renderHomeTimer();
        }));
        new AppDialog.Builder(this)
                .setTitle(Lang.t("选择时间段"))
                .setView(box)
                .setPositiveButton(Lang.t("完成"), null)
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showQuickTaskSettings() {
        ensureQuickCategory();
        final Skin.Palette p = AppDialog.paletteFor(this);
        final EditText title = AppDialog.input(this, p, Lang.t("任务名称（可选）"));
        title.setText(quickTitleText);
        title.setSingleLine(true);
        final List<Db.Category> cats = Db.get(this).categories();
        final List<String> names = new ArrayList<>();
        int selectedIndex = 0;
        for (int i = 0; i < cats.size(); i++) {
            names.add(Lang.t(cats.get(i).name));
            if (cats.get(i).id == quickCategoryId) selectedIndex = i;
        }
        final int[] selectedRef = {selectedIndex};
        final TextView catField = AppDialog.field(this, p,
                cats.isEmpty() ? Lang.t("未分类") : Lang.t(cats.get(selectedIndex).name));
        catField.setOnClickListener(v -> {
            if (cats.isEmpty()) {
                toast(Lang.t("还没有分类，可到“我的”里添加。"));
                return;
            }
            String[] labels = names.toArray(new String[0]);
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("选择分类"))
                    .setSingleChoiceItems(labels, selectedRef[0], (dialog, which) -> {
                        selectedRef[0] = which;
                        catField.setText(labels[which]);
                    })
                    .setNegativeButton(Lang.t("取消"), null)
                    .show();
        });
        final boolean[] lockOn = {quickLockEnabled};
        final LockSlideSwitch lock = Ui.lockToggle(this, p, lockOn[0]);
        final boolean[] deepOn = {quickLockEnabled && quickDeepLockEnabled};
        final Switch deepSwitch = AppDialog.toggle(this, p, Lang.t("深度锁"));
        deepSwitch.setChecked(deepOn[0]);
        deepSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            deepOn[0] = isChecked;
            if (isChecked && !lockOn[0]) lock.setChecked(true);
        });
        lock.setOnCheckedChangeListener((view, isChecked) -> {
            lockOn[0] = isChecked;
            if (!isChecked) {
                deepOn[0] = false;
                deepSwitch.setChecked(false);
            }
        });

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(AppDialog.label(this, p, Lang.t("任务名")));
        box.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams l2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l2lp.topMargin = dp(10);
        box.addView(AppDialog.label(this, p, Lang.t("分类")), l2lp);
        box.addView(catField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(8);
        box.addView(lock, llp);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(8);
        box.addView(deepSwitch, dlp);
        TextView deepNote = AppDialog.note(this, p,
                Lang.t("开启后不可暂停，暂离不适用；紧急结束需要冷静，可在“我的”里关闭冷静期。"));
        LinearLayout.LayoutParams dnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dnLp.topMargin = dp(4);
        box.addView(deepNote, dnLp);

        new AppDialog.Builder(this)
                .setTitle(Lang.t("任务设置"))
                .setView(box)
                .setPositiveButton(Lang.t("保存"), (dialog, which) -> {
                    quickTitleText = title.getText().toString().trim();
                    int pos = selectedRef[0];
                    if (pos >= 0 && pos < cats.size()) {
                        quickCategoryId = cats.get(pos).id;
                        Util.setLastCategoryId(this, quickCategoryId);
                    }
                    quickLockEnabled = lockOn[0];
                    quickDeepLockEnabled = lockOn[0] && deepOn[0];
                    Util.setQuickLockEnabled(this, quickLockEnabled);
                    Util.setQuickDeepLockEnabled(this, quickDeepLockEnabled);
                    renderHomeLockButton();
                    renderHomeTimer();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private String quickTitleForStart() {
        String t = quickTitleText == null ? "" : quickTitleText.trim();
        if (!t.isEmpty()) return t;
        if (quickMode == 0) return Lang.t("正计时");
        if (quickMode == 1) return Lang.t("快速专注");
        return Lang.t("时间段专注");
    }

    private void startHomeCurrent() {
        Db db = Db.get(this);
        if (db.activeSession() != null) {
            toast(Lang.t("已有一个专注在进行，已打开计时。"));
            openCountdownWithFluid();
            return;
        }
        ensureQuickCategory();
        if (quickCategoryId <= 0) {
            toast(Lang.t("请先在“我的”里添加一个分类。"));
            return;
        }
        StartConfirmDialog.show(this, homeQuickSpec(), result ->
                StartConfirmDialog.withLockPermission(this, result,
                        () -> startQuickFromSpec(result),
                        () -> selectTab(4)));
    }

    private StartConfirmDialog.Spec homeQuickSpec() {
        ensureQuickCategory();
        ensureQuickRangeDefaults();
        StartConfirmDialog.Spec spec = new StartConfirmDialog.Spec();
        spec.title = quickTitleForStart();
        spec.categoryId = quickCategoryId;
        spec.timeType = quickMode == 0 ? Util.TIME_STOPWATCH
                : quickMode == 1 ? Util.TIME_COUNTDOWN : Util.TIME_RANGE;
        spec.minutes = quickMinutes;
        spec.startMin = quickRangeStart;
        spec.endMin = quickRangeEnd;
        spec.lock = quickLockEnabled;
        spec.deep = quickLockEnabled && quickDeepLockEnabled;
        spec.whitelist = "";
        return spec;
    }

    private void startQuickFromSpec(StartConfirmDialog.Spec spec) {
        Db db = Db.get(this);
        if (db.activeSession() != null) {
            toast(Lang.t("已有一个专注在进行，已打开计时。"));
            openCountdownWithFluid();
            return;
        }
        long categoryId = spec.categoryId;
        if (categoryId <= 0) {
            ensureQuickCategory();
            categoryId = quickCategoryId;
        }
        if (categoryId <= 0) {
            toast(Lang.t("请先在“我的”里添加一个分类。"));
            return;
        }
        String title = spec.title == null ? "" : spec.title.trim();
        if (title.isEmpty()) {
            title = Util.TIME_STOPWATCH.equals(spec.timeType) ? Lang.t("正计时")
                    : Util.isCountdown(spec.timeType) ? Lang.t("快速专注")
                    : Lang.t("时间段专注");
        }
        boolean lock = spec.lock;
        boolean deep = lock && spec.deep;
        String mode = !lock ? Util.MODE_LIGHT
                : (deep ? Util.MODE_DEEP : Util.MODE_WHITE);
        String whitelist = spec.whitelist == null ? "" : spec.whitelist;
        boolean started = false;
        if (Util.TIME_STOPWATCH.equals(spec.timeType)) {
            boolean openStarted;
            if (!whitelist.isEmpty()) {
                long openOcc = db.insertOneTime(title, categoryId, Util.today(),
                        0, 0, mode, whitelist, Util.TIME_STOPWATCH);
                Db.Occurrence openOccurrence = openOcc > 0 ? db.getOccurrence(openOcc) : null;
                openStarted = openOccurrence != null && LockManager.startManual(this, openOccurrence);
            } else {
                openStarted = LockManager.startOpen(this, title, categoryId, lock, deep);
            }
            if (openStarted) {
                started = true;
                openCountdownWithFluid();
            } else {
                toast(Lang.t("现在不能开始，可能已有另一个专注在进行。"));
            }
        } else if (Util.isCountdown(spec.timeType)) {
            if (LockManager.startQuick(this, title, categoryId,
                    Math.max(1, spec.minutes), lock, deep, whitelist)) {
                started = true;
                openCountdownWithFluid();
            } else {
                toast(Lang.t("现在不能开始，可能已有另一个专注在进行。"));
            }
        } else if (Util.TIME_RANGE.equals(spec.timeType)) {
            int start = spec.startMin;
            int end = spec.endMin;
            int now = Util.nowMinutes();
            if (end <= start) {
                toast(Lang.t("结束时间要晚于开始时间。"));
                return;
            }
            if (end <= now) {
                toast(Lang.t("结束时间已经过去，请重新选择。"));
                return;
            }
            boolean immediate = start <= now;
            int actualStart = immediate ? now : start;
            long occId = db.insertOneTime(title, categoryId, Util.today(),
                    actualStart, end, mode, whitelist, Util.TIME_RANGE);
            if (occId <= 0) {
                toast(Lang.t("保存失败，请重试。"));
                return;
            }
            if (immediate) {
                Db.Occurrence o = db.getOccurrence(occId);
                if (o != null && LockManager.startManual(this, o)) {
                    started = true;
                    openCountdownWithFluid();
                } else {
                    toast(Lang.t("已加入今日，但现在不能开始，请检查已有专注。"));
                }
            } else {
                toast(Lang.t("已加入今日，到点会先通知询问是否开始。"));
            }
        } else {
            toast(Lang.t("现在不能开始，请稍后再试。"));
        }
        if (started) {
            FocusPresetStore.applySound(this, spec);
            refreshHomeData();
        } else if (Util.TIME_RANGE.equals(spec.timeType)) {
            refreshHomeData();
        }
    }

    private void startHomeInternal(boolean lock) {
        Db db = Db.get(this);
        if (db.activeSession() != null) {
            toast(Lang.t("已有一个专注在进行，已打开计时。"));
            openCountdownWithFluid();
            return;
        }
        ensureQuickCategory();
        if (quickCategoryId <= 0) {
            toast(Lang.t("请先在“我的”里添加一个分类。"));
            return;
        }
        long categoryId = quickCategoryId;
        String title = quickTitleForStart();
        boolean deep = lock && quickDeepLockEnabled;
        boolean started = false;
        if (quickMode == 0) {
            if (LockManager.startOpen(this, title, categoryId, lock, deep)) {
                started = true;
                openCountdownWithFluid();
            } else {
                toast(Lang.t("现在不能开始，可能已有另一个专注在进行。"));
            }
        } else if (quickMode == 1) {
            if (LockManager.startQuick(this, title, categoryId, quickMinutes, lock, deep, "")) {
                started = true;
                openCountdownWithFluid();
            } else {
                toast(Lang.t("现在不能开始，可能已有另一个专注在进行。"));
            }
        } else {
            ensureQuickRangeDefaults();
            int start = quickRangeStart;
            int end = quickRangeEnd;
            int now = Util.nowMinutes();
            if (end <= start) {
                toast(Lang.t("结束时间要晚于开始时间。"));
                return;
            }
            if (end <= now) {
                toast(Lang.t("结束时间已经过去，请重新选择。"));
                return;
            }
            boolean immediate = start <= now;
            int actualStart = immediate ? now : start;
            String mode = !lock ? Util.MODE_LIGHT
                    : (quickDeepLockEnabled ? Util.MODE_DEEP : Util.MODE_WHITE);
            long occId = db.insertOneTime(title, categoryId, Util.today(),
                    actualStart, end, mode, "", Util.TIME_RANGE);
            if (occId <= 0) {
                toast(Lang.t("保存失败，请重试。"));
                return;
            }
            if (immediate) {
                Db.Occurrence o = db.getOccurrence(occId);
                if (o != null && LockManager.startManual(this, o)) {
                    started = true;
                    openCountdownWithFluid();
                } else {
                    toast(Lang.t("已加入今日，但现在不能开始，请检查已有专注。"));
                }
            } else {
                toast(Lang.t("已加入今日，到点会先通知询问是否开始。"));
            }
        }
        if (started || quickMode == 2) {
            Util.setLastCategoryId(this, categoryId);
            quickTitleText = "";
            if (!started) renderHomeTimer();
        }
    }

    private TextView activeButton(String text, Skin.Palette p, boolean danger) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13f);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setMinHeight(dp(40));
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        if (danger) {
            b.setTextColor(p.dark ? 0xFFFFD1C8 : getColor(R.color.danger));
            b.setBackground(Ui.roundRect(0x33B5544A, dp(16), 0, 0));
        } else {
            b.setTextColor(p.ink);
            b.setBackground(Ui.roundRect(p.topButtonFill, dp(16), p.topButtonBorder, dp(1)));
        }
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private View buildHomeActiveCard(Db.Session s) {
        Skin.Palette p = homePalette;
        Db db = Db.get(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(Ui.roundRect(p.cardFill, dp(30), p.cardBorder, dp(1)));
        card.setPadding(dp(18), dp(18), dp(18), dp(16));
        card.setElevation(dp(2));

        activeLabelView = new TextView(this);
        activeLabelView.setTextColor(p.accentText);
        activeLabelView.setTextSize(13f);
        activeLabelView.setTypeface(Typeface.DEFAULT_BOLD);
        activeLabelView.setGravity(Gravity.CENTER);
        card.addView(activeLabelView);

        activeTitleView = new TextView(this);
        activeTitleView.setTextColor(p.ink);
        activeTitleView.setTextSize(22);
        activeTitleView.setTypeface(Typeface.DEFAULT_BOLD);
        activeTitleView.setGravity(Gravity.CENTER);
        activeTitleView.setMaxLines(2);
        activeTitleView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(6);
        card.addView(activeTitleView, tlp);

        activeRemainingView = new TextView(this);
        activeRemainingView.setTextColor(p.ink);
        activeRemainingView.setGravity(Gravity.CENTER);
        activeRemainingView.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(4);
        card.addView(activeRemainingView, rlp);

        activeHintView = new TextView(this);
        activeHintView.setTextColor(p.muted);
        activeHintView.setTextSize(13);
        activeHintView.setGravity(Gravity.CENTER);
        activeHintView.setMaxLines(2);
        activeHintView.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(2);
        card.addView(activeHintView, hlp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        al.topMargin = dp(12);
        card.addView(actions, al);

        activeFullscreenView = activeButton(Lang.t("全屏"), p, false);
        actions.addView(activeFullscreenView, weightLp(1f, 0, 6));
        activeFullscreenView.setOnClickListener(v ->
                openCountdownWithFluid());

        activePauseView = activeButton(Lang.t("暂停"), p, false);
        actions.addView(activePauseView, weightLp(1f, 0, 6));
        activePauseView.setOnClickListener(v -> tryPauseHome(s));

        activeEndView = activeButton(Lang.t("结束"), p, true);
        actions.addView(activeEndView, weightLp(1f, 0, 0));
        activeEndView.setOnClickListener(v -> Ui.requestEndSession(this, null));

        activeWhitelistView = new TextView(this);
        activeWhitelistView.setText(Lang.t("白名单应用"));
        activeWhitelistView.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_right, 0);
        activeWhitelistView.setCompoundDrawableTintList(ColorStateList.valueOf(p.accentText));
        activeWhitelistView.setTextColor(p.accentText);
        activeWhitelistView.setTextSize(11.5f);
        activeWhitelistView.setGravity(Gravity.CENTER);
        activeWhitelistView.setPadding(dp(10), dp(8), dp(10), 0);
        activeWhitelistView.setClickable(true);
        activeWhitelistView.setOnClickListener(v -> Ui.showWhitelistLauncher(this));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = dp(3);
        card.addView(activeWhitelistView, wlp);

        activeAwayView = new TextView(this);
        activeAwayView.setText(Lang.t("中途暂离"));
        activeAwayView.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_right, 0);
        activeAwayView.setCompoundDrawableTintList(ColorStateList.valueOf(p.accentText));
        activeAwayView.setTextColor(p.accentText);
        activeAwayView.setTextSize(11.5f);
        activeAwayView.setGravity(Gravity.CENTER);
        activeAwayView.setPadding(dp(10), dp(8), dp(10), 0);
        activeAwayView.setClickable(true);
        activeAwayView.setFocusable(true);
        activeAwayView.setVisibility(View.GONE);
        LinearLayout.LayoutParams awlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        card.addView(activeAwayView, awlp);

        activeCardView = card;
        updateHomeActiveViews(db, s);
        return card;
    }

    private LinearLayout.LayoutParams weightLp(float w, int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
        lp.leftMargin = dp(left);
        lp.rightMargin = dp(right);
        return lp;
    }

    private void tryPauseHome(Db.Session s) {
        if (s == null) return;
        if (!"ACTIVE".equals(s.status)) return;
        int left = LockManager.pauseQuotaLeft(this);
        if (left <= 0) {
            toast(Lang.t("今天的暂停额度已用完。"));
            return;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("暂停专注？"))
                .setMessage(Lang.t("今天还剩 ") + left
                        + Lang.t(" 次暂停。暂停会解除锁机并冻结计时，点“继续”才恢复。"))
                .setPositiveButton(Lang.t("暂停"), (d, w) -> {
                    if (LockManager.pause(this)) {
                        refreshHomeData();
                    } else {
                        toast(Lang.t("现在不能暂停。"));
                    }
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void updateHomeActiveViews(Db db, Db.Session s) {
        if (activeLabelView == null || s == null) return;
        long now = System.currentTimeMillis();
        boolean paused = "PAUSED".equals(s.status);
        boolean away = LockManager.STATUS_AWAY.equals(s.status);
        boolean openEnded = Util.isOpenEnded(s);
        activeLabelView.setText(away ? Lang.t("已暂离") : (paused ? Lang.t("已暂停") : (openEnded ? Lang.t("正计时中") : Lang.t("专注中"))));
        activeTitleView.setText(s.title);
        if (away) {
            activeRemainingView.setText(openEnded
                    ? Util.formatElapsed(s, now)
                    : Util.formatRemaining(s.plannedEnd - s.segmentStart));
            activeHintView.setText(Lang.t("已暂离：锁机已解除，时间不限，点“继续”恢复计时。"));
        } else if (paused) {
            activeRemainingView.setText(openEnded
                    ? Util.formatElapsed(s, now)
                    : Util.formatRemaining(s.plannedEnd - s.segmentStart));
            activeHintView.setText(Lang.t("已暂停：锁机已解除，点“继续”恢复计时。"));
        } else {
            activeRemainingView.setText(openEnded
                    ? Util.formatElapsed(s, now)
                    : Util.formatRemaining(s.plannedEnd - now));
            String lock;
            if (Util.MODE_LIGHT.equals(s.lockMode)) lock = Lang.t("不锁机，不拦截其他应用。");
            else if (Util.MODE_DEEP.equals(s.lockMode)) lock = Lang.t("深度锁；非允许应用会被拦截。");
            else lock = Lang.t("白名单锁机；非允许应用会被拦截。");
            activeHintView.setText(openEnded ? Lang.t("正计时中：") + lock : lock);
        }
        Ui.fitTextSize(activeRemainingView, 30, 52,
                Math.max(1, getResources().getDisplayMetrics().widthPixels - dp(72)));
        if (Util.MODE_DEEP.equals(s.lockMode)) {
            activePauseView.setVisibility(View.GONE);
        } else {
            activePauseView.setVisibility(View.VISIBLE);
            if (away || paused) {
                activePauseView.setText(Lang.t("继续"));
                activePauseView.setAlpha(1f);
                activePauseView.setClickable(true);
                activePauseView.setOnClickListener(v -> {
                    if (LockManager.resume(this)) {
                        toast(Lang.t("已继续专注。"));
                        refreshHomeData();
                    } else {
                        toast(Lang.t("现在不能继续，任务可能已结束。"));
                        refreshHomeData();
                    }
                });
            } else {
                int left = LockManager.pauseQuotaLeft(this);
                activePauseView.setText(Lang.t("暂停"));
                activePauseView.setAlpha(left > 0 ? 1f : 0.45f);
                activePauseView.setClickable(left > 0);
                if (left > 0) {
                    activePauseView.setOnClickListener(v -> {
                        Db.Session current = Db.get(this).activeSession();
                        if (current != null) tryPauseHome(current);
                    });
                }
            }
        }
        if (activeAwayView != null) {
            if (!away && !paused && LockManager.isLongLeaveEligible(this, s)) {
                activeAwayView.setVisibility(View.VISIBLE);
                activeAwayView.setOnClickListener(v -> tryLeaveAwayHome());
            } else {
                activeAwayView.setVisibility(View.GONE);
                activeAwayView.setOnClickListener(null);
            }
        }
        if (activeWhitelistView != null) {
            boolean locked = !away && !paused && !Util.MODE_LIGHT.equals(s.lockMode);
            activeWhitelistView.setVisibility(locked ? View.VISIBLE : View.GONE);
        }
    }

    private void tryLeaveAwayHome() {
        Db.Session s = Db.get(this).activeSession();
        if (!LockManager.isLongLeaveEligible(this, s)) {
            toast(Lang.t("只有 30 分钟以上、且不是深度锁的专注才能中途暂离。"));
            return;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("中途暂离？"))
                .setMessage(Lang.t("将暂停计时并解除锁机。暂离时间不限，可在主页卡片、通知或桌面组件点“继续”恢复。"))
                .setPositiveButton(Lang.t("暂离"), (d, w) -> {
                    if (LockManager.leaveAway(this)) {
                        toast(Lang.t("已暂离，可在主页卡片点“继续”恢复。"));
                        refreshHomeData();
                    } else {
                        toast(Lang.t("现在不能暂离。"));
                    }
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void renderHomeTimer() {
        if (homeTimerSlot == null) return;
        homeTimerSlot.removeAllViews();
        Db db = Db.get(this);
        Db.Session s = db.activeSession();
        View v;
        if (s != null) {
            v = buildHomeActiveCard(s);
        } else {
            activeCardView = null;
            activeLabelView = null;
            activeTitleView = null;
            activeRemainingView = null;
            activeHintView = null;
            activePauseView = null;
            activeEndView = null;
            activeFullscreenView = null;
            activeWhitelistView = null;
            activeAwayView = null;
            v = buildHomeIdle();
        }
        homeTimerSlot.addView(v, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        int homeAnim = Anim.level(this);
        if (suppressHomeEntrance || homeAnim == Anim.OFF) {
            v.setAlpha(1f);
            v.setTranslationY(0f);
        } else if (homeAnim == Anim.SMOOTH) {
            v.setAlpha(0f);
            v.setTranslationY(0f);
            v.animate().alpha(1f)
                    .setDuration(Anim.duration(this, 210)).start();
        } else {
            v.setAlpha(0f);
            v.setTranslationY(dp(homeAnim == Anim.ELEGANT ? 10 : 7));
            v.setScaleX(1f);
            v.setScaleY(1f);
            v.animate().alpha(1f).translationY(0f)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .setDuration(Anim.duration(this, 210)).start();
        }
        Ui.bindPressAnimations(v);
    }

    private void refreshCheckin() {
        if (checkinView == null) return;
        final boolean animateRows = !skipNextEntrance;
        skipNextEntrance = false;
        final Db db = Db.get(this);
        refreshRoutineCards(checkinView);
        checkinView.findViewById(R.id.checkin_add).setOnClickListener(v ->
                startActivityForResult(new Intent(MainActivity.this, AddCheckinActivity.class), 102));
        View routinePanel = checkinView.findViewById(R.id.routine_panel);
        if (routinePanel != null && routinePanel.getParent() instanceof ViewGroup) {
            ((ViewGroup) routinePanel.getParent()).bringChildToFront(routinePanel);
        }
        String today = Util.routineToday();
        String yesterday = Util.shiftDate(today, -1);
        db.ensureDay(today);
        db.ensureDay(yesterday);
        List<Db.Occurrence> all = db.occurrencesForDate(today);
        List<Db.Occurrence> checkins = new ArrayList<>();
        for (Db.Occurrence o : all) {
            if (Util.TIME_CHECKIN.equals(o.timeType)) {
                if (o.templateId > 0 && !db.isTemplateActive(o.templateId)) continue;
                checkins.add(o);
            }
        }
        int done = 0;
        for (Db.Occurrence o : checkins) if (Util.STATUS_DONE.equals(o.status)) done++;
        ((TextView) checkinView.findViewById(R.id.checkin_summary)).setText(
                Lang.t("今日 ") + done + "/" + checkins.size()
                        + " · " + Lang.t("连续 ") + Util.checkinStreak(db.checkinDates()) + Lang.t(" 天"));
        LinearLayout list = (LinearLayout) checkinView.findViewById(R.id.checkin_list);
        list.removeAllViews();
        checkinView.findViewById(R.id.checkin_empty).setVisibility(
                checkins.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < checkins.size(); i++) {
            View row = buildCheckinRow(db, checkins.get(i));
            list.addView(row);
            if (animateRows) Ui.fadeUp(row, i * 24L);
        }
        List<Db.Template> templates = db.activeTemplates();
        final List<Db.Template> checkinTemplates = new ArrayList<>();
        for (Db.Template t : templates) {
            if (Util.TIME_CHECKIN.equals(t.timeType)) checkinTemplates.add(t);
        }
        java.util.Collections.sort(checkinTemplates,
                (a, b) -> db.lastCheckinDoneDate(b.id).compareTo(db.lastCheckinDoneDate(a.id)));
        int count = checkinTemplates.size();
        TextView manageTemplates = (TextView) checkinView.findViewById(R.id.checkin_template_manage);
        manageTemplates.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
        manageTemplates.setText(Lang.t("管理重复打卡项") + " (" + count + ")");
        manageTemplates.setOnClickListener(v -> showCheckinTemplateManager(db, checkinTemplates));
        checkinView.findViewById(R.id.checkin_template_empty).setVisibility(
                count == 0 ? View.VISIBLE : View.GONE);
        final List<Db.Occurrence> backfill = new ArrayList<>();
        for (Db.Occurrence o : db.occurrencesForDate(yesterday)) {
            if (!Util.TIME_CHECKIN.equals(o.timeType)
                    || !Util.STATUS_PENDING.equals(o.status)) continue;
            if (o.templateId > 0 && !db.isTemplateActive(o.templateId)) continue;
            backfill.add(o);
        }
        TextView backfillButton = (TextView) checkinView.findViewById(R.id.checkin_backfill);
        if (backfillButton != null) {
            backfillButton.setVisibility(backfill.isEmpty() ? View.GONE : View.VISIBLE);
            if (!backfill.isEmpty()) {
                backfillButton.setText(Lang.t("补卡 · 昨天还有 ") + backfill.size()
                        + Lang.t(" 项待打卡"));
                backfillButton.setOnClickListener(v -> showBackfillDialog(backfill));
            } else {
                backfillButton.setOnClickListener(null);
            }
        }
        Ui.bindPressAnimations(checkinView);
        Skin.applyAccentToView(this, checkinView);
    }

    private void showBackfillDialog(final List<Db.Occurrence> items) {
        CharSequence[] labels = new CharSequence[items.size()];
        for (int i = 0; i < items.size(); i++) {
            labels[i] = items.get(i).title;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("补卡 · 昨天"))
                .setMessage(Lang.t("只能补前一天（凌晨 4 点前仍算昨天）的缺卡记录。"))
                .setItems(labels, (dialog, which) -> {
                    Intent i = new Intent(MainActivity.this, CheckinActivity.class);
                    i.putExtra("occurrence_id", items.get(which).id);
                    i.putExtra("backfill", true);
                    startActivityForResult(i, 103);
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void refreshRoutineCards(View root) {
        if (root == null) return;
        String today = Util.routineToday();
        bindRoutineCard(root, R.id.routine_wake_card, R.id.routine_wake_time,
                R.id.routine_wake_meta, RoutineCheckins.WAKE, today, true);
        bindRoutineCard(root, R.id.routine_sleep_card, R.id.routine_sleep_time,
                R.id.routine_sleep_meta, RoutineCheckins.SLEEP, today, false);
    }

    private void bindRoutineCard(View root, int cardId, int timeId, int metaId,
                                 final String kind, String today, final boolean wake) {
        View card = root.findViewById(cardId);
        if (card == null) return;
        long at = RoutineCheckins.time(this, kind, today);
        int streak = RoutineCheckins.currentStreak(this, kind, today);
        int week = RoutineCheckins.countInLastDays(this, kind, today, 7);
        TextView time = (TextView) root.findViewById(timeId);
        time.setText(at > 0L ? RoutineCheckins.formatTime(at) : Lang.t("点此记录"));
        TextView meta = (TextView) root.findViewById(metaId);
        meta.setText(Lang.t("连续 ") + streak + Lang.t(" 天 · 本周 ") + week + "/7");
        card.setOnClickListener(v -> onRoutineCardClick(kind, wake));
    }

    private void onRoutineCardClick(final String kind, final boolean wake) {
        final String today = Util.routineToday();
        int minuteOfDay = Util.nowMinuteOfDay();
        if (!Util.routineWindowOpen(RoutineCheckins.WAKE.equals(kind) ? 0 : 1, minuteOfDay)) {
            toast(Lang.t(wake ? "早起打卡时间为 04:00–11:00。" : "晚安打卡从 18:00 开始。"));
            return;
        }
        final long at = RoutineCheckins.time(this, kind, today);
        if (at <= 0L) {
            RoutineCheckins.mark(this, kind, today);
            toast(Lang.t(wake ? "早起已记下，今天也慢慢来。" : "晚安已记下，今天辛苦了。"));
            refreshCheckin();
            return;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t(wake ? "早起已记录" : "晚安已记录"))
                .setMessage(Lang.t("已记下 ") + RoutineCheckins.formatTime(at)
                        + Lang.t("。可以重新记为现在，也可以撤销今天的记录。"))
                .setPositiveButton(Lang.t("重新记下"), (d, w) -> {
                    RoutineCheckins.mark(this, kind, today);
                    refreshCheckin();
                })
                .setNeutralButton(Lang.t("撤销今天"), (d, w) -> {
                    RoutineCheckins.clear(this, kind, today);
                    refreshCheckin();
                })
                .setNegativeButton(Lang.t("保留"), null)
                .show();
    }

    /** The check-in page only shows today's tasks; repeating templates live behind one entry. */
    private void showCheckinTemplateManager(final Db db, final List<Db.Template> templates) {
        if (templates.isEmpty()) return;
        final Skin.Palette p = AppDialog.paletteFor(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final AppDialog[] dialogRef = new AppDialog[1];
        for (final Db.Template t : templates) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.roundRect(AppDialog.fieldFill(p), dp(14),
                    AppDialog.fieldBorder(p), dp(1)));
            row.setPadding(dp(14), dp(11), dp(10), dp(11));
            row.setClickable(true);
            row.setFocusable(true);
            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView title = new TextView(this);
            title.setText(t.title);
            title.setTextSize(15);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(p.ink);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(title, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView detail = new TextView(this);
            detail.setText(Util.repeatLabel(t) + " · " + db.categoryName(t.categoryId));
            detail.setTextSize(12.5f);
            detail.setTextColor(p.muted);
            detail.setMaxLines(2);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.topMargin = dp(3);
            info.addView(detail, dl);
            row.addView(info, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ImageView chevron = new ImageView(this);
            chevron.setImageResource(R.drawable.ic_chevron_right);
            chevron.setImageTintList(ColorStateList.valueOf(p.accentText));
            chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(dp(18), dp(18));
            chlp.leftMargin = dp(8);
            row.addView(chevron, chlp);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (templates.indexOf(t) > 0) rlp.topMargin = dp(8);
            box.addView(row, rlp);
            row.setOnClickListener(v -> {
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                showCheckinTemplateActions(db, t, row);
            });
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(box);
        FrameLayout viewport = new FrameLayout(this);
        int estimatedRows = Math.min(templates.size() * dp(70), dp(330));
        viewport.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, estimatedRows));
        AppDialog dialog = new AppDialog.Builder(this)
                .setTitle(Lang.t("管理重复打卡项"))
                .setMessage(Lang.t("点击一项可调整重新计时或删除。"))
                .setView(viewport)
                .setNegativeButton(Lang.t("关闭"), null)
                .create();
        dialogRef[0] = dialog;
        dialog.show();
    }

    /** Plan A: repeating check-in card keeps only the overflow menu; reset/delete live here. */
    private void showCheckinTemplateActions(Db db, final Db.Template t, final View card) {
        String toggle = Lang.t("中断后重新计时：") + (t.streakReset ? Lang.t("已开启") : Lang.t("已关闭"));
        String[] items = {toggle, Lang.t("删除这个打卡项")};
        new AppDialog.Builder(this)
                .setTitle(t.title)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        boolean next = !t.streakReset;
                        if (db.updateTemplateStreakReset(t.id, next)) {
                            t.streakReset = next;
                            toast(Lang.t("已更新中断后重新计时设置。"));
                            refreshCurrentTab();
                            WidgetSupport.updateAll(this);
                        }
                    } else {
                        confirmDeleteTemplate(db, t, true, card);
                    }
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    // ------------------------------------------------------------------ Today

    private void refreshToday() {
        if (todayView == null) return;
        final boolean animateRows = !skipNextEntrance;
        skipNextEntrance = false;
        Db db = Db.get(this);
        String today = Util.today();
        db.ensureDay(today);
        int nowMin = Util.nowMinutes();

        ((TextView) todayView.findViewById(R.id.today_date)).setText(Util.dateLabel(today));
        ((TextView) todayView.findViewById(R.id.today_headline)).setText(Lang.t("今天，慢慢来"));
        Skin.Quote todayQuote = Skin.randomQuote();
        ((TextView) todayView.findViewById(R.id.today_quote)).setText("“" + todayQuote.text + "”");

        long permMissing = missingLockPermissions();
        LinearLayout permCard = (LinearLayout) todayView.findViewById(R.id.today_permission_card);
        if (permMissing > 0) {
            permCard.setVisibility(View.VISIBLE);
            TextView msg = (TextView) todayView.findViewById(R.id.today_permission_text);
            if (!LockManager.canLock(this)) {
                msg.setText(Lang.t("无障碍服务未开启，计划暂时不能拦截应用。"));
            } else {
                msg.setText(Lang.t("通知未允许，时间段到点询问和专注提示可能收不到。"));
            }
            todayView.findViewById(R.id.today_permission_btn).setOnClickListener(v -> selectTab(4));
        } else {
            permCard.setVisibility(View.GONE);
        }

        todayView.findViewById(R.id.btn_add_plan).setOnClickListener(v ->
                startActivityForResult(new Intent(MainActivity.this, AddPlanActivity.class), 101));
        todayView.findViewById(R.id.btn_add_checkin).setOnClickListener(v ->
                startActivityForResult(new Intent(MainActivity.this, AddCheckinActivity.class), 102));
        todayView.findViewById(R.id.btn_today_sound).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SoundActivity.class)));

        List<Db.Occurrence> list = db.occurrencesForDate(today);
        List<Db.Occurrence> checkins = new ArrayList<>();
        List<Db.Occurrence> timedTasks = new ArrayList<>();
        for (Db.Occurrence o : list) {
            if (Util.TIME_CHECKIN.equals(o.timeType)) {
                if (o.templateId > 0 && !db.isTemplateActive(o.templateId)) continue;
                checkins.add(o);
            }
            else timedTasks.add(o);
        }
        Db.Session session = db.activeSession();
        View quickCard = todayView.findViewById(R.id.quick_card);
        if (quickCard != null) {
            quickCard.setVisibility(session == null ? View.VISIBLE : View.GONE);
        }
        updateTodayStats(db, list, session);

        LinearLayout checkinSection = (LinearLayout) todayView.findViewById(R.id.today_checkin_section);
        checkinSection.setVisibility(checkins.isEmpty() ? View.GONE : View.VISIBLE);
        int doneCheckins = 0;
        for (Db.Occurrence o : checkins) {
            if (Util.STATUS_DONE.equals(o.status)) doneCheckins++;
        }
        ((TextView) todayView.findViewById(R.id.today_checkin_count)).setText(
                Lang.t("今日 ") + doneCheckins + "/" + checkins.size());
        ((TextView) todayView.findViewById(R.id.today_checkin_summary)).setText(
                Lang.t("累计打卡 ") + db.checkinDoneCount() + Lang.t(" 次 · 连续 ")
                        + Util.checkinStreak(db.checkinDates()) + Lang.t(" 天"));
        LinearLayout checkinList = (LinearLayout) todayView.findViewById(R.id.today_checkin_list);
        checkinList.removeAllViews();
        for (int i = 0; i < checkins.size(); i++) {
            View row = buildCheckinRow(db, checkins.get(i));
            checkinList.addView(row);
            final long delay = i * 28L;
            row.post(() -> { if (animateRows) Ui.fadeUp(row, delay); });
        }

        LinearLayout listView = (LinearLayout) todayView.findViewById(R.id.today_list);
        listView.removeAllViews();
        TextView empty = (TextView) todayView.findViewById(R.id.today_empty);
        empty.setVisibility(timedTasks.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < timedTasks.size(); i++) {
            View row = buildOccurrenceRow(db, timedTasks.get(i), nowMin);
            listView.addView(row);
            final long delay = i * 28L;
            row.post(() -> { if (animateRows) Ui.fadeUp(row, delay); });
        }

        lastSessionId = session == null ? -1 : session.id;
        renderActiveCard(session);
        Ui.bindPressAnimations(todayView);
    }

    private View buildCheckinRow(Db db, final Db.Occurrence o) {
        boolean done = Util.STATUS_DONE.equals(o.status);
        int target = db.checkinTarget(o);
        int progress = db.checkinProgress(o.id);
        boolean multi = !done && target > 1;
        Db.CheckinProof proof = db.getCheckinProof(o.id);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        card.setLongClickable(true);
        card.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            showOccurrenceActions(db, o, v);
            return true;
        });

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(o.title);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getColor(R.color.ink));
        info.addView(title);

        TextView sub = new TextView(this);
        sub.setText(db.categoryName(o.categoryId) + " · "
                + (done ? Lang.t("已打卡")
                : multi ? (Lang.t("打卡 ") + progress + "/" + target) : Lang.t("待打卡")));
        sub.setTextSize(13);
        sub.setTextColor(getColor(done ? R.color.accent : R.color.muted));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = dp(3);
        info.addView(sub, sl);

        if (o.templateId > 0) {
            Db.Template template = db.template(o.templateId);
            if (template != null && Recurrence.isRepeating(template)) {
                TextView streakLine = new TextView(this);
                streakLine.setText(Util.checkinTemplateStreakText(template,
                        db.checkinDoneDatesForTemplate(template.id), Util.today()));
                streakLine.setTextSize(13f);
                streakLine.setTypeface(Typeface.DEFAULT_BOLD);
                streakLine.setTextColor(getColor(R.color.accent_dark));
                LinearLayout.LayoutParams st = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                st.topMargin = dp(3);
                info.addView(streakLine, st);
            }
        }

        if (done) {
            TextView proofLine = new TextView(this);
            proofLine.setText(checkinProofSummary(proof));
            proofLine.setTextSize(13);
            proofLine.setTextColor(getColor(R.color.muted));
            proofLine.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pl.topMargin = dp(4);
            info.addView(proofLine, pl);
        }

        boolean hasProof = proof != null
                && ((proof.note != null && !proof.note.trim().isEmpty())
                || (proof.mediaUri != null && !proof.mediaUri.isEmpty()));
        TextView button = smallButton(done ? (hasProof ? Lang.t("查看证明") : Lang.t("补证明"))
                        : multi ? (Lang.t("打卡 ") + (progress + 1) + "/" + target) : Lang.t("打卡"),
                R.drawable.bg_button_soft, R.color.accent_dark);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.leftMargin = dp(8);
        card.addView(button, bl);
        button.setOnClickListener(v -> {
            if (multi) {
                final int newProgress = db.incrementCheckinProgress(o.id, target);
                refreshCurrentTab();
                showMainUndo(newProgress >= target
                                ? Lang.t("今日目标完成 · 10 秒内可撤销")
                                : Lang.t("已记录 ") + newProgress + "/" + target
                                + Lang.t(" · 10 秒内可撤销"),
                        () -> db.undoCheckinProgress(o.id));
            } else {
                Intent i = new Intent(MainActivity.this, CheckinActivity.class);
                i.putExtra("occurrence_id", o.id);
                startActivityForResult(i, 103);
            }
        });
        return card;
    }

    private String checkinProofSummary(Db.CheckinProof proof) {
        if (proof == null) return Lang.t("未添加证明");
        StringBuilder sb = new StringBuilder();
        if (proof.mediaUri != null && !proof.mediaUri.isEmpty()) {
            sb.append(proof.mediaType != null && proof.mediaType.startsWith("video")
                    ? Lang.t("视频") : Lang.t("图片"));
        }
        if (proof.note != null && !proof.note.trim().isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            String note = proof.note.trim().replace('\n', ' ');
            if (note.length() > 24) note = note.substring(0, 24) + "…";
            sb.append("“").append(note).append("”");
        }
        return sb.length() == 0 ? Lang.t("未添加证明") : Lang.t("证明：") + sb;
    }

    private void renderHomeLockButton() {
        if (quickLockSwitch != null) quickLockSwitch.setChecked(quickLockEnabled);
    }

    private void setupQuickCard() {
        if (todayView == null) return;
        quickTitle = (EditText) todayView.findViewById(R.id.quick_title);
        quickCategory = (Spinner) todayView.findViewById(R.id.quick_category);
        FrameLayout lockHolder = (FrameLayout) todayView.findViewById(R.id.quick_lock_holder);
        if (lockHolder != null) {
            Skin.Palette p = homePalette != null ? homePalette : Skin.palette(this, homeTone);
            quickLockSwitch = Ui.compactLockToggle(this, p, quickLockEnabled);
            quickLockSwitch.setOnCheckedChangeListener((view, isChecked) -> {
                quickLockEnabled = isChecked;
                Util.setQuickLockEnabled(this, quickLockEnabled);
                renderHomeTimer();
            });
            lockHolder.addView(quickLockSwitch, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            renderHomeLockButton();
        }

        List<Db.Category> cats = Db.get(this).categories();
        List<String> names = new ArrayList<>();
        for (Db.Category c : cats) names.add(Db.get(this).categoryPath(c.id));
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, names);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        quickCategory.setAdapter(adapter);
        long lastId = Util.getLastCategoryId(this, cats.isEmpty() ? -1 : cats.get(0).id);
        for (int i = 0; i < cats.size(); i++) {
            if (cats.get(i).id == lastId) {
                quickCategory.setSelection(i);
                break;
            }
        }
        int[] ids = {R.id.quick_5, R.id.quick_10, R.id.quick_15,
                R.id.quick_25, R.id.quick_45};
        int[] minutes = {5, 10, 15, 25, 45};
        for (int i = 0; i < ids.length; i++) {
            final int mins = minutes[i];
            todayView.findViewById(ids[i]).setOnClickListener(v -> startQuickTimer(mins));
        }

        todayView.findViewById(R.id.quick_mode_stopwatch).setOnClickListener(v -> setQuickMode(0));
        todayView.findViewById(R.id.quick_mode_countdown).setOnClickListener(v -> setQuickMode(1));
        todayView.findViewById(R.id.quick_mode_range).setOnClickListener(v -> setQuickMode(2));
        todayView.findViewById(R.id.quick_start_open).setOnClickListener(v -> startOpenFromQuick());
        todayView.findViewById(R.id.quick_range_submit).setOnClickListener(v -> submitQuickRangeChecked());

        quickRangeStartView = (TextView) todayView.findViewById(R.id.quick_range_start);
        quickRangeEndView = (TextView) todayView.findViewById(R.id.quick_range_end);
        ensureQuickRangeDefaults();
        quickRangeStartView.setOnClickListener(v -> openQuickTimePicker(true));
        quickRangeEndView.setOnClickListener(v -> openQuickTimePicker(false));
        renderQuickRangeTimes();
        if (quickMode < 0 || quickMode > 2) quickMode = 1;
        setQuickMode(quickMode);
    }

    private void openQuickTimePicker(boolean start) {
        ensureQuickRangeDefaults();
        int value = start ? quickRangeStart : quickRangeEnd;
        DateTimePicker.showTime(this, value, minutes -> {
            if (start) quickRangeStart = minutes;
            else quickRangeEnd = minutes;
            renderQuickRangeTimes();
        });
    }

    private void renderQuickRangeTimes() {
        ensureQuickRangeDefaults();
        if (quickRangeStartView != null) quickRangeStartView.setText(Util.formatTime(quickRangeStart));
        if (quickRangeEndView != null) quickRangeEndView.setText(Util.formatTime(quickRangeEnd));
        updateQuickRangeButton();
    }

    private void updateQuickRangeButton() {
        if (todayView == null) return;
        TextView submit = (TextView) todayView.findViewById(R.id.quick_range_submit);
        if (submit == null) return;
        ensureQuickRangeDefaults();
        int now = Util.nowMinutes();
        if (quickRangeEnd <= quickRangeStart) submit.setText(Lang.t("结束时间需晚于开始"));
        else if (quickRangeEnd <= now) submit.setText(Lang.t("结束时间已过"));
        else if (quickRangeStart <= now) submit.setText(Lang.t("立即开始"));
        else submit.setText(Lang.t("加入今日，到点询问"));
    }

    private void setQuickMode(int mode) {
        if (mode < 0 || mode > 2) mode = 1;
        quickMode = mode;
        getSharedPreferences("shoujie", MODE_PRIVATE).edit()
                .putInt("quick_mode", mode).apply();
        if (todayView == null) return;
        int[] tabs = {R.id.quick_mode_stopwatch, R.id.quick_mode_countdown,
                R.id.quick_mode_range};
        for (int i = 0; i < tabs.length; i++) {
            TextView tab = (TextView) todayView.findViewById(tabs[i]);
            tab.setBackgroundResource(i == mode
                    ? R.drawable.bg_button_primary : R.drawable.bg_button_secondary);
            tab.setTextColor(getColor(i == mode ? R.color.white : R.color.ink));
        }
        todayView.findViewById(R.id.quick_mode_open_box).setVisibility(
                mode == 0 ? View.VISIBLE : View.GONE);
        todayView.findViewById(R.id.quick_mode_countdown_box).setVisibility(
                mode == 1 ? View.VISIBLE : View.GONE);
        todayView.findViewById(R.id.quick_mode_range_box).setVisibility(
                mode == 2 ? View.VISIBLE : View.GONE);
        if (mode == 2) renderQuickRangeTimes();
    }

    private void startOpenFromQuick() {
        Db db = Db.get(this);
        if (db.activeSession() != null) {
            toast(Lang.t("已有一个专注在进行，已打开计时。"));
            openCountdownWithFluid();
            return;
        }
        boolean lock = quickLockEnabled;
        if (lock && !LockManager.canLock(this)) {
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("锁机权限未开启"))
                    .setMessage(Lang.t("锁机需要开启无障碍服务；悬浮窗权限可选，建议授权。\n也可以先开始不锁机的正计时。"))
                    .setPositiveButton(Lang.t("不锁机开始"), (d, w) -> startOpenInternal(false))
                    .setNegativeButton(Lang.t("去开启"), (d, w) -> selectTab(4))
                    .show();
            return;
        }
        startOpenInternal(lock);
    }

    private void startOpenInternal(boolean lock) {
        Db db = Db.get(this);
        List<Db.Category> cats = db.categories();
        int pos = quickCategory == null ? -1 : quickCategory.getSelectedItemPosition();
        if (pos < 0 || pos >= cats.size()) {
            toast(Lang.t("请先选择一个分类。"));
            return;
        }
        long categoryId = cats.get(pos).id;
        String title = quickTitle == null ? "" : quickTitle.getText().toString().trim();
        if (title.isEmpty()) title = Lang.t("正计时");
        boolean deep = lock && quickDeepLockEnabled;
        if (LockManager.startOpen(this, title, categoryId, lock, deep)) {
            Util.setLastCategoryId(this, categoryId);
            if (quickTitle != null) quickTitle.setText("");
            openCountdownWithFluid();
        } else {
            toast(Lang.t("现在不能开始，可能已有另一个专注在进行。"));
        }
    }

    private void submitQuickRangeChecked() {
        Db db = Db.get(this);
        if (db.activeSession() != null) {
            toast(Lang.t("已有一个专注在进行，已打开计时。"));
            openCountdownWithFluid();
            return;
        }
        boolean lock = quickLockEnabled;
        if (lock && !LockManager.canLock(this)) {
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("锁机权限未开启"))
                    .setMessage(Lang.t("锁机需要开启无障碍服务；悬浮窗权限可选，建议授权。\n也可以先安排不锁机的任务。"))
                    .setPositiveButton(Lang.t("不锁机安排"), (d, w) -> submitQuickRange(false))
                    .setNegativeButton(Lang.t("去开启"), (d, w) -> selectTab(4))
                    .show();
            return;
        }
        submitQuickRange(lock);
    }

    private void submitQuickRange(boolean lock) {
        Db db = Db.get(this);
        List<Db.Category> cats = db.categories();
        int pos = quickCategory == null ? -1 : quickCategory.getSelectedItemPosition();
        if (pos < 0 || pos >= cats.size()) {
            toast(Lang.t("请先选择一个分类。"));
            return;
        }
        ensureQuickRangeDefaults();
        int start = quickRangeStart;
        int end = quickRangeEnd;
        int now = Util.nowMinutes();
        if (end <= start) {
            toast(Lang.t("结束时间要晚于开始时间。"));
            return;
        }
        if (end <= now) {
            toast(Lang.t("结束时间已经过去，请重新选择。"));
            return;
        }
        long categoryId = cats.get(pos).id;
        String title = quickTitle == null ? "" : quickTitle.getText().toString().trim();
        if (title.isEmpty()) title = Lang.t("时间段专注");
        boolean immediate = start <= now;
        int actualStart = immediate ? now : start;
        String mode = !lock ? Util.MODE_LIGHT
                : (quickDeepLockEnabled ? Util.MODE_DEEP : Util.MODE_WHITE);
        long occurrenceId = db.insertOneTime(title, categoryId, Util.today(),
                actualStart, end, mode, "", Util.TIME_RANGE);
        if (occurrenceId <= 0) {
            toast(Lang.t("保存失败，请重试。"));
            return;
        }
        Util.setLastCategoryId(this, categoryId);
        if (quickTitle != null) quickTitle.setText("");
        boolean startedNow = false;
        if (immediate) {
            Db.Occurrence o = db.getOccurrence(occurrenceId);
            if (o != null && LockManager.startManual(this, o)) {
                startedNow = true;
                openCountdownWithFluid();
            } else {
                toast(Lang.t("现在不能开始，请检查权限或已有专注。"));
            }
        } else {
            toast(Lang.t("已加入今日，到点会先通知询问是否开始。"));
        }
        if (!startedNow) refreshCurrentTab();
    }

    private void startQuickTimer(int minutes) {
        Db db = Db.get(this);
        if (db.activeSession() != null) {
            toast(Lang.t("已有一个专注在进行，已打开全屏倒计时。"));
            openCountdownWithFluid();
            return;
        }
        boolean lock = quickLockEnabled;
        if (lock && !LockManager.canLock(this)) {
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("锁机权限未开启"))
                    .setMessage(Lang.t("锁机需要开启无障碍服务；悬浮窗权限可选，建议授权以便从锁机页面打开白名单应用。\n也可以先开始不锁机的倒计时。"))
                    .setPositiveButton(Lang.t("不锁机开始"), (d, w) ->
                            startQuickTimerInternal(minutes, false))
                    .setNegativeButton(Lang.t("去开启"), (d, w) -> selectTab(4))
                    .show();
            return;
        }
        startQuickTimerInternal(minutes, lock);
    }

    private void startQuickTimerInternal(int minutes, boolean lock) {
        Db db = Db.get(this);
        List<Db.Category> cats = db.categories();
        int pos = quickCategory == null ? -1 : quickCategory.getSelectedItemPosition();
        if (pos < 0 || pos >= cats.size()) {
            toast(Lang.t("请先选择一个分类。"));
            return;
        }
        long categoryId = cats.get(pos).id;
        String title = quickTitle == null ? "" : quickTitle.getText().toString().trim();
        if (title.isEmpty()) title = Lang.t("快速专注");
        boolean deep = lock && quickDeepLockEnabled;
        if (LockManager.startQuick(this, title, categoryId, minutes, lock, deep, "")) {
            Util.setLastCategoryId(this, categoryId);
            if (quickTitle != null) quickTitle.setText("");
            openCountdownWithFluid();
        } else {
            toast(Lang.t("现在不能开始，可能已有另一个专注在进行。"));
        }
    }

    private void updateTodayStats(Db db, List<Db.Occurrence> list, Db.Session session) {
        if (todayView == null) return;
        int done = 0;
        long locked = 0;
        for (Db.Occurrence o : list) {
            if (Util.STATUS_DONE.equals(o.status)) done++;
            locked += o.actualSeconds;
        }
        if (session != null) {
            Db.Occurrence active = db.getOccurrence(session.occurrenceId);
            if (active != null && Util.today().equals(active.date)) {
                locked += Util.liveSessionSeconds(session, System.currentTimeMillis());
            }
        }
        ((TextView) todayView.findViewById(R.id.today_stats)).setText(
                Lang.t("今日 ") + list.size() + Lang.t(" 项 · 完成 ") + done + Lang.t(" 项 · 专注 ") + Util.formatDuration(locked));
    }

    private long missingLockPermissions() {
        long missing = 0;
        if (!LockManager.canLock(this)) missing++;
        if (!Util.notificationsEnabled(this)) missing++;
        return missing;
    }

    private void renderActiveCard(Db.Session s) {
        if (todayView == null) return;
        LinearLayout card = (LinearLayout) todayView.findViewById(R.id.active_lock_card);
        if (s == null) {
            card.setVisibility(View.GONE);
            return;
        }
        card.setVisibility(View.VISIBLE);
        todayView.findViewById(R.id.active_fullscreen).setOnClickListener(v ->
                openCountdownWithFluid());
        todayView.findViewById(R.id.active_whitelist).setOnClickListener(v ->
                Ui.showWhitelistLauncher(this));
        long now = System.currentTimeMillis();
        boolean paused = "PAUSED".equals(s.status);
        boolean openEnded = Util.isOpenEnded(s);
        ((TextView) todayView.findViewById(R.id.active_label)).setText(
                paused ? Lang.t("已暂停") : (openEnded ? Lang.t("正计时中") : Lang.t("专注中")));
        ((TextView) todayView.findViewById(R.id.active_title)).setText(s.title);
        ((TextView) todayView.findViewById(R.id.active_fullscreen)).setText(
                openEnded ? Lang.t("全屏计时") : Lang.t("全屏倒计时"));
        if (paused) {
            ((TextView) todayView.findViewById(R.id.active_remaining)).setText(
                    openEnded ? Util.formatElapsed(s, now)
                            : Util.formatRemaining(s.pauseUntil - now));
            ((TextView) todayView.findViewById(R.id.active_hint)).setText(
                    Util.MODE_LIGHT.equals(s.lockMode)
                            ? Lang.t("暂停中，结束后会自动继续计时。") : Lang.t("暂停中，结束后会自动恢复锁定。"));
        } else {
            ((TextView) todayView.findViewById(R.id.active_remaining)).setText(
                    openEnded ? Util.formatElapsed(s, now)
                            : Util.formatRemaining(s.plannedEnd - now));
            String base = openEnded ? Lang.t("正计时中：") : "";
            if (Util.MODE_LIGHT.equals(s.lockMode)) {
                ((TextView) todayView.findViewById(R.id.active_hint)).setText(
                        base + Lang.t("不锁机，不拦截其他应用。"));
            } else if (Util.MODE_DEEP.equals(s.lockMode)) {
                ((TextView) todayView.findViewById(R.id.active_hint)).setText(
                        base + Lang.t("深度锁；非允许应用会被拦截。"));
            } else {
                ((TextView) todayView.findViewById(R.id.active_hint)).setText(
                        base + Lang.t("白名单锁机；非允许应用会被拦截。"));
            }
        }

        TextView sheepLine = todayView.findViewById(R.id.active_sheep);
        if (sheepLine != null) {
            sheepLine.setText(Growth.focusLine(this, Util.liveSessionSeconds(s, now), paused));
        }

        TextView pause = (TextView) todayView.findViewById(R.id.btn_pause);
        if (Util.MODE_DEEP.equals(s.lockMode)) {
            pause.setVisibility(View.GONE);
        } else {
            pause.setVisibility(View.VISIBLE);
            if (paused) {
                pause.setText(Lang.t("暂停中…"));
                pause.setAlpha(0.5f);
                pause.setOnClickListener(null);
            } else {
                int left = LockManager.pauseQuotaLeft(this);
                pause.setAlpha(left > 0 ? 1f : 0.5f);
                pause.setText(Lang.t("暂停 5 分钟（剩 ") + left + Lang.t(" 次）"));
                pause.setOnClickListener(v -> {
                    if (LockManager.pauseQuotaLeft(this) <= 0) {
                        toast(Lang.t("本周暂停额度已用完。"));
                        return;
                    }
                    new AppDialog.Builder(this)
                            .setTitle(Lang.t("暂停 5 分钟？"))
                            .setMessage(Lang.t("本周还剩 ") + LockManager.pauseQuotaLeft(this)
                                    + Lang.t(" 次暂停。5 分钟后会自动恢复锁定。"))
                            .setPositiveButton(Lang.t("暂停"), (d, w) -> {
                                if (LockManager.pause(this)) {
                                    refreshCurrentTab();
                                } else {
                                    toast(Lang.t("现在不能暂停。"));
                                }
                            })
                            .setNegativeButton(Lang.t("继续专注"), null)
                            .show();
                });
            }
        }
        TextView emergency = (TextView) todayView.findViewById(R.id.btn_emergency);
        emergency.setText(openEnded ? Lang.t("结束正计时")
                : (Util.MODE_LIGHT.equals(s.lockMode) ? Lang.t("结束专注") : Lang.t("紧急结束")));
        emergency.setOnClickListener(v -> Ui.requestEndSession(this, null));
    }

    private View buildOccurrenceRow(Db db, Db.Occurrence o, int nowMin) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setElevation(dp(2));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setLongClickable(true);
        card.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            showOccurrenceActions(db, o, v);
            return true;
        });

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(o.title);
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getColor(R.color.ink));
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (o.carriedFrom != null && !o.carriedFrom.isEmpty()) {
            TextView cont = tagView(Lang.t("继续"));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cl.leftMargin = dp(6);
            header.addView(cont, cl);
        }
        TextView more = cardMoreButton(() -> showOccurrenceActions(db, o, card));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ml.leftMargin = dp(4);
        header.addView(more, ml);
        card.addView(header);

        // Match calendar records: the time is the first item on the line beneath
        // the title, followed by the category.
        TextView meta = new TextView(this);
        meta.setText(Util.occurrenceTimeText(db, o)
                + " · " + db.categoryName(o.categoryId));
        meta.setTextColor(getColor(R.color.muted));
        meta.setTextSize(13f);
        meta.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(4);
        card.addView(meta, mlp);

        if (o.actualSeconds > 0) {
            TextView actual = new TextView(this);
            actual.setText(Lang.t("专注 ") + Util.formatDuration(o.actualSeconds));
            actual.setTextColor(getColor(R.color.muted));
            actual.setTextSize(13f);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = dp(3);
            card.addView(actual, alp);
        }

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bl.topMargin = dp(9);
        card.addView(bottom, bl);

        String status = Util.statusLabel(o.status, o.date, o.endMin, o.lockMode, o.timeType);
        TextView statusView = new TextView(this);
        statusView.setText(status + " · " + Util.modeLabel(o.lockMode));
        statusView.setTextSize(13);
        statusView.setTextColor(getColor(
                Util.STATUS_DONE.equals(o.status) ? R.color.accent
                        : Util.STATUS_EARLY.equals(o.status) ? R.color.warn
                        : Util.STATUS_IN_PROGRESS.equals(o.status) ? R.color.accent
                        : R.color.muted));
        bottom.addView(statusView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!Util.STATUS_DONE.equals(o.status)
                && !Util.STATUS_IN_PROGRESS.equals(o.status)
                && !Util.STATUS_EARLY.equals(o.status)) {
            boolean expired = o.date.compareTo(Util.today()) < 0
                    || (!Util.isCountdown(o.timeType) && o.date.equals(Util.today())
                    && nowMin >= o.endMin);
            if (!expired) {
                TextView start = smallButton(Util.MODE_LIGHT.equals(o.lockMode) ? Lang.t("开始计时") : Lang.t("立即专注"),
                        R.drawable.bg_button_soft, R.color.accent_dark);
                LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                sl.leftMargin = dp(6);
                bottom.addView(start, sl);
                start.setOnClickListener(v -> {
                    StartConfirmDialog.showForOccurrence(MainActivity.this, o,
                            MainActivity.this::openCountdownWithFluid,
                            () -> selectTab(4));
                });
            }
            TextView done = smallButton(Lang.t("完成"), R.drawable.bg_button_secondary, R.color.ink);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.leftMargin = dp(6);
            bottom.addView(done, dl);
            done.setOnClickListener(v -> {
                LockManager.completeManually(this, o);
                LockManager.cancelPromptNotification(this, o.id);
                refreshCurrentTab();
                showMainUndo(Lang.t("已完成 · 10 秒内可撤销"),
                        () -> Db.get(this).undoCompletion(o.id, o.timeType));
            });
        }
        return card;
    }

    private void showPermissionDialog() {
        new AppDialog.Builder(this)
                .setTitle(Lang.t("还差锁机权限"))
                .setMessage(Lang.t("需要开启无障碍服务，才能在专注期间拦截其他应用；悬浮窗权限可选，建议授权。"))
                .setPositiveButton(Lang.t("去开启"), (d, w) -> selectTab(4))
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void finalizePendingUndo() {
        handler.removeCallbacks(undoPurgeRunnable);
        if (!pendingUndoIds.isEmpty()) {
            Db.get(this).purgeDeleted(System.currentTimeMillis());
            pendingUndoIds.clear();
        }
        pendingUndoTemplateId = 0;
        pendingUndoTemplateCheckin = false;
        pendingUndoAction = null;
        if (mainUndoBar != null) {
            mainUndoBar.animate().cancel();
            mainUndoBar.setVisibility(View.GONE);
        }
    }

    private void showMainUndo(String message) {
        showMainUndo(message, null);
    }

    private void showMainUndo(String message, Runnable action) {
        if (mainUndoBar == null) return;
        pendingUndoAction = action;
        if (mainUndoText != null) mainUndoText.setText(message);
        Skin.applyAccentToView(this, mainUndoBar);
        if (mainUndoBar.getVisibility() != View.VISIBLE) {
            mainUndoBar.animate().cancel();
            mainUndoBar.setVisibility(View.VISIBLE);
            int level = Anim.level(this);
            if (level == Anim.OFF) {
                mainUndoBar.setAlpha(1f);
                mainUndoBar.setTranslationY(0f);
            } else if (level == Anim.SMOOTH) {
                mainUndoBar.setAlpha(0f);
                mainUndoBar.setTranslationY(0f);
                mainUndoBar.animate().alpha(1f)
                        .setDuration(Anim.duration(this, 180)).start();
            } else {
                mainUndoBar.setAlpha(0f);
                mainUndoBar.setTranslationY(dp(level == Anim.ELEGANT ? 18 : 14));
                mainUndoBar.animate().alpha(1f).translationY(0f)
                        .setInterpolator(new DecelerateInterpolator(1.6f))
                        .setDuration(Anim.duration(this, 180)).start();
            }
        }
        handler.removeCallbacks(undoPurgeRunnable);
        handler.postDelayed(undoPurgeRunnable, 10000L);
    }

    private void showOccurrenceActions(Db db, final Db.Occurrence o, final View card) {
        final boolean finished = Util.STATUS_DONE.equals(o.status)
                || Util.STATUS_EARLY.equals(o.status);
        final boolean carryable = !finished
                && PlanCarryPolicy.isCarryable(o.status, o.timeType, o.templateId);
        String[] items = finished
                ? new String[]{Lang.t("执行小结"), Lang.t("重新打开"), Lang.t("删除")}
                : carryable
                ? new String[]{Lang.t("估时与步骤"), Lang.t("顺延到明天"), Lang.t("删除")}
                : new String[]{Lang.t("估时与步骤"), Lang.t("删除")};
        new AppDialog.Builder(this)
                .setTitle(o.title)
                .setItems(items, (dialog, which) -> {
                    if (finished && which == 0) {
                        showExecutionRecap(db, o);
                    } else if (!finished && which == 0) {
                        showPlanCoachDialog(db, o);
                    } else if (finished && which == 1) {
                        if (finished) {
                            db.undoCompletion(o.id, o.timeType);
                            toast(Lang.t("已重新打开。"));
                            refreshCurrentTab();
                            WidgetSupport.updateAll(this);
                        }
                    } else if (!finished && carryable && which == 1) {
                        if (db.carryOccurrence(o.id)) {
                            toast(Lang.t("已顺延到明天。"));
                            refreshCurrentTab();
                        } else {
                            toast(Lang.t("只有未完成的计划可以顺延。"));
                        }
                    } else {
                        confirmDeleteOccurrence(db, o, card);
                    }
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showExecutionRecap(Db db, Db.Occurrence o) {
        int estimated = db.estimatedMinutes(o.id, o.templateId);
        long actual = db.actualFocusSeconds(o.id, System.currentTimeMillis());
        StringBuilder sb = new StringBuilder();
        sb.append(Lang.t("预计时长：")).append(estimated > 0 ? estimated + Lang.t(" 分钟") : Lang.t("未设置")).append('\n');
        sb.append(Lang.t("实际专注：")).append(Util.formatDurationShort(actual)).append('\n');
        String delta = PlanCoachPolicy.estimateDeltaText(estimated, actual);
        if (!delta.isEmpty()) sb.append(delta).append('\n');
        List<Db.PlanStep> steps = db.planSteps(o.id);
        int done = 0;
        for (Db.PlanStep step : steps) if (step.done) done++;
        sb.append(PlanCoachPolicy.stepProgress(done, steps.size()));
        new AppDialog.Builder(this).setTitle(Lang.t("执行小结"))
                .setMessage(sb.toString()).setPositiveButton(Lang.t("知道了"), null).show();
    }

    private void showPlanCoachDialog(Db db, Db.Occurrence o) {
        int estimated = db.estimatedMinutes(o.id, o.templateId);
        long actual = db.actualFocusSeconds(o.id, System.currentTimeMillis());
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView info = AppDialog.note(this, Skin.palette(this, Skin.currentTone(this)),
                Lang.t("计划 ") + (estimated > 0 ? estimated + Lang.t(" 分钟") : Lang.t("未设估时"))
                        + Lang.t(" · 已专注 ") + Util.formatDurationShort(actual) + "\n"
                        + (PlanCoachPolicy.estimateDeltaText(estimated, actual).isEmpty()
                        ? Lang.t("先写一个估时，做完后就能对照实际专注。") : PlanCoachPolicy.estimateDeltaText(estimated, actual)));
        box.addView(info);
        EditText est = AppDialog.input(this, Skin.palette(this, Skin.currentTone(this)),
                Lang.t("预计需要多少分钟"));
        est.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        est.setText(estimated > 0 ? String.valueOf(estimated) : "");
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(8);
        box.addView(est, elp);
        TextView stepsTitle = new TextView(this);
        stepsTitle.setText(Lang.t("执行步骤"));
        stepsTitle.setTextSize(14);
        stepsTitle.setTypeface(Typeface.DEFAULT_BOLD);
        stepsTitle.setTextColor(getColor(R.color.ink));
        stepsTitle.setPadding(0, dp(12), 0, dp(4));
        box.addView(stepsTitle);
        List<Db.PlanStep> steps = db.planSteps(o.id);
        for (Db.PlanStep step : steps) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView label = new TextView(this);
            label.setText((step.done ? "☑ " : "☐ ") + step.title);
            label.setTextSize(14);
            label.setTextColor(getColor(step.done ? R.color.muted : R.color.ink));
            label.setPadding(0, dp(6), 0, dp(6));
            label.setOnClickListener(v -> {
                db.setPlanStepDone(step.id, !step.done);
                showPlanCoachDialog(db, o);
            });
            row.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView del = new TextView(this);
            del.setText(Lang.t("移除"));
            del.setTextColor(getColor(R.color.muted));
            del.setTextSize(12);
            del.setPadding(dp(8), dp(6), 0, dp(6));
            del.setOnClickListener(v -> {
                db.deletePlanStep(step.id);
                showPlanCoachDialog(db, o);
            });
            row.addView(del);
            box.addView(row);
        }
        TextView emptySteps = new TextView(this);
        emptySteps.setText(PlanCoachPolicy.stepProgress(0, 0));
        emptySteps.setTextColor(getColor(R.color.muted));
        emptySteps.setTextSize(13);
        emptySteps.setVisibility(steps.isEmpty() ? View.VISIBLE : View.GONE);
        box.addView(emptySteps);
        TextView addStep = new TextView(this);
        addStep.setText(Lang.t("＋ 添加步骤"));
        addStep.setTextColor(getColor(R.color.accent_dark));
        addStep.setTextSize(13.5f);
        addStep.setPadding(0, dp(9), 0, dp(4));
        addStep.setOnClickListener(v -> {
            EditText input = AppDialog.input(this, Skin.palette(this, Skin.currentTone(this)), Lang.t("步骤内容"));
            new AppDialog.Builder(this).setTitle(Lang.t("添加执行步骤")).setView(input)
                    .setPositiveButton(Lang.t("添加"), (d, w) -> {
                        if (db.addPlanStep(o.id, input.getText().toString()) < 0) {
                            toast(Lang.t("先写下步骤内容。"));
                        }
                        showPlanCoachDialog(db, o);
                    }).setNegativeButton(Lang.t("取消"), null).show();
        });
        box.addView(addStep);
        new AppDialog.Builder(this).setTitle(Lang.t(o.title)).setView(box)
                .setPositiveButton(Lang.t("保存估时"), (d, w) -> {
                    int minutes = 0;
                    try {
                        minutes = Integer.parseInt(est.getText().toString().trim());
                    } catch (Exception ignored) {
                    }
                    db.setEstimatedMinutes(o.id, o.templateId, minutes);
                    toast(Lang.t("已保存估时。"));
                    showPlanCoachDialog(db, o);
                    refreshCurrentTab();
                })
                .setNegativeButton(Lang.t("关闭"), null).show();
    }

    private void confirmDeleteOccurrence(Db db, final Db.Occurrence o, final View card) {
        if (o == null) return;
        if (Util.STATUS_IN_PROGRESS.equals(o.status)) {
            toast(Lang.t("进行中的专注不能删除。"));
            return;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("删除这条记录？"))
                .setMessage(Lang.t("只删除这一次，不会影响重复计划和未来；这条记录也会从历史中移除。10 秒内可撤销。"))
                .setPositiveButton(Lang.t("删除"), (d, w) -> deleteOccurrenceWithUndo(db, o, card))
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void deleteOccurrenceWithUndo(Db db, Db.Occurrence o, final View card) {
        finalizePendingUndo();
        int n = db.softDelete(java.util.Collections.singletonList(o.id),
                System.currentTimeMillis());
        if (n <= 0) {
            toast(Lang.t("进行中的专注不能删除。"));
            return;
        }
        pendingUndoIds.add(o.id);
        showMainUndo(Lang.t("已删除 ") + 1 + Lang.t(" 条 · 10 秒内可撤销"));
        WidgetSupport.updateAll(this);
        Ui.animateRemoval(card, () -> {
            if (isFinishing() || isDestroyed()) return;
            skipNextEntrance = true;
            refreshCurrentTab();
        });
    }

    private void confirmDeleteTemplate(Db db, final Db.Template t, final boolean checkin, final View card) {
        if (t == null) return;
        new AppDialog.Builder(this)
                .setTitle(Lang.t(checkin ? "删除重复打卡项？" : "删除重复计划？"))
                .setMessage(Lang.t(checkin
                        ? "未来不再生成，尚未完成的今日打卡项也会移除；已经完成的打卡历史会保留。"
                        : "未来不再生成，尚未开始的今日计划也会移除。已经完成的历史记录会保留。"))
                .setPositiveButton(Lang.t("删除"), (d, w) -> deleteTemplateWithUndo(db, t, checkin, card))
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void deleteTemplateWithUndo(Db db, Db.Template t, boolean checkin, final View card) {
        finalizePendingUndo();
        db.removeTemplate(t.id, Util.today());
        pendingUndoTemplateId = t.id;
        pendingUndoTemplateCheckin = checkin;
        showMainUndo(Lang.t(checkin
                ? "已删除重复打卡项 · 10 秒内可撤销"
                : "已删除重复计划 · 10 秒内可撤销"));
        WidgetSupport.updateAll(this);
        Ui.animateRemoval(card, () -> {
            if (isFinishing() || isDestroyed()) return;
            skipNextEntrance = true;
            refreshCurrentTab();
        });
    }

    private void undoMainDelete() {
        Db db = Db.get(this);
        boolean changed = false;
        handler.removeCallbacks(undoPurgeRunnable);
        if (pendingUndoAction != null) {
            Runnable action = pendingUndoAction;
            pendingUndoAction = null;
            action.run();
            if (mainUndoBar != null) {
                mainUndoBar.animate().cancel();
                mainUndoBar.setVisibility(View.GONE);
            }
            refreshCurrentTab();
            WidgetSupport.updateAll(this);
            toast(Lang.t("已恢复。"));
            return;
        }
        if (!pendingUndoIds.isEmpty()) {
            db.undoDelete(pendingUndoIds);
            pendingUndoIds.clear();
            changed = true;
        } else if (pendingUndoTemplateId > 0) {
            long id = pendingUndoTemplateId;
            db.restoreTemplate(id, Util.today());
            db.ensureDay(Util.today());
            pendingUndoTemplateId = 0;
            pendingUndoTemplateCheckin = false;
            changed = true;
        }
        if (!changed) return;
        if (mainUndoBar != null) {
            mainUndoBar.animate().cancel();
            mainUndoBar.setVisibility(View.GONE);
        }
        refreshCurrentTab();
        WidgetSupport.updateAll(this);
        toast(Lang.t("已恢复。"));
    }

    // ------------------------------------------------------------------ Plan

    private void refreshPlan() {
        if (planView == null) return;
        final boolean animateRows = !skipNextEntrance;
        skipNextEntrance = false;
        final Db db = Db.get(this);
        planView.findViewById(R.id.plan_add).setOnClickListener(v ->
                startActivityForResult(new Intent(MainActivity.this, AddPlanActivity.class), 101));
        TextView reschedule = planView.findViewById(R.id.plan_reschedule_all);
        if (reschedule != null) {
            reschedule.setOnClickListener(v -> {
                int moved = db.rescheduleOverdue(Util.today(), Util.nowMinutes());
                if (moved > 0) {
                    toast(Lang.t("已把 ") + moved + Lang.t(" 项未完成计划排到接下来的空档。"));
                    refreshCurrentTab();
                    WidgetSupport.updateAll(this);
                } else {
                    toast(Lang.t("没有需要重排的逾期计划。"));
                }
            });
        }
        String today = Util.today();
        db.ensureDay(today);
        int nowMin = Util.nowMinutes();
        LinearLayout todayList = (LinearLayout) planView.findViewById(R.id.plan_today_list);
        todayList.removeAllViews();
        int countToday = 0;
        List<Db.Occurrence> planOccurrences = new ArrayList<>();
        for (Db.Occurrence o : db.occurrencesForDate(today)) {
            if (!Util.TIME_CHECKIN.equals(o.timeType)) planOccurrences.add(o);
        }
        java.util.Collections.sort(planOccurrences, (a, b) -> {
            int ac = a.carriedFrom != null && !a.carriedFrom.isEmpty() ? 0 : 1;
            int bc = b.carriedFrom != null && !b.carriedFrom.isEmpty() ? 0 : 1;
            if (ac != bc) return Integer.compare(ac, bc);
            int ad = Util.STATUS_DONE.equals(a.status) ? 1 : 0;
            int bd = Util.STATUS_DONE.equals(b.status) ? 1 : 0;
            if (ad != bd) return Integer.compare(ad, bd);
            return Integer.compare(a.startMin, b.startMin);
        });
        for (Db.Occurrence o : planOccurrences) {
            View row = buildOccurrenceRow(db, o, nowMin);
            todayList.addView(row);
            if (animateRows) Ui.fadeUp(row, countToday * 22L);
            countToday++;
        }
        planView.findViewById(R.id.plan_today_empty).setVisibility(
                countToday == 0 ? View.VISIBLE : View.GONE);

        List<Db.Template> templates = db.activeTemplates();
        LinearLayout list = (LinearLayout) planView.findViewById(R.id.plan_list);
        list.removeAllViews();
        int count = 0;
        for (Db.Template t : templates) {
            if (Util.TIME_CHECKIN.equals(t.timeType)) continue;
            View card = buildPlanTemplateCard(db, t);
            list.addView(card);
            if (animateRows) Ui.fadeUp(card, count * 24L);
            count++;
        }
        planView.findViewById(R.id.plan_empty).setVisibility(
                count == 0 ? View.VISIBLE : View.GONE);
        Ui.bindPressAnimations(planView);
        Skin.applyAccentToView(this, planView);
    }

    private View buildPlanTemplateCard(Db db, final Db.Template t) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setElevation(dp(2));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);
        card.setLongClickable(true);
        card.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            confirmDeleteTemplate(db, t, false, v);
            return true;
        });
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = new TextView(this);
        name.setText(t.title);
        name.setTextSize(16);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(getColor(R.color.ink));
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(name, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView more = cardMoreButton(() -> confirmDeleteTemplate(db, t, false, card));
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ml.leftMargin = dp(4);
        header.addView(more, ml);
        card.addView(header);
        TextView detail = new TextView(this);
        String repeat = Util.repeatLabel(t);
        if (Util.isCountdown(t.timeType) && "DAILY".equals(t.repeatType)) {
            repeat = Lang.t("每日固定");
        }
        detail.setText(Util.timeLabel(t.timeType, t.startMin, t.endMin)
                + " · " + repeat + " · " + db.categoryName(t.categoryId)
                + "\n" + Util.modeLabel(t.lockMode));
        detail.setTextSize(13f);
        detail.setTextColor(getColor(R.color.muted));
        detail.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dl.topMargin = dp(5);
        card.addView(detail, dl);
        TextView delete = smallButton(Lang.t("删除这个重复计划"),
                R.drawable.bg_button_danger, R.color.danger);
        LinearLayout.LayoutParams delL = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        delL.topMargin = dp(10);
        card.addView(delete, delL);
        delete.setOnClickListener(v -> confirmDeleteTemplate(db, t, false, card));
        return card;
    }

    // ------------------------------------------------------------------ Calendar

    private void refreshCalendar() {
        if (calendarView == null) return;
        cancelCalendarFoldAnim();
        final boolean animateRows = !skipNextEntrance;
        skipNextEntrance = false;
        Db db = Db.get(this);
        Calendar now = Calendar.getInstance();
        if (calendarYear < 0 || calendarMonth < 0) {
            calendarYear = now.get(Calendar.YEAR);
            calendarMonth = now.get(Calendar.MONTH);
            calendarSelectedDate = Util.today();
        }
        if (calendarSelectedDate == null) calendarSelectedDate = Util.today();

        String monthTitle;
        if (Lang.isEnglish()) {
            Calendar monthCal = Calendar.getInstance();
            monthCal.set(calendarYear, calendarMonth, 1);
            monthTitle = new SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(monthCal.getTime());
        } else {
            monthTitle = calendarYear + "年" + (calendarMonth + 1) + "月";
        }
        ((TextView) calendarView.findViewById(R.id.cal_month)).setText(monthTitle);
        calendarView.findViewById(R.id.cal_prev).setContentDescription(Lang.t("上月"));
        calendarView.findViewById(R.id.cal_next).setContentDescription(Lang.t("下月"));
        calendarView.findViewById(R.id.cal_prev).setOnClickListener(v -> moveCalendarMonth(-1));
        calendarView.findViewById(R.id.cal_next).setOnClickListener(v -> moveCalendarMonth(1));
        calendarView.findViewById(R.id.cal_today).setOnClickListener(v -> {
            Calendar n = Calendar.getInstance();
            String todayNow = Util.today();
            if (calendarYear == n.get(Calendar.YEAR)
                    && calendarMonth == n.get(Calendar.MONTH)
                    && todayNow.equals(calendarSelectedDate)) {
                return;
            }
            calendarYear = n.get(Calendar.YEAR);
            calendarMonth = n.get(Calendar.MONTH);
            calendarSelectedDate = todayNow;
            refreshCalendarAnimated(0);
        });
        calendarView.findViewById(R.id.cal_add_plan).setOnClickListener(v ->
                openAddPlanForDate(calendarSelectedDate));
        calendarView.findViewById(R.id.cal_add_checkin).setOnClickListener(v ->
                openAddCheckinForDate(calendarSelectedDate));
        calendarView.findViewById(R.id.cal_add_future).setOnClickListener(v ->
                openAddFutureForDate(calendarSelectedDate));

        Calendar first = Calendar.getInstance();
        first.set(calendarYear, calendarMonth, 1, 0, 0, 0);
        Calendar last = Calendar.getInstance();
        last.set(calendarYear, calendarMonth,
                first.getActualMaximum(Calendar.DAY_OF_MONTH), 0, 0, 0);
        String monthStart = Util.formatDate(first);
        String monthEnd = Util.formatDate(last);
        Set<String> activeDates = db.activityDates(monthStart, monthEnd);
        List<Db.FutureEvent> allFuture = db.futureEvents();
        Set<String> futureDates = new HashSet<>();
        int dayCount = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        for (Db.FutureEvent e : allFuture) {
            if (e == null || e.archived) continue;
            for (int day = 1; day <= dayCount; day++) {
                Calendar date = (Calendar) first.clone();
                date.set(Calendar.DAY_OF_MONTH, day);
                String ds = Util.formatDate(date);
                if (FutureCalc.occursOnDate(e, ds)) futureDates.add(ds);
            }
        }
        int offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int days = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        int rows = (offset + days + 6) / 7;

        LinearLayout grid = (LinearLayout) calendarView.findViewById(R.id.cal_grid);
        grid.removeAllViews();
        calendarGrid = grid;
        calendarWeekRows.clear();
        String today = Util.today();
        int accent = Skin.getAccentColor(this);
        int onAccent = Skin.onAccentColor(accent);
        int accentText = Skin.accentTextLight(accent);
        LinearLayout weekHeader = new LinearLayout(this);
        weekHeader.setOrientation(LinearLayout.HORIZONTAL);
        String[] weekdays = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < weekdays.length; i++) {
            TextView label = new TextView(this);
            label.setText(Lang.t(weekdays[i]));
            label.setTextSize(13);
            label.setTextColor(getColor(R.color.muted));
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            hlp.topMargin = dp(2);
            hlp.bottomMargin = dp(4);
            weekHeader.addView(label, hlp);
        }
        grid.addView(weekHeader);
        Calendar selectedCal = Util.parseDate(calendarSelectedDate);
        calendarSelectedRow = 0;
        if (selectedCal.get(Calendar.YEAR) == calendarYear
                && selectedCal.get(Calendar.MONTH) == calendarMonth) {
            calendarSelectedRow = (offset + selectedCal.get(Calendar.DAY_OF_MONTH) - 1) / 7;
        }
        for (int r = 0; r < rows; r++) {
            LinearLayout week = new LinearLayout(this);
            week.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 7; c++) {
                final int day = r * 7 + c - offset + 1;
                FrameLayout cell = new FrameLayout(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, dp(56), 1f);
                lp.setMargins(dp(2), dp(4), dp(2), dp(4));
                cell.setLayoutParams(lp);
                if (day < 1 || day > days) {
                    week.addView(cell);
                    continue;
                }
                Calendar dc = Calendar.getInstance();
                dc.set(calendarYear, calendarMonth, day, 0, 0, 0);
                final String date = Util.formatDate(dc);
                boolean selected = date.equals(calendarSelectedDate);
                boolean isToday = date.equals(today);
                boolean hasActivity = activeDates.contains(date);
                boolean hasFuture = futureDates.contains(date);
                int dayColor;
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(dp(14));
                if (selected) {
                    bg.setColor(accent);
                    dayColor = onAccent;
                } else if (isToday) {
                    bg.setColor(Color.TRANSPARENT);
                    bg.setStroke(dp(1), accent);
                    dayColor = accentText;
                } else {
                    bg.setColor(Color.TRANSPARENT);
                    dayColor = getColor(R.color.ink);
                }
                cell.setBackground(bg);
                TextView number = new TextView(this);
                number.setText(String.valueOf(day));
                number.setTextSize(13);
                number.setTextColor(dayColor);
                number.setGravity(Gravity.CENTER);
                number.setIncludeFontPadding(false);
                number.setPadding(0, 0, 0, dp(10));
                cell.addView(number, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                if (hasActivity || hasFuture) {
                    TextView markers = new TextView(this);
                    markers.setText((hasActivity ? "•" : "") + (hasFuture ? "✦" : ""));
                    markers.setTextSize(9);
                    markers.setTextColor(selected ? onAccent : accentText);
                    markers.setGravity(Gravity.CENTER);
                    markers.setIncludeFontPadding(false);
                    FrameLayout.LayoutParams mlp = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                    mlp.bottomMargin = dp(5);
                    cell.addView(markers, mlp);
                }
                cell.setClickable(true);
                cell.setFocusable(true);
                cell.setContentDescription(Util.dateLabel(date)
                        + (hasActivity ? Lang.t("，有记录") : "")
                        + (hasFuture ? Lang.t("，有未来倒计时") : ""));
                cell.setOnClickListener(v -> {
                    if (date.equals(calendarSelectedDate)) return;
                    calendarSelectedDate = date;
                    refreshCalendarAnimated(0);
                });
                cell.setOnLongClickListener(v -> {
                    if (date.compareTo(today) < 0) {
                        toast(Lang.t("过去的日期不能新建计划。"));
                        return true;
                    }
                    calendarSelectedDate = date;
                    openAddPlanForDate(date);
                    return true;
                });
                week.addView(cell);
            }
            grid.addView(week);
            calendarWeekRows.add(week);
        }

        Calendar weekStart = Util.parseDate(calendarSelectedDate);
        Calendar weekEnd = (Calendar) weekStart.clone();
        int weekDayOffset = (weekStart.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        weekStart.add(Calendar.DAY_OF_MONTH, -weekDayOffset);
        weekEnd.setTime(weekStart.getTime());
        weekEnd.add(Calendar.DAY_OF_MONTH, 6);
        boolean thisWeek = today.compareTo(Util.formatDate(weekStart)) >= 0
                && today.compareTo(Util.formatDate(weekEnd)) <= 0;
        boolean english = Lang.isEnglish();
        SimpleDateFormat weekFormat = new SimpleDateFormat(
                english ? "MMM d" : "M月d日", english ? Locale.ENGLISH : Locale.CHINA);
        String weekRange = weekFormat.format(weekStart.getTime()) + " - "
                + weekFormat.format(weekEnd.getTime());
        LinearLayout weekFooter = new LinearLayout(this);
        weekFooter.setOrientation(LinearLayout.HORIZONTAL);
        weekFooter.setGravity(Gravity.CENTER_VERTICAL);
        weekFooter.setPadding(dp(4), dp(6), dp(4), dp(3));
        TextView weekSummary = new TextView(this);
        weekSummary.setText((thisWeek ? Lang.t("本周") : Lang.t("选中周")) + " · " + weekRange);
        weekSummary.setTextSize(11.5f);
        weekSummary.setTextColor(getColor(R.color.muted));
        weekSummary.setSingleLine(true);
        weekFooter.addView(weekSummary, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView weekHint = new TextView(this);
        weekHint.setText(Lang.t("轻点展开整月"));
        weekHint.setTextSize(11.5f);
        weekHint.setTextColor(accent);
        weekHint.setGravity(Gravity.END);
        weekFooter.addView(weekHint);
        weekFooter.setClickable(true);
        weekFooter.setOnClickListener(v -> {
            if (!calendarExpanded) toggleCalendarExpanded();
        });
        grid.addView(weekFooter);
        calendarWeekFooter = weekFooter;
        ImageView toggleArrow = (ImageView) calendarView.findViewById(R.id.cal_toggle_arrow);
        if (toggleArrow != null) {
            toggleArrow.setImageTintList(ColorStateList.valueOf(accent));
        }
        View calendarToggle = calendarView.findViewById(R.id.cal_toggle);
        if (calendarToggle != null) {
            calendarToggle.setOnClickListener(v -> toggleCalendarExpanded());
        }
        applyCalendarExpandedState(false);

        List<Db.Occurrence> records = db.occurrencesForDate(calendarSelectedDate);
        List<Db.FutureEvent> selectedFuture = new ArrayList<>();
        for (Db.FutureEvent e : allFuture) {
            if (e != null && !e.archived
                    && FutureCalc.occursOnDate(e, calendarSelectedDate)) {
                selectedFuture.add(e);
            }
        }
        TextView selectedHeader = (TextView) calendarView.findViewById(R.id.cal_selected);
        selectedHeader.setText(Util.dateLabel(calendarSelectedDate) + " · " + records.size() + Lang.t(" 条记录")
                + (selectedFuture.isEmpty() ? "" : " · " + selectedFuture.size() + Lang.t(" 个未来倒计时")));
        LinearLayout dayList = (LinearLayout) calendarView.findViewById(R.id.cal_day_list);
        dayList.removeAllViews();
        TextView empty = (TextView) calendarView.findViewById(R.id.cal_empty);
        empty.setVisibility(records.isEmpty() && selectedFuture.isEmpty() ? View.VISIBLE : View.GONE);
        if (!selectedFuture.isEmpty()) {
            TextView futureLabel = new TextView(this);
            futureLabel.setText(Lang.t("未来倒计时"));
            futureLabel.setTextColor(getColor(R.color.muted));
            futureLabel.setTextSize(13);
            futureLabel.setTypeface(Typeface.DEFAULT_BOLD);
            futureLabel.setPadding(0, dp(2), 0, dp(4));
            dayList.addView(futureLabel);
            for (int i = 0; i < selectedFuture.size(); i++) {
                View row = buildCalendarFutureEvent(selectedFuture.get(i), calendarSelectedDate);
                dayList.addView(row);
                final long delay = i * 24L;
                row.post(() -> { if (animateRows) Ui.fadeUp(row, delay); });
            }
        }
        for (int i = 0; i < records.size(); i++) {
            View row = buildCalendarRecord(db, records.get(i));
            dayList.addView(row);
            final long delay = (selectedFuture.size() + i) * 24L;
            row.post(() -> { if (animateRows) Ui.fadeUp(row, delay); });
        }
        Ui.bindPressAnimations(calendarView);
        Skin.applyAccentToView(this, calendarView);
        // The accent pass rewrites plain text colours, so apply the pressed-state
        // selectors after it has finished on this frame.
        calendarView.post(this::styleCalendarActions);
    }

    private void styleCalendarActions() {
        if (calendarView == null) return;
        Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        int radius = dp(14);
        android.graphics.drawable.GradientDrawable normal = new android.graphics.drawable.GradientDrawable();
        normal.setColor(p.accentSoft);
        normal.setCornerRadius(radius);
        android.graphics.drawable.GradientDrawable pressed = new android.graphics.drawable.GradientDrawable();
        pressed.setColor(p.accent);
        pressed.setCornerRadius(radius);
        android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed}, pressed);
        bg.addState(new int[]{}, normal);
        android.content.res.ColorStateList text = new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_pressed}, new int[]{}},
                new int[]{0xFFFFFFFF, p.accentDark});
        int[] ids = {R.id.cal_add_plan, R.id.cal_add_checkin, R.id.cal_add_future};
        for (int id : ids) {
            View v = calendarView.findViewById(id);
            if (v == null) continue;
            v.setBackground(bg.getConstantState() == null ? bg : bg.getConstantState().newDrawable());
            if (v instanceof TextView) ((TextView) v).setTextColor(text);
        }
    }

    private void openAddPlanForDate(String date) {
        String d = date == null ? Util.today() : date;
        if (d.compareTo(Util.today()) < 0) {
            toast(Lang.t("过去的日期不能新建计划。"));
            return;
        }
        Intent i = new Intent(MainActivity.this, AddPlanActivity.class);
        i.putExtra("date", d);
        startActivityForResult(i, 101);
    }

    private void openAddCheckinForDate(String date) {
        String d = date == null ? Util.today() : date;
        if (d.compareTo(Util.today()) < 0) {
            toast(Lang.t("过去的日期不能新建打卡。"));
            return;
        }
        Intent i = new Intent(MainActivity.this, AddCheckinActivity.class);
        i.putExtra("date", d);
        startActivityForResult(i, 102);
    }

    private void openAddFutureForDate(String date) {
        Intent i = new Intent(MainActivity.this, FutureEditActivity.class);
        i.putExtra("date", date == null ? Util.today() : date);
        startActivity(i);
    }

    private View buildCalendarFutureEvent(final Db.FutureEvent e, final String occurrenceDate) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(14), dp(11), dp(14), dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);

        TextView title = new TextView(this);
        title.setText(e.title);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getColor(R.color.ink));
        card.addView(title);

        TextView sub = new TextView(this);
        String subText = FutureCalc.categoryLabel(e.category)
                + " · " + FutureCalc.countdownText(occurrenceDate);
        if (e.time != null && !e.time.isEmpty()) subText += " " + e.time;
        String yearBadge = FutureCalc.yearBadge(e, occurrenceDate);
        if (!yearBadge.isEmpty()) subText += " · " + yearBadge;
        if (e.note != null && !e.note.trim().isEmpty()) subText += " · " + e.note;
        sub.setText(subText);
        sub.setTextColor(getColor(R.color.muted));
        sub.setTextSize(13);
        sub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(3);
        card.addView(sub, slp);

        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> {
            Intent i = new Intent(MainActivity.this, FutureEditActivity.class);
            i.putExtra("event_id", e.id);
            startActivity(i);
        });
        return card;
    }

    private void toggleCalendarExpanded() {
        calendarExpanded = !calendarExpanded;
        applyCalendarExpandedState(true);
    }

    private void applyCalendarExpandedState(boolean animate) {
        if (calendarGrid == null) return;
        cancelCalendarFoldAnim();
        int level = Anim.level(this);
        List<View> panels = new ArrayList<>(calendarWeekRows);
        if (calendarWeekFooter != null) panels.add(calendarWeekFooter);
        int count = panels.size();
        final View[] views = panels.toArray(new View[count]);
        final int[] startHeights = new int[count];
        final int[] targetHeights = new int[count];
        final boolean[] targets = new boolean[count];
        int gridWidth = calendarGrid.getWidth() - calendarGrid.getPaddingLeft()
                - calendarGrid.getPaddingRight();
        if (gridWidth <= 0) {
            gridWidth = getResources().getDisplayMetrics().widthPixels
                    - dp(40) - calendarGrid.getPaddingLeft() - calendarGrid.getPaddingRight();
        }
        for (int i = 0; i < count; i++) {
            View panel = views[i];
            boolean targetVisible = i < calendarWeekRows.size()
                    && (calendarExpanded || i == calendarSelectedRow);
            if (calendarWeekFooter != null && i == count - 1) targetVisible = !calendarExpanded;
            targets[i] = targetVisible;
            ViewGroup.LayoutParams lp = panel.getLayoutParams();
            if (panel.getVisibility() == View.VISIBLE) {
                startHeights[i] = lp.height >= 0 ? lp.height : Math.max(0, panel.getHeight());
            }
            targetHeights[i] = targetVisible ? measureCalendarPanelHeight(panel, gridWidth) : 0;
        }
        if (animate && level != Anim.OFF) {
            for (int i = 0; i < count; i++) {
                View panel = views[i];
                ViewGroup.LayoutParams lp = panel.getLayoutParams();
                lp.height = Math.max(0, startHeights[i]);
                panel.setVisibility(View.VISIBLE);
                panel.setAlpha(1f);
                panel.requestLayout();
            }
            final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(Anim.duration(this, 240));
            anim.setInterpolator(new DecelerateInterpolator(1.6f));
            anim.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                for (int i = 0; i < count; i++) {
                    ViewGroup.LayoutParams lp = views[i].getLayoutParams();
                    lp.height = Math.round(startHeights[i]
                            + (targetHeights[i] - startHeights[i]) * f);
                }
                calendarGrid.requestLayout();
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator a) {
                    if (calendarFoldAnim != a) return;
                    calendarFoldAnim = null;
                    for (int i = 0; i < count; i++) {
                        ViewGroup.LayoutParams lp = views[i].getLayoutParams();
                        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                        views[i].setAlpha(1f);
                        views[i].setVisibility(targets[i] ? View.VISIBLE : View.GONE);
                    }
                    calendarGrid.requestLayout();
                }
            });
            calendarFoldAnim = anim;
            anim.start();
        } else {
            for (int i = 0; i < count; i++) {
                ViewGroup.LayoutParams lp = views[i].getLayoutParams();
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                views[i].setAlpha(1f);
                views[i].setVisibility(targets[i] ? View.VISIBLE : View.GONE);
            }
            calendarGrid.requestLayout();
        }
        TextView label = (TextView) calendarView.findViewById(R.id.cal_toggle_label);
        if (label != null) {
            label.setText(Lang.t(calendarExpanded ? "收起整月" : "展开整月"));
        }
        ImageView arrow = (ImageView) calendarView.findViewById(R.id.cal_toggle_arrow);
        if (arrow != null) {
            arrow.animate().cancel();
            float rotation = calendarExpanded ? 180f : 0f;
            if (animate && level != Anim.OFF) {
                arrow.animate().rotation(rotation)
                        .setInterpolator(new DecelerateInterpolator(1.6f))
                        .setDuration(Anim.duration(this, 180)).start();
            } else {
                arrow.setRotation(rotation);
            }
        }
    }

    private int measureCalendarPanelHeight(View panel, int fallbackWidth) {
        int width = panel.getWidth();
        if (width <= 0) width = fallbackWidth;
        if (width <= 0) width = getResources().getDisplayMetrics().widthPixels;
        int widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        panel.measure(widthSpec, heightSpec);
        return Math.max(0, panel.getMeasuredHeight());
    }

    private void cancelCalendarFoldAnim() {
        if (calendarFoldAnim != null) {
            ValueAnimator running = calendarFoldAnim;
            calendarFoldAnim = null;
            running.cancel();
        }
    }

    private void refreshCalendarAnimated(int direction) {
        if (calendarGrid != null) {
            calendarGrid.animate().cancel();
        }
        refreshCalendar();
        if (calendarGrid == null) return;
        int level = Anim.level(this);
        calendarGrid.setAlpha(1f);
        calendarGrid.setTranslationX(0f);
        calendarGrid.setTranslationY(0f);
        calendarGrid.setScaleX(1f);
        calendarGrid.setScaleY(1f);
        if (level == Anim.OFF) return;
        // Date selection and month navigation fade in place; the grid keeps its
        // bounds so the surrounding cards never jump.
        calendarGrid.setAlpha(0f);
        calendarGrid.animate().alpha(1f)
                .setDuration(Anim.duration(this, 180)).start();
    }

    private void moveCalendarMonth(int delta) {
        Calendar c = Calendar.getInstance();
        c.set(calendarYear, calendarMonth, 1, 0, 0, 0);
        c.add(Calendar.MONTH, delta);
        calendarYear = c.get(Calendar.YEAR);
        calendarMonth = c.get(Calendar.MONTH);
        Calendar now = Calendar.getInstance();
        if (calendarYear == now.get(Calendar.YEAR)
                && calendarMonth == now.get(Calendar.MONTH)) {
            calendarSelectedDate = Util.today();
        } else {
            calendarSelectedDate = Util.formatDate(c);
        }
        refreshCalendarAnimated(delta);
    }

    private View buildCalendarRecord(Db db, final Db.Occurrence o) {
        boolean checkin = Util.TIME_CHECKIN.equals(o.timeType);
        boolean done = Util.STATUS_DONE.equals(o.status);
        Db.CheckinProof proof = checkin ? db.getCheckinProof(o.id) : null;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        card.setLayoutParams(lp);
        card.setLongClickable(true);
        card.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            confirmDeleteOccurrence(db, o, v);
            return true;
        });

        if (proof != null && proof.mediaUri != null && !proof.mediaUri.isEmpty()
                && "IMAGE".equals(proof.mediaType)) {
            Bitmap thumb = ProofMedia.loadImage(this, proof.mediaUri, 240);
            if (thumb != null) {
                ImageView image = new ImageView(this);
                LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(60), dp(60));
                il.rightMargin = dp(10);
                card.addView(image, il);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setImageBitmap(thumb);
            }
        } else if (proof != null && proof.mediaUri != null && !proof.mediaUri.isEmpty()
                && "VIDEO".equals(proof.mediaType)) {
            TextView video = new TextView(this);
            video.setText("▶");
            int videoAccent = Skin.getAccentColor(this);
            video.setTextColor(Skin.onAccentColor(videoAccent));
            video.setTextSize(22);
            video.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setCornerRadius(dp(12));
            bg.setColor(videoAccent);
            video.setBackground(bg);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(dp(58), dp(58));
            vl.rightMargin = dp(10);
            card.addView(video, vl);
        }

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = new TextView(this);
        title.setText(o.title);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(getColor(R.color.ink));
        info.addView(title);

        String status = Util.statusLabel(o.status, o.date, o.endMin, o.lockMode, o.timeType);
        String detail = Util.occurrenceTimeText(db, o)
                + " · " + db.categoryName(o.categoryId)
                + " · " + status
                + (checkin ? "" : " · " + Util.modeLabel(o.lockMode));
        TextView sub = new TextView(this);
        sub.setText(detail);
        sub.setTextSize(13);
        sub.setTextColor(getColor(R.color.muted));
        sub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = dp(3);
        info.addView(sub, sl);

        if (checkin) {
            TextView proofLine = new TextView(this);
            proofLine.setText(done
                    ? ProofMedia.summary(proof)
                    : Lang.t("点这里去打卡，并可添加文字、图片或视频证明"));
            proofLine.setTextSize(13);
            proofLine.setTextColor(getColor(done ? R.color.accent_dark : R.color.accent));
            proofLine.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pl.topMargin = dp(4);
            info.addView(proofLine, pl);
            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> {
                Intent i = new Intent(MainActivity.this, CheckinActivity.class);
                i.putExtra("occurrence_id", o.id);
                startActivity(i);
            });
        } else if (o.actualSeconds > 0) {
            TextView actual = new TextView(this);
            actual.setText(Lang.t("专注 ") + Util.formatDuration(o.actualSeconds));
            actual.setTextSize(13);
            actual.setTextColor(getColor(R.color.muted));
            LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            al.topMargin = dp(3);
            info.addView(actual, al);
        }
        if (!checkin) {
            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> {
                Intent i = new Intent(MainActivity.this, PlanDetailActivity.class);
                i.putExtra("occurrence_id", o.id);
                startActivity(i);
            });
        }
        return card;
    }

    // ------------------------------------------------------------------ Review

    private void refreshReview() {
        if (reviewView == null) return;
        TextView day = (TextView) reviewView.findViewById(R.id.review_day);
        TextView week = (TextView) reviewView.findViewById(R.id.review_week);
        TextView month = (TextView) reviewView.findViewById(R.id.review_month);
        day.setOnClickListener(v -> {
            reviewPeriod = "day";
            refreshReview();
        });
        week.setOnClickListener(v -> {
            reviewPeriod = "week";
            refreshReview();
        });
        month.setOnClickListener(v -> {
            reviewPeriod = "month";
            refreshReview();
        });
        boolean d = "day".equals(reviewPeriod);
        boolean w = "week".equals(reviewPeriod);
        boolean m = "month".equals(reviewPeriod);
        stylePeriod(day, d);
        stylePeriod(week, w);
        stylePeriod(month, m);

        Db db = Db.get(this);
        String today = Util.today();
        String from;
        String label;
        if (d) {
            from = today;
            label = Lang.t("今天");
        } else if (w) {
            from = Util.weekStart(today);
            label = Lang.t("本周");
        } else {
            from = Util.monthStart(today);
            label = Lang.t("本月");
        }
        List<Db.CategorySummary> rows = db.categorySummary(from, today, Util.nowMinutes());
        Db.Session activeSession = db.activeSession();
        Db.Occurrence activeOccurrence = activeSession == null ? null
                : db.getOccurrence(activeSession.occurrenceId);
        long liveSeconds = Util.liveSessionSeconds(activeSession, System.currentTimeMillis());
        if (activeOccurrence != null
                && activeOccurrence.date.compareTo(from) >= 0
                && activeOccurrence.date.compareTo(today) <= 0) {
            for (Db.CategorySummary s : rows) {
                if (s.categoryId == activeOccurrence.categoryId) {
                    s.lockedSeconds += liveSeconds;
                    break;
                }
            }
        }
        int total = 0, done = 0, planned = 0;
        long locked = 0;
        for (Db.CategorySummary s : rows) {
            total += s.total;
            done += s.done;
            planned += s.plannedMinutes;
            locked += s.lockedSeconds;
        }
        int rate = total > 0 ? Math.round(done * 100f / total) : 0;
        String sentence;
        if (total == 0) {
            sentence = label + Lang.t("还没有计划记录。");
        } else {
            sentence = label + Lang.t("完成了 ") + done + "/" + total + Lang.t(" 个计划，累计专注 ")
                    + Util.formatDuration(locked) + "。";
        }
        ((TextView) reviewView.findViewById(R.id.review_sentence)).setText(sentence);
        ((TextView) reviewView.findViewById(R.id.review_stats)).setText(
                Lang.t("截至现在  ·  完成率 ") + rate + Lang.t("%  ·  计划 ") + Util.formatDuration(planned * 60L)
                        + Lang.t("  ·  专注 ") + Util.formatDuration(locked));

        LinearLayout cats = (LinearLayout) reviewView.findViewById(R.id.review_categories);
        cats.removeAllViews();
        reviewView.findViewById(R.id.review_empty).setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        String[] donutLabels = new String[rows.size()];
        long[] donutValues = new long[rows.size()];
        int[] donutColors = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            Db.CategorySummary s = rows.get(i);
            donutLabels[i] = s.name;
            donutValues[i] = s.lockedSeconds;
            donutColors[i] = chartColors[i % chartColors.length];
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            card.setElevation(dp(2));
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(9);
            card.setLayoutParams(lp);

            LinearLayout titleRow = new LinearLayout(this);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(chartColors[i % chartColors.length]);
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(10), dp(10));
            dotLp.rightMargin = dp(8);
            titleRow.addView(dot, dotLp);

            TextView name = new TextView(this);
            int r = s.total > 0 ? Math.round(s.done * 100f / s.total) : 0;
            name.setText(s.name + "  " + s.done + "/" + s.total + " · " + r + "%");
            name.setTextSize(16);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setTextColor(getColor(R.color.ink));
            titleRow.addView(name);
            card.addView(titleRow);

            TextView detail = new TextView(this);
            detail.setText(Lang.t("计划 ") + Util.formatDuration(s.plannedMinutes * 60L)
                    + Lang.t(" · 专注 ") + Util.formatDuration(s.lockedSeconds));
            detail.setTextSize(13);
            detail.setTextColor(getColor(R.color.muted));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.topMargin = dp(4);
            card.addView(detail, dl);
            cats.addView(card);
            final long delay = cats.getChildCount() * 24L;
            card.post(() -> Ui.fadeUp(card, delay));
        }
        String from7 = Util.shiftDate(today, -6);
        HashMap<String, Long> daily = new HashMap<>();
        for (Db.DayTotal dayTotal : db.dailyLocked(from7, today)) {
            daily.put(dayTotal.date, dayTotal.lockedSeconds);
        }
        if (activeOccurrence != null
                && activeOccurrence.date.compareTo(from7) >= 0
                && activeOccurrence.date.compareTo(today) <= 0) {
            daily.put(activeOccurrence.date,
                    (daily.containsKey(activeOccurrence.date) ? daily.get(activeOccurrence.date) : 0L)
                            + liveSeconds);
        }
        String[] barLabels = new String[7];
        long[] barValues = new long[7];
        for (int i = 0; i < 7; i++) {
            String date = Util.shiftDate(from7, i);
            barLabels[i] = i == 6 ? Lang.t("今天") : Util.weekdayShort(date);
            barValues[i] = daily.containsKey(date) ? daily.get(date) : 0L;
        }
        FocusBarChartView barChart = (FocusBarChartView) reviewView.findViewById(R.id.review_bar_chart);
        barChart.setData(barLabels, barValues, chartColors, true);
        FocusDonutView donut = (FocusDonutView) reviewView.findViewById(R.id.review_donut);
        donut.setData(donutLabels, donutValues, donutColors, true);
        reviewView.findViewById(R.id.btn_history_batch).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, BatchDeleteActivity.class)));
        Ui.bindPressAnimations(reviewView);
    }

    private void stylePeriod(TextView tv, boolean selected) {
        tv.setBackgroundResource(selected ? R.drawable.bg_button_soft : R.drawable.bg_button_secondary);
        tv.setTextColor(getColor(selected ? R.color.accent_dark : R.color.ink));
    }

    // ------------------------------------------------------------------ Me

    private void showAnimationLevelChooser() {
        Anim.refreshSystem(this);
        String[] items = {
                Lang.t("关"), Lang.t("流畅"), Lang.t("标准"), Lang.t("优雅")
        };
        String description = Lang.t("关：关闭全部应用内动画\n"
                + "流畅：只保留基础淡入和点击反馈\n"
                + "标准：保留当前完整动画（默认）\n"
                + "优雅：增加错峰浮入、回弹和更明显的墨滴");
        if (Anim.systemAnimationsOff(this)) {
            description += "\n\n" + Lang.t("系统已关闭动画，当前会自动按“关”生效。");
        }
        AnimPreviewView preview = new AnimPreviewView(this);
        preview.setSelectedLevel(Anim.rawLevel(this));
        new AppDialog.Builder(this)
                .setTitle(Lang.t("动画等级"))
                .setMessage(description)
                .setView(preview)
                .setSingleChoiceItems(items, Anim.rawLevel(this), (d, which) -> {
                    Anim.setLevel(this, which);
                    refreshMe();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void refreshMe() {
        if (meView == null) return;
        boolean focusSettingsLocked = Util.isFocusSettingsLocked(this);
        focusSettingsLockedShown = focusSettingsLocked;
        View focusLockHint = meView.findViewById(R.id.focus_settings_lock_hint);
        if (focusLockHint != null) {
            focusLockHint.setVisibility(focusSettingsLocked ? View.VISIBLE : View.GONE);
        }
        bindGrowthCard();
        refreshGrowthUnreadBadge();
        TextView aboutVersion = meView.findViewById(R.id.about_version);
        if (aboutVersion != null) {
            aboutVersion.setText((Lang.isEnglish() ? "Shoujie" : "守界")
                    + " v" + Util.versionName(this));
        }
        refreshAutoBackupUi();
        collapseBackupDetails();
        View backupCenter = meView.findViewById(R.id.backup_center_card);
        if (backupCenter != null) backupCenter.setOnClickListener(v -> showBackupCenterDialog());
        ((TextView) meView.findViewById(R.id.btn_skin_summary)).setText(
                Lang.t(Skin.STYLE_TITLES[Skin.getStyle(this)]) + "  ·  " + Skin.bgTitle(this)
                        + "  ·  " + Lang.t(Skin.ACCENT_NAMES[Skin.getAccentIndex(this)]));
        TextView darkModeSummary = (TextView) meView.findViewById(R.id.dark_mode_summary);
        if (darkModeSummary != null) {
            darkModeSummary.setText(Lang.t("当前：") + Skin.darkModeLabel(this));
        }
        TextView animationSummary = (TextView) meView.findViewById(R.id.animation_level_summary);
        if (animationSummary != null) {
            animationSummary.setText(Lang.t("当前：") + Anim.summaryLabel(this));
        }
        TextView birthdaySummary = (TextView) meView.findViewById(R.id.birthday_summary);
        if (birthdaySummary != null) {
            if (Birthday.has(this)) {
                StringBuilder sb = new StringBuilder(String.format(Locale.US, "%02d/%02d",
                        Birthday.month(this), Birthday.day(this)));
                if (Birthday.year(this) > 0) sb.append(" · ").append(Birthday.year(this));
                birthdaySummary.setText(sb.toString());
            } else {
                birthdaySummary.setText(Lang.t("未设置"));
            }
        }
        TextView birthdayButton = (TextView) meView.findViewById(R.id.btn_birthday);
        if (birthdayButton != null) {
            birthdayButton.setText(Birthday.has(this) ? Lang.t("修改") : Lang.t("设置"));
        }
        meView.findViewById(R.id.btn_skin).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SkinActivity.class)));
        meView.findViewById(R.id.btn_dark_mode).setOnClickListener(v ->
                Ui.showDarkModeChooser(MainActivity.this));
        View animationButton = meView.findViewById(R.id.btn_animation_level);
        if (animationButton != null) {
            animationButton.setOnClickListener(v -> showAnimationLevelChooser());
        }
        meView.findViewById(R.id.btn_review).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ReviewActivity.class)));
        View yearBook = meView.findViewById(R.id.btn_yearbook);
        if (yearBook != null) {
            final int reviewYear = YearInReviewActivity.currentYear();
            yearBook.setVisibility(reviewYear > 0 ? View.VISIBLE : View.GONE);
            if (reviewYear > 0) {
                TextView eyebrow = (TextView) meView.findViewById(R.id.yearbook_eyebrow);
                if (eyebrow != null) {
                    eyebrow.setText(Lang.t("年度回顾 · ") + reviewYear);
                }
                yearBook.setOnClickListener(v -> {
                    Intent i = new Intent(MainActivity.this, YearInReviewActivity.class);
                    i.putExtra("year", reviewYear);
                    startActivity(i);
                });
            }
        }
        meView.findViewById(R.id.btn_history).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, BatchDeleteActivity.class)));
        meView.findViewById(R.id.btn_birthday).setOnClickListener(v ->
                showBirthdayDialog());
        Switch warmSplashSwitch = (Switch) meView.findViewById(R.id.switch_warm_splash);
        warmSplashSwitch.setOnCheckedChangeListener(null);
        warmSplashSwitch.setChecked(Util.isWarmSplashEnabled(this));
        warmSplashSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                Util.setWarmSplashEnabled(this, isChecked));
        boolean acc = Util.isAccessibilityEnabled(this);
        boolean overlay = Settings.canDrawOverlays(this);
        boolean notif = Util.notificationsEnabled(this);
        ((TextView) meView.findViewById(R.id.perm_accessibility_status)).setText(acc ? Lang.t("已开启") : Lang.t("未开启"));
        ((TextView) meView.findViewById(R.id.perm_overlay_status)).setText(overlay ? Lang.t("已授权") : Lang.t("未授权（可选）"));
        ((TextView) meView.findViewById(R.id.perm_notification_status)).setText(notif ? Lang.t("已允许") : Lang.t("未允许"));
        String state;
        if (acc && LockAccessibilityService.connected) {
            state = Lang.t("守护状态：无障碍服务已连接。锁机使用无障碍悬浮层；悬浮窗权限可选，建议授权，方便从锁机页面打开白名单应用。");
        } else if (acc) {
            state = Lang.t("守护状态：无障碍已开启，等待系统连接服务。可返回主页再看。");
        } else {
            state = Lang.t("守护状态：未开启。若系统提示“受限设置”，请到应用信息右上角允许受限设置后再开启无障碍。");
        }
        ((TextView) meView.findViewById(R.id.service_state)).setText(state);

        View selfCheckTools = meView.findViewById(R.id.btn_self_check_tools);
        if (selfCheckTools != null) {
            selfCheckTools.setOnClickListener(v ->
                    startActivity(new Intent(MainActivity.this, SetupWizardActivity.class)));
        }
        View legacySettings = meView.findViewById(R.id.me_legacy_settings);
        TextView legacyToggle = meView.findViewById(R.id.btn_me_settings_toggle);
        if (legacySettings != null && legacyToggle != null) {
            legacyToggle.setOnClickListener(v -> {
                meLegacyExpanded = !meLegacyExpanded;
                applyLegacySettingsExpanded(true);
            });
            applyLegacySettingsExpanded(false);
        }
        View focusPresets = meView.findViewById(R.id.btn_focus_presets);
        if (focusPresets != null) {
            focusPresets.setOnClickListener(v ->
                    startActivity(FocusPresetActivity.intent(MainActivity.this)));
        }
        View focusBoundaries = meView.findViewById(R.id.btn_focus_boundaries);
        if (focusBoundaries != null) {
            focusBoundaries.setOnClickListener(v ->
                    startActivity(new Intent(MainActivity.this, FocusRulesActivity.class)));
        }
        View shareReport = meView.findViewById(R.id.btn_share_report);
        if (shareReport != null) {
            shareReport.setOnClickListener(v ->
                    startActivity(new Intent(MainActivity.this, ShareCardActivity.class)));
        }
        View icsEntry = meView.findViewById(R.id.btn_ics);
        if (icsEntry != null) {
            icsEntry.setOnClickListener(v ->
                    startActivity(new Intent(MainActivity.this, IcsActivity.class)));
        }
        View selfCheck = meView.findViewById(R.id.btn_self_check);
        if (selfCheck != null) {
            selfCheck.setOnClickListener(v ->
                    startActivity(new Intent(MainActivity.this, SetupWizardActivity.class)));
        }
        meView.findViewById(R.id.btn_accessibility).setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        meView.findViewById(R.id.btn_overlay).setOnClickListener(v -> {
            Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        });
        meView.findViewById(R.id.btn_notification).setOnClickListener(v -> openNotificationSettings());
        meView.findViewById(R.id.btn_shizuku).setOnClickListener(v -> toggleShizukuAutoRestore());
        refreshShizukuRow();
        Switch systemAllowSwitch = (Switch) meView.findViewById(R.id.switch_system_auto_allow);
        systemAllowSwitch.setChecked(Util.isSystemComponentAutoAllowEnabled(this));
        systemAllowSwitch.setOnClickListener(v -> onSystemAutoAllowClicked(systemAllowSwitch));
        refreshSystemAutoAllowRow();
        Switch cooldownSwitch = (Switch) meView.findViewById(R.id.switch_cooldown);
        cooldownSwitch.setOnCheckedChangeListener(null);
        cooldownSwitch.setChecked(Util.isCooldownEnabled(this));
        final boolean[] revertingCooldown = {false};
        cooldownSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (revertingCooldown[0]) return;
            if (Util.isFocusSettingsLocked(this)) {
                revertingCooldown[0] = true;
                buttonView.setChecked(Util.isCooldownEnabled(this));
                revertingCooldown[0] = false;
                toast(Lang.t("锁机专注进行中，暂时不能修改专注设置。"));
                if (meView != null) refreshMe();
                return;
            }
            Util.setCooldownEnabled(this, isChecked);
        });
        cooldownSwitch.setEnabled(!focusSettingsLocked);
        cooldownSwitch.setAlpha(focusSettingsLocked ? 0.45f : 1f);
        final ArrayList<String> globalWhitelist = Util.csvToList(Util.getGlobalWhitelist(this));
        ((TextView) meView.findViewById(R.id.global_whitelist_summary)).setText(
                globalWhitelist.isEmpty() ? Lang.t("未设置") : Lang.t("已选 ") + globalWhitelist.size() + Lang.t(" 个"));
        View whitelistButton = meView.findViewById(R.id.btn_global_whitelist);
        whitelistButton.setEnabled(!focusSettingsLocked);
        whitelistButton.setAlpha(focusSettingsLocked ? 0.45f : 1f);
        whitelistButton.setOnClickListener(v -> {
            if (Util.isFocusSettingsLocked(this)) {
                toast(Lang.t("锁机专注进行中，暂时不能修改专注设置。"));
                if (meView != null) refreshMe();
                return;
            }
            Intent i = new Intent(MainActivity.this, AppPickerActivity.class);
            i.putStringArrayListExtra("selected", globalWhitelist);
            startActivityForResult(i, 303);
        });
        meView.findViewById(R.id.btn_sound_credits).setOnClickListener(v -> showSoundCredits());
        meView.findViewById(R.id.btn_image_credits).setOnClickListener(v -> showImageCredits());
        meView.findViewById(R.id.btn_shizuku_license).setOnClickListener(v -> showShizukuLicense());
        meView.findViewById(R.id.btn_guide).setOnClickListener(v -> openGuideManually());
        meView.findViewById(R.id.btn_changelog).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ChangelogActivity.class)));
        meView.findViewById(R.id.btn_check_update).setOnClickListener(v ->
                UpdateManager.checkManually(this));
        meView.findViewById(R.id.btn_backup_export).setOnClickListener(v -> chooseBackupExport());
        meView.findViewById(R.id.btn_backup_import).setOnClickListener(v -> chooseBackupImport());
        View encExport = meView.findViewById(R.id.btn_backup_export_enc);
        if (encExport != null) encExport.setOnClickListener(v -> chooseEncryptedBackupExport());
        View encImport = meView.findViewById(R.id.btn_backup_import_enc);
        if (encImport != null) encImport.setOnClickListener(v -> chooseEncryptedBackupImport());
        View autoNow = meView.findViewById(R.id.btn_auto_backup_now);
        if (autoNow != null) autoNow.setOnClickListener(v -> startAutoBackupNow());
        View autoRestore = meView.findViewById(R.id.btn_auto_backup_restore);
        if (autoRestore != null) autoRestore.setOnClickListener(v -> showAutoRestorePreview(false));
        View rollback = meView.findViewById(R.id.btn_rollback_import);
        if (rollback != null) rollback.setOnClickListener(v -> showAutoRestorePreview(true));
        View mergeBackup = meView.findViewById(R.id.btn_backup_merge);
        if (mergeBackup != null) mergeBackup.setOnClickListener(v -> chooseBackupMerge());
        View manageBackup = meView.findViewById(R.id.btn_auto_backup_manage);
        if (manageBackup != null) manageBackup.setOnClickListener(v -> showAutoBackupManager());
        TextView languageButton = (TextView) meView.findViewById(R.id.btn_language);
        languageButton.setText(Lang.isEnglish() ? "English" : Lang.t("简体中文"));
        languageButton.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_right, 0);
        languageButton.setCompoundDrawablePadding(dp(4));
        languageButton.setOnClickListener(v -> chooseLanguage());
        meView.findViewById(R.id.btn_categories).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, CategoriesActivity.class)));
        meView.findViewById(R.id.btn_batch_delete).setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, BatchDeleteActivity.class)));
        Ui.bindPressAnimations(meView);
        Skin.applyAccentToView(this, meView);
    }

    private void showBirthdayDialog() {
        BirthdayDialog.show(this, this::refreshMe);
    }

    private void refreshShizukuRow() {
        if (meView == null) return;
        View statusView = meView.findViewById(R.id.perm_shizuku_status);
        View actionView = meView.findViewById(R.id.btn_shizuku);
        if (!(statusView instanceof TextView) || !(actionView instanceof TextView)) return;
        TextView status = (TextView) statusView;
        TextView action = (TextView) actionView;
        if (!ShizukuAutoRestore.isSupported()) {
            status.setText(Lang.t("需要 Android 8.0 及以上"));
            action.setText(Lang.t("不可用"));
            action.setEnabled(false);
            return;
        }
        boolean on = ShizukuAutoRestore.isEnabled(this);
        String text;
        if (!on) {
            text = Lang.t("未开启（需运行 Shizuku）");
        } else if (!ShizukuAutoRestore.isBinderReady()) {
            text = Lang.t("已开启 · 未检测到 Shizuku");
        } else if (!ShizukuAutoRestore.isPermissionGranted()) {
            text = Lang.t("已开启 · 需要 Shizuku 授权");
        } else {
            text = Lang.t("已开启 · 打开守界时自动补回无障碍");
        }
        status.setText(text);
        action.setText(Lang.t(on ? "关闭" : "开启"));
        action.setEnabled(true);
    }

    private void refreshSystemAutoAllowRow() {
        if (meView == null) return;
        View summary = meView.findViewById(R.id.auto_allow_system_summary);
        if (!(summary instanceof TextView)) return;
        TextView text = (TextView) summary;
        boolean on = Util.isSystemComponentAutoAllowEnabled(this);
        text.setText(on ? Lang.t("无桌面入口的应用和系统界面/权限组件会自动放行")
                : Lang.t("已关闭：这些应用/组件可能被误拦截，需要手动加入白名单"));
        text.setTextColor(getColor(on ? R.color.muted : R.color.danger));
    }

    private void onSystemAutoAllowClicked(Switch sw) {
        if (sw.isChecked()) {
            Util.setSystemComponentAutoAllowEnabled(this, true);
            refreshSystemAutoAllowRow();
            return;
        }
        // 先恢复开关，用户确认后再真正关闭，避免误触。
        sw.setChecked(true);
        new AppDialog.Builder(this)
                .setTitle(Lang.t("关闭自动放行系统组件？"))
                .setMessage(Lang.t("关闭后，无桌面入口的应用和系统界面/权限组件可能被锁机误拦截，需要手动加入白名单。"))
                .setPositiveButton(Lang.t("仍要关闭"), (dialog, which) -> {
                    Util.setSystemComponentAutoAllowEnabled(this, false);
                    sw.setChecked(false);
                    refreshSystemAutoAllowRow();
                })
                .setNegativeButton(Lang.t("保持开启"), null)
                .show();
    }

    private void toggleShizukuAutoRestore() {
        if (!ShizukuAutoRestore.isSupported()) {
            toast(Lang.t("Shizuku 自动恢复需要 Android 8.0 及以上"));
            return;
        }
        if (ShizukuAutoRestore.isEnabled(this)) {
            ShizukuAutoRestore.setEnabled(this, false);
            refreshShizukuRow();
            toast(Lang.t("已关闭 Shizuku 自动恢复"));
            return;
        }
        if (!ShizukuAutoRestore.isBinderReady()) {
            toast(Lang.t("请先启动 Shizuku，再开启自动恢复"));
            return;
        }
        if (ShizukuAutoRestore.isPermissionGranted()) {
            ShizukuAutoRestore.setEnabled(this, true);
            refreshShizukuRow();
            toast(Lang.t("已开启 Shizuku 自动恢复"));
            ShizukuAutoRestore.maybeAutoRestore(true);
        } else if (!ShizukuAutoRestore.requestPermission()) {
            toast(Lang.t("请先启动 Shizuku，再开启自动恢复"));
        }
    }

    private void chooseLanguage() {
        int current = Lang.isEnglish() ? 1 : 0;
        new AppDialog.Builder(this)
                .setTitle(Lang.t("选择语言"))
                .setSingleChoiceItems(new String[]{Lang.t("简体中文"), "English"}, current,
                        (dialog, which) -> {
                            String code = which == 1 ? "en" : "zh";
                            dialog.dismiss();
                            if (!code.equals(Lang.getLanguage(this))) {
                                Lang.setLanguage(this, code);
                                if (getApplication() instanceof App) {
                                    ((App) getApplication()).createChannel();
                                }
                                LockManager.resyncAfterRestore(this);
                                skipSplashOnNextCreate = true;
                                new Handler(Looper.getMainLooper()).post(this::recreate);
                            }
                        })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void collapseBackupDetails() {
        hideAncestor(R.id.btn_backup_export, 2);
        hideAncestor(R.id.btn_auto_backup_now, 2);
        hideAncestor(R.id.btn_backup_export_enc, 2);
        hideSelf(R.id.btn_backup_merge);
        hideSelf(R.id.btn_auto_backup_manage);
    }

    private void hideAncestor(int id, int levels) {
        if (meView == null) return;
        View v = meView.findViewById(id);
        if (v == null) return;
        for (int i = 0; i < levels; i++) {
            if (!(v.getParent() instanceof View)) return;
            v = (View) v.getParent();
        }
        if (v != null) v.setVisibility(View.GONE);
    }

    private void hideSelf(int id) {
        if (meView == null) return;
        View v = meView.findViewById(id);
        if (v != null) v.setVisibility(View.GONE);
    }

    private void showBackupCenterDialog() {
        final Skin.Palette p = AppDialog.paletteFor(this);
        final AppDialog[] holder = new AppDialog[1];
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        TextView status = new TextView(this);
        status.setText(AutoBackup.summary(this));
        status.setTextSize(13f);
        status.setTextColor(p.muted);
        root.addView(status);
        TextView migrationNote = new TextView(this);
        migrationNote.setText(Lang.t("换机或卸载前，请先导出一份备份并保存到本机以外；卸载会清除应用内的自动备份。"));
        migrationNote.setTextSize(12f);
        migrationNote.setTextColor(p.accentText);
        migrationNote.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams migrationLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        migrationLp.topMargin = dp(6);
        root.addView(migrationNote, migrationLp);

        addBackupSection(root, Lang.t("数据备份"), p, 14);
        addBackupButtonRow(root,
                backupActionButton(Lang.t("导出备份"), R.id.btn_backup_export, true, p, holder),
                backupActionButton(Lang.t("导入备份"), R.id.btn_backup_import, false, p, holder));
        addBackupButtonRow(root,
                backupActionButton(Lang.t("加密导出"), R.id.btn_backup_export_enc, false, p, holder),
                backupActionButton(Lang.t("加密导入"), R.id.btn_backup_import_enc, false, p, holder));

        addBackupSection(root, Lang.t("自动备份"), p, 14);
        addBackupButtonRow(root,
                backupActionButton(Lang.t("立即备份"), R.id.btn_auto_backup_now, false, p, holder),
                backupActionButton(Lang.t("恢复最近备份"), R.id.btn_auto_backup_restore, false, p, holder));
        addBackupLinkRow(root,
                Lang.t("撤销上次导入"), R.id.btn_rollback_import,
                Lang.t("管理自动备份"), R.id.btn_auto_backup_manage, p, holder);

        addBackupSection(root, Lang.t("合并"), p, 14);
        TextView merge = backupActionButton(Lang.t("合并导入"), R.id.btn_backup_merge, false, p, holder);
        root.addView(merge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView privacy = new TextView(this);
        privacy.setText(Lang.t("数据与隐私：计划、打卡、专注记录和成长数据只保存在本机应用空间；自动备份保存在本机，手动或加密备份只写入你选择的位置。除手动检查、下载更新时访问 GitHub 外，守界不上传个人数据，也没有账号、广告或云同步。"));
        privacy.setTextSize(11.5f);
        privacy.setTextColor(p.muted);
        privacy.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams privacyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        privacyLp.topMargin = dp(14);
        root.addView(privacy, privacyLp);

        holder[0] = new AppDialog.Builder(this)
                .setTitle(Lang.t("备份中心"))
                .setView(root)
                .setNegativeButton(Lang.t("关闭"), null)
                .show();
    }

    private void addBackupSection(LinearLayout root, String label, Skin.Palette p, int topMarginDp) {
        TextView v = new TextView(this);
        v.setText(label);
        v.setTextSize(13f);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTextColor(p.muted);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMarginDp);
        lp.bottomMargin = dp(6);
        root.addView(v, lp);
    }

    private void addBackupButtonRow(LinearLayout root, View left, View right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        row.setLayoutParams(lp);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(left, l1);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        l2.leftMargin = dp(8);
        row.addView(right, l2);
        root.addView(row);
    }

    private TextView backupActionButton(String label, final int targetId, boolean primary,
                                        Skin.Palette p, final AppDialog[] holder) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMaxLines(1);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setMinHeight(dp(46));
        b.setPadding(dp(6), dp(9), dp(6), dp(9));
        b.setClickable(true);
        b.setFocusable(true);
        if (primary) {
            b.setBackground(Ui.roundRect(p.accent, dp(18), p.accent, 0));
            b.setTextColor(p.onAccent);
        } else {
            b.setBackground(Ui.roundRect(AppDialog.fieldFill(p), dp(18),
                    AppDialog.fieldBorder(p), dp(1)));
            b.setTextColor(p.accentDark);
        }
        b.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            performBackupAction(targetId);
        });
        b.post(() -> Ui.fitTextSize(b, 10.5f, 14f, b.getWidth()));
        return b;
    }

    private void addBackupLinkRow(LinearLayout root, String leftLabel, final int leftId,
                                  String rightLabel, final int rightId,
                                  Skin.Palette p, final AppDialog[] holder) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(2);
        row.setLayoutParams(lp);
        TextView left = backupLink(leftLabel, leftId, p, holder);
        TextView right = backupLink(rightLabel, rightId, p, holder);
        row.addView(left, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(right, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(row);
    }

    private TextView backupLink(String label, final int targetId,
                                Skin.Palette p, final AppDialog[] holder) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(44));
        b.setClickable(true);
        b.setFocusable(true);
        b.setTextColor(p.accentDark);
        b.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            performBackupAction(targetId);
        });
        return b;
    }

    private void performBackupAction(int id) {
        if (meView == null) return;
        View button = meView.findViewById(id);
        if (button != null) button.performClick();
    }

    private void refreshAutoBackupUi() {
        if (meView == null) return;
        TextView summary = meView.findViewById(R.id.auto_backup_summary);
        if (summary != null) summary.setText(AutoBackup.summary(this));
        TextView centerSummary = meView.findViewById(R.id.backup_center_summary);
        if (centerSummary != null) centerSummary.setText(AutoBackup.summary(this));
        View rollback = meView.findViewById(R.id.btn_rollback_import);
        if (rollback != null) {
            rollback.setVisibility(AutoBackup.latestRollback(this) != null
                    ? View.VISIBLE : View.GONE);
        }
    }

    private void startAutoBackupNow() {
        if (backupBusy) return;
        backupBusy = true;
        showBackupProgress(Lang.t("正在自动备份"), Lang.t("正在读取本机数据并保存自动备份，请稍候。"));
        AutoBackup.backupNow(this, (ok, message) -> {
            backupBusy = false;
            dismissBackupProgress();
            if (isFinishing() || isDestroyed()) return;
            refreshAutoBackupUi();
            showBackupMessage(ok ? Lang.t("备份完成") : Lang.t("备份失败"), message);
        });
    }

    private void showAutoBackupManager() {
        final java.util.List<File> files = AutoBackup.listAuto(this);
        java.util.ArrayList<String> items = new java.util.ArrayList<>();
        for (File f : files) items.add(f.getName() + "  ·  " + AutoBackup.readableSize(f.length()));
        final int listSize = items.size();
        items.add(Lang.t("自动备份：") + (AutoBackup.enabled(this) ? Lang.t("已开启") : Lang.t("已关闭")) + Lang.t("（点击切换）"));
        items.add(Lang.t("保留份数：") + AutoBackup.retention(this) + Lang.t("（点击切换）"));
        items.add(Lang.t("清理旧备份（只保留最新 1 份）"));
        new AppDialog.Builder(this)
                .setTitle(Lang.t("管理自动备份"))
                .setItems(items.toArray(new CharSequence[0]), (dialog, which) -> {
                    if (which < listSize) {
                        showAutoRestorePreviewFile(files.get(which), false);
                    } else if (which == listSize) {
                        AutoBackup.setEnabled(this, !AutoBackup.enabled(this));
                        refreshAutoBackupUi();
                        if (AutoBackup.enabled(this)) AutoBackup.maybeRun(this);
                        showAutoBackupManager();
                    } else if (which == listSize + 1) {
                        int[] steps = {3, 7, 14, 30};
                        int cur = AutoBackup.retention(this);
                        int next = steps[0];
                        for (int i = 0; i < steps.length; i++) {
                            if (steps[i] == cur) next = steps[(i + 1) % steps.length];
                        }
                        AutoBackup.setRetention(this, next);
                        refreshAutoBackupUi();
                        showAutoBackupManager();
                    } else {
                        new AppDialog.Builder(this)
                                .setTitle(Lang.t("清理旧备份"))
                                .setMessage(Lang.t("只保留最新一份自动备份和最新一份回退点，其余会被删除。是否继续？"))
                                .setPositiveButton(Lang.t("清理"), (d, w) -> {
                                    AutoBackup.cleanupOld(this);
                                    refreshAutoBackupUi();
                                    showAutoBackupManager();
                                })
                                .setNegativeButton(Lang.t("取消"), null)
                                .show();
                    }
                })
                .setNegativeButton(Lang.t("关闭"), null)
                .show();
    }

    private void showAutoRestorePreview(final boolean rollback) {
        final File file = rollback ? AutoBackup.latestRollback(this) : AutoBackup.latestAuto(this);
        if (file == null || !file.isFile()) {
            showBackupMessage(rollback ? Lang.t("撤销上次导入") : Lang.t("恢复自动备份"),
                    rollback ? Lang.t("还没有可撤销的导入记录。")
                            : Lang.t("还没有自动备份。每天首次打开会自动保存，保留最近 7 份。"));
            return;
        }
        showAutoRestorePreviewFile(file, rollback);
    }

    private void showAutoRestorePreviewFile(final File file, final boolean rollback) {
        if (backupBusy) return;
        if (file == null || !file.isFile()) {
            showBackupMessage(rollback ? Lang.t("撤销上次导入") : Lang.t("恢复自动备份"),
                    Lang.t("找不到备份文件。"));
            return;
        }
        backupBusy = true;
        showBackupProgress(Lang.t("正在读取备份"),
                Lang.t("正在校验自动备份并生成恢复预览，请稍候。"));
        new Thread(() -> {
            final String preview = BackupManager.previewFile(getApplicationContext(), file);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                backupBusy = false;
                dismissBackupProgress();
                AppDialog.Builder b = new AppDialog.Builder(MainActivity.this)
                        .setTitle(rollback ? Lang.t("撤销上次导入") : Lang.t("恢复自动备份"))
                        .setMessage(preview + "\n\n" + (rollback
                                ? Lang.t("将恢复到上次导入前的数据，当前数据会被覆盖。是否继续？")
                                : Lang.t("将用这份自动备份替换本机当前全部数据。是否继续？")))
                        .setCancelable(true)
                        .setNegativeButton(Lang.t("取消"), null);
                if (rollback) {
                    b.setPositiveButton(Lang.t("恢复"), (dialog, which) ->
                            startAutoRestore(file, true));
                } else {
                    b.setPositiveButton(Lang.t("恢复"), (dialog, which) ->
                            startAutoRestore(file, false));
                }
                b.show();
            });
        }, "shoujie-backup-preview").start();
    }

    private void startAutoRestore(final File file, final boolean rollback) {
        if (backupBusy) return;
        backupBusy = true;
        showBackupProgress(Lang.t("正在恢复自动备份"),
                rollback ? Lang.t("正在恢复到上次导入前的数据，请稍候。")
                        : Lang.t("正在校验自动备份并替换本机数据，请稍候。"));
        AutoBackup.restore(this, file, (ok, message) -> {
            backupBusy = false;
            dismissBackupProgress();
            if (isFinishing() || isDestroyed()) {
                if (ok) restartAfterImportFromBackground();
                return;
            }
            if (!ok) {
                showBackupMessage(Lang.t("恢复失败"), message);
                refreshAutoBackupUi();
                return;
            }
            refreshAutoBackupUi();
            new AppDialog.Builder(MainActivity.this)
                    .setTitle(rollback ? Lang.t("已撤销导入") : Lang.t("恢复完成"))
                    .setMessage(Lang.t("数据已恢复。点击“重新打开”后应用将重新载入新数据。"))
                    .setCancelable(false)
                    .setPositiveButton(Lang.t("重新打开"), (dialog, which) -> restartAfterImport())
                    .show();
        });
    }

    private void chooseBackupExport() {
        if (backupBusy) return;
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/zip");
            String name = "shoujie-backup-"
                    + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".zip";
            i.putExtra(Intent.EXTRA_TITLE, name);
            startActivityForResult(i, REQUEST_BACKUP_EXPORT);
        } catch (Exception e) {
            showBackupMessage(Lang.t("导出失败"), Lang.t("系统没有可用的文件保存位置。"));
        }
    }

    private void chooseBackupMerge() {
        if (backupBusy) return;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "application/zip", "application/octet-stream", "application/x-zip-compressed"});
            startActivityForResult(i, REQUEST_BACKUP_MERGE);
        } catch (Exception e) {
            showBackupMessage(Lang.t("导入失败"), Lang.t("系统没有可用的文件选择器。"));
        }
    }

    private void confirmBackupMerge(final Uri uri) {
        if (backupBusy) return;
        backupBusy = true;
        showBackupProgress(Lang.t("正在读取备份"),
                Lang.t("正在校验备份并生成合并预览，请稍候。"));
        new Thread(() -> {
            final String preview = BackupManager.previewUri(getApplicationContext(), uri);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                backupBusy = false;
                dismissBackupProgress();
                new AppDialog.Builder(MainActivity.this)
                        .setTitle(Lang.t("合并导入"))
                        .setMessage(preview + "\n\n" + Lang.t("合并会保留本机当前设置，追加备份中本机没有的分类、历史计划/打卡、未来事项和成长记录；重复项沿用本机，证明附件会尽量合并。是否继续？"))
                        .setCancelable(true)
                        .setItems(new CharSequence[]{
                                Lang.t("保留本机（跳过重复项）"),
                                Lang.t("重复项也追加（可能重复）")
                        }, (dialog, which) -> startBackupMerge(uri, which == 0))
                        .setNegativeButton(Lang.t("取消"), null)
                        .show();
            });
        }, "shoujie-merge-preview").start();
    }

    private void startBackupMerge(final Uri uri, final boolean skipDuplicates) {
        if (backupBusy) return;
        backupBusy = true;
        showBackupProgress(Lang.t("正在合并导入"), Lang.t("正在校验备份并把记录追加到本机，请稍候。"));
        BackupManager.merge(this, uri, skipDuplicates, (ok, message) -> {
            backupBusy = false;
            dismissBackupProgress();
            if (isFinishing() || isDestroyed()) {
                if (ok) restartAfterImportFromBackground();
                return;
            }
            if (!ok) {
                showBackupMessage(Lang.t("合并导入失败"), message);
                return;
            }
            new AppDialog.Builder(MainActivity.this)
                    .setTitle(Lang.t("合并完成"))
                    .setMessage(Lang.t("备份中的记录已追加。点击“重新打开”后应用将重新载入新数据。"))
                    .setCancelable(false)
                    .setPositiveButton(Lang.t("重新打开"), (dialog, which) -> restartAfterImport())
                    .show();
        });
    }

    private void chooseBackupImport() {
        if (backupBusy) return;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "application/zip", "application/octet-stream", "application/x-zip-compressed"});
            startActivityForResult(i, REQUEST_BACKUP_IMPORT);
        } catch (Exception e) {
            showBackupMessage(Lang.t("导入失败"), Lang.t("系统没有可用的文件选择器。"));
        }
    }

    private void chooseEncryptedBackupExport() {
        if (backupBusy) return;
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/octet-stream");
            String name = "shoujie-secure-"
                    + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".sjb";
            i.putExtra(Intent.EXTRA_TITLE, name);
            startActivityForResult(i, REQUEST_BACKUP_EXPORT_ENC);
        } catch (Exception e) {
            showBackupMessage(Lang.t("导出失败"), Lang.t("系统没有可用的文件保存位置。"));
        }
    }

    private void chooseEncryptedBackupImport() {
        if (backupBusy) return;
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQUEST_BACKUP_IMPORT_ENC);
        } catch (Exception e) {
            showBackupMessage(Lang.t("导入失败"), Lang.t("系统没有可用的文件选择器。"));
        }
    }

    private EditText backupPasswordField(boolean confirm) {
        EditText e = new EditText(this);
        e.setHint(Lang.t(confirm ? "再次输入密码" : "输入备份密码"));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setSingleLine(true);
        e.setTextSize(15);
        int p = Util.dp(this, 10);
        e.setPadding(p, p, p, p);
        e.setBackgroundResource(R.drawable.bg_input);
        return e;
    }

    private void promptEncryptedExport(Uri uri) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Util.dp(this, 4);
        box.setPadding(p, p, p, p);
        EditText first = backupPasswordField(false);
        EditText second = backupPasswordField(true);
        box.addView(first, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Util.dp(this, 8);
        box.addView(second, lp);
        new AppDialog.Builder(this)
                .setTitle(Lang.t("设置备份密码"))
                .setMessage(Lang.t("密码不会上传或保存在应用里。忘记密码将无法恢复这份加密备份。"))
                .setView(box)
                .setPositiveButton(Lang.t("加密导出"), (d, which) -> {
                    String a = first.getText().toString();
                    String b = second.getText().toString();
                    if (a.isEmpty()) {
                        toast(Lang.t("密码不能为空"));
                        return;
                    }
                    if (!a.equals(b)) {
                        toast(Lang.t("两次输入的密码不一致"));
                        return;
                    }
                    d.dismiss();
                    startEncryptedBackupExport(uri, a);
                }, false)
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void promptEncryptedImport(Uri uri) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Util.dp(this, 4);
        box.setPadding(p, p, p, p);
        EditText first = backupPasswordField(false);
        box.addView(first, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AppDialog.Builder(this)
                .setTitle(Lang.t("输入备份密码"))
                .setMessage(Lang.t("请输入导出这份加密备份时设置的密码。"))
                .setView(box)
                .setPositiveButton(Lang.t("继续"), (d, which) -> {
                    String a = first.getText().toString();
                    if (a.isEmpty()) {
                        toast(Lang.t("密码不能为空"));
                        return;
                    }
                    d.dismiss();
                    confirmEncryptedBackupImport(uri, a);
                }, false)
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void confirmEncryptedBackupImport(Uri uri, String password) {
        new AppDialog.Builder(this)
                .setTitle(Lang.t("导入加密备份"))
                .setMessage(Lang.t("导入会覆盖本机当前全部数据，包括计划、打卡、专注记录、设置、自定义背景和证明附件。是否继续？"))
                .setPositiveButton(Lang.t("导入"), (dialog, which) -> startEncryptedBackupImport(uri, password))
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void startEncryptedBackupExport(Uri uri, String password) {
        if (backupBusy) return;
        backupBusy = true;
        showBackupProgress(Lang.t("正在加密导出"), Lang.t("正在读取本机数据并写入加密备份文件，请稍候。"));
        BackupManager.exportEncrypted(this, uri, password, (ok, message) -> {
            backupBusy = false;
            dismissBackupProgress();
            if (isFinishing() || isDestroyed()) return;
            if (ok) showBackupMessage(Lang.t("导出完成"), message);
            else showBackupMessage(Lang.t("导出失败"), message);
        });
    }

    private void startEncryptedBackupImport(Uri uri, String password) {
        if (backupBusy) return;
        backupBusy = true;
        showBackupProgress(Lang.t("正在导入加密备份"), Lang.t("正在解密、校验备份并替换本机数据，请稍候。"));
        BackupManager.restoreEncrypted(this, uri, password, (ok, message) -> {
            backupBusy = false;
            dismissBackupProgress();
            if (isFinishing() || isDestroyed()) {
                if (ok) restartAfterImportFromBackground();
                return;
            }
            if (!ok) {
                showBackupMessage(Lang.t("导入失败"), message + Lang.t("\n当前数据保持不变。"));
                return;
            }
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("导入完成"))
                    .setMessage(Lang.t("数据已恢复。点击“重新打开”后应用将重新载入新数据。"))
                    .setCancelable(false)
                    .setPositiveButton(Lang.t("重新打开"), (dialog, which) -> restartAfterImport())
                    .show();
        });
    }

    private void confirmBackupImport(Uri uri) {
        if (backupBusy) return;
        new AppDialog.Builder(this)
                .setTitle(Lang.t("导入备份"))
                .setMessage(Lang.t("导入会覆盖本机当前全部数据，包括计划、打卡、专注记录、设置、自定义背景和证明附件。是否继续？"))
                .setCancelable(true)
                .setPositiveButton(Lang.t("导入"), (dialog, which) -> startBackupImport(uri))
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void startBackupExport(Uri uri) {
        if (backupBusy) return;
        backupBusy = true;
        showBackupProgress(Lang.t("正在导出备份"), Lang.t("正在读取本机数据并写入备份文件，请稍候。"));
        BackupManager.export(this, uri, (ok, message) -> {
            backupBusy = false;
            dismissBackupProgress();
            if (isFinishing() || isDestroyed()) return;
            if (ok) showBackupMessage(Lang.t("导出完成"), message);
            else showBackupMessage(Lang.t("导出失败"), message);
        });
    }

    private void startBackupImport(Uri uri) {
        if (backupBusy) return;
        backupBusy = true;
        showBackupProgress(Lang.t("正在导入备份"), Lang.t("正在校验备份并替换本机数据，请稍候。"));
        BackupManager.restore(this, uri, (ok, message) -> {
            backupBusy = false;
            dismissBackupProgress();
            if (isFinishing() || isDestroyed()) {
                if (ok) restartAfterImportFromBackground();
                return;
            }
            if (!ok) {
                showBackupMessage(Lang.t("导入失败"), message + Lang.t("\n当前数据保持不变。"));
                return;
            }
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("导入完成"))
                    .setMessage(Lang.t("数据已恢复。点击“重新打开”后应用将重新载入新数据。"))
                    .setCancelable(false)
                    .setPositiveButton(Lang.t("重新打开"), (dialog, which) -> restartAfterImport())
                    .show();
        });
    }

    private void restartAfterImport() {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    private void restartAfterImportFromBackground() {
        try {
            Intent i = new Intent(getApplicationContext(), MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            getApplicationContext().startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private void showBackupProgress(String title, String message) {
        dismissBackupProgress();
        backupDialog = new AppDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setCancelable(false)
                .create();
        backupDialog.show();
    }

    private void dismissBackupProgress() {
        if (backupDialog != null) {
            try {
                if (backupDialog.isShowing()) backupDialog.dismiss();
            } catch (Exception ignored) {
            }
            backupDialog = null;
        }
    }

    private void showBackupMessage(String title, String message) {
        new AppDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(Lang.t("知道了"), null)
                .show();
    }

    private void showImageCredits() {
        new AppDialog.Builder(this)
                .setTitle(Lang.t("背景图片来源与许可"))
                .setMessage(Lang.t("前四张预设自然背景来自 Unsplash，采用 Unsplash License：\n")
                        + "https://unsplash.com/license\n\n"
                        + Lang.t("清岚 · 湖光\nhttps://images.unsplash.com/photo-1501785888041-af3ef285b470\n\n")
                        + Lang.t("暮林 · 森林\nhttps://images.unsplash.com/photo-1441974231531-c6227db76b6e\n\n")
                        + Lang.t("暖沙 · 旷野\nhttps://images.unsplash.com/photo-1509316785289-025f5b846b35\n\n")
                        + Lang.t("海盐 · 海岸\nhttps://images.unsplash.com/photo-1505118380757-91f5f5632de0\n\n")
                        + Lang.t("后四张来自 Wikimedia Commons，采用 CC0 1.0 / 公有领域：\n\n")
                        + Lang.t("星河 · 星夜（Austin Johnson）\nhttps://commons.wikimedia.org/wiki/File:Looking_to_the_stars_(Unsplash).jpg\n\n")
                        + Lang.t("竹影 · 青翠（Daderot）\nhttps://commons.wikimedia.org/wiki/File:Sagano,_Kyoto_-_DSC06104.JPG\n\n")
                        + Lang.t("雪岭 · 霞光（amandhakal）\nhttps://commons.wikimedia.org/wiki/File:Mountain_High_(Unsplash).jpg\n\n")
                        + Lang.t("花汀 · 薰紫（riceball）\nhttps://commons.wikimedia.org/wiki/File:Purple_lavender_field_(Unsplash).jpg\n\n")
                        + Lang.t("你从相册导入的背景只保存在本机。"))
                .setPositiveButton(Lang.t("知道了"), null)
                .show();
    }

    private void showShizukuLicense() {
        String license;
        try (java.io.InputStream in = getAssets().open("shizuku-license.txt")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            license = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            license = "Shizuku API (MIT License)\nCopyright (c) 2021 RikkaW\nhttps://github.com/RikkaApps/Shizuku-API";
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("Shizuku API 许可"))
                .setMessage(license)
                .setPositiveButton(Lang.t("知道了"), null)
                .show();
    }

    private void showSoundCredits() {
        new AppDialog.Builder(this)
                .setTitle(Lang.t("声音来源与许可"))
                .setMessage(Lang.t("雨声：\"Rain against the window\" by cori，Public Domain，Wikimedia Commons\n")
                        + "https://commons.wikimedia.org/wiki/File:Rain_against_the_window.ogg\n\n"
                        + Lang.t("森林：\"Birds in the Slovenian Forest - Raw\" by GammaGool，CC0 1.0，Freesound\n")
                        + "https://freesound.org/s/850504/\n\n"
                        + Lang.t("咖啡馆：\"People talking at cafe ambience\" by priesjensen，CC0 1.0，Freesound\n")
                        + "https://freesound.org/s/482990/\n\n"
                        + Lang.t("海浪：\"Calm ocean waves\" by SamsterBirdies，CC0 1.0，Freesound\n")
                        + "https://freesound.org/s/578524/\n\n"
                        + Lang.t("篝火：\"Fireplace\" by myLoop，CC0 1.0，Freesound\n")
                        + "https://freesound.org/s/852107/\n\n"
                        + Lang.t("风：\"Isar Wind Pullach\" by myLoop，CC0 1.0，Freesound\n")
                        + "https://freesound.org/s/851328/\n\n"
                        + Lang.t("远雷：\"Distant Thunder Jesolo\" by myLoop，CC0 1.0，Freesound\n")
                        + "https://freesound.org/s/856815/\n\n"
                        + Lang.t("溪流：\"Ammer near Ammersee\" by myLoop，CC0 1.0，Freesound\n")
                        + "https://freesound.org/s/848970/\n\n"
                        + Lang.t("八段声音均来自真实录音，已剪辑为 60 秒循环并做响度归一化。"))
                .setPositiveButton(Lang.t("知道了"), null)
                .show();
    }

    private void openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 202);
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (meView != null) refreshMe();
        refreshCurrentTab();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == 101 || requestCode == 102) && resultCode == RESULT_OK) {
            refreshCurrentTab();
        } else if (requestCode == 103 && resultCode == RESULT_OK && data != null
                && data.getBooleanExtra("just_completed", false)) {
            final long occId = data.getLongExtra("occurrence_id", -1L);
            refreshCurrentTab();
            if (occId > 0) {
                showMainUndo(Lang.t("已完成打卡 · 10 秒内可撤销"),
                        () -> Db.get(this).undoCompletion(occId, Util.TIME_CHECKIN));
            }
        } else if (requestCode == 303 && resultCode == RESULT_OK && data != null) {
            if (Util.isFocusSettingsLocked(this)) {
                toast(Lang.t("锁机专注进行中，暂时不能修改专注设置。"));
            } else {
                ArrayList<String> selected = data.getStringArrayListExtra("selected");
                if (selected != null) Util.setGlobalWhitelist(this, TextUtils.join(",", selected));
            }
            if (meView != null) refreshMe();
        } else if (requestCode == REQUEST_BACKUP_EXPORT && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            startBackupExport(data.getData());
        } else if (requestCode == REQUEST_BACKUP_IMPORT && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            confirmBackupImport(data.getData());
        } else if (requestCode == REQUEST_BACKUP_EXPORT_ENC && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            promptEncryptedExport(data.getData());
        } else if (requestCode == REQUEST_BACKUP_IMPORT_ENC && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            promptEncryptedImport(data.getData());
        } else if (requestCode == REQUEST_BACKUP_MERGE && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            confirmBackupMerge(data.getData());
        }
    }

    private TextView cardMoreButton(final Runnable action) {
        TextView b = smallButton("⋯", R.drawable.bg_button_soft, R.color.accent_dark);
        b.setTextSize(17);
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        b.setMinWidth(dp(44));
        b.setMinHeight(dp(44));
        b.setContentDescription(Lang.t("更多操作"));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private TextView tagView(String label) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(11.5f);
        t.setTextColor(getColor(R.color.accent_dark));
        t.setBackgroundResource(R.drawable.bg_pill);
        t.setPadding(dp(7), dp(2), dp(7), dp(2));
        return t;
    }

    private TextView smallButton(String text, int bg, int color) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13);
        b.setTextColor(getColor(color));
        b.setBackgroundResource(bg);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(9), dp(12), dp(9));
        b.setMinHeight(dp(40));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
