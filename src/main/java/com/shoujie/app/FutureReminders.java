package com.shoujie.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 未来倒计时的本地提醒：每个事件只挂一个下一次提醒的闹钟。 */
public final class FutureReminders {
    public static final String ACTION_REMIND = "com.shoujie.app.action.FUTURE_REMIND";
    public static final String EXTRA_EVENT_ID = "future_event_id";
    public static final String EXTRA_OCCURRENCE = "future_occurrence";
    public static final String EXTRA_OFFSET = "future_offset";

    private FutureReminders() {
    }

    public static void rescheduleAll(Context context) {
        if (context == null) return;
        try {
            List<Db.FutureEvent> events = Db.get(context).futureEvents();
            for (Db.FutureEvent e : events) scheduleEvent(context, e);
        } catch (Exception ignored) {
        }
    }

    public static void scheduleEvent(Context context, Db.FutureEvent e) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        try {
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            int req = requestCode(e == null ? -1L : e.id);
            Intent intent = new Intent(app, FutureReminderReceiver.class);
            intent.setAction(ACTION_REMIND);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent old = PendingIntent.getBroadcast(app, req, intent, flags);
            am.cancel(old);
            if (e == null || e.id <= 0 || e.archived || e.remindDays == null
                    || e.remindDays.trim().isEmpty()) return;
            Reminder r = nextReminder(e, System.currentTimeMillis());
            if (r == null) return;
            intent.putExtra(EXTRA_EVENT_ID, e.id);
            intent.putExtra(EXTRA_OCCURRENCE, r.occurrenceDate);
            intent.putExtra(EXTRA_OFFSET, r.offset);
            PendingIntent pi = PendingIntent.getBroadcast(app, req, intent, flags);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, r.at, pi);
        } catch (Exception ignored) {
        }
    }

    public static void cancel(Context context, long eventId) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        try {
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent intent = new Intent(app, FutureReminderReceiver.class);
            intent.setAction(ACTION_REMIND);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(app, requestCode(eventId), intent, flags);
            am.cancel(pi);
        } catch (Exception ignored) {
        }
    }

    public static Set<Integer> parseDays(String csv) {
        Set<Integer> set = new HashSet<>();
        if (csv == null) return set;
        for (String part : csv.split(",")) {
            try {
                int d = Integer.parseInt(part.trim());
                if (d >= 0 && d <= 365) set.add(d);
            } catch (Exception ignored) {
            }
        }
        return set;
    }

    public static String joinDays(Set<Integer> days) {
        if (days == null || days.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (int d : FutureCalc.REMINDER_PRESETS) {
            if (!days.contains(d)) continue;
            if (b.length() > 0) b.append(',');
            b.append(d);
        }
        return b.toString();
    }

    public static final class Reminder {
        public final long at;
        public final String occurrenceDate;
        public final int offset;

        Reminder(long at, String occurrenceDate, int offset) {
            this.at = at;
            this.occurrenceDate = occurrenceDate;
            this.offset = offset;
        }
    }

    /** 找到 fromMillis 之后最近的一次提醒；重复事件会滚动到下一次发生。 */
    public static Reminder nextReminder(Db.FutureEvent e, long fromMillis) {
        if (e == null || e.date == null || e.date.isEmpty() || e.archived) return null;
        Set<Integer> days = parseDays(e.remindDays);
        if (days.isEmpty()) return null;
        String d = FutureCalc.occurrenceOnOrAfter(e, Util.today());
        if (d.isEmpty()) return null;
        for (int guard = 0; guard < 400 && !d.isEmpty(); guard++) {
            long bestAt = Long.MAX_VALUE;
            int bestOffset = -1;
            for (int offset : days) {
                long at = FutureCalc.reminderAt(e, d, offset);
                if (at > fromMillis && at < bestAt) {
                    bestAt = at;
                    bestOffset = offset;
                }
            }
            if (bestOffset >= 0) return new Reminder(bestAt, d, bestOffset);
            if (!FutureCalc.isRepeating(e)) break;
            d = FutureCalc.occurrenceOnOrAfter(e, Util.shiftDate(d, 1));
        }
        return null;
    }

    public static void onAlarm(Context context, long eventId, String occurrenceDate, int offset) {
        Db.FutureEvent e = null;
        try {
            e = Db.get(context).futureEvent(eventId);
        } catch (Exception ignored) {
        }
        if (e == null || e.archived) return;
        Set<Integer> days = parseDays(e.remindDays);
        if (!days.contains(offset)) return;
        if (occurrenceDate == null || !FutureCalc.occursOnDate(e, occurrenceDate)) return;
        showNotification(context, e, occurrenceDate);
        scheduleEvent(context, e);
    }

    private static void showNotification(Context context, Db.FutureEvent e, String occurrenceDate) {
        try {
            Context app = context.getApplicationContext();
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
            Intent open = new Intent(app, FutureEditActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            open.putExtra("event_id", e.id);
            PendingIntent content = PendingIntent.getActivity(app, requestCode(e.id), open, flags);
            Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? new Notification.Builder(app, App.CHANNEL_ID_FUTURE)
                    : new Notification.Builder(app);
            b.setSmallIcon(R.drawable.ic_nav_calendar)
                    .setContentTitle(Lang.t("未来倒计时提醒"))
                    .setContentText(e.title + " · " + FutureCalc.countdownText(occurrenceDate))
                    .setStyle(new Notification.BigTextStyle().bigText(
                            Lang.t("未来倒计时提醒") + "\n" + e.title
                                    + "\n" + FutureCalc.countdownText(occurrenceDate)))
                    .setAutoCancel(true)
                    .setContentIntent(content)
                    .setCategory(Notification.CATEGORY_REMINDER);
            nm.notify(notificationId(e.id), b.build());
        } catch (Throwable ignored) {
        }
    }

    private static int requestCode(long eventId) {
        return 70000 + (int) (Math.abs(eventId) % 1000000L);
    }

    private static int notificationId(long eventId) {
        return 8000 + (int) (Math.abs(eventId) % 1000000L);
    }
}
