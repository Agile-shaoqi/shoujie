package com.shoujie.app;

import android.app.Activity;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.graphics.Outline;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashSet;

public final class Ui {
    private Ui() {
    }

    public static void bindPressAnimations(View root) {
        if (root == null) return;
        attachRipple(root);
        if (root.isClickable()
                && !(root instanceof CompoundButton)
                && !(root instanceof EditText)
                && !(root instanceof Spinner)) {
            root.setOnTouchListener((v, event) -> {
                // Never shrink a whole card or row when it is tapped: only compact,
                // leaf controls get a tactile press scale. Larger surfaces keep the
                // bounded ripple, so closing or tapping one does not move the page.
                if (!usesPressScale(v)) return false;
                int level = Anim.level(v.getContext());
                if (level == Anim.OFF) {
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                    return false;
                }
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    float scale = level == Anim.ELEGANT ? 0.95f
                            : level == Anim.SMOOTH ? 0.98f : 0.97f;
                    v.animate().scaleX(scale).scaleY(scale)
                            .setDuration(Anim.duration(v.getContext(), 80)).start();
                } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                        || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    v.animate().scaleX(1f).scaleY(1f)
                            .setInterpolator(new DecelerateInterpolator(1.6f))
                            .setDuration(Anim.duration(v.getContext(), 130)).start();
                }
                return false;
            });
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                bindPressAnimations(group.getChildAt(i));
            }
        }
    }

    private static boolean usesPressScale(View view) {
        if (view instanceof ViewGroup) return false;
        int width = view.getWidth();
        int height = view.getHeight();
        if (width <= 0 || height <= 0) return false;
        DisplayMetrics metrics = view.getResources().getDisplayMetrics();
        long screenArea = (long) metrics.widthPixels * metrics.heightPixels;
        long viewArea = (long) width * height;
        // Compact buttons feel crisp; large tiles and full-width rows stay still.
        return screenArea <= 0 || viewArea * 8L < screenArea;
    }

    /**
     * Programmatic cards and buttons use GradientDrawable rather than XML backgrounds.
     * Wrap those in the same bounded ripple as resource buttons so touch feedback is
     * consistent across native XML pages, the home screen and created list rows.
     */
    private static void attachRipple(View view) {
        if (Build.VERSION.SDK_INT < 21 || !view.isClickable() || !view.isEnabled()) return;
        if (view instanceof CompoundButton || view instanceof EditText || view instanceof Spinner) return;
        Drawable background = view.getBackground();
        if (!(background instanceof GradientDrawable)) return;
        Drawable mask = null;
        if (background.getConstantState() != null) {
            Drawable copy = background.getConstantState().newDrawable().mutate();
            if (copy instanceof GradientDrawable) {
                ((GradientDrawable) copy).setColor(Color.WHITE);
                mask = copy;
            }
        }
        int accent = Skin.getAccentColor(view.getContext());
        int rippleColor = Skin.withAlpha(Skin.mixColor(accent, Color.WHITE, 0.30f), 0x38);
        RippleDrawable ripple = new RippleDrawable(
                ColorStateList.valueOf(rippleColor), background, mask);
        view.setBackground(ripple);
    }

    public static void tabularNumbers(TextView view) {
        if (view != null) view.setFontFeatureSettings("tnum");
    }

    public static void fadeUp(View view, long delay) {
        if (view == null) return;
        Context context = view.getContext();
        int level = Anim.level(context);
        if (level == Anim.OFF) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        float dp = view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        if (level == Anim.SMOOTH) {
            view.setTranslationY(0f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            view.animate().alpha(1f)
                    .setStartDelay(0L)
                    .setDuration(Anim.duration(context, 230))
                    .start();
            return;
        }
        view.setTranslationY(Anim.entryOffset(context, 8f) * dp);
        view.setScaleX(1f);
        view.setScaleY(1f);
        long actualDelay = Anim.entryDelay(context, delay);
        long actualDuration = Anim.duration(context, 230);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(actualDelay)
                .setDuration(actualDuration)
                .setInterpolator(new DecelerateInterpolator(1.6f))
                .start();
    }

    /**
     * 长按删除的统一退场：先淡出并轻微缩小，再折叠高度和上下间距，
     * 让下方卡片平滑补位。endAction 通常刷新当前列表。
     */
    public static void animateRemoval(final View view, final Runnable endAction) {
        if (view == null || view.getParent() == null) {
            if (endAction != null) endAction.run();
            return;
        }
        int level = Anim.level(view.getContext());
        if (level == Anim.OFF) {
            if (endAction != null) endAction.run();
            return;
        }
        if (view.getHeight() <= 0) {
            if (endAction != null) endAction.run();
            return;
        }
        final ViewGroup.LayoutParams params = view.getLayoutParams();
        final ViewGroup.MarginLayoutParams margins = params instanceof ViewGroup.MarginLayoutParams
                ? (ViewGroup.MarginLayoutParams) params : null;
        final int startHeight = view.getHeight();
        final int startTop = margins == null ? 0 : margins.topMargin;
        final int startBottom = margins == null ? 0 : margins.bottomMargin;
        final float density = view.getResources().getDisplayMetrics().density;
        view.setEnabled(false);
        view.setClickable(false);
        view.setLongClickable(false);
        if (level == Anim.SMOOTH) {
            view.animate()
                    .alpha(0f)
                    .setDuration(Anim.duration(view.getContext(), 170))
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        } else {
            float scaleX = level == Anim.ELEGANT ? 0.92f : 0.96f;
            float scaleY = level == Anim.ELEGANT ? 0.90f : 0.94f;
            float shift = level == Anim.ELEGANT ? -12f : -6f;
            view.animate()
                    .alpha(0f)
                    .scaleX(scaleX)
                    .scaleY(scaleY)
                    .translationX(shift * density)
                    .setDuration(Anim.duration(view.getContext(), 170))
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }
        ValueAnimator collapse = ValueAnimator.ofFloat(1f, 0f);
        collapse.setDuration(Anim.duration(view.getContext(), 190));
        collapse.setInterpolator(new DecelerateInterpolator());
        collapse.addUpdateListener(animation -> {
            float f = (float) animation.getAnimatedValue();
            params.height = Math.max(0, Math.round(startHeight * f));
            if (margins != null) {
                margins.topMargin = Math.round(startTop * f);
                margins.bottomMargin = Math.round(startBottom * f);
            }
            view.setLayoutParams(params);
        });
        collapse.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                view.setVisibility(View.GONE);
                if (endAction != null) endAction.run();
            }
        });
        collapse.start();
    }


    public static void roundClip(View v, final float radiusPx) {
        if (v == null || Build.VERSION.SDK_INT < 21) return;
        v.setClipToOutline(true);
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
    }

    public static GradientDrawable roundRect(int fill, int radiusPx, int strokeColor, int strokeWidthPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) d.setStroke(strokeWidthPx, strokeColor);
        return d;
    }

    public static GradientDrawable oval(int fill, int strokeColor, int strokeWidthPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        if (strokeWidthPx > 0) d.setStroke(strokeWidthPx, strokeColor);
        return d;
    }

    /**
     * 按实际字体宽度显式计算单行文字字号，并按字体度量设最小高度。
     *
     * 部分机型上 TextView 的系统 autoSize + wrap_content 会把大字号的测量高度算短，
     * 导致数字只露出上半截；主页计时、进行中计时和未来倒计时的大数字不用系统 autoSize。
     * 这里同时按屏幕宽度缩小字号、必要时水平压缩，并保证 glyph 高度一定放得下。
     */
    public static float fitTextSize(TextView tv, float minSp, float maxSp, int maxWidthPx) {
        if (tv == null) return minSp;
        String text = tv.getText() == null ? "" : tv.getText().toString();
        tv.setIncludeFontPadding(true);
        tv.setSingleLine(true);
        tv.setMaxLines(1);
        tv.setTextScaleX(1f);
        tabularNumbers(tv);
        int available = maxWidthPx - tv.getPaddingLeft() - tv.getPaddingRight();
        Drawable[] compound = tv.getCompoundDrawables();
        boolean hasCompound = false;
        for (Drawable d : compound) {
            if (d != null) {
                available -= d.getIntrinsicWidth();
                hasCompound = true;
            }
        }
        if (hasCompound) available -= tv.getCompoundDrawablePadding();
        if (available <= 0) return minSp;
        // 留 2% 余量，抵消字体回退和极小的像素取整差异。
        available = Math.max(1, (int) (available * 0.98f));
        DisplayMetrics dm = tv.getResources().getDisplayMetrics();
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(tv.getTypeface());
        paint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, maxSp, dm));
        float width = paint.measureText(text);
        float sp = maxSp;
        if (width > available && width > 0f) {
            sp = Math.max(minSp, maxSp * available / width);
        }
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        paint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, sp, dm));
        width = paint.measureText(text);
        if (width > available && width > 0f) {
            tv.setTextScaleX(available / width);
        }
        Paint.FontMetrics fm = paint.getFontMetrics();
        int needHeight = (int) Math.ceil(fm.descent - fm.ascent)
                + tv.getCompoundPaddingTop() + tv.getCompoundPaddingBottom();
        if (needHeight > tv.getMinHeight()) tv.setMinHeight(needHeight);
        return sp;
    }

    public static void enterImmersive(Activity activity) {
        Window window = activity.getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            View decor = window.getDecorView();
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }
        try {
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
        } catch (Exception ignored) {
        }
    }

    public static void showSoundChooser(Activity activity, Runnable onChange) {
        SoundManager manager = SoundManager.get();
        String[] items = new String[SoundManager.count() + 1];
        items[0] = Lang.t("停止播放");
        for (int i = 0; i < SoundManager.count(); i++) {
            items[i + 1] = SoundManager.label(i);
        }
        int checked = manager.isPlaying() && manager.currentId() >= 0
                ? manager.currentId() + 1 : 0;
        AppDialog dialog = new AppDialog.Builder(activity)
                .setTitle(Lang.t("白噪音"))
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    if (which == 0) {
                        manager.stop();
                    } else {
                        manager.play(activity, which - 1);
                    }
                    if (onChange != null) onChange.run();
                    d.dismiss();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .create();
        dialog.show();
    }

    /** Shared three-state dark-mode chooser used by My page and the skin page. */
    public static void showDarkModeChooser(final Activity activity) {
        final String[] labels = {
                Lang.t("浅色"), Lang.t("深色"), Lang.t("跟随系统")
        };
        int checked = Skin.getDarkMode(activity);
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("深色模式"))
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == Skin.getDarkMode(activity)) return;
                    Skin.setDarkMode(activity, which);
                    MainActivity.suppressNextSplash();
                    activity.recreate();
                })
                .setNegativeButton(Lang.t("取消"), null)
                .show();
    }

    public static void requestEndSession(Activity activity, Runnable onEnded) {
        Db.Session session = Db.get(activity).activeSession();
        if (session == null) {
            if (onEnded != null) onEnded.run();
            return;
        }
        if (Util.isOpenEnded(session)) {
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("结束正计时？"))
                    .setMessage(Lang.t("结束后会记录本次专注时长，并算作本次完成。"))
                    .setPositiveButton(Lang.t("结束"), (d, w) -> {
                        LockManager.emergencyEnd(activity, Lang.t("正计时结束"));
                        if (onEnded != null) onEnded.run();
                    })
                    .setNegativeButton(Lang.t("继续计时"), null)
                    .show();
            return;
        }
        int cooldown = Util.emergencyCooldown(activity, session.lockMode);
        if (cooldown > 0) {
            Intent i = new Intent(activity, EmergencyActivity.class);
            i.putExtra("cooldown", cooldown);
            activity.startActivity(i);
            return;
        }
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("结束本次专注？"))
                .setMessage(Lang.t("本次会记为提前结束，之后可以在复盘里看到。"))
                .setPositiveButton(Lang.t("结束"), (d, w) -> {
                    LockManager.emergencyEnd(activity, Lang.t("主动结束"));
                    if (onEnded != null) onEnded.run();
                })
                .setNegativeButton(Lang.t("继续专注"), null)
                .show();
    }

    public static void showWhitelistLauncher(Activity activity) {
        final ArrayList<WhitelistApp> apps = whitelistApps(activity);
        if (apps.isEmpty()) {
            new AppDialog.Builder(activity)
                    .setTitle(Lang.t("白名单应用"))
                    .setMessage(Lang.t("还没有可快速打开的白名单应用。\n可以在 我的 → 专注设置 → 应用白名单 添加。"))
                    .setPositiveButton(Lang.t("知道了"), null)
                    .show();
            return;
        }
        final String[] labels = new String[apps.size()];
        for (int i = 0; i < apps.size(); i++) labels[i] = apps.get(i).label;
        new AppDialog.Builder(activity)
                .setTitle(Lang.t("白名单应用"))
                .setItems(labels, (dialog, which) -> {
                    try {
                        activity.startActivity(apps.get(which).launch);
                    } catch (Exception e) {
                        Toast.makeText(activity, Lang.t("无法打开这个应用。"), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(Lang.t("返回专注"), null)
                .show();
    }

    /** 滑杆样式锁机开关：锁机 / 不锁机。 */
    public static LockSlideSwitch lockToggle(Context c, Skin.Palette p, boolean on) {
        LockSlideSwitch s = new LockSlideSwitch(c, false);
        s.setPalette(p);
        s.setChecked(on);
        return s;
    }

    /** 主页任务标签旁的紧凑滑杆开关。 */
    public static LockSlideSwitch compactLockToggle(Context c, Skin.Palette p, boolean on) {
        LockSlideSwitch s = new LockSlideSwitch(c, true);
        s.setPalette(p);
        s.setChecked(on);
        return s;
    }

    public static void styleLockToggle(TextView tv, Skin.Palette p, boolean on) {
        if (tv == null) return;
        tv.setText(on
                ? Lang.t("锁机 · 已开启\n点击切换为不锁机")
                : Lang.t("不锁机 · 未开启\n点击开启锁机"));
        tv.setTextColor(on ? p.onAccent : p.ink);
        tv.setTextSize(14f);
        tv.setPadding(Util.dp(tv.getContext(), 14), Util.dp(tv.getContext(), 11),
                Util.dp(tv.getContext(), 14), Util.dp(tv.getContext(), 11));
        tv.setBackground(roundRect(
                on ? p.accent : p.accentSoft,
                Util.dp(tv.getContext(), 16),
                on ? p.accent : p.accent,
                Util.dp(tv.getContext(), 1)));
        tv.setContentDescription(on ? Lang.t("锁机已开启，点击切换为不锁机") : Lang.t("当前不锁机，点击开启锁机"));
    }

    public static class WhitelistApp {
        public final String label;
        public final String packageName;
        public final Intent launch;

        WhitelistApp(String label, String packageName, Intent launch) {
            this.label = label;
            this.packageName = packageName;
            this.launch = launch;
        }
    }

    public static ArrayList<WhitelistApp> whitelistApps(Context context) {
        Db db = Db.get(context);
        Db.Session session = db.activeSession();
        Db.Occurrence occurrence = session == null ? null : db.getOccurrence(session.occurrenceId);
        LinkedHashSet<String> packages = new LinkedHashSet<>();
        PackageManager pm = context.getPackageManager();
        addResolvedPackage(pm, packages, new Intent(Intent.ACTION_DIAL));
        addResolvedPackage(pm, packages, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")));
        packages.addAll(Util.csvToList(Util.getGlobalWhitelist(context)));
        if (occurrence != null) packages.addAll(Util.csvToList(occurrence.whitelist));

        final ArrayList<WhitelistApp> apps = new ArrayList<>();
        for (String pkg : packages) {
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) continue;
            try {
                CharSequence label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
                apps.add(new WhitelistApp(label == null ? pkg : label.toString(), pkg, launch));
            } catch (Exception ignored) {
            }
        }
        return apps;
    }

    private static void addResolvedPackage(PackageManager pm, LinkedHashSet<String> packages, Intent intent) {
        try {
            ResolveInfo info = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (info != null && info.activityInfo != null
                    && info.activityInfo.packageName != null) {
                packages.add(info.activityInfo.packageName);
            }
        } catch (Exception ignored) {
        }
    }
}
