package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.List;

/**
 * 生活数学场景生成器（生活数学模板化出题）。
 * <p>
 * 三个场景，全部算法生成、无静态题库：
 * <ul>
 *     <li>supermarket 超市购物：算总价、找零钱；</li>
 *     <li>share 分享时刻：分发食物后的数量变化；</li>
 *     <li>building 楼层电梯：上楼下楼算楼层。</li>
 * </ul>
 */
public class SceneGenerator implements QuestionGenerator {

    /** 场景 id：supermarket / share / building。 */
    private final String sceneId;

    public SceneGenerator(String sceneId) {
        this.sceneId = sceneId;
    }

    public String sceneId() {
        return sceneId;
    }

    @Override
    public String id() {
        return "scene_" + sceneId;
    }

    @Override
    public String displayName() {
        switch (sceneId) {
            case "share": return "分享时刻";
            case "building": return "楼层电梯";
            default: return "超市购物";
        }
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        int bound = lv <= 2 ? 10 : 20;
        String title;
        String answer;
        String hint;

        switch (sceneId) {
            case "share": {
                String[] foods = {"苹果", "饼干", "糖果", "草莓"};
                String food = foods[rnd.nextInt(foods.length)];
                int a = rnd.nextInt(6, bound - 2);
                if (rnd.nextBoolean()) {
                    // 加法：b ≤ bound-a（a ≤ bound-2 保证 b≥2 有解），结果不超范围
                    int b = rnd.nextInt(2, bound - a);
                    answer = String.valueOf(a + b);
                    title = "盘子里有 " + a + " 个" + food + "，妈妈又拿来 " + b
                            + " 个，现在盘子里有几个？";
                    hint = "拿来了就变多，用加法";
                } else {
                    int b = rnd.nextInt(2, Math.min(6, a - 1));
                    answer = String.valueOf(a - b);
                    title = "盘子里有 " + a + " 个" + food + "，分给了 " + b
                            + " 个小朋友，每人 1 个，还剩几个？";
                    hint = "每人分 1 个，分出去 " + b + " 个";
                }
                break;
            }
            case "building": {
                // 楼层收敛在 [3, bound]，保证加减后仍在范围内
                int floor = rnd.nextInt(3, bound);
                boolean up = floor < bound - 2 && rnd.nextBoolean();
                int steps;
                if (up) {
                    steps = rnd.nextInt(1, Math.max(1, Math.min(8, bound - floor)));
                    answer = String.valueOf(floor + steps);
                    title = "电梯到了 " + floor + " 楼，又往上了 " + steps
                            + " 层，现在到几楼了？";
                } else {
                    steps = rnd.nextInt(1, Math.max(1, floor - 2));
                    answer = String.valueOf(floor - steps);
                    title = "电梯到了 " + floor + " 楼，又往下了 " + steps
                            + " 层，现在到几楼了？";
                }
                hint = up ? "上楼越走越高，用加法" : "下楼越走越低，用减法";
                break;
            }
            default: {
                String[] goods = {"铅笔", "橡皮", "笔记本", "贴纸"};
                String good = goods[rnd.nextInt(goods.length)];
                int price = rnd.nextInt(2, bound);
                int qty = rnd.nextInt(2, 4);
                if (lv <= 2 || rnd.nextBoolean()) {
                    // 算总价（小数量重复加法，也即简单乘法感知）；总价收敛在 bound 内
                    while (price * qty > bound) {
                        price = rnd.nextInt(2, Math.max(3, bound / qty));
                    }
                    int total = price * qty;
                    answer = String.valueOf(total);
                    title = "一支" + good + " " + price + " 元，买 " + qty
                            + " 支一共要多少钱？";
                    hint = qty + " 个 " + price + " 加在一起：" + repeatSum(price, qty);
                } else {
                    int pay = price + rnd.nextInt(1, 10);
                    answer = String.valueOf(pay - price);
                    title = "一支" + good + " " + price + " 元，付了 " + pay
                            + " 元，应找回几元？";
                    hint = "付的钱减去花掉的钱";
                }
                break;
            }
        }

        List<String> options = AddSubGenerator.buildOptions(rnd, answer, Math.max(bound, 10));
        return new Question(id(), lv, title, title, options, answer, hint);
    }

    private static String repeatSum(int price, int qty) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < qty; i++) {
            if (i > 0) {
                sb.append(" + ");
            }
            sb.append(price);
        }
        return sb.toString();
    }
}
