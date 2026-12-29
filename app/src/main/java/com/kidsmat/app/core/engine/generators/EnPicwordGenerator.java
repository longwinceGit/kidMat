package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 看图选词（题型：{@code en_picword}）——「🐱 是哪个单词？」
 * <p>
 * 与 {@link EnListenGenerator} 互补：那道题听音找图，这道题看图找词，
 * 一个练「听 → 义」，一个练「形 → 义」，两条通路都打通才算认识一个单词。
 *
 * <h3>为什么题干不播单词</h3>
 * 播了就等于把答案念出来。这里的 {@code speech} 是中文提示，
 * 由「纯拉丁文本走英文音色」的约定自动落到中文音色。
 */
public class EnPicwordGenerator extends AbstractEnGenerator {

    public EnPicwordGenerator(EnglishRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "en_picword";
    }

    @Override
    public String displayName() {
        return "看图选词";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(3, Math.min(5, level));
        List<EnglishRepository.Word> pool = new ArrayList<>();
        for (EnglishRepository.Word w : repo.words()) {
            if (!w.emoji.isEmpty()) {
                pool.add(w);
            }
        }
        EnglishRepository.Word target = pool.get(rnd.nextInt(pool.size()));

        String answer = target.word;
        List<String> preferred = wordsOfTheme(target.theme, target.word);
        List<String> fallback = lv >= 5 ? allWords() : preferred;

        // 题干只给图：带上中文释义就等于把答案写在题目上
        String title = target.emoji + " 是哪个单词？";
        String hint = "这个图是「" + target.zh + "」，看清单词的首字母";

        return new Question(id(), lv, title, "看看这张图，是哪个单词？",
                options(rnd, answer, preferred, fallback), answer, hint);
    }
}
