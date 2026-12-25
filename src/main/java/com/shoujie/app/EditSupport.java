package com.shoujie.app;

import android.content.Intent;

import java.util.ArrayList;

/** Intent 约定与重复规则回填的共用小工具，仅用于“只改这一次 / 改全部重复”。 */
final class EditSupport {
    static final String EXTRA_OCCURRENCE_ID = "edit_occurrence_id";
    static final String EXTRA_SCOPE = "edit_scope";
    static final String SCOPE_ONE = "ONE";
    static final String SCOPE_SERIES = "SERIES";

    private EditSupport() {
    }

    static long editOccurrenceId(Intent intent) {
        return intent == null ? -1L : intent.getLongExtra(EXTRA_OCCURRENCE_ID, -1L);
    }

    static String scope(Intent intent) {
        String scope = intent == null ? null : intent.getStringExtra(EXTRA_SCOPE);
        return SCOPE_SERIES.equals(scope) ? SCOPE_SERIES : SCOPE_ONE;
    }

    static ArrayList<String> splitCsv(String csv) {
        ArrayList<String> out = new ArrayList<>();
        if (csv == null || csv.isEmpty()) return out;
        for (String part : csv.split(",")) {
            String value = part.trim();
            if (!value.isEmpty()) out.add(value);
        }
        return out;
    }

    /** 重复下拉框位置：0=不重复，1=每天，2=工作日，3=自定义（高级重复）。 */
    static int repeatPosition(Db.Template t) {
        if (t == null || !Recurrence.isRepeating(t.repeatType)) return 0;
        if (isSimpleDaily(t)) return 1;
        if (isSimpleWeekdays(t)) return 2;
        return 3;
    }

    private static boolean isSimpleDaily(Db.Template t) {
        return Recurrence.DAILY.equals(t.repeatType)
                && t.holidaySkip
                && !t.weekendShift;
    }

    private static boolean isSimpleWeekdays(Db.Template t) {
        return Recurrence.WEEKDAYS.equals(t.repeatType)
                && t.holidaySkip
                && !t.weekendShift;
    }

    static RepeatRuleDialog.Spec customSpec(Db.Template t) {
        RepeatRuleDialog.Spec spec = new RepeatRuleDialog.Spec();
        spec.type = Recurrence.isRepeating(t.repeatType) ? t.repeatType : Recurrence.WEEKLY;
        spec.interval = Math.max(1, t.repeatInterval);
        spec.weekdays = t.repeatWeekdays;
        spec.monthDay = t.repeatMonthDay >= 1 ? t.repeatMonthDay : 1;
        spec.holidaySkip = t.holidaySkip;
        spec.weekendShift = t.weekendShift;
        return spec;
    }
}
