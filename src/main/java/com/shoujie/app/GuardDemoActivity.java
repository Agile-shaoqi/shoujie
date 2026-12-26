package com.shoujie.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A short, harmless preview of the block screen; it closes itself and never blocks another app. */
public class GuardDemoActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable close = this::finish;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(42, 48, 42, 48);
        root.setBackgroundColor(Color.rgb(14, 40, 34));
        TextView mark = new TextView(this);
        mark.setText("守界 · 守护演示");
        mark.setTextColor(Color.rgb(248, 218, 151));
        mark.setTextSize(18);
        mark.setGravity(Gravity.CENTER);
        root.addView(mark);
        TextView title = new TextView(this);
        title.setText("先把这一分钟，\n留给自己。");
        title.setTextColor(Color.rgb(250, 245, 232));
        title.setTextSize(34);
        title.setTypeface(Typeface.create("serif", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 26, 0, 20);
        root.addView(title);
        TextView desc = new TextView(this);
        desc.setText("专注时打开白名单以外的应用，守界会在这里替你停一下。\n\n真正的锁机页有“返回专注”和“紧急离开”；\n本演示不会拦截任何操作，3 秒后自动返回。");
        desc.setTextColor(Color.rgb(216, 230, 220));
        desc.setTextSize(15);
        desc.setLineSpacing(7, 1f);
        desc.setGravity(Gravity.CENTER);
        root.addView(desc);
        TextView tip = new TextView(this);
        tip.setText("点这里提前结束演示");
        tip.setTextColor(Color.rgb(248, 218, 151));
        tip.setTextSize(14);
        tip.setGravity(Gravity.CENTER);
        tip.setPadding(20, 32, 20, 20);
        tip.setOnClickListener(v -> finish());
        root.addView(tip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
        handler.postDelayed(close, 3000);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(close);
        super.onDestroy();
    }
}
