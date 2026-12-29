package com.kidsmat.app.core.tts.pinyin;

import android.content.Context;

import com.kidsmat.app.data.PinyinRepository;

/**
 * 拼音读法规则：屏幕上的拼音怎么念。
 *
 * <p>从 {@link com.kidsmat.app.core.tts.Speakable} 下沉而来，只服务拼音一个科目。
 * 三条规则全是纯静态函数，不持有状态、不申请资源，任何线程都能调用：
 * <ol>
 *     <li><b>带调拼音 → 例字</b>：{@code yuè} 念成「月」，而不是逐字母念成英文。
 *         查不到例字宁可返回 null 让调用方静音，也不猜；</li>
 *     <li><b>单个声母 → 呼读音</b>：{@code b} 念「玻」而不是 /biː/，
 *         依据 {@link PinyinRepository#unit(String)} 的 {@code call} 字段；</li>
 *     <li><b>无 Context 不猜</b>：自检与页面层拿不到 Context 时一律返回 null，
 *         由调用方自行决定「原样保留」还是「删除」。</li>
 * </ol>
 *
 * <p>为什么单独成类而不是并进 {@code Speakable}：拼音是唯一有独立读法规则的科目
 * （77 个真人录音 + 声调还原 + 呼读音）。数学只有 6 个符号、英语只有音标判定，
 * 二者留在 {@code Speakable} 里，改拼音不会碰到它们，反之亦然。
 */
public final class PinyinPron {

    private PinyinPron() { }

    /** 声调符号 → 基字母，顺序与 {@code PinyinRepository.TONE_MARKS} 一致（每行 1~4 声）。 */
    private static final char[] TONE_CHARS = {
            'ā', 'á', 'ǎ', 'à', 'ō', 'ó', 'ǒ', 'ò', 'ē', 'é', 'ě', 'è',
            'ī', 'í', 'ǐ', 'ì', 'ū', 'ú', 'ǔ', 'ù', 'ǖ', 'ǘ', 'ǚ', 'ǜ'
    };
    private static final char[] TONE_BASE = {
            'a', 'a', 'a', 'a', 'o', 'o', 'o', 'o', 'e', 'e', 'e', 'e',
            'i', 'i', 'i', 'i', 'u', 'u', 'u', 'u', 'ü', 'ü', 'ü', 'ü'
    };

    // ------------------------------------------------------------------
    // 对外入口
    // ------------------------------------------------------------------

    /** 单个字符是否声调符号（{@code Speakable} 扫描拼音 token 时用）。 */
    public static boolean isToneChar(char c) {
        return toneIndex(c) >= 0;
    }

    /** token 内是否含调号（无调英文词 {@code cat}、声母 {@code b} 都返回 false）。 */
    public static boolean hasTone(String token) {
        if (token == null) {
            return false;
        }
        for (int i = 0; i < token.length(); i++) {
            if (isToneChar(token.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 带调拼音串 → 例字。
     *
     * @return 例字；无调号、无 Context 或仓库查不到时返回 null（调用方据此静音，
     * 不要把拼音原样喂给中文 TTS——{@code yuè} 会被念成英文字母）
     */
    public static String ziOfTone(Context context, String token) {
        Tone t = parseTone(token);
        if (t == null || context == null) {
            return null;
        }
        PinyinRepository repo = PinyinRepository.get(context);
        String zi = repo.toneExample(t.plain, t.tone);
        if (zi == null && t.plain.indexOf('ü') >= 0) {
            // 仓库音节表用 v 代表 ü（与 raw 资源名同规则），两种写法都试一次
            zi = repo.toneExample(t.plain.replace('ü', 'v'), t.tone);
        }
        return zi;
    }

    /**
     * 单个声母 → 呼读音（{@code b} → 玻）。
     *
     * @return 呼读音；不是单字符、无 Context、或该字母不在声母表时返回 null
     */
    public static String callOfInitial(Context context, String token) {
        if (context == null || token == null || token.length() != 1) {
            return null;
        }
        PinyinRepository.Unit u = PinyinRepository.get(context).unit(token.toLowerCase());
        return u != null && u.isInitial() ? u.call : null;
    }

    // ------------------------------------------------------------------
    // 解析（包内可见：供 JVM 单测覆盖 24 个调号映射）
    // ------------------------------------------------------------------

    /**
     * 带调拼音 token → 无调音节 + 声调号；无调号返回 null。
     * <p>
     * 之所以包内可见而不是纯私有：{@code TONE_CHARS} 与 {@code TONE_BASE} 是
     * 24 项的对照表，错一个字符就是读错一个字，而查仓库那一步需要 Context、
     * JVM 单测碰不到。把「解析」独立出来，这张表就能被单测逐项盯住。
     */
    static Tone parseTone(String token) {
        if (token == null) {
            return null;
        }
        StringBuilder plain = new StringBuilder(token.length());
        int tone = 0;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            int idx = toneIndex(c);
            if (idx >= 0) {
                plain.append(TONE_BASE[idx]);
                tone = idx % 4 + 1;
            } else {
                plain.append(Character.toLowerCase(c));
            }
        }
        if (tone < 1 || plain.length() == 0) {
            return null;
        }
        return new Tone(plain.toString(), tone);
    }

    /** 解析结果：无调音节 + 声调号（1~4）。 */
    static final class Tone {
        final String plain;
        final int tone;

        Tone(String plain, int tone) {
            this.plain = plain;
            this.tone = tone;
        }
    }

    /** 字符在调号表中的下标，-1 表示不是调号。 */
    private static int toneIndex(char c) {
        for (int i = 0; i < TONE_CHARS.length; i++) {
            if (TONE_CHARS[i] == c) {
                return i;
            }
        }
        return -1;
    }
}
