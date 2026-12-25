package com.shoujie.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;

public class BatchDeleteActivity extends ShoujieActivity {
    private Db db;
    private Spinner rangeSpinner;
    private Spinner statusSpinner;
    private Spinner categorySpinner;
    private EditText searchInput;
    private String keyword = "";
    private CheckBox selectAll;
    private LinearLayout listView;
    private TextView emptyView;
    private TextView countView;
    private TextView deleteBtn;
    private TextView markDoneBtn;
    private TextView markUndoneBtn;
    private LinearLayout undoBar;
    private TextView undoText;
    private boolean ready;
    private boolean suppressSelectAll;
    private long[] categoryIds;
    private final List<Db.Occurrence> rows = new ArrayList<>();
    private final LinkedHashSet<Long> selected = new LinkedHashSet<>();
    private final List<Long> pendingUndoIds = new ArrayList<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable purgeRunnable = new Runnable() {
        @Override
        public void run() {
            db.purgeDeleted(System.currentTimeMillis());
            pendingUndoIds.clear();
            hideUndo();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_batch_delete);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        db = Db.get(this);
        rangeSpinner = (Spinner) findViewById(R.id.bd_range);
        statusSpinner = (Spinner) findViewById(R.id.bd_status);
        categorySpinner = (Spinner) findViewById(R.id.bd_category);
        searchInput = (EditText) findViewById(R.id.bd_search);
        selectAll = (CheckBox) findViewById(R.id.bd_select_all);
        listView = (LinearLayout) findViewById(R.id.bd_list);
        emptyView = (TextView) findViewById(R.id.bd_empty);
        countView = (TextView) findViewById(R.id.bd_count);
        deleteBtn = (TextView) findViewById(R.id.bd_delete);
        markDoneBtn = (TextView) findViewById(R.id.bd_mark_done);
        markUndoneBtn = (TextView) findViewById(R.id.bd_mark_undone);
        undoBar = (LinearLayout) findViewById(R.id.bd_undo_bar);
        undoText = (TextView) findViewById(R.id.bd_undo_text);

        findViewById(R.id.bd_back).setOnClickListener(v -> finish());

        ArrayAdapter<String> rangeAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item,
                new String[]{Lang.t("近7天"), Lang.t("近30天"), Lang.t("今年"), Lang.t("全部")});
        rangeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        rangeSpinner.setAdapter(rangeAdapter);

        ArrayAdapter<String> statusAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item,
                new String[]{Lang.t("全部状态"), Lang.t("已完成"), Lang.t("未完成")});
        statusAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        statusSpinner.setAdapter(statusAdapter);

        List<Db.Category> categories = db.categories();
        List<String> catNames = new ArrayList<>();
        catNames.add(Lang.t("全部分类"));
        categoryIds = new long[categories.size() + 1];
        categoryIds[0] = 0;
        for (int i = 0; i < categories.size(); i++) {
            catNames.add(db.categoryPath(categories.get(i).id));
            categoryIds[i + 1] = categories.get(i).id;
        }
        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, catNames);
        catAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categorySpinner.setAdapter(catAdapter);

        rangeSpinner.setSelection(1);
        statusSpinner.setSelection(0);
        categorySpinner.setSelection(0);

        rangeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (ready) refreshList();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        statusSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (ready) refreshList();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        categorySpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (ready) refreshList();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        if (searchInput != null) {
            searchInput.addTextChangedListener(new android.text.TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    keyword = s == null ? "" : s.toString().trim();
                    if (ready) refreshList();
                }

                @Override
                public void afterTextChanged(android.text.Editable s) {
                }
            });
        }
        selectAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressSelectAll) return;
            selected.clear();
            if (isChecked) {
                for (Db.Occurrence o : rows) selected.add(o.id);
            }
            renderList();
        });
        deleteBtn.setOnClickListener(v -> confirmDelete());
        markDoneBtn.setOnClickListener(v -> updateSelectedStatus(Util.STATUS_DONE));
        markUndoneBtn.setOnClickListener(v -> updateSelectedStatus(Util.STATUS_PENDING));
        findViewById(R.id.bd_undo_btn).setOnClickListener(v -> undo());
        ready = true;
        refreshList();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!pendingUndoIds.isEmpty()) {
            handler.removeCallbacks(purgeRunnable);
            db.purgeDeleted(System.currentTimeMillis());
            pendingUndoIds.clear();
            hideUndo();
        }
    }

    private void refreshList() {
        String today = Util.today();
        int rangePos = rangeSpinner.getSelectedItemPosition();
        String from;
        if (rangePos == 0) {
            from = Util.shiftDate(today, -6);
        } else if (rangePos == 1) {
            from = Util.shiftDate(today, -29);
        } else if (rangePos == 2) {
            from = Calendar.getInstance().get(Calendar.YEAR) + "-01-01";
        } else {
            from = "0000-01-01";
        }
        int statusPos = statusSpinner.getSelectedItemPosition();
        String status = statusPos == 1 ? "DONE" : statusPos == 2 ? "NOT_DONE" : "ALL";
        int catPos = categorySpinner.getSelectedItemPosition();
        long catId = catPos >= 0 && catPos < categoryIds.length ? categoryIds[catPos] : 0;
        rows.clear();
        List<Db.Occurrence> all = db.history(from, today, status, catId, Util.nowMinutes());
        String q = keyword == null ? "" : keyword.toLowerCase(java.util.Locale.ROOT);
        if (q.isEmpty()) {
            rows.addAll(all);
        } else {
            for (Db.Occurrence o : all) {
                String text = (o.title + " " + db.categoryName(o.categoryId) + " "
                        + o.date + " " + Util.timeLabel(o.timeType, o.startMin, o.endMin))
                        .toLowerCase(java.util.Locale.ROOT);
                if (text.contains(q)) rows.add(o);
            }
        }
        selected.clear();
        suppressSelectAll = true;
        selectAll.setChecked(false);
        suppressSelectAll = false;
        renderList();
    }

    private void renderList() {
        listView.removeAllViews();
        emptyView.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        for (final Db.Occurrence o : rows) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card);
            row.setPadding(dp(8), dp(8), dp(10), dp(8));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            row.setLayoutParams(rlp);

            final CheckBox cb = new CheckBox(this);
            cb.setChecked(selected.contains(o.id));
            cb.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) selected.add(o.id);
                else selected.remove(o.id);
                updateCount();
                updateSelectAllState();
            });
            row.addView(cb);

            LinearLayout textBox = new LinearLayout(this);
            textBox.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tbl = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(textBox, tbl);

            TextView title = new TextView(this);
            title.setText(o.title);
            title.setTextSize(15);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(getColor(R.color.ink));
            textBox.addView(title);

            String detail = db.categoryName(o.categoryId) + " · "
                    + Util.dateLabel(o.date) + " · "
                    + Util.timeLabel(o.timeType, o.startMin, o.endMin)
                    + (Util.TIME_CHECKIN.equals(o.timeType)
                    ? "" : " · " + Util.modeLabel(o.lockMode));
            TextView d = new TextView(this);
            d.setText(detail);
            d.setTextSize(13);
            d.setTextColor(getColor(R.color.muted));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.topMargin = dp(2);
            textBox.addView(d, dl);

            String s;
            if (Util.STATUS_DONE.equals(o.status)) s = Lang.t("已完成");
            else if (Util.STATUS_EARLY.equals(o.status)) s = Lang.t("提前结束");
            else s = Lang.t("未完成");
            TextView status = new TextView(this);
            status.setText(s);
            status.setTextSize(13);
            status.setTextColor(getColor(Util.STATUS_DONE.equals(o.status)
                    ? R.color.accent : Util.STATUS_EARLY.equals(o.status)
                    ? R.color.warn : R.color.muted));
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sl.topMargin = dp(2);
            textBox.addView(status, sl);

            TextView copy = new TextView(this);
            copy.setText(Lang.t("复制"));
            copy.setTextSize(13f);
            copy.setTextColor(getColor(R.color.accent));
            copy.setPadding(dp(8), dp(6), dp(8), dp(6));
            copy.setMinHeight(dp(44));
            copy.setGravity(Gravity.CENTER);
            copy.setClickable(true);
            copy.setOnClickListener(v -> copyToToday(o));
            row.addView(copy);
            row.setOnClickListener(v -> cb.toggle());
            listView.addView(row);
        }
        Ui.bindPressAnimations(listView);
        updateCount();
        updateSelectAllState();
    }

    private void updateCount() {
        countView.setText(Lang.t("共 ") + rows.size() + Lang.t(" 条 · 已选 ") + selected.size() + Lang.t(" 条"));
        selectAll.setText(Lang.t("全选当前结果（") + rows.size() + Lang.t(" 条）"));
        boolean any = !selected.isEmpty();
        deleteBtn.setAlpha(any ? 1f : 0.45f);
        deleteBtn.setClickable(any);
        deleteBtn.setText(Lang.t("删除已选") + (any ? "（" + selected.size() + "）" : ""));
        if (markDoneBtn != null) {
            markDoneBtn.setAlpha(any ? 1f : 0.45f);
            markDoneBtn.setClickable(any);
        }
        if (markUndoneBtn != null) {
            markUndoneBtn.setAlpha(any ? 1f : 0.45f);
            markUndoneBtn.setClickable(any);
        }
    }

    private void updateSelectAllState() {
        boolean all = !rows.isEmpty() && selected.size() == rows.size();
        suppressSelectAll = true;
        selectAll.setChecked(all);
        suppressSelectAll = false;
    }

    private void updateSelectedStatus(String status) {
        if (selected.isEmpty()) return;
        int n = db.setOccurrenceStatus(new ArrayList<>(selected), status);
        if (n > 0) {
            toast(Lang.t("已更新 ") + n + Lang.t(" 条记录。"));
            selected.clear();
            refreshList();
        } else {
            toast(Lang.t("更新失败。"));
        }
    }

    private void copyToToday(Db.Occurrence o) {
        if (o == null) return;
        String today = Util.today();
        long id;
        if (Util.TIME_CHECKIN.equals(o.timeType)) {
            id = db.insertOneTime(o.title, o.categoryId, today, 0, 0,
                    Util.MODE_LIGHT, "", Util.TIME_CHECKIN);
        } else {
            id = db.insertOneTime(o.title, o.categoryId, today,
                    o.startMin, o.endMin, o.lockMode, o.whitelist, o.timeType);
        }
        if (id > 0) {
            toast(Lang.t("已复制为今日计划。"));
            refreshList();
        } else {
            toast(Lang.t("复制失败。"));
        }
    }

    private void confirmDelete() {
        if (selected.isEmpty()) return;
        String minDate = null, maxDate = null;
        for (Db.Occurrence o : rows) {
            if (!selected.contains(o.id)) continue;
            if (minDate == null || o.date.compareTo(minDate) < 0) minDate = o.date;
            if (maxDate == null || o.date.compareTo(maxDate) > 0) maxDate = o.date;
        }
        String range = minDate == null ? "" : (minDate.equals(maxDate)
                ? Util.dateLabel(minDate) : Util.dateLabel(minDate) + Lang.t(" 至 ") + Util.dateLabel(maxDate));
        final List<Long> ids = new ArrayList<>(selected);
        new AppDialog.Builder(this)
                .setTitle(Lang.t("删除历史记录？"))
                .setMessage(Lang.t("将删除 ") + ids.size() + Lang.t(" 条记录") + (range.isEmpty() ? "" : "（" + range + "）")
                        + Lang.t("，相关锁定时长一并删除，无法恢复。"))
                .setPositiveButton(Lang.t("删除"), (d, w) -> performDelete(ids))
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void performDelete(List<Long> ids) {
        if (!pendingUndoIds.isEmpty()) {
            // A previous deletion is still waiting. Finalize it before starting a new undo window.
            handler.removeCallbacks(purgeRunnable);
            db.purgeDeleted(System.currentTimeMillis());
            pendingUndoIds.clear();
            hideUndo();
        }
        long now = System.currentTimeMillis();
        db.softDelete(ids, now);
        pendingUndoIds.clear();
        pendingUndoIds.addAll(ids);
        selected.clear();
        refreshList();
        undoText.setText(Lang.t("已删除 ") + ids.size() + Lang.t(" 条 · 10 秒内可撤销"));
        undoBar.setVisibility(View.VISIBLE);
        handler.removeCallbacks(purgeRunnable);
        handler.postDelayed(purgeRunnable, 10000);
        Skin.applyAccentToView(this, findViewById(android.R.id.content));
    }

    private void undo() {
        if (pendingUndoIds.isEmpty()) return;
        handler.removeCallbacks(purgeRunnable);
        db.undoDelete(pendingUndoIds);
        pendingUndoIds.clear();
        hideUndo();
        refreshList();
        toast(Lang.t("已恢复。"));
    }

    private void hideUndo() {
        undoBar.setVisibility(View.GONE);
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
