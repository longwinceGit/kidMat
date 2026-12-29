package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 分类统计生成器（题型：classify）——幼小衔接「分类与统计」核心经验。
 * <p>
 * 分类是逻辑思维的起点：先会按一个标准把物体分堆，才谈得上统计和比较。
 * 难度梯度：
 * <ul>
 *     <li>L1：找出"不是同一类"的那一个（按类别属性分类）；</li>
 *     <li>L2：两类混合，判断哪种最多；</li>
 *     <li>L3：两类混合，求两类相差几个；</li>
 *     <li>L4：水果与动物混合，只数其中一类（排除干扰）；</li>
 *     <li>L5：三行统计图，求总数或最多与最少之差。</li>
 * </ul>
 */
public class ClassifyGenerator implements QuestionGenerator {

    private static final String[] FRUIT = {"🍎", "🍌", "🍇", "🍓", "🍊"};
    private static final String[] ANIMAL = {"🐰", "🐱", "🐶", "🐟"};

    @Override
    public String id() {
        return "classify";
    }

    @Override
    public String displayName() {
        return "分类统计";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);

        if (lv == 1) {
            // 三个同类 + 一个异类，找出不同类的那一个
            boolean fruitIsSame = rnd.nextBoolean();
            String[] samePool = fruitIsSame ? FRUIT : ANIMAL;
            String[] otherPool = fruitIsSame ? ANIMAL : FRUIT;
            List<String> options = new ArrayList<>();
            int guard = 0;
            while (options.size() < 3 && guard++ < 40) {
                String item = samePool[rnd.nextInt(samePool.length)];
                if (!options.contains(item)) {
                    options.add(item);
                }
            }
            String odd = otherPool[rnd.nextInt(otherPool.length)];
            if (options.contains(odd)) {
                odd = otherPool[0];
            }
            options.add(odd);
            String category = fruitIsSame ? "水果" : "动物";
            return new Question(id(), lv,
                    "下面哪个不是" + category + "？",
                    "下面四个里面，哪一个不是" + category + "？",
                    rnd.shuffle(options), odd,
                    "其他三个都是" + category + "，只有它不是");
        }

        if (lv == 5) {
            // 三行统计图：求总数 或 最多与最少之差
            int c1 = rnd.nextInt(2, 4);
            int c2 = c1 + rnd.nextInt(1, 2);
            int c3 = Math.min(9, c2 + rnd.nextInt(1, 3));
            boolean askTotal = rnd.nextBoolean();
            int answer = askTotal ? c1 + c2 + c3 : c3 - c1;
            String title = row("🍎", c1) + "\n" + row("🍌", c2) + "\n" + row("🍇", c3)
                    + "\n" + (askTotal ? "一共有几个水果？" : "最多的比最少的多几个？");
            List<String> options = AddSubGenerator.buildOptions(
                    rnd, String.valueOf(answer), 0, 20);
            return new Question(id(), lv, title,
                    "苹果 " + c1 + " 个，香蕉 " + c2 + " 个，葡萄 " + c3 + " 个，"
                            + (askTotal ? "一共有几个水果？" : "最多的比最少的多几个？"),
                    options, String.valueOf(answer),
                    askTotal ? "三行合起来，就是全部的水果" : "先找出最多和最少的，再相减");
        }

        // L2~L4：两类混合
        int small = rnd.nextInt(2, 4);
        int diff = lv == 2 ? rnd.nextInt(2, 4) : rnd.nextInt(1, 3);
        int big = small + diff;
        String fruit = FRUIT[rnd.nextInt(FRUIT.length)];
        String animal = ANIMAL[rnd.nextInt(ANIMAL.length)];
        String fruitName = OrdinalGenerator.nameOf(fruit);
        String animalName = OrdinalGenerator.nameOf(animal);

        if (lv == 4) {
            // 只数水果，动物是干扰项
            List<String> pool = new ArrayList<>();
            for (int i = 0; i < big; i++) {
                pool.add(fruit);
            }
            for (int i = 0; i < small; i++) {
                pool.add(animal);
            }
            List<String> shuffled = rnd.shuffle(pool);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < shuffled.size(); i++) {
                if (i > 0) {
                    sb.append(' '); // 空格分隔，避免图形挤在一起看不清
                }
                sb.append(shuffled.get(i));
            }
            String answer = String.valueOf(big);
            List<String> options = AddSubGenerator.buildOptions(rnd, answer, 1, 12);
            return new Question(id(), lv,
                    sb + "\n一共有几个" + fruitName + "？",
                    "图里有" + fruitName + "还有" + animalName + "，一共有几个" + fruitName + "？",
                    options, answer,
                    "只数" + fruitName + "，别把" + animalName + "数进去");
        }

        // L2：哪种最多；L3：多几个
        String title = row(fruit, big) + "\n" + row(animal, small);
        if (lv == 2) {
            String answer = fruitName + " 多";
            List<String> options = new ArrayList<>();
            options.add(answer);
            options.add(animalName + " 多");
            options.add("一样多");
            return new Question(id(), lv, title + "\n哪种多？",
                    fruitName + "有 " + big + " 个，" + animalName + "有 " + small + " 个，哪种多？",
                    rnd.shuffle(options), answer,
                    "一个对一个配起来，看看谁剩下");
        }
        String answer = String.valueOf(diff);
        List<String> options = AddSubGenerator.buildOptions(rnd, answer, 1, 9);
        return new Question(id(), lv, title + "\n" + fruit + " 比 " + animal + " 多几个？",
                fruitName + "有 " + big + " 个，" + animalName + "有 " + small
                        + " 个，" + fruitName + "比" + animalName + "多几个？",
                options, answer,
                "先分类数清楚，再相减");
    }

    private static String row(String item, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append(item);
        }
        return sb.toString();
    }
}
