package com.shoujie.app;

/**
 * 专注流程扩展的公共常量与文案映射：中断/结束原因、记录类型。
 *
 * <p>原因类别是稳定英文码，存库不随界面语言变化；展示时经 {@link #label(String)} 取当前语言文案。</p>
 */
public final class FocusFlow {
    private FocusFlow() {
    }

    public static final String CAT_DISTRACTED = "DISTRACTED";
    public static final String CAT_INTERRUPTED = "INTERRUPTED";
    public static final String CAT_TASK_DONE = "TASK_DONE";
    public static final String CAT_ERRAND = "ERRAND";
    public static final String CAT_OTHER = "OTHER";
    /** 自然到点 / 按计划结束。 */
    public static final String CAT_ON_PLAN = "ON_PLAN";
    /** 通知栏、小组件等无法弹窗的入口默认落库，之后可在复盘补选。 */
    public static final String CAT_UNKNOWN = "UNKNOWN";

    public static final String KIND_END = "END";
    public static final String KIND_AUTO = "AUTO";
    public static final String KIND_PAUSE = "PAUSE";
    public static final String KIND_AWAY = "AWAY";
    public static final String KIND_SWITCH = "SWITCH";

    /** 供用户选择的五类中断原因（不含“按计划结束/未选择”）。 */
    public static final String[] CHOICES = {
            CAT_DISTRACTED, CAT_INTERRUPTED, CAT_TASK_DONE, CAT_ERRAND, CAT_OTHER
    };

    public static String label(String category) {
        if (CAT_DISTRACTED.equals(category)) return Lang.t("走神");
        if (CAT_INTERRUPTED.equals(category)) return Lang.t("被打断");
        if (CAT_TASK_DONE.equals(category)) return Lang.t("任务完成");
        if (CAT_ERRAND.equals(category)) return Lang.t("临时有事");
        if (CAT_OTHER.equals(category)) return Lang.t("其他");
        if (CAT_ON_PLAN.equals(category)) return Lang.t("按计划结束");
        return Lang.t("未选择原因");
    }

    /** 空值或未知值统一归类为“未选择原因”，避免统计里出现无法解释的散落类别。 */
    public static String normalize(String category) {
        if (CAT_DISTRACTED.equals(category) || CAT_INTERRUPTED.equals(category)
                || CAT_TASK_DONE.equals(category) || CAT_ERRAND.equals(category)
                || CAT_OTHER.equals(category) || CAT_ON_PLAN.equals(category)
                || CAT_UNKNOWN.equals(category)) return category;
        return CAT_UNKNOWN;
    }

    /** 界面里展示的简短记录文本；没有原因时返回空串。 */
    public static String reasonText(String category) {
        if (category == null || category.isEmpty()) return "";
        return label(category);
    }

    /**
     * 兼容旧调用方（Ui / LockOverlay / EmergencyActivity / Widget 等）只传一段原因文字的入口：
     * 尽量把文字映射到类别，无法判断时归为“未选择原因”，不编造原因。
     */
    public static String categoryForLegacyReason(String reason) {
        String r = reason == null ? "" : reason.trim();
        if (r.isEmpty()) return CAT_UNKNOWN;
        if (r.contains("按计划结束")) return CAT_ON_PLAN;
        if (r.contains("紧急事务") || r.contains("临时有事") || r.contains("切换任务")) return CAT_ERRAND;
        if (r.contains("被打断") || r.contains("通知栏")) return CAT_UNKNOWN;
        if (r.contains("走神")) return CAT_DISTRACTED;
        if (r.contains("任务完成")) return CAT_TASK_DONE;
        if (r.contains("身体不适") || r.contains("其他") || r.contains("紧急结束")) return CAT_OTHER;
        return CAT_UNKNOWN;
    }
}
