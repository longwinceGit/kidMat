package com.kidsmat.app.model;

import java.io.Serializable;
import java.util.List;

/**
 * 动态生成的一道题目。
 * <p>
 * 题目由 {@code QuestionEngine} 算法化生成，不依赖静态题库：
 * title 为题干（含朗读文本），options 为选项（空列表表示填空题），
 * answer 为正确答案文本。
 * <p>
 * 实现 {@link Serializable} 只有一个用途：练习中途进程被系统回收时，
 * 整轮题目随 {@code SavedStateHandle} 落盘，回来还是原来那 10 道题。
 * 之所以不存 seed 重放，是因为出题依赖答题过程中变动的自适应难度，
 * 重放必然得到不同的题（见 docs/阶段A实施清单.md §1.2）。
 */
public class Question implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 题型 id，与 Generator 的 {@code id()} 一致，如 "add_sub"。 */
    public final String genType;

    /** 生成该题时的难度等级 L1~L5。 */
    public final int level;

    /** 题干。 */
    public final String title;

    /** 朗读文本（题干的口语化版本，供 TTS 使用）。 */
    public final String speech;

    /** 选项；空列表表示非选择题（填空/操作题）。 */
    public final List<String> options;

    /** 正确答案（与 options 中某项一致，或为填空答案）。 */
    public final String answer;

    /** 答错时的提示语，可为 null。 */
    public final String hint;

    /**
     * 本题考的汉字（识字题才有，其余题型为 null）。
     * <p>
     * 掌握度按「字」记账，而一道题的答案不一定就是那个字（拼音题答案是 pinyin、
     * 笔画题答案是数字）。生成器在出题时把被考的字挂在这里，答题页据此写入
     * {@code ProgressData.charMastery}，不必反解题干。
     */
    public String target;

    // ---- 播报脚本（S6-3）------------------------------------------------
    // 四个字段都是 String/boolean，旧快照反序列化得到 null/false，
    // 正好等于「A 档单段播报」，不需要迁移代码，serialVersionUID 保持不变。

    /**
     * 题干的「问句」部分，可为 null。
     * <p>
     * null 表示 {@link #speech} 本身就是一句完整的话（A 档 25 个题型），播报层只播一段。
     * 非 null 时按 {@link #contentFirst} 拼成两段播报：B 档 10 个题型用。
     * <p>
     * 听音题（C 档）必须为 null——给听音题加问句会泄题。
     */
    public String askSpeech;

    /** 两段播报顺序：true = 先材料后问句（默认），false = 先问句后材料。 */
    public boolean contentFirst = true;

    /** 听音题：把 {@link #speech} 播两遍，中间自动停 600ms。默认 false。 */
    public boolean repeat;

    /**
     * 口语化讲解，只给语音用，可为 null。
     * <p>
     * 与 {@link #hint} 的分工：hint 给眼睛看（含 + − = 与拼音串，排版紧凑），
     * explain 给耳朵听（中文口语、无符号、带具体数值）。
     * null 时由 {@code Speakable.plain(hint)} 兜底，第一版可不写。
     */
    public String explain;

    /**
     * 「正解」段的整句朗读文本，可为 null。
     * <p>
     * 非空时<b>整句替换</b>「正确答案是「X」」模板：有些答案没法直接念。
     * 典型是音标题（{@code en_sound}）——答案是 {@code /s/}，
     * 中文 TTS 会把里面的 {@code s} 当拼音声母读成「思」，
     * 英文音色又会读成字母名 /es/，两种都错，而正确回答是「例词开头那个音」。
     * <p>
     * 只影响<b>语音</b>：屏幕仍显示音标，答错时还会把正确项标绿，
     * 孩子看得见具体是哪个符号，耳朵只需要被告知「是哪个位置上的音」。
     * 旧快照反序列化为 null，等于用默认模板，不需要迁移。
     */
    public String answerSpeech;

    /**
     * 拼音单元 id（{@code b} / {@code zh} / {@code ü} …），非空表示<b>题干发音走本地真人录音</b>。
     * <p>
     * 为什么不用 TTS 念：中文 TTS 读单字母 {@code b} 会念成英文 /biː/，
     * 而 {@code res/raw/b.mp3} 是按呼读音录的（b → 「玻」），与教材一致。
     * 播报层据此拼「问句（合成）+ 发音（本地音频）」的混排脚本；
     * 资源缺失时自动回落到 {@link #speech} 的 TTS 朗读，不会没声音。
     * <p>
     * 旧快照反序列化为 null，等于「本题发音交给 TTS」，不需要迁移。
     */
    public String audioUnit;

    /**
     * 数的组成（compose）的二叉树结构，其余题型为 null。
     * <p>
     * 有值时答题页把题干画成「整体 → 两部分」的分合树，而不是一行文字：
     * 幼儿园到一年级都用这张图讲数的分与合，孩子看图比读长句快。
     * 注意 {@link #title} 仍是题干的<b>唯一</b>文本表征 —— 复盘记录、
     * 家长报告、朗读、自检全部只认 title，图形只是显示层的替身。
     */
    public ComposeTree composeTree;

    /**
     * 认识时间（clock）的钟面，其余题型为 null。
     * <p>
     * 只有 L1（整时）、L2（半时）这两种「读钟」题会带钟面 —— 孩子要读的就是
     * 两根针的位置，用文字写「时针指向 3，分针指向 12」等于让他自己在脑子里摆钟。
     * L3 的经过时间、L4/L5 的星期推算没有钟面可读，保持纯文字。
     * <p>
     * 同 {@link #composeTree}：{@link #title} 仍是题干唯一的文本表征。
     */
    public ClockFace clock;

    public Question(String genType, int level, String title, String speech,
                    List<String> options, String answer, String hint) {
        this.genType = genType;
        this.level = level;
        this.title = title;
        this.speech = speech == null ? title : speech;
        this.options = options == null ? java.util.Collections.emptyList() : options;
        this.answer = answer;
        this.hint = hint;
    }

    /** 是否为选择题。 */
    public boolean isChoice() {
        return !options.isEmpty();
    }

    /** 答案是否正确（选择题比对文本，填空题去除首尾空格后比对）。 */
    public boolean check(String input) {
        if (input == null) {
            return false;
        }
        return input.trim().equals(answer.trim());
    }

    /**
     * 数的组成二叉树：整体在上、左叶与右叶在下，其中一个位置是未知（问号）。
     * <p>
     * 三种问法共用同一套数据：
     * <ul>
     *     <li>{@link #UNKNOWN_WHOLE}「3 和 5 合起来是几？」—— 顶部为问号（合成）；</li>
     *     <li>{@link #UNKNOWN_LEFT}「8 可以分成几和 3？」—— 左叶为问号；</li>
     *     <li>{@link #UNKNOWN_RIGHT}「8 可以分成 3 和几？」—— 右叶为问号（当前主用）。</li>
     * </ul>
     * 恒有 {@code whole == left + right}，未知位的数值就是 {@code Question#answer}。
     */
    public static final class ComposeTree implements Serializable {

        private static final long serialVersionUID = 1L;

        public static final int UNKNOWN_WHOLE = 0;
        public static final int UNKNOWN_LEFT = 1;
        public static final int UNKNOWN_RIGHT = 2;

        /** 整体（上）。 */
        public final int whole;
        /** 左叶。 */
        public final int left;
        /** 右叶。 */
        public final int right;
        /** 未知位：{@link #UNKNOWN_WHOLE} / {@link #UNKNOWN_LEFT} / {@link #UNKNOWN_RIGHT}。 */
        public final int unknown;

        public ComposeTree(int whole, int left, int right, int unknown) {
            this.whole = whole;
            this.left = left;
            this.right = right;
            this.unknown = unknown;
        }

        /** 数据是否自洽：整体等于两部分之和，未知位合法。 */
        public boolean isValid() {
            return whole > 0
                    && left > 0
                    && right > 0
                    && left + right == whole
                    && unknown >= UNKNOWN_WHOLE
                    && unknown <= UNKNOWN_RIGHT;
        }

        /** 未知位应填的数值（即答案）。数据非法时返回 -1。 */
        public int unknownValue() {
            switch (unknown) {
                case UNKNOWN_WHOLE:
                    return whole;
                case UNKNOWN_LEFT:
                    return left;
                case UNKNOWN_RIGHT:
                    return right;
                default:
                    return -1;
            }
        }
    }

    /**
     * 钟面时间：时针指向 {@link #hour}（1~12），分针指向 {@link #minute}（0~59）。
     * <p>
     * 幼小衔接只出整时（minute = 0）与半时（minute = 30），但数据按真实时钟建模，
     * 指针角度由 minute 精确算出 —— 半时的时针必须停在两个数字中间，
     * 若简化成「时针指整点」，孩子看到的图就是错的。
     */
    public static final class ClockFace implements Serializable {

        private static final long serialVersionUID = 1L;

        /** 时针所指小时，1~12。 */
        public final int hour;
        /** 分针所指分钟，0~59。 */
        public final int minute;

        public ClockFace(int hour, int minute) {
            this.hour = hour;
            this.minute = minute;
        }

        /** 数据是否合法：小时 1~12，分钟 0~59。 */
        public boolean isValid() {
            return hour >= 1 && hour <= 12 && minute >= 0 && minute < 60;
        }

        /** 是否整时（分针指向 12）。 */
        public boolean isWholeHour() {
            return minute == 0;
        }
    }
}
