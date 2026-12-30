package com.shoujie.app;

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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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
    private TextView careView;
    private TextView nextUnlockView;
    private TextView badgeView;
    private TextView inboxView;
    private TextView inboxSummaryView;
    private LinearLayout weeklyReviewView;
    private Switch feedbackSwitch;
    private final TextView[] growthTabs = new TextView[3];
    private final View[] growthPanels = new View[3];
    private int growthTab;
    private int collectionFilter;
    private final TextView[] foldHeaders = new TextView[3];
    private final View[] foldBodies = new View[3];
    private final boolean[] foldOpen = {false, false, false};
    private final Handler bubbleHandler = new Handler(Looper.getMainLooper());
    private final Runnable bubbleTicker = new Runnable() {
        @Override
        public void run() {
            if (scene == null) return;
            if (!QuietMode.shouldCycleBubbles(QuietMode.gentle(GrowthActivity.this))) return;
            Growth.Snapshot s = Growth.snapshot(GrowthActivity.this);
            scene.setBubble(Growth.contextLine(GrowthActivity.this, s));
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
        badgeView = (TextView) findViewById(R.id.growth_badge);
        if (badgeView != null) badgeView.setOnClickListener(v -> showBadgeDialog());
        TextView identity = (TextView) findViewById(R.id.growth_personality);
        if (identity != null) identity.setOnClickListener(v -> showTitlesDialog());
        inboxView = (TextView) findViewById(R.id.growth_inbox_entry);
        inboxSummaryView = (TextView) findViewById(R.id.growth_inbox_summary);
        if (inboxView != null) inboxView.setOnClickListener(v -> showInboxDialog());
        weeklyReviewView = (LinearLayout) findViewById(R.id.growth_weekly_review);
        careView = (TextView) findViewById(R.id.growth_care_status);
        nextUnlockView = (TextView) findViewById(R.id.growth_next_unlock);
        TextView more = (TextView) findViewById(R.id.growth_more);
        if (more != null) {
            more.setMinHeight(Util.dp(this, 44));
            more.setOnClickListener(v -> showGrowthMoreDialog());
        }
        bindFeedbackSwitch();
        setupFolds();
        setupGrowthTabs();
        scene = (GrowthSceneView) findViewById(R.id.growth_scene_view);
        stateView = (TextView) findViewById(R.id.growth_scene_state);
        weatherView = (TextView) findViewById(R.id.growth_scene_weather);
        ViewGroup frame = (ViewGroup) findViewById(R.id.growth_scene_frame);
        Ui.roundClip(frame, Util.dp(this, 22));
        scene.setListener(new GrowthSceneView.Listener() {
            @Override
            public void onBehaviorChanged(String label) {
                if (stateView != null && label != null) stateView.setText(label);
                updateWeatherLabel();
            }

            @Override
            public void onInteracted() {
                if (careView != null) careView.setText(Growth.careStatus(GrowthActivity.this));
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ensureThemeCurrent()) return;
        populate();
        if (scene != null) scene.setActive(true);
        bubbleHandler.removeCallbacks(bubbleTicker);
        if (QuietMode.shouldCycleBubbles(QuietMode.gentle(this))) {
            bubbleHandler.postDelayed(bubbleTicker, 28000L);
        }
    }

    @Override
    protected void onPause() {
        bubbleHandler.removeCallbacks(bubbleTicker);
        if (scene != null) scene.setActive(false);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        bubbleHandler.removeCallbacks(bubbleTicker);
        for (View body : foldBodies) {
            if (body != null) FoldAnim.cancel(body);
        }
        super.onDestroy();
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

    private void setupGrowthTabs() {
        growthTabs[0] = (TextView) findViewById(R.id.growth_tab_grow);
        growthTabs[1] = (TextView) findViewById(R.id.growth_tab_company);
        growthTabs[2] = (TextView) findViewById(R.id.growth_tab_collect);
        growthPanels[0] = findViewById(R.id.growth_panel_grow);
        growthPanels[1] = findViewById(R.id.growth_panel_company);
        growthPanels[2] = findViewById(R.id.growth_panel_collect);
        growthTab = Math.max(0, Math.min(2, getPreferences(MODE_PRIVATE).getInt("growth_tab", 0)));
        for (int i = 0; i < growthTabs.length; i++) {
            final int index = i;
            if (growthTabs[i] != null) {
                growthTabs[i].setOnClickListener(v -> selectGrowthTab(index, true));
            }
        }
        selectGrowthTab(growthTab, false);
    }

    private void selectGrowthTab(int index, boolean remember) {
        growthTab = Math.max(0, Math.min(growthTabs.length - 1, index));
        if (remember) getPreferences(MODE_PRIVATE).edit().putInt("growth_tab", growthTab).apply();
        boolean animate = Anim.level(this) != Anim.OFF;
        for (int i = 0; i < growthTabs.length; i++) {
            boolean active = i == growthTab;
            TextView tab = growthTabs[i];
            if (tab != null) {
                tab.setBackgroundResource(active ? R.drawable.bg_button_primary : 0);
                tab.setTextColor(getColor(active ? R.color.white : R.color.accent_dark));
                tab.setTypeface(active
                        ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
                tab.setSelected(active);
            }
            View panel = growthPanels[i];
            if (panel == null) continue;
            boolean wasVisible = panel.getVisibility() == View.VISIBLE;
            panel.animate().cancel();
            panel.setTranslationY(0f);
            if (active) {
                panel.setVisibility(View.VISIBLE);
                if (animate && !wasVisible) {
                    panel.setAlpha(0f);
                    panel.animate().alpha(1f).setDuration(Anim.duration(this, 180)).start();
                } else {
                    panel.setAlpha(1f);
                }
            } else {
                panel.setVisibility(View.GONE);
                panel.setAlpha(1f);
            }
        }
        // “珍藏”只有图鉴一项，进入时自动展开，不再让用户看到一个折叠的空标签页。
        if (growthTab == 2 && !foldOpen[0] && foldBodies[0] != null) {
            foldOpen[0] = true;
            updateFoldHeaders();
            FoldAnim.setExpanded(foldBodies[0], true, animate, Anim.duration(this, 220));
        }
    }

    private void showGrowthMoreDialog() {
        String[] items = {Lang.t("改名"), Lang.t("更换性格"),
                Lang.t("小羊衣柜"),
                Lang.t("轻声陪伴：") + (QuietMode.gentle(this) ? Lang.t("已开启") : Lang.t("已关闭")),
                Lang.t("导出成长数据"), Lang.t("从 JSON 恢复成长")};
        new AppDialog.Builder(this)
                .setTitle(Lang.t("更多"))
                .setItems(items, (dialog, which) -> {
                    if (which == 0) showRenameDialog();
                    else if (which == 1) showPersonalityDialog();
                    else if (which == 2) showWardrobeDialog();
                    else if (which == 3) {
                        boolean on = !QuietMode.gentle(this);
                        QuietMode.setGentle(this, on);
                        bubbleHandler.removeCallbacks(bubbleTicker);
                        if (on) {
                            if (scene != null) {
                                scene.setBubble(Growth.contextLine(this, Growth.snapshot(this)));
                            }
                        } else {
                            bubbleHandler.postDelayed(bubbleTicker, 28000L);
                        }
                        Toast.makeText(this, on
                                ? Lang.t("轻声陪伴已开启：不再自动轮换陪伴话语，结束通知只保留关键信息。")
                                : Lang.t("轻声陪伴已关闭：小羊会继续用来信和话语陪你。"),
                                Toast.LENGTH_LONG).show();
                    } else if (which == 4) shareGrowthData();
                    else chooseGrowthJson();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showWardrobeDialog() {
        final int[] stages = {0, 1, 3, 5, 10};
        int unlocked = Growth.unlockedOutfitMax(this);
        int chosen = Growth.outfitChoice(this);
        final java.util.List<Integer> options = new java.util.ArrayList<>();
        final java.util.List<String> labels = new java.util.ArrayList<>();
        labels.add(Lang.t("跟随当前等级（") + Growth.stageName(Growth.levelForExp(Growth.totalExp(this))) + "）");
        options.add(0);
        for (int stage : stages) {
            if (stage <= 0 || stage > unlocked) continue;
            labels.add("Lv." + stage + " · " + Growth.stageName(stage));
            options.add(stage);
        }
        int checked = 0;
        for (int i = 0; i < options.size(); i++) if (options.get(i) == chosen) checked = i;
        new AppDialog.Builder(this)
                .setTitle(Lang.t("小羊衣柜"))
                .setMessage(Lang.t("已解锁的外观可自由穿戴。换成当前等级以下的配饰，不会影响等级与成长。"))
                .setSingleChoiceItems(labels.toArray(new CharSequence[0]), checked, (dialog, which) -> {
                    Growth.setOutfitChoice(this, options.get(which));
                    dialog.dismiss();
                    recreate();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showTitlesDialog() {
        final java.util.List<Growth.Title> all = Growth.titles(this);
        final java.util.List<Growth.Title> unlocked = new java.util.ArrayList<>();
        for (Growth.Title t : all) if (t.unlocked) unlocked.add(t);
        CharSequence[] items = new CharSequence[unlocked.size() + 1];
        items[0] = Lang.t("自动称号：") + Growth.automaticTitle(this);
        String worn = Growth.selectedTitleName(this);
        int checked = 0;
        for (int i = 0; i < unlocked.size(); i++) {
            Growth.Title t = unlocked.get(i);
            items[i + 1] = Lang.t("佩戴：") + Lang.t(t.name);
            if (t.name.equals(worn)) checked = i + 1;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("选择佩戴称号"))
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    Growth.setSelectedTitle(this, which == 0 ? "" : unlocked.get(which - 1).name);
                    populate();
                    dialog.dismiss();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showBadgeDialog() {
        Growth.Snapshot s = Growth.snapshot(this);
        final java.util.List<Growth.Achievement> unlocked = new java.util.ArrayList<>();
        for (Growth.Achievement a : s.achievements) if (a.unlocked) unlocked.add(a);
        if (unlocked.isEmpty()) {
            toast(Lang.t("还没有可佩戴的徽章，先完成一项成就吧。"));
            return;
        }
        CharSequence[] items = new CharSequence[unlocked.size() + 1];
        items[0] = Lang.t("不佩戴徽章");
        String selected = Growth.selectedBadgeKey(this);
        int checked = 0;
        for (int i = 0; i < unlocked.size(); i++) {
            Growth.Achievement a = unlocked.get(i);
            items[i + 1] = Lang.t(a.title) + (a.rarity == null ? "" : " · " + Lang.t(a.rarity));
            if (a.key.equals(selected)) checked = i + 1;
        }
        new AppDialog.Builder(this)
                .setTitle(Lang.t("选择成就徽章"))
                .setMessage(Lang.t("已获得的徽章可以选一枚佩戴在称号旁。"))
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    Growth.setSelectedBadge(this, which == 0 ? "" : unlocked.get(which - 1).key);
                    populate();
                    dialog.dismiss();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    private void showInboxDialog() {
        Growth.ensureMonthlyLetter(this);
        final java.util.List<Growth.LetterItem> letters = Growth.inbox(this);
        int unread = Growth.inboxUnread(this);
        Growth.markInboxRead(this);
        refreshInboxSummary();

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Util.dp(this, 4);
        box.setPadding(pad, 0, pad, pad);
        if (letters.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(Lang.t("信箱里还没有来信。完成一次专注、计划或打卡，小羊就会写给你。"));
            empty.setTextSize(13f);
            empty.setTextColor(getColor(R.color.muted));
            empty.setPadding(0, Util.dp(this, 6), 0, Util.dp(this, 6));
            box.addView(empty);
        } else {
            for (int i = 0; i < letters.size(); i++) {
                Growth.LetterItem item = letters.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(0, Util.dp(this, 7), 0, Util.dp(this, 7));

                TextView title = new TextView(this);
                title.setText(Util.dateLabel(item.date) + " · " + Lang.t(item.title));
                title.setTextSize(13f);
                title.setTextColor(getColor(R.color.accent_dark));
                title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                row.addView(title);

                TextView body = new TextView(this);
                body.setText(item.body == null ? "" : item.body);
                body.setTextSize(13f);
                body.setTextColor(getColor(R.color.ink));
                body.setLineSpacing(Util.dp(this, 2), 1f);
                body.setPadding(0, Util.dp(this, 3), 0, 0);
                row.addView(body);
                box.addView(row);

                if (i < letters.size() - 1) {
                    View line = new View(this);
                    line.setBackgroundColor(getColor(R.color.line));
                    box.addView(line, new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Util.dp(this, 1) / 2)));
                }
            }
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(box);
        FrameLayout viewport = new FrameLayout(this);
        int estimated = Math.min(Math.max(1, letters.size()) * Util.dp(this, 88) + Util.dp(this, 16),
                Util.dp(this, 360));
        viewport.addView(scroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, estimated));
        new AppDialog.Builder(this)
                .setTitle(Lang.t("小羊信箱"))
                .setMessage(unread > 0
                        ? Lang.t("有 ") + unread + Lang.t(" 封未读来信，已经为你展开。")
                        : Lang.t("小羊把想说的话都收在这里。"))
                .setView(viewport)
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
        boolean expand = !foldOpen[index];
        foldOpen[index] = expand;
        updateFoldHeaders();
        // The body eases from its current height; the page is never translated.
        FoldAnim.setExpanded(body, expand, true, Anim.duration(this, 240));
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

    private void refreshInboxSummary() {
        if (inboxView == null) return;
        int unread = Growth.inboxUnread(this);
        inboxView.setText(unread > 0
                ? Lang.t("小羊信箱 · ") + unread + Lang.t(" 封未读")
                : Lang.t("小羊信箱"));
        if (inboxSummaryView == null) return;
        java.util.List<Growth.LetterItem> letters = Growth.inbox(this);
        if (letters.isEmpty()) {
            inboxSummaryView.setText(Lang.t("小羊把想说的话收在这里。"));
            return;
        }
        Growth.LetterItem latest = letters.get(0);
        String body = latest.body == null ? "" : latest.body.replace('\n', ' ');
        if (body.length() > 52) body = body.substring(0, 52) + "…";
        inboxSummaryView.setText(
                (latest.date == null || latest.date.isEmpty() ? "" : latest.date + " · ")
                        + Lang.t(latest.title) + "\n" + body);
    }

    private void renderWeeklyReview(Growth.Snapshot s) {
        if (weeklyReviewView == null) return;
        weeklyReviewView.removeAllViews();
        Growth.Period journalWeek = Growth.period(this, false);
        int month = java.util.Calendar.getInstance().get(java.util.Calendar.MONTH) + 1;
        TextView journalLabel = new TextView(this);
        journalLabel.setText(Lang.t("小羊手账 · 本周回信"));
        journalLabel.setTextSize(11.5f);
        journalLabel.setTextColor(getColor(R.color.muted));
        journalLabel.setPadding(0, 0, 0, Util.dp(this, 3));
        weeklyReviewView.addView(journalLabel);
        TextView story = new TextView(this);
        story.setText(SheepJournalPolicy.weeklyStory(journalWeek.focusSeconds,
                journalWeek.planDone, journalWeek.checkinDone, s.streakDays, s.level));
        story.setTextSize(13.5f);
        story.setTextColor(getColor(R.color.ink));
        story.setLineSpacing(Util.dp(this, 2), 1.05f);
        weeklyReviewView.addView(story);
        TextView reply = new TextView(this);
        reply.setText(SheepJournalPolicy.letterReply(journalWeek.focusSeconds > 0));
        reply.setTextSize(12.5f);
        reply.setTextColor(getColor(R.color.accent_dark));
        reply.setLineSpacing(Util.dp(this, 1), 1f);
        reply.setPadding(0, Util.dp(this, 4), 0, 0);
        weeklyReviewView.addView(reply);
        TextView outfit = new TextView(this);
        outfit.setText(Lang.t("本周换装：") + SheepJournalPolicy.seasonOutfit(month));
        outfit.setTextSize(11.5f);
        outfit.setTextColor(getColor(R.color.muted));
        outfit.setPadding(0, Util.dp(this, 4), 0, Util.dp(this, 5));
        weeklyReviewView.addView(outfit);
        for (String line : Growth.weekReview(this)) {
            TextView row = new TextView(this);
            row.setText("● " + line);
            row.setTextSize(13f);
            row.setTextColor(getColor(R.color.ink));
            row.setLineSpacing(Util.dp(this, 2), 1f);
            row.setPadding(0, Util.dp(this, 3), 0, Util.dp(this, 3));
            weeklyReviewView.addView(row);
        }
    }

    private void renderWeeklyGoals(Growth.Snapshot s) {
        LinearLayout box = (LinearLayout) findViewById(R.id.growth_week_goals);
        if (box == null) return;
        box.removeAllViews();
        Growth.Period week = Growth.period(this, false);
        java.util.List<GrowthGoalPolicy.Goal> goals = GrowthGoalPolicy.goals(
                s.level, week.focusSeconds, week.planDone, week.checkinDone);
        int completed = GrowthGoalPolicy.completedCount(goals);
        TextView summary = (TextView) findViewById(R.id.growth_week_goal_summary);
        if (summary != null) {
            summary.setText(Lang.t("已达成 ") + completed + " / " + goals.size());
        }
        int accent = getColor(R.color.accent);
        int muted = getColor(R.color.muted);
        int ink = getColor(R.color.ink);
        for (GrowthGoalPolicy.Goal goal : goals) {
            boolean done = goal.isDone();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Util.dp(this, 4), 0, Util.dp(this, 4));

            TextView dot = new TextView(this);
            dot.setText("●");
            dot.setTextSize(11f);
            dot.setTextColor(done ? accent : muted);
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dotLp.rightMargin = Util.dp(this, 7);
            row.addView(dot, dotLp);

            TextView label = new TextView(this);
            label.setTextSize(13f);
            label.setTextColor(ink);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(label, labelLp);

            TextView status = new TextView(this);
            status.setTextSize(11.5f);
            status.setTextColor(done ? accent : muted);
            row.addView(status);

            if (goal.kind == GrowthGoalPolicy.KIND_FOCUS) {
                int current = (int) (goal.current / 60L);
                int target = (int) (goal.target / 60L);
                label.setText(Lang.t("本周专注") + " · " + current + "/" + target
                        + Lang.t(" 分钟"));
                status.setText(done ? Lang.t("本周已达成")
                        : Lang.t("还差 ") + ((goal.remaining() + 59L) / 60L)
                        + Lang.t(" 分钟"));
            } else if (goal.kind == GrowthGoalPolicy.KIND_PLANS) {
                label.setText(Lang.t("完成计划") + " · " + goal.current + "/"
                        + goal.target + Lang.t(" 项"));
                status.setText(done ? Lang.t("本周已达成")
                        : Lang.t("还差 ") + goal.remaining() + Lang.t(" 项"));
            } else {
                label.setText(Lang.t("坚持打卡") + " · " + goal.current + "/"
                        + goal.target + Lang.t(" 次"));
                status.setText(done ? Lang.t("本周已达成")
                        : Lang.t("还差 ") + goal.remaining() + Lang.t(" 次"));
            }
            box.addView(row);
        }
    }

    private void populate() {
        Growth.ensureMonthlyLetter(this);
        Growth.Snapshot s = Growth.snapshot(this);
        int period = Growth.period(this);
        int weather = Growth.weather(this);
        updateFeedbackToggle();

        TextView nameView = (TextView) findViewById(R.id.growth_name);
        if (nameView != null) nameView.setText(Growth.name(this));
        TextView personalityView = (TextView) findViewById(R.id.growth_personality);
        if (personalityView != null) personalityView.setText(
                Lang.t("性格：") + Growth.personalityLabel(Growth.personality(this)));
        TextView titleView = (TextView) findViewById(R.id.growth_title);
        if (titleView != null) titleView.setText(
                Lang.t("称号：") + Growth.title(this) + Lang.t(" · 点击更换"));
        if (badgeView != null) {
            String rawBadge = Growth.selectedBadgeTitle(this);
            badgeView.setText(rawBadge.isEmpty()
                    ? Lang.t("成就徽章：未佩戴 · 点击选择")
                    : Lang.t("成就徽章：") + Lang.t(rawBadge) + Lang.t(" · 点击更换"));
        }
        if (nextUnlockView != null) nextUnlockView.setText(Growth.nextUnlockText(s.totalExp));
        TextView longTermView = (TextView) findViewById(R.id.growth_longterm);
        if (longTermView != null) {
            longTermView.setText(Growth.longTermText(s.totalExp));
            longTermView.setLineSpacing(Util.dp(this, 2), 1f);
        }
        if (careView != null) careView.setText(Growth.careStatus(this));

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

        if (scene != null) scene.setBubble(Growth.contextLine(this, s));
        updateWeatherLabel();

        renderAchievements(s);
        refreshInboxSummary();
        renderWeeklyReview(s);
        renderWeeklyGoals(s);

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
