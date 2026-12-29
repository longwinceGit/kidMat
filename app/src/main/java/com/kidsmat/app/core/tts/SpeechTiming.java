package com.kidsmat.app.core.tts;

import java.util.Locale;

/**
 * 播报时长估算：<b>纯函数，零 Android 依赖</b>，可以直接跑 JVM 单测。
 * <p>
 * 用途只有一个：本地 TTS 降级播放时拿不到真实时长，用它算一个「这句话大概要念多久」，
 * 供 {@code lastDurationMs} 与答题页的推进保险（{@code advanceGuard}）使用。
 * 在线合成和本地音频段有真实时长，不走这里。
 *
 * <h3>系数从哪来</h3>
 * 中文童声实际语速 3.5~4.5 字/秒，取中偏慢的 220ms/字；英文按词算 380ms/词。
 * 再乘 1.6 的安全系数——宁可多等，也不要在孩子还没听完时就切下一题
 * （这正是早期「正确答案没念完就跳题」的根因：估得偏短）。
 * <p>
 * 估算只用于「等多久」，不用于任何需要精确对齐的场景。
 */
public final class SpeechTiming {

    /** 中文每字毫秒数：童声中偏慢语速。 */
    private static final long MS_PER_CHAR = 220;

    /** 英文每词毫秒数。 */
    private static final long MS_PER_WORD = 380;

    /** 安全系数：宁可多等，不要提前切题。 */
    private static final double SAFETY_FACTOR = 1.6;

    private SpeechTiming() {
    }

    /**
     * 估算一句话念完要多久。
     *
     * @param text   播报文本，null 或空串返回 0
     * @param locale 语言；null 按中文处理（调用方从不传 null，这里只是兜底）
     * @return 毫秒，已含安全系数
     */
    public static long estimate(String text, Locale locale) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        long ms;
        if (locale != null && "en".equals(locale.getLanguage())) {
            String trimmed = text.trim();
            int words = trimmed.isEmpty() ? 0 : trimmed.split("\\s+").length;
            ms = (long) words * MS_PER_WORD;
        } else {
            ms = (long) text.length() * MS_PER_CHAR;
        }
        return (long) (ms * SAFETY_FACTOR);
    }
}
