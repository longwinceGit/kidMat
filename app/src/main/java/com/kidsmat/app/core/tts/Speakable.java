package com.kidsmat.app.core.tts;

import android.content.Context;

import com.kidsmat.app.core.tts.pinyin.PinyinPron;

import java.util.ArrayList;
import java.util.List;

/**
 * 朗读化转换器（S6-1 地基组件）。
 *
 * <p>屏幕上的文本是为「看」设计的：数学符号、填空线、emoji、带调拼音、单个声母。
 * 这些字符直接喂给 TTS 会被念成「加号」「下划线」，或者把 {@code b} 念成英文 /biː/。
 * 本类在播报前统一过一遍，把「看的文本」转成「听的文本」，生成器完全不必关心。
 *
 * <h3>三条硬约束</h3>
 * <ol>
 *     <li><b>按段判定英文</b>：{@link #isLatinText(String)} 为真的段落必须原样交给英文音色，
 *         不能经过本转换器——否则 {@code cat} 会被拆成声母呼读音；</li>
 *     <li><b>无 Context 时只删不猜</b>：{@link #plain(String)} 遇到带调拼音直接删除整串，
 *         不做没有把握的猜测（自检与页面层不持有 Context 时用这个重载）；</li>
 *     <li><b>纯函数</b>：不持有状态、不申请资源，任何线程都能调用。</li>
 * </ol>
 *
 * <p>规则表对应方案文档 12.3.1。拼音专属规则（带调还原例字、声母呼读音）已下沉到
 * {@code com.kidsmat.app.core.tts.pinyin.PinyinPron}，本类只做通用清理与编排。
 * <p>
 * <b>不要搬走</b> {@link #isLatinText(String)} 与 {@link #isIpa(String)}：它们看起来
 * 像英语科目规则，实际是播报层判定「这段走中文音色还是英文音色」的依据
 * （{@code SpeechScript} 直接调用）。搬到科目包里，播放层就得反向依赖科目。
 */
public final class Speakable {

    private Speakable() { }

    // ------------------------------------------------------------------
    // 英文判定（从 TtsManager 下沉，序列播报与页面层共用同一份规则）
    // ------------------------------------------------------------------

    /**
     * 文本是否「纯拉丁」：含至少一个英文字母，且除空格/撇号/连字符/句读外没有别的字符。
     * <p>
     * 用途：序列播报按段决定音色与是否允许本地降级。含汉字、数字、填空线、
     * 声调符号都视为非纯拉丁——{@code I ___ a cat.} 必须走中文音色念成「I 什么 a cat」。
     */
    public static boolean isLatinText(String text) {
        if (text == null) {
            return false;
        }
        boolean hasLetter = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (isAsciiLetter(c)) {
                hasLetter = true;
            } else if (c == ' ' || c == '\'' || c == '-' || c == '.' || c == '?' || c == '!') {
                continue;
            } else {
                return false;
            }
        }
        return hasLetter;
    }

    private static boolean isAsciiLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    /**
     * 是否是音标记法：斜杠包裹的串，如 {@code /s/} {@code /dʒ/} {@code /kw/}。
     * <p>
     * 这类文本<b>绝不能</b>进 {@link #plain(android.content.Context, String)}：
     * 中间那个 {@code s} 会被当成拼音声母读成「思」——英语题里听到汉语拼音，
     * 孩子直接对不上。播报层遇到音标必须换成说话人听得懂的句子（见
     * {@code Question#answerSpeech}），兜底也只给中性词。
     */
    public static boolean isIpa(String text) {
        if (text == null) {
            return false;
        }
        String t = text.trim();
        return t.length() >= 3 && t.charAt(0) == '/' && t.charAt(t.length() - 1) == '/';
    }

    // ------------------------------------------------------------------
    // 对外转换入口
    // ------------------------------------------------------------------

    /** 无上下文版本：符号/emoji/填空/引号全部清理，带调拼音直接删除（不做拼音反查）。 */
    public static String plain(String text) {
        return convert(null, text);
    }

    /**
     * 完整版本：在 {@link #plain(String)} 的基础上，把带调拼音还原成例字、
     * 把单个声母还原成呼读音（b → 玻）。带 Context 的播报路径一律走这个重载。
     */
    public static String plain(Context context, String text) {
        return convert(context, text);
    }

    /**
     * 按换行拆成序列段，每段单独过 {@link #plain(Context, String)}。
     * 空段丢弃；返回值可直接喂给 {@code TtsManager.speakScript}。
     */
    public static List<String> parts(String text) {
        return parts(null, text);
    }

    /** 同上，带 Context 的拼音反查版本。 */
    public static List<String> parts(Context context, String text) {
        List<String> out = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return out;
        }
        for (String raw : text.split("[\r\n]+")) {
            String p = plain(context, raw);
            if (!p.isEmpty()) {
                out.add(p);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // 转换核心
    // ------------------------------------------------------------------

    private static String convert(Context context, String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length() + 16);
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);

            // 换行：plain 里当停顿（空格）；序列拆段由 parts() 负责
            if (c == '\n' || c == '\r') {
                sb.append(' ');
                i++;
                continue;
            }

            // emoji / 变体选择符 / 连接符：直接吞（🐱 是哪个单词？ → 是哪个单词？）
            int cp = Character.codePointAt(text, i);
            if (isEmoji(cp)) {
                i += Character.charCount(cp);
                continue;
            }

            // 填空位：＿＿ / ___ / ＿＿ → 什么
            if (c == '_' || c == '＿') {
                while (i < text.length() && (text.charAt(i) == '_' || text.charAt(i) == '＿')) {
                    i++;
                }
                sb.append("什么");
                continue;
            }

            // 空的全角括号（）→ 什么（非空括号按「只删括号」处理）
            if (c == '（' && i + 1 < text.length() && text.charAt(i + 1) == '）') {
                sb.append("什么");
                i += 2;
                continue;
            }

            // 只影响视觉的引号/括号 → 直接删
            if (isDropped(c)) {
                i++;
                continue;
            }

            // 数学符号 → 中文读法
            String op = operatorOf(c);
            if (op != null) {
                sb.append(op);
                i++;
                continue;
            }

            // 拉丁字母/声调符号连成的 token：带调的还原成例字，单个声母还原成呼读音
            if (isTokenChar(c)) {
                int end = i;
                while (end < text.length() && isTokenChar(text.charAt(end))) {
                    end++;
                }
                String token = text.substring(i, end);
                // 音标里的字母原样保留：/s/ 的 s 是音标符号，不是拼音声母，
                // 转成「思」孩子听到的是汉语拼音，和英语字母音完全不是一回事
                boolean inIpa = i > 0 && text.charAt(i - 1) == '/';
                if (inIpa) {
                    sb.append(token);
                } else if (PinyinPron.hasTone(token)) {
                    // 带调拼音 → 例字；查不到宁可静音，也不把 yuè 念成英文字母
                    String zi = PinyinPron.ziOfTone(context, token);
                    if (zi != null) {
                        sb.append(zi);
                    }
                } else {
                    // 单个声母 → 呼读音（b → 玻）；其余字母原样保留
                    String call = PinyinPron.callOfInitial(context, token);
                    sb.append(call != null ? call : token);
                }
                i = end;
                continue;
            }

            sb.append(c);
            i++;
        }
        return collapseSpaces(sb.toString());
    }

    /** 拼音 token 的组成字符：ASCII 字母或声调符号（调号表由 PinyinPron 持有）。 */
    private static boolean isTokenChar(char c) {
        return isAsciiLetter(c) || PinyinPron.isToneChar(c);
    }

    /** emoji 及 Unicode 变体/连接符：覆盖 U+1F300~U+1FAFF 与常见符号区。 */
    private static boolean isEmoji(int cp) {
        return cp >= 0x1F000 && cp <= 0x1FAFF
                || cp >= 0x2600 && cp <= 0x27BF
                || cp == 0xFE0F || cp == 0x200D;
    }

    /** 只影响视觉、朗读时必须删的字符。 */
    private static boolean isDropped(char c) {
        switch (c) {
            case '「': case '」': case '『': case '』':
            case '“': case '”': case '‘': case '’':
            case '"': case '\'':
            case '(': case ')': case '（': case '）':
                return true;
            default:
                return false;
        }
    }

    /** 数学符号 → 中文读法；非运算符返回 null。 */
    private static String operatorOf(char c) {
        switch (c) {
            case '+': return "加";
            case '-': case '−': return "减";
            case '×': case '✕': return "乘";
            case '÷': return "除以";
            case '=': return "等于";
            default: return null;
        }
    }

    /** 连续空白（含全角空格）合并为一个半角空格，并去掉首尾空白。 */
    private static String collapseSpaces(String s) {
        StringBuilder out = new StringBuilder(s.length());
        boolean pending = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\u3000') {
                pending = out.length() > 0;
            } else {
                if (pending) {
                    out.append(' ');
                    pending = false;
                }
                out.append(c);
            }
        }
        return out.toString();
    }
}
