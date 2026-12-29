package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 易混辨析生成器（题型：{@code py_confuse}）——拼音模块最核心的题型。
 * <p>
 * 从混淆矩阵取一组最小对立对（{@code zh/z}、{@code b/p}、{@code n/l}），
 * 配同一个韵母造出两个真实音节，再用例字提问：<b>「知」的拼音是 zhī 还是 zī？</b>
 * <p>
 * 干扰项只有「听起来像」的那一个，加两个同韵母的其它声母音节，
 * 孩子必须真的分清发音才能选对，靠排除法无效。
 *
 * <h3>难度按混淆类型分层</h3>
 * L1 送气（b/p、d/t）→ L2 加形近 → L3 加平翘舌（z/zh）→ L4 加前后鼻音 → L5 全部。
 * 这个顺序对应教材的易错顺序：先分清送气，再分平翘舌，最后分前后鼻音。
 */
public class PyConfuseGenerator extends AbstractPyGenerator {

    /** 一对可用作干扰的（本体音节、对立声母、混淆说明）。 */
    private static final class Pair {
        final PinyinRepository.Syllable syllable;
        final String otherInitial;
        final String kind;
        final String tip;

        Pair(PinyinRepository.Syllable syllable, String otherInitial, String kind, String tip) {
            this.syllable = syllable;
            this.otherInitial = otherInitial;
            this.kind = kind;
            this.tip = tip;
        }
    }

    /** 组合缓存：407 音节 × 30 组混淆，只在首次出题时算一次。 */
    private List<Pair> pairs;

    public PyConfuseGenerator(PinyinRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "py_confuse";
    }

    @Override
    public String displayName() {
        return "易混辨析";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(1, Math.min(5, level));
        List<Pair> pool = pairsOf(lv);
        if (pool.isEmpty()) {
            pool = allPairs();
        }
        Pair p = pool.get(rnd.nextInt(pool.size()));

        // 闭区间：四声取 (1,4)
        int tone = rnd.nextInt(1, 4);
        String answer = PinyinRepository.withTone(p.syllable.plain, tone);
        String otherPlain = plainOf(p.otherInitial, p.syllable.finalId);
        String wrong = PinyinRepository.withTone(otherPlain, tone);
        String zi = p.syllable.tones.get(tone - 1);

        String title = "「" + zi + "」的拼音是？";
        String speech = zi;

        // 干扰项：混淆音节 + 同韵母换声母的真实音节
        List<String> preferred = new ArrayList<>();
        preferred.add(wrong);
        for (PinyinRepository.Syllable o : repo.syllables()) {
            if (o.finalId.equals(p.syllable.finalId) && !o.plain.equals(p.syllable.plain)) {
                preferred.add(PinyinRepository.withTone(o.plain, tone));
            }
        }
        List<String> fallback = new ArrayList<>();
        for (PinyinRepository.Syllable o : repo.syllables()) {
            fallback.add(PinyinRepository.withTone(o.plain, tone));
        }

        String hint = p.tip == null || p.tip.isEmpty()
                ? "「" + zi + "」读 " + answer + "，注意和 " + wrong + " 的区别"
                : p.tip;

        Question q = new Question(id(), lv, title, speech,
                options(rnd, answer, preferred, fallback), answer, hint);
        // B 档：先播例字（材料），再问"拼音是什么"
        q.askSpeech = "它的拼音是什么？";
        return q;
    }

    /** 声母 + 韵母 的书写形式（j/q/x 遇 ü 去点）。 */
    private String plainOf(String initial, String finalId) {
        String f = finalId;
        if (("j".equals(initial) || "q".equals(initial) || "x".equals(initial))
                && f.startsWith("ü")) {
            f = "u" + f.substring(1);
        }
        return initial + f;
    }

    /** 按难度筛选混淆类型。 */
    private List<Pair> pairsOf(int lv) {
        List<Pair> all = allPairs();
        List<Pair> out = new ArrayList<>();
        for (Pair p : all) {
            String kind = p.kind;
            switch (lv) {
                case 1:
                    if ("aspirate".equals(kind)) {
                        out.add(p);
                    }
                    break;
                case 2:
                    if ("aspirate".equals(kind) || "shape".equals(kind)) {
                        out.add(p);
                    }
                    break;
                case 3:
                    if (!"nasal".equals(kind)) {
                        out.add(p);
                    }
                    break;
                default:
                    out.add(p);
                    break;
            }
        }
        return out;
    }

    private List<Pair> allPairs() {
        if (pairs != null) {
            return pairs;
        }
        List<Pair> list = new ArrayList<>();
        for (PinyinRepository.Confusion c : repo.confusions()) {
            PinyinRepository.Unit ua = repo.unit(c.a);
            PinyinRepository.Unit ub = repo.unit(c.b);
            // 只处理「两个声母」之间的混淆，韵母混淆（an/ang）留给声调与拼读题
            if (ua == null || ub == null || !ua.isInitial() || !ub.isInitial()) {
                continue;
            }
            collect(list, c.a, c.b, c.kind, c.tip);
            collect(list, c.b, c.a, c.kind, c.tip);
        }
        pairs = list;
        return list;
    }

    private void collect(List<Pair> out, String initial, String other, String kind, String tip) {
        for (PinyinRepository.Syllable s : repo.syllables()) {
            if (!s.initial.equals(initial) || !s.hasTones()) {
                continue;
            }
            String otherPlain = plainOf(other, s.finalId);
            // 对立声母配同一韵母也必须是真实音节，否则选项里会出现不存在的拼音
            if (repo.syllable(otherPlain) != null) {
                out.add(new Pair(s, other, kind, tip));
            }
        }
    }
}
