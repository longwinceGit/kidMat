package com.kidsmat.app.core.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.kidsmat.app.core.engine.generators.AddSubGenerator;
import com.kidsmat.app.core.engine.generators.ArithmeticGenerator;
import com.kidsmat.app.core.engine.generators.CompareGenerator;
import com.kidsmat.app.core.engine.generators.ComposeGenerator;
import com.kidsmat.app.core.engine.generators.CountingGenerator;
import com.kidsmat.app.core.engine.generators.MixedGenerator;
import com.kidsmat.app.core.engine.generators.MissingNumberGenerator;
import com.kidsmat.app.core.engine.generators.OrderingGenerator;
import com.kidsmat.app.core.engine.generators.PatternGenerator;
import com.kidsmat.app.core.engine.generators.SceneGenerator;
import com.kidsmat.app.core.engine.generators.ShapeGenerator;
import com.kidsmat.app.core.engine.generators.WordProblemGenerator;
import com.kidsmat.app.model.Question;

import org.junit.Test;

import java.util.List;

/**
 * 出题引擎范围校验：大规模循环验证每个题型的正确答案与选项
 * 都收敛在题型语义范围内，杜绝「10 以内加法出现 12」这类逻辑问题。
 */
public class GeneratorRangeTest {

    /** 每题型采样次数。 */
    private static final int N = 5000;

    // ------------------------------------------------------------------
    // 专项加减法：答案与选项必须 ≤ 上限且 ≥ 0
    // ------------------------------------------------------------------

    @Test
    public void add10_allAnswersAndOptionsWithin10() {
        assertArithmetic(new ArithmeticGenerator(true, 10), 10);
    }

    @Test
    public void sub10_allAnswersAndOptionsWithin10() {
        assertArithmetic(new ArithmeticGenerator(false, 10), 10);
    }

    @Test
    public void add20_allAnswersAndOptionsWithin20() {
        assertArithmetic(new ArithmeticGenerator(true, 20), 20);
    }

    @Test
    public void sub20_allAnswersAndOptionsWithin20() {
        assertArithmetic(new ArithmeticGenerator(false, 20), 20);
    }

    /** 20 以内不退位档（L1/L2）不得出现借位减法。 */
    @Test
    public void sub20_lowLevels_noBorrow() {
        ArithmeticGenerator gen = new ArithmeticGenerator(false, 20);
        for (int i = 0; i < N; i++) {
            int lv = 1 + (i % 2); // L1 / L2
            Question q = gen.generate(new SeedRandom(i), lv);
            int[] parts = parseSimpleSub(q.title);
            if (parts == null) {
                continue; // L5 逆向题（含 □）跳过
            }
            int a = parts[0];
            int b = parts[1];
            assertTrue("不退位被破坏: " + a + "−" + b + " @" + lv, a % 10 >= b % 10);
        }
    }

    /** 20 以内进位档（L3/L4）必须真的进位。 */
    @Test
    public void add20_carryLevels_doCarry() {
        ArithmeticGenerator gen = new ArithmeticGenerator(true, 20);
        for (int i = 0; i < N; i++) {
            int lv = 3 + (i % 2); // L3 / L4
            Question q = gen.generate(new SeedRandom(i), lv);
            if (q.title.contains("□")) {
                continue;
            }
            String[] seg = q.title.replace(" = ?", "").trim().split(" \\+ ");
            int a = Integer.parseInt(seg[0].trim());
            int b = Integer.parseInt(seg[1].trim());
            assertTrue("应进位: " + a + "+" + b + " @" + lv, a % 10 + b % 10 >= 10);
        }
    }

    // ------------------------------------------------------------------
    // 其他数值题型：答案收敛
    // ------------------------------------------------------------------

    @Test
    public void mixed_resultWithinBoundAndNonNegative() {
        MixedGenerator gen = new MixedGenerator();
        for (int i = 0; i < N; i++) {
            int lv = 1 + i % 5;
            int bound = lv <= 2 ? 10 : (lv <= 3 ? 20 : 50);
            Question q = gen.generate(new SeedRandom(i), lv);
            int ans = answerOf(q);
            assertTrue("混合运算答案为负: " + q.title, ans >= 0);
            assertTrue("混合运算越界: " + q.title + " = " + ans + " > " + bound,
                    ans <= bound);
            assertOptionsWithin(q, bound);
        }
    }

    @Test
    public void missingNumber_L1L2_within10() {
        MissingNumberGenerator gen = new MissingNumberGenerator();
        for (int i = 0; i < N; i++) {
            int lv = 1 + i % 2;
            Question q = gen.generate(new SeedRandom(i), lv);
            int ans = answerOf(q);
            assertTrue("算式填空 L1/L2 越界: " + q.title + " → " + ans, ans >= 0 && ans <= 10);
            assertOptionsWithin(q, 10);
        }
    }

    @Test
    public void compose_L1L3_within10() {
        ComposeGenerator gen = new ComposeGenerator();
        for (int i = 0; i < N; i++) {
            int lv = 1 + i % 3; // L1~L3
            Question q = gen.generate(new SeedRandom(i), lv);
            int ans = answerOf(q);
            assertTrue("数的组成 L" + lv + " 越界: " + q.title + " → " + ans,
                    ans >= 1 && ans <= 10);
            assertOptionsWithin(q, 10);
        }
    }

    @Test
    public void wordProblem_L1L2_within10() {
        WordProblemGenerator gen = new WordProblemGenerator();
        for (int i = 0; i < N; i++) {
            int lv = 1 + i % 2;
            Question q = gen.generate(new SeedRandom(i), lv);
            int ans = answerOf(q);
            assertTrue("应用题 L" + lv + " 越界: " + q.title + " → " + ans,
                    ans >= 0 && ans <= 10);
            assertOptionsWithin(q, 10);
        }
    }

    @Test
    public void wordProblem_L3L4_within20() {
        WordProblemGenerator gen = new WordProblemGenerator();
        for (int i = 0; i < N; i++) {
            int lv = 3 + i % 2;
            Question q = gen.generate(new SeedRandom(i), lv);
            int ans = answerOf(q);
            assertTrue("应用题 L" + lv + " 越界: " + q.title + " → " + ans,
                    ans >= 0 && ans <= 20);
            assertOptionsWithin(q, 20);
        }
    }

    @Test
    public void scene_resultsWithinBound() {
        for (String scene : new String[]{"supermarket", "share", "building"}) {
            SceneGenerator gen = new SceneGenerator(scene);
            for (int i = 0; i < N; i++) {
                int lv = 1 + i % 5;
                int bound = lv <= 2 ? 10 : 20;
                Question q = gen.generate(new SeedRandom(i), lv);
                int ans = answerOf(q);
                assertTrue("场景 " + scene + " L" + lv + " 越界: " + q.title + " → " + ans,
                        ans >= 0 && ans <= bound);
                assertOptionsWithin(q, Math.max(bound, 10));
            }
        }
    }

    @Test
    public void pattern_L5_nonNegative() {
        PatternGenerator gen = new PatternGenerator();
        for (int i = 0; i < N; i++) {
            Question q = gen.generate(new SeedRandom(i), 5);
            if (q.title.contains("？") && !q.title.contains("、？")) {
                continue; // 图形题跳过
            }
            int ans = answerOf(q);
            assertTrue("找规律 L5 出现负数: " + q.title + " → " + ans, ans >= 1);
        }
    }

    @Test
    public void addSub10Legacy_within10() {
        AddSubGenerator gen = new AddSubGenerator();
        for (int i = 0; i < N; i++) {
            Question q = gen.generate(new SeedRandom(i), 1);
            int ans = answerOf(q);
            assertTrue("遗留加减法 L1 越界: " + q.title + " → " + ans,
                    ans >= 0 && ans <= 10);
            assertOptionsWithin(q, 10);
        }
    }

    // ------------------------------------------------------------------
    // 兜底：所有 generator 在全难度档不抛异常、答案可解析
    // ------------------------------------------------------------------

    @Test
    public void allGenerators_noExceptionAcrossLevels() {
        Object[] gens = {
                new ArithmeticGenerator(true, 10), new ArithmeticGenerator(false, 10),
                new ArithmeticGenerator(true, 20), new ArithmeticGenerator(false, 20),
                new CompareGenerator(), new PatternGenerator(), new CountingGenerator(),
                new ShapeGenerator(), new WordProblemGenerator(), new MixedGenerator(),
                new MissingNumberGenerator(), new OrderingGenerator(),
                new ComposeGenerator(), new SceneGenerator("supermarket"),
        };
        for (Object g : gens) {
            QuestionGenerator gen = (QuestionGenerator) g;
            for (int lv = 1; lv <= 5; lv++) {
                for (int i = 0; i < 200; i++) {
                    try {
                        gen.generate(new SeedRandom(i * 31L + lv), lv);
                    } catch (Exception e) {
                        fail(gen.id() + " L" + lv + " seed=" + i + " 抛异常: " + e);
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private void assertArithmetic(QuestionGenerator gen, int bound) {
        for (int i = 0; i < N; i++) {
            int lv = 1 + i % 5;
            Question q = gen.generate(new SeedRandom(i * 7L + lv), lv);
            int ans = answerOf(q);
            assertTrue(gen.id() + " L" + lv + " 答案越界: " + q.title + " → " + ans,
                    ans >= 0 && ans <= bound);
            assertOptionsWithin(q, bound);
        }
    }

    private void assertOptionsWithin(Question q, int max) {
        for (String opt : q.options) {
            try {
                int v = Integer.parseInt(opt);
                assertTrue(q.genType + " 选项越界: " + q.title + " 选项 " + v + " > " + max,
                        v >= 0 && v <= max);
            } catch (NumberFormatException ignored) {
                // 非数值选项（大于/小于/图形）跳过
            }
        }
    }

    private int answerOf(Question q) {
        return Integer.parseInt(q.answer);
    }

    /** 解析 "a − b = ?" 形式；含 □ 返回 null。 */
    private int[] parseSimpleSub(String title) {
        if (title.contains("□")) {
            return null;
        }
        String[] seg = title.replace(" = ?", "").trim().split(" − ");
        if (seg.length != 2) {
            return null;
        }
        try {
            return new int[]{Integer.parseInt(seg[0].trim()),
                    Integer.parseInt(seg[1].trim())};
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
