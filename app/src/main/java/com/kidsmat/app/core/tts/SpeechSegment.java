package com.kidsmat.app.core.tts;

/**
 * 混排脚本里的一段：要么是需要合成的一句话，要么是一段本地音频。
 * <p>
 * 拼音题必须混排——声母韵母是真人录音（{@code b.mp3} → 「玻」），
 * 交给中文 TTS 会念成英文 /biː/；而问句「听一听，是哪个字母」又要合成。
 * 两者拼在一条脚本里，靠 {@link #rawResId} 区分。
 */
public final class SpeechSegment {

    /** 合成文本；本地音频段为 null。 */
    final String text;

    /** {@code res/raw} 资源 id；0 表示文字段。 */
    final int rawResId;

    private SpeechSegment(String text, int rawResId) {
        this.text = text;
        this.rawResId = rawResId;
    }

    /** 需要合成的一段文字。 */
    public static SpeechSegment text(String text) {
        return new SpeechSegment(text, 0);
    }

    /** 直接播放的本地音频（{@code R.raw.xxx}）。 */
    public static SpeechSegment raw(int rawResId) {
        return new SpeechSegment(null, rawResId);
    }
}
