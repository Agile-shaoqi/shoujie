package com.shoujie.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class CategoriesActivity extends ShoujieActivity {
    private Db db;
    private EditText input;
    private LinearLayout list;
    private TextView empty;
    private Spinner parentSpinner;
    private long[] parentIds = new long[0];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_categories);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        db = Db.get(this);
        input = (EditText) findViewById(R.id.cat_input);
        parentSpinner = (Spinner) findViewById(R.id.cat_parent);
        list = (LinearLayout) findViewById(R.id.cat_list);
        empty = (TextView) findViewById(R.id.cat_empty);
        findViewById(R.id.cat_back).setOnClickListener(v -> finish());
        findViewById(R.id.cat_add).setOnClickListener(v -> add());
        refresh();
    }

    private void add() {
        String name = input.getText().toString().trim();
        if (name.isEmpty()) {
            toast(Lang.t("输入分类名称。"));
            return;
        }
        long parentId = 0;
        if (parentSpinner != null) {
            int pos = parentSpinner.getSelectedItemPosition();
            if (pos > 0 && pos - 1 < parentIds.length) parentId = parentIds[pos - 1];
        }
        long id = db.addCategory(name, parentId);
        if (id == -1) {
            toast(Lang.t("这个分类已经存在。"));
            return;
        }
        input.setText("");
        refresh();
    }

    private void refresh() {
        List<Db.Category> categories = db.categories();
        if (parentSpinner != null) {
            java.util.ArrayList<String> pnames = new java.util.ArrayList<>();
            java.util.ArrayList<Long> pids = new java.util.ArrayList<>();
            pnames.add(Lang.t("无上级（分组）"));
            for (Db.Category c : categories) {
                if (c.parentId == 0) {
                    pnames.add(Lang.t(c.name));
                    pids.add(c.id);
                }
            }
            ArrayAdapter<String> pa = new ArrayAdapter<>(this,
                    android.R.layout.simple_spinner_item, pnames);
            pa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            parentSpinner.setAdapter(pa);
            parentIds = new long[pids.size()];
            for (int i = 0; i < parentIds.length; i++) parentIds[i] = pids.get(i);
        }
        list.removeAllViews();
        empty.setVisibility(categories.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
        for (final Db.Category c : categories) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            card.setPadding(dp(14), dp(10), dp(10), dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            card.setLayoutParams(lp);

            boolean used = db.categoryInUse(c.id);
            TextView name = new TextView(this);
            name.setText(db.categoryPath(c.id) + (used ? Lang.t("\n使用中") : Lang.t("\n未使用")));
            name.setTextSize(15);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setTextColor(getColor(R.color.ink));
            name.setLineSpacing(dp(2), 1f);
            card.addView(name, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView del = new TextView(this);
            del.setText(Lang.t("删除"));
            del.setTextSize(13);
            del.setTextColor(getColor(R.color.danger));
            del.setBackgroundResource(R.drawable.bg_button_danger);
            del.setPadding(dp(12), dp(7), dp(12), dp(7));
            del.setClickable(true);
            del.setOnClickListener(v -> {
                if (db.categoryCount() <= 1) {
                    toast(Lang.t("至少保留一个分类。"));
                } else if (db.categoryInUse(c.id)) {
                    toast(Lang.t("还有计划使用这个分类，先移除计划再删除分类。"));
                } else if (db.categoryChildCount(c.id) > 0) {
                    toast(Lang.t("先删除这个分组下的子分类。"));
                } else if (db.deleteCategory(c.id)) {
                    refresh();
                } else {
                    toast(Lang.t("删除失败。"));
                }
            });
            card.addView(del);
            list.addView(card);
        }
        Ui.bindPressAnimations(list);
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }
}
