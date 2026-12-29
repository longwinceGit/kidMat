package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 音节拆分生成器（题型：{@code py_split}）——「这个音节由哪些成分组成」。
 * <p>
 * 与 {@link PyBlendGenerator} 互逆：那题拼合成音节，这题把音节拆回声母/韵母。
 * 随机问声母或问韵母，避免孩子只记住一种问法。
 *
 * <h3>为什么 L4 起才显示带调形式</h3>
 * 低难度给 {@code ba}，孩子一眼看出成分；L4 起给 {@code bā}，
 * 需要理解「声调是音节的属性，不属于声母或韵母」，这是幼小衔接的难点。
 */
public class PySplitGenerator extends AbstractPyGenerator {

    private static final Set<String> EARLY_INITIALS =
            new HashSet<>(Arrays.asList("b", "p", "m", "f", "d", "t", "n", "l"));

    public PySplitGenerator(PinyinRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "py_split";
    }

    @Override
    public String displayName() {
        return "音节拆分";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(1, Math.min(5, level));
        List<PinyinRepository.Syllable> pool = splitPool(lv);
        PinyinRepository.Syllable s = pool.get(rnd.nextInt(pool.size()));

        // 早期难度只问声母（更直观），L3 起声母/韵母各半
        boolean askInitial = lv <= 2 || rnd.nextBoolean();
        if (lv >= 4 && s.finalId.length() == 1) {
            askInitial = rnd.nextBoolean();
        }

        // 闭区间：四声取 (1,4)
        String shown = lv >= 4
                ? PinyinRepository.withTone(s.plain, rnd.nextInt(1, 4))
                : s.plain;
        // 带调音节展示时，答案是去掉声调后的成分
        String answer = askInitial ? s.initial : s.finalId;

        String title = "「" + shown + "」的" + (askInitial ? "声母" : "韵母") + "是？";
        // B 档：speech 改成例字（材料），原问句挪到 askSpeech。
        // 无例字时回落：speech 保留问句、askSpeech=null（A 档单段，行为不变）。
        String ask = askInitial ? "这个音节的声母是什么？" : "这个音节的韵母是什么？";
        String speech = s.tones.isEmpty() ? ask : s.tones.get(0);

        List<String> preferred = new ArrayList<>(confusable(answer));
        List<String> fallback = askInitial
                ? idsOf(PinyinRepository.TYPE_INITIAL)
                : idsOf(PinyinRepository.TYPE_FINAL);

        String hint;
        if (askInitial) {
            hint = s.plain + " 由声母 " + s.initial + " 和韵母 " + s.finalId + " 组成";
        } else {
            hint = "韵母不带声调，" + s.plain + " 的韵母是 " + s.finalId;
        }

        Question q = new Question(id(), lv, title, speech,
                options(rnd, answer, preferred, fallback), answer, hint);
        // 有例字时两段播报：例字→问句；无例字时回落 A 档（speech 已是问句）
        if (!s.tones.isEmpty()) {
            q.askSpeech = ask;
        }
        return q;
    }

    private List<PinyinRepository.Syllable> splitPool(int lv) {
        List<PinyinRepository.Syllable> out = new ArrayList<>();
        for (PinyinRepository.Syllable s : repo.syllables()) {
            if (s.initial.isEmpty()) {
                continue; // 零声母没有声母可拆
            }
            boolean triple = PyBlendGenerator.isTriple(s);
            boolean single = s.finalId.length() == 1;
            switch (lv) {
                case 1:
                case 2:
                    if (!triple && single && EARLY_INITIALS.contains(s.initial)) {
                        out.add(s);
                    }
                    break;
                case 3:
                    if (!triple) {
                        out.add(s);
                    }
                    break;
                case 4:
                    if (triple || single) {
                        out.add(s);
                    }
                    break;
                default:
                    out.add(s);
                    break;
            }
        }
        if (out.isEmpty()) {
            for (PinyinRepository.Syllable s : repo.syllables()) {
                if (!s.initial.isEmpty()) {
                    out.add(s);
                }
            }
        }
        return out;
    }
}
