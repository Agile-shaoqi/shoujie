import com.shoujie.app.RoutineCheckins;
import com.shoujie.app.YearBookPolicy;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class YearBookPolicyTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(YearBookPolicy.daysInYear(2024) == 366, "leap year has 366 days");
        check(YearBookPolicy.daysInYear(2026) == 365, "ordinary year has 365 days");
        check(YearBookPolicy.daysInYear(1900) == 365, "century non-leap year");
        check(YearBookPolicy.dayOfYear("2026-01-01") == 0, "first day index");
        check(YearBookPolicy.dayOfYear("2026-12-31") == 364, "last day index");
        check(YearBookPolicy.dayOfYear("2026-02-30") == -1, "invalid date rejected");

        check(YearBookPolicy.heatLevel(0) == 0, "zero heat");
        check(YearBookPolicy.heatLevel(1) == 1, "small heat");
        check(YearBookPolicy.heatLevel(20 * 60L) == 2, "twenty-minute boundary");
        check(YearBookPolicy.heatLevel(45 * 60L) == 3, "forty-five-minute heat");
        check(YearBookPolicy.heatLevel(2 * 3600L) == 4, "long session heat");
        check("0".equals(YearBookPolicy.hoursText(0)), "zero hours");
        check("0.5".equals(YearBookPolicy.hoursText(1800)), "less than ten hours keeps one decimal");
        check("12".equals(YearBookPolicy.hoursText(12 * 3600L)), "ten hours and above is whole hours");

        YearBookPolicy.Recap empty = YearBookPolicy.summarize(2026, new ArrayList<>());
        check(empty.totalSessions == 0 && empty.activeDays == 0, "empty totals");
        check(empty.peakMonth == -1 && empty.peakHour == -1 && empty.peakDayOfYear == -1, "empty peaks");
        check(empty.keywordKind == YearBookPolicy.KEYWORD_EMPTY, "empty keyword");
        check(empty.dailySeconds.length == 365, "daily buckets follow year length");
        check(empty.completionPercent == 0, "empty completion is zero");

        List<YearBookPolicy.Entry> rows = new ArrayList<>();
        rows.add(new YearBookPolicy.Entry("2025-12-31", 9000, true, 8));
        rows.add(new YearBookPolicy.Entry("2026-01-01", 1800, true, 7));
        rows.add(new YearBookPolicy.Entry("2026-01-02", 3600, true, 8));
        rows.add(new YearBookPolicy.Entry("2026-01-04", 7200, false, 9));
        rows.add(new YearBookPolicy.Entry("2026-12-31", 600, false, 23));
        rows.add(new YearBookPolicy.Entry("2026-02-30", 5000, true, 10));
        YearBookPolicy.Recap r = YearBookPolicy.summarize(2026, rows);
        check(r.totalSessions == 4, "outside year and invalid dates ignored");
        check(r.totalSeconds == 13200, "seconds total");
        check(r.activeDays == 4, "four active days");
        check(r.longestStreak == 2, "two consecutive active days");
        check(r.completedSessions == 2 && r.completionPercent == 50, "completion rounded");
        check(r.longestSessionSeconds == 7200, "longest session");
        check(r.peakMonth == 0 && r.peakHour == 9, "peak month and hour");
        check(r.peakDayOfYear == 3, "peak day");
        check(r.monthSeconds[0] == 12600L && r.monthSeconds[11] == 600L, "month totals");
        check(r.dailySeconds[3] == 7200L, "day bucket");
        check(r.keywordKind == YearBookPolicy.KEYWORD_SPROUT, "small year sprouts quietly");

        List<YearBookPolicy.Entry> steady = new ArrayList<>();
        for (int day = 0; day < 22; day++) {
            String date = String.format("2026-01-%02d", day + 1);
            steady.add(new YearBookPolicy.Entry(date, 1800, day % 10 != 0, 9));
        }
        YearBookPolicy.Recap rooted = YearBookPolicy.summarize(2026, steady);
        check(rooted.keywordKind == YearBookPolicy.KEYWORD_ROOTED, "22 consistent days root deeply");
        check(rooted.completionPercent == 86, "completion percent rounds to nearest");

        Set<String> routine = new HashSet<>();
        routine.add("2026-12-29");
        routine.add("2026-12-30");
        routine.add("2026-12-31");
        routine.add("2027-01-01");
        check(RoutineCheckins.streak(routine, "2027-01-01") == 4, "streak includes yesterday chain");
        check(RoutineCheckins.streak(routine, "2027-01-02") == 4, "today may still be open");
        check(RoutineCheckins.streak(routine, "2027-01-03") == 0, "old gap breaks current streak");
        check(RoutineCheckins.longestStreakInYear(routine, 2026) == 3, "longest routine streak stays in its year");
        System.out.println("YearBookPolicyTest passed: yearly aggregation, heat levels, keywords and routine streaks");
    }
}
