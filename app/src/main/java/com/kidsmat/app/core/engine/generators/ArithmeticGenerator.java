package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.List;

/**
 * 专项加减法生成器：按「数值范围 × 加/减」组合出四个独立题型。
 * <p>
 * 实例化组合（由 QuestionEngine 注册四个实例）：
 * <ul>
 *     <li>10 以内加法 / 10 以内减法；</li>
 *     <li>20 以内加法 / 20 以内减法。</li>
 * </ul>
 * 范围硬约束：<b>结果与所有选项均不超过题型上限</b>（10 以内题型 ≤10，20 以内题型 ≤20）。
 * <p>
 * 难度语义（每题型内部 L1~L5）：
 * <ul>
 *     <li>L1：和/被减数控制在 5 以内（10 题型）或 15 以内不进退位（20 题型）；</li>
 *     <li>L2：范围内普通加减（不进位/不退位）；</li>
 *     <li>L3~L4：20 题型强制练<b>进位加法 / 退位减法</b>（重点难点）；</li>
 *     <li>L5：逆向缺项（□ + b = c / a − □ = c）。</li>
 * </ul>
 */
public class ArithmeticGenerator implements QuestionGenerator {

    private final boolean addition;
    private final int bound;
    private final String id;
    private final String name;

    /**
     * @param addition true 加法 / false 减法
     * @param bound    和/被减数上限（10 或 20）
     */
    public ArithmeticGenerator(boolean addition, int bound) {
        this.addition = addition;
        this.bound = bound;
        this.id = (addition ? "add_" : "sub_") + bound;
        this.name = bound + "以内" + (addition ? "加法" : "减法");
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return name;
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        return addition ? generateAdd(rnd, lv) : generateSub(rnd, lv);
    }

    // ------------------------------------------------------------------
    // 加法
    // ------------------------------------------------------------------

    private Question generateAdd(SeedRandom rnd, int lv) {
        int a;
        int b;
        String hint;

        if (bound == 10) {
            if (lv == 5) {
                // L5：范围内逆向缺项 □ + b = c（c ≤ 10）
                int c = rnd.nextInt(5, 10);
                int fixed = rnd.nextInt(1, c - 1);
                int answer = c - fixed;
                List<String> options = AddSubGenerator.buildOptions(
                        rnd, String.valueOf(answer), bound);
                return new Question(id(), lv,
                        "□ + " + fixed + " = " + c,
                        "几加 " + fixed + " 等于 " + c + "？",
                        options, String.valueOf(answer),
                        "用 " + c + " 减 " + fixed + " 就能算出来");
            }
            int maxSum = lv == 1 ? 5 : 10;
            a = rnd.nextInt(1, maxSum - 1);
            b = rnd.nextInt(1, maxSum - a); // b ≤ maxSum-a，保证和 ≤ maxSum
            hint = "先数到 " + a + "，再往后数 " + b + " 个";
        } else {
            if (lv == 5) {
                // L5：缺加数逆向 □ + b = c（c ≤ 20）
                int c = rnd.nextInt(11, 20);
                int fixed = rnd.nextInt(2, c - 1);
                int answer = c - fixed;
                List<String> options = AddSubGenerator.buildOptions(
                        rnd, String.valueOf(answer), bound);
                return new Question(id(), lv,
                        "□ + " + fixed + " = " + c,
                        "几加 " + fixed + " 等于 " + c + "？",
                        options, String.valueOf(answer),
                        "用 " + c + " 减 " + fixed + " 就能算出来");
            }
            if (lv == 1) {
                // 15 以内不进位：直接构造个位和 <10 的组合（避免 while 死循环）
                a = rnd.nextInt(5, 13);
                // a 个位为 9 时任何 b≥1 都会进位，排除
                while (a % 10 == 9) {
                    a = rnd.nextInt(5, 13);
                }
                // b 同时满足：a+b ≤ 15 且 个位和 ≤9
                b = rnd.nextInt(1, Math.max(1, Math.min(15 - a, 9 - a % 10)));
                hint = "个位相加不满十，不用进位";
            } else if (lv == 2) {
                a = rnd.nextInt(5, 19);
                // b ≤ 20-a，保证和不超过 20
                b = rnd.nextInt(1, Math.max(1, 20 - a));
                hint = "先凑十，再加剩下的";
            } else {
                // L3~L4：进位加法专项：个位相加必须满十，且和 ≤ 20
                // 整十数（个位 0）永远无法进位，排除避免死循环
                a = rnd.nextInt(5, 18);
                while (a % 10 == 0) {
                    a = rnd.nextInt(5, 18);
                }
                b = rnd.nextInt(2, Math.max(3, 20 - a));
                while (a % 10 + b % 10 < 10 || a + b > 20) {
                    b = rnd.nextInt(2, Math.max(3, 20 - a));
                }
                hint = "个位相加满十，向十位进一";
            }
            a = Math.min(a, 19);
            b = Math.min(b, 20 - a);
        }

        int answer = a + b;
        List<String> options = AddSubGenerator.buildOptions(
                rnd, String.valueOf(answer), bound);
        String title = a + " + " + b + " = ?";
        String speech = a + " 加 " + b + "，等于几？";
        return new Question(id(), lv, title, speech, options, String.valueOf(answer), hint);
    }

    // ------------------------------------------------------------------
    // 减法
    // ------------------------------------------------------------------

    private Question generateSub(SeedRandom rnd, int lv) {
        int a;
        int b;
        String hint;

        if (bound == 10) {
            if (lv == 5) {
                // L5：范围内逆向缺减数 a − □ = c（a ≤ 10）
                int a5 = rnd.nextInt(4, 10);
                int c = rnd.nextInt(1, a5 - 1);
                int answer = a5 - c;
                List<String> options = AddSubGenerator.buildOptions(
                        rnd, String.valueOf(answer), bound);
                return new Question(id(), lv,
                        a5 + " − □ = " + c,
                        a5 + " 减几等于 " + c + "？",
                        options, String.valueOf(answer),
                        "想：" + a5 + " 减去多少还剩 " + c + "？");
            }
            int maxMin = lv == 1 ? 5 : 10;
            a = rnd.nextInt(2, maxMin);
            b = rnd.nextInt(1, a - 1);
            hint = "从 " + a + " 往前数 " + b + " 个";
        } else {
            if (lv == 5) {
                // L5：缺减数逆向 a − □ = c（a ≤ 20）
                int a5 = rnd.nextInt(11, 20);
                int c = rnd.nextInt(2, a5 - 1);
                int answer = a5 - c;
                List<String> options = AddSubGenerator.buildOptions(
                        rnd, String.valueOf(answer), bound);
                return new Question(id(), lv,
                        a5 + " − □ = " + c,
                        a5 + " 减几等于 " + c + "？",
                        options, String.valueOf(answer),
                        "想：" + a5 + " 减去多少还剩 " + c + "？");
            }
            if (lv == 1) {
                // 15 以内不退位：b ≤ 个位，保证不需要借位
                a = rnd.nextInt(11, 15);
                b = rnd.nextInt(1, Math.max(1, a % 10));
                hint = "先减个位，不用借位";
            } else if (lv == 2) {
                // 20 以内不退位：排除整十数（20−b 必然借位），b ≤ 个位保证不退位
                a = rnd.nextInt(11, 19);
                b = rnd.nextInt(1, Math.max(1, a % 10));
                hint = "十位和个位分开减";
            } else {
                // L3~L4：退位减法专项：个位不够减，必须借位
                // a 个位为 9 时不存在借位解（b%10 最大 8 < 9），排除避免死循环
                a = rnd.nextInt(11, 20);
                while (a % 10 == 9) {
                    a = rnd.nextInt(11, 20);
                }
                b = rnd.nextInt(2, Math.max(3, Math.min(18, a - 1)));
                while (a % 10 >= b % 10) {
                    b = rnd.nextInt(2, Math.max(3, Math.min(18, a - 1)));
                }
                hint = "个位不够减，向十位借一";
            }
        }

        int answer = a - b;
        List<String> options = AddSubGenerator.buildOptions(
                rnd, String.valueOf(answer), bound);
        String title = a + " − " + b + " = ?";
        String speech = a + " 减 " + b + "，等于几？";
        return new Question(id(), lv, title, speech, options, String.valueOf(answer), hint);
    }
}
