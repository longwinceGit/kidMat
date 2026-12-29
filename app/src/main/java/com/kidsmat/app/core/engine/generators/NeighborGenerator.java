package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 相邻数与单双数生成器（题型：neighbor）——幼小衔接「数序感」核心经验。
 * <p>
 * 一年级上册「11~20 各数的认识」要求孩子掌握数的顺序、相邻数、单双数，
 * 大班阶段则以 10 以内数序启蒙。难度梯度：
 * <ul>
 *     <li>L1：10 以内，求前一个数；</li>
 *     <li>L2：20 以内，求后一个数；</li>
 *     <li>L3：两数之间夹着的数（如 8 和 10 中间是几）；</li>
 *     <li>L4：单双数（奇偶）判别；</li>
 *     <li>L5：倒数/接数（从 10 倒着数第 3 个是几）。</li>
 * </ul>
 */
public class NeighborGenerator implements QuestionGenerator {

    @Override
    public String id() {
        return "neighbor";
    }

    @Override
    public String displayName() {
        return "相邻数";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        List<String> options;
        String answer;
        String title;
        String speech;
        String hint;

        switch (lv) {
            case 1: {
                int n = rnd.nextInt(3, 10);
                answer = String.valueOf(n - 1);
                title = n + " 的前面一个数是几？";
                speech = n + " 的前面一个数是几？";
                hint = "往前数一个：" + (n - 1) + "、" + n;
                options = AddSubGenerator.buildOptions(rnd, answer, 1, 10);
                break;
            }
            case 2: {
                int n = rnd.nextInt(6, 19);
                answer = String.valueOf(n + 1);
                title = n + " 的后面一个数是几？";
                speech = n + " 的后面一个数是几？";
                hint = "往后数一个：" + n + "、" + (n + 1);
                options = AddSubGenerator.buildOptions(rnd, answer, 1, 20);
                break;
            }
            case 3: {
                int n = rnd.nextInt(3, 18);
                answer = String.valueOf(n + 1);
                title = n + " 和 " + (n + 2) + " 中间的数是几？";
                speech = n + " 和 " + (n + 2) + " 中间夹着的数是几？";
                hint = "排在 " + n + " 后面、" + (n + 2) + " 前面的那个数";
                options = AddSubGenerator.buildOptions(rnd, answer, 1, 20);
                break;
            }
            case 4: {
                // 单双数：只放 1 个双数作为正确答案，其余均为单数
                boolean askEven = rnd.nextBoolean();
                int correct = askEven ? rnd.nextInt(1, 5) * 2 : rnd.nextInt(0, 4) * 2 + 1;
                List<String> pool = new ArrayList<>();
                pool.add(String.valueOf(correct));
                int guard = 0;
                while (pool.size() < 4 && guard++ < 60) {
                    int cand = rnd.nextInt(1, 12);
                    boolean even = cand % 2 == 0;
                    if (even != askEven && !pool.contains(String.valueOf(cand))) {
                        pool.add(String.valueOf(cand));
                    }
                }
                answer = String.valueOf(correct);
                title = "下面哪个是" + (askEven ? "双数" : "单数") + "？";
                speech = "下面四个数里，哪一个是" + (askEven ? "双数" : "单数") + "？";
                hint = askEven ? "能两个两个分完、正好配对的数是双数"
                        : "两个两个分，最后多出一个的是单数";
                options = rnd.shuffle(pool);
                break;
            }
            default: {
                // 倒数：从 start 倒着数第 k 个
                int start = rnd.nextInt(7, 12);
                int k = rnd.nextInt(2, 4);
                int value = start - k + 1;
                answer = String.valueOf(value);
                title = "从 " + start + " 开始倒着数，第 " + k + " 个数是几？";
                speech = "从 " + start + " 开始倒着数，" + k + " 个 数 是几？";
                hint = "倒着数：" + start + "、" + (start - 1) + "、" + (start - 2) + "……";
                options = AddSubGenerator.buildOptions(rnd, answer, 1, 12);
                break;
            }
        }

        return new Question(id(), lv, title, speech, options, answer, hint);
    }
}
