import com.shoujie.app.Util;

import java.util.Calendar;

public class RoutineDayPolicyTest {
    private static int passed;

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError("FAIL " + name);
        passed++;
    }

    public static void main(String[] args) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2027, Calendar.JANUARY, 1, 1, 30, 0);
        check("2026-12-31".equals(Util.routineDateAt(c.getTimeInMillis())),
                "01:30 on Jan 1 is still Dec 31");
        c.set(2027, Calendar.JANUARY, 1, 4, 0, 0);
        check("2027-01-01".equals(Util.routineDateAt(c.getTimeInMillis())),
                "04:00 starts the new routine day");
        check(Util.reviewYear("2026-12-15") == 0, "Dec 15 outside review window");
        check(Util.reviewYear("2026-12-16") == 2026, "Dec 16 opens current year");
        check(Util.reviewYear("2026-12-31") == 2026, "Dec 31 still current year");
        check(Util.reviewYear("2027-01-01") == 2026, "Jan 1 still reviews previous year");
        check(Util.reviewYear("2027-01-15") == 2026, "Jan 15 last day of review window");
        check(Util.reviewYear("2027-01-16") == 0, "Jan 16 hides annual review");
        check(Util.routineWindowOpen(0, 239) == false, "wake closed before 04:00");
        check(Util.routineWindowOpen(0, 240), "wake opens at 04:00");
        check(Util.routineWindowOpen(0, 659), "wake open at 10:59");
        check(Util.routineWindowOpen(0, 660) == false, "wake closes at 11:00");
        check(Util.routineWindowOpen(1, 1079) == false, "sleep closed before 18:00");
        check(Util.routineWindowOpen(1, 1080), "sleep opens at 18:00");
        check(Util.routineWindowOpen(1, 1439), "sleep open late evening");
        check(Util.routineWindowOpen(1, 239), "sleep still open before 04:00");
        check(Util.routineWindowOpen(1, 240) == false, "sleep closes at 04:00");
        System.out.println("RoutineDayPolicyTest passed: " + passed + " checks");
    }
}
