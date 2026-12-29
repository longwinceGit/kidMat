package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 识字题型生成器的公共基类（P4）。
 * <p>
 * 三个职责：
 * <ul>
 *     <li>统一标注学科为 {@link Subject#LITERACY}，让引擎的学科隔离生效；</li>
 *     <li>按难度给出字池（第 1 关 → 第 1~3 关 → … → 全部 200 字），
 *         并支持「针对某个字出题」（闯关、复习、字卡「练一练」都靠这个）；</li>
 *     <li>构造 4 个选项，优先用形近/同音这类「看起来像、听起来像」的干扰项。</li>
 * </ul>
 *
 * <h3>为什么要有「针对某个字」的入口</h3>
 * 闯关是「本关 20 字 + 已学过的字」，复习是「今天到期的字」——两者都要求
 * 「我指定字，你出题」，而不是生成器自己随机挑字。因此子类实现
 * {@link #generateAbout}，{@link #generate} 只是「随机挑一个字再问它」。
 * 该字不适用本题型（没有组词/没有同音字/不是象形字）时返回 null，
 * 由调用方换一个字或换一种题型，绝不硬编一道假题。
 */
public abstract class AbstractLitGenerator implements QuestionGenerator {

    protected final LitDataRepository repo;
    private final String id;
    private final String displayName;

    protected AbstractLitGenerator(LitDataRepository repo, String id, String displayName) {
        this.repo = repo;
        this.id = id;
        this.displayName = displayName;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    @Override
    public Subject subject() {
        return Subject.LITERACY;
    }

    // ------------------------------------------------------------------
    // 字池
    // ------------------------------------------------------------------

    /**
     * 难度对应的字池。
     * <p>
     * L1 第 1 关（20 字）→ L2 第 1~3 关（60）→ L3 第 1~5 关（100）
     * → L4 第 1~7 关（140）→ L5 全部 200 字。与闯关地图的解锁节奏一致：
     * 在练习里遇到的字，孩子在地图上都已经解锁过。
     */
    public List<String> poolForLevel(int lv) {
        int upTo = lv <= 1 ? 1 : (lv == 2 ? 3 : (lv == 3 ? 5 : (lv == 4 ? 7 : 10)));
        List<String> out = new ArrayList<>();
        for (int i = 1; i <= upTo; i++) {
            out.addAll(repo.charsOfLevel(i));
        }
        return out;
    }

    /** 该字是否适用于本题型（没有组词/同音字的字，对应题型直接跳过）。 */
    protected boolean supports(String zi) {
        return true;
    }

    /** 字池里适用于本题型的字。 */
    protected List<String> candidates(int lv) {
        List<String> out = new ArrayList<>();
        for (String zi : poolForLevel(lv)) {
            if (supports(zi)) {
                out.add(zi);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // 出题
    // ------------------------------------------------------------------

    @Override
    public Question generate(SeedRandom rnd, int level) {
        List<String> pool = candidates(level);
        if (pool.isEmpty()) {
            // 本级字池里没有适用的字（例如 L1 没有象形字），放宽到全部 200 字
            for (String zi : repo.allLevelChars()) {
                if (supports(zi)) {
                    pool.add(zi);
                }
            }
        }
        for (int i = 0; i < 12 && !pool.isEmpty(); i++) {
            Question q = generateAbout(rnd, level, pool.get(rnd.nextInt(pool.size())));
            if (q != null) {
                return q;
            }
        }
        if (!pool.isEmpty()) {
            Question q = generateAbout(rnd, level, pool.get(0));
            if (q != null) {
                return q;
            }
        }
        // 兜底：任何数据缺口的最终防线。认字题只需要「字有读音」，200 字全都有
        return generic(rnd, level);
    }

    /**
     * 针对指定字出一道本类型的题。
     *
     * @return 该字不适用本题型时返回 null
     */
    public abstract Question generateAbout(SeedRandom rnd, int level, String zi);

    /** 通用兜底题：听一听，是哪个字？ */
    protected Question generic(SeedRandom rnd, int level) {
        List<String> pool = new ArrayList<>(repo.allLevelChars());
        String zi = rnd.pick(pool);
        return charChoice(rnd, level, zi, pool);
    }

    /**
     * 构造一道「听一听，是哪个字？」。
     * <p>
     * 朗读文本必须是汉字本身：把拼音串交给中文 TTS 会念成英文字母。
     */
    protected Question charChoice(SeedRandom rnd, int level, String zi, List<String> pool) {
        List<String> options = options(rnd, zi, confusions(zi), pool);
        String pinyin = pinyinOf(zi);
        Question q = make("lit_char", level, zi, "听一听，是哪个字？", zi, options, zi,
                "这个字是「" + zi + "」，读 " + pinyin + "。");
        // C 档听音题：只播汉字两遍（中间停 600ms），绝不加问句
        q.repeat = true;
        return q;
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    /** 组装题目并打上「被考的字」标记（掌握度按它记账）。 */
    protected Question make(String genType, int level, String zi, String title, String speech,
                            List<String> options, String answer, String hint) {
        Question q = new Question(genType, level, title, speech, options, answer, hint);
        q.target = zi;
        return q;
    }

    /**
     * 构造 4 个选项，装配逻辑见 {@link ChoiceSupport#options}。
     *
     * @param answer    正确答案
     * @param preferred 首选干扰项（形近字、同音字这类「差一点」的）
     * @param fallback  兜底干扰项（同级字池，保证凑满 4 个）
     */
    protected List<String> options(SeedRandom rnd, String answer,
                                   List<String> preferred, List<String> fallback) {
        return ChoiceSupport.options(rnd, answer, preferred, fallback);
    }

    /** 形近/易混字（不含自身）。 */
    protected List<String> confusions(String zi) {
        LitDataRepository.CharInfo ci = repo.charInfo(zi);
        List<String> out = new ArrayList<>();
        if (ci == null) {
            return out;
        }
        for (LitDataRepository.Confusion c : ci.confusions) {
            for (String other : c.others(zi)) {
                if (!other.equals(zi) && !pinyinOf(other).isEmpty()) {
                    out.add(other);
                }
            }
        }
        return out;
    }

    /** 同音字（不含自身）。 */
    protected List<String> homophones(String zi) {
        LitDataRepository.CharInfo ci = repo.charInfo(zi);
        return ci == null ? new ArrayList<String>() : new ArrayList<>(ci.homophones);
    }

    /** 读音，查不到返回空串。 */
    protected String pinyinOf(String zi) {
        LitDataRepository.CharInfo ci = repo.charInfo(zi);
        return ci == null ? "" : ci.pinyin;
    }

    /** 含该字可用于挖空的组词，没有返回 null。 */
    protected String wordOf(String zi) {
        return repo.wordContaining(zi);
    }

    /** 该字的例句，没有返回 null。 */
    protected String sentenceOf(String zi) {
        return repo.sentenceOf(zi);
    }
}
