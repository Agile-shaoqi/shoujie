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
        System.out.println("GrowthTest passed");
    }
    private static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
    }
}
