package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * lit_same：听一听「□头」，是哪个字？
 * <p>
 * 考「同音不同字」：石/shí/十/时/食 都读 shí，只能靠词义判断。
 * 组词必须真的包含被考的字（「日」配「太阳」就挖不出空，这类字直接跳过），
 * 干扰项优先取同音字，不够再补形近字。
 */
public class LitSameGenerator extends AbstractLitGenerator {

    public LitSameGenerator(LitDataRepository repo) {
        super(repo, "lit_same", "同音辨字");
    }

    @Override
    protected boolean supports(String zi) {
        // 同音字不够时可以用形近字凑（日/目/白/田 都是 shí 之外的字），
        // 两者加起来不足 3 个，题目就会只剩 2~3 个选项，直接跳过这个字
        return wordOf(zi) != null && !pinyinOf(zi).isEmpty()
                && homophones(zi).size() + confusions(zi).size() >= 3;
    }

    @Override
    public Question generateAbout(SeedRandom rnd, int level, String zi) {
        String word = wordOf(zi);
        List<String> same = homophones(zi);
        if (word == null || pinyinOf(zi).isEmpty()
                || same.size() + confusions(zi).size() < 3) {
            return null;
        }
        // 把被考的字抠掉：「石头」→「□头」
        String blank = word.replace(zi, "□");
        // 同音字优先，不够再用形近字与同级字池补齐（保证 4 个选项）
        List<String> preferred = new ArrayList<>(same);
        preferred.addAll(confusions(zi));
        List<String> options = options(rnd, zi, preferred, poolForLevel(level));
        Question q = make("lit_same", level, zi, "听一听「" + blank + "」，是哪个字？",
                word, options, zi,
                "「" + word + "」的「" + zi + "」，读 " + pinyinOf(zi) + "。");
        // C 档听音题：只播组词（如"月亮"）两遍，绝不加问句
        q.repeat = true;
        return q;
    }
}
