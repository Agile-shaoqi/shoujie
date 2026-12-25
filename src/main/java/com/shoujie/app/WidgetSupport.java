package com.shoujie.app;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 桌面小组件的公共动作、数据选择和刷新入口。 */
public final class WidgetSupport {
    private WidgetSupport() {}

    public static final String ACTION_WIDGET = "com.shoujie.app.action.WIDGET";
    public static final String EXTRA_OP = "widget_op";
    public static final String EXTRA_WIDGET_ID = "widget_id";
    public static final String EXTRA_OCCURRENCE_ID = "occurrence_id";
    public static final String EXTRA_EVENT_ID = "event_id";
    public static final String EXTRA_QUICK_MODE = "quick_mode";
    public static final String EXTRA_QUICK_MINUTES = "quick_minutes";
    public static final String EXTRA_REPEAT_TITLE = "repeat_title";
    public static final String EXTRA_REPEAT_CATEGORY = "repeat_category";
    public static final String EXTRA_REPEAT_LOCK_MODE = "repeat_lock_mode";
    public static final String EXTRA_REPEAT_WHITELIST = "repeat_whitelist";

    public static final String OP_PAUSE = "pause";
    public static final String OP_RESUME = "resume";
    public static final String OP_DONE_PLAN = "done_plan";
    public static final String OP_CHECKIN = "checkin";
    public static final String OP_CYCLE_EVENT = "cycle_event";

    public static final String QUICK_OPEN = "open";
    public static final String QUICK_COUNTDOWN = "countdown";

    public static final int TYPE_QUICK = 0;
    public static final int TYPE_COUNTDOWN = 1;
    public static final int TYPE_TODAY = 2;
    public static final int TYPE_FOCUS = 3;
    public static final int TYPE_FUTURE = 4;
    public static final int TYPE_COMBINED = 5;
    public static final int TYPE_GROWTH = 6;

    private static final Handler WIDGET_HANDLER = new Handler(Looper.getMainLooper());
    private static Context pendingWidgetContext;
    private static final Runnable UPDATE_ALL_RUNNABLE = () -> {
        Context c = pendingWidgetContext;
        pendingWidgetContext = null;
        if (c != null) updateAllNow(c);
    };

    /** Coalesce bursts of data changes (focus tick, resume, theme changes) into one widget refresh. */
    public static void updateAll(Context context) {
        if (context == null) return;
        pendingWidgetContext = context.getApplicationContext();
        WIDGET_HANDLER.removeCallbacks(UPDATE_ALL_RUNNABLE);
        WIDGET_HANDLER.postDelayed(UPDATE_ALL_RUNNABLE, 220L);
    }

    private static void updateAllNow(Context context) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(context);
            updateType(context, manager, TYPE_QUICK);
            updateType(context, manager, TYPE_COUNTDOWN);
            updateType(context, manager, TYPE_TODAY);
            updateType(context, manager, TYPE_FOCUS);
            updateType(context, manager, TYPE_FUTURE);
            updateType(context, manager, TYPE_COMBINED);
            updateType(context, manager, TYPE_GROWTH);
        } catch (Exception ignored) {
        }
    }

    public static void updateType(Context context, AppWidgetManager manager, int type) {
        Class<? extends AppWidgetProvider> cls = providerClass(type);
        if (cls == null) return;
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, cls));
        if (ids != null && ids.length > 0) {
            WidgetRenderer.update(context, manager, type, ids);
        }
    }

    private static Class<? extends AppWidgetProvider> providerClass(int type) {
        switch (type) {
            case TYPE_QUICK: return QuickTimerWidget.class;
            case TYPE_COUNTDOWN: return DateCountdownWidget.class;
            case TYPE_TODAY: return TodayWidget.class;
            case TYPE_FOCUS: return FocusWidget.class;
            case TYPE_FUTURE: return FutureListWidget.class;
            case TYPE_COMBINED: return CombinedWidget.class;
            case TYPE_GROWTH: return GrowthWidget.class;
            default: return null;
        }
    }

    public static void forgetWidgets(Context context, int[] ids) {
        if (ids == null || ids.length == 0) return;
        android.content.SharedPreferences prefs = context.getSharedPreferences("shoujie", Context.MODE_PRIVATE);
        android.content.SharedPreferences.Editor editor = prefs.edit();
        for (int id : ids) editor.remove("widget_event_" + id);
        editor.apply();
    }

    /** 日期倒计时组件默认按主页同样规则选事件：置顶的下一件、否则最近的一件，否则上一件。 */
    public static Db.FutureEvent selectEvent(Context context, int widgetId) {
        List<Db.FutureEvent> all = Db.get(context).futureEvents();
        if (all.isEmpty()) return null;
        long saved = context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .getLong("widget_event_" + widgetId, -1L);
        if (saved > 0) {
            for (Db.FutureEvent e : all) {
                if (e.id == saved && !e.archived) return e;
            }
        }
        return FutureCalc.selectHomeEvent(all);
    }

    public static Db.FutureEvent cycleEvent(Context context, int widgetId) {
        List<Db.FutureEvent> all = new ArrayList<>();
        for (Db.FutureEvent e : Db.get(context).futureEvents()) {
            if (!e.archived) all.add(e);
        }
        if (all.isEmpty()) return null;
        FutureCalc.sortListOrder(all);
        Db.FutureEvent current = selectEvent(context, widgetId);
        int currentIndex = -1;
        if (current != null) {
            for (int i = 0; i < all.size(); i++) {
                if (all.get(i).id == current.id) {
                    currentIndex = i;
                    break;
                }
            }
        }
        Db.FutureEvent next = all.get((currentIndex + 1 + all.size()) % all.size());
        context.getSharedPreferences("shoujie", Context.MODE_PRIVATE)
                .edit().putLong("widget_event_" + widgetId, next.id).apply();
        return next;
    }

    public static List<Db.FutureEvent> upcomingEvents(Context context) {
        return FutureCalc.upcomingForList(Db.get(context).futureEvents());
    }

    public static List<Db.Occurrence> plansForDate(Context context, String date) {
        List<Db.Occurrence> result = new ArrayList<>();
        Db db = Db.get(context);
        db.ensureDay(date);
        for (Db.Occurrence o : db.occurrencesForDate(date)) {
            if (!Util.TIME_CHECKIN.equals(o.timeType)) result.add(o);
        }
        return result;
    }

    public static List<Db.Occurrence> checkinsForDate(Context context, String date) {
        List<Db.Occurrence> result = new ArrayList<>();
        for (Db.Occurrence o : Db.get(context).occurrencesForDate(date)) {
            if (Util.TIME_CHECKIN.equals(o.timeType)) result.add(o);
        }
        return result;
    }

    public static String daysText(String date) {
        int days = Util.daysFromToday(date);
        if (days > 0) return Lang.t("还有 ") + days + Lang.t(" 天");
        if (days == 0) return Lang.t("就是今天");
        return Lang.t("已过去 ") + Math.abs(days) + Lang.t(" 天");
    }

    public static Intent quickStartIntent(Context c, String mode, int minutes) {
        Intent i = new Intent(c, WidgetQuickStartActivity.class);
        i.putExtra(EXTRA_QUICK_MODE, mode);
        i.putExtra(EXTRA_QUICK_MINUTES, minutes);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return i;
    }

    public static Intent openTabIntent(Context c, int tab) {
        Intent i = new Intent(c, MainActivity.class);
        i.putExtra(MainActivity.EXTRA_OPEN_TAB, tab);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return i;
    }

    public static Intent growthIntent(Context c) {
        Intent i = new Intent(c, GrowthActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return i;
    }

    public static Intent countdownIntent(Context c) {
        Intent i = new Intent(c, CountdownActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return i;
    }

    public static Intent futureIntent(Context c, long eventId) {
        if (eventId > 0) {
            Intent i = new Intent(c, FutureEditActivity.class);
            i.putExtra("event_id", eventId);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return i;
        }
        Intent i = new Intent(c, FutureActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    public static Intent planDetailIntent(Context c, long occurrenceId) {
        Intent i = new Intent(c, PlanDetailActivity.class);
        i.putExtra("occurrence_id", occurrenceId);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    public static Intent endSessionIntent(Context c) {
        Intent i = new Intent(c, WidgetEndActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return i;
    }
}
