package com.shoujie.app;

import android.graphics.Bitmap;
import android.os.SystemClock;

/** 把当前页截图从发起方交给下一屏 Activity 的一次性存储。 */
public final class TransitionSnapshot {
    private static Bitmap pending;
    private static long at;

    private TransitionSnapshot() {}

    public static synchronized void store(Bitmap bitmap) {
        if (bitmap == null) return;
        if (pending != null && pending != bitmap && !pending.isRecycled()) {
            try { pending.recycle(); } catch (Exception ignored) {}
        }
        pending = bitmap;
        at = SystemClock.elapsedRealtime();
    }

    public static synchronized Bitmap consume() {
        try {
            if (pending == null) return null;
            if (SystemClock.elapsedRealtime() - at > 5000L || pending.isRecycled()) {
                if (!pending.isRecycled()) pending.recycle();
                pending = null;
                return null;
            }
            Bitmap result = pending;
            pending = null;
            return result;
        } catch (Exception e) {
            pending = null;
            return null;
        }
    }

    public static synchronized void clear() {
        if (pending != null && !pending.isRecycled()) {
            try { pending.recycle(); } catch (Exception ignored) {}
        }
        pending = null;
    }
}
