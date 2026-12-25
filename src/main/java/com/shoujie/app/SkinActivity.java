package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class SkinActivity extends ShoujieActivity {
    private static final int REQ_BG = 501;
    private static final int BG_CARD_HEIGHT = 156;
    private ScrollView scroll;
    private LinearLayout content;
    private View bgFade;
    private View bgModuleBody;
    private boolean animateBgModule;
    private boolean animateStyleSection;
    private boolean animateAccentSection;
    private int bgTab = -1;
    private boolean bgSolarTerms;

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
        content.setPadding(dp(18), dp(10), dp(18), dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout root = new FrameLayout(this);
        bgFade = new View(this);
        bgFade.setVisibility(View.GONE);
        root.addView(bgFade, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        Skin.applySecondaryWindow(this);
        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Skin.applySecondaryWindow(this);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BG && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) return;
            Drawable oldBg = currentWindowBackground();
            if (Skin.importCustomBackground(this, uri)) {
                showBgFade(oldBg);
                animateBgModule = true;
                rebuild();
                fadeBgOut();
                toast(Lang.t("已导入并应用背景。"));
            } else {
                toast(Lang.t("导入失败，请换一张图片。"));
            }
        }
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void rebuild() {
        int oldY = scroll == null ? 0 : scroll.getScrollY();
        content.removeAllViews();
        Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        buildHeader(p);
        buildStyleSection(p);
        buildBackgroundModule(p);
        buildAccentSection(p);
        buildSwitches(p);
        buildDone(p);
        Skin.applySecondaryWindow(this);
        Ui.bindPressAnimations(content);
        if (animateBgModule && bgModuleBody != null) {
            int level = Anim.level(this);
            if (level == Anim.SMOOTH) {
                bgModuleBody.setAlpha(0f);
                bgModuleBody.setTranslationY(0f);
                bgModuleBody.animate().alpha(1f)
                        .setDuration(Anim.duration(this, 220)).start();
            } else if (level == Anim.ELEGANT) {
                bgModuleBody.setAlpha(0f);
                bgModuleBody.setTranslationY(dp(14));
                bgModuleBody.setScaleX(0.98f);
                bgModuleBody.setScaleY(0.98f);
                bgModuleBody.animate().alpha(1f).translationY(0f)
                        .scaleX(1f).scaleY(1f)
                        .setInterpolator(new OvershootInterpolator(0.55f))
                        .setDuration(Anim.duration(this, 220)).start();
            } else if (level == Anim.STANDARD) {
                bgModuleBody.setAlpha(0.25f);
                bgModuleBody.setTranslationY(dp(10));
                bgModuleBody.animate().alpha(1f).translationY(0f)
                        .setDuration(Anim.duration(this, 220)).start();
            } else {
                bgModuleBody.setAlpha(1f);
                bgModuleBody.setTranslationY(0f);
            }
        }
        animateBgModule = false;
        if (scroll != null) scroll.post(() -> scroll.scrollTo(0, oldY));
    }

    private void buildHeader(Skin.Palette p) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText(Lang.t("返回"));
        back.setTextColor(p.accentText);
        back.setTextSize(14);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_back_arrow, 0, 0, 0);
        back.setCompoundDrawablePadding(dp(2));
        back.setPadding(0, dp(8), dp(8), dp(8));
        back.setClickable(true);
        back.setOnClickListener(v -> finish());
        row.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView title = new TextView(this);
        title.setText(Lang.t("皮肤"));
        title.setTextColor(p.ink);
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        row.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView reset = new TextView(this);
        reset.setText(Lang.t("恢复默认"));
        reset.setTextColor(p.accentText);
        reset.setTextSize(14);
        reset.setPadding(dp(8), dp(8), 0, dp(8));
        reset.setClickable(true);
        reset.setOnClickListener(v -> {
            Drawable oldBg = currentWindowBackground();
            Skin.reset(this);
            bgTab = 1;
            bgSolarTerms = false;
            showBgFade(oldBg);
            animateBgModule = true;
            rebuild();
            fadeBgOut();
        });
        row.addView(reset);
        content.addView(row);
    }

    private View cardWithImage(String title, Drawable drawable, boolean selected,
                               Skin.Palette p, int heightDp, View.OnClickListener onClick) {
        FrameLayout outer = new FrameLayout(this);
        outer.setBackground(Ui.roundRect(p.cardFill, dp(22), selected ? p.accent : p.cardBorder,
                selected ? dp(2) : dp(1)));
        outer.setPadding(dp(2), dp(2), dp(2), dp(2));
        outer.setClickable(true);
        outer.setFocusable(true);
        outer.setOnClickListener(onClick);
        outer.setLayoutParams(new LinearLayout.LayoutParams(
                0, dp(heightDp), 1f));
        FrameLayout inner = new FrameLayout(this);
        inner.setBackgroundColor(0xFF1A1A1A);
        outer.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Ui.roundClip(inner, dp(20));
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (drawable != null) image.setImageDrawable(drawable);
        inner.addView(image, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View shade = new View(this);
        GradientDrawable grad = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x99000000});
        shade.setBackground(grad);
        inner.addView(shade, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView label = new TextView(this);
        label.setText(title);
        label.setTextSize(13);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(Color.WHITE);
        label.setMaxLines(1);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setPadding(dp(9), dp(7), dp(9), dp(7));
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        inner.addView(label, llp);
        if (selected) {
            TextView check = new TextView(this);
            check.setText("✓");
            check.setTextColor(p.onAccent);
            check.setTextSize(13);
            check.setGravity(Gravity.CENTER);
            check.setBackground(Ui.oval(p.accent, p.onAccent, 0));
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(24), dp(24),
                    Gravity.TOP | Gravity.END);
            clp.topMargin = dp(8);
            clp.rightMargin = dp(8);
            inner.addView(check, clp);
        }
        return outer;
    }

    private void section(String text, Skin.Palette p) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(p.muted);
        tv.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(8);
        content.addView(tv, lp);
    }

    private void buildStyleSection(Skin.Palette p) {
        section(Lang.t("主页方案  ·  三种样式任选"), p);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            final int style = i;
            boolean selected = Skin.getStyle(this) == style;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setClickable(true);
            item.setFocusable(true);
            item.setOnClickListener(v -> {
                Skin.applyPreset(this, style);
                animateStyleSection = true;
                rebuild();
            });
            FrameLayout box = new FrameLayout(this);
            box.setBackground(Ui.roundRect(p.cardFill, dp(20),
                    selected ? p.accent : p.cardBorder, selected ? dp(2) : dp(1)));
            box.setPadding(dp(2), dp(2), dp(2), dp(2));
            HomeStylePreviewView preview = new HomeStylePreviewView(this, style);
            preview.setLayoutParams(new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(176)));
            Ui.roundClip(preview, dp(18));
            box.addView(preview);
            if (selected) {
                TextView check = new TextView(this);
                check.setText("✓");
                check.setTextColor(p.onAccent);
                check.setTextSize(13);
                check.setGravity(Gravity.CENTER);
                check.setBackground(Ui.oval(p.accent, p.onAccent, 0));
                FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(dp(24), dp(24),
                        Gravity.TOP | Gravity.END);
                clp.topMargin = dp(8);
                clp.rightMargin = dp(8);
                box.addView(check, clp);
            }
            item.addView(box, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView title = new TextView(this);
            title.setText(Lang.t(Skin.STYLE_TITLES[style]));
            title.setTextSize(13);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(selected ? p.accentText : p.ink);
            title.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = dp(6);
            item.addView(title, tlp);
            TextView desc = new TextView(this);
            desc.setText(Lang.t(Skin.STYLE_DESCS[style]));
            desc.setTextSize(11.5f);
            desc.setTextColor(p.muted);
            desc.setGravity(Gravity.CENTER);
            desc.setMaxLines(2);
            item.addView(desc, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) ilp.leftMargin = dp(6);
            row.addView(item, ilp);
        }
        content.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (animateStyleSection) {
            animateSectionRow(row);
            animateStyleSection = false;
        }
        TextView hint = new TextView(this);
        hint.setText(Lang.t("当前：") + Lang.t(Skin.STYLE_TITLES[Skin.getStyle(this)])
                + "（" + Lang.t(Skin.STYLE_DESCS[Skin.getStyle(this)]) + "）。\n"
                + Lang.t("三种方案都使用当前背景和强调色，只改变主页布局；切换方案不会再改动背景或配色。"));
        hint.setTextSize(11.5f);
        hint.setTextColor(p.muted);
        hint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = dp(7);
        content.addView(hint, hlp);
    }

    private void ensureBgTab() {
        if (bgTab >= 0) return;
        String base = Skin.getBgKey(this);
        if (Festival.isFestivalKey(base)) {
            bgTab = 2;
            bgSolarTerms = SolarTerms.isSolarTermTheme(Festival.themeOfKey(base));
        } else if (Skin.BG_CUSTOM.equals(base)) {
            bgTab = 0;
        } else {
            bgTab = 1;
        }
    }

    private void buildBackgroundModule(Skin.Palette p) {
        ensureBgTab();
        LinearLayout module = new LinearLayout(this);
        module.setOrientation(LinearLayout.VERTICAL);
        module.setBackground(Ui.roundRect(p.cardFill, dp(24), p.cardBorder, dp(1)));
        module.setPadding(dp(14), dp(14), dp(14), dp(14));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(Lang.t("背景选择"));
        title.setTextColor(p.ink);
        title.setTextSize(17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleRow.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView current = new TextView(this);
        current.setText(Lang.t("当前：") + Skin.bgTitle(this));
        current.setTextColor(p.muted);
        current.setTextSize(11.5f);
        titleRow.addView(current);
        module.addView(titleRow);

        View tabs = buildBgTabs(p);
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tabsLp.topMargin = dp(12);
        module.addView(tabs, tabsLp);

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        module.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        bgModuleBody = body;

        if (bgTab == 2) {
            View autoRow = buildBgAutoRow(p);
            LinearLayout.LayoutParams autoLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            autoLp.topMargin = dp(12);
            body.addView(autoRow, autoLp);
            String status = Festival.statusText(this);
            if (!status.isEmpty()) {
                TextView statusView = new TextView(this);
                statusView.setText(status);
                statusView.setTextColor(p.muted);
                statusView.setTextSize(11.5f);
                statusView.setLineSpacing(dp(2), 1f);
                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                slp.topMargin = dp(8);
                body.addView(statusView, slp);
            }
            View filter = buildBgFestivalFilter(p);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            flp.topMargin = dp(10);
            body.addView(filter, flp);
        }

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(14);
        body.addView(grid, glp);
        if (bgTab == 0) buildBgMyGrid(grid, p);
        else if (bgTab == 1) buildBgNatureGrid(grid, p);
        else buildBgFestivalGrid(grid, p);

        if (bgTab == 0) {
            TextView note = new TextView(this);
            note.setText(Lang.t("从相册导入的背景只保存在本机。"));
            note.setTextColor(p.muted);
            note.setTextSize(11.5f);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(10);
            body.addView(note, nlp);
        }

        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(10);
        content.addView(module, mlp);
    }

    private View buildBgTabs(Skin.Palette p) {
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackground(Ui.roundRect(p.chipFill, dp(20), 0, 0));
        tabs.setPadding(dp(3), dp(3), dp(3), dp(3));
        String[] labels = {Lang.t("我的"), Lang.t("自然"), Lang.t("节日")};
        for (int i = 0; i < 3; i++) {
            final int index = i;
            TextView tab = new TextView(this);
            tab.setText(labels[i]);
            tab.setTextSize(13);
            tab.setGravity(Gravity.CENTER);
            tab.setPadding(0, dp(8), 0, dp(8));
            tab.setTextColor(index == bgTab ? p.onAccent : p.muted);
            if (index == bgTab) {
                tab.setTypeface(Typeface.DEFAULT_BOLD);
                tab.setBackground(Ui.roundRect(p.accent, dp(17), 0, 0));
            } else {
                tab.setBackgroundColor(Color.TRANSPARENT);
            }
            tab.setClickable(true);
            tab.setFocusable(true);
            tab.setOnClickListener(v -> {
                if (bgTab == index) return;
                bgTab = index;
                animateBgModule = true;
                rebuild();
            });
            tabs.addView(tab, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return tabs;
    }

    private View buildBgAutoRow(Skin.Palette p) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(Lang.t("节日/节气自动切换"));
        title.setTextColor(p.ink);
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(title);
        TextView desc = new TextView(this);
        desc.setText(Lang.t("节日/节气当天自动换用对应的暗夜/明亮像素背景，次日恢复；手动更换背景后，当天不再自动覆盖。"));
        desc.setTextColor(p.muted);
        desc.setTextSize(11.5f);
        desc.setLineSpacing(dp(2), 1f);
        desc.setMaxLines(3);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(2);
        text.addView(desc, dlp);
        row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = themedSwitch(p);
        sw.setChecked(Festival.autoEnabled(this));
        sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Festival.setAutoEnabled(this, isChecked);
            animateBgModule = true;
            rebuild();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        row.addView(sw, slp);
        return row;
    }

    private View buildBgFestivalFilter(Skin.Palette p) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView festivals = bgFilterPill(Lang.t("节日") + " " + Festival.THEME_KEYS.length,
                !bgSolarTerms, p, () -> {
                    bgSolarTerms = false;
                    animateBgModule = true;
                    rebuild();
                });
        TextView terms = bgFilterPill(Lang.t("节气") + " " + SolarTerms.KEYS.length,
                bgSolarTerms, p, () -> {
                    bgSolarTerms = true;
                    animateBgModule = true;
                    rebuild();
                });
        row.addView(festivals);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(8);
        row.addView(terms, lp);
        return row;
    }

    private TextView bgFilterPill(String text, boolean active, Skin.Palette p, Runnable onClick) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11.5f);
        tv.setTextColor(active ? p.accentText : p.muted);
        tv.setTypeface(active ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        tv.setPadding(dp(12), dp(6), dp(12), dp(6));
        tv.setBackground(Ui.roundRect(active ? p.accentSoft : p.chipFill, dp(13),
                active ? Skin.withAlpha(p.accentText, 0x66) : 0, active ? dp(1) : 0));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(v -> onClick.run());
        return tv;
    }

    private void addBgCardRow(LinearLayout parent, java.util.ArrayList<View> cards, int topMargin) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int j = 0; j < 3; j++) {
            if (j < cards.size()) {
                View card = cards.get(j);
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
                if (lp == null) lp = new LinearLayout.LayoutParams(0, dp(BG_CARD_HEIGHT), 1f);
                if (j > 0) lp.leftMargin = dp(8);
                row.addView(card, lp);
            } else {
                View space = new View(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, dp(BG_CARD_HEIGHT), 1f);
                if (j > 0) lp.leftMargin = dp(8);
                row.addView(space, lp);
            }
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = topMargin;
        parent.addView(row, rlp);
    }

    private void addBgGrid(LinearLayout grid, java.util.List<String> keys,
                           java.util.List<String> labels, String selectedKey, Skin.Palette p) {
        for (int i = 0; i < keys.size(); i += 3) {
            java.util.ArrayList<View> row = new java.util.ArrayList<>();
            for (int j = 0; j < 3 && i + j < keys.size(); j++) {
                final String key = keys.get(i + j);
                boolean selected = key.equals(selectedKey);
                Drawable thumb = Skin.thumbnailDrawable(this, key);
                View card = cardWithImage(labels.get(i + j), thumb, selected, p, BG_CARD_HEIGHT,
                        v -> selectBackground(key));
                row.add(card);
            }
            addBgCardRow(grid, row, i == 0 ? 0 : dp(10));
        }
    }

    private View buildBgImportTile(Skin.Palette p) {
        FrameLayout tile = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.chipFill);
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1), Skin.withAlpha(p.accentText, 0x66), dp(5), dp(4));
        tile.setBackground(bg);
        tile.setClickable(true);
        tile.setFocusable(true);
        tile.setOnClickListener(v -> openImagePicker());
        tile.setLayoutParams(new LinearLayout.LayoutParams(0, dp(BG_CARD_HEIGHT), 1f));
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_photo);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(p.accentText));
        inner.addView(icon, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView label = new TextView(this);
        label.setText(Lang.t(Skin.customFile(this).exists() ? "更换一张背景" : "从相册导入一张背景"));
        label.setTextColor(p.ink);
        label.setTextSize(11.5f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        llp.topMargin = dp(7);
        llp.leftMargin = dp(6);
        llp.rightMargin = dp(6);
        inner.addView(label, llp);
        tile.addView(inner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return tile;
    }

    private View buildBgImportFullRow(Skin.Palette p) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.chipFill);
        bg.setCornerRadius(dp(22));
        bg.setStroke(dp(1), Skin.withAlpha(p.accentText, 0x66), dp(5), dp(4));
        card.setBackground(bg);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> openImagePicker());
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_photo);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(p.accentText));
        icon.setPadding(dp(9), dp(9), dp(9), dp(9));
        icon.setBackground(Ui.oval(p.accentSoft, 0, 0));
        card.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = dp(12);
        card.addView(info, ilp);
        TextView title = new TextView(this);
        title.setText(Lang.t("从相册导入一张背景"));
        title.setTextColor(p.ink);
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(title);
        TextView desc = new TextView(this);
        desc.setText(Lang.t("主界面、计时页和锁屏共用；图片只保存在本机"));
        desc.setTextColor(p.muted);
        desc.setTextSize(11.5f);
        desc.setMaxLines(2);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(3);
        info.addView(desc, dlp);
        return card;
    }

    private void buildBgMyGrid(LinearLayout grid, Skin.Palette p) {
        boolean hasCustom = Skin.customFile(this).exists();
        if (hasCustom) {
            java.util.ArrayList<View> row = new java.util.ArrayList<>();
            String base = Skin.getBgKey(this);
            View custom = cardWithImage(Lang.t("我的图片"),
                    Skin.thumbnailDrawable(this, Skin.BG_CUSTOM),
                    Skin.BG_CUSTOM.equals(base), p, BG_CARD_HEIGHT,
                    v -> selectBackground(Skin.BG_CUSTOM));
            row.add(custom);
            row.add(buildBgImportTile(p));
            addBgCardRow(grid, row, 0);
        } else {
            grid.addView(buildBgImportFullRow(p), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void buildBgNatureGrid(LinearLayout grid, Skin.Palette p) {
        java.util.List<String> keys = new java.util.ArrayList<>();
        java.util.List<String> labels = new java.util.ArrayList<>();
        for (int i = 0; i < Skin.BG_KEYS.length; i++) {
            keys.add(Skin.BG_KEYS[i]);
            labels.add(Lang.t(Skin.BG_NAMES[i]));
        }
        String base = Skin.getBgKey(this);
        addBgGrid(grid, keys, labels, base, p);
    }

    private void buildBgFestivalGrid(LinearLayout grid, Skin.Palette p) {
        java.util.List<String> keys = new java.util.ArrayList<>();
        java.util.List<String> labels = new java.util.ArrayList<>();
        String base = Skin.getBgKey(this);
        String[] themes = bgSolarTerms ? SolarTerms.KEYS : Festival.THEME_KEYS;
        for (int i = 0; i < themes.length; i++) {
            String theme = themes[i];
            keys.add(Festival.effectiveKey(this, theme));
            labels.add(bgSolarTerms ? Lang.t(SolarTerms.NAMES[i]) : Festival.title(this, theme));
        }
        addBgGrid(grid, keys, labels, base, p);
    }

    private Drawable currentWindowBackground() {
        if (getWindow() == null) return null;
        return getWindow().getDecorView().getBackground();
    }

    private void showBgFade(Drawable old) {
        if (bgFade == null || old == null) return;
        if (Anim.level(this) < Anim.STANDARD) {
            bgFade.animate().cancel();
            bgFade.setVisibility(View.GONE);
            bgFade.setBackground(null);
            return;
        }
        bgFade.animate().cancel();
        bgFade.setBackground(old);
        bgFade.setAlpha(1f);
        bgFade.setVisibility(View.VISIBLE);
    }

    private void fadeBgOut() {
        if (bgFade == null || bgFade.getVisibility() != View.VISIBLE) return;
        bgFade.animate().alpha(0f)
                .setDuration(Anim.duration(this, 240)).withEndAction(() -> {
            bgFade.setVisibility(View.GONE);
            bgFade.setBackground(null);
        }).start();
    }

    private void selectBackground(String key) {
        if (key == null) return;
        Drawable oldBg = currentWindowBackground();
        Skin.setBgKey(this, key);
        showBgFade(oldBg);
        animateBgModule = true;
        rebuild();
        fadeBgOut();
    }

    private void buildBackgroundSection(Skin.Palette p) {
        section(Lang.t("自然背景"), p);
        java.util.List<String> keys = new java.util.ArrayList<>();
        java.util.List<String> names = new java.util.ArrayList<>();
        for (int i = 0; i < Skin.BG_KEYS.length; i++) {
            keys.add(Skin.BG_KEYS[i]);
            names.add(Lang.t(Skin.BG_NAMES[i]));
        }
        if (Skin.customFile(this).exists()) {
            keys.add(Skin.BG_CUSTOM);
            names.add(Lang.t("我的图片"));
        }
        for (int i = 0; i < keys.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = 0; j < 2; j++) {
                int index = i + j;
                if (index >= keys.size()) {
                    View space = new View(this);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(136), 1f);
                    if (j > 0) lp.leftMargin = dp(10);
                    row.addView(space, lp);
                    continue;
                }
                String key = keys.get(index);
                Drawable bg = Skin.thumbnailDrawable(this, key);
                View card = cardWithImage(names.get(index), bg,
                        Skin.getBgKey(this).equals(key), p, 136,
                        v -> {
                            Skin.setBgKey(this, key);
                            rebuild();
                        });
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
                if (j > 0) lp.leftMargin = dp(10);
                row.addView(card);
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rlp.topMargin = dp(10);
            content.addView(row, rlp);
        }
    }

    private void buildFestivalSection(Skin.Palette p) {
        section(Lang.t("节日像素皮肤"), p);
        switchRow(Lang.t("节日自动切换"),
                Lang.t("节日当天自动换用对应的暗夜/明亮像素背景，次日恢复；手动更换背景后，当天不再自动覆盖。"),
                Festival.autoEnabled(this),
                (buttonView, isChecked) -> {
                    Festival.setAutoEnabled(this, isChecked);
                    rebuild();
                }, p);
        String status = Festival.statusText(this);
        if (!status.isEmpty()) {
            TextView statusView = new TextView(this);
            statusView.setText(status);
            statusView.setTextColor(p.muted);
            statusView.setTextSize(11.5f);
            statusView.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(8);
            content.addView(statusView, slp);
        }
        TextView themes = new TextView(this);
        themes.setText(Lang.t("九款主题：圣诞 · 万圣 · 元旦 · 春节 · 中秋 · 端午 · 七夕 · 国庆 · 生日"));
        themes.setTextColor(p.muted);
        themes.setTextSize(11.5f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(10);
        content.addView(themes, tlp);

        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setClipToPadding(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        boolean dark = Skin.isDarkMode(this);
        for (String theme : Festival.THEME_KEYS) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            String key = Festival.PREFIX + theme + (dark ? ":dark" : ":bright");
            Bitmap bmp = Skin.loadBackgroundBitmap(this, key, dp(85));
            if (bmp != null) image.setImageBitmap(bmp);
            Ui.roundClip(image, dp(12));
            item.addView(image, new LinearLayout.LayoutParams(dp(84), dp(176)));
            TextView label = new TextView(this);
            label.setText(Festival.title(this, theme));
            label.setTextColor(p.ink);
            label.setTextSize(11.5f);
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            llp.topMargin = dp(5);
            item.addView(label, llp);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (row.getChildCount() > 0) ilp.leftMargin = dp(10);
            row.addView(item, ilp);
        }
        strip.addView(row);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        content.addView(strip, slp);
    }

    private void buildAccentSection(Skin.Palette p) {
        section(Lang.t("强调色"), p);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int current = Skin.getAccentIndex(this);
        for (int i = 0; i < Skin.ACCENT_COLORS.length; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setFocusable(true);
            item.setPadding(dp(1), dp(2), dp(1), dp(2));
            View dot = new View(this);
            boolean selected = i == current;
            dot.setBackground(Ui.oval(Skin.ACCENT_COLORS[i],
                    selected ? p.ink : Color.TRANSPARENT, selected ? dp(2) : 0));
            int size = selected ? dp(32) : dp(28);
            item.addView(dot, new LinearLayout.LayoutParams(size, size));
            TextView name = new TextView(this);
            name.setText(Lang.t(Skin.ACCENT_NAMES[i]));
            name.setTextSize(11.5f);
            name.setTextColor(selected ? p.accentText : p.muted);
            name.setMaxLines(1);
            name.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(3);
            item.addView(name, nlp);
            item.setOnClickListener(v -> {
                Skin.setAccentIndex(this, index);
                animateAccentSection = true;
                rebuild();
            });
            row.addView(item, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        content.addView(row);
        if (animateAccentSection) {
            animateSectionRow(row);
            animateAccentSection = false;
        }
    }

    private void animateSectionRow(View row) {
        int level = Anim.level(this);
        if (level == Anim.OFF) {
            row.setAlpha(1f);
            row.setTranslationY(0f);
            return;
        }
        if (level == Anim.SMOOTH) {
            row.setAlpha(0f);
            row.setTranslationY(0f);
            row.animate().alpha(1f)
                    .setDuration(Anim.duration(this, 180)).start();
            return;
        }
        if (level == Anim.ELEGANT) {
            row.setAlpha(0f);
            row.setTranslationY(dp(14));
            row.setScaleX(0.97f);
            row.setScaleY(0.97f);
            row.animate().alpha(1f).translationY(0f)
                    .scaleX(1f).scaleY(1f)
                    .setInterpolator(new OvershootInterpolator(0.55f))
                    .setDuration(Anim.duration(this, 180)).start();
            return;
        }
        row.setAlpha(0.45f);
        row.setTranslationY(dp(8));
        row.animate().alpha(1f).translationY(0f)
                .setDuration(Anim.duration(this, 180)).start();
    }

    private void buildCustomSection(Skin.Palette p) {
        section(Lang.t("自定义背景"), p);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.roundRect(p.cardFill, dp(22), p.cardBorder, dp(1)));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> openImagePicker());
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_photo);
        icon.setImageTintList(android.content.res.ColorStateList.valueOf(p.accentText));
        icon.setPadding(dp(9), dp(9), dp(9), dp(9));
        icon.setBackground(Ui.oval(p.accentSoft, 0, 0));
        card.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        ilp.leftMargin = dp(12);
        card.addView(info, ilp);
        TextView title = new TextView(this);
        title.setText(Skin.customFile(this).exists() ? Lang.t("更换一张背景") : Lang.t("从相册导入一张背景"));
        title.setTextColor(p.ink);
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(title);
        TextView desc = new TextView(this);
        desc.setText(Lang.t("主界面、计时页和锁屏共用；图片只保存在本机"));
        desc.setTextColor(p.muted);
        desc.setTextSize(11.5f);
        desc.setMaxLines(2);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(3);
        info.addView(desc, dlp);
        content.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private Switch themedSwitch(Skin.Palette p) {
        Switch sw = new Switch(this);
        sw.setTextSize(14);
        sw.setTextColor(p.ink);
        int[][] states = new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}};
        android.content.res.ColorStateList thumb = new android.content.res.ColorStateList(states,
                new int[]{p.accent, 0xFFBFBFBF});
        android.content.res.ColorStateList track = new android.content.res.ColorStateList(states,
                new int[]{Skin.withAlpha(p.accent, 0x80), 0x55888888});
        sw.setThumbTintList(thumb);
        sw.setTrackTintList(track);
        return sw;
    }

    private void switchRow(String label, String desc, boolean checked,
                           Switch.OnCheckedChangeListener listener, Skin.Palette p) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(Ui.roundRect(p.cardFill, dp(18), p.cardBorder, dp(1)));
        row.setPadding(dp(14), dp(12), dp(14), dp(8));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(p.ink);
        tv.setTextSize(14);
        top.addView(tv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = themedSwitch(p);
        sw.setChecked(checked);
        sw.setOnCheckedChangeListener(listener);
        top.addView(sw);
        row.addView(top);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(p.muted);
        d.setTextSize(11.5f);
        d.setMaxLines(2);
        row.addView(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        content.addView(row, lp);
    }

    private void choiceRow(String label, String desc, String value,
                           View.OnClickListener listener, Skin.Palette p) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(Ui.roundRect(p.cardFill, dp(18), p.cardBorder, dp(1)));
        row.setPadding(dp(14), dp(12), dp(14), dp(10));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(listener);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(p.ink);
        tv.setTextSize(14);
        top.addView(tv, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView val = new TextView(this);
        val.setText(value);
        val.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_right, 0);
        val.setCompoundDrawablePadding(dp(4));
        val.setTextColor(p.accentText);
        val.setTextSize(13);
        top.addView(val);
        row.addView(top);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextColor(p.muted);
        d.setTextSize(11.5f);
        d.setMaxLines(2);
        row.addView(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        content.addView(row, lp);
    }

    private void buildSwitches(Skin.Palette p) {
        section(Lang.t("主题与同步"), p);
        choiceRow(Lang.t("深色模式"),
                Lang.t("浅色、深色或跟随系统；全应用、弹窗、组件和锁机页会一起切换。"),
                Skin.darkModeLabel(this), v -> Ui.showDarkModeChooser(this), p);
        switchRow(Lang.t("锁屏同步使用这张背景"),
                Lang.t("关闭后锁屏页面会回到默认深色背景。"),
                Skin.isLockSync(this),
                (buttonView, isChecked) -> Skin.setLockSync(this, isChecked), p);
    }

    private void buildDone(Skin.Palette p) {
        TextView done = new TextView(this);
        done.setText(Lang.t("保存并使用"));
        done.setTextColor(p.onAccent);
        done.setTextSize(15);
        done.setTypeface(Typeface.DEFAULT_BOLD);
        done.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{p.buttonStart, p.buttonEnd});
        bg.setCornerRadius(dp(22));
        done.setBackground(bg);
        done.setPadding(dp(20), dp(12), dp(20), dp(12));
        done.setClickable(true);
        done.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(22);
        content.addView(done, lp);
    }

    private void openImagePicker() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(i, REQ_BG);
        } catch (Exception e) {
            toast(Lang.t("无法打开相册。"));
        }
    }
}
