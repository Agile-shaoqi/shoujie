package com.shoujie.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** GitHub Releases based update checker/downloader. Downloads only over HTTPS and verifies the APK. */
public final class UpdateManager {
    private static final String PREF = "shoujie";
    private static final String KEY_LAST_CHECK = "update_last_check_ms";
    private static final String KEY_RETRY_AFTER = "update_retry_after_ms";
    private static final String KEY_CHECK_FAILURES = "update_check_failures";
    private static final String KEY_CHECK_STATE_VERSION = "update_check_state_version";
    private static final String KEY_PENDING_INSTALL = "update_pending_install";
    private static final String KEY_LAST_ATTEMPT = "update_last_attempt_ms";
    private static final String KEY_LAST_RESULT = "update_last_result";
    private static final String KEY_LAST_VERSION = "update_last_version";
    private static final String KEY_LAST_ERROR = "update_last_error";
    private static final String RESULT_FAILED = "failed";
    private static final String RESULT_LATEST = "latest";
    private static final String RESULT_AVAILABLE = "available";
    private static final int CHECK_STATE_VERSION = 2;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean checking;
    private static boolean downloading;

    private UpdateManager() {
    }

    public static final class UpdateInfo {
        public int versionCode;
        public String versionName;
        public String apkUrl;
        public String sha256;
        public long sizeBytes;
        public String notesZh;
        public String notesEn;
    }

    /** Automatic check: at most once per 24 hours; errors are silent. */
    public static void autoCheck(final Activity activity) {
        if (activity == null || !UpdateConfig.isConfigured()) return;
        SharedPreferences p = activity.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long lastSuccess;
        long retryAfter;
        if (p.getInt(KEY_CHECK_STATE_VERSION, 0) < CHECK_STATE_VERSION) {
            // Older builds saved the timestamp before the request and manifest
            // validation succeeded. Do not treat that old timestamp as a
            // successful check; reset the schedule once after this upgrade.
            p.edit()
                    .remove(KEY_LAST_CHECK)
                    .remove(KEY_RETRY_AFTER)
                    .remove(KEY_CHECK_FAILURES)
                    .remove(KEY_LAST_ATTEMPT)
                    .remove(KEY_LAST_RESULT)
                    .remove(KEY_LAST_VERSION)
                    .remove(KEY_LAST_ERROR)
                    .putInt(KEY_CHECK_STATE_VERSION, CHECK_STATE_VERSION)
                    .apply();
            lastSuccess = 0L;
            retryAfter = 0L;
        } else {
            lastSuccess = p.getLong(KEY_LAST_CHECK, 0L);
            retryAfter = p.getLong(KEY_RETRY_AFTER, 0L);
        }
        if (!UpdatePolicy.shouldAutoCheck(now, lastSuccess, retryAfter)) return;
        check(activity, false);
    }

    public static void checkManually(final Activity activity) {
        if (activity == null) return;
        if (!UpdateConfig.isConfigured()) {
            toast(activity, Lang.t("在线更新尚未配置 GitHub 仓库地址。"));
            return;
        }
        check(activity, true);
    }

    private static void check(final Activity activity, final boolean manual) {
        if (checking) {
            if (manual) toast(activity, Lang.t("正在检查更新，请稍候。"));
            return;
        }
        checking = true;
        refreshStatusView(activity);
        new Thread(() -> {
            UpdateInfo info = null;
            String error = null;
            try {
                info = fetch();
            } catch (Exception e) {
                error = e.getMessage();
            }
            final UpdateInfo found = info;
            final String err = error;
            final long finishedAt = System.currentTimeMillis();
            MAIN.post(() -> {
                checking = false;
                if (found != null) {
                    recordCheckSuccess(activity, finishedAt);
                    boolean newer = found.versionCode > currentVersionCode(activity);
                    recordCheckResult(activity, finishedAt,
                            newer ? RESULT_AVAILABLE : RESULT_LATEST, found.versionName, "");
                    refreshStatusView(activity);
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (!newer) {
                        if (manual) toast(activity, Lang.t("已是最新版本。"));
                        return;
                    }
                    showUpdateDialog(activity, found);
                    return;
                } else if (!manual) {
                    recordCheckFailure(activity, finishedAt);
                }
                String failure = errorText(err);
                recordCheckResult(activity, finishedAt, RESULT_FAILED, "", failure);
                refreshStatusView(activity);
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (manual) toast(activity, Lang.t("检查更新失败，请检查网络后重试。") + " " + failure);
            });
        }, "shoujie-update-check").start();
    }

    private static String errorText(String err) {
        return err == null || err.trim().isEmpty()
                ? Lang.t("检查更新失败，请检查网络后重试。") : err;
    }

    private static void recordCheckResult(Activity activity, long at, String result,
                                          String version, String error) {
        activity.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putLong(KEY_LAST_ATTEMPT, at)
                .putString(KEY_LAST_RESULT, result)
                .putString(KEY_LAST_VERSION, version == null ? "" : version)
                .putString(KEY_LAST_ERROR, error == null ? "" : error)
                .apply();
    }

    /**
     * Shows the last real check result on the "我的" page. Manual checks always
     * run (they bypass the daily/backoff gate); the stored result tells the user
     * which outcome they just saw, including failures of silent auto checks.
     */
    public static void refreshStatusView(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        View view = activity.findViewById(R.id.tv_update_diag);
        if (!(view instanceof TextView)) return;
        TextView diag = (TextView) view;
        if (checking) {
            diag.setText(Lang.t("正在检查更新，请稍候。"));
            diag.setVisibility(View.VISIBLE);
            return;
        }
        SharedPreferences p = activity.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        long at = p.getLong(KEY_LAST_ATTEMPT, 0L);
        String result = p.getString(KEY_LAST_RESULT, "");
        if (at <= 0L || result == null || result.isEmpty()) {
            diag.setText("");
            diag.setVisibility(View.GONE);
            return;
        }
        String when = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date(at));
        String line;
        if (RESULT_FAILED.equals(result)) {
            String reason = p.getString(KEY_LAST_ERROR, "");
            line = Lang.t("上次检查：") + when + " · " + Lang.t("检查失败：")
                    + (reason == null || reason.isEmpty() ? Lang.t("请检查网络后重试。") : reason);
        } else if (RESULT_AVAILABLE.equals(result)) {
            String version = p.getString(KEY_LAST_VERSION, "");
            line = Lang.t("上次检查：") + when + " · " + Lang.t("发现新版本 ") + version;
        } else {
            line = Lang.t("上次检查：") + when + " · " + Lang.t("已是最新版本。");
        }
        diag.setText(line);
        diag.setVisibility(View.VISIBLE);
    }

    private static void recordCheckSuccess(Activity activity, long now) {
        activity.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putLong(KEY_LAST_CHECK, now)
                .putLong(KEY_RETRY_AFTER, 0L)
                .putInt(KEY_CHECK_FAILURES, 0)
                .putInt(KEY_CHECK_STATE_VERSION, CHECK_STATE_VERSION)
                .apply();
    }

    private static void recordCheckFailure(Activity activity, long now) {
        SharedPreferences p = activity.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        int previous = p.getInt(KEY_CHECK_FAILURES, 0);
        int failures = previous >= 0 && previous < 100 ? previous + 1 : 1;
        long delay = UpdatePolicy.retryDelayMs(failures);
        p.edit()
                .putInt(KEY_CHECK_FAILURES, failures)
                .putLong(KEY_RETRY_AFTER, now + delay)
                .putInt(KEY_CHECK_STATE_VERSION, CHECK_STATE_VERSION)
                .apply();
    }

    private static UpdateInfo fetch() throws Exception {
        HttpURLConnection conn = open(UpdateConfig.MANIFEST_URL);
        String body;
        try (InputStream in = conn.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (out.size() + n > UpdatePolicy.MAX_MANIFEST_BYTES) {
                    throw new Exception(Lang.t("更新清单无效。"));
                }
                out.write(buf, 0, n);
            }
            body = new String(out.toByteArray(), "UTF-8");
        } finally {
            conn.disconnect();
        }
        JSONObject root = new JSONObject(body);
        UpdateInfo info = new UpdateInfo();
        info.versionCode = root.optInt("versionCode", 0);
        info.versionName = root.optString("versionName", "");
        info.apkUrl = root.optString("apkUrl", "");
        info.sha256 = root.optString("sha256", "");
        info.sizeBytes = root.optLong("sizeBytes", 0L);
        info.notesZh = root.optString("notesZh", root.optString("notes", ""));
        info.notesEn = root.optString("notesEn", root.optString("notes", ""));
        if (UpdatePolicy.manifestError(info.versionCode, info.versionName, info.apkUrl,
                info.sha256, info.sizeBytes) != null) {
            throw new Exception(Lang.t("更新清单无效。"));
        }
        return info;
    }

    private static void showUpdateDialog(final Activity activity, final UpdateInfo info) {
        String notes = Lang.isEnglish() ? info.notesEn : info.notesZh;
        if (notes == null || notes.trim().isEmpty()) notes = Lang.t("有新版本可用。");
        String size = info.sizeBytes > 0
                ? "\n\n" + Lang.t("安装包大小：") + formatSize(info.sizeBytes) : "";
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("发现新版本 ") + info.versionName)
                .setMessage(Lang.t("更新说明：") + "\n" + notes + size)
                .setCancelable(true)
                .setPositiveButton(Lang.t("下载并安装"), (dialog, which) -> download(activity, info))
                .setNegativeButton(Lang.t("稍后"), null)
                .show();
    }

    private static void download(final Activity activity, final UpdateInfo info) {
        if (downloading) return;
        clearPendingInstall(activity);
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AtomicReference<HttpURLConnection> activeConnection = new AtomicReference<>();
        final File dir = UpdateFileProvider.dir(activity);
        final File target = new File(dir, "shoujie-update.apk");
        final File temp = new File(dir, "shoujie-update.apk.tmp");
        try { if (target.exists()) target.delete(); } catch (Exception ignored) {}
        try { if (temp.exists()) temp.delete(); } catch (Exception ignored) {}

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, Util.dp(activity, 4), 0, 0);
        final TextView status = new TextView(activity);
        status.setText(Lang.t("正在准备下载…"));
        status.setTextColor(AppDialog.paletteFor(activity).muted);
        status.setTextSize(13f);
        status.setGravity(Gravity.CENTER);
        box.addView(status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final ProgressBar bar = new ProgressBar(activity, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Util.dp(activity, 8));
        blp.topMargin = Util.dp(activity, 14);
        box.addView(bar, blp);

        final AppDialog[] holder = new AppDialog[1];
        holder[0] = new AppDialog.Builder(activity)
                .setTitle(Lang.t("正在下载更新"))
                .setView(box)
                .setCancelable(false)
                .setNegativeButton(Lang.t("取消"), (dialog, which) -> {
                    if (!cancelled.compareAndSet(false, true)) return;
                    status.setText(Lang.t("正在取消下载…"));
                    final HttpURLConnection current = activeConnection.get();
                    if (current != null) {
                        new Thread(() -> {
                            try { current.disconnect(); } catch (Exception ignored) {}
                        }, "shoujie-update-cancel").start();
                    }
                }, false)
                .show();
        downloading = true;
        new Thread(() -> {
            String error = null;
            boolean ok = false;
            try {
                HttpURLConnection conn = open(info.apkUrl, activeConnection);
                try {
                    if (cancelled.get()) throw new Exception("cancelled");
                    long contentLength = conn.getContentLengthLong();
                    if (!UpdatePolicy.downloadLengthMatches(info.sizeBytes, contentLength)) {
                        throw new Exception(Lang.t("更新包大小与清单不一致，已取消下载。"));
                    }
                    final long total = info.sizeBytes;
                    MAIN.post(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        bar.setIndeterminate(false);
                        bar.setProgress(0);
                    });
                    long read = 0L;
                    long lastPost = 0L;
                    long downloadStarted = System.currentTimeMillis();
                    try (InputStream in = conn.getInputStream();
                         FileOutputStream out = new FileOutputStream(temp)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            if (cancelled.get()) throw new Exception("cancelled");
                            if (UpdatePolicy.wouldExceed(info.sizeBytes, read, n)) {
                                throw new Exception(Lang.t("更新包大小与清单不一致，已取消下载。"));
                            }
                            out.write(buf, 0, n);
                            read += n;
                            long now = System.currentTimeMillis();
                            if (now - lastPost >= 120L || read == total) {
                                lastPost = now;
                                final int pct = (int) Math.min(99L, read * 100L / total);
                                final long speed = UpdatePolicy.bytesPerSecond(
                                        read, now - downloadStarted);
                                final long eta = UpdatePolicy.etaSeconds(total, read, speed);
                                final String progress = downloadProgressText(
                                        pct, read, total, speed, eta);
                                MAIN.post(() -> {
                                    if (activity.isFinishing() || activity.isDestroyed()) return;
                                    bar.setProgress(pct);
                                    status.setText(progress);
                                });
                            }
                        }
                    }
                    if (cancelled.get()) throw new Exception("cancelled");
                    if (read != info.sizeBytes) {
                        throw new Exception(Lang.t("更新包大小与清单不一致，已取消下载。"));
                    }
                    MAIN.post(() -> {
                        if (activity.isFinishing() || activity.isDestroyed()) return;
                        bar.setProgress(100);
                        status.setText(Lang.t("正在校验更新包…"));
                    });
                    if (!UpdatePolicy.sha256Matches(info.sha256, sha256(temp))) {
                        throw new Exception(Lang.t("更新包校验失败，请重新下载。"));
                    }
                    verifyApk(activity, temp);
                    if (cancelled.get()) throw new Exception("cancelled");
                    if (!temp.renameTo(target)) throw new Exception(Lang.t("无法保存更新包。"));
                    ok = true;
                } finally {
                    activeConnection.compareAndSet(conn, null);
                    conn.disconnect();
                }
            } catch (Exception e) {
                error = e.getMessage();
            } finally {
                downloading = false;
            }
            final boolean success = ok;
            final String err = error;
            final boolean wasCancelled = cancelled.get();
            MAIN.post(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (holder[0] != null) holder[0].dismiss();
                if (wasCancelled) {
                    try { temp.delete(); } catch (Exception ignored) {}
                    if (success) {
                        try { target.delete(); } catch (Exception ignored) {}
                    }
                    toast(activity, Lang.t("已取消下载。"));
                    return;
                }
                if (success) {
                    installApk(activity, target);
                } else {
                    try { temp.delete(); } catch (Exception ignored) {}
                    new AppDialog.Builder(activity)
                            .setTitle(Lang.t("更新失败"))
                            .setMessage(err == null || err.isEmpty()
                                    ? Lang.t("下载或校验更新包失败，请稍后重试。") : err)
                            .setCancelable(true)
                            .setPositiveButton(Lang.t("重试下载"), (dialog, which) ->
                                    download(activity, info))
                            .setNegativeButton(Lang.t("稍后"), null)
                            .show();
                }
            });
        }, "shoujie-update-download").start();
    }

    private static HttpURLConnection open(String url) throws Exception {
        return open(url, null);
    }

    private static HttpURLConnection open(String url,
                                          AtomicReference<HttpURLConnection> active) throws Exception {
        if (!UpdatePolicy.isAllowedDownloadUrl(url)) {
            throw new Exception(Lang.t("更新地址不受信任，已取消下载。"));
        }
        URL current = new URL(url.trim());
        for (int redirects = 0; ; redirects++) {
            HttpURLConnection c = (HttpURLConnection) current.openConnection();
            if (active != null) active.set(c);
            try {
                c.setConnectTimeout(12000);
                c.setReadTimeout(30000);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent", "Shoujie-Updater");
                int code = c.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = c.getHeaderField("Location");
                    if (location == null || location.isEmpty()
                            || redirects >= UpdatePolicy.MAX_REDIRECTS) {
                        throw new Exception(Lang.t("重定向次数过多。"));
                    }
                    try {
                        current = new URL(UpdatePolicy.resolveRedirect(current.toString(), location));
                    } catch (IllegalArgumentException e) {
                        throw new Exception(Lang.t("更新地址不受信任，已取消下载。"));
                    }
                    if (active != null) active.compareAndSet(c, null);
                    c.disconnect();
                    continue;
                }
                if (code < 200 || code >= 300) {
                    throw new Exception("HTTP " + code);
                }
                return c;
            } catch (Exception e) {
                if (active != null) active.compareAndSet(c, null);
                c.disconnect();
                throw e;
            }
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
        return sb.toString();
    }

    private static int currentVersionCode(Context c) {
        try {
            PackageInfo info = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return info.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private static void verifyApk(Context c, File file) throws Exception {
        PackageManager pm = c.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo archive = pm.getPackageArchiveInfo(file.getAbsolutePath(), flags);
        if (archive == null) throw new Exception(Lang.t("不是有效的 APK 安装包。"));
        if (!c.getPackageName().equals(archive.packageName)) {
            throw new Exception(Lang.t("更新包不是守界的安装包。"));
        }
        if (archive.versionCode <= currentVersionCode(c)) {
            throw new Exception(Lang.t("更新包版本不够新。"));
        }
        PackageInfo current = pm.getPackageInfo(c.getPackageName(), flags);
        Set<String> a = signers(archive);
        Set<String> b = signers(current);
        if (!UpdatePolicy.sameSigners(a, b)) {
            throw new Exception(Lang.t("更新包签名不一致，不能安装。"));
        }
    }

    private static Set<String> signers(PackageInfo info) {
        Set<String> set = new HashSet<>();
        Signature[] sigs = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            SigningInfo si = info.signingInfo;
            if (si != null) sigs = si.getApkContentsSigners();
        } else {
            sigs = info.signatures;
        }
        if (sigs == null) return set;
        for (Signature s : sigs) {
            if (s != null) set.add(sha256(s.toByteArray()));
        }
        return set;
    }

    private static String sha256(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest(data)) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static void retryPendingInstall(Activity activity) {
        if (activity == null) return;
        File f = readPendingInstall(activity);
        if (f == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) return;
        clearPendingInstall(activity);
        try {
            // The process may have been recreated while the user was in
            // Settings. Verify the private cached APK again before resuming.
            verifyApk(activity, f);
        } catch (Exception e) {
            try { f.delete(); } catch (Exception ignored) {}
            toast(activity, e.getMessage() == null
                    ? Lang.t("更新包校验失败，请重新下载。") : e.getMessage());
            return;
        }
        installApk(activity, f);
    }

    private static void rememberPendingInstall(Activity activity, File file) {
        activity.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putString(KEY_PENDING_INSTALL, file.getName()).apply();
    }

    private static void clearPendingInstall(Context context) {
        if (context == null) return;
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .remove(KEY_PENDING_INSTALL).apply();
    }

    private static File readPendingInstall(Activity activity) {
        SharedPreferences p = activity.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String name = p.getString(KEY_PENDING_INSTALL, "");
        if (name == null || name.isEmpty()) return null;
        if (name.contains("/") || name.contains("\\") || name.contains("..")) {
            clearPendingInstall(activity);
            return null;
        }
        File f = new File(UpdateFileProvider.dir(activity), name);
        if (!f.isFile()) {
            clearPendingInstall(activity);
            return null;
        }
        return f;
    }

    private static void installApk(final Activity activity, final File file) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !activity.getPackageManager().canRequestPackageInstalls()) {
            rememberPendingInstall(activity, file);
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("需要安装权限"))
                    .setMessage(Lang.t("需要允许安装未知应用，才能安装更新。"))
                    .setPositiveButton(Lang.t("去设置"), (dialog, which) -> {
                        try {
                            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                            i.setData(Uri.parse("package:" + activity.getPackageName()));
                            activity.startActivity(i);
                        } catch (Exception e) {
                            toast(activity, Lang.t("无法打开系统设置。"));
                        }
                    })
                    .setNegativeButton(Lang.t("取消"), (dialog, which) ->
                            clearPendingInstall(activity))
                    .show();
            return;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(UpdateFileProvider.uriFor(file.getName()),
                    "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(i);
            clearPendingInstall(activity);
        } catch (Exception e) {
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("无法安装更新"))
                    .setMessage(Lang.t("无法打开系统安装器，请稍后重试。"))
                    .setPositiveButton(Lang.t("知道了"), null)
                    .show();
        }
    }

    private static String downloadProgressText(int pct, long received, long total,
                                               long bps, long etaSeconds) {
        StringBuilder sb = new StringBuilder();
        sb.append(Lang.t("下载中 ")).append(pct).append("% · ")
                .append(formatSize(received)).append(" / ").append(formatSize(total));
        if (bps > 0L) sb.append(" · ").append(formatSize(bps)).append("/s");
        if (etaSeconds > 0L) {
            sb.append(" · ").append(Lang.t("剩余 ")).append(formatDuration(etaSeconds));
        }
        return sb.toString();
    }

    private static String formatDuration(long seconds) {
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long secs = seconds % 60L;
        if (hours > 0L) return String.format(Locale.US, "%dh %02dm", hours, minutes);
        if (minutes > 0L) return String.format(Locale.US, "%dm %02ds", minutes, secs);
        return secs + "s";
    }

    public static String formatSize(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static void toast(Context c, String message) {
        Toast.makeText(c, message, Toast.LENGTH_SHORT).show();
    }
}
