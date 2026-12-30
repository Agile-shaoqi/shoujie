package com.shoujie.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 结束/暂停/暂离/切换任务的原因选择、结束备注与番茄钟询问弹窗。
 * 只负责交互与调用既有 LockManager / PomodoroManager，不改变原有锁机与冷静期规则。
 */
public final class FocusFlowDialogs {
    private FocusFlowDialogs() {
    }

    public static final String EXTRA_NOTE_SESSION = "focus_note_session_id";
    public static final String EXTRA_POMODORO_CONTINUE = "focus_pomodoro_continue";

    private static boolean promptShowing = false;

    public interface OnReason {
        void onReason(String category, String note);
    }

    // ------------------------------------------------------------------ reason chooser

    /**
     * 原因 + 可选备注弹窗。categories 为候选类别；positive/neutral 都会回调，
     * 取消/返回不回调。neutralLabel 为空时不显示“直接执行”按钮。
     */
    public static AppDialog showReasonDialog(final Activity activity, String title, String message,
                                             String positiveLabel, String neutralLabel,
                                             String[] categories, String initialCategory,
                                             String initialNote, final OnReason callback) {
        final Skin.Palette p = AppDialog.paletteFor(activity);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        final String[] selected = {initialCategory == null ? "" : initialCategory};

        final String[] cats = categories == null ? FocusFlow.CHOICES : categories;
        final TextView[] rows = new TextView[cats.length];
        for (int i = 0; i < cats.length; i++) {
            final String cat = cats[i];
            final TextView row = new TextView(activity);
            row.setText(FocusFlow.label(cat));
            row.setTextSize(14f);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Util.dp(activity, 14), Util.dp(activity, 11),
                    Util.dp(activity, 14), Util.dp(activity, 11));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> {
                selected[0] = cat;
                for (int j = 0; j < rows.length; j++) {
                    styleReasonRow(rows[j], cats[j].equals(selected[0]), p, activity);
                }
            });
            rows[i] = row;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = i == 0 ? 0 : Util.dp(activity, 7);
            box.addView(row, lp);
            styleReasonRow(row, cat.equals(selected[0]), p, activity);
        }

        final EditText noteInput = AppDialog.input(activity, p,
                Lang.t("备注（可选，一句话）"));
        noteInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        noteInput.setSingleLine(false);
        noteInput.setMaxLines(3);
        noteInput.setText(initialNote == null ? "" : initialNote);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Util.dp(activity, 10);
        box.addView(noteInput, nlp);

        AppDialog.Builder builder = new AppDialog.Builder(activity)
                .setTitle(title)
                .setView(box)
                .setPositiveButton(positiveLabel, (d, which) -> {
                    if (callback != null) {
                        callback.onReason(selected[0],
                                noteInput.getText().toString().trim());
                    }
                })
                .setNegativeButton(Lang.t("取消"), null);
        if (neutralLabel != null && !neutralLabel.isEmpty()) {
            builder.setNeutralButton(neutralLabel, (d, which) -> {
                if (callback != null) callback.onReason("", "");
            });
        }
        return builder.show();
    }

    private static void styleReasonRow(TextView row, boolean selected, Skin.Palette p,
                                       Activity activity) {
        row.setTextColor(selected ? p.onAccent : p.ink);
        row.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        row.setBackground(Ui.roundRect(selected ? p.accent : AppDialog.fieldFill(p),
                Util.dp(activity, 16),
                selected ? p.accent : AppDialog.fieldBorder(p), Util.dp(activity, 1)));
    }

    // ------------------------------------------------------------------ end / pause / away

    /** 结束当前专注（保留原有冷静期/紧急结束页面，并记录原因与备注）。 */
    public static void requestEnd(final Activity activity, final Runnable onEnded) {
        final Db db = Db.get(activity);
        final Db.Session session = db.activeSession();
        if (session == null) {
            if (onEnded != null) onEnded.run();
            return;
        }
        final boolean openEnded = Util.isOpenEnded(session);
        String title = openEnded ? Lang.t("结束正计时？") : Lang.t("结束本次专注？");
        String message = openEnded
                ? Lang.t("结束后会记录本次专注时长，并算作本次完成。")
                : Lang.t("本次会记为提前结束，之后可以在复盘里看到。");
        showReasonDialog(activity, title, message, Lang.t("结束"), Lang.t("直接结束"),
                FocusFlow.CHOICES, "", "", (category, note) -> {
                    String reason = openEnded ? Lang.t("正计时结束") : Lang.t("主动结束");
                    String cat = FocusFlow.normalize(category);
                    int cooldown = openEnded ? 0 : Util.emergencyCooldown(activity, session.lockMode);
                    if (cooldown > 0) {
                        // 冷静页仍由 EmergencyActivity 负责；先记住用户选好的原因，结束后写入记录。
                        LockManager.setPendingEndChoice(session.id, cat, note);
                        Intent i = new Intent(activity, EmergencyActivity.class);
                        i.putExtra("cooldown", cooldown);
                        activity.startActivity(i);
                    } else {
                        LockManager.emergencyEndWithReason(activity, reason, cat, note);
                        if (onEnded != null) onEnded.run();
                    }
                });
    }

    public static void requestPause(final Activity activity, final Db.Session session,
                                    final Runnable onDone) {
        if (activity == null || session == null) return;
        if (!"ACTIVE".equals(session.status)) return;
        if (Util.MODE_DEEP.equals(session.lockMode)) {
            Toast.makeText(activity, Lang.t("深度锁不能暂停。"), Toast.LENGTH_SHORT).show();
            return;
        }
        long now = System.currentTimeMillis();
        if (session.plannedEnd > 0L && now >= session.plannedEnd) {
            LockManager.tickActive(activity);
            if (onDone != null) onDone.run();
            return;
        }
        final int left = LockManager.pauseQuotaLeft(activity);
        if (left <= 0) {
            Toast.makeText(activity, Lang.t("今天的暂停额度已用完。"), Toast.LENGTH_SHORT).show();
            return;
        }
        showReasonDialog(activity, Lang.t("暂停专注？"),
                Lang.t("今天还剩 ") + left
                        + Lang.t(" 次暂停。暂停会解除锁机并冻结计时，点“继续”才恢复。"),
                Lang.t("暂停"), Lang.t("直接暂停"), FocusFlow.CHOICES, "", "",
                (category, note) -> {
                    boolean ok = LockManager.pause(activity, FocusFlow.normalize(category), note);
                    if (ok) {
                        if (onDone != null) onDone.run();
                    } else {
                        Toast.makeText(activity, Lang.t("现在不能暂停。"),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    public static void requestAway(final Activity activity, final Db.Session session,
                                   final Runnable onDone) {
        if (activity == null || session == null) return;
        if (!LockManager.isLongLeaveEligible(activity, session)) {
            Toast.makeText(activity,
                    Lang.t("只有 30 分钟以上、且不是深度锁的专注才能中途暂离。"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        showReasonDialog(activity, Lang.t("中途暂离？"),
                Lang.t("将暂停计时并解除锁机。暂离时间不限，可在主页卡片、通知或桌面组件点“继续”恢复。"),
                Lang.t("暂离"), Lang.t("直接暂离"), FocusFlow.CHOICES, "", "",
                (category, note) -> {
                    boolean ok = LockManager.leaveAway(activity, FocusFlow.normalize(category), note);
                    if (ok) {
                        Toast.makeText(activity, Lang.t("已暂离，可在主页卡片点“继续”恢复。"),
                                Toast.LENGTH_SHORT).show();
                        if (onDone != null) onDone.run();
                    } else {
                        Toast.makeText(activity, Lang.t("现在不能暂离。"),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // ------------------------------------------------------------------ switch task

    public static void startSwitchFlow(final Activity activity, final Runnable onDone) {
        final Db db = Db.get(activity);
        final Db.Session session = db.activeSession();
        if (session == null) {
            if (onDone != null) onDone.run();
            return;
        }
        if (Util.MODE_DEEP.equals(session.lockMode)) {
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("深度锁期间不能切换任务"))
                    .setMessage(Lang.t("当前是深度锁专注，不允许中途切换任务。可以先结束本次专注，或等它按计划结束。"))
                    .setPositiveButton(Lang.t("知道了"), null)
                    .show();
            return;
        }
        final Db.Occurrence occurrence = db.getOccurrence(session.occurrenceId);
        final PomodoroManager.State pomoState = PomodoroManager.state(activity);
        final boolean wasPomodoro = PomodoroManager.matchesFocus(pomoState, session);
        StartConfirmDialog.Spec spec = new StartConfirmDialog.Spec();
        // 新任务名称留给用户填；分类/锁机/白名单沿用当前任务，减少重复设置。
        spec.title = "";
        spec.categoryId = occurrence != null ? occurrence.categoryId
                : Util.getLastCategoryId(activity, 0L);
        spec.timeType = Util.TIME_COUNTDOWN;
        int defaultMin = 25;
        if (wasPomodoro) {
            defaultMin = Math.max(1, pomoState.focusMin);
        } else if (session.plannedEnd > session.startedAt) {
            defaultMin = (int) Math.max(1L, Math.min(1440L,
                    (session.plannedEnd - session.startedAt) / 60_000L));
        }
        spec.minutes = defaultMin;
        spec.lock = Util.isLockMode(session.lockMode);
        spec.deep = Util.MODE_DEEP.equals(session.lockMode);
        spec.whitelist = occurrence != null && occurrence.whitelist != null
                ? occurrence.whitelist : "";
        if (wasPomodoro) {
            spec.pomodoro = true;
            spec.pomodoroFocusMin = Math.max(1, pomoState.focusMin);
            spec.pomodoroShortMin = Math.max(1, pomoState.shortMin);
            spec.pomodoroLongMin = Math.max(1, pomoState.longMin);
            // 切换任务会提前结束当前番茄钟，新任务从第 1 轮重新开始。
            spec.pomodoroRound = 0;
            spec.minutes = spec.pomodoroFocusMin;
        }
        final StartConfirmDialog.Spec initial = spec;
        StartConfirmDialog.show(activity, initial, result ->
                StartConfirmDialog.withLockPermission(activity, result, () -> {
                    final Db.Session current = Db.get(activity).activeSession();
                    if (current == null) {
                        // 旧专注在弹窗期间已结束，直接按规则启动新任务。
                        int res = FocusStarter.start(activity, result);
                        handleSwitchStartResult(activity, result, res, onDone);
                        return;
                    }
                    showReasonDialog(activity, Lang.t("切换任务：结束当前专注"),
                            Lang.t("当前专注会记为提前结束，已专注时长、备注和原因都会保留。"),
                            Lang.t("结束并开始"), Lang.t("直接切换"), FocusFlow.CHOICES, "", "",
                            (category, note) -> {
                                LockManager.emergencyEndWithKind(activity, Lang.t("切换任务"),
                                        FocusFlow.normalize(category), note, FocusFlow.KIND_SWITCH);
                                int res = FocusStarter.start(activity, result);
                                handleSwitchStartResult(activity, result, res, onDone);
                            });
                }, () -> openMeTab(activity), () -> {
                    if (onDone != null) onDone.run();
                }));
    }

    private static void handleSwitchStartResult(Activity activity, StartConfirmDialog.Spec spec,
                                                int res, Runnable onDone) {
        if (res == FocusStarter.RESULT_STARTED) {
            FocusPresetStore.applySound(activity, spec);
            if (!(activity instanceof CountdownActivity)) openCountdown(activity);
        } else if (res == FocusStarter.RESULT_SCHEDULED) {
            Toast.makeText(activity, Lang.t("已加入今日，到点会先通知询问是否开始。"),
                    Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(activity, Lang.t("新任务没能开始，请稍后再试。"),
                    Toast.LENGTH_SHORT).show();
        }
        if (onDone != null) onDone.run();
    }

    // ------------------------------------------------------------------ notes / session record

    /** 结束通知里的“记录备注”：只补/改备注，不改原因类别。 */
    public static void showNoteEditor(final Activity activity, final long sessionId,
                                      final Runnable onSaved) {
        final Db db = Db.get(activity);
        final Db.Session session = db.session(sessionId);
        if (session == null) {
            Toast.makeText(activity, Lang.t("这条专注记录已不存在。"), Toast.LENGTH_SHORT).show();
            return;
        }
        final Skin.Palette p = AppDialog.paletteFor(activity);
        final EditText input = AppDialog.input(activity, p, Lang.t("备注（可选，一句话）"));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        input.setSingleLine(false);
        input.setMaxLines(3);
        input.setText(session.note == null ? "" : session.note);
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("记录本次备注"))
                .setMessage(session.title + " · " + Lang.t("已专注 ")
                        + Util.formatDuration(session.accumulated / 1000L))
                .setView(input)
                .setPositiveButton(Lang.t("保存"), (dialog, which) -> {
                    String note = input.getText().toString().trim();
                    String cat = session.interruptCategory == null || session.interruptCategory.isEmpty()
                            ? FocusFlow.CAT_UNKNOWN : session.interruptCategory;
                    try {
                        db.updateSessionEndRecord(sessionId, cat, note);
                    } catch (Exception ignored) {
                    }
                    Toast.makeText(activity, Lang.t("备注已保存。"), Toast.LENGTH_SHORT).show();
                    if (onSaved != null) onSaved.run();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    /** 复盘里的“补选原因 / 记录备注”：同时更新原因类别与备注。 */
    public static void showSessionRecordEditor(final Activity activity, final long sessionId,
                                               final Runnable onSaved) {
        final Db db = Db.get(activity);
        final Db.Session session = db.session(sessionId);
        if (session == null) return;
        String existing = FocusFlow.normalize(session.interruptCategory);
        boolean onPlan = FocusFlow.CAT_ON_PLAN.equals(existing);
        String[] cats;
        if (onPlan) {
            cats = new String[FocusFlow.CHOICES.length + 1];
            System.arraycopy(FocusFlow.CHOICES, 0, cats, 0, FocusFlow.CHOICES.length);
            cats[FocusFlow.CHOICES.length] = FocusFlow.CAT_ON_PLAN;
        } else {
            cats = FocusFlow.CHOICES;
        }
        String initial = "";
        for (String c : cats) {
            if (c.equals(existing)) {
                initial = existing;
                break;
            }
        }
        final String keepCategory = existing;
        showReasonDialog(activity, Lang.t("补选原因 / 记录备注"),
                session.title + " · " + Lang.t("已专注 ")
                        + Util.formatDuration(session.accumulated / 1000L),
                Lang.t("保存"), null, cats, initial,
                session.note == null ? "" : session.note, (category, note) -> {
                    String cat = category == null || category.isEmpty()
                            ? keepCategory : FocusFlow.normalize(category);
                    try {
                        db.updateSessionEndRecord(sessionId, cat, note);
                    } catch (Exception ignored) {
                    }
                    Toast.makeText(activity, Lang.t("已保存。"), Toast.LENGTH_SHORT).show();
                    if (onSaved != null) onSaved.run();
                });
    }

    /** CountdownActivity 自然到点结束时：可选记录备注，不阻塞完成流程。 */
    public static AppDialog showNaturalEndNote(final Activity activity, final long sessionId,
                                               final String title, final long seconds,
                                               final Runnable onDone) {
        final Skin.Palette p = AppDialog.paletteFor(activity);
        final EditText input = AppDialog.input(activity, p, Lang.t("备注（可选，一句话）"));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        input.setSingleLine(false);
        input.setMaxLines(3);
        String prefilled = "";
        try {
            Db.Session s = Db.get(activity).session(sessionId);
            if (s != null && s.note != null) prefilled = s.note;
        } catch (Exception ignored) {
        }
        input.setText(prefilled);
        int earnedExp = FocusBoundaryPolicy.sessionExp(seconds);
        String growthLine;
        try {
            Growth.Snapshot snapshot = Growth.snapshot(activity);
            growthLine = earnedExp > 0
                    ? String.format(Lang.t("小羊收下了这段陪伴：+%d 成长经验。\n现在是 Lv.%d · %d / %d 经验。"),
                    earnedExp, snapshot.level, snapshot.totalExp, snapshot.nextLevelExp)
                    : Lang.t("这次不足 1 分钟，不计成长经验。但愿意开始，本身就值得记下来。");
        } catch (Exception e) {
            growthLine = Lang.t("这段专注已经记进今天的复盘。");
        }
        AppDialog dialog = new AppDialog.Builder(activity)
                .setTitle(Lang.t("这一程，算数。"))
                .setMessage((title == null ? "" : title) + " · " + Lang.t("已专注 ")
                        + Util.formatDuration(seconds) + "\n\n" + growthLine
                        + Lang.t("\n\n给这次专注留一句话吧（可选），稍后也能在复盘里补填。"))
                .setView(input)
                .setPositiveButton(Lang.t("收下这段成长"), (d, which) -> {
                    saveEndNote(activity, sessionId, input.getText().toString().trim());
                    if (onDone != null) onDone.run();
                })
                .setNegativeButton(Lang.t("先不写备注"), (d, which) -> {
                    if (onDone != null) onDone.run();
                })
                .create();
        dialog.setOnCancelListener(d -> {
            if (onDone != null) onDone.run();
        });
        dialog.show();
        return dialog;
    }

    private static void saveEndNote(Activity activity, long sessionId, String note) {
        try {
            Db db = Db.get(activity);
            Db.Session s = db.session(sessionId);
            if (s == null) return;
            String cat = s.interruptCategory == null || s.interruptCategory.isEmpty()
                    ? FocusFlow.CAT_UNKNOWN : s.interruptCategory;
            db.updateSessionEndRecord(sessionId, cat, note);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ pomodoro prompts

    /** 当前是否有等待用户决定的番茄钟阶段；有则返回状态 key，用于避免重复弹窗。 */
    public static String pendingPomodoroKey(android.content.Context c) {
        try {
            PomodoroManager.State st = PomodoroManager.state(c);
            if (PomodoroManager.PHASE_BREAK_READY.equals(st.phase)
                    || PomodoroManager.PHASE_FOCUS_READY.equals(st.phase)) {
                return st.phase + ":" + st.updatedAt;
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** 弹出番茄钟询问（休息/下一轮/结束）。返回是否弹出了弹窗。 */
    public static boolean showPomodoroOfferIfNeeded(final Activity activity, final boolean includeNote,
                                                    final Runnable onChanged) {
        if (promptShowing) return false;
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return false;
        try {
            PomodoroManager.reconcile(activity);
        } catch (Exception ignored) {
        }
        final PomodoroManager.State st = PomodoroManager.state(activity);
        boolean breakReady = PomodoroManager.PHASE_BREAK_READY.equals(st.phase);
        boolean focusReady = PomodoroManager.PHASE_FOCUS_READY.equals(st.phase);
        if (!breakReady && !focusReady) return false;
        promptShowing = true;
        if (breakReady) {
            showBreakReadyDialog(activity, st, includeNote, onChanged);
        } else {
            showFocusReadyDialog(activity, st, onChanged);
        }
        return true;
    }

    private static void showBreakReadyDialog(final Activity activity, final PomodoroManager.State st,
                                             boolean includeNote, final Runnable onChanged) {
        final Skin.Palette p = AppDialog.paletteFor(activity);
        final int per = Math.max(1, st.roundsPerLong);
        final int round = Math.max(1, Math.min(per, Math.max(1, st.round)));
        final int mins = st.round >= per ? st.longMin : st.shortMin;
        EditText noteInput = null;
        if (includeNote) {
            noteInput = AppDialog.input(activity, p, Lang.t("备注（可选，一句话）"));
            noteInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
            noteInput.setSingleLine(false);
            noteInput.setMaxLines(3);
            String prefilled = "";
            try {
                if (st.lastSessionId > 0L) {
                    Db.Session last = Db.get(activity).session(st.lastSessionId);
                    if (last != null && last.note != null) prefilled = last.note;
                }
            } catch (Exception ignored) {
            }
            noteInput.setText(prefilled);
        }
        final EditText finalNoteInput = noteInput;
        final Runnable saveNote = () -> {
            if (finalNoteInput == null || st.lastSessionId <= 0L) return;
            try {
                Db.get(activity).updateSessionNote(st.lastSessionId,
                        finalNoteInput.getText().toString().trim());
            } catch (Exception ignored) {
            }
        };
        AppDialog.Builder builder = new AppDialog.Builder(activity)
                .setTitle(Lang.t("第 ") + round + Lang.t(" 轮专注完成"))
                .setMessage(Lang.t("本轮专注已记录。接下来休息 ") + mins
                        + Lang.t(" 分钟，还是跳过休息/结束番茄钟？"));
        if (noteInput != null) builder.setView(noteInput);
        final AppDialog dialog = builder
                .setPositiveButton(Lang.t("开始休息"), (d, which) -> {
                    saveNote.run();
                    PomodoroManager.startBreak(activity);
                    if (onChanged != null) onChanged.run();
                })
                .setNeutralButton(Lang.t("结束番茄钟"), (d, which) -> {
                    saveNote.run();
                    PomodoroManager.stop(activity);
                    if (onChanged != null) onChanged.run();
                })
                .setNegativeButton(Lang.t("跳过休息"), (d, which) -> {
                    saveNote.run();
                    PomodoroManager.skipBreak(activity);
                    if (onChanged != null) onChanged.run();
                    repromptLater(activity, onChanged);
                })
                .create();
        dialog.setOnDismissListener(d -> promptShowing = false);
        dialog.show();
    }

    private static void showFocusReadyDialog(final Activity activity, final PomodoroManager.State st,
                                             final Runnable onChanged) {
        final int next = PomodoroManager.currentRoundNo(st);
        final AppDialog dialog = new AppDialog.Builder(activity)
                .setTitle(Lang.t("休息结束"))
                .setMessage(Lang.t("开始第 ") + next + Lang.t(" 轮专注（")
                        + Math.max(1, st.focusMin) + Lang.t(" 分钟）？"))
                .setPositiveButton(Lang.t("开始下一轮"), (d, which) -> repromptStartLater(activity, onChanged))
                .setNeutralButton(Lang.t("结束番茄钟"), (d, which) -> {
                    PomodoroManager.stop(activity);
                    if (onChanged != null) onChanged.run();
                })
                .setNegativeButton(Lang.t("稍后"), null)
                .create();
        dialog.setOnDismissListener(d -> promptShowing = false);
        dialog.show();
    }

    private static void repromptLater(final Activity activity, final Runnable onChanged) {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            showPomodoroOfferIfNeeded(activity, false, onChanged);
        }, 180L);
    }

    private static void repromptStartLater(final Activity activity, final Runnable onChanged) {
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            startNextPomodoroRound(activity, onChanged);
        }, 180L);
    }

    /** 询问并开始番茄钟的下一轮专注（仍走开始前确认与锁机权限）。 */
    public static void startNextPomodoroRound(final Activity activity, final Runnable onChanged) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        final PomodoroManager.State st = PomodoroManager.state(activity);
        if (!PomodoroManager.PHASE_FOCUS_READY.equals(st.phase)) return;
        if (Db.get(activity).activeSession() != null) {
            if (!(activity instanceof CountdownActivity)) openCountdown(activity);
            if (onChanged != null) onChanged.run();
            return;
        }
        StartConfirmDialog.Spec spec = PomodoroManager.nextRoundSpec(activity, st);
        StartConfirmDialog.show(activity, spec, result ->
                StartConfirmDialog.withLockPermission(activity, result, () -> {
                    int res = FocusStarter.start(activity, result);
                    if (res == FocusStarter.RESULT_STARTED) {
                        FocusPresetStore.applySound(activity, result);
                        if (!(activity instanceof CountdownActivity)) openCountdown(activity);
                        if (onChanged != null) onChanged.run();
                    } else if (res == FocusStarter.RESULT_SCHEDULED) {
                        if (onChanged != null) onChanged.run();
                    } else {
                        Toast.makeText(activity, Lang.t("现在不能开始，请稍后再试。"),
                                Toast.LENGTH_SHORT).show();
                        PomodoroManager.notifyCurrentOffer(activity);
                    }
                }, () -> openMeTab(activity),
                        () -> PomodoroManager.notifyCurrentOffer(activity)),
                () -> PomodoroManager.notifyCurrentOffer(activity));
    }

    // ------------------------------------------------------------------ helpers

    public static void openCountdown(Activity activity) {
        Intent i = new Intent(activity, CountdownActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(i);
    }

    private static void openMeTab(Activity activity) {
        Intent i = new Intent(activity, MainActivity.class);
        i.putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_ME);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(i);
    }
}
