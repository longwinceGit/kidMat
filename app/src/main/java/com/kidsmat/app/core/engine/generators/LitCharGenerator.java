package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.Question;

/**
 * lit_char：听一听，是哪个字？
 * <p>
 * 语音题只播汉字本身，绝不播拼音串——中文 TTS 念 {@code rì} 会读成英文字母。
 * 干扰项优先取形近字（日/目/白/田），孩子必须真的记住字形才能选出答案。
 */
public class LitCharGenerator extends AbstractLitGenerator {

    public LitCharGenerator(LitDataRepository repo) {
        super(repo, "lit_char", "听音认字");
    }

    @Override
    protected boolean supports(String zi) {
        return !pinyinOf(zi).isEmpty();
    }

    @Override
    public Question generateAbout(SeedRandom rnd, int level, String zi) {
        if (!supports(zi)) {
            return null;
        }
        return charChoice(rnd, level, zi, poolForLevel(level));
    }
}
