package com.kidsmat.app.core.tts;

import android.util.Log;

import com.kidsmat.app.BuildConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * TTS 音频磁盘缓存：键规则、文件名映射、在线合成下载。
 * <p>
 * 从 {@link TtsManager} 拆出。这块不参与令牌抢占，也不碰播放时序，
 * 职责只有一件事：把「文本 + 音色参数」映射成一个 mp3 文件，没有就下载。
 * 拆出来之后键规则可以脱离设备单独验证——它历史上因为漏参数出过两次问题
 * （中英同文本串音、家长语速设置无效），靠耳朵听不出来。
 */
final class TtsCache {

    private static final String TAG = "TtsCache";
    private static final String TTS_URL = "https://tsn.baidu.com/text2audio";

    /** 键版本：改规则时自增，旧缓存自然失效（不做主动清理，避免误删正在播的文件）。 */
    private static final String KEY_VERSION = "v4";

    private final File dir;

    /** @param dir 缓存目录，不存在会自动创建。 */
    TtsCache(File dir) {
        this.dir = dir;
        if (!dir.exists()) {
            dir.mkdirs();
        }
    }

    /**
     * 缓存键：{@code v4|语言|文本|音色|语速|音调}。
     * <p>
     * 每个字段都是问题换来的：
     * <ul>
     *     <li>语言：v3 起加入。中英文同文本（如 {@code yes}）音频不同，共用会串音；</li>
     *     <li>语速：v4 起加入。家长把「慢/标准/快」改档后仍命中同一文件，设置形同无效；</li>
     *     <li>音色/音调：不同 preset（汉字/标题/例句）音色不同，不能共用。</li>
     * </ul>
     */
    static String key(String text, TtsManager.Preset preset, Locale locale, int spdDelta) {
        return KEY_VERSION + "|" + locale.getLanguage() + "|" + text + "|"
                + preset.per + "|" + (preset.spd + spdDelta) + "|" + preset.pit;
    }

    /** 缓存文件（可能尚未下载）。 */
    File file(String text, TtsManager.Preset preset, Locale locale, int spdDelta) {
        return new File(dir, md5(key(text, preset, locale, spdDelta)) + ".mp3");
    }

    /** 请求百度 TTS 并把 mp3 写入缓存文件，成功返回 true。 */
    boolean download(String text, TtsManager.Preset preset, Locale locale, String token,
                     File target, int spdDelta) {
        HttpURLConnection conn = null;
        try {
            String params = "tex=" + URLEncoder.encode(text, "UTF-8")
                    + "&tok=" + URLEncoder.encode(token, "UTF-8")
                    + "&cuid=" + URLEncoder.encode(android.provider.Settings.Secure.ANDROID_ID, "UTF-8")
                    + "&ctp=1&lan=" + URLEncoder.encode(locale.getLanguage(), "UTF-8")
                    + "&per=" + preset.per + "&spd=" + (preset.spd + spdDelta)
                    + "&pit=" + preset.pit
                    + "&vol=15&aue=3"; // aue=3 → mp3-16k（aue=4 在免费档返回裸 PCM，MediaPlayer 无法播放）
            conn = (HttpURLConnection) new URL(TTS_URL + "?" + params).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(15000);
            String contentType = conn.getContentType();
            if (conn.getResponseCode() != 200 || contentType == null
                    || !contentType.contains("audio")) {
                // 返回 JSON 错误体（如 token 失效），视为失败走降级
                return false;
            }
            // 免费档可能降级返回裸 PCM（audio/basic;codec=pcm），MediaPlayer 解析不了，直接判失败走本地 TTS
            if (contentType.contains("pcm") || contentType.contains("basic")) {
                Log.w(TAG, "baidu returned pcm not mp3: " + contentType);
                return false;
            }
            File tmp = new File(target.getAbsolutePath() + ".tmp");
            try (InputStream in = conn.getInputStream();
                 FileOutputStream out = new FileOutputStream(tmp)) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            }
            if (!tmp.renameTo(target)) {
                tmp.delete();
                return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    /** 缓存文件名用的稳定哈希；算法缺失时退化为 hashCode（同一进程内仍稳定）。 */
    static String md5(String s) {
        try {
            byte[] hash = MessageDigest.getInstance("MD5").digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }
}
