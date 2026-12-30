package com.shoujie.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** Schedules user-authored focus prompts. They ask before focusing; they never auto-lock. */
public final class FocusAutomation {
    public static final String ACTION_RULE = "com.shoujie.app.action.FOCUS_RULE";
    public static final String EXTRA_RULE_ID = "rule_id";

    private FocusAutomation() {
    }

    public static void rescheduleAll(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        List<FocusBoundaryStore.Rule> rules = FocusBoundaryStore.rules(app);
        for (FocusBoundaryStore.Rule r : rules) {
            PendingIntent pi = pendingIntent(app, r.id);
            am.cancel(pi);
            if (!r.enabled) continue;
            long next = FocusBoundaryPolicy.nextTrigger(System.currentTimeMillis(),
                    r.minuteOfDay, r.daysMask, TimeZone.getDefault());
            if (next <= 0L) continue;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        && !am.canScheduleExactAlarms()) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, next, pi);
                }
            } catch (SecurityException ignored) {
                // Exact alarm permission can be revoked at any time; the inexact fallback is softer anyway.
                try {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
                } catch (Exception ignoredAgain) {
                }
            }
        }
    }

    private static PendingIntent pendingIntent(Context app, long ruleId) {
        Intent intent = new Intent(app, FocusRuleReceiver.class).setAction(ACTION_RULE)
                .setData(Uri.parse("shoujie://focus-rule/" + ruleId))
                .putExtra(EXTRA_RULE_ID, ruleId);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(app, (int) (ruleId % 1000000000L), intent, flags);
    }

    public static Intent quickStartIntent(Context c, FocusBoundaryStore.Rule r) {
        Intent intent = new Intent(c, WidgetQuickStartActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra(WidgetSupport.EXTRA_QUICK_MODE, WidgetSupport.QUICK_COUNTDOWN);
        intent.putExtra(WidgetSupport.EXTRA_QUICK_MINUTES,
                Math.max(1, Math.min(180, r.durationMin)));
        intent.putExtra(WidgetSupport.EXTRA_REPEAT_TITLE,
                r.title == null || r.title.trim().isEmpty() ? Lang.t("定时专注") : r.title.trim());
        intent.putExtra(WidgetSupport.EXTRA_REPEAT_CATEGORY, r.categoryId);
        return intent;
    }

    public static int notificationId(long ruleId) {
        return 71000 + (int) Math.abs(ruleId % 1000L);
    }

    public static FocusBoundaryStore.Rule findRule(Context c, long id) {
        for (FocusBoundaryStore.Rule r : FocusBoundaryStore.rules(c)) {
            if (r.id == id) return r;
        }
        return null;
    }
}
