package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.widget.TextView;

public class CountdownActivity extends ShoujieActivity {
    public static final String EXTRA_FLUID_REVEAL = "fluid_reveal";
    private TextView labelView;
    private TextView titleView;
    private TextView remainingView;
    private TextView hintView;
    private TextView soundButton;
    private TextView whitelistButton;
    private TextView exitButton;
    private TextView awayButton;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean finishing = false;
    private boolean resumed = false;
    private long occurrenceId = -1;
    private long lastSessionId = -1L;
    private long handledEndSessionId = -1L;
    private String promptedPomodoroKey = "";
    private boolean endNoteOpen = false;
    private FluidRevealFrame transitionFrame;
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            LockManager.tickActive(CountdownActivity.this);
            Db db = Db.get(CountdownActivity.this);
            Db.Session s = db.activeSession();
            long now = System.currentTimeMillis();
            if (s == null) {
                try {
                    PomodoroManager.reconcile(CountdownActivity.this);
                } catch (Exception ignored) {
                }
                PomodoroManager.State pst = PomodoroManager.state(CountdownActivity.this);
                boolean breakRunning = PomodoroManager.PHASE_SHORT_BREAK.equals(pst.phase)
                        || PomodoroManager.PHASE_LONG_BREAK.equals(pst.phase);
                boolean waiting = PomodoroManager.PHASE_BREAK_READY.equals(pst.phase)
                        || PomodoroManager.PHASE_FOCUS_READY.equals(pst.phase);
                if (breakRunning) {
                    finishing = false;
                    renderBreak(pst, now);
                    handler.postDelayed(this, 500);
                    return;
                }
                if (waiting) {
                    finishing = false;
                    renderWaiting(pst);
                    String key = pst.phase + ":" + pst.updatedAt;
                    if (!key.equals(promptedPomodoroKey) && !endNoteOpen) {
                        boolean shown = FocusFlowDialogs.showPomodoroOfferIfNeeded(
                                CountdownActivity.this, true,
                                CountdownActivity.this::onPomodoroPromptChanged);
                        if (shown) {
                            promptedPomodoroKey = key;
                            if (pst.lastSessionId > 0L) {
                                handledEndSessionId = pst.lastSessionId;
                            }
                        }
                    }
                    handler.postDelayed(this, 500);
                    return;
                }
                if (!finishing) {
                    finishing = true;
                    Db.Session ended = lastSessionId > 0L ? db.session(lastSessionId) : null;
                    boolean natural = ended != null && "ENDED".equals(ended.status)
                            && ended.endReason != null
                            && ended.endReason.contains("按计划结束");
                    if (natural && lastSessionId != handledEndSessionId) {
                        handledEndSessionId = lastSessionId;
                        titleView.setText(Lang.t("完成"));
                        remainingView.setText("00:00");
                        hintView.setText(Lang.t("这次专注完成了。"));
                        endNoteOpen = true;
                        FocusFlowDialogs.showNaturalEndNote(CountdownActivity.this,
                                lastSessionId, ended.title, ended.accumulated / 1000L, () -> {
                                    endNoteOpen = false;
                                    finishAfterEnd();
                                });
                    } else {
                        finish();
                    }
                }
                return;
            }
            finishing = false;
            lastSessionId = s.id;
            occurrenceId = s.occurrenceId;
            boolean openEnded = Util.isOpenEnded(s);
            boolean away = LockManager.STATUS_AWAY.equals(s.status);
            boolean paused = "PAUSED".equals(s.status);
            String badge = PomodoroManager.focusBadge(CountdownActivity.this, s);
            labelView.setText(away ? Lang.t("已暂离")
                    : (paused ? Lang.t("已暂停")
                    : (openEnded ? Lang.t("正计时")
                    : (badge.isEmpty() ? Lang.t("专注倒计时") : badge))));
            exitButton.setText(away ? Lang.t("结束") : (openEnded ? Lang.t("结束正计时") : Lang.t("退出")));
            titleView.setText(s.title);
            if (away || paused) {
                remainingView.setText(openEnded
                        ? Util.formatElapsed(s, now)
                        : Util.formatRemaining(s.plannedEnd - s.segmentStart));
            } else {
                remainingView.setText(openEnded
                        ? Util.formatElapsed(s, now)
                        : Util.formatRemaining(s.plannedEnd - now));
            }
            if (away) {
                hintView.setText(Lang.t("已暂离：锁机已解除，暂离时间不限；点“继续专注”恢复。"));
            } else if (paused) {
                hintView.setText(Lang.t("已暂停；点“继续专注”恢复计时和锁机。"));
            } else if (!badge.isEmpty()) {
                hintView.setText(Lang.t("番茄钟专注中 · 到点会询问是否休息/下一轮"));
            } else {
                hintView.setText(openEnded
                        ? Lang.t("正计时进行中 · 随时可以结束，白噪音会继续播放")
                        : Lang.t("到点自动结束 · 白噪音会继续播放"));
            }
            renderAwayButton(s, away);
            renderSoundButton();
            if (whitelistButton != null) {
                boolean locked = !away && !paused && !Util.MODE_LIGHT.equals(s.lockMode);
                whitelistButton.setVisibility(locked ? View.VISIBLE : View.GONE);
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_countdown);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        Ui.enterImmersive(this);
        installFluidFrame();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        labelView = (TextView) findViewById(R.id.countdown_label);
        titleView = (TextView) findViewById(R.id.countdown_title);
        remainingView = (TextView) findViewById(R.id.countdown_remaining);
        hintView = (TextView) findViewById(R.id.countdown_hint);
        soundButton = (TextView) findViewById(R.id.countdown_sound);
        whitelistButton = (TextView) findViewById(R.id.countdown_whitelist);
        exitButton = (TextView) findViewById(R.id.countdown_exit);
        awayButton = (TextView) findViewById(R.id.countdown_away);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        soundButton.setOnClickListener(v -> Ui.showSoundChooser(this, this::renderSoundButton));
        awayButton.setOnClickListener(v -> onAwayClicked());
        if (whitelistButton != null) {
            whitelistButton.setOnClickListener(v -> Ui.showWhitelistLauncher(this));
            whitelistButton.setVisibility(View.GONE);
        }
        findViewById(R.id.countdown_home).setOnClickListener(v -> returnToHome());
        findViewById(R.id.countdown_exit).setOnClickListener(v -> onExitClicked());
        TextView switchButton = (TextView) findViewById(R.id.countdown_switch);
        if (switchButton != null) {
            switchButton.setOnClickListener(v ->
                    FocusFlowDialogs.startSwitchFlow(this, this::onSwitchDone));
        }
        PomodoroManager.reconcile(this);
        PomodoroManager.State initState = PomodoroManager.state(this);
        boolean hasPomodoroScreen = PomodoroManager.PHASE_SHORT_BREAK.equals(initState.phase)
                || PomodoroManager.PHASE_LONG_BREAK.equals(initState.phase)
                || PomodoroManager.PHASE_BREAK_READY.equals(initState.phase)
                || PomodoroManager.PHASE_FOCUS_READY.equals(initState.phase);
        if (Db.get(this).activeSession() == null && !hasPomodoroScreen) {
            TransitionSnapshot.clear();
            finish();
            return;
        }
        renderSoundButton();
        maybePrepareTransition(getIntent());
    }

    private void installFluidFrame() {
        ViewGroup activityContent = (ViewGroup) findViewById(android.R.id.content);
        if (activityContent == null || activityContent.getChildCount() == 0) return;
        View original = activityContent.getChildAt(0);
        activityContent.removeViewAt(0);
        transitionFrame = new FluidRevealFrame(this);
        transitionFrame.setBackground(Skin.secondaryWindowDrawable(this));
        transitionFrame.addView(original, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        activityContent.addView(transitionFrame, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private boolean maybePrepareTransition(Intent intent) {
        if (intent == null || !intent.getBooleanExtra(EXTRA_FLUID_REVEAL, false)) return false;
        intent.removeExtra(EXTRA_FLUID_REVEAL);
        Bitmap previous = TransitionSnapshot.consume();
        if (previous == null || transitionFrame == null) {
            if (previous != null && !previous.isRecycled()) previous.recycle();
            return false;
        }
        transitionFrame.prepareReveal(previous, Skin.fluidInkColor(this));
        return true;
    }

    /** 兜底：某些机型复用单实例页面时未必立刻送达 onNewIntent，但快照仍待用。 */
    private void maybeStartPendingSnapshot() {
        if (transitionFrame == null || transitionFrame.isRevealing()) return;
        Bitmap previous = TransitionSnapshot.consume();
        if (previous == null) return;
        transitionFrame.prepareReveal(previous, Skin.fluidInkColor(this));
        transitionFrame.startReveal();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        boolean prepared = maybePrepareTransition(intent);
        if (prepared && resumed && transitionFrame != null) transitionFrame.startReveal();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        LockOverlay.hide();
        Ui.enterImmersive(this);
        LockManager.clearPendingEndChoiceIfStillActive(this);
        try {
            PomodoroManager.reconcile(this);
        } catch (Exception ignored) {
        }
        if (!endNoteOpen) finishing = false;
        handler.post(ticker);
        if (transitionFrame != null && transitionFrame.isPrepared()) {
            transitionFrame.startReveal();
        } else {
            maybeStartPendingSnapshot();
        }
    }

    @Override
    protected void onPause() {
        resumed = false;
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        resumed = false;
        handler.removeCallbacksAndMessages(null);
        if (transitionFrame != null) {
            transitionFrame.cancelReveal();
            transitionFrame = null;
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Keep the countdown deliberately minimal: use the exit or return-home button.
    }

    /** 回到主页继续专注，不结束或暂停当前计时。 */
    private void returnToHome() {
        boolean reveal = false;
        try {
            View root = ScreenSnapshot.firstChild(this);
            if (root != null) {
                Bitmap snap = ScreenSnapshot.captureWindow(this, root, Skin.secondaryWindowDrawable(this));
                if (snap != null) {
                    TransitionSnapshot.store(snap);
                    reveal = true;
                }
            }
        } catch (Exception ignored) {
        }
        Intent i = new Intent(this, MainActivity.class);
        i.putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_HOME);
        if (reveal) i.putExtra(MainActivity.EXTRA_FLUID_RETURN, true);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(i);
        finish();
        overridePendingTransition(0, 0);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            Ui.enterImmersive(this);
            maybeStartPendingSnapshot();
        }
    }

    private void renderAwayButton(Db.Session s, boolean away) {
        if (awayButton == null) return;
        boolean paused = s != null && "PAUSED".equals(s.status);
        if (away || paused) {
            awayButton.setVisibility(View.VISIBLE);
            awayButton.setText(Lang.t("继续专注"));
            awayButton.setBackgroundResource(R.drawable.bg_button_primary);
            awayButton.setTextColor(getColor(R.color.white));
            awayButton.setClickable(true);
        } else if (s != null && LockManager.isLongLeaveEligible(this, s)) {
            awayButton.setVisibility(View.VISIBLE);
            awayButton.setText(Lang.t("暂离"));
            awayButton.setBackgroundResource(R.drawable.bg_button_soft);
            awayButton.setTextColor(getColor(R.color.accent_dark));
            awayButton.setClickable(true);
        } else {
            awayButton.setVisibility(View.GONE);
        }
    }

    private void onAwayClicked() {
        Db.Session s = Db.get(this).activeSession();
        if (s == null) return;
        if (LockManager.STATUS_AWAY.equals(s.status) || "PAUSED".equals(s.status)) {
            if (LockManager.resume(this)) {
                Toast.makeText(this, Lang.t("已继续专注"), Toast.LENGTH_SHORT).show();
                Db.Session next = Db.get(this).activeSession();
                renderAwayButton(next, next != null && LockManager.STATUS_AWAY.equals(next.status));
            } else {
                Toast.makeText(this, Lang.t("现在不能继续，任务可能已结束。"), Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (!LockManager.isLongLeaveEligible(this, s)) {
            Toast.makeText(this, Lang.t("只有 30 分钟以上、且不是深度锁的专注才能中途暂离。"), Toast.LENGTH_SHORT).show();
            return;
        }
        FocusFlowDialogs.requestAway(this, s, this::finish);
    }

    private void onExitClicked() {
        Db.Session s = Db.get(this).activeSession();
        if (s != null) {
            FocusFlowDialogs.requestEnd(this, () -> {
                finishing = false;
            });
            return;
        }
        PomodoroManager.State st = PomodoroManager.state(this);
        if (PomodoroManager.PHASE_SHORT_BREAK.equals(st.phase)
                || PomodoroManager.PHASE_LONG_BREAK.equals(st.phase)) {
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("结束番茄钟？"))
                    .setMessage(Lang.t("休息会立刻结束，锁机保持解除。"))
                    .setPositiveButton(Lang.t("结束番茄钟"), (d, w) -> {
                        PomodoroManager.stop(this);
                        finish();
                    })
                    .setNegativeButton(Lang.t("继续休息"), null)
                    .show();
            return;
        }
        if (PomodoroManager.PHASE_BREAK_READY.equals(st.phase)
                || PomodoroManager.PHASE_FOCUS_READY.equals(st.phase)) {
            if (!FocusFlowDialogs.showPomodoroOfferIfNeeded(this, true,
                    this::onPomodoroPromptChanged)) {
                finish();
            }
            return;
        }
        finish();
    }

    private void renderBreak(PomodoroManager.State st, long now) {
        boolean longBreak = PomodoroManager.PHASE_LONG_BREAK.equals(st.phase);
        labelView.setText(longBreak ? Lang.t("长休") : Lang.t("短休"));
        titleView.setText(st.title == null ? "" : st.title);
        remainingView.setText(Util.formatRemaining(Math.max(0L, st.phaseEnd - now)));
        hintView.setText(Lang.t("休息中 · 锁机已解除 · 休息结束会提醒你"));
        exitButton.setText(Lang.t("结束番茄钟"));
        if (awayButton != null) awayButton.setVisibility(View.GONE);
        if (whitelistButton != null) whitelistButton.setVisibility(View.GONE);
        renderSoundButton();
    }

    private void renderWaiting(PomodoroManager.State st) {
        boolean breakReady = PomodoroManager.PHASE_BREAK_READY.equals(st.phase);
        labelView.setText(breakReady ? Lang.t("专注完成") : Lang.t("休息结束"));
        titleView.setText(st.title == null ? "" : st.title);
        remainingView.setText("00:00");
        hintView.setText(breakReady
                ? Lang.t("本轮专注已完成，请选择休息、跳过休息或结束番茄钟")
                : Lang.t("是否开始下一轮专注？"));
        exitButton.setText(Lang.t("结束番茄钟"));
        if (awayButton != null) awayButton.setVisibility(View.GONE);
        if (whitelistButton != null) whitelistButton.setVisibility(View.GONE);
        renderSoundButton();
    }

    private void onPomodoroPromptChanged() {
        promptedPomodoroKey = "";
        Db.Session s = Db.get(this).activeSession();
        if (s != null) return;
        PomodoroManager.State st = PomodoroManager.state(this);
        if (PomodoroManager.PHASE_IDLE.equals(st.phase) && !finishing) {
            finishing = true;
            finish();
        }
    }

    private void onSwitchDone() {
        finishing = false;
        promptedPomodoroKey = "";
        handledEndSessionId = -1L;
        Db.Session s = Db.get(this).activeSession();
        if (s == null) {
            finish();
            return;
        }
        lastSessionId = s.id;
        occurrenceId = s.occurrenceId;
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void finishAfterEnd() {
        if (isFinishing() || isDestroyed()) return;
        handler.postDelayed(CountdownActivity.this::finish, 300L);
    }

    private void renderSoundButton() {
        SoundManager manager = SoundManager.get();
        soundButton.setText(manager.isPlaying()
                ? Lang.t("白噪音 · ") + SoundManager.label(manager.currentId()) : Lang.t("白噪音"));
    }
}
