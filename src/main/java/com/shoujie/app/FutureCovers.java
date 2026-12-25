package com.shoujie.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.regex.Pattern;

/** 未来倒计时封面图：保存在本机 files/future_covers，随备份一起导出。 */
public final class FutureCovers {
    public static final String DIR_NAME = "future_covers";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9._-]+");
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 0 : value.getByteCount();
        }
    };

    private FutureCovers() {
    }

    public static void clearCache() {
        CACHE.evictAll();
    }

    public static File dir(Context context) {
        return new File(context.getFilesDir(), DIR_NAME);
    }

    public static File file(Context context, String name) {
        if (name == null || name.isEmpty() || !NAME.matcher(name).matches()) return null;
        return new File(dir(context), name);
    }

    public static boolean exists(Context context, String name) {
        File f = file(context, name);
        return f != null && f.isFile() && f.length() > 0;
    }

    public static String copyFromUri(Context context, Uri uri) {
        if (context == null || uri == null) return "";
        File dir = dir(context);
        if (!dir.exists() && !dir.mkdirs()) return "";
        String name = "cover_" + System.currentTimeMillis() + "_" + Math.abs((int) (Math.random() * 100000))
                + ".img";
        File target = new File(dir, name);
        InputStream in = null;
        FileOutputStream out = null;
        try {
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) return "";
            out = new FileOutputStream(target);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            return target.length() > 0 ? name : "";
        } catch (Exception e) {
            try {
                if (target.exists()) target.delete();
            } catch (Exception ignored) {
            }
            return "";
        } finally {
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {
            }
            try {
                if (out != null) out.close();
            } catch (Exception ignored) {
            }
        }
    }

    public static void delete(Context context, String name) {
        File f = file(context, name);
        if (f != null) {
            for (String key : CACHE.snapshot().keySet()) {
                if (key.startsWith(name + "@")) CACHE.remove(key);
            }
            try {
                if (f.isFile()) f.delete();
            } catch (Exception ignored) {
            }
        }
    }


    /** 选取相册图片后的小图预览，避免直接解码整张原图导致内存峰值。 */
    public static Bitmap loadPreview(Context context, android.net.Uri uri, int maxDim) {
        if (context == null || uri == null) return null;
        try (InputStream boundsIn = context.getContentResolver().openInputStream(uri)) {
            if (boundsIn == null) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(boundsIn, null, bounds);
            int sample = 1;
            int small = Math.min(bounds.outWidth, bounds.outHeight);
            while (small / sample > maxDim * 2) sample *= 2;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = sample;
                return BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    /** 小图用于列表/主页；内存缓存避免每次刷新都解码。 */
    public static Bitmap load(Context context, String name, int maxDim) {
        if (!exists(context, name)) return null;
        String key = name + "@" + maxDim;
        Bitmap cached = CACHE.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        File f = file(context, name);
        if (f == null) return null;
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
            int sample = 1;
            int small = Math.min(bounds.outWidth, bounds.outHeight);
            while (small / sample > maxDim * 2) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), opts);
            if (b != null) CACHE.put(key, b);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }
}
