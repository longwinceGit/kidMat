package com.kidsmat.app.core.ui;

import android.app.UiModeManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.util.DisplayMetrics;

/**
 * 屏幕分级器（全局单一数据源）。
 * <p>
 * 在 {@link android.app.Application#onCreate()} 中调用 {@link #init(Context)} 一次性计算，
 * 之后全 App 通过 {@link #get()} 读取设备档位与统一 dp 换算，避免各处散落
 * {@code value * density} 的重复换算逻辑。
 * <p>
 * 档位划分同时兼顾「形态（手机/平板/电视）」与「尺寸/分辨率（小电视/大电视/超大屏）」：
 * <ul>
 *     <li>{@link Tier#PHONE} —— 非电视且 smallestWidth &lt; 600dp；</li>
 *     <li>{@link Tier#TABLET} —— 非电视且 smallestWidth ≥ 600dp（含折叠屏展开）；</li>
 *     <li>{@link Tier#TV_SMALL} —— 电视且分辨率 1080p（32–43 寸）；</li>
 *     <li>{@link Tier#TV_LARGE} —— 电视且分辨率 4K（主流 55"）；</li>
 *     <li>{@link Tier#TV_XLARGE} —— 电视且分辨率 8K（75"+ 巨幕）。</li>
 * </ul>
 * 电视档位以分辨率为主信号（分辨率是系统可靠信息，模拟器与部分 ROM 上报的
 * dpi/物理英寸常失真）；物理英寸与 smallestWidth 仅作低分辨率兜底。
 */
public final class ScreenConfig {

    /** 设备档位。 */
    public enum Tier {
        PHONE, TABLET, TV_SMALL, TV_LARGE, TV_XLARGE
    }

    /** 大屏电视物理尺寸分界（英寸）。 */
    private static final double TV_SMALL_MAX_INCH = 45.0;
    private static final double TV_LARGE_MAX_INCH = 65.0;

    /** 非电视分界（dp）。 */
    private static final int TABLET_MIN_SW = 600;

    /** 电视英寸不可靠时的 smallestWidth 回退分界（dp）。 */
    private static final int TV_SMALL_MAX_SW = 720;
    private static final int TV_LARGE_MAX_SW = 960;

    private static volatile ScreenConfig sInstance;

    private final Tier tier;
    private final boolean tv;
    private final int smallestWidthDp;
    private final float density;
    private final double physicalInches;

    private ScreenConfig(Context context) {
        Resources res = context.getResources();
        DisplayMetrics dm = res.getDisplayMetrics();
        this.density = dm.density;
        this.smallestWidthDp = res.getConfiguration().smallestScreenWidthDp;
        this.tv = detectTv(context);
        this.physicalInches = computeInches(dm);
        this.tier = resolveTier(tv, smallestWidthDp, physicalInches, dm.widthPixels, dm.heightPixels);
    }

    /** 必须在 Application#onCreate 中调用一次（幂等，线程安全）。 */
    public static void init(Context context) {
        if (sInstance == null) {
            synchronized (ScreenConfig.class) {
                if (sInstance == null) {
                    sInstance = new ScreenConfig(context.getApplicationContext());
                }
            }
        }
    }

    /** 当前分级器实例。 */
    public static ScreenConfig get() {
        return sInstance;
    }

    public Tier tier() {
        return tier;
    }

    public boolean isTv() {
        return tv;
    }

    public int smallestWidthDp() {
        return smallestWidthDp;
    }

    public double physicalInches() {
        return physicalInches;
    }

    /** 系统 density（dp → px 的基准）。 */
    public float density() {
        return density;
    }

    /**
     * 网格/卡片墙建议列数。
     * 手机 2 列 → 平板 3 列 → 小电视 3 列 → 大电视 4 列 → 超大屏 6 列。
     */
    public int gridColumns() {
        switch (tier) {
            case PHONE:
                return 2;
            case TABLET:
            case TV_SMALL:
                return 3;
            case TV_LARGE:
                return 4;
            case TV_XLARGE:
                return 6;
            default:
                return 4;
        }
    }

    /**
     * 字母乐园网格列数：13 列（26 个字母恒为 2 行），只有巨幕放到 15 列。
     * <p>
     * 这里刻意不按「手机少列、电视多列」走：字母乐园的网格容器是
     * {@code 0dp + weight 1} 且没有滚动，行数一变就会把最后一行挤出屏幕。
     * 2 行 × 62~72dp 是所有档位都能放下的唯一稳定解，
     * 因此手机档靠「把字号降到 18sp」来避免窄屏裁字，而不是靠减列。
     */
    public int letterColumns() {
        return tier == Tier.TV_XLARGE ? 15 : 13;
    }

    /**
     * 拼音地图网格列数：8 列（声母 23 个恰好 3 行），只有巨幕放到 10 列。
     * <p>
     * 试过手机档降到 6 列：格子确实更宽松，但声母变成 4 行，
     * 最后一行被底部提示条压住、要滚动才看得见——孩子第一眼看不全「z c s」。
     * 手机横屏宽 900dp 左右、竖屏也有 410dp，8 列每格仍有 50dp 以上，
     * 22sp 的「zh」放得下，没必要为了宽松牺牲一屏可见性。
     */
    public int pinyinColumns() {
        return tier == Tier.TV_XLARGE ? 10 : 8;
    }

    /**
     * 单词小屋网格列数：5 列（10 个词恒为 2 行），只有巨幕放到 6 列。
     * <p>
     * 与字母乐园同理：词格容器是 weight 均分且无滚动，
     * 降到 3 列会变 4 行、每行只剩约 42dp，emoji + 英文 + 中文三行必然互相压住。
     */
    public int wordColumns() {
        return tier == Tier.TV_XLARGE ? 6 : 5;
    }

    /**
     * 识字域「单字字卡」建议列数（千字库/我的字卡等，内容为单个汉字、密度高）。
     * 手机 5 列 → 平板 7 列 → 小电视 8 列 → 大电视 10 列 → 超大屏 12 列。
     */
    public int charGridColumns() {
        switch (tier) {
            case PHONE:
                return 5;
            case TABLET:
                return 7;
            case TV_SMALL:
                return 8;
            case TV_LARGE:
                return 10;
            case TV_XLARGE:
                return 12;
            default:
                return 10;
        }
    }

    /** dp → px（四舍五入）。全 App 统一换算入口；未 init 时回退系统 density 保证不崩溃。 */
    public static int dp(float value) {
        ScreenConfig c = sInstance;
        float d = c != null ? c.density
                : Resources.getSystem().getDisplayMetrics().density;
        return Math.round(value * d);
    }

    // ------------------------------------------------------------------
    // 判定逻辑
    // ------------------------------------------------------------------

    private static boolean detectTv(Context context) {
        UiModeManager um = (UiModeManager) context.getSystemService(Context.UI_MODE_SERVICE);
        if (um != null && um.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true;
        }
        PackageManager pm = context.getPackageManager();
        return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK);
    }

    /** 按分辨率与 xdpi/ydpi 计算对角线英寸；异常（dpi≤0）返回 -1 表示不可靠。 */
    private static double computeInches(DisplayMetrics dm) {
        if (dm.xdpi <= 0 || dm.ydpi <= 0) {
            return -1;
        }
        double w = dm.widthPixels / dm.xdpi;
        double h = dm.heightPixels / dm.ydpi;
        return Math.sqrt(w * w + h * h);
    }

    private static Tier resolveTier(boolean tv, int swDp, double inches, int widthPx, int heightPx) {
        if (!tv) {
            return swDp >= TABLET_MIN_SW ? Tier.TABLET : Tier.PHONE;
        }
        return resolveTvTier(widthPx, heightPx, inches, swDp);
    }

    /**
     * 电视档位：以「分辨率」为主信号（分辨率是系统可靠信息，模拟器与部分 ROM
     * 上报的 dpi/物理英寸常失真），物理英寸与 smallestWidth 仅作低分辨率兜底。
     * 1080p → 小电视；4K → 大电视；8K → 超大屏。
     */
    private static Tier resolveTvTier(int widthPx, int heightPx, double inches, int swDp) {
        int maxPx = Math.max(widthPx, heightPx);
        int minPx = Math.min(widthPx, heightPx);
        if (maxPx >= 7680 || minPx >= 4320) {
            return Tier.TV_XLARGE; // 8K
        }
        if (maxPx >= 3840 || minPx >= 2160) {
            return Tier.TV_LARGE; // 4K
        }
        if (maxPx >= 1920 || minPx >= 1080) {
            return Tier.TV_SMALL; // 1080p
        }
        // 720p 及以下：分辨率无法区分大小，按物理英寸兜底
        if (inches > 0) {
            if (inches < TV_SMALL_MAX_INCH) {
                return Tier.TV_SMALL;
            }
            if (inches <= TV_LARGE_MAX_INCH) {
                return Tier.TV_LARGE;
            }
            return Tier.TV_XLARGE;
        }
        return swDp >= TV_LARGE_MAX_SW ? Tier.TV_XLARGE
                : swDp >= TV_SMALL_MAX_SW ? Tier.TV_LARGE : Tier.TV_SMALL;
    }
}
