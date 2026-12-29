package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 拼音认读生成器（题型：{@code py_read}）——「看汉字，选字母」。
 * <p>
 * 题干给出呼读音汉字（{@code 玻}），选项是字母（{@code b / p / d / q}）。
 * 干扰项优先取最小对立对（送气/平翘舌/前后鼻音），保证选项之间「长得像、听起来也像」。
 *
 * <h3>为什么题干用汉字而不是字母</h3>
 * 若题干是字母、选项是汉字，对韵母就退化成「选同形」——{@code a} 的选项里
 * 只有一个 {@code a}，孩子不用读就能选对。反过来出题才有认知负荷。
 *
 * <h3>为什么排除同音元素</h3>
 * {@code i}（衣）与整体认读 {@code yi}（衣）同音，若参与出题，
 * 「衣」会同时对应两个正确答案。见
 * {@link AbstractPyGenerator#callIsUnique(PinyinRepository.Unit)}。
 */
public class PyReadGenerator extends AbstractPyGenerator {

    public PyReadGenerator(PinyinRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "py_read";
    }

    @Override
    public String displayName() {
        return "拼音认读";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(1, Math.min(5, level));
        List<PinyinRepository.Unit> pool = uniqueCallUnits(lv);
        if (pool.isEmpty()) {
            pool = uniqueCallUnits(1);
        }
        PinyinRepository.Unit target = pool.get(rnd.nextInt(pool.size()));

        String answer = target.id;
        String title = "「" + target.call + "」读作哪个字母？";
        // 播呼读音汉字，绝不把字母丢给 TTS（b 会被念成英文 /biː/）
        String speech = target.call;

        List<String> preferred = new ArrayList<>(confusable(target.id));
        List<String> fallback = idsOf(target.type);

        String hint = target.tip == null || target.tip.isEmpty()
                ? "「" + target.call + "」就是 " + target.id
                : target.tip;

        Question q = new Question(id(), lv, title, speech,
                options(rnd, answer, preferred, fallback), answer, hint);
        // B 档：先播发音（材料），再问"读作哪个字母"——原 speech 只是材料，缺问句。
        // 发音用 res/raw 真人录音（b.mp3 → 玻），不交给 TTS 念成英文 /biː/
        q.askSpeech = "这个音读作哪个字母？";
        // contentFirst=true：先发音（材料）、再问句。改这里就等于改听感，勿随手翻
        q.contentFirst = true;
        q.audioUnit = target.id;
        return q;
    }
}
