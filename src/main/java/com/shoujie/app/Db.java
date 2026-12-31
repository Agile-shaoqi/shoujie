package com.shoujie.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Db extends SQLiteOpenHelper {
    public static final String DB_NAME = "shoujie.db";
    public static final int DB_VERSION = 19;
    private static final String SESSION_COLS =
            "id,occurrence_id,date,title,lock_mode,started_at,planned_end,accumulated," +
                    "segment_start,pause_until,status,ended_at,end_reason,note,interrupt_category";
    private static Db instance;
    /** 供提醒调度使用：任何会影响提醒的计划变动都据此重排闹钟。 */
    private final Context appContext;

    /** 备份/恢复数据库文件前关闭当前连接，下一次 Db.get() 会自动重新打开。 */
    public static synchronized void closeForBackup() {
        if (instance != null) {
            try {
                instance.close();
            } catch (Exception ignored) {
            }
            instance = null;
        }
    }

    public static synchronized Db get(Context context) {
        if (instance == null) {
            instance = new Db(context.getApplicationContext());
        }
        return instance;
    }

    private Db(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        this.appContext = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE categories(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "name TEXT UNIQUE NOT NULL," +
                "created_at INTEGER NOT NULL," +
                "parent_id INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE checkin_goals(" +
                "occurrence_id INTEGER PRIMARY KEY," +
                "target INTEGER NOT NULL DEFAULT 1," +
                "done INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE checkin_template_goals(" +
                "template_id INTEGER PRIMARY KEY," +
                "target INTEGER NOT NULL DEFAULT 1)");
        db.execSQL("CREATE TABLE templates(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "title TEXT NOT NULL," +
                "category_id INTEGER NOT NULL," +
                "start_min INTEGER NOT NULL," +
                "end_min INTEGER NOT NULL," +
                "repeat_type TEXT NOT NULL," +
                "lock_mode TEXT NOT NULL," +
                "whitelist TEXT NOT NULL DEFAULT ''," +
                "start_date TEXT NOT NULL," +
                "active INTEGER NOT NULL DEFAULT 1," +
                "created_at INTEGER NOT NULL," +
                "time_type TEXT NOT NULL DEFAULT 'RANGE'," +
                "streak_reset INTEGER NOT NULL DEFAULT 1," +
                "repeat_interval INTEGER NOT NULL DEFAULT 1," +
                "repeat_weekdays INTEGER NOT NULL DEFAULT 0," +
                "repeat_month_day INTEGER NOT NULL DEFAULT -1," +
                "repeat_end_date TEXT NOT NULL DEFAULT ''," +
                "holiday_skip INTEGER NOT NULL DEFAULT 1," +
                "weekend_shift INTEGER NOT NULL DEFAULT 0," +
                "remind_offsets TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE TABLE generated(" +
                "template_id INTEGER NOT NULL," +
                "date TEXT NOT NULL," +
                "PRIMARY KEY(template_id, date))");
        db.execSQL("CREATE TABLE template_skips(" +
                "template_id INTEGER NOT NULL," +
                "date TEXT NOT NULL," +
                "PRIMARY KEY(template_id, date))");
        db.execSQL("CREATE TABLE occurrences(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "template_id INTEGER," +
                "date TEXT NOT NULL," +
                "title TEXT NOT NULL," +
                "category_id INTEGER NOT NULL," +
                "start_min INTEGER NOT NULL," +
                "end_min INTEGER NOT NULL," +
                "lock_mode TEXT NOT NULL," +
                "whitelist TEXT NOT NULL DEFAULT ''," +
                "status TEXT NOT NULL DEFAULT 'PENDING'," +
                "actual_seconds INTEGER NOT NULL DEFAULT 0," +
                "reminded INTEGER NOT NULL DEFAULT 0," +
                "carried_from TEXT," +
                "created_at INTEGER NOT NULL," +
                "deleted_at INTEGER," +
                "time_type TEXT NOT NULL DEFAULT 'RANGE'," +
                "remind_offsets TEXT NOT NULL DEFAULT ''," +
                "remind_fired TEXT NOT NULL DEFAULT '')");
                db.execSQL("CREATE TABLE sessions(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "occurrence_id INTEGER NOT NULL," +
                "date TEXT NOT NULL," +
                "title TEXT NOT NULL," +
                "lock_mode TEXT NOT NULL," +
                "started_at INTEGER NOT NULL," +
                "planned_end INTEGER NOT NULL," +
                "accumulated INTEGER NOT NULL DEFAULT 0," +
                "segment_start INTEGER NOT NULL DEFAULT 0," +
                "pause_until INTEGER NOT NULL DEFAULT 0," +
                "status TEXT NOT NULL," +
                "ended_at INTEGER," +
                "end_reason TEXT," +
                "note TEXT NOT NULL DEFAULT ''," +
                "interrupt_category TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE TABLE interruptions(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "session_id INTEGER NOT NULL," +
                "occurrence_id INTEGER NOT NULL," +
                "date TEXT NOT NULL DEFAULT ''," +
                "kind TEXT NOT NULL," +
                "category TEXT NOT NULL DEFAULT ''," +
                "note TEXT NOT NULL DEFAULT ''," +
                "ts INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE pomodoro_state(" +
                "id INTEGER PRIMARY KEY CHECK (id=1)," +
                "phase TEXT NOT NULL DEFAULT 'IDLE'," +
                "round INTEGER NOT NULL DEFAULT 0," +
                "focus_min INTEGER NOT NULL DEFAULT 25," +
                "short_min INTEGER NOT NULL DEFAULT 5," +
                "long_min INTEGER NOT NULL DEFAULT 15," +
                "rounds_per_long INTEGER NOT NULL DEFAULT 4," +
                "phase_end INTEGER NOT NULL DEFAULT 0," +
                "session_id INTEGER NOT NULL DEFAULT 0," +
                "last_session_id INTEGER NOT NULL DEFAULT 0," +
                "occurrence_id INTEGER NOT NULL DEFAULT 0," +
                "title TEXT NOT NULL DEFAULT ''," +
                "category_id INTEGER NOT NULL DEFAULT 0," +
                "lock_mode TEXT NOT NULL DEFAULT 'LIGHT'," +
                "whitelist TEXT NOT NULL DEFAULT ''," +
                "updated_at INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE events(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "type TEXT NOT NULL," +
                "ts INTEGER NOT NULL," +
                "occurrence_id INTEGER," +
                "detail TEXT)");
        db.execSQL("CREATE TABLE growth_events(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "event_key TEXT UNIQUE NOT NULL," +
                "kind TEXT NOT NULL," +
                "source_id INTEGER NOT NULL," +
                "date TEXT NOT NULL," +
                "ts INTEGER NOT NULL," +
                "exp INTEGER NOT NULL," +
                "seconds INTEGER NOT NULL DEFAULT 0," +
                "label TEXT NOT NULL DEFAULT '')");
        db.execSQL("CREATE INDEX idx_growth_date ON growth_events(date)");
        db.execSQL("CREATE TABLE checkin_proofs(" +
                "occurrence_id INTEGER PRIMARY KEY," +
                "note TEXT," +
                "media_uri TEXT," +
                "media_type TEXT," +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE future_events(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "title TEXT NOT NULL," +
                "note TEXT NOT NULL DEFAULT ''," +
                "date TEXT NOT NULL," +
                "pinned INTEGER NOT NULL DEFAULT 0," +
                "created_at INTEGER NOT NULL," +
                "time TEXT NOT NULL DEFAULT ''," +
                "repeat_rule TEXT NOT NULL DEFAULT 'NONE'," +
                "category TEXT NOT NULL DEFAULT 'OTHER'," +
                "cover TEXT NOT NULL DEFAULT ''," +
                "remind_days TEXT NOT NULL DEFAULT ''," +
                "featured INTEGER NOT NULL DEFAULT 0," +
                "archived INTEGER NOT NULL DEFAULT 0," +
                "birth_no_year INTEGER NOT NULL DEFAULT 0," +
                "deleted_at INTEGER)");
        db.execSQL("CREATE INDEX idx_occ_date ON occurrences(date)");
        db.execSQL("CREATE INDEX idx_sess_status ON sessions(status)");
        createPlanCoachTables(db);
        seedCategories(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            // v0.1.x stored session milliseconds in actual_seconds. Convert old history to seconds.
            db.execSQL("UPDATE occurrences SET actual_seconds = actual_seconds / 1000");
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE templates ADD COLUMN time_type TEXT NOT NULL DEFAULT 'RANGE'");
            db.execSQL("ALTER TABLE occurrences ADD COLUMN time_type TEXT NOT NULL DEFAULT 'RANGE'");
            // New versions ask instead of auto-starting; allow today's pending
            // time-range plans to ask once after the upgrade.
            db.execSQL("UPDATE occurrences SET reminded=0 WHERE status='PENDING'");
        }
        if (oldVersion < 4) {
            db.execSQL("CREATE TABLE IF NOT EXISTS checkin_proofs(" +
                    "occurrence_id INTEGER PRIMARY KEY," +
                    "note TEXT," +
                    "media_uri TEXT," +
                    "media_type TEXT," +
                    "created_at INTEGER NOT NULL)");
        }
        if (oldVersion < 5) {
            db.execSQL("CREATE TABLE IF NOT EXISTS future_events(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "title TEXT NOT NULL," +
                    "note TEXT NOT NULL DEFAULT ''," +
                    "date TEXT NOT NULL," +
                    "pinned INTEGER NOT NULL DEFAULT 0," +
                    "created_at INTEGER NOT NULL)");
        }
        if (oldVersion < 6) {
            db.execSQL("ALTER TABLE future_events ADD COLUMN time TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE future_events ADD COLUMN repeat_rule TEXT NOT NULL DEFAULT 'NONE'");
            db.execSQL("ALTER TABLE future_events ADD COLUMN category TEXT NOT NULL DEFAULT 'OTHER'");
            db.execSQL("ALTER TABLE future_events ADD COLUMN cover TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE future_events ADD COLUMN remind_days TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE future_events ADD COLUMN featured INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE future_events ADD COLUMN archived INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 7) {
            // v0.11: pause is manual until Continue. Old PAUSED sessions stored
            // the 5-minute auto-resume deadline in pause_until and 0 in segment_start.
            long now = System.currentTimeMillis();
            db.execSQL("UPDATE sessions SET segment_start = CASE " +
                    "WHEN segment_start > 0 THEN segment_start " +
                    "WHEN pause_until > 300000 THEN pause_until - 300000 " +
                    "ELSE " + now + " END, " +
                    "pause_until = 0 WHERE status = 'PAUSED'");
            db.execSQL("UPDATE sessions SET pause_until = 0 WHERE status = 'AWAY'");
        }
        if (oldVersion < 8) {
            db.execSQL("ALTER TABLE templates ADD COLUMN streak_reset INTEGER NOT NULL DEFAULT 1");
        }
        if (oldVersion < 9) {
            db.execSQL("ALTER TABLE future_events ADD COLUMN birth_no_year INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 10) {
            db.execSQL("ALTER TABLE future_events ADD COLUMN deleted_at INTEGER");
        }
        if (oldVersion < 11) {
            db.execSQL("ALTER TABLE templates ADD COLUMN repeat_interval INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE templates ADD COLUMN repeat_weekdays INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE templates ADD COLUMN repeat_month_day INTEGER NOT NULL DEFAULT -1");
            db.execSQL("ALTER TABLE templates ADD COLUMN repeat_end_date TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE templates ADD COLUMN holiday_skip INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE templates ADD COLUMN weekend_shift INTEGER NOT NULL DEFAULT 0");
            db.execSQL("CREATE TABLE IF NOT EXISTS template_skips(" +
                    "template_id INTEGER NOT NULL,date TEXT NOT NULL," +
                    "PRIMARY KEY(template_id, date))");
        }
        if (oldVersion < 12) {
            // v12: 每条计划/模板可存多个提前提醒偏移（分钟，逗号分隔）以及已触发的提醒 token。
            // 旧数据默认空串 = 不设提前提醒，仍保留原有的“到点询问是否开始”。
            db.execSQL("ALTER TABLE templates ADD COLUMN remind_offsets TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE occurrences ADD COLUMN remind_offsets TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE occurrences ADD COLUMN remind_fired TEXT NOT NULL DEFAULT ''");
        }
        if (oldVersion < 13) {
            // v13: 结束备注/中断原因（与 session 关联）以及番茄钟持久状态。
            db.execSQL("ALTER TABLE sessions ADD COLUMN note TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE sessions ADD COLUMN interrupt_category TEXT NOT NULL DEFAULT ''");
            db.execSQL("CREATE TABLE IF NOT EXISTS interruptions(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "session_id INTEGER NOT NULL," +
                    "occurrence_id INTEGER NOT NULL," +
                    "date TEXT NOT NULL DEFAULT ''," +
                    "kind TEXT NOT NULL," +
                    "category TEXT NOT NULL DEFAULT ''," +
                    "note TEXT NOT NULL DEFAULT ''," +
                    "ts INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE IF NOT EXISTS pomodoro_state(" +
                    "id INTEGER PRIMARY KEY CHECK (id=1)," +
                    "phase TEXT NOT NULL DEFAULT 'IDLE'," +
                    "round INTEGER NOT NULL DEFAULT 0," +
                    "focus_min INTEGER NOT NULL DEFAULT 25," +
                    "short_min INTEGER NOT NULL DEFAULT 5," +
                    "long_min INTEGER NOT NULL DEFAULT 15," +
                    "rounds_per_long INTEGER NOT NULL DEFAULT 4," +
                    "phase_end INTEGER NOT NULL DEFAULT 0," +
                    "session_id INTEGER NOT NULL DEFAULT 0," +
                    "last_session_id INTEGER NOT NULL DEFAULT 0," +
                    "occurrence_id INTEGER NOT NULL DEFAULT 0," +
                    "title TEXT NOT NULL DEFAULT ''," +
                    "category_id INTEGER NOT NULL DEFAULT 0," +
                    "lock_mode TEXT NOT NULL DEFAULT 'LIGHT'," +
                    "whitelist TEXT NOT NULL DEFAULT ''," +
                    "updated_at INTEGER NOT NULL DEFAULT 0)");
        }
        if (oldVersion < 14) {
            db.execSQL("CREATE TABLE IF NOT EXISTS growth_events(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "event_key TEXT UNIQUE NOT NULL," +
                    "kind TEXT NOT NULL," +
                    "source_id INTEGER NOT NULL," +
                    "date TEXT NOT NULL," +
                    "ts INTEGER NOT NULL," +
                    "exp INTEGER NOT NULL," +
                    "seconds INTEGER NOT NULL DEFAULT 0," +
                    "label TEXT NOT NULL DEFAULT '')");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_growth_date ON growth_events(date)");
        }
        if (oldVersion < 15) {
            db.execSQL("ALTER TABLE categories ADD COLUMN parent_id INTEGER NOT NULL DEFAULT 0");
        }
        if (oldVersion < 16) {
            db.execSQL("CREATE TABLE IF NOT EXISTS checkin_goals(" +
                    "occurrence_id INTEGER PRIMARY KEY," +
                    "target INTEGER NOT NULL DEFAULT 1," +
                    "done INTEGER NOT NULL DEFAULT 0)");
            db.execSQL("CREATE TABLE IF NOT EXISTS checkin_template_goals(" +
                    "template_id INTEGER PRIMARY KEY," +
                    "target INTEGER NOT NULL DEFAULT 1)");
        }
        if (oldVersion < 17) {
            createPlanCoachTables(db);
        }
        if (oldVersion < 18) {
            repairOverdueCarryover(db);
        }
        if (oldVersion < 19) {
            // Check-in templates created before v19 inherited holiday_skip=1 just like
            // work plans, so a "daily" check-in silently vanished on every public
            // holiday. There is no holiday-skip control for the daily/weekday presets;
            // restore the literal meaning of "daily". Custom rules keep their choice.
            db.execSQL("UPDATE templates SET holiday_skip=0 WHERE time_type='CHECKIN' "
                    + "AND repeat_type IN ('DAILY','WEEKDAYS') AND holiday_skip=1");
        }
    }

    /**
     * Put back recurring instances and check-ins that v3.2.1's bulk overdue reschedule
     * mistakenly moved onto another date. Those rows already have their own generated copy
     * there, which is what produced duplicated cards. Only genuine one-off plans stay moved.
     */
    private void repairOverdueCarryover(SQLiteDatabase db) {
        db.execSQL("CREATE TEMP TABLE IF NOT EXISTS _carried_repair(" +
                "id INTEGER PRIMARY KEY, old_date TEXT)");
        db.execSQL("DELETE FROM _carried_repair");
        db.execSQL("INSERT OR REPLACE INTO _carried_repair(id,old_date) " +
                "SELECT id,carried_from FROM occurrences " +
                "WHERE carried_from IS NOT NULL AND carried_from<>'' " +
                "AND status='PENDING' AND (template_id>0 OR time_type='CHECKIN')");
        // Restore the template's original slot for recurring plans whose time was overwritten
        // by the bulk reschedule. Check-in rows have no meaningful time slot.
        db.execSQL("UPDATE occurrences SET " +
                "start_min=CASE WHEN template_id>0 THEN COALESCE((SELECT t.start_min FROM templates t WHERE t.id=occurrences.template_id),start_min) ELSE start_min END," +
                "end_min=CASE WHEN template_id>0 THEN COALESCE((SELECT t.end_min FROM templates t WHERE t.id=occurrences.template_id),end_min) ELSE end_min END " +
                "WHERE id IN (SELECT id FROM _carried_repair)");
        db.execSQL("UPDATE occurrences SET date=(SELECT r.old_date FROM _carried_repair r WHERE r.id=occurrences.id)," +
                "carried_from=NULL,reminded=0,remind_fired='' " +
                "WHERE id IN (SELECT id FROM _carried_repair)");
        db.execSQL("DROP TABLE IF EXISTS _carried_repair");
    }

    private void createPlanCoachTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS plan_meta(" +
                "occurrence_id INTEGER PRIMARY KEY," +
                "template_id INTEGER NOT NULL DEFAULT 0," +
                "estimated_min INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS plan_steps(" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                "occurrence_id INTEGER NOT NULL," +
                "title TEXT NOT NULL," +
                "done INTEGER NOT NULL DEFAULT 0," +
                "position INTEGER NOT NULL DEFAULT 0," +
                "created_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_plan_steps_occ ON plan_steps(occurrence_id)");
    }

    private void seedCategories(SQLiteDatabase db) {
        String[] names = {"学习", "工作", "运动", "阅读", "生活"};
        for (String name : names) {
            ContentValues v = new ContentValues();
            v.put("name", name);
            v.put("created_at", System.currentTimeMillis());
            db.insert("categories", null, v);
        }
    }

    public static class Category {
        public long id;
        public String name;
        public long parentId;
    }

    public static class Template {
        public long id;
        public String title;
        public long categoryId;
        public int startMin;
        public int endMin;
        public String repeatType;
        public String lockMode;
        public String whitelist;
        public String startDate;
        public String timeType;
        /** 重复打卡：中断后是否重新开始计时。 */
        public boolean streakReset = true;
        public int repeatInterval = 1;
        /** Monday=bit0 ... Sunday=bit6. */
        public int repeatWeekdays;
        public int repeatMonthDay = -1;
        public String repeatEndDate = "";
        public boolean holidaySkip = true;
        public boolean weekendShift;
        /** 提前提醒偏移（分钟，逗号分隔）；空串表示只保留到点提醒。 */
        public String remindOffsets = "";
    }

    public static class Occurrence {
        public long id;
        public long templateId;
        public String date;
        public String title;
        public long categoryId;
        public int startMin;
        public int endMin;
        public String lockMode;
        public String whitelist;
        public String status;
        public long actualSeconds;
        public boolean reminded;
        public String carriedFrom;
        public String timeType;
        /** 提前提醒偏移（分钟，逗号分隔）；从模板生成时复制，编辑时同步。 */
        public String remindOffsets = "";
        /** 已触发过的提前提醒 token（如 "o5,o30"）与补提醒标记，用于去重。 */
        public String remindFired = "";
    }

    public static class Session {
        public long id;
        public long occurrenceId;
        public String date;
        public String title;
        public String lockMode;
        public long startedAt;
        public long plannedEnd;
        public long accumulated; // milliseconds
        /** ACTIVE 时为当前专注段起点；PAUSED/AWAY 时存暂停或离开的起点。 */
        public long segmentStart;
        public long pauseUntil;
        public String status;
        public long endedAt;
        public String endReason;
        /** 结束备注（可补填）。 */
        public String note = "";
        /** 结束/中断原因类别；空串表示未记录。 */
        public String interruptCategory = "";
    }

    public static class InterruptionStat {
        public String category;
        public int count;
    }

    public static class CheckinProof {
        public String note;
        public String mediaUri;
        public String mediaType;
        public long createdAt;
    }

    public static class FutureEvent {
        public long id;
        public String title;
        public String note;
        public String date;
        public boolean pinned;
        public long createdAt;
        public String time = "";
        public String repeatRule = "NONE";
        public String category = "OTHER";
        public String cover = "";
        public String remindDays = "";
        public boolean featured;
        public boolean archived;
        /** True for the birthday event generated from My birthday when no birth year was provided. */
        public boolean birthNoYear;
    }

    public static class CategorySummary {
        public long categoryId;
        public String name;
        public int total;
        public int done;
        public int plannedMinutes;
        public long lockedSeconds;
    }

    public static class DayTotal {
        public String date;
        public long lockedSeconds;
    }

    public List<Category> categories() {
        List<Category> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,name,COALESCE(parent_id,0) FROM categories ORDER BY id", null)) {
            while (c.moveToNext()) {
                Category cat = new Category();
                cat.id = c.getLong(0);
                cat.name = c.getString(1);
                cat.parentId = c.getLong(2);
                list.add(cat);
            }
        }
        return list;
    }

    public String categoryName(long id) {
        String path = categoryPath(id);
        return path == null ? Lang.t("未分类") : path;
    }

    /** Display label for a category; a child shows "parent / child". */
    public String categoryPath(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT name,COALESCE(parent_id,0) FROM categories WHERE id=?",
                new String[]{String.valueOf(id)})) {
            if (!c.moveToFirst()) return null;
            String name = c.getString(0);
            long parent = c.getLong(1);
            if (parent > 0) {
                String pname = null;
                try (Cursor pc = getReadableDatabase().rawQuery(
                        "SELECT name FROM categories WHERE id=?",
                        new String[]{String.valueOf(parent)})) {
                    if (pc.moveToFirst()) pname = pc.getString(0);
                }
                if (pname != null) return Lang.t(pname) + " / " + Lang.t(name);
            }
            return Lang.t(name);
        }
    }

    public long addCategory(String name) {
        return addCategory(name, 0);
    }

    public long addCategory(String name, long parentId) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("created_at", System.currentTimeMillis());
        v.put("parent_id", Math.max(0, parentId));
        return getWritableDatabase().insert("categories", null, v);
    }

    public int categoryChildCount(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM categories WHERE parent_id=?",
                new String[]{String.valueOf(id)})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    public int categoryCount() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM categories", null)) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public boolean categoryInUse(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM occurrences WHERE category_id=? AND deleted_at IS NULL",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst() && c.getInt(0) > 0) return true;
        }
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM templates WHERE category_id=? AND active=1",
                new String[]{String.valueOf(id)})) {
            return c.moveToFirst() && c.getInt(0) > 0;
        }
    }

    public boolean deleteCategory(long id) {
        if (categoryCount() <= 1) return false;
        if (categoryInUse(id)) return false;
        if (categoryChildCount(id) > 0) return false;
        return getWritableDatabase().delete("categories", "id=?", new String[]{String.valueOf(id)}) > 0;
    }

    public List<Template> activeTemplates() {
        List<Template> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,title,category_id,start_min,end_min,repeat_type,lock_mode,whitelist,start_date " +
                        ",time_type,streak_reset,repeat_interval,repeat_weekdays,repeat_month_day," +
                        "repeat_end_date,holiday_skip,weekend_shift,remind_offsets FROM templates " +
                        "WHERE active=1 ORDER BY start_min,id", null)) {
            while (c.moveToNext()) list.add(readTemplate(c));
        }
        return list;
    }

    private Template readTemplate(Cursor c) {
        Template t = new Template();
        t.id = c.getLong(0);
        t.title = c.getString(1);
        t.categoryId = c.getLong(2);
        t.startMin = c.getInt(3);
        t.endMin = c.getInt(4);
        t.repeatType = c.getString(5);
        t.lockMode = c.getString(6);
        t.whitelist = c.getString(7);
        t.startDate = c.getString(8);
        t.timeType = c.getString(9);
        t.streakReset = c.getInt(10) != 0;
        t.repeatInterval = Math.max(1, c.getInt(11));
        t.repeatWeekdays = c.getInt(12);
        t.repeatMonthDay = c.getInt(13);
        t.repeatEndDate = c.getString(14) == null ? "" : c.getString(14);
        t.holidaySkip = c.getInt(15) != 0;
        t.weekendShift = c.getInt(16) != 0;
        t.remindOffsets = c.getString(17) == null ? "" : c.getString(17);
        return t;
    }

    public long insertTemplate(String title, long categoryId, int startMin, int endMin,
                               String repeatType, String lockMode, String whitelist,
                               String startDate, String timeType) {
        return insertTemplate(title, categoryId, startMin, endMin, repeatType, lockMode,
                whitelist, startDate, timeType, true);
    }

    public long insertTemplate(String title, long categoryId, int startMin, int endMin,
                               String repeatType, String lockMode, String whitelist,
                               String startDate, String timeType, boolean streakReset) {
        return insertTemplate(title, categoryId, startMin, endMin, repeatType, lockMode,
                whitelist, startDate, timeType, streakReset, 1, 0, -1, "", true, false);
    }

    public long insertTemplate(String title, long categoryId, int startMin, int endMin,
                               String repeatType, String lockMode, String whitelist,
                               String startDate, String timeType, boolean streakReset,
                               int repeatInterval, int repeatWeekdays, int repeatMonthDay,
                               String repeatEndDate, boolean holidaySkip, boolean weekendShift) {
        return insertTemplate(title, categoryId, startMin, endMin, repeatType, lockMode,
                whitelist, startDate, timeType, streakReset, repeatInterval, repeatWeekdays,
                repeatMonthDay, repeatEndDate, holidaySkip, weekendShift, "");
    }

    public long insertTemplate(String title, long categoryId, int startMin, int endMin,
                               String repeatType, String lockMode, String whitelist,
                               String startDate, String timeType, boolean streakReset,
                               int repeatInterval, int repeatWeekdays, int repeatMonthDay,
                               String repeatEndDate, boolean holidaySkip, boolean weekendShift,
                               String remindOffsets) {
        ContentValues v = new ContentValues();
        v.put("title", title);
        v.put("category_id", categoryId);
        v.put("start_min", startMin);
        v.put("end_min", endMin);
        v.put("repeat_type", repeatType);
        v.put("lock_mode", lockMode);
        v.put("whitelist", whitelist == null ? "" : whitelist);
        v.put("start_date", startDate);
        v.put("time_type", timeType == null ? Util.TIME_RANGE : timeType);
        v.put("streak_reset", streakReset ? 1 : 0);
        v.put("repeat_interval", Math.max(1, repeatInterval));
        v.put("repeat_weekdays", repeatWeekdays);
        v.put("repeat_month_day", repeatMonthDay);
        v.put("repeat_end_date", repeatEndDate == null ? "" : repeatEndDate);
        v.put("holiday_skip", holidaySkip ? 1 : 0);
        v.put("weekend_shift", weekendShift ? 1 : 0);
        v.put("remind_offsets", normalizeRemindOffsets(remindOffsets));
        v.put("active", 1);
        v.put("created_at", System.currentTimeMillis());
        long id = getWritableDatabase().insert("templates", null, v);
        reminderChanged();
        return id;
    }

    public Template template(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,title,category_id,start_min,end_min,repeat_type,lock_mode,whitelist,start_date " +
                        ",time_type,streak_reset,repeat_interval,repeat_weekdays,repeat_month_day," +
                        "repeat_end_date,holiday_skip,weekend_shift,remind_offsets FROM templates WHERE id=?",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return readTemplate(c);
        }
        return null;
    }

    public boolean isTemplateActive(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT 1 FROM templates WHERE id=? AND active=1",
                new String[]{String.valueOf(id)})) {
            return c.moveToFirst();
        }
    }

    public boolean updateTemplateStreakReset(long templateId, boolean reset) {
        ContentValues v = new ContentValues();
        v.put("streak_reset", reset ? 1 : 0);
        return getWritableDatabase().update("templates", v, "id=?",
                new String[]{String.valueOf(templateId)}) > 0;
    }

    /** 某个重复打卡模板已完成的所有打卡日期。 */
    public Set<String> checkinDoneDatesForTemplate(long templateId) {
        Set<String> dates = new HashSet<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT DISTINCT date FROM occurrences WHERE deleted_at IS NULL " +
                        "AND template_id=? AND time_type=? AND status=? ORDER BY date DESC",
                new String[]{String.valueOf(templateId), Util.TIME_CHECKIN, Util.STATUS_DONE})) {
            while (c.moveToNext()) dates.add(c.getString(0));
        }
        return dates;
    }

    /** Latest completed date for a repeating check-in template; empty when never done. */
    public String lastCheckinDoneDate(long templateId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT MAX(date) FROM occurrences WHERE deleted_at IS NULL " +
                        "AND template_id=? AND time_type=? AND status=?",
                new String[]{String.valueOf(templateId), Util.TIME_CHECKIN, Util.STATUS_DONE})) {
            if (c.moveToFirst()) {
                String v = c.getString(0);
                return v == null ? "" : v;
            }
        }
        return "";
    }

    public long insertOneTime(String title, long categoryId, String date, int startMin, int endMin,
                              String lockMode, String whitelist, String timeType) {
        return insertOneTime(title, categoryId, date, startMin, endMin, lockMode, whitelist,
                timeType, "");
    }

    public long insertOneTime(String title, long categoryId, String date, int startMin, int endMin,
                              String lockMode, String whitelist, String timeType,
                              String remindOffsets) {
        ContentValues v = occurrenceValues(0, title, categoryId, date, startMin, endMin,
                lockMode, whitelist, timeType, remindOffsets);
        v.put("created_at", System.currentTimeMillis());
        long id = getWritableDatabase().insert("occurrences", null, v);
        reminderChanged();
        return id;
    }

    private ContentValues occurrenceValues(long templateId, String title, long categoryId, String date,
                                            int startMin, int endMin, String lockMode,
                                            String whitelist, String timeType,
                                            String remindOffsets) {
        ContentValues v = new ContentValues();
        v.put("template_id", templateId);
        v.put("date", date);
        v.put("title", title);
        v.put("category_id", categoryId);
        v.put("start_min", startMin);
        v.put("end_min", endMin);
        v.put("lock_mode", lockMode);
        v.put("whitelist", whitelist == null ? "" : whitelist);
        v.put("status", Util.STATUS_PENDING);
        v.put("actual_seconds", 0);
        v.put("reminded", 0);
        v.put("time_type", timeType == null ? Util.TIME_RANGE : timeType);
        v.put("remind_offsets", normalizeRemindOffsets(remindOffsets));
        v.put("remind_fired", "");
        return v;
    }

    public void ensureDay(String date) {
        SQLiteDatabase db = getWritableDatabase();
        List<Template> templates = activeTemplates();
        db.beginTransaction();
        try {
            for (Template t : templates) {
                if (!Recurrence.isDue(t, date)) continue;
                if (isTemplateSkipped(db, t.id, date)) continue;
                if (isGenerated(db, t.id, date)) continue;
                ContentValues gv = new ContentValues();
                gv.put("template_id", t.id);
                gv.put("date", date);
                long row = db.insertWithOnConflict("generated", null, gv, SQLiteDatabase.CONFLICT_IGNORE);
                if (row == -1) continue;
                ContentValues ov = occurrenceValues(
                        t.id, t.title, t.categoryId, date, t.startMin, t.endMin,
                        t.lockMode, t.whitelist, t.timeType, t.remindOffsets);
                ov.put("created_at", System.currentTimeMillis());
                db.insert("occurrences", null, ov);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private boolean isTemplateSkipped(SQLiteDatabase db, long templateId, String date) {
        try (Cursor c = db.rawQuery(
                "SELECT 1 FROM template_skips WHERE template_id=? AND date=?",
                new String[]{String.valueOf(templateId), date})) {
            return c.moveToFirst();
        }
    }

    private boolean isGenerated(SQLiteDatabase db, long templateId, String date) {
        try (Cursor c = db.rawQuery(
                "SELECT 1 FROM generated WHERE template_id=? AND date=?",
                new String[]{String.valueOf(templateId), date})) {
            return c.moveToFirst();
        }
    }

    public void removeTemplate(long templateId, String today) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("UPDATE templates SET active=0 WHERE id=?", new Object[]{templateId});
            List<Long> pending = new ArrayList<>();
            try (Cursor c = db.rawQuery(
                    "SELECT id FROM occurrences WHERE template_id=? AND date>=? AND status=? AND deleted_at IS NULL",
                    new String[]{String.valueOf(templateId), today, Util.STATUS_PENDING})) {
                while (c.moveToNext()) pending.add(c.getLong(0));
            }
            for (long id : pending) {
                db.delete("events", "occurrence_id=?", new String[]{String.valueOf(id)});
                db.delete("sessions", "occurrence_id=?", new String[]{String.valueOf(id)});
                db.delete("checkin_proofs", "occurrence_id=?", new String[]{String.valueOf(id)});
                db.delete("interruptions", "occurrence_id=?", new String[]{String.valueOf(id)});
                db.delete("occurrences", "id=?", new String[]{String.valueOf(id)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        reminderChanged();
    }

    /** Undo a template removal: reactivate it and let today's removed pending row regenerate. */
    public void restoreTemplate(long templateId, String today) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("UPDATE templates SET active=1 WHERE id=?",
                    new Object[]{templateId});
            db.execSQL("DELETE FROM generated WHERE template_id=? AND date>=? " +
                            "AND NOT EXISTS (SELECT 1 FROM occurrences o " +
                            "WHERE o.template_id=generated.template_id " +
                            "AND o.date=generated.date AND o.deleted_at IS NULL)",
                    new Object[]{templateId, today});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        reminderChanged();
    }

    public List<Occurrence> occurrencesForDate(String date) {
        List<Occurrence> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired " +
                        "FROM occurrences WHERE date=? AND deleted_at IS NULL ORDER BY start_min,id",
                new String[]{date})) {
            while (c.moveToNext()) list.add(readOccurrence(c));
        }
        return list;
    }

    private Occurrence readOccurrence(Cursor c) {
        Occurrence o = new Occurrence();
        o.id = c.getLong(0);
        o.templateId = c.getLong(1);
        o.date = c.getString(2);
        o.title = c.getString(3);
        o.categoryId = c.getLong(4);
        o.startMin = c.getInt(5);
        o.endMin = c.getInt(6);
        o.lockMode = c.getString(7);
        o.whitelist = c.getString(8);
        o.status = c.getString(9);
        o.actualSeconds = c.getLong(10);
        o.reminded = c.getInt(11) != 0;
        o.carriedFrom = c.getString(12);
        o.timeType = c.getString(13);
        o.remindOffsets = c.getString(14) == null ? "" : c.getString(14);
        o.remindFired = c.getString(15) == null ? "" : c.getString(15);
        return o;
    }

    public Occurrence getOccurrence(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired " +
                        "FROM occurrences WHERE id=? AND deleted_at IS NULL",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return readOccurrence(c);
        }
        return null;
    }

    public List<Occurrence> pendingStartPrompts(String date, int nowMinutes) {
        List<Occurrence> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired FROM occurrences " +
                        "WHERE date=? AND deleted_at IS NULL AND status=? AND time_type=? " +
                        "AND reminded=0 AND start_min<=? AND end_min>? ORDER BY start_min,id",
                new String[]{date, Util.STATUS_PENDING, Util.TIME_RANGE,
                        String.valueOf(nowMinutes), String.valueOf(nowMinutes)})) {
            while (c.moveToNext()) list.add(readOccurrence(c));
        }
        return list;
    }

    public void setReminded(long id) {
        ContentValues v = new ContentValues();
        v.put("reminded", 1);
        getWritableDatabase().update("occurrences", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void clearReminded(long id) {
        ContentValues v = new ContentValues();
        v.put("reminded", 0);
        getWritableDatabase().update("occurrences", v, "id=?", new String[]{String.valueOf(id)});
    }

    /** 原子地把“到点询问”标记为已提醒；返回 true 表示这次由调用方负责发通知，避免 tick 与闹钟重复。 */
    public boolean claimReminded(long id) {
        ContentValues v = new ContentValues();
        v.put("reminded", 1);
        return getWritableDatabase().update("occurrences", v, "id=? AND reminded=0",
                new String[]{String.valueOf(id)}) > 0;
    }

    /** 某个提前提醒 token（如 "o5"）是否已经触发过。 */
    public static boolean hasRemindToken(String firedCsv, String token) {
        if (firedCsv == null || firedCsv.isEmpty() || token == null || token.isEmpty()) return false;
        for (String part : firedCsv.split(",")) {
            if (token.equals(part.trim())) return true;
        }
        return false;
    }

    /** 原子地标记一个提前提醒 token 已触发；同一 token 只成功一次，防止重复通知。 */
    public boolean claimRemindToken(long id, String token) {
        if (token == null || token.isEmpty()) return false;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String fired = "";
            try (Cursor c = db.rawQuery(
                    "SELECT remind_fired FROM occurrences WHERE id=? AND deleted_at IS NULL",
                    new String[]{String.valueOf(id)})) {
                if (!c.moveToFirst()) return false;
                fired = c.getString(0) == null ? "" : c.getString(0);
            }
            if (hasRemindToken(fired, token)) return false;
            ContentValues v = new ContentValues();
            v.put("remind_fired", fired.isEmpty() ? token : fired + "," + token);
            db.update("occurrences", v, "id=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    private static String normalizeRemindOffsets(String remindOffsets) {
        return remindOffsets == null ? "" : remindOffsets.trim();
    }

    /** 计划/模板变动后尽力重排提醒；失败不影响主流程。 */
    private void reminderChanged() {
        if (appContext == null) return;
        try {
            PlanReminders.rescheduleAll(appContext);
        } catch (Exception ignored) {
        }
    }

    /** Skip only this occurrence of a repeating template; future instances are unaffected. */
    public boolean skipOccurrence(long occurrenceId) {
        Occurrence o = getOccurrence(occurrenceId);
        if (o == null || o.templateId <= 0 || !Util.STATUS_PENDING.equals(o.status)) return false;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        boolean ok = false;
        try {
            ContentValues v = new ContentValues();
            v.put("template_id", o.templateId);
            v.put("date", o.date);
            db.insertWithOnConflict("template_skips", null, v, SQLiteDatabase.CONFLICT_REPLACE);
            int deleted = db.delete("occurrences", "id=? AND status=?",
                    new String[]{String.valueOf(occurrenceId), Util.STATUS_PENDING});
            if (deleted <= 0) return false;
            db.setTransactionSuccessful();
            ok = true;
        } finally {
            db.endTransaction();
        }
        if (ok) reminderChanged(); // 跳过后取消这次计划尚未触发的提醒
        return ok;
    }

    public Occurrence occurrenceForTemplate(long templateId, String date) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired FROM occurrences " +
                        "WHERE template_id=? AND date=? AND deleted_at IS NULL " +
                        "ORDER BY id LIMIT 1",
                new String[]{String.valueOf(templateId), date})) {
            if (c.moveToFirst()) return readOccurrence(c);
        }
        return null;
    }

    public void saveCheckinProof(long occurrenceId, String note, String mediaUri,
                                 String mediaType) {
        ContentValues v = new ContentValues();
        v.put("occurrence_id", occurrenceId);
        v.put("note", note == null ? "" : note);
        v.put("media_uri", mediaUri == null ? "" : mediaUri);
        v.put("media_type", mediaType == null ? "" : mediaType);
        v.put("created_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict(
                "checkin_proofs", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public CheckinProof getCheckinProof(long occurrenceId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT note,media_uri,media_type,created_at FROM checkin_proofs " +
                        "WHERE occurrence_id=?",
                new String[]{String.valueOf(occurrenceId)})) {
            if (c.moveToFirst()) {
                CheckinProof p = new CheckinProof();
                p.note = c.getString(0);
                p.mediaUri = c.getString(1);
                p.mediaType = c.getString(2);
                p.createdAt = c.getLong(3);
                return p;
            }
        }
        return null;
    }

    public void completeCheckin(long occurrenceId) {
        ContentValues v = new ContentValues();
        v.put("status", Util.STATUS_DONE);
        v.put("actual_seconds", 0);
        getWritableDatabase().update("occurrences", v, "id=?",
                new String[]{String.valueOf(occurrenceId)});
        reminderChanged();
    }

    /** Optional quantity target for a check-in; <=1 means a normal binary check-in. */
    public void setCheckinTarget(long occurrenceId, int target) {
        int done = checkinProgress(occurrenceId);
        ContentValues v = new ContentValues();
        v.put("occurrence_id", occurrenceId);
        v.put("target", Math.max(1, target));
        v.put("done", done);
        getWritableDatabase().insertWithOnConflict("checkin_goals", null, v,
                SQLiteDatabase.CONFLICT_REPLACE);
        if (done >= Math.max(1, target)) completeCheckin(occurrenceId);
    }

    public void setCheckinTemplateTarget(long templateId, int target) {
        int safe = Math.max(1, target);
        ContentValues v = new ContentValues();
        v.put("template_id", templateId);
        v.put("target", safe);
        getWritableDatabase().insertWithOnConflict("checkin_template_goals", null, v,
                SQLiteDatabase.CONFLICT_REPLACE);
        // Keep today's/future pending instances in sync when the series target changes.
        java.util.List<Long> ids = new java.util.ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id FROM occurrences WHERE template_id=? AND deleted_at IS NULL " +
                        "AND status=? AND date>=?",
                new String[]{String.valueOf(templateId), Util.STATUS_PENDING, Util.today()})) {
            while (c.moveToNext()) ids.add(c.getLong(0));
        }
        for (Long id : ids) {
            int done = checkinProgress(id);
            ContentValues g = new ContentValues();
            g.put("occurrence_id", id);
            g.put("target", safe);
            g.put("done", done);
            getWritableDatabase().insertWithOnConflict("checkin_goals", null, g,
                    SQLiteDatabase.CONFLICT_REPLACE);
            if (done >= safe) completeCheckin(id);
        }
    }

    public int checkinTarget(Occurrence o) {
        if (o == null) return 1;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT target FROM checkin_goals WHERE occurrence_id=?",
                new String[]{String.valueOf(o.id)})) {
            if (c.moveToFirst()) return Math.max(1, c.getInt(0));
        }
        if (o.templateId > 0) {
            try (Cursor c = getReadableDatabase().rawQuery(
                    "SELECT target FROM checkin_template_goals WHERE template_id=?",
                    new String[]{String.valueOf(o.templateId)})) {
                if (c.moveToFirst()) return Math.max(1, c.getInt(0));
            }
        }
        return 1;
    }

    public int checkinTemplateTarget(long templateId) {
        if (templateId <= 0) return 1;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT target FROM checkin_template_goals WHERE template_id=?",
                new String[]{String.valueOf(templateId)})) {
            if (c.moveToFirst()) return Math.max(1, c.getInt(0));
        }
        return 1;
    }

    public int checkinProgress(long occurrenceId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT done FROM checkin_goals WHERE occurrence_id=?",
                new String[]{String.valueOf(occurrenceId)})) {
            if (c.moveToFirst()) return Math.max(0, c.getInt(0));
        }
        return 0;
    }

    public int incrementCheckinProgress(long occurrenceId, int target) {
        int done = Math.min(Math.max(1, target), checkinProgress(occurrenceId) + 1);
        ContentValues v = new ContentValues();
        v.put("occurrence_id", occurrenceId);
        v.put("target", Math.max(1, target));
        v.put("done", done);
        getWritableDatabase().insertWithOnConflict("checkin_goals", null, v,
                SQLiteDatabase.CONFLICT_REPLACE);
        if (done >= Math.max(1, target)) completeCheckin(occurrenceId);
        return done;
    }

    public int checkinDoneCount() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM occurrences WHERE deleted_at IS NULL " +
                        "AND time_type=? AND status=?",
                new String[]{Util.TIME_CHECKIN, Util.STATUS_DONE})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public List<String> checkinDates() {
        List<String> dates = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT DISTINCT date FROM occurrences WHERE deleted_at IS NULL " +
                        "AND time_type=? AND status=? ORDER BY date DESC",
                new String[]{Util.TIME_CHECKIN, Util.STATUS_DONE})) {
            while (c.moveToNext()) dates.add(c.getString(0));
        }
        return dates;
    }

    public Set<String> activityDates(String from, String to) {
        Set<String> dates = new HashSet<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT DISTINCT date FROM occurrences WHERE deleted_at IS NULL " +
                        "AND date>=? AND date<=?",
                new String[]{from, to})) {
            while (c.moveToNext()) dates.add(c.getString(0));
        }
        return dates;
    }

    /** Undo a just-completed check-in or plan: reopen it and remove its growth event. */
    public void undoCompletion(long occurrenceId, String timeType) {
        ContentValues v = new ContentValues();
        v.put("status", Util.STATUS_PENDING);
        v.put("actual_seconds", 0);
        SQLiteDatabase db = getWritableDatabase();
        db.update("occurrences", v, "id=?", new String[]{String.valueOf(occurrenceId)});
        String prefix = Util.TIME_CHECKIN.equals(timeType) ? "checkin:" : "plan:";
        db.delete("growth_events", "event_key=?", new String[]{prefix + occurrenceId});
        if (Util.TIME_CHECKIN.equals(timeType)) {
            db.delete("checkin_goals", "occurrence_id=?", new String[]{String.valueOf(occurrenceId)});
        }
        reminderChanged();
    }

    /** Undo one increment of a quantity check-in. */
    public int undoCheckinProgress(long occurrenceId) {
        int target = checkinTarget(occurrenceId <= 0 ? null : getOccurrence(occurrenceId));
        int done = Math.max(0, checkinProgress(occurrenceId) - 1);
        ContentValues g = new ContentValues();
        g.put("occurrence_id", occurrenceId);
        g.put("target", Math.max(1, target));
        g.put("done", done);
        getWritableDatabase().insertWithOnConflict("checkin_goals", null, g,
                SQLiteDatabase.CONFLICT_REPLACE);
        if (done < Math.max(1, target)) {
            ContentValues v = new ContentValues();
            v.put("status", Util.STATUS_PENDING);
            v.put("actual_seconds", 0);
            getWritableDatabase().update("occurrences", v, "id=?",
                    new String[]{String.valueOf(occurrenceId)});
            getWritableDatabase().delete("growth_events", "event_key=?",
                    new String[]{"checkin:" + occurrenceId});
        }
        reminderChanged();
        return done;
    }

    public void markDone(long id) {
        ContentValues v = new ContentValues();
        v.put("status", Util.STATUS_DONE);
        getWritableDatabase().update("occurrences", v, "id=?",
                new String[]{String.valueOf(id)});
        reminderChanged();
    }

    public void updateOccurrence(long id, String status, long actualSeconds) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        v.put("actual_seconds", actualSeconds);
        getWritableDatabase().update("occurrences", v, "id=?", new String[]{String.valueOf(id)});
        reminderChanged();
    }

    /** Temporary start edits for one occurrence only; templates stay untouched. */
    public int updateOccurrenceForStart(long id, String title, long categoryId,
                                        int startMin, int endMin, String lockMode,
                                        String whitelist, String timeType) {
        ContentValues v = new ContentValues();
        v.put("title", title);
        v.put("category_id", categoryId);
        v.put("start_min", startMin);
        v.put("end_min", endMin);
        v.put("lock_mode", lockMode);
        v.put("whitelist", whitelist == null ? "" : whitelist);
        v.put("time_type", timeType);
        return getWritableDatabase().update("occurrences", v, "id=?",
                new String[]{String.valueOf(id)});
    }

    /** 编辑“只改这一次”：只更新这一条 occurrence，模板和其它实例不变。返回 null 表示成功，否则为提示文案。 */
    public String updateOccurrenceForEdit(long occurrenceId, String title, long categoryId,
                                          String date, int startMin, int endMin, String lockMode,
                                          String whitelist, String timeType) {
        return updateOccurrenceForEdit(occurrenceId, title, categoryId, date, startMin, endMin,
                lockMode, whitelist, timeType, null);
    }

    /**
     * 重载：remindOffsets 为 null 表示不改提醒设置（打卡等无时刻的计划）；
     * 非 null 时写入这条记录的提前提醒偏移。
     */
    public String updateOccurrenceForEdit(long occurrenceId, String title, long categoryId,
                                          String date, int startMin, int endMin, String lockMode,
                                          String whitelist, String timeType,
                                          String remindOffsets) {
        String err = null;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Occurrence o = occurrenceById(db, occurrenceId);
            if (o == null) return Lang.t("这条记录已不存在。");
            if (date == null || date.isEmpty()) return Lang.t("请选择日期。");
            String time = timeType == null ? Util.TIME_RANGE : timeType;
            boolean dateChanged = !date.equals(o.date);
            boolean timeChanged = startMin != o.startMin || endMin != o.endMin
                    || !time.equals(o.timeType);
            boolean offsetsChanged = remindOffsets != null
                    && !normalizeRemindOffsets(remindOffsets)
                    .equals(o.remindOffsets == null ? "" : o.remindOffsets);
            if (dateChanged && o.templateId > 0) {
                try (Cursor c = db.rawQuery(
                        "SELECT 1 FROM occurrences WHERE template_id=? AND date=? " +
                                "AND deleted_at IS NULL AND id<>? LIMIT 1",
                        new String[]{String.valueOf(o.templateId), date,
                                String.valueOf(occurrenceId)})) {
                    if (c.moveToFirst()) {
                        return Lang.t("目标日期已经有这个重复计划的另一条记录，换个日期试试。");
                    }
                }
                // 旧日期记为跳过，避免 ensureDay 再次生成；新日期补 generated 并清掉跳过标记。
                ContentValues skip = new ContentValues();
                skip.put("template_id", o.templateId);
                skip.put("date", o.date);
                db.insertWithOnConflict("template_skips", null, skip,
                        SQLiteDatabase.CONFLICT_REPLACE);
                ensureGeneratedRow(db, o.templateId, date);
                db.delete("template_skips", "template_id=? AND date=?",
                        new String[]{String.valueOf(o.templateId), date});
            }
            ContentValues v = occurrenceEditValues(title, categoryId, date, startMin, endMin,
                    lockMode, whitelist, time);
            if (remindOffsets != null) {
                v.put("remind_offsets", normalizeRemindOffsets(remindOffsets));
            }
            if ((dateChanged || timeChanged) && Util.STATUS_PENDING.equals(o.status)) {
                // 时间/日期改了，允许到新时间再询问一次是否开始。
                v.put("reminded", 0);
            }
            if (dateChanged || timeChanged || offsetsChanged) {
                // 提醒相关的时刻变了，旧的已触发记录作废，重新排提醒。
                v.put("remind_fired", "");
            }
            int rows = db.update("occurrences", v, "id=?",
                    new String[]{String.valueOf(occurrenceId)});
            if (rows <= 0) return Lang.t("保存失败，请重试。");
            db.setTransactionSuccessful();
            err = null;
        } finally {
            db.endTransaction();
        }
        if (err == null) reminderChanged();
        return err;
    }

    /**
     * 编辑“改全部重复”：更新模板，并同步锚点记录及之后仍未完成的待处理记录。
     * 已完成的记录保持历史不变；重复类型变为 NONE 时，锚点记录转为一次性记录，之后未完成的记录取消。
     * 返回 null 表示成功，否则为提示文案。
     */
    public String updateTemplateForEdit(long templateId, long anchorOccurrenceId,
                                        String title, long categoryId, int startMin, int endMin,
                                        String repeatType, String lockMode, String whitelist,
                                        String startDate, String timeType, boolean streakReset,
                                        int repeatInterval, int repeatWeekdays, int repeatMonthDay,
                                        String repeatEndDate, boolean holidaySkip,
                                        boolean weekendShift) {
        return updateTemplateForEdit(templateId, anchorOccurrenceId, title, categoryId, startMin,
                endMin, repeatType, lockMode, whitelist, startDate, timeType, streakReset,
                repeatInterval, repeatWeekdays, repeatMonthDay, repeatEndDate, holidaySkip,
                weekendShift, null);
    }

    /** 重载：remindOffsets 为 null 表示不改提醒设置；非 null 时写入模板并同步待处理记录。 */
    public String updateTemplateForEdit(long templateId, long anchorOccurrenceId,
                                        String title, long categoryId, int startMin, int endMin,
                                        String repeatType, String lockMode, String whitelist,
                                        String startDate, String timeType, boolean streakReset,
                                        int repeatInterval, int repeatWeekdays, int repeatMonthDay,
                                        String repeatEndDate, boolean holidaySkip,
                                        boolean weekendShift, String remindOffsets) {
        String err = null;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Occurrence anchor = occurrenceById(db, anchorOccurrenceId);
            if (anchor == null || anchor.templateId != templateId) {
                return Lang.t("这条记录已不存在。");
            }
            Template t = templateById(db, templateId);
            if (t == null) return Lang.t("这个重复计划已不存在。");
            if (!templateActiveById(db, templateId)) {
                return Lang.t("这个重复计划已删除，不能修改全部重复。");
            }
            String repeat = repeatType == null ? Recurrence.NONE : repeatType;
            String time = timeType == null ? Util.TIME_RANGE : timeType;
            boolean repeating = Recurrence.isRepeating(repeat);
            ContentValues tv = templateEditValues(title, categoryId, startMin, endMin, repeat,
                    lockMode, whitelist, startDate, time, streakReset,
                    repeatInterval, repeatWeekdays, repeatMonthDay,
                    repeating ? (repeatEndDate == null ? "" : repeatEndDate) : "",
                    holidaySkip, weekendShift);
            if (remindOffsets != null) {
                tv.put("remind_offsets", normalizeRemindOffsets(remindOffsets));
            }
            tv.put("active", repeating ? 1 : 0);
            int rows = db.update("templates", tv, "id=?",
                    new String[]{String.valueOf(templateId)});
            if (rows <= 0) return Lang.t("保存失败，请重试。");
            if (repeating) {
                Template newRule = new Template();
                newRule.id = templateId;
                newRule.repeatType = repeat;
                newRule.startDate = startDate;
                newRule.repeatEndDate = repeatEndDate == null ? "" : repeatEndDate;
                newRule.repeatInterval = Math.max(1, repeatInterval);
                newRule.repeatWeekdays = repeatWeekdays;
                newRule.repeatMonthDay = repeatMonthDay;
                newRule.holidaySkip = holidaySkip;
                newRule.weekendShift = weekendShift;
                syncPendingsAfterSeriesEdit(db, templateId, anchor, newRule, title, categoryId,
                        startMin, endMin, lockMode, whitelist, time, remindOffsets);
            } else {
                collapseSeries(db, templateId, anchor, title, categoryId,
                        startMin, endMin, lockMode, whitelist, time, remindOffsets);
            }
            db.setTransactionSuccessful();
            err = null;
        } finally {
            db.endTransaction();
        }
        if (err == null) reminderChanged();
        return err;
    }

    private void syncPendingsAfterSeriesEdit(SQLiteDatabase db, long templateId,
                                             Occurrence anchor, Template newRule,
                                             String title, long categoryId, int startMin,
                                             int endMin, String lockMode, String whitelist,
                                             String timeType, String remindOffsets) {
        List<Occurrence> pending = new ArrayList<>();
        try (Cursor c = db.rawQuery(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired FROM occurrences " +
                        "WHERE template_id=? AND deleted_at IS NULL AND status=? AND date>=? " +
                        "ORDER BY date,id",
                new String[]{String.valueOf(templateId), Util.STATUS_PENDING, anchor.date})) {
            while (c.moveToNext()) pending.add(readOccurrence(c));
        }
        for (Occurrence o : pending) {
            boolean isAnchor = o.id == anchor.id;
            if (!isAnchor && !Recurrence.isDue(newRule, o.date)) {
                // 新规则在这一天不发生：取消这条待处理记录，并清掉 generated 以免挡住以后重新生成。
                deletePendingOccurrence(db, o.id);
                db.delete("generated", "template_id=? AND date=?",
                        new String[]{String.valueOf(templateId), o.date});
                continue;
            }
            ContentValues v = occurrenceEditValues(title, categoryId, o.date, startMin, endMin,
                    lockMode, whitelist, timeType);
            boolean timeChanged = startMin != o.startMin || endMin != o.endMin
                    || !timeType.equals(o.timeType);
            boolean offsetsChanged = remindOffsets != null
                    && !normalizeRemindOffsets(remindOffsets)
                    .equals(o.remindOffsets == null ? "" : o.remindOffsets);
            if (remindOffsets != null) {
                v.put("remind_offsets", normalizeRemindOffsets(remindOffsets));
            }
            if (timeChanged) v.put("reminded", 0);
            if (timeChanged || offsetsChanged) v.put("remind_fired", "");
            db.update("occurrences", v, "id=?", new String[]{String.valueOf(o.id)});
            ensureGeneratedRow(db, templateId, o.date);
            db.delete("template_skips", "template_id=? AND date=?",
                    new String[]{String.valueOf(templateId), o.date});
        }
    }

    private void collapseSeries(SQLiteDatabase db, long templateId, Occurrence anchor,
                                String title, long categoryId, int startMin, int endMin,
                                String lockMode, String whitelist, String timeType,
                                String remindOffsets) {
        List<Occurrence> pending = new ArrayList<>();
        try (Cursor c = db.rawQuery(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired FROM occurrences " +
                        "WHERE template_id=? AND deleted_at IS NULL AND status=? ORDER BY date,id",
                new String[]{String.valueOf(templateId), Util.STATUS_PENDING})) {
            while (c.moveToNext()) pending.add(readOccurrence(c));
        }
        for (Occurrence o : pending) {
            if (o.id == anchor.id) {
                ContentValues v = occurrenceEditValues(title, categoryId, o.date, startMin, endMin,
                        lockMode, whitelist, timeType);
                v.put("template_id", 0);
                if (remindOffsets != null) {
                    v.put("remind_offsets", normalizeRemindOffsets(remindOffsets));
                    if (!normalizeRemindOffsets(remindOffsets)
                            .equals(o.remindOffsets == null ? "" : o.remindOffsets)) {
                        v.put("remind_fired", "");
                    }
                }
                if (startMin != o.startMin || endMin != o.endMin
                        || !timeType.equals(o.timeType)) {
                    v.put("reminded", 0);
                    v.put("remind_fired", "");
                }
                db.update("occurrences", v, "id=? AND status=?",
                        new String[]{String.valueOf(o.id), Util.STATUS_PENDING});
            } else if (o.date.compareTo(anchor.date) >= 0) {
                deletePendingOccurrence(db, o.id);
            } else {
                // 锚点之前尚未完成的记录保留为一次性记录，不受这次修改影响。
                ContentValues v = new ContentValues();
                v.put("template_id", 0);
                db.update("occurrences", v, "id=? AND status=?",
                        new String[]{String.valueOf(o.id), Util.STATUS_PENDING});
            }
        }
        db.delete("generated", "template_id=?", new String[]{String.valueOf(templateId)});
        db.delete("template_skips", "template_id=?", new String[]{String.valueOf(templateId)});
    }

    private Occurrence occurrenceById(SQLiteDatabase db, long id) {
        try (Cursor c = db.rawQuery(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired " +
                        "FROM occurrences WHERE id=? AND deleted_at IS NULL",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return readOccurrence(c);
        }
        return null;
    }

    private Template templateById(SQLiteDatabase db, long id) {
        try (Cursor c = db.rawQuery(
                "SELECT id,title,category_id,start_min,end_min,repeat_type,lock_mode,whitelist,start_date " +
                        ",time_type,streak_reset,repeat_interval,repeat_weekdays,repeat_month_day," +
                        "repeat_end_date,holiday_skip,weekend_shift,remind_offsets FROM templates WHERE id=?",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return readTemplate(c);
        }
        return null;
    }

    private boolean templateActiveById(SQLiteDatabase db, long id) {
        try (Cursor c = db.rawQuery("SELECT 1 FROM templates WHERE id=? AND active=1",
                new String[]{String.valueOf(id)})) {
            return c.moveToFirst();
        }
    }

    private ContentValues occurrenceEditValues(String title, long categoryId, String date,
                                               int startMin, int endMin, String lockMode,
                                               String whitelist, String timeType) {
        ContentValues v = new ContentValues();
        v.put("title", title);
        v.put("category_id", categoryId);
        v.put("date", date);
        v.put("start_min", startMin);
        v.put("end_min", endMin);
        v.put("lock_mode", lockMode == null ? Util.MODE_LIGHT : lockMode);
        v.put("whitelist", whitelist == null ? "" : whitelist);
        v.put("time_type", timeType == null ? Util.TIME_RANGE : timeType);
        return v;
    }

    private ContentValues templateEditValues(String title, long categoryId, int startMin,
                                             int endMin, String repeatType, String lockMode,
                                             String whitelist, String startDate, String timeType,
                                             boolean streakReset, int repeatInterval,
                                             int repeatWeekdays, int repeatMonthDay,
                                             String repeatEndDate, boolean holidaySkip,
                                             boolean weekendShift) {
        ContentValues v = new ContentValues();
        v.put("title", title);
        v.put("category_id", categoryId);
        v.put("start_min", startMin);
        v.put("end_min", endMin);
        v.put("repeat_type", repeatType);
        v.put("lock_mode", lockMode == null ? Util.MODE_LIGHT : lockMode);
        v.put("whitelist", whitelist == null ? "" : whitelist);
        v.put("start_date", startDate);
        v.put("time_type", timeType == null ? Util.TIME_RANGE : timeType);
        v.put("streak_reset", streakReset ? 1 : 0);
        v.put("repeat_interval", Math.max(1, repeatInterval));
        v.put("repeat_weekdays", repeatWeekdays);
        v.put("repeat_month_day", repeatMonthDay);
        v.put("repeat_end_date", repeatEndDate == null ? "" : repeatEndDate);
        v.put("holiday_skip", holidaySkip ? 1 : 0);
        v.put("weekend_shift", weekendShift ? 1 : 0);
        return v;
    }

    private void ensureGeneratedRow(SQLiteDatabase db, long templateId, String date) {
        ContentValues gv = new ContentValues();
        gv.put("template_id", templateId);
        gv.put("date", date);
        db.insertWithOnConflict("generated", null, gv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private void deletePendingOccurrence(SQLiteDatabase db, long occurrenceId) {
        String sid = String.valueOf(occurrenceId);
        db.delete("events", "occurrence_id=?", new String[]{sid});
        db.delete("sessions", "occurrence_id=?", new String[]{sid});
        db.delete("checkin_proofs", "occurrence_id=?", new String[]{sid});
        db.delete("interruptions", "occurrence_id=?", new String[]{sid});
        db.delete("occurrences", "id=? AND status=?",
                new String[]{sid, Util.STATUS_PENDING});
    }

    public Session activeSession() {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + SESSION_COLS + " FROM sessions " +
                        "WHERE status IN ('ACTIVE','PAUSED','AWAY') ORDER BY id DESC LIMIT 1", null)) {
            if (c.moveToFirst()) return readSession(c);
        }
        return null;
    }

    public Session session(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + SESSION_COLS + " FROM sessions WHERE id=?",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return readSession(c);
        }
        return null;
    }

    /** 某条计划最近一次结束的专注记录（用于在详情/历史里展示备注与原因）。 */
    public Session latestEndedSessionForOccurrence(long occurrenceId) {
        if (occurrenceId <= 0L) return null;
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + SESSION_COLS + " FROM sessions " +
                        "WHERE occurrence_id=? AND status='ENDED' ORDER BY ended_at DESC, id DESC LIMIT 1",
                new String[]{String.valueOf(occurrenceId)})) {
            if (c.moveToFirst()) return readSession(c);
        }
        return null;
    }

    public List<Session> endedSessions(String from, String to, int limit) {
        List<Session> list = new ArrayList<>();
        int safeLimit = within(limit, 1, 100);
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + SESSION_COLS + " FROM sessions " +
                        "WHERE status='ENDED' AND date>=? AND date<=? " +
                        "AND (occurrence_id=0 OR EXISTS (SELECT 1 FROM occurrences o " +
                        "WHERE o.id=sessions.occurrence_id AND o.deleted_at IS NULL)) " +
                        "ORDER BY ended_at DESC, id DESC LIMIT ?",
                new String[]{from, to, String.valueOf(safeLimit)})) {
            while (c.moveToNext()) list.add(readSession(c));
        }
        return list;
    }

    /** Full set of finished focus sessions for the annual report (no display cap). */
    public List<Session> endedSessionsForYear(int year) {
        List<Session> list = new ArrayList<>();
        String from = String.format(java.util.Locale.ROOT, "%04d-01-01", year);
        String to = String.format(java.util.Locale.ROOT, "%04d-12-31", year);
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT " + SESSION_COLS + " FROM sessions " +
                        "WHERE status='ENDED' AND date>=? AND date<=? " +
                        "AND (occurrence_id=0 OR EXISTS (SELECT 1 FROM occurrences o " +
                        "WHERE o.id=sessions.occurrence_id AND o.deleted_at IS NULL)) " +
                        "ORDER BY started_at ASC, id ASC",
                new String[]{from, to})) {
            while (c.moveToNext()) list.add(readSession(c));
        }
        return list;
    }

    /** Earliest start and latest end of the focus sessions belonging to one occurrence. */
    public long[] occurrenceTimeRange(long occurrenceId) {
        long start = 0L;
        long end = 0L;
        if (occurrenceId <= 0L) return new long[]{start, end};
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT started_at,ended_at FROM sessions WHERE occurrence_id=?",
                new String[]{String.valueOf(occurrenceId)})) {
            while (c.moveToNext()) {
                long s = c.getLong(0);
                long e = c.getLong(1);
                if (s > 0L && (start == 0L || s < start)) start = s;
                if (e > 0L && e > end) end = e;
            }
        }
        return new long[]{start, end};
    }

    private Session readSession(Cursor c) {
        Session s = new Session();
        s.id = c.getLong(0);
        s.occurrenceId = c.getLong(1);
        s.date = c.getString(2);
        s.title = c.getString(3);
        s.lockMode = c.getString(4);
        s.startedAt = c.getLong(5);
        s.plannedEnd = c.getLong(6);
        s.accumulated = c.getLong(7);
        s.segmentStart = c.getLong(8);
        s.pauseUntil = c.getLong(9);
        s.status = c.getString(10);
        s.endedAt = c.getLong(11);
        s.endReason = c.getString(12);
        s.note = c.getString(13) == null ? "" : c.getString(13);
        s.interruptCategory = c.getString(14) == null ? "" : c.getString(14);
        return s;
    }

    public long insertSession(Session s) {
        ContentValues v = new ContentValues();
        v.put("occurrence_id", s.occurrenceId);
        v.put("date", s.date);
        v.put("title", s.title);
        v.put("lock_mode", s.lockMode);
        v.put("started_at", s.startedAt);
        v.put("planned_end", s.plannedEnd);
        v.put("accumulated", s.accumulated);
        v.put("segment_start", s.segmentStart);
        v.put("pause_until", s.pauseUntil);
        v.put("status", s.status);
        v.put("ended_at", s.endedAt);
        v.put("end_reason", s.endReason);
        v.put("note", s.note == null ? "" : s.note);
        v.put("interrupt_category", s.interruptCategory == null ? "" : s.interruptCategory);
        return getWritableDatabase().insert("sessions", null, v);
    }

    public void updateSession(Session s) {
        ContentValues v = new ContentValues();
        v.put("planned_end", s.plannedEnd);
        v.put("accumulated", s.accumulated);
        v.put("segment_start", s.segmentStart);
        v.put("pause_until", s.pauseUntil);
        v.put("status", s.status);
        v.put("ended_at", s.endedAt);
        v.put("end_reason", s.endReason);
        v.put("note", s.note == null ? "" : s.note);
        v.put("interrupt_category", s.interruptCategory == null ? "" : s.interruptCategory);
        getWritableDatabase().update("sessions", v, "id=?", new String[]{String.valueOf(s.id)});
    }

    public void updateSessionNote(long sessionId, String note) {
        ContentValues v = new ContentValues();
        v.put("note", note == null ? "" : note);
        getWritableDatabase().update("sessions", v, "id=?", new String[]{String.valueOf(sessionId)});
    }

    /** 复盘里补选原因/补填备注：同步更新 sessions 与其最近一条 END/SWITCH 中断记录。 */
    public void updateSessionEndRecord(long sessionId, String category, String note) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("note", note == null ? "" : note);
            v.put("interrupt_category", category == null ? "" : category);
            db.update("sessions", v, "id=?", new String[]{String.valueOf(sessionId)});
            ContentValues iv = new ContentValues();
            iv.put("category", category == null ? "" : category);
            iv.put("note", note == null ? "" : note);
            db.execSQL("UPDATE interruptions SET category=?, note=? WHERE id=(" +
                            "SELECT id FROM interruptions WHERE session_id=? " +
                            "AND kind IN ('END','SWITCH') ORDER BY id DESC LIMIT 1)",
                    new Object[]{category == null ? "" : category, note == null ? "" : note,
                            sessionId});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public long insertInterruption(long sessionId, long occurrenceId, String date, String kind,
                                   String category, String note, long ts) {
        ContentValues v = new ContentValues();
        v.put("session_id", sessionId);
        v.put("occurrence_id", occurrenceId);
        v.put("date", date == null ? "" : date);
        v.put("kind", kind == null ? "" : kind);
        v.put("category", category == null ? "" : category);
        v.put("note", note == null ? "" : note);
        v.put("ts", ts);
        return getWritableDatabase().insert("interruptions", null, v);
    }

    /** 按日期范围统计各结束/中断原因出现次数（只统计未删除计划对应的记录）。 */
    public List<InterruptionStat> interruptionStats(String from, String to) {
        List<InterruptionStat> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT i.category, COUNT(*) FROM interruptions i " +
                        "JOIN occurrences o ON o.id=i.occurrence_id " +
                        "WHERE i.date>=? AND i.date<=? AND o.deleted_at IS NULL " +
                        "GROUP BY i.category ORDER BY COUNT(*) DESC, i.category ASC",
                new String[]{from, to})) {
            while (c.moveToNext()) {
                InterruptionStat s = new InterruptionStat();
                s.category = c.getString(0);
                s.count = c.getInt(1);
                list.add(s);
            }
        }
        return list;
    }

    private static int within(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }

    public void logEvent(String type, long ts, long occurrenceId, String detail) {
        ContentValues v = new ContentValues();
        v.put("type", type);
        v.put("ts", ts);
        v.put("occurrence_id", occurrenceId);
        v.put("detail", detail == null ? "" : detail);
        getWritableDatabase().insert("events", null, v);
    }

    public int pauseCountSince(long epochMs) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM events WHERE type='PAUSE' AND ts>=?",
                new String[]{String.valueOf(epochMs)})) {
            if (c.moveToFirst()) return c.getInt(0);
        }
        return 0;
    }

    public List<Occurrence> history(String from, String to, String statusFilter, long categoryId, int nowMinutes) {
        List<Occurrence> list = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired FROM occurrences " +
                        "WHERE deleted_at IS NULL AND date>=? AND date<=? AND status<>? " +
                        "AND (date<? OR status=? OR status=? OR (time_type=? AND end_min<=?)) ");
        List<String> args = new ArrayList<>();
        args.add(from);
        args.add(to);
        args.add(Util.STATUS_IN_PROGRESS);
        args.add(to);
        args.add(Util.STATUS_DONE);
        args.add(Util.STATUS_EARLY);
        args.add(Util.TIME_RANGE);
        args.add(String.valueOf(nowMinutes));
        if ("DONE".equals(statusFilter)) {
            sql.append("AND status=? ");
            args.add(Util.STATUS_DONE);
        } else if ("NOT_DONE".equals(statusFilter)) {
            sql.append("AND status<>? ");
            args.add(Util.STATUS_DONE);
        }
        if (categoryId > 0) {
            sql.append("AND category_id=? ");
            args.add(String.valueOf(categoryId));
        }
        sql.append("ORDER BY date DESC, start_min DESC, id DESC");
        try (Cursor c = getReadableDatabase().rawQuery(
                sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) list.add(readOccurrence(c));
        }
        return list;
    }

    /** Move a pending plan/check-in to the next day; returns false when it is not pending. */
    public boolean carryOccurrence(long id) {
        Occurrence o = getOccurrence(id);
        if (o == null || !PlanCarryPolicy.isCarryable(o.status, o.timeType, o.templateId)) return false;
        String next = Util.shiftDate(o.date, 1);
        ContentValues v = new ContentValues();
        v.put("date", next);
        v.put("status", Util.STATUS_PENDING);
        v.put("reminded", 0);
        v.put("remind_fired", "");
        v.put("carried_from", (o.carriedFrom == null || o.carriedFrom.isEmpty()) ? o.date : o.carriedFrom);
        boolean ok = getWritableDatabase().update("occurrences", v,
                "id=? AND deleted_at IS NULL", new String[]{String.valueOf(id)}) > 0;
        if (ok) reminderChanged();
        return ok;
    }

    /** Estimated minutes attached to this occurrence, falling back to its template estimate. */
    public int estimatedMinutes(long occurrenceId, long templateId) {
        int value = 0;
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT estimated_min FROM plan_meta WHERE occurrence_id=?",
                new String[]{String.valueOf(occurrenceId)});
        try {
            if (c.moveToFirst()) value = c.getInt(0);
        } finally {
            c.close();
        }
        if (value > 0 || templateId <= 0) return Math.max(0, value);
        c = getReadableDatabase().rawQuery(
                "SELECT estimated_min FROM plan_meta WHERE template_id=? AND estimated_min>0 " +
                        "ORDER BY occurrence_id DESC LIMIT 1",
                new String[]{String.valueOf(templateId)});
        try {
            if (c.moveToFirst()) value = c.getInt(0);
        } finally {
            c.close();
        }
        return Math.max(0, value);
    }

    public void setEstimatedMinutes(long occurrenceId, long templateId, int minutes) {
        ContentValues v = new ContentValues();
        v.put("occurrence_id", occurrenceId);
        v.put("template_id", templateId);
        v.put("estimated_min", Math.max(0, Math.min(1440, minutes)));
        getWritableDatabase().insertWithOnConflict("plan_meta", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public static class PlanStep {
        public long id;
        public long occurrenceId;
        public String title;
        public boolean done;
        public int position;
    }

    public List<PlanStep> planSteps(long occurrenceId) {
        List<PlanStep> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,occurrence_id,title,done,position FROM plan_steps " +
                        "WHERE occurrence_id=? ORDER BY position,id",
                new String[]{String.valueOf(occurrenceId)});
        try {
            while (c.moveToNext()) {
                PlanStep s = new PlanStep();
                s.id = c.getLong(0);
                s.occurrenceId = c.getLong(1);
                s.title = c.getString(2);
                s.done = c.getInt(3) != 0;
                s.position = c.getInt(4);
                out.add(s);
            }
        } finally {
            c.close();
        }
        return out;
    }

    public long addPlanStep(long occurrenceId, String title) {
        String safe = title == null ? "" : title.trim();
        if (safe.isEmpty()) return -1;
        if (safe.length() > 80) safe = safe.substring(0, 80);
        int pos = 0;
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM plan_steps WHERE occurrence_id=?",
                new String[]{String.valueOf(occurrenceId)});
        try {
            if (c.moveToFirst()) pos = c.getInt(0);
        } finally {
            c.close();
        }
        ContentValues v = new ContentValues();
        v.put("occurrence_id", occurrenceId);
        v.put("title", safe);
        v.put("position", pos);
        v.put("created_at", System.currentTimeMillis());
        return getWritableDatabase().insert("plan_steps", null, v);
    }

    public void setPlanStepDone(long id, boolean done) {
        ContentValues v = new ContentValues();
        v.put("done", done ? 1 : 0);
        getWritableDatabase().update("plan_steps", v, "id=?",
                new String[]{String.valueOf(id)});
    }

    public void deletePlanStep(long id) {
        getWritableDatabase().delete("plan_steps", "id=?",
                new String[]{String.valueOf(id)});
    }

    /** Focus seconds linked to a plan; includes the live running segment. */
    public long actualFocusSeconds(long occurrenceId, long nowMs) {
        long totalMs = 0;
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT accumulated,segment_start,status FROM sessions WHERE occurrence_id=?",
                new String[]{String.valueOf(occurrenceId)});
        try {
            while (c.moveToNext()) {
                totalMs += Math.max(0, c.getLong(0));
                if ((Util.STATUS_IN_PROGRESS.equals(c.getString(2))
                        || LockManager.STATUS_ACTIVE.equals(c.getString(2)))
                        && c.getLong(1) > 0) {
                    totalMs += Math.max(0, nowMs - c.getLong(1));
                }
            }
        } finally {
            c.close();
        }
        return totalMs / 1000L;
    }

    /** Move all unfinished overdue plans into the next free 5-minute slots from now. */
    public int rescheduleOverdue(String today, int nowMinutes) {
        if (today == null) return 0;
        SQLiteDatabase db = getWritableDatabase();
        List<Occurrence> pending = new ArrayList<>();
        Cursor c = db.rawQuery(
                "SELECT id,template_id,date,title,category_id,start_min,end_min,lock_mode,whitelist," +
                        "status,actual_seconds,reminded,carried_from,time_type,remind_offsets,remind_fired " +
                        "FROM occurrences WHERE date<? AND status=? AND deleted_at IS NULL ORDER BY date,start_min,id",
                new String[]{today, Util.STATUS_PENDING});
        try {
            while (c.moveToNext()) {
                Occurrence o = readOccurrence(c);
                // Only one-off plans may be moved. A recurring/check-in row already has its
                // own card on the following dates; moving it would duplicate the calendar.
                if (PlanCarryPolicy.isCarryable(o.status, o.timeType, o.templateId)) pending.add(o);
            }
        } finally {
            c.close();
        }
        if (pending.isEmpty()) return 0;
        int slot = PlanCoachPolicy.nextSlot(nowMinutes);
        int moved = 0;
        for (Occurrence o : pending) {
            int duration = Math.max(10, Math.min(180, o.endMin - o.startMin));
            if (slot + duration > 23 * 60 + 55) {
                today = Util.shiftDate(today, 1);
                slot = 8 * 60;
            }
            ContentValues v = new ContentValues();
            v.put("date", today);
            v.put("start_min", slot);
            v.put("end_min", slot + duration);
            v.put("reminded", 0);
            v.put("remind_fired", "");
            v.put("carried_from", (o.carriedFrom == null || o.carriedFrom.isEmpty()) ? o.date : o.carriedFrom);
            if (db.update("occurrences", v, "id=? AND deleted_at IS NULL",
                    new String[]{String.valueOf(o.id)}) > 0) moved++;
            slot = PlanCoachPolicy.nextSlot(slot + duration + 5);
        }
        if (moved > 0) {
            reminderChanged();
            logEvent("RESCHEDULE", System.currentTimeMillis(), 0, "moved=" + moved);
        }
        return moved;
    }

    public int setOccurrenceStatus(List<Long> ids, String status) {
        if (ids == null || ids.isEmpty()) return 0;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        int n = 0;
        try {
            ContentValues v = new ContentValues();
            v.put("status", status);
            for (Long id : ids) {
                if (id == null) continue;
                n += db.update("occurrences", v, "id=? AND deleted_at IS NULL",
                        new String[]{String.valueOf(id)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return n;
    }

    public int softDelete(List<Long> ids, long ts) {
        if (ids.isEmpty()) return 0;
        ContentValues v = new ContentValues();
        v.put("deleted_at", ts);
        String in = placeholders(ids.size());
        int rows = getWritableDatabase().update(
                "occurrences", v, "id IN (" + in + ") AND status<>?",
                mergeArgs(ids, Util.STATUS_IN_PROGRESS));
        if (rows > 0) reminderChanged();
        return rows;
    }

    private String[] mergeArgs(List<Long> ids, String extra) {
        String[] args = new String[ids.size() + 1];
        for (int i = 0; i < ids.size(); i++) args[i] = String.valueOf(ids.get(i));
        args[ids.size()] = extra;
        return args;
    }

    public int undoDelete(List<Long> ids) {
        if (ids.isEmpty()) return 0;
        ContentValues v = new ContentValues();
        v.putNull("deleted_at");
        int rows = getWritableDatabase().update(
                "occurrences", v, "id IN (" + placeholders(ids.size()) + ")", longArgs(ids));
        if (rows > 0) reminderChanged();
        return rows;
    }

    public void purgeDeleted(long cutoff) {
        SQLiteDatabase db = getWritableDatabase();
        List<Long> ids = new ArrayList<>();
        try (Cursor c = db.rawQuery(
                "SELECT id FROM occurrences WHERE deleted_at IS NOT NULL AND deleted_at<?",
                new String[]{String.valueOf(cutoff)})) {
            while (c.moveToNext()) ids.add(c.getLong(0));
        }
        if (ids.isEmpty()) return;
        db.beginTransaction();
        try {
            for (long id : ids) {
                db.delete("events", "occurrence_id=?", new String[]{String.valueOf(id)});
                db.delete("sessions", "occurrence_id=?", new String[]{String.valueOf(id)});
                db.delete("checkin_proofs", "occurrence_id=?", new String[]{String.valueOf(id)});
                db.delete("interruptions", "occurrence_id=?", new String[]{String.valueOf(id)});
                db.delete("occurrences", "id=?", new String[]{String.valueOf(id)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        reminderChanged();
    }

    private static String placeholders(int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(',');
            sb.append('?');
        }
        return sb.toString();
    }

    private static String[] longArgs(List<Long> ids) {
        String[] args = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) args[i] = String.valueOf(ids.get(i));
        return args;
    }

    public List<CategorySummary> categorySummary(String from, String to, int nowMinutes) {
        List<CategorySummary> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT c.id, c.name, COUNT(o.id), " +
                        "SUM(CASE WHEN o.status='DONE' THEN 1 ELSE 0 END), " +
                        "SUM(o.end_min-o.start_min), SUM(o.actual_seconds) " +
                        "FROM occurrences o JOIN categories c ON c.id=o.category_id " +
                        "WHERE o.deleted_at IS NULL AND o.date>=? AND o.date<=? " +
                        "AND (o.date<? OR o.start_min<=? OR o.status=? OR o.status=? OR o.status=?) " +
                        "GROUP BY c.id ORDER BY c.id",
                new String[]{from, to, to, String.valueOf(nowMinutes),
                        Util.STATUS_DONE, Util.STATUS_EARLY, Util.STATUS_IN_PROGRESS})) {
            while (c.moveToNext()) {
                CategorySummary s = new CategorySummary();
                s.categoryId = c.getLong(0);
                s.name = c.getString(1);
                s.total = c.getInt(2);
                s.done = c.getInt(3);
                s.plannedMinutes = c.getInt(4);
                s.lockedSeconds = c.getLong(5);
                list.add(s);
            }
        }
        return list;
    }

    public List<DayTotal> dailyLocked(String from, String to) {
        List<DayTotal> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT date, SUM(actual_seconds) FROM occurrences " +
                        "WHERE deleted_at IS NULL AND date>=? AND date<=? " +
                        "GROUP BY date ORDER BY date",
                new String[]{from, to})) {
            while (c.moveToNext()) {
                DayTotal d = new DayTotal();
                d.date = c.getString(0);
                d.lockedSeconds = c.getLong(1);
                list.add(d);
            }
        }
        return list;
    }

    /** 保存未来事件；featured 最多一个，归档的事件不会留在“首页主事件”里。 */
    public long saveFutureEvent(FutureEvent e) {
        SQLiteDatabase db = getWritableDatabase();
        e.featured = e.featured && !e.archived;
        ContentValues v = new ContentValues();
        v.put("title", e.title);
        v.put("note", e.note == null ? "" : e.note);
        v.put("date", e.date);
        v.put("pinned", e.pinned ? 1 : 0);
        v.put("time", e.time == null ? "" : e.time);
        v.put("repeat_rule", e.repeatRule == null ? "NONE" : e.repeatRule);
        v.put("category", e.category == null ? "OTHER" : e.category);
        v.put("cover", e.cover == null ? "" : e.cover);
        v.put("remind_days", e.remindDays == null ? "" : e.remindDays);
        v.put("featured", e.featured ? 1 : 0);
        v.put("archived", e.archived ? 1 : 0);
        v.put("birth_no_year", e.birthNoYear ? 1 : 0);
        db.beginTransaction();
        try {
            long id = e.id;
            if (id > 0) {
                db.update("future_events", v, "id=?",
                        new String[]{String.valueOf(id)});
            } else {
                v.put("created_at", e.createdAt > 0 ? e.createdAt : System.currentTimeMillis());
                id = db.insert("future_events", null, v);
                e.id = id;
            }
            if (e.featured) {
                db.execSQL("UPDATE future_events SET featured=0 WHERE id<>?",
                        new Object[]{id});
            }
            db.setTransactionSuccessful();
            Festival.invalidateCache();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    public long addFutureEvent(String title, String note, String date, boolean pinned) {
        FutureEvent e = new FutureEvent();
        e.title = title;
        e.note = note;
        e.date = date;
        e.pinned = pinned;
        return saveFutureEvent(e);
    }

    public int updateFutureEvent(long id, String title, String note, String date, boolean pinned) {
        FutureEvent e = futureEvent(id);
        if (e == null) return 0;
        e.title = title;
        e.note = note;
        e.date = date;
        e.pinned = pinned;
        saveFutureEvent(e);
        return 1;
    }

    public int deleteFutureEvent(long id) {
        int n = getWritableDatabase().delete("future_events", "id=?",
                new String[]{String.valueOf(id)});
        Festival.invalidateCache();
        return n;
    }

    /** 未来倒计时长按删除先软删除，10 秒撤销窗口后再真正清理。 */
    public int softDeleteFutureEvent(long id, long ts) {
        ContentValues v = new ContentValues();
        v.put("deleted_at", ts);
        int n = getWritableDatabase().update("future_events", v,
                "id=? AND deleted_at IS NULL", new String[]{String.valueOf(id)});
        Festival.invalidateCache();
        return n;
    }

    public int undoDeleteFutureEvents(List<Long> ids) {
        if (ids.isEmpty()) return 0;
        ContentValues v = new ContentValues();
        v.putNull("deleted_at");
        int n = getWritableDatabase().update("future_events", v,
                "id IN (" + placeholders(ids.size()) + ")", longArgs(ids));
        Festival.invalidateCache();
        return n;
    }

    /** 清理撤销窗口已过的未来倒计时，返回需要删除的封面文件名。 */
    public List<String> purgeDeletedFutureEvents(long cutoff) {
        List<String> covers = new ArrayList<>();
        SQLiteDatabase db = getWritableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT cover FROM future_events WHERE deleted_at IS NOT NULL AND deleted_at<?",
                new String[]{String.valueOf(cutoff)})) {
            while (c.moveToNext()) {
                String cover = c.getString(0);
                if (cover != null && !cover.isEmpty()) covers.add(cover);
            }
        }
        db.delete("future_events", "deleted_at IS NOT NULL AND deleted_at<?",
                new String[]{String.valueOf(cutoff)});
        Festival.invalidateCache();
        return covers;
    }

    public List<FutureEvent> futureEvents() {
        List<FutureEvent> list = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,title,note,date,pinned,created_at,time,repeat_rule,category," +
                        "cover,remind_days,featured,archived,birth_no_year FROM future_events " +
                        "WHERE deleted_at IS NULL ORDER BY pinned DESC, date ASC, id ASC", null)) {
            while (c.moveToNext()) list.add(readFutureEvent(c));
        }
        return list;
    }

    public FutureEvent futureEvent(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,title,note,date,pinned,created_at,time,repeat_rule,category," +
                        "cover,remind_days,featured,archived,birth_no_year FROM future_events " +
                "WHERE id=? AND deleted_at IS NULL",
                new String[]{String.valueOf(id)})) {
            if (c.moveToFirst()) return readFutureEvent(c);
        }
        return null;
    }

    private FutureEvent readFutureEvent(Cursor c) {
        FutureEvent e = new FutureEvent();
        e.id = c.getLong(0);
        e.title = c.getString(1);
        e.note = c.getString(2);
        e.date = c.getString(3);
        e.pinned = c.getInt(4) != 0;
        e.createdAt = c.getLong(5);
        e.time = c.getString(6);
        e.repeatRule = c.getString(7);
        e.category = c.getString(8);
        e.cover = c.getString(9);
        e.remindDays = c.getString(10);
        e.featured = c.getInt(11) != 0;
        e.archived = c.getInt(12) != 0;
        e.birthNoYear = c.getInt(13) != 0;
        return e;
    }
}
