package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** 桌面组件的结束按钮：沿用守界的结束确认和冷静期设置。 */
public class WidgetEndActivity extends ShoujieActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Db db = Db.get(this);
        final Db.Session s = db.activeSession();
        if (s == null) {
            finish();
            return;
        }
        if (Util.isOpenEnded(s)) {
            new AppDialog.Builder(this)
                    .setTitle(Lang.t("结束正计时？"))
                    .setMessage(Lang.t("结束后会记录本次专注时长，并算作本次完成。"))
                    .setCancelable(false)
                    .setPositiveButton(Lang.t("结束"), (d, w) -> endNow())
                    .setNegativeButton(Lang.t("继续计时"), (d, w) -> finish())
                    .show();
            return;
        }
        int cooldown = Util.emergencyCooldown(this, s.lockMode);
        if (cooldown > 0) {
            Intent i = new Intent(this, EmergencyActivity.class);
            i.putExtra("cooldown", cooldown);
            startActivity(i);
            finish();
            return;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("结束本次专注？"))
                .setMessage(Lang.t("本次会记为提前结束，之后可以在复盘里看到。"))
                .setCancelable(false)
                .setPositiveButton(Lang.t("结束"), (d, w) -> endNow())
                .setNegativeButton(Lang.t("继续专注"), (d, w) -> finish())
                .show();
    }

    private void endNow() {
        LockManager.emergencyEnd(this, Lang.t("小组件结束"));
        WidgetSupport.updateAll(this);
        Toast.makeText(this, Lang.t("本次专注已结束"), Toast.LENGTH_SHORT).show();
        finish();
    }
}
