package com.shoujie.app;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.InputStream;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * 小羊成长：独立于计划/打卡/专注原数据的最小成长账本。
 *
 * 只读取已完成的专注 session、已完成的计划和打卡 occurrence，按 event_key 幂等写入
 * growth_events；不修改原表，也不依赖 UI 才能累计。卡片的今日实时计时另外读取活动 session。
 */
public final class Growth {
    public static final String KIND_FOCUS = "focus";
    public static final String KIND_PLAN = "plan";
    public static final String KIND_CHECKIN = "checkin";

    public static final int PERIOD_DAWN = 0;
    public static final int PERIOD_DAY = 1;
    public static final int PERIOD_DUSK = 2;
    public static final int PERIOD_NIGHT = 3;

    public static final int WEATHER_SUNNY = 0;
    public static final int WEATHER_CLOUDY = 1;
    public static final int WEATHER_RAIN = 2;
    public static final int WEATHER_SNOW = 3;

    private static final long MIN_FOCUS_SECONDS = 60L;
    private static final long RECENT_BUBBLE_MS = 15 * 60 * 1000L;
    private static final String PREF = "shoujie";
    private static final String KEY_BUBBLE_SEQ = "growth_bubble_seq";
    private static final String KEY_NAME = "growth_sheep_name";
    private static final String KEY_INTERACT_DATE = "growth_interact_date";
    private static final String KEY_PET_COUNT = "growth_pet_count";
    private static final String KEY_FEED_COUNT = "growth_feed_count";
    private static final String KEY_PET_TOTAL = "growth_pet_total";
    private static final String KEY_FEED_TOTAL = "growth_feed_total";
    private static final String KEY_SEEN_EXP = "growth_seen_exp";
    private static final String KEY_FEEDBACK = "growth_feedback";
    private static final String KEY_PERSONALITY = "growth_personality";
    private static final String KEY_UNREAD_LETTER = "growth_unread_letter";
    private static final String KEY_SELECTED_TITLE = "growth_selected_title";
    private static final String KEY_SELECTED_BADGE = "growth_selected_badge";
    private static final String KEY_INBOX = "growth_inbox";
    private static final int INBOX_LIMIT = 40;
    public static final int PERSONALITY_CALM = 0;
    public static final int PERSONALITY_LIVELY = 1;
    public static final int PERSONALITY_FOODIE = 2;
    public static final int PERSONALITY_SLEEPY = 3;

    private Growth() {
    }

    public static final class Event {
        public String key;
        public String kind;
        public String date;
        public long ts;
        public int exp;
        public long seconds;
        public String label;
    }

    public static final class Achievement {
        public String key;
        public String title;
        public boolean unlocked;
        public String condition;
        public String rarity;
    }

    public static final class Title {
        public String name;
        public String condition;
        public boolean unlocked;
    }

    public static final class CareState {
        public int pet;
        public int feed;
        public int petTotal;
        public int feedTotal;

        public int petLeft() {
            return Math.max(0, 3 - pet);
        }

        public int feedLeft() {
            return Math.max(0, 1 - feed);
        }
    }

    public static final class LetterItem {
        public String id;
        public String date;
        public String title;
        public String body;
        public String kind;
        public boolean unread;
    }

    public static final class ImportResult {
        public int added;
        public int total;
        public String name;
    }

    public static final class Reward {
        public int exp;
        public int level;
        public boolean levelUp;
        public String kind;
        public long seconds;
        public String label;
    }

    public static final class Milestone {
        public String date;
        public String title;
    }

    public static final class Period {
        public boolean month;
        public boolean year;
        public String title;
        public String periodName;
        public String from;
        public String to;
        public String rangeLabel;
        public String name;
        public int level;
        public int totalExp;
        public int nextLevelExp;
        public float levelProgress;
        public long focusSeconds;
        public long averageSeconds;
        public int periodExp;
        public int planDone;
        public int checkinDone;
        public int activeDays;
        public int streakDays;
        public int elapsedDays;

        public boolean hasData() {
            return focusSeconds > 0L || planDone > 0 || checkinDone > 0;
        }
    }

    public static final class Snapshot {
        public int totalExp;
        public int level;
        public int nextLevelExp;
        public float levelProgress;
        public long focusSeconds;
        public int planDone;
        public int checkinDone;
        public int streakDays;
        public long todayFocusSeconds;
        public int todayPlanDone;
        public int todayPlanTotal;
        public int todayCheckinDone;
        public int todayCheckinTotal;
        public final List<Event> recent = new ArrayList<>();
        public final List<Achievement> achievements = new ArrayList<>();
    }

    /** 升到 level 级所需的累计经验；1 级从 0 开始，2 级 200，3 级 500。 */
    public static int levelThreshold(int level) {
        if (level <= 1) return 0;
        return 50 * (level - 1) * (level + 2);
    }

    public static int levelForExp(int exp) {
        int safe = Math.max(0, exp);
        int level = 1;
        while (levelThreshold(level + 1) <= safe) level++;
        return level;
    }

    /** 已确认的成长外观分为 1 / 3 / 5 / 10 级四档。 */
    public static int stageForLevel(int level) {
        if (level >= 10) return 10;
        if (level >= 5) return 5;
        if (level >= 3) return 3;
        return 1;
    }

    /** 下一个会换外观的等级；已经解锁全部外观时返回 0。 */
    public static int nextStageLevel(int level) {
        if (level < 3) return 3;
        if (level < 5) return 5;
        if (level < 10) return 10;
        return 0;
    }

    public static String stageName(int level) {
        int stage = stageForLevel(level);
        if (stage == 3) return Lang.t("听见你啦");
        if (stage == 5) return Lang.t("暖暖陪伴");
        if (stage == 10) return Lang.t("草原小寿星");
        return Lang.t("初来报到");
    }

    /** 等级卡上的下一阶段目标；和四档外观资源共用同一组等级常量。 */
    public static String nextUnlockText(int totalExp) {
        int safe = Math.max(0, totalExp);
        int level = levelForExp(safe);
        int next = nextStageLevel(level);
        if (next == 0) return Lang.t("已解锁全部成长外观：草原小寿星");
        int remain = Math.max(0, levelThreshold(next) - safe);
        String reward;
        if (next == 3) reward = Lang.t("苔绿项圈与小铜铃");
        else if (next == 5) reward = Lang.t("珊瑚色针织围巾");
        else reward = Lang.t("草原小寿星野花环");
        return Lang.t("下一目标：Lv.") + next + " " + stageName(next)
                + Lang.t(" · 还差 ") + remain + Lang.t(" 经验，解锁") + reward;
    }

    /**
     * Lv.10 不是终点：外观全部解锁后，等级、经验和每周的成长记录仍会继续累积。
     * 这段文字只依赖总经验，方便逻辑测试，也避免界面把成长写成“已完成”。
     */
    public static String longTermText(int totalExp) {
        int safe = Math.max(0, totalExp);
        int level = levelForExp(safe);
        int next = nextStageLevel(level);
        if (next == 0) {
            int remain = Math.max(0, levelThreshold(level + 1) - safe);
            return Lang.t("外观已全部解锁，成长仍在继续：向 Lv.") + (level + 1)
                    + Lang.t(" 前进，还差 ") + remain
                    + Lang.t(" 经验。每一级都会继续写进成长册。");
        }
        int remain = Math.max(0, levelThreshold(next) - safe);
        return Lang.t("长期成长：先向 Lv.") + next + " " + stageName(next)
                + Lang.t(" 前进，还差 ") + remain
                + Lang.t(" 经验；外观全部解锁后，等级和经验仍会一级一级继续累积。");
    }

    /** 纯函数，方便逻辑测试：当天剩余可互动次数。 */
    public static int remainingInteractions(boolean feed, int usedToday) {
        int limit = feed ? 1 : 3;
        return Math.max(0, limit - Math.max(0, usedToday));
    }

    /** 幂等同步：把已结束的专注、已完成计划和打卡补进成长账本。 */
    public static synchronized void sync(Context context) {
        if (context == null) return;
        SQLiteDatabase db = Db.get(context).getWritableDatabase();
        long now = System.currentTimeMillis();
        String today = Util.today();
        db.beginTransaction();
        try {
            // 已结束且至少 1 分钟的专注；使用 session.id 作为事件键。
            try (Cursor c = db.rawQuery(
                    "SELECT id,date,title,accumulated,ended_at FROM sessions WHERE status='ENDED' ORDER BY id", null)) {
                while (c.moveToNext()) {
                    long id = c.getLong(0);
                    String date = c.getString(1);
                    String title = c.getString(2);
                    long ms = Math.max(0L, c.getLong(3));
                    long ended = c.getLong(4);
                    long seconds = ms / 1000L;
                    if (seconds < MIN_FOCUS_SECONDS) continue;
                    int minutes = (int) (seconds / 60L);
                    int exp = Math.max(1, minutes / 5);
                    long ts = ended > 0L ? ended : Util.dateToEpoch(date, 20 * 60);
                    long inserted = insertEvent(db, "focus:" + id, KIND_FOCUS, id, date, ts, exp,
                            seconds, title == null ? "" : title);
                    if (inserted > 0 && ts >= now - 15L * 60L * 1000L) {
                        noteUnreadEvent(context, KIND_FOCUS, seconds, title);
                    }
                }
            }
            try (Cursor c = db.rawQuery(
                    "SELECT id,title,date,time_type FROM occurrences " +
                            "WHERE deleted_at IS NULL AND status=? ORDER BY id",
                    new String[]{Util.STATUS_DONE})) {
                while (c.moveToNext()) {
                    long id = c.getLong(0);
                    String title = c.getString(1);
                    String date = c.getString(2);
                    String type = c.getString(3);
                    boolean checkin = Util.TIME_CHECKIN.equals(type);
                    long ts;
                    if (today.equals(date)) ts = now;
                    else ts = Util.dateToEpoch(date, 20 * 60);
                    long inserted;
                    if (checkin) {
                        inserted = insertEvent(db, "checkin:" + id, KIND_CHECKIN, id, date, ts, 1,
                                0L, title == null ? "" : title);
                        if (inserted > 0 && ts >= now - 15L * 60L * 1000L) {
                            noteUnreadEvent(context, KIND_CHECKIN, 0L, title);
                        }
                    } else {
                        inserted = insertEvent(db, "plan:" + id, KIND_PLAN, id, date, ts, 2,
                                0L, title == null ? "" : title);
                        if (inserted > 0 && ts >= now - 15L * 60L * 1000L) {
                            noteUnreadEvent(context, KIND_PLAN, 0L, title);
                        }
                    }
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static long insertEvent(SQLiteDatabase db, String key, String kind, long sourceId,
                                    String date, long ts, int exp, long seconds, String label) {
        ContentValues v = new ContentValues();
        v.put("event_key", key);
        v.put("kind", kind);
        v.put("source_id", sourceId);
        v.put("date", date == null ? "" : date);
        v.put("ts", ts);
        v.put("exp", Math.max(0, exp));
        v.put("seconds", Math.max(0L, seconds));
        v.put("label", label == null ? "" : label);
        return db.insertWithOnConflict("growth_events", null, v, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private static void noteUnreadEvent(Context c, String kind, long seconds, String label) {
        Reward r = new Reward();
        r.kind = kind;
        r.seconds = seconds;
        r.label = label;
        String letter = letter(c, r);
        if (letter != null && !letter.isEmpty()) {
            setUnreadLetter(c, letter);
            String title = KIND_FOCUS.equals(kind) ? "专注来信"
                    : KIND_PLAN.equals(kind) ? "计划来信" : "打卡来信";
            appendInbox(c, "event:" + System.currentTimeMillis() + ":" + kind,
                    title, letter, kind, true);
        }
    }

    // ------------------------------------------------------------------ name / interactions / rewards

    public static String name(Context c) {
        if (c == null) return Lang.t("小羊");
        String v = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY_NAME, "小羊");
        if (v == null) return Lang.t("小羊");
        v = v.trim();
        if (v.isEmpty()) return Lang.t("小羊");
        return v.length() > 12 ? v.substring(0, 12) : v;
    }

    public static void setName(Context c, String name) {
        if (c == null) return;
        String v = name == null ? "" : name.replace("\n", " ").replace("\r", " ").trim();
        if (v.length() > 12) v = v.substring(0, 12);
        if (v.isEmpty()) v = "小羊";
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY_NAME, v).apply();
    }

    public static int personality(Context c) {
        if (c == null) return PERSONALITY_CALM;
        int v = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt(KEY_PERSONALITY, PERSONALITY_CALM);
        return v < 0 || v > 3 ? PERSONALITY_CALM : v;
    }

    public static void setPersonality(Context c, int personality) {
        if (c == null) return;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putInt(KEY_PERSONALITY, Math.max(0, Math.min(3, personality))).apply();
    }

    public static String personalityLabel(int p) {
        if (p == PERSONALITY_LIVELY) return Lang.t("活泼");
        if (p == PERSONALITY_FOODIE) return Lang.t("贪吃");
        if (p == PERSONALITY_SLEEPY) return Lang.t("爱睡");
        return Lang.t("安静");
    }

    /** 今日已摸摸 / 已喂草和累计次数；跨日自动按新的一天计算。 */
    public static CareState careState(Context c) {
        CareState state = new CareState();
        if (c == null) return state;
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String today = Util.today();
        boolean sameDay = today.equals(p.getString(KEY_INTERACT_DATE, ""));
        state.pet = sameDay ? Math.max(0, p.getInt(KEY_PET_COUNT, 0)) : 0;
        state.feed = sameDay ? Math.max(0, p.getInt(KEY_FEED_COUNT, 0)) : 0;
        state.petTotal = Math.max(0, p.getInt(KEY_PET_TOTAL, 0));
        state.feedTotal = Math.max(0, p.getInt(KEY_FEED_TOTAL, 0));
        return state;
    }

    /** Gentle interactions for the detail scene. No currency or punishment. */
    public static String interact(Context c, String kind) {
        if (c == null) return "";
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String today = Util.today();
        boolean dayChanged = !today.equals(p.getString(KEY_INTERACT_DATE, ""));
        int pet = dayChanged ? 0 : Math.max(0, p.getInt(KEY_PET_COUNT, 0));
        int feed = dayChanged ? 0 : Math.max(0, p.getInt(KEY_FEED_COUNT, 0));
        int personality = personality(c);
        int petTotal = Math.max(0, p.getInt(KEY_PET_TOTAL, 0));
        int feedTotal = Math.max(0, p.getInt(KEY_FEED_TOTAL, 0));
        String message;
        boolean accepted;
        if ("feed".equals(kind)) {
            accepted = feed < 1;
            if (accepted) {
                message = personality == PERSONALITY_LIVELY ? "小羊几口就把草吃完了，还想再来一点。"
                        : personality == PERSONALITY_FOODIE ? "小羊嚼得特别认真，连嘴角都沾了草屑。"
                        : personality == PERSONALITY_SLEEPY ? "小羊慢悠悠地嚼着，眼睛快闭上了。"
                        : "小羊嚼嚼嚼，把草吃得干干净净。";
                feed++;
                feedTotal++;
            } else {
                message = "今天的草已经够啦，小羊肚子圆圆的。";
            }
        } else {
            accepted = pet < 3;
            if (accepted) {
                String[] lines;
                if (personality == PERSONALITY_LIVELY) {
                    lines = new String[]{"小羊开心地蹦了一下，蹭了蹭你的手。", "小羊围着你转了一圈，尾巴摇个不停。", "小羊兴奋地抖了抖毛。"};
                } else if (personality == PERSONALITY_FOODIE) {
                    lines = new String[]{"小羊一边蹭你一边惦记着草。", "小羊满足地眯起眼，肚子圆滚滚的。", "小羊用鼻子拱了拱你的掌心。"};
                } else if (personality == PERSONALITY_SLEEPY) {
                    lines = new String[]{"小羊半睁着眼蹭了蹭你的手。", "小羊打了个小哈欠，又靠了过来。", "小羊慢吞吞地顶了顶你的掌心。"};
                } else {
                    lines = new String[]{"小羊眯起眼睛，蹭了蹭你的手。", "小羊高兴地抖了抖毛。", "小羊轻轻顶了顶你的掌心。"};
                }
                message = lines[pet % lines.length];
                pet++;
                petTotal++;
            } else {
                message = "今天已经摸得很满足啦，小羊要去晒太阳了。";
            }
        }
        // 超过每日上限的点击只给回应，不再累计总次数，也不歪曲“第一次摸摸/喂草”。
        p.edit().putString(KEY_INTERACT_DATE, today)
                .putInt(KEY_PET_COUNT, pet).putInt(KEY_FEED_COUNT, feed)
                .putInt(KEY_PET_TOTAL, petTotal).putInt(KEY_FEED_TOTAL, feedTotal).apply();
        return Lang.t(message);
    }

    /** New XP earned since the last time the My card showed a reward. */
    public static Reward takeReward(Context c) {
        if (c == null) return null;
        Snapshot s = snapshot(c);
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (!p.contains(KEY_SEEN_EXP)) {
            p.edit().putInt(KEY_SEEN_EXP, s.totalExp).apply();
            return null;
        }
        int last = p.getInt(KEY_SEEN_EXP, 0);
        if (s.totalExp < last) {
            p.edit().putInt(KEY_SEEN_EXP, s.totalExp).apply();
            return null;
        }
        if (s.totalExp <= last) return null;
        Reward r = new Reward();
        r.exp = s.totalExp - last;
        r.level = s.level;
        r.levelUp = s.level > levelForExp(last);
        try (Cursor cur = Db.get(c).getReadableDatabase().rawQuery(
                "SELECT kind,seconds,label FROM growth_events ORDER BY ts DESC, id DESC LIMIT 1", null)) {
            if (cur.moveToFirst()) {
                r.kind = cur.getString(0);
                r.seconds = cur.getLong(1);
                r.label = cur.getString(2);
            }
        } catch (Exception ignored) {
            r.kind = latestKind(c);
        }
        p.edit().putInt(KEY_SEEN_EXP, s.totalExp).apply();
        return r;
    }

    private static String latestKind(Context c) {
        try (Cursor cur = Db.get(c).getReadableDatabase().rawQuery(
                "SELECT kind FROM growth_events ORDER BY ts DESC, id DESC LIMIT 1", null)) {
            if (cur.moveToFirst()) return cur.getString(0);
        }
        return null;
    }

    /** Weekly / monthly summary of growth events for the share card. */
    public static Period period(Context c, boolean month) {
        return period(c, month ? 1 : 0);
    }

    /** Period selector shared by the growth report: 0 week, 1 month, 2 year. */
    public static Period period(Context c, int mode) {
        Period r = new Period();
        int safeMode = Math.max(0, Math.min(2, mode));
        boolean month = safeMode == 1;
        r.month = month;
        r.year = safeMode == 2;
        String today = Util.today();
        Calendar now = Util.parseDate(today);
        String from = r.year ? now.get(Calendar.YEAR) + "-01-01"
                : (month ? Util.monthStart(today) : Util.weekStart(today));
        r.from = from;
        r.to = today;
        r.title = Lang.t(r.year ? "小羊成长年报" : (month ? "小羊成长月报" : "小羊成长周报"));
        r.periodName = r.year ? Lang.t("今年") : (month ? Lang.t("本月") : Lang.t("本周"));
        r.rangeLabel = rangeLabel(from, today);
        r.elapsedDays = Math.max(1, -Util.daysFromToday(from) + 1);
        Snapshot s = snapshot(c);
        r.name = name(c);
        r.level = s.level;
        r.totalExp = s.totalExp;
        r.nextLevelExp = s.nextLevelExp;
        r.levelProgress = s.levelProgress;
        r.streakDays = s.streakDays;
        Set<String> days = new HashSet<>();
        try (Cursor cur = Db.get(c).getReadableDatabase().rawQuery(
                "SELECT date,kind,exp,seconds FROM growth_events WHERE date>=? AND date<=? ORDER BY date ASC, id ASC",
                new String[]{from, today})) {
            while (cur.moveToNext()) {
                String date = cur.getString(0);
                String kind = cur.getString(1);
                if (date != null && !date.isEmpty()) days.add(date);
                r.periodExp += cur.getInt(2);
                r.focusSeconds += cur.getLong(3);
                if (KIND_PLAN.equals(kind)) r.planDone++;
                else if (KIND_CHECKIN.equals(kind)) r.checkinDone++;
            }
        }
        r.activeDays = days.size();
        r.averageSeconds = r.focusSeconds / Math.max(1, r.elapsedDays);
        return r;
    }

    /** Owned outfit is an unlocked appearance; zero / locked values follow the current level. */
    public static int unlockedOutfitMax(Context c) {
        return stageForLevel(levelForExp(totalExp(c)));
    }

    public static int outfitChoice(Context c) {
        int v = c == null ? 0 : c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getInt("wardrobe_stage", 0);
        return (v == 1 || v == 3 || v == 5 || v == 10) && v <= unlockedOutfitMax(c) ? v : 0;
    }

    public static int wardrobeStage(Context c) {
        if (c == null) return 1;
        int chosen = outfitChoice(c);
        return chosen == 0 ? unlockedOutfitMax(c) : chosen;
    }

    public static boolean setOutfitChoice(Context c, int stage) {
        if (c == null) return false;
        if (stage != 0 && (stage != 1 && stage != 3 && stage != 5 && stage != 10
                || stage > unlockedOutfitMax(c))) return false;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putInt("wardrobe_stage", stage).apply();
        return true;
    }

    /** One short, non-judgmental growth sentence for the end-of-focus notification. */
    public static String focusFeedback(Context c, long focusSeconds) {
        Snapshot s = snapshot(c);
        int level = levelForExp(s.totalExp);
        int next = nextStageLevel(level);
        if (next == 0) return Lang.t("小羊把这段专注收好了，成长仍在累积。");
        int remain = Math.max(0, levelThreshold(next) - s.totalExp);
        return Lang.t("小羊把这段专注收好了，距 Lv.") + next
                + Lang.t(" 新外观还差 ") + remain + Lang.t(" 经验。");
    }

    private static String rangeLabel(String from, String to) {
        Calendar a = Util.parseDate(from);
        Calendar b = Util.parseDate(to);
        int ya = a.get(Calendar.YEAR);
        int yb = b.get(Calendar.YEAR);
        String left = ya + "年" + (a.get(Calendar.MONTH) + 1) + "月"
                + a.get(Calendar.DAY_OF_MONTH) + "日";
        String right = (ya == yb ? "" : yb + "年")
                + (b.get(Calendar.MONTH) + 1) + "月" + b.get(Calendar.DAY_OF_MONTH) + "日";
        return left + " – " + right;
    }

    /** One light sentence for the pre-focus confirmation; never a separate popup. */
    public static String preStartLine(Context c, String task) {
        String n = name(c);
        String t = task == null ? "" : task.trim();
        if (t.length() > 12) t = t.substring(0, 12) + "…";
        if (t.isEmpty()) return n + Lang.t("：我会在旁边陪你，慢慢来。");
        return n + Lang.t("：我会在旁边陪你完成") + "「" + t + "」" + Lang.t("，慢慢来。");
    }

    /** Milestones derived deterministically from growth events and the sheep's name. */
    public static List<Milestone> milestones(Context c) {
        List<Milestone> out = new ArrayList<>();
        if (c == null) return out;
        int exp = 0;
        long focus = 0L;
        int plans = 0;
        int checkins = 0;
        int focusStep = 0;
        int planStep = 0;
        int checkinStep = 0;
        boolean first = true;
        Set<String> dates = new HashSet<>();
        final long[] focusMarks = {3600L, 5 * 3600L, 10 * 3600L, 50 * 3600L};
        final int[] planMarks = {10, 50, 100};
        final int[] checkinMarks = {20, 50, 100};
        try (Cursor cur = Db.get(c).getReadableDatabase().rawQuery(
                "SELECT kind,date,ts,exp,seconds FROM growth_events ORDER BY ts ASC, id ASC", null)) {
            while (cur.moveToNext()) {
                String kind = cur.getString(0);
                String date = cur.getString(1);
                if (date == null) date = "";
                if (first) {
                    addMilestone(out, date, Lang.t("第一次成长记录"));
                    first = false;
                }
                if (!date.isEmpty()) dates.add(date);
                int beforeLevel = levelForExp(exp);
                exp += cur.getInt(3);
                int afterLevel = levelForExp(exp);
                for (int l = beforeLevel + 1; l <= afterLevel; l++) {
                    addMilestone(out, date, Lang.t("达到 Lv.") + l);
                }
                focus += cur.getLong(4);
                while (focusStep < focusMarks.length && focus >= focusMarks[focusStep]) {
                    addMilestone(out, date, Lang.t("累计专注") + " "
                            + (focusMarks[focusStep] / 3600L) + " " + Lang.t("小时"));
                    focusStep++;
                }
                if (KIND_PLAN.equals(kind)) {
                    plans++;
                    while (planStep < planMarks.length && plans >= planMarks[planStep]) {
                        addMilestone(out, date, Lang.t("完成") + " " + planMarks[planStep] + " " + Lang.t("项计划"));
                        planStep++;
                    }
                } else if (KIND_CHECKIN.equals(kind)) {
                    checkins++;
                    while (checkinStep < checkinMarks.length && checkins >= checkinMarks[checkinStep]) {
                        addMilestone(out, date, Lang.t("完成") + " " + checkinMarks[checkinStep] + " " + Lang.t("次打卡"));
                        checkinStep++;
                    }
                }
            }
        }
        // Consecutive-day milestones from distinct event dates.
        List<String> sortedDates = new ArrayList<>(dates);
        Collections.sort(sortedDates);
        String prev = null;
        int run = 0;
        for (String d : sortedDates) {
            if (prev != null && d.equals(Util.shiftDate(prev, 1))) run++;
            else run = 1;
            if (run == 3 || run == 7 || run == 30) {
                addMilestone(out, d, Lang.t("连续成长") + " " + run + " " + Lang.t("天"));
            }
            prev = d;
        }
        Collections.sort(out, Comparator.comparing((Milestone m) -> m.date).reversed());
        if (out.size() > 20) out = new ArrayList<>(out.subList(0, 20));
        return out;
    }

    private static void addMilestone(List<Milestone> out, String date, String title) {
        Milestone m = new Milestone();
        m.date = date;
        m.title = title;
        out.add(m);
    }

    public static Snapshot snapshot(Context context) {
        if (context == null) return new Snapshot();
        sync(context);
        Snapshot s = new Snapshot();
        SQLiteDatabase db = Db.get(context).getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT COALESCE(SUM(exp),0),COALESCE(SUM(seconds),0) FROM growth_events", null)) {
            if (c.moveToFirst()) {
                s.totalExp = c.getInt(0);
                s.focusSeconds = c.getLong(1);
            }
        }
        try (Cursor c = db.rawQuery("SELECT kind,COUNT(*) FROM growth_events GROUP BY kind", null)) {
            while (c.moveToNext()) {
                String kind = c.getString(0);
                int n = c.getInt(1);
                if (KIND_PLAN.equals(kind)) s.planDone = n;
                else if (KIND_CHECKIN.equals(kind)) s.checkinDone = n;
            }
        }
        // 活动专注也计入“今日/累计”的实时数字，但不会写进账本，结束后由 sync 落账。
        Db.Session active = Db.get(context).activeSession();
        long liveSeconds = 0L;
        if (active != null) {
            long live = Math.max(0L, active.accumulated);
            if ("ACTIVE".equals(active.status) && active.segmentStart > 0L) {
                live += Math.max(0L, System.currentTimeMillis() - active.segmentStart);
            }
            liveSeconds = live / 1000L;
        }
        if (liveSeconds > 0L) {
            s.focusSeconds += liveSeconds;
        }
        s.level = levelForExp(s.totalExp);
        s.nextLevelExp = levelThreshold(s.level + 1);
        s.levelProgress = s.nextLevelExp <= 0 ? 1f
                : Math.max(0f, Math.min(1f, (float) s.totalExp / (float) s.nextLevelExp));

        String today = Util.today();
        s.todayFocusSeconds = 0L;
        try (Cursor c = db.rawQuery(
                "SELECT COALESCE(SUM(seconds),0) FROM growth_events WHERE date=? AND kind=?",
                new String[]{today, KIND_FOCUS})) {
            if (c.moveToFirst()) s.todayFocusSeconds = c.getLong(0);
        }
        if (active != null && today.equals(active.date)) {
            s.todayFocusSeconds += liveSeconds;
        }
        // 今日任务进度直接来自真实计划/打卡数据，用于卡片右侧与详情“任务进度”。
        Db dbHelper = Db.get(context);
        for (Db.Occurrence o : dbHelper.occurrencesForDate(today)) {
            if (Util.TIME_CHECKIN.equals(o.timeType)) {
                s.todayCheckinTotal++;
                if (Util.STATUS_DONE.equals(o.status)) s.todayCheckinDone++;
            } else {
                s.todayPlanTotal++;
                if (Util.STATUS_DONE.equals(o.status)) s.todayPlanDone++;
            }
        }

        Set<String> days = new HashSet<>();
        try (Cursor c = db.rawQuery("SELECT DISTINCT date FROM growth_events ORDER BY date DESC", null)) {
            while (c.moveToNext()) {
                String d = c.getString(0);
                if (d != null && !d.isEmpty()) days.add(d);
            }
        }
        String cursor = today;
        if (!days.contains(cursor)) cursor = Util.shiftDate(today, -1);
        int streak = 0;
        while (days.contains(cursor) && streak < 3650) {
            streak++;
            cursor = Util.shiftDate(cursor, -1);
        }
        s.streakDays = streak;

        try (Cursor c = db.rawQuery(
                "SELECT event_key,kind,date,ts,exp,seconds,label FROM growth_events " +
                        "ORDER BY ts DESC, id DESC LIMIT 8", null)) {
            while (c.moveToNext()) {
                Event e = new Event();
                e.key = c.getString(0);
                e.kind = c.getString(1);
                e.date = c.getString(2);
                e.ts = c.getLong(3);
                e.exp = c.getInt(4);
                e.seconds = c.getLong(5);
                e.label = c.getString(6);
                s.recent.add(e);
            }
        }
        addAchievement(s, "hello", "初来报到", true);
        addAchievement(s, "focus1h", "专注 1 小时", s.focusSeconds >= 3600L);
        addAchievement(s, "focus5h", "专注 5 小时", s.focusSeconds >= 5 * 3600L);
        addAchievement(s, "focus10h", "专注 10 小时", s.focusSeconds >= 10 * 3600L);
        addAchievement(s, "focus50h", "专注 50 小时", s.focusSeconds >= 50 * 3600L);
        addAchievement(s, "streak3", "连续成长 3 天", s.streakDays >= 3);
        addAchievement(s, "streak7", "连续成长 7 天", s.streakDays >= 7);
        addAchievement(s, "streak30", "连续成长 30 天", s.streakDays >= 30);
        addAchievement(s, "plans10", "完成 10 项计划", s.planDone >= 10);
        addAchievement(s, "plans50", "完成 50 项计划", s.planDone >= 50);
        addAchievement(s, "checkins20", "完成 20 次打卡", s.checkinDone >= 20);
        addAchievement(s, "checkins50", "完成 50 次打卡", s.checkinDone >= 50);
        addAchievement(s, "level3", "达到 Lv.3", s.level >= 3);
        addAchievement(s, "level5", "达到 Lv.5", s.level >= 5);
        addAchievement(s, "level10", "达到 Lv.10", s.level >= 10);
        SharedPreferences prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        addAchievement(s, "pet1", "第一次摸摸", prefs.getInt(KEY_PET_TOTAL, 0) >= 1);
        addAchievement(s, "feed1", "第一次喂草", prefs.getInt(KEY_FEED_TOTAL, 0) >= 1);
        Set<Integer> seenSeasons = new HashSet<>();
        for (String d : days) {
            try {
                seenSeasons.add(seasonForMonth(Util.parseDate(d).get(Calendar.MONTH) + 1));
            } catch (Exception ignored) {
            }
        }
        addAchievement(s, "season_spring", "春天里的小羊", seenSeasons.contains(0));
        addAchievement(s, "season_summer", "夏天里的小羊", seenSeasons.contains(1));
        addAchievement(s, "season_autumn", "秋天里的小羊", seenSeasons.contains(2));
        addAchievement(s, "season_winter", "冬天里的小羊", seenSeasons.contains(3));
        return s;
    }

    private static void addAchievement(Snapshot s, String key, String title, boolean unlocked) {
        Achievement a = new Achievement();
        a.key = key;
        a.title = title;
        a.unlocked = unlocked;
        a.condition = achievementCondition(key, title);
        a.rarity = achievementRarity(key);
        s.achievements.add(a);
    }

    private static String achievementCondition(String key, String title) {
        switch (key) {
            case "hello": return "第一次打开小羊成长页";
            case "focus1h": return "累计专注 1 小时";
            case "focus5h": return "累计专注 5 小时";
            case "focus10h": return "累计专注 10 小时";
            case "focus50h": return "累计专注 50 小时";
            case "streak3": return "连续成长 3 天";
            case "streak7": return "连续成长 7 天";
            case "streak30": return "连续成长 30 天";
            case "plans10": return "完成 10 项计划";
            case "plans50": return "完成 50 项计划";
            case "checkins20": return "完成 20 次打卡";
            case "checkins50": return "完成 50 次打卡";
            case "level3": return "达到 Lv.3";
            case "level5": return "达到 Lv.5";
            case "level10": return "达到 Lv.10";
            case "pet1": return "第一次摸摸小羊";
            case "feed1": return "第一次喂草";
            case "season_spring": return "在春天留下成长记录";
            case "season_summer": return "在夏天留下成长记录";
            case "season_autumn": return "在秋天留下成长记录";
            case "season_winter": return "在冬天留下成长记录";
            default: return title;
        }
    }

    private static String achievementRarity(String key) {
        if ("focus10h".equals(key) || "focus50h".equals(key)
                || "streak7".equals(key) || "streak30".equals(key) || "level10".equals(key)) {
            return "珍藏";
        }
        if ("focus5h".equals(key) || "streak3".equals(key) || "plans10".equals(key)
                || "plans50".equals(key) || "checkins20".equals(key) || "checkins50".equals(key)
                || "level3".equals(key) || "level5".equals(key)) {
            return "稀有";
        }
        return "普通";
    }

    public static int season(Context c) {
        Calendar now = Calendar.getInstance();
        return seasonForMonth(now.get(Calendar.MONTH) + 1);
    }

    public static int seasonForMonth(int month) {
        if (month >= 2 && month <= 4) return 0;
        if (month >= 5 && month <= 7) return 1;
        if (month >= 8 && month <= 10) return 2;
        return 3;
    }

    public static String seasonKey(int season) {
        if (season == 0) return "season_spring";
        if (season == 1) return "season_summer";
        if (season == 2) return "season_autumn";
        return "season_winter";
    }

    public static String seasonLabel(int season) {
        if (season == 0) return Lang.t("春");
        if (season == 1) return Lang.t("夏");
        if (season == 2) return Lang.t("秋");
        return Lang.t("冬");
    }

    public static boolean feedbackEnabled(Context c) {
        return c == null || c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_FEEDBACK, true);
    }

    public static void setFeedbackEnabled(Context c, boolean enabled) {
        if (c == null) return;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY_FEEDBACK, enabled).apply();
    }

    /** 根据本地时间与近似日出日落分段：黎明/白天/黄昏/夜晚。 */
    public static int period(Context context) {
        Calendar now = Calendar.getInstance();
        int n = now.get(Calendar.DAY_OF_YEAR);
        double lat = Math.toRadians(35.0); // 不申请定位权限，用大致中纬度做本地近似
        double decl = Math.toRadians(23.44 * Math.sin(2 * Math.PI * (284 + n) / 365.0));
        double cosH = -Math.tan(lat) * Math.tan(decl);
        cosH = Math.max(-1.0, Math.min(1.0, cosH));
        double H = Math.acos(cosH);
        double daylight = 2 * Math.toDegrees(H) / 15.0;
        double B = 2 * Math.PI * (n - 81) / 364.0;
        double eot = 9.87 * Math.sin(2 * B) - 7.53 * Math.cos(B) - 1.5 * Math.sin(B); // 分钟
        double noon = 12.0 - eot / 60.0;
        double sunrise = noon - daylight / 2.0;
        double sunset = noon + daylight / 2.0;
        double t = now.get(Calendar.HOUR_OF_DAY) + now.get(Calendar.MINUTE) / 60.0
                + now.get(Calendar.SECOND) / 3600.0;
        if (t >= sunrise - 0.75 && t < sunrise + 1.0) return PERIOD_DAWN;
        if (t >= sunrise + 1.0 && t < sunset - 1.0) return PERIOD_DAY;
        if (t >= sunset - 1.0 && t < sunset + 0.75) return PERIOD_DUSK;
        return PERIOD_NIGHT;
    }

    public static String periodKey(int period) {
        if (period == PERIOD_DAWN) return "dawn";
        if (period == PERIOD_DAY) return "day";
        if (period == PERIOD_DUSK) return "dusk";
        return "night";
    }

    /**
     * 天气：晴天/多云是当天的底子，雨雪是稀少的短时事件。
     * 每天最多一场雨或雪，出现概率降低，每场持续 30–90 分钟；同一天内结果稳定可复现。
     */
    public static int weather(Context context) {
        Calendar now = Calendar.getInstance();
        String date = Util.today();
        int month = now.get(Calendar.MONTH) + 1;
        boolean winter = month == 12 || month <= 2;
        int baseHash = Math.floorMod((date + "|base").hashCode(), 100);
        int base = baseHash < 62 ? WEATHER_SUNNY : WEATHER_CLOUDY;
        Random rng = new Random((date + "|precip").hashCode());
        int chance = winter ? 24 : 18;
        if (rng.nextInt(100) < chance) {
            boolean snow = winter && rng.nextInt(100) < 42;
            int duration = 30 + rng.nextInt(61); // 30–90 分钟
            int earliest = 6 * 60;
            int latestStart = 23 * 60 - duration;
            int start = earliest + (latestStart > earliest
                    ? rng.nextInt(latestStart - earliest + 1) : 0);
            int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
            if (minute >= start && minute < start + duration) {
                return snow ? WEATHER_SNOW : WEATHER_RAIN;
            }
        }
        return base;
    }

    public static String weatherKey(int weather) {
        if (weather == WEATHER_SUNNY) return "sunny";
        if (weather == WEATHER_CLOUDY) return "cloudy";
        if (weather == WEATHER_RAIN) return "rain";
        return "snow";
    }

    /** 小羊气泡：进入我的页、长时间未专注、完成计划/打卡后都会换一句。 */
    public static String bubble(Context context, Snapshot s, boolean detail) {
        if (context == null) return "";
        if (s == null) s = snapshot(context);
        long now = System.currentTimeMillis();
        String recentKind = null;
        try (Cursor c = Db.get(context).getReadableDatabase().rawQuery(
                "SELECT kind,ts,date FROM growth_events ORDER BY ts DESC LIMIT 1", null)) {
            if (c.moveToFirst()) {
                if (c.getLong(1) >= now - RECENT_BUBBLE_MS && Util.today().equals(c.getString(2))) {
                    recentKind = c.getString(0);
                }
            }
        }
        Calendar cal = Calendar.getInstance();
        int hour = cal.get(Calendar.HOUR_OF_DAY);
        int period = period(context);
        int weather = weather(context);
        String[] special = null;
        if (recentKind == null) {
            long lastTs = 0L;
            String lastDate = "";
            try (Cursor c = Db.get(context).getReadableDatabase().rawQuery(
                    "SELECT ts,date FROM growth_events ORDER BY ts DESC, id DESC LIMIT 1", null)) {
                if (c.moveToFirst()) {
                    lastTs = c.getLong(0);
                    lastDate = c.getString(1) == null ? "" : c.getString(1);
                }
            }
            boolean away = lastTs > 0L && now - lastTs > 3L * 24L * 3600L * 1000L
                    && !Util.today().equals(lastDate);
            int tasksTotal = s.todayPlanTotal + s.todayCheckinTotal;
            int tasksDone = s.todayPlanDone + s.todayCheckinDone;
            String sheep = name(context);
            if (away) {
                special = new String[]{
                        sheep + Lang.t("：几天没见你啦，我每天都在草原上等你。"),
                        sheep + Lang.t("：你不在的时候，小羊把草都数了一遍。"),
                        sheep + Lang.t("：回来就好，小羊还记得你。")
                };
            } else if (tasksTotal > 0 && tasksDone >= tasksTotal) {
                special = new String[]{
                        "今天的任务都完成了，小羊替你开心。",
                        "今天的清单空了，和小羊一起松松劲吧。",
                        "一天的事情收好了，小羊也踏实了。"
                };
            } else if (s.streakDays >= 7) {
                special = new String[]{
                        "已经连续好几天见到你了，小羊都习惯了。",
                        "这一周你都在，小羊把每天都记下来了。",
                        "坚持了这么多天，小羊越来越有精神了。"
                };
            } else if (s.streakDays >= 3) {
                special = new String[]{
                        "连续几天都见到你，小羊越来越有精神了。",
                        "连着努力了好几天，小羊都看在眼里。",
                        "小羊把你的坚持悄悄记下来了。"
                };
            } else if (s.todayFocusSeconds >= 7200L) {
                special = new String[]{
                        "今天已经专注很久了，喝口水再继续吧。",
                        "小羊看你坐了很久，伸个懒腰吧。",
                        "专注了这么久，记得让眼睛歇一歇。"
                };
            } else if (hour >= 23 || hour < 5) {
                special = new String[]{
                        "很晚了，小羊把明天的事也替你记着。",
                        "今天到这里就好，去睡吧，小羊守夜。",
                        "夜深了，小羊把声音放得很轻。"
                };
            } else if (tasksDone > 0) {
                special = new String[]{
                        "今天已经完成一部分了，小羊替你高兴。",
                        "做完一件是一件，小羊在给你数着呢。",
                        "已经做了一些，剩下的慢慢来。"
                };
            }
        }
        String[] lines;
        if (recentKind != null) {
            if (KIND_FOCUS.equals(recentKind)) {
                lines = new String[]{
                        "刚才的专注，小羊记在本子上了。",
                        "专注完成，小羊悄悄长大了一点。",
                        "这一段时间没有白费，小羊替你开心。",
                        "喝口水吧，小羊在这儿守着你。"
                };
            } else if (KIND_PLAN.equals(recentKind)) {
                lines = new String[]{
                        "计划完成，小羊为你竖起耳朵。",
                        "又划掉一项，小羊也轻松了一点。",
                        "这一步算数，小羊把你的努力记住了。",
                        "做完一件小事，今天就没有白过。"
                };
            } else {
                lines = new String[]{
                        "今天也来打卡了，小羊记住了。",
                        "打卡完成，小羊在你的名字旁边画了一颗星。",
                        "坚持一下，小羊每天都能见到你。",
                        "又见面啦，小羊把今天也收好了。"
                };
            }
        } else if (special != null) {
            lines = special;
        } else if (weather == WEATHER_SNOW) {
            lines = new String[]{
                    "下雪了，小羊踩出一串小脚印。",
                    "雪天适合窝着做一件小事。",
                    "小羊抖了抖毛毛，雪花落了一地。",
                    "天气冷冷的，小羊陪你慢慢来。"
            };
        } else if (weather == WEATHER_RAIN) {
            lines = new String[]{
                    "下雨啦，小羊把耳朵贴在毛毛上。",
                    "雨声很适合专注，要不要一起听一会儿？",
                    "小羊不怕雨，只是有点想和你待在一起。",
                    "雨停之前，先把心里的小事做完吧。"
            };
        } else if (period == PERIOD_DAWN) {
            lines = new String[]{
                    "天刚亮，小羊先替你把草看了一遍。",
                    "清晨很安静，适合开始第一件小事。",
                    "露水还没干，小羊已经醒了。",
                    "新的一天，小羊陪你慢慢开头。"
            };
        } else if (period == PERIOD_DUSK) {
            lines = new String[]{
                    "天色慢下来了，小羊在看你收尾。",
                    "傍晚的风很轻，剩下的事慢慢来。",
                    "再陪小羊一会儿，今天就要收尾啦。",
                    "落日把草原染暖了，小羊也放松了。"
            };
        } else if (period == PERIOD_NIGHT || hour >= 21) {
            lines = new String[]{
                    "夜深了，小羊把音量放轻了。",
                    "今天到这里也很好，早点休息吧。",
                    "月亮出来了，小羊也困了。",
                    "睡前把明天的事交给小羊记着吧。"
            };
        } else if (s.todayFocusSeconds < 60L && hour >= 14) {
            lines = new String[]{
                    "今天还没开始专注，要不要陪小羊一会儿？",
                    "好久没见你专注了，小羊有点想你。",
                    "草都长高了，小羊在等你一起专注。",
                    "小羊把草都数完了，你还不来吗？",
                    "要不先专注 10 分钟？小羊陪着你。"
            };
        } else {
            lines = new String[]{
                    "草都长高了，小羊在等你一起专注。",
                    "今天也来陪小羊吃一会儿草吧。",
                    "先专注 25 分钟，小羊会记得你的努力。",
                    "休息一下，也可以看看小羊在做什么。",
                    "你专注的时候，小羊也在悄悄长大。",
                    "风很轻，草很绿，小羊正等你。",
                    "慢慢来，专注一会儿也算数。",
                    "小羊刚刚打了个滚，现在精神很好。"
            };
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        int seq = prefs.getInt(KEY_BUBBLE_SEQ, 0);
        prefs.edit().putInt(KEY_BUBBLE_SEQ, seq + 1).apply();
        return Lang.t(lines[Math.floorMod(seq, lines.length)]);
    }


    public static void setUnreadLetter(Context c, String letter) {
        if (c == null) return;
        if (letter == null || letter.trim().isEmpty()) return;
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY_UNREAD_LETTER, letter).apply();
    }

    public static boolean hasUnreadLetter(Context c) {
        return c != null && !c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY_UNREAD_LETTER, "").isEmpty();
    }

    /** Returns and clears the unread focus letter; empty when none. */
    public static String takeUnreadLetter(Context c) {
        if (c == null) return "";
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String v = p.getString(KEY_UNREAD_LETTER, "");
        if (v != null && !v.isEmpty()) p.edit().remove(KEY_UNREAD_LETTER).apply();
        return v == null ? "" : v;
    }

    /** A short companion letter after a focus/plan/check-in reward. */
    public static String letter(Context c, Reward r) {
        if (c == null || r == null) return "";
        String sheep = name(c);
        String[] lines;
        if (KIND_FOCUS.equals(r.kind)) {
            long min = Math.max(1, Math.round(r.seconds / 60.0));
            if (r.seconds >= 45 * 60L) {
                lines = new String[]{"刚才这么长的专注，小羊一直在旁边守着，你辛苦了。",
                        "这一大段时间没有白费，小羊把每一分钟都记下来了。",
                        "这么久的专注，小羊都替你骄傲。"};
            } else if (r.seconds >= 20 * 60L) {
                lines = new String[]{"刚才的专注，小羊安安静静地陪完了。",
                        "小羊说：这一段时间你做得很好。",
                        "专注结束啦，小羊伸了个懒腰，等你歇一会儿。"};
            } else {
                lines = new String[]{"短短几分钟也很算数，小羊记下来了。",
                        "小羊说：先完成一点，就比昨天近了一点。",
                        "刚才的小专注，小羊也认真守着。"};
            }
        } else if (KIND_PLAN.equals(r.kind)) {
            lines = new String[]{"这一项计划收好了，小羊替你高兴。", "计划完成，小羊给你竖起耳朵。"};
        } else {
            lines = new String[]{"今天也来打卡了，小羊在你的名字旁边画了星星。", "打卡完成，小羊记住了今天。"};
        }
        return sheep + Lang.t("：") + Lang.t(lines[Math.floorMod((int) (r.seconds + r.exp), lines.length)]);
    }

    /** A currently worn title; an unlocked title chosen by the user overrides the automatic one. */
    public static String title(Context c) {
        if (c == null) return Lang.t("初来报到");
        String worn = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY_SELECTED_TITLE, "");
        if (worn != null && !worn.isEmpty()) {
            for (Title t : titles(c)) {
                if (t.name.equals(worn) && t.unlocked) return Lang.t(t.name);
            }
        }
        Snapshot s = snapshot(c);
        if (s.level >= 10 || s.focusSeconds >= 50L * 3600L) return Lang.t("草原守望者");
        if (s.focusSeconds >= 10L * 3600L) return Lang.t("长跑选手");
        if (s.streakDays >= 30) return Lang.t("岁月同行者");
        if (s.streakDays >= 7) return Lang.t("一周的小羊");
        if (s.focusSeconds >= 5L * 3600L) return Lang.t("晨光牧羊人");
        if (s.planDone >= 50) return Lang.t("清单清空者");
        if (s.checkinDone >= 50) return Lang.t("打卡达人");
        if (s.focusSeconds >= 3600L) return Lang.t("专注新星");
        return Lang.t("初来报到");
    }

    public static String selectedTitleName(Context c) {
        if (c == null) return "";
        String v = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY_SELECTED_TITLE, "");
        return v == null ? "" : v;
    }

    /** The title the sheep would use without a manual choice. */
    public static String automaticTitle(Context c) {
        Snapshot s = snapshot(c);
        if (s.level >= 10 || s.focusSeconds >= 50L * 3600L) return Lang.t("草原守望者");
        if (s.streakDays >= 21) return Lang.t("晨昏同路人");
        if (s.streakDays >= 7) return Lang.t("暖灯守护者");
        return Lang.t("初来报到");
    }

    /** Store a title only when it is unlocked; empty clears the selection. */
    public static boolean setSelectedTitle(Context c, String rawName) {
        if (c == null) return false;
        if (rawName == null || rawName.isEmpty()) {
            c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                    .remove(KEY_SELECTED_TITLE).apply();
            return true;
        }
        for (Title t : titles(c)) {
            if (t.name.equals(rawName) && t.unlocked) {
                c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                        .putString(KEY_SELECTED_TITLE, rawName).apply();
                return true;
            }
        }
        return false;
    }

    public static String selectedBadgeKey(Context c) {
        if (c == null) return "";
        String v = c.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY_SELECTED_BADGE, "");
        return v == null ? "" : v;
    }

    /** Toggle a collected achievement as the badge shown next to the title. */
    public static boolean setSelectedBadge(Context c, String key) {
        if (c == null) return false;
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        if (key == null || key.isEmpty()) {
            p.edit().remove(KEY_SELECTED_BADGE).apply();
            return true;
        }
        Snapshot s = snapshot(c);
        for (Achievement a : s.achievements) {
            if (a.key.equals(key) && a.unlocked) {
                p.edit().putString(KEY_SELECTED_BADGE, key).apply();
                return true;
            }
        }
        return false;
    }

    public static boolean toggleBadge(Context c, String key) {
        if (c == null || key == null || key.isEmpty()) return false;
        String current = selectedBadgeKey(c);
        return setSelectedBadge(c, key.equals(current) ? "" : key);
    }

    /** Raw achievement title for the worn badge, or empty if none / no longer unlocked. */
    public static String selectedBadgeTitle(Context c) {
        String key = selectedBadgeKey(c);
        if (key.isEmpty()) return "";
        Snapshot s = snapshot(c);
        for (Achievement a : s.achievements) {
            if (a.key.equals(key) && a.unlocked) return a.title;
        }
        return "";
    }

    /** e.g. “称号：初来报到 · 徽章：第一次摸摸”; empty badge is omitted. */
    public static String titleLine(Context c) {
        String line = Lang.t("称号：") + title(c);
        String badge = selectedBadgeKey(c);
        if (badge == null || badge.isEmpty()) return line;
        Snapshot s = snapshot(c);
        for (Achievement a : s.achievements) {
            if (a.key.equals(badge)) {
                return line + Lang.t(" · 徽章：") + Lang.t(a.title);
            }
        }
        return line;
    }

    /** All growth titles with their conditions, in priority order. */
    public static List<Title> titles(Context c) {
        Snapshot s = snapshot(c);
        List<Title> list = new ArrayList<>();
        addTitle(list, "草原守望者", "达到 Lv.10 或累计专注 50 小时",
                s.level >= 10 || s.focusSeconds >= 50L * 3600L);
        addTitle(list, "长跑选手", "累计专注 10 小时", s.focusSeconds >= 10L * 3600L);
        addTitle(list, "岁月同行者", "连续成长 30 天", s.streakDays >= 30);
        addTitle(list, "一周的小羊", "连续成长 7 天", s.streakDays >= 7);
        addTitle(list, "晨光牧羊人", "累计专注 5 小时", s.focusSeconds >= 5L * 3600L);
        addTitle(list, "清单清空者", "完成 50 项计划", s.planDone >= 50);
        addTitle(list, "打卡达人", "完成 50 次打卡", s.checkinDone >= 50);
        addTitle(list, "专注新星", "累计专注 1 小时", s.focusSeconds >= 3600L);
        addTitle(list, "初来报到", "初次来到草原", true);
        return list;
    }

    private static void addTitle(List<Title> list, String name, String condition, boolean unlocked) {
        Title t = new Title();
        t.name = name;
        t.condition = condition;
        t.unlocked = unlocked;
        list.add(t);
    }

    /** One line shown while a focus session is active. */
    public static String focusLine(Context c, long seconds, boolean paused) {
        if (paused) return Lang.t("小羊也在旁边安静等你回来。");
        if (seconds < 5 * 60L) return Lang.t("小羊在你旁边认真地吃草。");
        if (seconds < 25 * 60L) return Lang.t("小羊趴下来了，偶尔抬头看看你。");
        return Lang.t("小羊打起了盹，梦里也在陪你。");
    }

    private static String personalitySuffix(Context c) {
        int p = personality(c);
        if (p == PERSONALITY_LIVELY) return Lang.t(" 小羊的尾巴晃了晃。");
        if (p == PERSONALITY_FOODIE) return Lang.t(" 小羊又惦记起草了。");
        if (p == PERSONALITY_SLEEPY) return Lang.t(" 小羊打了个小哈欠。");
        return "";
    }

    // ------------------------------------------------------------------ companion context / inbox / weekly review

    /** Lightweight sum for the scene to refresh its stage assets without rebuilding a snapshot. */
    public static int totalExp(Context c) {
        if (c == null) return 0;
        try (Cursor cur = Db.get(c).getReadableDatabase().rawQuery(
                "SELECT COALESCE(SUM(exp),0) FROM growth_events", null)) {
            return cur.moveToFirst() ? cur.getInt(0) : 0;
        } catch (Exception ignored) {
            return 0;
        }
    }

    /** 今日互动次数与上限的短标签，放在场景下方。 */
    public static String careStatus(Context c) {
        CareState state = careState(c);
        return Lang.t("今日摸摸 ") + state.pet + "/3 · "
                + Lang.t("喂草 ") + state.feed + "/1";
    }

    /**
     * A context-aware companion sentence for the scene. Unlike the rotating bubble this
     * reacts to a live / paused focus session, today's checklist, weather and streak.
     */
    public static String contextLine(Context c, Snapshot s) {
        if (c == null) return "";
        if (s == null) s = snapshot(c);
        try {
            Db.Session active = Db.get(c).activeSession();
            if (active != null) {
                if ("PAUSED".equals(active.status) || "AWAY".equals(active.status)) {
                    return Lang.t("你先歇一会儿，小羊在草原上等你回来。");
                }
                if ("ACTIVE".equals(active.status)) {
                    return Lang.t("你正在专注，小羊在旁边替你数着时间。");
                }
            }
        } catch (Exception ignored) {
        }
        int tasksTotal = s.todayPlanTotal + s.todayCheckinTotal;
        int tasksDone = s.todayPlanDone + s.todayCheckinDone;
        if (tasksTotal > 0 && tasksDone >= tasksTotal) {
            return Lang.t("今天的清单都收好了，小羊想和你一起松口气。");
        }
        if (s.streakDays >= 7) {
            return Lang.t("已经连续成长 ") + s.streakDays + Lang.t(" 天，小羊越来越有精神。");
        }
        int weather = weather(c);
        if (weather == WEATHER_SNOW) {
            return Lang.t("下雪了，小羊缩成一团，等你忙完来摸摸它。");
        }
        if (weather == WEATHER_RAIN) {
            return Lang.t("下雨了，小羊在檐下等你，慢慢来就好。");
        }
        if (period(c) == PERIOD_NIGHT) {
            return Lang.t("夜深了，小羊把灯留给你，记得早点休息。");
        }
        if (s.todayFocusSeconds > 0L) {
            return Lang.t("今天已经专注了 ") + Util.formatDurationShort(s.todayFocusSeconds)
                    + Lang.t("，小羊在替你加油。");
        }
        return Lang.t("小羊在草原上，等你一起开始今天的小事。");
    }

    private static JSONArray readInbox(SharedPreferences p) {
        try {
            JSONArray a = new JSONArray(p.getString(KEY_INBOX, "[]"));
            return a;
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    /** Newest first; every persistent letter is kept locally in SharedPreferences only. */
    public static List<LetterItem> inbox(Context c) {
        List<LetterItem> out = new ArrayList<>();
        if (c == null) return out;
        JSONArray arr = readInbox(c.getSharedPreferences(PREF, Context.MODE_PRIVATE));
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            LetterItem item = new LetterItem();
            item.id = o.optString("id", "");
            item.date = o.optString("date", "");
            item.title = o.optString("title", "小羊来信");
            item.body = o.optString("body", "");
            item.kind = o.optString("kind", "");
            item.unread = o.optBoolean("unread", false);
            out.add(item);
        }
        return out;
    }

    public static int inboxUnread(Context c) {
        int n = 0;
        for (LetterItem item : inbox(c)) if (item.unread) n++;
        return n;
    }

    public static void appendInbox(Context c, String id, String title, String body,
                                   String kind, boolean unread) {
        if (c == null || body == null || body.trim().isEmpty()) return;
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        JSONArray old = readInbox(p);
        JSONArray out = new JSONArray();
        try {
            JSONObject first = new JSONObject();
            first.put("id", id == null ? "" : id);
            first.put("date", Util.today());
            first.put("title", title == null ? "小羊来信" : title);
            first.put("body", body);
            first.put("kind", kind == null ? "" : kind);
            first.put("unread", unread);
            out.put(first);
            for (int i = 0; i < old.length(); i++) {
                JSONObject o = old.optJSONObject(i);
                if (o == null) continue;
                if (id != null && id.equals(o.optString("id", ""))) continue;
                if (out.length() >= INBOX_LIMIT) break;
                out.put(o);
            }
        } catch (Exception ignored) {
        }
        p.edit().putString(KEY_INBOX, out.toString()).apply();
    }

    public static void markInboxRead(Context c) {
        if (c == null) return;
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        JSONArray arr = readInbox(p);
        boolean changed = false;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null && o.optBoolean("unread", false)) {
                try {
                    o.put("unread", false);
                    changed = true;
                } catch (Exception ignored) {
                }
            }
        }
        if (changed) p.edit().putString(KEY_INBOX, arr.toString()).apply();
    }

    /** One automatic monthly letter per calendar month, derived from real growth events. */
    public static void ensureMonthlyLetter(Context c) {
        if (c == null) return;
        String today = Util.today();
        if (today.length() < 7) return;
        String month = today.substring(0, 7);
        String id = "month:" + month;
        for (LetterItem item : inbox(c)) if (id.equals(item.id)) return;
        Period p = period(c, true);
        StringBuilder body = new StringBuilder();
        body.append(Lang.t("小羊把这个月收好了：专注 "))
                .append(Util.formatDurationShort(p.focusSeconds))
                .append(Lang.t("，完成计划 ")).append(p.planDone)
                .append(Lang.t(" 项，打卡 ")).append(p.checkinDone)
                .append(Lang.t(" 次，留下成长记录 ")).append(p.activeDays)
                .append(Lang.t(" 天。"));
        if (!p.hasData()) {
            body.append(Lang.t("这个月还没有一起留下记录，下个月也从一件小事开始吧。"));
        } else {
            body.append(Lang.t("下个月也请多关照。"));
        }
        appendInbox(c, id, "本月来信", body.toString(), "month", true);
    }

    /** Short lines for the weekly-review fold; all numbers come from period(c,false). */
    public static List<String> weekReview(Context c) {
        List<String> out = new ArrayList<>();
        if (c == null) return out;
        Period w = period(c, false);
        if (!w.hasData()) {
            out.add(Lang.t("这周还没有成长记录，从一次专注或一项小计划开始吧。"));
        } else {
            out.add(Lang.t("本周专注 ") + Util.formatDurationShort(w.focusSeconds)
                    + Lang.t("，完成计划 ") + w.planDone + Lang.t(" 项，打卡 ")
                    + w.checkinDone + Lang.t(" 次。"));
        }
        out.add(Lang.t("这一周有 ") + w.activeDays + Lang.t(" 天留下成长记录，连续成长 ")
                + w.streakDays + Lang.t(" 天。"));
        if (w.focusSeconds > 0L && w.averageSeconds > 0L) {
            out.add(Lang.t("按已过去的 ") + w.elapsedDays + Lang.t(" 天算，平均每天专注 ")
                    + Util.formatDurationShort(w.averageSeconds) + Lang.t("。"));
        } else {
            out.add(Lang.t("不用赶，先把一件小事做好就很好。"));
        }
        return out;
    }

    /** Shareable local text export of the growth record. */
    public static String exportText(Context c) {
        Snapshot s = snapshot(c);
        StringBuilder b = new StringBuilder();
        b.append(Lang.t("守界 · 小羊成长数据")).append("\n");
        b.append(Lang.t("名字：")).append(name(c)).append("\n");
        b.append(Lang.t("性格：")).append(personalityLabel(personality(c))).append("\n");
        b.append(Lang.t("称号：")).append(title(c)).append("\n");
        b.append(Lang.t("等级：Lv.")).append(s.level).append("\n");
        b.append(Lang.t("经验：")).append(s.totalExp).append("\n");
        b.append(Lang.t("累计专注：")).append(Util.formatDuration(s.focusSeconds)).append("\n");
        b.append(Lang.t("连续成长：")).append(s.streakDays).append(Lang.t(" 天")).append("\n");
        b.append(Lang.t("完成计划：")).append(s.planDone).append("\n");
        b.append(Lang.t("完成打卡：")).append(s.checkinDone).append("\n");
        SharedPreferences p = c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        b.append(Lang.t("摸摸次数：")).append(p.getInt(KEY_PET_TOTAL, 0)).append("\n");
        b.append(Lang.t("喂草次数：")).append(p.getInt(KEY_FEED_TOTAL, 0)).append("\n");
        b.append(Lang.t("图鉴：")).append(s.achievements.size()).append(Lang.t(" 枚")).append("\n");
        b.append("\n").append(Lang.t("成长日记")).append("\n");
        List<Milestone> ms = milestones(c);
        for (int i = 0; i < Math.min(ms.size(), 12); i++) {
            b.append(ms.get(i).date).append(" · ").append(ms.get(i).title).append("\n");
        }
        b.append("\n").append(Lang.t("最近成长")).append("\n");
        for (int i = 0; i < Math.min(s.recent.size(), 8); i++) {
            Event e = s.recent.get(i);
            b.append(e.date).append(" · ").append(eventText(c, e)).append("\n");
        }
        return b.toString();
    }

    /** JSON export for archival / later processing. */
    public static String exportJson(Context c) {
        Snapshot s = snapshot(c);
        try {
            JSONObject root = new JSONObject();
            root.put("format", "shoujie-growth");
            root.put("formatVersion", 1);
            root.put("name", name(c));
            root.put("personality", personalityLabel(personality(c)));
            root.put("personalityId", personality(c));
            root.put("title", title(c));
            root.put("level", s.level);
            root.put("totalExp", s.totalExp);
            root.put("focusSeconds", s.focusSeconds);
            root.put("streakDays", s.streakDays);
            root.put("planDone", s.planDone);
            root.put("checkinDone", s.checkinDone);
            JSONArray achievements = new JSONArray();
            for (Achievement a : s.achievements) {
                JSONObject o = new JSONObject();
                o.put("title", Lang.t(maybe(a.title)));
                o.put("condition", Lang.t(maybe(a.condition)));
                o.put("rarity", Lang.t(maybe(a.rarity)));
                o.put("unlocked", a.unlocked);
                achievements.put(o);
            }
            root.put("achievements", achievements);
            JSONArray milestones = new JSONArray();
            for (Milestone m : milestones(c)) {
                JSONObject o = new JSONObject();
                o.put("date", m.date);
                o.put("title", Lang.t(maybe(m.title)));
                milestones.put(o);
            }
            root.put("milestones", milestones);
            JSONArray events = new JSONArray();
            for (Event e : s.recent) {
                JSONObject o = new JSONObject();
                o.put("date", e.date);
                o.put("kind", e.kind);
                o.put("exp", e.exp);
                o.put("seconds", e.seconds);
                o.put("label", maybe(e.label));
                events.put(o);
            }
            root.put("recent", events);
            JSONArray all = new JSONArray();
            try (Cursor cur = Db.get(c).getReadableDatabase().rawQuery(
                    "SELECT event_key,kind,source_id,date,ts,exp,seconds,label FROM growth_events " +
                            "ORDER BY ts ASC, id ASC", null)) {
                while (cur.moveToNext()) {
                    JSONObject o = new JSONObject();
                    o.put("event_key", cur.getString(0));
                    o.put("kind", cur.getString(1));
                    o.put("source_id", cur.getLong(2));
                    o.put("date", cur.getString(3));
                    o.put("ts", cur.getLong(4));
                    o.put("exp", cur.getInt(5));
                    o.put("seconds", cur.getLong(6));
                    o.put("label", cur.getString(7));
                    all.put(o);
                }
            }
            root.put("events", all);
            return root.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    private static String maybe(String s) { return s == null ? "" : s; }

    /** CSV export of the complete growth event ledger. */
    public static String exportCsv(Context c) {
        StringBuilder b = new StringBuilder();
        b.append("date,kind,exp,seconds,label\n");
        try (Cursor cur = Db.get(c).getReadableDatabase().rawQuery(
                "SELECT date,kind,exp,seconds,label FROM growth_events ORDER BY ts ASC, id ASC", null)) {
            while (cur.moveToNext()) {
                b.append(csv(cur.getString(0))).append(',')
                        .append(csv(cur.getString(1))).append(',')
                        .append(cur.getInt(2)).append(',')
                        .append(cur.getLong(3)).append(',')
                        .append(csv(cur.getString(4))).append('\n');
            }
        } catch (Exception ignored) {
        }
        return b.toString();
    }

    /** Import/merge growth events from a previously exported JSON. Current non-growth data is untouched. */
    public static ImportResult importJson(Context c, String json) throws Exception {
        if (c == null || json == null) throw new IllegalArgumentException("empty");
        JSONObject root = new JSONObject(json);
        if (!"shoujie-growth".equals(root.optString("format"))) {
            throw new IllegalArgumentException(Lang.t("不是有效的成长 JSON"));
        }
        JSONArray events = root.optJSONArray("events");
        if (events == null) throw new IllegalArgumentException(Lang.t("不是有效的成长 JSON"));
        if (root.has("name")) setName(c, root.optString("name", name(c)));
        if (root.has("personalityId")) setPersonality(c, root.optInt("personalityId", personality(c)));
        SQLiteDatabase db = Db.get(c).getWritableDatabase();
        int added = 0;
        db.beginTransaction();
        try {
            for (int i = 0; i < events.length(); i++) {
                JSONObject e = events.optJSONObject(i);
                if (e == null) continue;
                String key = e.optString("event_key", "");
                if (key.isEmpty()) continue;
                ContentValues v = new ContentValues();
                v.put("event_key", key);
                v.put("kind", e.optString("kind", KIND_FOCUS));
                v.put("source_id", e.optLong("source_id", 0L));
                v.put("date", e.optString("date", ""));
                v.put("ts", e.optLong("ts", 0L));
                v.put("exp", Math.max(0, e.optInt("exp", 0)));
                v.put("seconds", Math.max(0L, e.optLong("seconds", 0L)));
                v.put("label", e.optString("label", ""));
                long id = db.insertWithOnConflict("growth_events", null, v,
                        SQLiteDatabase.CONFLICT_IGNORE);
                if (id > 0) added++;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        Snapshot s = snapshot(c);
        c.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
                .putInt(KEY_SEEN_EXP, s.totalExp).apply();
        ImportResult r = new ImportResult();
        r.added = added;
        r.total = events.length();
        r.name = name(c);
        return r;
    }

    /** Human preview of a growth JSON before importing. */
    public static String previewJson(String json) {
        try {
            JSONObject root = new JSONObject(json);
            if (!"shoujie-growth".equals(root.optString("format"))) {
                return Lang.t("不是有效的成长 JSON");
            }
            JSONArray events = root.optJSONArray("events");
            int n = events == null ? 0 : events.length();
            String nname = root.optString("name", "");
            int personality = root.optInt("personalityId", PERSONALITY_CALM);
            return Lang.t("名字：") + nname + "\n"
                    + Lang.t("性格：") + personalityLabel(personality) + "\n"
                    + Lang.t("成长事件：") + n + Lang.t(" 条") + "\n"
                    + Lang.t("导入会合并到本机，重复事件跳过。");
        } catch (Exception e) {
            return Lang.t("不是有效的成长 JSON");
        }
    }

    private static String csv(String v) {
        if (v == null) return "";
        String s = v.replace("\r", " ").replace("\n", " ").replace("\"", "\"\"");
        return "\"" + s + "\"";
    }

    public static Bitmap loadAssetBitmap(Context context, String path) {
        if (context == null) return null;
        InputStream in = null;
        try {
            in = context.getAssets().open(path);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeStream(in, null, o);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
        }
    }

    public static String periodLabel(int period) {
        if (period == PERIOD_DAWN) return Lang.t("黎明");
        if (period == PERIOD_DAY) return Lang.t("白天");
        if (period == PERIOD_DUSK) return Lang.t("黄昏");
        return Lang.t("夜晚");
    }

    public static String weatherLabel(int weather) {
        if (weather == WEATHER_SUNNY) return Lang.t("晴");
        if (weather == WEATHER_CLOUDY) return Lang.t("多云");
        if (weather == WEATHER_RAIN) return Lang.t("小雨");
        return Lang.t("雪");
    }

    public static String eventText(Context context, Event e) {
        if (e == null) return "";
        if (KIND_FOCUS.equals(e.kind)) {
            int minutes = (int) Math.round(e.seconds / 60.0);
            return Lang.t("专注") + " " + minutes + " " + Lang.t("分钟");
        }
        String base = KIND_PLAN.equals(e.kind) ? Lang.t("完成计划") : Lang.t("完成打卡");
        if (e.label != null && !e.label.trim().isEmpty()) return base + " · " + e.label;
        return base;
    }
}
