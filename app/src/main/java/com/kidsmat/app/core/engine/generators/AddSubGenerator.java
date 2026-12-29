package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 加减法生成器（题型：add_sub）。
 * <p>
 * 难度梯度：
 * <ul>
 *     <li>L1：10 以内加减，无退位；</li>
 *     <li>L2：20 以内加减，无退位；</li>
 *     <li>L3：100 以内加减，无进退位；</li>
 *     <li>L4：100 以内加减，含进退位；</li>
 *     <li>L5：两步混合运算（a+b-c）。</li>
 * </ul>
 */
public class AddSubGenerator implements QuestionGenerator {

    @Override
    public String id() {
        return "add_sub";
    }

    @Override
    public String displayName() {
        return "加减法";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        String expression;
        String speech;
        int answer;
        String hint;

        switch (clamp(level)) {
            case 1: {
                // 10 以内：加法或不过 10 的减法
                int a = rnd.nextInt(1, 9);
                boolean plus = rnd.nextBoolean();
                int b = plus ? rnd.nextInt(1, 10 - a) : rnd.nextInt(1, a);
                answer = plus ? a + b : a - b;
                expression = a + (plus ? " + " : " − ") + b;
                speech = a + (plus ? " 加 " : " 减 ") + b + "，等于几？";
                hint = plus ? "先数到 " + a + "，再往后数 " + b + " 个" : "从 " + a + " 往前数 " + b + " 个";
                break;
            }
            case 2: {
                // 20 以内，无退位减法
                int a = rnd.nextInt(10, 20);
                int b = rnd.nextInt(1, 9);
                if (rnd.nextBoolean()) {
                    answer = a + b;
                    expression = a + " + " + b;
                    speech = a + " 加 " + b + "，等于几？";
                    hint = "先凑十：" + a + " 加 " + (10 - a % 10) + " 得整十，再加剩下的";
                } else {
                    b = Math.min(b, a % 10 == 0 ? b : a % 10); // 避免退位
                    answer = a - b;
                    expression = a + " − " + b;
                    speech = a + " 减 " + b + "，等于几？";
                    hint = "先减个位，不用借位";
                }
                break;
            }
            case 3: {
                // 100 以内，无进退位
                int a1 = rnd.nextInt(1, 8) * 10 + rnd.nextInt(1, 8);
                boolean plus = rnd.nextBoolean();
                int b1 = plus ? rnd.nextInt(1, 9) : rnd.nextInt(1, a1 % 10);
                answer = plus ? a1 + b1 : a1 - b1;
                expression = a1 + (plus ? " + " : " − ") + b1;
                speech = a1 + (plus ? " 加 " : " 减 ") + b1 + "，等于几？";
                hint = "十位和个位分开算，不用进位";
                break;
            }
            case 4: {
                // 100 以内，含进退位
                boolean plus = rnd.nextBoolean();
                int a2 = rnd.nextInt(11, 79);
                int b2;
                if (plus) {
                    // a2 ≤ 79 保证 b2∈[11,99-a2] 中存在个位可进位的解，避免死循环
                    b2 = rnd.nextInt(11, 99 - a2);
                    // 确保个位相加进位
                    while ((a2 % 10) + (b2 % 10) < 10) {
                        b2 = rnd.nextInt(11, 99 - a2);
                    }
                    answer = a2 + b2;
                    expression = a2 + " + " + b2;
                    speech = a2 + " 加 " + b2 + "，等于几？";
                    hint = "个位相加满十，向十位进一";
                } else {
                    // a2 个位为 9 时不存在借位解（b%10 最大 8 < 9），排除避免死循环
                    while (a2 % 10 == 9) {
                        a2 = rnd.nextInt(21, 99);
                    }
                    b2 = rnd.nextInt(11, a2 - 1);
                    // 确保个位需要借位
                    while (a2 % 10 >= b2 % 10) {
                        b2 = rnd.nextInt(11, a2 - 1);
                    }
                    answer = a2 - b2;
                    expression = a2 + " − " + b2;
                    speech = a2 + " 减 " + b2 + "，等于几？";
                    hint = "个位不够减，向十位借一";
                }
                break;
            }
            default: {
                // L5：两步混合 a + b − c
                int a3 = rnd.nextInt(10, 40);
                int b3 = rnd.nextInt(5, 30);
                int c3 = rnd.nextInt(5, a3 + b3 - 1);
                answer = a3 + b3 - c3;
                expression = a3 + " + " + b3 + " − " + c3;
                speech = a3 + " 加 " + b3 + " 再减 " + c3 + "，等于几？";
                hint = "从左往右，先算前两个数";
                break;
            }
        }

        List<String> options = buildOptions(rnd, String.valueOf(answer),
                clamp(level) <= 1 ? 10 : (clamp(level) == 2 ? 20 : (clamp(level) <= 4 ? 99 : 70)));
        return new Question(id(), level, expression + " = ?", speech, options,
                String.valueOf(answer), hint);
    }

    /** 围绕正确答案构造 4 个数值选项（不限制上限）。 */
    static List<String> buildOptions(SeedRandom rnd, String answer) {
        return buildOptions(rnd, answer, Integer.MAX_VALUE);
    }

    /**
     * 围绕正确答案构造 4 个数值选项。
     *
     * @param max 选项上限（题型的数值范围，如 10 以内加法传 10），
     *            干扰项与正确答案都不允许超出，避免"10 以内加法出现 12"这类逻辑瑕疵
     */
    static List<String> buildOptions(SeedRandom rnd, String answer, int max) {
        return buildOptions(rnd, answer, 0, max);
    }

    /**
     * 围绕正确答案构造 4 个数值选项（带下界）。
     * <p>
     * 下界用于防止"第 0 个"这类无意义干扰项：序数题应传 min=1。
     *
     * @param min 选项下界（含）
     * @param max 选项上界（含）
     */
    static List<String> buildOptions(SeedRandom rnd, String answer, int min, int max) {
        int ans = Integer.parseInt(answer);
        if (max < min) {
            max = min;
        }
        java.util.Set<Integer> pool = new java.util.LinkedHashSet<>();
        pool.add(ans);
        int[] deltas = {-3, -2, -1, 1, 2, 3, 10, -10};
        int guard = 0;
        while (pool.size() < 4 && guard++ < 50) {
            int candidate = ans + deltas[rnd.nextInt(deltas.length)];
            if (candidate >= min && candidate <= max && candidate != ans) {
                pool.add(candidate);
            }
        }
        // 兜底：答案贴边时按距离递增补齐近邻
        int step = 1;
        while (pool.size() < 4 && step <= max) {
            int hi = ans + step;
            if (hi <= max && !pool.contains(hi)) {
                pool.add(hi);
            }
            int lo = ans - step;
            if (lo >= min && !pool.contains(lo)) {
                pool.add(lo);
            }
            step++;
        }
        List<String> options = new ArrayList<>();
        for (int v : pool) {
            options.add(String.valueOf(v));
        }
        return rnd.shuffle(options);
    }

    static int clamp(int level) {
        return Math.max(1, Math.min(5, level));
    }
}
