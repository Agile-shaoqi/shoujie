package com.shoujie.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Delivers a gentle "time to focus?" prompt at a user-selected time. */
public class FocusRuleReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null
                || !FocusAutomation.ACTION_RULE.equals(intent.getAction())) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        long id = intent.getLongExtra(FocusAutomation.EXTRA_RULE_ID, 0L);
        try {
            FocusBoundaryStore.Rule rule = FocusAutomation.findRule(app, id);
            if (rule != null && rule.enabled) {
                NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    String title = Lang.t("该专注了") + " · " + (rule.title == null || rule.title.trim().isEmpty()
                            ? Lang.t("定时专注") : rule.title.trim());
                    String detail = String.format(Lang.t("现在开始 %d 分钟吗？不会自动锁机，先确认再开始。"),
                            Math.max(1, Math.min(180, rule.durationMin)));
                    PendingIntent pi = PendingIntent.getActivity(app, 2200 + (int) (id % 1000L),
                            FocusAutomation.quickStartIntent(app, rule), pendingFlags());
                    Notification.Builder b = Build.VERSION.SDK_INT >= 26
                            ? new Notification.Builder(app, App.CHANNEL_ID) : new Notification.Builder(app);
                    b.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                            .setContentTitle(title)
                            .setContentText(detail)
                            .setStyle(new Notification.BigTextStyle().bigText(detail))
                            .setAutoCancel(true)
                            .setContentIntent(pi);
                    if (Build.VERSION.SDK_INT < 26) {
                        b.setPriority(Notification.PRIORITY_HIGH);
                    }
                    nm.notify(FocusAutomation.notificationId(id), b.build());
                }
            }
            FocusAutomation.rescheduleAll(app);
        } catch (Throwable ignored) {
        }
    }

    private static int pendingFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return flags;
    }
}
