package com.shoujie.app;

/** Pure copy and slot rules for plan estimates, steps and gentle rescheduling. */
public final class PlanCoachPolicy {
    private PlanCoachPolicy() {
    }

    public static String estimateDeltaText(int estimatedMin, long actualSeconds) {
        if (estimatedMin <= 0) return "";
        long actualMin = actualSeconds <= 0 ? 0 : Math.max(1, Math.round(actualSeconds / 60.0));
        if (actualMin == 0) return Lang.t("还没有产生专注时长。");
        if (actualMin > Math.round(estimatedMin * 1.25)) {
            return Lang.t("实际 ") + actualMin + Lang.t(" 分钟，比预计多 ")
                    + (actualMin - estimatedMin) + Lang.t(" 分钟。下次给这类任务多留一点缓冲。");
        }
        if (actualMin < Math.round(estimatedMin * 0.75)) {
            return Lang.t("实际 ") + actualMin + Lang.t(" 分钟，比预计少了 ")
                    + (estimatedMin - actualMin) + Lang.t(" 分钟。可以把预计时长调紧一点。");
        }
        return Lang.t("实际 ") + actualMin + Lang.t(" 分钟，和预计差不多，估时挺准。");
    }

    /** Next clean five-minute slot, never in the past. */
    public static int nextSlot(int nowMinutes) {
        int floor = Math.max(0, Math.min(23 * 60 + 55, nowMinutes));
        return Math.min(23 * 60 + 55, ((floor + 4) / 5) * 5);
    }

    public static boolean isOverdue(String date, String today) {
        return date != null && today != null && date.compareTo(today) < 0;
    }

    public static String stepProgress(int done, int total) {
        if (total <= 0) return Lang.t("还没有步骤，点下面添加第一步。");
        return Lang.t("已完成 ") + done + "/" + total + Lang.t(" 步");
    }
}
