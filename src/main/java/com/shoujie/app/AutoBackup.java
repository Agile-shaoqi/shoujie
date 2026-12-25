package com.shoujie.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Local daily backups, pre-restore rollback points and their restore helpers. */
public final class AutoBackup {
    private static final String PREF = "shoujie";
    private static final String KEY_LAST = "auto_backup_last_date";
    private static final String KEY_ENABLED = "auto_backup_enabled";
    private static final String KEY_RETENTION = "auto_backup_retention";
    private static final String DIR = "auto_backups";
    private static final int KEEP_AUTO = 7;
    private static final int KEEP_ROLLBACK = 3;
    private static final Object LOCK = new Object();

    private AutoBackup() {}

    public static boolean enabled(Context c) {
        return c == null || c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context c, boolean on) {
        if (c == null) return;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_ENABLED, on).apply();
    }

    public static int retention(Context c) {
        int v = c == null ? 7 : c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY_RETENTION, 7);
        return Math.max(1, Math.min(30, v));
    }

    public static void setRetention(Context c, int keep) {
        if (c == null) return;
        int safe = Math.max(1, Math.min(30, keep));
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY_RETENTION, safe).apply();
        prune(dir(c), "auto-", safe);
    }

    public static java.util.List<File> listAuto(Context c) {
        return matching(c, "auto-");
    }

    /** Manual cleanup keeps one latest automatic backup and one latest rollback point. */
    public static int cleanupOld(Context c) {
        int before = matching(c, "auto-").size() + matching(c, "rollback-").size();
        prune(dir(c), "auto-", 1);
        prune(dir(c), "rollback-", 1);
        int after = matching(c, "auto-").size() + matching(c, "rollback-").size();
        return Math.max(0, before - after);
    }

    public static File dir(Context c) {
        File d = new File(c.getApplicationContext().getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** Runs at most one automatic backup per local calendar day, off the UI thread. */
    public static void maybeRun(Context context) {
        if (context == null || !enabled(context)) return;
        final Context app = context.getApplicationContext();
        final String today = Util.today();
        SharedPreferences p = app.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (today.equals(p.getString(KEY_LAST, ""))) return;
        new Thread(() -> {
            synchronized (LOCK) {
                try {
                    File dir = dir(app);
                    File file = new File(dir, "auto-" + today + ".zip");
                    if (!file.isFile() || file.length() <= 0) {
                        BackupManager.exportToFileSync(app, file);
                    }
                    prune(dir, "auto-", retention(app));
                    app.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                            .putString(KEY_LAST, today).apply();
                } catch (Exception ignored) {
                    // A failed automatic backup must never interrupt app startup.
                }
            }
        }, "shoujie-auto-backup").start();
    }

    /** Manual "back up now" for the My page. */
    public static void backupNow(final Context context, final BackupManager.Callback callback) {
        if (context == null) return;
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            String message;
            synchronized (LOCK) {
                try {
                    String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
                    File file = new File(dir(app), "auto-manual-" + stamp + ".zip");
                    BackupManager.exportToFileSync(app, file);
                    prune(dir(app), "auto-", retention(app));
                    ok = true;
                    message = Lang.t("自动备份已保存。");
                } catch (Exception e) {
                    message = Lang.t("备份失败：") + describe(e);
                }
            }
            post(callback, ok, message);
        }, "shoujie-auto-backup-now").start();
    }

    public static File latestAuto(Context c) {
        return latest(c, "auto-");
    }

    public static File latestRollback(Context c) {
        return latest(c, "rollback-");
    }

    private static File latest(Context c, String prefix) {
        List<File> files = matching(c, prefix);
        return files.isEmpty() ? null : files.get(0);
    }

    private static List<File> matching(Context c, String prefix) {
        File[] files = dir(c).listFiles();
        List<File> out = new ArrayList<>();
        if (files != null) {
            for (File f : files) {
                if (f != null && f.isFile() && f.getName().startsWith(prefix)
                        && f.getName().endsWith(".zip") && f.length() > 0) out.add(f);
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return out;
    }

    public static String summary(Context c) {
        String base = (enabled(c) ? Lang.t("自动备份已开启") : Lang.t("自动备份已关闭"))
                + " · " + Lang.t("保留 ") + retention(c) + Lang.t(" 份");
        File latest = latestAuto(c);
        if (latest == null) return base + " · " + Lang.t("还没有自动备份。");
        String time = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
                .format(new Date(latest.lastModified()));
        return base + " · " + Lang.t("最近 ") + time + " · " + readableSize(latest.length());
    }

    public static String readableSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024f);
        return String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f));
    }

    /** Create a rollback point before any restore/merge; returns null if it could not be written. */
    public static File createRollbackSync(Context context) {
        final Context app = context.getApplicationContext();
        synchronized (LOCK) {
            try {
                String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
                File file = new File(dir(app), "rollback-" + stamp + ".zip");
                BackupManager.exportToFileSync(app, file);
                prune(dir(app), "rollback-", KEEP_ROLLBACK);
                return file;
            } catch (Exception e) {
                return null;
            }
        }
    }

    public static void restore(Context context, final File backup,
                               final BackupManager.Callback callback) {
        if (context == null || backup == null || !backup.isFile()) {
            post(callback, false, Lang.t("找不到可恢复的自动备份。"));
            return;
        }
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            String message;
            synchronized (LOCK) {
                try {
                    createRollbackSync(app);
                    BackupManager.restoreFileSync(app, backup);
                    ok = true;
                    message = Lang.t("已恢复自动备份。");
                } catch (Exception e) {
                    message = Lang.t("恢复失败：") + describe(e) + Lang.t("\n当前数据保持不变。");
                }
            }
            post(callback, ok, message);
        }, "shoujie-auto-restore").start();
    }

    static void prune(File dir, String prefix, int keep) {
        File[] files = dir.listFiles();
        if (files == null) return;
        List<File> list = new ArrayList<>();
        for (File f : files) {
            if (f != null && f.isFile() && f.getName().startsWith(prefix)
                    && f.getName().endsWith(".zip")) list.add(f);
        }
        Collections.sort(list, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (int i = keep; i < list.size(); i++) {
            try {
                list.get(i).delete();
            } catch (Exception ignored) {
            }
        }
    }

    private static String describe(Exception e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }

    private static void post(BackupManager.Callback callback, boolean ok, String message) {
        if (callback == null) return;
        new Handler(Looper.getMainLooper()).post(() -> callback.onResult(ok, message));
    }
}
