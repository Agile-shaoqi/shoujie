package com.shoujie.app;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

public class LockAccessibilityService extends AccessibilityService {
    public static volatile boolean connected = false;
    private static volatile long suppressUntil = 0L;

    private Handler handler;
    private String lastPackage;
    private long lastLockLaunch = 0L;

    public static void suppressBlocking(long millis) {
        suppressUntil = System.currentTimeMillis() + millis;
    }

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            try {
                Db.get(LockAccessibilityService.this).ensureDay(Util.today());
                LockManager.tick(LockAccessibilityService.this);
                if (!LockOverlay.isShowing()) {
                    AccessibilityNodeInfo root = getRootInActiveWindow();
                    if (root != null) {
                        CharSequence p = root.getPackageName();
                        if (p != null && p.length() > 0) {
                            String pkg = p.toString();
                            if (!Util.isTransientWindowPackage(LockAccessibilityService.this, pkg)) {
                                lastPackage = pkg;
                            }
                        }
                        root.recycle();
                    }
                    updateBlock();
                }
            } catch (Exception ignored) {
            }
            if (connected && handler != null) {
                boolean activeLock = false;
                try {
                    Db.Session session = Db.get(LockAccessibilityService.this).activeSession();
                    activeLock = session != null
                            && LockManager.STATUS_ACTIVE.equals(session.status)
                            && Util.isLockMode(session.lockMode);
                } catch (Exception ignored) {
                }
                handler.postDelayed(this,
                        PowerPolicy.accessibilityTickDelayMs(activeLock, LockOverlay.isShowing()));
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        connected = true;
        handler = new Handler(Looper.getMainLooper());
        handler.post(ticker);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        if (LockOverlay.isShowing() && getPackageName().equals(pkg)) return;
        if (Util.isHomePackage(this, pkg)) {
            lastPackage = pkg;
            LockOverlay.hide();
            return;
        }
        if (Util.isTransientWindowPackage(this, pkg)) return;
        lastPackage = pkg;
        updateBlock();
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        connected = false;
        if (handler != null) handler.removeCallbacksAndMessages(null);
        handler = null;
        LockOverlay.hide();
        super.onDestroy();
    }

    private void updateBlock() {
        Db db = Db.get(this);
        Db.Session session = db.activeSession();
        if (session == null || !"ACTIVE".equals(session.status)
                || !Util.isLockMode(session.lockMode)) {
            LockOverlay.hide();
            return;
        }
        String pkg = lastPackage;
        if (pkg == null || pkg.isEmpty()) return;
        if (Util.isHomePackage(this, pkg)) {
            LockOverlay.hide();
            return;
        }
        Db.Occurrence occurrence = db.getOccurrence(session.occurrenceId);
        String whitelist = occurrence == null ? "" : occurrence.whitelist;
        if (Util.isAllowed(this, pkg, whitelist)) {
            LockOverlay.hide();
            return;
        }
        if (LockOverlay.isShowing()) return;
        if (System.currentTimeMillis() < suppressUntil) return;
        long now = System.currentTimeMillis();
        if (now - lastLockLaunch < 1200L) return;
        lastLockLaunch = now;
        LockOverlay.show(this, pkg);
    }
}
