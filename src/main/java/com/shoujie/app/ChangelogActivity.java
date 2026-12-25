package com.shoujie.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 关于页中的历次更新日志。 */
public class ChangelogActivity extends ShoujieActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Skin.applySecondaryWindow(this);
        final Skin.Palette p = Skin.palette(this, Skin.currentTone(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        col.setPadding(pad, dp(12), pad, dp(30));
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText(Lang.t("返回"));
        back.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_back_arrow, 0, 0, 0);
        back.setCompoundDrawablePadding(dp(2));
        back.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(p.accentText));
        back.setTextColor(p.accentText);
        back.setTextSize(15);
        back.setPadding(0, dp(8), dp(18), dp(8));
        back.setClickable(true);
        back.setFocusable(true);
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView title = new TextView(this);
        title.setText(Lang.t("更新日志"));
        title.setTextColor(p.ink);
        title.setTextSize(22);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView sub = new TextView(this);
        sub.setText((Lang.isEnglish() ? "Shoujie" : "守界") + " v"
                + Util.versionName(this) + Lang.t(" · 历次更新"));
        sub.setTextColor(p.muted);
        sub.setTextSize(13f);
        sub.setPadding(0, dp(2), 0, dp(8));
        col.addView(sub);

        String changelog = readAsset(Lang.isEnglish() ? "changelog_en.txt" : "changelog_zh.txt");
        boolean first = true;
        for (String block : changelog.split("\\n\\n")) {
            String value = block.trim();
            if (value.isEmpty()) continue;
            int nl = value.indexOf('\n');
            String heading = nl < 0 ? value : value.substring(0, nl).trim();
            String body = nl < 0 ? "" : value.substring(nl + 1).trim();
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.roundRect(p.cardFill, dp(20), p.cardBorder, dp(1)));
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            TextView head = new TextView(this);
            head.setText(heading);
            head.setTextColor(first ? p.accentText : p.ink);
            head.setTextSize(15f);
            head.setTypeface(Typeface.DEFAULT_BOLD);
            card.addView(head);
            if (!body.isEmpty()) {
                TextView content = new TextView(this);
                content.setText(body);
                content.setTextColor(p.soft);
                content.setTextSize(13f);
                content.setLineSpacing(dp(3), 1f);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.topMargin = dp(7);
                card.addView(content, blp);
            }
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(10);
            col.addView(card, clp);
            first = false;
        }

        setContentView(scroll);
        Ui.bindPressAnimations(scroll);
        Skin.applyAccentToView(this, scroll);
    }

    private String readAsset(String name) {
        try (InputStream in = getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "v" + Util.versionName(this);
        }
    }

    private int dp(int value) {
        return Util.dp(this, value);
    }
}
