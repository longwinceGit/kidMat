package com.kidsmat.app.core.engine;

import com.kidsmat.app.core.engine.generators.AbstractLitGenerator;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 识字主线编排（P4）：闯关、复习、单字练习三条入口共用一套「先定字、再选题型」的逻辑。
 * <p>
 * 为什么不走 {@code QuestionEngine.next(session, Subject)} 的随机混合：
 * 那条路只会自己挑字，管不到「这一关的 20 个字」和「今天到期的 N 个字」。
 * 主线的要求正好相反——<b>先确定要考哪个字，再挑一个能考这个字的题型</b>。
 *
 * <h3>与掌握度模型的关系</h3>
 * 每道题的 {@code Question#target} 就是被考的字，答题页按它写
 * {@link ProgressData#recordChar}；星星记在 {@code levelStars} 的
 * {@code lit_level_N} 键上（与数学的 {@code level_N} 分开，互不覆盖）。
 */
public final class LitLevelPlan {

    /** 闯关关数。 */
    public static final int LEVEL_COUNT = 10;

    /** 识字题型的出题顺序（会被打乱，这里只定义全集）。 */
    private static final String[] TYPES = {
            "lit_char", "lit_pinyin", "lit_same", "lit_word",
            "lit_radical", "lit_evo", "lit_antonym", "lit_stroke",
    };

    /** 一关几道题（与数学闯关一致）。 */
    public static final int QUESTIONS_PER_LEVEL = 8;
    /** 单字「练一练」几道题。 */
    public static final int QUESTIONS_PER_CHAR = 5;
    /** 一次复习最多几道题。 */
    public static final int QUESTIONS_PER_REVIEW = 8;

    private LitLevelPlan() {
    }

    // ------------------------------------------------------------------
    // 进度：星星 / 解锁 / 掌握数
    // ------------------------------------------------------------------

    /** 某关的星星存档键。 */
    public static String key(int levelIndex) {
        return "lit_level_" + levelIndex;
    }

    public static int stars(ProgressData data, int levelIndex) {
        Integer s = data.levelStars.get(key(levelIndex));
        return s == null ? 0 : s;
    }

    /** 第 1 关始终开放；第 N 关需第 N-1 关至少 1 星。 */
    public static boolean unlocked(ProgressData data, int levelIndex) {
        return levelIndex <= 1 || stars(data, levelIndex - 1) > 0;
    }

    /** 记一次星星（取历史最高，重玩不会把三星刷成一星）。 */
    public static void recordStars(ProgressData data, int levelIndex, int stars) {
        int prev = stars(data, levelIndex);
        if (stars > prev) {
            data.levelStars.put(key(levelIndex), stars);
        }
    }

    /**
     * 下一关该玩哪一关：第一个「已解锁且未满三星」的关，全满则回第 1 关。
     * <p>
     * 与数学/拼音/英语闯关保持一致：全部三星后落在第 1 关，重玩和复习都顺手。
     */
    public static int nextLevel(ProgressData data) {
        for (int i = 1; i <= LEVEL_COUNT; i++) {
            if (unlocked(data, i) && stars(data, i) < 3) {
                return i;
            }
        }
        return 1;
    }

    /** 200 个关卡字里已掌握的字数（首页与地图的「已掌握 N/200」）。 */
    public static int masteredInLevels(ProgressData data, LitDataRepository repo) {
        int n = 0;
        for (String zi : repo.allLevelChars()) {
            ProgressData.CharMastery m = data.charMastery.get(zi);
            if (m != null && m.mastered) {
                n++;
            }
        }
        return n;
    }

    /** 某一关已掌握的字数（地图卡片上的 12/20）。 */
    public static int masteredInLevel(ProgressData data, LitDataRepository repo, int levelIndex) {
        int n = 0;
        for (String zi : repo.charsOfLevel(levelIndex)) {
            ProgressData.CharMastery m = data.charMastery.get(zi);
            if (m != null && m.mastered) {
                n++;
            }
        }
        return n;
    }

    /** 今天到期的字（按到期日升序，最多 max 个）。 */
    public static List<String> dueChars(ProgressData data, int max) {
        long today = ProgressData.dayIndex(System.currentTimeMillis());
        List<String> out = new ArrayList<>();
        for (java.util.Map.Entry<String, ProgressData.CharMastery> e : data.charMastery.entrySet()) {
            if (e.getValue().dueDay <= today) {
                out.add(e.getKey());
            }
        }
        Collections.sort(out, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return Long.compare(data.charMastery.get(a).dueDay,
                        data.charMastery.get(b).dueDay);
            }
        });
        return out.size() > max ? new ArrayList<>(out.subList(0, max)) : out;
    }

    // ------------------------------------------------------------------
    // 出题
    // ------------------------------------------------------------------

    /**
     * 一关的 8 道题：本关 20 字为主，四分之一的题从「已学过的字」里抽。
     * <p>
     * 旧字自然复现，是这个主线唯一的复习机制——不另做一套复习题。
     */
    public static List<Question> forLevel(QuestionEngine engine, SeedRandom rnd,
                                          LitDataRepository repo, int levelIndex, int count) {
        List<String> levelChars = repo.charsOfLevel(levelIndex);
        List<String> learned = repo.learnedBefore(levelIndex);
        List<Question> out = new ArrayList<>();
        if (levelChars.isEmpty()) {
            return out;
        }
        String lastType = null;
        for (int i = 0; i < count; i++) {
            boolean useOld = i > 0 && !learned.isEmpty() && rnd.nextInt(4) == 0;
            String zi = useOld ? rnd.pick(learned) : rnd.pick(levelChars);
            Question q = ask(engine, rnd, difficultyOf(levelIndex), zi, lastType);
            if (q != null) {
                lastType = q.genType;
                out.add(q);
            }
        }
        return out;
    }

    /** 一组指定字的题（复习队列用）：每个字出一道，题型随机且不连续重复。 */
    public static List<Question> forChars(QuestionEngine engine, SeedRandom rnd,
                                          LitDataRepository repo, List<String> chars,
                                          int count) {
        List<String> pool = new ArrayList<>(chars);
        List<Question> out = new ArrayList<>();
        String lastType = null;
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            String zi = pool.remove(rnd.nextInt(pool.size()));
            Question q = ask(engine, rnd, 5, zi, lastType);
            if (q != null) {
                lastType = q.genType;
                out.add(q);
            }
        }
        return out;
    }

    /**
     * 针对同一个字的 N 道题（字卡「练一练」）。
     * <p>
     * 同一题型最多连出两次，保证「听音 → 读音 → 组词 → 数笔画」都覆盖到，
     * 否则 5 道题可能全是「听音认字」，等于练了 5 遍同一件事。
     */
    public static List<Question> forChar(QuestionEngine engine, SeedRandom rnd,
                                         LitDataRepository repo, String zi, int count) {
        List<Question> out = new ArrayList<>();
        String lastType = null;
        for (int i = 0; i < count; i++) {
            // 每一题都避开上一题的题型：5 道题要覆盖「听音 / 读音 / 组词 / 象形 / 笔画」
            // 里的 5 种，而不是听 5 遍同一个字。题型都不适用时 ask() 会退回上一题型
            Question q = ask(engine, rnd, 5, zi, lastType);
            if (q == null) {
                break;
            }
            lastType = q.genType;
            out.add(q);
        }
        return out;
    }

    /** 关卡难度：1~2 关 L1、3~4 关 L2、5~6 关 L3、7~8 关 L4、9~10 关 L5。 */
    private static int difficultyOf(int levelIndex) {
        return Math.max(1, Math.min(5, (levelIndex + 1) / 2));
    }

    /**
     * 给指定的字挑一个能出题的题型。
     *
     * @param avoidType 上一题的题型（尽量换一种，避免连着问同一件事）
     * @return 任何题型都出不了就返回 null（调用方跳过这一题）
     */
    private static Question ask(QuestionEngine engine, SeedRandom rnd, int level, String zi,
                                String avoidType) {
        List<String> order = new ArrayList<>();
        for (String t : TYPES) {
            order.add(t);
        }
        order = rnd.shuffle(order);
        for (String type : order) {
            if (type.equals(avoidType)) {
                continue;
            }
            AbstractLitGenerator g = generator(engine, type);
            if (g == null) {
                continue;
            }
            Question q = g.generateAbout(rnd, level, zi);
            if (q != null) {
                return q;
            }
        }
        // 只允许重复上一题型一次：例如「听音认字」对所有字都适用
        AbstractLitGenerator any = generator(engine, avoidType);
        if (any != null) {
            Question q = any.generateAbout(rnd, level, zi);
            if (q != null) {
                return q;
            }
        }
        AbstractLitGenerator fallbackGen = generator(engine, "lit_char");
        return fallbackGen == null ? null : fallbackGen.generateAbout(rnd, level, zi);
    }

    private static AbstractLitGenerator generator(QuestionEngine engine, String type) {
        if (type == null) {
            return null;
        }
        QuestionGenerator g = engine.generatorOf(type);
        return g instanceof AbstractLitGenerator ? (AbstractLitGenerator) g : null;
    }
}
