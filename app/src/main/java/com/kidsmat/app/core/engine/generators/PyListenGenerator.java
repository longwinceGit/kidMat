package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 拼音听音选字母生成器（题型：{@code py_listen}）——纯听觉通道。
 * <p>
 * 与 {@link PyReadGenerator} 共用选项池，但<b>题干不显示汉字</b>：
 * 孩子必须听清「玻」才能选出 {@code b}。这是听觉辨识训练，
 * 看字作答的 py_read 无法替代。
 *
 * <h3>朗读脚本</h3>
 * 先念问句「听一听，是哪个字母？」，再播两遍发音，发音取自
 * {@code res/raw/b.mp3} 等真人录音（见 {@link Question#audioUnit}），
 * 不交给百度 TTS——TTS 读单字母 {@code b} 会念成英文 /biː/。
 * <p>
 * 问句只说「做什么」，不透露答案，所以不会像「读作哪个字母」那样泄题：
 * 题干文字里没有汉字，孩子仍然只能靠耳朵判断。
 */
public class PyListenGenerator extends AbstractPyGenerator {

    public PyListenGenerator(PinyinRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "py_listen";
    }

    @Override
    public String displayName() {
        return "听音选字母";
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
        // 题干故意不写汉字：写出来就变成 py_read 了
        String title = "🔊 听一听，是哪个字母？";
        // TTS 兜底文本：call 缺失时退回字母本身，绝不留空串（空串会让语音层整段跳过）
        String speech = target.call == null || target.call.isEmpty() ? target.id : target.call;

        List<String> preferred = new ArrayList<>(confusable(target.id));
        List<String> fallback = idsOf(target.type);

        Question q = new Question(id(), lv, title, speech,
                options(rnd, answer, preferred, fallback), answer,
                "刚才读的是「" + target.call + "」");
        // 先说明任务，再听两遍发音：孩子得先知道要做什么，听音才有意义。
        // 问句不含答案，不会破坏听觉训练。
        q.askSpeech = "听一听，是哪个字母？";
        // contentFirst=false：问句在前、发音在后（true 才是「材料先」）
        q.contentFirst = false;
        // C 档听音题：发音两遍（中间停 600ms）
        q.repeat = true;
        // 发音走本地真人录音；缺失时回落 speech（呼读音汉字）的 TTS
        q.audioUnit = target.id;
        return q;
    }
}
