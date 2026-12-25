package com.shoujie.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

public class AddPlanActivity extends ShoujieActivity {
    private EditText titleInput;
    private Spinner categorySpinner;
    private Spinner repeatSpinner;
    private Spinner timeModeSpinner;
    private RepeatRuleDialog.Spec customRule;
    private boolean suppressRepeatPrompt;
    private boolean repeatUserAction;
    private int lastNonCustomRepeatPos;
    private TextView dateView;
    private TextView startView;
    private TextView endView;
    private TextView timeHint;
    private EditText durationInput;
    private LinearLayout rangeFields;
    private LinearLayout deepOptions;
    private Switch deepLockSwitch;
    private LinearLayout countdownFields;
    private TextView whitelistSummary;
    private LockSlideSwitch lockSwitch;
    private boolean addLockEnabled = true;
    private LinearLayout lockOptions;
    private LinearLayout moreContainer;
    private TextView moreToggle;
    private TextView lockHint;
    private LinearLayout remindSection;
    private TextView remindView;
    private TextView remindLabel;
    private TextView remindHint;
    private final TreeSet<Integer> remindOffsets = new TreeSet<>();
    private TextView headerTitle;
    private TextView dateLabel;
    private TextView repeatLabel;
    private TextView editHint;
    private TextView saveButton;
    private String date;
    private int startMin;
    private int endMin;
    private List<Db.Category> categories = new ArrayList<>();
    private final ArrayList<String> whitelist = new ArrayList<>();

    private boolean editMode;
    private boolean editSeries;
    private long editOccurrenceId = -1L;
    private Db.Occurrence editOccurrence;
    private Db.Template editTemplate;
    private String originalDate;
    private String originalTimeType;
    private int originalStartMin;
    private int originalEndMin;
    private boolean hasStopwatchMode;
    private int initialRepeatPos;
    private long initialCategoryId = -1L;
    private boolean deepPref;
    private boolean moreExpanded;
    private boolean planUiReady;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_plan);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        titleInput = (EditText) findViewById(R.id.add_title);
        categorySpinner = (Spinner) findViewById(R.id.add_category);
        repeatSpinner = (Spinner) findViewById(R.id.add_repeat);
        timeModeSpinner = (Spinner) findViewById(R.id.add_time_mode);
        timeHint = (TextView) findViewById(R.id.add_time_hint);
        durationInput = (EditText) findViewById(R.id.add_duration);
        rangeFields = (LinearLayout) findViewById(R.id.add_range_fields);
        countdownFields = (LinearLayout) findViewById(R.id.add_countdown_fields);
        dateView = (TextView) findViewById(R.id.add_date);
        startView = (TextView) findViewById(R.id.add_start);
        endView = (TextView) findViewById(R.id.add_end);
        whitelistSummary = (TextView) findViewById(R.id.add_whitelist_summary);
        lockSwitch = (LockSlideSwitch) findViewById(R.id.add_lock_switch);
        deepOptions = (LinearLayout) findViewById(R.id.add_deep_options);
        deepLockSwitch = (Switch) findViewById(R.id.add_deep_lock);
        lockOptions = (LinearLayout) findViewById(R.id.add_lock_options);
        moreContainer = (LinearLayout) findViewById(R.id.add_more);
        moreToggle = (TextView) findViewById(R.id.add_more_toggle);
        lockHint = (TextView) findViewById(R.id.add_lock_hint);
        remindSection = (LinearLayout) findViewById(R.id.add_remind_section);
        remindView = (TextView) findViewById(R.id.add_remind);
        remindLabel = (TextView) findViewById(R.id.add_remind_label);
        remindHint = (TextView) findViewById(R.id.add_remind_hint);
        if (remindLabel != null) remindLabel.setText(Lang.t("提前提醒"));
        if (remindHint != null) {
            remindHint.setText(Lang.t("可多选提前提醒；到点仍会询问是否开始，不会自动锁机。"));
        }
        if (remindView != null) {
            remindView.setOnClickListener(v -> openRemindPicker());
        }
        headerTitle = (TextView) findViewById(R.id.add_header_title);
        dateLabel = (TextView) findViewById(R.id.add_date_label);
        repeatLabel = (TextView) findViewById(R.id.add_repeat_label);
        editHint = (TextView) findViewById(R.id.add_edit_hint);
        saveButton = (TextView) findViewById(R.id.add_save);

        date = Util.today();
        int now = Util.nowMinutes();
        startMin = now + 5;
        endMin = startMin + 30;
        if (endMin >= 1440) {
            startMin = 1410;
            endMin = 1435;
        }
        if (startMin >= 1440) startMin = 1410;

        Db db = Db.get(this);
        Intent intent = getIntent();
        long editId = EditSupport.editOccurrenceId(intent);
        if (editId > 0) {
            editOccurrence = db.getOccurrence(editId);
            if (editOccurrence == null
                    || Util.TIME_CHECKIN.equals(editOccurrence.timeType)
                    || Util.STATUS_IN_PROGRESS.equals(editOccurrence.status)) {
                finish();
                return;
            }
            editMode = true;
            editOccurrenceId = editId;
            editSeries = EditSupport.SCOPE_SERIES.equals(EditSupport.scope(intent))
                    && editOccurrence.templateId > 0
                    && db.isTemplateActive(editOccurrence.templateId);
            if (editSeries) {
                editTemplate = db.template(editOccurrence.templateId);
                if (editTemplate == null
                        || Util.TIME_CHECKIN.equals(editTemplate.timeType)) {
                    editSeries = false;
                    editTemplate = null;
                }
            }
            if (editSeries) {
                Db.Template t = editTemplate;
                titleInput.setText(t.title == null ? "" : t.title);
                originalDate = t.startDate;
                date = t.startDate;
                startMin = t.startMin;
                endMin = t.endMin;
                originalStartMin = t.startMin;
                originalEndMin = t.endMin;
                originalTimeType = t.timeType == null ? Util.TIME_RANGE : t.timeType;
                addLockEnabled = !Util.MODE_LIGHT.equals(t.lockMode);
                deepPref = Util.MODE_DEEP.equals(t.lockMode);
                whitelist.addAll(EditSupport.splitCsv(t.whitelist));
                int repeatPos = EditSupport.repeatPosition(t);
                if (repeatPos == 3) customRule = EditSupport.customSpec(t);
                initialRepeatPos = repeatPos;
                lastNonCustomRepeatPos = repeatPos == 3 ? 1 : repeatPos;
                initialCategoryId = t.categoryId;
                for (int m : PlanReminders.parseOffsets(t.remindOffsets)) remindOffsets.add(m);
            } else {
                Db.Occurrence o = editOccurrence;
                titleInput.setText(o.title == null ? "" : o.title);
                originalDate = o.date;
                date = o.date;
                originalStartMin = o.startMin;
                originalEndMin = o.endMin;
                originalTimeType = o.timeType == null ? Util.TIME_RANGE : o.timeType;
                hasStopwatchMode = Util.TIME_STOPWATCH.equals(originalTimeType);
                if (!hasStopwatchMode) {
                    startMin = o.startMin;
                    endMin = o.endMin;
                }
                addLockEnabled = !Util.MODE_LIGHT.equals(o.lockMode);
                deepPref = Util.MODE_DEEP.equals(o.lockMode);
                whitelist.addAll(EditSupport.splitCsv(o.whitelist));
                initialRepeatPos = 0;
                initialCategoryId = o.categoryId;
                for (int m : PlanReminders.parseOffsets(o.remindOffsets)) remindOffsets.add(m);
            }
        }

        if (editMode) {
            headerTitle.setText(Lang.t("编辑计划"));
            saveButton.setText(Lang.t("保存修改"));
            editHint.setVisibility(View.VISIBLE);
            editHint.setText(editSeries
                    ? Lang.t("修改重复规则并同步这条及之后尚未完成的记录；已完成的记录不会改动。")
                    : Lang.t("只修改这一次记录，不影响其它重复记录。"));
            dateLabel.setText(editSeries ? Lang.t("重复开始日期") : Lang.t("这次日期"));
            moreToggle.setText(Lang.t("收起更多设置"));
            moreToggle.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0);
            moreToggle.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.accent)));
            if (!editSeries) {
                repeatLabel.setVisibility(View.GONE);
                repeatSpinner.setVisibility(View.GONE);
            }
        }
        moreExpanded = editMode;
        moreContainer.setVisibility(moreExpanded ? View.VISIBLE : View.GONE);
        moreContainer.setAlpha(moreExpanded ? 1f : 0f);
        if (editMode && !hasStopwatchMode && Util.TIME_COUNTDOWN.equals(originalTimeType)) {
            durationInput.setText(String.valueOf(Math.max(1, endMin - startMin)));
        }

        renderTimes();
        updateDateLabel();

        dateView.setOnClickListener(v -> openDatePicker());
        startView.setOnClickListener(v -> openTimePicker(true));
        endView.setOnClickListener(v -> openTimePicker(false));

        findViewById(R.id.add_back).setOnClickListener(v -> finish());
        findViewById(R.id.add_whitelist_pick).setOnClickListener(v -> pickApps());
        saveButton.setOnClickListener(v -> save());
        moreToggle.setOnClickListener(v -> {
            boolean show = !moreExpanded;
            moreExpanded = show;
            FoldAnim.setExpanded(moreContainer, show, true, 220);
            moreToggle.setText(show ? Lang.t("收起更多设置") : Lang.t("更多设置"));
            moreToggle.setCompoundDrawablesWithIntrinsicBounds(0, 0,
                    show ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_right, 0);
            moreToggle.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.accent)));
        });

        final Skin.Palette lockPalette = Skin.palette(this, Skin.currentTone(this));
        lockSwitch.setPalette(lockPalette);
        lockSwitch.setChecked(addLockEnabled);
        lockSwitch.setOnCheckedChangeListener((view, isChecked) -> {
            addLockEnabled = isChecked;
            updateLockUi();
        });
        if (deepLockSwitch != null) {
            deepLockSwitch.setChecked(deepPref);
            deepLockSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked && !addLockEnabled) {
                    addLockEnabled = true;
                    lockSwitch.setChecked(true);
                }
            });
        }

        categories = db.categories();
        List<String> catNames = new ArrayList<>();
        for (Db.Category c : categories) catNames.add(db.categoryPath(c.id));
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, catNames);
        catAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categorySpinner.setAdapter(catAdapter);
        long targetCategory = initialCategoryId > 0 ? initialCategoryId
                : Util.getLastCategoryId(this, categories.isEmpty() ? -1 : categories.get(0).id);
        for (int i = 0; i < categories.size(); i++) {
            if (categories.get(i).id == targetCategory) {
                categorySpinner.setSelection(i);
                break;
            }
        }
        updateLockUi();

        String[] timeModes = hasStopwatchMode
                ? new String[]{Lang.t("时间段"), Lang.t("倒计时"), Lang.t("正计时")}
                : new String[]{Lang.t("时间段"), Lang.t("倒计时")};
        ArrayAdapter<String> timeModeAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, timeModes);
        timeModeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        timeModeSpinner.setAdapter(timeModeAdapter);
        int initialModePos = hasStopwatchMode ? 2
                : (Util.TIME_COUNTDOWN.equals(originalTimeType) ? 1 : 0);
        timeModeSpinner.setSelection(initialModePos);
        timeModeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateTimeModeUi();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        updateTimeModeUi();

        updateWhitelistSummary();

        suppressRepeatPrompt = true;
        try {
            if (initialRepeatPos >= 0 && initialRepeatPos < repeatSpinner.getAdapter().getCount()) {
                repeatSpinner.setSelection(initialRepeatPos);
            }
        } finally {
            suppressRepeatPrompt = false;
        }
        repeatSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (suppressRepeatPrompt) return;
                if (!repeatUserAction) return;
                repeatUserAction = false;
                if (position == 3) {
                    openCustomRepeatDialog();
                } else {
                    lastNonCustomRepeatPos = position;
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        repeatSpinner.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) repeatUserAction = true;
            return false;
        });
        repeatSpinner.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN) repeatUserAction = true;
            return false;
        });
        planUiReady = true;
    }

    @Override
    protected void onDestroy() {
        FoldAnim.cancel(moreContainer);
        FoldAnim.cancel(lockOptions);
        FoldAnim.cancel(rangeFields);
        FoldAnim.cancel(countdownFields);
        FoldAnim.cancel(remindSection);
        super.onDestroy();
    }

    private void openCustomRepeatDialog() {
        RepeatRuleDialog.show(this,
                customRule == null ? RepeatRuleDialog.Spec.initial() : customRule,
                new RepeatRuleDialog.Listener() {
                    @Override
                    public void onConfirm(RepeatRuleDialog.Spec spec) {
                        customRule = spec;
                        suppressRepeatPrompt = true;
                        try {
                            boolean countdown = timeModeSpinner != null
                                    && timeModeSpinner.getSelectedItemPosition() == 1;
                            setRepeatLabels(countdown);
                            if (repeatSpinner.getSelectedItemPosition() != 3) {
                                repeatSpinner.setSelection(3);
                            }
                        } finally {
                            suppressRepeatPrompt = false;
                        }
                    }

                    @Override
                    public void onCancel() {
                        suppressRepeatPrompt = true;
                        try {
                            repeatSpinner.setSelection(lastNonCustomRepeatPos);
                        } finally {
                            suppressRepeatPrompt = false;
                        }
                    }
                });
    }

    private void updateLockUi() {
        boolean lock = addLockEnabled;
        // These options live inside "more"; fold only when that area is actually on screen.
        FoldAnim.setExpanded(lockOptions, lock,
                planUiReady && moreExpanded, 190);
        deepOptions.setVisibility(View.VISIBLE);
        if (!lock && deepLockSwitch != null) deepLockSwitch.setChecked(false);
        lockHint.setText(lock
                ? Lang.t("开启后，确认开始后，专注期间拦截不在允许名单里的应用。")
                : Lang.t("关闭后不锁机，不拦截应用，仍会记录专注时长。"));
    }

    private void updateTimeModeUi() {
        if (timeModeSpinner == null || rangeFields == null || countdownFields == null) return;
        int pos = timeModeSpinner.getSelectedItemPosition();
        boolean stopwatch = hasStopwatchMode && pos == 2;
        boolean countdown = pos == 1;
        FoldAnim.setExpanded(rangeFields, !countdown && !stopwatch, planUiReady, 190);
        FoldAnim.setExpanded(countdownFields, countdown, planUiReady, 190);
        if (timeHint != null) {
            timeHint.setText(stopwatch
                    ? Lang.t("正计时不设固定时长，开始后一直计时，直到手动结束。")
                    : countdown
                    ? Lang.t("不设开始/结束时间；开始后按倒计时时长专注。重复选“每天（每日固定）”就是每日固定计划。")
                    : Lang.t("时间段到点后会先发通知询问是否开始，不会自动锁机。"));
        }
        if (remindSection != null) {
            // 只有有明确开始时刻的“时间段”计划才支持提前提醒。
            FoldAnim.setExpanded(remindSection, !stopwatch && !countdown,
                    planUiReady && moreExpanded, 190);
            updateRemindSummary();
        }
        setRepeatLabels(countdown);
        updateLockUi();
    }

    private void updateRemindSummary() {
        if (remindView == null) return;
        remindView.setText(PlanReminders.summary(PlanReminders.formatOffsets(remindOffsets)));
    }

    /** 多选提前提醒：常用预设 + 自定义分钟数（1–1440，可多个）。 */
    private void openRemindPicker() {
        final Skin.Palette p = AppDialog.paletteFor(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(AppDialog.note(this, p,
                Lang.t("选择提前多久提醒；可以多选。到点仍会询问是否开始，不会自动锁机。")));

        final int[] presets = PlanReminders.PRESET_OFFSETS;
        final CheckBox[] presetBoxes = new CheckBox[presets.length];
        for (int i = 0; i < presets.length; i++) {
            final int minutes = presets[i];
            CheckBox cb = new CheckBox(this);
            cb.setText(Lang.t("提前 ") + minutes + Lang.t(" 分钟"));
            cb.setTextColor(p.ink);
            cb.setTextSize(14);
            cb.setChecked(remindOffsets.contains(minutes));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Util.dp(this, i == 0 ? 10 : 2);
            box.addView(cb, lp);
            presetBoxes[i] = cb;
        }

        StringBuilder custom = new StringBuilder();
        for (int m : remindOffsets) {
            boolean preset = false;
            for (int v : presets) {
                if (v == m) {
                    preset = true;
                    break;
                }
            }
            if (preset) continue;
            if (custom.length() > 0) custom.append(',');
            custom.append(m);
        }
        TextView customLabel = AppDialog.label(this, p,
                Lang.t("自定义提前分钟（1–1440，多个用逗号分隔）"));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Util.dp(this, 10);
        box.addView(customLabel, clp);
        final EditText customInput = AppDialog.input(this, p,
                Lang.t("例如：20,45"));
        customInput.setSingleLine(true);
        customInput.setText(custom.toString());
        box.addView(customInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AppDialog.Builder(this)
                .setTitle(Lang.t("提前提醒"))
                .setView(box)
                .setPositiveButton(Lang.t("确定"), (dialog, which) -> {
                    TreeSet<Integer> next = new TreeSet<>();
                    for (int i = 0; i < presetBoxes.length; i++) {
                        if (presetBoxes[i].isChecked()) next.add(presets[i]);
                    }
                    String raw = customInput.getText().toString().trim();
                    if (!raw.isEmpty()) {
                        for (String part : raw.split("[,\\s，、;]+")) {
                            if (part.trim().isEmpty()) continue;
                            int v;
                            try {
                                v = Integer.parseInt(part.trim());
                            } catch (Exception e) {
                                toast(Lang.t("自定义提醒分钟请填 1–1440 的整数。"));
                                return;
                            }
                            if (v < PlanReminders.MIN_OFFSET || v > PlanReminders.MAX_OFFSET) {
                                toast(Lang.t("自定义提醒分钟请填 1–1440 的整数。"));
                                return;
                            }
                            next.add(v);
                        }
                    }
                    remindOffsets.clear();
                    remindOffsets.addAll(next);
                    updateRemindSummary();
                    dialog.dismiss();
                }, false)
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void setRepeatLabels(boolean countdown) {
        if (repeatSpinner == null) return;
        int selected = repeatSpinner.getSelectedItemPosition();
        String customLabel = customRule == null ? Lang.t("自定义…")
                : Lang.t("自定义：") + RepeatRuleDialog.summary(customRule);
        String[] labels = countdown
                ? new String[]{Lang.t("不重复"), Lang.t("每天（每日固定）"), Lang.t("工作日"), customLabel}
                : new String[]{Lang.t("不重复"), Lang.t("每天"), Lang.t("工作日"), customLabel};
        repeatUserAction = false;
        suppressRepeatPrompt = true;
        try {
            ArrayAdapter<String> adapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, labels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            repeatSpinner.setAdapter(adapter);
            if (selected >= 0) repeatSpinner.setSelection(Math.min(selected, labels.length - 1));
        } finally {
            suppressRepeatPrompt = false;
        }
    }

    private void renderTimes() {
        startView.setText(Util.formatTime(startMin));
        endView.setText(Util.formatTime(endMin));
        if (dateView != null) updateDateLabel();
    }

    private void updateDateLabel() {
        dateView.setText(Util.dateLabel(date));
    }

    private void openDatePicker() {
        String today = Util.today();
        String minDate = today;
        if (editMode && originalDate != null) {
            minDate = originalDate.compareTo(today) < 0 ? originalDate : today;
        }
        DateTimePicker.showDate(this, date, minDate, picked -> {
            date = picked;
            updateDateLabel();
        });
    }

    private void openTimePicker(boolean isStart) {
        int value = isStart ? startMin : endMin;
        DateTimePicker.showTime(this, value, minutes -> {
            if (isStart) {
                startMin = minutes;
            } else {
                endMin = minutes;
            }
            renderTimes();
        });
    }

    private void pickApps() {
        Intent i = new Intent(this, AppPickerActivity.class);
        i.putStringArrayListExtra("selected", new ArrayList<>(whitelist));
        startActivityForResult(i, 301);
    }

    private void updateWhitelistSummary() {
        if (whitelist.isEmpty()) {
            whitelistSummary.setText(Lang.t("系统基础应用"));
        } else {
            whitelistSummary.setText(Lang.t("系统基础应用 + 已选 ") + whitelist.size() + Lang.t(" 个"));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 301 && resultCode == RESULT_OK && data != null) {
            whitelist.clear();
            ArrayList<String> selected = data.getStringArrayListExtra("selected");
            if (selected != null) whitelist.addAll(selected);
            updateWhitelistSummary();
        }
    }

    private void save() {
        String title = titleInput.getText().toString().trim();
        if (title.isEmpty()) {
            toast(Lang.t("给这个计划起个名字。"));
            return;
        }
        if (categories.isEmpty()) {
            toast(Lang.t("先去“我的”里添加一个计划分类。"));
            return;
        }
        String today = Util.today();
        boolean series = editMode && editSeries;
        boolean one = editMode && !editSeries;
        if (!editMode) {
            if (date.compareTo(today) < 0) {
                toast(Lang.t("不能创建已经过去的日期。"));
                return;
            }
        } else {
            String min = originalDate != null && originalDate.compareTo(today) < 0
                    ? originalDate : today;
            if (date.compareTo(min) < 0) {
                toast(min.compareTo(today) < 0
                        ? Lang.t("不能把日期改到更早的过去日期。")
                        : Lang.t("不能把日期改到已经过去的日子。"));
                return;
            }
        }

        int modePos = timeModeSpinner.getSelectedItemPosition();
        boolean stopwatch = hasStopwatchMode && modePos == 2;
        boolean countdown = modePos == 1;
        if (stopwatch) {
            startMin = 0;
            endMin = 0;
        } else if (countdown) {
            int duration;
            try {
                duration = Integer.parseInt(durationInput.getText().toString().trim());
            } catch (Exception e) {
                duration = -1;
            }
            if (duration < 1 || duration > 1440) {
                toast(Lang.t("倒计时时长请填 1–1440 分钟。"));
                return;
            }
            startMin = 0;
            endMin = duration;
        } else {
            if (endMin <= startMin) {
                toast(Lang.t("结束时间要晚于开始时间。"));
                return;
            }
            if (!editMode && date.equals(today) && endMin <= Util.nowMinutes()) {
                toast(Lang.t("这个时段已经过去了，请换一个更晚的时间。"));
                return;
            }
            if (one && date.equals(today) && endMin <= Util.nowMinutes()) {
                boolean timeChanged = !Util.TIME_RANGE.equals(originalTimeType)
                        || startMin != originalStartMin || endMin != originalEndMin
                        || !date.equals(originalDate);
                if (timeChanged) {
                    toast(Lang.t("这个时段已经过去了，请换一个更晚的时间。"));
                    return;
                }
            }
        }
        String timeType = stopwatch ? Util.TIME_STOPWATCH
                : (countdown ? Util.TIME_COUNTDOWN : Util.TIME_RANGE);
        // 只有时间段计划保存提前提醒；其他计时方式没有固定开始时刻，写空串。
        String remindCsv = Util.TIME_RANGE.equals(timeType)
                ? PlanReminders.formatOffsets(remindOffsets) : "";

        String repeat = Recurrence.NONE;
        int repeatInterval = 1;
        int repeatWeekdays = 0;
        int repeatMonthDay = -1;
        boolean holidaySkip = true;
        boolean weekendShift = false;
        if (!one) {
            int repeatPos = repeatSpinner.getSelectedItemPosition();
            if (repeatPos == 0) {
                repeat = Recurrence.NONE;
            } else if (repeatPos == 1) {
                repeat = Recurrence.DAILY;
            } else if (repeatPos == 2) {
                repeat = Recurrence.WEEKDAYS;
            } else {
                if (customRule == null) {
                    toast(Lang.t("请先设置自定义重复。"));
                    return;
                }
                repeat = customRule.type;
                repeatInterval = customRule.interval;
                repeatWeekdays = customRule.weekdays;
                repeatMonthDay = customRule.monthDay;
                holidaySkip = customRule.holidaySkip;
                weekendShift = customRule.weekendShift;
            }
            if (Recurrence.WEEKDAYS.equals(repeat) && !Util.isWorkday(date)) {
                toast(Lang.t("工作日重复的计划，请选择周一到周五开始。"));
                return;
            }
        }
        int catPos = categorySpinner.getSelectedItemPosition();
        if (catPos < 0 || catPos >= categories.size()) {
            toast(Lang.t("请选择计划分类。"));
            return;
        }
        long categoryId = categories.get(catPos).id;
        boolean lockEnabled = addLockEnabled;
        String mode = !lockEnabled ? Util.MODE_LIGHT
                : (deepLockSwitch != null && deepLockSwitch.isChecked()
                ? Util.MODE_DEEP : Util.MODE_WHITE);
        String selected = lockEnabled ? join(whitelist) : "";
        Db db = Db.get(this);

        if (one) {
            String err = db.updateOccurrenceForEdit(editOccurrenceId, title, categoryId, date,
                    startMin, endMin, mode, selected, timeType, remindCsv);
            if (err != null) {
                toast(err);
                return;
            }
            if (editOccurrence != null && Util.STATUS_PENDING.equals(editOccurrence.status)) {
                LockManager.cancelPromptNotification(this, editOccurrenceId);
            }
            PlanReminders.rescheduleAll(this);
            toast(Lang.t("已保存修改。"));
            setResult(RESULT_OK);
            finish();
            return;
        }
        if (series) {
            String err = db.updateTemplateForEdit(editOccurrence.templateId, editOccurrenceId,
                    title, categoryId, startMin, endMin, repeat, mode, selected, date, timeType,
                    editTemplate == null || editTemplate.streakReset, repeatInterval,
                    repeatWeekdays, repeatMonthDay,
                    editTemplate == null ? "" : editTemplate.repeatEndDate,
                    holidaySkip, weekendShift, remindCsv);
            if (err != null) {
                toast(err);
                return;
            }
            if (editOccurrence != null && Util.STATUS_PENDING.equals(editOccurrence.status)) {
                LockManager.cancelPromptNotification(this, editOccurrenceId);
            }
            PlanReminders.rescheduleAll(this);
            toast(Lang.t("已保存修改。"));
            setResult(RESULT_OK);
            finish();
            return;
        }

        Util.setLastCategoryId(this, categoryId);
        if (lockEnabled) Util.setLastWhitelist(this, selected);
        if (Recurrence.NONE.equals(repeat)) {
            db.insertOneTime(title, categoryId, date, startMin, endMin, mode, selected, timeType,
                    remindCsv);
        } else {
            long templateId = db.insertTemplate(
                    title, categoryId, startMin, endMin, repeat, mode, selected, date, timeType,
                    true, repeatInterval, repeatWeekdays, repeatMonthDay, "", holidaySkip,
                    weekendShift, remindCsv);
            if (templateId == -1) {
                toast(Lang.t("保存失败，请重试。"));
                return;
            }
            db.ensureDay(date);
        }
        PlanReminders.rescheduleAll(this);
        toast(Lang.t("计划已保存。"));
        setResult(RESULT_OK);
        finish();
    }

    private static String join(List<String> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(values.get(i));
        }
        return sb.toString();
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        WidgetSupport.updateAll(this);
    }

}
