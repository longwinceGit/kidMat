package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.List;

/**
 * 算式填空生成器（题型：missing_number）。
 * <p>
 * 缺数形式随难度变化：L1~L2 末位缺数 → L3~L4 首位缺数 →
 * L5 减法缺减数（□ = a − c 的逆向思维）。
 */
public class MissingNumberGenerator implements QuestionGenerator {

    private static final String BLANK = "□";

    @Override
    public String id() {
        return "missing_number";
    }

    @Override
    public String displayName() {
        return "算式填空";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        int bound = lv <= 2 ? 10 : 20;
        String expression;
        String answer;
        String speech;
        String hint;

        switch (lv) {
            case 1:
            case 2: {
                // □ + a = c 或 a + □ = c（末位缺数）
                int c = rnd.nextInt(3, bound);
                int a = rnd.nextInt(1, c - 1);
                answer = String.valueOf(c - a);
                boolean front = lv == 2 && rnd.nextBoolean();
                expression = front ? BLANK + " + " + a + " = " + c : a + " + " + BLANK + " = " + c;
                speech = "几" + " 加 " + a + " 等于 " + c + "？";
                hint = "想：几加 " + a + " 会变成 " + c + "？";
                break;
            }
            case 3:
            case 4: {
                // a − □ = c（a 不超过 bound，保证 20 以内语义）
                int a = rnd.nextInt(5, bound);
                int c = rnd.nextInt(1, a - 1);
                answer = String.valueOf(a - c);
                expression = a + " − " + BLANK + " = " + c;
                speech = a + " 减几等于 " + c + "？";
                hint = "想：" + a + " 减去多少还剩 " + c + "？";
                break;
            }
            default: {
                // L5：被减数缺失（□ − b = c），两条逆运算合一，结果不超 20
                int b = rnd.nextInt(2, 9);
                int c = rnd.nextInt(2, 9);
                answer = String.valueOf(b + c);
                expression = BLANK + " − " + b + " = " + c;
                speech = "几减 " + b + " 等于 " + c + "？";
                hint = "想：" + c + " 加上 " + b + " 就是那个数";
                break;
            }
        }

        List<String> options = AddSubGenerator.buildOptions(
                rnd, answer, lv <= 2 ? 10 : 20);
        return new Question(id(), lv, expression, speech, options, answer, hint);
    }
}
