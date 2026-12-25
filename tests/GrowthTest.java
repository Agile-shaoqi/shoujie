public class GrowthTest {
    public static void main(String[] args) {
        check(com.shoujie.app.Growth.levelForExp(0) == 1, "0 exp level");
        check(com.shoujie.app.Growth.levelForExp(199) == 1, "199 exp level");
        check(com.shoujie.app.Growth.levelForExp(200) == 2, "200 exp level");
        check(com.shoujie.app.Growth.levelForExp(499) == 2, "499 exp level");
        check(com.shoujie.app.Growth.levelForExp(500) == 3, "500 exp level");
        check(com.shoujie.app.Growth.levelThreshold(1) == 0, "threshold 1");
        check(com.shoujie.app.Growth.levelThreshold(2) == 200, "threshold 2");
        check(com.shoujie.app.Growth.levelThreshold(3) == 500, "threshold 3");
        check(com.shoujie.app.Growth.stageForLevel(1) == 1, "stage lv1");
        check(com.shoujie.app.Growth.stageForLevel(2) == 1, "stage lv2");
        check(com.shoujie.app.Growth.stageForLevel(3) == 3, "stage lv3");
        check(com.shoujie.app.Growth.stageForLevel(4) == 3, "stage lv4");
        check(com.shoujie.app.Growth.stageForLevel(5) == 5, "stage lv5");
        check(com.shoujie.app.Growth.stageForLevel(9) == 5, "stage lv9");
        check(com.shoujie.app.Growth.stageForLevel(10) == 10, "stage lv10");
        check(com.shoujie.app.Growth.stageForLevel(99) == 10, "stage lv99");
        check(com.shoujie.app.Growth.nextStageLevel(1) == 3, "next stage lv1");
        check(com.shoujie.app.Growth.nextStageLevel(3) == 5, "next stage lv3");
        check(com.shoujie.app.Growth.nextStageLevel(5) == 10, "next stage lv5");
        check(com.shoujie.app.Growth.nextStageLevel(10) == 0, "next stage complete");
        check("初来报到".equals(com.shoujie.app.Growth.stageName(1)), "stage name lv1");
        check("听见你啦".equals(com.shoujie.app.Growth.stageName(3)), "stage name lv3");
        check("暖暖陪伴".equals(com.shoujie.app.Growth.stageName(5)), "stage name lv5");
        check("草原小寿星".equals(com.shoujie.app.Growth.stageName(10)), "stage name lv10");
        check(com.shoujie.app.Growth.remainingInteractions(false, 0) == 3, "pet remaining start");
        check(com.shoujie.app.Growth.remainingInteractions(false, 2) == 1, "pet remaining one");
        check(com.shoujie.app.Growth.remainingInteractions(false, 3) == 0, "pet exhausted");
        check(com.shoujie.app.Growth.remainingInteractions(false, 99) == 0, "pet not negative");
        check(com.shoujie.app.Growth.remainingInteractions(true, 0) == 1, "feed remaining start");
        check(com.shoujie.app.Growth.remainingInteractions(true, 1) == 0, "feed exhausted");
        check(com.shoujie.app.Growth.remainingInteractions(true, -4) == 1, "feed clamps used");
        String goal3 = com.shoujie.app.Growth.nextUnlockText(0);
        check(goal3.contains("Lv.3") && goal3.contains("500") && goal3.contains("小铜铃"), "goal lv3");
        String goal5 = com.shoujie.app.Growth.nextUnlockText(500);
        check(goal5.contains("Lv.5") && goal5.contains("900") && goal5.contains("围巾"), "goal lv5");
        String goal10 = com.shoujie.app.Growth.nextUnlockText(1400);
        check(goal10.contains("Lv.10") && goal10.contains("4000") && goal10.contains("野花环"), "goal lv10");
        String goalDone = com.shoujie.app.Growth.nextUnlockText(5400);
        check(goalDone.contains("已解锁全部成长外观"), "goal complete");
        String longEarly = com.shoujie.app.Growth.longTermText(0);
        check(longEarly.contains("Lv.3") && longEarly.contains("500")
                && longEarly.contains("一级一级继续累积"), "long-term before first look");
        String longMiddle = com.shoujie.app.Growth.longTermText(500);
        check(longMiddle.contains("Lv.5") && longMiddle.contains("900"), "long-term before scarf");
        String longBeforeLv10 = com.shoujie.app.Growth.longTermText(1400);
        check(longBeforeLv10.contains("Lv.10") && longBeforeLv10.contains("4000"), "long-term before Lv.10");
        String longAfterLv10 = com.shoujie.app.Growth.longTermText(5400);
        check(longAfterLv10.contains("Lv.11") && longAfterLv10.contains("1100")
                && longAfterLv10.contains("成长仍在继续"), "long-term continues after Lv.10");
        String longHigh = com.shoujie.app.Growth.longTermText(20000);
        check(longHigh.contains("Lv.") && longHigh.contains("成长仍在继续"), "long-term never ends");
        check(com.shoujie.app.GrowthSceneView.tickDelayMs(true, "walk", true, true, true) == 500L,
                "reduce motion keeps only a slow status tick");
        check(com.shoujie.app.GrowthSceneView.tickDelayMs(false, "walk", false, false, false) == 33L,
                "walking keeps smooth frame pacing");
        check(com.shoujie.app.GrowthSceneView.tickDelayMs(false, "idle", false, false, false) == 120L,
                "still scene avoids the old 20fps redraw loop");
        check(com.shoujie.app.GrowthSceneView.tickDelayMs(false, "idle", true, false, false) == 70L,
                "rain and snow can animate faster");
        check(com.shoujie.app.GrowthSceneView.tickDelayMs(false, "idle", false, true, false) == 90L,
                "drifting clouds use a gentle cadence");
        check(com.shoujie.app.GrowthSceneView.tickDelayMs(false, "idle", false, false, true) == 50L,
                "typing bubble reveals promptly");
        System.out.println("GrowthTest passed");
    }
    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
}
