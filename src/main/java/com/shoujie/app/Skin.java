package com.shoujie.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.CompoundButton;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 皮肤、自然背景、三套主页风格与强调色。所有页面共用同一份持久化设置。
 */
public final class Skin {
    private Skin() {}

    public static final int STYLE_A = 0;
    public static final int STYLE_B = 1;
    public static final int STYLE_C = 2;
    public static final int TONE_LIGHT = 0;
    public static final int TONE_DARK = 1;

    public static final String[] BG_KEYS = {
            "qinglan", "mulin", "nuansha", "haiyan",
            "xinghe", "zhuying", "xueling", "huating"
    };
    public static final String BG_CUSTOM = "custom";
    public static final String[] BG_NAMES = {
            "清岚", "暮林", "暖沙", "海盐",
            "星河", "竹影", "雪岭", "花汀"
    };
    public static final String[] BG_NOTES = {
            "湖光 · 松绿", "深林 · 暮金", "旷野 · 陶土", "海岸 · 海蓝",
            "雪山 · 星夜", "竹林 · 青翠", "雪峰 · 霞光", "花野 · 薰紫"
    };
    public static final int[] BG_RES = {
            R.drawable.skin_qinglan, R.drawable.skin_mulin,
            R.drawable.skin_nuansha, R.drawable.skin_haiyan,
            R.drawable.skin_xinghe, R.drawable.skin_zhuying,
            R.drawable.skin_xueling, R.drawable.skin_huating
    };
    public static final String[] STYLE_TITLES = {"A · 圆盘", "B · 进度", "C · 三键"};
    public static final String[] STYLE_DESCS = {"圆盘模式 · 居中胶囊", "线性进度 · 卡片计时", "暖色晨光 · 三键模式"};
    public static final int[] STYLE_DEFAULT_BG = {0, 1, 2};
    public static final int[] STYLE_DEFAULT_ACCENT = {0, 1, 2};

    public static final String[] ACCENT_NAMES = {"松绿", "暮金", "陶土", "海蓝", "藕紫", "墨黑"};
    public static final int[] ACCENT_COLORS = {
            0xFF2E6E5C, 0xFFC1A063, 0xFFB86D4D,
            0xFF3C7C8B, 0xFF866C82, 0xFF2B2B2B
    };

    private static final String PREF = "shoujie";
    private static final String K_STYLE = "skin_style";
    private static final String K_BG = "skin_bg";
    private static final String K_ACCENT = "skin_accent";
    private static final String K_AUTO = "skin_auto_tone";
    private static final String K_LOCK_SYNC = "skin_lock_sync";
    private static final String K_DARK_MODE = "dark_mode";
    private static final String CUSTOM_FILE = "skin_custom_bg";
    public static final int DARK_LIGHT = 0;
    public static final int DARK_DARK = 1;
    public static final int DARK_SYSTEM = 2;
    private static int THEME_GENERATION = 0;
    private static final int CACHE_LIMIT = 64 * 1024 * 1024;
    private static final android.util.LruCache<String, Bitmap> CACHE =
            new android.util.LruCache<String, Bitmap>(CACHE_LIMIT) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };

    public static final class Palette {
        public int tone;
        public int ink;
        public int soft;
        public int muted;
        public int faint;
        public int accent;
        public int accentText;
        public int accentDark;
        public int accentSoft;
        public int onAccent;
        public int glassFill;
        public int glassBorder;
        public int cardFill;
        public int cardBorder;
        public int navFill;
        public int navBorder;
        public int navMuted;
        public int navActive;
        public int topButtonFill;
        public int topButtonBorder;
        public int centerBg;
        public int centerIcon;
        public int centerRing;
        public int warnBg;
        public int warnText;
        public int buttonStart;
        public int buttonEnd;
        public int chipFill;
        public int chipText;
        public int hairline;
        public boolean dark;
    }

    public static final class Quote {
        public final String text;
        public final String source;
        public Quote(String text, String source) {
            this.text = text;
            this.source = source;
        }
    }

    private static final Quote[] QUOTES = {
            new Quote("先完成，再完美。", "行动"),
            new Quote("慢慢来，比较快。", "日常"),
            new Quote("日拱一卒，功不唐捐。", "胡适"),
            new Quote("行远自迩，笃行不怠。", "《礼记》"),
            new Quote("志之所趋，无远弗届。", "《格言联璧》"),
            new Quote("不驰于空想，不骛于虚声。", "李大钊"),
            new Quote("把今天过好，就是最好的答案。", "守界"),
            new Quote("一次只做一件事。", "守界"),
            new Quote("别等有状态，先开始。", "守界"),
            new Quote("专注当下，时间会给你答案。", "守界"),
            new Quote("今天的一小步，也是前进。", "守界"),
            new Quote("每一个完成，都值得被看见。", "守界"),
            new Quote("坚持不是用力，是每天回来。", "守界"),
            new Quote("做一点，比想很多更有用。", "守界"),
            new Quote("把注意力放在行动上。", "守界"),
            new Quote("你不需要很厉害才能开始，但需要开始才会很厉害。", "守界"),
            new Quote("天行健，君子以自强不息。", "《周易》"),
            new Quote("路漫漫其修远兮，吾将上下而求索。", "屈原《离骚》"),
            new Quote("长风破浪会有时，直挂云帆济沧海。", "李白《行路难》"),
            new Quote("千磨万击还坚劲，任尔东西南北风。", "郑燮《竹石》"),
            new Quote("山重水复疑无路，柳暗花明又一村。", "陆游《游山西村》"),
            new Quote("不积跬步，无以至千里。", "荀子《劝学》"),
            new Quote("锲而不舍，金石可镂。", "荀子《劝学》"),
            new Quote("博观而约取，厚积而薄发。", "苏轼《稼说送张琥》"),
            new Quote("少年易老学难成，一寸光阴不可轻。", "朱熹《偶成》"),
            new Quote("及时当勉励，岁月不待人。", "陶渊明《杂诗》"),
            new Quote("莫等闲，白了少年头，空悲切。", "岳飞《满江红》"),
            new Quote("有志者事竟成。", "《后汉书》"),
            new Quote("行百里者半九十。", "《战国策》"),
            new Quote("宝剑锋从磨砺出，梅花香自苦寒来。", "《警世贤文》"),
            new Quote("读书破万卷，下笔如有神。", "杜甫"),
            new Quote("纸上得来终觉浅，绝知此事要躬行。", "陆游《冬夜读书示子聿》"),
            new Quote("问渠那得清如许？为有源头活水来。", "朱熹《观书有感》"),
            new Quote("欲穷千里目，更上一层楼。", "王之涣《登鹳雀楼》"),
            new Quote("会当凌绝顶，一览众山小。", "杜甫《望岳》"),
            new Quote("士不可以不弘毅，任重而道远。", "《论语》"),
            new Quote("稳住节奏，把今天做完。", "守界"),
            new Quote("允许自己慢一点，但不要停下来。", "守界"),
            new Quote("把大目标拆成今天能做的一小步。", "守界"),
            new Quote("安静地努力，让结果说话。", "守界"),
            new Quote("你只管耕耘，时间自有答案。", "守界"),
            new Quote("认真生活，也认真完成。", "守界"),
            new Quote("心不慌，手不停。", "守界"),
            new Quote("今天的一点点，会变成明天的一大步。", "守界"),
            new Quote("先走一步，再看下一步。", "守界"),
            new Quote("不被情绪拖走，回到当下。", "守界"),
            new Quote("少壮不努力，老大徒伤悲。", "《长歌行》"),
            new Quote("天生我材必有用，千金散尽还复来。", "李白《将进酒》"),
            new Quote("仰天大笑出门去，我辈岂是蓬蒿人。", "李白《南陵别儿童入京》"),
            new Quote("不畏浮云遮望眼，自缘身在最高层。", "王安石《登飞来峰》"),
            new Quote("沉舟侧畔千帆过，病树前头万木春。", "刘禹锡《酬乐天扬州初逢席上见赠》"),
            new Quote("千里之行，始于足下。", "老子《道德经》"),
            new Quote("合抱之木，生于毫末；九层之台，起于累土。", "老子《道德经》"),
            new Quote("胜人者有力，自胜者强。", "老子《道德经》"),
            new Quote("知人者智，自知者明。", "老子《道德经》"),
            new Quote("博学之，审问之，慎思之，明辨之，笃行之。", "《礼记·中庸》"),
            new Quote("人一能之，己百之；人十能之，己千之。", "《礼记·中庸》"),
            new Quote("凡事预则立，不预则废。", "《礼记·中庸》"),
            new Quote("苟日新，日日新，又日新。", "《礼记·大学》"),
            new Quote("见贤思齐焉，见不贤而内自省也。", "《论语》"),
            new Quote("学而时习之，不亦说乎？", "《论语》"),
            new Quote("敏而好学，不耻下问。", "《论语》"),
            new Quote("三人行，必有我师焉。", "《论语》"),
            new Quote("温故而知新，可以为师矣。", "《论语》"),
            new Quote("工欲善其事，必先利其器。", "《论语》"),
            new Quote("知之者不如好之者，好之者不如乐之者。", "《论语》"),
            new Quote("学而不厌，诲人不倦。", "《论语》"),
            new Quote("发愤忘食，乐以忘忧。", "《论语》"),
            new Quote("不患人之不己知，患不知人也。", "《论语》"),
            new Quote("非淡泊无以明志，非宁静无以致远。", "诸葛亮《诫子书》"),
            new Quote("静以修身，俭以养德。", "诸葛亮《诫子书》"),
            new Quote("勿以恶小而为之，勿以善小而不为。", "刘备"),
            new Quote("业精于勤，荒于嬉；行成于思，毁于随。", "韩愈《进学解》"),
            new Quote("学如逆水行舟，不进则退。", "《增广贤文》"),
            new Quote("书山有路勤为径，学海无涯苦作舟。", "古训"),
            new Quote("只要功夫深，铁杵磨成针。", "民间谚语"),
            new Quote("世上无难事，只怕有心人。", "民间谚语"),
            new Quote("船到桥头自然直。", "民间谚语"),
            new Quote("车到山前必有路。", "民间谚语"),
            new Quote("不到长城非好汉。", "毛泽东《清平乐·六盘山》"),
            new Quote("世上无难事，只要肯登攀。", "毛泽东《水调歌头·重上井冈山》"),
            new Quote("雄关漫道真如铁，而今迈步从头越。", "毛泽东《忆秦娥·娄山关》"),
            new Quote("虚心使人进步，骄傲使人落后。", "毛泽东"),
            new Quote("星星之火，可以燎原。", "毛泽东"),
            new Quote("自己动手，丰衣足食。", "毛泽东"),
            new Quote("一万年太久，只争朝夕。", "毛泽东《满江红·和郭沫若同志》"),
            new Quote("数风流人物，还看今朝。", "毛泽东《沁园春·雪》"),
            new Quote("少年辛苦终身事，莫向光阴惰寸功。", "杜荀鹤《题弟侄书堂》"),
            new Quote("盛年不重来，一日难再晨。", "陶渊明《杂诗》"),
            new Quote("操千曲而后晓声，观千剑而后识器。", "刘勰《文心雕龙》"),
            new Quote("临渊羡鱼，不如退而结网。", "《汉书》"),
            new Quote("靡不有初，鲜克有终。", "《诗经》"),
            new Quote("慎终如始，则无败事。", "老子《道德经》"),
            new Quote("千淘万漉虽辛苦，吹尽狂沙始到金。", "刘禹锡《浪淘沙》"),
            new Quote("耳闻之不如目见之，目见之不如足践之。", "刘向《说苑》"),
            new Quote("山不让尘，川不辞盈。", "张华《励志诗》"),
            new Quote("读书之法，在循序而渐进，熟读而精思。", "朱熹"),
            new Quote("旧书不厌百回读，熟读深思子自知。", "苏轼"),
            new Quote("立身以立学为先，立学以读书为本。", "欧阳修"),
            new Quote("黑发不知勤学早，白首方悔读书迟。", "颜真卿《劝学》"),
            new Quote("三更灯火五更鸡，正是男儿读书时。", "颜真卿《劝学》"),
            new Quote("古人学问无遗力，少壮工夫老始成。", "陆游《冬夜读书示子聿》"),
            new Quote("精诚所至，金石为开。", "《后汉书》"),
            new Quote("有志不在年高，无志空长百岁。", "民间谚语"),
            new Quote("人往高处走，水往低处流。", "民间谚语"),
            new Quote("看似寻常最奇崛，成如容易却艰辛。", "王安石《题张司业诗》"),
            new Quote("先做最重要的一件事。", "守界"),
            new Quote("把能做的做完，把不能做的放下。", "守界"),
            new Quote("今天不追求完美，只追求开始。", "守界"),
            new Quote("专注不是硬撑，是一次次回到当下。", "守界"),
            new Quote("慢一点没关系，别停就好。", "守界"),
            new Quote("你走的每一步，都算数。", "守界"),
            new Quote("别让明天的焦虑，偷走今天的专注。", "守界"),
            new Quote("给重要的事留出不被打扰的时间。", "守界"),
            new Quote("把手机放远一点，把目标放近一点。", "守界"),
            new Quote("完成一件小事，再完成下一件。", "守界"),
            new Quote("累的时候歇一会，但别关掉心里的火。", "守界"),
            new Quote("你现在的努力，是未来的底气。", "守界"),
            new Quote("把日子过成自己喜欢的样子。", "守界"),
            new Quote("认真专注的人，时间不会辜负。", "守界"),
            new Quote("不必和别人比，只需比昨天多走一步。", "守界"),
            new Quote("慢慢积累，时间会给你惊喜。", "守界"),
            new Quote("今天的专注，是明天的答案。", "守界"),
            new Quote("心定下来，事情就顺了。", "守界"),
            new Quote("想要的结果，藏在每一个当下。", "守界"),
            new Quote("行动是治愈焦虑的良药。", "守界"),
            new Quote("先做五分钟，再坚持五分钟。", "守界"),
            new Quote("别想太多，先动手。", "守界"),
            new Quote("每一段专注，都是在为未来铺路。", "守界"),
            new Quote("要相信，你比想象中更有力量。", "守界"),
            new Quote("把期待放在行动上。", "守界"),
            new Quote("清晨有光，今日可期。", "守界"),
            new Quote("夜深了也没关系，今天做完一件就好。", "守界"),
            new Quote("允许自己休息，但不要放弃。", "守界"),
            new Quote("先照顾好自己的节奏，再追赶目标。", "守界"),
            new Quote("你不需要每次都满分，完成就很好。", "守界"),
            new Quote("认真走好眼前这一步。", "守界"),
            new Quote("不慌不忙，自有答案。", "守界"),
            new Quote("你今天的坚持，会替明天铺路。", "守界"),
            new Quote("把心放稳，把事做完。", "守界"),
            new Quote("去做，去试，去成为。", "守界"),
            new Quote("Well begun is half done.", "English Proverb"),
            new Quote("The secret of getting ahead is getting started.", "Mark Twain (attributed)"),
            new Quote("It always seems impossible until it is done.", "Nelson Mandela (attributed)"),
            new Quote("The journey of a thousand miles begins with a single step.", "Lao Tzu (translation)"),
            new Quote("Fall seven times, stand up eight.", "Japanese Proverb"),
            new Quote("Do what you can, with what you have, where you are.", "Theodore Roosevelt"),
            new Quote("Start where you are. Use what you have. Do what you can.", "Arthur Ashe"),
            new Quote("Little by little, one travels far.", "Spanish Proverb"),
            new Quote("A little progress each day adds up to big results.", "Unknown"),
            new Quote("Done is better than perfect.", "Common Saying"),
            new Quote("The best way to predict the future is to create it.", "Peter Drucker (attributed)"),
            new Quote("Action is the foundational key to all success.", "Pablo Picasso (attributed)"),
            new Quote("What you do today can improve all your tomorrows.", "Ralph Marston"),
            new Quote("Discipline is choosing between what you want now and what you want most.", "Attributed"),
            new Quote("You do not have to be great to start, but you have to start to be great.", "Zig Ziglar"),
            new Quote("Small steps every day.", "Unknown"),
            new Quote("Stay patient and trust your journey.", "Unknown"),
            new Quote("Progress, not perfection.", "Common Saying"),
            new Quote("Focus on the step in front of you, not the whole staircase.", "Common Saying"),
            new Quote("Your future is created by what you do today, not tomorrow.", "Robert Kiyosaki (attributed)"),
            new Quote("Energy and persistence conquer all things.", "Benjamin Franklin"),
            new Quote("The only way to do great work is to love what you do.", "Steve Jobs"),
            new Quote("Success is the sum of small efforts, repeated day in and day out.", "Robert Collier"),
            new Quote("Do not watch the clock; do what it does. Keep going.", "Sam Levenson"),
            new Quote("It does not matter how slowly you go as long as you do not stop.", "Attributed"),
            new Quote("The secret of your future is hidden in your daily routine.", "Attributed"),
            new Quote("You are never too old to set another goal or to dream a new dream.", "Attributed"),
            new Quote("The expert in anything was once a beginner.", "Attributed"),
            new Quote("Believe you can and you are halfway there.", "Theodore Roosevelt"),
            new Quote("It is not whether you get knocked down, it is whether you get up.", "Vince Lombardi"),
            new Quote("The pain you feel today will be the strength you feel tomorrow.", "Unknown"),
            new Quote("A year from now you may wish you had started today.", "Karen Lamb"),
            new Quote("Do not count the days, make the days count.", "Muhammad Ali"),
            new Quote("You miss one hundred percent of the shots you do not take.", "Wayne Gretzky"),
            new Quote("The difference between ordinary and extraordinary is that little extra.", "Jimmy Johnson"),
            new Quote("Great things are done by a series of small things brought together.", "Vincent van Gogh"),
            new Quote("What we think, we become.", "Buddha (attributed)"),
            new Quote("We are what we repeatedly do. Excellence, then, is not an act, but a habit.", "Will Durant"),
            new Quote("Quality is not an act, it is a habit.", "Aristotle (attributed)"),
            new Quote("The obstacle is the way.", "Marcus Aurelius"),
            new Quote("Waste no more time arguing about what a good man should be. Be one.", "Marcus Aurelius"),
            new Quote("First say to yourself what you would be; and then do what you have to do.", "Epictetus"),
            new Quote("No great thing is created suddenly.", "Epictetus"),
            new Quote("We suffer more often in imagination than in reality.", "Seneca"),
            new Quote("Luck is what happens when preparation meets opportunity.", "Seneca (attributed)"),
            new Quote("It is not that we have a short time to live, but that we waste a lot of it.", "Seneca"),
            new Quote("While we wait for life, life passes.", "Seneca"),
            new Quote("Nothing great was ever achieved without enthusiasm.", "Ralph Waldo Emerson"),
            new Quote("The only person you are destined to become is the person you decide to be.", "Ralph Waldo Emerson"),
            new Quote("Go confidently in the direction of your dreams. Live the life you have imagined.", "Henry David Thoreau"),
            new Quote("It is not enough to be busy; so are the ants. The question is: what are we busy about?", "Henry David Thoreau"),
            new Quote("The price of anything is the amount of life you exchange for it.", "Henry David Thoreau"),
            new Quote("You must do the thing you think you cannot do.", "Eleanor Roosevelt"),
            new Quote("No one can make you feel inferior without your consent.", "Eleanor Roosevelt"),
            new Quote("The future belongs to those who believe in the beauty of their dreams.", "Eleanor Roosevelt"),
            new Quote("The darkest hour is just before the dawn.", "Proverb"),
            new Quote("Where there is a will, there is a way.", "Proverb"),
            new Quote("Practice makes perfect.", "Proverb"),
            new Quote("Rome was not built in a day.", "Proverb"),
            new Quote("Never put off till tomorrow what you can do today.", "Proverb"),
            new Quote("The early bird catches the worm.", "Proverb"),
            new Quote("Slow and steady wins the race.", "Aesop"),
            new Quote("One day at a time.", "Common Saying"),
            new Quote("Just keep going.", "Unknown"),
            new Quote("Keep showing up.", "Unknown"),
            new Quote("One step at a time.", "Unknown"),
            new Quote("Trust the process.", "Unknown"),
            new Quote("Stick to the plan.", "Unknown"),
            new Quote("Show up for yourself.", "Unknown"),
            new Quote("Start small. Stay consistent.", "Unknown"),
            new Quote("Consistency beats intensity.", "Unknown"),
            new Quote("One page at a time.", "Unknown"),
            new Quote("Make it happen.", "Unknown"),
            new Quote("Do the hard thing first.", "Unknown")
    };

    private static final java.util.Random QUOTE_RANDOM = new java.util.Random();
    private static int[] quoteBag;
    private static int quoteBagPos;
    private static int lastQuoteIndex = -1;

    /** 每次展示都随机取一条；用洗牌袋避免同一条连续重复。 */
    public static synchronized Quote randomQuote() {
        int n = QUOTES.length;
        if (n == 0) return new Quote(Lang.t("先完成，再完美。"), Lang.t("行动"));
        if (quoteBag == null || quoteBagPos >= quoteBag.length) {
            quoteBag = new int[n];
            for (int i = 0; i < n; i++) quoteBag[i] = i;
            for (int i = n - 1; i > 0; i--) {
                int j = QUOTE_RANDOM.nextInt(i + 1);
                int t = quoteBag[i];
                quoteBag[i] = quoteBag[j];
                quoteBag[j] = t;
            }
            if (n > 1 && quoteBag[0] == lastQuoteIndex) {
                int j = 1 + QUOTE_RANDOM.nextInt(n - 1);
                int t = quoteBag[0];
                quoteBag[0] = quoteBag[j];
                quoteBag[j] = t;
            }
            quoteBagPos = 0;
        }
        int idx = quoteBag[quoteBagPos++];
        lastQuoteIndex = idx;
        Quote q = QUOTES[idx];
        return new Quote(Lang.t(q.text), Lang.t(q.source));
    }

    /** 兼容旧调用：现在每次随机选一条，不再按日期固定。 */
    public static Quote dailyQuote(Context context) {
        return randomQuote();
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static int getStyle(Context c) {
        int v = prefs(c).getInt(K_STYLE, STYLE_A);
        if (v < 0 || v > 2) v = STYLE_A;
        return v;
    }

    public static void setStyle(Context c, int style) {
        prefs(c).edit().putInt(K_STYLE, clampStyle(style)).apply();
    }

    public static void applyPreset(Context c, int style) {
        style = clampStyle(style);
        prefs(c).edit().putInt(K_STYLE, style).apply();
    }

    public static String getBgKey(Context c) {
        String key = prefs(c).getString(K_BG, BG_KEYS[0]);
        if (BG_CUSTOM.equals(key)) {
            return customFile(c).exists() ? key : BG_KEYS[0];
        }
        for (String b : BG_KEYS) if (b.equals(key)) return key;
        if (Festival.isFestivalKey(key)) {
            String theme = Festival.themeOfKey(key);
            if (Festival.isKnownTheme(theme)) return Festival.effectiveKey(c, theme);
        }
        return BG_KEYS[0];
    }

    /** Base background, unless an automatic festival skin is active today. */
    public static String effectiveBgKey(Context c) {
        String theme = Festival.activeTheme(c);
        return theme == null ? getBgKey(c) : Festival.effectiveKey(c, theme);
    }

    public static boolean isCustomBackground(Context c) {
        return BG_CUSTOM.equals(getBgKey(c)) && customFile(c).exists();
    }

    public static void setBgKey(Context c, String key) {
        if (Festival.isFestivalKey(key)) {
            String theme = Festival.themeOfKey(key);
            key = Festival.isKnownTheme(theme) ? Festival.effectiveKey(c, theme) : BG_KEYS[0];
        } else {
            if (BG_CUSTOM.equals(key) && !customFile(c).exists()) key = BG_KEYS[0];
            boolean ok = BG_CUSTOM.equals(key);
            for (String b : BG_KEYS) if (b.equals(key)) ok = true;
            if (!ok) key = BG_KEYS[0];
        }
        prefs(c).edit().putString(K_BG, key).apply();
        Festival.markManualBackground(c);
        WidgetSupport.updateAll(c);
    }

    public static int getAccentIndex(Context c) {
        int v = prefs(c).getInt(K_ACCENT, 0);
        if (v < 0 || v >= ACCENT_COLORS.length) v = 0;
        return v;
    }

    public static int getAccentColor(Context c) {
        return ACCENT_COLORS[getAccentIndex(c)];
    }

    public static void setAccentIndex(Context c, int index) {
        if (index < 0 || index >= ACCENT_COLORS.length) index = 0;
        prefs(c).edit().putInt(K_ACCENT, index).apply();
        ShortcutSync.sync(c);
    }

    // ------------------------------------------------------------------ app-wide dark mode

    public static int getDarkMode(Context c) {
        int v = prefs(c).getInt(K_DARK_MODE, DARK_SYSTEM);
        if (v < DARK_LIGHT || v > DARK_SYSTEM) v = DARK_SYSTEM;
        return v;
    }

    public static void setDarkMode(Context c, int mode) {
        if (mode < DARK_LIGHT || mode > DARK_SYSTEM) mode = DARK_SYSTEM;
        if (getDarkMode(c) == mode) return;
        prefs(c).edit().putInt(K_DARK_MODE, mode).apply();
        THEME_GENERATION++;
        WidgetSupport.updateAll(c);
    }

    public static int themeGeneration() {
        return THEME_GENERATION;
    }

    public static boolean isDarkMode(Context c) {
        int mode = getDarkMode(c);
        if (mode == DARK_DARK) return true;
        if (mode == DARK_LIGHT) return false;
        int ui = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int currentTone(Context c) {
        return isDarkMode(c) ? TONE_DARK : TONE_LIGHT;
    }

    /** Fluid/ink reveals use a deep ink in light mode and an inverse light ink in dark mode. */
    public static int fluidInkColor(Context c) {
        return isDarkMode(c) ? 0xFFF3F1E7 : 0xFF13231E;
    }

    public static String darkModeLabel(Context c) {
        int mode = getDarkMode(c);
        if (mode == DARK_LIGHT) return Lang.t("浅色");
        if (mode == DARK_DARK) return Lang.t("深色");
        return Lang.t("跟随系统");
    }

    /** 在 Activity 的 attachBaseContext 中调用，把应用内深浅选择映射到 night 资源。 */
    public static Context wrapNightContext(Context base) {
        if (base == null) return null;
        boolean dark = isDarkMode(base);
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        int ui = cfg.uiMode & ~Configuration.UI_MODE_NIGHT_MASK;
        cfg.uiMode = ui | (dark ? Configuration.UI_MODE_NIGHT_YES
                : Configuration.UI_MODE_NIGHT_NO);
        return base.createConfigurationContext(cfg);
    }

    public static boolean isAutoTone(Context c) {
        return prefs(c).getBoolean(K_AUTO, true);
    }

    public static void setAutoTone(Context c, boolean on) {
        prefs(c).edit().putBoolean(K_AUTO, on).apply();
    }

    public static boolean isLockSync(Context c) {
        return prefs(c).getBoolean(K_LOCK_SYNC, true);
    }

    public static void setLockSync(Context c, boolean on) {
        prefs(c).edit().putBoolean(K_LOCK_SYNC, on).apply();
    }

    public static void reset(Context c) {
        prefs(c).edit()
                .putInt(K_STYLE, STYLE_A)
                .putString(K_BG, BG_KEYS[0])
                .putInt(K_ACCENT, 0)
                .putBoolean(K_AUTO, true)
                .putBoolean(K_LOCK_SYNC, true)
                .putBoolean("festival_auto", true)
                .putString("festival_manual_bg_date", "")
                .apply();
        WidgetSupport.updateAll(c);
        ShortcutSync.sync(c);
    }

    public static File customFile(Context c) {
        return new File(c.getFilesDir(), CUSTOM_FILE);
    }

    public static boolean importCustomBackground(Context c, Uri uri) {
        if (uri == null) return false;
        File temp = new File(c.getFilesDir(), CUSTOM_FILE + ".tmp");
        File out = customFile(c);
        try (InputStream in = c.getContentResolver().openInputStream(uri);
             FileOutputStream os = new FileOutputStream(temp)) {
            if (in == null) return false;
            byte[] buf = new byte[64 * 1024];
            int n;
            long total = 0;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
                total += n;
                if (total > 48L * 1024L * 1024L) {
                    os.close();
                    temp.delete();
                    return false;
                }
            }
            os.getFD().sync();
        } catch (Exception e) {
            temp.delete();
            return false;
        }
        if (!temp.renameTo(out)) {
            temp.delete();
            return false;
        }
        try {
            Bitmap check = BitmapFactory.decodeFile(out.getAbsolutePath());
            if (check == null) {
                out.delete();
                return false;
            }
            check.recycle();
        } catch (Exception e) {
            out.delete();
            return false;
        }
        CACHE.evictAll();
        setBgKey(c, BG_CUSTOM);
        return true;
    }

    private static int clampStyle(int style) {
        return style < 0 || style > 2 ? STYLE_A : style;
    }

    public static int homeTone(Context c) {
        return isDarkMode(c) ? TONE_DARK : TONE_LIGHT;
    }

    public static int toneForStyle(int style) {
        return style == STYLE_B ? TONE_DARK : TONE_LIGHT;
    }

    public static float luminanceOfBackground(Context c) {
        String key = getBgKey(c);
        String cacheKey = "lum|" + key + "|" + fileStamp(c);
        Bitmap cached = CACHE.get(cacheKey);
        if (cached != null) {
            return (cached.getPixel(0, 0) & 0xFF) / 255f;
        }
        Bitmap bmp = loadBackgroundBitmap(c, key, 64);
        if (bmp == null) return 0.5f;
        float sum = 0f;
        int count = 0;
        for (int y = 0; y < bmp.getHeight(); y += Math.max(1, bmp.getHeight() / 12)) {
            for (int x = 0; x < bmp.getWidth(); x += Math.max(1, bmp.getWidth() / 12)) {
                int p = bmp.getPixel(x, y);
                sum += (0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)) / 255f;
                count++;
            }
        }
        float lum = count == 0 ? 0.5f : sum / count;
        Bitmap store = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        store.setPixel(0, 0, Color.argb(255, Math.round(lum * 255), Math.round(lum * 255), Math.round(lum * 255)));
        CACHE.put(cacheKey, store);
        return lum;
    }

    private static String fileStamp(Context c) {
        File f = customFile(c);
        return f.exists() ? String.valueOf(f.lastModified()) + ":" + f.length() : "none";
    }

    // ------------------------------------------------------------------ palette

    public static Palette palette(Context c, int tone) {
        int accent = getAccentColor(c);
        Palette p = new Palette();
        p.tone = tone;
        p.dark = tone == TONE_DARK;
        p.accent = accent;
        p.onAccent = onAccentColor(accent);
        if (p.dark) {
            p.ink = 0xFFF3F1E7;
            p.soft = 0xFFD7D5CB;
            p.muted = 0xFFAEB8B1;
            p.faint = 0x88D7D5CB;
            p.accentText = accentTextDark(accent);
            p.accentDark = accentDarkDark(accent);
            p.accentSoft = withAlpha(mixColor(Color.BLACK, accent, 0.25f), 0xCC);
            p.glassFill = 0x940C1815;
            p.glassBorder = 0x33FFFFFF;
            p.cardFill = 0xB8101D19;
            p.cardBorder = 0x33FFFFFF;
            p.navFill = 0xD70C1714;
            p.navBorder = 0x33FFFFFF;
            p.navMuted = 0xB8CFD4CE;
            p.navActive = p.accentText;
            p.topButtonFill = 0x9C0D1916;
            p.topButtonBorder = 0x40FFFFFF;
            p.centerBg = darkenColor(accent, 0.50f);
            p.centerIcon = 0xFFFFFFFF;
            p.centerRing = withAlpha(accent, 0xCC);
            p.warnBg = 0xB3372B1D;
            p.warnText = 0xFFF0D3A0;
            p.buttonStart = mixColor(accent, Color.WHITE, 0.08f);
            p.buttonEnd = mixColor(accent, Color.BLACK, 0.16f);
            p.chipFill = 0x55000000;
            p.chipText = 0xFFE6E4D9;
            p.hairline = 0x33FFFFFF;
        } else {
            p.ink = 0xFF1E2926;
            p.soft = 0xFF5C6B66;
            p.muted = 0xFF7E8D87;
            p.faint = 0x667E8D87;
            p.accentText = accentTextLight(accent);
            p.accentDark = accentDarkLight(accent);
            p.accentSoft = withAlpha(mixColor(Color.WHITE, accent, 0.14f), 0xCC);
            p.glassFill = 0x66FFFFFF;
            p.glassBorder = 0xB0FFFFFF;
            p.cardFill = 0xCCFFFFFF;
            p.cardBorder = 0x99FFFFFF;
            p.navFill = 0xCCFFFFFF;
            p.navBorder = 0xDCFFFFFF;
            p.navMuted = 0xA6808F89;
            p.navActive = p.accentText;
            p.topButtonFill = 0xCCFFFFFF;
            p.topButtonBorder = 0xE6FFFFFF;
            p.centerBg = darkenColor(accent, 0.28f);
            p.centerIcon = 0xFFFFFFFF;
            p.centerRing = 0x70FFFFFF;
            p.warnBg = 0xD0FBF1E6;
            p.warnText = 0xFF9A5B1F;
            p.buttonStart = mixColor(accent, Color.WHITE, 0.10f);
            p.buttonEnd = mixColor(accent, Color.BLACK, 0.20f);
            p.chipFill = 0x80FFFFFF;
            p.chipText = 0xFF5C6B66;
            p.hairline = 0x1A1E2926;
        }
        return p;
    }

    public static int accentTextLight(int accent) {
        return luminance(accent) > 0.52f ? mixColor(accent, Color.BLACK, 0.34f) : accent;
    }

    public static int accentDarkLight(int accent) {
        return mixColor(accent, Color.BLACK, 0.22f);
    }

    public static int accentTextDark(int accent) {
        return luminance(accent) < 0.42f ? mixColor(accent, Color.WHITE, 0.46f) : accent;
    }

    public static int accentDarkDark(int accent) {
        return luminance(accent) < 0.42f ? mixColor(accent, Color.WHITE, 0.30f) : accent;
    }

    public static int onAccentColor(int accent) {
        return luminance(accent) > 0.56f ? 0xFF1F1A10 : Color.WHITE;
    }

    private static float luminance(int color) {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f;
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public static int mixColor(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        return Color.argb(255,
                Math.round(Color.red(a) * (1f - t) + Color.red(b) * t),
                Math.round(Color.green(a) * (1f - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1f - t) + Color.blue(b) * t));
    }

    public static int darkenColor(int color, float amount) {
        return mixColor(color, Color.BLACK, amount);
    }

    public static int lightenColor(int color, float amount) {
        return mixColor(color, Color.WHITE, amount);
    }

    // ------------------------------------------------------------------ backgrounds

    public static Drawable homeWindowDrawable(Context c) {
        int tone = homeTone(c);
        int style = getStyle(c);
        int[] s = homeScrim(style, tone);
        return makeWindowDrawable(c, effectiveBgKey(c), s[0], s[1]);
    }

    public static Drawable secondaryWindowDrawable(Context c) {
        if (isDarkMode(c)) {
            return makeWindowDrawable(c, effectiveBgKey(c), 0xCC000000, 0xE6000000);
        }
        return makeWindowDrawable(c, effectiveBgKey(c), 0xCDFFFFFF, 0xE0FFFFFF);
    }

    public static Drawable lockWindowDrawable(Context c) {
        if (!isLockSync(c)) {
            return makeWindowDrawableFromResource(c, R.drawable.bg_lock, 0x90000000, 0xD0000000);
        }
        return makeWindowDrawable(c, effectiveBgKey(c), 0x90000000, 0xD0000000);
    }

    public static int[] homeScrim(int style, int tone) {
        if (tone == TONE_DARK) return new int[]{0x8A000000, 0xC8000000};
        if (style == STYLE_C) return new int[]{0x86FFF3E2, 0xBFFFF3E2};
        return new int[]{0x80FFFFFF, 0xB8FFFFFF};
    }

    public static Drawable makeWindowDrawable(Context c, String key, int topArgb, int bottomArgb) {
        Bitmap bmp = loadBackgroundBitmap(c, key, 1080);
        if (bmp == null) {
            return makeWindowDrawableFromResource(c, R.drawable.bg_app, topArgb, bottomArgb);
        }
        GradientDrawable scrim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topArgb, bottomArgb});
        return new LayerDrawable(new Drawable[]{new CropDrawable(bmp), scrim});
    }

    public static Drawable makeWindowDrawableFromResource(Context c, int resId, int topArgb, int bottomArgb) {
        Bitmap bmp = BitmapFactory.decodeResource(c.getResources(), resId);
        return new LayerDrawable(new Drawable[]{
                new CropDrawable(bmp),
                new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{topArgb, bottomArgb})
        });
    }

    public static Bitmap loadBackgroundBitmap(Context c, String key, int targetWidth) {
        String cacheKey = "bg|" + key + "|" + fileStamp(c) + "|" + targetWidth;
        Bitmap hit = CACHE.get(cacheKey);
        if (hit != null) return hit;
        Bitmap result = null;
        try {
            int festivalRes = Festival.isFestivalKey(key) ? Festival.backgroundRes(key) : 0;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            if (BG_CUSTOM.equals(key)) {
                BitmapFactory.decodeFile(customFile(c).getAbsolutePath(), bounds);
            } else if (festivalRes != 0) {
                BitmapFactory.decodeResource(c.getResources(), festivalRes, bounds);
            } else {
                int res = BG_RES[indexOfBg(key)];
                BitmapFactory.decodeResource(c.getResources(), res, bounds);
            }
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            if (BG_CUSTOM.equals(key)) {
                result = BitmapFactory.decodeFile(customFile(c).getAbsolutePath(), opts);
            } else if (festivalRes != 0) {
                result = BitmapFactory.decodeResource(c.getResources(), festivalRes, opts);
            } else {
                result = BitmapFactory.decodeResource(c.getResources(), BG_RES[indexOfBg(key)], opts);
            }
        } catch (Exception ignored) {
        }
        if (result == null) return null;
        CACHE.put(cacheKey, result);
        return result;
    }

    public static Drawable thumbnailDrawable(Context c, String key) {
        Bitmap bmp = loadBackgroundBitmap(c, key, 360);
        return bmp == null ? null : new CropDrawable(bmp);
    }

    public static int indexOfBg(String key) {
        for (int i = 0; i < BG_KEYS.length; i++) if (BG_KEYS[i].equals(key)) return i;
        return 0;
    }

    public static String bgTitle(Context c) {
        String key = effectiveBgKey(c);
        if (Festival.isFestivalKey(key)) return Festival.titleForKey(c, key);
        if (BG_CUSTOM.equals(key)) return Lang.t("我的图片");
        return Lang.t(BG_NAMES[indexOfBg(key)]);
    }

    public static String styleTitle(Context c) {
        return Lang.t(STYLE_TITLES[getStyle(c)]);
    }

    // ------------------------------------------------------------------ window / system bars / accent recolor

    public static void applyHomeWindow(Activity a) {
        int tone = homeTone(a);
        a.getWindow().setBackgroundDrawable(homeWindowDrawable(a));
        applySystemBars(a, tone == TONE_LIGHT);
    }

    public static void applySecondaryWindow(Activity a) {
        a.getWindow().setBackgroundDrawable(secondaryWindowDrawable(a));
        applySystemBars(a, !isDarkMode(a));
    }

    public static void applySecondaryWindowNoBars(Activity a) {
        a.getWindow().setBackgroundDrawable(secondaryWindowDrawable(a));
    }

    public static void applyActivitySkin(Activity a) {
        if (a instanceof MainActivity) return;
        if (a instanceof SkinActivity) {
            applySecondaryWindow(a);
            return;
        }
        if (a instanceof SoundActivity) return;
        if (a instanceof CountdownActivity) {
            // 计时页由 FluidRevealFrame 自带目标背景；窗口先保持透明，避免转场首帧闪背景。
            a.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            applyAccentToView(a, a.findViewById(android.R.id.content));
            return;
        }
        applySecondaryWindow(a);
        applyAccentToView(a, a.findViewById(android.R.id.content));
    }

    public static void applySystemBars(Activity a, boolean lightIcons) {
        Window w = a.getWindow();
        if (w == null) return;
        try {
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
        } catch (Exception ignored) {
        }
        View decor = w.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (lightIcons) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        } else {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        decor.setSystemUiVisibility(flags);
    }

    /**
     * 旧页面大多在 XML 中写死了绿色。这里在运行时把绿色文字 / 主按钮 / 淡绿色底
     * 统一改到当前强调色，避免每页重写整套 XML。
     */
    public static void applyAccentToView(Context c, View root) {
        if (root == null) return;
        int accent = getAccentColor(c);
        Palette target = palette(c, currentTone(c));
        int targetAccent = target.accentText;
        int targetAccentDark = target.accentDark;
        int targetSoft = target.accentSoft;
        int targetStart = target.buttonStart;
        int targetEnd = target.buttonEnd;
        List<Integer> accentTexts = new ArrayList<>();
        List<Integer> accentDarks = new ArrayList<>();
        accentTexts.add(0xFF2F6F5E);
        accentDarks.add(0xFF245548);
        accentTexts.add(0xFF7CC7B6);
        accentDarks.add(0xFFA4D4C8);
        for (int col : ACCENT_COLORS) {
            accentTexts.add(col);
            accentTexts.add(accentTextLight(col));
            accentTexts.add(accentTextDark(col));
            accentDarks.add(accentDarkLight(col));
            accentDarks.add(accentDarkDark(col));
        }
        List<Integer> softs = new ArrayList<>();
        softs.add(0xCCE7F0EC);
        softs.add(0xFFE7F0EC);
        softs.add(0xCC263B34);
        softs.add(0xFF263B34);
        for (int col : ACCENT_COLORS) {
            softs.add(withAlpha(mixColor(Color.WHITE, col, 0.14f), 0xCC));
            softs.add(withAlpha(mixColor(Color.WHITE, col, 0.14f), 0xFF));
            softs.add(withAlpha(mixColor(Color.BLACK, col, 0.25f), 0xCC));
        }
        List<int[]> primaries = new ArrayList<>();
        primaries.add(new int[]{0xFF3C806D, 0xFF2A6757});
        primaries.add(new int[]{0xFF3C806D, 0xFF2A6757});
        for (int col : ACCENT_COLORS) {
            primaries.add(new int[]{mixColor(col, Color.WHITE, 0.10f), mixColor(col, Color.BLACK, 0.20f)});
        }
        applyAccentRecursive(root, accent, targetAccent, targetAccentDark, targetSoft,
                targetStart, targetEnd, accentTexts, accentDarks, softs, primaries);
    }

    private static void applyAccentRecursive(View v, int accent, int targetAccent, int targetAccentDark,
                                             int targetSoft, int targetStart, int targetEnd,
                                             List<Integer> accentTexts, List<Integer> accentDarks,
                                             List<Integer> softs, List<int[]> primaries) {
        if (v == null) return;
        if (v instanceof Switch) {
            Switch sw = (Switch) v;
            int[][] states = new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}};
            sw.setThumbTintList(new ColorStateList(states,
                    new int[]{accent, 0xFFBFBFBF}));
            sw.setTrackTintList(new ColorStateList(states,
                    new int[]{withAlpha(accent, 0x80), 0x55888888}));
        } else if (v instanceof CompoundButton) {
            int[][] states = new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}};
            ((CompoundButton) v).setButtonTintList(new ColorStateList(states,
                    new int[]{accent, 0xFF9A9A9A}));
        }
        if (v instanceof TextView) {
            int cur = ((TextView) v).getCurrentTextColor();
            if (accentDarks.contains(cur)) {
                ((TextView) v).setTextColor(targetAccentDark);
            } else if (accentTexts.contains(cur)) {
                ((TextView) v).setTextColor(targetAccent);
            }
        }
        Drawable bg = v.getBackground();
        if (bg != null) {
            if (bg instanceof GradientDrawable) {
                GradientDrawable gd = (GradientDrawable) bg;
                boolean changed = false;
                if (Build.VERSION.SDK_INT >= 24) {
                    int[] colors = gd.getColors();
                    if (colors != null && colors.length == 2) {
                        for (int[] pair : primaries) {
                            if (colors[0] == pair[0] && colors[1] == pair[1]) {
                                gd.setColors(new int[]{targetStart, targetEnd});
                                changed = true;
                                break;
                            }
                        }
                    }
                    if (!changed) {
                        ColorStateList csl = gd.getColor();
                        if (csl != null) {
                            int solid = csl.getDefaultColor();
                            if (softs.contains(solid)) {
                                gd.setColor(targetSoft);
                            }
                        }
                    }
                }
            } else if (bg instanceof ColorDrawable) {
                int col = ((ColorDrawable) bg).getColor();
                if (softs.contains(col)) {
                    ((ColorDrawable) bg).setColor(targetSoft);
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                applyAccentRecursive(g.getChildAt(i), accent, targetAccent, targetAccentDark,
                        targetSoft, targetStart, targetEnd, accentTexts, accentDarks, softs, primaries);
            }
        }
    }

    // ------------------------------------------------------------------ custom drawable

    /**
     * 按 view 的宽高把任意图片居中裁切铺满，避免窗口背景在不同屏幕被拉伸变形。
     */
    public static final class CropDrawable extends Drawable {
        private final Bitmap bitmap;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        public CropDrawable(Bitmap bitmap) {
            this.bitmap = bitmap;
        }

        @Override
        public void draw(Canvas canvas) {
            if (bitmap == null) return;
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float scale = Math.max(b.width() / (float) bitmap.getWidth(),
                    b.height() / (float) bitmap.getHeight());
            float dx = (bitmap.getWidth() * scale - b.width()) / 2f;
            float dy = (bitmap.getHeight() * scale - b.height()) / 2f;
            canvas.save();
            canvas.clipRect(getBounds());
            canvas.translate(b.left - dx, b.top - dy);
            canvas.scale(scale, scale);
            canvas.drawBitmap(bitmap, 0, 0, paint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public int getIntrinsicWidth() {
            return bitmap == null ? -1 : bitmap.getWidth();
        }

        @Override
        public int getIntrinsicHeight() {
            return bitmap == null ? -1 : bitmap.getHeight();
        }
    }
}
