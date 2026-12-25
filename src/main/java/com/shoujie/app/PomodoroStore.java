package com.shoujie.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/** 番茄钟状态的持久化（单行表 pomodoro_state，id=1）；读写失败均安全回退。 */
public final class PomodoroStore {
    private PomodoroStore() {
    }

    public static PomodoroManager.State load(Context context) {
        PomodoroManager.State st = new PomodoroManager.State();
        try {
            SQLiteDatabase db = Db.get(context).getReadableDatabase();
            try (Cursor c = db.rawQuery(
                    "SELECT phase,round,focus_min,short_min,long_min,rounds_per_long,phase_end," +
                            "session_id,last_session_id,occurrence_id,title,category_id,lock_mode," +
                            "whitelist,updated_at FROM pomodoro_state WHERE id=1", null)) {
                if (c.moveToFirst()) {
                    st.phase = c.getString(0) == null ? PomodoroManager.PHASE_IDLE : c.getString(0);
                    st.round = c.getInt(1);
                    st.focusMin = clamp(c.getInt(2), 1, 1440, 25);
                    st.shortMin = clamp(c.getInt(3), 1, 1440, 5);
                    st.longMin = clamp(c.getInt(4), 1, 1440, 15);
                    st.roundsPerLong = clamp(c.getInt(5), 1, 12, 4);
                    st.phaseEnd = c.getLong(6);
                    st.sessionId = c.getLong(7);
                    st.lastSessionId = c.getLong(8);
                    st.occurrenceId = c.getLong(9);
                    st.title = c.getString(10) == null ? "" : c.getString(10);
                    st.categoryId = c.getLong(11);
                    st.lockMode = c.getString(12) == null ? Util.MODE_LIGHT : c.getString(12);
                    st.whitelist = c.getString(13) == null ? "" : c.getString(13);
                    st.updatedAt = c.getLong(14);
                }
            }
        } catch (Exception ignored) {
        }
        if (st.phase == null || st.phase.isEmpty()) st.phase = PomodoroManager.PHASE_IDLE;
        return st;
    }

    public static void save(Context context, PomodoroManager.State st) {
        if (context == null || st == null) return;
        try {
            ContentValues v = new ContentValues();
            v.put("id", 1);
            v.put("phase", st.phase == null ? PomodoroManager.PHASE_IDLE : st.phase);
            v.put("round", st.round);
            v.put("focus_min", clamp(st.focusMin, 1, 1440, 25));
            v.put("short_min", clamp(st.shortMin, 1, 1440, 5));
            v.put("long_min", clamp(st.longMin, 1, 1440, 15));
            v.put("rounds_per_long", clamp(st.roundsPerLong, 1, 12, 4));
            v.put("phase_end", st.phaseEnd);
            v.put("session_id", st.sessionId);
            v.put("last_session_id", st.lastSessionId);
            v.put("occurrence_id", st.occurrenceId);
            v.put("title", st.title == null ? "" : st.title);
            v.put("category_id", st.categoryId);
            v.put("lock_mode", st.lockMode == null ? Util.MODE_LIGHT : st.lockMode);
            v.put("whitelist", st.whitelist == null ? "" : st.whitelist);
            v.put("updated_at", st.updatedAt);
            Db.get(context).getWritableDatabase()
                    .insertWithOnConflict("pomodoro_state", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        } catch (Exception ignored) {
        }
    }

    private static int clamp(int value, int min, int max, int fallback) {
        if (value < min || value > max) return fallback;
        return value;
    }
}
