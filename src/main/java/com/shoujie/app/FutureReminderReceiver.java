package com.shoujie.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 未来倒计时提醒闹钟与开机/系统时间变化后的重排。 */
public class FutureReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String action = intent.getAction();
        if (FutureReminders.ACTION_REMIND.equals(action)) {
            FutureReminders.onAlarm(context,
                    intent.getLongExtra(FutureReminders.EXTRA_EVENT_ID, -1L),
                    intent.getStringExtra(FutureReminders.EXTRA_OCCURRENCE),
                    intent.getIntExtra(FutureReminders.EXTRA_OFFSET, -1));
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            FutureReminders.rescheduleAll(context);
            // A package update or reboot may leave old widget bitmaps in the launcher.
            WidgetSupport.updateAll(context);
        }
    }
}
