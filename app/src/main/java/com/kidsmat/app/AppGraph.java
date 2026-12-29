package com.kidsmat.app;

import android.content.Context;
import android.os.Looper;
import android.util.Log;

import com.kidsmat.app.core.engine.DifficultyController;
import com.kidsmat.app.core.engine.QuestionEngine;
import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.generators.EnCvcGenerator;
import com.kidsmat.app.core.engine.generators.EnLetterGenerator;
import com.kidsmat.app.core.engine.generators.EnListenGenerator;
import com.kidsmat.app.core.engine.generators.EnPicwordGenerator;
import com.kidsmat.app.core.engine.generators.EnSightGenerator;
import com.kidsmat.app.core.engine.generators.EnSoundGenerator;
import com.kidsmat.app.core.engine.generators.LitAntonymGenerator;
import com.kidsmat.app.core.engine.generators.LitCharGenerator;
import com.kidsmat.app.core.engine.generators.LitEvoGenerator;
import com.kidsmat.app.core.engine.generators.LitPinyinGenerator;
import com.kidsmat.app.core.engine.generators.LitRadicalGenerator;
import com.kidsmat.app.core.engine.generators.LitSameGenerator;
import com.kidsmat.app.core.engine.generators.LitStrokeGenerator;
import com.kidsmat.app.core.engine.generators.LitWordGenerator;
import com.kidsmat.app.core.engine.generators.PyBlendGenerator;
import com.kidsmat.app.core.engine.generators.PyConfuseGenerator;
import com.kidsmat.app.core.engine.generators.PyListenGenerator;
import com.kidsmat.app.core.engine.generators.PyReadGenerator;
import com.kidsmat.app.core.engine.generators.PySplitGenerator;
import com.kidsmat.app.core.engine.generators.PyToneGenerator;
import com.kidsmat.app.core.engine.generators.PyWholeGenerator;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.model.ProgressData;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 全局依赖接线层（单例）。
 * <p>
 * 负责创建并持有 QuestionEngine 与 DifficultyController，
 * 并在启动时从 {@link ProgressStore} 恢复难度状态，
 * 在退出/切后台时把难度状态写回存储。
 * <p>
 * <b>启动策略</b>：语言学科的字典（拼音 3 个 JSON、英语 4 个、识字 7 个，共 184 KB）
 * 不在构造函数里同步解析——那会把 14 次 assets 读取 + Gson 解析 + 索引构建全压在
 * {@code MainActivity.onCreate} 的主线程上，电视盒子的弱 CPU 上直接顶到首帧之后。
 * 现在构造函数只建「不碰 assets」的数学引擎（19 个纯 new 的生成器），
 * 语言装配丢到后台线程，需要的页面用 {@link #awaitReady} 等一次。
 */
public final class AppGraph {

    private static final String TAG = "AppGraph";

    private static volatile AppGraph instance;

    private final Context context;
    private final DifficultyController difficulty;
    private final QuestionEngine engine;

    /** 语言学科装配完成信号；未就绪时 {@link #awaitReady} 阻塞调用线程。 */
    private final CountDownLatch ready = new CountDownLatch(1);
    /** 语言装配的最长等待（whenReady 用；装配自身不会超过几秒，这里只防死等）。 */
    private static final long READY_TIMEOUT_MS = 10_000L;
    /** 主线程投递器（whenReady 回调回主线程）。 */
    private final android.os.Handler mainHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private final ExecutorService preload = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "appgraph-preload");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private AppGraph(Context context) {
        long start = System.currentTimeMillis();
        this.context = context.getApplicationContext();
        this.difficulty = new DifficultyController();
        this.engine = new QuestionEngine(this.difficulty);
        // 难度状态依赖进度 JSON（几十 KB），保留在构造里：练习页第一次出题就要用，
        // 推迟到后台反而会让首场练习的难度从 L1 开始
        restoreDifficulty();
        this.engine.applyWeakWeights(ProgressStore.get(this.context).data());
        schedulePreloadAfterFirstFrame();
        // 这个数字是 A2 的效果指标：改前这里同步解析 14 个 assets JSON，实测 700~1100ms
        Log.i(TAG, "主线程装配耗时 " + (System.currentTimeMillis() - start) + "ms");
    }

    /**
     * 把语言学科装配排到「主线程第一次空闲」之后。
     * <p>
     * 不在构造函数里直接丢线程：实测（4 核模拟器，debug 包）如果在进程启动瞬间就开跑，
     * 冷启动反而从 7.3s 涨到 9.5s —— 后台线程的 dex 校验、Gson 类加载和首帧的布局
     * 预加载抢同一批 CPU；改到首帧之后启动就回到基线。
     * <p>
     * 用 IdleHandler 而不是固定延时：首帧一画完（消息队列空）就开工，
     * 既不吃首帧，也不用猜「多少毫秒后才算准备好」。
     */
    private void schedulePreloadAfterFirstFrame() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Looper.myQueue().addIdleHandler(() -> {
                Log.i(TAG, "主线程空闲，开始装配语言学科");
                startPreload();
                return false;
            });
        } else {
            startPreload();
        }
    }

    /**
     * 后台装配：3 个 Repository（14 个 JSON）+ 22 个生成器 + 补一次薄弱点权重。
     * <p>
     * 异常也必须 countDown，否则 {@link #awaitReady} 会白等到超时；
     * 页面侧有同步加载兜底（{@code XxxRepository.get()} 自己会加载），功能不退化。
     */
    private void startPreload() {
        preload.execute(() -> {
            long start = System.currentTimeMillis();
            try {
                engine.registerAll(buildLanguageGenerators());
                // 语言题型注册完再补一次薄弱点权重，否则它们的权重永远停在 1
                engine.applyWeakWeights(ProgressStore.get(context).data());
                Log.i(TAG, "语言学科装配完成，耗时 " + (System.currentTimeMillis() - start) + "ms");
            } catch (Throwable t) {
                Log.e(TAG, "语言学科装配失败，页面将退回同步加载", t);
            } finally {
                ready.countDown();
            }
        });
    }

    /**
     * 构造语言学科生成器列表（不注册，交给 {@link QuestionEngine#registerAll} 一次性提交）。
     * <p>
     * 放在接线层而不是 {@code QuestionEngine} 内部：引擎不认识 assets，
     * 语言生成器需要 Repository 的数据快照，由这里注入更干净。
     * 拼音题注册后，数学的随机混合、薄弱点权重、报告表格都按学科隔离，
     * 不会互相污染（见 {@code QuestionEngine#allGenerators(Subject)}）。
     */
    private List<QuestionGenerator> buildLanguageGenerators() {
        List<QuestionGenerator> list = new ArrayList<>(22);

        PinyinRepository pinyin = PinyinRepository.get(context);
        list.add(new PyReadGenerator(pinyin));
        list.add(new PyListenGenerator(pinyin));
        list.add(new PyToneGenerator(pinyin));
        list.add(new PyBlendGenerator(pinyin));
        list.add(new PySplitGenerator(pinyin));
        list.add(new PyWholeGenerator(pinyin));
        list.add(new PyConfuseGenerator(pinyin));

        EnglishRepository english = EnglishRepository.get(context);
        list.add(new EnLetterGenerator(english));
        list.add(new EnSoundGenerator(english));
        list.add(new EnListenGenerator(english));
        list.add(new EnPicwordGenerator(english));
        list.add(new EnCvcGenerator(english));
        list.add(new EnSightGenerator(english));

        LitDataRepository literacy = LitDataRepository.get(context);
        list.add(new LitCharGenerator(literacy));
        list.add(new LitPinyinGenerator(literacy));
        list.add(new LitSameGenerator(literacy));
        list.add(new LitWordGenerator(literacy));
        list.add(new LitRadicalGenerator(literacy));
        list.add(new LitEvoGenerator(literacy));
        list.add(new LitAntonymGenerator(literacy));
        list.add(new LitStrokeGenerator(literacy));
        return list;
    }

    public static AppGraph get(Context context) {
        if (instance == null) {
            synchronized (AppGraph.class) {
                if (instance == null) {
                    instance = new AppGraph(context);
                }
            }
        }
        return instance;
    }

    public QuestionEngine engine() {
        return engine;
    }

    public DifficultyController difficulty() {
        return difficulty;
    }

    /** 语言学科是否已装配完成（不等）。 */
    public boolean isReady() {
        return ready.getCount() == 0L;
    }

    /**
     * 等语言学科装配完成。
     * <p>
     * 必须在「进语言练习」和「断言语言题型数」之前调用：学科池为空时
     * {@code QuestionEngine.next(session, subject)} 会 fallback 到全量池，
     * 把数学题塞进英语练习，而且不报错。
     *
     * @param timeoutMs 最长等待；通常是 0（早就装好了）
     * @return 是否已就绪；false 表示超时，调用方应按「兜底路径」处理
     */
    public boolean awaitReady(long timeoutMs) {
        try {
            return ready.await(Math.max(0L, timeoutMs), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return isReady();
        }
    }

    /**
     * 等语言学科装配完成后在主线程执行 action；已就绪则立刻投递。
     * <p>
     * 与 {@link #awaitReady} 的区别：**不阻塞调用线程**。页面可以先显示「正在准备」，
     * 装配完成后回调里再出第一题——原来在语言练习页直接 awaitReady，
     * 冷启动时把主线程按住最多 {@code PRELOAD_WAIT_MS}，期间转圈都画不出来。
     * <p>
     * 任务投到 preload 线程尾部：那时装配任务已经 countDown，{@code awaitReady}
     * 立即返回，不会自己等自己。
     */
    public void whenReady(Runnable action) {
        if (action == null) {
            return;
        }
        if (isReady()) {
            mainHandler.post(action);
            return;
        }
        preload.execute(() -> {
            try {
                ready.await(READY_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            mainHandler.post(action);
        });
    }

    /** 启动时从存储恢复各题型的难度状态。 */
    private void restoreDifficulty() {
        ProgressData data = ProgressStore.get(context).data();
        // 用通配符迭代而不是 for-each Map.Entry<String, LevelState>：
        // 泛型 for-each 会在取值处插入 checkcast，一旦集合被脏值污染
        // （release 混淆漏了 Signature 时的 LinkedTreeMap）就直接 ClassCastException，
        // 而这里在构造函数里、由 App.onCreate 调用 —— 崩一次就是应用永远打不开。
        // 认不出的项跳过：宁可少恢复一条难度，也不能让启动失败。
        for (java.util.Map.Entry<?, ?> e
                : ((java.util.Map<?, ?>) data.difficultyStates).entrySet()) {
            if (!(e.getKey() instanceof String)
                    || !(e.getValue() instanceof ProgressData.LevelState)) {
                continue;
            }
            ProgressData.LevelState ls = (ProgressData.LevelState) e.getValue();
            DifficultyController.State state = new DifficultyController.State();
            state.level = ls.level;
            state.setRecent(ls.recent);
            difficulty.restore((String) e.getKey(), state);
        }
    }

    /** 把当前难度状态写回存储（切后台/退出时调用）。 */
    public void persistDifficulty() {
        ProgressData data = ProgressStore.get(context).data();
        for (String genType : difficulty.trackedTypes()) {
            DifficultyController.State state = difficulty.stateOf(genType);
            ProgressData.LevelState ls = new ProgressData.LevelState();
            ls.level = state.level;
            ls.recent = state.getRecent();
            data.difficultyStates.put(genType, ls);
        }
        ProgressStore.get(context).save();
    }
}
