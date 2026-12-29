package com.kidsmat.app.core.tts;

import android.content.Context;
import android.util.Log;

import com.kidsmat.app.BuildConfig;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.model.ProgressData;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * 百度 TTS 的 access_token：换取、缓存、过期刷新。
 * <p>
 * 从 {@link TtsManager} 拆出。它只和「网络 + 配置」打交道，不碰播放器、不碰令牌，
 * 因此可以完全独立地推演：token 什么时候该刷新、失败为什么要静默返回 null。
 * <p>
 * 失败一律返回 {@code null} 而不是抛异常——调用方的正确反应都是「降级到本地 TTS」，
 * 拿不到 token 不是错误，只是这条链路暂时不可用。
 */
final class TtsTokenStore {

    private static final String TAG = "TtsTokenStore";
    private static final String TOKEN_URL = "https://openapi.baidu.com/oauth/2.0/token";

    /** 百度默认有效期 30 天；这里提前 1 小时刷新，避免跨过边界时正在播报却已失效。 */
    private static final long DEFAULT_EXPIRE_S = 2592000L;

    private final Context context;

    TtsTokenStore(Context context) {
        this.context = context.getApplicationContext();
    }

    /**
     * 缓存的 token 是否仍然可用。
     * <p>
     * 纯函数，便于单测——「提前 1 小时刷新」这条规则坏掉时表现为随机播放失败，
     * 而失败会静默降级成机器音，很难从听感追到根因。
     */
    static boolean isValid(String token, long expireAt, long now) {
        return token != null && !token.isEmpty() && now < expireAt;
    }

    /** 取有效 token；缓存未过期直接返回，否则刷新；失败返回 null（走降级）。 */
    String get() {
        ProgressStore store = ProgressStore.get(context);
        ProgressData data = store.data();
        if (isValid(data.ttsToken, data.ttsTokenExpire, System.currentTimeMillis())) {
            return data.ttsToken;
        }
        if (BuildConfig.BAIDU_TTS_API_KEY.startsWith("PLACEHOLDER")) {
            return null; // 未配置密钥（开源构建），直接降级
        }
        HttpURLConnection conn = null;
        try {
            String url = TOKEN_URL
                    + "?grant_type=client_credentials"
                    + "&client_id=" + URLEncoder.encode(BuildConfig.BAIDU_TTS_API_KEY, "UTF-8")
                    + "&client_secret=" + URLEncoder.encode(BuildConfig.BAIDU_TTS_SECRET_KEY, "UTF-8");
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            if (conn.getResponseCode() != 200) {
                return null;
            }
            StringBuilder sb = new StringBuilder();
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    sb.append(new String(buf, 0, n));
                }
            }
            JSONObject json = new JSONObject(sb.toString());
            String token = json.optString("access_token", null);
            if (token == null || token.isEmpty()) {
                return null;
            }
            long expiresAt = System.currentTimeMillis()
                    + (json.optLong("expires_in", DEFAULT_EXPIRE_S) - 3600) * 1000L; // 提前 1 小时刷新
            data.ttsToken = token;
            data.ttsTokenExpire = expiresAt;
            store.save();
            return token;
        } catch (Exception e) {
            Log.w(TAG, "token request failed: " + e);
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
}
