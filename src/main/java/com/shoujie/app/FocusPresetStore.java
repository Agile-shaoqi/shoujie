package com.shoujie.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 专注预设的本地存储。
 *
 * <p>预设 = 名称 + 任务标题 + 分类 + 模式/时长 + 锁机/深度锁 + 白名单 + 环境声。
 * 以 JSON 数组存于应用主 SharedPreferences（key 独立），因此现有数据备份/恢复会一并带上；
 * 读写均按字段容错：某一条数据损坏只会跳过/回退该字段，不会让整个列表或开始流程崩溃。</p>
 */
public final class FocusPresetStore {
    private FocusPresetStore() {
    }

    /** 启动 WidgetQuickStartActivity 并指定要从某个预设开始时使用的 Intent extra。 */
    public static final String EXTRA_PRESET_ID = "preset_id";

    private static final String PREFS = "shoujie";
    private static final String KEY_PRESETS = "focus_presets_v1";
    private static final int MAX_NAME_LENGTH = 40;
    private static final int MAX_MINUTES = 1440;

    /** 一条专注预设。默认值对应“正计时、不锁机、无环境声”。 */
    public static final class Preset {
        public String id = "";
        public String name = "";
        public String title = "";
        public long categoryId;
        public String timeType = Util.TIME_STOPWATCH;
        public int minutes;
        public int startMin;
        public int endMin;
        public boolean lock;
        public boolean deep;
        public String whitelist = "";
        /** 保存预设时正在播放的环境声；未播放为 -1。 */
        public int ambientSoundId = -1;
        public long createdAt;
    }

    // ------------------------------------------------------------------ CRUD

    /** 读取全部预设（最新保存的在前）。坏数据会被忽略，整体无法解析时返回空列表。 */
    public static List<Preset> list(Context context) {
        List<Preset> result = new ArrayList<>();
        if (context == null) return result;
        String raw;
        try {
            raw = prefs(context).getString(KEY_PRESETS, "[]");
        } catch (Exception e) {
            return result;
        }
        if (raw == null || raw.trim().isEmpty()) return result;
        try {
            JSONArray array = new JSONArray(raw);
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < array.length(); i++) {
                try {
                    JSONObject obj = array.optJSONObject(i);
                    if (obj == null) continue;
                    Preset preset = fromJson(obj);
                    if (preset == null) continue;
                    if (!seen.add(preset.id)) continue;
                    result.add(preset);
                } catch (Exception ignored) {
                    // 单条坏数据跳过，其余预设仍可用。
                }
            }
        } catch (Exception ignored) {
            // 整段 JSON 损坏：当作没有预设，不删除原数据也不崩溃。
        }
        return result;
    }

    /** 按 id 查找预设；找不到返回 null。 */
    public static Preset find(Context context, String id) {
        if (id == null || id.trim().isEmpty()) return null;
        for (Preset preset : list(context)) {
            if (id.equals(preset.id)) return preset;
        }
        return null;
    }

    /**
     * 保存预设：id 为空时新建并生成 id；id 已存在时覆盖更新，否则新增到最前。
     * 返回实际落盘的预设（含生成的 id / 清洗后的字段），失败返回 null。
     */
    public static Preset save(Context context, Preset preset) {
        if (context == null || preset == null) return null;
        List<Preset> all = list(context);
        Preset working = copy(preset);
        if (working.id == null || working.id.trim().isEmpty()) {
            working.id = newId(all);
        } else {
            working.id = working.id.trim();
        }
        if (working.createdAt <= 0L) working.createdAt = System.currentTimeMillis();
        Preset clean;
        try {
            clean = fromJson(toJson(working));
        } catch (Exception e) {
            clean = null;
        }
        if (clean == null) return null;
        clean.id = working.id;
        clean.createdAt = working.createdAt;
        if (clean.name.isEmpty()) {
            clean.name = clean.title.isEmpty() ? Lang.t("未命名预设") : clean.title;
            if (clean.name.length() > MAX_NAME_LENGTH) {
                clean.name = clean.name.substring(0, MAX_NAME_LENGTH);
            }
        }
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(clean.id)) {
                all.set(i, clean);
                replaced = true;
                break;
            }
        }
        if (!replaced) all.add(0, clean);
        return write(context, all) ? clean : null;
    }

    /** 删除指定 id 的预设；不存在或写入失败返回 false。 */
    public static boolean delete(Context context, String id) {
        if (context == null || id == null || id.trim().isEmpty()) return false;
        List<Preset> all = list(context);
        boolean removed = false;
        for (int i = all.size() - 1; i >= 0; i--) {
            if (id.equals(all.get(i).id)) {
                all.remove(i);
                removed = true;
            }
        }
        if (!removed) return false;
        return write(context, all);
    }

    /** 从开始前确认框的 Spec + 当前环境声构造预设（不写盘）。 */
    public static Preset fromSpec(StartConfirmDialog.Spec spec, String name, int ambientSoundId) {
        StartConfirmDialog.Spec s = spec == null ? new StartConfirmDialog.Spec() : spec;
        Preset p = new Preset();
        p.name = sanitizeName(name);
        p.title = s.title == null ? "" : s.title.trim();
        p.categoryId = Math.max(0L, s.categoryId);
        p.timeType = normalizeType(s.timeType);
        p.lock = s.lock;
        p.deep = s.lock && s.deep;
        p.whitelist = s.whitelist == null ? "" : s.whitelist;
        p.ambientSoundId = validSound(ambientSoundId) ? ambientSoundId : -1;
        p.createdAt = System.currentTimeMillis();
        if (Util.TIME_COUNTDOWN.equals(p.timeType)) {
            p.minutes = clamp(s.minutes, 1, MAX_MINUTES);
            p.startMin = 0;
            p.endMin = p.minutes;
        } else if (Util.TIME_RANGE.equals(p.timeType)) {
            if (validRange(s.startMin, s.endMin)) {
                p.startMin = s.startMin;
                p.endMin = s.endMin;
                p.minutes = p.endMin - p.startMin;
            } else {
                p.timeType = Util.TIME_STOPWATCH;
                p.minutes = 0;
                p.startMin = 0;
                p.endMin = 0;
            }
        } else {
            p.minutes = 0;
            p.startMin = 0;
            p.endMin = 0;
        }
        return p;
    }

    /** 把预设转为开始前确认框使用的 Spec（字段已容错，不会带入非法时长）。 */
    public static StartConfirmDialog.Spec toSpec(Preset p) {
        StartConfirmDialog.Spec s = new StartConfirmDialog.Spec();
        if (p == null) return s;
        s.title = p.title == null ? "" : p.title;
        s.categoryId = Math.max(0L, p.categoryId);
        s.timeType = normalizeType(p.timeType);
        s.lock = p.lock;
        s.deep = p.lock && p.deep;
        s.whitelist = p.whitelist == null ? "" : p.whitelist;
        s.ambientSoundId = validSound(p.ambientSoundId) ? p.ambientSoundId : -1;
        if (Util.TIME_COUNTDOWN.equals(s.timeType)) {
            s.minutes = clamp(p.minutes, 1, MAX_MINUTES);
            s.startMin = 0;
            s.endMin = s.minutes;
        } else if (Util.TIME_RANGE.equals(s.timeType)) {
            if (validRange(p.startMin, p.endMin)) {
                s.startMin = p.startMin;
                s.endMin = p.endMin;
                s.minutes = s.endMin - s.startMin;
            } else {
                s.timeType = Util.TIME_STOPWATCH;
                s.minutes = 0;
                s.startMin = 0;
                s.endMin = 0;
            }
        } else {
            s.minutes = 0;
            s.startMin = 0;
            s.endMin = 0;
        }
        return s;
    }

    // ------------------------------------------------------------------ ambient sound

    /**
     * 在专注开始成功后应用 Spec 记录的环境声。
     * 没有环境声（id &lt; 0）时什么都不做；播放失败只提示，不阻止专注开始。
     */
    public static boolean applySound(Context context, StartConfirmDialog.Spec spec) {
        return spec != null && applySound(context, spec.ambientSoundId);
    }

    /** 播放指定环境声；id 非法直接忽略，失败提示。返回是否成功开始播放。 */
    public static boolean applySound(Context context, int soundId) {
        if (context == null || !validSound(soundId)) return false;
        try {
            Context app = context.getApplicationContext();
            boolean ok = SoundManager.get().play(app == null ? context : app, soundId);
            if (!ok) toastSoundFailed(context);
            return ok;
        } catch (Throwable t) {
            toastSoundFailed(context);
            return false;
        }
    }

    private static void toastSoundFailed(Context context) {
        try {
            Context c = context.getApplicationContext();
            Toast.makeText(c == null ? context : c,
                    Lang.t("环境声播放失败，已继续专注。"), Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ intents

    /** 从预设开始：打开统一的开始前确认（仍会检查锁机权限与已有专注）。 */
    public static Intent quickStartIntent(Context context, String presetId) {
        Intent i = new Intent(context, WidgetQuickStartActivity.class);
        i.putExtra(EXTRA_PRESET_ID, presetId);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return i;
    }

    // ------------------------------------------------------------------ display helpers

    public static String modeText(Preset p) {
        if (p == null) return Lang.t("正计时");
        String type = normalizeType(p.timeType);
        if (Util.TIME_COUNTDOWN.equals(type)) {
            return Lang.t("倒计时") + " · " + clamp(p.minutes, 1, MAX_MINUTES)
                    + " " + Lang.t("分钟");
        }
        if (Util.TIME_RANGE.equals(type)) {
            if (!validRange(p.startMin, p.endMin)) return Lang.t("正计时");
            return Lang.t("时间段") + " · " + Util.formatTime(p.startMin)
                    + " - " + Util.formatTime(p.endMin);
        }
        return Lang.t("正计时");
    }

    public static String lockLabel(Preset p) {
        if (p == null || !p.lock) return Lang.t("不锁机");
        return p.deep ? Lang.t("深度锁") : Lang.t("白名单锁机");
    }

    public static String whitelistLabel(Preset p) {
        int count = p == null ? 0 : Util.csvToList(p.whitelist).size();
        if (count <= 0) return Lang.t("白名单：无");
        return Lang.t("白名单：") + count + Lang.t(" 个应用");
    }

    public static String ambientLabel(Preset p) {
        int id = p == null ? -1 : p.ambientSoundId;
        if (!validSound(id)) return Lang.t("环境声：无");
        return Lang.t("环境声：") + SoundManager.label(id);
    }

    /** “使用预设”列表里的一行（两行文本：名称 + 模式/锁机/分类）。 */
    public static String pickLabel(Preset p, String categoryName) {
        if (p == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append(p.name);
        sb.append('\n');
        sb.append(modeText(p)).append(" · ").append(lockLabel(p));
        if (categoryName != null && !categoryName.isEmpty()) {
            sb.append(" · ").append(categoryName);
        }
        if (validSound(p.ambientSoundId)) {
            sb.append(" · ").append(SoundManager.label(p.ambientSoundId));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ JSON

    private static JSONObject toJson(Preset p) throws Exception {
        JSONObject o = new JSONObject();
        o.put("id", p.id == null ? "" : p.id);
        o.put("name", p.name == null ? "" : p.name);
        o.put("title", p.title == null ? "" : p.title);
        o.put("categoryId", Math.max(0L, p.categoryId));
        o.put("timeType", normalizeType(p.timeType));
        o.put("minutes", p.minutes);
        o.put("startMin", p.startMin);
        o.put("endMin", p.endMin);
        o.put("lock", p.lock);
        o.put("deep", p.lock && p.deep);
        o.put("whitelist", p.whitelist == null ? "" : p.whitelist);
        o.put("ambientSoundId", validSound(p.ambientSoundId) ? p.ambientSoundId : -1);
        o.put("createdAt", p.createdAt);
        return o;
    }

    private static Preset fromJson(JSONObject o) {
        String id = optText(o, "id", "");
        if (id.isEmpty()) return null;
        Preset p = new Preset();
        p.id = id;
        p.title = optText(o, "title", "");
        p.name = optText(o, "name", "");
        if (p.name.isEmpty()) p.name = p.title.isEmpty() ? Lang.t("未命名预设") : p.title;
        if (p.name.length() > MAX_NAME_LENGTH) p.name = p.name.substring(0, MAX_NAME_LENGTH);
        p.categoryId = Math.max(0L, o.optLong("categoryId", 0L));
        p.timeType = normalizeType(o.optString("timeType", Util.TIME_STOPWATCH));
        int storedMinutes = o.optInt("minutes", 25);
        int storedStart = o.optInt("startMin", -1);
        int storedEnd = o.optInt("endMin", -1);
        if (Util.TIME_COUNTDOWN.equals(p.timeType)) {
            p.minutes = clamp(storedMinutes, 1, MAX_MINUTES);
            p.startMin = 0;
            p.endMin = p.minutes;
        } else if (Util.TIME_RANGE.equals(p.timeType)) {
            if (validRange(storedStart, storedEnd)) {
                p.startMin = storedStart;
                p.endMin = storedEnd;
                p.minutes = p.endMin - p.startMin;
            } else {
                // 坏时间段回退为正计时，避免打开时出现“结束早于开始”的配置。
                p.timeType = Util.TIME_STOPWATCH;
                p.minutes = 0;
                p.startMin = 0;
                p.endMin = 0;
            }
        } else {
            p.minutes = 0;
            p.startMin = 0;
            p.endMin = 0;
        }
        p.lock = o.optBoolean("lock", false);
        p.deep = p.lock && o.optBoolean("deep", false);
        p.whitelist = optText(o, "whitelist", "");
        int sound = o.optInt("ambientSoundId", -1);
        p.ambientSoundId = validSound(sound) ? sound : -1;
        p.createdAt = Math.max(0L, o.optLong("createdAt", 0L));
        return p;
    }

    private static String optText(JSONObject o, String key, String fallback) {
        try {
            Object v = o.opt(key);
            if (v == null || v == JSONObject.NULL) return fallback;
            return String.valueOf(v).trim();
        } catch (Exception e) {
            return fallback;
        }
    }

    private static boolean write(Context context, List<Preset> all) {
        try {
            JSONArray array = new JSONArray();
            for (Preset p : all) {
                try {
                    array.put(toJson(p));
                } catch (Exception ignored) {
                }
            }
            return prefs(context).edit().putString(KEY_PRESETS, array.toString()).commit();
        } catch (Exception e) {
            return false;
        }
    }

    private static SharedPreferences prefs(Context context) {
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        return app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ small helpers

    private static Preset copy(Preset src) {
        Preset p = new Preset();
        p.id = src.id == null ? "" : src.id.trim();
        p.name = src.name == null ? "" : src.name.trim();
        p.title = src.title == null ? "" : src.title.trim();
        p.categoryId = src.categoryId;
        p.timeType = src.timeType;
        p.minutes = src.minutes;
        p.startMin = src.startMin;
        p.endMin = src.endMin;
        p.lock = src.lock;
        p.deep = src.deep;
        p.whitelist = src.whitelist == null ? "" : src.whitelist;
        p.ambientSoundId = src.ambientSoundId;
        p.createdAt = src.createdAt;
        return p;
    }

    private static String newId(List<Preset> existing) {
        String id;
        int guard = 0;
        do {
            id = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            guard++;
        } while (guard < 20 && containsId(existing, id));
        return id;
    }

    private static boolean containsId(List<Preset> list, String id) {
        for (Preset p : list) {
            if (id.equals(p.id)) return true;
        }
        return false;
    }

    private static String sanitizeName(String name) {
        String value = name == null ? "" : name.trim();
        if (value.length() > MAX_NAME_LENGTH) value = value.substring(0, MAX_NAME_LENGTH);
        return value;
    }

    private static String normalizeType(String type) {
        if (Util.TIME_STOPWATCH.equals(type) || Util.isCountdown(type)
                || Util.TIME_RANGE.equals(type)) return type;
        return Util.TIME_STOPWATCH;
    }

    private static boolean validRange(int startMin, int endMin) {
        return startMin >= 0 && startMin < 1439 && endMin > startMin && endMin <= 1439;
    }

    public static boolean validSound(int id) {
        return id >= 0 && id < SoundManager.count();
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }
}
