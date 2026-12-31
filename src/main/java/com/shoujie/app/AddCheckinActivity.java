package com.shoujie.app;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class AddCheckinActivity extends ShoujieActivity {
    private EditText titleInput;
    private EditText targetInput;
    private Spinner categorySpinner;
    private Spinner repeatSpinner;
    private TextView dateView;
    private Switch resetSwitch;
    private View resetHint;
    private String date;
    private List<Db.Category> categories = new ArrayList<>();
    private RepeatRuleDialog.Spec customRule;
    private boolean suppressRepeatPrompt;
    private boolean repeatUserAction;
    private int lastNonCustomRepeatPos;
    private TextView headerTitle;
    private TextView dateLabel;
    private TextView repeatLabel;
    private TextView editHint;
    private TextView saveButton;

    private boolean editMode;
    private boolean editSeries;
    private long editOccurrenceId = -1L;
    private Db.Occurrence editOccurrence;
    private Db.Template editTemplate;
    private String originalDate;
    private int initialRepeatPos;
    private long initialCategoryId = -1L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_checkin);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        titleInput = (EditText) findViewById(R.id.checkin_add_title);
        targetInput = (EditText) findViewById(R.id.checkin_add_target);
        categorySpinner = (Spinner) findViewById(R.id.checkin_add_category);
        repeatSpinner = (Spinner) findViewById(R.id.checkin_add_repeat);
        if (targetInput != null) {
            int target = 1;
            if (editOccurrence != null) {
                target = Db.get(this).checkinTemplateTarget(editOccurrence.templateId);
                int occTarget = Db.get(this).checkinTarget(editOccurrence);
                if (occTarget > 1) target = occTarget;
            }
            targetInput.setText(target > 1 ? String.valueOf(target) : "");
        }
        dateView = (TextView) findViewById(R.id.checkin_add_date);
        resetSwitch = (Switch) findViewById(R.id.checkin_add_reset);
        resetHint = findViewById(R.id.checkin_add_reset_hint);
        headerTitle = (TextView) findViewById(R.id.checkin_add_header_title);
        dateLabel = (TextView) findViewById(R.id.checkin_add_date_label);
        repeatLabel = (TextView) findViewById(R.id.checkin_add_repeat_label);
        editHint = (TextView) findViewById(R.id.checkin_add_edit_hint);
        saveButton = (TextView) findViewById(R.id.checkin_add_save);

        date = Util.today();
        Db db = Db.get(this);
        Intent intent = getIntent();
        long editId = EditSupport.editOccurrenceId(intent);
        if (editId > 0) {
            editOccurrence = db.getOccurrence(editId);
            if (editOccurrence == null
                    || !Util.TIME_CHECKIN.equals(editOccurrence.timeType)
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
                if (editTemplate == null || !Util.TIME_CHECKIN.equals(editTemplate.timeType)) {
                    editSeries = false;
                    editTemplate = null;
                }
            }
            if (editSeries) {
                Db.Template t = editTemplate;
                titleInput.setText(t.title == null ? "" : t.title);
                originalDate = t.startDate;
                date = t.startDate;
                initialCategoryId = t.categoryId;
                int repeatPos = EditSupport.repeatPosition(t);
                if (repeatPos == 3) customRule = EditSupport.customSpec(t);
                initialRepeatPos = repeatPos;
                lastNonCustomRepeatPos = repeatPos == 3 ? 1 : repeatPos;
                if (resetSwitch != null) resetSwitch.setChecked(t.streakReset);
            } else {
                Db.Occurrence o = editOccurrence;
                titleInput.setText(o.title == null ? "" : o.title);
                originalDate = o.date;
                date = o.date;
                initialCategoryId = o.categoryId;
                initialRepeatPos = 0;
            }
        }

        if (editMode) {
            headerTitle.setText(Lang.t("编辑打卡"));
            saveButton.setText(Lang.t("保存修改"));
            editHint.setVisibility(View.VISIBLE);
            editHint.setText(editSeries
                    ? Lang.t("修改重复规则并同步这条及之后尚未完成的记录；已完成的记录不会改动。")
                    : Lang.t("只修改这一次记录，不影响其它重复记录。"));
            dateLabel.setText(editSeries ? Lang.t("重复开始日期") : Lang.t("这次日期"));
            if (!editSeries) {
                repeatLabel.setVisibility(View.GONE);
                repeatSpinner.setVisibility(View.GONE);
            }
        }

        dateView.setText(Util.dateLabel(date));
        dateView.setOnClickListener(v -> openDatePicker());
        findViewById(R.id.checkin_add_back).setOnClickListener(v -> finish());
        saveButton.setOnClickListener(v -> save());

        setCheckinRepeatLabels();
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
                if (suppressRepeatPrompt) {
                    updateResetVisibility();
                    return;
                }
                if (!repeatUserAction) {
                    updateResetVisibility();
                    return;
                }
                repeatUserAction = false;
                if (position == 3) {
                    openCustomRepeatDialog();
                } else {
                    lastNonCustomRepeatPos = position;
                }
                updateResetVisibility();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                updateResetVisibility();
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
        updateResetVisibility();

        categories = db.categories();
        List<String> names = new ArrayList<>();
        for (Db.Category c : categories) names.add(db.categoryPath(c.id));
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, names);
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
    }

    private void setCheckinRepeatLabels() {
        int selected = repeatSpinner.getSelectedItemPosition();
        String customLabel = customRule == null ? Lang.t("自定义…")
                : Lang.t("自定义：") + RepeatRuleDialog.summary(customRule);
        String[] labels = {Lang.t("不重复"), Lang.t("每天"), Lang.t("工作日"), customLabel};
        repeatUserAction = false;
        suppressRepeatPrompt = true;
        try {
            ArrayAdapter<String> repeatAdapter = new ArrayAdapter<>(
                    this, android.R.layout.simple_spinner_item, labels);
            repeatAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            repeatSpinner.setAdapter(repeatAdapter);
            if (selected >= 0) repeatSpinner.setSelection(Math.min(selected, labels.length - 1));
        } finally {
            suppressRepeatPrompt = false;
        }
    }

    private void openCustomRepeatDialog() {
        RepeatRuleDialog.show(this,
                customRule == null ? RepeatRuleDialog.Spec.initial() : customRule,
                new RepeatRuleDialog.Listener() {
                    @Override
                    public void onConfirm(RepeatRuleDialog.Spec spec) {
                        customRule = spec;
                        setCheckinRepeatLabels();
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

    private void updateResetVisibility() {
        boolean repeat = repeatSpinner != null
                && repeatSpinner.getSelectedItemPosition() != 0
                && !(editMode && !editSeries);
        if (resetSwitch != null) resetSwitch.setVisibility(repeat ? View.VISIBLE : View.GONE);
        if (resetHint != null) resetHint.setVisibility(repeat ? View.VISIBLE : View.GONE);
    }

    private void openDatePicker() {
        String today = Util.today();
        String minDate = today;
        if (editMode && originalDate != null) {
            minDate = originalDate.compareTo(today) < 0 ? originalDate : today;
        }
        DateTimePicker.showDate(this, date, minDate, picked -> {
            date = picked;
            dateView.setText(Util.dateLabel(date));
        });
    }

    private void save() {
        String title = titleInput.getText().toString().trim();
        if (title.isEmpty()) {
            toast(Lang.t("给这次打卡起个名字。"));
            return;
        }
        if (categories.isEmpty()) {
            toast(Lang.t("先去“我的”里添加一个分类。"));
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

        String repeat = Recurrence.NONE;
        int repeatInterval = 1;
        int repeatWeekdays = 0;
        int repeatMonthDay = -1;
        // Presets ("every day"/"workdays") have no holiday-skip UI, so skipping a
        // public holiday would make the check-in disappear without explanation.
        // Only an explicit custom repeat rule may opt into skipping holidays.
        boolean holidaySkip = false;
        boolean weekendShift = false;
        boolean streakReset = false;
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
            streakReset = resetSwitch == null || resetSwitch.isChecked();
            if (Recurrence.WEEKDAYS.equals(repeat) && !Util.isWorkday(date)) {
                toast(Lang.t("工作日重复，请选择周一到周五开始。"));
                return;
            }
        }
        int catPos = categorySpinner.getSelectedItemPosition();
        if (catPos < 0 || catPos >= categories.size()) {
            toast(Lang.t("请选择分类。"));
            return;
        }
        long categoryId = categories.get(catPos).id;
        Db db = Db.get(this);
        int targetCount = 1;
        if (targetInput != null) {
            String raw = targetInput.getText().toString().trim();
            if (!raw.isEmpty()) {
                try {
                    targetCount = Integer.parseInt(raw);
                } catch (Exception e) {
                    targetCount = -1;
                }
                if (targetCount < 1 || targetCount > 999) {
                    toast(Lang.t("目标次数需在 1 到 999 之间。"));
                    return;
                }
            }
        }

        if (one) {
            String err = db.updateOccurrenceForEdit(editOccurrenceId, title, categoryId, date,
                    0, 0,
                    editOccurrence == null ? Util.MODE_LIGHT : editOccurrence.lockMode,
                    editOccurrence == null ? "" : editOccurrence.whitelist,
                    Util.TIME_CHECKIN);
            if (err != null) {
                toast(err);
                return;
            }
            db.setCheckinTarget(editOccurrenceId, targetCount);
            toast(Lang.t("已保存修改。"));
            setResult(RESULT_OK);
            finish();
            return;
        }
        if (series) {
            String err = db.updateTemplateForEdit(editOccurrence.templateId, editOccurrenceId,
                    title, categoryId, 0, 0, repeat, Util.MODE_LIGHT, "", date, Util.TIME_CHECKIN,
                    streakReset, repeatInterval, repeatWeekdays, repeatMonthDay,
                    editTemplate == null ? "" : editTemplate.repeatEndDate,
                    holidaySkip, weekendShift);
            if (err != null) {
                toast(err);
                return;
            }
            db.setCheckinTemplateTarget(editOccurrence.templateId, targetCount);
            toast(Lang.t("已保存修改。"));
            setResult(RESULT_OK);
            finish();
            return;
        }

        Util.setLastCategoryId(this, categoryId);
        long occurrenceId = -1;
        if (Recurrence.NONE.equals(repeat)) {
            occurrenceId = db.insertOneTime(title, categoryId, date, 0, 0,
                    Util.MODE_LIGHT, "", Util.TIME_CHECKIN);
            if (occurrenceId > 0) db.setCheckinTarget(occurrenceId, targetCount);
        } else {
            long templateId = db.insertTemplate(title, categoryId, 0, 0, repeat,
                    Util.MODE_LIGHT, "", date, Util.TIME_CHECKIN, streakReset,
                    repeatInterval, repeatWeekdays, repeatMonthDay, "", holidaySkip, weekendShift);
            if (templateId == -1) {
                toast(Lang.t("保存失败，请重试。"));
                return;
            }
            db.setCheckinTemplateTarget(templateId, targetCount);
            db.ensureDay(date);
            if (date.equals(today)) {
                Db.Occurrence ob = db.occurrenceForTemplate(templateId, date);
                if (ob != null) occurrenceId = ob.id;
            }
        }
        if (occurrenceId <= 0) {
            toast(Lang.t("已保存。今天或对应日期可以在“打卡”页打卡。"));
            finish();
            return;
        }
        Intent i = new Intent(this, CheckinActivity.class);
        i.putExtra("occurrence_id", occurrenceId);
        startActivity(i);
        finish();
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
