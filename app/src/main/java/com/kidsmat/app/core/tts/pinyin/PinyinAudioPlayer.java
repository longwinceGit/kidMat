package com.kidsmat.app.core.tts.pinyin;

import android.content.Context;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.PinyinRepository;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 拼音点读音频播放器：播放 {@code res/raw} 下的真人发音 mp3。
 * <p>
 * <b>为什么在 {@code core.tts.pinyin} 子包</b>：它只服务拼音一个模块——77 个
 * {@code res/raw} 真人录音 + 呼读音规则，是唯一「独立媒体资源 / 独立读法规则 /
 * 独立失败回退」三项齐全的科目。公共 {@code core.tts} 只放与科目无关的引擎
 * （时序 / 令牌 / 缓存 / 通道）。按科目分包到此为止：数学只有 11 行符号表、
 * 英语只有 40 行音标规则，留在 {@code Speakable} 里，不另建包。
 * <p>
 * 为什么不用 TTS：单个字母交给中文 TTS 会念成英文字母（b → /biː/），
 * 而点读音频是真人按呼读音录制的（b → 玻），发音准确且一致。
 * <p>
 * 串行化设计（S1）：
 * <ul>
 *     <li>解码在单线程后台执行，避免 {@code MediaPlayer.create()} 阻塞主线程导致连点掉帧；</li>
 *     <li>每次播放带一个递增序号，回调时校验序号，连点只听到最后一条，不串音；</li>
 *     <li>播放前同步停掉 {@link TtsManager}（停播已改为同步），杜绝欢迎语与点读音叠加；</li>
 *     <li>音频焦点交给 TtsManager 统一申请/释放，这里不再单独抢焦点。</li>
 * </ul>
 */
public final class PinyinAudioPlayer {

    private static final String TAG = "PinyinAudioPlayer";
    private static volatile PinyinAudioPlayer instance;

    private final Context appCtx;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object playerLock = new Object();

    private MediaPlayer player;
    /** 播放序号：连点时只有最新一次会真正 start，旧任务回调直接作废。 */
    private volatile int playSerial;

    private PinyinAudioPlayer(Context context) {
        appCtx = context.getApplicationContext();
    }

    public static PinyinAudioPlayer get(Context context) {
        if (instance == null) {
            synchronized (PinyinAudioPlayer.class) {
                if (instance == null) {
                    instance = new PinyinAudioPlayer(context);
                }
            }
        }
        return instance;
    }

    /** 播放一个拼音单元（b / ü / zhi …）。 */
    public void playUnit(String unitId) {
        play(PinyinRepository.audioKeyOf(unitId));
    }

    /** 播放一个地图分类的提示音（声母 / 单韵母 / …）。 */
    public void playGroup(String group) {
        play(PinyinRepository.groupAudioKeyOf(group));
    }

    /** 停止当前点读音频（序号自增，排队中的旧任务会被作废）。 */
    public void stop() {
        playSerial++;
        releaseCurrent();
    }

    private void play(String rawName) {
        if (rawName == null || rawName.isEmpty()) {
            return;
        }
        final int serial = ++playSerial;
        // 欢迎语可能还在播：TtsManager.stop 已改为同步，这里不会再有叠加窗口
        TtsManager.get(appCtx).stop();
        releaseCurrent();

        int resId = appCtx.getResources().getIdentifier(rawName, "raw", appCtx.getPackageName());
        if (resId == 0) {
            Log.w(TAG, "缺少点读音频: " + rawName);
            showMissing();
            return;
        }
        executor.execute(() -> {
            if (serial != playSerial) {
                return; // 连点中被更新的请求取代
            }
            MediaPlayer mp = null;
            try {
                mp = MediaPlayer.create(appCtx, resId);
                if (mp == null) {
                    Log.w(TAG, "点读音频解码失败: " + rawName);
                    mainHandler.post(this::showMissing);
                    return;
                }
                final int mine = serial;
                final MediaPlayer created = mp;
                mp.setOnCompletionListener(m -> releaseIfCurrent(created, mine));
                mp.setOnErrorListener((m, what, extra) -> {
                    releaseIfCurrent(created, mine);
                    return true;
                });
                synchronized (playerLock) {
                    if (serial != playSerial) {
                        // 等锁期间又被连点取代，释放刚创建的实例
                        try {
                            created.release();
                        } catch (Exception ignored) {
                        }
                        return;
                    }
                    player = created;
                }
                mp.start();
            } catch (Exception e) {
                Log.w(TAG, "播放点读音频失败: " + rawName, e);
                if (mp != null) {
                    try {
                        mp.release();
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    /** 回调到达时确认仍是当前音频，避免释放掉新的一条。 */
    private void releaseIfCurrent(MediaPlayer mp, int serial) {
        if (serial != playSerial) {
            return;
        }
        synchronized (playerLock) {
            if (player == mp) {
                player = null;
            }
        }
        try {
            mp.stop();
        } catch (Exception ignored) {
        }
        try {
            mp.release();
        } catch (Exception ignored) {
        }
    }

    private void releaseCurrent() {
        MediaPlayer current;
        synchronized (playerLock) {
            current = player;
            player = null;
        }
        if (current == null) {
            return;
        }
        try {
            current.stop();
        } catch (Exception ignored) {
            // 已停止或未初始化，直接释放
        }
        try {
            current.release();
        } catch (Exception ignored) {
            // 释放失败不冒泡，避免打断点读交互
        }
    }

    /** 资源缺失时给孩子一条可见反馈，而不是静默无反应。 */
    private void showMissing() {
        Toast.makeText(appCtx, R.string.pinyin_audio_missing, Toast.LENGTH_SHORT).show();
    }
}
