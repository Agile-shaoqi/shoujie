package com.shoujie.app;

/** Pure rules for postponing overdue plans without duplicating recurring/check-in cards. */
public final class PlanCarryPolicy {
    private PlanCarryPolicy() {
    }

    public static boolean isCarryable(String status, String timeType, long templateId) {
        return "PENDING".equals(status) && templateId == 0 && !"CHECKIN".equals(timeType);
    }
}
