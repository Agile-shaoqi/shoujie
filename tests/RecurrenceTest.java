import com.shoujie.app.Recurrence;

public class RecurrenceTest {
    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        check("daily on normal day", due(t("DAILY", "2026-01-01"), "2026-12-24", true));
        check("daily skips holiday", !due(t("DAILY", "2026-01-01"), "2026-10-01", true));
        check("daily keeps holiday when disabled", due(t("DAILY", "2026-01-01"), "2026-10-01", false));
        com.shoujie.app.Db.Template week = t("WEEKLY", "2026-01-01");
        week.repeatWeekdays = 1; // Monday
        check("weekly Monday true", due(week, "2026-12-28", true));
        check("weekly Monday false on Thursday", !due(week, "2026-12-24", true));
        com.shoujie.app.Db.Template interval = t("INTERVAL", "2026-12-01");
        interval.repeatInterval = 3;
        check("every 3 days day 3", due(interval, "2026-12-04", true));
        check("every 3 days off day", !due(interval, "2026-12-05", true));
        com.shoujie.app.Db.Template monthly = t("MONTHLY", "2027-01-01");
        monthly.repeatMonthDay = 1;
        monthly.weekendShift = true;
        monthly.holidaySkip = false;
        check("monthly Saturday shifted away", !due(monthly, "2027-05-01", false));
        check("monthly shifted to Monday", due(monthly, "2027-05-03", false));
        check("weekday rule skips holiday", !due(t("WEEKDAYS", "2026-01-01"), "2026-10-01", true));
        check("holiday date 2027-02-05 skipped", !due(t("DAILY", "2026-01-01"), "2027-02-05", true));
        System.out.println("RecurrenceTest passed=" + passed + " failed=" + failed);
        if (failed > 0) System.exit(1);
    }

    private static boolean due(com.shoujie.app.Db.Template t, String date, boolean holidaySkip) {
        t.holidaySkip = holidaySkip;
        return Recurrence.isDue(t, date);
    }

    private static com.shoujie.app.Db.Template t(String type, String start) {
        com.shoujie.app.Db.Template t = new com.shoujie.app.Db.Template();
        t.repeatType = type;
        t.startDate = start;
        return t;
    }

    private static void check(String name, boolean ok) {
        if (ok) passed++; else failed++;
        System.out.println((ok ? "PASS " : "FAIL ") + name);
    }
}
