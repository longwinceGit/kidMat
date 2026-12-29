package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 图形认识生成器（题型：shape）。
 * <p>
 * 难度梯度：L1~L3 识别形状名称（选项范围随难度扩大）；
 * L4~L5 数指定形状的数量。
 */
public class ShapeGenerator implements QuestionGenerator {

    private static final String[] SHAPES = {"●", "▲", "■", "★", "◆"};

    @Override
    public String id() {
        return "shape";
    }

    @Override
    public String displayName() {
        return "图形认识";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        if (lv <= 3) {
            // 名称识别：选项池随难度扩大
            int poolSize = Math.min(SHAPES.length, 2 + lv);
            String target = SHAPES[rnd.nextInt(poolSize)];
            String answer = nameOf(target);
            List<String> options = new ArrayList<>();
            options.add(answer);
            for (int i = 0; i < poolSize && options.size() < (lv <= 2 ? 3 : 4); i++) {
                String n = nameOf(SHAPES[i]);
                if (!options.contains(n)) {
                    options.add(n);
                }
            }
            return new Question(id(), lv, target,
                    "图中的图形是什么形状？", rnd.shuffle(options), answer,
                    "看看它有几条边、几个角");
        }

        // L4~L5：数指定形状
        int total = lv == 4 ? rnd.nextInt(8, 12) : rnd.nextInt(12, 16);
        String target = SHAPES[rnd.nextInt(SHAPES.length)];
        int targetCount = rnd.nextInt(Math.max(2, total / 3), total / 2);
        List<String> pool = new ArrayList<>();
        int otherIdx = 0;
        for (int i = 0; i < total; i++) {
            if (i < targetCount) {
                pool.add(target);
            } else {
                String other = SHAPES[(SHAPES.length + indexOf(target) + 1 + otherIdx++
                        % (SHAPES.length - 1)) % SHAPES.length];
                pool.add(other.equals(target) ? SHAPES[0] : other);
            }
        }
        String answer = String.valueOf(targetCount);
        String title = String.join(" ", rnd.shuffle(pool));
        return new Question(id(), lv, title,
                "数一数图中有几个" + nameOf(target) + "？",
                AddSubGenerator.buildOptions(rnd, answer, 20), answer,
                "找到一样的形状，一个一个数");
    }

    private static int indexOf(String s) {
        for (int i = 0; i < SHAPES.length; i++) {
            if (SHAPES[i].equals(s)) {
                return i;
            }
        }
        return 0;
    }

    static String nameOf(String shape) {
        switch (shape) {
            case "●": return "圆形";
            case "▲": return "三角形";
            case "■": return "正方形";
            case "★": return "五角星";
            default: return "菱形";
        }
    }
}
