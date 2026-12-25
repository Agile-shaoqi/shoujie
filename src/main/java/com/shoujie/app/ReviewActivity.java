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
        if (interruptionBox != null) {
            interruptionBox.removeAllViews();
            int interruptionTotal = 0;
            List<Db.InterruptionStat> interruptionRows = new ArrayList<>();
            for (Db.InterruptionStat s : db.interruptionStats(from, today)) {
                if (s.count <= 0 || FocusFlow.CAT_ON_PLAN.equals(s.category)) continue;
                interruptionRows.add(s);
                interruptionTotal += s.count;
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

    private int dp(int v) {
        return Util.dp(this, v);
    }
}
