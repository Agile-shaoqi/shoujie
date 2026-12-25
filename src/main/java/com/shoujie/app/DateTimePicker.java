package com.shoujie.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

/** 用守界自己的圆角弹窗替代系统 DatePickerDialog / TimePickerDialog。 */
public final class DateTimePicker {
    private DateTimePicker() {
    }

    public interface OnDate {
        void onDate(String date);
    }

    public interface OnTime {
        void onTime(int minutes);
    }

    public static void showDate(Activity activity, String initialDate, String minDate,
                                final OnDate callback) {
        final Skin.Palette p = AppDialog.paletteFor(activity);
        Calendar selected = Util.parseDate(initialDate == null ? Util.today() : initialDate);
        Calendar min = null;
        if (minDate != null && !minDate.isEmpty()) {
            try {
                min = Util.parseDate(minDate);
            } catch (Exception ignored) {
            }
        }
        if (min != null && selected.before(min)) selected = (Calendar) min.clone();
        final Calendar chosen = selected;
        DatePanel panel = new DatePanel(activity, p, chosen, min);
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("选择日期"))
                .setView(panel)
                .setPositiveButton(Lang.t("确定"), (dialog, which) -> {
                    if (callback != null) callback.onDate(Util.formatDate(chosen));
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    public static void showTime(Activity activity, int minutes, final OnTime callback) {
        final Skin.Palette p = AppDialog.paletteFor(activity);
        Context pickerContext = new ContextThemeWrapper(activity,
                p.dark ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light);
        int hour = Math.max(0, Math.min(23, minutes / 60));
        int minute = Math.max(0, Math.min(59, minutes % 60));

        NumberPicker hourPicker = new NumberPicker(pickerContext);
        hourPicker.setMinValue(0);
        hourPicker.setMaxValue(23);
        hourPicker.setValue(hour);
        hourPicker.setWrapSelectorWheel(true);
        hourPicker.setFormatter(v -> String.format(Locale.CHINA, "%02d", v));
        hourPicker.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        hourPicker.setBackgroundColor(Color.TRANSPARENT);

        NumberPicker minutePicker = new NumberPicker(pickerContext);
        minutePicker.setMinValue(0);
        minutePicker.setMaxValue(59);
        minutePicker.setValue(minute);
        minutePicker.setWrapSelectorWheel(true);
        minutePicker.setFormatter(v -> String.format(Locale.CHINA, "%02d", v));
        minutePicker.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        minutePicker.setBackgroundColor(Color.TRANSPARENT);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout hourCol = new LinearLayout(activity);
        hourCol.setOrientation(LinearLayout.VERTICAL);
        hourCol.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView hourLabel = AppDialog.label(activity, p, Lang.t("时"));
        hourLabel.setGravity(Gravity.CENTER);
        hourCol.addView(hourLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        hourCol.addView(hourPicker, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(hourCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView colon = new TextView(activity);
        colon.setText(":");
        colon.setTextSize(24);
        colon.setTextColor(p.ink);
        colon.setGravity(Gravity.CENTER);
        row.addView(colon, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout minuteCol = new LinearLayout(activity);
        minuteCol.setOrientation(LinearLayout.VERTICAL);
        minuteCol.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView minuteLabel = AppDialog.label(activity, p, Lang.t("分"));
        minuteLabel.setGravity(Gravity.CENTER);
        minuteCol.addView(minuteLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        minuteCol.addView(minutePicker, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(minuteCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        new AppDialog.Builder(activity)
                .setTitle(Lang.t("选择时间"))
                .setView(row)
                .setPositiveButton(Lang.t("确定"), (dialog, which) -> {
                    if (callback != null) {
                        callback.onTime(hourPicker.getValue() * 60 + minutePicker.getValue());
                    }
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private static final class DatePanel extends LinearLayout {
        private final Context context;
        private final Skin.Palette p;
        private final Calendar selected;
        private final Calendar min;
        private final Calendar shown;
        private final LinearLayout grid;
        private final TextView monthLabel;
        private final TextView prev;
        private final TextView next;
        private final int panelWidth;

        DatePanel(Context context, Skin.Palette p, Calendar selected, Calendar min) {
            super(context);
            this.context = context;
            this.p = p;
            this.selected = selected;
            this.min = min;
            this.shown = (Calendar) selected.clone();
            setOrientation(VERTICAL);
            panelWidth = AppDialog.widthPx(context) - AppDialog.dp(context, 44);

            LinearLayout header = new LinearLayout(context);
            header.setOrientation(HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            prev = navButton(R.drawable.ic_back_arrow);
            next = navButton(R.drawable.ic_chevron_right);
            monthLabel = new TextView(context);
            monthLabel.setTextColor(p.ink);
            monthLabel.setTextSize(16);
            monthLabel.setTypeface(Typeface.DEFAULT_BOLD);
            monthLabel.setGravity(Gravity.CENTER);
            monthLabel.setMaxLines(1);
            addView(header, new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            header.addView(prev, new LayoutParams(AppDialog.dp(context, 34), AppDialog.dp(context, 34)));
            header.addView(monthLabel, new LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            header.addView(next, new LayoutParams(AppDialog.dp(context, 34), AppDialog.dp(context, 34)));
            prev.setOnClickListener(v -> {
                if (canGoPrev()) {
                    moveMonth(-1);
                }
            });
            next.setOnClickListener(v -> moveMonth(1));

            LinearLayout weekdays = new LinearLayout(context);
            weekdays.setOrientation(HORIZONTAL);
            String[] names = {Lang.t("一"), Lang.t("二"), Lang.t("三"), Lang.t("四"), Lang.t("五"), Lang.t("六"), Lang.t("日")};
            for (String n : names) {
                TextView w = new TextView(context);
                w.setText(n);
                w.setTextColor(p.muted);
                w.setTextSize(11.5f);
                w.setGravity(Gravity.CENTER);
                weekdays.addView(w, new LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            LayoutParams wlp = new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wlp.topMargin = AppDialog.dp(context, 10);
            wlp.bottomMargin = AppDialog.dp(context, 4);
            addView(weekdays, wlp);

            grid = new LinearLayout(context);
            grid.setOrientation(VERTICAL);
            addView(grid, new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            refresh();
        }

        private TextView navButton(int drawable) {
            TextView b = new TextView(context);
            b.setText("");
            b.setTextColor(p.ink);
            b.setTextSize(22);
            b.setGravity(Gravity.CENTER);
            b.setCompoundDrawablesWithIntrinsicBounds(drawable, 0, 0, 0);
            b.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(p.accentText));
            b.setBackground(Ui.oval(p.topButtonFill, p.topButtonBorder, AppDialog.dp(context, 1)));
            b.setClickable(true);
            b.setFocusable(true);
            return b;
        }

        private boolean canGoPrev() {
            if (min == null) return true;
            return shown.get(Calendar.YEAR) > min.get(Calendar.YEAR)
                    || (shown.get(Calendar.YEAR) == min.get(Calendar.YEAR)
                    && shown.get(Calendar.MONTH) > min.get(Calendar.MONTH));
        }

        private void moveMonth(int delta) {
            shown.add(Calendar.MONTH, delta);
            int maxDay = shown.getActualMaximum(Calendar.DAY_OF_MONTH);
            int day = Math.min(selected.get(Calendar.DAY_OF_MONTH), maxDay);
            selected.set(shown.get(Calendar.YEAR), shown.get(Calendar.MONTH), day);
            if (min != null && selected.before(min)) {
                selected.setTime(min.getTime());
                shown.setTime(min.getTime());
            }
            refresh();
        }

        private void refresh() {
            if (Lang.isEnglish()) {
                monthLabel.setText(new java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.ENGLISH)
                        .format(shown.getTime()));
            } else {
                monthLabel.setText(shown.get(Calendar.YEAR) + "年"
                        + (shown.get(Calendar.MONTH) + 1) + "月");
            }
            int monthAvail = Math.max(AppDialog.dp(context, 50),
                    panelWidth - AppDialog.dp(context, 84));
            Ui.fitTextSize(monthLabel, 11, 16, monthAvail);
            boolean prevEnabled = canGoPrev();
            prev.setAlpha(prevEnabled ? 1f : 0.35f);
            prev.setClickable(prevEnabled);

            grid.removeAllViews();
            Calendar first = (Calendar) shown.clone();
            first.set(Calendar.DAY_OF_MONTH, 1);
            first.set(Calendar.HOUR_OF_DAY, 0);
            first.set(Calendar.MINUTE, 0);
            first.set(Calendar.SECOND, 0);
            first.set(Calendar.MILLISECOND, 0);
            int offset = (first.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            int days = first.getActualMaximum(Calendar.DAY_OF_MONTH);
            int rows = (offset + days + 6) / 7;
            int cellAvail = Math.max(AppDialog.dp(context, 18),
                    panelWidth / 7 - AppDialog.dp(context, 5));
            String today = Util.today();
            for (int r = 0; r < rows; r++) {
                LinearLayout week = new LinearLayout(context);
                week.setOrientation(HORIZONTAL);
                for (int col = 0; col < 7; col++) {
                    final int day = r * 7 + col - offset + 1;
                    TextView cell = new TextView(context);
                    LayoutParams lp = new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    lp.setMargins(AppDialog.dp(context, 2), AppDialog.dp(context, 2),
                            AppDialog.dp(context, 2), AppDialog.dp(context, 2));
                    cell.setLayoutParams(lp);
                    cell.setGravity(Gravity.CENTER);
                    cell.setMinHeight(AppDialog.dp(context, 40));
                    cell.setTextSize(13);
                    if (day < 1 || day > days) {
                        week.addView(cell);
                        continue;
                    }
                    Calendar dc = (Calendar) first.clone();
                    dc.set(Calendar.DAY_OF_MONTH, day);
                    final String date = Util.formatDate(dc);
                    boolean isSelected = date.equals(Util.formatDate(selected));
                    boolean isToday = date.equals(today);
                    boolean disabled = min != null && dc.before(min);
                    cell.setText(String.valueOf(day));
                    if (isSelected) {
                        cell.setTextColor(p.onAccent);
                        cell.setTypeface(Typeface.DEFAULT_BOLD);
                        cell.setBackground(Ui.roundRect(p.accent,
                                AppDialog.dp(context, 13), 0, 0));
                    } else if (isToday) {
                        cell.setTextColor(p.accentText);
                        cell.setBackground(Ui.roundRect(Color.TRANSPARENT,
                                AppDialog.dp(context, 13), p.accent,
                                AppDialog.dp(context, 1)));
                    } else {
                        cell.setTextColor(disabled ? p.faint : p.ink);
                        cell.setBackgroundColor(Color.TRANSPARENT);
                    }
                    Ui.fitTextSize(cell, 10, 13, cellAvail);
                    if (!disabled) {
                        cell.setClickable(true);
                        cell.setFocusable(true);
                        cell.setOnClickListener(v -> {
                            selected.setTime(dc.getTime());
                            refresh();
                        });
                    }
                    week.addView(cell);
                }
                grid.addView(week, new LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }
    }
}
