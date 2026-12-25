package com.shoujie.app;

/** 24 solar-term dates for 2026-2035, in the usual Lichun-to-Dahan order. */
public final class SolarTerms {
    public static final String[] KEYS = {
            "lichun", "yushui", "jingzhe", "chunfen", "qingming", "guyu",
            "lixia", "xiaoman", "mangzhong", "xiazhi", "xiaoshu", "dashu",
            "liqiu", "chushu", "bailu", "qiufen", "hanlu", "shuangjiang",
            "lidong", "xiaoxue", "daxue", "dongzhi", "xiaohan", "dahan"
    };
    public static final String[] NAMES = {
            "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
            "立夏", "小满", "芒种", "夏至", "小暑", "大暑",
            "立秋", "处暑", "白露", "秋分", "寒露", "霜降",
            "立冬", "小雪", "大雪", "冬至", "小寒", "大寒"
    };
    public static final int[] DARK_RES = {
            R.drawable.festival_lichun_dark, R.drawable.festival_yushui_dark, R.drawable.festival_jingzhe_dark,
            R.drawable.festival_chunfen_dark, R.drawable.festival_qingming_dark, R.drawable.festival_guyu_dark,
            R.drawable.festival_lixia_dark, R.drawable.festival_xiaoman_dark, R.drawable.festival_mangzhong_dark,
            R.drawable.festival_xiazhi_dark, R.drawable.festival_xiaoshu_dark, R.drawable.festival_dashu_dark,
            R.drawable.festival_liqiu_dark, R.drawable.festival_chushu_dark, R.drawable.festival_bailu_dark,
            R.drawable.festival_qiufen_dark, R.drawable.festival_hanlu_dark, R.drawable.festival_shuangjiang_dark,
            R.drawable.festival_lidong_dark, R.drawable.festival_xiaoxue_dark, R.drawable.festival_daxue_dark,
            R.drawable.festival_dongzhi_dark, R.drawable.festival_xiaohan_dark, R.drawable.festival_dahan_dark
    };
    public static final int[] BRIGHT_RES = {
            R.drawable.festival_lichun_bright, R.drawable.festival_yushui_bright, R.drawable.festival_jingzhe_bright,
            R.drawable.festival_chunfen_bright, R.drawable.festival_qingming_bright, R.drawable.festival_guyu_bright,
            R.drawable.festival_lixia_bright, R.drawable.festival_xiaoman_bright, R.drawable.festival_mangzhong_bright,
            R.drawable.festival_xiazhi_bright, R.drawable.festival_xiaoshu_bright, R.drawable.festival_dashu_bright,
            R.drawable.festival_liqiu_bright, R.drawable.festival_chushu_bright, R.drawable.festival_bailu_bright,
            R.drawable.festival_qiufen_bright, R.drawable.festival_hanlu_bright, R.drawable.festival_shuangjiang_bright,
            R.drawable.festival_lidong_bright, R.drawable.festival_xiaoxue_bright, R.drawable.festival_daxue_bright,
            R.drawable.festival_dongzhi_bright, R.drawable.festival_xiaohan_bright, R.drawable.festival_dahan_bright
    };
    private static final int START_YEAR = 2026;
    private static final String[][] DATES = {
            {"2026-02-04", "2026-02-18", "2026-03-05", "2026-03-20", "2026-04-05", "2026-04-20", "2026-05-05", "2026-05-21", "2026-06-05", "2026-06-21", "2026-07-07", "2026-07-23", "2026-08-07", "2026-08-23", "2026-09-07", "2026-09-23", "2026-10-08", "2026-10-23", "2026-11-07", "2026-11-22", "2026-12-07", "2026-12-22", "2026-01-05", "2026-01-20"},
            {"2027-02-04", "2027-02-19", "2027-03-06", "2027-03-21", "2027-04-05", "2027-04-20", "2027-05-06", "2027-05-21", "2027-06-06", "2027-06-21", "2027-07-07", "2027-07-23", "2027-08-08", "2027-08-23", "2027-09-08", "2027-09-23", "2027-10-08", "2027-10-23", "2027-11-07", "2027-11-22", "2027-12-07", "2027-12-22", "2027-01-05", "2027-01-20"},
            {"2028-02-04", "2028-02-19", "2028-03-05", "2028-03-20", "2028-04-04", "2028-04-19", "2028-05-05", "2028-05-20", "2028-06-05", "2028-06-21", "2028-07-06", "2028-07-22", "2028-08-07", "2028-08-22", "2028-09-07", "2028-09-22", "2028-10-08", "2028-10-23", "2028-11-07", "2028-11-22", "2028-12-06", "2028-12-21", "2028-01-06", "2028-01-20"},
            {"2029-02-03", "2029-02-18", "2029-03-05", "2029-03-20", "2029-04-04", "2029-04-20", "2029-05-05", "2029-05-21", "2029-06-05", "2029-06-21", "2029-07-07", "2029-07-22", "2029-08-07", "2029-08-23", "2029-09-07", "2029-09-23", "2029-10-08", "2029-10-23", "2029-11-07", "2029-11-22", "2029-12-07", "2029-12-21", "2029-01-05", "2029-01-20"},
            {"2030-02-04", "2030-02-18", "2030-03-05", "2030-03-20", "2030-04-05", "2030-04-20", "2030-05-05", "2030-05-21", "2030-06-05", "2030-06-21", "2030-07-07", "2030-07-23", "2030-08-07", "2030-08-23", "2030-09-07", "2030-09-23", "2030-10-08", "2030-10-23", "2030-11-07", "2030-11-22", "2030-12-07", "2030-12-22", "2030-01-05", "2030-01-20"},
            {"2031-02-04", "2031-02-19", "2031-03-06", "2031-03-21", "2031-04-05", "2031-04-20", "2031-05-06", "2031-05-21", "2031-06-06", "2031-06-21", "2031-07-07", "2031-07-23", "2031-08-08", "2031-08-23", "2031-09-08", "2031-09-23", "2031-10-08", "2031-10-23", "2031-11-07", "2031-11-22", "2031-12-07", "2031-12-22", "2031-01-05", "2031-01-20"},
            {"2032-02-04", "2032-02-19", "2032-03-05", "2032-03-20", "2032-04-04", "2032-04-19", "2032-05-05", "2032-05-20", "2032-06-05", "2032-06-21", "2032-07-06", "2032-07-22", "2032-08-07", "2032-08-22", "2032-09-07", "2032-09-22", "2032-10-08", "2032-10-23", "2032-11-07", "2032-11-22", "2032-12-06", "2032-12-21", "2032-01-06", "2032-01-20"},
            {"2033-02-03", "2033-02-18", "2033-03-05", "2033-03-20", "2033-04-04", "2033-04-20", "2033-05-05", "2033-05-21", "2033-06-05", "2033-06-21", "2033-07-07", "2033-07-22", "2033-08-07", "2033-08-23", "2033-09-07", "2033-09-23", "2033-10-08", "2033-10-23", "2033-11-07", "2033-11-22", "2033-12-07", "2033-12-21", "2033-01-05", "2033-01-20"},
            {"2034-02-04", "2034-02-18", "2034-03-05", "2034-03-20", "2034-04-05", "2034-04-20", "2034-05-05", "2034-05-21", "2034-06-05", "2034-06-21", "2034-07-07", "2034-07-23", "2034-08-07", "2034-08-23", "2034-09-07", "2034-09-23", "2034-10-08", "2034-10-23", "2034-11-07", "2034-11-22", "2034-12-07", "2034-12-22", "2034-01-05", "2034-01-20"},
            {"2035-02-04", "2035-02-19", "2035-03-06", "2035-03-21", "2035-04-05", "2035-04-20", "2035-05-05", "2035-05-21", "2035-06-06", "2035-06-21", "2035-07-07", "2035-07-23", "2035-08-07", "2035-08-23", "2035-09-08", "2035-09-23", "2035-10-08", "2035-10-23", "2035-11-07", "2035-11-22", "2035-12-07", "2035-12-22", "2035-01-05", "2035-01-20"},
    };

    private SolarTerms() {
    }

    public static int indexOfKey(String key) {
        if (key == null) return -1;
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(key)) return i;
        }
        return -1;
    }

    public static boolean isSolarTermTheme(String theme) {
        return indexOfKey(theme) >= 0;
    }

    public static String themeForDate(String date) {
        if (date == null || date.length() < 10) return null;
        int year;
        try {
            year = Integer.parseInt(date.substring(0, 4));
        } catch (Exception e) {
            return null;
        }
        int yi = year - START_YEAR;
        if (yi < 0 || yi >= DATES.length) return null;
        for (int i = 0; i < DATES[yi].length; i++) {
            if (date.equals(DATES[yi][i])) return KEYS[i];
        }
        return null;
    }

    public static int backgroundRes(String theme, boolean dark) {
        int idx = indexOfKey(theme);
        if (idx < 0) return 0;
        return dark ? DARK_RES[idx] : BRIGHT_RES[idx];
    }
}
