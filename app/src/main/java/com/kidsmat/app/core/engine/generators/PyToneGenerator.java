package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 声调生成器（题型：{@code py_tone}）——「听音辨四声」。
 * <p>
 * 题干给<b>无声调</b>音节（{@code ba}），朗读该声调的例字（{@code 八}），
 * 孩子听完判断是第几声。题干故意不标调，否则看调号就能答，听觉训练失效。
 *
 * <h3>难度梯度（按韵母复杂度）</h3>
 * <ul>
 *     <li>L1：单韵母音节（ba / mo / pi）；</li>
 *     <li>L2：复韵母（bai / fei / mao）；</li>
 *     <li>L3：前鼻音（fan / men / lin）；</li>
 *     <li>L4：后鼻音与三拼（bang / jia / xiao）；</li>
 *     <li>L5：全部混合。</li>
 * </ul>
 *
 * <h3>为什么只播例字</h3>
 * 把 {@code bā} 这种拼音串交给中文 TTS，读出来是英文字母串音。
 * 播「八」既准确又是孩子熟悉的语音。
 */
public class PyToneGenerator extends AbstractPyGenerator {

    private static final String[] TONE_NAMES = {"第一声", "第二声", "第三声", "第四声"};

    public PyToneGenerator(PinyinRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "py_tone";
    }

    @Override
    public String displayName() {
        return "声调辨认";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(1, Math.min(5, level));
        List<PinyinRepository.Syllable> pool = tonePool(lv);
        PinyinRepository.Syllable s = pool.get(rnd.nextInt(pool.size()));

        // SeedRandom.nextInt(min,max) 是闭区间，四声要写 (1,4)，写 (1,5) 会取到第 5 声
        int tone = rnd.nextInt(1, 4);
        String zi = s.tones.get(tone - 1);
        String answer = TONE_NAMES[tone - 1];

        String title = "「" + s.plain + "」听一听，是第几声？";
        String speech = zi;

        // 四声对照放提示里，答错时才看到，不影响听辨
        String all = PinyinRepository.withTone(s.plain, 1) + " "
                + PinyinRepository.withTone(s.plain, 2) + " "
                + PinyinRepository.withTone(s.plain, 3) + " "
                + PinyinRepository.withTone(s.plain, 4);
        String hint = "「" + zi + "」是" + answer + "。" + all;

        List<String> options = new ArrayList<>(Arrays.asList(TONE_NAMES));
        Question q = new Question(id(), lv, title, speech, rnd.shuffle(options), answer, hint);
        // B 档：先播例字（材料），再问"第几声"
        q.askSpeech = "是第几声？";
        return q;
    }

    /** 按韵母复杂度取四声字齐全的音节池。 */
    private List<PinyinRepository.Syllable> tonePool(int lv) {
        List<PinyinRepository.Syllable> all = repo.tonedSyllables();
        List<PinyinRepository.Syllable> out = new ArrayList<>();
        for (PinyinRepository.Syllable s : all) {
            String f = s.finalId;
            boolean single = f.length() == 1;
            boolean nasal = f.endsWith("n") || f.endsWith("ng");
            boolean backNasal = f.endsWith("ng");
            boolean triple = f.length() >= 3;
            switch (lv) {
                case 1:
                    if (single) {
                        out.add(s);
                    }
                    break;
                case 2:
                    if (f.length() == 2 && !nasal) {
                        out.add(s);
                    }
                    break;
                case 3:
                    if (f.length() == 2 && nasal && !backNasal) {
                        out.add(s);
                    }
                    break;
                case 4:
                    if (backNasal || triple) {
                        out.add(s);
                    }
                    break;
                default:
                    out.add(s);
                    break;
            }
        }
        return out.isEmpty() ? all : out;
    }
}
