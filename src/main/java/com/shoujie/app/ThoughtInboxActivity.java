package com.shoujie.app;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Park distracting thoughts during focus; review or clear them afterwards. */
public class ThoughtInboxActivity extends ShoujieActivity {
    private static final String EXTRA_FROM_FOCUS = "from_focus";

    private Skin.Palette palette;
    private EditText input;
    private LinearLayout list;
    private TextView countView;
    private boolean fromFocus;

    public static Intent intent(Context c) {
        return new Intent(c, ThoughtInboxActivity.class);
    }

    public static Intent captureIntent(Context c) {
        Intent i = intent(c);
        i.putExtra(EXTRA_FROM_FOCUS, true);
        return i;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Skin.applySecondaryWindow(this);
        palette = Skin.palette(this, Skin.currentTone(this));
        Intent i = getIntent();
        fromFocus = i != null && i.getBooleanExtra(EXTRA_FROM_FOCUS, false);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), dp(32));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = text(Lang.t("返回"), 15, palette.accentText);
        back.setPadding(0, dp(8), dp(18), dp(8));
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = text(Lang.t("念头暂存箱"), 24, palette.ink);
        title.setTypeface(Typeface.create("serif", Typeface.BOLD));
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        TextView intro = text(Lang.t("先把念头放在这里，不用马上处理。专注结束后再决定做不做。"), 14, palette.muted);
        intro.setPadding(0, dp(4), 0, dp(14));
        root.addView(intro);

        LinearLayout capture = card();
        input = new EditText(this);
        input.setHint(Lang.t("现在闪过什么念头？只写一句就够。"));
        input.setTextSize(16);
        input.setTextColor(palette.ink);
        input.setHintTextColor(palette.muted);
        input.setMaxLines(3);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(240)});
        input.setBackground(Ui.roundRect(palette.cardFill, dp(14), palette.cardBorder, dp(1)));
        input.setPadding(dp(12), dp(12), dp(12), dp(12));
        capture.addView(input);
        TextView add = action(fromFocus ? Lang.t("收好，继续专注") : Lang.t("收好这个念头"),
                palette.accent, palette.onAccent, v -> addThought());
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addLp.topMargin = dp(10);
        capture.addView(add, addLp);
        root.addView(capture);

        countView = text("", 13, palette.muted);
        countView.setPadding(dp(2), 0, 0, dp(8));
        root.addView(countView);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);
        setContentView(scroll);
        Ui.bindPressAnimations(scroll);
        Skin.applyAccentToView(this, scroll);
        refresh();
    }

    private void addThought() {
        String value = input.getText() == null ? "" : input.getText().toString().trim();
        if (!ThoughtInbox.add(this, value)) {
            Toast.makeText(this, Lang.t("写一句此刻的念头，再收好它。"), Toast.LENGTH_SHORT).show();
            return;
        }
        input.setText("");
        if (fromFocus) {
            Toast.makeText(this, Lang.t("念头已收好，回去继续专注吧。"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        refresh();
    }

    private void refresh() {
        List<ThoughtInbox.Item> items = ThoughtInbox.list(this);
        countView.setText(items.isEmpty() ? Lang.t("现在没有待处理的念头。")
                : Lang.t("还有 ") + items.size() + Lang.t(" 个念头，留到专注结束后再看。"));
        list.removeAllViews();
        if (items.isEmpty()) {
            TextView empty = text(Lang.t("专注时想到什么，就先放在这里。\n不打断，也不弄丢。"), 15, palette.muted);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(12), dp(30), dp(12), dp(30));
            list.addView(empty);
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        for (ThoughtInbox.Item item : items) {
            LinearLayout row = card();
            TextView body = text(item.text, 16, palette.ink);
            row.addView(body);
            TextView meta = text(fmt.format(new Date(item.createdAt)), 12, palette.muted);
            meta.setPadding(0, dp(6), 0, dp(8));
            row.addView(meta);
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            TextView done = smallAction(Lang.t("处理好了"), v -> {
                ThoughtInbox.remove(this, item.id);
                refresh();
            });
            TextView delete = smallAction(Lang.t("放下它"), v -> {
                ThoughtInbox.remove(this, item.id);
                refresh();
            });
            actions.addView(done);
            actions.addView(delete);
            row.addView(actions);
            list.addView(row);
        }
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(12));
        card.setBackground(Ui.roundRect(palette.cardFill, dp(20), palette.cardBorder, dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView text(String value, float sp, int color) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setLineSpacing(dp(2), 1f);
        return v;
    }

    private TextView action(String value, int bg, int fg, View.OnClickListener click) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(15);
        v.setGravity(Gravity.CENTER);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTextColor(fg);
        v.setPadding(dp(14), dp(11), dp(14), dp(11));
        v.setBackground(Ui.roundRect(bg, dp(16), 0, 0));
        v.setOnClickListener(click);
        return v;
    }

    private TextView smallAction(String value, View.OnClickListener click) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(14);
        v.setTextColor(palette.accentText);
        v.setPadding(0, dp(6), dp(20), dp(6));
        v.setOnClickListener(click);
        return v;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
