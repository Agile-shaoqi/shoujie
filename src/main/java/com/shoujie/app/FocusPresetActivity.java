package com.shoujie.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 专注预设管理页：展示已保存的预设，支持从预设开始（仍走开始前确认与锁机权限检查）和删除。
 * 入口 Intent 由主页/我的页或快捷方式使用 {@link #intent(Context)} 构造。
 */
public class FocusPresetActivity extends ShoujieActivity {
    private LinearLayout list;
    private TextView empty;
    private Skin.Palette p;

    /** 打开预设管理页的入口 Intent。 */
    public static Intent intent(Context context) {
        Intent i = new Intent(context, FocusPresetActivity.class);
        if (!(context instanceof Activity)) {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        return i;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Skin.applySecondaryWindow(this);
        setContentView(R.layout.activity_focus_presets);
        p = Skin.palette(this, Skin.currentTone(this));
        list = (LinearLayout) findViewById(R.id.preset_list);
        empty = (TextView) findViewById(R.id.preset_empty);
        TextView back = (TextView) findViewById(R.id.preset_back);
        back.setText(Lang.t("返回"));
        back.setOnClickListener(v -> finish());
        TextView title = (TextView) findViewById(R.id.preset_title);
        title.setText(Lang.t("专注预设"));
        TextView hint = (TextView) findViewById(R.id.preset_hint);
        hint.setText(Lang.t("保存常用的专注配置，下次一键使用；从预设开始仍会先确认并可修改。"));
        empty.setText(Lang.t("还没有保存的预设。\n开始专注前，在确认框里点“保存为预设”，常用配置就会留在这里。"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (list == null || empty == null) return;
        p = Skin.palette(this, Skin.currentTone(this));
        list.removeAllViews();
        List<FocusPresetStore.Preset> presets = FocusPresetStore.list(this);
        empty.setVisibility(presets.isEmpty() ? View.VISIBLE : View.GONE);
        Map<Long, String> categoryNames = new HashMap<>();
        try {
            for (Db.Category c : Db.get(this).categories()) {
                categoryNames.put(c.id, Lang.t(c.name));
            }
        } catch (Exception ignored) {
        }
        for (FocusPresetStore.Preset preset : presets) {
            list.addView(buildCard(preset, categoryNames));
        }
        Ui.bindPressAnimations(list);
    }

    private View buildCard(final FocusPresetStore.Preset preset, Map<Long, String> categoryNames) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.roundRect(p.cardFill, dp(20), p.cardBorder, dp(1)));
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(10);
        card.setLayoutParams(cardLp);

        TextView name = new TextView(this);
        name.setText(preset.name);
        name.setTextColor(p.ink);
        name.setTextSize(16f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(name);

        if (!TextUtils.isEmpty(preset.title) && !preset.title.equals(preset.name)) {
            TextView task = new TextView(this);
            task.setText(Lang.t("任务：") + preset.title);
            task.setTextColor(p.ink);
            task.setTextSize(13f);
            task.setMaxLines(2);
            task.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(5);
            card.addView(task, lp);
        }

        String categoryName = categoryNames.get(preset.categoryId);
        if (categoryName == null || categoryName.isEmpty()) categoryName = Lang.t("未分类");
        TextView meta = new TextView(this);
        meta.setText(FocusPresetStore.modeText(preset) + " · " + categoryName);
        meta.setTextColor(p.soft);
        meta.setTextSize(13f);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        metaLp.topMargin = dp(6);
        card.addView(meta, metaLp);

        TextView tags = new TextView(this);
        tags.setText(FocusPresetStore.lockLabel(preset) + " · "
                + FocusPresetStore.whitelistLabel(preset) + " · "
                + FocusPresetStore.ambientLabel(preset));
        tags.setTextColor(p.muted);
        tags.setTextSize(13f);
        tags.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams tagsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tagsLp.topMargin = dp(4);
        card.addView(tags, tagsLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10);

        TextView start = actionButton(Lang.t("开始专注"), true);
        start.setOnClickListener(v -> startPreset(preset));
        row.addView(start, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView delete = actionButton(Lang.t("删除"), false);
        LinearLayout.LayoutParams deleteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        deleteLp.leftMargin = dp(8);
        delete.setOnClickListener(v -> confirmDelete(preset));
        row.addView(delete, deleteLp);
        card.addView(row, rowLp);
        return card;
    }

    private TextView actionButton(String text, boolean primary) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(40));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        if (primary) {
            b.setTextColor(p.onAccent);
            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    new int[]{p.buttonStart, p.buttonEnd});
            bg.setCornerRadius(dp(16));
            b.setBackground(bg);
        } else {
            b.setTextColor(p.dark ? 0xFFFFBCB2 : getColor(R.color.danger));
            b.setBackground(Ui.roundRect(p.dark ? 0x33B5544A : 0xFFF9E9E7, dp(16),
                    p.dark ? 0x66B5544A : 0xFFF0D5D2, dp(1)));
        }
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private void startPreset(FocusPresetStore.Preset preset) {
        if (preset == null || TextUtils.isEmpty(preset.id)) return;
        try {
            startActivity(FocusPresetStore.quickStartIntent(this, preset.id));
        } catch (Exception e) {
            toast(Lang.t("无法打开开始前确认。"));
        }
    }

    private void confirmDelete(final FocusPresetStore.Preset preset) {
        if (preset == null) return;
        new AppDialog.Builder(this)
                .setTitle(Lang.t("删除预设"))
                .setMessage(Lang.t("确定删除“") + preset.name + Lang.t("”？删除后不影响已经进行的专注。"))
                .setNegativeButton(Lang.t("取消"), null)
                .setNeutralButton(Lang.t("删除"), (dialog, which) -> {
                    if (FocusPresetStore.delete(this, preset.id)) {
                        toast(Lang.t("已删除预设。"));
                        refresh();
                    } else {
                        toast(Lang.t("删除失败，请重试。"));
                    }
                })
                .show();
    }

    private int dp(int value) {
        return Util.dp(this, value);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
