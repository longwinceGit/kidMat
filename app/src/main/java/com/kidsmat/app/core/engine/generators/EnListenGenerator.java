package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 听音选图（题型：{@code en_listen}）——「听一听，是哪一个？🐱🐶🐷🐟」
 * <p>
 * 唯一一道「不看文字也能做」的英语题：题干只有喇叭图标，
 * 播一个单词，孩子从四张图里选。
 *
 * <h3>难点：TV 没有麦克风，但也没有触摸</h3>
 * 这类题必须有「再听一遍」的入口——孩子第一次走神就彻底做不了。
 * 播报绑在题干上（点题干重播），与拼音听力题同一套交互。
 *
 * <h3>干扰项</h3>
 * L3/L4 取同主题词（动物题出四个动物），L5 起跨主题混排。
 * 同主题的干扰最强：{@code cat/dog/pig/fish} 都是四足动物，
 * 必须真听懂才能选对；若混进 {@code sun/red/ten}，靠图类就能排除。
 */
public class EnListenGenerator extends AbstractEnGenerator {

    public EnListenGenerator(EnglishRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "en_listen";
    }

    @Override
    public String displayName() {
        return "听音选图";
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

        String answer = target.emoji;
        List<String> preferred = emojisOfTheme(target.theme, target.word);
        // L5 起跨主题，干扰面更宽：同主题只有 9 个，若不足 3 个会自动由兜底补齐
        List<String> fallback = lv >= 5 ? allEmojis() : preferred;

        String title = "🔊 听一听，是哪一个？\n（按确定键再听一遍）";
        String hint = "这个单词是「" + target.zh + "」";

        Question q = new Question(id(), lv, title, target.word,
                options(rnd, answer, preferred, fallback), answer, hint);
        // 先说明任务，再听两遍单词（中间停 600ms）。
        // 问句只说要做什么，不含单词本身，不泄题——与拼音听音题同一套交互。
        // 缺少这一段时孩子只听到「cat … cat」，不知道该去选图还是选词。
        q.askSpeech = "听一听，是哪一个？";
        // contentFirst=false：问句在前、发音在后（true 才是「材料先」）
        q.contentFirst = false;
        // C 档听音题：只播单词两遍，绝不加任何含答案的句子
        q.repeat = true;
        return q;
    }
}
