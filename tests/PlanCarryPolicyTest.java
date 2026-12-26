import com.shoujie.app.PlanCarryPolicy;

public class PlanCarryPolicyTest {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    public static void main(String[] args) {
        check(PlanCarryPolicy.isCarryable("PENDING", "RANGE", 0), "one-off plan can move");
        check(PlanCarryPolicy.isCarryable("PENDING", "COUNTDOWN", 0), "one-off countdown can move");
        check(!PlanCarryPolicy.isCarryable("PENDING", "CHECKIN", 0), "one-off check-in stays on its date");
        check(!PlanCarryPolicy.isCarryable("PENDING", "CHECKIN", 5), "recurring check-in stays on its date");
        check(!PlanCarryPolicy.isCarryable("PENDING", "RANGE", 5), "recurring plan stays on its date");
        check(!PlanCarryPolicy.isCarryable("DONE", "RANGE", 0), "finished plan cannot move");
        check(!PlanCarryPolicy.isCarryable("EARLY", "RANGE", 0), "early-finished plan cannot move");
        System.out.println("PASS plan carry rules avoid duplicate recurring/check-in cards");
    }
}
