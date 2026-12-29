package com.kidsmat.app.core.tts;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * token 过期判定。
 * <p>
 * {@code TtsTokenStore.get()} 里那条「提前 1 小时刷新」的规则，坏掉时不会报错，
 * 只会表现成：播到一半 token 失效 → 合成失败 → 静默降级成机器音。
 * 孩子只会说「这个声音难听」，家长查不到原因。
 */
public class TtsTokenStoreTest {

    private static final long NOW = 1_700_000_000_000L;

    @Test
    public void valid_whenNotExpired() {
        assertTrue(TtsTokenStore.isValid("tok", NOW + 60_000, NOW));
    }

    @Test
    public void invalid_whenExpired() {
        assertFalse(TtsTokenStore.isValid("tok", NOW - 1, NOW));
    }

    @Test
    public void invalid_atExactExpiry() {
        // 边界取严：等于过期时刻即视为不可用，避免「刚过期仍拿去请求」吃一次 401
        assertFalse(TtsTokenStore.isValid("tok", NOW, NOW));
    }

    @Test
    public void invalid_whenNull() {
        assertFalse(TtsTokenStore.isValid(null, NOW + 60_000, NOW));
    }

    @Test
    public void invalid_whenEmpty() {
        // 百度异常响应里出现过 access_token=""，空串拿去下载只会得到 401
        assertFalse(TtsTokenStore.isValid("", NOW + 60_000, NOW));
    }
}
