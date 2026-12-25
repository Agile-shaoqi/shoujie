package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 日历里点计划记录进入的详情页，并可直接开始这次专注。 */
public class PlanDetailActivity extends ShoujieActivity {
    private static final int REQUEST_EDIT = 801;
    private long occurrenceId;
    private int dp(int v) {
        return Util.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        occurrenceId = getIntent().getLongExtra("occurrence_id", -1L);
        Db db = Db.get(this);
        final Db.Occurrence o = db.getOccurrence(occurrenceId);
        if (o == null) {
            finish();
            return;
        }
        Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(10), dp(18), dp(28));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Skin.applySecondaryWindow(this);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText(Lang.t("返回"));
        back.setTextColor(p.accentText);
        back.setTextSize(15);
        back.setClickable(true);
        back.setFocusable(true);
        back.setPadding(dp(4), dp(8), dp(12), dp(8));
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView title = new TextView(this);
        title.setText(Lang.t("计划详情"));
        title.setTextColor(p.ink);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(dp(48), 1));
        content.addView(header);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.roundRect(p.cardFill, dp(24), p.cardBorder, dp(1)));
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        content.addView(card, clp);

        TextView name = new TextView(this);
        name.setText(o.title);
        name.setTextColor(p.ink);
        name.setTextSize(20);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(name);

        String status = Util.statusLabel(o.status, o.date, o.endMin, o.lockMode, o.timeType);
        TextView meta = new TextView(this);
        meta.setText(Util.dateLabel(o.date) + " · " + Util.occurrenceTimeText(db, o)
                + "\n" + db.categoryName(o.categoryId) + " · " + status
                + (Util.TIME_CHECKIN.equals(o.timeType) ? "" : " · " + Util.modeLabel(o.lockMode)));
        meta.setTextColor(p.muted);
        meta.setTextSize(13f);
        meta.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(8);
        card.addView(meta, mlp);

        if (o.actualSeconds > 0) {
            TextView actual = new TextView(this);
            actual.setText(Lang.t("已专注 ") + Util.formatDuration(o.actualSeconds));
            actual.setTextColor(p.muted);
            actual.setTextSize(13);
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = dp(6);
            card.addView(actual, alp);
        }

        final Db.Session session = db.activeSession();
        boolean activeThis = session != null && session.occurrenceId == o.id;
        boolean canStart = !Util.STATUS_DONE.equals(o.status)
                && !Util.STATUS_EARLY.equals(o.status);
        if (activeThis || canStart) {
            TextView action = new TextView(this);
            action.setText(activeThis ? Lang.t("打开全屏计时") : Lang.t("开始这次专注"));
            action.setGravity(Gravity.CENTER);
            action.setTextColor(p.onAccent);
            action.setTextSize(16);
            action.setTypeface(Typeface.DEFAULT_BOLD);
            action.setBackground(Ui.roundRect(p.accent, dp(16), p.accent, dp(1)));
            action.setPadding(dp(16), dp(14), dp(16), dp(14));
            action.setClickable(true);
            action.setFocusable(true);
            action.setOnClickListener(v -> startPlan(o, session, activeThis));
            LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            alp.topMargin = dp(18);
            content.addView(action, alp);
        }

        if (o.templateId > 0 && Util.STATUS_PENDING.equals(o.status)) {
            TextView skip = new TextView(this);
            skip.setText(Lang.t("跳过这一次"));
            skip.setGravity(Gravity.CENTER);
            skip.setTextColor(p.accentText);
            skip.setTextSize(14);
            skip.setPadding(dp(12), dp(12), dp(12), dp(12));
            skip.setClickable(true);
            skip.setFocusable(true);
            skip.setOnClickListener(v -> new AppDialog.Builder(this)
                    .setTitle(Lang.t("跳过这一次"))
                    .setMessage(Lang.t("只跳过 ") + Util.dateLabel(o.date)
                            + Lang.t(" 这一次，之后的重复计划不受影响。"))
                    .setPositiveButton(Lang.t("跳过"), (d, w) -> {
                        if (db.skipOccurrence(o.id)) {
                            WidgetSupport.updateAll(this);
                            Toast.makeText(this, Lang.t("已跳过这一次"), Toast.LENGTH_SHORT).show();
                            finish();
                        } else {
                            Toast.makeText(this, Lang.t("现在不能跳过这一次"), Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton(Lang.t("取消"), null)
                    .show());
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(8);
            content.addView(skip, slp);
        }

        TextView edit = new TextView(this);
        edit.setText(Lang.t("编辑"));
        edit.setGravity(Gravity.CENTER);
        edit.setTextColor(p.accentText);
        edit.setTextSize(14);
        edit.setPadding(dp(12), dp(12), dp(12), dp(12));
        edit.setClickable(true);
        edit.setFocusable(true);
        edit.setOnClickListener(v -> openEdit(o));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = dp(8);
        content.addView(edit, elp);

        TextView note = new TextView(this);
        note.setText(Lang.t("这是日历中的一条计划记录。可以直接开始本次专注、跳过这一次，或编辑这条记录；删除重复计划仍在计划页处理。"));
        note.setTextColor(p.muted);
        note.setTextSize(13f);
        note.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(14);
        content.addView(note, nlp);
        Ui.bindPressAnimations(content);
    }

    private void openEdit(final Db.Occurrence o) {
        Db db = Db.get(this);
        Db.Session session = db.activeSession();
        if (Util.STATUS_IN_PROGRESS.equals(o.status)
                || (session != null && session.occurrenceId == o.id)) {
            Toast.makeText(this, Lang.t("正在专注的记录暂时不能编辑。"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Db.Template t = o.templateId > 0 && db.isTemplateActive(o.templateId)
                ? db.template(o.templateId) : null;
        if (t == null) {
            launchEdit(o, EditSupport.SCOPE_ONE);
            return;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("编辑计划"))
                .setMessage(Lang.t("只改这一次：只修改当前记录，不影响重复规则。\n"
                        + "改全部重复：修改重复规则，并同步这条及之后尚未完成的记录。"))
                .setItems(new CharSequence[]{Lang.t("只改这一次"), Lang.t("改全部重复")},
                        (dialog, which) -> {
                            if (which == 0) {
                                launchEdit(o, EditSupport.SCOPE_ONE);
                            } else {
                                launchEdit(o, EditSupport.SCOPE_SERIES);
                            }
                        })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void launchEdit(Db.Occurrence o, String scope) {
        Intent i = new Intent(this, AddPlanActivity.class);
        i.putExtra(EditSupport.EXTRA_OCCURRENCE_ID, o.id);
        i.putExtra(EditSupport.EXTRA_SCOPE, scope);
        startActivityForResult(i, REQUEST_EDIT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_EDIT && resultCode == RESULT_OK) {
            WidgetSupport.updateAll(this);
            finish();
        }
    }

    private void startPlan(final Db.Occurrence o, final Db.Session session, boolean activeThis) {
        if (activeThis) {
            startActivity(new Intent(this, CountdownActivity.class));
            return;
        }
        if (session != null) {
            Toast.makeText(this, Lang.t("已有专注在进行，已打开计时。"), Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, CountdownActivity.class));
            return;
        }
        StartConfirmDialog.showForOccurrence(this, o,
                () -> {
                    WidgetSupport.updateAll(this);
                    startActivity(new Intent(this, CountdownActivity.class));
                },
                () -> {
                    Intent i = new Intent(this, MainActivity.class);
                    i.putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_ME);
                    startActivity(i);
                });
    }

    @Override
    protected void onPause() {
        super.onPause();
        WidgetSupport.updateAll(this);
    }

}
