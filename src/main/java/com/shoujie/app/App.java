package com.shoujie.app;

import android.app.Activity;
import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Bundle;
import android.os.Build;

import java.util.List;

public class App extends Application {
    public static final String CHANNEL_ID = "focus";
    public static final String CHANNEL_ID_FUTURE = "future_reminder";

    @Override
    public void onCreate() {
        super.onCreate();
        Lang.init(this);
        Anim.refreshSystem(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                Lang.installLocalizer(activity);
            }

            @Override
            public void onActivityStarted(Activity activity) {
            }

            @Override
            public void onActivityResumed(Activity activity) {
                Anim.refreshSystem(activity);
                if (activity instanceof ShoujieActivity
                        && ((ShoujieActivity) activity).ensureThemeCurrent()) {
                    return;
                }
                Skin.applyActivitySkin(activity);
                Lang.localizeActivity(activity);
            }

            @Override
            public void onActivityPaused(Activity activity) {
            }

            @Override
            public void onActivityStopped(Activity activity) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
            }
        });
        createChannel();
        try {
            // A deletion is only final after its 10-second undo window.
            Db.get(this).purgeDeleted(System.currentTimeMillis() - 10000L);
            // Future-card undo is page-local; once the process restarts, finish cleanup.
            List<String> covers = Db.get(this).purgeDeletedFutureEvents(System.currentTimeMillis());
            for (String cover : covers) FutureCovers.delete(this, cover);
        } catch (Exception ignored) {
        }
        LockManager.reconcileSessionAlarms(this);
        FutureReminders.rescheduleAll(this);
        FocusAutomation.rescheduleAll(this);
        // Re-render existing widgets so a new build's rounded background is applied
        // even if the launcher still holds an older RemoteViews bitmap.
        WidgetSupport.updateAll(this);
        ShortcutSync.sync(this);
    }

    public void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, Lang.t("专注提醒"), NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription(Lang.t("时间段计划到点询问、专注开始和结束提示"));
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
            NotificationChannel future = new NotificationChannel(
                    CHANNEL_ID_FUTURE, Lang.t("未来倒计时提醒"), NotificationManager.IMPORTANCE_DEFAULT);
            future.setDescription(Lang.t("提前提醒你即将到来的未来倒计时"));
            future.enableVibration(false);
            nm.createNotificationChannel(future);
        }
    }
}
