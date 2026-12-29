package com.kidsmat.app.core.engine;

import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 幼小衔接出题节奏规划器。
 * <p>
 * 5~6 岁儿童注意力集中时间约 8~10 分钟，且对"一开始就难"极其敏感：
 * 第一题做不对，后面容易整场抵触。因此一场练习不能只是"按权重随机抽 10 题"，
 * 而要按教学节奏编排。本规划器给出三件事：
 * <ol>
 *     <li><b>难度曲线</b>：摸底（L1）→ 热身（当前-1）→ 主练（自适应）→
 *         挑战（当前+1）→ 收尾（当前-2，保证成功体验）；</li>
 *     <li><b>领域配比</b>：数感 3 : 运算 4 : 图形逻辑 2 : 生活应用 1，
 *         避免整场都在做同一种计算；</li>
 *     <li><b>防疲劳规则</b>：同一题型最多连续 2 题，题干不重复出现。</li>
 * </ol>
 * 每场练习仍由 {@link QuestionEngine.Session} 的固定 seed 驱动，可复现。
 */
public final class PreschoolPlanner {

    /** 数感：数一数、第几个、相邻数、比多少、比大小、数的组成。 */
    static final String[] BAND_SENSE = {
            "counting", "ordinal", "neighbor", "more_less", "compare", "compose"};

    /** 运算：10/20 以内加减、算式填空、混合运算。 */
    static final String[] BAND_CALC = {
            "add_10", "sub_10", "add_20", "sub_20", "missing_number", "mixed"};

    /** 图形与逻辑：图形认识、找规律、分类统计、排排序。 */
    static final String[] BAND_LOGIC = {"shape", "pattern", "classify", "ordering"};

    /** 生活应用：看图列式、应用题、认识时间。 */
    static final String[] BAND_LIFE = {"picture_eq", "word_problem", "clock"};

    /**
     * 主练阶段的领域轮转顺序。
     * <p>
     * 幼小衔接的重心是数感而非刷算式，因此数感出现频次最高，
     * 运算与生活应用各占两次，图形逻辑一次，一场 10 题不会出现"整场都在算"。
     */
    private static final String[][] MAIN_CYCLE = {
            BAND_CALC, BAND_SENSE, BAND_LOGIC, BAND_LIFE, BAND_CALC};

    private PreschoolPlanner() {
    }

    /**
     * 规划一场幼小衔接练习。
     *
     * @param engine 出题引擎（提供生成器与当前难度）
     * @param session 练习会话（seed 固定则整场可复现）
     * @param count  题量（建议 8~10）
     */
    public static List<Question> plan(QuestionEngine engine, QuestionEngine.Session session, int count) {
        List<Question> out = new ArrayList<>();
        if (count <= 0) {
            return out;
        }
        SeedRandom rnd = session.random();
        List<String> usedTitles = new ArrayList<>();
        String lastType = null;
        int sameRun = 0;

        for (int i = 0; i < count; i++) {
            String[] band = bandAt(i, count);
            String type = pickType(engine, rnd, band, lastType, sameRun);
            int level = levelAt(i, count, engine.levelOf(type));
            Question q = draw(engine, session, type, level, usedTitles);

            out.add(q);
            usedTitles.add(q.title);
            if (type.equals(lastType)) {
                sameRun++;
            } else {
                sameRun = 1;
                lastType = type;
            }
        }
        return out;
    }

    /**
     * 专项训练：同一题型预生成 N 题，难度全用当前档。
     * <p>
     * 早期实现是「答一题生成一题、无终点」，孩子看到「已做第 7 题」却不知道
     * 还剩多少，也没有结算页；专项练习的复盘记录同样写不出来。改为一次性
     * 出满题量后：进度有分母、答完即结算、中途退出也能记已答题。
     * <p>
     * 难度取 {@code levelOf} 的当前档并在整轮内固定（方案 A）：专项题型本身
     * 已经够难，轮内再逐题加码容易挫败；难度调整留到下一轮开始前由
     * {@code engine.onAnswered} 的统计决定。
     *
     * @param generator 专项题型生成器
     * @param count     题量（与每日练习一致，10 题）
     */
    public static List<Question> planFocus(QuestionEngine engine, QuestionEngine.Session session,
                                           QuestionGenerator generator, int count) {
        List<Question> out = new ArrayList<>();
        if (generator == null || count <= 0) {
            return out;
        }
        int level = engine.levelOf(generator.id());
        List<String> usedTitles = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Question q = draw(engine, session, generator.id(), level, usedTitles);
            out.add(q);
            usedTitles.add(q.title);
        }
        return out;
    }

    /**
     * 主题练习：围绕一组题型（而不是单个题型）预生成 N 题。
     * <p>
     * 与 {@link #plan} 的区别是「主题内部轮转」而不是「领域轮转」：主题比如
     * 「图形与时间」= 图形 / 规律 / 分类 / 排序 / 认识时间五个题型，10 题正好
     * 每个题型两题，不会出现连出 3 题找规律那种同质化。
     * <p>
     * 难度沿 {@link #planFocus} 的做法在整轮内固定：主题里的题型难度档可能不一致
     * （比如分类题天然比时钟题简单），统一用「各题型自己的当前档」，不强行拉平。
     *
     * @param pool  主题包含的生成器（顺序即轮转顺序）
     * @param count 题量（与每日练习一致，10 题）
     */
    public static List<Question> planTypes(QuestionEngine engine, QuestionEngine.Session session,
                                           List<QuestionGenerator> pool, int count) {
        List<Question> out = new ArrayList<>();
        if (pool == null || pool.isEmpty() || count <= 0) {
            return out;
        }
        List<String> usedTitles = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            QuestionGenerator g = pool.get(i % pool.size());
            int level = engine.levelOf(g.id());
            Question q = draw(engine, session, g.id(), level, usedTitles);
            out.add(q);
            usedTitles.add(q.title);
        }
        return out;
    }

    /** 第 i 题所属领域。 */
    private static String[] bandAt(int i, int count) {
        if (i == 0) {
            return BAND_SENSE;          // 摸底：最直观的数感题
        }
        if (i == count - 1) {
            return BAND_SENSE;          // 收尾：简单数感题，带着成功感结束
        }
        if (i == count - 2) {
            return BAND_LIFE;           // 挑战之二：生活应用（看图列式/时间）
        }
        if (i == count - 3) {
            return BAND_CALC;           // 挑战之一：运算最能拉难度
        }
        return MAIN_CYCLE[(i - 1) % MAIN_CYCLE.length];
    }

    /**
     * 第 i 题的难度：
     * 第 1 题回到 L1 摸底，第 2 题降一级热身，最后 3 题逐级加码，
     * 最后一题回落（保证答得对、笑着结束）。
     */
    private static int levelAt(int i, int count, int current) {
        int level;
        if (i == 0) {
            level = 1;
        } else if (i == 1) {
            level = current - 1;
        } else if (i == count - 1) {
            level = current - 2;
        } else if (i >= count - 3) {
            level = current + 1;
        } else {
            level = current;
        }
        return Math.max(DifficultyController.MIN_LEVEL,
                Math.min(DifficultyController.MAX_LEVEL, level));
    }

    /** 从领域内挑题型：避开"已经连续出现 2 次"的题型。 */
    private static String pickType(QuestionEngine engine, SeedRandom rnd, String[] band,
                                   String lastType, int sameRun) {
        List<String> pool = new ArrayList<>();
        for (String id : band) {
            if (engine.generatorOf(id) != null) {
                pool.add(id);
            }
        }
        if (pool.isEmpty()) {
            return engine.allGenerators().get(0).id();
        }
        if (pool.size() > 1 && sameRun >= 2 && lastType != null) {
            pool.remove(lastType);
        }
        return pool.get(rnd.nextInt(pool.size()));
    }

    /** 出题并保证题干不与本场已出题目重复（最多重试 8 次）。 */
    private static Question draw(QuestionEngine engine, QuestionEngine.Session session,
                                 String type, int level, List<String> usedTitles) {
        Question q = engine.next(session, type, level);
        for (int retry = 0; retry < 8 && usedTitles.contains(q.title); retry++) {
            q = engine.next(session, type, level);
        }
        return q;
    }
}
