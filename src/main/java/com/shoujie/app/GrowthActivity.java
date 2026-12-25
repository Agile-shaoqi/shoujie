package com.shoujie.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class GrowthActivity extends ShoujieActivity {
    private static final int REQUEST_GROWTH_JSON = 731;
    private GrowthSceneView scene;
    private TextView stateView;
    private TextView weatherView;
    private Switch feedbackSwitch;
    private int collectionFilter;
    private final TextView[] foldHeaders = new TextView[3];
    private final View[] foldBodies = new View[3];
    private final boolean[] foldOpen = {false, false, false};
    private final ValueAnimator[] foldAnims = new ValueAnimator[3];
    private final Handler bubbleHandler = new Handler(Looper.getMainLooper());
    private final Runnable bubbleTicker = new Runnable() {
        @Override
        public void run() {
            if (scene == null) return;
            Growth.Snapshot s = Growth.snapshot(GrowthActivity.this);
            scene.setBubble(Growth.bubble(GrowthActivity.this, s, true));
            bubbleHandler.postDelayed(this, 28000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_growth);
        findViewById(R.id.growth_back).setOnClickListener(v -> finish());
        TextView rename = (TextView) findViewById(R.id.growth_rename);
        if (rename != null) rename.setOnClickListener(v -> showRenameDialog());
        TextView report = (TextView) findViewById(R.id.growth_report);
        if (report != null) report.setOnClickListener(v ->
                startActivity(ShareCardActivity.makeGrowthIntent(this)));
        TextView personality = (TextView) findViewById(R.id.growth_personality_change);
        if (personality != null) personality.setOnClickListener(v -> showPersonalityDialog());
        TextView growthTitle = (TextView) findViewById(R.id.growth_title);
        if (growthTitle != null) growthTitle.setOnClickListener(v -> showTitlesDialog());
        TextView identity = (TextView) findViewById(R.id.growth_personality);
        if (identity != null) identity.setOnClickListener(v -> showTitlesDialog());
        TextView more = (TextView) findViewById(R.id.growth_more);
        if (more != null) {
            more.setMinHeight(Util.dp(this, 44));
            more.setOnClickListener(v -> showGrowthMoreDialog());
        }
        bindFeedbackSwitch();
        setupFolds();
        scene = (GrowthSceneView) findViewById(R.id.growth_scene_view);
        stateView = (TextView) findViewById(R.id.growth_scene_state);
        weatherView = (TextView) findViewById(R.id.growth_scene_weather);
        ViewGroup frame = (ViewGroup) findViewById(R.id.growth_scene_frame);
        Ui.roundClip(frame, Util.dp(this, 22));
        scene.setListener(label -> {
            if (stateView != null && label != null) stateView.setText(label);
            updateWeatherLabel();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ensureThemeCurrent()) return;
        populate();
        if (scene != null) scene.setActive(true);
        bubbleHandler.removeCallbacks(bubbleTicker);
        bubbleHandler.postDelayed(bubbleTicker, 28000L);
    }

    @Override
    protected void onPause() {
        bubbleHandler.removeCallbacks(bubbleTicker);
        if (scene != null) scene.setActive(false);
        super.onPause();
    }

    private void showRenameDialog() {
        final Skin.Palette p = AppDialog.paletteFor(this);
        final EditText input = AppDialog.input(this, p, Lang.t("小羊名字"));
        input.setText(Growth.name(this));
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        new AppDialog.Builder(this)
                .setTitle(Lang.t("给小羊起个名字"))
                .setView(input)
                .setNegativeButton(Lang.t("取消"), null)
                .setPositiveButton(Lang.t("保存"), (dialog, which) -> {
                    Growth.setName(this, input.getText().toString());
                    populate();
                })
                .show();
    }

    private void bindFeedbackSwitch() {
        feedbackSwitch = (Switch) findViewById(R.id.growth_feedback_toggle);
        if (feedbackSwitch == null) return;
        Skin.Palette p = Skin.palette(this, Skin.currentTone(this));
        int[][] states = new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}};
        feedbackSwitch.setThumbTintList(new ColorStateList(states,
                new int[]{p.accent, 0xFFBFBFBF}));
        feedbackSwitch.setTrackTintList(new ColorStateList(states,
                new int[]{Skin.withAlpha(p.accent, 0x80), 0x55888888}));
        feedbackSwitch.setChecked(Growth.feedbackEnabled(this));
        feedbackSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            Growth.setFeedbackEnabled(this, isChecked);
            if (isChecked) GrowthFeedback.sound(this);
        });
    }

    private void showGrowthMoreDialog() {
        String[] items = {Lang.t("改名"), Lang.t("更换性格"), Lang.t("导出成长数据"), Lang.t("从 JSON 恢复成长")};
        new AppDialog.Builder(this)
                .setTitle(Lang.t("更多"))
                .setItems(items, (dialog, which) -> {
                    if (which == 0) showRenameDialog();
                    else if (which == 1) showPersonalityDialog();
                    else if (which == 2) shareGrowthData();
                    else chooseGrowthJson();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showTitlesDialog() {
        java.util.List<Growth.Title> titles = Growth.titles(this);
        CharSequence[] items = new CharSequence[titles.size()];
        for (int i = 0; i < titles.size(); i++) {
            Growth.Title t = titles.get(i);
            items[i] = Lang.t(t.name) + " · " + Lang.t(t.unlocked ? "已获得" : "未获得")
                    + "\n" + Lang.t(t.condition);
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("成长称号"))
                .setItems(items, null)
                .setNegativeButton(Lang.t("关闭"), null)
                .show();
    }

    private void showPersonalityDialog() {
        String[] items = {
                Lang.t("安静") + "\n" + Lang.t("动作和气泡更轻，喜欢慢慢待着。"),
                Lang.t("活泼") + "\n" + Lang.t("更常蹦跳、张望，语气更轻快。"),
                Lang.t("贪吃") + "\n" + Lang.t("更常吃草，喂草反应更积极。"),
                Lang.t("爱睡") + "\n" + Lang.t("更常睡觉，跑跳更少。")
        };
        new AppDialog.Builder(this)
                .setTitle(Lang.t("小羊性格"))
                .setSingleChoiceItems(items, Growth.personality(this), (dialog, which) -> {
                    Growth.setPersonality(this, which);
                    populate();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void shareGrowthData() {
        String[] formats = {Lang.t("纯文本"), "JSON", "CSV"};
        new AppDialog.Builder(this)
                .setTitle(Lang.t("导出成长数据"))
                .setItems(formats, (dialog, which) -> {
                    String text = which == 1 ? Growth.exportJson(this)
                            : which == 2 ? Growth.exportCsv(this) : Growth.exportText(this);
                    String subject = which == 0 ? Lang.t("守界 · 小羊成长数据")
                            : which == 1 ? "shoujie-growth.json" : "shoujie-growth.csv";
                    shareGrowthText(text, subject);
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void chooseGrowthJson() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "application/octet-stream"});
            startActivityForResult(i, REQUEST_GROWTH_JSON);
        } catch (Exception e) {
            toast(Lang.t("无法打开文件选择器"));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_GROWTH_JSON || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        new Thread(() -> {
            String json = readUriText(uri);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (json == null) {
                    new AppDialog.Builder(GrowthActivity.this)
                            .setTitle(Lang.t("从 JSON 恢复成长"))
                            .setMessage(Lang.t("不是有效的成长 JSON"))
                            .setPositiveButton(Lang.t("知道了"), null).show();
                    return;
                }
                String preview = Growth.previewJson(json);
                new AppDialog.Builder(GrowthActivity.this)
                        .setTitle(Lang.t("从 JSON 恢复成长"))
                        .setMessage(preview)
                        .setNegativeButton(Lang.t("取消"), null)
                        .setPositiveButton(Lang.t("合并导入"), (dialog, which) -> importGrowthJson(json))
                        .show();
            });
        }, "shoujie-growth-json-preview").start();
    }

    private void importGrowthJson(final String json) {
        Toast.makeText(this, Lang.t("正在导入成长数据…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String message;
            try {
                AutoBackup.createRollbackSync(getApplicationContext());
                Growth.ImportResult r = Growth.importJson(getApplicationContext(), json);
                message = Lang.t("已导入成长事件：") + r.added + Lang.t(" 条");
            } catch (Exception e) {
                message = Lang.t("导入失败：") + (e.getMessage() == null ? "" : e.getMessage());
            }
            final String result = message;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                toast(result);
                populate();
            });
        }, "shoujie-growth-json-import").start();
    }

    private String readUriText(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return new String(out.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    private void shareGrowthText(String text, String subject) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, subject);
        send.putExtra(Intent.EXTRA_TEXT, text);
        try {
            startActivity(Intent.createChooser(send, Lang.t("导出成长数据")));
        } catch (Exception ignored) {
            // No share target available; keep the page usable.
        }
    }

    private void updateFeedbackToggle() {
        if (feedbackSwitch != null) feedbackSwitch.setChecked(Growth.feedbackEnabled(this));
    }

    private void setupFolds() {
        foldHeaders[0] = (TextView) findViewById(R.id.growth_collection_title);
        foldHeaders[1] = (TextView) findViewById(R.id.growth_diary_title);
        foldHeaders[2] = (TextView) findViewById(R.id.growth_recent_title);
        foldBodies[0] = findViewById(R.id.growth_achievements);
        foldBodies[1] = findViewById(R.id.growth_milestones);
        foldBodies[2] = findViewById(R.id.growth_records);
        for (int i = 0; i < 3; i++) {
            final int index = i;
            if (foldHeaders[i] != null) {
                foldHeaders[i].setOnClickListener(v -> toggleFold(index));
            }
            if (foldBodies[i] != null) foldBodies[i].setVisibility(View.GONE);
        }
        updateFoldHeaders();
    }

    private void updateFoldHeaders() {
        String[] titles = {"成长图鉴", "成长日记", "最近成长"};
        for (int i = 0; i < 3; i++) {
            if (foldHeaders[i] == null) continue;
            foldHeaders[i].setText(Lang.t(titles[i]));
            foldHeaders[i].setCompoundDrawablesWithIntrinsicBounds(0, 0,
                    foldOpen[i] ? R.drawable.ic_chevron_down : R.drawable.ic_chevron_right, 0);
            foldHeaders[i].setCompoundDrawableTintList(
                    android.content.res.ColorStateList.valueOf(getColor(R.color.accent)));
            foldHeaders[i].setCompoundDrawablePadding(Util.dp(this, 4));
        }
    }

    private void toggleFold(int index) {
        View body = foldBodies[index];
        if (body == null) return;
        ValueAnimator old = foldAnims[index];
        if (old != null) {
            foldAnims[index] = null;
            old.cancel();
        }
        final boolean expand = !foldOpen[index];
        foldOpen[index] = expand;
        updateFoldHeaders();
        int level = Anim.level(this);
        if (level == Anim.OFF) {
            body.setVisibility(expand ? View.VISIBLE : View.GONE);
            body.setAlpha(1f);
            ViewGroup.LayoutParams lpw = body.getLayoutParams();
            lpw.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            body.requestLayout();
            return;
        }
        if (expand) {
            body.setVisibility(View.VISIBLE);
            int target = measureFoldHeight(body);
            if (target <= 0) {
                ViewGroup.LayoutParams lpw = body.getLayoutParams();
                lpw.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                body.setAlpha(1f);
                body.requestLayout();
                return;
            }
            ViewGroup.LayoutParams lpw = body.getLayoutParams();
            lpw.height = 0;
            body.setAlpha(0f);
            body.requestLayout();
            startFoldAnim(index, body, 0, target, true);
        } else {
            int start = body.getHeight();
            if (start <= 0) start = measureFoldHeight(body);
            if (start <= 0) {
                body.setVisibility(View.GONE);
                return;
            }
            startFoldAnim(index, body, start, 0, false);
        }
    }

    private int measureFoldHeight(View body) {
        int width = body.getWidth();
        if (width <= 0 && body.getParent() instanceof View) {
            View parent = (View) body.getParent();
            width = parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();
        }
        if (width <= 0) return 0;
        int ws = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int hs = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        body.measure(ws, hs);
        return body.getMeasuredHeight();
    }

    private void startFoldAnim(int index, final View body, int from, int to, final boolean expand) {
        ValueAnimator anim = ValueAnimator.ofInt(from, to);
        anim.setDuration(Anim.duration(this, 240));
        anim.setInterpolator(new DecelerateInterpolator(1.6f));
        final ValueAnimator[] holder = new ValueAnimator[1];
        holder[0] = anim;
        foldAnims[index] = anim;
        anim.addUpdateListener(animation -> {
            int h = Math.max(0, (int) animation.getAnimatedValue());
            ViewGroup.LayoutParams lp = body.getLayoutParams();
            lp.height = h;
            float alpha = expand ? (to <= 0 ? 1f : h / (float) to)
                    : (from <= 0 ? 1f : h / (float) from);
            body.setAlpha(Math.max(0f, Math.min(1f, alpha)));
            body.requestLayout();
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator animation) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (cancelled || foldAnims[index] != holder[0]) return;
                foldAnims[index] = null;
                ViewGroup.LayoutParams lp = body.getLayoutParams();
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                body.setAlpha(1f);
                if (!expand) body.setVisibility(View.GONE);
                body.requestLayout();
            }
        });
        anim.start();
    }


    private void renderAchievements(Growth.Snapshot s) {
        LinearLayout achievements = (LinearLayout) findViewById(R.id.growth_achievements);
        if (achievements != null) {
            achievements.removeAllViews();
            LinearLayout filterRow = new LinearLayout(this);
            filterRow.setOrientation(LinearLayout.HORIZONTAL);
            String[] filters = {Lang.t("全部"), Lang.t("已达成"), Lang.t("未达成")};
            for (int i = 0; i < filters.length; i++) {
                final int idx = i;
                TextView f = new TextView(this);
                f.setText(filters[i]);
                f.setTextSize(13);
                f.setTextColor(getColor(collectionFilter == i ? R.color.accent_dark : R.color.muted));
                f.setTypeface(collectionFilter == i ? android.graphics.Typeface.DEFAULT_BOLD
                        : android.graphics.Typeface.DEFAULT);
                f.setPadding(Util.dp(this, 8), Util.dp(this, 4), Util.dp(this, 8), Util.dp(this, 4));
                f.setBackgroundResource(collectionFilter == i
                        ? R.drawable.bg_pill : R.drawable.bg_button_soft);
                f.setOnClickListener(v -> {
                    collectionFilter = idx;
                    renderAchievements(Growth.snapshot(GrowthActivity.this));
                });
                LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i > 0) flp.leftMargin = Util.dp(this, 6);
                filterRow.addView(f, flp);
            }
            LinearLayout.LayoutParams frlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            frlp.bottomMargin = Util.dp(this, 4);
            achievements.addView(filterRow, frlp);
            int shown = 0;
            for (Growth.Achievement a : s.achievements) {
                if (collectionFilter == 1 && !a.unlocked) continue;
                if (collectionFilter == 2 && a.unlocked) continue;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, Util.dp(this, 4), 0, Util.dp(this, 4));

                TextView dot = new TextView(this);
                dot.setText("●");
                dot.setTextSize(11.5f);
                dot.setTextColor(getColor(a.unlocked ? R.color.accent : R.color.muted));
                dot.setLayoutParams(new LinearLayout.LayoutParams(Util.dp(this, 18),
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                row.addView(dot);

                LinearLayout textCol = new LinearLayout(this);
                textCol.setOrientation(LinearLayout.VERTICAL);
                TextView title = new TextView(this);
                title.setText(Lang.t(a.title));
                title.setTextSize(13f);
                title.setTextColor(getColor(a.unlocked ? R.color.ink : R.color.muted));
                textCol.addView(title);
                TextView cond = new TextView(this);
                cond.setText((a.condition == null ? "" : Lang.t(a.condition))
                        + (a.rarity == null ? "" : " · " + Lang.t(a.rarity)));
                cond.setTextSize(11.5f);
                cond.setTextColor(getColor(R.color.muted));
                textCol.addView(cond);
                row.addView(textCol, new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView status = new TextView(this);
                status.setText(Lang.t(a.unlocked ? "已达成" : "未达成"));
                status.setTextSize(11.5f);
                status.setTextColor(getColor(a.unlocked ? R.color.accent_dark : R.color.muted));
                row.addView(status);
                achievements.addView(row);
                shown++;
            }
            if (shown == 0) {
                TextView empty = new TextView(this);
                empty.setText(Lang.t("没有符合条件的徽章。"));
                empty.setTextSize(13);
                empty.setTextColor(getColor(R.color.muted));
                empty.setPadding(0, Util.dp(this, 6), 0, Util.dp(this, 4));
                achievements.addView(empty);
            }
        }
    }

    private void updateWeatherLabel() {
        if (weatherView == null) return;
        weatherView.setText(Growth.seasonLabel(Growth.season(this))
                + " · " + Growth.periodLabel(Growth.period(this))
                + " · " + Growth.weatherLabel(Growth.weather(this)));
    }

    private void populate() {
        Growth.Snapshot s = Growth.snapshot(this);
        int period = Growth.period(this);
        int weather = Growth.weather(this);
        updateFeedbackToggle();

        TextView nameView = (TextView) findViewById(R.id.growth_name);
        if (nameView != null) nameView.setText(Growth.name(this) + " · Lv." + s.level);
        TextView personalityView = (TextView) findViewById(R.id.growth_personality);
        if (personalityView != null) personalityView.setText(
                Growth.personalityLabel(Growth.personality(this)) + " · " + Growth.title(this));
        TextView titleView = (TextView) findViewById(R.id.growth_title);
        if (titleView != null) titleView.setText(Lang.t("称号：") + Growth.title(this));

        TextView pill = (TextView) findViewById(R.id.growth_detail_level_pill);
        if (pill != null) pill.setText("Lv." + s.level);
        TextView big = (TextView) findViewById(R.id.growth_level_big);
        if (big != null) big.setText("Lv." + s.level);
        TextView levelExp = (TextView) findViewById(R.id.growth_level_exp);
        if (levelExp != null) {
            levelExp.setText(s.totalExp + " / " + s.nextLevelExp + " " + Lang.t("经验"));
        }
        GrowthBarView levelBar = (GrowthBarView) findViewById(R.id.growth_level_bar);
        styleBar(levelBar, s.levelProgress);

        int todayMinutes = (int) (s.todayFocusSeconds / 60L);
        TextView focusValue = (TextView) findViewById(R.id.growth_today_focus_value);
        if (focusValue != null) {
            focusValue.setText(todayMinutes + "/60 " + Lang.t("分钟"));
        }
        GrowthBarView focusBar = (GrowthBarView) findViewById(R.id.growth_today_focus_bar);
        styleBar(focusBar, todayMinutes / 60f);

        int tasksDone = s.todayPlanDone + s.todayCheckinDone;
        int tasksTotal = s.todayPlanTotal + s.todayCheckinTotal;
        TextView tasksValue = (TextView) findViewById(R.id.growth_today_tasks_value);
        if (tasksValue != null) tasksValue.setText(tasksDone + "/" + tasksTotal);
        GrowthBarView tasksBar = (GrowthBarView) findViewById(R.id.growth_today_tasks_bar);
        styleBar(tasksBar, tasksTotal <= 0 ? 0f : (float) tasksDone / tasksTotal);

        TextView statFocus = (TextView) findViewById(R.id.growth_stat_focus);
        if (statFocus != null) statFocus.setText(Util.formatDurationShort(s.focusSeconds));
        TextView statStreak = (TextView) findViewById(R.id.growth_stat_streak);
        if (statStreak != null) statStreak.setText(s.streakDays + " " + Lang.t("天"));
        TextView statPlans = (TextView) findViewById(R.id.growth_stat_plans);
        if (statPlans != null) statPlans.setText(String.valueOf(s.planDone));
        TextView statCheckins = (TextView) findViewById(R.id.growth_stat_checkins);
        if (statCheckins != null) statCheckins.setText(String.valueOf(s.checkinDone));

        if (scene != null) scene.setBubble(Growth.bubble(this, s, true));
        updateWeatherLabel();

        renderAchievements(s);

        LinearLayout milestones = (LinearLayout) findViewById(R.id.growth_milestones);
        if (milestones != null) {
            milestones.removeAllViews();
            java.util.List<Growth.Milestone> list = Growth.milestones(this);
            if (list.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText(Lang.t("继续专注，小羊会在这里记下里程碑。"));
                empty.setTextSize(11.5f);
                empty.setTextColor(getColor(R.color.muted));
                empty.setPadding(0, Util.dp(this, 4), 0, Util.dp(this, 4));
                milestones.addView(empty);
            } else {
                for (Growth.Milestone m : list) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, Util.dp(this, 4), 0, Util.dp(this, 4));

                    TextView dot = new TextView(this);
                    dot.setText("●");
                    dot.setTextSize(11.5f);
                    dot.setTextColor(getColor(R.color.accent));
                    dot.setLayoutParams(new LinearLayout.LayoutParams(Util.dp(this, 18),
                            ViewGroup.LayoutParams.WRAP_CONTENT));
                    row.addView(dot);

                    TextView date = new TextView(this);
                    date.setText(m.date == null || m.date.isEmpty() ? "" : Util.dateLabel(m.date));
                    date.setTextSize(11.5f);
                    date.setTextColor(getColor(R.color.muted));
                    row.addView(date, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                    TextView title = new TextView(this);
                    title.setText("  " + m.title);
                    title.setTextSize(13);
                    title.setTextColor(getColor(R.color.ink));
                    row.addView(title, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    milestones.addView(row);
                }
            }
        }

        LinearLayout records = (LinearLayout) findViewById(R.id.growth_records);
        if (records != null) {
            records.removeAllViews();
            if (s.recent.isEmpty()) {
                TextView empty = new TextView(this);
                empty.setText(Lang.t("还没有成长记录，先去专注或完成一项计划吧。"));
                empty.setTextSize(11.5f);
                empty.setTextColor(getColor(R.color.muted));
                empty.setPadding(0, Util.dp(this, 4), 0, Util.dp(this, 4));
                records.addView(empty);
            } else {
                int max = Math.min(6, s.recent.size());
                for (int i = 0; i < max; i++) {
                    Growth.Event e = s.recent.get(i);
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(0, Util.dp(this, 5), 0, Util.dp(this, 5));

                    TextView dot = new TextView(this);
                    dot.setText("●");
                    dot.setTextSize(11.5f);
                    dot.setTextColor(getColor(R.color.accent));
                    dot.setLayoutParams(new LinearLayout.LayoutParams(Util.dp(this, 18),
                            ViewGroup.LayoutParams.WRAP_CONTENT));
                    row.addView(dot);

                    String day;
                    int delta = Util.daysFromToday(e.date);
                    if (delta == 0) day = Lang.t("今天");
                    else if (delta == -1) day = Lang.t("昨天");
                    else day = Util.dateLabel(e.date);
                    TextView title = new TextView(this);
                    title.setText(day + " · " + Growth.eventText(this, e));
                    title.setTextSize(13);
                    title.setTextColor(getColor(R.color.ink));
                    row.addView(title, new LinearLayout.LayoutParams(0,
                            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    TextView exp = new TextView(this);
                    exp.setText("+" + e.exp + " " + Lang.t("经验"));
                    exp.setTextSize(11.5f);
                    exp.setTextColor(getColor(R.color.accent_dark));
                    row.addView(exp);
                    records.addView(row);
                }
            }
        }
    }

    private void styleBar(GrowthBarView bar, float fraction) {
        if (bar == null) return;
        bar.setBarColors(getColor(R.color.line), getColor(R.color.accent));
        bar.setProgress(fraction);
    }

    @Override
    public void onBackPressed() {
        // keep the card page's back behavior identical to the header button
        finish();
    }
}
