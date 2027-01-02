package com.shoujie.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Keeps a lock-enabled focus session visible to the system while it is active.
 * The service is deliberately low-priority and silent; it only protects the
 * session from being treated as an empty cached process and re-arms alarms.
 */
public final class FocusGuardService extends Service {
    private static final String CHANNEL = "shoujie_focus_guard";
    private static final int NOTIFICATION_ID = 8712;
    private static final long HEARTBEAT_MS = 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable heartbeat = new Runnable() {
        @Override public void run() {
            Db.Session s = Db.get(FocusGuardService.this).activeSession();
            if (s == null || !Util.isLockMode(s.lockMode)) {
                stopSelf();
                return;
            }
            LockManager.reconcileSessionAlarms(FocusGuardService.this);
            publish(s);
            handler.postDelayed(this, HEARTBEAT_MS);
        }
    };

    /** Start for a lock-enabled session, stop when no such session remains. */
    public static void sync(Context context) {
        if (context == null) return;
        try {
            Context app = context.getApplicationContext();
            Db.Session s = Db.get(app).activeSession();
            Intent i = new Intent(app, FocusGuardService.class);
            if (s != null && Util.isLockMode(s.lockMode)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(i);
                else app.startService(i);
            } else {
                app.stopService(i);
            }
        } catch (Throwable ignored) {
            // A foreground-service start can be refused by aggressive ROMs;
            // the normal alarm/overlay/session path still works without it.
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Db.Session s = Db.get(this).activeSession();
        if (s == null || !Util.isLockMode(s.lockMode)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        publish(s);
        handler.removeCallbacks(heartbeat);
        handler.postDelayed(heartbeat, HEARTBEAT_MS);
        return START_STICKY;
    }

    private void publish(Db.Session s) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL,
                    Lang.t("专注守护"), NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(Lang.t("保持正在进行中的锁机专注稳定运行"));
            channel.setShowBadge(false);
            channel.enableVibration(false);
            channel.setSound(null, null);
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(this, CountdownActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 8712, open, flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentTitle(Lang.t("守界正在守护这段专注"))
                .setContentText(Lang.t("锁机保护运行中，结束或暂停后自动收回。"))
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            b.setColor(0xFF204D43);
            b.setGroup("shoujie_focus");
        }
        try {
            startForeground(NOTIFICATION_ID, b.build());
        } catch (Throwable ignored) {
        }
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(heartbeat);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
