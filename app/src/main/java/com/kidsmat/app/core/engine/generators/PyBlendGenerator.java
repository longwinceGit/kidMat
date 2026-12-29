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
 * 拼读生成器（题型：{@code py_blend}）——「声母 + 韵母 = ？」，拼音教学的核心动作。
 * <p>
 * 题干把音节拆开（{@code b − a}），孩子选合成后的音节（{@code ba}）。
 * 干扰项只从白名单里挑「同声母换韵母」或「同韵母换声母」的音节，
 * 保证每个错项都是真实存在的音节且只差一个成分。
 *
 * <h3>两拼与三拼</h3>
 * 韵母首字符是 {@code i/u/ü} 且长度 ≥2 时为三拼（{@code j + i + a = jia}），
 * L1~L3 只出两拼，L4 起出三拼，L5 混合。
 */
public class PyBlendGenerator extends AbstractPyGenerator {

    /** L1 只出现教材前两周的八个声母。 */
    private static final Set<String> EARLY_INITIALS =
            new HashSet<>(Arrays.asList("b", "p", "m", "f", "d", "t", "n", "l"));

    public PyBlendGenerator(PinyinRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "py_blend";
    }

    @Override
    public String displayName() {
        return "拼一拼";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(1, Math.min(5, level));
        List<PinyinRepository.Syllable> pool = blendPool(lv);
        PinyinRepository.Syllable s = pool.get(rnd.nextInt(pool.size()));

        String answer = s.plain;
        boolean triple = isTriple(s);
        String title;
        String hint;
        if (triple) {
            String medial = s.finalId.substring(0, 1);
            String rest = s.finalId.substring(1);
            title = s.initial + " − " + medial + " − " + rest + " 拼在一起是？";
            hint = s.initial + " + " + medial + " + " + rest + " = " + s.plain;
        } else {
            title = s.initial + " − " + s.finalId + " 拼在一起是？";
            hint = "声母 " + s.initial + " + 韵母 " + s.finalId + " = " + s.plain;
        }

        // 朗读走例字（bā → 八），绝不把拼音串交给 TTS
        String zi = exampleZi(s.plain);
        String speech = zi == null ? "拼一拼，是哪个音节？" : zi;
        if (zi != null) {
            hint = hint + "，像「" + zi + "」";
        }

        // 干扰项：同声母换韵母 / 同韵母换声母，两者都是合法音节
        List<String> preferred = new ArrayList<>();
        for (PinyinRepository.Syllable o : repo.syllables()) {
            if (o.plain.equals(answer)) {
                continue;
            }
            boolean sameInitial = o.initial.equals(s.initial);
            boolean sameFinal = o.finalId.equals(s.finalId);
            // 排除零声母音节：「f − a 拼成？」的选项里出现 a 本身，一眼就能排除
            if (sameInitial != sameFinal && !o.initial.isEmpty()) {
                preferred.add(o.plain);
            }
        }
        List<String> fallback = new ArrayList<>();
        for (PinyinRepository.Syllable o : repo.syllables()) {
            fallback.add(o.plain);
        }

        Question q = new Question(id(), lv, title, speech,
                options(rnd, answer, preferred, fallback), answer, hint);
        // B 档：先播例字（材料，如"八"），再问"拼一拼是哪个音节"。
        // zi==null 时 speech 已是问句 → askSpeech 留 null（A 档回落）。
        if (zi != null) {
            q.askSpeech = "拼一拼，是哪个音节？";
        }
        return q;
    }

    /** 是否三拼音节（韵母以 i/u/ü 开头且不止一位）。 */
    static boolean isTriple(PinyinRepository.Syllable s) {
        String f = s.finalId;
        if (f.length() < 2) {
            return false;
        }
        char c = f.charAt(0);
        return c == 'i' || c == 'u' || c == 'ü';
    }

    private List<PinyinRepository.Syllable> blendPool(int lv) {
        List<PinyinRepository.Syllable> out = new ArrayList<>();
        for (PinyinRepository.Syllable s : repo.syllables()) {
            if (s.initial.isEmpty()) {
                continue; // 零声母没有「拼」的动作
            }
            boolean triple = isTriple(s);
            boolean single = s.finalId.length() == 1;
            switch (lv) {
                case 1:
                    if (!triple && single && EARLY_INITIALS.contains(s.initial)) {
                        out.add(s);
                    }
                    break;
                case 2:
                    if (!triple && single) {
                        out.add(s);
                    }
                    break;
                case 3:
                    if (!triple) {
                        out.add(s);
                    }
                    break;
                case 4:
                    if (triple) {
                        out.add(s);
                    }
                    break;
                default:
                    out.add(s);
                    break;
            }
        }
        if (out.isEmpty()) {
            return new ArrayList<>(repo.syllables());
        }
        return out;
    }
}
