package com.shoujie.app;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * 本地数据备份：把数据库、设置、自定义背景和打卡证明附件打成一个 ZIP 文件。
 * 导入时先完整校验备份，再原子替换数据；替换失败会回滚当前数据。
 */
public final class BackupManager {
    public static final int FORMAT = 1;
    private static final String PREF_NAME = "shoujie";
    private static final String DB_ENTRY = "db/" + Db.DB_NAME;
    private static final String PREF_ENTRY = "prefs/shoujie.xml";
    private static final String BACKGROUND_FILE = "skin_custom_bg";
    private static final String BACKGROUND_ENTRY = "files/" + BACKGROUND_FILE;
    private static final String MANIFEST_ENTRY = "manifest.json";
    private static final Pattern PROOF_ENTRY = Pattern.compile("proofs/(\\d+)\\.media");
    private static final Pattern PROOF_FILE = Pattern.compile("(\\d+)\\.media");
    private static final Pattern FUTURE_COVER_ENTRY = Pattern.compile("future_covers/([A-Za-z0-9][A-Za-z0-9._-]{0,127})");
    private static final Pattern FUTURE_COVER_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,127}");
    private static final String[] REQUIRED_TABLES = {
            "categories", "templates", "generated", "occurrences", "sessions",
            "events", "checkin_proofs", "future_events"
    };

    public interface Callback {
        void onResult(boolean ok, String message);
    }

    private interface Sink {
        OutputStream open() throws Exception;
    }

    private interface Source {
        InputStream open() throws Exception;
    }

    private static final class ProofRow {
        long occurrenceId;
        String uri;
    }

    private BackupManager() {
    }

    public static void export(final Context context, final Uri target, final Callback callback) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            String message;
            try {
                int failed = exportSync(app, target);
                ok = true;
                message = failed <= 0 ? Lang.t("备份已导出。")
                        : Lang.t("备份已导出，但有 ") + failed + Lang.t(" 个证明附件未能读取，未包含在备份中。");
            } catch (Exception e) {
                message = Lang.t("导出失败：") + describe(e);
            }
            post(callback, ok, message);
        }, "shoujie-backup-export").start();
    }

    public static void restore(final Context context, final Uri source, final Callback callback) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            String message;
            try {
                AutoBackup.createRollbackSync(app);
                restoreSync(app, source);
                ok = true;
                message = Lang.t("数据已导入。");
            } catch (Exception e) {
                message = Lang.t("导入失败：") + describe(e);
            }
            post(callback, ok, message);
        }, "shoujie-backup-import").start();
    }

    /** Export a normal backup ZIP into a password-protected stream format. */
    public static void exportEncrypted(final Context context, final Uri target,
                                       final String password, final Callback callback) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            String message;
            File tmp = null;
            try {
                tmp = File.createTempFile("shoujie-export-", ".zip", app.getCacheDir());
                final File plain = tmp;
                int failed = exportSync(app, () -> new FileOutputStream(plain));
                OutputStream raw = app.getContentResolver().openOutputStream(target, "w");
                if (raw == null) throw new IOException(Lang.t("无法写入所选位置"));
                try (InputStream in = new FileInputStream(plain);
                     OutputStream out = new BufferedOutputStream(raw)) {
                    BackupCrypto.encrypt(in, out, password);
                    out.flush();
                }
                ok = true;
                message = failed <= 0 ? Lang.t("加密备份已导出。")
                        : Lang.t("加密备份已导出，但有 ") + failed + Lang.t(" 个证明附件未能读取，未包含在备份中。");
            } catch (Exception e) {
                message = Lang.t("加密导出失败：") + describe(e);
            } finally {
                if (tmp != null) tmp.delete();
            }
            post(callback, ok, message);
        }, "shoujie-backup-enc-export").start();
    }

    /** Decrypt a password protected backup and then run the same validated restore path. */
    public static void restoreEncrypted(final Context context, final Uri source,
                                        final String password, final Callback callback) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            String message;
            File tmp = null;
            try {
                tmp = File.createTempFile("shoujie-import-", ".zip", app.getCacheDir());
                final File plain = tmp;
                InputStream raw = app.getContentResolver().openInputStream(source);
                if (raw == null) throw new IOException(Lang.t("无法读取所选文件"));
                try (InputStream in = new BufferedInputStream(raw);
                     OutputStream out = new FileOutputStream(plain)) {
                    BackupCrypto.decrypt(in, out, password);
                }
                AutoBackup.createRollbackSync(app);
                restoreSync(app, () -> new FileInputStream(plain));
                ok = true;
                message = Lang.t("加密备份已导入。");
            } catch (Exception e) {
                message = Lang.t("加密导入失败：") + describe(e);
            } finally {
                if (tmp != null) tmp.delete();
            }
            post(callback, ok, message);
        }, "shoujie-backup-enc-import").start();
    }

    /** Preview a content URI without importing it. */
    public static String previewUri(Context app, Uri source) {
        File tmp = null;
        try {
            tmp = File.createTempFile("shoujie-merge-preview-", ".zip", app.getCacheDir());
            InputStream in = app.getContentResolver().openInputStream(source);
            if (in == null) return Lang.t("无法读取备份预览：") + Lang.t("无法读取所选文件");
            try (InputStream input = in; OutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = input.read(buffer)) > 0) out.write(buffer, 0, n);
            }
            return previewFile(app, tmp);
        } catch (Exception e) {
            return Lang.t("无法读取备份预览：") + describe(e);
        } finally {
            if (tmp != null) try { tmp.delete(); } catch (Exception ignored) {}
        }
    }

    /** Additive merge: keep current settings, append imported records without replacing. */
    public static void merge(final Context context, final Uri source, final Callback callback) {
        merge(context, source, true, callback);
    }

    public static void merge(final Context context, final Uri source,
                             final boolean skipDuplicates, final Callback callback) {
        final Context app = context.getApplicationContext();
        new Thread(() -> {
            boolean ok = false;
            String message;
            try {
                AutoBackup.createRollbackSync(app);
                mergeSync(app, source, skipDuplicates);
                ok = true;
                message = Lang.t("备份已合并导入。");
            } catch (Exception e) {
                message = Lang.t("合并导入失败：") + describe(e) + Lang.t("\n当前数据保持不变。");
            }
            post(callback, ok, message);
        }, "shoujie-backup-merge").start();
    }

    private static void mergeSync(Context app, Uri source, boolean skipDuplicates) throws Exception {
        File staging = new File(app.getCacheDir(), "backup_merge");
        deleteRecursive(staging);
        if (!staging.mkdirs()) throw new IOException(Lang.t("无法创建临时目录"));
        try {
            extractZip(app, () -> {
                InputStream in = app.getContentResolver().openInputStream(source);
                if (in == null) throw new IOException(Lang.t("无法读取所选文件"));
                return in;
            }, staging);
            File manifestFile = new File(staging, MANIFEST_ENTRY);
            if (!manifestFile.isFile()) throw new IOException(Lang.t("不是有效的守界备份文件"));
            JSONObject manifest = new JSONObject(readText(manifestFile));
            if (manifest.optInt("format", 0) != FORMAT) throw new IOException(Lang.t("无法识别的备份格式"));
            if (manifest.optInt("dbVersion", 0) > Db.DB_VERSION) throw new IOException(Lang.t("备份数据库版本较新，请先升级应用"));
            verifyChecksums(staging, manifest);
            File dbStage = new File(staging, DB_ENTRY);
            if (!dbStage.isFile()) throw new IOException(Lang.t("备份中缺少数据库文件"));
            validateDatabase(dbStage);
            mergeStaging(app, dbStage, staging, skipDuplicates);
        } finally {
            deleteRecursive(staging);
        }
    }

    private static void mergeStaging(Context app, File stage, File stagingDir,
                                     boolean skipDuplicates) throws Exception {
        SQLiteDatabase current = Db.get(app).getWritableDatabase();
        SQLiteDatabase imported = SQLiteDatabase.openDatabase(stage.getPath(), null,
                SQLiteDatabase.OPEN_READONLY);
        current.beginTransaction();
        try {
            Map<Long, Long> catMap = new HashMap<>();
            Map<String, Long> catByName = new HashMap<>();
            try (Cursor c = current.rawQuery("SELECT id,name FROM categories", null)) {
                while (c.moveToNext()) catByName.put(c.getString(1), c.getLong(0));
            }
            try (Cursor c = imported.rawQuery("SELECT id,name FROM categories", null)) {
                while (c.moveToNext()) {
                    long old = c.getLong(0);
                    String name = c.getString(1);
                    Long existing = catByName.get(name);
                    long now;
                    if (existing != null) now = existing;
                    else {
                        ContentValues cv = new ContentValues();
                        cv.put("name", name);
                        cv.put("created_at", System.currentTimeMillis());
                        cv.put("parent_id", 0);
                        now = current.insertOrThrow("categories", null, cv);
                        catByName.put(name, now);
                    }
                    catMap.put(old, now);
                }
            }
            java.util.Set<String> templateKeys = new java.util.HashSet<>();
            try (Cursor c = current.rawQuery(
                    "SELECT title,category_id,start_min,end_min,repeat_type,time_type FROM templates WHERE active=1", null)) {
                while (c.moveToNext()) templateKeys.add(templateKey(c.getString(0), c.getLong(1),
                        c.getInt(2), c.getInt(3), c.getString(4), c.getString(5)));
            }
            Map<Long, Long> templateMap = new HashMap<>();
            try (Cursor c = imported.rawQuery("SELECT * FROM templates", null)) {
                while (c.moveToNext()) {
                    long old = c.getLong(c.getColumnIndex("id"));
                    ContentValues v = copyRow(c, "id");
                    long oldCat = c.getLong(c.getColumnIndex("category_id"));
                    long newCat = catMap.containsKey(oldCat) ? catMap.get(oldCat) : 0L;
                    v.put("category_id", newCat);
                    if (v.containsKey("start_date")) {
                        String sd = v.getAsString("start_date");
                        if (sd == null || sd.compareTo(Util.today()) < 0) v.put("start_date", Util.today());
                    }
                    String key = templateKey(v.getAsString("title"), newCat,
                            v.getAsInteger("start_min") == null ? 0 : v.getAsInteger("start_min"),
                            v.getAsInteger("end_min") == null ? 0 : v.getAsInteger("end_min"),
                            v.getAsString("repeat_type"), v.getAsString("time_type"));
                    if (skipDuplicates && templateKeys.contains(key)) continue;
                    long nid = current.insertOrThrow("templates", null, v);
                    templateMap.put(old, nid);
                    templateKeys.add(key);
                }
            }
            java.util.Set<String> occKeys = new java.util.HashSet<>();
            try (Cursor c = current.rawQuery(
                    "SELECT date,title,start_min,end_min,time_type FROM occurrences WHERE deleted_at IS NULL", null)) {
                while (c.moveToNext()) occKeys.add(occKey(c.getString(0), c.getString(1),
                        c.getInt(2), c.getInt(3), c.getString(4)));
            }
            Map<Long, Long> occMap = new HashMap<>();
            try (Cursor c = imported.rawQuery("SELECT * FROM occurrences WHERE deleted_at IS NULL", null)) {
                while (c.moveToNext()) {
                    long old = c.getLong(c.getColumnIndex("id"));
                    ContentValues v = copyRow(c, "id");
                    long oldCat = c.getLong(c.getColumnIndex("category_id"));
                    v.put("category_id", catMap.containsKey(oldCat) ? catMap.get(oldCat) : 0L);
                    v.put("template_id", 0L); // keep merged history independent from imported repeating templates
                    String key = occKey(v.getAsString("date"), v.getAsString("title"),
                            v.getAsInteger("start_min") == null ? 0 : v.getAsInteger("start_min"),
                            v.getAsInteger("end_min") == null ? 0 : v.getAsInteger("end_min"),
                            v.getAsString("time_type"));
                    if (skipDuplicates && occKeys.contains(key)) continue;
                    long nid = current.insertOrThrow("occurrences", null, v);
                    occMap.put(old, nid);
                    occKeys.add(key);
                }
            }
            Map<Long, Long> sesMap = new HashMap<>();
            try (Cursor c = imported.rawQuery("SELECT * FROM sessions", null)) {
                while (c.moveToNext()) {
                    long old = c.getLong(c.getColumnIndex("id"));
                    long oldOcc = c.getLong(c.getColumnIndex("occurrence_id"));
                    Long newOcc = occMap.get(oldOcc);
                    if (newOcc == null) continue;
                    ContentValues v = copyRow(c, "id");
                    v.put("occurrence_id", newOcc);
                    long nid = current.insertOrThrow("sessions", null, v);
                    sesMap.put(old, nid);
                }
            }
            try (Cursor c = imported.rawQuery("SELECT * FROM interruptions", null)) {
                while (c.moveToNext()) {
                    long oldSes = c.getLong(c.getColumnIndex("session_id"));
                    long oldOcc = c.getLong(c.getColumnIndex("occurrence_id"));
                    Long newSes = sesMap.get(oldSes);
                    Long newOcc = occMap.get(oldOcc);
                    if (newSes == null || newOcc == null) continue;
                    ContentValues v = copyRow(c, "id");
                    v.put("session_id", newSes);
                    v.put("occurrence_id", newOcc);
                    current.insertOrThrow("interruptions", null, v);
                }
            }
            File proofDir = ProofFileProvider.dir(app);
            File stagingProofs = new File(stagingDir, "proofs");
            try (Cursor c = imported.rawQuery(
                    "SELECT occurrence_id,note,media_type,created_at FROM checkin_proofs", null)) {
                while (c.moveToNext()) {
                    long oldOcc = c.getLong(0);
                    Long newOcc = occMap.get(oldOcc);
                    if (newOcc == null) continue;
                    File sourceMedia = new File(stagingProofs, oldOcc + ".media");
                    String mediaUri = null;
                    if (sourceMedia.isFile()) {
                        File targetMedia = new File(proofDir, newOcc + ".media");
                        copyFile(sourceMedia, targetMedia);
                        mediaUri = ProofFileProvider.uriFor(targetMedia.getName()).toString();
                    }
                    ContentValues v = new ContentValues();
                    v.put("occurrence_id", newOcc);
                    v.put("note", c.isNull(1) ? null : c.getString(1));
                    if (mediaUri == null) v.putNull("media_uri"); else v.put("media_uri", mediaUri);
                    if (mediaUri == null) v.putNull("media_type"); else v.put("media_type", c.isNull(2) ? null : c.getString(2));
                    v.put("created_at", c.getLong(3));
                    current.insertWithOnConflict("checkin_proofs", null, v, SQLiteDatabase.CONFLICT_REPLACE);
                }
            }
            java.util.Set<String> futureKeys = new java.util.HashSet<>();
            try (Cursor c = current.rawQuery(
                    "SELECT title,date FROM future_events WHERE deleted_at IS NULL", null)) {
                while (c.moveToNext()) futureKeys.add(c.getString(0) + "\u001f" + c.getString(1));
            }
            try (Cursor c = imported.rawQuery("SELECT * FROM future_events WHERE deleted_at IS NULL", null)) {
                while (c.moveToNext()) {
                    ContentValues v = copyRow(c, "id");
                    String key = v.getAsString("title") + "\u001f" + v.getAsString("date");
                    if (skipDuplicates && futureKeys.contains(key)) continue;
                    current.insertOrThrow("future_events", null, v);
                    futureKeys.add(key);
                }
            }
            try (Cursor c = imported.rawQuery("SELECT * FROM growth_events", null)) {
                while (c.moveToNext()) {
                    ContentValues v = copyRow(c, "id");
                    String key = v.getAsString("event_key");
                    if (key == null) continue;
                    if (eventKeyExists(current, key)) key = "merged:" + key;
                    v.put("event_key", key);
                    current.insertWithOnConflict("growth_events", null, v, SQLiteDatabase.CONFLICT_IGNORE);
                }
            }
            current.setTransactionSuccessful();
            // Copy future cover files when they do not collide with an existing one.
            File stagingCovers = new File(stagingDir, "future_covers");
            File[] covers = stagingCovers.listFiles();
            if (covers != null) {
                File targetDir = FutureCovers.dir(app);
                if (!targetDir.exists()) targetDir.mkdirs();
                for (File f : covers) {
                    if (f == null || !f.isFile() || !FUTURE_COVER_NAME.matcher(f.getName()).matches()) continue;
                    File target = new File(targetDir, f.getName());
                    if (!target.exists()) copyFile(f, target);
                }
            }
        } catch (Exception e) {
            throw e;
        } finally {
            try { current.endTransaction(); } catch (Exception ignored) {}
            try { imported.close(); } catch (Exception ignored) {}
        }
    }

    private static String templateKey(String title, long category, int start, int end,
                                      String repeat, String timeType) {
        return (title == null ? "" : title) + "\u001f" + category + "\u001f" + start
                + "\u001f" + end + "\u001f" + (repeat == null ? "" : repeat)
                + "\u001f" + (timeType == null ? "" : timeType);
    }

    private static String occKey(String date, String title, int start, int end, String timeType) {
        return (date == null ? "" : date) + "\u001f" + (title == null ? "" : title)
                + "\u001f" + start + "\u001f" + end + "\u001f" + (timeType == null ? "" : timeType);
    }

    private static boolean eventKeyExists(SQLiteDatabase db, String key) {
        try (Cursor c = db.rawQuery("SELECT 1 FROM growth_events WHERE event_key=?",
                new String[]{key})) {
            return c.moveToFirst();
        }
    }

    private static ContentValues copyRow(Cursor c, String... skip) {
        ContentValues v = new ContentValues();
        for (int i = 0; i < c.getColumnCount(); i++) {
            String name = c.getColumnName(i);
            boolean skipped = false;
            for (String s : skip) if (s.equals(name)) { skipped = true; break; }
            if (skipped) continue;
            switch (c.getType(i)) {
                case Cursor.FIELD_TYPE_NULL: v.putNull(name); break;
                case Cursor.FIELD_TYPE_INTEGER: v.put(name, c.getLong(i)); break;
                case Cursor.FIELD_TYPE_FLOAT: v.put(name, c.getDouble(i)); break;
                case Cursor.FIELD_TYPE_BLOB: v.put(name, c.getBlob(i)); break;
                default: v.put(name, c.getString(i)); break;
            }
        }
        return v;
    }

    private static void post(Callback callback, boolean ok, String message) {
        if (callback == null) return;
        new Handler(Looper.getMainLooper()).post(() -> callback.onResult(ok, message));
    }

    private static String describe(Exception e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }

    /** Export to an app-private file (used by automatic backups and rollback points). */
    public static int exportToFileSync(Context app, File file) throws Exception {
        if (file == null) throw new IOException(Lang.t("无法写入所选位置"));
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        return exportSync(app, () -> new FileOutputStream(file));
    }

    /** Restore from an app-private file without creating another rollback point. */
    public static void restoreFileSync(Context app, File file) throws Exception {
        if (file == null || !file.isFile()) throw new IOException(Lang.t("找不到备份文件"));
        restoreSync(app, () -> new FileInputStream(file));
    }

    /** Human-readable preview for automatic backup / rollback confirmation. */
    public static String previewFile(Context app, File file) {
        if (file == null || !file.isFile()) return Lang.t("找不到备份文件。");
        File tmp = null;
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
            java.util.zip.ZipEntry manifestEntry = zip.getEntry(MANIFEST_ENTRY);
            if (manifestEntry == null) throw new IOException(Lang.t("不是有效的守界备份文件"));
            String manifestText;
            try (InputStream in = zip.getInputStream(manifestEntry)) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
                manifestText = new String(out.toByteArray(), "UTF-8");
            }
            JSONObject manifest = new JSONObject(manifestText);
            long createdAt = manifest.optLong("createdAt", file.lastModified());
            String version = manifest.optString("versionName", "");
            int dbVersion = manifest.optInt("dbVersion", 0);
            java.util.zip.ZipEntry dbEntry = zip.getEntry(DB_ENTRY);
            if (dbEntry == null) throw new IOException(Lang.t("备份中缺少数据库文件"));
            tmp = File.createTempFile("shoujie-preview-", ".db", app.getCacheDir());
            try (InputStream in = zip.getInputStream(dbEntry);
                 OutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            }
            validateDatabase(tmp);
            int plans = 0, checkins = 0, future = 0;
            SQLiteDatabase db = SQLiteDatabase.openDatabase(tmp.getPath(), null,
                    SQLiteDatabase.OPEN_READONLY);
            try {
                plans = count(db, "occurrences", "time_type != 'CHECKIN'");
                checkins = count(db, "occurrences", "time_type = 'CHECKIN'");
                future = count(db, "future_events", "archived = 0");
            } finally {
                try { db.close(); } catch (Exception ignored) {}
            }
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat(
                    "yyyy-MM-dd HH:mm", java.util.Locale.getDefault());
            StringBuilder sb = new StringBuilder();
            sb.append(Lang.t("备份时间：")).append(fmt.format(new java.util.Date(createdAt))).append("\n");
            if (!version.isEmpty()) sb.append(Lang.t("备份版本：")).append(version).append("\n");
            sb.append(Lang.t("数据库版本：")).append(dbVersion).append("\n");
            sb.append(Lang.t("计划记录：")).append(plans).append(Lang.t(" 条")).append("\n");
            sb.append(Lang.t("打卡记录：")).append(checkins).append(Lang.t(" 条")).append("\n");
            sb.append(Lang.t("未来倒计时：")).append(future).append(Lang.t(" 条")).append("\n");
            sb.append(Lang.t("文件大小：")).append(AutoBackup.readableSize(file.length()));
            return sb.toString();
        } catch (Exception e) {
            return Lang.t("无法读取备份预览：") + describe(e);
        } finally {
            if (tmp != null) {
                try { tmp.delete(); } catch (Exception ignored) {}
            }
        }
    }

    private static int count(SQLiteDatabase db, String table, String where) {
        try (Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + table
                + (where == null || where.isEmpty() ? "" : " WHERE " + where), null)) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    // ------------------------------------------------------------------ export

    private static int exportSync(Context app, Uri target) throws Exception {
        return exportSync(app, () -> {
            OutputStream raw = app.getContentResolver().openOutputStream(target, "w");
            if (raw == null) throw new IOException(Lang.t("无法写入所选位置"));
            return raw;
        });
    }

    private static int exportSync(Context app, Sink target) throws Exception {
        Db.get(app).getWritableDatabase();
        List<ProofRow> proofs = proofRows(app);
        app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().commit();
        File dbFile = app.getDatabasePath(Db.DB_NAME);
        File prefsFile = prefsFile(app);
        File bgFile = new File(app.getFilesDir(), BACKGROUND_FILE);
        Db.closeForBackup();
        int failed = 0;
        try {
            OutputStream raw = target.open();
            if (raw == null) throw new IOException(Lang.t("无法写入所选位置"));
            try (ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(raw))) {
                putFile(zos, DB_ENTRY, dbFile);
                if (prefsFile.isFile()) putFile(zos, PREF_ENTRY, prefsFile);
                if (bgFile.isFile()) putFile(zos, BACKGROUND_ENTRY, bgFile);
                JSONArray failedIds = new JSONArray();
                int mediaCount = 0;
                for (ProofRow row : proofs) {
                    InputStream in = null;
                    try {
                        in = app.getContentResolver().openInputStream(Uri.parse(row.uri));
                    } catch (Exception ignored) {
                        in = null;
                    }
                    if (in == null) {
                        failed++;
                        failedIds.put(row.occurrenceId);
                        continue;
                    }
                    try {
                        zos.putNextEntry(new ZipEntry("proofs/" + row.occurrenceId + ".media"));
                        copy(in, zos);
                        zos.closeEntry();
                        mediaCount++;
                    } catch (Exception e) {
                        throw new IOException(Lang.t("读取证明附件失败"), e);
                    } finally {
                        closeQuietly(in);
                    }
                }
                int futureCoverCount = 0;
                File[] covers = FutureCovers.dir(app).listFiles();
                if (covers != null) {
                    for (File f : covers) {
                        if (f == null || !f.isFile() || f.length() <= 0) continue;
                        if (!FUTURE_COVER_NAME.matcher(f.getName()).matches()) continue;
                        putFile(zos, "future_covers/" + f.getName(), f);
                        futureCoverCount++;
                    }
                }
                JSONObject manifest = new JSONObject();
                manifest.put("format", FORMAT);
                manifest.put("app", "shoujie");
                manifest.put("dbVersion", Db.DB_VERSION);
                manifest.put("createdAt", System.currentTimeMillis());
                manifest.put("proofCount", mediaCount);
                manifest.put("failedProofs", failedIds);
            manifest.put("futureCoverCount", futureCoverCount);
            JSONObject checksums = new JSONObject();
            checksums.put(DB_ENTRY, sha256File(dbFile));
            if (prefsFile.isFile()) checksums.put(PREF_ENTRY, sha256File(prefsFile));
            if (bgFile.isFile()) checksums.put(BACKGROUND_ENTRY, sha256File(bgFile));
            manifest.put("checksums", checksums);
                try {
                    PackageInfo pi = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
                    manifest.put("versionName", pi.versionName);
                    manifest.put("versionCode", pi.versionCode);
                } catch (Exception ignored) {
                }
                putText(zos, MANIFEST_ENTRY, manifest.toString());
                zos.finish();
            }
        } finally {
            try {
                Db.get(app).getWritableDatabase();
            } catch (Exception ignored) {
            }
        }
        return failed;
    }

    private static List<ProofRow> proofRows(Context app) {
        List<ProofRow> rows = new ArrayList<>();
        SQLiteDatabase db = Db.get(app).getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT occurrence_id,media_uri FROM checkin_proofs " +
                        "WHERE media_uri IS NOT NULL AND media_uri != ''", null)) {
            while (c.moveToNext()) {
                ProofRow row = new ProofRow();
                row.occurrenceId = c.getLong(0);
                row.uri = c.getString(1);
                if (row.uri != null && !row.uri.trim().isEmpty()) rows.add(row);
            }
        }
        return rows;
    }

    private static void putFile(ZipOutputStream zos, String name, File file) throws IOException {
        if (file == null || !file.isFile()) return;
        zos.putNextEntry(new ZipEntry(name));
        try (InputStream in = new FileInputStream(file)) {
            copy(in, zos);
        }
        zos.closeEntry();
    }

    private static void putText(ZipOutputStream zos, String name, String text) throws IOException {
        zos.putNextEntry(new ZipEntry(name));
        zos.write(text.getBytes("UTF-8"));
        zos.closeEntry();
    }

    // ------------------------------------------------------------------ import

    private static void restoreSync(Context app, Uri source) throws Exception {
        restoreSync(app, () -> {
            InputStream in = app.getContentResolver().openInputStream(source);
            if (in == null) throw new IOException(Lang.t("无法读取所选文件"));
            return in;
        });
    }

    private static void restoreSync(Context app, Source source) throws Exception {
        File staging = new File(app.getCacheDir(), "backup_import");
        deleteRecursive(staging);
        if (!staging.mkdirs()) throw new IOException(Lang.t("无法创建临时目录"));
        try {
            extractZip(app, source, staging);
            File manifestFile = new File(staging, MANIFEST_ENTRY);
            if (!manifestFile.isFile()) throw new IOException(Lang.t("不是有效的守界备份文件"));
            JSONObject manifest = new JSONObject(readText(manifestFile));
            int format = manifest.optInt("format", 0);
            if (format != FORMAT) {
                throw new IOException(format > FORMAT
                        ? Lang.t("备份文件来自更新版本的应用，请先升级应用")
                        : Lang.t("无法识别的备份格式"));
            }
            int manifestDb = manifest.optInt("dbVersion", 0);
            if (manifestDb > Db.DB_VERSION) {
                throw new IOException(Lang.t("备份数据库版本较新，请先升级应用"));
            }
            verifyChecksums(staging, manifest);
            File dbStage = new File(staging, DB_ENTRY);
            if (!dbStage.isFile()) throw new IOException(Lang.t("备份中缺少数据库文件"));
            validateDatabase(dbStage);
            Map<String, Object> prefs = new LinkedHashMap<>();
            File prefsStage = new File(staging, PREF_ENTRY);
            if (prefsStage.isFile()) prefs = parsePrefs(prefsStage);
            applyRestore(app, staging, dbStage, prefs);
        } finally {
            deleteRecursive(staging);
        }
    }

    private static void extractZip(Context app, Source source, File staging) throws Exception {
        try (InputStream in = source.open();
             ZipInputStream zis = new ZipInputStream(new BufferedInputStream(in))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                if (name == null || entry.isDirectory()) continue;
                String dest = null;
                if (MANIFEST_ENTRY.equals(name)) dest = MANIFEST_ENTRY;
                else if (DB_ENTRY.equals(name)) dest = DB_ENTRY;
                else if (PREF_ENTRY.equals(name)) dest = PREF_ENTRY;
                else if (BACKGROUND_ENTRY.equals(name)) dest = BACKGROUND_ENTRY;
                else {
                    Matcher m = PROOF_ENTRY.matcher(name);
                    if (m.matches()) {
                        dest = "proofs/" + m.group(1) + ".media";
                    } else {
                        Matcher cover = FUTURE_COVER_ENTRY.matcher(name);
                        if (cover.matches()) dest = "future_covers/" + cover.group(1);
                    }
                }
                if (dest == null) continue;
                File out = new File(staging, dest);
                File parent = out.getParentFile();
                if (parent != null) parent.mkdirs();
                if (out.exists()) throw new IOException(Lang.t("备份文件包含重复条目"));
                try (OutputStream os = new FileOutputStream(out)) {
                    copy(zis, os);
                }
                zis.closeEntry();
            }
        }
    }

    private static void validateDatabase(File file) throws Exception {
        SQLiteDatabase db = SQLiteDatabase.openDatabase(file.getPath(), null,
                SQLiteDatabase.OPEN_READONLY);
        try {
            int version = db.getVersion();
            if (version < 1 || version > Db.DB_VERSION) {
                throw new IOException(Lang.t("备份数据库版本不兼容"));
            }
            Set<String> tables = new HashSet<>();
            try (Cursor c = db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table'", null)) {
                while (c.moveToNext()) {
                    String name = c.getString(0);
                    if (name != null) tables.add(name);
                }
            }
            for (String required : REQUIRED_TABLES) {
                if (!tables.contains(required)) throw new IOException(Lang.t("备份数据库缺少必要的数据表"));
            }
            try (Cursor c = db.rawQuery("PRAGMA integrity_check", null)) {
                if (!c.moveToFirst() || !"ok".equalsIgnoreCase(c.getString(0))) {
                    throw new IOException(Lang.t("备份数据库已损坏"));
                }
            }
        } finally {
            try {
                db.close();
            } catch (Exception ignored) {
            }
        }
    }

    /** New backups carry SHA-256 for the files that become live app data. Old backups skip this. */
    private static void verifyChecksums(File staging, JSONObject manifest) throws Exception {
        JSONObject sums = manifest.optJSONObject("checksums");
        if (sums == null) return;
        Iterator<String> names = sums.keys();
        while (names.hasNext()) {
            String name = names.next();
            if (!DB_ENTRY.equals(name) && !PREF_ENTRY.equals(name) && !BACKGROUND_ENTRY.equals(name)) {
                continue;
            }
            File file = new File(staging, name);
            String expected = sums.optString(name, "");
            if (!file.isFile() || expected.isEmpty() || !expected.equalsIgnoreCase(sha256File(file))) {
                throw new IOException(Lang.t("备份文件校验失败，文件可能未完整复制"));
            }
        }
    }

    private static String sha256File(File file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) md.update(buffer, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format(java.util.Locale.US, "%02x", b & 0xFF));
        return sb.toString();
    }

    private static void applyRestore(Context app, File staging, File dbStage,
                                     Map<String, Object> importedPrefs) throws Exception {
        File dbFile = app.getDatabasePath(Db.DB_NAME);
        File proofsDir = ProofFileProvider.dir(app);
        File coversDir = FutureCovers.dir(app);
        File bgFile = new File(app.getFilesDir(), BACKGROUND_FILE);
        File dbRollback = new File(dbFile.getParentFile(), Db.DB_NAME + ".rollback");
        File proofsRollback = new File(app.getFilesDir(), "proofs.rollback");
        File coversRollback = new File(app.getFilesDir(), "future_covers.rollback");
        File bgRollback = new File(app.getFilesDir(), BACKGROUND_FILE + ".rollback");
        File stagingProofs = new File(staging, "proofs");
        File stagingCovers = new File(staging, "future_covers");
        File stagingBg = new File(staging, BACKGROUND_ENTRY);
        Map<String, Object> oldPrefs =
                new LinkedHashMap<>(app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getAll());

        deleteFile(dbRollback);
        deleteRecursive(proofsRollback);
        deleteRecursive(coversRollback);
        deleteFile(bgRollback);

        boolean dbPhase = false;
        boolean proofsPhase = false;
        boolean coversPhase = false;
        boolean bgPhase = false;
        boolean success = false;
        Db.closeForBackup();
        try {
            deleteSidecars(dbFile);
            if (dbFile.exists()) {
                if (!dbFile.renameTo(dbRollback)) throw new IOException(Lang.t("无法暂存当前数据库"));
            }
            dbPhase = true;
            if (proofsDir.exists()) {
                if (!proofsDir.renameTo(proofsRollback)) throw new IOException(Lang.t("无法暂存当前证明附件"));
                proofsPhase = true;
            } else {
                proofsPhase = true;
            }
            if (coversDir.exists()) {
                if (!coversDir.renameTo(coversRollback)) throw new IOException(Lang.t("无法暂存当前封面"));
                coversPhase = true;
            } else {
                coversPhase = true;
            }
            if (bgFile.exists()) {
                if (!bgFile.renameTo(bgRollback)) throw new IOException(Lang.t("无法暂存当前背景"));
                bgPhase = true;
            } else {
                bgPhase = true;
            }

            copyFile(dbStage, dbFile);
            ProofFileProvider.dir(app);
            File[] proofFiles = stagingProofs.listFiles();
            if (proofFiles != null) {
                for (File f : proofFiles) {
                    if (!f.isFile() || !PROOF_FILE.matcher(f.getName()).matches()) continue;
                    copyFile(f, new File(proofsDir, f.getName()));
                }
            }
            if (stagingCovers.isDirectory()) {
                if (!coversDir.exists()) coversDir.mkdirs();
                File[] coverFiles = stagingCovers.listFiles();
                if (coverFiles != null) {
                    for (File f : coverFiles) {
                        if (!f.isFile() || !FUTURE_COVER_NAME.matcher(f.getName()).matches()) continue;
                        copyFile(f, new File(coversDir, f.getName()));
                    }
                }
            }
            if (stagingBg.isFile()) copyFile(stagingBg, bgFile);
            applyPrefs(app, importedPrefs);
            updateImportedProofUris(app, proofsDir);
            success = true;
        } catch (Exception e) {
            try {
                Db.closeForBackup();
                if (dbPhase) {
                    deleteSidecars(dbFile);
                    deleteFile(dbFile);
                    if (dbRollback.exists()) dbRollback.renameTo(dbFile);
                }
                if (proofsPhase) {
                    deleteRecursive(proofsDir);
                    if (proofsRollback.exists()) proofsRollback.renameTo(proofsDir);
                }
                if (coversPhase) {
                    deleteRecursive(coversDir);
                    if (coversRollback.exists()) coversRollback.renameTo(coversDir);
                }
                if (bgPhase) {
                    deleteFile(bgFile);
                    if (bgRollback.exists()) bgRollback.renameTo(bgFile);
                }
                applyPrefs(app, oldPrefs);
            } catch (Exception ignored) {
            }
            throw e;
        } finally {
            if (success) {
                deleteFile(dbRollback);
                deleteRecursive(proofsRollback);
                deleteRecursive(coversRollback);
                deleteFile(bgRollback);
            }
        }
        FutureReminders.rescheduleAll(app);
        FutureCovers.clearCache();
        LockManager.resyncAfterRestore(app);
        Festival.invalidateCache();
    }

    private static void updateImportedProofUris(Context app, File proofsDir) throws Exception {
        SQLiteDatabase db = Db.get(app).getWritableDatabase();
        File[] files = proofsDir.listFiles();
        if (files == null) return;
        for (File f : files) {
            Matcher m = PROOF_FILE.matcher(f.getName());
            if (!m.matches()) continue;
            ContentValues v = new ContentValues();
            v.put("media_uri", ProofFileProvider.uriFor(f.getName()).toString());
            db.update("checkin_proofs", v, "occurrence_id=?", new String[]{m.group(1)});
        }
    }

    // ------------------------------------------------------------------ prefs

    private static File prefsFile(Context app) {
        File data = app.getFilesDir().getParentFile();
        return new File(new File(data, "shared_prefs"), PREF_NAME + ".xml");
    }

    private static Map<String, Object> parsePrefs(File file) throws Exception {
        Map<String, Object> map = new LinkedHashMap<>();
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        try { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); } catch (Exception ignored) {}
        try { factory.setFeature("http://xml.org/sax/features/external-general-entities", false); } catch (Exception ignored) {}
        try { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false); } catch (Exception ignored) {}
        try { factory.setExpandEntityReferences(false); } catch (Exception ignored) {}
        Document doc = factory.newDocumentBuilder().parse(file);
        Element root = doc.getDocumentElement();
        if (root == null) return map;
        NodeList children = root.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (!(node instanceof Element)) continue;
            Element e = (Element) node;
            String name = e.getAttribute("name");
            if (name == null || name.isEmpty()) continue;
            String tag = e.getTagName();
            String value = e.getAttribute("value");
            if ("string".equals(tag)) {
                map.put(name, e.getTextContent());
            } else if ("int".equals(tag)) {
                try {
                    map.put(name, Integer.parseInt(value));
                } catch (Exception ignored) {
                }
            } else if ("long".equals(tag)) {
                try {
                    map.put(name, Long.parseLong(value));
                } catch (Exception ignored) {
                }
            } else if ("float".equals(tag)) {
                try {
                    map.put(name, Float.parseFloat(value));
                } catch (Exception ignored) {
                }
            } else if ("boolean".equals(tag)) {
                map.put(name, Boolean.parseBoolean(value));
            } else if ("set".equals(tag)) {
                Set<String> set = new HashSet<>();
                NodeList items = e.getChildNodes();
                for (int j = 0; j < items.getLength(); j++) {
                    Node it = items.item(j);
                    if (it instanceof Element) set.add(it.getTextContent());
                }
                map.put(name, set);
            }
        }
        return map;
    }

    private static void applyPrefs(Context app, Map<String, Object> values) throws Exception {
        SharedPreferences.Editor editor =
                app.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().clear();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String k = entry.getKey();
            Object v = entry.getValue();
            if (v instanceof String) editor.putString(k, (String) v);
            else if (v instanceof Boolean) editor.putBoolean(k, (Boolean) v);
            else if (v instanceof Integer) editor.putInt(k, (Integer) v);
            else if (v instanceof Long) editor.putLong(k, (Long) v);
            else if (v instanceof Float) editor.putFloat(k, (Float) v);
            else if (v instanceof Set) {
                Set<String> set = new HashSet<>();
                for (Object o : (Set<?>) v) {
                    if (o != null) set.add(String.valueOf(o));
                }
                editor.putStringSet(k, set);
            }
        }
        if (!editor.commit()) throw new IOException(Lang.t("无法保存导入的设置"));
    }

    // ------------------------------------------------------------------ io helpers

    private static String readText(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            copy(in, out);
            return new String(out.toByteArray(), "UTF-8");
        }
    }

    private static void copyFile(File src, File dst) throws IOException {
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            copy(in, out);
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) != -1) {
            if (n > 0) out.write(buf, 0, n);
        }
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (Exception ignored) {
        }
    }

    private static void deleteSidecars(File dbFile) {
        if (dbFile == null) return;
        deleteFile(new File(dbFile.getPath() + "-wal"));
        deleteFile(new File(dbFile.getPath() + "-shm"));
        deleteFile(new File(dbFile.getPath() + "-journal"));
    }

    private static void deleteFile(File f) {
        if (f != null && f.exists()) {
            try {
                f.delete();
            } catch (Exception ignored) {
            }
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File child : children) deleteRecursive(child);
            }
        }
        try {
            f.delete();
        } catch (Exception ignored) {
        }
    }
}
