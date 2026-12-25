package com.shoujie.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** 桌面组件按钮的广播处理：暂停继续、完成计划、打卡、切换未来事件。 */
public class WidgetActionReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String op = intent.getStringExtra(WidgetSupport.EXTRA_OP);
        if (op == null) return;
        int widgetId = intent.getIntExtra(WidgetSupport.EXTRA_WIDGET_ID, -1);
        long occurrenceId = intent.getLongExtra(WidgetSupport.EXTRA_OCCURRENCE_ID, -1L);
        try {
            switch (op) {
                case WidgetSupport.OP_PAUSE:
                    if (LockManager.pause(context)) {
                        Toast.makeText(context, Lang.t("已暂停，点“继续”恢复"), Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(context, Lang.t("无法暂停：深度锁或今日暂停次数已用完"), Toast.LENGTH_SHORT).show();
                    }
                    break;
                case WidgetSupport.OP_RESUME:
                    if (LockManager.resume(context)) {
                        Toast.makeText(context, Lang.t("已继续专注"), Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(context, Lang.t("当前没有暂停或暂离中的专注"), Toast.LENGTH_SHORT).show();
                    }
                    break;
                case WidgetSupport.OP_DONE_PLAN:
                    donePlan(context, occurrenceId);
                    break;
                case WidgetSupport.OP_CHECKIN:
                    doneCheckin(context, occurrenceId);
                    break;
                case WidgetSupport.OP_CYCLE_EVENT:
                    if (widgetId >= 0) WidgetSupport.cycleEvent(context, widgetId);
                    break;
                default:
                    break;
            }
        } catch (Exception ignored) {
        }
        WidgetSupport.updateAll(context);
    }

    private void donePlan(Context c, long occurrenceId) {
        if (occurrenceId <= 0L) return;
        Db db = Db.get(c);
        Db.Occurrence o = db.getOccurrence(occurrenceId);
        if (o == null || Util.TIME_CHECKIN.equals(o.timeType)) return;
        if (Util.STATUS_DONE.equals(o.status)) {
            Toast.makeText(c, Lang.t("这条计划已经完成"), Toast.LENGTH_SHORT).show();
            return;
        }
        Db.Session s = db.activeSession();
        if (s != null && s.occurrenceId == o.id) {
            Toast.makeText(c, Lang.t("正在专注中，请先结束计时"), Toast.LENGTH_SHORT).show();
            return;
        }
        db.markDone(o.id);
        Toast.makeText(c, Lang.t("计划已完成"), Toast.LENGTH_SHORT).show();
    }

    private void doneCheckin(Context c, long occurrenceId) {
        if (occurrenceId <= 0L) return;
        Db db = Db.get(c);
        Db.Occurrence o = db.getOccurrence(occurrenceId);
        if (o == null || !Util.TIME_CHECKIN.equals(o.timeType)) return;
        if (Util.STATUS_DONE.equals(o.status)) {
            Toast.makeText(c, Lang.t("今天已经打过卡了"), Toast.LENGTH_SHORT).show();
            return;
        }
        db.completeCheckin(o.id);
        Toast.makeText(c, Lang.t("已打卡"), Toast.LENGTH_SHORT).show();
    }
}
