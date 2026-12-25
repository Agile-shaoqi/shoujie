package com.shoujie.app;

import android.graphics.Path;

/** 开屏和锁机转场共用的有机墨滴/水波路径。 */
public final class FluidBlob {
    private FluidBlob() {}

    public static float clamp01(float x) {
        return x < 0f ? 0f : x > 1f ? 1f : x;
    }

    public static float easeInOutCubic(float t) {
        t = clamp01(t);
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    public static float easeOutCubic(float t) {
        t = clamp01(t);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    public static float smoothStep(float a, float b, float x) {
        if (a == b) return x < a ? 0f : 1f;
        float t = clamp01((x - a) / (b - a));
        return t * t * (3f - 2f * t);
    }

    public static Path buildPath(float cx, float cy, float radius, float phase) {
        Path path = new Path();
        radius = Math.max(0f, radius);
        if (radius <= 0.5f) return path;
        int n = 160;
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            float th = (float) (2.0 * Math.PI * i / n);
            float wob = 1f
                    + 0.060f * (float) Math.sin(5f * th + phase * 2.6f + 0.8f * (float) Math.sin(3f * th - phase * 1.7f))
                    + 0.030f * (float) Math.sin(9f * th - phase * 3.1f)
                    + 0.012f * (float) Math.sin(14f * th + phase * 1.3f);
            float rr = radius * wob;
            xs[i] = cx + (float) Math.cos(th) * rr;
            ys[i] = cy + (float) Math.sin(th) * rr;
        }
        path.moveTo(xs[0], ys[0]);
        for (int i = 1; i < n; i++) path.lineTo(xs[i], ys[i]);
        path.close();
        if (radius > 35f) {
            for (int k = 0; k < 3; k++) {
                float ang = (float) (-Math.PI / 2.0 + (k - 1) * 0.78 + 0.22 * Math.sin(phase * 2.0 + k * 1.3));
                float dist = radius * (1.056f + 0.036f * k);
                float dr = radius * (0.030f + 0.008f * k) + 2f;
                path.addCircle(cx + (float) Math.cos(ang) * dist,
                        cy + (float) Math.sin(ang) * dist, dr, Path.Direction.CW);
            }
        }
        return path;
    }
}
