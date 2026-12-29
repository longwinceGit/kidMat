package com.kidsmat.app.core.tts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Locale;

/**
 * 播报时长估算：这是播报层第一个能跑 JVM 的单测。
 * <p>
 * 它守的是一条曾经出过事的规则——估算<b>只能偏保守</b>。
 * 早期按 145ms/字 估算，结果「正确答案」还没念完就切下一题，
 * 家长侧表现为「答对提示被打断」。现在 220ms/字再乘 1.6，宁可多等。
 */
public class SpeechTimingTest {

    private static final Locale ZH = Locale.SIMPLIFIED_CHINESE;
    private static final Locale EN = Locale.ENGLISH;

    /** 浮点乘法会有一两个 ulp 的误差，允许 ±1ms。 */
    private static void assertNear(long expected, long actual) {
        assertTrue("expected≈" + expected + " but was " + actual,
                Math.abs(expected - actual) <= 1);
    }

    // ------------------------------------------------------------------
    // 边界
    // ------------------------------------------------------------------

    @Test
    public void nullAndEmptyReturnZero() {
        assertEquals(0, SpeechTiming.estimate(null, ZH));
        assertEquals(0, SpeechTiming.estimate("", ZH));
        assertEquals(0, SpeechTiming.estimate(null, EN));
    }

    @Test
    public void nullLocaleFallsBackToChinese() {
        // 调用方从不传 null，但兜底不能崩，且按中文算
        assertNear(704, SpeechTiming.estimate("猫咪", null));
    }

    // ------------------------------------------------------------------
    // 中文：220ms/字 × 1.6
    // ------------------------------------------------------------------

    @Test
    public void chineseUsesPerCharacter() {
        assertNear(352, SpeechTiming.estimate("一", ZH));
        assertNear(704, SpeechTiming.estimate("猫咪", ZH));
        // 标点也算字符：TTS 确实会为逗号停顿
        assertNear(2112, SpeechTiming.estimate("你好，世界。", ZH));
    }

    // ------------------------------------------------------------------
    // 英文：380ms/词 × 1.6
    // ------------------------------------------------------------------

    @Test
    public void englishUsesPerWord() {
        assertNear(608, SpeechTiming.estimate("cat", EN));
        assertNear(2432, SpeechTiming.estimate("I see a cat", EN));
    }

    @Test
    public void englishIgnoresSurroundingAndRepeatedSpaces() {
        assertNear(608, SpeechTiming.estimate("   cat   ", EN));
        assertNear(1216, SpeechTiming.estimate("a   cat", EN));
    }

    @Test
    public void englishBlankStringCountsZeroWords() {
        assertEquals(0, SpeechTiming.estimate("    ", EN));
    }

    @Test
    public void englishIsNotCountedByCharacter() {
        // "I see a cat" 11 个字符若按中文算会得 3872ms，按词算只要 2432ms
        long byWord = SpeechTiming.estimate("I see a cat", EN);
        long byChar = SpeechTiming.estimate("I see a cat", ZH);
        assertTrue("英文必须比同长度中文短", byWord < byChar);
    }

    // ------------------------------------------------------------------
    // 保守性：这是防「提前切题」的核心约束
    // ------------------------------------------------------------------

    @Test
    public void estimateIsNeverShorterThanFastestRealSpeech() {
        // 童声最快 4.5 字/秒 → 每字 222ms。估算必须 ≥ 这个下限的 1.6 倍余量，
        // 否则骨架会早于声音结束就推进下一题。
        String text = "正确答案是这个";
        long estimate = SpeechTiming.estimate(text, ZH);
        long fastestReal = (long) Math.ceil(text.length() * 1000.0 / 4.5);
        assertTrue("估算 " + estimate + "ms 短于真实最快 " + fastestReal + "ms，会提前切题",
                estimate >= fastestReal);
    }

    @Test
    public void longerTextNeverEstimatesShorter() {
        long prev = 0;
        for (int n = 1; n <= 40; n++) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < n; i++) {
                sb.append('字');
            }
            long cur = SpeechTiming.estimate(sb.toString(), ZH);
            assertTrue("长度 " + n + " 的估算反而变短了", cur >= prev);
            prev = cur;
        }
    }
}
