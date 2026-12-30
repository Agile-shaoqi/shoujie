package com.shoujie.app;

import android.content.Context;
import android.os.SystemClock;

/** Tracks foreground time and opens for apps that the user assigned to a category allowance. */
public final class QuotaGuard {
    public static final long GRACE_MS = 5L * 60L * 1000L;

    public static final class Verdict {
        public final FocusBoundaryStore.Quota quota;
        public final String reason;
        public final long usedMs;
        public final int opensToday;

        Verdict(FocusBoundaryStore.Quota quota, String reason, long usedMs, int opensToday) {
            this.quota = quota;
            this.reason = reason;
            this.usedMs = usedMs;
            this.opensToday = opensToday;
        }
    }

    private static String activePkg;
    private static FocusBoundaryStore.Quota activeQuota;
    private static long baseUsedMs;
    private static long enteredElapsed;
    private static long graceUntilElapsed;
    private static boolean verdictShown;

    private QuotaGuard() {
    }

    /**
     * Called by the accessibility service after a package becomes foreground and on
     * its lightweight ticker. Opening the same app again (after another package)
     * spends one open; time is accumulated at the same time.
     */
    public static synchronized Verdict onForeground(Context c, String pkg) {
        if (c == null || pkg == null || pkg.isEmpty()
                || pkg.equals(c.getPackageName()) || isHome(pkg)) {
            if (c != null) stopTracking(c);
            return null;
        }
        Context app = c.getApplicationContext();
        if (app == null) app = c;
        long now = SystemClock.elapsedRealtime();
        if (activePkg != null && !activePkg.equals(pkg)) {
            persistAndClear(app);
        }
        if (activePkg == null) {
            FocusBoundaryStore.Quota q = FocusBoundaryStore.quotaForPackage(app, pkg);
            if (q == null) return null;
            activePkg = pkg;
            activeQuota = q;
            baseUsedMs = FocusBoundaryStore.usedMs(app, q.categoryId);
            enteredElapsed = now;
            graceUntilElapsed = 0L;
            verdictShown = false;
            FocusBoundaryStore.bumpOpen(app, q.categoryId);
        }
        if (activeQuota == null) return null;
        long delta = Math.max(0L, now - enteredElapsed);
        baseUsedMs += delta;
        enteredElapsed = now;
        if (delta > 0L) FocusBoundaryStore.addUsedMs(app, activeQuota.categoryId, delta);
        int opens = FocusBoundaryStore.opensToday(app, activeQuota.categoryId);
        String reason = FocusBoundaryPolicy.quotaReason(activeQuota.minutesLimit,
                activeQuota.opensLimit, opens, baseUsedMs);
        if (reason == null) {
            verdictShown = false;
            return null;
        }
        if (now < graceUntilElapsed || verdictShown) return null;
        verdictShown = true;
        return new Verdict(activeQuota, reason, baseUsedMs, opens);
    }

    /** Called when a focus session begins or on any other interruption. */
    public static synchronized void stopTracking(Context c) {
        if (c != null && activePkg != null) persistAndClear(c.getApplicationContext());
    }

    private static void persistAndClear(Context app) {
        if (app == null) return;
        long now = SystemClock.elapsedRealtime();
        long delta = Math.max(0L, now - enteredElapsed);
        if (delta > 0L && activeQuota != null) {
            FocusBoundaryStore.addUsedMs(app, activeQuota.categoryId, delta);
        }
        activePkg = null;
        activeQuota = null;
        baseUsedMs = 0L;
        enteredElapsed = 0L;
        graceUntilElapsed = 0L;
        verdictShown = false;
    }

    /** Give a short, explicit grace period for the app that is currently foreground. */
    public static synchronized void grantGrace(Context c, String pkg, long durationMs) {
        if (pkg == null || !pkg.equals(activePkg)) return;
        long now = SystemClock.elapsedRealtime();
        graceUntilElapsed = now + Math.max(1000L, durationMs);
        verdictShown = false;
    }

    public static synchronized boolean isTrackingPackage(String pkg) {
        return pkg != null && pkg.equals(activePkg);
    }

    public static String describe(Context c, Verdict v) {
        if (v == null || v.quota == null) return "";
        String name = v.quota.categoryName == null ? "" : v.quota.categoryName.trim();
        if (name.isEmpty()) name = Lang.t("这个分类");
        if ("OPENS".equals(v.reason)) {
            return String.format(Lang.t("「%s」今天已经打开 %d 次，超过了你设的 %d 次额度。先回到桌面，把选择留给自己。"),
                    name, v.opensToday, v.quota.opensLimit);
        }
        long minutes = Math.max(1L, Math.round(v.usedMs / 60000.0));
        return String.format(Lang.t("「%s」今天已经使用了 %d 分钟，到达了你设的 %d 分钟额度。先停一下，让眼睛和注意力都歇一歇。"),
                name, minutes, v.quota.minutesLimit);
    }

    private static boolean isHome(String pkg) {
        return pkg == null || pkg.isEmpty() || pkg.contains("launcher")
                || pkg.contains("lawnchair") || pkg.contains("trebuchet")
                || pkg.contains("miuihome") || pkg.contains("sec.launcher");
    }
}
