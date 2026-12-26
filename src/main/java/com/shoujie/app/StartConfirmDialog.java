package com.shoujie.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 所有手动开始入口共用的“开始前确认”：修改仅用于这一次专注。 */
public final class StartConfirmDialog {
    private StartConfirmDialog() {
    }

    public static final class Spec {
        public String title = "";
        public long categoryId;
        public String timeType = Util.TIME_STOPWATCH;
        public int minutes = 25;
        public int startMin = -1;
        public int endMin = -1;
        public boolean lock;
        public boolean deep;
        public String whitelist = "";
        /** 预设带出的环境声；-1 表示不指定（保持现有播放状态）。 */
        public int ambientSoundId = -1;
        /** 番茄钟：开启后本次固定为倒计时模式，专注/短休/长休时长可调。 */
        public boolean pomodoro;
        public int pomodoroFocusMin = 25;
        public int pomodoroShortMin = 5;
        public int pomodoroLongMin = 15;
        /** 已完成轮数（0=新一轮的第一轮；从“休息结束”继续时带入）。 */
        public int pomodoroRound;

        public Spec copy() {
            Spec s = new Spec();
            s.title = title;
            s.categoryId = categoryId;
            s.timeType = timeType;
            s.minutes = minutes;
            s.startMin = startMin;
            s.endMin = endMin;
            s.lock = lock;
            s.deep = deep;
            s.whitelist = whitelist == null ? "" : whitelist;
            s.ambientSoundId = ambientSoundId;
            s.pomodoro = pomodoro;
            s.pomodoroFocusMin = pomodoroFocusMin;
            s.pomodoroShortMin = pomodoroShortMin;
            s.pomodoroLongMin = pomodoroLongMin;
            s.pomodoroRound = pomodoroRound;
            return s;
        }

        public static Spec fromOccurrence(Db.Occurrence o) {
            Spec s = new Spec();
            if (o == null) return s;
            s.title = o.title == null ? "" : o.title;
            s.categoryId = o.categoryId;
            s.timeType = o.timeType == null || o.timeType.isEmpty()
                    ? Util.TIME_RANGE : o.timeType;
            s.lock = Util.isLockMode(o.lockMode);
            s.deep = Util.MODE_DEEP.equals(o.lockMode);
            s.whitelist = o.whitelist == null ? "" : o.whitelist;
            if (Util.isCountdown(s.timeType)) {
                s.minutes = Math.max(1, o.endMin - o.startMin);
            } else if (Util.TIME_RANGE.equals(s.timeType)) {
                s.startMin = o.startMin;
                s.endMin = o.endMin;
            }
            return s;
        }
    }

    public interface OnConfirm {
        void onConfirm(Spec spec);
    }

    public static void show(final Activity activity, Spec initial, final OnConfirm onConfirm) {
        show(activity, initial, onConfirm, null);
    }

    public static void show(final Activity activity, Spec initial, final OnConfirm onConfirm,
                            final Runnable onCancel) {
        // 每次打开确认框都丢弃上次未消费的番茄钟待启动配置，避免影响无关的开始操作。
        PomodoroManager.clearPending();
        final Spec base = initial == null ? new Spec() : initial.copy();
        final Skin.Palette p = AppDialog.paletteFor(activity);
        final String[] timeType = {normalizeType(base.timeType)};
        final int[] minutes = {base.minutes > 0 ? base.minutes : 25};
        final boolean[] pomodoro = {base.pomodoro};
        final int[] pomoFocus = {safeMinutes(base.pomodoroFocusMin, 25)};
        final int[] pomoShort = {safeMinutes(base.pomodoroShortMin, 5)};
        final int[] pomoLong = {safeMinutes(base.pomodoroLongMin, 15)};
        final int[] pomoRound = {Math.max(0, base.pomodoroRound)};
        final String[] prevType = {timeType[0]};
        final int[] prevMinutes = {minutes[0]};
        if (pomodoro[0]) {
            timeType[0] = Util.TIME_COUNTDOWN;
            minutes[0] = pomoFocus[0];
            prevType[0] = Util.TIME_COUNTDOWN;
            prevMinutes[0] = pomoFocus[0];
        }
        final int[] rangeStart = new int[1];
        final int[] rangeEnd = new int[1];
        initRange(base, rangeStart, rangeEnd);
        final List<Db.Category> cats = Db.get(activity).categories();
        final int[] catIndex = {0};
        if (!cats.isEmpty()) {
            for (int i = 0; i < cats.size(); i++) {
                if (cats.get(i).id == base.categoryId) {
                    catIndex[0] = i;
                    break;
                }
            }
        }
        final List<String> names = new ArrayList<>();
        for (Db.Category c : cats) names.add(Lang.t(c.name));
        final String[] whitelist = {base.whitelist == null ? "" : base.whitelist};
        final String[] customWhitelist = {LockScenePolicy.stripTag(whitelist[0])};
        final String[] sceneMode = {LockScenePolicy.fromWhitelist(whitelist[0])};
        final int[] ambientSoundId = {base.ambientSoundId};

        final EditText titleInput = AppDialog.input(activity, p, Lang.t("任务名称"));
        titleInput.setText(base.title == null ? "" : base.title);
        titleInput.setSingleLine(true);
        final TextView catField = AppDialog.field(activity, p,
                cats.isEmpty() ? Lang.t("未分类") : names.get(catIndex[0]));
        catField.setOnClickListener(v -> {
            if (cats.isEmpty()) {
                Toast.makeText(activity, Lang.t("还没有分类，可到“我的”里添加。"),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            final String[] labels = names.toArray(new String[0]);
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("选择分类"))
                    .setSingleChoiceItems(labels, catIndex[0], (dialog, which) -> {
                        catIndex[0] = which;
                        catField.setText(labels[which]);
                    })
                    .setNegativeButton(Lang.t("取消"), null)
                    .show();
        });
        final TextView pomodoroDesc = AppDialog.note(activity, p, "");
        final Runnable refreshPomodoroDesc = () -> pomodoroDesc.setText(
                pomodoroDescText(pomoFocus[0], pomoShort[0], pomoLong[0]));
        refreshPomodoroDesc.run();
        final TextView modeField = AppDialog.field(activity, p,
                modeText(pomodoro[0], timeType[0], minutes[0], pomoFocus[0], pomoShort[0],
                        pomoLong[0], rangeStart[0], rangeEnd[0]));
        final Runnable refreshMode = () -> modeField.setText(
                modeText(pomodoro[0], timeType[0], minutes[0], pomoFocus[0], pomoShort[0],
                        pomoLong[0], rangeStart[0], rangeEnd[0]));
        modeField.setOnClickListener(v -> {
            if (pomodoro[0]) {
                showPomodoroSettings(activity, pomoFocus, pomoShort, pomoLong,
                        refreshMode, refreshPomodoroDesc);
                return;
            }
            int current = Util.TIME_STOPWATCH.equals(timeType[0]) ? 0
                    : Util.isCountdown(timeType[0]) ? 1 : 2;
            String[] modes = {Lang.t("正计时"), Lang.t("倒计时"), Lang.t("时间段")};
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("模式与时长"))
                    .setSingleChoiceItems(modes, current, (dialog, which) -> {
                        if (which == 0) {
                            timeType[0] = Util.TIME_STOPWATCH;
                            refreshMode.run();
                        } else if (which == 1) {
                            timeType[0] = Util.TIME_COUNTDOWN;
                            refreshMode.run();
                            chooseDuration(activity, minutes, refreshMode);
                        } else {
                            timeType[0] = Util.TIME_RANGE;
                            refreshMode.run();
                            chooseRange(activity, p, rangeStart, rangeEnd, refreshMode);
                        }
                    })
                    .setNegativeButton(Lang.t("取消"), null)
                    .show();
        });

        final Switch lockSwitch = AppDialog.toggle(activity, p, "");
        lockSwitch.setChecked(base.lock);
        final Switch deepSwitch = AppDialog.toggle(activity, p, "");
        deepSwitch.setChecked(base.lock && base.deep);
        deepSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked && !lockSwitch.isChecked()) lockSwitch.setChecked(true);
        });
        lockSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!isChecked) deepSwitch.setChecked(false);
        });
        final TextView sceneField = AppDialog.field(activity, p,
                LockScenePolicy.label(sceneMode[0]) + " · " + LockScenePolicy.hint(sceneMode[0]));
        sceneField.setOnClickListener(v -> {
            String[] labels = new String[LockScenePolicy.MODES.length];
            int current = 0;
            for (int i = 0; i < labels.length; i++) {
                labels[i] = LockScenePolicy.label(LockScenePolicy.MODES[i]) + " · "
                        + LockScenePolicy.hint(LockScenePolicy.MODES[i]);
                if (LockScenePolicy.MODES[i].equals(sceneMode[0])) current = i;
            }
            new AppDialog.Builder(activity).setTitle(Lang.t("选择锁机场景"))
                    .setSingleChoiceItems(labels, current, (dialog, which) -> {
                        String mode = LockScenePolicy.MODES[which];
                        sceneMode[0] = mode;
                        if (LockScenePolicy.CUSTOM.equals(mode)) {
                            whitelist[0] = customWhitelist[0];
                        } else {
                            whitelist[0] = LockScenePolicy.apply(mode, customWhitelist[0]);
                            lockSwitch.setChecked(true);
                        }
                        sceneField.setText(LockScenePolicy.label(mode) + " · " + LockScenePolicy.hint(mode));
                        dialog.dismiss();
                    }).setNegativeButton(Lang.t("取消"), null).show();
        });

        final Switch pomodoroSwitch = AppDialog.toggle(activity, p, "");
        pomodoroSwitch.setChecked(pomodoro[0]);
        pomodoroSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked == pomodoro[0]) return;
            if (isChecked) {
                prevType[0] = timeType[0];
                prevMinutes[0] = minutes[0] > 0 ? minutes[0] : 25;
                pomodoro[0] = true;
                timeType[0] = Util.TIME_COUNTDOWN;
                minutes[0] = pomoFocus[0];
            } else {
                pomodoro[0] = false;
                timeType[0] = prevType[0];
                minutes[0] = prevMinutes[0] > 0 ? prevMinutes[0] : 25;
            }
            refreshMode.run();
            refreshPomodoroDesc.run();
        });

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(AppDialog.note(activity, p, Lang.t("本次修改只影响这一次专注")));

        // 预设入口：只回填/保存当前对话框的字段，不改变“修改只影响本次”的语义。
        final TextView usePresetBtn = presetAction(activity, p, Lang.t("使用预设"), true);
        final TextView savePresetBtn = presetAction(activity, p, Lang.t("保存为预设"), false);
        LinearLayout presetRow = new LinearLayout(activity);
        presetRow.setOrientation(LinearLayout.HORIZONTAL);
        presetRow.addView(usePresetBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        saveLp.leftMargin = Util.dp(activity, 8);
        presetRow.addView(savePresetBtn, saveLp);
        LinearLayout.LayoutParams presetLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        presetLp.topMargin = Util.dp(activity, 10);
        box.addView(presetRow, presetLp);

        // 只读摘要：让预设回填的白名单与环境声可见（二者在本确认框里不可编辑）。
        final TextView presetInfo = AppDialog.note(activity, p, "");
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        infoLp.topMargin = Util.dp(activity, 6);
        box.addView(presetInfo, infoLp);
        final Runnable refreshPresetInfo = () -> {
            StringBuilder sb = new StringBuilder();
            int wlCount = Util.csvToList(LockScenePolicy.stripTag(whitelist[0])).size();
            if (!LockScenePolicy.CUSTOM.equals(sceneMode[0])) {
                sb.append(Lang.t("锁机场景：")).append(LockScenePolicy.label(sceneMode[0])).append(" · ");
            }
            if (wlCount > 0) {
                sb.append(Lang.t("白名单：")).append(wlCount).append(Lang.t(" 个应用"));
            }
            if (FocusPresetStore.validSound(ambientSoundId[0])) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(Lang.t("环境声：")).append(SoundManager.label(ambientSoundId[0]));
            }
            presetInfo.setText(sb.toString());
            presetInfo.setVisibility(sb.length() == 0 ? View.GONE : View.VISIBLE);
        };
        refreshPresetInfo.run();

        usePresetBtn.setOnClickListener(v -> {
            final List<FocusPresetStore.Preset> presets = FocusPresetStore.list(activity);
            if (presets.isEmpty()) {
                Toast.makeText(activity, Lang.t("还没有保存的预设。可在开始前确认里点“保存为预设”。"),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            final String[] labels = new String[presets.size()];
            for (int i = 0; i < presets.size(); i++) {
                FocusPresetStore.Preset preset = presets.get(i);
                String catName = "";
                for (Db.Category c : cats) {
                    if (c.id == preset.categoryId) {
                        catName = Lang.t(c.name);
                        break;
                    }
                }
                labels[i] = FocusPresetStore.pickLabel(preset, catName);
            }
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("使用预设"))
                    .setItems(labels, (dialog, which) -> {
                        if (which < 0 || which >= presets.size()) return;
                        FocusPresetStore.Preset preset = presets.get(which);
                        StartConfirmDialog.Spec filled = FocusPresetStore.toSpec(preset);
                        titleInput.setText(filled.title == null ? "" : filled.title);
                        pomodoro[0] = false;
                        if (pomodoroSwitch.isChecked()) pomodoroSwitch.setChecked(false);
                        timeType[0] = normalizeType(filled.timeType);
                        minutes[0] = filled.minutes > 0 ? filled.minutes : 25;
                        prevType[0] = timeType[0];
                        prevMinutes[0] = minutes[0];
                        if (Util.TIME_RANGE.equals(timeType[0])) {
                            initRange(filled, rangeStart, rangeEnd);
                        } else {
                            initRange(new Spec(), rangeStart, rangeEnd);
                        }
                        if (!cats.isEmpty()) {
                            int found = 0;
                            for (int i = 0; i < cats.size(); i++) {
                                if (cats.get(i).id == filled.categoryId) {
                                    found = i;
                                    break;
                                }
                            }
                            catIndex[0] = found;
                            catField.setText(names.get(found));
                        }
                        lockSwitch.setChecked(filled.lock);
                        deepSwitch.setChecked(filled.lock && filled.deep);
                        whitelist[0] = filled.whitelist == null ? "" : filled.whitelist;
                        customWhitelist[0] = LockScenePolicy.stripTag(whitelist[0]);
                        sceneMode[0] = LockScenePolicy.fromWhitelist(whitelist[0]);
                        sceneField.setText(LockScenePolicy.label(sceneMode[0]) + " · "
                                + LockScenePolicy.hint(sceneMode[0]));
                        ambientSoundId[0] = filled.ambientSoundId;
                        refreshMode.run();
                        refreshPomodoroDesc.run();
                        refreshPresetInfo.run();
                        String msg = Lang.t("已使用预设：") + preset.name;
                        if (FocusPresetStore.validSound(filled.ambientSoundId)) {
                            msg += Lang.t(" · 环境声：") + SoundManager.label(filled.ambientSoundId);
                        }
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton(Lang.t("取消"), null)
                    .show();
        });

        savePresetBtn.setOnClickListener(v -> {
            final EditText nameInput = AppDialog.input(activity, p, Lang.t("预设名称"));
            nameInput.setSingleLine(true);
            nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(30)});
            String suggested = titleInput.getText().toString().trim();
            if (suggested.isEmpty()) suggested = defaultTitle(timeType[0]);
            if (suggested.length() > 30) suggested = suggested.substring(0, 30);
            nameInput.setText(suggested);
            nameInput.setSelectAllOnFocus(true);
            // 用嵌套弹窗保存名称；主确认框不关闭，当前编辑状态保留。
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("保存为预设"))
                    .setMessage(Lang.t("保存当前任务、模式与时长、锁机设置、白名单和当前环境声，下次可直接使用。"))
                    .setView(nameInput)
                    .setPositiveButton(Lang.t("保存"), (dialog, which) -> {
                        String name = nameInput.getText().toString().trim();
                        if (name.isEmpty()) {
                            Toast.makeText(activity, Lang.t("请输入预设名称。"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (Util.TIME_RANGE.equals(timeType[0])
                                && rangeEnd[0] <= rangeStart[0]) {
                            Toast.makeText(activity, Lang.t("结束时间要晚于开始时间。"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        Spec current = collect(titleInput, cats, catIndex, timeType, minutes,
                                rangeStart, rangeEnd, lockSwitch, deepSwitch, whitelist,
                                ambientSoundId, pomodoro, pomoFocus, pomoShort, pomoLong,
                                pomoRound);
                        int soundId = -1;
                        try {
                            SoundManager manager = SoundManager.get();
                            if (manager.isPlaying()
                                    && FocusPresetStore.validSound(manager.currentId())) {
                                soundId = manager.currentId();
                            }
                        } catch (Exception ignored) {
                        }
                        FocusPresetStore.Preset preset =
                                FocusPresetStore.fromSpec(current, name, soundId);
                        FocusPresetStore.Preset saved = FocusPresetStore.save(activity, preset);
                        if (saved == null) {
                            Toast.makeText(activity, Lang.t("保存失败，请重试。"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String msg = Lang.t("已保存预设：") + saved.name;
                        if (FocusPresetStore.validSound(saved.ambientSoundId)) {
                            msg += Lang.t(" · 环境声：") + SoundManager.label(saved.ambientSoundId);
                        }
                        Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    }, false)
                    .setNegativeButton(Lang.t("取消"), null)
                    .show();
        });

        TextView titleLabel = AppDialog.label(activity, p, Lang.t("任务名称"));
        LinearLayout.LayoutParams tllp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tllp.topMargin = Util.dp(activity, 12);
        box.addView(titleLabel, tllp);
        box.addView(titleInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Util.dp(activity, 10);
        box.addView(AppDialog.label(activity, p, Lang.t("分类")), clp);
        box.addView(catField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Util.dp(activity, 10);
        box.addView(AppDialog.label(activity, p, Lang.t("模式与时长")), mlp);
        box.addView(modeField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams pomoLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pomoLp.topMargin = Util.dp(activity, 10);
        box.addView(buildSwitchRow(activity, p, Lang.t("番茄钟"), pomodoroDesc,
                pomodoroSwitch), pomoLp);
        LinearLayout.LayoutParams lockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lockLp.topMargin = Util.dp(activity, 12);
        box.addView(buildSwitchRow(activity, p, Lang.t("锁机"),
                Lang.t("开启后离开守界会被拦截"), lockSwitch), lockLp);
        LinearLayout.LayoutParams sceneLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sceneLp.topMargin = Util.dp(activity, 8);
        box.addView(AppDialog.label(activity, p, Lang.t("锁机场景")), sceneLp);
        box.addView(sceneField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams deepLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        deepLp.topMargin = Util.dp(activity, 8);
        box.addView(buildSwitchRow(activity, p, Lang.t("深度锁"),
                Lang.t("不可暂停，暂离不适用"), deepSwitch), deepLp);
        String sheepLine = Growth.preStartLine(activity, titleInput.getText().toString());
        if (sheepLine != null && !sheepLine.isEmpty()) {
            SheepVoiceView sheepNote = new SheepVoiceView(activity);
            sheepNote.setPalette(p);
            sheepNote.setText(sheepLine);
            LinearLayout.LayoutParams sheepLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sheepLp.topMargin = Util.dp(activity, 14);
            box.addView(sheepNote, sheepLp);
        }
        TextView note = AppDialog.note(activity, p,
                Lang.t("修改不会覆盖原计划或主页默认设置；其他手动开始入口也会先弹出此确认。"));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Util.dp(activity, 10);
        box.addView(note, nlp);

        AppDialog dialog = new AppDialog.Builder(activity)
                .setTitle(Lang.t("开始前确认"))
                .setView(box)
                .setPositiveButton(Lang.t("开始"), (d, which) -> {
                    if (Util.TIME_RANGE.equals(timeType[0]) && rangeEnd[0] <= rangeStart[0]) {
                        Toast.makeText(activity, Lang.t("结束时间要晚于开始时间。"),
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Spec out = collect(titleInput, cats, catIndex, timeType, minutes,
                            rangeStart, rangeEnd, lockSwitch, deepSwitch, whitelist,
                            ambientSoundId, pomodoro, pomoFocus, pomoShort, pomoLong, pomoRound);
                    if (out.pomodoro) {
                        PomodoroManager.stagePending(out.pomodoroFocusMin,
                                out.pomodoroShortMin, out.pomodoroLongMin,
                                out.pomodoroRound);
                    } else {
                        PomodoroManager.clearPending();
                    }
                    d.dismiss();
                    if (onConfirm != null) onConfirm.onConfirm(out);
                }, false)
                .setNegativeButton(Lang.t("取消"), (d, which) -> {
                    if (onCancel != null) onCancel.run();
                })
                .show();
        if (onCancel != null) {
            dialog.setOnCancelListener(d -> onCancel.run());
        }
    }

    /** If lock permission is missing, offer to start without locking or go enable it. */
    public static void withLockPermission(final Activity activity, final Spec spec,
                                          final Runnable onStart, final Runnable onEnable) {
        withLockPermission(activity, spec, onStart, onEnable, null);
    }

    public static void withLockPermission(final Activity activity, final Spec spec,
                                          final Runnable onStart, final Runnable onEnable,
                                          final Runnable onCancel) {
        if (!spec.lock || LockManager.canLock(activity)) {
            onStart.run();
            return;
        }
        AppDialog permissionDialog = new AppDialog.Builder(activity)
                .setTitle(Lang.t("锁机权限未开启"))
                .setMessage(Lang.t("锁机需要开启无障碍服务；悬浮窗权限可选，建议授权。\n也可以先开始不锁机的计时。"))
                .setPositiveButton(Lang.t("不锁机开始"), (dialog, which) -> {
                    spec.lock = false;
                    spec.deep = false;
                    onStart.run();
                })
                .setNegativeButton(Lang.t("去开启"), (dialog, which) -> {
                    PomodoroManager.clearPending();
                    if (onEnable != null) onEnable.run();
                })
                .setNeutralButton(Lang.t("取消"), (dialog, which) -> {
                    PomodoroManager.clearPending();
                    if (onCancel != null) onCancel.run();
                })
                .show();
        permissionDialog.setOnCancelListener(d -> {
            PomodoroManager.clearPending();
            if (onCancel != null) onCancel.run();
        });
    }

    /** Confirm and start one existing occurrence, applying edits to that occurrence only. */
    public static void showForOccurrence(final Activity activity, final Db.Occurrence o,
                                         final Runnable onStarted, final Runnable onEnable) {
        if (o == null) return;
        show(activity, Spec.fromOccurrence(o), result ->
                withLockPermission(activity, result, () -> {
                    Db db = Db.get(activity);
                    if (db.activeSession() != null) {
                        Toast.makeText(activity,
                                Lang.t("现在不能开始，请检查已有专注或计划时间段。"),
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String mode = !result.lock ? Util.MODE_LIGHT
                            : (result.deep ? Util.MODE_DEEP : Util.MODE_WHITE);
                    db.updateOccurrenceForStart(o.id, result.title, result.categoryId,
                            result.startMin, result.endMin, mode, result.whitelist,
                            result.timeType);
                    Db.Occurrence updated = db.getOccurrence(o.id);
                    if (updated != null && LockManager.startManual(activity, updated)) {
                        LockManager.cancelPromptNotification(activity, o.id);
                        FocusPresetStore.applySound(activity, result);
                        if (onStarted != null) onStarted.run();
                    } else {
                        Toast.makeText(activity,
                                Lang.t("现在不能开始，请检查已有专注或计划时间段。"),
                                Toast.LENGTH_SHORT).show();
                    }
                }, onEnable));
    }

    /** 从当前对话框字段收集 Spec；确认开始与保存预设共用，避免两处口径不一致。 */
    private static Spec collect(EditText titleInput, List<Db.Category> cats, int[] catIndex,
                                String[] timeType, int[] minutes, int[] rangeStart, int[] rangeEnd,
                                Switch lockSwitch, Switch deepSwitch, String[] whitelist,
                                int[] ambientSoundId, boolean[] pomodoro, int[] pomoFocus,
                                int[] pomoShort, int[] pomoLong, int[] pomoRound) {
        Spec out = new Spec();
        out.title = titleInput.getText().toString().trim();
        if (out.title.isEmpty()) out.title = defaultTitle(timeType[0]);
        out.categoryId = cats.isEmpty() ? 0 : cats.get(catIndex[0]).id;
        out.timeType = timeType[0];
        out.whitelist = whitelist[0] == null ? "" : whitelist[0];
        out.lock = lockSwitch.isChecked();
        out.deep = out.lock && deepSwitch.isChecked();
        out.ambientSoundId = ambientSoundId[0];
        out.pomodoro = pomodoro[0];
        out.pomodoroFocusMin = pomoFocus[0];
        out.pomodoroShortMin = pomoShort[0];
        out.pomodoroLongMin = pomoLong[0];
        out.pomodoroRound = pomodoro[0] ? pomoRound[0] : 0;
        if (out.pomodoro) {
            out.timeType = Util.TIME_COUNTDOWN;
            out.minutes = pomoFocus[0];
            out.startMin = 0;
            out.endMin = out.minutes;
        } else if (Util.TIME_COUNTDOWN.equals(out.timeType)) {
            out.minutes = Math.max(1, minutes[0]);
            out.startMin = 0;
            out.endMin = out.minutes;
        } else if (Util.TIME_RANGE.equals(out.timeType)) {
            out.startMin = rangeStart[0];
            out.endMin = rangeEnd[0];
            out.minutes = Math.max(1, out.endMin - out.startMin);
        } else {
            out.minutes = 0;
            out.startMin = 0;
            out.endMin = 0;
        }
        return out;
    }

    private static TextView presetAction(Activity activity, Skin.Palette p, String text,
                                         boolean primary) {
        TextView b = new TextView(activity);
        b.setText(text);
        b.setTextSize(13f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(Util.dp(activity, 40));
        b.setPadding(Util.dp(activity, 8), Util.dp(activity, 8),
                Util.dp(activity, 8), Util.dp(activity, 8));
        b.setTextColor(primary ? p.accentText : p.ink);
        b.setBackground(Ui.roundRect(primary ? p.accentSoft : AppDialog.fieldFill(p),
                Util.dp(activity, 16),
                primary ? p.cardBorder : AppDialog.fieldBorder(p), Util.dp(activity, 1)));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private static LinearLayout buildSwitchRow(Activity activity, Skin.Palette p,
                                               String title, String desc, Switch sw) {
        return buildSwitchRow(activity, p, title, AppDialog.note(activity, p, desc), sw);
    }

    private static LinearLayout buildSwitchRow(Activity activity, Skin.Palette p,
                                               String title, TextView descView, Switch sw) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text = new LinearLayout(activity);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = new TextView(activity);
        titleView.setText(title);
        titleView.setTextColor(p.ink);
        titleView.setTextSize(14f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(titleView);
        text.addView(descView);
        row.addView(text, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private static void chooseDuration(final Activity activity, final int[] minutes,
                                       final Runnable refresh) {
        final int[] values = {5, 10, 15, 25, 45, 60, 90, 120};
        String[] items = new String[values.length + 1];
        int checked = values.length;
        for (int i = 0; i < values.length; i++) {
            items[i] = values[i] + Lang.t(" 分钟");
            if (minutes[0] == values[i]) checked = i;
        }
        items[values.length] = Lang.t("自定义…");
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("倒计时时长"))
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    if (which < values.length) {
                        minutes[0] = values[which];
                        refresh.run();
                    } else {
                        chooseCustomMinutes(activity, minutes, refresh);
                    }
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private static void chooseCustomMinutes(final Activity activity, final int[] minutes,
                                            final Runnable refresh) {
        final Skin.Palette p = AppDialog.paletteFor(activity);
        final EditText input = AppDialog.input(activity, p, "1–1440");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(minutes[0]));
        input.setSelectAllOnFocus(true);
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("自定义倒计时"))
                .setView(input)
                .setPositiveButton(Lang.t("确定"), (dialog, which) -> {
                    try {
                        int v = Integer.parseInt(input.getText().toString().trim());
                        if (v < 1 || v > 1440) {
                            Toast.makeText(activity, Lang.t("请输入 1–1440 分钟。"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        minutes[0] = v;
                        refresh.run();
                        dialog.dismiss();
                    } catch (Exception e) {
                        Toast.makeText(activity, Lang.t("请输入 1–1440 分钟。"),
                                Toast.LENGTH_SHORT).show();
                    }
                }, false)
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private static void chooseRange(final Activity activity, final Skin.Palette p,
                                    final int[] start, final int[] end, final Runnable refresh) {
        final TextView startField = AppDialog.field(activity, p, Util.formatTime(start[0]));
        final TextView endField = AppDialog.field(activity, p, Util.formatTime(end[0]));
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(AppDialog.label(activity, p, Lang.t("开始时间")));
        box.addView(startField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = Util.dp(activity, 10);
        box.addView(AppDialog.label(activity, p, Lang.t("结束时间")), elp);
        box.addView(endField, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        startField.setOnClickListener(v -> DateTimePicker.showTime(activity, start[0], minutes -> {
            start[0] = minutes;
            startField.setText(Util.formatTime(start[0]));
            refresh.run();
        }));
        endField.setOnClickListener(v -> DateTimePicker.showTime(activity, end[0], minutes -> {
            end[0] = minutes;
            endField.setText(Util.formatTime(end[0]));
            refresh.run();
        }));
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("选择时间段"))
                .setView(box)
                .setPositiveButton(Lang.t("完成"), null)
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    /** 番茄钟三段时间设置：专注/短休/长休，均校验 1–1440 分钟。 */
    private static void showPomodoroSettings(final Activity activity, final int[] focus,
                                             final int[] shortMin, final int[] longMin,
                                             final Runnable refresh, final Runnable refreshDesc) {
        final Skin.Palette p = AppDialog.paletteFor(activity);
        final EditText focusInput = AppDialog.input(activity, p, "25");
        focusInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        focusInput.setText(String.valueOf(focus[0]));
        focusInput.setSelectAllOnFocus(true);
        final EditText shortInput = AppDialog.input(activity, p, "5");
        shortInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        shortInput.setText(String.valueOf(shortMin[0]));
        shortInput.setSelectAllOnFocus(true);
        final EditText longInput = AppDialog.input(activity, p, "15");
        longInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        longInput.setText(String.valueOf(longMin[0]));
        longInput.setSelectAllOnFocus(true);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(AppDialog.label(activity, p, Lang.t("专注时长（分钟）")));
        box.addView(focusInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Util.dp(activity, 10);
        box.addView(AppDialog.label(activity, p, Lang.t("短休时长（分钟）")), slp);
        box.addView(shortInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = Util.dp(activity, 10);
        box.addView(AppDialog.label(activity, p, Lang.t("长休时长（分钟）")), llp);
        box.addView(longInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                nlp.topMargin = Util.dp(activity, 8);
        box.addView(AppDialog.note(activity, p, Lang.t("每 4 轮专注后进入一次长休")), nlp);
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("番茄钟时长"))
                .setView(box)
                .setPositiveButton(Lang.t("确定"), (dialog, which) -> {
                    int f = parseMinutes(focusInput);
                    int s = parseMinutes(shortInput);
                    int l = parseMinutes(longInput);
                    if (f < 1 || s < 1 || l < 1) {
                        Toast.makeText(activity, Lang.t("请输入 1–1440 分钟。"),
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    focus[0] = f;
                    shortMin[0] = s;
                    longMin[0] = l;
                    refresh.run();
                    refreshDesc.run();
                    dialog.dismiss();
                }, false)
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private static int parseMinutes(EditText input) {
        try {
            int v = Integer.parseInt(input.getText().toString().trim());
            if (v < 1 || v > 1440) return -1;
            return v;
        } catch (Exception e) {
            return -1;
        }
    }

    private static void initRange(Spec base, int[] start, int[] end) {
        int[] def = defaultRange();
        start[0] = base.startMin >= 0 ? base.startMin : def[0];
        end[0] = base.endMin > start[0] ? base.endMin : def[1];
        if (end[0] <= start[0]) {
            start[0] = def[0];
            end[0] = def[1];
        }
    }

    private static int[] defaultRange() {
        int now = Util.nowMinutes();
        int start = Math.min(now, 23 * 60 + 15);
        int end = Math.min(start + 45, 23 * 60 + 59);
        if (end <= start) {
            start = 22 * 60;
            end = 23 * 60;
        }
        return new int[]{start, end};
    }

    private static String normalizeType(String type) {
        if (Util.TIME_STOPWATCH.equals(type) || Util.isCountdown(type)
                || Util.TIME_RANGE.equals(type)) return type;
        return Util.TIME_STOPWATCH;
    }

    private static String defaultTitle(String type) {
        if (Util.TIME_STOPWATCH.equals(type)) return Lang.t("正计时");
        if (Util.isCountdown(type)) return Lang.t("快速专注");
        return Lang.t("时间段专注");
    }

    private static int safeMinutes(int value, int fallback) {
        if (value < 1 || value > 1440) return fallback;
        return value;
    }

    private static String pomodoroDescText(int focus, int shortMin, int longMin) {
        return Lang.t("专注 ") + focus + Lang.t(" 分钟 · 短休 ") + shortMin
                + Lang.t(" 分钟 · 4 轮后长休 ") + longMin + Lang.t(" 分钟");
    }

    private static String modeText(boolean pomodoro, String type, int minutes, int focusMin,
                                   int shortMin, int longMin, int start, int end) {
        if (pomodoro) {
            return Lang.t("番茄钟") + " · " + pomodoroDescText(focusMin, shortMin, longMin);
        }
        if (Util.TIME_STOPWATCH.equals(type)) return Lang.t("正计时");
        if (Util.isCountdown(type)) {
            return Lang.t("倒计时") + " · " + minutes + " " + Lang.t("分钟");
        }
        return Lang.t("时间段") + " · " + Util.formatTime(start) + " - " + Util.formatTime(end);
    }
}
