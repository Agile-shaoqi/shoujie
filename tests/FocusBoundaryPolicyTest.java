import com.shoujie.app.FocusBoundaryPolicy;

import java.util.Calendar;
import java.util.TimeZone;

public class FocusBoundaryPolicyTest {
    private static int checks;

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        checks++;
    }

    public static void main(String[] args) {
        check(FocusBoundaryPolicy.normalizePauseSeconds(3) == 3, "three seconds allowed");
        check(FocusBoundaryPolicy.normalizePauseSeconds(5) == 5, "five seconds allowed");
        check(FocusBoundaryPolicy.normalizePauseSeconds(99) == 5, "unsupported values use five seconds");
        check(FocusBoundaryPolicy.inQuietHours(23 * 60), "23:00 is quiet");
        check(FocusBoundaryPolicy.inQuietHours(6 * 60 + 59), "06:59 is quiet");
        check(!FocusBoundaryPolicy.inQuietHours(7 * 60), "07:00 is awake");

        check(FocusBoundaryPolicy.shouldPause(true, "com.x", "com.x,com.y", 0L, 500L, 600, true),
                "selected app pauses outside quiet hours");
        check(!FocusBoundaryPolicy.shouldPause(false, "com.x", "com.x", 0, 500L, 600, true),
                "master switch disables pause");
        check(!FocusBoundaryPolicy.shouldPause(true, "com.x", "com.x", 900L, 800L, 600, true),
                "grace period skips pause");
        check(!FocusBoundaryPolicy.shouldPause(true, "com.x", "com.x", 0, 500L, 23 * 60, true),
                "quiet hours skip non-urgent pause");
        check(FocusBoundaryPolicy.shouldPause(true, "com.x", "com.x", 0, 500L, 23 * 60, false),
                "quiet-hours preference can be turned off");
        check(!FocusBoundaryPolicy.shouldPause(true, "com.z", "com.x,com.y", 0, 500L, 600, true),
                "unselected app does not pause");
        check(FocusBoundaryPolicy.containsPackage(" com.x , com.y ", "com.y"), "csv package match trims spaces");

        TimeZone utc = TimeZone.getTimeZone("UTC");
        Calendar monday9 = Calendar.getInstance(utc);
        monday9.clear();
        monday9.set(2026, Calendar.JANUARY, 5, 9, 0, 0);
        long justAfterNine = monday9.getTimeInMillis() + 1000L;
        check(FocusBoundaryPolicy.dayBit(monday9) == 0, "Monday is bit zero");
        long nextMonday = FocusBoundaryPolicy.nextTrigger(justAfterNine, 9 * 60,
                FocusBoundaryPolicy.daysMask(0), utc);
        Calendar expectedMonday = Calendar.getInstance(utc);
        expectedMonday.clear();
        expectedMonday.set(2026, Calendar.JANUARY, 12, 9, 0, 0);
        check(nextMonday == expectedMonday.getTimeInMillis(), "past time moves to the selected next Monday");

        Calendar monday8 = Calendar.getInstance(utc);
        monday8.clear();
        monday8.set(2026, Calendar.JANUARY, 5, 8, 0, 0);
        long nextWorkday = FocusBoundaryPolicy.nextTrigger(monday8.getTimeInMillis(), 9 * 60,
                FocusBoundaryPolicy.daysMask(0, 1, 2, 3, 4), utc);
        check(nextWorkday == monday9.getTimeInMillis(), "workday rule fires later the same morning");
        check(FocusBoundaryPolicy.nextTrigger(justAfterNine, 9 * 60, 0, utc) == -1L,
                "no selected days means no alarm");
        check("每天".equals(FocusBoundaryPolicy.maskLabel(127)), "daily mask label");
        check("工作日".equals(FocusBoundaryPolicy.maskLabel(31)), "workday mask label");
        check("周末".equals(FocusBoundaryPolicy.maskLabel(96)), "weekend mask label");
        check("一三五".equals(FocusBoundaryPolicy.maskLabel(FocusBoundaryPolicy.daysMask(0, 2, 4))),
                "custom weekday label");

        check(FocusBoundaryPolicy.quotaReason(30, 3, 3, 0L) == null,
                "third open of a three-open budget is still allowed");
        check("OPENS".equals(FocusBoundaryPolicy.quotaReason(30, 3, 4, 0L)),
                "fourth open is over the open budget");
        check(FocusBoundaryPolicy.quotaReason(30, 0, 99, 29L * 60000L + 59999L) == null,
                "minutes budget admits almost the whole allowance");
        check("MINUTES".equals(FocusBoundaryPolicy.quotaReason(30, 0, 99, 30L * 60000L)),
                "minutes budget triggers at the boundary");
        check("OPENS".equals(FocusBoundaryPolicy.quotaReason(30, 3, 4, 30L * 60000L)),
                "open budget is checked before minutes");
        check(FocusBoundaryPolicy.quotaReason(0, 0, 99, 99999999L) == null,
                "zero limits mean unlimited");

        check(FocusBoundaryPolicy.sessionExp(59) == 0, "sub-minute sessions do not count growth exp");
        check(FocusBoundaryPolicy.sessionExp(60) == 1, "one full minute earns at least one exp");
        check(FocusBoundaryPolicy.sessionExp(1499) == 4, "session exp rounds down in five-minute steps");
        check(FocusBoundaryPolicy.sessionExp(1500) == 5, "five minutes earn five exp");
        System.out.println("FocusBoundaryPolicyTest passed (" + checks + " checks)");
    }
}
