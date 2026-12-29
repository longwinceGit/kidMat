package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.data.PinyinRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * 拼音题型生成器的公共基类。
 * <p>
 * 三个职责：
 * <ul>
 *     <li>统一标注学科为 {@link Subject#PINYIN}，让引擎的学科隔离生效；</li>
 *     <li>持有 {@link PinyinRepository}，所有音节合法性都走白名单，绝不枚举拼凑；</li>
 *     <li>提供选项构造：优先用「听起来像」的干扰项，不足时再补同类型元素，
 *         保证 4 个选项不重复且必含答案。</li>
 * </ul>
 *
 * <h3>语言题干扰项的特殊要求</h3>
 * 数学题错项可以离谱（答案 7 给 100 也不影响判断），语言题不行：
 * 选项必须构成最小对立对（{@code b/p}、{@code z/zh}、{@code an/ang}、{@code cat/cap}），
 * 否则孩子靠排除法就能蒙对，题目就失去意义。
 */
abstract class AbstractPyGenerator implements QuestionGenerator {

    protected final PinyinRepository repo;

    AbstractPyGenerator(PinyinRepository repo) {
        this.repo = repo;
    }

    @Override
    public Subject subject() {
        return Subject.PINYIN;
    }

    /**
     * 构造 4 个选项，装配逻辑见 {@link ChoiceSupport#options}。
     *
     * @param answer    正确答案
     * @param preferred 首选干扰项（混淆对、同声母族等「听起来像」的）
     * @param fallback  兜底干扰项（同类元素全集，保证能凑满 4 个）
     */
    protected List<String> options(SeedRandom rnd, String answer,
                                   List<String> preferred, List<String> fallback) {
        return ChoiceSupport.options(rnd, answer, preferred, fallback);
    }

    /** 取某类元素的 id 列表（作为兜底选项池）。 */
    protected List<String> idsOf(String type) {
        List<String> list = new ArrayList<>();
        for (PinyinRepository.Unit u : repo.units(type)) {
            list.add(u.id);
        }
        return list;
    }

    /** 全部元素 id（跨类型兜底，通常用不到）。 */
    protected List<String> allUnitIds() {
        List<String> list = new ArrayList<>();
        for (PinyinRepository.Unit u : repo.units()) {
            list.add(u.id);
        }
        return list;
    }

    /** 按 id 取呼读音汉字（b → 玻），取不到返回 id 本身。 */
    protected String callOf(String id) {
        PinyinRepository.Unit u = repo.unit(id);
        return u == null || u.call == null || u.call.isEmpty() ? id : u.call;
    }

    /** 与 target 构成最小对立对的元素 id（送气/平翘舌/前后鼻音/形近）。 */
    protected List<String> confusable(String target) {
        List<String> list = new ArrayList<>();
        for (PinyinRepository.Confusion c : repo.confusions()) {
            if (c.a.equals(target)) {
                list.add(c.b);
            } else if (c.b.equals(target)) {
                list.add(c.a);
            }
        }
        return list;
    }

    /** 取某音节，没有返回 null。 */
    protected PinyinRepository.Syllable syllable(String plain) {
        return repo.syllable(plain);
    }

    /** 该音节的首个例字（无则返回 null）。 */
    protected String exampleZi(String plain) {
        PinyinRepository.Syllable s = repo.syllable(plain);
        return s == null || !s.hasTones() ? null : s.tones.get(0);
    }

    // ------------------------------------------------------------------
    // 难度对应的元素池
    // ------------------------------------------------------------------

    /** L1：6 个单韵母。 */
    private static final String[] L1_IDS = {"a", "o", "e", "i", "u", "ü"};
    /** L2：前 8 个声母（教材前两周进度）。 */
    private static final String[] L2_IDS = {"b", "p", "m", "f", "d", "t", "n", "l"};
    /** L3：其余声母。 */
    private static final String[] L3_IDS = {
            "g", "k", "h", "j", "q", "x", "zh", "ch", "sh", "r", "z", "c", "s", "y", "w"};
    /** L4：复韵母与鼻韵母。 */
    private static final String[] L4_IDS = {
            "ai", "ei", "ui", "ao", "ou", "iu", "ie", "üe", "er",
            "an", "en", "in", "un", "ün", "ang", "eng", "ing", "ong"};

    /**
     * 某难度可用的元素。
     * <p>
     * L1 单韵母 → L2 前八个声母 → L3 其余声母 → L4 复韵母 → L5 整体认读，
     * 与教材「先韵母后声母、先单后复、整体认读最后」的顺序一致。
     */
    protected List<PinyinRepository.Unit> unitsForLevel(int lv) {
        if (lv >= 5) {
            return repo.units(PinyinRepository.TYPE_WHOLE);
        }
        String[] ids = lv <= 1 ? L1_IDS : (lv == 2 ? L2_IDS : (lv == 3 ? L3_IDS : L4_IDS));
        List<PinyinRepository.Unit> list = new ArrayList<>();
        for (String id : ids) {
            PinyinRepository.Unit u = repo.unit(id);
            if (u != null) {
                list.add(u);
            }
        }
        return list;
    }

    /**
     * 该元素的呼读音在全部 63 个元素中是否唯一。
     * <p>
     * {@code i}（衣）与整体认读 {@code yi}（衣）同音，{@code u}（乌）与 {@code wu}（屋）不同音。
     * 同音元素不能出「读音↔字母」互查题，否则会出现两个正确答案。
     */
    protected boolean callIsUnique(PinyinRepository.Unit u) {
        int n = 0;
        for (PinyinRepository.Unit o : repo.units()) {
            if (o.call != null && o.call.equals(u.call)) {
                n++;
            }
        }
        return n == 1;
    }

    /** 某难度下呼读音唯一的元素（互查题的可用池）。 */
    protected List<PinyinRepository.Unit> uniqueCallUnits(int lv) {
        List<PinyinRepository.Unit> list = new ArrayList<>();
        for (PinyinRepository.Unit u : unitsForLevel(lv)) {
            if (callIsUnique(u)) {
                list.add(u);
            }
        }
        return list;
    }
}
