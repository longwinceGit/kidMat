package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * lit_antonym：「大」的反义词是哪个字？
 * <p>
 * 反义对是固定的常识，写死在代码里比放进 JSON 更合适（一共十几对，读一次就够）。
 * 只收<b>两个字都在关卡字表里</b>的对子（大小 / 多少 / 上下 / 左右 / 里外 / 来去 /
 * 开关 / 男女 / 早晚 / 出入 / 老少），保证题目里出现的字孩子都学过。
 * <p>
 * 干扰项取自别的对子——不能取同一对的另一个字，否则会出现两个正确答案。
 */
public class LitAntonymGenerator extends AbstractLitGenerator {

    /** 反义对；顺序即选项池顺序。 */
    private static final String[][] PAIRS = {
            {"大", "小"}, {"多", "少"}, {"上", "下"}, {"左", "右"},
            {"里", "外"}, {"来", "去"}, {"开", "关"}, {"男", "女"},
            {"早", "晚"}, {"出", "入"}, {"老", "少"},
    };

    public LitAntonymGenerator(LitDataRepository repo) {
        super(repo, "lit_antonym", "反义词");
    }

    @Override
    protected boolean supports(String zi) {
        return opposite(zi) != null;
    }

    @Override
    public Question generateAbout(SeedRandom rnd, int level, String zi) {
        String opposite = opposite(zi);
        if (opposite == null) {
            return null;
        }
        // 干扰项：别的对子里的字（同对的另一个字会被排除，否则有两个正确答案）
        List<String> pool = new ArrayList<>();
        for (String[] pair : PAIRS) {
            if (pair[0].equals(zi) || pair[1].equals(zi)) {
                continue;
            }
            pool.add(pair[0]);
            pool.add(pair[1]);
        }
        List<String> options = options(rnd, opposite, new ArrayList<String>(), pool);
        return make("lit_antonym", level, zi, "「" + zi + "」的反义词是哪个字？",
                "「" + zi + "」的反义词是哪个字？", options, opposite,
                "「" + zi + "」和「" + opposite + "」意思相反。");
    }

    /** 该字的反义词，没有返回 null。 */
    private String opposite(String zi) {
        for (String[] pair : PAIRS) {
            if (pair[0].equals(zi)) {
                return pair[1];
            }
            if (pair[1].equals(zi)) {
                return pair[0];
            }
        }
        return null;
    }
}
