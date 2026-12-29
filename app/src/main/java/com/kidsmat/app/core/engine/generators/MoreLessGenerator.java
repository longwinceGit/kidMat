package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 比多少生成器（题型：more_less）——幼小衔接「一一对应比较」核心经验。
 * <p>
 * 与 {@link CompareGenerator} 的数字比大小不同，本题型比的是<b>看得见的量</b>，
 * 训练孩子用一一对应（配对）而不是数了再比的方式判断多少：
 * <ul>
 *     <li>L1：两行物品，判断哪种多（差 ≥2，结果明显）；</li>
 *     <li>L2：差 1~2，"多几个"；</li>
 *     <li>L3：差 3~5，数量更大；</li>
 *     <li>L4：逆向——少的再添几个就一样多（等量转换）；</li>
 *     <li>L5：三类物品，最多的比最少的多几个（双重比较）。</li>
 * </ul>
 */
public class MoreLessGenerator implements QuestionGenerator {

    /** 参与比较的物品（水果类，孩子日常熟悉）。 */
    private static final String[] ITEMS = {"🍎", "🍌", "🍇", "🍓", "🍊", "🍉"};

    @Override
    public String id() {
        return "more_less";
    }

    @Override
    public String displayName() {
        return "比多少";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        int idxA = rnd.nextInt(ITEMS.length);
        int idxB = (idxA + 1 + rnd.nextInt(ITEMS.length - 1)) % ITEMS.length;
        String a = ITEMS[idxA];
        String b = ITEMS[idxB];
        String nameA = OrdinalGenerator.nameOf(a);
        String nameB = OrdinalGenerator.nameOf(b);

        if (lv == 1) {
            // 差 ≥2，结果一眼可辨；随机决定上下哪行多，避免形成位置定式
            int small = rnd.nextInt(3, 5);
            int big = Math.min(9, small + rnd.nextInt(2, 4));
            boolean aIsMore = rnd.nextBoolean();
            int countA = aIsMore ? big : small;
            int countB = aIsMore ? small : big;
            String title = row(a, countA) + "\n" + row(b, countB) + "\n哪种多？";
            List<String> options = new ArrayList<>(Arrays.asList(
                    nameA + " 多", nameB + " 多", "一样多"));
            String answer = aIsMore ? nameA + " 多" : nameB + " 多";
            return new Question(id(), lv, title,
                    "上面有 " + countA + " 个" + nameA + "，下面有 " + countB
                            + " 个" + nameB + "，哪种多？",
                    rnd.shuffle(options), answer,
                    "一个对一个配起来，剩下的那种就多");
        }

        if (lv == 5) {
            // 三类：找最多与最少，求差
            int c1 = rnd.nextInt(2, 4);
            int c2 = c1 + rnd.nextInt(1, 2);
            int c3 = Math.min(9, c2 + rnd.nextInt(1, 3));
            int max = Math.max(c1, Math.max(c2, c3));
            int min = Math.min(c1, Math.min(c2, c3));
            int answer = max - min;
            List<String> options = AddSubGenerator.buildOptions(
                    rnd, String.valueOf(answer), 0, 8);
            String title = row("🍎", c1) + "\n" + row("🍌", c2) + "\n" + row("🍇", c3)
                    + "\n最多的比最少的多几个？";
            return new Question(id(), lv, title,
                    "苹果 " + c1 + " 个，香蕉 " + c2 + " 个，葡萄 " + c3
                            + " 个，最多的比最少的多几个？",
                    options, String.valueOf(answer),
                    "先找出最多的和最少的，再相减");
        }

        // L2~L4：两行数量比较
        int small = lv == 2 ? rnd.nextInt(3, 5) : rnd.nextInt(3, 5);
        int diff = lv == 2 ? rnd.nextInt(1, 2) : rnd.nextInt(3, 5);
        int big = small + diff;
        // 随机决定哪一行多，避免孩子形成"下面总比上面多"的思维定式
        boolean aIsMore = rnd.nextBoolean();
        int countA = aIsMore ? big : small;
        int countB = aIsMore ? small : big;
        String moreName = aIsMore ? nameA : nameB;
        String lessName = aIsMore ? nameB : nameA;
        String moreItem = aIsMore ? a : b;
        String lessItem = aIsMore ? b : a;

        String title = row(a, countA) + "\n" + row(b, countB);
        String speech;
        String answer;
        String hint;

        if (lv == 4) {
            // 逆向：少的再添几个就一样多
            answer = String.valueOf(diff);
            title += "\n" + lessItem + " 再添几个就和 " + moreItem + " 一样多？";
            speech = moreName + "有 " + big + " 个，" + lessName + "有 " + small
                    + " 个，" + lessName + "再添几个就一样多了？";
            hint = "把两种一个对一个配起来，缺几个就添几个";
            List<String> options = AddSubGenerator.buildOptions(
                    rnd, answer, 1, 8);
            return new Question(id(), lv, title, speech, options, answer, hint);
        }

        // L2 / L3：多几个
        answer = String.valueOf(diff);
        title += "\n" + moreItem + " 比 " + lessItem + " 多几个？";
        speech = moreName + "有 " + big + " 个，" + lessName + "有 " + small
                + " 个，" + moreName + "比" + lessName + "多几个？";
        hint = diff <= 2 ? "一个对一个配起来，看看多出几个"
                : "先数出两种各几个，再相减";
        List<String> options = AddSubGenerator.buildOptions(
                rnd, answer, 1, 9);
        return new Question(id(), lv, title, speech, options, answer, hint);
    }

    /** 把 n 个物品拼成一行。 */
    private static String row(String item, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(item);
        }
        return sb.toString();
    }
}
