package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class AppPickerActivity extends ShoujieActivity {
    private final List<AppInfo> apps = new ArrayList<>();
    private final Set<String> selected = new LinkedHashSet<>();
    private ListView listView;
    private TextView loading;
    private TextView done;
    private CheckBox showSystem;
    private int loadGeneration;

    private static class AppInfo {
        String label;
        String pkg;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_picker);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
        listView = (ListView) findViewById(R.id.picker_list);
        loading = (TextView) findViewById(R.id.picker_loading);
        done = (TextView) findViewById(R.id.picker_done);
        showSystem = (CheckBox) findViewById(R.id.picker_show_system);
        if (showSystem != null) {
            showSystem.setOnCheckedChangeListener((buttonView, isChecked) -> loadApps());
        }
        ArrayList<String> initial = getIntent().getStringArrayListExtra("selected");
        if (initial != null) selected.addAll(initial);
        findViewById(R.id.picker_back).setOnClickListener(v -> finish());
        updateDone();
        done.setOnClickListener(v -> {
            ArrayList<String> result = new ArrayList<>(selected);
            Intent data = new Intent();
            data.putStringArrayListExtra("selected", result);
            setResult(RESULT_OK, data);
            finish();
        });
        loadApps();
    }

    private void updateDone() {
        done.setText(selected.isEmpty() ? Lang.t("完成") : Lang.t("完成（已选 ") + selected.size() + Lang.t(" 个）"));
    }

    private void loadApps() {
        final boolean includeSystem = showSystem != null && showSystem.isChecked();
        final int generation = ++loadGeneration;
        loading.setVisibility(View.VISIBLE);
        loading.setText(Lang.t("正在读取已安装应用…"));
        listView.setVisibility(View.GONE);
        new Thread(() -> {
            final List<AppInfo> loaded = new ArrayList<>();
            try {
                PackageManager pm = getPackageManager();
                Set<String> base = Util.baseAllowedPackages(this);
                Set<String> seen = new HashSet<>();
                if (!includeSystem) {
                    Intent main = new Intent(Intent.ACTION_MAIN);
                    main.addCategory(Intent.CATEGORY_LAUNCHER);
                    List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
                    for (ResolveInfo ri : list) {
                        if (ri == null || ri.activityInfo == null) continue;
                        String pkg = ri.activityInfo.packageName;
                        if (pkg == null || TextUtils.isEmpty(pkg)) continue;
                        if (base.contains(pkg) || pkg.equals(getPackageName())) continue;
                        if (!seen.add(pkg)) continue;
                        AppInfo info = new AppInfo();
                        info.pkg = pkg;
                        CharSequence label = ri.loadLabel(pm);
                        info.label = label == null || label.length() == 0 ? pkg : label.toString();
                        loaded.add(info);
                    }
                } else {
                    List<ApplicationInfo> all = pm.getInstalledApplications(0);
                    for (ApplicationInfo ai : all) {
                        if (ai == null || ai.packageName == null) continue;
                        String pkg = ai.packageName;
                        if (base.contains(pkg) || pkg.equals(getPackageName())) continue;
                        if (!seen.add(pkg)) continue;
                        AppInfo info = new AppInfo();
                        info.pkg = pkg;
                        CharSequence label = ai.loadLabel(pm);
                        info.label = label == null || label.length() == 0 ? pkg : label.toString();
                        loaded.add(info);
                    }
                }
                final Collator collator = Collator.getInstance(Locale.CHINA);
                Collections.sort(loaded, new Comparator<AppInfo>() {
                    @Override
                    public int compare(AppInfo a, AppInfo b) {
                        return collator.compare(a.label, b.label);
                    }
                });
            } catch (Exception ignored) {
            }
            runOnUiThread(() -> {
                if (generation != loadGeneration) return;
                apps.clear();
                apps.addAll(loaded);
                loading.setVisibility(View.GONE);
                listView.setVisibility(View.VISIBLE);
                if (apps.isEmpty()) {
                    loading.setVisibility(View.VISIBLE);
                    loading.setText(Lang.t("没有可选择的第三方应用。"));
                }
                listView.setAdapter(new AppAdapter());
            });
        }).start();
    }

    private class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return apps.size();
        }

        @Override
        public Object getItem(int position) {
            return apps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            AppRow row = convertView instanceof AppRow ? (AppRow) convertView : new AppRow();
            row.bind(apps.get(position));
            return row;
        }
    }

    private class AppRow extends LinearLayout {
        private final CheckBox checkBox;
        private final TextView label;
        private final TextView pkgView;

        AppRow() {
            super(AppPickerActivity.this);
            setOrientation(LinearLayout.HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(dp(14), dp(12), dp(14), dp(12));
            checkBox = new CheckBox(AppPickerActivity.this);
            LinearLayout.LayoutParams cbl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cbl.rightMargin = dp(8);
            addView(checkBox, cbl);
            LinearLayout textBox = new LinearLayout(AppPickerActivity.this);
            textBox.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tbl = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            addView(textBox, tbl);
            label = new TextView(AppPickerActivity.this);
            label.setTextSize(16);
            label.setTextColor(getColor(R.color.ink));
            textBox.addView(label);
            pkgView = new TextView(AppPickerActivity.this);
            pkgView.setTextSize(13);
            pkgView.setTextColor(getColor(R.color.muted));
            textBox.addView(pkgView);
        }

        void bind(final AppInfo info) {
            label.setText(info.label);
            pkgView.setText(info.pkg);
            checkBox.setOnCheckedChangeListener(null);
            checkBox.setChecked(selected.contains(info.pkg));
            checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isChecked) selected.add(info.pkg);
                else selected.remove(info.pkg);
                updateDone();
            });
            setOnClickListener(v -> checkBox.toggle());
        }
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }
}
