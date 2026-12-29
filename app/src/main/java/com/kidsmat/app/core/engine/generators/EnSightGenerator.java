package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 句型高频词（题型：{@code en_sight}）——「I ___ happy.（am / is / are）」
 * <p>
 * 只在 L5 出，是整个英语模块唯一考「句子」的题型。
 * 前面五道题都在词和音这一层，这道题把词放进句子里，
 * 孩子要处理的从「这个词是什么意思」变成「这句话该放哪个词」。
 *
 * <h3>为什么模板内置而不是读 english_sentences.json</h3>
 * {@code english_sentences.json} 的 {@code answer} 是名词（{@code cat}），
 * 挖空后与 {@link EnPicwordGenerator} 完全重合（都是「看图选名词」）。
 * 真正需要练的是 be 动词和助动词的选择，这属于语法层，数据文件里没有，
 * 模板直接内置更实在——12 个句子覆盖 am/is/are/like/see/have 六个高频点。
 *
 * <h3>选项恒为 4 个</h3>
 * 每个模板自带 1 个答案 + 3 个同组干扰（{@code am/is/are/be}），
 * 不依赖外部池补齐。同组干扰是「选错也像话」的，孩子必须真懂语法才能排除。
 */
public class EnSightGenerator extends AbstractEnGenerator {

    /** {句子（含 ___）, 答案, 干扰1, 干扰2, 干扰3, 中文提示}。 */
    private static final String[][] TEMPLATES = {
            {"I ___ happy.", "am", "is", "are", "be", "主语是 I 的时候，用 am"},
            {"I ___ six.", "am", "is", "are", "be", "说自己的年龄，用 am"},
            {"It ___ a cat.", "is", "am", "are", "be", "it 是「它」，用 is"},
            {"This ___ my mom.", "is", "am", "are", "be", "this 指一个，用 is"},
            {"He ___ my brother.", "is", "am", "are", "be", "he 是「他」，用 is"},
            {"The sun ___ hot.", "is", "am", "are", "be", "the sun 是一个东西，用 is"},
            {"You ___ my friend.", "are", "is", "am", "be", "you 是「你」，用 are"},
            {"We ___ friends.", "are", "is", "am", "be", "we 是「我们」，用 are"},
            {"They ___ dogs.", "are", "is", "am", "be", "they 是「他们」，用 are"},
            {"I ___ apples.", "like", "likes", "liking", "liked", "I 后面用动词原形 like"},
            {"I can ___ a bird.", "see", "sees", "seeing", "saw", "can 后面用动词原形 see"},
            {"I ___ a red hat.", "have", "has", "having", "had", "I 后面用 have，不用 has"},
    };

    public EnSightGenerator(EnglishRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "en_sight";
    }

    @Override
    public String displayName() {
        return "句型高频词";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(4, Math.min(5, level));
        String[] t = TEMPLATES[rnd.nextInt(TEMPLATES.length)];

        String answer = t[1];
        List<String> preferred = new ArrayList<>();
        preferred.add(t[2]);
        preferred.add(t[3]);
        preferred.add(t[4]);

        String title = t[0];
        String hint = t[5];

        // B 档：speech 改成句子本身（英文音色，Speakable 把 "___" 转成"什么"），
        // 原问句挪到 askSpeech。原 speech 只是问句，句子从未被念出来。
        Question q = new Question(id(), lv, title, t[0],
                options(rnd, answer, preferred, preferred), answer, hint);
        q.askSpeech = "哪个词填进去最合适？";
        return q;
    }
}
