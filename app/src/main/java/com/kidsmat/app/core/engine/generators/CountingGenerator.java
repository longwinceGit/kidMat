package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 数一数生成器（题型：counting）。
 * <p>
 * 难度梯度：L1 5 以内 → L2 10 以内 → L3~L4 10~20 分组摆放 →
 * L5 两种图形混合只数指定图形。
 */
public class CountingGenerator implements QuestionGenerator {

    private static final String[] DOTS = {"●", "▲", "■"};

    @Override
    public String id() {
        return "counting";
    }

    @Override
    public String displayName() {
        return "数一数";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        int count;
        String target;
        String targetName;
        String speech;

        switch (lv) {
            case 1:
                count = rnd.nextInt(2, 5);
                target = DOTS[rnd.nextInt(DOTS.length)];
                targetName = "图形";
                break;
            case 2:
                count = rnd.nextInt(6, 10);
                target = DOTS[rnd.nextInt(DOTS.length)];
                targetName = "图形";
                break;
            case 5: {
                // 两种图形混合，只数指定的那种
                int total = rnd.nextInt(12, 18);
                int targetIdx = rnd.nextInt(DOTS.length);
                int otherIdx = (targetIdx + 1 + rnd.nextInt(DOTS.length - 1)) % DOTS.length;
                target = DOTS[targetIdx];
                targetName = shapeName(target);
                List<String> pool = new ArrayList<>();
                int targetCount = rnd.nextInt(total / 2 - 2, total / 2 + 2);
                for (int i = 0; i < total; i++) {
                    pool.add(i < targetCount ? target : DOTS[otherIdx]);
                }
                List<String> shuffled = rnd.shuffle(pool);
                String answer = String.valueOf(targetCount);
                List<String> options = AddSubGenerator.buildOptions(rnd, answer, total);
                String title = String.join(" ", shuffled);
                speech = "图中有两种不同的图形，数一数" + targetName + "有几个？";
                return new Question(id(), lv, title, speech, options, answer,
                        "只数" + targetName + "，其他的不要数进去");
            }
            default:
                count = lv == 3 ? rnd.nextInt(10, 15) : rnd.nextInt(15, 20);
                target = DOTS[rnd.nextInt(DOTS.length)];
                targetName = "图形";
                break;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0 && i % 5 == 0) {
                sb.append("  "); // 每 5 个一组，便于按群数
            }
            sb.append(target).append(' ');
        }
        String answer = String.valueOf(count);
        List<String> options = AddSubGenerator.buildOptions(rnd, answer, 20);
        speech = "数一数，一共有几个" + targetName + "？";
        return new Question(id(), lv, sb.toString(), speech, options, answer,
                count > 10 ? "5 个 5 个地数更快" : "一个一个指着数");
    }

    static String shapeName(String dot) {
        switch (dot) {
            case "●": return "圆形";
            case "▲": return "三角形";
            default: return "方块";
        }
    }
}
