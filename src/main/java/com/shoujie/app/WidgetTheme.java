package com.shoujie.app;

import android.content.Context;
import android.widget.RemoteViews;

/** Explicit widget palette so widgets follow the app's dark-mode choice, not just system night mode. */
public final class WidgetTheme {
    public final boolean dark;
    public final int ink;
    public final int muted;
    public final int onAccent;
    public final int danger;
    public final int divider;
    public final int btnPrimary;
    public final int btnSoft;
    public final int btnDanger;

    private WidgetTheme(boolean dark) {
        this.dark = dark;
        if (dark) {
            ink = 0xFFF4F8F6;
            muted = 0xFFB7C7C2;
            onAccent = 0xFF0F231D;
            danger = 0xFFFFD7CD;
            divider = 0x33FFFFFF;
            btnPrimary = R.drawable.widget_btn_primary_dark;
            btnSoft = R.drawable.widget_btn_soft_dark;
            btnDanger = R.drawable.widget_btn_danger_dark;
        } else {
            ink = 0xFF1F2A2A;
            muted = 0xFF5F6D6A;
            onAccent = 0xFFFFFFFF;
            danger = 0xFFB5544A;
            divider = 0x1F1E2926;
            btnPrimary = R.drawable.widget_btn_primary_light;
            btnSoft = R.drawable.widget_btn_soft_light;
            btnDanger = R.drawable.widget_btn_danger_light;
        }
    }

    public static WidgetTheme forContext(Context c) {
        return new WidgetTheme(Skin.isDarkMode(c));
    }

    public void apply(RemoteViews v, int widgetType) {
        int[] primary;
        int[] soft;
        int[] dangerBg;
        int[] inkIds;
        int[] mutedIds;
        int[] onAccentIds;
        int[] dangerTextIds;
        int[] dividerIds = null;
        switch (widgetType) {
            case WidgetSupport.TYPE_QUICK:
                primary = new int[]{R.id.widget_quick_start_open, R.id.widget_quick_resume};
                soft = new int[]{R.id.widget_quick_start_5, R.id.widget_quick_start_25,
                        R.id.widget_quick_start_45, R.id.widget_quick_pause};
                dangerBg = new int[]{R.id.widget_quick_end};
                inkIds = new int[]{R.id.widget_quick_status, R.id.widget_quick_start_5,
                        R.id.widget_quick_start_25, R.id.widget_quick_start_45,
                        R.id.widget_quick_pause, R.id.widget_quick_chrono,
                        R.id.widget_quick_static};
                mutedIds = new int[]{R.id.widget_quick_title};
                onAccentIds = new int[]{R.id.widget_quick_start_open, R.id.widget_quick_resume};
                dangerTextIds = new int[]{R.id.widget_quick_end};
                break;
            case WidgetSupport.TYPE_FOCUS:
                primary = new int[]{R.id.widget_focus_resume};
                soft = new int[]{R.id.widget_focus_pause};
                dangerBg = new int[]{R.id.widget_focus_end};
                inkIds = new int[]{R.id.widget_focus_status, R.id.widget_focus_chrono,
                        R.id.widget_focus_static, R.id.widget_focus_empty,
                        R.id.widget_focus_pause};
                mutedIds = new int[]{R.id.widget_focus_label};
                onAccentIds = new int[]{R.id.widget_focus_resume};
                dangerTextIds = new int[]{R.id.widget_focus_end};
                break;
            case WidgetSupport.TYPE_COUNTDOWN:
                primary = new int[0];
                soft = new int[]{R.id.widget_cd_cycle};
                dangerBg = new int[0];
                inkIds = new int[]{R.id.widget_cd_days, R.id.widget_cd_unit,
                        R.id.widget_cd_title, R.id.widget_cd_cycle};
                mutedIds = new int[]{R.id.widget_cd_label};
                onAccentIds = new int[0];
                dangerTextIds = new int[0];
                break;
            case WidgetSupport.TYPE_FUTURE:
                primary = new int[0];
                soft = new int[]{R.id.widget_fl_all};
                dangerBg = new int[0];
                inkIds = new int[]{R.id.widget_fl_all, R.id.widget_fl_title_1,
                        R.id.widget_fl_title_2, R.id.widget_fl_title_3,
                        R.id.widget_fl_empty};
                mutedIds = new int[]{R.id.widget_fl_label, R.id.widget_fl_days_1,
                        R.id.widget_fl_days_2, R.id.widget_fl_days_3};
                onAccentIds = new int[0];
                dangerTextIds = new int[0];
                break;
            case WidgetSupport.TYPE_TODAY:
                primary = new int[]{R.id.widget_today_plan_1_done, R.id.widget_today_plan_2_done};
                soft = new int[]{R.id.widget_today_checkin_done, R.id.widget_today_open};
                dangerBg = new int[0];
                inkIds = new int[]{R.id.widget_today_plan_1_title, R.id.widget_today_plan_2_title,
                        R.id.widget_today_checkin_title, R.id.widget_today_checkin_done,
                        R.id.widget_today_empty, R.id.widget_today_open};
                mutedIds = new int[]{R.id.widget_today_header};
                onAccentIds = new int[]{R.id.widget_today_plan_1_done,
                        R.id.widget_today_plan_2_done};
                dangerTextIds = new int[0];
                break;
            case WidgetSupport.TYPE_GROWTH:
                primary = new int[0];
                soft = new int[0];
                dangerBg = new int[0];
                inkIds = new int[]{R.id.widget_growth_name, R.id.widget_growth_focus};
                mutedIds = new int[]{R.id.widget_growth_label, R.id.widget_growth_level,
                        R.id.widget_growth_streak};
                onAccentIds = new int[0];
                dangerTextIds = new int[0];
                break;
            default:
                primary = new int[]{R.id.widget_combo_start_open, R.id.widget_combo_resume,
                        R.id.widget_combo_plan_done};
                soft = new int[]{R.id.widget_combo_start_5, R.id.widget_combo_start_25,
                        R.id.widget_combo_start_45, R.id.widget_combo_pause,
                        R.id.widget_combo_future_cycle, R.id.widget_combo_checkin_done};
                dangerBg = new int[]{R.id.widget_combo_end};
                inkIds = new int[]{R.id.widget_combo_quick_title, R.id.widget_combo_start_5,
                        R.id.widget_combo_start_25, R.id.widget_combo_start_45,
                        R.id.widget_combo_chrono, R.id.widget_combo_static,
                        R.id.widget_combo_pause, R.id.widget_combo_future_title,
                        R.id.widget_combo_future_cycle, R.id.widget_combo_plan_title,
                        R.id.widget_combo_checkin_title, R.id.widget_combo_checkin_done,
                        R.id.widget_combo_empty};
                mutedIds = new int[]{R.id.widget_combo_header, R.id.widget_combo_quick_status,
                        R.id.widget_combo_future_label, R.id.widget_combo_future_days,
                        R.id.widget_combo_today_summary};
                onAccentIds = new int[]{R.id.widget_combo_start_open, R.id.widget_combo_resume,
                        R.id.widget_combo_plan_done};
                dangerTextIds = new int[]{R.id.widget_combo_end};
                dividerIds = new int[]{R.id.widget_combo_divider_1, R.id.widget_combo_divider_2};
                break;
        }
        for (int id : primary) v.setInt(id, "setBackgroundResource", btnPrimary);
        for (int id : soft) v.setInt(id, "setBackgroundResource", btnSoft);
        for (int id : dangerBg) v.setInt(id, "setBackgroundResource", btnDanger);
        for (int id : inkIds) v.setTextColor(id, ink);
        for (int id : mutedIds) v.setTextColor(id, muted);
        for (int id : onAccentIds) v.setTextColor(id, onAccent);
        for (int id : dangerTextIds) v.setTextColor(id, danger);
        if (dividerIds != null) {
            for (int id : dividerIds) v.setInt(id, "setBackgroundColor", divider);
        }
    }
}
