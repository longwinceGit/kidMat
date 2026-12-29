package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * lit_evo：古人画的「圆圆的太阳」，是哪个字？
 * <p>
 * 象形字只有 6 个（日月山水火…），组不成一关，所以本题型刻意做得少而精：
 * 只对这 6 个字出题，其余字 {@code supports} 直接挡掉。
 * <p>
 * 原设计的题干是「这个甲骨文是哪个字」，配图画；答题壳只有文字选项，
 * 装不下 SVG，因此改为用 {@code lit_evolutions.json} 里已有的
 * 「圆圆的太阳 / 弯弯的月牙」这类一句话描述来问同一个认知点。
 */
public class LitEvoGenerator extends AbstractLitGenerator {

    public LitEvoGenerator(LitDataRepository repo) {
        super(repo, "lit_evo", "象形识字");
    }

    @Override
    protected boolean supports(String zi) {
        return evolutionOf(zi) != null;
    }

    @Override
    public Question generateAbout(SeedRandom rnd, int level, String zi) {
        LitDataRepository.Evolution evo = evolutionOf(zi);
        if (evo == null || evo.text == null || evo.text.isEmpty()) {
            return null;
        }
        // 干扰项：别的象形字优先（都是「画出来的字」，最容易混）
        List<String> otherEvo = new ArrayList<>();
        for (LitDataRepository.Evolution e : repo.evolutions()) {
            if (!e.zi.equals(zi)) {
                otherEvo.add(e.zi);
            }
        }
        List<String> options = options(rnd, zi, otherEvo, poolForLevel(level));
        return make("lit_evo", level, zi, "古人画的「" + evo.text + "」，是哪个字？",
                "古人照着" + evo.text + "造了一个字，是哪个字？", options, zi,
                evo.story);
    }

    private LitDataRepository.Evolution evolutionOf(String zi) {
        for (LitDataRepository.Evolution e : repo.evolutions()) {
            if (e.zi.equals(zi)) {
                return e;
            }
        }
        return null;
    }
}
