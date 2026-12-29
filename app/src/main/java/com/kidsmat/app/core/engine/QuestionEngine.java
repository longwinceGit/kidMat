package com.kidsmat.app.core.engine;

import com.kidsmat.app.core.engine.generators.ArithmeticGenerator;
import com.kidsmat.app.core.engine.generators.ClassifyGenerator;
import com.kidsmat.app.core.engine.generators.ClockGenerator;
import com.kidsmat.app.core.engine.generators.CompareGenerator;
import com.kidsmat.app.core.engine.generators.ComposeGenerator;
import com.kidsmat.app.core.engine.generators.CountingGenerator;
import com.kidsmat.app.core.engine.generators.MixedGenerator;
import com.kidsmat.app.core.engine.generators.MissingNumberGenerator;
import com.kidsmat.app.core.engine.generators.MoreLessGenerator;
import com.kidsmat.app.core.engine.generators.NeighborGenerator;
import com.kidsmat.app.core.engine.generators.OrdinalGenerator;
import com.kidsmat.app.core.engine.generators.OrderingGenerator;
import com.kidsmat.app.core.engine.generators.PatternGenerator;
import com.kidsmat.app.core.engine.generators.PictureEqGenerator;
import com.kidsmat.app.core.engine.generators.ShapeGenerator;
import com.kidsmat.app.core.engine.generators.WordProblemGenerator;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 出题引擎（统一入口）。
 * <p>
 * 职责：
 * <ul>
 *     <li>注册/查找各题型 {@link QuestionGenerator}；</li>
 *     <li>结合 {@link DifficultyController} 的当前难度调用生成器出题；</li>
 *     <li>按权重随机挑题型（权重可由薄弱点统计动态调整，P2 接入）。</li>
 * </ul>
 * 每次练习会话由 {@link #newSession()} 创建 {@link Session}，同一 Session
 * 使用固定 seed，保证题目序列可复现。
 */
public class QuestionEngine {

    /** 一次练习会话：固定 seed，可复现整轮题目。 */
    public static final class Session {
        public final long seed;
        private final SeedRandom random;

        Session(long seed) {
            this.seed = seed;
            this.random = new SeedRandom(seed);
        }

        public SeedRandom random() {
            return random;
        }
    }

    /** 题型 id → 生成器。 */
    private final Map<String, QuestionGenerator> generators = new LinkedHashMap<>();

    /** 难度控制器（由调用方注入共享实例，便于持久化）。 */
    private final DifficultyController difficulty;

    /** 薄弱题型权重表（genType → 权重），默认均为 1。 */
    private final Map<String, Integer> weights = new LinkedHashMap<>();

    public QuestionEngine(DifficultyController difficulty) {
        this.difficulty = difficulty;
        registerDefaults();
    }

    private void registerDefaults() {
        // 顺序即题型页展示顺序，按幼小衔接认知梯度排列：
        // 数感（数一数/第几个/相邻数/比多少/比大小/数的组成）
        // → 运算（10 与 20 以内加减、填空、混合）
        // → 图式转换与生活应用（看图列式/应用题/认识时间）
        // → 图形与逻辑（图形认识/找规律/分类统计/排排序）
        register(new CountingGenerator());
        register(new OrdinalGenerator());
        register(new NeighborGenerator());
        register(new MoreLessGenerator());
        register(new CompareGenerator());
        register(new ComposeGenerator());
        register(new ArithmeticGenerator(true, 10));
        register(new ArithmeticGenerator(false, 10));
        register(new ArithmeticGenerator(true, 20));
        register(new ArithmeticGenerator(false, 20));
        register(new MissingNumberGenerator());
        register(new MixedGenerator());
        register(new PictureEqGenerator());
        register(new WordProblemGenerator());
        register(new ClockGenerator());
        register(new ShapeGenerator());
        register(new PatternGenerator());
        register(new ClassifyGenerator());
        register(new OrderingGenerator());
    }

    /**
     * 注册一个题型。
     * <p>
     * 加锁原因：数学题型在构造函数里注册（主线程），语言学科题型由
     * {@code AppGraph} 的后台预加载线程注册（见 docs/阶段A实施清单.md §2）。
     * 注册与读取必须互斥，否则 {@code LinkedHashMap} 会抛
     * {@code ConcurrentModificationException}——启动瞬间进练习页就能撞上。
     */
    public synchronized void register(QuestionGenerator generator) {
        generators.put(generator.id(), generator);
        weights.putIfAbsent(generator.id(), 1);
    }

    /**
     * 批量注册：背景线程装配完 22 个语言生成器后一次性提交，
     * 把加锁区间从 22 次缩到 1 次，也避免「注册了一半」被读到。
     */
    public synchronized void registerAll(List<QuestionGenerator> list) {
        if (list == null) {
            return;
        }
        for (QuestionGenerator g : list) {
            generators.put(g.id(), g);
            weights.putIfAbsent(g.id(), 1);
        }
    }

    public synchronized QuestionGenerator generatorOf(String genType) {
        return generators.get(genType);
    }

    public synchronized List<QuestionGenerator> allGenerators() {
        return new ArrayList<>(generators.values());
    }

    /**
     * 某学科的全部生成器（按注册顺序，即题型页展示顺序）。
     * <p>
     * 语言类模块的练习、题型页、报告都必须走这个重载，
     * 否则会把别的学科的题型混进来。
     */
    public synchronized List<QuestionGenerator> allGenerators(Subject subject) {
        List<QuestionGenerator> list = new ArrayList<>();
        for (QuestionGenerator g : generators.values()) {
            if (g.subject() == subject) {
                list.add(g);
            }
        }
        return list;
    }

    /** 设置某题型的出题权重（薄弱点定向出题）。 */
    public synchronized void setWeight(String genType, int weight) {
        if (weights.containsKey(genType)) {
            weights.put(genType, Math.max(1, weight));
        }
    }

    /**
     * 按历史正确率自动应用薄弱点权重：正确率越低的题型权重越高
     * （1 + (1-正确率)*4，上限 5）。无历史数据的题型保持权重 1。
     */
    public synchronized void applyWeakWeights(ProgressData data) {
        for (QuestionGenerator g : generators.values()) {
            double acc = data.accuracyOf(g.id());
            if (acc >= 0) {
                setWeight(g.id(), 1 + (int) Math.round((1 - acc) * 4));
            }
        }
    }

    /** 创建一次练习会话。 */
    public Session newSession() {
        return new Session(ThreadLocalRandom.current().nextLong());
    }

    /** 用指定 seed 创建可复现会话（家长复盘用）。 */
    public Session sessionWithSeed(long seed) {
        return new Session(seed);
    }

    /** 从会话中出一道指定题型的题。 */
    public synchronized Question next(Session session, String genType) {
        QuestionGenerator generator = generators.get(genType);
        if (generator == null) {
            generator = generators.values().iterator().next();
        }
        int level = difficulty.levelFor(generator.id());
        return generator.generate(session.random(), level);
    }

    /**
     * 从会话中出一道指定题型、指定难度的题（出题节奏编排用）。
     * <p>
     * 与 {@link #next(Session, String)} 不同：难度由调用方给定，
     * 用于练习内的"热身—主练—挑战"难度曲线，不改变自适应难度状态。
     */
    public synchronized Question next(Session session, String genType, int level) {
        QuestionGenerator generator = generators.get(genType);
        if (generator == null) {
            generator = generators.values().iterator().next();
        }
        int lv = Math.max(DifficultyController.MIN_LEVEL,
                Math.min(DifficultyController.MAX_LEVEL, level));
        return generator.generate(session.random(), lv);
    }

    /** 某题型当前自适应难度（无记录返回 L1）。 */
    public synchronized int levelOf(String genType) {
        return difficulty.levelFor(genType);
    }

    /** 用指定生成器出题（难度仍由控制器决定），供场景模式等受限出题使用。 */
    public synchronized Question next(Session session, QuestionGenerator generator) {
        int level = difficulty.levelFor(generator.id());
        return generator.generate(session.random(), level);
    }

    /** 从会话中按权重随机挑题型出一道数学题（旧接口，等价于 {@code next(session, MATH)}）。 */
    public Question next(Session session) {
        return next(session, Subject.MATH);
    }

    /** 从会话中按权重随机挑某学科的题型出一道题。 */
    public Question next(Session session, Subject subject) {
        return next(session, weightedPick(session.random(), subject));
    }

    /** 记录答题结果，联动难度自适应。返回可能调整后的难度等级。 */
    public int onAnswered(String genType, boolean correct) {
        return difficulty.recordResult(genType, correct);
    }

    /**
     * 在某学科的题型池内按权重随机挑一个。
     * <p>
     * 题型池为空时退回该学科的第一个题型；若该学科一个题型都没有，
     * 则退回全体第一个，保证不抛异常（调用方应自行保证学科已注册题型）。
     */
    private String weightedPick(SeedRandom rnd, Subject subject) {
        List<QuestionGenerator> pool = allGenerators(subject);
        if (pool.isEmpty()) {
            pool = allGenerators();
        }
        if (pool.isEmpty()) {
            return "";
        }
        int total = 0;
        for (QuestionGenerator g : pool) {
            total += weights.getOrDefault(g.id(), 1);
        }
        int roll = rnd.nextInt(total);
        for (QuestionGenerator g : pool) {
            roll -= weights.getOrDefault(g.id(), 1);
            if (roll < 0) {
                return g.id();
            }
        }
        return pool.get(0).id();
    }
}
