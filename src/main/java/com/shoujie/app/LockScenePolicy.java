package com.shoujie.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Lightweight scene presets layered on top of the user's existing whitelist. */
public final class LockScenePolicy {
    public static final String STUDY = "STUDY";
    public static final String WORK = "WORK";
    public static final String SLEEP = "SLEEP";
    public static final String WRITING = "WRITING";
    public static final String CUSTOM = "CUSTOM";
    public static final String[] MODES = {CUSTOM, STUDY, WORK, SLEEP, WRITING};
    private static final String TAG = "#scene=";
    private LockScenePolicy() {
    }

    public static String normalize(String mode) {
        if (STUDY.equals(mode) || WORK.equals(mode) || SLEEP.equals(mode)
                || WRITING.equals(mode)) return mode;
        return CUSTOM;
    }

    public static String label(String mode) {
        if (STUDY.equals(mode)) return Lang.t("学习");
        if (WORK.equals(mode)) return Lang.t("工作");
        if (SLEEP.equals(mode)) return Lang.t("睡前");
        if (WRITING.equals(mode)) return Lang.t("写作");
        return Lang.t("自定义");
    }

    public static String hint(String mode) {
        if (SLEEP.equals(mode)) return Lang.t("只留电话和闹钟，别的明天再说。");
        if (STUDY.equals(mode)) return Lang.t("只留电话与词典，专注时不顺手查消息。");
        if (WORK.equals(mode)) return Lang.t("只留电话与日历，沟通集中处理。");
        if (WRITING.equals(mode)) return Lang.t("只留电话与备忘录，把灵感写完。");
        return Lang.t("沿用你自己的白名单。");
    }

    public static String fromWhitelist(String whitelist) {
        if (whitelist == null) return CUSTOM;
        for (String token : whitelist.split(",")) {
            if (token.startsWith(TAG)) return normalize(token.substring(TAG.length()));
        }
        return CUSTOM;
    }

    public static String stripTag(String whitelist) {
        if (whitelist == null || whitelist.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String token : whitelist.split(",")) {
            String t = token.trim();
            if (t.isEmpty() || t.startsWith(TAG)) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(t);
        }
        return sb.toString();
    }

    public static String apply(String mode, String whitelist) {
        String normalized = normalize(mode);
        if (CUSTOM.equals(normalized)) return stripTag(whitelist);
        String base = stripTag(whitelist);
        List<String> allowed = new ArrayList<>(Arrays.asList(base.split(",")));
        allowed.removeIf(String::isEmpty);
        if (SLEEP.equals(normalized)) {
            allowed.removeIf(p -> !isPhoneOrClock(p));
        } else if (allowed.isEmpty()) {
            // Sensible defaults; unknown package names are simply ignored by Android.
            allowed.add("com.android.dialer");
            allowed.add("com.android.contacts");
            if (STUDY.equals(normalized)) allowed.add("com.android.dictionary");
            if (WORK.equals(normalized)) allowed.add("com.android.calendar");
            if (WRITING.equals(normalized)) allowed.add("com.android.notes");
        }
        return TAG + normalized + (allowed.isEmpty() ? "" : ",") + String.join(",", allowed);
    }

    private static boolean isPhoneOrClock(String pkg) {
        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        return p.contains("dialer") || p.contains("phone") || p.contains("contacts")
                || p.contains("clock") || p.contains("deskclock") || p.contains("alarm")
                || p.contains("incallui") || p.contains("telecom");
    }
}
