package com.shoujie.app;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/**
 * 时间段计划提醒的接收器：
 * - 开机 / 应用更新 / 系统时间或时区变化：重排并补发一次错过的提醒；
 * - 午夜 rollover：ensureDay 次日并重排；
 * - 计划提醒触发：提前提醒或到点提醒，触发前再次检查计划状态与时段；
 * - 提前提醒的“稍后 5 分钟”：5 分钟后重新判断（仍在开始前→再次提前提醒；已到时段→到点提醒）。
 */
public class PlanReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null || intent.getAction() == null) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        String action = intent.getAction();
        try {
            if (PlanReminders.ACTION_REMIND.equals(action)) {
                handleReminder(app, intent);
            } else if (PlanReminders.ACTION_SNOOZE_ADVANCE.equals(action)) {
                handleSnoozeAdvance(app, intent);
            } else if (PlanReminders.ACTION_SNOOZE_DUE.equals(action)) {
                handleSnoozeDue(app, intent);
            } else if (PlanReminders.ACTION_DAY_ROLLOVER.equals(action)) {
                PlanReminders.rescheduleAll(app);
            } else if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                    || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                    || Intent.ACTION_TIME_CHANGED.equals(action)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
                LockManager.reconcileSessionAlarms(app);
                PlanReminders.catchUp(app);
                FocusAutomation.rescheduleAll(app);
            }
        } catch (Throwable ignored) {
        }
    }

    private void handleReminder(Context app, Intent intent) {
        long id = intent.getLongExtra(PlanReminders.EXTRA_OCCURRENCE_ID, -1L);
        if (id <= 0L) return;
        String kind = intent.getStringExtra(PlanReminders.EXTRA_KIND);
        int offset = intent.getIntExtra(PlanReminders.EXTRA_OFFSET, 0);
        Db db = Db.get(app);
        Db.Occurrence o = db.getOccurrence(id);
        long now = System.currentTimeMillis();
        if (o == null || !Util.STATUS_PENDING.equals(o.status)
                || !Util.TIME_RANGE.equals(o.timeType)) {
            // 已完成 / 已开始 / 已删除 / 已跳过：静默取消通知与后续提醒。
            LockManager.cancelPromptNotification(app, id);
            return;
        }
        long start = Util.dateToEpoch(o.date, o.startMin);
        long end = Util.dateToEpoch(o.date, o.endMin);
        if (now >= end) {
            // 已超出结束时间：静默取消。
            LockManager.cancelPromptNotification(app, id);
            return;
        }
        if (PlanReminders.KIND_START.equals(kind)) {
            // 到点提醒：reminded 原子去重，与 LockManager.tick 的旧逻辑不会重复。
            LockManager.promptAtStart(app, id, false);
            return;
        }
        if (PlanReminders.KIND_OFFSET.equals(kind)) {
            if (now >= start) {
                // 闹钟被系统延迟到开始之后：转交到点提醒（同样有 reminded 去重）。
                LockManager.promptAtStart(app, id, false);
                return;
            }
            // 超过结束时间已在上方拦住；开始前才发提前提醒。
            boolean claimed = db.claimRemindToken(id, "o" + offset);
            if (claimed) LockManager.notifyAdvanceReminder(app, o);
            // 链式安排下一个提醒（下一个提前偏移或到点提醒）。
            PlanReminders.scheduleOccurrence(app, id);
        }
    }

    private void handleSnoozeAdvance(Context app, Intent intent) {
        int notificationId = intent.getIntExtra(LockManager.EXTRA_PROMPT_NOTIFICATION_ID, -1);
        if (notificationId > 0) {
            try {
                NotificationManager nm =
                        (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(notificationId);
            } catch (Exception ignored) {
            }
        }
        long id = intent.getLongExtra(PlanReminders.EXTRA_OCCURRENCE_ID, -1L);
        if (id > 0L) PlanReminders.scheduleSnooze(app, id);
        try {
            Toast.makeText(app, Lang.t("5 分钟后再次提醒"), Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
        }
    }

    private void handleSnoozeDue(Context app, Intent intent) {
        long id = intent.getLongExtra(PlanReminders.EXTRA_OCCURRENCE_ID, -1L);
        if (id <= 0L) return;
        try {
            NotificationManager nm =
                    (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(LockManager.promptNotificationId(id));
        } catch (Exception ignored) {
        }
        Db db = Db.get(app);
        Db.Occurrence o = db.getOccurrence(id);
        if (o == null || !Util.STATUS_PENDING.equals(o.status)
                || !Util.TIME_RANGE.equals(o.timeType)) return;
        long now = System.currentTimeMillis();
        long start = Util.dateToEpoch(o.date, o.startMin);
        long end = Util.dateToEpoch(o.date, o.endMin);
        if (now >= end) return;
        if (now < start) {
            // 仍在开始前：再次显示提前提醒（用户主动点的稍后，不再占用 token）。
            LockManager.notifyAdvanceReminder(app, o);
        } else {
            // 已进入计划时段：转为到点提醒；若到点提醒已经发过，reminded 会去重。
            LockManager.promptAtStart(app, id, false);
        }
    }
}
