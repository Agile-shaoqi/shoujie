import com.shoujie.app.PowerPolicy;

public class PowerPolicyTest {
    private static int checks;
    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }
    public static void main(String[] args) {
        check(PowerPolicy.liveTickerDelayMs(0, true) == 1000L, "active home countdown ticks every second");
        check(PowerPolicy.liveTickerDelayMs(0, false) == 5000L, "idle home backs off to five seconds");
        check(PowerPolicy.liveTickerDelayMs(4, false) == 2000L, "Me card checks lock state every two seconds");
        check(PowerPolicy.liveTickerDelayMs(1, true) == 5000L, "unrelated plan tab stays slow");
        check(PowerPolicy.liveTickerDelayMs(2, true) == 5000L, "unrelated calendar tab stays slow");
        check(PowerPolicy.liveTickerDelayMs(3, false) == 5000L, "unrelated check-in tab stays slow");
        check(PowerPolicy.accessibilityTickDelayMs(true, false) == 2000L, "active lock keeps two-second fallback");
        check(PowerPolicy.accessibilityTickDelayMs(false, true) == 2000L, "visible overlay keeps two-second polling");
        check(PowerPolicy.accessibilityTickDelayMs(false, false) == 5000L, "idle accessibility fallback backs off to five seconds");
        System.out.println("PowerPolicyTest OK (" + checks + " checks)");
    }
}
