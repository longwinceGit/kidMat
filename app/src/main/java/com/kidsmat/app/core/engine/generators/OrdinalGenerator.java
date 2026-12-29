package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 序数生成器（题型：ordinal）——幼小衔接「第几个」核心经验。
 * <p>
 * 大班幼儿能点数却常常分不清「几个」和「第几个」，本题型专门打通这层：
 * <ul>
 *     <li>L1：5 个物体中找出特殊的一个，从左往右数第几；</li>
 *     <li>L2：6 个不同物体，问"从左数第 N 个是什么"（序数 → 物体）；</li>
 *     <li>L3：同 L1 但改为<b>从右往左</b>数（方向反转，易错点）；</li>
 *     <li>L4：排队情境，已知第几名求前面有几人（序数与基数的转换）；</li>
 *     <li>L5：前后两个序数求总人数（前第 A + 后第 B − 1）。</li>
 * </ul>
 * 题面用 emoji 直接把"一排物体"画出来，符合 5~6 岁以直观形象思维为主的特点。
 */
public class OrdinalGenerator implements QuestionGenerator {

    /** 图形/物品池（均为一排摆放不歧义的单个字符宽 emoji）。 */
    private static final String[] ITEMS = {"🍎", "🍌", "🍇", "🍓", "🐰", "🐱", "🐶", "🐟", "⭐", "🌸"};

    @Override
    public String id() {
        return "ordinal";
    }

    @Override
    public String displayName() {
        return "第几个";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        switch (lv) {
            case 1:
                return rowQuestion(rnd, lv, 5, false);
            case 2:
                return whichItem(rnd, lv);
            case 3:
                return rowQuestion(rnd, lv, 6, true);
            case 4: {
                // 排队：从前面数第 N 个，前面有几人（N-1）
                int pos = rnd.nextInt(3, 8);
                int answer = pos - 1;
                List<String> options = AddSubGenerator.buildOptions(
                        rnd, String.valueOf(answer), 1, 10);
                return new Question(id(), lv,
                        "小朋友排队，小明从前面数是第 " + pos + " 个。\n小明前面有几个人？",
                        "小朋友排队，小明从前面数是第 " + pos + " 个，他前面有几个人？",
                        options, String.valueOf(answer),
                        "第 " + pos + " 个的前面，就是 " + pos + " 减 1 个人");
            }
            default: {
                // 前后两个序数求总数：前第 A、后第 B → A + B - 1
                int front = rnd.nextInt(2, 5);
                int back = rnd.nextInt(2, 4);
                int answer = front + back - 1;
                List<String> options = AddSubGenerator.buildOptions(
                        rnd, String.valueOf(answer), 1, 12);
                return new Question(id(), lv,
                        "小朋友排队，小红从前面数是第 " + front + " 个，"
                                + "从后面数是第 " + back + " 个。\n这一队一共有几个人？",
                        "小红从前面数是第 " + front + " 个，从后面数是第 " + back
                                + " 个，这一队一共有几个人？",
                        options, String.valueOf(answer),
                        "小红被数了两次，要把多数的 1 个减掉");
            }
        }
    }

    /** L1 / L3：一排相同物体中混入一个特殊物体，问它排第几。 */
    private Question rowQuestion(SeedRandom rnd, int lv, int count, boolean fromRight) {
        int specialIdx = rnd.nextInt(ITEMS.length);
        int otherIdx = (specialIdx + 1 + rnd.nextInt(ITEMS.length - 1)) % ITEMS.length;
        String special = ITEMS[specialIdx];
        String other = ITEMS[otherIdx];

        // 特殊物体的位置（1 起），避免太靠边导致"一眼看出"失去练习价值
        int pos = rnd.nextInt(2, count - 1);

        StringBuilder row = new StringBuilder();
        for (int i = 1; i <= count; i++) {
            row.append(i == pos ? special : other);
        }
        int answer = fromRight ? count - pos + 1 : pos;
        String direction = fromRight ? "从右边数" : "从左边数";
        String name = nameOf(special);
        List<String> options = AddSubGenerator.buildOptions(
                rnd, String.valueOf(answer), 1, count);

        return new Question(id(), lv,
                row + "\n" + direction + "，" + special + " 排第几个？",
                direction + "，" + name + "排第几个？",
                options, String.valueOf(answer),
                direction + "，一个一个点着数");
    }

    /** L2：一排不同物体，问第 N 个是什么（序数 → 物体，与 L1 方向相反）。 */
    private Question whichItem(SeedRandom rnd, int lv) {
        int count = 6;
        List<String> picked = new ArrayList<>();
        while (picked.size() < count) {
            String item = ITEMS[rnd.nextInt(ITEMS.length)];
            if (!picked.contains(item)) {
                picked.add(item);
            }
        }
        int pos = rnd.nextInt(2, count - 1);
        String answer = picked.get(pos - 1);

        List<String> options = new ArrayList<>();
        options.add(answer);
        for (String item : picked) {
            if (options.size() >= 4) {
                break;
            }
            if (!options.contains(item)) {
                options.add(item);
            }
        }

        return new Question(id(), lv,
                String.join("", picked) + "\n从左往右数，第 " + pos + " 个是什么？",
                "从左往右数，第 " + pos + " 个是什么？",
                rnd.shuffle(options), answer,
                "从左往右一个一个数到第 " + pos + " 个");
    }

    /** emoji → 朗读用名称（TTS 不朗读 emoji，需转成中文）。 */
    static String nameOf(String emoji) {
        switch (emoji) {
            case "🍎": return "苹果";
            case "🍌": return "香蕉";
            case "🍇": return "葡萄";
            case "🍓": return "草莓";
            case "🍊": return "橘子";
            case "🍉": return "西瓜";
            case "🐰": return "小兔子";
            case "🐱": return "小猫";
            case "🐶": return "小狗";
            case "🐟": return "小鱼";
            case "⭐": return "星星";
            case "🌸": return "花朵";
            default: return "图形";
        }
    }
}
