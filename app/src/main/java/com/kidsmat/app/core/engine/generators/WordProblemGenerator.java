package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 应用题生成器（题型：word_problem）。
 * <p>
 * 场景模板 × 实体池 × 数量参数化生成，杜绝静态题库：
 * L1~L2 单步加减；L3~L4 含"又买又送"两步；L5 含多余条件干扰项。
 */
public class WordProblemGenerator implements QuestionGenerator {

    private static final String[] ENTITIES = {"苹果", "铅笔", "气球", "饼干", "积木", "糖果"};
    /** 与 ENTITIES 一一对应的量词（中文量词不能一律用"个"）。 */
    private static final String[] UNITS = {"个", "支", "个", "块", "块", "颗"};
    private static final String[] NAMES = {"小明", "小红", "小刚", "朵朵"};

    @Override
    public String id() {
        return "word_problem";
    }

    @Override
    public String displayName() {
        return "应用题";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        String who = NAMES[rnd.nextInt(NAMES.length)];
        int idx = rnd.nextInt(ENTITIES.length);
        String what = ENTITIES[idx];
        String unit = UNITS[idx];
        int bound = lv <= 2 ? 10 : 20;
        String title;
        String answer;
        String hint;

        if (lv <= 2) {
            int a = rnd.nextInt(2, bound - 1);
            if (rnd.nextBoolean()) {
                int b = rnd.nextInt(1, bound - a);
                answer = String.valueOf(a + b);
                title = who + "有 " + a + " " + unit + what + "，妈妈又买了 " + b + " " + unit
                        + "，一共有几" + unit + "？";
                hint = "买来了就变多，用加法";
            } else {
                int b = rnd.nextInt(1, a - 1);
                answer = String.valueOf(a - b);
                title = who + "有 " + a + " " + unit + what + "，送人了 " + b + " " + unit
                        + "，还剩几" + unit + "？";
                hint = "送走了就变少，用减法";
            }
        } else if (lv <= 4) {
            int a = rnd.nextInt(5, bound);
            int b = rnd.nextInt(2, 8);
            int c = rnd.nextInt(2, Math.min(8, a + b - 1));
            // 结果收敛在 bound（20）以内
            while (a + b - c > bound) {
                c = rnd.nextInt(2, Math.min(8, a + b - 1));
            }
            answer = String.valueOf(a + b - c);
            title = who + "有 " + a + " " + unit + what + "，先买了 " + b + " " + unit
                    + "，又送人 " + c + " " + unit + "，现在有几" + unit + "？";
            hint = "从左往右一步一步算";
        } else {
            // 含多余条件：先说一个用不上的数量
            int a = rnd.nextInt(10, 20);
            int b = rnd.nextInt(2, 8);
            int unused = rnd.nextInt(1, a);
            answer = String.valueOf(a - b);
            title = who + "有 " + a + " " + unit + what + "，其中 " + unused + " " + unit
                    + "是红色的，送人了 " + b + " " + unit + "，还剩几" + unit + "？";
            hint = "红色的数量用不上，只看送走了几个";
        }

        List<String> options = AddSubGenerator.buildOptions(rnd, answer, bound);
        return new Question(id(), lv, title, title, options, answer, hint);
    }
}
