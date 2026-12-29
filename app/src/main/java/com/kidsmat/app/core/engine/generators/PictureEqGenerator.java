package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 看图列式生成器（题型：picture_eq）——幼小衔接「图 → 式」转换核心经验。
 * <p>
 * 幼小衔接最容易被忽略的一步，是让孩子把「看见的事情」翻译成「算式」。
 * 本题型直接给情境图，选项是算式，训练的是<b>选择正确的关系</b>而不是算得快：
 * <ul>
 *     <li>L1：两部分合并，选加法算式；</li>
 *     <li>L2：原来的被拿走一部分，选减法算式；</li>
 *     <li>L3：已知总数和一部分，求另一部分（逆向选择减法）；</li>
 *     <li>L4：加减情境随机出现，需先判断"合起来"还是"拿走"；</li>
 *     <li>L5：两步变化（又来又走），选连加连减算式。</li>
 * </ul>
 * 干扰项只放两类：<b>算式本身成立但关系与图意不符</b>，或<b>关系对但结果差 1</b>。
 * 不出现"2−8=6"这种既不成立又不合图意的荒谬式子，避免孩子靠排除法蒙对。
 */
public class PictureEqGenerator implements QuestionGenerator {

    @Override
    public String id() {
        return "picture_eq";
    }

    @Override
    public String displayName() {
        return "看图列式";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        switch (lv) {
            case 1: {
                // 两部分合并，总数控制在 9 个以内（一行图能放下）
                int a = rnd.nextInt(2, 4);
                int b = rnd.nextInt(2, 9 - a);
                int sum = a + b;
                String title = row("🍎", a) + " ＋ " + row("🍎", b)
                        + "\n一共有几个🍎？应该用哪个算式？";
                return new Question(id(), lv, title,
                        "左边 " + a + " 个苹果，右边 " + b + " 个苹果，一共有几个？选出正确的算式",
                        options(rnd, eq(a, "+", b, sum),
                                eq(a, "+", b, sum + 1),     // 结果差 1
                                eq(sum, "−", b, a),         // 成立，但"一共"不该用减法
                                eq(sum, "−", a, b)),        // 成立，同上（方向不同）
                        eq(a, "+", b, sum),
                        "合起来、变多了，就用加法");
            }
            case 2: {
                int a = rnd.nextInt(5, 9);
                int b = rnd.nextInt(2, a - 2);
                int rest = a - b;
                String title = "原来有 " + row("🍓", a)
                        + "\n吃掉了 " + row("🍓", b) + "\n还剩几个？应该用哪个算式？";
                return new Question(id(), lv, title,
                        "原来有 " + a + " 个草莓，吃掉了 " + b + " 个，还剩几个？选出正确的算式",
                        options(rnd, eq(a, "−", b, rest),
                                eq(a, "−", b, rest + 1),    // 结果差 1
                                eq(a, "+", b, a + b),       // 成立，但"吃掉"不该用加法
                                eq(rest, "+", b, a)),       // 成立，但这是验算不是求解
                        eq(a, "−", b, rest),
                        "拿走了一部分、变少了，就用减法");
            }
            case 3: {
                int total = rnd.nextInt(6, 10);
                int part = rnd.nextInt(2, total - 2);
                int rest = total - part;
                String title = "一共有 " + row("🍇", total) + "\n左边 " + row("🍇", part)
                        + "，右边有几个？";
                return new Question(id(), lv, title,
                        "一共有 " + total + " 个葡萄，左边 " + part + " 个，右边有几个？选出正确的算式",
                        options(rnd, eq(total, "−", part, rest),
                                eq(total, "−", part, rest + 1),
                                eq(total, "+", part, total + part),
                                eq(total, "−", rest, part)),   // 成立，但求的是左边
                        eq(total, "−", part, rest),
                        "知道总数和一部分，求另一部分，用减法");
            }
            case 4: {
                int a = rnd.nextInt(4, 9);
                int b = rnd.nextInt(2, a - 2);
                if (rnd.nextBoolean()) {
                    int mid = a - b;
                    String title = "小明有 " + row("⭐", a) + "\n送给同学 " + row("⭐", b)
                            + "\n还剩几个？应该用哪个算式？";
                    return new Question(id(), lv, title,
                            "小明有 " + a + " 颗星星，送给同学 " + b + " 颗，还剩几个？选出正确的算式",
                            options(rnd, eq(a, "−", b, mid),
                                    eq(a, "−", b, mid + 1),
                                    eq(a, "+", b, a + b),
                                    eq(mid, "+", b, a)),
                            eq(a, "−", b, mid),
                            "送出去就是少了，用减法");
                }
                int sum = a + b;
                String title = "小明有 " + row("⭐", a) + "\n妈妈又给他 " + row("⭐", b)
                        + "\n现在有几个？应该用哪个算式？";
                return new Question(id(), lv, title,
                        "小明有 " + a + " 颗星星，妈妈又给他 " + b + " 颗，现在有几个？选出正确的算式",
                        options(rnd, eq(a, "+", b, sum),
                                eq(a, "+", b, sum + 1),
                                eq(a, "−", b, a - b),
                                eq(sum, "−", b, a)),
                        eq(a, "+", b, sum),
                        "又给他就是变多了，用加法");
            }
            default: {
                int a = rnd.nextInt(4, 7);
                int b = rnd.nextInt(2, 4);
                int c = rnd.nextInt(1, a + b - 1);
                while (c == b) {
                    c = rnd.nextInt(1, a + b - 1); // 避免与"先加后减"算式同构
                }
                int total = a + b - c;
                String title = "车上原来有 " + a + " 人，到站上来 " + b
                        + " 人，又下去 " + c + " 人。\n现在车上有几人？";
                return new Question(id(), lv, title,
                        "车上原来有 " + a + " 人，到站上来 " + b + " 人，又下去 "
                                + c + " 人，现在车上有几人？选出正确的算式",
                        options(rnd,
                                a + "+" + b + "−" + c + "=" + total,
                                a + "+" + b + "−" + c + "=" + (total + 1),
                                a + "+" + b + "+" + c + "=" + (a + b + c),
                                a + "−" + b + "+" + c + "=" + (a - b + c)),
                        a + "+" + b + "−" + c + "=" + total,
                        "上来用加法、下去用减法，按顺序算");
            }
        }
    }

    /** 拼一个算式文本（统一无空格，TV 上四个按钮并排也能放下）。 */
    private static String eq(int left, String op, int right, int result) {
        return left + op + right + "=" + result;
    }

    /** 组装 4 个算式选项（去重，保证干扰项不等于正确答案）。 */
    private static List<String> options(SeedRandom rnd, String correct, String... distractors) {
        List<String> list = new ArrayList<>();
        list.add(correct);
        for (String d : distractors) {
            if (!list.contains(d)) {
                list.add(d);
            }
        }
        return rnd.shuffle(list);
    }

    private static String row(String item, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(item);
        }
        return sb.toString();
    }
}
