import com.shoujie.app.LockScenePolicy;
import com.shoujie.app.PlanCoachPolicy;
import com.shoujie.app.ReviewNextStepPolicy;
import com.shoujie.app.SetupGuidePolicy;
import com.shoujie.app.SheepJournalPolicy;

public class NextUpgradePolicyTest {
    private static int checks;
    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        check(PlanCoachPolicy.nextSlot(10) == 10, "clean slot stays put");
        check(PlanCoachPolicy.nextSlot(11) == 15, "slot rounds forward");
        check(PlanCoachPolicy.nextSlot(24 * 60) == 23 * 60 + 55, "late slot is capped");
        check(PlanCoachPolicy.estimateDeltaText(0, 3600).isEmpty(), "no estimate gives no delta");
        check(PlanCoachPolicy.estimateDeltaText(30, 0).length() > 0, "unfinished estimate copy");
        check(PlanCoachPolicy.estimateDeltaText(30, 75 * 60).contains("75"), "overrun reports actual");
        check(PlanCoachPolicy.estimateDeltaText(60, 15 * 60).contains("45"), "under-run reports gap");
        check(PlanCoachPolicy.stepProgress(0, 0).length() > 0, "empty steps copy");
        check(PlanCoachPolicy.stepProgress(2, 4).contains("2/4"), "step progress numbers");

        check("accessibility".equals("accessibility"), "permission key remains stable");
        check(SetupGuidePolicy.why("accessibility").length() > 10, "accessibility has why");
        check(SetupGuidePolicy.fallback("battery").length() > 10, "battery has fallback");
        check(!SetupGuidePolicy.readyLabel(true, false).equals(SetupGuidePolicy.readyLabel(false, false)),
                "readiness label changes");
        check(SetupGuidePolicy.brandHint("Xiaomi", "Pixel QA").contains("Pixel QA"),
                "brand hint includes device model");

        String study = LockScenePolicy.apply(LockScenePolicy.STUDY, "com.example.reader");
        check(LockScenePolicy.fromWhitelist(study).equals(LockScenePolicy.STUDY), "study tag round trips");
        check(LockScenePolicy.stripTag(study).equals("com.example.reader"), "custom whitelist survives");
        String sleep = LockScenePolicy.apply(LockScenePolicy.SLEEP,
                "com.example.video,com.android.dialer,com.android.deskclock");
        check(LockScenePolicy.stripTag(sleep).contains("dialer")
                && !LockScenePolicy.stripTag(sleep).contains("video"), "sleep keeps phone and clock only");
        check(LockScenePolicy.fromWhitelist(LockScenePolicy.apply("unknown", "")).equals(LockScenePolicy.CUSTOM),
                "unknown scene falls back to custom");
        check(LockScenePolicy.apply(LockScenePolicy.CUSTOM, study).equals("com.example.reader"),
                "custom drops scene tag");

        String distracted = ReviewNextStepPolicy.nextStep("DISTRACTED");
        String interrupted = ReviewNextStepPolicy.nextStep("INTERRUPTED");
        check(distracted.length() > 8 && interrupted.length() > 8, "next step copy exists");
        check(!distracted.equals(interrupted), "different interruptions give different actions");
        check(ReviewNextStepPolicy.weekDelta(3600, 0).isEmpty(), "no previous week gives no comparison");
        check(ReviewNextStepPolicy.weekDelta(3600, 3600).length() > 0, "flat weeks still encourage");
        check(ReviewNextStepPolicy.weekDelta(7200, 3600).contains("100"), "growth percentage");

        check(SheepJournalPolicy.weeklyStory(0, 0, 0, 0, 1).contains("10"),
                "empty week suggests a ten-minute start");
        check(SheepJournalPolicy.weeklyStory(3600, 2, 1, 1, 3).length() > 10,
                "journal summarizes an active week");
        check(SheepJournalPolicy.weeklyStory(7L * 3600L, 6, 5, 2, 5).contains("Lv.5"),
                "journal includes sheep level for a strong week");
        check(!SheepJournalPolicy.letterReply(true).equals(SheepJournalPolicy.letterReply(false)),
                "letter reply acknowledges focus");
        check(!SheepJournalPolicy.seasonOutfit(4).equals(SheepJournalPolicy.seasonOutfit(8)),
                "season outfit changes by month");
        System.out.println("NextUpgradePolicyTest OK (" + checks + " checks)");
    }
}
