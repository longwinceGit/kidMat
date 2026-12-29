package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 找规律生成器（题型：pattern）。
 * <p>
 * 难度梯度：
 * <ul>
 *     <li>L1：图形重复模式，周期 2；</li>
 *     <li>L2：图形重复模式，周期 3；</li>
 *     <li>L3：数字等差递增（+1/+2）；</li>
 *     <li>L4：数字重复模式（周期 2~3）或等差 +3/+5；</li>
 *     <li>L5：公差 2~5 的递减/混合规律。</li>
 * </ul>
 */
public class PatternGenerator implements QuestionGenerator {

    /** 图形符号池（也用于朗读）。 */
    private static final String[] SHAPES = {"●", "▲", "■", "★", "◆", "♥"};

    private static final String[] SHAPE_NAMES = {"圆形", "三角形", "方块", "星星", "菱形", "爱心"};

    @Override
    public String id() {
        return "pattern";
    }

    @Override
    public String displayName() {
        return "找规律";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        return level <= 2 ? shapePattern(rnd, level) : numberPattern(rnd, level);
    }

    /** 图形重复模式：给出若干完整周期 + "？"，选下一个图形。 */
    private Question shapePattern(SeedRandom rnd, int level) {
        int period = level == 1 ? 2 : 3;
        List<String> shapes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        List<Integer> picked = new ArrayList<>();
        // 抽取不重复的 period 个图形
        while (picked.size() < period) {
            int idx = rnd.nextInt(SHAPES.length);
            if (!picked.contains(idx)) {
                picked.add(idx);
            }
        }
        // 展示两个完整周期，第 2*period + 1 个为问号
        for (int i = 0; i < period * 2; i++) {
            int idx = picked.get(i % period);
            shapes.add(SHAPES[idx]);
            names.add(SHAPE_NAMES[idx]);
        }
        int answerIdx = picked.get(0);
        String answer = SHAPES[answerIdx];

        List<String> options = new ArrayList<>();
        options.add(answer);
        for (int idx : picked) {
            if (!SHAPES[idx].equals(answer) && options.size() < 3) {
                options.add(SHAPES[idx]);
            }
        }
        // 不足三个时补随机图形
        while (options.size() < 3) {
            String s = SHAPES[rnd.nextInt(SHAPES.length)];
            if (!options.contains(s)) {
                options.add(s);
            }
        }
        options = rnd.shuffle(options);

        String title = String.join("  ", shapes) + "  ？";
        StringBuilder speech = new StringBuilder("按顺序出现了");
        for (String n : names) {
            speech.append(n).append("、");
        }
        speech.append("接下来是哪个？");
        return new Question(id(), level, title, speech.toString(),
                rnd.shuffle(new ArrayList<>(options)), answer, "同一组图形会不断重复出现");
    }

    /** 数字规律：等差或重复数字模式。 */
    private Question numberPattern(SeedRandom rnd, int level) {
        int answer;
        List<Integer> seq = new ArrayList<>();
        String hint;

        if (level == 3) {
            int start = rnd.nextInt(1, 5);
            int step = rnd.nextInt(1, 2);
            for (int i = 0; i < 4; i++) {
                seq.add(start + i * step);
            }
            answer = seq.get(3) + step;
            hint = "每次增加 " + step;
        } else if (level == 4) {
            if (rnd.nextBoolean()) {
                // 等差大步长
                int start = rnd.nextInt(1, 10);
                int step = rnd.nextInt(3, 5);
                for (int i = 0; i < 4; i++) {
                    seq.add(start + i * step);
                }
                answer = seq.get(3) + step;
                hint = "每次增加 " + step;
            } else {
                // 数字重复模式，周期 3
                int period = 3;
                List<Integer> base = new ArrayList<>();
                while (base.size() < period) {
                    int v = rnd.nextInt(1, 9);
                    if (!base.contains(v)) {
                        base.add(v);
                    }
                }
                for (int i = 0; i < period * 2; i++) {
                    seq.add(base.get(i % period));
                }
                answer = base.get(0);
                hint = "同一组数字会不断重复";
            }
        } else {
            // L5：递减等差（起始数保证减 5 次后仍 ≥1，杜绝负数答案）
            int step = rnd.nextInt(2, 5);
            int start = rnd.nextInt(step * 5 + 1, 30);
            for (int i = 0; i < 4; i++) {
                seq.add(start - i * step);
            }
            answer = seq.get(3) - step;
            hint = "每次减少 " + step;
        }

        List<String> seqText = new ArrayList<>();
        StringBuilder speech = new StringBuilder();
        for (int i = 0; i < seq.size(); i++) {
            seqText.add(String.valueOf(seq.get(i)));
            if (i > 0) {
                speech.append("、");
            }
            speech.append(seq.get(i));
        }
        speech.append("，接下来是哪个数？");

        int optionMax = level == 3 ? 20 : 35;
        List<String> options = AddSubGenerator.buildOptions(
                rnd, String.valueOf(answer), optionMax);
        return new Question(id(), level, String.join("、", seqText) + "、？",
                speech.toString(), options, String.valueOf(answer), hint);
    }
}
