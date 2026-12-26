package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class ReviewActivity extends ShoujieActivity {
    private View reviewView;
    private String reviewPeriod = "day";
    private int[] chartColors;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.view_review);
        reviewView = findViewById(android.R.id.content);
        chartColors = new int[]{
                getColor(R.color.chart_1), getColor(R.color.chart_2),
                getColor(R.color.chart_3), getColor(R.color.chart_4),
                getColor(R.color.chart_5), getColor(R.color.chart_6),
                getColor(R.color.chart_7)};
        findViewById(R.id.review_back).setOnClickListener(v -> finish());
        refreshReview();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshReview();
        Skin.applyAccentToView(this, reviewView);
    }

    private void refreshReview() {
        if (reviewView == null) return;
        TextView day = (TextView) reviewView.findViewById(R.id.review_day);
        TextView week = (TextView) reviewView.findViewById(R.id.review_week);
        TextView month = (TextView) reviewView.findViewById(R.id.review_month);
        day.setOnClickListener(v -> {
            reviewPeriod = "day";
            refreshReview();
        });
        week.setOnClickListener(v -> {
            reviewPeriod = "week";
            refreshReview();
        });
        month.setOnClickListener(v -> {
            reviewPeriod = "month";
            refreshReview();
        });
        boolean d = "day".equals(reviewPeriod);
        boolean w = "week".equals(reviewPeriod);
        boolean m = "month".equals(reviewPeriod);
        stylePeriod(day, d);
        stylePeriod(week, w);
        stylePeriod(month, m);

        Db db = Db.get(this);
        String today = Util.today();
        String from;
        String label;
        if (d) {
            from = today;
            label = Lang.t("今天");
        } else if (w) {
            from = Util.weekStart(today);
            label = Lang.t("本周");
        } else {
            from = Util.monthStart(today);
            label = Lang.t("本月");
        }
        List<Db.CategorySummary> rows = db.categorySummary(from, today, Util.nowMinutes());
        Db.Session activeSession = db.activeSession();
        Db.Occurrence activeOccurrence = activeSession == null ? null
                : db.getOccurrence(activeSession.occurrenceId);
        long liveSeconds = Util.liveSessionSeconds(activeSession, System.currentTimeMillis());
        if (activeOccurrence != null
                && activeOccurrence.date.compareTo(from) >= 0
                && activeOccurrence.date.compareTo(today) <= 0) {
            for (Db.CategorySummary s : rows) {
                if (s.categoryId == activeOccurrence.categoryId) {
                    s.lockedSeconds += liveSeconds;
                    break;
                }
            }
        }
        int total = 0, done = 0, planned = 0;
        long locked = 0;
        for (Db.CategorySummary s : rows) {
            total += s.total;
            done += s.done;
            planned += s.plannedMinutes;
            locked += s.lockedSeconds;
        }
        int rate = total > 0 ? Math.round(done * 100f / total) : 0;
        String sentence;
        if (total == 0) {
            sentence = label + Lang.t("还没有计划记录。");
        } else {
            sentence = label + Lang.t("完成了 ") + done + "/" + total + Lang.t(" 个计划，累计专注 ")
                    + Util.formatDuration(locked) + "。";
        }
        ((TextView) reviewView.findViewById(R.id.review_sentence)).setText(sentence);
        ((TextView) reviewView.findViewById(R.id.review_stats)).setText(
                Lang.t("截至现在  ·  完成率 ") + rate + Lang.t("%  ·  计划 ") + Util.formatDuration(planned * 60L)
                        + Lang.t("  ·  专注 ") + Util.formatDuration(locked));

        LinearLayout cats = (LinearLayout) reviewView.findViewById(R.id.review_categories);
        cats.removeAllViews();
        reviewView.findViewById(R.id.review_empty).setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        String[] donutLabels = new String[rows.size()];
        long[] donutValues = new long[rows.size()];
        int[] donutColors = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            Db.CategorySummary s = rows.get(i);
            donutLabels[i] = s.name;
            donutValues[i] = s.lockedSeconds;
            donutColors[i] = chartColors[i % chartColors.length];
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            card.setElevation(dp(2));
            card.setPadding(dp(16), dp(14), dp(16), dp(14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(9);
            card.setLayoutParams(lp);

            LinearLayout titleRow = new LinearLayout(this);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(this);
            GradientDrawable dotBg = new GradientDrawable();
            dotBg.setShape(GradientDrawable.OVAL);
            dotBg.setColor(chartColors[i % chartColors.length]);
            dot.setBackground(dotBg);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(10), dp(10));
            dotLp.rightMargin = dp(8);
            titleRow.addView(dot, dotLp);

            TextView name = new TextView(this);
            int r = s.total > 0 ? Math.round(s.done * 100f / s.total) : 0;
            name.setText(s.name + "  " + s.done + "/" + s.total + " · " + r + "%");
            name.setTextSize(16);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setTextColor(getColor(R.color.ink));
            titleRow.addView(name);
            card.addView(titleRow);

            TextView detail = new TextView(this);
            detail.setText(Lang.t("计划 ") + Util.formatDuration(s.plannedMinutes * 60L)
                    + Lang.t(" · 专注 ") + Util.formatDuration(s.lockedSeconds));
            detail.setTextSize(13);
            detail.setTextColor(getColor(R.color.muted));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.topMargin = dp(4);
            card.addView(detail, dl);
            cats.addView(card);
            final long delay = cats.getChildCount() * 24L;
            card.post(() -> Ui.fadeUp(card, delay));
        }
        // 中断原因：按当前周期统计，排除按计划完成的自然结束。
        LinearLayout interruptionBox = (LinearLayout) reviewView.findViewById(R.id.review_interruptions);
        TextView interruptionTitle = (TextView) reviewView.findViewById(R.id.review_interruption_title);
        TextView interruptionEmpty = (TextView) reviewView.findViewById(R.id.review_interruptions_empty);
        int interruptionTotal = 0;
        String topInterruptCategory = "";
        int topInterruptCount = 0;
        if (interruptionBox != null) {
            interruptionBox.removeAllViews();
            List<Db.InterruptionStat> interruptionRows = new ArrayList<>();
            for (Db.InterruptionStat s : db.interruptionStats(from, today)) {
                if (s.count <= 0 || FocusFlow.CAT_ON_PLAN.equals(s.category)) continue;
                interruptionRows.add(s);
                interruptionTotal += s.count;
            }
            if (!interruptionRows.isEmpty()) {
                topInterruptCategory = interruptionRows.get(0).category;
                topInterruptCount = interruptionRows.get(0).count;
            }
            if (interruptionTitle != null) {
                interruptionTitle.setText(Lang.t("中断原因") + Lang.t(" · 共 ")
                        + interruptionTotal + Lang.t(" 次"));
            }
            if (interruptionEmpty != null) {
                interruptionEmpty.setVisibility(interruptionRows.isEmpty() ? View.VISIBLE : View.GONE);
            }
            for (Db.InterruptionStat s : interruptionRows) {
                int percent = interruptionTotal > 0
                        ? Math.round(s.count * 100f / interruptionTotal) : 0;
                TextView row = new TextView(this);
                row.setText(FocusFlow.label(s.category) + Lang.t("  ·  ") + s.count
                        + Lang.t(" 次  ·  ") + percent + "%");
                row.setTextColor(getColor(R.color.ink));
                row.setTextSize(14);
                row.setPadding(0, dp(7), 0, dp(7));
                interruptionBox.addView(row);
            }
        }
        String from7 = Util.shiftDate(today, -6);
        HashMap<String, Long> daily = new HashMap<>();
        for (Db.DayTotal dayTotal : db.dailyLocked(from7, today)) {
            daily.put(dayTotal.date, dayTotal.lockedSeconds);
        }
        if (activeOccurrence != null
                && activeOccurrence.date.compareTo(from7) >= 0
                && activeOccurrence.date.compareTo(today) <= 0) {
            daily.put(activeOccurrence.date,
                    (daily.containsKey(activeOccurrence.date) ? daily.get(activeOccurrence.date) : 0L)
                            + liveSeconds);
        }
        String[] barLabels = new String[7];
        long[] barValues = new long[7];
        for (int i = 0; i < 7; i++) {
            String date = Util.shiftDate(from7, i);
            barLabels[i] = i == 6 ? Lang.t("今天") : Util.weekdayShort(date);
            barValues[i] = daily.containsKey(date) ? daily.get(date) : 0L;
        }
        int activeDays = 0;
        for (long value : daily.values()) if (value > 0L) activeDays++;
        List<ReviewInsightPolicy.Insight> insights = ReviewInsightPolicy.build(
                w, locked, total, done, topInterruptCategory, topInterruptCount,
                interruptionTotal, barValues, activeDays);
        View insightCard = reviewView.findViewById(R.id.review_insight_card);
        TextView insightText = (TextView) reviewView.findViewById(R.id.review_insight_text);
        if (insightCard != null && insightText != null) {
            if (insights.isEmpty()) {
                insightCard.setVisibility(View.GONE);
            } else {
                insightCard.setVisibility(View.VISIBLE);
                StringBuilder lines = new StringBuilder();
                for (int i = 0; i < insights.size(); i++) {
                    if (i > 0) lines.append('\n');
                    lines.append("● ").append(insightText(insights.get(i), today));
                }
                if (!insights.isEmpty()) {
                    lines.append("\n\n").append(Lang.t("下一个小行动："))
                            .append(ReviewNextStepPolicy.nextStep(topInterruptCategory));
                    if (w) {
                        String prevEnd = Util.shiftDate(Util.weekStart(today), -1);
                        String prevStart = Util.weekStart(prevEnd);
                        long lastWeek = 0;
                        for (Db.CategorySummary s : db.categorySummary(prevStart, prevEnd, Util.nowMinutes())) {
                            lastWeek += s.lockedSeconds;
                        }
                        String delta = ReviewNextStepPolicy.weekDelta(locked, lastWeek);
                        if (!delta.isEmpty()) lines.append('\n').append(delta);
                    }
                }
                insightText.setText(lines.toString());
            }
        }
        FocusBarChartView barChart = (FocusBarChartView) reviewView.findViewById(R.id.review_bar_chart);
        barChart.setData(barLabels, barValues, chartColors, true);
        FocusDonutView donut = (FocusDonutView) reviewView.findViewById(R.id.review_donut);
        donut.setData(donutLabels, donutValues, donutColors, true);
        reviewView.findViewById(R.id.btn_history_batch).setOnClickListener(v ->
                startActivity(new Intent(ReviewActivity.this, BatchDeleteActivity.class)));
        Ui.bindPressAnimations(reviewView);
        Skin.applyAccentToView(this, reviewView);
    }

    private void stylePeriod(TextView tv, boolean selected) {
        tv.setBackgroundResource(selected ? R.drawable.bg_button_soft : R.drawable.bg_button_secondary);
        tv.setTextColor(getColor(selected ? R.color.accent_dark : R.color.ink));
    }

    private String insightText(ReviewInsightPolicy.Insight ins, String today) {
        switch (ins.type) {
            case ReviewInsightPolicy.TYPE_NO_FOCUS:
                return Lang.t("先从一段 10 分钟的小专注开始，今天就有了一条自己的记录。");
            case ReviewInsightPolicy.TYPE_INTERRUPTION:
                return Lang.t("本期最常见的打断是 ") + FocusFlow.label(ins.category)
                        + Lang.t("，占 ") + ins.percent + "%（" + ins.value + "/"
                        + ins.total + Lang.t(" 次）。下次开始前，先把它挪远一点。");
            case ReviewInsightPolicy.TYPE_PEAK_DAY:
                String dayLabel = ins.dayIndex == 6 ? Lang.t("今天")
                        : Util.weekdayShort(Util.shiftDate(today, -6 + ins.dayIndex));
                return Lang.t("近 7 天里，") + Lang.t(dayLabel)
                        + Lang.t(" 的专注最长（") + Util.formatDurationShort(ins.value)
                        + Lang.t("），占这 7 天专注的 ") + ins.percent
                        + Lang.t("%。把需要完整时段的事放在这一天试试。");
            case ReviewInsightPolicy.TYPE_PLAN_STRENGTH:
                return Lang.t("计划完成率 ") + ins.percent + "%（" + ins.value + "/"
                        + ins.total + Lang.t("）。这个节奏可以保持，不必额外加量。");
            case ReviewInsightPolicy.TYPE_PLAN_ADJUST:
                return Lang.t("计划完成率 ") + ins.percent + "%（" + ins.value + "/"
                        + ins.total + Lang.t("）。下次试着少排一两件事，把时间留给最重要的那件。");
            case ReviewInsightPolicy.TYPE_STEADY:
                return Lang.t("本周有 ") + ins.value
                        + Lang.t(" 天留下了专注记录。节奏在变稳，也记得给自己留一点恢复时间。");
            case ReviewInsightPolicy.TYPE_SMALL_START:
            default:
                return Lang.t("本周已有 ") + ins.value
                        + Lang.t(" 天留下专注记录。先争取每天专注 5 分钟，连续性比时长更重要。");
        }
    }

    private int dp(int v) {
        return Util.dp(this, v);
    }
}
