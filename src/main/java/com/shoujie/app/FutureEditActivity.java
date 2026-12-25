package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Set;

/** 未来倒计时的新建/编辑页：保持独立全屏，避免把复杂表单塞进弹窗。 */
public class FutureEditActivity extends ShoujieActivity {
    private static final int REQUEST_COVER = 6110;

    private Db.FutureEvent event;
    private boolean editing;
    private Skin.Palette p;
    private LinearLayout content;

    private EditText titleInput;
    private EditText noteInput;
    private TextView dateField;
    private TextView timeField;
    private TextView repeatField;
    private TextView categoryField;
    private ImageView coverPreview;
    private TextView chooseCover;
    private TextView removeCover;
    private Switch timeSwitch;
    private Switch pinSwitch;
    private Switch featuredSwitch;
    private Switch archiveSwitch;
    private final LinkedHashMap<Integer, CheckBox> reminderBoxes = new LinkedHashMap<>();

    private String dateValue;
    private String timeValue = "09:00";
    private String repeatValue = FutureCalc.REPEAT_NONE;
    private String categoryValue = FutureCalc.CAT_OTHER;
    private String coverName = "";
    private Uri pendingCover;
    private boolean coverRemoved;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        p = Skin.palette(this, Skin.currentTone(this));
        long id = getIntent().getLongExtra("event_id", -1L);
        Db.FutureEvent found = id > 0 ? Db.get(this).futureEvent(id) : null;
        if (id > 0 && found == null) {
            finish();
            return;
        }
        if (found != null) {
            event = found;
            editing = true;
            dateValue = event.date;
            if (event.time != null && !event.time.isEmpty()) timeValue = event.time;
            repeatValue = event.repeatRule == null || event.repeatRule.isEmpty()
                    ? FutureCalc.REPEAT_NONE : event.repeatRule;
            categoryValue = event.category == null || event.category.isEmpty()
                    ? FutureCalc.CAT_OTHER : event.category;
            coverName = event.cover == null ? "" : event.cover;
        } else {
            event = new Db.FutureEvent();
            dateValue = getIntent().getStringExtra("date");
            if (dateValue == null || dateValue.isEmpty()) dateValue = Util.today();
        }
        buildUi();
        Skin.applySecondaryWindow(this);
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }

    private void add(View view, int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMargin);
        content.addView(view, lp);
    }

    private void addLabel(String text, int topMargin) {
        add(AppDialog.label(this, p, Lang.t(text)), topMargin);
    }

    private ImageView backButton() {
        ImageView b = new ImageView(this);
        b.setImageResource(R.drawable.ic_back_arrow);
        b.setImageTintList(ColorStateList.valueOf(p.ink));
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setPadding(dp(9), dp(9), dp(9), dp(9));
        b.setBackground(Ui.oval(p.topButtonFill, p.topButtonBorder, dp(1)));
        b.setContentDescription(Lang.t("返回"));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private TextView actionButton(String text, int background, int color) {
        TextView b = new TextView(this);
        b.setText(Lang.t(text));
        b.setTextColor(color);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(11), dp(16), dp(11));
        b.setMinHeight(dp(46));
        b.setBackgroundResource(background);
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(8), dp(18), dp(32));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = backButton();
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView title = new TextView(this);
        title.setText(Lang.t(editing ? "编辑未来倒计时" : "新建未来倒计时"));
        title.setTextColor(p.ink);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        header.addView(title, tlp);
        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(dp(40), dp(1)));
        add(header, 0);

        addLabel("标题", 16);
        titleInput = AppDialog.input(this, p, Lang.t("例如：高考、旅行、纪念日"));
        titleInput.setSingleLine(true);
        if (editing) titleInput.setText(event.title == null ? "" : event.title);
        add(titleInput, 0);

        addLabel("备注", 12);
        noteInput = AppDialog.input(this, p, Lang.t("备注（可选）"));
        noteInput.setGravity(Gravity.TOP);
        noteInput.setMaxLines(3);
        noteInput.setMinLines(2);
        if (editing) noteInput.setText(event.note == null ? "" : event.note);
        add(noteInput, 0);

        addLabel("日期", 12);
        dateField = AppDialog.field(this, p, Util.dateLabel(dateValue));
        dateField.setOnClickListener(v -> DateTimePicker.showDate(this, dateValue, null, date -> {
            dateValue = date;
            dateField.setText(Util.dateLabel(dateValue));
        }));
        add(dateField, 0);

        addLabel("时间", 12);
        timeSwitch = AppDialog.toggle(this, p, Lang.t("指定时间"));
        timeSwitch.setChecked(editing && event.time != null && !event.time.isEmpty());
        add(timeSwitch, 0);
        timeField = AppDialog.field(this, p, timeValue);
        timeField.setVisibility(timeSwitch.isChecked() ? View.VISIBLE : View.GONE);
        timeField.setOnClickListener(v -> {
            int minutes = 9 * 60;
            try {
                String[] parts = timeValue.split(":");
                minutes = Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
            } catch (Exception ignored) {
            }
            DateTimePicker.showTime(this, minutes, value -> {
                timeValue = Util.formatTime(value);
                timeField.setText(timeValue);
            });
        });
        timeSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (checked) {
                if (timeValue == null || timeValue.isEmpty()) timeValue = "09:00";
                timeField.setText(timeValue);
                timeField.setVisibility(View.VISIBLE);
            } else {
                timeField.setVisibility(View.GONE);
            }
        });
        add(timeField, 8);

        addLabel("重复", 12);
        repeatField = AppDialog.field(this, p, FutureCalc.repeatLabel(repeatValue));
        repeatField.setOnClickListener(v -> {
            String[] labels = new String[FutureCalc.REPEAT_KEYS.length];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = FutureCalc.repeatLabel(FutureCalc.REPEAT_KEYS[i]);
            }
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("选择重复方式"))
                    .setItems(labels, (dialog, which) -> {
                        repeatValue = FutureCalc.REPEAT_KEYS[which];
                        repeatField.setText(labels[which]);
                    })
                    .show();
        });
        add(repeatField, 0);

        addLabel("类型", 12);
        categoryField = AppDialog.field(this, p, FutureCalc.categoryLabel(categoryValue));
        categoryField.setOnClickListener(v -> {
            String[] labels = new String[FutureCalc.CATEGORY_KEYS.length];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = FutureCalc.categoryLabel(FutureCalc.CATEGORY_KEYS[i]);
            }
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("选择类型"))
                    .setItems(labels, (dialog, which) -> {
                        categoryValue = FutureCalc.CATEGORY_KEYS[which];
                        categoryField.setText(labels[which]);
                        updateCoverPreview();
                    })
                    .show();
        });
        add(categoryField, 0);

        addLabel("封面", 12);
        LinearLayout coverRow = new LinearLayout(this);
        coverRow.setOrientation(LinearLayout.HORIZONTAL);
        coverRow.setGravity(Gravity.CENTER_VERTICAL);
        coverPreview = new ImageView(this);
        coverPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Ui.roundClip(coverPreview, dp(16));
        coverPreview.setClickable(true);
        coverPreview.setFocusable(true);
        coverPreview.setOnClickListener(v -> chooseCover());
        coverRow.addView(coverPreview, new LinearLayout.LayoutParams(dp(120), dp(84)));
        LinearLayout coverActions = new LinearLayout(this);
        coverActions.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams calp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        calp.leftMargin = dp(14);
        coverRow.addView(coverActions, calp);
        chooseCover = new TextView(this);
        chooseCover.setTextColor(p.accentText);
        chooseCover.setTextSize(14);
        chooseCover.setPadding(0, dp(5), 0, dp(5));
        chooseCover.setClickable(true);
        chooseCover.setOnClickListener(v -> chooseCover());
        coverActions.addView(chooseCover);
        removeCover = new TextView(this);
        removeCover.setText(Lang.t("移除封面"));
        removeCover.setTextColor(getColor(R.color.danger));
        removeCover.setTextSize(14);
        removeCover.setPadding(0, dp(5), 0, dp(5));
        removeCover.setClickable(true);
        removeCover.setFocusable(true);
        removeCover.setOnClickListener(v -> {
            pendingCover = null;
            coverRemoved = true;
            updateCoverPreview();
        });
        coverActions.addView(removeCover);
        add(coverRow, 0);

        addLabel("提醒", 16);
        add(AppDialog.note(this, p, Lang.t("可多选；全天事件默认 09:00 提醒，定时事件按事件时间。")), 0);
        LinearLayout reminderRow = null;
        Set<Integer> selectedReminders = editing
                ? FutureReminders.parseDays(event.remindDays) : new java.util.HashSet<Integer>();
        if (!editing) selectedReminders.add(0);
        int[] presets = FutureCalc.REMINDER_PRESETS;
        for (int i = 0; i < presets.length; i++) {
            final int offset = presets[i];
            CheckBox box = new CheckBox(this);
            box.setText(reminderLabel(offset));
            box.setTextColor(p.ink);
            box.setTextSize(14);
            box.setChecked(selectedReminders.contains(offset));
            reminderBoxes.put(offset, box);
            if (i % 2 == 0) {
                reminderRow = new LinearLayout(this);
                reminderRow.setOrientation(LinearLayout.HORIZONTAL);
                reminderRow.setGravity(Gravity.CENTER_VERTICAL);
                add(reminderRow, 4);
            }
            if (reminderRow != null) {
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                reminderRow.addView(box, blp);
            }
        }

        addLabel("展示", 16);
        pinSwitch = AppDialog.toggle(this, p, Lang.t("置顶"));
        pinSwitch.setChecked(editing && event.pinned);
        add(pinSwitch, 0);
        featuredSwitch = AppDialog.toggle(this, p, Lang.t("设为首页主事件"));
        featuredSwitch.setChecked(editing && event.featured);
        add(featuredSwitch, 4);
        add(AppDialog.note(this, p, Lang.t("首页和日期组件优先显示首页主事件；没有主事件时显示最近的一件。")), 0);
        if (editing) {
            archiveSwitch = AppDialog.toggle(this, p, Lang.t("归档"));
            archiveSwitch.setChecked(event.archived);
            if (event.archived) {
                featuredSwitch.setChecked(false);
                featuredSwitch.setEnabled(false);
            }
            archiveSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) featuredSwitch.setChecked(false);
                featuredSwitch.setEnabled(!isChecked);
            });
            add(archiveSwitch, 8);
            add(AppDialog.note(this, p, Lang.t("归档后不会出现在主页、日历、组件和提醒中，可在“已归档”里找回。")), 0);
        }

        TextView save = actionButton("保存", R.drawable.bg_button_primary, Color.WHITE);
        save.setOnClickListener(v -> saveEvent());
        add(save, 22);

        if (editing) {
            TextView delete = actionButton("删除", R.drawable.bg_button_danger, getColor(R.color.danger));
            delete.setOnClickListener(v -> confirmDelete());
            add(delete, 10);
        }

        Ui.bindPressAnimations(content);
        Skin.applyAccentToView(this, content);
        updateCoverPreview();
    }

    private String reminderLabel(int offset) {
        if (offset == 0) return Lang.t("当天");
        return String.format(Lang.t("提前 %d 天"), offset);
    }

    private void chooseCover() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        try {
            startActivityForResult(i, REQUEST_COVER);
        } catch (Exception e) {
            android.widget.Toast.makeText(this, Lang.t("无法打开图片选择器。"),
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_COVER && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                pendingCover = uri;
                coverRemoved = false;
                updateCoverPreview();
            }
        }
    }

    private void updateCoverPreview() {
        if (coverPreview == null) return;
        boolean hasCover = pendingCover != null
                || (!coverRemoved && !coverName.isEmpty() && FutureCovers.exists(this, coverName));
        Bitmap preview = null;
        if (pendingCover != null) {
            preview = FutureCovers.loadPreview(this, pendingCover, 480);
        } else if (hasCover) {
            preview = FutureCovers.load(this, coverName, 480);
        }
        if (preview != null) {
            coverPreview.setImageTintList(null);
            coverPreview.setBackgroundColor(0xFFE7E1D4);
            coverPreview.setImageBitmap(preview);
        } else {
            coverPreview.setImageTintList(null);
            coverPreview.setBackgroundColor(p.cardFill);
            Drawable fallback = Skin.thumbnailDrawable(this, Skin.effectiveBgKey(this));
            if (fallback != null) coverPreview.setImageDrawable(fallback);
            else coverPreview.setImageResource(R.drawable.bg_app);
        }
        chooseCover.setText(Lang.t(hasCover ? "更换封面" : "选择封面"));
        removeCover.setVisibility(hasCover ? View.VISIBLE : View.GONE);
    }

    private void saveEvent() {
        String title = titleInput.getText().toString().trim();
        if (title.isEmpty()) {
            android.widget.Toast.makeText(this, Lang.t("请填写标题。"),
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        String oldCover = event.cover == null ? "" : event.cover;
        String newCover = oldCover;
        boolean copiedNew = false;
        if (pendingCover != null) {
            String copied = FutureCovers.copyFromUri(this, pendingCover);
            if (copied.isEmpty()) {
                android.widget.Toast.makeText(this, Lang.t("读取封面失败，请重新选择。"),
                        android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            newCover = copied;
            copiedNew = true;
        } else if (coverRemoved) {
            newCover = "";
        }
        Set<Integer> days = new java.util.HashSet<>();
        for (Integer offset : reminderBoxes.keySet()) {
            CheckBox box = reminderBoxes.get(offset);
            if (box != null && box.isChecked()) days.add(offset);
        }
        boolean archived = archiveSwitch != null && archiveSwitch.isChecked();
        event.title = title;
        event.note = noteInput.getText().toString().trim();
        event.date = dateValue;
        event.time = timeSwitch.isChecked() ? timeValue : "";
        event.repeatRule = repeatValue;
        event.category = categoryValue;
        event.cover = newCover;
        event.remindDays = FutureReminders.joinDays(days);
        event.pinned = pinSwitch.isChecked();
        event.featured = featuredSwitch.isChecked() && !archived;
        event.archived = archived;
        try {
            Db.get(this).saveFutureEvent(event);
        } catch (Exception e) {
            if (copiedNew) FutureCovers.delete(this, newCover);
            android.widget.Toast.makeText(this, Lang.t("保存失败。"),
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (copiedNew && !oldCover.isEmpty() && !oldCover.equals(newCover)) {
            FutureCovers.delete(this, oldCover);
        } else if (coverRemoved && !oldCover.isEmpty()) {
            FutureCovers.delete(this, oldCover);
        }
        FutureReminders.rescheduleAll(this);
        WidgetSupport.updateAll(this);
        setResult(RESULT_OK);
        finish();
    }

    private void confirmDelete() {
        new AppDialog.Builder(this)
                .setTitle(Lang.t("删除这个未来倒计时？"))
                .setMessage(Lang.t("删除后不能恢复。"))
                .setPositiveButton(Lang.t("删除"), (dialog, which) -> {
                    if (event.id > 0) {
                        Db.get(this).deleteFutureEvent(event.id);
                        FutureCovers.delete(this, event.cover);
                        FutureReminders.cancel(this, event.id);
                        FutureReminders.rescheduleAll(this);
                        WidgetSupport.updateAll(this);
                    }
                    setResult(RESULT_OK);
                    finish();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }
}
