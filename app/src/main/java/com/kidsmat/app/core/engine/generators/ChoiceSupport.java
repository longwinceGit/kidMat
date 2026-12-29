package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 选项装配：三个学科基类共用的「4 选 1」构造逻辑。
 * <p>
 * 抽出来的原因是这份逻辑本来在 {@code AbstractPyGenerator}、
 * {@code AbstractEnGenerator}、{@code AbstractLitGenerator} 里各写了一遍，
 * 三份逐字相同。它们没有共同父类（仓库类型不同，硬造继承反而别扭），
 * 所以放成包私有的静态工具。
 *
 * <h3>三条不变量（三个学科都依赖）</h3>
 * <ol>
 *     <li><b>必含答案</b>：答案先入集合，后续任何一步都不会把它挤掉；</li>
 *     <li><b>不重复</b>：用 {@link LinkedHashSet} 去重 —— 干扰项池会跨类重叠
 *     （{@code q} 同时在 {@code b,d,p,q} 和 {@code g,q,y} 两个形近组里），
 *     用 List 会出现同一个选项两次；</li>
 *     <li><b>凑满 4 个</b>：首选池用尽后必定落到兜底池，兜底池不够时返回少于 4 个，
 *     由调用方决定是否要换题 —— 绝不随机补。</li>
 * </ol>
 * 干扰项池的顺序在这里会被打乱（{@code rnd.shuffle(copy)}），
 * 保证同一个 seed 下选项位置稳定但不受池子原始顺序影响。
 */
final class ChoiceSupport {

    /** 选择题固定 4 个选项。 */
    static final int OPTION_COUNT = 4;

    private ChoiceSupport() {
    }

    /**
     * 构造选项：答案 + 首选干扰项 + 兜底干扰项。
     *
     * @param answer    正确答案
     * @param preferred 首选干扰项（最小对立对：{@code b/p}、{@code cat/cap}、形近字）
     * @param fallback  兜底干扰项（同级全集，保证能凑满 4 个）
     * @return 已打乱顺序的选项；池子不够时可能少于 4 个，但一定含答案
     */
    static List<String> options(SeedRandom rnd, String answer,
                                List<String> preferred, List<String> fallback) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        set.add(answer);
        fill(set, rnd, preferred, answer);
        if (set.size() < OPTION_COUNT) {
            fill(set, rnd, fallback, answer);
        }
        return rnd.shuffle(new ArrayList<>(set));
    }

    /** 把池子打乱后依次塞进集合，满 4 个即停；跳过空串与答案本身。 */
    private static void fill(LinkedHashSet<String> set, SeedRandom rnd,
                             List<String> pool, String answer) {
        if (pool == null || pool.isEmpty()) {
            return;
        }
        List<String> copy = new ArrayList<>(pool);
        rnd.shuffle(copy);
        for (String s : copy) {
            if (set.size() >= OPTION_COUNT) {
                return;
            }
            if (s != null && !s.isEmpty() && !s.equals(answer)) {
                set.add(s);
            }
        }
    }
}
