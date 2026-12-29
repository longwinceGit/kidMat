package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.Arrays;
import java.util.List;

/**
 * 比大小生成器（题型：compare）。
 * <p>
 * 难度梯度：
 * <ul>
 *     <li>L1：5 以内纯数字比大小；</li>
 *     <li>L2：10 以内纯数字比大小；</li>
 *     <li>L3：10 以内表达式 vs 数字；</li>
 *     <li>L4：20 以内表达式 vs 数字；</li>
 *     <li>L5：两侧均为 20 以内表达式。</li>
 * </ul>
 * 输出三选一：大于 / 小于 / 等于。
 */
public class CompareGenerator implements QuestionGenerator {

    @Override
    public String id() {
        return "compare";
    }

    @Override
    public String displayName() {
        return "比大小";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        Side left;
        Side right;

        // 幼小衔接梯度：L1 5 以内 → L2 10 以内 → L3 10 以内含表达式 →
        // L4 20 以内含表达式 → L5 两侧都是表达式
        if (lv == 1) {
            // 幼小衔接 L1 先建立"有量才能比"，暂不引入 0 的比较
            left = Side.of(rnd.nextInt(1, 5));
            right = Side.of(rnd.nextInt(1, 5));
        } else if (lv == 2) {
            left = Side.of(rnd.nextInt(0, 10));
            right = Side.of(rnd.nextInt(0, 10));
        } else if (lv == 3) {
            left = expression(rnd, 10);
            right = Side.of(rnd.nextInt(1, 10));
        } else if (lv == 4) {
            left = expression(rnd, 20);
            right = Side.of(rnd.nextInt(1, 20));
        } else {
            // 两侧都是表达式时，让结果尽量接近（差 ≤6），
            // 否则"2−1 与 16+3"这种一眼看出大小的题失去比较价值
            left = expression(rnd, 20);
            right = expression(rnd, 20);
            for (int guard = 0; guard < 12 && Math.abs(left.value - right.value) > 6; guard++) {
                right = expression(rnd, 20);
            }
        }

        String answer = left.value > right.value ? "大于"
                : (left.value < right.value ? "小于" : "等于");
        String title = left.show + " ○ " + right.show;
        String speech = left.speak + "和" + right.speak + "比，填大于、小于还是等于？";
        List<String> options = rnd.shuffle(Arrays.asList("大于", "小于", "等于"));
        return new Question(id(), lv, title, speech, options, answer,
                lv <= 2 ? "数得越往后越大，一样大就是等于" : "先算出○两边的结果再比");
    }

    /** 简单值：纯数字一侧。 */
    private static final class Side {
        final int value;
        final String show;
        final String speak;

        Side(int value, String show, String speak) {
            this.value = value;
            this.show = show;
            this.speak = speak;
        }

        static Side of(int value) {
            return new Side(value, String.valueOf(value), String.valueOf(value));
        }
    }

    /**
     * 生成一个加/减表达式，<b>结果严格不超过 bound</b>。
     *
     * @param bound 结果上限（也是操作数上限）
     */
    private Side expression(SeedRandom rnd, int bound) {
        // a 取到 bound-1，保证 bound-a ≥ 1，b 至少能取 1 且结果不越界
        int a = rnd.nextInt(1, bound - 1);
        boolean plus = rnd.nextBoolean();
        int b;
        if (plus) {
            b = rnd.nextInt(1, Math.max(1, bound - a));
            if (a + b > bound) {
                b = Math.max(1, bound - a);
            }
        } else {
            b = rnd.nextInt(1, a);
        }
        int result = plus ? a + b : a - b;
        String show = a + (plus ? " + " : " − ") + b;
        String speak = a + (plus ? " 加 " : " 减 ") + b;
        return new Side(result, show, speak);
    }
}
