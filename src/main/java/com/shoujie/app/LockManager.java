package com.shoujie.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.List;

public final class LockManager {
    private LockManager() {}

    public static final int DAILY_PAUSE_LIMIT = 2;
    public static final String EXTRA_START_OCCURRENCE = "start_occurrence_id";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_PAUSED = "PAUSED";
    public static final String STATUS_AWAY = "AWAY";
    public static final long LONG_LEAVE_MIN = 30L * 60L * 1000L;
    public static final String ACTION_DISMISS_PROMPT = "com.shoujie.app.DISMISS_PROMPT";
    public static final String ACTION_RESUME = "com.shoujie.app.RESUME_SESSION";
    public static final String ACTION_PAUSE = "com.shoujie.app.PAUSE_SESSION";
    public static final String ACTION_END = "com.shoujie.app.END_SESSION";
    public static final String ACTION_EXTEND = "com.shoujie.app.EXTEND_SESSION";
    public static final String ACTION_SNOOZE_PROMPT = "com.shoujie.app.SNOOZE_PROMPT";
    public static final String ACTION_PROMPT_SNOOZE_DUE = "com.shoujie.app.PROMPT_SNOOZE_DUE";
    public static final String EXTRA_PROMPT_NOTIFICATION_ID = "prompt_notification_id";
    public static final String EXTRA_PROMPT_OCCURRENCE_ID = "prompt_occurrence_id";

    /** 需要走退出前冷静期时，先记住用户选好的结束原因（同一进程内有效）。 */
    private static long pendingEndSessionId = -1L;
    private static String pendingEndCategory = "";
    private static String pendingEndNote = "";

    public static void setPendingEndChoice(long sessionId, String category, String note) {
        pendingEndSessionId = sessionId;
        pendingEndCategory = category == null ? "" : category;
        pendingEndNote = note == null ? "" : note;
    }

    public static void clearPendingEndChoice() {
        pendingEndSessionId = -1L;
        pendingEndCategory = "";
        pendingEndNote = "";
    }

    /** 退出前冷静页被取消时清掉尚未使用的草稿，避免影响之后的结束操作。 */
    public static void clearPendingEndChoiceIfStillActive(Context c) {
        if (pendingEndSessionId <= 0L || c == null) return;
        try {
            Db.Session s = Db.get(c).activeSession();
            if (s != null && s.id == pendingEndSessionId) clearPendingEndChoice();
        } catch (Exception ignored) {
        }
    }

    public static boolean canLock(Context c) {
        // Lock screen is an accessibility overlay, not an Activity launched
        // from the background, so it only needs the accessibility service.
        return LockAccessibilityService.connected;
    }

    public static boolean startManual(Context c, Db.Occurrence o) {
        if (o == null) return false;
        PomodoroManager.Pending pomoPending = PomodoroManager.takePending();
        Db db = Db.get(c);
        if (db.activeSession() != null) return false;
        if (Util.isLockMode(o.lockMode) && !canLock(c)) return false;
        long now = System.currentTimeMillis();
        long plannedEnd;
        if (Util.TIME_STOPWATCH.equals(o.timeType)) {
            plannedEnd = 0L;
        } else if (Util.isCountdown(o.timeType)) {
            plannedEnd = now + Math.max(1, o.endMin - o.startMin) * 60_000L;
        } else {
            long scheduledEnd = Util.dateToEpoch(o.date, o.endMin);
            if (now >= scheduledEnd) return false;
            long startAt = Util.dateToEpoch(o.date, o.startMin);
            plannedEnd = now >= startAt ? scheduledEnd : now + (scheduledEnd - startAt);
        }
        Db.Session s = new Db.Session();
        s.occurrenceId = o.id;
        s.date = o.date;
        s.title = o.title;
        s.lockMode = o.lockMode;
        s.startedAt = now;
        s.plannedEnd = plannedEnd;
        s.accumulated = 0;
        s.segmentStart = now;
        s.pauseUntil = 0;
        s.status = "ACTIVE";
        long id = db.insertSession(s);
        s.id = id;
        db.updateOccurrence(o.id, Util.STATUS_IN_PROGRESS, 0);
        cancelPromptNotification(c, o.id);
        PlanReminders.rescheduleAll(c);
        db.logEvent("START", now, o.id, Lang.t("手动开始"));
        if (pomoPending != null && Util.TIME_COUNTDOWN.equals(o.timeType)) {
            PomodoroManager.beginFocus(c, s, pomoPending);
        } else {
            PomodoroManager.onNonPomodoroStart(c);
        }
        if (plannedEnd > 0L) scheduleEndAlarm(c, plannedEnd);
        notifyStart(c, s);
        WidgetSupport.updateAll(c);
        return true;
    }

    public static boolean startQuick(Context c, String title, long categoryId,
                                     int minutes, boolean lockEnabled, String whitelist) {
        return startQuick(c, title, categoryId, minutes, lockEnabled, false, whitelist);
    }

    public static boolean startQuick(Context c, String title, long categoryId,
                                     int minutes, boolean lockEnabled, boolean deepLock,
                                     String whitelist) {
        if (minutes <= 0) return false;
        PomodoroManager.Pending pomoPending = PomodoroManager.takePending();
        Db db = Db.get(c);
        if (db.activeSession() != null) return false;
        if (lockEnabled && !canLock(c)) return false;
        long now = System.currentTimeMillis();
        String taskTitle = title == null || title.trim().isEmpty()
                ? Lang.t("快速专注") : title.trim();
        String mode = !lockEnabled ? Util.MODE_LIGHT
                : (deepLock ? Util.MODE_DEEP : Util.MODE_WHITE);
        int startMin = 0;
        int endMin = minutes;
        long occurrenceId = db.insertOneTime(
                taskTitle, categoryId, Util.today(), startMin, endMin, mode,
                whitelist == null ? "" : whitelist, Util.TIME_COUNTDOWN);
        if (occurrenceId <= 0) return false;
        Db.Session s = new Db.Session();
        s.occurrenceId = occurrenceId;
        s.date = Util.today();
        s.title = taskTitle;
        s.lockMode = mode;
        s.startedAt = now;
        s.plannedEnd = now + minutes * 60_000L;
        s.accumulated = 0;
        s.segmentStart = now;
        s.pauseUntil = 0;
        s.status = "ACTIVE";
        s.id = db.insertSession(s);
        db.updateOccurrence(occurrenceId, Util.STATUS_IN_PROGRESS, 0);
        PlanReminders.rescheduleAll(c);
        db.logEvent("START", now, occurrenceId, Lang.t("快速倒计时"));
        if (pomoPending != null) PomodoroManager.beginFocus(c, s, pomoPending);
        else PomodoroManager.onNonPomodoroStart(c);
        scheduleEndAlarm(c, s.plannedEnd);
        notifyStart(c, s);
        WidgetSupport.updateAll(c);
        return true;
    }

    public static boolean startOpen(Context c, String title, long categoryId,
                                    boolean lockEnabled) {
        return startOpen(c, title, categoryId, lockEnabled, false);
    }

    public static boolean startOpen(Context c, String title, long categoryId,
                                    boolean lockEnabled, boolean deepLock) {
        PomodoroManager.takePending();
        Db db = Db.get(c);
        if (db.activeSession() != null) return false;
        if (lockEnabled && !canLock(c)) return false;
        long now = System.currentTimeMillis();
        String taskTitle = title == null || title.trim().isEmpty()
                ? Lang.t("正计时") : title.trim();
        String mode = !lockEnabled ? Util.MODE_LIGHT
                : (deepLock ? Util.MODE_DEEP : Util.MODE_WHITE);
        long occurrenceId = db.insertOneTime(
                taskTitle, categoryId, Util.today(), 0, 0, mode, "",
                Util.TIME_STOPWATCH);
        if (occurrenceId <= 0) return false;
        Db.Session s = new Db.Session();
        s.occurrenceId = occurrenceId;
        s.date = Util.today();
        s.title = taskTitle;
        s.lockMode = mode;
        s.startedAt = now;
        s.plannedEnd = 0L;
        s.accumulated = 0;
        s.segmentStart = now;
        s.pauseUntil = 0;
        s.status = "ACTIVE";
        s.id = db.insertSession(s);
        db.updateOccurrence(occurrenceId, Util.STATUS_IN_PROGRESS, 0);
        PlanReminders.rescheduleAll(c);
        db.logEvent("START", now, occurrenceId, Lang.t("正计时开始"));
        PomodoroManager.onNonPomodoroStart(c);
        notifyStart(c, s);
        WidgetSupport.updateAll(c);
        return true;
    }

    /** 导入备份后重新安排结束提醒、通知和锁机悬浮层，避免旧进程状态残留。 */
    public static void resyncAfterRestore(Context c) {
        try {
            cancelEndAlarm(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancelAll();
            }
            new android.os.Handler(android.os.Looper.getMainLooper()).post(LockOverlay::hide);
            Db.Session s = Db.get(c).activeSession();
            if (s != null) {
                if (STATUS_AWAY.equals(s.status)) {
                    notifyAway(c, s);
                } else if ("PAUSED".equals(s.status)) {
                    notifyPaused(c, s);
                } else {
                    if (s.plannedEnd > 0L) scheduleEndAlarm(c, s.plannedEnd);
                    notifyStart(c, s);
                }
            }
            try {
                PomodoroManager.reconcile(c);
                PomodoroManager.notifyCurrentState(c);
            } catch (Exception ignored) {
            }
            PlanReminders.rescheduleAll(c);
            WidgetSupport.updateAll(c);
        } catch (Exception ignored) {
        }
    }

    public static void completeManually(Context c, Db.Occurrence o) {
        if (o == null) return;
        Db db = Db.get(c);
        Db.Session s = db.activeSession();
        if (s != null && s.occurrenceId == o.id) {
            finish(db, c, s, Util.STATUS_DONE, Lang.t("手动完成"),
                    FocusFlow.CAT_TASK_DONE, "", FocusFlow.KIND_END, false);
        } else {
            db.markDone(o.id);
            WidgetSupport.updateAll(c);
        }
    }

    /** 30 分钟以上长任务（正计时按已专注时间）可在非深度锁时中途暂离。 */
    public static boolean isLongLeaveEligible(Context c, Db.Session s) {
        if (c == null || s == null || !"ACTIVE".equals(s.status)) return false;
        if (Util.MODE_DEEP.equals(s.lockMode)) return false;
        long now = System.currentTimeMillis();
        if (Util.isOpenEnded(s)) {
            return Util.liveSessionSeconds(s, now) * 1000L >= LONG_LEAVE_MIN;
        }
        if (s.plannedEnd > 0L && now >= s.plannedEnd) return false;
        Db.Occurrence o = Db.get(c).getOccurrence(s.occurrenceId);
        long plannedMinutes;
        if (o != null) {
            plannedMinutes = o.endMin - o.startMin;
        } else {
            plannedMinutes = (s.plannedEnd - s.startedAt) / 60_000L;
        }
        if (plannedMinutes <= 0L) return false;
        return plannedMinutes >= 30L;
    }

    /** 暂停计时并解除锁机；暂离时间不限，等待手动继续。 */
    public static boolean leaveAway(Context c) {
        return leaveAway(c, "", "");
    }

    public static boolean leaveAway(Context c, String category, String note) {
        Db db = Db.get(c);
        Db.Session s = db.activeSession();
        if (!isLongLeaveEligible(c, s)) return false;
        long now = System.currentTimeMillis();
        if (s.segmentStart > 0L) {
            s.accumulated += Math.max(0L, now - s.segmentStart);
        }
        s.segmentStart = now; // 暂离期间这里表示离开时间；不会计入专注时长
        s.pauseUntil = 0L;
        s.status = STATUS_AWAY;
        db.updateSession(s);
        db.logEvent("AWAY", now, s.occurrenceId, Lang.t("中途暂离"));
        String cat = FocusFlow.normalize(category);
        String safeNote = note == null ? "" : note;
        db.insertInterruption(s.id, s.occurrenceId, s.date, FocusFlow.KIND_AWAY,
                cat, safeNote, now);
        LockOverlay.hide();
        LockAccessibilityService.suppressBlocking(1500L);
        cancelEndAlarm(c);
        notifyAway(c, s);
        WidgetSupport.updateAll(c);
        return true;
    }

    private static void notifyAway(Context c, Db.Session s) {
        try {
            Notification.Builder b = builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_lock)
                    .setContentTitle(Lang.t("已暂离：") + s.title)
                    .setContentText(Lang.t("锁机已解除，暂离时间不限；点“继续”恢复专注"))
                    .setOngoing(true)
                    .setContentIntent(mainIntent(c))
                    .addAction(android.R.drawable.ic_media_play, Lang.t("继续"), resumeIntent(c))
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                            Lang.t("提前结束"), actionIntent(c, ACTION_END, 6));
            notify(c, 2000, b);
        } catch (Exception ignored) {
        }
    }

    private static void notifyPaused(Context c, Db.Session s) {
        try {
            Notification.Builder b = builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_lock)
                    .setContentTitle(Lang.t("已暂停：") + s.title)
                    .setContentText(Lang.t("锁机已解除；点“继续”恢复计时和锁机"))
                    .setOngoing(true)
                    .setContentIntent(mainIntent(c))
                    .addAction(android.R.drawable.ic_media_play, Lang.t("继续"), resumeIntent(c))
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                            Lang.t("提前结束"), actionIntent(c, ACTION_END, 6));
            notify(c, 2000, b);
        } catch (Exception ignored) {
        }
    }

    /** 暂停计时：每天最多 2 次；手动点“继续”才恢复。 */
    public static boolean pause(Context c) {
        return pause(c, "", "");
    }

    public static boolean pause(Context c, String category, String note) {
        Db db = Db.get(c);
        Db.Session s = db.activeSession();
        if (s == null || !"ACTIVE".equals(s.status)) return false;
        if (Util.MODE_DEEP.equals(s.lockMode)) return false;
        long now = System.currentTimeMillis();
        if (s.plannedEnd > 0L && now >= s.plannedEnd) {
            tickActive(c);
            return false;
        }
        if (pauseQuotaLeft(c) <= 0) return false;
        if (s.segmentStart > 0) {
            s.accumulated += Math.max(0, now - s.segmentStart);
        }
        s.segmentStart = now; // 暂停起点，继续时用于顺延倒计时
        s.pauseUntil = 0L;
        s.status = "PAUSED";
        db.updateSession(s);
        db.logEvent("PAUSE", now, s.occurrenceId, "");
        db.insertInterruption(s.id, s.occurrenceId, s.date, FocusFlow.KIND_PAUSE,
                FocusFlow.normalize(category), note == null ? "" : note, now);
        LockOverlay.hide();
        LockAccessibilityService.suppressBlocking(1500L);
        cancelEndAlarm(c);
        notifyPaused(c, s);
        WidgetSupport.updateAll(c);
        return true;
    }

    /** 继续专注：暂停或暂离后手动恢复，倒计时把离开的时长顺延。 */
    public static boolean resume(Context c) {
        Db db = Db.get(c);
        Db.Session s = db.activeSession();
        if (s == null) return false;
        long now = System.currentTimeMillis();
        boolean away = STATUS_AWAY.equals(s.status);
        boolean paused = "PAUSED".equals(s.status);
        if (!away && !paused) return false;
        long breakStart = s.segmentStart;
        long breakMs = breakStart > 0L && breakStart <= now
                ? Math.max(0L, now - breakStart) : 0L;
        if (s.plannedEnd > 0L) s.plannedEnd += breakMs;
        s.status = "ACTIVE";
        s.segmentStart = now;
        s.pauseUntil = 0L;
        db.updateSession(s);
        db.logEvent("RESUME", now, s.occurrenceId,
                away ? Lang.t("暂离继续") : Lang.t("继续专注"));
        cancelEndAlarm(c);
        if (s.plannedEnd > 0L) scheduleEndAlarm(c, s.plannedEnd);
        notifyStart(c, s);
        WidgetSupport.updateAll(c);
        return true;
    }

    /** 通知栏“稍后 5 分钟”：保持已提醒标记，到点再重新放出开始提醒。 */
    public static void snoozeStartPrompt(Context c, long occurrenceId) {
        if (occurrenceId <= 0L) return;
        try {
            Intent due = new Intent(c, SessionAlarmReceiver.class);
            due.setAction(ACTION_PROMPT_SNOOZE_DUE);
            due.putExtra(EXTRA_PROMPT_OCCURRENCE_ID, occurrenceId);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(c,
                    30000 + (int) (occurrenceId % 1000000L), due, flags);
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                        System.currentTimeMillis() + 5L * 60_000L, pi);
            }
        } catch (Exception ignored) {
        }
    }

    public static boolean extendFiveMinutes(Context c) {
        Db db = Db.get(c);
        Db.Session s = db.activeSession();
        if (s == null || !"ACTIVE".equals(s.status) || s.plannedEnd <= 0L) return false;
        s.plannedEnd += 5L * 60_000L;
        db.updateSession(s);
        scheduleEndAlarm(c, s.plannedEnd);
        notifyStart(c, s);
        WidgetSupport.updateAll(c);
        return true;
    }

    public static int pauseQuotaLeft(Context c) {
        long dayStart = Util.dateToEpoch(Util.today(), 0);
        int used = Db.get(c).pauseCountSince(dayStart);
        return Math.max(0, DAILY_PAUSE_LIMIT - used);
    }

    public static void emergencyEnd(Context c, String reason) {
        emergencyEndInternal(c, reason, null, null, FocusFlow.KIND_END);
    }

    public static void emergencyEndWithReason(Context c, String reason, String category, String note) {
        emergencyEndInternal(c, reason, category, note, FocusFlow.KIND_END);
    }

    public static void emergencyEndWithKind(Context c, String reason, String category,
                                            String note, String kind) {
        emergencyEndInternal(c, reason, category, note, kind);
    }

    private static void emergencyEndInternal(Context c, String reason, String category,
                                              String note, String kind) {
        Db db = Db.get(c);
        Db.Session s = db.activeSession();
        if (s == null) return;
        boolean openEnded = Util.isOpenEnded(s);
        String finalReason = reason == null || reason.isEmpty() ? Lang.t("紧急结束") : reason;
        String finalCategory;
        String finalNote;
        if (pendingEndSessionId == s.id) {
            finalCategory = FocusFlow.normalize(pendingEndCategory);
            finalNote = pendingEndNote == null ? "" : pendingEndNote;
            clearPendingEndChoice();
        } else if (category == null) {
            finalCategory = FocusFlow.categoryForLegacyReason(finalReason);
            String inferred = "";
            if (FocusFlow.CAT_UNKNOWN.equals(finalCategory)
                    && (finalReason.contains("通知栏") || finalReason.contains("小组件"))) {
                inferred = finalReason;
            }
            finalNote = inferred;
        } else {
            finalCategory = FocusFlow.normalize(category);
            finalNote = note == null ? "" : note;
        }
        finish(db, c, s,
                openEnded ? Util.STATUS_DONE : Util.STATUS_EARLY,
                finalReason, finalCategory, finalNote,
                kind == null ? FocusFlow.KIND_END : kind, false);
    }

    public static void tick(Context c) {
        Db db = Db.get(c);
        String today = Util.today();
        int nowMin = Util.nowMinutes();

        db.ensureDay(today);
        try {
            PomodoroManager.reconcile(c);
        } catch (Exception ignored) {
        }
        if (handleActive(c, db)) return;

        List<Db.Occurrence> prompts = db.pendingStartPrompts(today, nowMin);
        for (Db.Occurrence o : prompts) {
            // 原子抢占：与 AlarmManager 的到点闹钟只会有一方成功，避免重复通知。
            if (db.claimReminded(o.id)) notifyStartPrompt(c, o, false);
        }
    }

    /**
     * 到点询问是否开始（由闹钟或补提醒调用）。
     * 只在计划仍为待开始、且当前处于 [开始, 结束) 时段内生效；用 reminded 原子标记去重。
     * missed=true 时使用“错过提醒/现在开始”的文案（例如关机后重新开机、App 再次启动时）。
     */
    public static boolean promptAtStart(Context c, long occurrenceId, boolean missed) {
        if (c == null || occurrenceId <= 0L) return false;
        Db db = Db.get(c);
        Db.Occurrence o = db.getOccurrence(occurrenceId);
        if (o == null || !Util.STATUS_PENDING.equals(o.status)
                || !Util.TIME_RANGE.equals(o.timeType)) return false;
        long now = System.currentTimeMillis();
        long startAt = Util.dateToEpoch(o.date, o.startMin);
        long endAt = Util.dateToEpoch(o.date, o.endMin);
        if (now < startAt || now >= endAt) return false;
        if (!db.claimReminded(o.id)) return false;
        notifyStartPrompt(c, o, missed);
        return true;
    }

    /**
     * 提前提醒通知：同一个计划复用同一个通知 id，新的提前提醒/到点提醒会直接替换旧的。
     * 仍保留“开始”和“稍后 5 分钟”两个动作；不会自动锁机。
     */
    public static void notifyAdvanceReminder(Context c, Db.Occurrence o) {
        if (c == null || o == null) return;
        try {
            long startAt = Util.dateToEpoch(o.date, o.startMin);
            long remainMs = startAt - System.currentTimeMillis();
            if (remainMs <= 0L) {
                promptAtStart(c, o.id, true);
                return;
            }
            int minutes = (int) Math.max(1L, (remainMs + 30_000L) / 60_000L);
            int notificationId = promptNotificationId(o.id);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            int requestBase = 20000 + (int) (o.id % 1000000L);

            Intent start = new Intent(c, MainActivity.class);
            start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            start.putExtra(EXTRA_START_OCCURRENCE, o.id);
            PendingIntent startPi = PendingIntent.getActivity(c, requestBase, start, flags);

            Intent snooze = new Intent(c, PlanReminderReceiver.class);
            snooze.setAction(PlanReminders.ACTION_SNOOZE_ADVANCE);
            snooze.putExtra(EXTRA_PROMPT_NOTIFICATION_ID, notificationId);
            snooze.putExtra(PlanReminders.EXTRA_OCCURRENCE_ID, o.id);
            PendingIntent snoozePi = PendingIntent.getBroadcast(c, requestBase + 2, snooze, flags);

            Notification.Builder b = builder(c);
            b.setSmallIcon(android.R.drawable.ic_lock_lock)
                    .setContentTitle(Lang.t("计划即将开始：") + o.title)
                    .setContentText(Lang.t("还有 ") + minutes
                            + Lang.t(" 分钟开始；不会自动锁机，由你决定是否开始。"))
                    .setAutoCancel(true)
                    .setContentIntent(mainIntent(c))
                    .addAction(android.R.drawable.ic_media_play, Lang.t("开始"), startPi)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                            Lang.t("稍后 5 分钟"), snoozePi);
            notify(c, notificationId, b);
        } catch (Exception ignored) {
        }
    }

    public static void tickActive(Context c) {
        handleActive(c, Db.get(c));
    }

    /**
     * Restore the countdown/end alarm after reboot, app upgrade or a wall-clock change.
     * Timers are not persisted by AlarmManager, so an ACTIVE timed session must be re-armed
     * without altering its accumulated focus time. Paused/away sessions keep their own flow.
     */
    public static void reconcileSessionAlarms(Context c) {
        try {
            Db db = Db.get(c);
            Db.Session s = db.activeSession();
            if (s == null) {
                cancelEndAlarm(c);
                return;
            }
            int action = SessionRecoveryPolicy.decide(s.status, s.plannedEnd, System.currentTimeMillis());
            if (action == SessionRecoveryPolicy.END_NOW) {
                handleActive(c, db);
            } else if (action == SessionRecoveryPolicy.SCHEDULE_END) {
                scheduleEndAlarm(c, s.plannedEnd);
            } else {
                cancelEndAlarm(c);
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean handleActive(Context c, Db db) {
        Db.Session s = db.activeSession();
        if (s == null) return false;
        long now = System.currentTimeMillis();
        if (STATUS_AWAY.equals(s.status) || "PAUSED".equals(s.status)) return true;
        if (s.plannedEnd > 0L && now >= s.plannedEnd) {
            finish(db, c, s, Util.STATUS_DONE, Lang.t("按计划结束"),
                    FocusFlow.CAT_ON_PLAN, "", FocusFlow.KIND_AUTO, true);
        } else if (s.plannedEnd > 0L) {
            scheduleEndAlarm(c, s.plannedEnd);
        }
        return true;
    }

    /** Set after a focus session ends without marking its linked plan complete. */
    public static long takePendingPlanConfirm(Context c) {
        if (c == null) return -1L;
        try {
            android.content.SharedPreferences p = c.getSharedPreferences("shoujie", Context.MODE_PRIVATE);
            long id = p.getLong("pending_plan_confirm_occurrence", -1L);
            if (id > 0L) p.edit().remove("pending_plan_confirm_occurrence").apply();
            return id;
        } catch (Exception e) {
            return -1L;
        }
    }

    private static void finish(Db db, Context c, Db.Session s, String occurrenceStatus, String reason,
                               String category, String note, String kind, boolean natural) {
        long now = System.currentTimeMillis();
        if ("ACTIVE".equals(s.status) && s.segmentStart > 0) {
            s.accumulated += Math.max(0, now - s.segmentStart);
        }
        s.segmentStart = 0;
        s.pauseUntil = 0;
        s.status = "ENDED";
        s.endedAt = now;
        s.endReason = reason;
        String finalCategory = natural ? FocusFlow.CAT_ON_PLAN : FocusFlow.normalize(category);
        String finalNote = note == null ? "" : note;
        s.interruptCategory = finalCategory;
        if (!finalNote.isEmpty()) s.note = finalNote;
        db.updateSession(s);
        db.updateOccurrence(s.occurrenceId, occurrenceStatus, s.accumulated / 1000L);
        try {
            Db.Occurrence linked = db.getOccurrence(s.occurrenceId);
            android.content.SharedPreferences p =
                    c.getSharedPreferences("shoujie", Context.MODE_PRIVATE);
            if (linked != null && !Util.TIME_CHECKIN.equals(linked.timeType)
                    && Util.STATUS_PENDING.equals(linked.status)) {
                p.edit().putLong("pending_plan_confirm_occurrence", linked.id).apply();
            } else {
                p.edit().remove("pending_plan_confirm_occurrence").apply();
            }
        } catch (Exception ignored) {
        }
        db.insertInterruption(s.id, s.occurrenceId, s.date,
                natural ? FocusFlow.KIND_AUTO
                        : (kind == null || kind.isEmpty() ? FocusFlow.KIND_END : kind),
                finalCategory, finalNote, now);
        PlanReminders.rescheduleAll(c);
        db.logEvent("END", now, s.occurrenceId, reason);
        cancelEndAlarm(c);
        LockOverlay.hide();
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(2000);
        } catch (Exception ignored) {
        }
        String letter = "";
        try {
            Growth.snapshot(c);
            Growth.Reward gr = new Growth.Reward();
            gr.kind = Growth.KIND_FOCUS;
            gr.seconds = s.accumulated / 1000L;
            letter = Growth.letter(c, gr);
            Growth.setUnreadLetter(c, letter);
        } catch (Exception ignored) {
        }
        notifyEnd(c, s, letter);
        FocusGuardService.sync(c);
        WidgetSupport.updateAll(c);
        try {
            PomodoroManager.onFocusEnded(c, s, natural);
        } catch (Exception ignored) {
        }
    }

    public static int promptNotificationId(long occurrenceId) {
        return 6000 + (int) (occurrenceId % 1000000L);
    }

    public static void cancelPromptNotification(Context c, long occurrenceId) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(promptNotificationId(occurrenceId));
        } catch (Exception ignored) {
        }
    }

    private static void notifyStartPrompt(Context c, Db.Occurrence o, boolean missed) {
        int notificationId = promptNotificationId(o.id);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        int requestBase = 20000 + (int) (o.id % 1000000L);

        Intent start = new Intent(c, MainActivity.class);
        start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        start.putExtra(EXTRA_START_OCCURRENCE, o.id);
        PendingIntent startPi = PendingIntent.getActivity(c, requestBase, start, flags);

        Intent skip = new Intent(c, SessionAlarmReceiver.class);
        skip.setAction(ACTION_SNOOZE_PROMPT);
        skip.putExtra(EXTRA_PROMPT_NOTIFICATION_ID, notificationId);
        skip.putExtra(EXTRA_PROMPT_OCCURRENCE_ID, o.id);
        PendingIntent skipPi = PendingIntent.getBroadcast(c, requestBase + 1, skip, flags);

        Notification.Builder b = builder(c);
        String startTitle = missed
                ? String.format(Lang.t("错过提醒：现在开始%s吗？"), o.title)
                : String.format(Lang.t("现在开始%s吗？"), o.title);
        b.setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle(startTitle)
                .setContentText(missed
                        ? Lang.t("计划时间已到，仍在计划时段内。不会自动锁机，由你决定是否开始。")
                        : Lang.t("计划时间到了。不会自动锁机，由你决定是否开始。"))
                .setAutoCancel(true)
                .setContentIntent(mainIntent(c))
                .addAction(android.R.drawable.ic_media_play, Lang.t("开始"), startPi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, Lang.t("稍后 5 分钟"), skipPi);
        notify(c, notificationId, b);
    }

    private static void notifyStart(Context c, Db.Session s) {
        Notification.Builder b = builder(c);
        String pomoBadge = PomodoroManager.focusBadge(c, s);
        b.setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle(Lang.t("开始专注：") + s.title)
                .setContentText(pomoBadge.isEmpty() ? Lang.t("守界正在守护你的时间")
                        : pomoBadge + " · " + Lang.t("守界正在守护你的时间"))
                .setOngoing(true)
                .setContentIntent(countdownIntent(c))
                .setUsesChronometer(true);
        if (s.plannedEnd > 0L) {
            b.setWhen(s.plannedEnd);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                b.setChronometerCountDown(true);
            }
        } else {
            b.setWhen(s.startedAt);
        }
        if (!Util.MODE_DEEP.equals(s.lockMode)) {
            b.addAction(android.R.drawable.ic_media_pause, Lang.t("暂停"),
                    actionIntent(c, ACTION_PAUSE, 4));
        }
        if (s.plannedEnd > 0L) {
            b.addAction(android.R.drawable.ic_menu_add, Lang.t("延长 5 分钟"),
                    actionIntent(c, ACTION_EXTEND, 5));
        }
        b.addAction(android.R.drawable.ic_menu_edit, Lang.t("记个念头"),
                thoughtIntent(c));
        b.addAction(android.R.drawable.ic_menu_close_clear_cancel, Lang.t("提前结束"),
                actionIntent(c, ACTION_END, 6));
        notify(c, 2000, b);
        FocusGuardService.sync(c);
    }

    private static void notifyEnd(Context c, Db.Session s, String letter) {
        Notification.Builder b = builder(c);
        String fallback = Lang.t("已记录 ") + Util.formatDuration(s.accumulated / 1000L);
        try {
            String growth = Growth.focusFeedback(c, s.accumulated / 1000L);
            if (growth != null && !growth.isEmpty()) fallback += " · " + growth;
        } catch (Exception ignored) {
        }
        int waitingThoughts = ThoughtInbox.pendingCount(c);
        if (waitingThoughts > 0) {
            fallback += " · " + Lang.t("还有 ") + waitingThoughts + Lang.t(" 个念头待处理");
        }
        String shown = QuietMode.endNotificationText(QuietMode.gentle(c), fallback, letter);
        b.setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle(Lang.t("本次专注结束：") + s.title)
                .setContentText(shown)
                .setAutoCancel(true)
                .setContentIntent(mainIntent(c));
        if (letter != null && !letter.isEmpty() && !QuietMode.gentle(c)) {
            try {
                b.setStyle(new Notification.BigTextStyle().bigText(letter + "\n" + fallback));
            } catch (Exception ignored) {
            }
        }
        try {
            Intent note = new Intent(c, MainActivity.class);
            note.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            note.putExtra(FocusFlowDialogs.EXTRA_NOTE_SESSION, s.id);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            PendingIntent notePi = PendingIntent.getActivity(c, 7, note, flags);
            b.addAction(android.R.drawable.ic_menu_edit, Lang.t("记录备注"), notePi);
            PendingIntent sheepPi = PendingIntent.getActivity(c, 8,
                    WidgetSupport.openTabIntent(c, MainActivity.TAB_ME), flags);
            b.addAction(android.R.drawable.ic_menu_view, Lang.t("查看小羊"), sheepPi);
            Intent repeat = new Intent(c, WidgetQuickStartActivity.class);
            repeat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            boolean repeatOpen = Util.isOpenEnded(s);
            long repeatMs = s.plannedEnd > 0L ? Math.max(60_000L, s.plannedEnd - s.startedAt)
                    : Math.max(60_000L, s.accumulated);
            repeat.putExtra(WidgetSupport.EXTRA_QUICK_MODE,
                    repeatOpen ? WidgetSupport.QUICK_OPEN : WidgetSupport.QUICK_COUNTDOWN);
            repeat.putExtra(WidgetSupport.EXTRA_QUICK_MINUTES,
                    (int) Math.max(1L, repeatMs / 60_000L));
            repeat.putExtra(WidgetSupport.EXTRA_REPEAT_TITLE, s.title);
            Db.Occurrence repOcc = Db.get(c).getOccurrence(s.occurrenceId);
            repeat.putExtra(WidgetSupport.EXTRA_REPEAT_CATEGORY,
                    repOcc == null ? -1L : repOcc.categoryId);
            repeat.putExtra(WidgetSupport.EXTRA_REPEAT_LOCK_MODE,
                    s.lockMode == null ? "" : s.lockMode);
            repeat.putExtra(WidgetSupport.EXTRA_REPEAT_WHITELIST,
                    repOcc == null || repOcc.whitelist == null ? "" : repOcc.whitelist);
            PendingIntent repeatPi = PendingIntent.getActivity(c, 9, repeat, flags);
            b.addAction(android.R.drawable.ic_media_play, Lang.t("再来一次"), repeatPi);
        } catch (Exception ignored) {
        }
        notify(c, 2001, b);
    }

    @SuppressWarnings("deprecation")
    private static Notification.Builder builder(Context c) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return new Notification.Builder(c, App.CHANNEL_ID);
        }
        return new Notification.Builder(c);
    }

    private static PendingIntent countdownIntent(Context c) {
        Intent i = new Intent(c, CountdownActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c, 2, i, flags);
    }

    private static PendingIntent resumeIntent(Context c) {
        Intent i = new Intent(c, SessionAlarmReceiver.class);
        i.setAction(ACTION_RESUME);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, 3, i, flags);
    }

    private static PendingIntent actionIntent(Context c, String action, int requestCode) {
        Intent i = new Intent(c, SessionAlarmReceiver.class);
        i.setAction(action);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, requestCode, i, flags);
    }

    private static PendingIntent mainIntent(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c, 0, i, flags);
    }

    private static PendingIntent thoughtIntent(Context c) {
        Intent i = ThoughtInboxActivity.captureIntent(c);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_HISTORY);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c, 10, i, flags);
    }

    private static void notify(Context c, int id, Notification.Builder b) {
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(id, b.build());
        } catch (Exception ignored) {
        }
    }

    private static void scheduleEndAlarm(Context c, long plannedEnd) {
        try {
            if (plannedEnd <= 0L) return;
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, SessionAlarmReceiver.class);
            i.setAction("com.shoujie.app.SESSION_END");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(c, 404, i, flags);
            // A backup wake-up in case the accessibility service/process is not running.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, plannedEnd + 1500L, pi);
        } catch (Exception ignored) {
        }
    }

    private static void cancelEndAlarm(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, SessionAlarmReceiver.class);
            i.setAction("com.shoujie.app.SESSION_END");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(c, 404, i, flags);
            am.cancel(pi);
        } catch (Exception ignored) {
        }
    }
}
