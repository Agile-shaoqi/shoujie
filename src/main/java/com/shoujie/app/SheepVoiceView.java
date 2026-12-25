package com.shoujie.app;

import android.content.Context;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 小羊的陪伴话语：把原本混在说明文字里的小字，变成一张有称呼、有强调色边的便笺。
 * 开始前确认、未读回信等处共用，保证语气轻柔但能被看见。
 */
public class SheepVoiceView extends LinearLayout {
    private final TextView caption;
    private final TextView body;
    private final TextView quote;

    public SheepVoiceView(Context context) {
        this(context, null);
    }

    public SheepVoiceView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        int padH = Util.dp(context, 14);
        int padTop = Util.dp(context, 10);
        int padBottom = Util.dp(context, 12);
        setPadding(padH, padTop, padH, padBottom);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);

        quote = new TextView(context);
        quote.setText("“");
        quote.setTextSize(24);
        quote.setTypeface(Typeface.DEFAULT_BOLD);
        quote.setIncludeFontPadding(false);
        header.addView(quote, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));

        caption = new TextView(context);
        caption.setText(Lang.t("小羊轻声说"));
        caption.setTextSize(12);
        caption.setTypeface(Typeface.DEFAULT_BOLD);
        LayoutParams clp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        clp.leftMargin = Util.dp(context, 2);
        header.addView(caption, clp);

        addView(header, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        body = new TextView(context);
        body.setTextSize(15);
        body.setLineSpacing(Util.dp(context, 3), 1f);
        LayoutParams blp = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        blp.topMargin = Util.dp(context, 2);
        addView(body, blp);

        applyPalette(AppDialog.paletteFor(context));
    }

    /** 允许弹窗/换肤时显式传入当前调色板，避免仍沿用旧强调色。 */
    public void setPalette(Skin.Palette p) {
        if (p != null) applyPalette(p);
    }

    private void applyPalette(Skin.Palette p) {
        int fill = Skin.withAlpha(p.accentSoft, p.dark ? 0xE0 : 0xEB);
        int border = Skin.withAlpha(p.accent, p.dark ? 0x70 : 0x60);
        setBackground(Ui.roundRect(fill, Util.dp(getContext(), 16), border, Util.dp(getContext(), 1)));
        quote.setTextColor(p.accent);
        caption.setTextColor(p.accentDark);
        body.setTextColor(p.ink);
    }

    public void setText(CharSequence text) {
        body.setText(text == null ? "" : text);
    }

    public CharSequence getText() {
        return body.getText();
    }
}
