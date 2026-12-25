package com.shoujie.app;

import android.content.Context;

import java.util.List;

/**
 * 从开始前确认的 Spec 启动一次专注（临时切换任务、番茄钟下一轮等入口复用）。
 * 启动规则与主页/组件入口一致：仍走锁机权限检查、已有专注检查与番茄钟待启动配置。
 */
public final class FocusStarter {
    private FocusStarter() {
    }

    public static final int RESULT_FAILED = 0;
    public static final int RESULT_STARTED = 1;
    /** 时间段计划的开始时间还没到，只加入今日，到点再询问是否开始。 */
    public static final int RESULT_SCHEDULED = 2;

    public static int start(Context c, StartConfirmDialog.Spec spec) {
        if (c == null || spec == null) return RESULT_FAILED;
        Db db = Db.get(c);
        if (db.activeSession() != null) return RESULT_FAILED;
        long categoryId = spec.categoryId;
        if (categoryId <= 0L) {
            List<Db.Category> cats = db.categories();
            if (cats.isEmpty()) return RESULT_FAILED;
            categoryId = cats.get(0).id;
        }
        String title = spec.title == null ? "" : spec.title.trim();
        if (title.isEmpty()) {
            title = Util.TIME_STOPWATCH.equals(spec.timeType) ? Lang.t("正计时")
                    : Util.isCountdown(spec.timeType) ? Lang.t("快速专注")
                    : Lang.t("时间段专注");
        }
        boolean lock = spec.lock;
        boolean deep = lock && spec.deep;
        String mode = !lock ? Util.MODE_LIGHT
                : (deep ? Util.MODE_DEEP : Util.MODE_WHITE);
        String whitelist = spec.whitelist == null ? "" : spec.whitelist;
        boolean started = false;
        boolean scheduled = false;
        if (Util.TIME_STOPWATCH.equals(spec.timeType)) {
            if (!whitelist.isEmpty()) {
                long occId = db.insertOneTime(title, categoryId, Util.today(),
                        0, 0, mode, whitelist, Util.TIME_STOPWATCH);
                Db.Occurrence o = occId > 0 ? db.getOccurrence(occId) : null;
                started = o != null && LockManager.startManual(c, o);
            } else {
                started = LockManager.startOpen(c, title, categoryId, lock, deep);
            }
        } else if (Util.isCountdown(spec.timeType)) {
            started = LockManager.startQuick(c, title, categoryId,
                    Math.max(1, spec.minutes), lock, deep, whitelist);
        } else if (Util.TIME_RANGE.equals(spec.timeType)) {
            int start = spec.startMin;
            int end = spec.endMin;
            int now = Util.nowMinutes();
            if (end <= start || end <= now) return RESULT_FAILED;
            boolean immediate = start <= now;
            int actualStart = immediate ? now : start;
            long occId = db.insertOneTime(title, categoryId, Util.today(),
                    actualStart, end, mode, whitelist, Util.TIME_RANGE);
            if (occId <= 0) return RESULT_FAILED;
            if (immediate) {
                Db.Occurrence o = db.getOccurrence(occId);
                started = o != null && LockManager.startManual(c, o);
            } else {
                scheduled = true;
            }
        }
        if (started || scheduled) {
            try {
                WidgetSupport.updateAll(c);
            } catch (Exception ignored) {
            }
        }
        if (started) {
            try {
                FocusPresetStore.applySound(c, spec);
            } catch (Exception ignored) {
            }
            return RESULT_STARTED;
        }
        if (scheduled) return RESULT_SCHEDULED;
        return RESULT_FAILED;
    }
}
