package com.kidsmat.app.core.fx;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.core.ui.ScreenConfig;

/**
 * 答题反馈的「听觉 + 触觉」通道（视觉通道在 {@code PracticeFragment} 里用属性动画做）。
 * <p>
 * 为什么不用 TTS 播「叮咚」：TTS 是排队串行的，一句反馈语音动辄一两秒；音效必须
 * 抢在语音之前 80ms 内出来，孩子才觉得「按下去就有反应」。所以这里用 SoundPool
 * 独立出声，不占 TTS 队列、不打断正在播的句子。
 * <p>
 * 触觉只在手机/平板上给：电视遥控器没有马达，{@code ScreenConfig.isTv()} 为真时直接跳过。
 * 音效与震动都受家长设置的「语音总开关」控制——家长关掉声音，不等于还留着震动。
 */
public final class FeedbackFx {

    /** 正确音效音量（SoundPool 0..1，留余量避免与 TTS 叠加削波）。 */
    private static final float VOLUME = 0.85f;
    /** 触觉时长（毫秒）：够感知，不会麻手。 */
    private static final long VIBRATE_MS = 30L;

    private static volatile FeedbackFx sInstance;

    private final Context context;
    private final SoundPool soundPool;
    private final Vibrator vibrator;
    private final boolean tv;

    private int correctSound;
    private int wrongSound;
    private boolean loaded;

    private FeedbackFx(Context context) {
        this.context = context.getApplicationContext();
        this.tv = ScreenConfig.get() != null && ScreenConfig.get().isTv();
        this.vibrator = (Vibrator) this.context.getSystemService(Context.VIBRATOR_SERVICE);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        this.soundPool = new SoundPool.Builder()
                .setMaxStreams(2)
                .setAudioAttributes(attrs)
                .build();
        this.soundPool.setOnLoadCompleteListener((pool, sampleId, status) -> loaded = true);
        // 预加载：第一次答题就要能出声，不能等 load 回调
        this.correctSound = soundPool.load(this.context, R.raw.sfx_correct, 1);
        this.wrongSound = soundPool.load(this.context, R.raw.sfx_wrong, 1);
    }

    public static FeedbackFx get(Context context) {
        if (sInstance == null) {
            synchronized (FeedbackFx.class) {
                if (sInstance == null) {
                    sInstance = new FeedbackFx(context);
                }
            }
        }
        return sInstance;
    }

    /**
     * 答题反馈总入口。
     *
     * @param correct 答对为 true
     */
    public void play(boolean correct) {
        if (!isSoundOn()) {
            return;
        }
        int id = correct ? correctSound : wrongSound;
        if (id != 0) {
            soundPool.play(id, VOLUME, VOLUME, 1, 0, 1f);
        }
        vibrate();
    }

    /** 家长关了语音总开关时，音效与震动一起静默（不打断流程，只是不出声）。 */
    private boolean isSoundOn() {
        return TtsManager.get(context).isVoiceEnabled();
    }

    private void vibrate() {
        if (tv || vibrator == null || !vibrator.hasVibrator() || !isSoundOn()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(
                    VIBRATE_MS, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            vibrator.vibrate(VIBRATE_MS);
        }
    }

    /** 音效是否已就绪（自检用）。 */
    public boolean isLoaded() {
        return loaded;
    }
}
