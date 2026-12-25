package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Tiny exported trampoline used by the launcher's static shortcuts. */
public class ShortcutActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String key = getIntent().getData() == null ? "" : getIntent().getData().getLastPathSegment();
        Intent target;
        if ("new_plan".equals(key)) {
            target = new Intent(this, AddPlanActivity.class);
        } else if ("new_checkin".equals(key)) {
            target = new Intent(this, AddCheckinActivity.class);
        } else if ("new_future".equals(key)) {
            target = new Intent(this, FutureEditActivity.class);
        } else if ("growth".equals(key)) {
            target = new Intent(this, GrowthActivity.class);
        } else {
            target = new Intent(this, WidgetQuickStartActivity.class);
            target.putExtra(WidgetSupport.EXTRA_QUICK_MODE, WidgetSupport.QUICK_OPEN);
        }
        try {
            startActivity(target);
        } catch (Exception ignored) {
        }
        finish();
    }
}
