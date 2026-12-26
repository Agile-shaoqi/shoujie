import com.shoujie.app.QuietMode;

public class QuietModeTest {
    private static int checks;
    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        check(!QuietMode.shouldCycleBubbles(true), "gentle mode stops cycling bubbles");
        check(QuietMode.shouldCycleBubbles(false), "normal mode can cycle bubbles");
        check("完成 25m".equals(QuietMode.endNotificationText(true, "完成 25m", "小羊来信")),
                "gentle end notification stays factual");
        check("小羊来信".equals(QuietMode.endNotificationText(false, "完成 25m", "小羊来信")),
                "normal end notification may use the letter");
        check("完成 25m".equals(QuietMode.endNotificationText(false, "完成 25m", "  ")),
                "empty letter falls back to factual summary");
        check("".equals(QuietMode.endNotificationText(true, null, "x")), "null factual is safe");
        System.out.println("QuietModeTest OK (" + checks + " checks)");
    }
}
