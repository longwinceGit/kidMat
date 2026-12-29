package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * lit_stroke：「日」有几笔？
 * <p>
 * 笔画数来自 {@code lit_strokes.json}（200 个关卡字，取自 Unicode Unihan 的
 * kTotalStrokes），不是手写的估计值——手写的 200 个字里错几个，孩子就会记错几个。
 * <p>
 * 选项是数字，取 n-1 / n+1 / n+2，都是「数错一笔」会得到的值，
 * 靠猜（比如总选最大那个）不容易蒙对。
 */
public class LitStrokeGenerator extends AbstractLitGenerator {

    public LitStrokeGenerator(com.kidsmat.app.data.LitDataRepository repo) {
        super(repo, "lit_stroke", "数笔画");
    }

    @Override
    protected boolean supports(String zi) {
        return repo.strokeOf(zi) > 0;
    }

    @Override
    public Question generateAbout(SeedRandom rnd, int level, String zi) {
        int n = repo.strokeOf(zi);
        if (n <= 0) {
            return null;
        }
        // 候选数字：n-1 / n+1 / n+2 与 n 本身，取 4 个不重复的正数后打乱
        LinkedHashSet<Integer> set = new LinkedHashSet<>();
        set.add(n);
        for (int delta : new int[]{-1, 1, 2, -2, 3}) {
            int v = n + delta;
            if (v > 0 && set.size() < 4) {
                set.add(v);
            }
        }
        List<String> options = new ArrayList<>();
        for (Integer v : set) {
            options.add(String.valueOf(v));
        }
        options = rnd.shuffle(options);
        return make("lit_stroke", level, zi, "「" + zi + "」有几笔？",
                "「" + zi + "」这个字有几笔？", options, String.valueOf(n),
                "「" + zi + "」一共 " + n + " 笔。");
    }
}
