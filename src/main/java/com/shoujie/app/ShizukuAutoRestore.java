package com.shoujie.app;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import rikka.shizuku.Shizuku;

/**
 * Optional Shizuku integration: when accessibility has been removed by the system,
 * add Shoujie's own accessibility service back with one previously granted Shizuku
 * permission. No other system setting is modified.
 */
public final class ShizukuAutoRestore {
    public interface Callback {
        void onShizukuStateChanged();
        void onShizukuPermissionResult(boolean granted);
        void onShizukuRepairFinished(boolean success, boolean userInitiated);
    }

    private static final String TAG = "ShoujieShizuku";
    private static final String PREFS = "shoujie";
    private static final String KEY_ENABLED = "shizuku_auto_restore";
    private static final int PERMISSION_REQUEST_CODE = 29381;
    private static final long AUTO_RETRY_MS = 2000L;
    private static final long BIND_TIMEOUT_MS = 15000L;

    private static final boolean SUPPORTED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O;

    private static Context appContext;
    private static Handler main;
    private static Callback callback;
    private static boolean initialized;
    private static boolean ready;
    private static IAccessibilityRepair remote;
    private static boolean binding;
    private static boolean repairing;
    private static boolean pendingUserInitiated;
    private static long lastAutoAttempt;
    private static Shizuku.UserServiceArgs serviceArgs;
    private static ServiceConnection connection;

    private static final Runnable BIND_TIMEOUT = () -> {
        if (binding) {
            Log.w(TAG, "bind timeout");
            binding = false;
            remote = null;
            notifyRepair(false, pendingUserInitiated);
        }
    };

    private ShizukuAutoRestore() {
    }

    public static void init(Context context) {
        if (initialized) return;
        initialized = true;
        if (!SUPPORTED) return;
        appContext = context.getApplicationContext();
        main = new Handler(Looper.getMainLooper());
        try {
            serviceArgs = new Shizuku.UserServiceArgs(
                    new ComponentName(appContext, ShizukuRepairService.class))
                    .daemon(false)
                    .version(1)
                    .tag("shoujie_accessibility_restore")
                    .processNameSuffix("shizuku_restore");
            connection = new ServiceConnection() {
                @Override
                public void onServiceConnected(ComponentName name, IBinder binder) {
                    if (main != null) main.post(() -> handleConnected(binder));
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    if (main != null) main.post(() -> {
                        remote = null;
                        binding = false;
                        repairing = false;
                        notifyState();
                    });
                }
            };
            Shizuku.addBinderReceivedListener(() -> {
                if (main != null) main.post(() -> {
                    Log.i(TAG, "shizuku binder received");
                    notifyState();
                    maybeAutoRestore(false);
                });
            });
            Shizuku.addBinderDeadListener(() -> {
                if (main != null) main.post(() -> {
                    Log.i(TAG, "shizuku binder dead");
                    remote = null;
                    binding = false;
                    repairing = false;
                    notifyState();
                });
            });
            Shizuku.addRequestPermissionResultListener((requestCode, grantResult) -> {
                if (requestCode != PERMISSION_REQUEST_CODE || main == null) return;
                boolean granted = grantResult == PackageManager.PERMISSION_GRANTED;
                main.post(() -> {
                    Log.i(TAG, "permission result " + granted);
                    Callback cb = callback;
                    if (cb != null) cb.onShizukuPermissionResult(granted);
                });
            });
            ready = true;
        } catch (Throwable t) {
            Log.w(TAG, "init failed", t);
            ready = false;
        }
    }

    public static void setCallback(Callback cb) {
        callback = cb;
    }

    public static boolean isSupported() {
        return SUPPORTED;
    }

    public static boolean isEnabled(Context context) {
        if (context == null) return false;
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return p.getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        if (context == null) return;
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    public static boolean isBinderReady() {
        if (!SUPPORTED) return false;
        try {
            return Shizuku.pingBinder();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isPermissionGranted() {
        if (!SUPPORTED || !isBinderReady()) return false;
        try {
            return Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean requestPermission() {
        if (!SUPPORTED || !isBinderReady()) return false;
        try {
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "requestPermission failed", t);
            return false;
        }
    }

    public static void maybeAutoRestore(boolean userInitiated) {
        if (!SUPPORTED || !ready || appContext == null || main == null) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> maybeAutoRestore(userInitiated));
            return;
        }
        if (binding || repairing) return;
        if (!isEnabled(appContext)) return;
        if (Util.isAccessibilityEnabled(appContext)) return;
        if (!isBinderReady()) {
            if (userInitiated) notifyRepair(false, true);
            return;
        }
        if (!isPermissionGranted()) {
            if (userInitiated) notifyRepair(false, true);
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (!userInitiated && now - lastAutoAttempt < AUTO_RETRY_MS) return;
        lastAutoAttempt = now;
        pendingUserInitiated = userInitiated;
        binding = true;
        main.postDelayed(BIND_TIMEOUT, BIND_TIMEOUT_MS);
        try {
            Log.i(TAG, "bind user service");
            Shizuku.bindUserService(serviceArgs, connection);
        } catch (Throwable t) {
            Log.w(TAG, "bind failed", t);
            main.removeCallbacks(BIND_TIMEOUT);
            binding = false;
            notifyRepair(false, userInitiated);
        }
    }

    private static void handleConnected(IBinder binder) {
        main.removeCallbacks(BIND_TIMEOUT);
        if (!binding) {
            // Timed out or binder died; clean up the just-connected remote service.
            unbind();
            return;
        }
        binding = false;
        remote = IAccessibilityRepair.Stub.asInterface(binder);
        if (remote == null) {
            Log.w(TAG, "remote interface null");
            unbind();
            notifyRepair(false, pendingUserInitiated);
            return;
        }
        repairing = true;
        final IAccessibilityRepair svc = remote;
        final String component = new ComponentName(appContext, LockAccessibilityService.class)
                .flattenToShortString();
        final boolean userInitiated = pendingUserInitiated;
        new Thread(() -> {
            boolean success = false;
            String result = null;
            try {
                result = svc.repairAccessibility(component);
                Log.i(TAG, "repair result " + result);
                if (result != null && result.startsWith("OK")) {
                    for (int i = 0; i < 25; i++) {
                        if (Util.isAccessibilityEnabled(appContext)) {
                            success = true;
                            break;
                        }
                        try {
                            Thread.sleep(100L);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "repair failed", t);
            }
            final boolean ok = success;
            if (main != null) main.post(() -> finishRepair(ok, userInitiated));
        }, "ShoujieShizukuRepair").start();
    }

    private static void finishRepair(boolean success, boolean userInitiated) {
        if (!repairing) return;
        repairing = false;
        unbind();
        notifyState();
        notifyRepair(success, userInitiated);
    }

    private static void unbind() {
        remote = null;
        if (serviceArgs != null && connection != null) {
            try {
                Shizuku.unbindUserService(serviceArgs, connection, true);
            } catch (Throwable t) {
                Log.w(TAG, "unbind failed", t);
            }
        }
    }

    private static void notifyState() {
        Callback cb = callback;
        if (cb != null) cb.onShizukuStateChanged();
    }

    private static void notifyRepair(boolean success, boolean userInitiated) {
        Callback cb = callback;
        if (cb != null) cb.onShizukuRepairFinished(success, userInitiated);
    }
}
