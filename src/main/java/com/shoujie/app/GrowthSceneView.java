package com.shoujie.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 小羊成长详情页的活场景：
 * 底图（四时光×四天气无羊）、雨/雪/云叠加层、五种羊行为与左右朝向。
 * 页面不可见时立即停止；关闭动画后不再播放逐帧动画，只保留低频率的状态切换。
 */
public class GrowthSceneView extends View {
    public interface Listener {
        void onBehaviorChanged(String label);
        /** Called after a tap / long-press changed persistent care state. */
        default void onInteracted() { }
    }

    private static final String[] ACTIONS = {"idle", "eat", "sleep", "walk", "shake", "hop", "look"};
    private static final int[] FRAME_COUNTS = {6, 4, 4, 4, 4, 6, 6};
    private static final int[] FRAME_MS = {160, 180, 280, 120, 100, 150, 180};
    private static final float SCENE_W = 320f;
    private static final float SCENE_H = 180f;
    private static final float MIN_X = 28f;
    private static final float MAX_X = 190f;
    private static final float SHEEP_Y = 111f;
    private static final long BUBBLE_CHAR_MS = 55L;
    private static final float BUBBLE_MAX_W = 150f;

    private final Paint bitmapPaint = new Paint();
    private final Paint clearPaint = new Paint();
    private final Paint bubbleTextPaint = new Paint();
    private final Paint bubbleFillPaint = new Paint();
    private final Paint bubbleBorderPaint = new Paint();
    private final Paint bubbleShadowPaint = new Paint();
    private final Paint seasonPaint = new Paint();
    private final Paint particlePaint = new Paint();
    private final RectF dst = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private final Map<String, Bitmap[]> actionCache = new HashMap<>();

    private Listener listener;
    private boolean wantedActive;
    private boolean attached;
    private boolean ticking;
    private int tickCount;
    private long lastTick;
    private int period = -1;
    private int weather = -1;
    private int season = -1;
    private int sheepStage = 0;
    private boolean reduceMotion;
    private long assetCheckAt;
    private String lastBehaviorLabel = "";
    private Bitmap base;
    private Bitmap[] cloudFrames;
    private Bitmap[] rainFrames;
    private Bitmap[] snowFrames;
    private Bitmap grass;
    private Bitmap zzz;

    private String behavior = "idle";
    private int direction = 0; // 0 left, 1 right
    private float sheepX = 48f;
    private float sheepTarget = 48f;
    private long behaviorStart;
    private long nextSwitch;
    private long weatherStart = SystemClock.uptimeMillis();
    private String bubbleText = "";
    private List<String> bubbleLines;
    private long bubbleStart;
    private float downX;
    private float downY;
    private long downTime;
    private boolean touchOnSheep;
    private boolean longPressFired;
    private int touchSlop;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!shouldRun()) {
                ticking = false;
                return;
            }
            long now = SystemClock.uptimeMillis();
            long dt = lastTick == 0L ? 16L : Math.min(120L, now - lastTick);
            lastTick = now;
            update(now, dt);
            invalidate();
            handler.postDelayed(this, nextTickDelay(now));
        }
    };

    private final Runnable longPress = new Runnable() {
        @Override
        public void run() {
            if (!touchOnSheep) return;
            longPressFired = true;
            performLongClick();
        }
    };

    public GrowthSceneView(Context context) { this(context, null); }
    public GrowthSceneView(Context context, AttributeSet attrs) { this(context, attrs, 0); }
    public GrowthSceneView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        bitmapPaint.setAntiAlias(false);
        bitmapPaint.setFilterBitmap(false);
        bitmapPaint.setDither(false);
        clearPaint.setColor(0xFF93C9DD);
        bubbleTextPaint.setAntiAlias(false);
        bubbleTextPaint.setSubpixelText(false);
        bubbleTextPaint.setDither(false);
        bubbleTextPaint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        bubbleTextPaint.setTextSize(9);
        bubbleTextPaint.setColor(PixelBubble.TEXT);
        bubbleFillPaint.setAntiAlias(false);
        bubbleFillPaint.setColor(PixelBubble.FILL);
        bubbleBorderPaint.setAntiAlias(false);
        bubbleBorderPaint.setColor(PixelBubble.BORDER);
        bubbleShadowPaint.setAntiAlias(false);
        bubbleShadowPaint.setColor(PixelBubble.SHADOW);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        setLongClickable(true);
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        updateAccessibilityDescription();
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** 显示一条带逐字弹出动画的像素气泡。相同文案不会重新播放。 */
    public void setBubble(String text) {
        text = text == null ? "" : text.trim();
        if (text.equals(bubbleText)) return;
        bubbleText = text;
        bubbleLines = null;
        bubbleStart = SystemClock.uptimeMillis();
        updateAccessibilityDescription();
        invalidate();
    }

    public void setActive(boolean active) {
        wantedActive = active;
        if (active) {
            reduceMotion = Anim.level(getContext()) == Anim.OFF;
            ensureAssets();
        }
        updateRunning();
    }

    /** A pet tap or a grass feed: briefly override the autonomous behaviour. */
    public void react(String kind) {
        Context c = getContext();
        if (c == null) return;
        setBubble(Growth.interact(c, kind));
        ensureAssets();
        if (!bubbleText.isEmpty()) announceForAccessibility(bubbleText);
        if (listener != null) listener.onInteracted();
        GrowthFeedback.haptic(this, "feed".equals(kind));
        GrowthFeedback.sound(c);
        long now = SystemClock.uptimeMillis();
        behavior = "feed".equals(kind) ? "eat" : "shake";
        behaviorStart = now;
        nextSwitch = now + ("feed".equals(kind) ? 2600L : 1800L);
        notifyBehavior();
        if (shouldRun()) startTicking();
        invalidate();
    }

    @Override
    public boolean performClick() {
        super.performClick();
        react("pet");
        return true;
    }

    @Override
    public boolean performLongClick() {
        super.performLongClick();
        react("feed");
        return true;
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setContentDescription(accessibilityDescription());
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                AccessibilityNodeInfo.ACTION_CLICK, Lang.t("摸摸小羊")));
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(
                AccessibilityNodeInfo.ACTION_LONG_CLICK, Lang.t("喂小羊吃草")));
    }

    @Override
    public boolean performAccessibilityAction(int action, android.os.Bundle arguments) {
        if (action == AccessibilityNodeInfo.ACTION_CLICK) {
            performClick();
            return true;
        }
        if (action == AccessibilityNodeInfo.ACTION_LONG_CLICK) {
            performLongClick();
            return true;
        }
        return super.performAccessibilityAction(action, arguments);
    }

    private boolean isOnSheep(float x, float y) {
        if (getWidth() <= 0 || getHeight() <= 0) return false;
        float sx = x * SCENE_W / getWidth();
        float sy = y * SCENE_H / getHeight();
        return sx >= sheepX - 8f && sx <= sheepX + 98f
                && sy >= SHEEP_Y - 10f && sy <= SHEEP_Y + 80f;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event == null) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (!isOnSheep(event.getX(), event.getY())) return false;
                touchOnSheep = true;
                longPressFired = false;
                downX = event.getX();
                downY = event.getY();
                downTime = SystemClock.uptimeMillis();
                handler.removeCallbacks(longPress);
                handler.postDelayed(longPress, 480L);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (touchOnSheep) {
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    if (dx * dx + dy * dy > touchSlop * touchSlop) {
                        handler.removeCallbacks(longPress);
                        touchOnSheep = false;
                    }
                }
                return touchOnSheep;
            case MotionEvent.ACTION_UP: {
                handler.removeCallbacks(longPress);
                if (touchOnSheep) {
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    long elapsed = SystemClock.uptimeMillis() - downTime;
                    boolean tap = !longPressFired && elapsed < 520L
                            && dx * dx + dy * dy <= touchSlop * touchSlop;
                    touchOnSheep = false;
                    if (tap) performClick();
                    return true;
                }
                return false;
            }
            case MotionEvent.ACTION_CANCEL:
                handler.removeCallbacks(longPress);
                touchOnSheep = false;
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        if (width <= 0) width = (int) (SCENE_W * getResources().getDisplayMetrics().density);
        int height = Math.round(width * SCENE_H / SCENE_W);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        ensureAssets();
        updateRunning();
    }

    @Override
    protected void onDetachedFromWindow() {
        attached = false;
        stopTicking();
        handler.removeCallbacks(longPress);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        updateRunning();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        updateRunning();
    }

    private boolean shouldRun() {
        return wantedActive && attached && getVisibility() == VISIBLE && isShown();
    }

    private void updateRunning() {
        if (shouldRun()) startTicking();
        else stopTicking();
    }

    private void startTicking() {
        if (ticking) return;
        ticking = true;
        lastTick = 0L;
        reduceMotion = Anim.level(getContext()) == Anim.OFF;
        ensureAssets();
        if (behaviorStart == 0L) {
            behaviorStart = SystemClock.uptimeMillis();
            nextSwitch = behaviorStart + randomDuration(behavior);
            notifyBehavior();
        }
        handler.post(ticker);
    }

    private void stopTicking() {
        if (!ticking) return;
        ticking = false;
        handler.removeCallbacks(ticker);
    }

    private void update(long now, long dt) {
        if (now >= assetCheckAt) {
            boolean changed = ensureAssets();
            if (changed) nextSwitch = 0L;
        }
        if (nextSwitch == 0L) {
            chooseBehavior(now);
        }
        if (now >= nextSwitch) {
            chooseBehavior(now);
        }
        if ("look".equals(behavior)) {
            direction = ((now - behaviorStart) / 1300L) % 2L == 0L ? 0 : 1;
        }
        if ("walk".equals(behavior) && !reduceMotion) {
            float speed = 14f * dt / 1000f;
            if (sheepX < sheepTarget) {
                sheepX = Math.min(sheepTarget, sheepX + speed);
                direction = 1;
            } else if (sheepX > sheepTarget) {
                sheepX = Math.max(sheepTarget, sheepX - speed);
                direction = 0;
            }
        }
    }

    /** 逐帧动作和雨雪才需要较密的帧；静止场景降低到 6–8fps，关闭动画后只留 2fps 状态检查。 */
    private long nextTickDelay(long now) {
        long bubbleMs = Math.max(0, bubbleText.length()) * BUBBLE_CHAR_MS + 80L;
        boolean bubbleAnimating = !bubbleText.isEmpty() && now - bubbleStart < bubbleMs;
        return tickDelayMs(reduceMotion, behavior,
                rainFrames != null || snowFrames != null, cloudFrames != null, bubbleAnimating);
    }

    /**
     * 纯函数策略，供 JVM 逻辑测试核对不同场景的调度频率；实际 ticker 也只调用这一处。
     */
    public static long tickDelayMs(boolean reduceMotion, String behavior,
                                   boolean precipitation, boolean clouds, boolean bubbleAnimating) {
        if (reduceMotion) return 500L;
        if ("walk".equals(behavior)) return 33L;
        if ("hop".equals(behavior) || "shake".equals(behavior)) return 50L;
        if (precipitation) return 70L;
        if (clouds) return 90L;
        if (bubbleAnimating) return 50L;
        return 120L;
    }

    private boolean ensureAssets() {
        Context c = getContext();
        int p = Growth.period(c);
        int w = Growth.weather(c);
        int se = Growth.season(c);
        int stage = Growth.stageForLevel(Growth.levelForExp(Growth.totalExp(c)));
        if (base != null && p == period && w == weather && se == season
                && stage == sheepStage) return false;
        boolean stageChanged = stage != sheepStage;
        period = p;
        weather = w;
        season = se;
        sheepStage = stage;
        if (stageChanged) actionCache.clear();
        base = loadBitmap("growth/scene/" + Growth.periodKey(p) + "_" + Growth.weatherKey(w) + ".png");
        cloudFrames = null;
        rainFrames = null;
        snowFrames = null;
        if (w != Growth.WEATHER_SUNNY) {
            cloudFrames = loadFrames("growth/clouds/" + Growth.periodKey(p) + "_", 8);
        }
        if (w == Growth.WEATHER_RAIN) {
            rainFrames = loadFrames("growth/rain/", 8);
        } else if (w == Growth.WEATHER_SNOW) {
            snowFrames = loadFrames("growth/snow/", 8);
        }
        if (grass == null) grass = loadBitmap("growth/props/grass.png");
        if (zzz == null) zzz = loadBitmap("growth/props/zzz.png");
        weatherStart = SystemClock.uptimeMillis();
        assetCheckAt = weatherStart + 60_000L;
        return true;
    }

    private void chooseBehavior(long now) {
        Context c = getContext();
        int w = weather;
        int p = period;
        boolean wet = w == Growth.WEATHER_RAIN || w == Growth.WEATHER_SNOW;
        int[] weights;
        if (p == Growth.PERIOD_NIGHT) {
            // 夜里以睡觉为主，雨雪夜更安静；白天的睡觉权重明显降低。
            weights = wet ? new int[]{18, 0, 58, 14, 10, 0, 10}
                    : new int[]{20, 0, 52, 18, 10, 0, 10};
        } else if (p == Growth.PERIOD_DAWN) {
            weights = wet ? new int[]{38, 0, 8, 24, 30, 0, 12}
                    : new int[]{22, 32, 8, 24, 14, 10, 12};
        } else if (p == Growth.PERIOD_DUSK) {
            weights = wet ? new int[]{38, 0, 12, 20, 30, 0, 12}
                    : new int[]{24, 24, 14, 26, 12, 10, 12};
        } else if (w == Growth.WEATHER_RAIN) {
            weights = new int[]{38, 0, 8, 18, 36, 0, 12};
        } else if (w == Growth.WEATHER_SNOW) {
            weights = new int[]{36, 0, 10, 20, 34, 0, 12};
        } else {
            weights = new int[]{22, 32, 6, 26, 14, 12, 10};
        }
        int personality = Growth.personality(c);
        if (personality == Growth.PERSONALITY_FOODIE) {
            weights[1] = weights[1] > 0 ? weights[1] * 2 : 0;
        } else if (personality == Growth.PERSONALITY_LIVELY) {
            weights[5] += 14;
            weights[6] += 6;
            weights[3] += 6;
        } else if (personality == Growth.PERSONALITY_SLEEPY) {
            weights[2] += 18;
            weights[5] = 0;
            weights[6] = 0;
        }
        int total = 0;
        for (int v : weights) total += v;
        int pick = random.nextInt(Math.max(1, total));
        int acc = 0;
        String next = "idle";
        for (int i = 0; i < ACTIONS.length; i++) {
            acc += weights[i];
            if (pick < acc) {
                next = ACTIONS[i];
                break;
            }
        }
        // 雨雪天不允许吃草（权重已为 0，这里再兜底，避免旧行为残留）。
        if (wet && "eat".equals(next)) next = p == Growth.PERIOD_NIGHT ? "sleep" : "idle";
        // 关闭动画时不走位、不蹦跳、不抖动；情景切换仍按低频计时发生。
        if (reduceMotion && ("walk".equals(next) || "hop".equals(next) || "shake".equals(next))) {
            next = "idle";
        }
        // 避免连续重复同一个动作；夜间允许连续睡，让睡眠更连贯。
        boolean keepSleep = p == Growth.PERIOD_NIGHT && "sleep".equals(next)
                && random.nextInt(100) < 78;
        if (next.equals(behavior) && !keepSleep) {
            int r = random.nextInt(ACTIONS.length);
            for (int k = 0; k < ACTIONS.length; k++) {
                String cand = ACTIONS[(r + k) % ACTIONS.length];
                int idx = actionIndex(cand);
                if (weights[idx] > 0 && !cand.equals(next)) {
                    next = cand;
                    break;
                }
            }
        }
        behavior = next;
        if ("walk".equals(behavior)) {
            if (sheepX < 80f) direction = 1;
            else if (sheepX > 140f) direction = 0;
            else direction = random.nextBoolean() ? 1 : 0;
            sheepTarget = direction == 1 ? MAX_X : MIN_X;
            if (Math.abs(sheepTarget - sheepX) < 20f) {
                sheepTarget = direction == 1 ? MIN_X : MAX_X;
                direction = direction == 1 ? 0 : 1;
            }
        } else {
            direction = random.nextBoolean() ? 1 : 0;
            sheepTarget = sheepX;
        }
        behaviorStart = now;
        nextSwitch = now + randomDuration(behavior);
        notifyBehavior();
    }

    private int actionIndex(String action) {
        for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i].equals(action)) return i;
        return 0;
    }

    private long randomDuration(String action) {
        boolean wet = weather == Growth.WEATHER_RAIN || weather == Growth.WEATHER_SNOW;
        int base;
        if ("sleep".equals(action)) {
            if (period == Growth.PERIOD_NIGHT) base = 30000 + random.nextInt(20001); // 夜间 30–50 秒
            else if (wet) base = 9000 + random.nextInt(5001);
            else base = 11000 + random.nextInt(8001); // 白天 11–19 秒，比夜里短
        } else if ("eat".equals(action)) {
            base = 9000 + random.nextInt(7001);
        } else if ("walk".equals(action)) {
            base = 8000 + random.nextInt(8001);
        } else if ("shake".equals(action)) {
            base = 3200 + random.nextInt(2801);
        } else if ("hop".equals(action)) {
            base = 1600 + random.nextInt(1201);
        } else if ("look".equals(action)) {
            base = 2800 + random.nextInt(2201);
        } else {
            base = 8000 + random.nextInt(7001);
        }
        return base;
    }

    private void notifyBehavior() {
        String label;
        if ("eat".equals(behavior)) label = Lang.t("正在吃草");
        else if ("sleep".equals(behavior)) label = Lang.t("正在睡觉");
        else if ("walk".equals(behavior)) label = Lang.t("慢慢走着");
        else if ("shake".equals(behavior)) label = Lang.t("抖抖毛");
        else if ("hop".equals(behavior)) label = Lang.t("开心地跳了跳");
        else if ("look".equals(behavior)) label = Lang.t("东张西望");
        else label = Lang.t("安静待着");
        lastBehaviorLabel = label;
        updateAccessibilityDescription();
        if (listener != null) listener.onBehaviorChanged(label);
    }

    private String accessibilityDescription() {
        StringBuilder out = new StringBuilder();
        out.append(Lang.t("小羊成长场景"));
        if (lastBehaviorLabel != null && !lastBehaviorLabel.isEmpty()) {
            out.append("，").append(lastBehaviorLabel);
        }
        if (bubbleText != null && !bubbleText.isEmpty()) {
            out.append("。").append(bubbleText);
            if (!bubbleText.endsWith("。") && !bubbleText.endsWith(".")) out.append("。");
        } else {
            out.append("。");
        }
        out.append(Lang.t("点按摸摸小羊，长按喂草"));
        return out.toString();
    }

    private void updateAccessibilityDescription() {
        setContentDescription(accessibilityDescription());
    }

    private Bitmap[] actionFrames(String action, int dir) {
        if ("hop".equals(action) || "look".equals(action)) {
            return actionFrames("idle", dir);
        }
        int stage = sheepStage <= 0 ? 1 : sheepStage;
        String key = stage + ":" + action + (dir == 1 ? ":right" : ":left");
        Bitmap[] frames = actionCache.get(key);
        if (frames != null) return frames;
        int count = FRAME_COUNTS[actionIndex(action)];
        String dirName = dir == 1 ? "right" : "left";
        frames = new Bitmap[count];
        for (int i = 0; i < count; i++) {
            frames[i] = loadBitmap(String.format("growth/stages/level_%02d/%s/%s/%02d.png",
                    stage, action, dirName, i));
        }
        actionCache.put(key, frames);
        return frames;
    }

    private Bitmap[] loadFrames(String prefix, int count) {
        Bitmap[] frames = new Bitmap[count];
        for (int i = 0; i < count; i++) {
            frames[i] = loadBitmap(String.format("%s%02d.png", prefix, i));
        }
        return frames;
    }

    private Bitmap loadBitmap(String path) {
        InputStream in = null;
        try {
            in = getContext().getAssets().open(path);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inScaled = false;
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeStream(in, null, options);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float sx = getWidth() / SCENE_W;
        float sy = getHeight() / SCENE_H;
        canvas.save();
        canvas.scale(sx, sy);
        canvas.drawRect(0, 0, SCENE_W, SCENE_H, clearPaint);
        drawBitmap(canvas, base, 0f, 0f);
        long now = SystemClock.uptimeMillis();
        drawSeasonTint(canvas, now);
        // 天气动态层：云层慢摆，雨雪使用 8 帧循环；底图本身不带雨丝/雪花。
        if (cloudFrames != null) {
            int fi = reduceMotion ? 0 : (int) (((now - weatherStart) / 180L) % cloudFrames.length);
            drawBitmap(canvas, cloudFrames[fi], 0f, 0f);
        }
        if (rainFrames != null) {
            int fi = reduceMotion ? 0 : (int) (((now - weatherStart) / 80L) % rainFrames.length);
            drawBitmap(canvas, rainFrames[fi], 0f, 0f);
        }
        if (snowFrames != null) {
            int fi = reduceMotion ? 0 : (int) (((now - weatherStart) / 110L) % snowFrames.length);
            drawBitmap(canvas, snowFrames[fi], 0f, 0f);
        }
        drawSeasonParticles(canvas, now);
        Bitmap[] frames = actionFrames(behavior, direction);
        int idx = actionIndex(behavior);
        int fi = reduceMotion ? 0 : (int) (((now - behaviorStart) / FRAME_MS[idx]) % frames.length);
        if ("eat".equals(behavior)) {
            float gx = direction == 1 ? sheepX + 70f : sheepX + 2f;
            drawBitmap(canvas, grass, gx, SHEEP_Y + 40f);
        }
        float drawY = SHEEP_Y;
        if ("hop".equals(behavior)) {
            float phase = (now - behaviorStart) / 1000f;
            drawY -= Math.abs((float) Math.sin(phase * Math.PI * 2.0)) * 6f;
        }
        drawBitmap(canvas, frames[fi], sheepX, drawY);
        if ("sleep".equals(behavior)) {
            drawBitmap(canvas, zzz, sheepX + 58f, SHEEP_Y + 4f);
        }
        drawBubble(canvas, now);
        canvas.restore();
    }

    private void drawSeasonTint(Canvas canvas, long now) {
        int s = season < 0 ? Growth.season(getContext()) : season;
        int color;
        if (s == 0) color = 0x18FFB6D0;
        else if (s == 1) color = 0x1278D8BE;
        else if (s == 2) color = 0x1CE3A051;
        else color = 0x1698CBE6;
        seasonPaint.setColor(color);
        canvas.drawRect(0f, 0f, SCENE_W, SCENE_H, seasonPaint);
    }

    private void drawSeasonParticles(Canvas canvas, long now) {
        if (Anim.level(getContext()) == Anim.OFF) return;
        int s = season < 0 ? Growth.season(getContext()) : season;
        float t = (now % 120000L) / 1000f;
        if (s == 0) {
            // Sparse pink petals drifting across the meadow.
            particlePaint.setColor(0xCCFFD2E2);
            for (int i = 0; i < 7; i++) {
                float x = (i * 47f + t * 14f) % (SCENE_W + 20f) - 10f;
                float y = 18f + (i * 31f + t * 18f) % 130f;
                canvas.drawRect(x, y, x + 3f, y + 2f, particlePaint);
            }
        } else if (s == 1) {
            particlePaint.setColor(0xCCF8EC98);
            for (int i = 0; i < 8; i++) {
                float x = (i * 41f + 16f) % (SCENE_W - 20f) + 10f;
                float y = 24f + (i * 29f + 11f) % 120f + (float) Math.sin(t * 0.8f + i) * 4f;
                canvas.drawRect(x, y, x + 2f, y + 2f, particlePaint);
            }
        } else if (s == 2) {
            for (int i = 0; i < 8; i++) {
                float x = (i * 43f + t * 19f) % (SCENE_W + 16f) - 8f;
                float y = 14f + (i * 37f + t * 15f) % 135f;
                particlePaint.setColor(i % 2 == 0 ? 0xD9E39A46 : 0xD9C96A3E);
                canvas.drawRect(x, y, x + 3f, y + 2f, particlePaint);
            }
        } else {
            particlePaint.setColor(0xC8F0FAFF);
            for (int i = 0; i < 9; i++) {
                float x = (i * 37f + t * 6f) % (SCENE_W + 12f) - 6f;
                float y = 12f + (i * 41f + t * 9f) % 145f;
                canvas.drawRect(x, y, x + 2f, y + 2f, particlePaint);
            }
        }
    }

    private void drawBubble(Canvas canvas, long now) {
        if (bubbleText.isEmpty()) return;
        if (bubbleLines == null) {
            bubbleLines = PixelBubble.wrap(bubbleText, bubbleTextPaint, BUBBLE_MAX_W);
        }
        if (bubbleLines.isEmpty()) return;
        float paddingX = 6f;
        float paddingY = 5f;
        float lineHeight = 11f;
        float maxLineWidth = 0f;
        for (String line : bubbleLines) {
            maxLineWidth = Math.max(maxLineWidth, bubbleTextPaint.measureText(line));
        }
        float bubbleW = Math.min(BUBBLE_MAX_W + paddingX * 2f,
                Math.max(66f, maxLineWidth + paddingX * 2f));
        float bubbleH = bubbleLines.size() * lineHeight + paddingY * 2f;
        float bubbleX = sheepX + 45f - bubbleW / 2f;
        bubbleX = Math.max(4f, Math.min(SCENE_W - bubbleW - 4f, bubbleX));
        float bubbleY = SHEEP_Y - bubbleH - 9f;
        bubbleY = Math.max(4f, Math.min(SCENE_H - bubbleH - 4f, bubbleY));

        PixelBubble.drawBox(canvas, bubbleX, bubbleY, bubbleW, bubbleH, 1f,
                bubbleFillPaint, bubbleBorderPaint, bubbleShadowPaint);

        // 气泡尾巴指向小羊的头，朝左/朝右时都跟随头部。
        float tailX = direction == 1 ? sheepX + 66f : sheepX + 22f;
        tailX = Math.max(bubbleX + 8f, Math.min(bubbleX + bubbleW - 8f, tailX));
        float tailTop = bubbleY + bubbleH - 1f;
        canvas.drawRect(tailX - 3f, tailTop, tailX + 3f, tailTop + 1f, bubbleBorderPaint);
        canvas.drawRect(tailX - 2f, tailTop + 1f, tailX + 2f, tailTop + 3f, bubbleBorderPaint);
        canvas.drawRect(tailX - 1f, tailTop + 1f, tailX + 1f, tailTop + 2f, bubbleFillPaint);

        int reveal = reduceMotion ? Integer.MAX_VALUE : (int) ((now - bubbleStart) / BUBBLE_CHAR_MS);
        if (reveal < 1) reveal = 1;
        PixelBubble.drawText(canvas, bubbleLines, bubbleX + paddingX,
                bubbleY + paddingY + 8.2f, lineHeight, reveal, bubbleTextPaint);
    }

    private void drawBitmap(Canvas canvas, Bitmap bmp, float x, float y) {
        if (bmp == null) return;
        dst.set(x, y, x + bmp.getWidth(), y + bmp.getHeight());
        canvas.drawBitmap(bmp, null, dst, bitmapPaint);
    }
}
