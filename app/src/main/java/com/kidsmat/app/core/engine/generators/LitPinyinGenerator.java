package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * lit_pinyin：「日」读什么？
 * <p>
 * 干扰项取形近字的读音（日 rì / 目 mù / 白 bái / 田 tián）与本级字池里的其他读音，
 * 不能用随机字母凑——拼音题的错项必须像「差一点读错」的样子。
 */
public class LitPinyinGenerator extends AbstractLitGenerator {

    public LitPinyinGenerator(LitDataRepository repo) {
        super(repo, "lit_pinyin", "汉字读音");
    }

    @Override
    protected boolean supports(String zi) {
        return !pinyinOf(zi).isEmpty();
    }

    @Override
    public Question generateAbout(SeedRandom rnd, int level, String zi) {
        String pinyin = pinyinOf(zi);
        if (pinyin.isEmpty()) {
            return null;
        }
        // 首选：形近字的读音（最容易看错字看错音）
        List<String> preferred = new ArrayList<>();
        for (String other : confusions(zi)) {
            String p = pinyinOf(other);
            if (!p.isEmpty() && !p.equals(pinyin)) {
                preferred.add(p);
            }
        }
        // 兜底：本级字池里其他字的读音
        List<String> fallback = new ArrayList<>();
        for (String other : poolForLevel(level)) {
            String p = pinyinOf(other);
            if (!p.isEmpty() && !p.equals(pinyin)) {
                fallback.add(p);
            }
        }
        List<String> options = options(rnd, pinyin, preferred, fallback);
        String tone = LitDataRepository.toneName(pinyin);
        return make("lit_pinyin", level, zi, "「" + zi + "」读什么？",
                "「" + zi + "」这个字读什么？", options, pinyin,
                "「" + zi + "」读 " + pinyin + "，" + tone + "。");
    }
}
