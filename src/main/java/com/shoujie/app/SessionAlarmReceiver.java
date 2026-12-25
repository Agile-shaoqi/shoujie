package com.shoujie.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.app.NotificationManager;
import android.widget.Toast;

public class SessionAlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null && PomodoroManager.ACTION_START_BREAK.equals(intent.getAction())) {
            try {
                PomodoroManager.startBreak(context);
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && PomodoroManager.ACTION_SKIP_BREAK.equals(intent.getAction())) {
            try {
                PomodoroManager.skipBreak(context);
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && PomodoroManager.ACTION_STOP.equals(intent.getAction())) {
            try {
                PomodoroManager.stop(context);
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && PomodoroManager.ACTION_BREAK_END.equals(intent.getAction())) {
            try {
                PomodoroManager.onBreakEnd(context);
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && LockManager.ACTION_PAUSE.equals(intent.getAction())) {
            boolean paused = false;
            try {
                paused = LockManager.pause(context, FocusFlow.CAT_UNKNOWN, Lang.t("通知栏暂停"));
            } catch (Exception ignored) {
            }
            try {
                Toast.makeText(context,
                        paused ? Lang.t("已暂停专注") : Lang.t("现在无法暂停专注"),
                        Toast.LENGTH_SHORT).show();
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && LockManager.ACTION_END.equals(intent.getAction())) {
            try {
                LockManager.emergencyEnd(context, Lang.t("通知栏提前结束"));
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && LockManager.ACTION_EXTEND.equals(intent.getAction())) {
            boolean extended = false;
            try {
                extended = LockManager.extendFiveMinutes(context);
            } catch (Exception ignored) {
            }
            try {
                Toast.makeText(context,
                        extended ? Lang.t("已延长 5 分钟") : Lang.t("当前不能延长专注"),
                        Toast.LENGTH_SHORT).show();
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && LockManager.ACTION_SNOOZE_PROMPT.equals(intent.getAction())) {
            try {
                int id = intent.getIntExtra(LockManager.EXTRA_PROMPT_NOTIFICATION_ID, -1);
                NotificationManager nm =
                        (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && id > 0) nm.cancel(id);
                LockManager.snoozeStartPrompt(context,
                        intent.getLongExtra(LockManager.EXTRA_PROMPT_OCCURRENCE_ID, -1L));
            } catch (Exception ignored) {
            }
            try {
                Toast.makeText(context, Lang.t("5 分钟后再次提醒"), Toast.LENGTH_SHORT).show();
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && LockManager.ACTION_PROMPT_SNOOZE_DUE.equals(intent.getAction())) {
            try {
                long id = intent.getLongExtra(LockManager.EXTRA_PROMPT_OCCURRENCE_ID, -1L);
                if (id > 0L) Db.get(context).clearReminded(id);
                LockManager.tick(context);
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && LockManager.ACTION_RESUME.equals(intent.getAction())) {
            boolean resumed = false;
            try {
                resumed = LockManager.resume(context);
            } catch (Exception ignored) {
            }
            try {
                Toast.makeText(context,
                        resumed ? Lang.t("已继续专注") : Lang.t("当前没有暂停或暂离中的专注"),
                        Toast.LENGTH_SHORT).show();
            } catch (Exception ignored) {
            }
            return;
        }
        if (intent != null && LockManager.ACTION_DISMISS_PROMPT.equals(intent.getAction())) {
            try {
                int id = intent.getIntExtra(LockManager.EXTRA_PROMPT_NOTIFICATION_ID, -1);
                NotificationManager nm =
                        (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null && id > 0) nm.cancel(id);
            } catch (Exception ignored) {
            }
            return;
        }
        try {
            LockManager.tick(context);
        } catch (Exception ignored) {
        }
    }
}
