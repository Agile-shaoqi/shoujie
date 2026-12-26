import com.shoujie.app.GrowthGoalPolicy;

import java.util.List;

public class GrowthGoalPolicyTest {
    private static int checks;
    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        check(GrowthGoalPolicy.focusTargetMinutes(1) == 30, "Lv.1 focus goal is 30 minutes");
        check(GrowthGoalPolicy.focusTargetMinutes(3) == 60, "Lv.3 focus goal is 60 minutes");
        check(GrowthGoalPolicy.focusTargetMinutes(9) == 120, "Lv.9 focus goal is 120 minutes");
        check(GrowthGoalPolicy.focusTargetMinutes(999) == 300, "focus goal caps at 300 minutes");
        check(GrowthGoalPolicy.planTarget(2) == 2, "Lv.2 plan goal is 2");
        check(GrowthGoalPolicy.planTarget(3) == 3, "Lv.3 plan goal is 3");
        check(GrowthGoalPolicy.planTarget(999) == 6, "plan goal caps at 6");
        check(GrowthGoalPolicy.checkinTarget(2) == 3, "Lv.2 check-in goal is 3");
        check(GrowthGoalPolicy.checkinTarget(5) == 4, "Lv.5 check-in goal is 4");
        check(GrowthGoalPolicy.checkinTarget(999) == 7, "check-in goal caps at 7");

        List<GrowthGoalPolicy.Goal> goals = GrowthGoalPolicy.goals(2, 1799L, 2, 1);
        check(goals.size() == 3, "three weekly goals");
        check(goals.get(0).kind == GrowthGoalPolicy.KIND_FOCUS, "first goal is focus");
        check(goals.get(0).target == 1800L, "focus target converts minutes to seconds");
        check(!goals.get(0).isDone() && goals.get(0).remaining() == 1L, "one second short is not done");
        check(goals.get(0).progressPercent() == 99, "focus progress is bounded");
        check(goals.get(1).isDone(), "plan goal completes at target");
        check(goals.get(2).remaining() == 2L, "check-in goal shows remaining count");
        check(GrowthGoalPolicy.completedCount(goals) == 1, "completed count is one");

        List<GrowthGoalPolicy.Goal> over = GrowthGoalPolicy.goals(-4, 999999L, 99, -8);
        check(over.get(0).progressPercent() == 100, "overshoot clamps progress");
        check(over.get(0).remaining() == 0L, "overshoot leaves no remainder");
        check(over.get(1).isDone(), "plan overshoot is done");
        check(over.get(2).current == 0L && !over.get(2).isDone(), "negative progress clamps to zero");
        check(GrowthGoalPolicy.completedCount(null) == 0, "null goals count is zero");
        System.out.println("GrowthGoalPolicyTest OK (" + checks + " checks)");
    }
}
