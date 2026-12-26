import com.shoujie.app.LockManager;
import com.shoujie.app.SessionRecoveryPolicy;

public class SessionRecoveryTest {
    private static int checks;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        check(SessionRecoveryPolicy.decide(LockManager.STATUS_ACTIVE, 2000L, 1500L)
                == SessionRecoveryPolicy.SCHEDULE_END, "active future session reschedules end alarm");
        check(SessionRecoveryPolicy.decide(LockManager.STATUS_ACTIVE, 2000L, 2000L)
                == SessionRecoveryPolicy.END_NOW, "expired session ends immediately");
        check(SessionRecoveryPolicy.decide(LockManager.STATUS_ACTIVE, 2000L, 2500L)
                == SessionRecoveryPolicy.END_NOW, "overdue session ends after reboot");
        check(SessionRecoveryPolicy.decide(LockManager.STATUS_ACTIVE, 0L, 2500L)
                == SessionRecoveryPolicy.NONE, "open-ended session has no end alarm");
        check(SessionRecoveryPolicy.decide(LockManager.STATUS_PAUSED, 2000L, 2500L)
                == SessionRecoveryPolicy.PAUSED, "paused session is not auto-ended by recovery");
        check(SessionRecoveryPolicy.decide(LockManager.STATUS_AWAY, 2000L, 2500L)
                == SessionRecoveryPolicy.NONE, "away session is left to its own resume flow");
        check(SessionRecoveryPolicy.decide("ENDED", 2000L, 2500L)
                == SessionRecoveryPolicy.NONE, "ended session schedules nothing");
        System.out.println("SessionRecoveryTest OK (" + checks + " checks)");
    }
}
