package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 拼读合词（题型：{@code en_cvc}）——「c · a · t 连起来是哪个单词？」
 * <p>
 * 自然拼读的核心动作：把三个音 <b>合</b> 成一个词（blending）。
 * {@code c-a-t} 拆开读是三个音，连起来才是 {@code cat}。
 *
 * <h3>为什么选项只换首音</h3>
 * 干扰项全部来自同一词族（{@code bat / hat / mat}），韵尾 {@code -at} 完全一致，
 * 只有首音不同。孩子必须真的把首音和韵尾粘起来，才能分出哪个是 {@code cat}；
 * 如果选项是 {@code cat / dog / sun / red}，看长度、看首字母就能蒙对。
 *
 * <h3>为什么不播单词</h3>
 * 播了就把答案念出来了。这题练的是「字形 → 读音」的合成，
 * 靠的是字母本身，不需要音频。{@code speech} 是中文引导语。
 */
public class EnCvcGenerator extends AbstractEnGenerator {

    public EnCvcGenerator(EnglishRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "en_cvc";
    }

    @Override
    public String displayName() {
        return "拼读合词";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(3, Math.min(5, level));

        // 只用「三个字母、中间是元音」的标准 CVC 词，三拼拆解才成立
        List<EnglishRepository.Family> usable = new ArrayList<>();
        for (EnglishRepository.Family f : repo.families()) {
            if (f.words.size() >= 3 && isCvc(f)) {
                usable.add(f);
            }
        }
        if (usable.isEmpty()) {
            usable = repo.families();
        }
        EnglishRepository.Family family = usable.get(rnd.nextInt(usable.size()));

        int idx = rnd.nextInt(family.words.size());
        String answer = family.words.get(idx);
        String zh = idx < family.zh.size() ? family.zh.get(idx) : "";

        // 题干：三个字母用间隔号拆开，模拟拼读时的停顿
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < answer.length(); i++) {
            if (i > 0) {
                sb.append(" · ");
            }
            sb.append(answer.charAt(i));
        }
        String title = sb + " 连起来是哪个单词？";

        // 干扰项：同族换首音（bat / hat / mat），韵尾完全一致
        List<String> preferred = siblingsOf(family.family, answer);
        List<String> fallback = new ArrayList<>();
        for (EnglishRepository.Family f : repo.families()) {
            for (String w : f.words) {
                if (!w.equals(answer)) {
                    fallback.add(w);
                }
            }
        }

        String hint = zh.isEmpty()
                ? "把首音和韵尾连起来读一读"
                : "三个音连起来就是「" + zh + "」这个单词";

        // B 档：原 speech 只念了问句、三个音从未播出。改成字母名序列（英文音色逐个念），
        // 问句挪到 askSpeech。已知取舍：TTS 念不出 IPA，字母名是最接近的可懂近似。
        StringBuilder letters = new StringBuilder();
        for (int i = 0; i < answer.length(); i++) {
            if (i > 0) {
                letters.append(", ");
            }
            letters.append(Character.toUpperCase(answer.charAt(i)));
        }
        Question q = new Question(id(), lv, title, letters.toString(),
                options(rnd, answer, preferred, fallback), answer, hint);
        q.askSpeech = "把这三个音连起来读一读";
        return q;
    }

    /** 是否为标准 CVC：三个字母、中间字母是族元音。 */
    private boolean isCvc(EnglishRepository.Family f) {
        for (int i = 0; i < f.words.size(); i++) {
            String w = f.words.get(i);
            if (w.length() != 3 || !f.vowel.equals(w.substring(1, 2))) {
                return false;
            }
        }
        return true;
    }
}
