package com.shoujie.app;

/** A short weekly story and gentle reply written from the sheep's point of view. */
public final class SheepJournalPolicy {
    private SheepJournalPolicy() {
    }

    public static String weeklyStory(long focusSeconds, int planDone, int checkinDone,
                                     int streakDays, int level) {
        if (focusSeconds <= 0 && planDone <= 0 && checkinDone <= 0) {
            return Lang.t("这周小羊在草地上打了个盹。下周从一个 10 分钟的小专注开始，我就会醒来陪你。");
        }
        String focus = Util.formatDurationShort(focusSeconds);
        if (streakDays >= 3) {
            return Lang.t("这周你专注了 ") + focus + Lang.t("，完成 ")
                    + planDone + Lang.t(" 项计划、") + checkinDone + Lang.t(" 次打卡。连续 ")
                    + streakDays + Lang.t(" 天都有成长，小羊把最亮的星星别在了花环上。");
        }
        if (planDone >= 5) {
            return Lang.t("这周你专注了 ") + focus + Lang.t("，完成 ")
                    + planDone + Lang.t(" 项计划。小羊跟着你走过 Lv.") + level
                    + Lang.t(" 的草地，把每一步都记进了成长手账。");
        }
        return Lang.t("这周你专注了 ") + focus + Lang.t("，完成 ")
                + planDone + Lang.t(" 项计划、") + checkinDone
                + Lang.t(" 次打卡。小羊收藏了这些小小的坚持，下周继续慢慢来。");
    }

    public static String letterReply(boolean hasFocus) {
        if (hasFocus) return Lang.t("小羊回信：谢谢你认真度过的时间，我会把这份专注好好收好。");
        return Lang.t("小羊回信：没关系，先把今天过好。你想开始的时候，我就在草原上等你。");
    }

    public static String seasonOutfit(int month) {
        if (month >= 3 && month <= 5) return Lang.t("春季 · 小羊戴着新长的嫩芽花环");
        if (month >= 6 && month <= 8) return Lang.t("夏季 · 小羊换上了薄薄的亚麻围巾");
        if (month >= 9 && month <= 11) return Lang.t("秋季 · 小羊的铃铛旁多了一片枫叶");
        return Lang.t("冬季 · 小羊戴上了暖绒耳罩");
    }
}
