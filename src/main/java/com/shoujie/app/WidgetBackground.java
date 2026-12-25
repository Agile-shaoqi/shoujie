package com.shoujie.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.LruCache;

/** Builds a rounded, readable widget background from the current skin/festival/custom colour. */
public final class WidgetBackground {
    private static final LruCache<String, Bitmap> CACHE =
            new LruCache<String, Bitmap>(14 * 1024 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value == null ? 0 : value.getByteCount();
                }
            };

    private WidgetBackground() {
    }

    public static Bitmap make(Context c, WidgetEnv.Spec env) {
        if (c == null || env == null) return null;
        String key = Skin.effectiveBgKey(c);
        boolean dark = Skin.isDarkMode(c);
        boolean custom = Skin.BG_CUSTOM.equals(key);
        String stamp = custom ? String.valueOf(Skin.customFile(c).lastModified()) : "x";
        String cacheKey = key + "|" + dark + "|" + env.widthPx + "x" + env.heightPx
                + "|" + stamp;
        Bitmap hit = CACHE.get(cacheKey);
        if (hit != null && !hit.isRecycled()) return hit;
        Bitmap result = render(c, key, dark, custom, env);
        if (result != null) CACHE.put(cacheKey, result);
        return result;
    }

    private static Bitmap render(Context c, String key, boolean dark, boolean custom,
                                 WidgetEnv.Spec env) {
        int w = Math.max(1, env.widthPx);
        int h = Math.max(1, env.heightPx);
        float density = c.getResources().getDisplayMetrics().density;
        // Use ARGB_8888: RGB_565 bitmaps are not displayed by some launchers,
        // leaving the widget with only its translucent glass background.
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        // The bitmap carries only the artwork/veil. Corners and the 24dp border now
        // come from the widget's rounded outline + foreground border drawable, so
        // they stay aligned even when the low-memory bitmap is scaled by the host.
        if (custom) {
            int main = dominantColor(c, Skin.getAccentColor(c));
            int top = mix(main, dark ? Color.BLACK : Color.WHITE, dark ? 0.48f : 0.22f);
            int bottom = mix(main, dark ? Color.BLACK : Color.WHITE, dark ? 0.76f : 0.62f);
            Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
            base.setShader(new LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, base);
            // Soft pixel texture derived from the custom background's main colour.
            Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
            dots.setColor(dark ? 0x24FFFFFF : 0x1C000000);
            int step = Math.max(10, Math.round(18f * density));
            int r = Math.max(1, Math.round(1.5f * density));
            for (int y = step / 2; y < h; y += step) {
                for (int x = step / 2; x < w; x += step) {
                    if (((x / step) + (y / step)) % 2 == 0) {
                        canvas.drawCircle(x, y, r, dots);
                    }
                }
            }
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setShader(new RadialGradient(w * 0.82f, h * 0.12f, Math.max(w, h) * 0.7f,
                    dark ? 0x30FFFFFF : 0x44FFFFFF, 0x00000000, Shader.TileMode.CLAMP));
            canvas.drawRect(0f, 0f, w, h, glow);
        } else {
            Bitmap source = Skin.loadBackgroundBitmap(c, key, w);
            if (source != null && !source.isRecycled()) {
                drawCenterCrop(canvas, source, w, h);
            } else {
                Paint fallback = new Paint(Paint.ANTI_ALIAS_FLAG);
                fallback.setShader(new LinearGradient(0f, 0f, 0f, h,
                        dark ? 0xFF14241F : 0xFFF3F0E7,
                        dark ? 0xFF08120F : 0xFFDDE8E2, Shader.TileMode.CLAMP));
                canvas.drawRect(0f, 0f, w, h, fallback);
            }
        }

        // Glass veil: keeps the widget text readable while keeping the artwork visible.
        Paint veil = new Paint();
        if (dark) {
            veil.setShader(new LinearGradient(0f, 0f, 0f, h,
                    0x88000000, 0xD4000000, Shader.TileMode.CLAMP));
        } else {
            veil.setShader(new LinearGradient(0f, 0f, 0f, h,
                    0x4DFFFFFF, 0xA6FFFFFF, Shader.TileMode.CLAMP));
        }
        canvas.drawRect(0f, 0f, w, h, veil);
        return out;
    }

    private static void drawCenterCrop(Canvas canvas, Bitmap source, int w, int h) {
        Rect src = new Rect();
        float bw = source.getWidth();
        float bh = source.getHeight();
        float targetRatio = (float) w / h;
        float imageRatio = bw / bh;
        if (imageRatio > targetRatio) {
            float sw = bh * targetRatio;
            float left = (bw - sw) / 2f;
            src.set(Math.round(left), 0, Math.round(left + sw), Math.round(bh));
        } else {
            float sh = bw / targetRatio;
            float top = (bh - sh) / 2f;
            src.set(0, Math.round(top), Math.round(bw), Math.round(top + sh));
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(source, src, new Rect(0, 0, w, h), paint);
    }

    private static int dominantColor(Context c, int fallback) {
        Bitmap bmp = Skin.loadBackgroundBitmap(c, Skin.BG_CUSTOM, 64);
        if (bmp == null || bmp.isRecycled()) return fallback;
        int[] counts = new int[4096];
        int[] sumsR = new int[4096];
        int[] sumsG = new int[4096];
        int[] sumsB = new int[4096];
        int stepX = Math.max(1, bmp.getWidth() / 48);
        int stepY = Math.max(1, bmp.getHeight() / 48);
        for (int y = 0; y < bmp.getHeight(); y += stepY) {
            for (int x = 0; x < bmp.getWidth(); x += stepX) {
                int p = bmp.getPixel(x, y);
                if (Color.alpha(p) < 128) continue;
                int r = Color.red(p);
                int g = Color.green(p);
                int b = Color.blue(p);
                int bucket = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
                counts[bucket]++;
                sumsR[bucket] += r;
                sumsG[bucket] += g;
                sumsB[bucket] += b;
            }
        }
        int best = -1;
        int bestCount = 0;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] > bestCount) {
                bestCount = counts[i];
                best = i;
            }
        }
        if (best < 0 || bestCount == 0) return fallback;
        return Color.rgb(sumsR[best] / bestCount, sumsG[best] / bestCount,
                sumsB[best] / bestCount);
    }

    private static int mix(int color, int other, float ratio) {
        ratio = Math.max(0f, Math.min(1f, ratio));
        int r = Math.round(Color.red(color) * (1f - ratio) + Color.red(other) * ratio);
        int g = Math.round(Color.green(color) * (1f - ratio) + Color.green(other) * ratio);
        int b = Math.round(Color.blue(color) * (1f - ratio) + Color.blue(other) * ratio);
        return Color.rgb(r, g, b);
    }

    public static void clearCache() {
        CACHE.evictAll();
    }
}
