package com.shoujie.app;

import java.util.ArrayList;
import java.util.List;

/**
 * Weekly growth goals: small, reachable targets that give the sheep a purpose
 * between large level milestones. All progress comes from the existing weekly
 * Growth.Period values, so goals reset naturally each week without new storage.
 */
public final class GrowthGoalPolicy {
    public static final int KIND_FOCUS = 0;
    public static final int KIND_PLANS = 1;
    public static final int KIND_CHECKINS = 2;

    private GrowthGoalPolicy() {}

    public static final class Goal {
        public final int kind;
        public final long current;
        public final long target;

        Goal(int kind, long current, long target) {
            this.kind = kind;
            this.current = Math.max(0L, current);
            this.target = Math.max(1L, target);
        }

        public boolean isDone() {
            return current >= target;
        }

        public long remaining() {
            return Math.max(0L, target - current);
        }

        public int progressPercent() {
            return (int) Math.min(100L, current * 100L / target);
        }
    }

    public static int focusTargetMinutes(int level) {
        int tier = Math.max(0, Math.min(9, level / 3));
        return 30 + tier * 30;
    }

    public static int planTarget(int level) {
        return 2 + Math.max(0, Math.min(4, level / 3));
    }

    public static int checkinTarget(int level) {
        return 3 + Math.max(0, Math.min(4, level / 5));
    }

    public static List<Goal> goals(int level, long focusSeconds, int planDone, int checkinDone) {
        List<Goal> out = new ArrayList<>();
        out.add(new Goal(KIND_FOCUS, Math.max(0L, focusSeconds),
                focusTargetMinutes(level) * 60L));
        out.add(new Goal(KIND_PLANS, planDone, planTarget(level)));
        out.add(new Goal(KIND_CHECKINS, checkinDone, checkinTarget(level)));
        return out;
    }

    public static int completedCount(List<Goal> goals) {
        int done = 0;
        if (goals == null) return 0;
        for (Goal g : goals) if (g != null && g.isDone()) done++;
        return done;
    }
}
