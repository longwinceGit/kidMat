package com.kidsmat.app.core.tts;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import com.kidsmat.app.data.ProgressStore;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 语音播报管理器（百度在线 TTS 为主，本地 TextToSpeech 降级兜底）。
 * <p>
 * 结构（本类只管编排；可独立验证的部分已拆到同包）：
 * <ul>
 *     <li><b>TokenManager</b>（{@link TtsTokenStore}）：用 API Key/Secret 换 access_token，
 *         缓存到进度文件，过期自动刷新；刷新失败降级本地 TTS；</li>
 *     <li>{@link TtsCache}：磁盘缓存键规则、文件名映射、在线合成下载。
 *         不参与令牌抢占，键规则见 {@code TtsCache.key}；</li>
 *     <li>{@link SpeechTiming} / {@link SpeechScript} / {@link SpeechSegment}
 *         / {@link SpeechChannel}：时长估算、多段脚本状态、混排段、两级通道；
 *         这四样零 Android 依赖，有 JVM 单测；</li>
 *     <li><b>Speaker</b>：speak(text, preset)；先查缓存 → 未命中请求百度 →
 *         失败降级本地 TTS；播报前申请音频焦点。</li>
 * </ul>
 * 单例，App 级生命周期；所有网络与磁盘 IO 在单线程后台执行器完成。
 */
public final class TtsManager {

    private static final String TAG = "TtsManager";

    /** 播报预设：全部使用度丫丫童声（per=4，适合儿童练习场景，与网页版同源）。 */
    public enum Preset {
        /** 读单个汉字：童声音色、慢速。 */
        CHAR(4, 3, 6),
        /** 读题目/答题反馈：童声音色、慢速。 */
        TITLE(4, 3, 5),
        /** 读例句/引导语：童声音色、稍快。 */
        SENTENCE(4, 4, 5);

        final int per;
        final int spd;
        final int pit;

        Preset(int per, int spd, int pit) {
            this.per = per;
            this.spd = spd;
            this.pit = pit;
        }
    }

    private static volatile TtsManager instance;

    private final Context context;
    private final AudioFocusHelper focus;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    /** 磁盘缓存：键规则与下载落盘都在这里，与播放时序无关。 */
    private final TtsCache cache;
    /** access_token：换取与过期刷新，同样与播放时序无关。 */
    private final TtsTokenStore tokenStore;

    private TextToSpeech localTts;
    private boolean localTtsReady;
    /** 当前本地 TTS 播报的令牌（本地一次只播一条）。 */
    private SpeakToken pendingLocalToken;
    private MediaPlayer player;
    /** 保护 MediaPlayer 的创建/复位/播放/停止，避免后台线程与主线程 stop 并发。 */
    private final Object playerLock = new Object();

    /**
     * 当前在播（或排队准备播）的回调令牌。
     * <p>
     * 单个 MediaPlayer 的 reset 会清掉前一条的 CompletionListener，导致它的 onDone
     * 永远不触发——答题反馈链就卡在 10 秒兜底上。这里用令牌在<b>被抢占时主动结算</b>：
     * 每次新播报/停止先把旧令牌的回调执行一次（幂等），保证等待方总能被唤醒。
     */
    private volatile SpeakToken activeToken;

    /**
     * 播放「代次」：每次向 {@link MediaPlayer} 装载新数据时自增，回调里比对代次丢弃过期事件。
     * <p>
     * <b>为什么必须有</b>：{@code player.reset()} 掐断上一段音频后，某些设备（模拟器尤甚）
     * 会把旧的 {@code onError(1, -1010)} / {@code onCompletion} 迟到投递。此时监听器已被
     * 新一段覆盖，迟到事件会被当成「新这段播完了」——脚本于是跳段，反馈没念完就推进。
     * 代次校验让这类跨代回调一律作废。
     */
    private volatile long playGen;

    /** 最近一次 speakScript 是否有英文段被静音跳过（供英语题提示「听不到发音」）。 */
    private volatile boolean lastScriptSilent;

    /**
     * 最近一次（含多段脚本）播报的累计时长，供页面层算推进保险。
     * <p>
     * 单段 = 一条音频时长；脚本 = 各段之和；本地降级按字数估算。
     * 页面层不再写死 3000ms，而是 {@code clamp(lastDurationMs()+1200, 2500, 15000)}。
     */
    private volatile long lastDurationMs;

    /** 一次播报的完成回调句柄，{@link #settle(SpeakToken, boolean)} 保证只回调一次。 */
    private static final class SpeakToken {
        final Runnable callback;
        final boolean isSilentOnly;
        /**
         * 发起者（通常是 Fragment 实例），null 表示全局播报。
         * <p>
         * 用途见 {@link #stopPage(Object)}：页面销毁时只能停「自己发起的那一条」。
         */
        final Object owner;
        /** 通道（S6-1）：CONTENT 抢占一切；UI 只在空闲时播。 */
        final SpeechChannel channel;
        /** 多段脚本状态；null 表示这是一个单段播报。整段共用一个令牌。 */
        SpeechScript script;
        /** 当前脚本段的文本与语言，供本地降级完成后估算时长。 */
        String scriptSpeechSegmentText;
        Locale scriptSpeechSegmentLocale;
        boolean settled;

        SpeakToken(Runnable callback, boolean isSilentOnly, Object owner) {
            this(callback, isSilentOnly, owner, SpeechChannel.CONTENT);
        }

        SpeakToken(Runnable callback, boolean isSilentOnly, Object owner, SpeechChannel channel) {
            this.callback = callback;
            this.isSilentOnly = isSilentOnly;
            this.owner = owner;
            this.channel = channel == null ? SpeechChannel.CONTENT : channel;
        }
    }

    /** 配置文件里的语速档位：0=慢、1=标准、2=快。 */
    private static final int RATE_SLOW = 0;
    private static final int RATE_FAST = 2;

    private TtsManager(Context context) {
        this.context = context.getApplicationContext();
        this.focus = AudioFocusHelper.of(this.context);
        this.cache = new TtsCache(new File(this.context.getCacheDir(), "tts_cache"));
        this.tokenStore = new TtsTokenStore(this.context);
        initLocalTts();
    }

    public static TtsManager get(Context context) {
        if (instance == null) {
            synchronized (TtsManager.class) {
                if (instance == null) {
                    instance = new TtsManager(context);
                }
            }
        }
        return instance;
    }

    // ------------------------------------------------------------------
    // 对外接口
    // ------------------------------------------------------------------

    /**
     * 启动预热：App.onCreate 后台调用，把本地 TTS 引擎与 token 提前准备好，
     * 避免孩子进来第一句欢迎语等网络超时。不发声、不阻塞主线程。
     */
    public void warmUp() {
        // 构造时已 initLocalTts；这里补一次 token 预热（有缓存则立即返回）
        executor.execute(() -> tokenStore.get());
    }

    /** 家长设置：语音总开关是否开启（关闭时 speak 静默并立即回调，不卡流程）。 */
    public boolean isVoiceEnabled() {
        return ProgressStore.get(context).data().voiceEnabled;
    }

    /**
     * 最近一次播报的总时长（毫秒）。多段脚本返回各段之和，不是最后一段。
     * <p>
     * 页面层用它算「自然播完」的推进保险：{@code max(2500, min(15000, x+1200))}。
     * 返回 0 表示尚未播过或上一句是本地静音回调。
     */
    public long lastDurationMs() {
        return lastDurationMs;
    }

    /**
     * 该归属当前是否还有语音在播（或排队等播）。
     * <p>
     * 页面层用它给「推进保险定时器」续命：按字数估算的时长一旦偏短，定时器会掐在
     * 反馈最后一段（正解/点拨）中间。到点时先问一句「真的播完了吗」，还在播就继续等，
     * 由硬上限兜底，绝不靠猜时长决定切题。
     *
     * @param owner 归属对象；null 表示「任意归属都算」
     */
    public boolean isBusy(Object owner) {
        SpeakToken token = activeToken;
        return token != null && (owner == null || token.owner == owner);
    }

    /**
     * 最近一次 {@link #speakScript} 里是否有段因为「英文合成失败」被静音跳过。
     * <p>
     * 英语段一律 {@code allowLocal=false}（本地 TTS 会把 cat 读成「卡特」，是负输入），
     * 失败就只能静音。页面层据此提示「网络未连接，暂时听不到发音」——
     * 单段的 {@code speakEnglish} 有 onSilent 回调，脚本路径没有，故留这个标志位。
     */
    public boolean lastScriptSilent() {
        return lastScriptSilent;
    }

    /**
     * 读屏（TalkBack 等）是否正在工作。
     * <p>
     * 用途：读屏会把屏幕上刚变化的文字念一遍，业务 TTS 再念同样的提示语，
     * 两路抢同一个语音引擎，结果互相打断、听感极差。
     * 所以「纯提示语」类播报（答对啦 / 答错了 / 请选择）在读屏开启时交给读屏念，
     * 而「教学发音」类（拼音、字母、字词点读）必须保留——那是内容本身，不是提示。
     */
    public boolean isScreenReaderOn() {
        android.view.accessibility.AccessibilityManager am =
                (android.view.accessibility.AccessibilityManager) context.getSystemService(
                        Context.ACCESSIBILITY_SERVICE);
        if (am == null || !am.isEnabled()) {
            return false;
        }
        return am.isTouchExplorationEnabled()
                || am.getEnabledAccessibilityServiceList(
                        android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_SPOKEN)
                        .size() > 0;
    }

    /** 家长设置：把档位（0/1/2）转成百度 spd 参数。 */
    private int speechRate() {
        int rate = ProgressStore.get(context).data().voiceRate;
        if (rate < 0) {
            rate = 0;
        } else if (rate > 2) {
            rate = 2;
        }
        // 标准档保持原来的 3/4，慢档 -1，快档 +1
        return rate == RATE_SLOW ? -1 : (rate == RATE_FAST ? 1 : 0);
    }

    /** 播报文本（异步；新播报会结算上一条未完成的回调）。默认中文。 */
    public void speak(String text, Preset preset) {
        speak(text, preset, Locale.SIMPLIFIED_CHINESE, null);
    }

    /** 播报文本，播报结束后在主线程回调 onDone 一次。默认中文。 */
    public void speak(String text, Preset preset, Runnable onDone) {
        speak(text, preset, Locale.SIMPLIFIED_CHINESE, onDone);
    }

    /**
     * 指定语言播报（拼音/识字传中文，英语传 {@link Locale#US}）。
     * <p>
     * 语言必须参与缓存 key：同一段文本（如 "cat"）在中英两种发音下音频不同，
     * 不带语言会把中文音色读英文的结果缓存下来，之后一直错。
     */
    public void speak(String text, Preset preset, Locale locale) {
        speak(text, preset, locale, null);
    }

    /**
     * 指定语言播报，播报结束后在主线程回调 onDone 一次。
     * 播报失败（下载失败且本地 TTS 不可用等）时立即回调，保证调用方流程不卡住。
     */
    public void speak(String text, Preset preset, Locale locale, Runnable onDone) {
        speakInternal(text, preset, locale, true, onDone, null);
    }

    /**
     * 带「归属」的中文播报：owner 通常是当前 Fragment。
     * <p>
     * 页面销毁时用 {@link #stopPage(Object)} 只停自己发起的那一条，
     * 不会误杀刚进入的新页面正在播的欢迎语（转场动画期间两个页面会短暂共存）。
     */
    public void speak(String text, Preset preset, Object owner) {
        speakInternal(text, preset, Locale.SIMPLIFIED_CHINESE, true, null, owner);
    }

    /**
     * 带「归属」且播完回调的中文播报（S6-2 答题反馈专用）。
     * <p>
     * 反馈期人为跳过需要同时做到两件事：① {@code stopPage(owner)} 精确静音这条反馈
     * （不会误杀下一题题干）；② 自然播完靠 onDone 推进下一题。原有重载只能二选一，
     * 故补此四参版本。被抢占时 onDone 不触发（fire=false），由页面 Phase 状态机兜底。
     */
    public void speak(String text, Preset preset, Object owner, Runnable onDone) {
        speakInternal(text, preset, Locale.SIMPLIFIED_CHINESE, true, onDone, owner);
    }

    /**
     * 界面提示播报（S6-1 UI 通道）：关卡开场等。<b>只在空闲时播，任何在播一律丢弃。</b>
     * <p>
     * 为什么不是抢占：题干是 CONTENT，关卡提示 "第 N 关" 若抢占会把题干掐掉；
     * 但若提示先到、题干后到，题干作为 CONTENT 会正常抢占它。这样提示既不压题干、
     * 又不会在真正忙的时候叠音。调用方不依赖回调，故丢弃也不发回调。
     */
    public void speakUi(String text, Preset preset, Object owner) {
        if (text == null || text.trim().isEmpty() || !isVoiceEnabled()) {
            return;
        }
        SpeakToken active = activeToken;
        if (active != null && !active.settled) {
            return; // 当前有任何在播/排队，直接丢弃
        }
        SpeakToken token = new SpeakToken(null, false, owner, SpeechChannel.UI);
        installToken(token);
        executor.execute(() -> {
            if (!isCurrent(token)) {
                return;
            }
            int spdDelta = speechRate();
            String textLocal = text;
            File cached = cache.file(textLocal, preset, Locale.SIMPLIFIED_CHINESE, spdDelta);
            if (cached.exists() && cached.length() > 0 && playFile(cached, token)) {
                return;
            }
            String ttsToken = tokenStore.get();
            if (!isCurrent(token)) {
                return;
            }
            if (ttsToken != null && cache.download(textLocal, preset, Locale.SIMPLIFIED_CHINESE,
                    ttsToken, cached, spdDelta) && playFile(cached, token)) {
                return;
            }
            speakLocal(textLocal, Locale.SIMPLIFIED_CHINESE, token);
        });
    }

    /**
     * 播放打包在 {@code res/raw} 里的预置音频（欢迎语等固定提示）。
     * <p>
     * 为什么欢迎语不走向上合成：电视盒子首次合成要 2~5 秒，这期间孩子已经切页或
     * 旧页面销毁，很容易被 {@code stop} 掉或者干脆没网合成失败；预置音频零延迟、
     * 零网络依赖，是唯一在弱网电视上「一定会响」的方案。
     *
     * @param rawResId {@code R.raw.xxx}
     * @param owner    归属（同 {@link #speak(String, Preset, Object)}）
     */
    public void speakRaw(int rawResId, Object owner) {
        if (rawResId == 0 || !isVoiceEnabled()) {
            return;
        }
        SpeakToken token = new SpeakToken(null, false, owner);
        installToken(token);
        executor.execute(() -> {
            if (!isCurrent(token)) {
                return;
            }
            if (!playRaw(rawResId, token)) {
                Log.w(TAG, "raw play fail: " + rawResId);
            }
        });
    }

    /**
     * 英语播报：只走在线合成 + 磁盘缓存，<b>失败一律静音，绝不降级本地 TTS</b>。
     * <p>
     * 为什么不像中文那样降级：国产 TV 盒子普遍没有安装英文语音包，
     * 本地 TTS 读英文会退化成中式发音（{@code cat} 读成「卡特」），
     * 对启蒙期的孩子是负输入，比没声音更糟。
     * <p>
     * 注意回调语义与 {@link #speak(String, Preset, Locale, Runnable)} 不同：
     * <b>只有「没播出来」时才回调 onSilent</b>（网络不可用 / 合成失败 / 缓存文件损坏），
     * 正常播放不回调。调用方据此提示「网络未连接，暂时听不到发音」。
     *
     * @param onSilent 静音回调（主线程），可为 null
     */
    public void speakEnglish(String text, Preset preset, Runnable onSilent) {
        speakInternal(text, preset, Locale.US, false, onSilent, null);
    }

    // ------------------------------------------------------------------
    // 多段序列播报（S6-1 · 文档 12.4.2）
    // ------------------------------------------------------------------

    /**
     * 多段脚本（中英混排）：整段共用一个令牌，任一段被打断则整条作废，剩余段跳过。
     * <p>
     * 每段独立决定音色：{@link Speakable#isLatinText(String)} 为真 → 英文音色 +
     * {@code allowLocal=false}（失败静音，绝不念成「卡特」）；否则中文音色 + 允许本地降级。
     * 语音总开关关闭时立即回调 onDone，绝不退回靠定时器推进。
     *
     * @param parts  段列表；null/空/全空白时立即回调 onDone
     * @param preset 音色预设（每段共用，语言由段内容决定）
     * @param owner  归属对象，可为 null
     * @param onDone 整段播完后主线程回调一次；可为 null
     */
    public void speakScript(List<String> parts, Preset preset, Object owner, Runnable onDone) {
        if (!isVoiceEnabled()) {
            lastScriptSilent = false; // 不播就不算「静音失败」，否则上一题的状态会误触发离线提示
            runOnDone(onDone);
            return;
        }
        List<String> valid = new ArrayList<>();
        if (parts != null) {
            for (String part : parts) {
                if (part != null && !part.trim().isEmpty()) {
                    valid.add(part);
                }
            }
        }
        if (valid.isEmpty()) {
            lastScriptSilent = false;
            runOnDone(onDone);
            return;
        }
        SpeakToken token = new SpeakToken(onDone, false, owner, SpeechChannel.CONTENT);
        token.script = new SpeechScript(valid, preset);
        lastScriptSilent = false; // 每次脚本播报重新计数，避免上一题的静音状态串场
        installToken(token); // 整段只装一次令牌
        lastDurationMs = 0;
        executor.execute(() -> runScriptPart(token));
    }

    /**
     * 同一段播 {@code times} 遍，每遍之间停 {@code gapMs}（等价于纯文本的多段脚本）。
     * <p>
     * 现在是 {@link #speakMixed} 的薄封装——两套实现并存迟早会漂移，
     * 统一走「段列表 + 段间静音」这一条路径。
     * 总时长 = 单遍时长 × times + gapMs × (times−1)，记入 {@link #lastDurationMs()}。
     */
    public void speakRepeated(String text, int times, int gapMs, Object owner, Runnable onDone) {
        if (text == null || text.trim().isEmpty()) {
            runOnDone(onDone);
            return;
        }
        int n = Math.max(1, times);
        List<SpeechSegment> segs = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            segs.add(SpeechSegment.text(text));
        }
        speakMixed(segs, Math.max(0, gapMs), Preset.CHAR, owner, onDone);
    }

    /**
     * 文字段与本地音频段混排的脚本（拼音题干专用）。
     * <p>
     * 语义与 {@link #speakScript} 完全一致：整条共用一个令牌，被抢占/停止则
     * 剩余段全部作废、不回调 onDone；{@code gapMs} 为段间真实静音。
     * 本地音频段播完由 MediaPlayer 的 completion 推进，拿到的是<b>真实时长</b>。
     *
     * @param segments 段列表；空段自动丢弃
     * @param gapMs    段间静音毫秒（听音题发音两遍之间用 600）
     * @param onDone   整条播完后主线程回调一次；可为 null
     */
    public void speakMixed(List<SpeechSegment> segments, int gapMs, Preset preset,
                           Object owner, Runnable onDone) {
        if (!isVoiceEnabled()) {
            lastScriptSilent = false;
            runOnDone(onDone);
            return;
        }
        List<String> texts = new ArrayList<>();
        List<Integer> raws = new ArrayList<>();
        if (segments != null) {
            for (SpeechSegment s : segments) {
                if (s == null) {
                    continue;
                }
                if (s.rawResId != 0) {
                    texts.add("");
                    raws.add(s.rawResId);
                } else if (s.text != null && !s.text.trim().isEmpty()) {
                    texts.add(s.text);
                    raws.add(0);
                }
            }
        }
        if (texts.isEmpty()) {
            lastScriptSilent = false;
            runOnDone(onDone);
            return;
        }
        SpeakToken token = new SpeakToken(onDone, false, owner, SpeechChannel.CONTENT);
        token.script = new SpeechScript(texts, preset, Math.max(0, gapMs), raws);
        lastScriptSilent = false;
        installToken(token);
        lastDurationMs = 0;
        executor.execute(() -> runScriptPart(token));
    }

    /**
     * 脚本段推进：只在 executor 线程调用，绝不持有 playerLock。
     * <p>
     * 段播完后由 {@link #onSpeechSegmentEnd(SpeakToken, long)} 投递下一段；全部结束后
     * 一次性结算令牌，触发 onDone。段间推进全部走 executor，避免
     * OnCompletionListener 在 playerLock 内重入 start 造成死锁。
     */
    private void runScriptPart(SpeakToken token) {
        SpeechScript st = token.script;
        if (st == null || !isCurrent(token)) {
            return;
        }
        if (st.index >= st.parts.size()) {
            // 整段结束：把累计时长写回，结算并回调（抢占/停止时 isCurrent 已为假，不会走到）
            lastDurationMs = st.durationMs;
            settle(token);
            return;
        }
        int i = st.index;
        String part = st.parts.get(i);
        boolean allowLocal = st.allowLocal[i];
        Locale locale = st.latin[i] ? Locale.US : Locale.SIMPLIFIED_CHINESE;
        token.scriptSpeechSegmentText = part;
        token.scriptSpeechSegmentLocale = locale;
        // 段级文本日志：只打缓存键的 md5 时，排查「到底念了什么」只能靠反查，
        // 出过「音标被读成拼音」这种听感问题后加一行原文，实测与复盘都直接可读。
        Log.d(TAG, "segment[" + (i + 1) + "/" + st.parts.size() + "]: " + part);

        // 本地音频段（拼音字母发音）：不合成，直接播 res/raw 真人录音。
        // 播完由 MediaPlayer 的 completion 推进，时长是真实值。
        if (st.isRawSegment(i)) {
            int rawId = st.rawIds[i];
            if (!playRaw(rawId, token)) {
                // 资源缺失 / 解码失败：静音跳过这一段继续往下播，绝不让整条脚本断在这里
                Log.w(TAG, "raw segment skipped: " + rawId);
                st.durationMs += 800L;
                advanceScript(token);
            }
            return;
        }

        int spdDelta = speechRate();
        File cached = cache.file(part, st.preset, locale, spdDelta);
        if (cached.exists() && cached.length() > 0) {
            if (playFile(cached, token)) {
                return; // playFile 的 completion 会调 onSpeechSegmentEnd 推进
            }
            cached.delete();
        }
        String ttsToken = tokenStore.get();
        if (!isCurrent(token)) {
            return;
        }
        if (ttsToken != null && cache.download(part, st.preset, locale, ttsToken, cached, spdDelta)
                && playFile(cached, token)) {
            return;
        }
        if (allowLocal) {
            speakLocal(part, locale, token); // localTts onDone 会调 onSpeechSegmentEnd
        } else {
            // 英文段失败：静音跳过这一段，继续下一段，绝不降级本地 TTS
            lastScriptSilent = true;
            st.durationMs += SpeechTiming.estimate(part, locale);
            advanceScript(token);
        }
    }

    /**
     * 一段脚本播完/失败后的统一入口：累加该段时长并推进到下一段。
     *
     * @param durationMs 真实音频时长；&lt;=0 表示本地降级或静音，按字数估算
     */
    private void onSpeechSegmentEnd(SpeakToken token, long durationMs) {
        SpeechScript st = token.script;
        if (st == null || !isCurrent(token)) {
            return;
        }
        long dur = durationMs > 0 ? durationMs
                : SpeechTiming.estimate(token.scriptSpeechSegmentText, token.scriptSpeechSegmentLocale);
        st.durationMs += dur;
        advanceScript(token);
    }

    /**
     * 投递下一段到 executor（不递归调用，避免深层栈）。
     * 段间静音只用于听音题（发音两遍之间停 gapMs，见 {@link #speakMixed} 的 gapMs）；
     * 普通 speakScript 段间 gapMs=0，直接投递。
     */
    private void advanceScript(SpeakToken token) {
        SpeechScript st = token.script;
        if (st == null || !isCurrent(token)) {
            return;
        }
        st.index++;
        final int next = st.index;
        Runnable nextTask = () -> {
            if (isCurrent(token)) {
                executor.execute(() -> runScriptPart(token));
            }
        };
        if (next > 0 && st.gapMs > 0 && next < st.parts.size()) {
            new Handler(Looper.getMainLooper()).postDelayed(nextTask, st.gapMs);
        } else {
            nextTask.run();
        }
    }

    /**
     * 一段音频（文件或本地 TTS）播放结束的统一出口。
     * <p>
     * 脚本令牌 → 累加时长并推进下一段；单段令牌 → 保留原语义：
     * 正常完成按「中文发/英语不发」结算，失败强制发回调。
     * 单段成功时顺手记录真实时长到 {@link #lastDurationMs}，供页面层算保险。
     */
    private void onPlaybackEnd(SpeakToken token, long durationMs, boolean failed) {
        if (token == null) {
            return;
        }
        if (token.script != null) {
            onSpeechSegmentEnd(token, durationMs);
            return;
        }
        if (failed) {
            settle(token, true);
        } else {
            if (durationMs > 0) {
                lastDurationMs = durationMs;
            }
            settle(token);
        }
    }

    /**
     * 播报核心。
     *
     * @param allowLocal 是否允许降级到本地 TTS（英语为 false）
     * @param onDone     中文：播完/失败都回调；英语：仅失败回调
     */
    private void speakInternal(String text, Preset preset, Locale locale,
                               boolean allowLocal, Runnable onDone, Object owner) {
        // 总开关关闭：静默跳过，但必须回调，保证答题反馈链/字卡链不卡住
        if (!isVoiceEnabled()) {
            if (allowLocal) {
                runOnDone(onDone);
            }
            return;
        }
        if (text == null || text.trim().isEmpty()) {
            if (allowLocal) {
                runOnDone(onDone);
            }
            return;
        }
        final Locale lang = locale == null ? Locale.SIMPLIFIED_CHINESE : locale;
        // 英语的 onDone 是「静音」回调，只有失败才触发；中文播完/失败都回调。
        // 两者都包成令牌：新播报抢占旧播报时，令牌会被主动结算，绝不丢失。
        SpeakToken token = new SpeakToken(onDone, !allowLocal, owner);
        installToken(token);

        executor.execute(() -> {
            if (!isCurrent(token)) {
                return; // 已被更新的播报抢占，放弃这次下载/播放
            }
            int spdDelta = speechRate();
            File cached = cache.file(text, preset, lang, spdDelta);
            if (cached.exists() && cached.length() > 0) {
                Log.d(TAG, "cache hit: " + text);
                if (playFile(cached, token)) {
                    return;
                }
                // 缓存文件损坏（截断/编码不符）：删掉重下一遍，别一直播不出来
                Log.w(TAG, "cache file unplayable, drop it: " + text);
                cached.delete();
            }
            String ttsToken = tokenStore.get();
            if (!isCurrent(token)) {
                return;
            }
            if (ttsToken != null && cache.download(text, preset, lang, ttsToken, cached, spdDelta)) {
                Log.d(TAG, "baidu ok: " + text);
                if (playFile(cached, token)) {
                    return;
                }
                Log.w(TAG, "baidu file unplayable: " + text);
            } else {
                Log.w(TAG, "baidu fail: " + text);
            }
            if (allowLocal) {
                speakLocal(text, lang, token);
            } else {
                // 英语：静音跳过，把「不可用」告诉调用方（失败才回调）
                settle(token, true);
            }
        });
    }

    // ------------------------------------------------------------------
    // 令牌调度：保证「后一条抢占前一条」时前一条的回调必被结算一次
    // ------------------------------------------------------------------

    /**
     * 安装新令牌；若上一条尚未结算则作废它（S6-1 抢占语义）。
     * <p>
     * <b>关键变更</b>：原实现「抢占必回调中文 onDone」，那是靠抢占偷偷推进答题链的
     * 隐式契约。现在统一改 {@code fire=false}——被新语音取代就是被取代，不应再
     * 假装播完。唯一依赖它的两处已逐处核对：
     * <ul>
     *     <li>{@code CharDetailFragment.speakChain}：链式朗读被抢占应断链
     *         （已有 speakGeneration 代次守卫），不发回调才是正确行为；</li>
     *     <li>{@code PracticeFragment} 反馈推进：改由 S6-2 的 Phase 状态机负责，
     *         不再靠定时器/抢占回调。</li>
     * </ul>
     * 这样「用户主动跳过」与「系统抢占」彻底解耦，系统绝不自作主张推进流程。
     */
    private void installToken(SpeakToken token) {
        SpeakToken previous = activeToken;
        activeToken = token;
        settle(previous, false);
        // 抢占即静音：新一条装好令牌后，旧一条可能还在响（题干/反馈被重播顶替时）。
        // 不在这里停，两段音频就会叠着播——连点跳过时听感上就是「题干播了好几遍」。
        // 作废代次要在 stop 之前：旧一段的 onError/onCompletion 若此刻在途，
        // 一律当作过期事件丢弃，绝不能落到新令牌上把脚本推快。
        synchronized (playerLock) {
            playGen++;
            if (player != null) {
                try {
                    player.stop();
                } catch (Exception ignored) {
                }
            }
        }
        // 本地 TTS 降级的那条同样要被抢占打断：它的 onDone 只认 pendingLocalToken，
        // 不一起清掉的话，旧一段念完会把回调算到新令牌头上（脚本提前推进）。
        if (pendingLocalToken != null) {
            pendingLocalToken = null;
            if (localTtsReady && localTts != null) {
                try {
                    localTts.stop();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private boolean isCurrent(SpeakToken token) {
        return token != null && activeToken == token;
    }

    /** 正常结算：中文发 onDone，英语静音回调不发。 */
    private void settle(SpeakToken token) {
        settle(token, token != null && !token.isSilentOnly);
    }

    /**
     * 结算令牌：回调一次且仅一次。
     *
     * @param fire 是否触发回调；停止/切页时传 false，避免离开页面误推进答题
     */
    private void settle(SpeakToken token, boolean fire) {
        if (token == null || token.settled) {
            return;
        }
        synchronized (token) {
            if (token.settled) {
                return;
            }
            token.settled = true;
        }
        if (activeToken == token) {
            activeToken = null;
        }
        if (fire) {
            runOnDone(token.callback);
        }
    }

    /** 在主线程回调 onDone（TTS 线程回调需切线程；异常吞掉不影响主流程）。 */
    private void runOnDone(Runnable onDone) {
        if (onDone == null) {
            return;
        }
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                onDone.run();
            } catch (Exception e) {
                Log.w(TAG, "onDone error: " + e);
            }
        });
    }

    /**
     * 页面销毁时调用：<b>只停本页面发起的那一条</b>，不动别的页面。
     * <p>
     * 为什么需要它：带转场动画的导航里，新页面 {@code onViewCreated} 先开口播欢迎语，
     * 旧页面的 {@code onDestroyView} 要等动画结束（约 250ms，弱 CPU 电视更久）才执行。
     * 旧代码在 onDestroyView 里无条件 {@link #cancelAll()}，等于把新页面的欢迎语
     * 一脚踢掉——真机上首次合成要 2~5 秒，于是「进入四个乐园一点声音都没有」。
     * <p>
     * 归属不匹配时直接返回，连排队中的下载任务也不动：
     * 那些任务的令牌已被新页面抢占（{@link #isCurrent} 为 false），播不出来。
     *
     * @param owner 归属对象（Fragment 实例）；null 等价于 {@link #stop()}
     */
    public void stopPage(Object owner) {
        if (owner == null) {
            stop();
            return;
        }
        SpeakToken token = activeToken;
        if (token != null && token.owner != owner) {
            return; // 当前这条不是本页面发起的，别误杀
        }
        stop();
    }

    /**
     * 同步停止当前播报（主线程调用后立即静音，不再排队等后台任务）。
     * <p>
     * 旧实现把 stop 投递到 executor，切页时若前面排着一次网络下载，停止要等十几秒，
     * 期间语音照播——这是「切页后仍在播」的根因。现在直接操作播放器，并作废当前令牌。
     * 不触发回调（leave 页面不该推进答题流程）。
     */
    public void stop() {
        SpeakToken token = activeToken;
        activeToken = null;
        settle(token, false);
        synchronized (playerLock) {
            playGen++; // 停止后旧一段的迟到回调同样作废
            if (player != null) {
                try {
                    player.stop();
                } catch (Exception ignored) {
                }
            }
        }
        if (pendingLocalToken != null) {
            pendingLocalToken = null;
        }
        if (localTtsReady && localTts != null) {
            try {
                localTts.stop();
            } catch (Exception ignored) {
            }
        }
        focus.abandon();
    }

    /**
     * 切页清理：等同 {@link #stop()}。单独留名便于语义化调用（onDestroyView 用这个）。
     */
    public void cancelAll() {
        stop();
    }

    /** 释放资源（一般 App 退出时调用）。 */
    public void release() {
        executor.execute(() -> {
            if (player != null) {
                player.release();
                player = null;
            }
            if (localTts != null) {
                localTts.shutdown();
                localTts = null;
                localTtsReady = false;
            }
            focus.abandon();
        });
    }

    // ------------------------------------------------------------------
    // 播放与降级
    // ------------------------------------------------------------------

    /** 播放缓存音频文件；成功启动播放返回 true，失败返回 false（由调用方降级本地 TTS）。 */
    private boolean playFile(File file, SpeakToken token) {
        return play(token, "playing: " + file.getName(), "playFile fail", "media player error",
                p -> p.setDataSource(file.getAbsolutePath()),
                () -> settle(token, true));
    }

    /**
     * 播放 {@code res/raw} 里的预置音频（欢迎语）。
     * <p>
     * 与 {@link #playFile(File, SpeakToken)} 共用同一个 MediaPlayer 与令牌，
     * 所以预置音频同样会被后一条播报抢占、同样在播完后结算，不会出现两条声音叠在一起。
     */
    private boolean playRaw(int rawResId, SpeakToken token) {
        return play(token, "playing raw: " + rawResId, "playRaw fail", "raw player error",
                p -> {
                    android.content.res.AssetFileDescriptor afd =
                            context.getResources().openRawResourceFd(rawResId);
                    if (afd == null) {
                        throw new IllegalStateException("raw 资源未打包为文件: " + rawResId);
                    }
                    try {
                        p.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
                    } finally {
                        afd.close();
                    }
                },
                () -> {
                    // 脚本里的段失败只算「这一段跳过」，由 runScriptPart 继续往下推；
                    // 单段 raw（欢迎语）没有下一段，才直接结算。
                    if (token.script == null) {
                        settle(token, true);
                    }
                });
    }

    /**
     * 一段音频的实际播放：文件与 raw 资源共用这条路径。
     * <p>
     * 两者原本各写一遍（约 130 行几乎逐字相同），差异只有数据源、日志文案和失败结算策略。
     * 合并的理由不是省行数，而是<b>这段代码的顺序本身就是正确性</b>：
     * 摘监听 → reset → 装监听 → prepare → start，以及代次校验，改一处漏一处就会重现
     * {@code 1/-1010} 或脚本跳段。留两份等于让同一个坑有两处可踩。
     *
     * @param token     本次播报令牌；被抢占时静默作废，不算失败
     * @param okLabel    起播日志
     * @param failLabel  起播失败的日志前缀（含异常信息）
     * @param errorLabel 播放器回调报错的日志前缀（含 what/extra，排查 1/-1010 靠它）
     * @param opener     数据源准备，在锁内执行；抛异常即视为播放失败
     * @param onFail     失败时的结算动作（空实现表示不结算，交给调用方继续推进）
     */
    private boolean play(SpeakToken token, String okLabel, String failLabel, String errorLabel,
                         SourceOpener opener, Runnable onFail) {
        synchronized (playerLock) {
            // 进锁再确认一次：排在后面的任务可能已被更新的播报抢占
            if (!isCurrent(token)) {
                settle(token, false);
                return true; // 视作已处理，不再走本地降级
            }
            final long gen = ++playGen; // 这一代播放的身份，回调里据此丢弃过期事件
            try {
                focus.request();
                if (player == null) {
                    player = new MediaPlayer();
                } else {
                    // 先摘监听再 reset：reset 掐断上一段时，部分设备会把
                    // onError(1/-1010) 或 onCompletion 迟到补投出来。监听器此刻
                    // 会被下面新装的覆盖，只有代次校验能拦住这类跨代回调
                    player.setOnCompletionListener(null);
                    player.setOnErrorListener(null);
                    player.reset();
                }
                opener.open(player);
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build());
                player.setOnCompletionListener(mp -> {
                    if (gen != playGen) {
                        return; // 过期回调：这段早被新一段顶替，不能算作播完
                    }
                    focus.abandon();
                    long dur = 0;
                    try {
                        dur = mp.getDuration();
                    } catch (Exception ignored) {
                    }
                    onPlaybackEnd(token, dur, false);
                });
                player.setOnErrorListener((mp, what, extra) -> {
                    if (gen != playGen) {
                        return true; // 过期错误：吞掉，绝不推进脚本
                    }
                    Log.w(TAG, errorLabel + ": " + what + "/" + extra);
                    onPlaybackEnd(token, 0, true); // 播放出错等同失败，必须回调
                    return true;
                });
                player.prepare();
                player.start();
                Log.d(TAG, okLabel);
                return true;
            } catch (Exception e) {
                Log.w(TAG, failLabel + ": " + e);
                focus.abandon();
                onFail.run();
                return false;
            }
        }
    }

    /** 数据源准备动作：文件用路径，raw 用 AssetFileDescriptor。 */
    private interface SourceOpener {
        void open(MediaPlayer player) throws Exception;
    }

    private void initLocalTts() {
        localTts = new TextToSpeech(context, status -> {
            localTtsReady = status == TextToSpeech.SUCCESS;
            Log.d(TAG, "local tts init status=" + status + " ready=" + localTtsReady);
            if (localTtsReady) {
                int lang = localTts.setLanguage(Locale.SIMPLIFIED_CHINESE);
                Log.d(TAG, "local tts lang result=" + lang);
                localTts.setSpeechRate(0.8f);
                localTts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) { }

                    @Override
                    public void onDone(String utteranceId) {
                        SpeakToken t = pendingLocalToken;
                        pendingLocalToken = null;
                        // 本地 TTS 拿不到真实时长，onSpeechSegmentEnd 会按字数估算
                        onPlaybackEnd(t, 0, false);
                    }

                    @Override
                    public void onError(String utteranceId) {
                        Log.w(TAG, "local tts error");
                        SpeakToken t = pendingLocalToken;
                        pendingLocalToken = null;
                        onPlaybackEnd(t, 0, true);
                    }
                });
            }
        });
    }

    /**
     * 本地 TTS 播报（百度不可用时的降级）；完成后回调 onDone，本地不可用立即回调。
     * <p>
     * 本地实例是单例，语言在播报前逐次设置。注意：英文依赖系统语音包，
     * 国产 TV 盒子普遍缺失，会读成中式发音——英语模块应改用预置音频，
     * 不要依赖这里的英文降级。
     */
    private void speakLocal(String text, Locale locale, SpeakToken token) {
        if (!isCurrent(token)) {
            settle(token, false);
            return;
        }
        if (localTtsReady && localTts != null) {
            boolean en = "en".equals(locale.getLanguage());
            localTts.setLanguage(en ? Locale.US : Locale.SIMPLIFIED_CHINESE);
            float base = en ? 0.75f : 0.8f;
            int rate = ProgressStore.get(context).data().voiceRate;
            localTts.setSpeechRate(base * (rate == RATE_SLOW ? 0.85f : (rate == RATE_FAST ? 1.2f : 1f)));
            pendingLocalToken = token;
            // 先把估算时长记给单段令牌（脚本令牌由 onSpeechSegmentEnd 累加）
            if (token.script == null) {
                lastDurationMs = SpeechTiming.estimate(text, locale);
            }
            localTts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "tts_fallback");
        } else {
            // 本地 TTS 不可用：脚本跳过这段继续，单段立即回调，保证流程不卡住
            if (token.script != null) {
                onSpeechSegmentEnd(token, 0);
            } else {
                settle(token, true);
            }
        }
    }
}
