package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 整体认读生成器（题型：{@code py_whole}）。
 * <p>
 * 整体认读音节（zhi chi shi ri zi ci si yi wu yu ye yue yuan yin yun ying）
 * 不能拼读、只能整体记住，是幼小衔接最容易和「声母 + 韵母」混淆的一组。
 * <p>
 * 两个方向轮换：
 * <ul>
 *     <li>「哪个是整体认读音节？」——干扰项放它的拆解成分（zh、z、i）；</li>
 *     <li>「哪个不是整体认读音节？」——干扰项放三个真正的整体认读音节。</li>
 * </ul>
 * 反向题逼孩子真的区分，而不是靠「看起来眼熟」蒙一个。
 */
public class PyWholeGenerator extends AbstractPyGenerator {

    public PyWholeGenerator(PinyinRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "py_whole";
    }

    @Override
    public String displayName() {
        return "整体认读";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(1, Math.min(5, level));
        List<PinyinRepository.Unit> wholes = repo.units(PinyinRepository.TYPE_WHOLE);

        // L5 起加入反向题（哪个不是整体认读），强化辨析
        boolean reverse = lv >= 5 && rnd.nextBoolean();

        if (reverse) {
            return reverseQuestion(rnd, lv, wholes);
        }

        PinyinRepository.Unit target = wholes.get(rnd.nextInt(wholes.size()));
        String answer = target.id;

        // 干扰项优先用它的拆解成分（zhi → zh / z / i），这正是孩子的易错点
        List<String> preferred = new ArrayList<>();
        String head = leadingInitial(target.id);
        if (head != null) {
            preferred.add(head);
            preferred.addAll(confusable(head));
        }
        preferred.add("z");
        preferred.add("zh");
        List<String> fallback = new ArrayList<>(idsOf(PinyinRepository.TYPE_INITIAL));
        fallback.addAll(idsOf(PinyinRepository.TYPE_FINAL));

        String hint = (target.tip == null || target.tip.isEmpty())
                ? target.id + " 要整体记住，不能拆开拼"
                : target.tip;

        return new Question(id(), lv, "下面哪个是整体认读音节？",
                "哪个是整体认读音节？",
                options(rnd, answer, preferred, fallback), answer, hint);
    }

    /** 「哪个不是整体认读音节？」——答案取声母/韵母，干扰项取三个整体认读。 */
    private Question reverseQuestion(SeedRandom rnd, int lv,
                                     List<PinyinRepository.Unit> wholes) {
        List<String> notWhole = new ArrayList<>();
        notWhole.addAll(idsOf(PinyinRepository.TYPE_INITIAL));
        notWhole.addAll(idsOf(PinyinRepository.TYPE_FINAL));
        notWhole.removeAll(idsOf(PinyinRepository.TYPE_WHOLE));

        String answer = notWhole.get(rnd.nextInt(notWhole.size()));

        List<String> preferred = new ArrayList<>();
        for (PinyinRepository.Unit u : wholes) {
            preferred.add(u.id);
        }
        // 保证 4 个选项：答案 + 三个整体认读
        List<String> options = options(rnd, answer, preferred, preferred);

        return new Question(id(), lv, "下面哪个不是整体认读音节？",
                "哪个不是整体认读音节？",
                options, answer,
                answer + " 是声母或韵母，可以拼读；整体认读音节只能整体记住");
    }

    /** 音节开头的声母（zhi → zh，yu → y），没有返回 null。 */
    private String leadingInitial(String plain) {
        for (int len = Math.min(2, plain.length()); len >= 1; len--) {
            String head = plain.substring(0, len);
            PinyinRepository.Unit u = repo.unit(head);
            if (u != null && u.isInitial()) {
                return head;
            }
        }
        return null;
    }
}
