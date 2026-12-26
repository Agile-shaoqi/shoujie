package com.shoujie.app;

/** Turns a review observation into one small, concrete action for next week. */
public final class ReviewNextStepPolicy {
    private ReviewNextStepPolicy() {
    }

    public static String nextStep(String topInterruptCategory) {
        if (FocusFlow.CAT_DISTRACTED.equals(topInterruptCategory)) {
            return Lang.t("下周一先做一件小事：开始前把手机放到伸手够不到的地方。");
        }
        if (FocusFlow.CAT_INTERRUPTED.equals(topInterruptCategory)) {
            return Lang.t("下周一先做一件小事：开始前打开勿扰，把通知挡在界外。");
        }
        if (FocusFlow.CAT_TASK_DONE.equals(topInterruptCategory)) {
            return Lang.t("下周一先做一件小事：把大任务拆成两步，先完成最小的一步。");
        }
        if (FocusFlow.CAT_ERRAND.equals(topInterruptCategory)) {
            return Lang.t("下周一先做一件小事：手边放张纸，想到杂事就记下，专注结束再处理。");
        }
        if (FocusFlow.CAT_OTHER.equals(topInterruptCategory)) {
            return Lang.t("下周一先做一件小事：先排一个 10 分钟的小专注，给自己一个轻松的开头。");
        }
        return Lang.t("下周一先做一件小事：把最重要的一件事，放进当天第一个专注时段。");
    }

    public static String weekDelta(long thisWeekSeconds, long lastWeekSeconds) {
        if (lastWeekSeconds <= 0) return "";
        long delta = thisWeekSeconds - lastWeekSeconds;
        if (Math.abs(delta) < 300) return Lang.t("和上周相比，节奏差不多。");
        int percent = Math.round(Math.abs(delta) * 100f / lastWeekSeconds);
        if (delta > 0) return Lang.t("比上周多专注了 ") + percent + Lang.t("%。");
        return Lang.t("比上周少专注了 ") + percent + Lang.t("%。下周只选一件最重要的事。");
    }
}
