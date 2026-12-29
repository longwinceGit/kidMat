package com.kidsmat.app.core.engine;

import com.kidsmat.app.model.Question;

/**
 * 题型生成器接口。
 * <p>
 * 每种题型实现一个 Generator，按传入的难度等级动态生成题目，
 * 不依赖任何静态题库。实现必须只用传入的 {@link SeedRandom}，
 * 以保证同 seed 可复现。
 */
public interface QuestionGenerator {

    /** 题型唯一 id，如 "add_sub"。 */
    String id();

    /** 展示名称，如 "加减法"。 */
    String displayName();

    /**
     * 按难度生成一道题。
     *
     * @param rnd   可复现随机源
     * @param level 难度等级 1~5
     */
    Question generate(SeedRandom rnd, int level);

    /**
     * 所属学科，默认数学。
     * <p>
     * 用 default 方法而非抽象方法，是为了让既有 19 个数学生成器零改动；
     * 语言类生成器覆盖此方法返回自己的学科，引擎据此隔离出题池。
     */
    default Subject subject() {
        return Subject.MATH;
    }
}
