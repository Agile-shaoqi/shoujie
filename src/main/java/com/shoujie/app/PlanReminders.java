package com.shoujie.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.Collection;
import java.util.TreeSet;

/**
 * 时间段计划的提醒调度。
 *
 * 口径：
 * - 每条“时间段计划”（模板生成的 occurrence 或一次性 occurrence）可配置多个“提前 N 分钟”偏移，
 *   存放在 occurrences.remind_offsets / templates.remind_offsets（升序逗号分隔，空串=只保留到点提醒）。
 * - 到点提醒沿用 LockManager 原有的“现在开始吗？”通知与 reminded 标记，本类额外在开始时刻挂闹钟，
 *   用 Db.claimReminded 原子抢占，保证与 LockManager.tick 的旧逻辑不会重复通知。
 * - 提前提醒用 remind_fired 里的 "o<offset>" token 去重；每个计划同一时刻只挂一个闹钟，
 *   触发后由接收器再安排下一个（下一个提前偏移或到点提醒），减少无效闹钟。
 * - 补提醒：App 再次启动 / 开机 / 改时间或时区后调用 catchUp()：
 *   * 若计划仍在开始前，且某个提前提醒时刻已经错过、token 未触发：补发一次“即将开始”；
 *   * 若计划已进入 [开始, 结束) 时段且 reminded=0：补发一次到点提醒，开始超过 60 秒用“错过提醒”文案；
 *   * 已超过结束时间、已完成、已开始、已删除、已跳过：一律不提醒（静默取消）。
 * - 开始/结束/删除/跳过/保存后都会重排；午夜 rollover 闹钟负责 ensureDay 次日记录并重排。
 */
public final class PlanReminders {
    public static final String ACTION_REMIND = "com.shoujie.app.action.PLAN_REMIND";
    public static final String ACTION_DAY_ROLLOVER = "com.shoujie.app.action.PLAN_DAY_ROLLOVER";
    public static final String ACTION_SNOOZE_ADVANCE = "com.shoujie.app.action.PLAN_SNOOZE_ADVANCE";
    public static final String ACTION_SNOOZE_DUE = "com.shoujie.app.action.PLAN_SNOOZE_DUE";
    public static final String EXTRA_OCCURRENCE_ID = "plan_occurrence_id";
    public static final String EXTRA_KIND = "plan_reminder_kind";
    public static final String EXTRA_OFFSET = "plan_reminder_offset";
    public static final String KIND_START = "START";
    public static final String KIND_OFFSET = "OFFSET";

    /** AddPlanActivity 中可勾选的常用提前分钟数。 */
    public static final int[] PRESET_OFFSETS = {5, 10, 15, 30, 60, 120};
    public static final int MIN_OFFSET = 1;
    public static final int MAX_OFFSET = 1440;
    /** 开始后 60 秒内仍用普通“现在开始”文案，超过则用“错过提醒”文案。 */
    public static final long MISSED_GRACE_MS = 60_000L;
    public static final long SNOOZE_MS = 5L * 60_000L;
    private static final int DAY_ROLLOVER_REQUEST = 499999;
    private static final Object LOCK = new Object();

    private PlanReminders() {
    }

    /** 解析逗号分隔的提前分钟数；忽略非法值与重复值，升序返回。 */
    public static int[] parseOffsets(String csv) {
        TreeSet<Integer> set = new TreeSet<>();
        if (csv != null && !csv.isEmpty()) {
            for (String part : csv.split("[,\\s，、;]+")) {
                try {
                    int v = Integer.parseInt(part.trim());
                    if (v >= MIN_OFFSET && v <= MAX_OFFSET) set.add(v);
                } catch (Exception ignored) {
                }
            }
        }
        int[] out = new int[set.size()];
        int i = 0;
        for (int v : set) out[i++] = v;
        return out;
    }

    public static String formatOffsets(Collection<Integer> offsets) {
        if (offsets == null || offsets.isEmpty()) return "";
        TreeSet<Integer> set = new TreeSet<>();
        for (Integer v : offsets) {
            if (v != null && v >= MIN_OFFSET && v <= MAX_OFFSET) set.add(v);
        }
        StringBuilder sb = new StringBuilder();
        for (int v : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(v);
        }
        return sb.toString();
    }

    public static String formatOffsets(int[] offsets) {
        if (offsets == null || offsets.length == 0) return "";
        TreeSet<Integer> set = new TreeSet<>();
        for (int v : offsets) {
            if (v >= MIN_OFFSET && v <= MAX_OFFSET) set.add(v);
        }
        StringBuilder sb = new StringBuilder();
        for (int v : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(v);
        }
        return sb.toString();
    }

    /** 表单摘要：空=到点提醒；否则“提前 5、10 分钟”。 */
    public static String summary(String csv) {
        int[] offsets = parseOffsets(csv);
        if (offsets.length == 0) return Lang.t("到点提醒");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < offsets.length; i++) {
            if (i > 0) sb.append('、');
            sb.append(offsets[i]);
        }
        return Lang.t("提前 ") + sb + Lang.t(" 分钟");
    }

    private static String token(int offset) {
        return "o" + offset;
    }

    private static boolean isRemindable(Db.Occurrence o) {
        return o != null && Util.STATUS_PENDING.equals(o.status)
                && Util.TIME_RANGE.equals(o.timeType);
    }

    /**
     * 重排全部时间段计划提醒（不补发错过的提醒，只看未来）。
     * 会先 ensureDay(今天, 明天)，确保重复模板的次日记录已经生成；
     * 同时重设下一天午夜后的 rollover 闹钟。
     */
    public static void rescheduleAll(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        synchronized (LOCK) {
            try {
                Db db = Db.get(app);
                long now = System.currentTimeMillis();
                String today = Util.today();
                String tomorrow = Util.shiftDate(today, 1);
                try {
                    db.ensureDay(today);
                } catch (Exception ignored) {
                }
                try {
                    db.ensureDay(tomorrow);
                } catch (Exception ignored) {
                }
                for (String date : new String[]{today, tomorrow}) {
                    for (Db.Occurrence o : db.occurrencesForDate(date)) {
                        if (!isRemindable(o)) continue;
                        scheduleOccurrenceLocked(app, o.id, now);
                    }
                }
                scheduleDayRollover(app, now);
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * App 启动/回到前台、开机、时间或时区变化后的“重排 + 补提醒”。
     * 见类注释中的补提醒口径；所有补提醒都经过 remind_fired / reminded 去重。
     */
    public static void catchUp(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        synchronized (LOCK) {
            rescheduleAll(app);
            try {
                Db db = Db.get(app);
                long now = System.currentTimeMillis();
                String today = Util.today();
                String tomorrow = Util.shiftDate(today, 1);
                for (String date : new String[]{today, tomorrow}) {
                    for (Db.Occurrence o : db.occurrencesForDate(date)) {
                        if (!isRemindable(o)) continue;
                        long start = Util.dateToEpoch(o.date, o.startMin);
                        long end = Util.dateToEpoch(o.date, o.endMin);
                        if (now >= end) continue; // 已超出结束时间：静默取消
                        if (now < start) {
                            // 已错过某个提前提醒时刻且尚未触发：标记并补发一次。
                            boolean missedAdvance = false;
                            for (int offset : parseOffsets(o.remindOffsets)) {
                                long at = start - offset * 60_000L;
                                if (at <= now && db.claimRemindToken(o.id, token(offset))) {
                                    missedAdvance = true;
                                }
                            }
                            if (missedAdvance) LockManager.notifyAdvanceReminder(app, o);
                        } else {
                            // 已进入 [开始, 结束)：补发到点提醒，reminded 去重。
                            LockManager.promptAtStart(app, o.id, now > start + MISSED_GRACE_MS);
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    /** 重新安排某个计划的“下一个提醒”。供接收器在一次提醒触发后链式调用。 */
    public static void scheduleOccurrence(Context context, long occurrenceId) {
        if (context == null || occurrenceId <= 0L) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        synchronized (LOCK) {
            scheduleOccurrenceLocked(app, occurrenceId, System.currentTimeMillis());
        }
    }

    private static void scheduleOccurrenceLocked(Context app, long occurrenceId, long now) {
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        cancelOccurrenceAlarm(am, app, occurrenceId);
        Db.Occurrence o = Db.get(app).getOccurrence(occurrenceId);
        if (!isRemindable(o)) return;
        long start = Util.dateToEpoch(o.date, o.startMin);
        long end = Util.dateToEpoch(o.date, o.endMin);
        if (end <= now) return;

        long bestAt = Long.MAX_VALUE;
        String bestKind = null;
        int bestOffset = 0;
        for (int offset : parseOffsets(o.remindOffsets)) {
            long at = start - offset * 60_000L;
            if (at > now && at < bestAt
                    && !Db.hasRemindToken(o.remindFired, token(offset))) {
                bestAt = at;
                bestKind = KIND_OFFSET;
                bestOffset = offset;
            }
        }
        if (!o.reminded && start > now && start < bestAt) {
            bestAt = start;
            bestKind = KIND_START;
            bestOffset = 0;
        }
        if (bestKind == null) return;

        Intent i = new Intent(app, PlanReminderReceiver.class);
        i.setAction(ACTION_REMIND);
        i.putExtra(EXTRA_OCCURRENCE_ID, occurrenceId);
        i.putExtra(EXTRA_KIND, bestKind);
        i.putExtra(EXTRA_OFFSET, bestOffset);
        PendingIntent pi = PendingIntent.getBroadcast(
                app, occurrenceRequestCode(occurrenceId), i, piFlags());
        scheduleAlarm(am, bestAt, pi);
    }

    private static void cancelOccurrenceAlarm(AlarmManager am, Context app, long occurrenceId) {
        try {
            Intent i = new Intent(app, PlanReminderReceiver.class);
            i.setAction(ACTION_REMIND);
            PendingIntent pi = PendingIntent.getBroadcast(
                    app, occurrenceRequestCode(occurrenceId), i, piFlags());
            am.cancel(pi);
        } catch (Exception ignored) {
        }
    }

    /** 提前提醒通知上点“稍后 5 分钟”：5 分钟后由接收器再判断是重新提醒还是转为到点提醒。 */
    public static void scheduleSnooze(Context context, long occurrenceId) {
        if (context == null || occurrenceId <= 0L) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        try {
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(app, PlanReminderReceiver.class);
            i.setAction(ACTION_SNOOZE_DUE);
            i.putExtra(EXTRA_OCCURRENCE_ID, occurrenceId);
            PendingIntent pi = PendingIntent.getBroadcast(
                    app, occurrenceRequestCode(occurrenceId), i, piFlags());
            am.cancel(pi);
            scheduleAlarm(am, System.currentTimeMillis() + SNOOZE_MS, pi);
        } catch (Exception ignored) {
        }
    }

    /** 午夜 rollover：确保次日记录生成、重排提醒；设备关机跨天时由开机补提醒兜底。 */
    private static void scheduleDayRollover(Context app, long now) {
        try {
            AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(now);
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            c.add(Calendar.DAY_OF_MONTH, 1);
            long at = c.getTimeInMillis() + 3000L;
            if (at <= now) at = now + 60_000L;
            Intent i = new Intent(app, PlanReminderReceiver.class);
            i.setAction(ACTION_DAY_ROLLOVER);
            PendingIntent pi = PendingIntent.getBroadcast(
                    app, DAY_ROLLOVER_REQUEST, i, piFlags());
            am.cancel(pi);
            scheduleAlarm(am, at, pi);
        } catch (Exception ignored) {
        }
    }

    /**
     * Android 12+ 需要精确闹钟权限才能 setExact；
     * 能用精确就用 setExactAndAllowWhileIdle，否则降级为 setAndAllowWhileIdle（可能延迟几分钟），
     * 任何权限异常都不会让调用方崩溃。
     */
    private static void scheduleAlarm(AlarmManager am, long at, PendingIntent pi) {
        if (am == null || pi == null || at <= 0L) return;
        boolean exact = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                exact = am.canScheduleExactAlarms();
            } catch (Exception e) {
                exact = false;
            }
        }
        if (exact) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, at, pi);
                }
                return;
            } catch (SecurityException e) {
                // 权限刚被撤销：走下面的非精确降级
            } catch (Exception ignored) {
            }
        }
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Exception ignored) {
        }
    }

    private static int piFlags() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return flags;
    }

    private static int occurrenceRequestCode(long occurrenceId) {
        return 500000 + (int) (Math.abs(occurrenceId) % 400000L);
    }
}
