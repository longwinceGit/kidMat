package com.kidsmat.app.core.engine.generators;

import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 字母音辨认（题型：{@code en_sound}）——「字母 B 在 ball 里读什么音？」
 *
 * <h3>这道题存在的理由</h3>
 * 中国孩子学英语最大的坑就是把「字母名」当「字母音」：
 * {@code B} 叫 /biː/，但在 {@code ball} 里读 /b/。自然拼读的第一步就是拆开这两件事，
 * 拆不开就永远拼不出 {@code bat}——会读成 /biː-eɪ-tiː/。
 * <p>
 * 所以题干刻意带上例词 {@code ball}，让孩子把「这个音」和「这个词」绑在一起，
 * 而不是问孤零零的「B 读什么」。
 *
 * <h3>音频</h3>
 * {@code speech} 播例词（{@code ball}）而不是音标：百度 TTS 读不了 IPA 符号。
 * 孩子听到 "ball"，再看选项里的 /b/ /d/ /p/ /kw/，靠「开头那个音」判断。
 */
public class EnSoundGenerator extends AbstractEnGenerator {

    /**
     * 按发音部位分组的字母音（同组最容易听混）。
     * <p>
     * 爆破音 b/p/d/t/g/k 位置相同、只差送气与清浊，是幼儿辨音的第一道难关；
     * 用形近字母当干扰项（W 对 M/N）反而不对——{@code /m/} 和 {@code /w/}
     * 在听觉上差得远，孩子一听就能排除，题目失去意义。
     * <p>
     * 干扰项因此按「听感」而非「字形」取。
     */
    private static final String[][] SOUND_FAMILIES = {
            {"/b/", "/p/", "/d/", "/t/", "/g/", "/k/"},   // 爆破音
            {"/m/", "/n/"},                                // 鼻音
            {"/f/", "/v/", "/s/", "/z/", "/h/"},           // 摩擦音
            {"/w/", "/j/", "/r/", "/l/"},                  // 半元音与流音
            {"/dʒ/", "/kw/", "/ks/"},                       // 破擦音与组合音
            {"/æ/", "/e/", "/ɪ/", "/ɒ/", "/ʌ/"},            // 五个短元音（A/E/I/O/U 的字母音）
    };

    public EnSoundGenerator(EnglishRepository repo) {
        super(repo);
    }

    @Override
    public String id() {
        return "en_sound";
    }

    @Override
    public String displayName() {
        return "字母音";
    }

    @Override
    public Question generate(SeedRandom rnd, int level) {
        int lv = Math.max(2, Math.min(5, level));
        List<EnglishRepository.Letter> pool = new ArrayList<>();
        for (EnglishRepository.Letter l : repo.lettersOfLevel(letterCap(lv))) {
            // 只取有音标、有例词的字母；Q 的 /kw/ 也保留（qu 组合是真实读音）
            if (!l.soundIpa.isEmpty() && !l.word.isEmpty()) {
                pool.add(l);
            }
        }
        if (pool.isEmpty()) {
            pool = repo.letters();
        }
        EnglishRepository.Letter target = pool.get(rnd.nextInt(pool.size()));

        String answer = target.soundIpa;
        // 干扰项优先取同发音部位的音（/b/ 对着 /p/ /d/ /t/ /k/），这才叫「听混」
        List<String> preferred = new ArrayList<>();
        for (String[] family : SOUND_FAMILIES) {
            boolean hit = false;
            for (String s : family) {
                if (s.equals(answer)) {
                    hit = true;
                    break;
                }
            }
            if (hit) {
                for (String s : family) {
                    if (!s.equals(answer)) {
                        preferred.add(s);
                    }
                }
                break;
            }
        }
        // 兜底：全体字母音（同音的 c/k 会被选项去重挡掉，不会出现两个正确答案）
        List<String> fallback = new ArrayList<>();
        for (EnglishRepository.Letter l : repo.letters()) {
            if (!l.soundIpa.isEmpty() && !l.soundIpa.equals(answer)) {
                fallback.add(l.soundIpa);
            }
        }

        String title = "字母 " + target.upper + " 在 " + target.word + " 里读什么音？";
        // hint 保持纯中文：答错时这句会被中文 TTS 念出来，
        // 混进 ball、/b/ 之类的拉丁字符会被读成「b-a-l-l」，反而干扰
        String hint = "听例词开头的那个音，别把它读成字母名";

        Question q = new Question(id(), lv, title, target.word,
                options(rnd, answer, preferred, fallback), answer, hint);
        // B 档：先播例词（英文音色，如 book），再问"这个字母读什么音"
        q.askSpeech = "这个字母在单词里读什么音？";
        // 正解段不能念音标：中文 TTS 把 /s/ 读成「思」（拼音），
        // 英文 TTS 把它读成字母名 /es/ —— 两种都正好否掉了本题要教的东西。
        // 改说「例词开头那个音」，屏幕 meanwhile 把正确音标标绿。
        q.answerSpeech = "答案就是例词开头那个音";
        return q;
    }
}
