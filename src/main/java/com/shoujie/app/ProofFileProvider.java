package com.shoujie.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 只读内容提供器：把备份导入的打卡图片/视频保存在应用内部，并通过 content://
 * 继续交给系统查看器或应用内图片加载使用。附件不需要导出到公共存储。
 */
public class ProofFileProvider extends ContentProvider {
    public static final String AUTHORITY = "com.shoujie.app.proofs";
    public static final String DIR = "proofs";

    public static Uri uriFor(String name) {
        return Uri.parse("content://" + AUTHORITY + "/" + name);
    }

    public static File dir(android.content.Context context) {
        File d = new File(context.getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (uri == null) throw new FileNotFoundException("no uri");
        if (mode != null && !mode.equals("r")) {
            throw new FileNotFoundException("read-only provider");
        }
        if (getContext() == null) throw new FileNotFoundException("no context");
        String name = uri.getLastPathSegment();
        if (name == null || name.isEmpty() || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("bad name");
        }
        File root = dir(getContext());
        File file = new File(root, name);
        try {
            String base = root.getCanonicalPath() + File.separator;
            if (!file.getCanonicalPath().startsWith(base)) {
                throw new FileNotFoundException("outside storage");
            }
        } catch (FileNotFoundException e) {
            throw e;
        } catch (Exception e) {
            throw new FileNotFoundException("bad path");
        }
        if (!file.exists() || !file.isFile()) throw new FileNotFoundException("missing");
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        String name = uri == null ? null : uri.getLastPathSegment();
        if (name == null) return "application/octet-stream";
        if (name.endsWith(".mp4") || name.endsWith(".webm") || name.endsWith(".mkv")) return "video/*";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".png")
                || name.endsWith(".webp") || name.endsWith(".gif")) return "image/*";
        return "application/octet-stream";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return null;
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
