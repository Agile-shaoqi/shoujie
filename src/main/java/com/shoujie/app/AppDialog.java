package com.shoujie.app;

import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 守界统一弹窗。所有设置、确认、下拉选择都走这里，避免系统 AlertDialog 的
 * 白色直角矩形、默认绿色按钮和不统一的列表样式。
 */
public final class AppDialog extends Dialog {
    private final Builder builder;
    private final Skin.Palette p;
    private final int dialogWidthPx;

    private AppDialog(Context context, Builder b) {
        super(context, R.style.AppDialogTheme);
        this.builder = b;
        this.p = paletteFor(context);
        dialogWidthPx = widthPx(context);
        setCancelable(b.cancelable);
        setCanceledOnTouchOutside(b.cancelable);
        int level = Anim.level(context);
        int animStyle = level == Anim.OFF ? R.style.AppDialogAnimationOff
                : level == Anim.SMOOTH ? R.style.AppDialogAnimationSmooth
                : level == Anim.ELEGANT ? R.style.AppDialogAnimationElegant
                : R.style.AppDialogAnimation;
        Window window = getWindow();
        if (window != null) window.setWindowAnimations(animStyle);
        build();
    }

    public static int widthPx(Context context) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        return Math.min(dm.widthPixels - dp(context, 36), dp(context, 420));
    }

    public static Skin.Palette paletteFor(Context context) {
        Context c = context;
        while (c instanceof ContextWrapper) {
            if (c instanceof MainActivity) return ((MainActivity) c).dialogPalette();
            Context base = ((ContextWrapper) c).getBaseContext();
            if (base == null || base == c) break;
            c = base;
        }
        if (c instanceof MainActivity) return ((MainActivity) c).dialogPalette();
        return Skin.palette(context, Skin.currentTone(context));
    }

    public static int dp(Context c, int v) {
        return Util.dp(c, v);
    }

    public static int fieldFill(Skin.Palette p) {
        return p.dark ? 0xFF0C1815 : 0xFFF3F0E7;
    }

    public static int fieldBorder(Skin.Palette p) {
        return p.dark ? 0x33FFFFFF : 0x1F1E2926;
    }

    private static int surfaceFill(Skin.Palette p) {
        return Skin.withAlpha(p.cardFill, p.dark ? 0xF2 : 0xFA);
    }

    private static int surfaceBorder(Skin.Palette p) {
        return p.cardBorder;
    }

    /** 圆角输入框。 */
    public static EditText input(Context c, Skin.Palette p, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextColor(p.ink);
        e.setHintTextColor(p.muted);
        e.setTextSize(15);
        e.setBackground(Ui.roundRect(fieldFill(p), dp(c, 14), fieldBorder(p), dp(c, 1)));
        e.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        e.setHighlightColor(Skin.withAlpha(p.accent, 0x55));
        return e;
    }

    /** 可点击的选择字段（分类、日期、时间）。 */
    public static TextView field(Context c, Skin.Palette p, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextColor(p.ink);
        tv.setTextSize(15);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setPadding(dp(c, 14), dp(c, 12), dp(c, 12), dp(c, 12));
        tv.setBackground(Ui.roundRect(fieldFill(p), dp(c, 14), fieldBorder(p), dp(c, 1)));
        tv.setCompoundDrawablesWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0);
        tv.setCompoundDrawablePadding(dp(c, 6));
        tv.setCompoundDrawableTintList(ColorStateList.valueOf(p.accentText));
        tv.setMaxLines(1);
        tv.setEllipsize(mTextEllipsize());
        tv.setClickable(true);
        tv.setFocusable(true);
        return tv;
    }

    private static android.text.TextUtils.TruncateAt mTextEllipsize() {
        return android.text.TextUtils.TruncateAt.END;
    }

    /** 表单小标签。 */
    public static TextView label(Context c, Skin.Palette p, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(13f);
        tv.setTextColor(p.muted);
        tv.setPadding(0, 0, 0, dp(c, 4));
        return tv;
    }

    /** 说明文字。 */
    public static TextView note(Context c, Skin.Palette p, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(13);
        tv.setTextColor(p.muted);
        tv.setLineSpacing(dp(c, 2), 1f);
        return tv;
    }

    /** 使用当前皮肤强调色的开关。 */
    public static Switch toggle(Context c, Skin.Palette p, String text) {
        Switch sw = new Switch(c);
        sw.setText(text);
        sw.setTextColor(p.ink);
        sw.setTextSize(14);
        int[][] states = new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}};
        sw.setThumbTintList(new ColorStateList(states,
                new int[]{p.accent, 0xFFBFC3BE}));
        sw.setTrackTintList(new ColorStateList(states,
                new int[]{Skin.withAlpha(p.accent, 0x80), 0x55888888}));
        return sw;
    }

    private void build() {
        final Context c = getContext();
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(c, 22), dp(c, 20), dp(c, 22), dp(c, 18));
        card.setBackground(Ui.roundRect(surfaceFill(p), dp(c, 28),
                surfaceBorder(p), dp(c, 1)));

        if (!TextUtils.isEmpty(builder.title)) {
            TextView title = new TextView(c);
            title.setText(builder.title);
            title.setTextColor(p.ink);
            title.setTextSize(20);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setLineSpacing(dp(c, 1), 1f);
            title.setMaxLines(4);
            card.addView(title, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        View content = buildContent(c);
        if (content != null) {
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = TextUtils.isEmpty(builder.title) ? 0 : dp(c, 10);
            card.addView(content, clp);
        }

        LinearLayout buttons = buildButtons(c);
        if (buttons != null) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = dp(c, 16);
            card.addView(buttons, blp);
        }

        Ui.bindPressAnimations(card);
        setContentView(card, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(p.dark ? 0.55f : 0.34f);
            w.setGravity(Gravity.CENTER);
            w.setLayout(dialogWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private View buildContent(Context c) {
        boolean hasMessage = !TextUtils.isEmpty(builder.message);
        boolean hasView = builder.view != null;
        boolean hasItems = builder.items != null;
        if (!hasMessage && !hasView && !hasItems) return null;

        LinearLayout body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);

        if (hasMessage) {
            TextView msg = new TextView(c);
            msg.setText(builder.message);
            msg.setTextColor(p.soft);
            msg.setTextSize(14f);
            msg.setLineSpacing(dp(c, 4), 1f);
            body.addView(msg, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (hasView) {
            if (hasMessage) {
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                vlp.topMargin = dp(c, 12);
                body.addView(builder.view, vlp);
            } else {
                body.addView(builder.view, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
        if (hasItems) {
            if (hasMessage || hasView) {
                View gap = new View(c);
                body.addView(gap, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 12)));
            }
            for (int i = 0; i < builder.items.length; i++) {
                final int pos = i;
                boolean selected = builder.singleChoice && i == builder.checked;
                TextView row = new TextView(c);
                row.setText(builder.items[i]);
                row.setTextSize(15);
                row.setTextColor(selected ? p.onAccent : p.ink);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
                row.setBackground(Ui.roundRect(selected ? p.accent : fieldFill(p),
                        dp(c, 16), selected ? p.accent : fieldBorder(p), dp(c, 1)));
                row.setMaxLines(4);
                row.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.setClickable(true);
                row.setFocusable(true);
                row.setOnClickListener(v -> {
                    if (builder.singleChoice) {
                        if (builder.choiceListener != null) {
                            builder.choiceListener.onClick(AppDialog.this, pos);
                        }
                    } else if (builder.itemsListener != null) {
                        builder.itemsListener.onClick(AppDialog.this, pos);
                    }
                    dismiss();
                });
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = i == 0 ? 0 : dp(c, 7);
                body.addView(row, rlp);
            }
        }

        MaxHeightScrollView scroll = new MaxHeightScrollView(c);
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        scroll.setMaxHeight((int) (dm.heightPixels * 0.55f));
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private LinearLayout buildButtons(Context c) {
        List<Action> actions = new ArrayList<>();
        if (!TextUtils.isEmpty(builder.neutralText)) {
            actions.add(new Action(builder.neutralText, builder.neutralListener,
                    builder.neutralAutoDismiss, DialogInterface.BUTTON_NEUTRAL, false));
        }
        if (!TextUtils.isEmpty(builder.negativeText)) {
            actions.add(new Action(builder.negativeText, builder.negativeListener,
                    builder.negativeAutoDismiss, DialogInterface.BUTTON_NEGATIVE, true));
        }
        if (!TextUtils.isEmpty(builder.positiveText)) {
            actions.add(new Action(builder.positiveText, builder.positiveListener,
                    builder.positiveAutoDismiss, DialogInterface.BUTTON_POSITIVE, true));
        }
        if (actions.isEmpty()) return null;

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (actions.size() == 1) row.setGravity(Gravity.END);
        int gap = dp(c, 8);
        int innerWidth = dialogWidthPx - dp(c, 44);
        int perWidth = Math.max(dp(c, 40),
                (innerWidth - gap * (actions.size() - 1)) / actions.size());
        for (int i = 0; i < actions.size(); i++) {
            Action a = actions.get(i);
            TextView b = new TextView(c);
            b.setText(a.label);
            b.setTextSize(14);
            b.setTypeface(Typeface.DEFAULT_BOLD);
            b.setGravity(Gravity.CENTER);
            b.setMaxLines(1);
            b.setEllipsize(android.text.TextUtils.TruncateAt.END);
            b.setMinHeight(dp(c, 46));
            b.setPadding(dp(c, 9), dp(c, 9), dp(c, 9), dp(c, 9));
            b.setClickable(true);
            b.setFocusable(true);
            if (a.which == DialogInterface.BUTTON_POSITIVE) {
                GradientDrawable bg = new GradientDrawable(
                        GradientDrawable.Orientation.TL_BR,
                        new int[]{p.buttonStart, p.buttonEnd});
                bg.setCornerRadius(dp(c, 18));
                b.setBackground(bg);
                b.setTextColor(p.onAccent);
            } else if (a.which == DialogInterface.BUTTON_NEUTRAL) {
                int dangerText = p.dark ? 0xFFFFBCB2 : c.getColor(R.color.danger);
                b.setTextColor(dangerText);
                b.setBackground(Ui.roundRect(
                        p.dark ? 0x33B5544A : 0xFFF9E9E7, dp(c, 18),
                        p.dark ? 0x66B5544A : 0xFFF0D5D2, dp(c, 1)));
            } else {
                b.setTextColor(p.ink);
                b.setBackground(Ui.roundRect(fieldFill(p), dp(c, 18),
                        fieldBorder(p), dp(c, 1)));
            }
            Ui.fitTextSize(b, 10.5f, 14f, perWidth);
            b.setOnClickListener(v -> {
                if (a.listener != null) a.listener.onClick(AppDialog.this, a.which);
                if (a.autoDismiss) dismiss();
            });
            LinearLayout.LayoutParams lp;
            if (actions.size() == 1) {
                lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            } else {
                lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i > 0) lp.leftMargin = gap;
            }
            row.addView(b, lp);
        }
        return row;
    }

    private static final class Action {
        final CharSequence label;
        final DialogInterface.OnClickListener listener;
        final boolean autoDismiss;
        final int which;
        final boolean secondary;

        Action(CharSequence label, DialogInterface.OnClickListener listener,
               boolean autoDismiss, int which, boolean secondary) {
            this.label = label;
            this.listener = listener;
            this.autoDismiss = autoDismiss;
            this.which = which;
            this.secondary = secondary;
        }
    }

    private static final class MaxHeightScrollView extends ScrollView {
        private int maxHeight;

        MaxHeightScrollView(Context c) {
            super(c);
        }

        void setMaxHeight(int h) {
            maxHeight = h;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeight <= 0) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec);
                return;
            }
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            int size = MeasureSpec.getSize(heightMeasureSpec);
            if (mode == MeasureSpec.UNSPECIFIED || size <= 0) {
                size = maxHeight;
            } else {
                size = Math.min(size, maxHeight);
            }
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(size, MeasureSpec.AT_MOST));
        }
    }

    public static final class Builder {
        private final Context context;
        private CharSequence title;
        private CharSequence message;
        private View view;
        private CharSequence[] items;
        private CharSequence[] choiceItems;
        private DialogInterface.OnClickListener itemsListener;
        private DialogInterface.OnClickListener choiceListener;
        private boolean singleChoice;
        private int checked;
        private CharSequence positiveText;
        private CharSequence negativeText;
        private CharSequence neutralText;
        private DialogInterface.OnClickListener positiveListener;
        private DialogInterface.OnClickListener negativeListener;
        private DialogInterface.OnClickListener neutralListener;
        private boolean positiveAutoDismiss = true;
        private boolean negativeAutoDismiss = true;
        private boolean neutralAutoDismiss = true;
        private boolean cancelable = true;

        public Builder(Context context) {
            this.context = context;
        }

        public Builder setTitle(CharSequence title) {
            this.title = title;
            return this;
        }

        public Builder setMessage(CharSequence message) {
            this.message = message;
            return this;
        }

        public Builder setView(View view) {
            this.view = view;
            return this;
        }

        public Builder setItems(CharSequence[] items, DialogInterface.OnClickListener listener) {
            this.items = items;
            this.itemsListener = listener;
            this.singleChoice = false;
            return this;
        }

        public Builder setSingleChoiceItems(CharSequence[] items, int checked,
                                            DialogInterface.OnClickListener listener) {
            this.choiceItems = items;
            this.checked = checked;
            this.choiceListener = listener;
            this.singleChoice = true;
            this.items = items;
            return this;
        }

        public Builder setPositiveButton(CharSequence text, DialogInterface.OnClickListener listener) {
            return setPositiveButton(text, listener, true);
        }

        public Builder setPositiveButton(CharSequence text, DialogInterface.OnClickListener listener,
                                         boolean autoDismiss) {
            this.positiveText = text;
            this.positiveListener = listener;
            this.positiveAutoDismiss = autoDismiss;
            return this;
        }

        public Builder setNegativeButton(CharSequence text, DialogInterface.OnClickListener listener) {
            return setNegativeButton(text, listener, true);
        }

        public Builder setNegativeButton(CharSequence text, DialogInterface.OnClickListener listener,
                                         boolean autoDismiss) {
            this.negativeText = text;
            this.negativeListener = listener;
            this.negativeAutoDismiss = autoDismiss;
            return this;
        }

        public Builder setNeutralButton(CharSequence text, DialogInterface.OnClickListener listener) {
            this.neutralText = text;
            this.neutralListener = listener;
            this.neutralAutoDismiss = true;
            return this;
        }

        public Builder setCancelable(boolean cancelable) {
            this.cancelable = cancelable;
            return this;
        }

        public AppDialog create() {
            return new AppDialog(context, this);
        }

        public AppDialog show() {
            AppDialog d = create();
            d.show();
            return d;
        }
    }
}
