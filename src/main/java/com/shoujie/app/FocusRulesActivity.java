package com.shoujie.app;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Local settings for pre-open pauses, app allowances and time-based focus prompts. */
public class FocusRulesActivity extends ShoujieActivity {
    private static final int REQ_PAUSE_APPS = 701;
    private static final int REQ_QUOTA_APPS = 702;
    private static final int REQ_RULE_APPS = 703;

    private Skin.Palette palette;
    private LinearLayout root;
    private LinearLayout quotaList;
    private LinearLayout ruleList;
    private TextView pauseSummary;
    private TextView pauseNote;
    private LinearLayout pauseDetails;
    private TextView pauseDetailsToggle;
    private Switch pauseSwitch;
    private CheckBox quietCheck;
    private RadioGroup secondsGroup;
    private List<FocusBoundaryStore.Rule> rules;
    private List<FocusBoundaryStore.Quota> quotas;
    private long editingQuotaId = -1L;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Skin.applySecondaryWindow(this);
        palette = Skin.palette(this, Skin.currentTone(this));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(12), dp(18), dp(32));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        buildHeader();
        buildPauseCard();
        buildQuotaCard();
        buildRuleCard();
        buildThoughtInboxCard();
        setContentView(scroll);
        Ui.bindPressAnimations(scroll);
        Skin.applyAccentToView(this, scroll);
        pauseSwitch.setChecked(FocusBoundaryStore.pauseEnabled(this));
        pauseSwitch.setOnCheckedChangeListener((b, on) -> {
            FocusBoundaryStore.setPauseEnabled(this, on);
            refreshPause();
        });
        quietCheck.setChecked(FocusBoundaryStore.pauseRespectsQuietHours(this));
        quietCheck.setOnCheckedChangeListener((b, on) ->
                FocusBoundaryStore.setPauseRespectsQuietHours(this, on));
        int sec = FocusBoundaryStore.pauseSeconds(this);
        for (int i = 0; i < secondsGroup.getChildCount(); i++) {
            RadioButton rb = (RadioButton) secondsGroup.getChildAt(i);
            if (sec == ((Integer) rb.getTag())) secondsGroup.check(rb.getId());
        }
        secondsGroup.setOnCheckedChangeListener((g, id) -> {
            RadioButton rb = g.findViewById(id);
            if (rb != null) FocusBoundaryStore.setPauseSeconds(this, (Integer) rb.getTag());
        });
        refreshPause();
        renderQuotas();
        renderRules();
    }

    private void buildThoughtInboxCard() {
        LinearLayout card = card();
        TextView title = text(Lang.t("分心念头暂存箱"), 18, palette.ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);
        TextView note = text(Lang.t("专注时想到别的事，先记一句，不打断计时；结束后再回来看。"), 14, palette.muted);
        note.setPadding(0, dp(4), 0, dp(8));
        card.addView(note);
        int count = ThoughtInbox.pendingCount(this);
        card.addView(action(count > 0 ? Lang.t("打开暂存箱（") + count + Lang.t(" 条）") : Lang.t("打开暂存箱"),
                palette.accentSoft, palette.accentText, v -> startActivity(ThoughtInboxActivity.intent(this))));
        root.addView(card);
    }

    private void buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText(Lang.t("返回"));
        back.setTextColor(palette.accentText);
        back.setTextSize(15);
        back.setPadding(0, dp(8), dp(18), dp(8));
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = new TextView(this);
        title.setText(Lang.t("专注边界"));
        title.setTextSize(24);
        title.setTextColor(palette.ink);
        title.setTypeface(Typeface.create("serif", Typeface.BOLD));
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);
        TextView intro = text(Lang.t("把容易分心的地方，提前设成一道温柔的边界。\n所有设置只保存在本机，随时可以改。"), 14, palette.muted);
        intro.setLineSpacing(dp(3), 1f);
        intro.setPadding(0, dp(2), 0, dp(14));
        root.addView(intro);
    }

    private void buildPauseCard() {
        LinearLayout card = card();
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView headingText = text(Lang.t("分心入口，先停一下"), 18, palette.ink);
        headingText.setTypeface(Typeface.DEFAULT_BOLD);
        heading.addView(headingText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        pauseSwitch = new Switch(this);
        heading.addView(pauseSwitch);
        card.addView(heading);
        card.addView(text(Lang.t("打开选中的应用之前，先留 3 或 5 秒。不会替你决定，只是把选择拿回手里。"), 14, palette.muted));
        pauseSummary = text("", 14, palette.ink);
        pauseSummary.setPadding(0, dp(10), 0, dp(8));
        card.addView(pauseSummary);
        card.addView(action(Lang.t("选择会先暂停的应用"), palette.accentSoft, palette.accentText,
                v -> pickApps(REQ_PAUSE_APPS, FocusBoundaryStore.pausePackagesCsv(this))));
        pauseDetailsToggle = smallAction(Lang.t("调整夜间隔音与停顿时长"), v -> {
            boolean show = pauseDetails.getVisibility() != View.VISIBLE;
            FoldAnim.setExpanded(pauseDetails, show, true, 180);
            pauseDetailsToggle.setText(show ? Lang.t("收起停顿细节") : Lang.t("调整夜间隔音与停顿时长"));
        });
        card.addView(pauseDetailsToggle);
        pauseDetails = new LinearLayout(this);
        pauseDetails.setOrientation(LinearLayout.VERTICAL);
        pauseDetails.setVisibility(View.GONE);
        card.addView(pauseDetails);
        quietCheck = new CheckBox(this);
        quietCheck.setText(Lang.t("22:00–07:00 不弹出暂停，只安静记录"));
        quietCheck.setTextColor(palette.soft);
        quietCheck.setTextSize(13);
        quietCheck.setPadding(0, dp(4), 0, 0);
        pauseDetails.addView(quietCheck);
        LinearLayout secondsRow = new LinearLayout(this);
        secondsRow.setGravity(Gravity.CENTER_VERTICAL);
        secondsRow.setPadding(0, dp(4), 0, 0);
        TextView secLabel = text(Lang.t("停顿时间"), 14, palette.muted);
        secondsRow.addView(secLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        secondsGroup = new RadioGroup(this);
        secondsGroup.setOrientation(RadioGroup.HORIZONTAL);
        secondsGroup.addView(secondButton(3));
        secondsGroup.addView(secondButton(5));
        secondsRow.addView(secondsGroup);
        pauseDetails.addView(secondsRow);
        pauseNote = text("", 13, palette.muted);
        pauseNote.setPadding(0, dp(8), 0, 0);
        pauseDetails.addView(pauseNote);
        root.addView(card);
    }

    private RadioButton secondButton(int seconds) {
        RadioButton rb = new RadioButton(this);
        rb.setId(View.generateViewId());
        rb.setTag(seconds);
        rb.setText(seconds + Lang.t(" 秒"));
        rb.setTextSize(14);
        rb.setTextColor(palette.soft);
        rb.setPadding(0, 0, dp(12), 0);
        return rb;
    }

    private void refreshPause() {
        boolean on = FocusBoundaryStore.pauseEnabled(this);
        String csv = FocusBoundaryStore.pausePackagesCsv(this);
        if (csv.trim().isEmpty()) {
            pauseSummary.setText(Lang.t("还没有选择应用。选 2–4 个最常让你分心的入口就够了。"));
        } else {
            pauseSummary.setText(Lang.t("会先暂停：") + packageLabels(csv));
        }
        if (on) {
            pauseNote.setText(Lang.t("已开启。每次打开先去设置的应用列表，会先停一下；从守界内打开白名单或专注中不受影响。"));
        } else {
            pauseNote.setText(Lang.t("现在关闭。打开上面的开关后，下一次进入所选应用时生效。"));
        }
    }

    private void buildQuotaCard() {
        LinearLayout card = card();
        TextView title = text(Lang.t("应用额度"), 18, palette.ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);
        card.addView(text(Lang.t("给容易超时的应用分类设每天的分钟数或打开次数。用完后先停一下，可临时再给 5 分钟。"), 14, palette.muted));
        quotaList = new LinearLayout(this);
        quotaList.setOrientation(LinearLayout.VERTICAL);
        quotaList.setPadding(0, dp(8), 0, 0);
        card.addView(quotaList);
        card.addView(action(Lang.t("＋ 新建分类额度"), palette.accent, palette.onAccent,
                v -> chooseQuotaCategory()));
        root.addView(card);
    }

    private void renderQuotas() {
        quotas = FocusBoundaryStore.quotas(this);
        quotaList.removeAllViews();
        if (quotas.isEmpty()) {
            quotaList.addView(text(Lang.t("还没有分类额度。建议先从「娱乐」或「社交」开始，只设一处。"), 14, palette.muted));
        }
        for (FocusBoundaryStore.Quota q : quotas) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, dp(10), 0, dp(6));
            TextView name = text(q.categoryName + "  ·  " + limitText(q), 15, palette.ink);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name);
            String apps = q.packagesCsv == null || q.packagesCsv.trim().isEmpty()
                    ? Lang.t("尚未指定应用") : packageLabels(q.packagesCsv);
            row.addView(text(apps, 13, palette.muted));
            row.addView(text(String.format(Lang.t("今天已用 %d 分钟 · 打开 %d 次"),
                    FocusBoundaryStore.usedMs(this, q.categoryId) / 60000L,
                    FocusBoundaryStore.opensToday(this, q.categoryId)), 12, palette.faint));
            LinearLayout buttons = new LinearLayout(this);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setPadding(0, dp(6), 0, 0);
            buttons.addView(smallAction(Lang.t("选择应用"), v -> pickApps(REQ_QUOTA_APPS, q.packagesCsv, q.categoryId)));
            buttons.addView(smallAction(Lang.t("调整额度"), v -> editQuotaLimits(q)));
            buttons.addView(smallAction(Lang.t("移除"), v -> {
                quotas.remove(q);
                FocusBoundaryStore.saveQuotas(this, quotas);
                renderQuotas();
            }));
            row.addView(buttons);
            quotaList.addView(row);
        }
    }

    private String limitText(FocusBoundaryStore.Quota q) {
        String m = q.minutesLimit > 0 ? q.minutesLimit + Lang.t(" 分钟/天") : "";
        String o = q.opensLimit > 0 ? Lang.t("最多打开 ") + q.opensLimit + Lang.t(" 次/天") : "";
        if (m.isEmpty() && o.isEmpty()) return Lang.t("未设上限");
        if (m.isEmpty()) return o;
        if (o.isEmpty()) return m;
        return m + " · " + o;
    }

    private void chooseQuotaCategory() {
        final List<Db.Category> cats = Db.get(this).categories();
        if (cats.isEmpty()) {
            Toast.makeText(this, Lang.t("还没有分类，请先到「我的 → 分类管理」添加。"), Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence[] labels = new CharSequence[cats.size()];
        for (int i = 0; i < cats.size(); i++) {
            labels[i] = cats.get(i).name + (FocusBoundaryStore.quotaForCategory(this, cats.get(i).id) != null
                    ? Lang.t("（已设置）") : "");
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("选择要限制的分类"))
                .setSingleChoiceItems(labels, -1, (d, which) -> {
                    d.dismiss();
                    Db.Category cat = cats.get(which);
                    FocusBoundaryStore.Quota q = FocusBoundaryStore.quotaForCategory(this, cat.id);
                    boolean fresh = q == null;
                    if (fresh) {
                        q = new FocusBoundaryStore.Quota();
                        q.categoryId = cat.id;
                        q.categoryName = cat.name;
                        q.minutesLimit = 30;
                        q.opensLimit = 0;
                        quotas.add(q);
                        FocusBoundaryStore.saveQuotas(this, quotas);
                    }
                    renderQuotas();
                    if (fresh) {
                        pickApps(REQ_QUOTA_APPS, q.packagesCsv, q.categoryId);
                    } else {
                        editQuotaLimits(q);
                    }
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void editQuotaLimits(FocusBoundaryStore.Quota q) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        TextView hint = text(Lang.t("0 表示这一项不限。额度会在今天生效，次日自动重置。"), 13, palette.muted);
        form.addView(hint);
        EditText minutes = numberInput(Lang.t("每天最多使用多少分钟（0 不限）"), q.minutesLimit);
        EditText opens = numberInput(Lang.t("每天最多打开多少次（0 不限）"), q.opensLimit);
        form.addView(minutes);
        form.addView(opens);
        new AppDialog.Builder(this)
                .setTitle(q.categoryName + Lang.t(" · 每日额度"))
                .setView(form)
                .setPositiveButton(Lang.t("保存"), (d, w) -> {
                    q.minutesLimit = parseLimit(minutes.getText().toString(), 1440);
                    q.opensLimit = parseLimit(opens.getText().toString(), 99);
                    FocusBoundaryStore.saveQuotas(this, quotas);
                    renderQuotas();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private EditText numberInput(String hint, int initial) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setTextSize(15);
        e.setTextColor(palette.ink);
        e.setHintTextColor(palette.muted);
        e.setText(initial > 0 ? String.valueOf(initial) : "");
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        e.setLayoutParams(lp);
        return e;
    }

    private int parseLimit(String s, int max) {
        try {
            return Math.max(0, Math.min(max, Integer.parseInt(s.trim())));
        } catch (Exception e) {
            return 0;
        }
    }

    private void buildRuleCard() {
        LinearLayout card = card();
        TextView title = text(Lang.t("定时专注提醒"), 18, palette.ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);
        card.addView(text(Lang.t("到点发一条提醒，由你确认后再开始。不会突然锁机，也不替你点开始。"), 14, palette.muted));
        ruleList = new LinearLayout(this);
        ruleList.setOrientation(LinearLayout.VERTICAL);
        ruleList.setPadding(0, dp(8), 0, 0);
        card.addView(ruleList);
        card.addView(action(Lang.t("＋ 新建专注提醒"), palette.accentSoft, palette.accentText,
                v -> editRule(null)));
        root.addView(card);
    }

    private void renderRules() {
        rules = FocusBoundaryStore.rules(this);
        ruleList.removeAllViews();
        if (rules.isEmpty()) {
            ruleList.addView(text(Lang.t("还没有定时提醒。比如设一个工作日 20:00 的「晚间阅读」。"), 14, palette.muted));
        }
        for (FocusBoundaryStore.Rule r : rules) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, dp(10));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(r.title, 15, palette.ink);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            texts.addView(name);
            texts.addView(text(String.format(java.util.Locale.US, "%02d:%02d · %d 分钟 · %s",
                    r.minuteOfDay / 60, r.minuteOfDay % 60, r.durationMin,
                    FocusBoundaryPolicy.maskLabel(r.daysMask)), 13, palette.muted));
            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.addView(smallAction(Lang.t("编辑"), v -> editRule(r)));
            actions.addView(smallAction(Lang.t("删除"), v -> {
                rules.remove(r);
                FocusBoundaryStore.saveRules(this, rules);
                try {
                    ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE))
                            .cancel(FocusAutomation.notificationId(r.id));
                } catch (Exception ignored) {
                }
                FocusAutomation.rescheduleAll(this);
                renderRules();
            }));
            texts.addView(actions);
            row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Switch sw = new Switch(this);
            sw.setChecked(r.enabled);
            sw.setOnCheckedChangeListener((b, on) -> {
                r.enabled = on;
                FocusBoundaryStore.saveRules(this, rules);
                FocusAutomation.rescheduleAll(this);
            });
            row.addView(sw);
            ruleList.addView(row);
        }
    }

    private void editRule(FocusBoundaryStore.Rule existing) {
        final FocusBoundaryStore.Rule draft = existing == null ? new FocusBoundaryStore.Rule() : existing;
        if (existing == null) {
            draft.id = System.currentTimeMillis();
            draft.title = Lang.t("定时专注");
            draft.minuteOfDay = 20 * 60;
            draft.durationMin = 25;
            draft.daysMask = 127;
            draft.enabled = true;
        }
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        EditText title = new EditText(this);
        title.setHint(Lang.t("提醒名称，例如 晚间阅读"));
        title.setText(draft.title);
        title.setTextSize(15);
        title.setTextColor(palette.ink);
        title.setHintTextColor(palette.muted);
        form.addView(title);
        EditText duration = numberInput(Lang.t("专注时长（分钟，1–180）"), draft.durationMin);
        form.addView(duration);
        final int[] minute = {draft.minuteOfDay};
        final TextView time = action(String.format(java.util.Locale.US, "%s  %02d:%02d",
                Lang.t("提醒时间"), minute[0] / 60, minute[0] % 60), palette.accentSoft, palette.accentText, null);
        time.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(8);
        time.setLayoutParams(tlp);
        time.setOnClickListener(v -> DateTimePicker.showTime(this, minute[0], m -> {
            minute[0] = m;
            time.setText(String.format(java.util.Locale.US, "%s  %02d:%02d",
                    Lang.t("提醒时间"), m / 60, m % 60));
        }));
        form.addView(time);
        form.addView(text(Lang.t("重复日期"), 13, palette.muted));
        LinearLayout daysRow = new LinearLayout(this);
        daysRow.setOrientation(LinearLayout.HORIZONTAL);
        CheckBox[] boxes = new CheckBox[7];
        String[] labels = {"一", "二", "三", "四", "五", "六", "日"};
        for (int i = 0; i < 7; i++) {
            CheckBox cb = new CheckBox(this);
            cb.setText(labels[i]);
            cb.setTextSize(13);
            cb.setTextColor(palette.soft);
            cb.setPadding(0, 0, 0, 0);
            cb.setChecked(((draft.daysMask >> i) & 1) == 1);
            boxes[i] = cb;
            daysRow.addView(cb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        form.addView(daysRow);
        new AppDialog.Builder(this)
                .setTitle(existing == null ? Lang.t("新建专注提醒") : Lang.t("编辑专注提醒"))
                .setView(form)
                .setPositiveButton(Lang.t("保存"), (d, w) -> {
                    String t = title.getText().toString().trim();
                    draft.title = t.isEmpty() ? Lang.t("定时专注") : t;
                    draft.minuteOfDay = minute[0];
                    draft.durationMin = Math.max(1, Math.min(180,
                            parseLimit(duration.getText().toString(), 180) == 0 ? 25
                                    : parseLimit(duration.getText().toString(), 180)));
                    int mask = 0;
                    for (int i = 0; i < 7; i++) if (boxes[i].isChecked()) mask |= 1 << i;
                    if (mask == 0) {
                        Toast.makeText(this, Lang.t("至少选一天，提醒才会生效。"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    draft.daysMask = mask;
                    if (existing == null) rules.add(draft);
                    FocusBoundaryStore.saveRules(this, rules);
                    FocusAutomation.rescheduleAll(this);
                    renderRules();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void pickApps(int request, String csv) {
        pickApps(request, csv, -1L);
    }

    private void pickApps(int request, String csv, long quotaId) {
        editingQuotaId = quotaId;
        ArrayList<String> selected = new ArrayList<>();
        if (csv != null) {
            for (String s : csv.split(",")) if (!s.trim().isEmpty()) selected.add(s.trim());
        }
        Intent i = new Intent(this, AppPickerActivity.class);
        i.putStringArrayListExtra("selected", selected);
        startActivityForResult(i, request);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null) return;
        ArrayList<String> selected = data.getStringArrayListExtra("selected");
        if (selected == null) selected = new ArrayList<>();
        StringBuilder csv = new StringBuilder();
        for (String s : selected) {
            if (csv.length() > 0) csv.append(',');
            csv.append(s);
        }
        if (requestCode == REQ_PAUSE_APPS) {
            FocusBoundaryStore.setPausePackagesCsv(this, csv.toString());
            refreshPause();
        } else if (requestCode == REQ_QUOTA_APPS) {
            for (FocusBoundaryStore.Quota q : quotas) {
                if (q.categoryId == editingQuotaId) {
                    q.packagesCsv = csv.toString();
                    FocusBoundaryStore.saveQuotas(this, quotas);
                    break;
                }
            }
            renderQuotas();
        }
    }

    private String packageLabels(String csv) {
        if (csv == null || csv.trim().isEmpty()) return Lang.t("未选择");
        PackageManager pm = getPackageManager();
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (String raw : csv.split(",")) {
            String pkg = raw.trim();
            if (pkg.isEmpty()) continue;
            if (count > 0) out.append("、");
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence label = pm.getApplicationLabel(ai);
                out.append(label == null ? pkg : label.toString());
            } catch (Exception e) {
                out.append(pkg);
            }
            count++;
            if (count >= 3 && csv.split(",").length > 3) {
                out.append(" 等 ").append(csv.split(",").length).append(" 个");
                break;
            }
        }
        return out.length() == 0 ? Lang.t("未选择") : out.toString();
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        card.setBackground(Ui.roundRect(palette.cardFill, dp(22), palette.cardBorder, dp(1)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView text(String value, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    private TextView action(String value, int bg, int fg, View.OnClickListener listener) {
        TextView b = new TextView(this);
        b.setText(value);
        b.setTextSize(15);
        b.setTextColor(fg);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(11), dp(12), dp(11));
        b.setBackground(Ui.roundRect(bg, dp(16), 0, 0));
        if (listener != null) b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView smallAction(String value, View.OnClickListener listener) {
        TextView b = new TextView(this);
        b.setText(value);
        b.setTextSize(13);
        b.setTextColor(palette.accentText);
        b.setPadding(0, dp(4), dp(14), dp(4));
        b.setOnClickListener(listener);
        return b;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
