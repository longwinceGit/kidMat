package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.Question;

import java.util.List;

/**
 * lit_word：例句挖空，选字填空。
 * <p>
 * 只对「有例句且例句里有这个字」的字出题（主题数据里的 100 个字）。
 * 挖空会把句子里该字的<b>全部</b>出现都换成 ___——只挖一处的话，
 * 「太阳出来了，就是□出」里还留着半个提示，题目就白给了。
 * <p>
 * 朗读只读题干引导语，不读完整句子：读出来等于把答案读出来了。
 */
public class LitWordGenerator extends AbstractLitGenerator {

    public LitWordGenerator(LitDataRepository repo) {
        super(repo, "lit_word", "句中填字");
    }

    @Override
    protected boolean supports(String zi) {
        return sentenceOf(zi) != null && !pinyinOf(zi).isEmpty();
    }

    @Override
    public Question generateAbout(SeedRandom rnd, int level, String zi) {
        String sentence = sentenceOf(zi);
        if (sentence == null || !sentence.contains(zi) || pinyinOf(zi).isEmpty()) {
            return null;
        }
        String blanked = sentence.replace(zi, "＿＿");
        List<String> options = options(rnd, zi, confusions(zi), poolForLevel(level));
        // B 档：先播挖空句（材料，空格转"什么"——绝不念出答案），再问"填哪个字"。
        // 原 speech 只有问句、句子语境从未播出，孩子听不到完整语境。
        Question q = make("lit_word", level, zi, blanked + "\n这里该填哪个字？",
                blanked.replace("＿＿", "什么"), options, zi,
                "完整句子是：「" + withEndMark(sentence) + "」");
        q.askSpeech = "这句话里缺了哪个字？";
        return q;
    }

    /**
     * 补句末标点。
     * <p>
     * 主题数据里 100 条例句全部自带「。」或「！」，外面再补一个会念成
     * 「小草绿绿的。。」；只有数据缺标点时才补，避免两层判断都靠人记。
     */
    private static String withEndMark(String sentence) {
        char last = sentence.charAt(sentence.length() - 1);
        return "。！？…".indexOf(last) >= 0 ? sentence : sentence + "。";
    }
}
