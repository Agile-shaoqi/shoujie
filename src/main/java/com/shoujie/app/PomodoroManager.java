package com.shoujie.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * 番茄钟状态机与持久化协调。
 *
 * <p>阶段：IDLE → FOCUS（复用现有专注 session）→ BREAK_READY（等待用户选择休息/下一轮/结束）
 * → SHORT_BREAK / LONG_BREAK（无 session、锁机解除）→ FOCUS_READY（等待用户确认下一轮）
 * → FOCUS ...。任何阶段都不会自动开始下一段专注或休息。</p>
 *
 * <p>round 表示“当前周期内已完成的专注轮数”（0..roundsPerLong）：FOCUS 中显示为第 round+1 轮；
 * 一轮自然完成后 round+1；短休结束后 round 保持；长休（round 达到 roundsPerLong）结束或跳过后
 * round 归零，开始新周期。</p>
 */
public final class PomodoroManager {
    private PomodoroManager() {
    }

    public static final String PHASE_IDLE = "IDLE";
    public static final String PHASE_FOCUS = "FOCUS";
    public static final String PHASE_BREAK_READY = "BREAK_READY";
    public static final String PHASE_SHORT_BREAK = "SHORT_BREAK";
    public static final String PHASE_LONG_BREAK = "LONG_BREAK";
    public static final String PHASE_FOCUS_READY = "FOCUS_READY";

    public static final int DEFAULT_FOCUS_MIN = 25;
    public static final int DEFAULT_SHORT_MIN = 5;
    public static final int DEFAULT_LONG_MIN = 15;
    public static final int DEFAULT_ROUNDS_PER_LONG = 4;

    public static final int NOTIF_BREAK = 2002;
    public static final int NOTIF_BREAK_OFFER = 2003;
    public static final int NOTIF_FOCUS_OFFER = 2004;

    public static final String ACTION_START_BREAK = "com.shoujie.app.POMODORO_START_BREAK";
    public static final String ACTION_SKIP_BREAK = "com.shoujie.app.POMODORO_SKIP_BREAK";
    public static final String ACTION_STOP = "com.shoujie.app.POMODORO_STOP";
    public static final String ACTION_BREAK_END = "com.shoujie.app.POMODORO_BREAK_END";

    private static final int REQ_BREAK_ALARM = 405;
    /** 等待用户处理的休息/下一轮邀请超过这个时长视为过期，安全收尾，避免幽灵状态。 */
    private static final long OFFER_STALE_MS = 12L * 60L * 60L * 1000L;

    private static boolean reconciledOnce = false;
    private static Pending sPending;

    /** 开始专注时由 StartConfirmDialog 暂存、由 LockManager 在 session 建好后取走。 */
    public static final class Pending {
        public int focusMin;
        public int shortMin;
        public int longMin;
        /** 已完成轮数（0 表示新周期第一轮）。 */
        public int round;
    }

    public static final class State {
        public String phase = PHASE_IDLE;
        public int round;
        public int focusMin = DEFAULT_FOCUS_MIN;
        public int shortMin = DEFAULT_SHORT_MIN;
        public int longMin = DEFAULT_LONG_MIN;
        public int roundsPerLong = DEFAULT_ROUNDS_PER_LONG;
        public long phaseEnd;
        public long sessionId;
        /** 刚自然结束、等待记录备注的 session。 */
        public long lastSessionId;
        public long occurrenceId;
        public String title = "";
        public long categoryId;
        public String lockMode = Util.MODE_LIGHT;
        public String whitelist = "";
        public long updatedAt;
    }

    // ------------------------------------------------------------------ pending (in-memory only)

    public static synchronized void stagePending(int focusMin, int shortMin, int longMin, int round) {
        Pending p = new Pending();
        p.focusMin = clamp(focusMin, 1, 1440, DEFAULT_FOCUS_MIN);
        p.shortMin = clamp(shortMin, 1, 1440, DEFAULT_SHORT_MIN);
        p.longMin = clamp(longMin, 1, 1440, DEFAULT_LONG_MIN);
        p.round = Math.max(0, round);
        sPending = p;
    }

    public static synchronized Pending takePending() {
        Pending p = sPending;
        sPending = null;
        return p;
    }

    public static synchronized void clearPending() {
        sPending = null;
    }

    // ------------------------------------------------------------------ state helpers

    public static State state(Context c) {
        return PomodoroStore.load(c);
    }

    public static String stateKey(Context c) {
        State st = state(c);
        return st.phase + ":" + st.updatedAt;
    }

    private static void save(Context c, State st) {
        st.updatedAt = System.currentTimeMillis();
        PomodoroStore.save(c, st);
    }

    public static boolean matchesFocus(State st, Db.Session s) {
        if (st == null || s == null || !PHASE_FOCUS.equals(st.phase)) return false;
        if (st.sessionId > 0L) return st.sessionId == s.id;
        return st.occurrenceId > 0L && st.occurrenceId == s.occurrenceId;
    }

    public static boolean isPomodoroFocus(Context c, Db.Session s) {
        if (c == null || s == null) return false;
        try {
            return matchesFocus(state(c), s);
        } catch (Exception e) {
            return false;
        }
    }

    /** 专注进行中显示在标题/提示里的“番茄钟 · 第 N/M 轮”；非番茄钟返回空串。 */
    public static String focusBadge(Context c, Db.Session s) {
        if (!isPomodoroFocus(c, s)) return "";
        State st = state(c);
        int per = Math.max(1, st.roundsPerLong);
        int round = Math.max(0, Math.min(per - 1, st.round)) + 1;
        return Lang.t("番茄钟 · 第 ") + round + "/" + per + Lang.t(" 轮");
    }

    public static int currentRoundNo(State st) {
        int per = Math.max(1, st.roundsPerLong);
        if (PHASE_FOCUS_READY.equals(st.phase) || PHASE_BREAK_READY.equals(st.phase)
                || PHASE_SHORT_BREAK.equals(st.phase) || PHASE_LONG_BREAK.equals(st.phase)) {
            int next = st.round + 1;
            if (next < 1 || next > per) next = 1;
            return next;
        }
        return Math.max(0, Math.min(per - 1, st.round)) + 1;
    }

    public static StartConfirmDialog.Spec nextRoundSpec(Context c, State st) {
        StartConfirmDialog.Spec s = new StartConfirmDialog.Spec();
        State src = st == null ? new State() : st;
        s.title = src.title == null ? "" : src.title;
        s.categoryId = src.categoryId;
        s.timeType = Util.TIME_COUNTDOWN;
        s.minutes = clamp(src.focusMin, 1, 1440, DEFAULT_FOCUS_MIN);
        s.lock = Util.isLockMode(src.lockMode);
        s.deep = Util.MODE_DEEP.equals(src.lockMode);
        s.whitelist = src.whitelist == null ? "" : src.whitelist;
        s.pomodoro = true;
        s.pomodoroFocusMin = clamp(src.focusMin, 1, 1440, DEFAULT_FOCUS_MIN);
        s.pomodoroShortMin = clamp(src.shortMin, 1, 1440, DEFAULT_SHORT_MIN);
        s.pomodoroLongMin = clamp(src.longMin, 1, 1440, DEFAULT_LONG_MIN);
        s.pomodoroRound = src.round >= Math.max(1, src.roundsPerLong) ? 0 : Math.max(0, src.round);
        return s;
    }

    // ------------------------------------------------------------------ transitions

    /** 番茄钟专注 session 由 LockManager 建好后调用。 */
    public static void beginFocus(Context c, Db.Session s, Pending p) {
        if (c == null || s == null) return;
        try {
            State st = state(c);
            if (p != null) {
                st.focusMin = clamp(p.focusMin, 1, 1440, DEFAULT_FOCUS_MIN);
                st.shortMin = clamp(p.shortMin, 1, 1440, DEFAULT_SHORT_MIN);
                st.longMin = clamp(p.longMin, 1, 1440, DEFAULT_LONG_MIN);
                st.round = p.round >= Math.max(1, st.roundsPerLong) ? 0 : Math.max(0, p.round);
            }
            Db db = Db.get(c);
            Db.Occurrence o = db.getOccurrence(s.occurrenceId);
            st.phase = PHASE_FOCUS;
            st.sessionId = s.id;
            st.lastSessionId = 0L;
            st.occurrenceId = s.occurrenceId;
            st.phaseEnd = 0L;
            st.title = s.title == null ? "" : s.title;
            st.lockMode = s.lockMode == null ? Util.MODE_LIGHT : s.lockMode;
            st.categoryId = o != null ? o.categoryId : 0L;
            st.whitelist = o != null && o.whitelist != null ? o.whitelist : "";
            save(c, st);
            cancelAllNotifications(c);
            cancelBreakAlarm(c);
        } catch (Exception ignored) {
        }
    }

    /** 开始了非番茄钟的专注：清掉等待中的番茄钟邀请与通知，避免幽灵提示。 */
    public static void onNonPomodoroStart(Context c) {
        if (c == null) return;
        try {
            State st = state(c);
            if (PHASE_IDLE.equals(st.phase) && st.sessionId == 0L && st.phaseEnd == 0L
                    && st.round == 0 && st.lastSessionId == 0L) return;
            resetToIdle(c, st);
        } catch (Exception ignored) {
        }
    }

    /** 专注 session 结束时由 LockManager.finish 调用。natural=true 表示自然到点/按计划结束。 */
    public static void onFocusEnded(Context c, Db.Session s, boolean natural) {
        if (c == null || s == null) return;
        try {
            State st = state(c);
            if (!matchesFocus(st, s)) return;
            if (!natural) {
                // 提前结束/切换任务：结束本次番茄钟周期，清状态与通知。
                resetToIdle(c, st);
                return;
            }
            st.lastSessionId = s.id;
            st.sessionId = 0L;
            st.phaseEnd = 0L;
            int per = Math.max(1, st.roundsPerLong);
            st.round = Math.min(per, Math.max(0, st.round) + 1);
            st.phase = PHASE_BREAK_READY;
            save(c, st);
            cancelNotification(c, NOTIF_FOCUS_OFFER);
            cancelNotification(c, NOTIF_BREAK);
            showBreakOfferNotification(c, st);
        } catch (Exception ignored) {
        }
    }

    /** 用户确认开始休息（从 BREAK_READY）。休息段不建 session，因此不锁机、不计入专注时长。 */
    public static boolean startBreak(Context c) {
        if (c == null) return false;
        try {
            State st = state(c);
            if (!PHASE_BREAK_READY.equals(st.phase)) return false;
            boolean longBreak = st.round >= Math.max(1, st.roundsPerLong);
            st.phase = longBreak ? PHASE_LONG_BREAK : PHASE_SHORT_BREAK;
            int mins = longBreak ? st.longMin : st.shortMin;
            st.phaseEnd = System.currentTimeMillis() + Math.max(1, mins) * 60_000L;
            save(c, st);
            cancelNotification(c, NOTIF_BREAK_OFFER);
            cancelNotification(c, NOTIF_FOCUS_OFFER);
            scheduleBreakAlarm(c, st.phaseEnd);
            showBreakNotification(c, st);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 跳过休息（BREAK_READY / SHORT_BREAK / LONG_BREAK）→ 等待用户确认下一轮专注。 */
    public static boolean skipBreak(Context c) {
        if (c == null) return false;
        try {
            State st = state(c);
            boolean ready = PHASE_BREAK_READY.equals(st.phase);
            boolean running = PHASE_SHORT_BREAK.equals(st.phase) || PHASE_LONG_BREAK.equals(st.phase);
            if (!ready && !running) return false;
            boolean longCycle = PHASE_LONG_BREAK.equals(st.phase)
                    || (ready && st.round >= Math.max(1, st.roundsPerLong));
            if (longCycle) st.round = 0;
            st.phase = PHASE_FOCUS_READY;
            st.phaseEnd = 0L;
            save(c, st);
            cancelNotification(c, NOTIF_BREAK);
            cancelNotification(c, NOTIF_BREAK_OFFER);
            cancelNotification(c, NOTIF_FOCUS_OFFER);
            cancelBreakAlarm(c);
            showFocusOfferNotification(c, st);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 休息倒计时到点（由闹钟或补检查触发）→ 询问是否开始下一轮专注。 */
    public static boolean onBreakEnd(Context c) {
        if (c == null) return false;
        try {
            State st = state(c);
            if (!PHASE_SHORT_BREAK.equals(st.phase) && !PHASE_LONG_BREAK.equals(st.phase)) {
                return false;
            }
            long now = System.currentTimeMillis();
            if (now < st.phaseEnd) {
                scheduleBreakAlarm(c, st.phaseEnd);
                return false;
            }
            finishBreakToFocusReady(c, st, true);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void finishBreakToFocusReady(Context c, State st, boolean announce) {
        if (PHASE_LONG_BREAK.equals(st.phase)) st.round = 0;
        st.phase = PHASE_FOCUS_READY;
        st.phaseEnd = 0L;
        save(c, st);
        cancelNotification(c, NOTIF_BREAK);
        cancelNotification(c, NOTIF_BREAK_OFFER);
        cancelNotification(c, NOTIF_FOCUS_OFFER);
        cancelBreakAlarm(c);
        if (announce) showFocusOfferNotification(c, st);
    }

    /** 结束番茄钟（休息/等待阶段可用；专注进行中需走结束专注流程）。 */
    public static boolean stop(Context c) {
        if (c == null) return false;
        try {
            State st = state(c);
            if (PHASE_FOCUS.equals(st.phase)) return false;
            if (PHASE_IDLE.equals(st.phase) && st.phaseEnd == 0L && st.sessionId == 0L
                    && st.lastSessionId == 0L && st.round == 0) return true;
            resetToIdle(c, st);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void resetToIdle(Context c, State st) {
        st.phase = PHASE_IDLE;
        st.round = 0;
        st.phaseEnd = 0L;
        st.sessionId = 0L;
        st.lastSessionId = 0L;
        st.occurrenceId = 0L;
        save(c, st);
        cancelAllNotifications(c);
        cancelBreakAlarm(c);
    }

    /**
     * 启动检查/进程重建/开机/回前台时的安全收尾：
     * 恢复进行中的专注或休息；结束已消失的专注；清理幽灵状态与通知；补发等待中的选择提示。
     */
    public static void reconcile(Context c) {
        if (c == null) return;
        try {
            State st = state(c);
            Db db = Db.get(c);
            long now = System.currentTimeMillis();
            if (PHASE_IDLE.equals(st.phase)) {
                if (st.sessionId != 0L || st.phaseEnd != 0L || st.round != 0
                        || st.lastSessionId != 0L || st.occurrenceId != 0L) {
                    st.round = 0;
                    st.phaseEnd = 0L;
                    st.sessionId = 0L;
                    st.lastSessionId = 0L;
                    st.occurrenceId = 0L;
                    save(c, st);
                }
                cancelAllNotifications(c);
                cancelBreakAlarm(c);
                reconciledOnce = true;
                return;
            }
            if (PHASE_FOCUS.equals(st.phase)) {
                Db.Session active = db.activeSession();
                if (active != null && active.id == st.sessionId) {
                    if (active.plannedEnd > 0L && now >= active.plannedEnd) {
                        // 闹钟丢失（例如关机重启）时立即完成并进入休息询问。
                        LockManager.tickActive(c);
                    }
                    reconciledOnce = true;
                    return;
                }
                if (active != null) {
                    // 已有另一个活跃 session，旧番茄钟状态作废，不静默锁机。
                    resetToIdle(c, st);
                    reconciledOnce = true;
                    return;
                }
                Db.Session ended = st.sessionId > 0L ? db.session(st.sessionId) : null;
                boolean naturalDone = false;
                if (ended != null && "ENDED".equals(ended.status) && ended.occurrenceId > 0L) {
                    Db.Occurrence o = db.getOccurrence(ended.occurrenceId);
                    naturalDone = o != null && Util.STATUS_DONE.equals(o.status)
                            && ended.endReason != null && ended.endReason.contains("按计划结束");
                }
                if (naturalDone) {
                    st.lastSessionId = ended.id;
                    st.sessionId = 0L;
                    st.phaseEnd = 0L;
                    int per = Math.max(1, st.roundsPerLong);
                    st.round = Math.min(per, Math.max(0, st.round) + 1);
                    st.phase = PHASE_BREAK_READY;
                    save(c, st);
                    showBreakOfferNotification(c, st);
                } else {
                    resetToIdle(c, st);
                }
                reconciledOnce = true;
                return;
            }
            if (PHASE_BREAK_READY.equals(st.phase) || PHASE_FOCUS_READY.equals(st.phase)) {
                if (db.activeSession() != null) {
                    resetToIdle(c, st);
                    reconciledOnce = true;
                    return;
                }
                if (st.updatedAt > 0L && now - st.updatedAt > OFFER_STALE_MS) {
                    resetToIdle(c, st);
                    reconciledOnce = true;
                    return;
                }
                if (!reconciledOnce) {
                    if (PHASE_BREAK_READY.equals(st.phase)) showBreakOfferNotification(c, st);
                    else showFocusOfferNotification(c, st);
                }
                reconciledOnce = true;
                return;
            }
            if (PHASE_SHORT_BREAK.equals(st.phase) || PHASE_LONG_BREAK.equals(st.phase)) {
                if (db.activeSession() != null) {
                    resetToIdle(c, st);
                    reconciledOnce = true;
                    return;
                }
                if (now >= st.phaseEnd) {
                    finishBreakToFocusReady(c, st, true);
                } else {
                    scheduleBreakAlarm(c, st.phaseEnd);
                    if (!reconciledOnce) showBreakNotification(c, st);
                }
                reconciledOnce = true;
                return;
            }
            // 未知阶段：安全收尾。
            resetToIdle(c, st);
            reconciledOnce = true;
        } catch (Exception ignored) {
        }
    }

    /** 取消等待提示时把当前邀请通知重新放出来（状态仍然有效时）。 */
    public static void notifyCurrentOffer(Context c) {
        if (c == null) return;
        try {
            State st = state(c);
            if (PHASE_BREAK_READY.equals(st.phase)) showBreakOfferNotification(c, st);
            else if (PHASE_FOCUS_READY.equals(st.phase)) showFocusOfferNotification(c, st);
        } catch (Exception ignored) {
        }
    }

    /** 恢复备份、清空通知后按当前阶段补回番茄钟通知。 */
    public static void notifyCurrentState(Context c) {
        if (c == null) return;
        try {
            State st = state(c);
            if (PHASE_BREAK_READY.equals(st.phase)) showBreakOfferNotification(c, st);
            else if (PHASE_FOCUS_READY.equals(st.phase)) showFocusOfferNotification(c, st);
            else if (PHASE_SHORT_BREAK.equals(st.phase) || PHASE_LONG_BREAK.equals(st.phase)) {
                showBreakNotification(c, st);
            }
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ notifications

    private static void showBreakOfferNotification(Context c, State st) {
        try {
            int per = Math.max(1, st.roundsPerLong);
            int round = Math.max(1, Math.min(per, Math.max(1, st.round)));
            int mins = st.round >= per ? st.longMin : st.shortMin;
            Notification.Builder b = builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_lock)
                    .setContentTitle(Lang.t("第 ") + round + Lang.t(" 轮专注完成"))
                    .setContentText(Lang.t("休息 ") + mins
                            + Lang.t(" 分钟？也可以跳过休息或结束番茄钟。"))
                    .setOngoing(true)
                    .setContentIntent(countdownIntent(c))
                    .addAction(android.R.drawable.ic_media_play, Lang.t("开始休息"),
                            broadcast(c, ACTION_START_BREAK, 410))
                    .addAction(android.R.drawable.ic_media_next, Lang.t("跳过休息"),
                            broadcast(c, ACTION_SKIP_BREAK, 411))
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, Lang.t("结束番茄钟"),
                            broadcast(c, ACTION_STOP, 412));
            notify(c, NOTIF_BREAK_OFFER, b);
        } catch (Exception ignored) {
        }
    }

    private static void showBreakNotification(Context c, State st) {
        try {
            boolean longBreak = PHASE_LONG_BREAK.equals(st.phase);
            Notification.Builder b = builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_lock)
                    .setContentTitle((longBreak ? Lang.t("长休中：") : Lang.t("短休中："))
                            + (st.title == null ? "" : st.title))
                    .setContentText(Lang.t("锁机已解除 · 休息结束会提醒你"))
                    .setOngoing(true)
                    .setContentIntent(countdownIntent(c))
                    .setUsesChronometer(true)
                    .setWhen(st.phaseEnd);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                b.setChronometerCountDown(true);
            }
            b.addAction(android.R.drawable.ic_media_next, Lang.t("跳过休息"),
                    broadcast(c, ACTION_SKIP_BREAK, 411));
            b.addAction(android.R.drawable.ic_menu_close_clear_cancel, Lang.t("结束番茄钟"),
                    broadcast(c, ACTION_STOP, 412));
            notify(c, NOTIF_BREAK, b);
        } catch (Exception ignored) {
        }
    }

    private static void showFocusOfferNotification(Context c, State st) {
        try {
            State copy = st == null ? new State() : st;
            int per = Math.max(1, copy.roundsPerLong);
            int next = copy.round + 1;
            if (next < 1 || next > per) next = 1;
            Notification.Builder b = builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_lock)
                    .setContentTitle(Lang.t("休息结束"))
                    .setContentText(Lang.t("开始第 ") + next + Lang.t(" 轮专注（")
                            + Math.max(1, copy.focusMin) + Lang.t(" 分钟）？"))
                    .setOngoing(true)
                    .setContentIntent(mainContinueIntent(c))
                    .addAction(android.R.drawable.ic_media_play, Lang.t("开始下一轮"),
                            mainContinueIntent(c))
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, Lang.t("结束番茄钟"),
                            broadcast(c, ACTION_STOP, 412));
            notify(c, NOTIF_FOCUS_OFFER, b);
        } catch (Exception ignored) {
        }
    }

    private static void cancelAllNotifications(Context c) {
        cancelNotification(c, NOTIF_BREAK);
        cancelNotification(c, NOTIF_BREAK_OFFER);
        cancelNotification(c, NOTIF_FOCUS_OFFER);
    }

    private static void cancelNotification(Context c, int id) {
        try {
            NotificationManager nm =
                    (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(id);
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private static Notification.Builder builder(Context c) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return new Notification.Builder(c, App.CHANNEL_ID);
        }
        return new Notification.Builder(c);
    }

    private static void notify(Context c, int id, Notification.Builder b) {
        try {
            NotificationManager nm =
                    (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(id, b.build());
        } catch (Exception ignored) {
        }
    }

    private static PendingIntent countdownIntent(Context c) {
        Intent i = new Intent(c, CountdownActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c, 414, i, flags);
    }

    private static PendingIntent mainContinueIntent(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra(FocusFlowDialogs.EXTRA_POMODORO_CONTINUE, true);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c, 415, i, flags);
    }

    private static PendingIntent broadcast(Context c, String action, int requestCode) {
        Intent i = new Intent(c, SessionAlarmReceiver.class);
        i.setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, requestCode, i, flags);
    }

    // ------------------------------------------------------------------ break alarm

    private static void scheduleBreakAlarm(Context c, long phaseEnd) {
        try {
            if (phaseEnd <= 0L) return;
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, SessionAlarmReceiver.class);
            i.setAction(ACTION_BREAK_END);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(c, REQ_BREAK_ALARM, i, flags);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, phaseEnd + 800L, pi);
        } catch (Exception ignored) {
        }
    }

    private static void cancelBreakAlarm(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, SessionAlarmReceiver.class);
            i.setAction(ACTION_BREAK_END);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent pi = PendingIntent.getBroadcast(c, REQ_BREAK_ALARM, i, flags);
            am.cancel(pi);
        } catch (Exception ignored) {
        }
    }

    private static int clamp(int value, int min, int max, int fallback) {
        if (value < min || value > max) return fallback;
        return value;
    }
}
