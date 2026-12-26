package com.shoujie.app;

/** Explains every guardian permission and the brand-specific setup path. */
public final class SetupGuidePolicy {
    private SetupGuidePolicy() {
    }

    public static String why(String key) {
        if ("accessibility".equals(key)) return "为什么需要：识别你是否打开了非白名单应用，并显示守界锁机页。";
        if ("overlay".equals(key)) return "为什么需要：在分心应用上方显示锁机层，让白名单以外的应用留在门外。";
        if ("notification".equals(key)) return "为什么需要：显示专注进行中、计划到点和结束提醒。";
        if ("exact".equals(key)) return "为什么需要：在计划到点、专注结束时准时提醒。";
        if ("battery".equals(key)) return "为什么需要：减少系统清理后台后计时或提醒停摆。";
        if ("shizuku".equals(key)) return "可选能力：借助 Shizuku 在系统重启或更新后自动补回无障碍服务。";
        return "";
    }

    public static String fallback(String key) {
        if ("accessibility".equals(key)) return "未开启：到点提醒仍可用，但离开守界后无法拦截分心应用。";
        if ("overlay".equals(key)) return "未开启：可照常计时，但锁机浮层无法弹出。";
        if ("notification".equals(key)) return "未开启：仍能计时，但离开应用后可能收不到提醒。";
        if ("exact".equals(key)) return "未开启：提醒可能延后，系统会改用近似时间。";
        if ("battery".equals(key)) return "未优化：长时间锁机或后台计时更容易被系统暂停。";
        if ("shizuku".equals(key)) return "未启用：不影响手动开启无障碍；重启后需要自己重新打开。";
        return "";
    }

    public static String brandHint(String manufacturer, String model) {
        String brand = manufacturer == null ? "" : manufacturer.trim().toLowerCase(java.util.Locale.ROOT);
        String device = (model == null || model.trim().isEmpty()) ? "当前设备" : model.trim();
        String path;
        if (brand.contains("xiaomi") || brand.contains("redmi")) {
            path = "小米/Redmi：设置 → 应用设置 → 授权管理 → 自启动，并在省电策略中选“无限制”。";
        } else if (brand.contains("huawei") || brand.contains("honor")) {
            path = "华为/荣耀：设置 → 应用 → 应用启动管理 → 守界，改为手动管理并允许自启动、关联启动和后台活动。";
        } else if (brand.contains("oppo") || brand.contains("oneplus") || brand.contains("realme")) {
            path = "OPPO/一加/realme：设置 → 电池 → 后台耗电管理 → 守界，允许完全后台行为。";
        } else if (brand.contains("vivo") || brand.contains("iqoo")) {
            path = "vivo/iQOO：设置 → 电池 → 后台耗电管理 → 守界，选择允许高耗电；并在权限中允许自启动。";
        } else if (brand.contains("samsung")) {
            path = "三星：设置 → 电池 → 后台使用限制，把守界加入“从不会自动停用”的应用。";
        } else {
            path = "通用路径：设置 → 应用 → 守界 → 电池/后台，关闭省电限制并允许后台运行。";
        }
        return Lang.t(device + " · ") + Lang.t(path);
    }

    public static String readyLabel(boolean ready, boolean optional) {
        if (optional) return Lang.t(ready ? "已启用" : "可选");
        return Lang.t(ready ? "已就绪" : "待开启");
    }
}
