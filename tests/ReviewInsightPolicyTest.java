import com.shoujie.app.ReviewInsightPolicy;

import java.util.List;

public class ReviewInsightPolicyTest {
    private static int checks;
    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        List<ReviewInsightPolicy.Insight> empty = ReviewInsightPolicy.build(
                true, 0, 0, 0, "", 0, 0, new long[7], 0);
        check(empty.size() == 1 && ReviewInsightPolicy.TYPE_NO_FOCUS.equals(empty.get(0).type),
                "empty period gets one gentle start");
        List<ReviewInsightPolicy.Insight> unfinishedOnly = ReviewInsightPolicy.build(
                false, 0, 1, 0, "", 0, 0, new long[7], 0);
        check(unfinishedOnly.size() == 1 && ReviewInsightPolicy.TYPE_NO_FOCUS.equals(unfinishedOnly.get(0).type),
                "unfinished plan without focus still gets the gentle start");

        long[] week = new long[]{0, 600, 1800, 0, 0, 0, 0};
        List<ReviewInsightPolicy.Insight> result = ReviewInsightPolicy.build(
                true, 2400, 4, 1, "phone", 2, 4, week, 2);
        check(result.size() == 3, "insights are capped at three");
        check(ReviewInsightPolicy.TYPE_INTERRUPTION.equals(result.get(0).type), "interruption first");
        check(result.get(0).percent == 50 && result.get(0).value == 2 && result.get(0).total == 4,
                "interruption percentage uses non-on-plan total");
        check(ReviewInsightPolicy.TYPE_PEAK_DAY.equals(result.get(1).type), "peak day second");
        check(result.get(1).dayIndex == 2 && result.get(1).value == 1800, "peak day and value");
        check(result.get(1).percent == 75, "peak day share of seven-day total");
        check(ReviewInsightPolicy.TYPE_PLAN_ADJUST.equals(result.get(2).type), "low completion is soft advice");
        check(result.get(2).percent == 25, "plan completion percentage");

        List<ReviewInsightPolicy.Insight> steady = ReviewInsightPolicy.build(
                true, 3600, 1, 1, "", 0, 0, new long[]{600, 600, 0, 600, 600, 600, 600}, 4);
        boolean hasSteady = false;
        for (ReviewInsightPolicy.Insight i : steady) {
            if (ReviewInsightPolicy.TYPE_STEADY.equals(i.type)) hasSteady = i.value == 4;
        }
        check(hasSteady, "four active days earns steady insight");

        List<ReviewInsightPolicy.Insight> start = ReviewInsightPolicy.build(
                true, 600, 0, 0, "", 0, 0, new long[]{0, 0, 0, 0, 0, 600, 0}, 1);
        boolean hasStart = false;
        for (ReviewInsightPolicy.Insight i : start) {
            if (ReviewInsightPolicy.TYPE_SMALL_START.equals(i.type)) hasStart = true;
        }
        check(hasStart, "one active day gets small-start advice");

        List<ReviewInsightPolicy.Insight> strength = ReviewInsightPolicy.build(
                false, 1200, 5, 4, "", 0, 0, null, 0);
        check(strength.size() == 1 && ReviewInsightPolicy.TYPE_PLAN_STRENGTH.equals(strength.get(0).type),
                "strong plan follow-through is acknowledged");
        check(strength.get(0).percent == 80, "plan strength rounds percentage");

        List<ReviewInsightPolicy.Insight> daily = ReviewInsightPolicy.build(
                false, 600, 0, 0, "", 0, 0, week, 5);
        check(daily.isEmpty(), "daily/monthly review does not reuse seven-day chart insights");

        List<ReviewInsightPolicy.Insight> justPlans = ReviewInsightPolicy.build(
                false, 0, 3, 3, null, 0, 0, null, 0);
        check(justPlans.size() == 1 && ReviewInsightPolicy.TYPE_PLAN_STRENGTH.equals(justPlans.get(0).type),
                "plans without focus still produce a factual insight");
        System.out.println("ReviewInsightPolicyTest OK (" + checks + " checks)");
    }
}
