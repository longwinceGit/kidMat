package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 大小写配对（题型：{@code en_letter}）——「大写 B 的小写是？」
 * <p>
 * L1 只做「大写 → 小写」（教材顺序：先认大写，再落小写）；
 * L2 起随机双向，{@code b} 和 {@code B} 都要能互相找到。
 *
 * <h3>干扰项的讲究</h3>
 * 必须从形近组取（{@code b/d/p/q}），绝不用随机字母。
 * 若选项是 {@code b / m / z / w}，孩子看形状差得远就能排除，
 * 不辨方向也能全对；只有 {@code b/d/p/q} 一起出现时，
 * 「b 的肚子朝右」这个真正的认知点才被考到。
 *
 * <h3>朗读</h3>
 * 播大写字母本身（{@code B}）而不是 {{@code name} 里的 "bi"：
 * 英文 TTS 读单个字母就是标准的 /biː/，而读 "bi" 会念成 /bɪ/ 或字母拼读。
 */
public class EnLetterGenerator extends AbstractEnGenerator {

    public EnLetterGenerator(EnglishRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "en_letter";
    }

    @Override
    public String displayName() {
        return "大小写配对";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(1, Math.min(5, level));
        List<EnglishRepository.Letter> pool = repo.lettersOfLevel(letterCap(lv));
        if (pool.isEmpty()) {
            pool = repo.letters();
        }
        EnglishRepository.Letter target = pool.get(rnd.nextInt(pool.size()));

        // L1 只问大写→小写；L2 起双向
        boolean upperToLower = lv <= 1 || rnd.nextBoolean();
        String from = upperToLower ? target.upper : target.lower;
        String answer = upperToLower ? target.lower : target.upper;

        // 干扰项：同形近组的对应形态（b→d/p/q 的小写，B→D/P/Q 的大写）。
        // 这里刻意<b>不</b>限制在本级已学字母内：S 的形近伙伴 z 要到 L3 才学，
        // 但 s/z 字形确实像，正是要考的点；孩子不需要认识 z 也能看出两个不一样。
        // 反过来，若强行过滤，S 的选项会退化成 b/c/a 这种随便凑的字母，
        // 靠字形一眼就能排除，等于把题送掉
        List<String> preferred = new ArrayList<>();
        String anchor = upperToLower ? target.lower : target.upper;
        for (String c : repo.confusable(anchor)) {
            if (c.length() == 1) {
                preferred.add(c);
            }
        }
        // 兜底才限定本级池，保证所有选项都是学过的字母
        List<String> fallback = new ArrayList<>();
        for (EnglishRepository.Letter l : repo.letters()) {
            String form = upperToLower ? l.lower : l.upper;
            if (!form.equals(answer) && inPool(pool, form, upperToLower)) {
                fallback.add(form);
            }
        }

        String title = upperToLower
                ? "大写 " + from + " 的小写是？"
                : "小写 " + from + " 的大写是？";
        // 播字母名：英文 TTS 读单个大写字母即标准读音
        String speech = target.upper;
        String hint = "「" + from + "」和「" + answer + "」长得像，注意方向";

        Question q = new Question(id(), lv, title, speech,
                options(rnd, answer, preferred, fallback), answer, hint);
        // B 档：先播字母名（英文音色），再问大小写——按题目要求方向，避免答非所问
        q.askSpeech = upperToLower
                ? "这个大写字母的小写是哪个？"
                : "这个小写字母的大写是哪个？";
        return q;
    }

    /** 该字母形态是否在本级字母池内。 */
    private boolean inPool(List<EnglishRepository.Letter> pool, String form, boolean lower) {
        for (EnglishRepository.Letter l : pool) {
            if (lower ? l.lower.equals(form) : l.upper.equals(form)) {
                return true;
            }
        }
        return false;
    }
}
