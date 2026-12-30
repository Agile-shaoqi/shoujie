package com.shoujie.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/**
 * 只读内容提供器：只把应用内部 filesDir/share 下生成的分享 PNG 暴露给
 * 拿到临时 URI 授权的应用（系统分享面板）。
 *
 * 安全约束：
 * - 只读，任何写模式（w / wt / rw）都拒绝；
 * - 只允许读取 share 目录下一层的 .png 文件；
 * - 拒绝路径穿越、子目录、软链接逃逸、目录外文件与不存在的文件；
 * - 不接受 file:// URI，只通过 content:// 临时授权分享。
 */
public class ShareFileProvider extends ContentProvider {
    public static final String AUTHORITY = "com.shoujie.app.share";
    public static final String DIR = "share";
    public static final String MIME_PNG = "image/png";

    /** 分享图片的私有目录：context.getFilesDir()/share。 */
    public static File dir(Context context) {
        File d = new File(context.getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** 生成一份分享 PNG 的目标文件（仍在内部 share 目录内，文件名为安全 ASCII）。 */
    public static File reportFile(Context context, boolean month, String date) {
        String safeDate = date == null ? "" : date.replaceAll("[^0-9-]", "");
        String name = (month ? "shoujie-month-" : "shoujie-week-") + safeDate + ".png";
        return new File(dir(context), name);
    }

    public static File growthReportFile(Context context, boolean month, String date) {
        return growthReportFile(context, month ? 1 : 0, date);
    }

    /** Growth report file for 0 week, 1 month or 2 year. */
    public static File growthReportFile(Context context, int mode, String date) {
        String safeDate = date == null ? "" : date.replaceAll("[^0-9-]", "");
        String prefix = mode >= 2 ? "shoujie-growth-year-"
                : (mode == 1 ? "shoujie-growth-month-" : "shoujie-growth-week-");
        String name = prefix + safeDate + ".png";
        return new File(dir(context), name);
    }

    /**
     * 把 share 目录内的 PNG 文件转成 content:// URI。
     * 文件不在 share 目录内、不是 .png、或不存在时返回 null，调用方应据此提示失败。
     */
    public static Uri uriFor(Context context, File file) {
        if (context == null || file == null) return null;
        try {
            File root = dir(context);
            String name = file.getName();
            if (!isSafePngName(name)) return null;
            if (!file.isFile()) return null;
            String base = root.getCanonicalPath() + File.separator;
            File expected = new File(root, name);
            String expectedPath = expected.getCanonicalPath();
            if (!expectedPath.startsWith(base)) return null;
            String targetPath = file.getCanonicalPath();
            if (!targetPath.equals(expectedPath)) return null;
            return new Uri.Builder()
                    .scheme("content")
                    .authority(AUTHORITY)
                    .appendPath(name)
                    .build();
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isSafePngName(String name) {
        if (name == null) return false;
        if (!name.endsWith(".png") || name.length() <= 4) return false;
        if (name.startsWith(".")) return false;
        if (name.contains("/") || name.contains("\\") || name.contains("..")) return false;
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z')
                    || (ch >= '0' && ch <= '9') || ch == '-' || ch == '_' || ch == '.';
            if (!ok) return false;
        }
        return true;
    }

    private static String displayName(String name) {
        if (name.startsWith("shoujie-growth-week-")) return Lang.t("守界 · 小羊成长周报") + ".png";
        if (name.startsWith("shoujie-growth-month-")) return Lang.t("守界 · 小羊成长月报") + ".png";
        if (name.startsWith("shoujie-week-")) return Lang.t("守界 · 本周专注") + ".png";
        if (name.startsWith("shoujie-month-")) return Lang.t("守界 · 本月专注") + ".png";
        return name;
    }

    /** 把 Uri 解析为 share 目录内真实存在的 PNG 文件；任何不合法情况返回 null。 */
    private File resolve(Uri uri) {
        if (uri == null || getContext() == null) return null;
        if (!"content".equals(uri.getScheme())) return null;
        if (!AUTHORITY.equals(uri.getAuthority())) return null;
        List<String> segments = uri.getPathSegments();
        if (segments == null || segments.size() != 1) return null;
        String name = segments.get(0);
        if (!isSafePngName(name)) return null;
        try {
            File root = dir(getContext());
            String base = root.getCanonicalPath() + File.separator;
            File file = new File(root, name);
            String target = file.getCanonicalPath();
            if (!target.startsWith(base)) return null;
            if (!file.exists() || !file.isFile()) return null;
            return file;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode == null || !"r".equals(mode)) {
            throw new FileNotFoundException("read-only provider");
        }
        File file = resolve(uri);
        if (file == null) throw new FileNotFoundException("missing or not allowed");
        try {
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (FileNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new FileNotFoundException("cannot open file");
        }
    }

    @Override
    public String getType(Uri uri) {
        return resolve(uri) == null ? "application/octet-stream" : MIME_PNG;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        if (getContext() == null) return null;
        File file = resolve(uri);
        if (file == null) return null;
        String[] cols = projection == null
                ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}
                : projection;
        MatrixCursor cursor = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            String col = cols[i];
            if (OpenableColumns.DISPLAY_NAME.equals(col)) {
                row[i] = displayName(file.getName());
            } else if (OpenableColumns.SIZE.equals(col)) {
                row[i] = Long.valueOf(file.length());
            } else {
                row[i] = null;
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
