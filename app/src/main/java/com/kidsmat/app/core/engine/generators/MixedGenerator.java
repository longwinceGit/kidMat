package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.List;

/**
 * 混合运算生成器（题型：mixed）。
 * <p>
 * 三数两步运算（从左往右），数值范围随难度扩大：
 * L1 10 以内 → L3 20 以内 → L5 20 以内含减法结果检验。
 */
public class MixedGenerator implements QuestionGenerator {

    @Override
    public String id() {
        return "mixed";
    }

    @Override
    public String displayName() {
        return "混合运算";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        // 幼小衔接只到 20 以内（100 以内属一年级下册），难度靠步数与思维逆向提升，
        // 而不是靠加大数字
        int bound = lv <= 2 ? 10 : 20;
        int a = rnd.nextInt(2, bound - 1);
        boolean firstPlus = rnd.nextBoolean();
        int b;
        int mid;
        if (firstPlus) {
            b = rnd.nextInt(1, Math.max(1, bound - a));
            mid = a + b;
        } else {
            // b < a：避免出现 a − a = 0 这种"减没了"的无效一步
            b = rnd.nextInt(1, a - 1);
            mid = a - b;
        }

        // 第二步：中间结果太小只能加、太大只能减；步长至少 2，
        // 避免 "17 + 1 − 1" 这类原地折返的无意义算式
        boolean secondPlus;
        if (mid <= 2) {
            secondPlus = true;
        } else if (mid >= bound - 1) {
            secondPlus = false;
        } else {
            secondPlus = rnd.nextBoolean();
        }
        int c;
        int answer;
        if (secondPlus) {
            c = rnd.nextInt(2, Math.max(2, Math.min(9, bound - mid)));
            if (mid + c > bound) {
                c = Math.max(1, bound - mid);
            }
            answer = mid + c;
        } else {
            c = rnd.nextInt(2, Math.max(2, Math.min(9, mid - 1)));
            if (mid - c < 0) {
                c = mid;
            }
            answer = mid - c;
        }

        String expression = a + (firstPlus ? " + " : " − ") + b
                + (secondPlus ? " + " : " − ") + c;
        String speech = a + (firstPlus ? " 加 " : " 减 ") + b
                + (secondPlus ? " 再加 " : " 再减 ") + c + "，等于几？";
        List<String> options = AddSubGenerator.buildOptions(
                rnd, String.valueOf(answer), bound);
        return new Question(id(), lv, expression + " = ?", speech, options,
                String.valueOf(answer), "从左往右，先算前两个数");
    }
}
