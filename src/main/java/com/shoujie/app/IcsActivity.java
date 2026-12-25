package com.shoujie.app;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * .ics 导入导出页：通过系统文件选择器读写日历文件，不申请日历权限、不联网。
 *
 * <p>导入分两种目标：时间段计划（一次性计划）与未来倒计时。文件先完整解析校验，
 * 再在一个数据库事务里写入，失败会整体回滚。</p>
 */
public class IcsActivity extends ShoujieActivity {
    private static final int REQUEST_IMPORT_PLAN = 7201;
    private static final int REQUEST_IMPORT_FUTURE = 7202;
    private static final int REQUEST_EXPORT = 7203;
    private static final int MAX_IMPORT_BYTES = 4 * 1024 * 1024;

    private Skin.Palette p;
    private LinearLayout content;
    private TextView categoryField;
    private AppDialog progressDialog;

    private final List<Db.Category> categories = new ArrayList<>();
    private final List<View> actionViews = new ArrayList<>();
    private long selectedCategoryId = -1;
    private long pendingCategoryId = -1;
    private boolean busy;

    private static final class TaskOutcome {
        String message = "";
        boolean rescheduleFuture;
        boolean updateWidgets;
    }

    private interface Task {
        TaskOutcome run() throws Exception;
    }

    private static final class PlanRow {
        String title;
        String date;
        int startMin;
        int endMin;
    }

    private static final class FutureRow {
        String title;
        String note;
        String date;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        p = Skin.palette(this, Skin.currentTone(this));
        loadCategories();
        buildUi();
        Skin.applySecondaryWindow(this);
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }

    // ------------------------------------------------------------------ UI

    private void loadCategories() {
        categories.clear();
        try {
            categories.addAll(Db.get(this).categories());
        } catch (Exception ignored) {
        }
        boolean found = false;
        for (Db.Category c : categories) {
            if (c.id == selectedCategoryId) {
                found = true;
                break;
            }
        }
        if (!found) selectedCategoryId = categories.isEmpty() ? -1 : categories.get(0).id;
        updateCategoryText();
    }

    private void updateCategoryText() {
        if (categoryField == null) return;
        String name = null;
        for (Db.Category c : categories) {
            if (c.id == selectedCategoryId) {
                name = c.name;
                break;
            }
        }
        if (name == null) categoryField.setText(Lang.t("导入时自动新建“导入”分类"));
        else categoryField.setText(Lang.t(name));
    }

    private void add(View view, int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMargin);
        content.addView(view, lp);
    }

    private void addIn(LinearLayout parent, View view, int topMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMargin);
        parent.addView(view, lp);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(Ui.roundRect(Skin.withAlpha(p.cardFill, p.dark ? 0xF2 : 0xFA),
                dp(22), p.cardBorder, dp(1)));
        return card;
    }

    private TextView heading(String text) {
        TextView tv = new TextView(this);
        tv.setText(Lang.t(text));
        tv.setTextColor(p.ink);
        tv.setTextSize(16);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private TextView noteText(String text) {
        TextView tv = new TextView(this);
        tv.setText(Lang.t(text));
        tv.setTextSize(13f);
        tv.setTextColor(p.muted);
        tv.setLineSpacing(dp(2), 1f);
        return tv;
    }

    private TextView actionButton(String text, boolean primary) {
        TextView b = new TextView(this);
        b.setText(Lang.t(text));
        b.setTextColor(primary ? p.onAccent : p.accentText);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(13), dp(16), dp(13));
        b.setMinHeight(dp(48));
        b.setBackground(Ui.roundRect(primary ? p.accent : p.accentSoft, dp(16),
                primary ? p.accent : Skin.withAlpha(p.accent, 0x66), dp(1)));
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
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back_arrow);
        back.setImageTintList(ColorStateList.valueOf(p.accentText));
        back.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        back.setPadding(dp(9), dp(9), dp(9), dp(9));
        back.setBackground(Ui.oval(p.topButtonFill, p.topButtonBorder, dp(1)));
        back.setContentDescription(Lang.t("返回"));
        back.setClickable(true);
        back.setFocusable(true);
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView title = new TextView(this);
        title.setText(Lang.t("导入导出 .ics"));
        title.setTextColor(p.ink);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(dp(40), dp(1)));
        add(header, 0);

        LinearLayout intro = card();
        addIn(intro, heading("本地日历文件"), 0);
        addIn(intro, noteText("用系统文件选择器读写 .ics 日历文件。\n"
                + "本地文件，不联网，不读系统日历，也不需要日历或存储权限。"), 6);
        add(intro, 14);

        LinearLayout importCard = card();
        addIn(importCard, heading("导入"), 0);
        addIn(importCard, AppDialog.label(this, p, Lang.t("计划分类")), 12);
        categoryField = AppDialog.field(this, p, "");
        categoryField.setOnClickListener(v -> chooseCategory());
        addIn(importCard, categoryField, 0);
        updateCategoryText();

        TextView importPlan = actionButton("导入为时间段计划", true);
        importPlan.setOnClickListener(v -> startImport(true));
        addIn(importCard, importPlan, 14);
        actionViews.add(importPlan);

        TextView importFuture = actionButton("导入为未来倒计时", false);
        importFuture.setOnClickListener(v -> startImport(false));
        addIn(importCard, importFuture, 10);
        actionViews.add(importFuture);

        addIn(importCard, noteText("导入前会完整读取并校验文件，格式有误时不会写入任何数据。\n"
                + "时间段计划按事件的开始 / 结束时间插入到对应日期；未来倒计时取开始日期，事件时间写入备注。\n"
                + "重复事件只导入首次日期；与已有内容重复的条目会跳过。"), 12);
        add(importCard, 14);

        LinearLayout exportCard = card();
        addIn(exportCard, heading("导出"), 0);
        TextView exportBtn = actionButton("导出 .ics", true);
        exportBtn.setOnClickListener(v -> startExport());
        addIn(exportCard, exportBtn, 12);
        actionViews.add(exportBtn);
        addIn(exportCard, noteText("导出当前启用的时间段计划和全部未来倒计时。\n"
                + "每天 / 工作日重复会写成日历重复规则；其他重复方式只导出首次日期。\n"
                + "未来倒计时导出为全天事件，文件使用 UTF-8 编码，可导入到常见日历应用。"), 12);
        add(exportCard, 14);

        Ui.bindPressAnimations(content);
    }

    private void setActionsEnabled(boolean enabled) {
        for (View v : actionViews) {
            v.setEnabled(enabled);
            v.setAlpha(enabled ? 1f : 0.55f);
            v.setClickable(enabled);
        }
        if (categoryField != null) {
            categoryField.setEnabled(enabled);
            categoryField.setClickable(enabled);
            categoryField.setAlpha(enabled ? 1f : 0.55f);
        }
    }

    private void chooseCategory() {
        if (busy) return;
        if (categories.isEmpty()) {
            try {
                long id = Db.get(this).addCategory("导入");
                if (id > 0) loadCategories();
            } catch (Exception ignored) {
            }
        }
        if (categories.isEmpty()) {
            toast(Lang.t("没有可用分类，也无法新建分类。"));
            return;
        }
        final String[] labels = new String[categories.size()];
        int checked = 0;
        for (int i = 0; i < categories.size(); i++) {
            labels[i] = Lang.t(categories.get(i).name);
            if (categories.get(i).id == selectedCategoryId) checked = i;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("选择计划分类"))
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    if (which >= 0 && which < categories.size()) {
                        selectedCategoryId = categories.get(which).id;
                        updateCategoryText();
                    }
                    dialog.dismiss();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private long ensureCategory() {
        if (categories.isEmpty()) {
            try {
                long id = Db.get(this).addCategory("导入");
                if (id > 0) loadCategories();
            } catch (Exception ignored) {
            }
        }
        if (selectedCategoryId <= 0 && !categories.isEmpty()) {
            selectedCategoryId = categories.get(0).id;
            updateCategoryText();
        }
        return selectedCategoryId;
    }

    // ------------------------------------------------------------------ 文件选择器

    private void startImport(boolean asPlan) {
        if (busy) return;
        if (asPlan) {
            long categoryId = ensureCategory();
            if (categoryId <= 0) {
                showMessage(Lang.t("导入失败"), Lang.t("没有可用分类，也无法新建“导入”分类。"));
                return;
            }
            pendingCategoryId = categoryId;
        }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, asPlan ? REQUEST_IMPORT_PLAN : REQUEST_IMPORT_FUTURE);
        } catch (Exception e) {
            showMessage(Lang.t("导入失败"), Lang.t("系统没有可用的文件选择器。"));
        }
    }

    private void startExport() {
        if (busy) return;
        Db db = Db.get(this);
        boolean empty;
        try {
            empty = db.activeTemplates().isEmpty() && db.futureEvents().isEmpty();
        } catch (Exception e) {
            showMessage(Lang.t("导出失败"), Lang.t("读取本机数据失败。"));
            return;
        }
        if (empty) {
            showMessage(Lang.t("没有可导出的内容"),
                    Lang.t("当前没有启用的时间段计划，也没有未来倒计时。"));
            return;
        }
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/calendar");
        String name = "shoujie-"
                + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date()) + ".ics";
        i.putExtra(Intent.EXTRA_TITLE, name);
        try {
            startActivityForResult(i, REQUEST_EXPORT);
        } catch (Exception e) {
            showMessage(Lang.t("导出失败"), Lang.t("系统没有可用的文件保存位置。"));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // 用户取消或没返回文件：什么都不做。
        if (resultCode != RESULT_OK || data == null) return;
        final Uri uri = data.getData();
        if (uri == null) return;
        if (requestCode == REQUEST_IMPORT_PLAN) {
            final long categoryId = pendingCategoryId;
            runTask(Lang.t("正在导入"), Lang.t("正在读取并解析 .ics 文件，请稍候。"),
                    () -> importPlans(uri, categoryId), Lang.t("导入完成"), Lang.t("导入失败"));
        } else if (requestCode == REQUEST_IMPORT_FUTURE) {
            runTask(Lang.t("正在导入"), Lang.t("正在读取并解析 .ics 文件，请稍候。"),
                    () -> importFutures(uri), Lang.t("导入完成"), Lang.t("导入失败"));
        } else if (requestCode == REQUEST_EXPORT) {
            runTask(Lang.t("正在导出"), Lang.t("正在生成 .ics 文件，请稍候。"),
                    () -> exportTo(uri), Lang.t("导出完成"), Lang.t("导出失败"));
        }
    }

    // ------------------------------------------------------------------ 后台任务与提示

    private void runTask(final String progressTitle, final String progressMessage,
                         final Task task, final String doneTitle, final String failTitle) {
        if (busy) return;
        busy = true;
        setActionsEnabled(false);
        showProgress(progressTitle, progressMessage);
        new Thread(() -> {
            TaskOutcome outcome;
            boolean ok;
            try {
                outcome = task.run();
                if (outcome == null) outcome = new TaskOutcome();
                ok = true;
            } catch (IcsCodec.IcsException e) {
                outcome = new TaskOutcome();
                outcome.message = Lang.t(e.getMessage() == null ? "文件格式有误。" : e.getMessage());
                ok = false;
            } catch (Exception e) {
                outcome = new TaskOutcome();
                String detail = e.getMessage();
                if (detail == null || detail.isEmpty()) detail = e.getClass().getSimpleName();
                outcome.message = Lang.t("读写出错：") + detail;
                ok = false;
            }
            final TaskOutcome result = outcome;
            final boolean success = ok;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                busy = false;
                dismissProgress();
                setActionsEnabled(true);
                try {
                    if (result.rescheduleFuture) FutureReminders.rescheduleAll(this);
                    if (result.updateWidgets) WidgetSupport.updateAll(this);
                } catch (Exception ignored) {
                }
                if (success && result.updateWidgets) setResult(RESULT_OK);
                showMessage(success ? doneTitle : failTitle,
                        result.message == null || result.message.isEmpty()
                                ? (success ? Lang.t("已完成。") : Lang.t("操作失败。"))
                                : result.message);
            });
        }, "shoujie-ics").start();
    }

    private void showProgress(String title, String message) {
        dismissProgress();
        progressDialog = new AppDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setCancelable(false)
                .create();
        progressDialog.show();
    }

    private void dismissProgress() {
        if (progressDialog != null) {
            try {
                if (progressDialog.isShowing()) progressDialog.dismiss();
            } catch (Exception ignored) {
            }
            progressDialog = null;
        }
    }

    private void showMessage(String title, String message) {
        if (isFinishing() || isDestroyed()) return;
        new AppDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(Lang.t("知道了"), null)
                .show();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        dismissProgress();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ 导入

    private String readIcsText(Uri uri) throws Exception {
        byte[] bytes;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException(Lang.t("无法打开所选文件。"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int n;
            while ((n = in.read(buffer)) > 0) {
                total += n;
                if (total > MAX_IMPORT_BYTES) {
                    throw new IcsCodec.IcsException(Lang.t("文件太大（超过 4 MB），无法导入。"));
                }
                out.write(buffer, 0, n);
            }
            bytes = out.toByteArray();
        }
        for (byte b : bytes) {
            if (b == 0) throw new IcsCodec.IcsException(Lang.t("文件不是有效的文本文件。"));
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.indexOf('\uFFFD') >= 0) {
            throw new IcsCodec.IcsException(Lang.t("文件不是有效的 UTF-8 文本，无法导入。"));
        }
        return text;
    }

    private TaskOutcome importPlans(Uri uri, long categoryId) throws Exception {
        String text = readIcsText(uri);
        List<IcsCodec.Event> events = IcsCodec.parse(text);

        int allDay = 0;
        int invalidTime = 0;
        int crossDay = 0;
        int rrules = 0;
        List<PlanRow> rows = new ArrayList<>();
        for (IcsCodec.Event e : events) {
            if (e.hasRrule) rrules++;
            if (e.startAllDay || e.endAllDay) {
                allDay++;
                continue;
            }
            if (!e.hasEnd) {
                invalidTime++;
                continue;
            }
            if (!e.startDate().equals(e.endDate())) {
                crossDay++;
                continue;
            }
            if (e.endMinuteOfDay() <= e.startMinuteOfDay()) {
                invalidTime++;
                continue;
            }
            PlanRow row = new PlanRow();
            String title = e.summary == null ? "" : e.summary.trim();
            row.title = title.isEmpty() ? Lang.t("未命名事件") : title;
            row.date = e.startDate();
            row.startMin = e.startMinuteOfDay();
            row.endMin = e.endMinuteOfDay();
            rows.add(row);
        }

        Db db = Db.get(this);
        long catId = categoryId;
        if (catId <= 0) {
            // 极端情况（例如界面在文件选择器打开期间被系统重建）：保底使用或新建“导入”分类。
            catId = db.addCategory("导入");
            if (catId <= 0) {
                throw new Exception(Lang.t("没有可用分类，也无法新建“导入”分类。"));
            }
        }
        SQLiteDatabase wdb = db.getWritableDatabase();
        Set<String> keys = new HashSet<>();
        try (Cursor c = wdb.rawQuery(
                "SELECT title,date,start_min,end_min FROM occurrences " +
                        "WHERE deleted_at IS NULL AND time_type=?",
                new String[]{Util.TIME_RANGE})) {
            while (c.moveToNext()) {
                keys.add(planKey(c.getString(0), c.getString(1), c.getInt(2), c.getInt(3)));
            }
        }

        int added = 0;
        int duplicates = 0;
        wdb.beginTransaction();
        try {
            for (PlanRow row : rows) {
                String key = planKey(row.title, row.date, row.startMin, row.endMin);
                if (keys.contains(key)) {
                    duplicates++;
                    continue;
                }
                long id = db.insertOneTime(row.title, catId, row.date,
                        row.startMin, row.endMin, Util.MODE_LIGHT, "", Util.TIME_RANGE);
                if (id <= 0) {
                    throw new Exception(Lang.t("写入计划失败，已撤销本次导入。"));
                }
                keys.add(key);
                added++;
            }
            wdb.setTransactionSuccessful();
        } finally {
            wdb.endTransaction();
        }

        TaskOutcome outcome = new TaskOutcome();
        outcome.updateWidgets = added > 0;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.CHINA, Lang.t("新增 %d 条时间段计划。"), added));
        int skipped = duplicates + allDay + invalidTime + crossDay;
        if (skipped > 0) {
            sb.append("\n").append(String.format(Locale.CHINA,
                    Lang.t("跳过 %d 条：与已有计划重复 %d 条，全天事件 %d 条，缺少或无效的起止时间 %d 条，跨天事件 %d 条。"),
                    skipped, duplicates, allDay, invalidTime, crossDay));
        }
        if (rrules > 0) {
            sb.append("\n").append(String.format(Locale.CHINA,
                    Lang.t("有 %d 条事件带重复规则，仅导入首次日期。"), rrules));
        }
        outcome.message = sb.toString();
        return outcome;
    }

    private TaskOutcome importFutures(Uri uri) throws Exception {
        String text = readIcsText(uri);
        List<IcsCodec.Event> events = IcsCodec.parse(text);

        int rrules = 0;
        List<FutureRow> rows = new ArrayList<>();
        for (IcsCodec.Event e : events) {
            if (e.hasRrule) rrules++;
            FutureRow row = new FutureRow();
            String title = e.summary == null ? "" : e.summary.trim();
            row.title = title.isEmpty() ? Lang.t("未命名事件") : title;
            String note = e.description == null ? "" : e.description.trim();
            if (!e.startAllDay) {
                String clock = String.format(Locale.CHINA, "%02d:%02d",
                        e.startMinuteOfDay() / 60, e.startMinuteOfDay() % 60);
                String timeLine = String.format(Locale.CHINA, Lang.t("时间：%s"), clock);
                note = note.isEmpty() ? timeLine : note + "\n" + timeLine;
            }
            row.note = note;
            row.date = e.startDate();
            rows.add(row);
        }

        Db db = Db.get(this);
        SQLiteDatabase wdb = db.getWritableDatabase();
        Set<String> keys = new HashSet<>();
        try (Cursor c = wdb.rawQuery(
                "SELECT title,note,date FROM future_events WHERE deleted_at IS NULL", null)) {
            while (c.moveToNext()) {
                keys.add(futureKey(c.getString(0), c.getString(1), c.getString(2)));
            }
        }

        int added = 0;
        int duplicates = 0;
        wdb.beginTransaction();
        try {
            for (FutureRow row : rows) {
                String key = futureKey(row.title, row.note, row.date);
                if (keys.contains(key)) {
                    duplicates++;
                    continue;
                }
                long id = db.addFutureEvent(row.title, row.note, row.date, false);
                if (id <= 0) {
                    throw new Exception(Lang.t("写入未来倒计时失败，已撤销本次导入。"));
                }
                keys.add(key);
                added++;
            }
            wdb.setTransactionSuccessful();
        } finally {
            wdb.endTransaction();
        }

        TaskOutcome outcome = new TaskOutcome();
        outcome.rescheduleFuture = added > 0;
        outcome.updateWidgets = added > 0;
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.CHINA, Lang.t("新增 %d 条未来倒计时。"), added));
        if (duplicates > 0) {
            sb.append("\n").append(String.format(Locale.CHINA,
                    Lang.t("跳过 %d 条与已有倒计时重复的事件。"), duplicates));
        }
        if (rrules > 0) {
            sb.append("\n").append(String.format(Locale.CHINA,
                    Lang.t("有 %d 条事件带重复规则，仅导入首次日期。"), rrules));
        }
        outcome.message = sb.toString();
        return outcome;
    }

    private static String planKey(String title, String date, int startMin, int endMin) {
        return (title == null ? "" : title) + "\u0001" + (date == null ? "" : date)
                + "\u0001" + startMin + "\u0001" + endMin;
    }

    private static String futureKey(String title, String note, String date) {
        return (title == null ? "" : title) + "\u0001" + (note == null ? "" : note)
                + "\u0001" + (date == null ? "" : date);
    }

    // ------------------------------------------------------------------ 导出

    private TaskOutcome exportTo(Uri uri) throws Exception {
        Db db = Db.get(this);
        List<IcsCodec.PlanItem> plans = new ArrayList<>();
        for (Db.Template t : db.activeTemplates()) {
            IcsCodec.PlanItem item = new IcsCodec.PlanItem();
            item.id = t.id;
            item.title = t.title == null ? "" : t.title;
            item.category = db.categoryName(t.categoryId);
            item.startDate = t.startDate;
            item.startMin = t.startMin;
            item.endMin = t.endMin;
            item.repeatType = t.repeatType;
            item.repeatInterval = t.repeatInterval;
            item.repeatWeekdays = t.repeatWeekdays;
            item.repeatMonthDay = t.repeatMonthDay;
            plans.add(item);
        }
        List<IcsCodec.CountdownItem> countdowns = new ArrayList<>();
        for (Db.FutureEvent e : db.futureEvents()) {
            IcsCodec.CountdownItem item = new IcsCodec.CountdownItem();
            item.id = e.id;
            item.title = e.title == null ? "" : e.title;
            item.note = e.note == null ? "" : e.note;
            item.date = e.date;
            item.time = e.time == null ? "" : e.time;
            countdowns.add(item);
        }
        IcsCodec.BuildResult built = IcsCodec.build(plans, countdowns,
                System.currentTimeMillis());
        byte[] data = built.ics.getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException(Lang.t("无法写入所选位置。"));
            out.write(data);
            out.flush();
        }

        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.CHINA,
                Lang.t("已导出 %d 个时间段计划和 %d 个未来倒计时。"),
                built.planCount, built.countdownCount));
        if (built.skippedPlans > 0) {
            sb.append("\n").append(String.format(Locale.CHINA,
                    Lang.t("跳过 %d 个起止时间无效的计划。"), built.skippedPlans));
        }
        if (built.singleOnlyRepeats > 0) {
            sb.append("\n").append(String.format(Locale.CHINA,
                    Lang.t("有 %d 个计划的重复方式无法用日历规则表达，仅导出首次日期。"),
                    built.singleOnlyRepeats));
        }
        if (built.skippedCountdowns > 0) {
            sb.append("\n").append(String.format(Locale.CHINA,
                    Lang.t("跳过 %d 个日期无效的未来倒计时。"), built.skippedCountdowns));
        }
        TaskOutcome outcome = new TaskOutcome();
        outcome.message = sb.toString();
        return outcome;
    }
}
