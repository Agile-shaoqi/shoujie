package com.shoujie.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.InputType;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

public class FutureActivity extends ShoujieActivity {
    private ScrollView scroll;
    private LinearLayout content;
    private boolean firstResume = true;
    private View undoBar;
    private TextView undoText;
    private final Handler undoHandler = new Handler(Looper.getMainLooper());
    private Db.FutureEvent pendingFutureDelete;
    private final Runnable undoTimeoutRunnable = () -> finalizeFutureDelete();
    private String filterKeyword = "";
    private String filterCategory = "";
    private int filterStatus = FutureFilter.STATUS_ALL;
    private int filterDate = FutureFilter.DATE_ALL;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(8), dp(18), dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout root = new FrameLayout(this);
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        undoBar = buildUndoBar(Skin.palette(this, Skin.currentTone(this)));
        root.addView(undoBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM));
        setContentView(root);
        Skin.applySecondaryWindow(this);
        if (savedInstanceState != null) {
            String kw = savedInstanceState.getString("future_filter_keyword", "");
            String cat = savedInstanceState.getString("future_filter_category", "");
            filterKeyword = kw == null ? "" : kw;
            filterCategory = cat == null ? "" : cat;
            filterStatus = savedInstanceState.getInt("future_filter_status", FutureFilter.STATUS_ALL);
            filterDate = savedInstanceState.getInt("future_filter_date", FutureFilter.DATE_ALL);
        }
        rebuild();
        openFromIntent();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("future_filter_keyword", filterKeyword);
        outState.putString("future_filter_category", filterCategory);
        outState.putInt("future_filter_status", filterStatus);
        outState.putInt("future_filter_date", filterDate);
    }

    private void openFromIntent() {
        Intent intent = getIntent();
        if (intent == null) return;
        String addDate = intent.getStringExtra("add_date");
        long eventId = intent.getLongExtra("event_id", -1L);
        intent.removeExtra("add_date");
        intent.removeExtra("event_id");
        if (eventId > 0L) {
            Db.FutureEvent e = Db.get(this).futureEvent(eventId);
            if (e != null) {
                Intent edit = new Intent(this, FutureEditActivity.class);
                edit.putExtra("event_id", eventId);
                startActivity(edit);
            }
        } else if (addDate != null && !addDate.isEmpty()) {
            Intent edit = new Intent(this, FutureEditActivity.class);
            edit.putExtra("date", addDate);
            startActivity(edit);
        }
    }

    private void openCreate() {
        startActivity(new Intent(this, FutureEditActivity.class));
    }

    private void openEdit(Db.FutureEvent e) {
        if (e == null) return;
        Intent i = new Intent(this, FutureEditActivity.class);
        i.putExtra("event_id", e.id);
        startActivity(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!firstResume) rebuild();
        firstResume = false;
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (pendingFutureDelete != null) finalizeFutureDelete();
        WidgetSupport.updateAll(this);
    }

    @Override
    protected void onDestroy() {
        undoHandler.removeCallbacks(undoTimeoutRunnable);
        super.onDestroy();
    }

    private View buildUndoBar(Skin.Palette p) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(8), dp(18), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.accentSoft);
        bg.setCornerRadii(new float[]{dp(18), dp(18), dp(18), dp(18), 0, 0, 0, 0});
        bar.setBackground(bg);
        bar.setElevation(dp(8));
        bar.setVisibility(View.GONE);
        TextView text = new TextView(this);
        text.setTextColor(p.accentDark);
        text.setTextSize(13);
        bar.addView(text, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        undoText = text;
        TextView button = new TextView(this);
        button.setText(Lang.t("撤销"));
        button.setTextColor(p.accentText);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setPadding(dp(8), dp(8), dp(8), dp(8));
        button.setClickable(true);
        button.setOnClickListener(v -> undoFutureDelete());
        bar.addView(button);
        Ui.bindPressAnimations(bar);
        return bar;
    }

    private void showFutureUndo(String message) {
        if (undoBar == null) return;
        if (undoText != null) undoText.setText(message);
        undoBar.animate().cancel();
        undoBar.setVisibility(View.VISIBLE);
        int level = Anim.level(this);
        if (level == Anim.OFF) {
            undoBar.setAlpha(1f);
            undoBar.setTranslationY(0f);
        } else if (level == Anim.SMOOTH) {
            undoBar.setAlpha(0f);
            undoBar.setTranslationY(0f);
            undoBar.animate().alpha(1f)
                    .setDuration(Anim.duration(this, 180)).start();
        } else if (level == Anim.ELEGANT) {
            undoBar.setAlpha(0f);
            undoBar.setTranslationY(dp(24));
            undoBar.animate().alpha(1f).translationY(0f)
                    .setInterpolator(new OvershootInterpolator(0.8f))
                    .setDuration(Anim.duration(this, 180)).start();
        } else {
            undoBar.setAlpha(0f);
            undoBar.setTranslationY(dp(18));
            undoBar.animate().alpha(1f).translationY(0f)
                    .setDuration(Anim.duration(this, 180)).start();
        }
        undoHandler.removeCallbacks(undoTimeoutRunnable);
        undoHandler.postDelayed(undoTimeoutRunnable, 10000L);
    }

    private void hideFutureUndo() {
        if (undoBar == null) return;
        undoBar.animate().cancel();
        undoBar.setVisibility(View.GONE);
        undoBar.setAlpha(1f);
        undoBar.setTranslationY(0f);
    }

    private void bindLongPressDelete(View v, final Db.FutureEvent e) {
        if (v == null || e == null) return;
        v.setLongClickable(true);
        v.setOnLongClickListener(view -> {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            confirmDeleteFuture(e, view);
            return true;
        });
    }

    private void confirmDeleteFuture(final Db.FutureEvent e, final View card) {
        if (e == null) return;
        new AppDialog.Builder(this)
                .setTitle(Lang.t("删除这个未来倒计时？"))
                .setMessage(Lang.t("只删除这一项，10 秒内可撤销；封面和提醒也会一并移除。"))
                .setPositiveButton(Lang.t("删除"), (d, w) -> deleteFutureWithUndo(e, card))
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void deleteFutureWithUndo(final Db.FutureEvent e, final View card) {
        if (e == null) return;
        finalizeFutureDelete();
        Db db = Db.get(this);
        int n = db.softDeleteFutureEvent(e.id, System.currentTimeMillis());
        if (n <= 0) {
            rebuild();
            return;
        }
        pendingFutureDelete = e;
        showFutureUndo(Lang.t("已删除未来倒计时 · 10 秒内可撤销"));
        FutureReminders.cancel(this, e.id);
        FutureReminders.rescheduleAll(this);
        WidgetSupport.updateAll(this);
        Ui.animateRemoval(card, () -> {
            if (isFinishing() || isDestroyed()) return;
            rebuild();
        });
    }

    private void undoFutureDelete() {
        if (pendingFutureDelete == null) return;
        Db.FutureEvent e = pendingFutureDelete;
        pendingFutureDelete = null;
        undoHandler.removeCallbacks(undoTimeoutRunnable);
        hideFutureUndo();
        Db.get(this).undoDeleteFutureEvents(Collections.singletonList(e.id));
        FutureReminders.rescheduleAll(this);
        WidgetSupport.updateAll(this);
        rebuild();
        Toast.makeText(this, Lang.t("已恢复。"), Toast.LENGTH_SHORT).show();
    }

    private void finalizeFutureDelete() {
        undoHandler.removeCallbacks(undoTimeoutRunnable);
        Db.FutureEvent e = pendingFutureDelete;
        pendingFutureDelete = null;
        hideFutureUndo();
        if (e == null) return;
        Db.get(this).deleteFutureEvent(e.id);
        FutureCovers.delete(this, e.cover);
        FutureReminders.cancel(this, e.id);
        FutureReminders.rescheduleAll(this);
        WidgetSupport.updateAll(this);
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }

    private ImageView roundButton(int resId, Skin.Palette p, String desc) {
        ImageView b = new ImageView(this);
        b.setImageResource(resId);
        b.setImageTintList(ColorStateList.valueOf(p.ink));
        b.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        b.setBackground(Ui.oval(p.topButtonFill, p.topButtonBorder, dp(1)));
        b.setPadding(dp(9), dp(9), dp(9), dp(9));
        b.setContentDescription(desc);
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private void rebuild() {
        int oldY = scroll == null ? 0 : scroll.getScrollY();
        Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        content.removeAllViews();
        Db db = Db.get(this);
        String today = Util.today();
        boolean filtered = isFilterActive();
        List<Db.FutureEvent> all = FutureFilter.apply(db.futureEvents(), filterKeyword,
                filterCategory, filterStatus, filterDate, today,
                Calendar.getInstance().get(Calendar.YEAR));
        List<Db.FutureEvent> active = new ArrayList<>();
        List<Db.FutureEvent> archived = new ArrayList<>();
        for (Db.FutureEvent e : all) {
            if (e == null) continue;
            if (e.archived) archived.add(e);
            else active.add(e);
        }
        Db.FutureEvent hero = FutureCalc.selectHomeEvent(all);
        List<Db.FutureEvent> upcoming = new ArrayList<>();
        List<Db.FutureEvent> past = new ArrayList<>();
        for (Db.FutureEvent e : active) {
            if (e == hero) continue;
            String next = FutureCalc.nextOccurrenceDate(e);
            if (next.isEmpty()) continue;
            if (FutureCalc.isRepeating(e) || next.compareTo(today) >= 0) upcoming.add(e);
            else past.add(e);
        }
        FutureCalc.sortListOrder(upcoming);
        Collections.sort(past, (a, b) -> {
            if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
            return FutureCalc.nextOccurrenceDate(b).compareTo(FutureCalc.nextOccurrenceDate(a));
        });
        FutureCalc.sortListOrder(archived);

        buildHeader(p);
        if (filtered) buildFilterSummary(p);
        if (filtered) {
            if (all.isEmpty()) buildFilterEmpty(p);
        } else if (active.isEmpty()) {
            buildEmpty(p);
        }
        if (hero != null) buildHero(hero, p);
        if (!upcoming.isEmpty()) {
            buildSection(Lang.t("接下来"), p);
            for (Db.FutureEvent e : upcoming) addEventRow(e, p);
        }
        if (!past.isEmpty()) {
            buildSection(Lang.t("已过去"), p);
            for (Db.FutureEvent e : past) addEventRow(e, p);
        }
        if (!archived.isEmpty()) {
            buildSection(Lang.t("已归档"), p);
            for (Db.FutureEvent e : archived) addEventRow(e, p);
        }
        TextView footer = new TextView(this);
        footer.setText(Lang.t("把期待，放在看得见的地方。"));
        footer.setTypeface(Typeface.SERIF);
        footer.setTextColor(p.muted);
        footer.setTextSize(13f);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(22);
        content.addView(footer, flp);
        Ui.bindPressAnimations(content);
        Skin.applySecondaryWindow(this);
        if (scroll != null) scroll.post(() -> scroll.scrollTo(0, oldY));
    }

    private void buildHeader(Skin.Palette p) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = roundButton(R.drawable.ic_back_arrow, p, Lang.t("返回"));
        back.setOnClickListener(v -> finish());
        row.addView(back, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView title = new TextView(this);
        title.setText(Lang.t("未来倒计时"));
        title.setTextColor(p.ink);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(4);
        row.addView(title, tlp);
        final boolean filterOn = isFilterActive();
        FilterIconView filter = new FilterIconView(this, filterOn ? p.accentText : p.ink);
        filter.setBackground(Ui.oval(filterOn ? p.accentSoft : p.topButtonFill,
                filterOn ? p.accent : p.topButtonBorder, dp(1)));
        filter.setContentDescription(Lang.t(filterOn ? "筛选（已生效）" : "筛选"));
        filter.setClickable(true);
        filter.setFocusable(true);
        filter.setOnClickListener(v -> showFilterDialog());
        LinearLayout.LayoutParams filterLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        filterLp.leftMargin = dp(4);
        row.addView(filter, filterLp);
        ImageView add = roundButton(R.drawable.ic_plus, p, Lang.t("添加未来倒计时"));
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        addLp.leftMargin = dp(4);
        row.addView(add, addLp);
        ImageView shirt = roundButton(R.drawable.ic_shirt, p, Lang.t("皮肤"));
        LinearLayout.LayoutParams shirtLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        shirtLp.leftMargin = dp(6);
        row.addView(shirt, shirtLp);
        add.setOnClickListener(v -> openCreate());
        shirt.setOnClickListener(v -> startActivity(new Intent(this, SkinActivity.class)));
        content.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private boolean isFilterActive() {
        return FutureFilter.isActive(filterKeyword, filterCategory, filterStatus, filterDate);
    }

    private void applyFilter(String keyword, String category, int status, int dateRange) {
        filterKeyword = keyword == null ? "" : keyword.trim();
        filterCategory = category == null ? "" : category;
        filterStatus = status;
        filterDate = dateRange;
        rebuild();
    }

    private void clearFilter() {
        filterKeyword = "";
        filterCategory = "";
        filterStatus = FutureFilter.STATUS_ALL;
        filterDate = FutureFilter.DATE_ALL;
        rebuild();
    }

    private String categoryFilterLabel(String key) {
        if (key == null || key.isEmpty()) return Lang.t("全部分类");
        return FutureCalc.categoryLabel(key);
    }

    private String[] statusFilterLabels() {
        return new String[]{
                Lang.t("全部状态"), Lang.t("未归档（进行中）"), Lang.t("已归档")
        };
    }

    private String statusFilterLabel(int value) {
        if (value == FutureFilter.STATUS_ACTIVE) return Lang.t("未归档");
        if (value == FutureFilter.STATUS_ARCHIVED) return Lang.t("已归档");
        return Lang.t("全部状态");
    }

    private String[] dateFilterLabels() {
        return new String[]{
                Lang.t("全部日期"), Lang.t("未来（含今天）"), Lang.t("今年"), Lang.t("已过去")
        };
    }

    private String dateFilterLabel(int value) {
        if (value == FutureFilter.DATE_FUTURE) return Lang.t("未来（含今天）");
        if (value == FutureFilter.DATE_THIS_YEAR) return Lang.t("今年");
        if (value == FutureFilter.DATE_PAST) return Lang.t("已过去");
        return Lang.t("全部日期");
    }

    private String filterSummaryText() {
        StringBuilder sb = new StringBuilder(Lang.t("筛选中"));
        if (filterKeyword != null && !filterKeyword.isEmpty()) {
            sb.append(" · ").append(Lang.t("关键词：")).append(filterKeyword);
        }
        if (filterCategory != null && !filterCategory.isEmpty()) {
            sb.append(" · ").append(categoryFilterLabel(filterCategory));
        }
        if (filterStatus != FutureFilter.STATUS_ALL) {
            sb.append(" · ").append(statusFilterLabel(filterStatus));
        }
        if (filterDate != FutureFilter.DATE_ALL) {
            sb.append(" · ").append(dateFilterLabel(filterDate));
        }
        return sb.toString();
    }

    private void buildFilterSummary(Skin.Palette p) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.roundRect(p.accentSoft, dp(14), 0, 0));
        bar.setPadding(dp(12), dp(8), dp(8), dp(8));
        bar.setClickable(true);
        bar.setFocusable(true);
        bar.setOnClickListener(v -> showFilterDialog());
        TextView text = new TextView(this);
        text.setText(filterSummaryText());
        text.setTextColor(p.accentDark);
        text.setTextSize(13f);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setMaxLines(2);
        text.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(text, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = new TextView(this);
        clear.setText(Lang.t("清除筛选"));
        clear.setTextColor(p.accentText);
        clear.setTextSize(13f);
        clear.setTypeface(Typeface.DEFAULT_BOLD);
        clear.setPadding(dp(8), dp(4), dp(4), dp(4));
        clear.setClickable(true);
        clear.setFocusable(true);
        clear.setOnClickListener(v -> clearFilter());
        bar.addView(clear);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        content.addView(bar, lp);
    }

    private void buildFilterEmpty(Skin.Palette p) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackground(Ui.roundRect(p.cardFill, dp(26), p.cardBorder, dp(1)));
        card.setPadding(dp(18), dp(32), dp(18), dp(32));
        TextView title = new TextView(this);
        title.setText(Lang.t("没有符合条件的未来倒计时"));
        title.setTextColor(p.ink);
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        card.addView(title);
        TextView desc = new TextView(this);
        desc.setText(Lang.t("可以放宽或清除筛选条件，查看全部事件。"));
        desc.setTextColor(p.muted);
        desc.setTextSize(13f);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(6);
        card.addView(desc, dlp);
        TextView clear = new TextView(this);
        clear.setText(Lang.t("清除筛选"));
        clear.setTextColor(p.accentText);
        clear.setTextSize(14);
        clear.setTypeface(Typeface.DEFAULT_BOLD);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding(dp(22), dp(11), dp(22), dp(11));
        clear.setBackground(Ui.roundRect(p.accentSoft, dp(18), 0, 0));
        clear.setClickable(true);
        clear.setFocusable(true);
        clear.setOnClickListener(v -> clearFilter());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(16);
        card.addView(clear, clp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        content.addView(card, lp);
    }

    private void showFilterDialog() {
        final Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        final String[] category = {filterCategory};
        final int[] status = {filterStatus};
        final int[] dateRange = {filterDate};

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);

        body.addView(AppDialog.label(this, p, Lang.t("关键词")));
        final EditText input = AppDialog.input(this, p, Lang.t("标题、备注、日期或分类"));
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setText(filterKeyword == null ? "" : filterKeyword);
        input.setSelection(input.getText().length());
        body.addView(input);

        TextView categoryLabel = AppDialog.label(this, p, Lang.t("分类"));
        LinearLayout.LayoutParams catLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        catLp.topMargin = dp(12);
        body.addView(categoryLabel, catLp);
        final TextView categoryField = AppDialog.field(this, p, categoryFilterLabel(category[0]));
        categoryField.setOnClickListener(v -> {
            String[] labels = new String[FutureCalc.CATEGORY_KEYS.length + 1];
            labels[0] = Lang.t("全部分类");
            for (int i = 0; i < FutureCalc.CATEGORY_KEYS.length; i++) {
                labels[i + 1] = FutureCalc.categoryLabel(FutureCalc.CATEGORY_KEYS[i]);
            }
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("选择分类"))
                    .setItems(labels, (d, which) -> {
                        category[0] = which == 0 ? "" : FutureCalc.CATEGORY_KEYS[which - 1];
                        categoryField.setText(labels[which]);
                    })
                    .show();
        });
        body.addView(categoryField);

        TextView statusLabel = AppDialog.label(this, p, Lang.t("状态"));
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = dp(12);
        body.addView(statusLabel, statusLp);
        final TextView statusField = AppDialog.field(this, p, statusFilterLabel(status[0]));
        statusField.setOnClickListener(v -> {
            String[] labels = statusFilterLabels();
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("选择状态"))
                    .setItems(labels, (d, which) -> {
                        status[0] = which;
                        statusField.setText(labels[which]);
                    })
                    .show();
        });
        body.addView(statusField);

        TextView dateLabel = AppDialog.label(this, p, Lang.t("日期范围"));
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dateLp.topMargin = dp(12);
        body.addView(dateLabel, dateLp);
        final TextView dateField = AppDialog.field(this, p, dateFilterLabel(dateRange[0]));
        dateField.setOnClickListener(v -> {
            String[] labels = dateFilterLabels();
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("选择日期范围"))
                    .setItems(labels, (d, which) -> {
                        dateRange[0] = which;
                        dateField.setText(labels[which]);
                    })
                    .show();
        });
        body.addView(dateField);

        TextView note = AppDialog.note(this, p, Lang.t("日期按事件的下一次发生日期判断；重复事件的下一次发生日总在今天或以后。"));
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(10);
        body.addView(note, noteLp);

        final AppDialog dialog = new AppDialog.Builder(this)
                .setTitle(Lang.t("筛选未来倒计时"))
                .setView(body)
                .setNeutralButton(Lang.t("清除筛选"), (d, which) -> clearFilter())
                .setNegativeButton(Lang.t("取消"), null)
                .setPositiveButton(Lang.t("应用筛选"), (d, which) -> applyFilter(
                        input.getText().toString(), category[0], status[0], dateRange[0]))
                .create();
        input.setOnEditorActionListener((v, actionId, event) -> {
            boolean search = actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || actionId == EditorInfo.IME_ACTION_GO
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN);
            if (!search) return false;
            applyFilter(input.getText().toString(), category[0], status[0], dateRange[0]);
            dialog.dismiss();
            return true;
        });
        dialog.show();
    }

    /** 标题栏筛选图标：三条递减横线，跟随主题色。 */
    private static final class FilterIconView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        FilterIconView(Context context, int color) {
            super(context);
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float u = Math.min(w, h) / 40f;
            paint.setStrokeWidth(Math.max(1.5f, 1.9f * u));
            float cx = w / 2f;
            float cy = h / 2f;
            canvas.drawLine(cx - 8f * u, cy - 7f * u, cx + 8f * u, cy - 7f * u, paint);
            canvas.drawLine(cx - 4f * u, cy, cx + 4f * u, cy, paint);
            canvas.drawLine(cx - 1.5f * u, cy + 7f * u, cx + 1.5f * u, cy + 7f * u, paint);
        }
    }

    private void buildEmpty(Skin.Palette p) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackground(Ui.roundRect(p.cardFill, dp(26), p.cardBorder, dp(1)));
        card.setPadding(dp(18), dp(38), dp(18), dp(38));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> openCreate());
        TextView plus = new TextView(this);
        plus.setText("＋");
        plus.setTextColor(p.accentText);
        plus.setTextSize(34);
        plus.setGravity(Gravity.CENTER);
        card.addView(plus);
        TextView title = new TextView(this);
        title.setText(Lang.t("添加一件期待的事"));
        title.setTextColor(p.ink);
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(4);
        card.addView(title, tlp);
        TextView desc = new TextView(this);
        desc.setText(Lang.t("比如考试、旅行、纪念日。\n未来会每天显示还有多少天。"));
        desc.setTextColor(p.muted);
        desc.setTextSize(13f);
        desc.setGravity(Gravity.CENTER);
        desc.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(6);
        card.addView(desc, dlp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(20);
        content.addView(card, lp);
    }

    private void buildSection(String label, Skin.Palette p) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(p.muted);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(7);
        content.addView(tv, lp);
    }

    private void buildHero(final Db.FutureEvent e, Skin.Palette p) {
        String occ = FutureCalc.nextOccurrenceDate(e);
        if (occ == null || occ.isEmpty()) occ = e.date;
        FrameLayout hero = new FrameLayout(this);
        hero.setBackgroundColor(Color.TRANSPARENT);
        Bitmap cover = FutureCovers.load(this, e.cover, 1000);
        if (cover != null) {
            ImageView coverView = new ImageView(this);
            coverView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            coverView.setImageBitmap(cover);
            hero.addView(coverView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            View shade = new View(this);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x22000000, 0xCC000000}));
            hero.addView(shade, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            Drawable bg = Skin.thumbnailDrawable(this, Skin.effectiveBgKey(this));
            if (bg != null) {
                GradientDrawable shade = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{0x22000000, 0xCC000000});
                hero.setBackground(new LayerDrawable(new Drawable[]{bg, shade}));
            } else {
                hero.setBackgroundColor(0xFF20302B);
            }
        }
        Ui.roundClip(hero, dp(26));
        hero.setMinimumHeight(dp(164));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(164));
        hlp.topMargin = dp(12);
        content.addView(hero, hlp);
        hero.setClickable(true);
        hero.setFocusable(true);
        hero.setOnClickListener(v -> openEdit(e));
        bindLongPressDelete(hero, e);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL);
        hero.addView(row, rlp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        row.addView(info, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String yearBadge = FutureCalc.yearBadge(e, occ);
        String tagText = FutureCalc.categoryLabel(e.category);
        if (e.featured) tagText += " · " + Lang.t("首页主事件");
        if (e.pinned) tagText += " · " + Lang.t("置顶");
        if (!yearBadge.isEmpty()) tagText += " · " + yearBadge;
        TextView pin = new TextView(this);
        pin.setText(tagText);
        pin.setTextColor(Color.WHITE);
        pin.setTextSize(11.5f);
        pin.setPadding(0, 0, 0, 0);
        pin.setMaxLines(2);
        pin.setEllipsize(TextUtils.TruncateAt.END);
        pin.setShadowLayer(3f, 0, 1f, 0x99000000);
        info.addView(pin, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView title = new TextView(this);
        title.setText(e.title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setShadowLayer(4f, 0, 2f, 0xAA000000);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(4);
        info.addView(title, tlp);
        if (e.note != null && !e.note.trim().isEmpty()) {
            TextView note = new TextView(this);
            note.setText(e.note);
            note.setTextColor(0xE6FFFFFF);
            note.setTextSize(13f);
            note.setMaxLines(1);
            note.setEllipsize(TextUtils.TruncateAt.END);
            note.setShadowLayer(3f, 0, 1f, 0x99000000);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(3);
            info.addView(note, nlp);
        }
        TextView date = new TextView(this);
        String dateText = occ;
        if (e.time != null && !e.time.isEmpty()) dateText += " " + e.time;
        if (FutureCalc.isRepeating(e)) dateText += " · " + FutureCalc.repeatLabel(e.repeatRule);
        date.setText(dateText);
        date.setMaxLines(1);
        date.setEllipsize(TextUtils.TruncateAt.END);
        date.setTextColor(0xD9FFFFFF);
        date.setTextSize(11.5f);
        date.setShadowLayer(3f, 0, 1f, 0x99000000);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(4);
        info.addView(date, dlp);

        LinearLayout countBox = new LinearLayout(this);
        countBox.setOrientation(LinearLayout.VERTICAL);
        countBox.setGravity(Gravity.END);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                dp(104), ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(8);
        row.addView(countBox, clp);
        int days = Util.daysFromToday(occ);
        TextView lab = new TextView(this);
        lab.setText(days > 0 ? Lang.t("还有") : (days == 0 ? "" : Lang.t("已过去")));
        lab.setTextColor(0xD9FFFFFF);
        lab.setTextSize(11.5f);
        lab.setGravity(Gravity.END);
        lab.setShadowLayer(3f, 0, 1f, 0x99000000);
        countBox.addView(lab);
        TextView num = new TextView(this);
        num.setText(days == 0 ? Lang.t("今天") : String.valueOf(Math.abs(days)));
        num.setTextColor(Color.WHITE);
        num.setTextSize(days == 0 ? 28 : 44);
        num.setTypeface(Typeface.DEFAULT_BOLD);
        num.setGravity(Gravity.END);
        num.setMaxLines(1);
        num.setEllipsize(TextUtils.TruncateAt.END);
        num.setShadowLayer(4f, 0, 2f, 0xAA000000);
        countBox.addView(num, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Ui.fitTextSize(num, days == 0 ? 22 : 26, days == 0 ? 30 : 44, dp(104));
        if (days != 0) {
            TextView unit = new TextView(this);
            unit.setText(Lang.t("天"));
            unit.setTextColor(0xD9FFFFFF);
            unit.setTextSize(11.5f);
            unit.setGravity(Gravity.END);
            unit.setShadowLayer(3f, 0, 1f, 0x99000000);
            countBox.addView(unit);
        }
    }

    private void addEventRow(final Db.FutureEvent e, Skin.Palette p) {
        String occ = FutureCalc.nextOccurrenceDate(e);
        if (occ == null || occ.isEmpty()) occ = e.date;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.roundRect(p.cardFill, dp(20), p.cardBorder, dp(1)));
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setElevation(dp(1));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> openEdit(e));
        bindLongPressDelete(card, e);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(9);
        card.setLayoutParams(lp);

        ImageView thumb = new ImageView(this);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap cover = FutureCovers.load(this, e.cover, 240);
        if (cover != null) {
            thumb.setImageBitmap(cover);
            thumb.setBackgroundColor(p.cardFill);
        } else {
            Drawable bg = Skin.thumbnailDrawable(this, Skin.effectiveBgKey(this));
            if (bg != null) thumb.setImageDrawable(bg);
            else thumb.setImageResource(R.drawable.bg_app);
            thumb.setBackgroundColor(p.cardFill);
        }
        Ui.roundClip(thumb, dp(15));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(62), dp(62));
        tlp.rightMargin = dp(11);
        card.addView(thumb, tlp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = new TextView(this);
        title.setText(e.title);
        title.setTextColor(p.ink);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);
        TextView note = new TextView(this);
        String nt = e.note == null ? "" : e.note.trim();
        String category = FutureCalc.categoryLabel(e.category);
        SpannableStringBuilder subtitle = new SpannableStringBuilder(category);
        subtitle.setSpan(new ForegroundColorSpan(FutureCalc.categoryColor(e.category)),
                0, category.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (e.pinned) subtitle.append(" · ").append(Lang.t("置顶"));
        if (!nt.isEmpty()) subtitle.append(" · ").append(nt);
        note.setText(subtitle);
        note.setTextColor(p.muted);
        note.setTextSize(11.5f);
        note.setMaxLines(1);
        note.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(3);
        info.addView(note, nlp);
        TextView date = new TextView(this);
        String dateText = occ;
        if (e.time != null && !e.time.isEmpty()) dateText += " " + e.time;
        if (FutureCalc.isRepeating(e)) dateText += " · " + FutureCalc.repeatLabel(e.repeatRule);
        String yearBadge = FutureCalc.yearBadge(e, occ);
        if (!yearBadge.isEmpty()) dateText += " · " + yearBadge;
        date.setText(dateText);
        date.setMaxLines(2);
        date.setEllipsize(TextUtils.TruncateAt.END);
        date.setTextColor(p.muted);
        date.setTextSize(11.5f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(3);
        info.addView(date, dlp);

        TextView count = new TextView(this);
        count.setText(futureCountText(occ));
        count.setTextColor(p.accentText);
        count.setTextSize(13);
        count.setTypeface(Typeface.DEFAULT_BOLD);
        count.setGravity(Gravity.END);
        count.setMaxLines(2);
        count.setEllipsize(TextUtils.TruncateAt.END);
        count.setLineSpacing(dp(1), 1f);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                dp(68), ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(6);
        card.addView(count, clp);
        content.addView(card);
    }

    private String futureCountText(String date) {
        int days = Util.daysFromToday(date);
        if (days > 0) return Lang.t("还有\n") + days + Lang.t(" 天");
        if (days == 0) return Lang.t("就是\n今天");
        return Lang.t("已过去\n") + Math.abs(days) + Lang.t(" 天");
    }

}
