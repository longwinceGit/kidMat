package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.data.EnglishRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * 英语题型生成器的公共基类。
 * <p>
 * 与 {@link AbstractPyGenerator} 同构，差异集中在两点：
 * <ul>
 *     <li>干扰项来自「形近字母 / 同词族 / 同主题」，全部由 {@link EnglishRepository}
 *         提供，绝不随机凑数；</li>
 *     <li>题干里的 {@code speech} 决定用哪种音色朗读 —— 纯拉丁文本走英文音色，
 *         含汉字走中文音色。这条约定让 "听音选词" 和 "看图选词" 能共用同一套
 *         播报逻辑，而不用给 {@code Question} 加语言字段。</li>
 * </ul>
 *
 * <h3>为什么干扰项不能随机</h3>
 * {@code cat} 与 {@code elephant} 放一起，孩子看图就能排除，题目失去意义。
 * 英语题的干扰项必须与答案构成最小对立对：换首音的 {@code bat/hat/mat}、
 * 同主题的 {@code dog/pig/fish}、形近的 {@code b/d/p/q}。
 */
abstract class AbstractEnGenerator implements QuestionGenerator {

    protected final EnglishRepository repo;

    AbstractEnGenerator(EnglishRepository repo) {
        this.repo = repo;
    }

    @Override
    public Subject subject() {
        return Subject.ENGLISH;
    }

    /**
     * 构造 4 个选项：答案 + 首选干扰项（最小对立对）+ 兜底干扰项。
     * <p>
     * 去重靠 {@link java.util.LinkedHashSet}，理由见 {@link ChoiceSupport}：
     * 形近字母组会跨组重叠（{@code q} 同时属于 {@code b,d,p,q} 和 {@code g,q,y}）。
     */
    protected List<String> options(SeedRandom rnd, String answer,
                                   List<String> preferred, List<String> fallback) {
        return ChoiceSupport.options(rnd, answer, preferred, fallback);
    }

    /** 全部单词的 emoji（看图/听音题的兜底选项池）。 */
    protected List<String> allEmojis() {
        List<String> list = new ArrayList<>();
        for (EnglishRepository.Word w : repo.words()) {
            if (!w.emoji.isEmpty()) {
                list.add(w.emoji);
            }
        }
        return list;
    }

    /** 某主题的 emoji 列表（排除 exclude 指向的词）。 */
    protected List<String> emojisOfTheme(String theme, String excludeWord) {
        List<String> list = new ArrayList<>();
        for (EnglishRepository.Word w : repo.wordsOfTheme(theme)) {
            if (!w.emoji.isEmpty() && !w.word.equals(excludeWord)) {
                list.add(w.emoji);
            }
        }
        return list;
    }

    /** 全部单词的书写形式（看图选词题的兜底选项池）。 */
    protected List<String> allWords() {
        List<String> list = new ArrayList<>();
        for (EnglishRepository.Word w : repo.words()) {
            list.add(w.word);
        }
        return list;
    }

    /** 某主题的单词列表（排除 exclude）。 */
    protected List<String> wordsOfTheme(String theme, String excludeWord) {
        List<String> list = new ArrayList<>();
        for (EnglishRepository.Word w : repo.wordsOfTheme(theme)) {
            if (!w.word.equals(excludeWord)) {
                list.add(w.word);
            }
        }
        return list;
    }

    /**
     * 难度映射到字母池上限。
     * <p>
     * 字母数据的 {@code level} 按「学段常见度」而非字母顺序标注：
     * L1 是 13 个高频字母（A~H、P、R、S、T、W），L2 补 I~O、U、Y，L3 收 Q、V、X、Z。
     * 这比按 A~M 硬切更贴近教材（第一单元就是 A-H）。
     */
    protected int letterCap(int level) {
        return Math.max(1, Math.min(3, level));
    }

    /** 某词族的其他词（换首音的最小对立对）。 */
    protected List<String> siblingsOf(String family, String excludeWord) {
        List<String> list = new ArrayList<>();
        EnglishRepository.Family f = repo.family(family);
        if (f == null) {
            return list;
        }
        for (String w : f.words) {
            if (!w.equals(excludeWord)) {
                list.add(w);
            }
        }
        return list;
    }
}
