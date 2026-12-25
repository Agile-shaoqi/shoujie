package com.shoujie.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.util.List;

/** 把实时数据绑定到七类桌面组件的 RemoteViews。 */
public final class WidgetRenderer {
    private WidgetRenderer() {}

    public static void update(Context context, AppWidgetManager manager, int type, int[] widgetIds) {
        if (context == null || manager == null || widgetIds == null) return;
        for (int widgetId : widgetIds) {
            try {
                RemoteViews views = build(context, type, widgetId);
                if (views != null) manager.updateAppWidget(widgetId, views);
            } catch (Exception ignored) {
            }
        }
    }

    private static RemoteViews build(Context context, int type, int widgetId) {
        Db db = Db.get(context);
        db.ensureDay(Util.today());
        Db.Session session = db.activeSession();
        WidgetEnv.Spec env = WidgetEnv.of(context, widgetId, type);
        RemoteViews views;
        switch (type) {
            case WidgetSupport.TYPE_QUICK:
                views = quickTimer(context, widgetId, session, env);
                break;
            case WidgetSupport.TYPE_COUNTDOWN:
                views = dateCountdown(context, widgetId, env);
                break;
            case WidgetSupport.TYPE_TODAY:
                views = today(context, widgetId, env);
                break;
            case WidgetSupport.TYPE_FOCUS:
                views = focus(context, widgetId, session, env);
                break;
            case WidgetSupport.TYPE_FUTURE:
                views = futureList(context, widgetId, env);
                break;
            case WidgetSupport.TYPE_COMBINED:
                views = combined(context, widgetId, session, db, env);
                break;
            case WidgetSupport.TYPE_GROWTH:
                views = growth(context, widgetId, env);
                break;
            default:
                return null;
        }
        if (views != null) {
            WidgetTheme.forContext(context).apply(views, type);
            int bgId = backgroundId(type);
            if (bgId != 0) {
                Bitmap bg = WidgetBackground.make(context, env);
                if (bg != null) views.setImageViewBitmap(bgId, bg);
            }
        }
        return views;
    }

    private static int backgroundId(int type) {
        switch (type) {
            case WidgetSupport.TYPE_QUICK: return R.id.widget_quick_bg;
            case WidgetSupport.TYPE_COUNTDOWN: return R.id.widget_cd_bg;
            case WidgetSupport.TYPE_TODAY: return R.id.widget_today_bg;
            case WidgetSupport.TYPE_FOCUS: return R.id.widget_focus_bg;
            case WidgetSupport.TYPE_FUTURE: return R.id.widget_fl_bg;
            case WidgetSupport.TYPE_COMBINED: return R.id.widget_combo_bg;
            case WidgetSupport.TYPE_GROWTH: return R.id.widget_growth_bg;
            default: return 0;
        }
    }

    // ------------------------------------------------------------------ Quick timer

    private static RemoteViews quickTimer(Context c, int widgetId, Db.Session s,
                                          WidgetEnv.Spec env) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_quick_timer);
        v.setTextViewText(R.id.widget_quick_title, Lang.t("快捷计时"));
        v.setTextViewText(R.id.widget_quick_start_open, Lang.t("正计时"));
        v.setTextViewText(R.id.widget_quick_start_5, Lang.t("5 分"));
        v.setTextViewText(R.id.widget_quick_start_25, Lang.t("25 分"));
        v.setTextViewText(R.id.widget_quick_start_45, Lang.t("45 分"));
        v.setTextViewText(R.id.widget_quick_pause, Lang.t("暂停"));
        v.setTextViewText(R.id.widget_quick_resume, Lang.t("继续"));
        v.setTextViewText(R.id.widget_quick_end, Lang.t("结束"));
        if (s == null) {
            v.setViewVisibility(R.id.widget_quick_start_row, View.VISIBLE);
            v.setViewVisibility(R.id.widget_quick_active_row, View.GONE);
            v.setTextViewText(R.id.widget_quick_status, Lang.t("选择模式 · 开始前确认任务与锁机"));
            bindQuickStartButtons(c, v, widgetId, R.id.widget_quick_start_open,
                    R.id.widget_quick_start_5, R.id.widget_quick_start_25, R.id.widget_quick_start_45);
            setClick(v, R.id.widget_quick_root, activity(c, WidgetSupport.openTabIntent(c, MainActivity.TAB_HOME),
                    "quick/home/" + widgetId));
            applyQuickSize(v, env.sizeClass);
            return v;
        }
        v.setViewVisibility(R.id.widget_quick_start_row, View.GONE);
        v.setViewVisibility(R.id.widget_quick_active_row, View.VISIBLE);
        v.setTextViewText(R.id.widget_quick_status, sessionStatus(s));
        bindTimer(c, v, s, R.id.widget_quick_chrono, R.id.widget_quick_static, Lang.t("已暂停 "));
        bindPauseResume(v, s, R.id.widget_quick_pause, R.id.widget_quick_resume);
        setClick(v, R.id.widget_quick_root, activity(c, WidgetSupport.countdownIntent(c),
                "quick/countdown/" + widgetId));
        setClick(v, R.id.widget_quick_pause, broadcast(c, widgetId, WidgetSupport.OP_PAUSE, 0L, "quick"));
        setClick(v, R.id.widget_quick_resume, broadcast(c, widgetId, WidgetSupport.OP_RESUME, 0L, "quick"));
        setClick(v, R.id.widget_quick_end, activity(c, WidgetSupport.endSessionIntent(c),
                "quick/end/" + widgetId));
        applyQuickSize(v, env.sizeClass);
        return v;
    }

    private static void applyQuickSize(RemoteViews v, int sizeClass) {
        boolean small = sizeClass == WidgetEnv.SMALL;
        v.setViewVisibility(R.id.widget_quick_start_5, small ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.widget_quick_start_45, small ? View.GONE : View.VISIBLE);
    }

    private static void bindQuickStartButtons(Context c, RemoteViews v, int widgetId,
                                              int openId, int fiveId, int twentyFiveId, int fortyFiveId) {
        setClick(v, openId, activity(c, WidgetSupport.quickStartIntent(c, WidgetSupport.QUICK_OPEN, 0),
                "start/open/" + widgetId));
        setClick(v, fiveId, activity(c, WidgetSupport.quickStartIntent(c, WidgetSupport.QUICK_COUNTDOWN, 5),
                "start/5/" + widgetId));
        setClick(v, twentyFiveId, activity(c, WidgetSupport.quickStartIntent(c, WidgetSupport.QUICK_COUNTDOWN, 25),
                "start/25/" + widgetId));
        setClick(v, fortyFiveId, activity(c, WidgetSupport.quickStartIntent(c, WidgetSupport.QUICK_COUNTDOWN, 45),
                "start/45/" + widgetId));
    }

    // ------------------------------------------------------------------ Little Sheep growth

    private static RemoteViews growth(Context c, int widgetId, WidgetEnv.Spec env) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_growth);
        Growth.Snapshot s = Growth.snapshot(c);
        v.setTextViewText(R.id.widget_growth_label, Lang.t("小羊成长"));
        v.setTextViewText(R.id.widget_growth_name, Growth.name(c));
        v.setTextViewText(R.id.widget_growth_level,
                "Lv." + s.level + " · " + Growth.title(c));
        v.setTextViewText(R.id.widget_growth_focus,
                Lang.t("今日专注") + " " + (int) (s.todayFocusSeconds / 60L) + " " + Lang.t("分钟"));
        v.setTextViewText(R.id.widget_growth_streak,
                Lang.t("连续成长") + " " + s.streakDays + " " + Lang.t("天")
                        + " · " + Growth.personalityLabel(Growth.personality(c)));
        Bitmap avatar = Growth.loadAssetBitmap(c,
                "growth/card/" + Growth.periodKey(Growth.period(c)) + ".png");
        if (avatar != null) {
            v.setImageViewBitmap(R.id.widget_growth_avatar, avatar);
        }
        setClick(v, R.id.widget_growth_root, activity(c,
                WidgetSupport.growthIntent(c), "growth/open/" + widgetId));
        v.setViewVisibility(R.id.widget_growth_label,
                env.sizeClass == WidgetEnv.SMALL ? View.GONE : View.VISIBLE);
        return v;
    }

    // ------------------------------------------------------------------ Current focus

    private static RemoteViews focus(Context c, int widgetId, Db.Session s,
                                     WidgetEnv.Spec env) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_focus);
        v.setTextViewText(R.id.widget_focus_label, Lang.t("当前专注"));
        v.setTextViewText(R.id.widget_focus_empty, Lang.t("没有进行中的专注\n点这里打开守界开始"));
        v.setTextViewText(R.id.widget_focus_pause, Lang.t("暂停"));
        v.setTextViewText(R.id.widget_focus_resume, Lang.t("继续"));
        v.setTextViewText(R.id.widget_focus_end, Lang.t("结束"));
        if (s == null) {
            v.setTextViewText(R.id.widget_focus_status, Lang.t("空闲"));
            v.setViewVisibility(R.id.widget_focus_chrono, View.GONE);
            v.setViewVisibility(R.id.widget_focus_static, View.GONE);
            v.setViewVisibility(R.id.widget_focus_empty, View.VISIBLE);
            v.setViewVisibility(R.id.widget_focus_buttons, View.GONE);
            setClick(v, R.id.widget_focus_root, activity(c,
                    WidgetSupport.openTabIntent(c, MainActivity.TAB_HOME), "focus/home/" + widgetId));
            v.setViewVisibility(R.id.widget_focus_label,
                    env.sizeClass == WidgetEnv.SMALL ? View.GONE : View.VISIBLE);
            return v;
        }
        v.setTextViewText(R.id.widget_focus_status, sessionStatus(s));
        v.setViewVisibility(R.id.widget_focus_empty, View.GONE);
        v.setViewVisibility(R.id.widget_focus_buttons, View.VISIBLE);
        bindTimer(c, v, s, R.id.widget_focus_chrono, R.id.widget_focus_static, Lang.t("暂停 "));
        bindPauseResume(v, s, R.id.widget_focus_pause, R.id.widget_focus_resume);
        setClick(v, R.id.widget_focus_root, activity(c, WidgetSupport.countdownIntent(c),
                "focus/countdown/" + widgetId));
        setClick(v, R.id.widget_focus_pause, broadcast(c, widgetId, WidgetSupport.OP_PAUSE, 0L, "focus"));
        setClick(v, R.id.widget_focus_resume, broadcast(c, widgetId, WidgetSupport.OP_RESUME, 0L, "focus"));
        setClick(v, R.id.widget_focus_end, activity(c, WidgetSupport.endSessionIntent(c),
                "focus/end/" + widgetId));
        v.setViewVisibility(R.id.widget_focus_label,
                env.sizeClass == WidgetEnv.SMALL ? View.GONE : View.VISIBLE);
        return v;
    }

    // ------------------------------------------------------------------ Date countdown

    private static RemoteViews dateCountdown(Context c, int widgetId, WidgetEnv.Spec env) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_countdown);
        v.setTextViewText(R.id.widget_cd_label, Lang.t("日期倒计时"));
        v.setTextViewText(R.id.widget_cd_cycle, Lang.t("换一件"));
        List<Db.FutureEvent> all = Db.get(c).futureEvents();
        int activeCount = 0;
        for (Db.FutureEvent e : all) if (!e.archived) activeCount++;
        Db.FutureEvent event = WidgetSupport.selectEvent(c, widgetId);
        if (event == null) {
            v.setTextViewText(R.id.widget_cd_days, "＋");
            v.setTextViewText(R.id.widget_cd_unit, "");
            v.setTextViewText(R.id.widget_cd_title, Lang.t("添加一件期待的事"));
            v.setViewVisibility(R.id.widget_cd_cycle, View.GONE);
        } else {
            String occ = FutureCalc.nextOccurrenceDate(event);
            if (occ == null || occ.isEmpty()) occ = event.date;
            int days = Util.daysFromToday(occ);
            if (days > 0) {
                v.setTextViewText(R.id.widget_cd_days, String.valueOf(days));
                v.setTextViewText(R.id.widget_cd_unit, Lang.t("天"));
            } else if (days == 0) {
                v.setTextViewText(R.id.widget_cd_days, Lang.t("今天"));
                v.setTextViewText(R.id.widget_cd_unit, "");
            } else {
                v.setTextViewText(R.id.widget_cd_days, String.valueOf(Math.abs(days)));
                v.setTextViewText(R.id.widget_cd_unit, Lang.t("天前"));
            }
            v.setTextViewText(R.id.widget_cd_title, event.title);
            v.setViewVisibility(R.id.widget_cd_cycle, activeCount > 1 ? View.VISIBLE : View.GONE);
            setClick(v, R.id.widget_cd_cycle,
                    broadcast(c, widgetId, WidgetSupport.OP_CYCLE_EVENT, 0L, "date"));
        }
        setClick(v, R.id.widget_cd_root, activity(c, WidgetSupport.futureIntent(c, 0L),
                "date/open/" + widgetId));
        v.setViewVisibility(R.id.widget_cd_label,
                env.sizeClass == WidgetEnv.SMALL ? View.GONE : View.VISIBLE);
        return v;
    }

    // ------------------------------------------------------------------ Today plan / checkin

    private static class TodayData {
        String date;
        List<Db.Occurrence> plans;
        List<Db.Occurrence> pendingPlans;
        List<Db.Occurrence> checkins;
        List<Db.Occurrence> pendingCheckins;
        int planDone;
        int checkinDone;

        int planTotal() { return plans == null ? 0 : plans.size(); }
        int checkinTotal() { return checkins == null ? 0 : checkins.size(); }
    }

    private static TodayData loadToday(Context c) {
        TodayData d = new TodayData();
        d.date = Util.today();
        d.plans = WidgetSupport.plansForDate(c, d.date);
        d.checkins = WidgetSupport.checkinsForDate(c, d.date);
        d.pendingPlans = new java.util.ArrayList<>();
        d.pendingCheckins = new java.util.ArrayList<>();
        for (Db.Occurrence o : d.plans) {
            if (Util.STATUS_DONE.equals(o.status)) d.planDone++;
            else if (Util.STATUS_PENDING.equals(o.status)) d.pendingPlans.add(o);
        }
        for (Db.Occurrence o : d.checkins) {
            if (Util.STATUS_DONE.equals(o.status)) d.checkinDone++;
            else if (Util.STATUS_PENDING.equals(o.status)) d.pendingCheckins.add(o);
        }
        return d;
    }

    private static String todayHeader(TodayData d) {
        String shortDate = d.date.length() >= 10 ? d.date.substring(5) : d.date;
        return shortDate + Lang.t(" · 计划 ") + d.planDone + "/" + d.planTotal()
                + Lang.t(" · 打卡 ") + d.checkinDone + "/" + d.checkinTotal();
    }

    private static RemoteViews today(Context c, int widgetId, WidgetEnv.Spec env) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_today);
        v.setTextViewText(R.id.widget_today_plan_1_done, Lang.t("完成"));
        v.setTextViewText(R.id.widget_today_plan_2_done, Lang.t("完成"));
        v.setTextViewText(R.id.widget_today_checkin_done, Lang.t("打卡"));
        v.setTextViewText(R.id.widget_today_open, Lang.t("打开日历"));
        TodayData d = loadToday(c);
        v.setTextViewText(R.id.widget_today_header, todayHeader(d));
        bindPlanRow(c, v, widgetId, d.pendingPlans.size() > 0 ? d.pendingPlans.get(0) : null,
                R.id.widget_today_plan_1_row, R.id.widget_today_plan_1_title, R.id.widget_today_plan_1_done);
        bindPlanRow(c, v, widgetId, d.pendingPlans.size() > 1 ? d.pendingPlans.get(1) : null,
                R.id.widget_today_plan_2_row, R.id.widget_today_plan_2_title, R.id.widget_today_plan_2_done);
        bindCheckinRow(c, v, widgetId, d.pendingCheckins.size() > 0 ? d.pendingCheckins.get(0) : null,
                R.id.widget_today_checkin_row, R.id.widget_today_checkin_title, R.id.widget_today_checkin_done);
        boolean empty = d.pendingPlans.isEmpty() && d.pendingCheckins.isEmpty();
        boolean allDone = !empty && d.planDone >= d.planTotal()
                && d.checkinDone >= d.checkinTotal()
                && (d.planTotal() + d.checkinTotal() > 0);
        v.setViewVisibility(R.id.widget_today_empty, empty ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.widget_today_empty,
                allDone ? Lang.t("今天的计划都处理好了") : Lang.t("今天没有待处理的计划或打卡"));
        setClick(v, R.id.widget_today_open, activity(c,
                WidgetSupport.openTabIntent(c, MainActivity.TAB_CALENDAR), "today/calendar/" + widgetId));
        setClick(v, R.id.widget_today_root, activity(c,
                WidgetSupport.openTabIntent(c, MainActivity.TAB_CALENDAR), "today/root/" + widgetId));
        applyTodaySize(v, env.sizeClass, d);
        return v;
    }

    private static void applyTodaySize(RemoteViews v, int sizeClass, TodayData d) {
        if (sizeClass != WidgetEnv.SMALL) return;
        boolean showPlan = !d.pendingPlans.isEmpty();
        boolean showCheckin = !showPlan && !d.pendingCheckins.isEmpty();
        v.setViewVisibility(R.id.widget_today_plan_1_row, showPlan ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.widget_today_plan_2_row, View.GONE);
        v.setViewVisibility(R.id.widget_today_checkin_row,
                showCheckin ? View.VISIBLE : View.GONE);
    }

    private static String planTitle(Context c, Db.Occurrence o) {
        if (o == null) return "";
        Db db = Db.get(c);
        String time = Util.occurrenceTimeText(db, o);
        if (o.actualSeconds > 0) {
            String duration = Lang.t("专注 ") + Util.formatDurationShort(o.actualSeconds);
            time = time == null || time.isEmpty() ? duration : time + " · " + duration;
        }
        if (time == null || time.isEmpty()) return o.title;
        return o.title + "\n" + time;
    }

    private static void bindPlanRow(Context c, RemoteViews v, int widgetId, final Db.Occurrence o,
                                    int rowId, int titleId, int doneId) {
        if (o == null) {
            v.setViewVisibility(rowId, View.GONE);
            return;
        }
        v.setViewVisibility(rowId, View.VISIBLE);
        v.setTextViewText(titleId, planTitle(c, o));
        setClick(v, titleId, activity(c, WidgetSupport.planDetailIntent(c, o.id),
                "plan/view/" + widgetId + "/" + o.id));
        setClick(v, doneId, broadcast(c, widgetId, WidgetSupport.OP_DONE_PLAN, o.id, "plan/" + o.id));
    }

    private static void bindCheckinRow(Context c, RemoteViews v, int widgetId, final Db.Occurrence o,
                                       int rowId, int titleId, int doneId) {
        if (o == null) {
            v.setViewVisibility(rowId, View.GONE);
            return;
        }
        v.setViewVisibility(rowId, View.VISIBLE);
        String title = o.title;
        if (o.templateId > 0) {
            Db db = Db.get(c);
            Db.Template template = db.template(o.templateId);
            if (template != null && Recurrence.isRepeating(template)) {
                title = Util.checkinTemplateStreakText(template,
                        db.checkinDoneDatesForTemplate(template.id), Util.today());
                title += " · " + o.title;
            }
        }
        v.setTextViewText(titleId, title);
        Intent detail = new Intent(c, CheckinActivity.class);
        detail.putExtra("occurrence_id", o.id);
        detail.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        setClick(v, titleId, activity(c, detail, "checkin/view/" + widgetId + "/" + o.id));
        setClick(v, doneId, broadcast(c, widgetId, WidgetSupport.OP_CHECKIN, o.id, "checkin/" + o.id));
    }

    // ------------------------------------------------------------------ Future list

    private static RemoteViews futureList(Context c, int widgetId, WidgetEnv.Spec env) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_future_list);
        v.setTextViewText(R.id.widget_fl_label, Lang.t("未来倒计时"));
        v.setTextViewText(R.id.widget_fl_all, Lang.t("全部"));
        v.setTextViewText(R.id.widget_fl_empty, Lang.t("还没有未来倒计时\n点这里添加一件期待的事"));
        List<Db.FutureEvent> events = WidgetSupport.upcomingEvents(c);
        int maxRows = env.sizeClass == WidgetEnv.SMALL ? 1
                : env.sizeClass == WidgetEnv.MEDIUM ? 2 : 3;
        int[] rowIds = {R.id.widget_fl_row_1, R.id.widget_fl_row_2, R.id.widget_fl_row_3};
        int[] titleIds = {R.id.widget_fl_title_1, R.id.widget_fl_title_2, R.id.widget_fl_title_3};
        int[] daysIds = {R.id.widget_fl_days_1, R.id.widget_fl_days_2, R.id.widget_fl_days_3};
        for (int i = 0; i < 3; i++) {
            if (i >= events.size() || i >= maxRows) {
                v.setViewVisibility(rowIds[i], View.GONE);
                continue;
            }
            Db.FutureEvent e = events.get(i);
            v.setViewVisibility(rowIds[i], View.VISIBLE);
            v.setTextViewText(titleIds[i], e.title);
            String occ = FutureCalc.nextOccurrenceDate(e);
            if (occ == null || occ.isEmpty()) occ = e.date;
            v.setTextViewText(daysIds[i], WidgetSupport.daysText(occ));
            setClick(v, rowIds[i], activity(c, WidgetSupport.futureIntent(c, e.id),
                    "future/event/" + widgetId + "/" + e.id));
        }
        boolean empty = events.isEmpty();
        v.setViewVisibility(R.id.widget_fl_empty, empty ? View.VISIBLE : View.GONE);
        setClick(v, R.id.widget_fl_empty, activity(c, WidgetSupport.futureIntent(c, 0L),
                "future/add/" + widgetId));
        setClick(v, R.id.widget_fl_all, activity(c, WidgetSupport.futureIntent(c, 0L),
                "future/all/" + widgetId));
        setClick(v, R.id.widget_fl_root, activity(c, WidgetSupport.futureIntent(c, 0L),
                "future/root/" + widgetId));
        return v;
    }

    // ------------------------------------------------------------------ Combined dashboard

    private static RemoteViews combined(Context c, int widgetId, Db.Session s, Db db,
                                        WidgetEnv.Spec env) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_combined);
        v.setTextViewText(R.id.widget_combo_quick_title, Lang.t("快捷计时"));
        v.setTextViewText(R.id.widget_combo_start_open, Lang.t("正计时"));
        v.setTextViewText(R.id.widget_combo_start_5, Lang.t("5 分"));
        v.setTextViewText(R.id.widget_combo_start_25, Lang.t("25 分"));
        v.setTextViewText(R.id.widget_combo_start_45, Lang.t("45 分"));
        v.setTextViewText(R.id.widget_combo_pause, Lang.t("暂停"));
        v.setTextViewText(R.id.widget_combo_resume, Lang.t("继续"));
        v.setTextViewText(R.id.widget_combo_end, Lang.t("结束"));
        v.setTextViewText(R.id.widget_combo_future_label, Lang.t("未来倒计时"));
        v.setTextViewText(R.id.widget_combo_future_cycle, Lang.t("换一件"));
        v.setTextViewText(R.id.widget_combo_plan_done, Lang.t("完成"));
        v.setTextViewText(R.id.widget_combo_checkin_done, Lang.t("打卡"));
        v.setTextViewText(R.id.widget_combo_header, Lang.t("守界 · ") + (Util.today().length() >= 10
                ? Util.today().substring(5) : Util.today()));

        if (s == null) {
            v.setViewVisibility(R.id.widget_combo_start_row, View.VISIBLE);
            v.setViewVisibility(R.id.widget_combo_active_row, View.GONE);
            v.setTextViewText(R.id.widget_combo_quick_status, Lang.t("选择模式开始"));
            bindQuickStartButtons(c, v, widgetId,
                    R.id.widget_combo_start_open, R.id.widget_combo_start_5,
                    R.id.widget_combo_start_25, R.id.widget_combo_start_45);
        } else {
            v.setViewVisibility(R.id.widget_combo_start_row, View.GONE);
            v.setViewVisibility(R.id.widget_combo_active_row, View.VISIBLE);
            v.setTextViewText(R.id.widget_combo_quick_status, sessionStatus(s));
            bindTimer(c, v, s, R.id.widget_combo_chrono, R.id.widget_combo_static, Lang.t("已暂停 "));
            bindPauseResume(v, s, R.id.widget_combo_pause, R.id.widget_combo_resume);
            setClick(v, R.id.widget_combo_pause, broadcast(c, widgetId, WidgetSupport.OP_PAUSE, 0L, "combo"));
            setClick(v, R.id.widget_combo_resume, broadcast(c, widgetId, WidgetSupport.OP_RESUME, 0L, "combo"));
            setClick(v, R.id.widget_combo_end, activity(c, WidgetSupport.endSessionIntent(c),
                    "combo/end/" + widgetId));
        }

        List<Db.FutureEvent> events = db.futureEvents();
        Db.FutureEvent event = WidgetSupport.selectEvent(c, widgetId);
        if (event == null) {
            v.setTextViewText(R.id.widget_combo_future_title, Lang.t("添加一件期待的事"));
            v.setTextViewText(R.id.widget_combo_future_days, Lang.t("点开未来倒计时"));
            v.setViewVisibility(R.id.widget_combo_future_cycle, View.GONE);
        } else {
            v.setTextViewText(R.id.widget_combo_future_title, event.title);
            String occ = FutureCalc.nextOccurrenceDate(event);
            if (occ == null || occ.isEmpty()) occ = event.date;
            v.setTextViewText(R.id.widget_combo_future_days, WidgetSupport.daysText(occ));
            int active = 0;
            for (Db.FutureEvent ev : events) if (!ev.archived) active++;
            v.setViewVisibility(R.id.widget_combo_future_cycle, active > 1 ? View.VISIBLE : View.GONE);
            setClick(v, R.id.widget_combo_future_cycle,
                    broadcast(c, widgetId, WidgetSupport.OP_CYCLE_EVENT, 0L, "combo"));
        }
        setClick(v, R.id.widget_combo_future_row, activity(c, WidgetSupport.futureIntent(c, 0L),
                "combo/future/" + widgetId));

        TodayData d = loadToday(c);
        v.setTextViewText(R.id.widget_combo_today_summary, Lang.t("今日 · 计划 ") + d.planDone + "/" + d.planTotal()
                + Lang.t(" · 打卡 ") + d.checkinDone + "/" + d.checkinTotal());
        bindPlanRow(c, v, widgetId, d.pendingPlans.isEmpty() ? null : d.pendingPlans.get(0),
                R.id.widget_combo_plan_row, R.id.widget_combo_plan_title, R.id.widget_combo_plan_done);
        bindCheckinRow(c, v, widgetId, d.pendingCheckins.isEmpty() ? null : d.pendingCheckins.get(0),
                R.id.widget_combo_checkin_row, R.id.widget_combo_checkin_title, R.id.widget_combo_checkin_done);
        boolean empty = d.pendingPlans.isEmpty() && d.pendingCheckins.isEmpty();
        boolean allDone = !empty && d.planDone >= d.planTotal()
                && d.checkinDone >= d.checkinTotal()
                && (d.planTotal() + d.checkinTotal() > 0);
        v.setViewVisibility(R.id.widget_combo_empty, empty ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.widget_combo_empty,
                allDone ? Lang.t("今天的计划都处理好了") : Lang.t("今天没有待处理的计划或打卡"));

        int rootTab = s == null ? MainActivity.TAB_HOME : -1;
        setClick(v, R.id.widget_combo_root, s == null
                ? activity(c, WidgetSupport.openTabIntent(c, rootTab), "combo/root/" + widgetId)
                : activity(c, WidgetSupport.countdownIntent(c), "combo/root/active/" + widgetId));
        applyCombinedSize(v, env.sizeClass);
        return v;
    }

    private static void applyCombinedSize(RemoteViews v, int sizeClass) {
        boolean small = sizeClass == WidgetEnv.SMALL;
        boolean medium = sizeClass == WidgetEnv.MEDIUM;
        boolean large = sizeClass == WidgetEnv.LARGE;
        v.setViewVisibility(R.id.widget_combo_quick_title,
                large ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.widget_combo_quick_status,
                large ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.widget_combo_start_5,
                small ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.widget_combo_start_45,
                small ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.widget_combo_divider_1,
                small ? View.GONE : View.VISIBLE);
        v.setViewVisibility(R.id.widget_combo_future_row,
                small ? View.GONE : View.VISIBLE);
        // Large keeps the data-bound today list/empty state; smaller widgets hide that section.
        if (!large) {
            v.setViewVisibility(R.id.widget_combo_divider_2, View.GONE);
            v.setViewVisibility(R.id.widget_combo_today_summary, View.GONE);
            v.setViewVisibility(R.id.widget_combo_plan_row, View.GONE);
            v.setViewVisibility(R.id.widget_combo_checkin_row, View.GONE);
            v.setViewVisibility(R.id.widget_combo_empty, View.GONE);
        }
    }

    // ------------------------------------------------------------------ Shared

    private static String sessionStatus(Db.Session s) {
        String kind = Util.isOpenEnded(s) ? Lang.t("正计时") : Lang.t("倒计时");
        String title = s.title == null || s.title.trim().isEmpty() ? Lang.t("专注") : s.title.trim();
        String prefix = "PAUSED".equals(s.status) ? Lang.t("已暂停 · ")
                : ("AWAY".equals(s.status) ? Lang.t("已暂离 · ") : "");
        return prefix + kind + " · " + title;
    }

    private static void bindTimer(Context c, RemoteViews v, Db.Session s,
                                  int chronoId, int staticId, String pausedPrefix) {
        boolean away = "AWAY".equals(s.status);
        boolean paused = "PAUSED".equals(s.status) || away;
        boolean openEnded = Util.isOpenEnded(s);
        long now = System.currentTimeMillis();
        long elapsedMs = Util.liveSessionSeconds(s, now) * 1000L;
        long remainingMs = s.plannedEnd > 0L ? Math.max(0L, s.plannedEnd - now) : 0L;
        if (paused) {
            v.setViewVisibility(chronoId, View.GONE);
            v.setViewVisibility(staticId, View.VISIBLE);
            String prefix = away ? Lang.t("已暂离 ") : pausedPrefix;
            long frozenMs = openEnded ? elapsedMs
                    : Math.max(0L, s.plannedEnd - s.segmentStart);
            v.setTextViewText(staticId, prefix + Util.formatRemaining(frozenMs));
            return;
        }
        if (openEnded) {
            v.setViewVisibility(chronoId, View.VISIBLE);
            v.setViewVisibility(staticId, View.GONE);
            v.setChronometer(chronoId, SystemClock.elapsedRealtime() - elapsedMs, null, true);
            return;
        }
        if (Build.VERSION.SDK_INT >= 24) {
            v.setViewVisibility(chronoId, View.VISIBLE);
            v.setViewVisibility(staticId, View.GONE);
            v.setChronometerCountDown(chronoId, true);
            v.setChronometer(chronoId, SystemClock.elapsedRealtime() + remainingMs, null, true);
        } else {
            v.setViewVisibility(chronoId, View.GONE);
            v.setViewVisibility(staticId, View.VISIBLE);
            v.setTextViewText(staticId, Lang.t("剩余 ") + Util.formatRemaining(remainingMs));
        }
    }

    private static void bindPauseResume(RemoteViews v, Db.Session s, int pauseId, int resumeId) {
        boolean paused = "PAUSED".equals(s.status) || "AWAY".equals(s.status);
        boolean deep = Util.MODE_DEEP.equals(s.lockMode);
        v.setViewVisibility(pauseId, paused || deep ? View.GONE : View.VISIBLE);
        v.setViewVisibility(resumeId, paused ? View.VISIBLE : View.GONE);
    }

    private static void setClick(RemoteViews v, int viewId, PendingIntent pi) {
        if (pi != null) v.setOnClickPendingIntent(viewId, pi);
    }

    private static PendingIntent activity(Context c, Intent intent, String tag) {
        intent.setData(Uri.parse("shoujie://widget/" + tag));
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(c, 0, intent, flags);
    }

    private static PendingIntent broadcast(Context c, int widgetId, String op, long occurrenceId, String tag) {
        Intent intent = new Intent(c, WidgetActionReceiver.class);
        intent.setAction(WidgetSupport.ACTION_WIDGET);
        intent.putExtra(WidgetSupport.EXTRA_OP, op);
        intent.putExtra(WidgetSupport.EXTRA_WIDGET_ID, widgetId);
        if (occurrenceId > 0L) intent.putExtra(WidgetSupport.EXTRA_OCCURRENCE_ID, occurrenceId);
        intent.setData(Uri.parse("shoujie://widget/action/" + op + "/" + widgetId + "/"
                + occurrenceId + "/" + tag));
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, 0, intent, flags);
    }
}
