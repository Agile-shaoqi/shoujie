package com.shoujie.app;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns focus facts into a short, neutral and actionable review. The class is
 * pure Java so the wording order and thresholds can be tested on the host.
 */
public final class ReviewInsightPolicy {
    public static final String TYPE_NO_FOCUS = "no_focus";
    public static final String TYPE_INTERRUPTION = "interruption";
    public static final String TYPE_PEAK_DAY = "peak_day";
    public static final String TYPE_PLAN_STRENGTH = "plan_strength";
    public static final String TYPE_PLAN_ADJUST = "plan_adjust";
    public static final String TYPE_STEADY = "steady";
    public static final String TYPE_SMALL_START = "small_start";

    private ReviewInsightPolicy() {}

    public static final class Insight {
        public final String type;
        public final String category;
        public final int value;
        public final int total;
        public final int percent;
        public final int dayIndex;

        Insight(String type, String category, int value, int total, int percent, int dayIndex) {
            this.type = type;
            this.category = category == null ? "" : category;
            this.value = value;
            this.total = total;
            this.percent = percent;
            this.dayIndex = dayIndex;
        }
    }

    /**
     * @param weekly           whether the current review period is this week
     * @param lockedSeconds    focused seconds in the selected period
     * @param totalPlans       planned occurrences in the selected period
     * @param donePlans        completed planned occurrences
     * @param topCategory      most frequent non-on-plan interruption category
     * @param topCount         count of that category
     * @param interruptionTotal all non-on-plan interruptions in the period
     * @param dailySeconds     seven buckets, oldest first; ignored for daily/monthly
     * @param activeDays       days with a growth event in the current week
     */
    public static List<Insight> build(boolean weekly, long lockedSeconds, int totalPlans,
                                      int donePlans, String topCategory, int topCount,
                                      int interruptionTotal, long[] dailySeconds,
                                      int activeDays) {
        List<Insight> out = new ArrayList<>();
        if (lockedSeconds <= 0L && donePlans <= 0) {
            out.add(new Insight(TYPE_NO_FOCUS, "", 0, 0, 0, -1));
            return out;
        }
        if (topCount > 0 && interruptionTotal > 0) {
            int share = Math.min(100, (int) Math.round(topCount * 100.0 / interruptionTotal));
            out.add(new Insight(TYPE_INTERRUPTION, topCategory, topCount,
                    interruptionTotal, share, -1));
        }
        if (weekly && dailySeconds != null && dailySeconds.length == 7) {
            int best = 0;
            long bestValue = 0L;
            long sum = 0L;
            int daysWithFocus = 0;
            for (int i = 0; i < 7; i++) {
                long value = Math.max(0L, dailySeconds[i]);
                sum += value;
                if (value > 0L) daysWithFocus++;
                if (value > bestValue) {
                    bestValue = value;
                    best = i;
                }
            }
            if (bestValue > 0L && daysWithFocus >= 2 && sum > 0L) {
                int share = (int) Math.round(bestValue * 100.0 / sum);
                out.add(new Insight(TYPE_PEAK_DAY, "", (int) Math.min(Integer.MAX_VALUE, bestValue),
                        (int) Math.min(Integer.MAX_VALUE, sum), share, best));
            }
        }
        if (totalPlans >= 3) {
            int rate = Math.max(0, Math.min(100, (int) Math.round(donePlans * 100.0 / totalPlans)));
            out.add(new Insight(rate >= 70 ? TYPE_PLAN_STRENGTH : TYPE_PLAN_ADJUST,
                    "", Math.max(0, donePlans), totalPlans, rate, -1));
        }
        if (weekly && lockedSeconds > 0L) {
            out.add(new Insight(activeDays >= 4 ? TYPE_STEADY : TYPE_SMALL_START,
                    "", Math.max(0, activeDays), 7, 0, -1));
        }
        while (out.size() > 3) out.remove(out.size() - 1);
        return out;
    }
}
