package com.shoujie.app;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 应用内使用说明与指引，可随时从“我的”打开。 */
public class GuideActivity extends ShoujieActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Skin.applySecondaryWindow(this);
        final Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        col.setPadding(pad, dp(12), pad, dp(30));
        scroll.addView(col, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText(Lang.t("返回"));
        back.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_back_arrow, 0, 0, 0);
        back.setCompoundDrawablePadding(dp(2));
        back.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(p.accentText));
        back.setTextColor(p.accentText);
        back.setTextSize(15);
        back.setPadding(0, dp(8), dp(18), dp(8));
        back.setClickable(true);
        back.setFocusable(true);
        back.setOnClickListener(v -> finish());
        Ui.bindPressAnimations(back);
        header.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView title = new TextView(this);
        title.setText(Lang.t("使用说明与指引"));
        title.setTextColor(p.ink);
        title.setTextSize(22);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView sub = new TextView(this);
        sub.setText(Lang.t("守界 · 专注、锁机、计划、打卡、成长、备份与桌面组件，一页看懂"));
        sub.setTextColor(p.muted);
        sub.setTextSize(13f);
        sub.setPadding(0, dp(4), 0, dp(14));
        col.addView(sub);

        addSection(col, p, Lang.t("快速上手"),
                Lang.t("1. “我的”里先添加分类，并打开无障碍、悬浮窗和通知权限。\n")
                + Lang.t("2. 主页选正计时、倒计时或时间段，点开始；开始前可改任务、分类、锁机和时长。\n")
                + Lang.t("3. 底部导航进入计划、日历、打卡、我的；成长、备份和设置在“我的”页。"));
        addSection(col, p, Lang.t("专注与锁机"),
                Lang.t("锁机开启后拦截非白名单应用；点 Home 会收起锁机页。深度锁不能暂停或暂离。\n")
                + Lang.t("非深度锁每天可暂停 2 次；30 分钟以上任务可暂离。番茄钟、结束备注、中断原因和临时切换任务在开始/结束流程中。\n")
                + Lang.t("通知栏可暂停、继续、提前结束、延长 5 分钟；全屏页可开白噪音或查看白名单。\n")
                + Lang.t("首页开始专注卡可直接选常用时长，并切换锁机开关。"));
        addSection(col, p, Lang.t("计划、打卡、日历"),
                Lang.t("计划页可新建计划；重复支持每天、工作日、每 N 天、每周指定日、每月某日，可跳过节假日、周末顺延。\n")
                + Lang.t("打卡可设目标次数，添加文字/图片/视频证明；长按或点“⋯”可顺延、重新打开、删除。\n")
                + Lang.t("计划/打卡详情可“只改这一次”或“改全部重复”；历史可复制、批量标记、筛选，删除后 10 秒内可撤销。\n")
                + Lang.t("日历选中日期后用“＋计划 / ＋打卡 / ＋未来”；未来倒计时支持重复、提醒、封面、归档和筛选。\n")
                + Lang.t(".ics 可在“我的”里手动导入导出。"));
        addSection(col, p, Lang.t("小羊成长"),
                Lang.t("“我的”页小羊成长卡进入详情；专注、计划、打卡会积累经验、称号、图鉴、成长日记和周报。\n")
                + Lang.t("点小羊摸摸，长按喂草；性格影响语气、行为和反应，不改变外观。\n")
                + Lang.t("完成专注/计划/打卡后会有小羊回信；未读时底部“我的”显示红点。\n")
                + Lang.t("成长数据可在成长页“更多”里导出纯文本/JSON/CSV，或从 JSON 合并恢复。"));
        addSection(col, p, Lang.t("备份与恢复"),
                Lang.t("“我的 → 备份中心”：导出/导入、加密备份、自动备份、合并导入、撤销上次导入。\n")
                + Lang.t("自动备份每天首次打开保存一次，默认保留 7 份，可调 3/7/14/30 份。\n")
                + Lang.t("导入/恢复前会校验并预览；重复项默认保留本机，可选追加；恢复前自动留回退点。\n")
                + Lang.t("备份只保存在本机，不上传网络；换手机或卸载前先导出。"));
        addSection(col, p, Lang.t("组件与快捷方式"),
                Lang.t("长按桌面 → 小组件 → 守界，可添加七类组件；快捷计时、今日计划打卡、小羊成长可直接操作。\n")
                + Lang.t("长按应用图标可快速开始专注、新建计划/倒计时/打卡或进入小羊成长。"));
        addSection(col, p, Lang.t("外观与权限"),
                Lang.t("“我的 → 外观”可改背景、强调色、深浅色和动画等级。\n")
                + Lang.t("“我的 → 守护权限自检”检查无障碍、悬浮窗、通知、精确闹钟、电池优化和 Shizuku 状态。\n")
                + Lang.t("“我的 → 语言”切换简体中文 / English。"));
        addSection(col, p, Lang.t("作者与说明"),
                Lang.t("作者：Agile_少柒\n")
                + Lang.t("本软件永久免费使用；仅限个人非商业使用，禁止出售、商用或二次收费分发。\n")
                + Lang.t("第一次使用的提示可以点“跳过，不再提示”；之后仍可在“我的 → 使用说明与指引”随时打开本页。"));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setPadding(dp(4), dp(18), dp(4), dp(4));
        TextView author = new TextView(this);
        author.setText(Lang.t("Agile_少柒"));
        author.setTextColor(p.ink);
        author.setTextSize(18);
        author.setTypeface(Typeface.create("serif", Typeface.ITALIC));
        footer.addView(author);
        TextView rights = new TextView(this);
        rights.setText(Lang.t("永久免费使用 · 禁止商用"));
        rights.setTextColor(p.muted);
        rights.setTextSize(13);
        rights.setPadding(0, dp(4), 0, 0);
        footer.addView(rights);
        col.addView(footer);

        setContentView(scroll);
        Ui.bindPressAnimations(findViewById(android.R.id.content));
    }

    private void addSection(LinearLayout col, Skin.Palette p, String heading, String body) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.roundRect(p.cardFill, dp(20), p.cardBorder, dp(1)));
        int pad = dp(16);
        card.setPadding(pad, dp(14), pad, dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        col.addView(card, lp);
        TextView h = new TextView(this);
        h.setText(heading);
        h.setTextColor(p.ink);
        h.setTextSize(16);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        card.addView(h);
        TextView b = new TextView(this);
        b.setText(body);
        b.setTextColor(p.muted);
        b.setTextSize(13);
        b.setLineSpacing(dp(3), 1.05f);
        b.setPadding(0, dp(8), 0, 0);
        card.addView(b);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
