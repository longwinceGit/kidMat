package com.kidsmat.app.core.engine;

import com.kidsmat.app.model.ProgressData;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 「数学方案」关卡计划：数学 / 拼音 / 英语共用。
 * <p>
 * 三条约定：
 * <ol>
 *     <li><b>10 关走完 5 档难度</b>：1-2 关 L1、3-4 关 L2 …… 9-10 关 L5，
 *     关卡号不能直接当难度（生成器只支持 L1~L5）；</li>
 *     <li><b>关卡固定难度，不固定题目</b>：每次进入关卡重新生成 seed，
 *     重玩不会被同一套题背答案；一轮之内题目由 SavedStateHandle 原样保存，
 *     进程恢复不会换题；</li>
 *     <li><b>进度按学科隔离</b>：星数键是数学 {@code level_N}（历史键，保持不变）、
 *     {@code pinyin_level_N} / {@code english_level_N}，互不覆盖。</li>
 * </ol>
 * 解锁规则：第 1 关始终开放；第 N 关需第 N-1 关至少 1 星。
 * 星数取历史最高，重玩不会把三星刷成一星。
 */
public final class SubjectLevelPlan {

    /** 每个走数学方案的学科都是 10 关。 */
    public static final int LEVEL_COUNT = 10;

    private static final long MATH_SALT = 2026112900L;
    private static final long PINYIN_SALT = 2026120500L;
    private static final long ENGLISH_SALT = 2026120700L;

    private SubjectLevelPlan() {
    }

    /** 关卡号（1~LEVEL_COUNT）→ 难度等级（1~5，L1~L5）。 */
    public static int difficultyOf(int levelIndex) {
        int level = safe(levelIndex);
        return Math.min(DifficultyController.MAX_LEVEL, (level + 1) / 2);
    }

    /** 末关没有下一关。 */
    public static boolean hasNext(int levelIndex) {
        return levelIndex >= 1 && levelIndex < LEVEL_COUNT;
    }

    /**
     * 学科 + 关卡 → 进度键。
     * <p>
     * 数学沿用历史键 {@code level_N}，不能改成 {@code math_level_N}——
     * 否则老玩家星数全部归零；语言学科使用各自前缀。
     */
    public static String key(Subject subject, int levelIndex) {
        Subject s = checked(subject);
        return s == Subject.MATH
                ? "level_" + safe(levelIndex)
                : s.key + "_level_" + safe(levelIndex);
    }

    /**
     * 关卡基准 seed，仅用于自检和「同关不同轮」的可追溯对照。
     * 业务出题请用 {@link #freshSeed(Subject, int)}。
     */
    public static long seedBase(Subject subject, int levelIndex) {
        return salt(checked(subject)) + safe(levelIndex);
    }

    /**
     * 每次进入关卡生成的新 seed：学科 + 关卡做基准，再混入纳秒时间和随机数。
     * <p>
     * 同一关连续两次进入几乎不可能撞车；一轮之内只调用一次，之后整轮沿用这个 seed，
     * 复盘记录里存的也是它。
     */
    public static long freshSeed(Subject subject, int levelIndex) {
        return seedBase(subject, levelIndex)
                ^ System.nanoTime()
                ^ ThreadLocalRandom.current().nextLong();
    }

    /** 某关星数（0~3）。 */
    public static int stars(ProgressData data, Subject subject, int levelIndex) {
        Integer s = data.levelStars.get(key(subject, levelIndex));
        return s == null ? 0 : Math.max(0, Math.min(3, s));
    }

    /** 第 1 关始终开放；第 N 关需第 N-1 关至少 1 星。 */
    public static boolean unlocked(ProgressData data, Subject subject, int levelIndex) {
        int level = safe(levelIndex);
        return level <= 1 || stars(data, subject, level - 1) > 0;
    }

    /** 记星：取历史最高，重玩不会把三星刷成一星。 */
    public static void recordStars(ProgressData data, Subject subject, int levelIndex, int stars) {
        int level = safe(levelIndex);
        int value = Math.max(0, Math.min(3, stars));
        if (value > stars(data, subject, level)) {
            data.levelStars.put(key(subject, level), value);
        }
    }

    /**
     * 下一关该玩哪一关：第一个「已解锁且未满三星」的关；
     * 全部三星后回第 1 关（重玩/复习比停在末关顺手）。
     */
    public static int nextLevel(ProgressData data, Subject subject) {
        for (int i = 1; i <= LEVEL_COUNT; i++) {
            if (unlocked(data, subject, i) && stars(data, subject, i) < 3) {
                return i;
            }
        }
        return 1;
    }

    private static int safe(int levelIndex) {
        return Math.max(1, Math.min(LEVEL_COUNT, levelIndex));
    }

    private static Subject checked(Subject subject) {
        if (subject == Subject.LITERACY) {
            throw new IllegalArgumentException("识字主线请走 LitLevelPlan");
        }
        return subject == null ? Subject.MATH : subject;
    }

    private static long salt(Subject subject) {
        switch (subject) {
            case PINYIN:
                return PINYIN_SALT;
            case ENGLISH:
                return ENGLISH_SALT;
            case MATH:
            default:
                return MATH_SALT;
        }
    }
}
