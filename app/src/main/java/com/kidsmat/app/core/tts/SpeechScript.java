package com.kidsmat.app.core.tts;

import java.util.List;

/**
 * 多段脚本的推进状态（S6-1）：中英混排的题目/反馈用。
 * <p>
 * 整段只在开头 {@code installToken} 一次，段间靠 {@code OnCompletionListener}
 * 投递到 executor 推进，绝不重入 {@code playerLock}。每段独立决定音色与是否
 * 允许本地降级（英文段失败静音，绝不念成「卡特」）。
 * <p>
 * 这是<b>纯状态 + 纯判定</b>，不含任何播放动作：谁播、怎么播由 {@link TtsManager}
 * 决定。所以它能脱离 Android 直接测——{@link #latin} / {@link #allowLocal} /
 * {@link #isRawSegment(int)} 的取值规则全在这里。
 * <p>
 * 唯一的非纯依赖是 {@link TtsManager.Preset}（音色语速参数）。它留在门面里没移出来，
 * 因为 12 个业务文件共 22 处引用它，为了一处依赖去动 22 个调用点不划算；
 * 同包引用不产生包间循环。
 */
final class SpeechScript {

    final List<String> parts;

    final TtsManager.Preset preset;

    /** 每段是否为拉丁文本（英文段走在线合成，失败静音）。 */
    final boolean[] latin;

    /** 每段是否允许本地 TTS 降级；英文段为 false。 */
    final boolean[] allowLocal;

    /**
     * 各段对应的 {@code res/raw} 资源 id；0 表示该段是文字段（走向上合成）。
     * <p>
     * 拼音声母/韵母是真人录音（{@code b.mp3} → 「玻」），交给中文 TTS 会念成
     * 英文 /biː/，所以这类段不合成、直接播本地文件；文件是真时长，
     * 顺手让 {@code lastDurationMs} 更准。
     */
    final int[] rawIds;

    /** 段间静音毫秒；speakScript 为 0，speakRepeated 为 gapMs。 */
    final int gapMs;

    /** 当前播到第几段。 */
    int index;

    /** 各段时长之和；本地降级拿不到真实时长时用字数估算。 */
    long durationMs;

    SpeechScript(List<String> parts, TtsManager.Preset preset) {
        this(parts, preset, 0, null);
    }

    SpeechScript(List<String> parts, TtsManager.Preset preset, int gapMs) {
        this(parts, preset, gapMs, null);
    }

    SpeechScript(List<String> parts, TtsManager.Preset preset, int gapMs, List<Integer> rawIdList) {
        this.parts = parts;
        this.preset = preset;
        this.gapMs = gapMs;
        this.latin = new boolean[parts.size()];
        this.allowLocal = new boolean[parts.size()];
        this.rawIds = new int[parts.size()];
        for (int i = 0; i < parts.size(); i++) {
            String part = parts.get(i);
            if (rawIdList != null && i < rawIdList.size() && rawIdList.get(i) != null) {
                rawIds[i] = rawIdList.get(i);
            }
            // 本地音频段不参与语言判定：它既不是英文也不是中文合成段
            latin[i] = part != null && Speakable.isLatinText(part);
            // 英文段只走在线合成 + 缓存，失败静音；中文段允许本地降级
            allowLocal[i] = !latin[i];
        }
    }

    /** 该段是否为本地音频段（不需要合成）。 */
    boolean isRawSegment(int i) {
        return i >= 0 && i < rawIds.length && rawIds[i] != 0;
    }
}
