package com.shoujie.app;

import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Reusable advanced repeat rule editor for plans and check-ins. */
public final class RepeatRuleDialog {
    public interface Listener {
        void onConfirm(Spec spec);
        void onCancel();
    }

    public static final class Spec {
        public String type = Recurrence.WEEKLY;
        public int interval = 2;
        public int weekdays;
        public int monthDay = 1;
        public boolean holidaySkip = true;
        public boolean weekendShift;

        public static Spec initial() {
            Spec s = new Spec();
            s.type = Recurrence.WEEKLY;
            s.weekdays = 1 << Recurrence.weekdayBit(Util.today());
            return s;
        }
    }

    private RepeatRuleDialog() {
    }

    public static String summary(Spec s) {
        if (s == null) return Lang.t("自定义…");
        String type = s.type;
        String base;
        if (Recurrence.DAILY.equals(type)) {
            base = Lang.t("每天");
        } else if (Recurrence.WEEKDAYS.equals(type)) {
            base = Lang.t("工作日");
        } else if (Recurrence.INTERVAL.equals(type)) {
            base = Lang.t("每 ") + Math.max(1, s.interval) + Lang.t(" 天");
        } else if (Recurrence.MONTHLY.equals(type)) {
            base = Lang.t("每月 ") + s.monthDay + Lang.t(" 日");
            if (s.weekendShift) base += Lang.t("（周末顺延）");
        } else {
            String[] names = {Lang.t("周一"), Lang.t("周二"), Lang.t("周三"), Lang.t("周四"),
                    Lang.t("周五"), Lang.t("周六"), Lang.t("周日")};
            StringBuilder sb = new StringBuilder(Lang.t("每周"));
            for (int i = 0; i < 7; i++) {
                if ((s.weekdays & (1 << i)) != 0) sb.append(names[i]);
            }
            base = sb.toString();
        }
        if (s.holidaySkip) base += Lang.t("（跳过节假日）");
        return base;
    }

    public static void show(final Activity activity, Spec initial, final Listener listener) {
        final Spec seed = initial == null ? Spec.initial() : initial;
        final LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Util.dp(activity, 6);
        box.setPadding(pad, pad, pad, pad);

        final String[] types = {Recurrence.INTERVAL, Recurrence.WEEKLY, Recurrence.MONTHLY,
                Recurrence.DAILY, Recurrence.WEEKDAYS};
        final String[] typeLabels = {Lang.t("每 N 天"), Lang.t("每周指定日"), Lang.t("每月某日"),
                Lang.t("每天"), Lang.t("工作日")};
        final Spinner typeSpinner = new StyledSpinner(activity);
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, typeLabels);
        typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        typeSpinner.setAdapter(typeAdapter);
        int typeIndex = 1;
        for (int i = 0; i < types.length; i++) if (types[i].equals(seed.type)) typeIndex = i;
        typeSpinner.setSelection(typeIndex);
        box.addView(typeSpinner, matchWrap(activity));

        final TextView intervalLabel = label(activity, Lang.t("每隔天数"));
        final EditText intervalInput = new EditText(activity);
        intervalInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        intervalInput.setSingleLine(true);
        intervalInput.setText(String.valueOf(Math.max(1, seed.interval)));
        intervalInput.setHint(Lang.t("例如 2"));
        intervalInput.setBackgroundResource(R.drawable.bg_input);
        int ep = Util.dp(activity, 10);
        intervalInput.setPadding(ep, ep, ep, ep);
        box.addView(intervalLabel, marginWrap(activity, 10));
        box.addView(intervalInput, matchWrap(activity));

        final LinearLayout weekdayRow = new LinearLayout(activity);
        weekdayRow.setOrientation(LinearLayout.HORIZONTAL);
        final String[] shortNames = {"一", "二", "三", "四", "五", "六", "日"};
        final CheckBox[] boxes = new CheckBox[7];
        for (int i = 0; i < 7; i++) {
            CheckBox cb = new CheckBox(activity);
            cb.setText(shortNames[i]);
            cb.setTag(i);
            cb.setChecked((seed.weekdays & (1 << i)) != 0);
            boxes[i] = cb;
            weekdayRow.addView(cb, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        box.addView(label(activity, Lang.t("每周哪几天")), marginWrap(activity, 10));
        box.addView(weekdayRow, matchWrap(activity));

        final TextView monthLabel = label(activity, Lang.t("每月几日"));
        final Spinner monthSpinner = new StyledSpinner(activity);
        List<String> days = new ArrayList<>();
        for (int i = 1; i <= 31; i++) days.add(String.valueOf(i));
        ArrayAdapter<String> monthAdapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, days);
        monthAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        monthSpinner.setAdapter(monthAdapter);
        monthSpinner.setSelection(Math.max(0, Math.min(30, seed.monthDay - 1)));
        box.addView(monthLabel, marginWrap(activity, 10));
        box.addView(monthSpinner, matchWrap(activity));

        final Switch holidaySwitch = new Switch(activity);
        holidaySwitch.setText(Lang.t("跳过中国法定节假日"));
        holidaySwitch.setChecked(seed.holidaySkip);
        box.addView(holidaySwitch, marginWrap(activity, 10));
        final TextView holidayNote = new TextView(activity);
        holidayNote.setText(Lang.t("已内置 2026–2027 年节假日；之后需要更新版本补充。"));
        holidayNote.setTextSize(11.5f);
        holidayNote.setTextColor(0xFF8A8F8C);
        box.addView(holidayNote, matchWrap(activity));

        final Switch shiftSwitch = new Switch(activity);
        shiftSwitch.setText(Lang.t("每月遇周末顺延到周一"));
        shiftSwitch.setChecked(seed.weekendShift);
        box.addView(shiftSwitch, marginWrap(activity, 10));

        final View[] intervalViews = {intervalLabel, intervalInput};
        final View[] weekViews = {weekdayRow};
        final View[] monthViews = {monthLabel, monthSpinner, shiftSwitch};

        final Runnable updateVisibility = () -> {
            String type = types[typeSpinner.getSelectedItemPosition()];
            int iv = Recurrence.INTERVAL.equals(type) ? View.VISIBLE : View.GONE;
            int wv = Recurrence.WEEKLY.equals(type) ? View.VISIBLE : View.GONE;
            int mv = Recurrence.MONTHLY.equals(type) ? View.VISIBLE : View.GONE;
            for (View v : intervalViews) if (v != null) v.setVisibility(iv);
            for (View v : weekViews) if (v != null) v.setVisibility(wv);
            for (View v : monthViews) if (v != null) v.setVisibility(mv);
        };
        typeSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateVisibility.run();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                updateVisibility.run();
            }
        });
        updateVisibility.run();

        final boolean[] confirmed = {false};
        final AppDialog dialog = new AppDialog.Builder(activity)
                .setTitle(Lang.t("自定义重复"))
                .setMessage(Lang.t("重复规则会用于之后的实例；单次跳过可在详情里设置。"))
                .setView(box)
                .setPositiveButton(Lang.t("确定"), (d, which) -> {
                    String type = types[typeSpinner.getSelectedItemPosition()];
                    Spec spec = new Spec();
                    spec.type = type;
                    spec.holidaySkip = holidaySwitch.isChecked();
                    spec.weekendShift = shiftSwitch.isChecked();
                    if (Recurrence.INTERVAL.equals(type)) {
                        int n;
                        try {
                            n = Integer.parseInt(intervalInput.getText().toString().trim());
                        } catch (Exception e) {
                            n = -1;
                        }
                        if (n < 1 || n > 366) {
                            Toast.makeText(activity, Lang.t("间隔请输入 1–366 天。"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        spec.interval = n;
                    }
                    if (Recurrence.WEEKLY.equals(type)) {
                        int mask = 0;
                        for (int i = 0; i < 7; i++) if (boxes[i].isChecked()) mask |= 1 << i;
                        if (mask == 0) {
                            Toast.makeText(activity, Lang.t("请至少选择一天。"),
                                    Toast.LENGTH_SHORT).show();
                            return;
                        }
                        spec.weekdays = mask;
                    }
                    if (Recurrence.MONTHLY.equals(type)) {
                        spec.monthDay = monthSpinner.getSelectedItemPosition() + 1;
                    }
                    confirmed[0] = true;
                    d.dismiss();
                    listener.onConfirm(spec);
                }, false)
                .setNegativeButton(Lang.t("取消"), null)
                .create();
        dialog.setOnDismissListener(d -> {
            if (!confirmed[0]) listener.onCancel();
        });
        dialog.show();
    }

    private static TextView label(Activity a, String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(13f);
        t.setTextColor(0xFF6B7471);
        return t;
    }

    private static LinearLayout.LayoutParams matchWrap(Activity a) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams marginWrap(Activity a, int topDp) {
        LinearLayout.LayoutParams lp = matchWrap(a);
        lp.topMargin = Util.dp(a, topDp);
        return lp;
    }
}
