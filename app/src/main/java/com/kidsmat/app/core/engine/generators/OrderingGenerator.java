package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 排序生成器（题型：ordering）。
 * <p>
 * L1~L3：挑最大/最小（3~4 个数）；L4~L5：按从小到大排第 N 的是几。
 * 数值统一控制在 20 以内，超出属一年级下册内容。
 */
public class OrderingGenerator implements QuestionGenerator {

    @Override
    public String id() {
        return "ordering";
    }

    @Override
    public String displayName() {
        return "排排序";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = AddSubGenerator.clamp(level);
        int count = lv <= 2 ? 3 : 4;
        // 幼小衔接只在 20 以内排序（100 以内属一年级下册）
        int bound = 20;

        // 抽取互不相同的数
        Set<Integer> picked = new HashSet<>();
        while (picked.size() < count) {
            picked.add(rnd.nextInt(1, bound));
        }
        List<Integer> numbers = new ArrayList<>(picked);
        List<Integer> sorted = new ArrayList<>(numbers);
        java.util.Collections.sort(sorted);

        String title = "从小到大排：" + join(numbers);
        String answer;
        String speech;
        String hint;

        if (lv <= 3) {
            boolean askMax = rnd.nextBoolean();
            int target = askMax ? sorted.get(sorted.size() - 1) : sorted.get(0);
            answer = String.valueOf(target);
            title = askMax
                    ? join(numbers) + "，哪个最大？"
                    : join(numbers) + "，哪个最小？";
            speech = joinSpeech(numbers) + "，哪个" + (askMax ? "最大" : "最小") + "？";
            hint = askMax ? "一个一个比，越往后数越大" : "先找最小的，从小的数起";
        } else {
            int rank = rnd.nextInt(2, count); // 第 2 ~ count 位
            int target = sorted.get(rank - 1);
            answer = String.valueOf(target);
            title = join(numbers) + "，按从小到大排第 " + rank + " 个是几？";
            speech = joinSpeech(numbers) + "，从小到大排，第 " + rank + " 个是几？";
            hint = "先把数从小到大排好，再数到第 " + rank + " 个";
        }

        // 选项：正确答案 + 干扰数字（来自题面其他数优先）
        List<String> options = new ArrayList<>();
        options.add(answer);
        for (int n : numbers) {
            if (options.size() >= count) {
                break;
            }
            if (!options.contains(String.valueOf(n))) {
                options.add(String.valueOf(n));
            }
        }
        int guard = 0;
        while (options.size() < count && guard++ < 50) {
            String cand = String.valueOf(rnd.nextInt(1, bound));
            if (!options.contains(cand)) {
                options.add(cand);
            }
        }
        return new Question(id(), lv, title, speech, rnd.shuffle(options), answer, hint);
    }

    private static String join(List<Integer> numbers) {
        StringBuilder sb = new StringBuilder();
        for (Integer n : numbers) {
            if (sb.length() > 0) {
                sb.append("、");
            }
            sb.append(n);
        }
        return sb.toString();
    }

    private static String joinSpeech(List<Integer> numbers) {
        StringBuilder sb = new StringBuilder();
        for (Integer n : numbers) {
            if (sb.length() > 0) {
                sb.append("、");
            }
            sb.append(n);
        }
        return sb.toString();
    }
}
