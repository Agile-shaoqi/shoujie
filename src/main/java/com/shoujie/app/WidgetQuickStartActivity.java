package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import java.util.List;

/** 桌面组件快捷开始：统一经过开始前确认，并支持调整时长/时间段与锁机。 */
public class WidgetQuickStartActivity extends ShoujieActivity {
    private boolean finished;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean open = WidgetSupport.QUICK_OPEN.equals(
                getIntent().getStringExtra(WidgetSupport.EXTRA_QUICK_MODE));
        int minutes = getIntent().getIntExtra(WidgetSupport.EXTRA_QUICK_MINUTES, 25);
        if (!open && minutes <= 0) minutes = 25;
        if (Db.get(this).activeSession() != null) {
            Toast.makeText(this, Lang.t("已有一个专注在进行，请先结束它。"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        String repeatTitle = getIntent().getStringExtra(WidgetSupport.EXTRA_REPEAT_TITLE);
        long repeatCategory = getIntent().getLongExtra(WidgetSupport.EXTRA_REPEAT_CATEGORY, -1L);
        boolean repeat = repeatTitle != null && !repeatTitle.trim().isEmpty();
        String presetId = getIntent().getStringExtra(FocusPresetStore.EXTRA_PRESET_ID);
        FocusPresetStore.Preset preset = null;
        if (presetId != null && !presetId.trim().isEmpty()) {
            preset = FocusPresetStore.find(this, presetId);
            if (preset == null) {
                Toast.makeText(this, Lang.t("这个预设已不存在，可能已被删除。"),
                        Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
        }
        List<Db.Category> cats = Db.get(this).categories();
        StartConfirmDialog.Spec spec;
        if (preset != null) {
            // 从预设开始：完整回填预设内容，仍进入同一个开始前确认与锁机权限检查。
            spec = FocusPresetStore.toSpec(preset);
        } else if (repeat) {
            spec = new StartConfirmDialog.Spec();
            spec.title = repeatTitle.trim();
            boolean categoryOk = false;
            for (Db.Category cat : cats) {
                if (cat.id == repeatCategory) { categoryOk = true; break; }
            }
            spec.categoryId = categoryOk ? repeatCategory
                    : Util.getLastCategoryId(this, cats.isEmpty() ? -1L : cats.get(0).id);
            spec.timeType = open ? Util.TIME_STOPWATCH : Util.TIME_COUNTDOWN;
            spec.minutes = minutes;
            String lockMode = getIntent().getStringExtra(WidgetSupport.EXTRA_REPEAT_LOCK_MODE);
            if (lockMode != null && !lockMode.isEmpty()) {
                spec.lock = !Util.MODE_LIGHT.equals(lockMode);
                spec.deep = Util.MODE_DEEP.equals(lockMode);
            } else {
                spec.lock = Util.isQuickLockEnabled(this);
                spec.deep = spec.lock && Util.isQuickDeepLockEnabled(this);
            }
            String whitelist = getIntent().getStringExtra(WidgetSupport.EXTRA_REPEAT_WHITELIST);
            spec.whitelist = whitelist == null ? "" : whitelist;
        } else {
            long categoryId = Util.getLastCategoryId(this, cats.isEmpty() ? -1L : cats.get(0).id);
            spec = new StartConfirmDialog.Spec();
            spec.title = "";
            spec.categoryId = categoryId;
            spec.timeType = open ? Util.TIME_STOPWATCH : Util.TIME_COUNTDOWN;
            spec.minutes = minutes;
            spec.lock = Util.isQuickLockEnabled(this);
            spec.deep = spec.lock && Util.isQuickDeepLockEnabled(this);
        }
        StartConfirmDialog.show(this, spec, result ->
                StartConfirmDialog.withLockPermission(this, result,
                        () -> startFromSpec(result), this::goEnable, this::finish),
                this::finish);
    }

    private void goEnable() {
        startActivity(WidgetSupport.openTabIntent(this, MainActivity.TAB_ME));
        finish();
    }

    private void startFromSpec(StartConfirmDialog.Spec spec) {
        if (finished) return;
        Db db = Db.get(this);
        if (db.activeSession() != null) {
            Toast.makeText(this, Lang.t("现在已有另一个专注在进行。"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        List<Db.Category> cats = db.categories();
        long categoryId = spec.categoryId;
        if (categoryId <= 0 && !cats.isEmpty()) categoryId = cats.get(0).id;
        if (categoryId <= 0) {
            Toast.makeText(this, Lang.t("请先在“我的”里添加一个分类。"), Toast.LENGTH_SHORT).show();
            finish();
            return;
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
        boolean ok = false;
        boolean startedNow = false;
        String success = "";
        if (Util.TIME_STOPWATCH.equals(spec.timeType)) {
            if (!whitelist.isEmpty()) {
                // startOpen 不接受白名单参数；带白名单的正计时用一次性记录 + startManual，
                // 仍走同样的锁机权限与进行中检查。
                long occId = db.insertOneTime(title, categoryId, Util.today(),
                        0, 0, mode, whitelist, Util.TIME_STOPWATCH);
                if (occId > 0) {
                    Db.Occurrence o = db.getOccurrence(occId);
                    ok = o != null && LockManager.startManual(this, o);
                }
            } else {
                ok = LockManager.startOpen(this, title, categoryId, lock, deep);
            }
            if (ok) {
                startedNow = true;
                success = Lang.t("已开始正计时");
            }
        } else if (Util.isCountdown(spec.timeType)) {
            ok = LockManager.startQuick(this, title, categoryId,
                    Math.max(1, spec.minutes), lock, deep, whitelist);
            if (ok) {
                startedNow = true;
                success = Lang.t("已开始 ") + Util.minutesLabel(Math.max(1, spec.minutes))
                        + Lang.t("倒计时");
            }
        } else if (Util.TIME_RANGE.equals(spec.timeType)) {
            int now = Util.nowMinutes();
            if (spec.endMin <= spec.startMin) {
                Toast.makeText(this, Lang.t("结束时间要晚于开始时间。"), Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            if (spec.endMin <= now) {
                Toast.makeText(this, Lang.t("结束时间已经过去，请重新选择。"), Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            boolean immediate = spec.startMin <= now;
            int actualStart = immediate ? now : spec.startMin;
            long occId = db.insertOneTime(title, categoryId, Util.today(),
                    actualStart, spec.endMin, mode, whitelist, Util.TIME_RANGE);
            if (occId <= 0) {
                Toast.makeText(this, Lang.t("保存失败，请重试。"), Toast.LENGTH_SHORT).show();
                finish();
                return;
            }
            if (immediate) {
                Db.Occurrence o = db.getOccurrence(occId);
                ok = o != null && LockManager.startManual(this, o);
                if (ok) {
                    startedNow = true;
                    success = Lang.t("已开始计时");
                }
            } else {
                Toast.makeText(this, Lang.t("已加入今日，到点会先通知询问是否开始。"),
                        Toast.LENGTH_SHORT).show();
                ok = true;
            }
        }
        if (!ok) {
            Toast.makeText(this, Lang.t("现在不能开始，请稍后再试。"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        if (!success.isEmpty()) {
            Toast.makeText(this, success, Toast.LENGTH_SHORT).show();
        }
        if (startedNow) {
            // 预设带环境声时在这里应用；失败只提示，不影响已经开始的专注。
            // 未立即开始的时间段计划不会提前播放环境声。
            FocusPresetStore.applySound(this, spec);
        }
        WidgetSupport.updateAll(this);
        finished = true;
        finish();
    }
}
