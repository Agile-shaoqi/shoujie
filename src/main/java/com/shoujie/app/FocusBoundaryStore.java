package com.shoujie.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Local persistence for pause habits, app allowances and scheduled focus prompts. */
public final class FocusBoundaryStore {
    private static final String PREFS = "shoujie_focus_boundary";
    private static final String KEY_RULES = "rules";
    private static final String KEY_QUOTAS = "quotas";
    private static final String KEY_PAUSE_ENABLED = "pause_enabled";
    private static final String KEY_PAUSE_SECONDS = "pause_seconds";
    private static final String KEY_PAUSE_PACKAGES = "pause_packages";
    private static final String KEY_PAUSE_QUIET = "pause_quiet";
    private static final String KEY_PAUSE_GRACE = "pause_grace_until";

    public static final class Rule {
        public long id;
        public String title = "";
        public int minuteOfDay = 9 * 60;
        public int durationMin = 25;
        public int daysMask = 127;
        public long categoryId = -1L;
        public boolean enabled = true;
    }

    public static final class Quota {
        public long categoryId;
        public String categoryName = "";
        public int minutesLimit;
        public int opensLimit;
        public String packagesCsv = "";
    }

    private FocusBoundaryStore() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static List<Rule> rules(Context c) {
        List<Rule> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(KEY_RULES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Rule r = new Rule();
                r.id = o.optLong("id", 0L);
                r.title = o.optString("title", "");
                r.minuteOfDay = o.optInt("minute", 9 * 60);
                r.durationMin = o.optInt("duration", 25);
                r.daysMask = o.optInt("days", 127);
                r.categoryId = o.optLong("category", -1L);
                r.enabled = o.optBoolean("enabled", true);
                if (r.id > 0L) out.add(r);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void saveRules(Context c, List<Rule> rules) {
        JSONArray arr = new JSONArray();
        for (Rule r : rules) {
            JSONObject o = new JSONObject();
            try {
                o.put("id", r.id);
                o.put("title", r.title == null ? "" : r.title);
                o.put("minute", r.minuteOfDay);
                o.put("duration", r.durationMin);
                o.put("days", r.daysMask);
                o.put("category", r.categoryId);
                o.put("enabled", r.enabled);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        prefs(c).edit().putString(KEY_RULES, arr.toString()).apply();
    }

    public static List<Quota> quotas(Context c) {
        List<Quota> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString(KEY_QUOTAS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Quota q = new Quota();
                q.categoryId = o.optLong("id", -1L);
                q.categoryName = o.optString("name", "");
                q.minutesLimit = o.optInt("minutes", 0);
                q.opensLimit = o.optInt("opens", 0);
                q.packagesCsv = o.optString("packages", "");
                if (q.categoryId >= 0L) out.add(q);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void saveQuotas(Context c, List<Quota> quotas) {
        JSONArray arr = new JSONArray();
        for (Quota q : quotas) {
            JSONObject o = new JSONObject();
            try {
                o.put("id", q.categoryId);
                o.put("name", q.categoryName == null ? "" : q.categoryName);
                o.put("minutes", q.minutesLimit);
                o.put("opens", q.opensLimit);
                o.put("packages", q.packagesCsv == null ? "" : q.packagesCsv);
                arr.put(o);
            } catch (Exception ignored) {
            }
        }
        prefs(c).edit().putString(KEY_QUOTAS, arr.toString()).apply();
    }

    public static Quota quotaForCategory(Context c, long categoryId) {
        for (Quota q : quotas(c)) {
            if (q.categoryId == categoryId) return q;
        }
        return null;
    }

    public static Quota quotaForPackage(Context c, String pkg) {
        if (pkg == null) return null;
        for (Quota q : quotas(c)) {
            if (FocusBoundaryPolicy.containsPackage(q.packagesCsv, pkg)) return q;
        }
        return null;
    }

    public static boolean pauseEnabled(Context c) {
        return prefs(c).getBoolean(KEY_PAUSE_ENABLED, false);
    }

    public static void setPauseEnabled(Context c, boolean enabled) {
        prefs(c).edit().putBoolean(KEY_PAUSE_ENABLED, enabled).apply();
    }

    public static int pauseSeconds(Context c) {
        return FocusBoundaryPolicy.normalizePauseSeconds(prefs(c).getInt(KEY_PAUSE_SECONDS, 5));
    }

    public static void setPauseSeconds(Context c, int seconds) {
        prefs(c).edit().putInt(KEY_PAUSE_SECONDS,
                FocusBoundaryPolicy.normalizePauseSeconds(seconds)).apply();
    }

    public static String pausePackagesCsv(Context c) {
        return prefs(c).getString(KEY_PAUSE_PACKAGES, "");
    }

    public static void setPausePackagesCsv(Context c, String csv) {
        prefs(c).edit().putString(KEY_PAUSE_PACKAGES, csv == null ? "" : csv).apply();
    }

    public static boolean pauseRespectsQuietHours(Context c) {
        return prefs(c).getBoolean(KEY_PAUSE_QUIET, true);
    }

    public static void setPauseRespectsQuietHours(Context c, boolean respect) {
        prefs(c).edit().putBoolean(KEY_PAUSE_QUIET, respect).apply();
    }

    public static long pauseGraceUntil(Context c) {
        return prefs(c).getLong(KEY_PAUSE_GRACE, 0L);
    }

    public static void grantPauseGrace(Context c, long durationMs) {
        prefs(c).edit().putLong(KEY_PAUSE_GRACE, System.currentTimeMillis() + durationMs).apply();
    }

    private static String usageKey(Context c, long categoryId, String suffix) {
        return "usage_" + Util.today() + "_" + categoryId + "_" + suffix;
    }

    public static long usedMs(Context c, long categoryId) {
        return Math.max(0L, prefs(c).getLong(usageKey(c, categoryId, "ms"), 0L));
    }

    public static void addUsedMs(Context c, long categoryId, long deltaMs) {
        if (deltaMs <= 0L || categoryId < 0L) return;
        String key = usageKey(c, categoryId, "ms");
        prefs(c).edit().putLong(key, Math.max(0L, prefs(c).getLong(key, 0L)) + deltaMs).apply();
    }

    public static int opensToday(Context c, long categoryId) {
        return Math.max(0, prefs(c).getInt(usageKey(c, categoryId, "opens"), 0));
    }

    public static int bumpOpen(Context c, long categoryId) {
        String key = usageKey(c, categoryId, "opens");
        int next = Math.max(0, prefs(c).getInt(key, 0)) + 1;
        prefs(c).edit().putInt(key, next).apply();
        return next;
    }
}
