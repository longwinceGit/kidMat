package com.kidsmat.app.core.tts.pinyin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 拼音读法规则的纯解析部分。
 * <p>
 * 查仓库那一步（{@code toneExample} / {@code unit}）需要 Context，只能在设备自检里验；
 * 这里盯的是<b>常量和切分</b>：24 个调号 → 基字母的对照表错一个字符，孩子听到的就是
 * 另一个音，而这类错误在真机上只会表现成「读着怪」，不会失败。
 */
public class PinyinPronTest {

    @Test
    public void 无调号不解析() {
        assertNull(PinyinPron.parseTone("cat"));
    }

    @Test
    public void 单声母不算带调() {
        assertNull(PinyinPron.parseTone("b"));
    }

    @Test
    public void 空串不解析() {
        assertNull(PinyinPron.parseTone(""));
    }

    @Test
    public void 四声还原基字母与调号() {
        PinyinPron.Tone t = PinyinPron.parseTone("yuè");
        assertEquals("yue", t.plain);
        assertEquals(4, t.tone);
    }

    @Test
    public void 三声还原() {
        PinyinPron.Tone t = PinyinPron.parseTone("nǐ");
        assertEquals("ni", t.plain);
        assertEquals(3, t.tone);
    }

    @Test
    public void 带调ü保留不转v() {
        PinyinPron.Tone t = PinyinPron.parseTone("lǜ");
        assertEquals("lü", t.plain);
        assertEquals(4, t.tone);
    }

    @Test
    public void 全部二十四调号映射到正确基字母() {
        String marks = "āáǎàōóǒòēéěèīíǐìūúǔùǖǘǚǜ";
        String bases = "aaaaooooeeeeiiiiuuuuüüüü";
        for (int i = 0; i < marks.length(); i++) {
            String mark = String.valueOf(marks.charAt(i));
            PinyinPron.Tone t = PinyinPron.parseTone(mark);
            assertEquals("调号 " + mark + " 的基字母", String.valueOf(bases.charAt(i)), t.plain);
            assertEquals("调号 " + mark + " 的声调号", i % 4 + 1, t.tone);
        }
    }

    @Test
    public void 声调判定() {
        assertTrue(PinyinPron.hasTone("yuè"));
        assertTrue(PinyinPron.hasTone("ā"));
        assertFalse(PinyinPron.hasTone("cat"));
        assertFalse(PinyinPron.hasTone("b"));
        assertFalse(PinyinPron.hasTone(null));
    }

    @Test
    public void 无上下文时两入口都返回空() {
        assertNull(PinyinPron.ziOfTone(null, "yuè"));
        assertNull(PinyinPron.callOfInitial(null, "b"));
    }
}
