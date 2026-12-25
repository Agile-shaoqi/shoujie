package com.shoujie.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.Locale;

/** 设置自己的生日：月/日必填，年份可选；保存后自动生成年度未来倒计时事件。 */
public final class BirthdayDialog {
    private BirthdayDialog() {
    }

    public static void show(final Activity activity, final Runnable onSaved) {
        final Skin.Palette p = AppDialog.paletteFor(activity);
        Context pickerContext = new ContextThemeWrapper(activity,
                p.dark ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light);
        int m0 = Birthday.month(activity);
        int d0 = Birthday.day(activity);
        int y0 = Birthday.year(activity);
        Calendar now = Calendar.getInstance();
        final int initialMonth = m0 > 0 ? m0 : now.get(Calendar.MONTH) + 1;
        final int initialDay = d0 > 0 ? d0 : now.get(Calendar.DAY_OF_MONTH);
        final int currentYear = now.get(Calendar.YEAR);

        final NumberPicker monthPicker = picker(pickerContext, 1, 12, initialMonth);
        final NumberPicker dayPicker = picker(pickerContext, 1, 31, initialDay);
        final NumberPicker yearPicker = picker(pickerContext, 1900, currentYear,
                y0 > 0 ? y0 : Math.max(1900, currentYear - 20));
        monthPicker.setFormatter(v -> String.format(Locale.CHINA, "%d", v));
        dayPicker.setFormatter(v -> String.format(Locale.CHINA, "%d", v));
        yearPicker.setFormatter(v -> String.format(Locale.CHINA, "%d", v));

        final Switch yearSwitch = AppDialog.toggle(activity, p, Lang.t("填写出生年份（可选）"));
        yearSwitch.setChecked(y0 > 0);
        yearPicker.setEnabled(y0 > 0);
        yearPicker.setAlpha(y0 > 0 ? 1f : 0.4f);

        final Runnable updateDayMax = () -> {
            int month = monthPicker.getValue();
            int year = yearPicker.getValue();
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(year, month - 1, 1);
            int max = c.getActualMaximum(Calendar.DAY_OF_MONTH);
            if (dayPicker.getValue() > max) dayPicker.setValue(max);
            dayPicker.setMaxValue(max);
        };
        monthPicker.setOnValueChangedListener((picker, oldVal, newVal) -> updateDayMax.run());
        yearPicker.setOnValueChangedListener((picker, oldVal, newVal) -> updateDayMax.run());
        yearSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            yearPicker.setEnabled(isChecked);
            yearPicker.setAlpha(isChecked ? 1f : 0.4f);
            updateDayMax.run();
        });
        updateDayMax.run();

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView help = AppDialog.note(activity, p,
                Lang.t("这里只设置你自己的生日；其他生日可以在未来倒计时里单独添加。\n保存后会自动生成每年重复的生日事件，已有同一天的生日事件时不会重复创建。"));
        box.addView(help);

        LinearLayout dateRow = new LinearLayout(activity);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        dateRow.addView(pickerColumn(activity, p, Lang.t("月份"), monthPicker),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        dateRow.addView(pickerColumn(activity, p, Lang.t("日期"), dayPicker),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dateLp.topMargin = Util.dp(activity, 12);
        box.addView(dateRow, dateLp);

        LinearLayout yearRow = new LinearLayout(activity);
        yearRow.setOrientation(LinearLayout.HORIZONTAL);
        yearRow.setGravity(Gravity.CENTER_VERTICAL);
        yearRow.addView(yearSwitch, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        yearRow.addView(yearPicker, new LinearLayout.LayoutParams(
                Util.dp(activity, 96), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams yearLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        yearLp.topMargin = Util.dp(activity, 8);
        box.addView(yearRow, yearLp);

        new AppDialog.Builder(activity)
                .setTitle(Lang.t("设置生日"))
                .setView(box)
                .setPositiveButton(Lang.t("保存"), (dialog, which) -> {
                    int month = monthPicker.getValue();
                    int day = dayPicker.getValue();
                    int year = yearSwitch.isChecked() ? yearPicker.getValue() : 0;
                    if (!Birthday.isValid(month, day, year)) {
                        Toast.makeText(activity, Lang.t("日期无效，请重新选择。"),
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Birthday.set(activity, month, day, year);
                    Toast.makeText(activity, Lang.t("生日已保存。"), Toast.LENGTH_SHORT).show();
                    if (onSaved != null) onSaved.run();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private static NumberPicker picker(Context context, int min, int max, int value) {
        NumberPicker picker = new NumberPicker(context);
        picker.setMinValue(min);
        picker.setMaxValue(max);
        picker.setValue(Math.max(min, Math.min(max, value)));
        picker.setWrapSelectorWheel(false);
        picker.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        picker.setBackgroundColor(Color.TRANSPARENT);
        return picker;
    }

    private static LinearLayout pickerColumn(Context context, Skin.Palette p, String label,
                                             NumberPicker picker) {
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView tv = AppDialog.label(context, p, label);
        tv.setGravity(Gravity.CENTER);
        col.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(picker, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }
}
