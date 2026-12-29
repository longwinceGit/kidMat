package com.kidsmat.app.core.tts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * 脚本分段判定：拉丁识别与「英文段绝不本地降级」的规则都在这里，且能跑 JVM 单测。
 * <p>
 * 为什么值得单独测：这两条规则以前只靠实机听。曾经英语题 {\code S} 的音标被中文 TTS
 * 念成「思」——本质就是英文段错误地走了本地合成。规则写在这里，回归就不用再装机器。
 */
public class SpeechScriptTest {

    // ------------------------------------------------------------------
    // 语言判定 → 是否允许本地降级
    // ------------------------------------------------------------------

    @Test
    public void chineseSegmentsAllowLocalFallback() {
        SpeechScript s = new SpeechScript(
                Arrays.asList("听一听，是哪个字母？", "这个音读作哪个字母？"),
                TtsManager.Preset.SENTENCE);
        assertFalse(s.latin[0]);
        assertTrue("中文段允许降级本地 TTS", s.allowLocal[0]);
        assertFalse(s.latin[1]);
    }

    @Test
    public void englishSegmentsNeverFallbackToLocal() {
        SpeechScript s = new SpeechScript(
                Arrays.asList("cat", "I see a cat"),
                TtsManager.Preset.TITLE);
        assertTrue(s.latin[0]);
        assertFalse("英文段失败必须静音，绝不能让中文 TTS 念成中式发音", s.allowLocal[0]);
        assertTrue(s.latin[1]);
        assertFalse(s.allowLocal[1]);
    }

    @Test
    public void mixedScriptJudgesEachSegmentIndependently() {
        SpeechScript s = new SpeechScript(
                Arrays.asList("看看这张图", "cat", "选一选"),
                TtsManager.Preset.TITLE);
        assertEquals("[false, true, false]", Arrays.toString(s.latin));
        assertEquals("[true, false, true]", Arrays.toString(s.allowLocal));
    }

    @Test
    public void nullPartIsTreatedAsNonLatin() {
        SpeechScript s = new SpeechScript(
                Arrays.asList(null, "猫"), TtsManager.Preset.TITLE);
        assertFalse(s.latin[0]);
        assertTrue(s.allowLocal[0]);
    }

    // ------------------------------------------------------------------
    // 本地音频段
    // ------------------------------------------------------------------

    @Test
    public void rawIdListMarksSegments() {
        SpeechScript s = new SpeechScript(
                Arrays.asList("听一听，是哪个字母？", "玻"),
                TtsManager.Preset.SENTENCE, 600,
                Arrays.asList(null, 42));
        assertFalse("问句要合成", s.isRawSegment(0));
        assertTrue("发音段是真人录音", s.isRawSegment(1));
        assertEquals(42, s.rawIds[1]);
        assertEquals("听音题两遍之间的静音", 600, s.gapMs);
    }

    @Test
    public void nullRawIdListLeavesAllZero() {
        SpeechScript s = new SpeechScript(
                Collections.singletonList("纯合成脚本"), TtsManager.Preset.TITLE);
        assertEquals(0, s.rawIds[0]);
        assertFalse(s.isRawSegment(0));
        assertEquals(0, s.gapMs);
    }

    @Test
    public void rawIdListShorterThanPartsIsSafe() {
        SpeechScript s = new SpeechScript(
                Arrays.asList("一", "二", "三"), TtsManager.Preset.TITLE, 0,
                Collections.singletonList(7));
        assertEquals(7, s.rawIds[0]);
        assertEquals(0, s.rawIds[1]);
        assertEquals(0, s.rawIds[2]);
        assertTrue(s.isRawSegment(0));
        assertFalse(s.isRawSegment(2));
    }

    @Test
    public void isRawSegmentRejectsOutOfRange() {
        SpeechScript s = new SpeechScript(
                Arrays.asList("一", "二"), TtsManager.Preset.TITLE);
        assertFalse(s.isRawSegment(-1));
        assertFalse(s.isRawSegment(99));
    }

    // ------------------------------------------------------------------
    // 初始状态
    // ------------------------------------------------------------------

    @Test
    public void startsAtFirstSegmentWithZeroDuration() {
        SpeechScript s = new SpeechScript(
                Arrays.asList("一", "二"), TtsManager.Preset.TITLE);
        assertEquals("脚本从头播", 0, s.index);
        assertEquals("累计时长从 0 起算", 0, s.durationMs);
        assertEquals(2, s.parts.size());
        assertEquals(2, s.latin.length);
        assertEquals(2, s.allowLocal.length);
        assertEquals(2, s.rawIds.length);
    }
}
