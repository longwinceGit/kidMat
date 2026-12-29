package com.kidsmat.app.core.tts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.util.Locale;

/**
 * 缓存键规则：播报层第二块能跑 JVM 的部分。
 * <p>
 * 这些断言守的都是已经出过事的地方——它们坏掉时耳朵听不出来，
 * 只会表现为「改了设置没反应」或「中英文串音」，很难联想到缓存键：
 * <ul>
 *     <li>语速不进键 → 家长把「慢/标准/快」改档后仍命中旧文件，设置形同无效（v4 修的就是这个）；</li>
 *     <li>语言不进键 → 中英文同文本（{@code yes}）共用同一份音频（v3 修的）；</li>
 *     <li>音色/音调不进键 → 汉字、标题、例句三种预设互串。</li>
 * </ul>
 */
public class TtsCacheTest {

    private static final Locale ZH = Locale.SIMPLIFIED_CHINESE;
    private static final Locale EN = Locale.ENGLISH;
    private static final TtsManager.Preset P = TtsManager.Preset.TITLE;

    // ------------------------------------------------------------------
    // 键的组成：每个字段缺一不可
    // ------------------------------------------------------------------

    @Test
    public void key_containsVersionPrefix() {
        // 版本前缀让规则变更时旧缓存自然失效，不用写清理逻辑
        assertTrue(TtsCache.key("你好", P, ZH, 0).startsWith("v4|"));
    }

    @Test
    public void key_differsByLanguage() {
        // 同一句英文，中文引擎和英文引擎读法完全不同
        assertNotEquals(TtsCache.key("yes", P, ZH, 0), TtsCache.key("yes", P, EN, 0));
    }

    @Test
    public void key_differsByRateDelta() {
        // 家长语速档位：慢(-1)/标准(0)/快(+1) 必须是三个不同的缓存项
        String slow = TtsCache.key("你好", P, ZH, -1);
        String normal = TtsCache.key("你好", P, ZH, 0);
        String fast = TtsCache.key("你好", P, ZH, 1);
        assertNotEquals(normal, slow);
        assertNotEquals(normal, fast);
        assertNotEquals(slow, fast);
    }

    @Test
    public void key_differsByPreset() {
        assertNotEquals(TtsCache.key("你好", TtsManager.Preset.CHAR, ZH, 0),
                TtsCache.key("你好", TtsManager.Preset.SENTENCE, ZH, 0));
    }

    @Test
    public void key_sameInputStable() {
        // 重复调用必须得到同一个键，否则缓存永远命中不了
        assertEquals(TtsCache.key("你好", P, ZH, 0), TtsCache.key("你好", P, ZH, 0));
    }

    @Test
    public void key_carriesOriginalText() {
        // 原文进键（不是只进哈希），便于反查「这个文件念的什么」
        assertTrue(TtsCache.key("今天下雨", P, ZH, 0).contains("今天下雨"));
    }

    // ------------------------------------------------------------------
    // 文件名映射
    // ------------------------------------------------------------------

    @Test
    public void file_isMd5NamedMp3() {
        File dir = new File(System.getProperty("java.io.tmpdir"), "tts_cache_test");
        File f = new TtsCache(dir).file("你好", P, ZH, 0);
        String name = f.getName();
        assertTrue("应为 .mp3：" + name, name.endsWith(".mp3"));
        assertEquals("文件名应为 32 位 md5 + 后缀", 32 + 4, name.length());
        assertEquals(dir, f.getParentFile());
    }

    @Test
    public void file_distinguishesRateDelta() {
        File dir = new File(System.getProperty("java.io.tmpdir"), "tts_cache_test");
        TtsCache cache = new TtsCache(dir);
        assertNotEquals(cache.file("你好", P, ZH, 0), cache.file("你好", P, ZH, 1));
    }

    // ------------------------------------------------------------------
    // md5：稳定性与形状
    // ------------------------------------------------------------------

    @Test
    public void md5_isStableAndHex() {
        String h = TtsCache.md5("v4|zh|你好|4|3|5");
        assertEquals(32, h.length());
        assertTrue("应为小写十六进制：" + h, h.matches("[0-9a-f]{32}"));
        assertEquals(h, TtsCache.md5("v4|zh|你好|4|3|5"));
    }

    @Test
    public void md5_knownVector() {
        // 标准 MD5 测试向量，防止有人把算法换成 sha1 之类导致老缓存全失效
        assertEquals("e10adc3949ba59abbe56e057f20f883e", TtsCache.md5("123456"));
    }

    @Test
    public void md5_differentInputDiffers() {
        assertFalse(TtsCache.md5("你好").equals(TtsCache.md5("你好 ")));
    }

    @Test
    public void md5_handlesChinese() {
        // UTF-8 编码必须显式指定，否则不同平台对不同结果
        assertEquals(TtsCache.md5("水"), TtsCache.md5("水"));
        assertEquals(32, TtsCache.md5("水").length());
    }
}
