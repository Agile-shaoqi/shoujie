package com.shoujie.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class EmergencyActivity extends ShoujieActivity {
    private int seconds;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView countdown;
    private TextView confirm;
    private TextView remaining;
    private Spinner reason;
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            Db.Session s = Db.get(EmergencyActivity.this).activeSession();
            if (s == null) {
                finish();
                return;
            }
            remaining.setText(Lang.t("原本还剩 ") + Util.formatRemaining(s.plannedEnd - System.currentTimeMillis())
                    + " · " + s.title);
            if (seconds > 0) {
                seconds--;
                countdown.setText(String.valueOf(seconds));
                handler.postDelayed(this, 1000);
            } else {
                countdown.setText("0");
                confirm.setText(Lang.t("仍然结束"));
                confirm.setAlpha(1f);
                confirm.setClickable(true);
                confirm.setOnClickListener(v -> {
                    String why = reason.getSelectedItem() == null
                            ? Lang.t("紧急结束") : String.valueOf(reason.getSelectedItem());
                    LockManager.emergencyEnd(EmergencyActivity.this, why);
                    Toast.makeText(EmergencyActivity.this, Lang.t("已结束本次专注。"), Toast.LENGTH_SHORT).show();
                    finish();
                });
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_emergency);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        Db.Session s = Db.get(this).activeSession();
        if (s == null) {
            finish();
            return;
        }
        seconds = getIntent().getIntExtra("cooldown", 30);
        countdown = (TextView) findViewById(R.id.em_countdown);
        confirm = (TextView) findViewById(R.id.em_confirm);
        remaining = (TextView) findViewById(R.id.em_remaining);
        reason = (Spinner) findViewById(R.id.em_reason);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item,
                new String[]{Lang.t("紧急事务"), Lang.t("身体不适"), Lang.t("其他")});
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        reason.setAdapter(adapter);
        ((TextView) findViewById(R.id.em_task)).setText(s.title);
        countdown.setText(String.valueOf(seconds));
        confirm.setAlpha(0.4f);
        confirm.setClickable(false);
        confirm.setText(Lang.t("冷静中…"));
        findViewById(R.id.em_back).setOnClickListener(v -> finish());
        findViewById(R.id.em_cancel).setOnClickListener(v -> finish());
        handler.post(ticker);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
