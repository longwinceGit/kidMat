package com.kidsmat.app.core.tts;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Build;

/**
 * 音频焦点：播报前申请，播完释放。
 * <p>
 * 从 {@link TtsManager} 拆出。它只封装 AudioManager 的两套 API
 * （API 26+ 用 {@link AudioFocusRequest}，之前用监听器重载），
 * 与令牌、播放器都没有关系，因此可以独立审视。
 * <p>
 * 放弃焦点必须用<b>同一个</b>监听器实例（API&lt;26），否则 {@code abandonAudioFocus}
 * 对不上，焦点会泄漏——所以监听器是字段而不是每次新建的匿名类。
 */
final class AudioFocusHelper {

    /** 使用 transient + duck：孩子听题时如果后台有音乐，压低而不是完全打断。 */
    private static final int FOCUS_MODE = AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK;

    private final AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    /** API<26 的音频焦点监听必须复用同一实例，否则 abandon 对不上、焦点泄漏。 */
    private final AudioManager.OnAudioFocusChangeListener focusListener = focusChange -> {
        // 临时让出焦点时无需特殊处理：MediaPlayer 是短句播报，结束后自然释放。
    };

    /** @param audioManager 可能为 null（极少数裁剪机没有音频服务），此时所有操作静默跳过。 */
    AudioFocusHelper(AudioManager audioManager) {
        this.audioManager = audioManager;
    }

    void request() {
        if (audioManager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (focusRequest == null) {
                focusRequest = new AudioFocusRequest.Builder(FOCUS_MODE)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build())
                        .build();
            }
            audioManager.requestAudioFocus(focusRequest);
        } else {
            audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, FOCUS_MODE);
        }
    }

    void abandon() {
        if (audioManager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (focusRequest != null) {
                audioManager.abandonAudioFocusRequest(focusRequest);
            }
        } else {
            audioManager.abandonAudioFocus(focusListener);
        }
    }

    /** 便捷构造：从 Context 取音频服务。 */
    static AudioFocusHelper of(Context context) {
        return new AudioFocusHelper((AudioManager) context.getSystemService(Context.AUDIO_SERVICE));
    }
}
