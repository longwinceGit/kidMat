package com.kidsmat.app.ui.practice;

import android.graphics.Typeface;
import android.animation.ObjectAnimator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.core.ui.StateOverlay;
import com.kidsmat.app.R;
import com.kidsmat.app.core.engine.LitLevelPlan;
import com.kidsmat.app.core.engine.PreschoolPlanner;
import com.kidsmat.app.core.engine.QuestionEngine;
import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.core.engine.SubjectLevelPlan;
import com.kidsmat.app.core.fx.FeedbackFx;
import com.kidsmat.app.core.tts.Speakable;
import com.kidsmat.app.core.tts.SpeechSegment;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.AppGraph;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentPracticeBinding;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 练习页：自由练习 / 闯关 / 生活场景三种模式共用。
 * <p>
 * 四学科（数学 / 拼音 / 英语 / 识字）共用同一答题页，因此独立成包
 * {@code ui.practice}，不属于任何单学科包 —— 这样从包名就能判断改动的影响面。
 * <p>
 * 模式语义：
 * <ul>
 *     <li><b>practice</b>：10 题，由 {@link PreschoolPlanner} 按幼小衔接节奏编排
 *         （摸底→热身→主练→挑战→收尾，四大领域配比轮转）；</li>
 *     <li><b>level</b>：8 题，关卡固定难度但每次进入重新出题，
 *         结束后按正确数计星并解锁下一关；</li>
 *     <li><b>scene</b>：5 题，指定场景模板生成器（超市/分享/电梯）。</li>
 * </ul>
 * 每次答题联动：难度自适应 + 题型统计 + TTS 反馈；会话结束写入复盘记录。
 */
public class PracticeFragment extends Fragment {

    /** 参数：模式。 */
    public static final String ARG_MODE = "mode";
    /** 参数：关卡等级（level 模式用，1~5）。 */
    public static final String ARG_LEVEL_INDEX = "levelIndex";
    /** 参数：场景 id（scene 模式用）。 */
    public static final String ARG_SCENE = "sceneId";
    /** 参数：定向题型（薄弱点定向练习用）。 */
    public static final String ARG_FOCUS_TYPE = "focusType";
    /** 参数：学科（math / pinyin / literacy / english），缺省数学。 */
    public static final String ARG_SUBJECT = "subject";
    /** 参数：单字练习的汉字（识字「练一练」用）。 */
    public static final String ARG_CHAR = "charZi";
    /** 参数：主题练习的题型 id（逗号分隔，顺序即轮转顺序）。 */
    public static final String ARG_THEME_TYPES = "themeTypes";
    /** 参数：主题名（只用于标题展示）。 */
    public static final String ARG_THEME_NAME = "themeName";

    public static final String MODE_PRACTICE = "practice";
    public static final String MODE_LEVEL = "level";
    public static final String MODE_SCENE = "scene";
    /** 主题练习：一组题型轮转出满 10 题（如「图形与时间」）。 */
    public static final String MODE_THEME = "theme";
    /** 识字复习：今天到期的字各出一题。 */
    public static final String MODE_REVIEW = "review";
    /** 识字单字练习：同一个字出 5 道不同类型的题。 */
    public static final String MODE_CHAR = "char";

    private static final int COUNT_PRACTICE = 10;
    private static final int COUNT_LEVEL = 8;
    private static final int COUNT_SCENE = 5;

    private FragmentPracticeBinding binding;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** 一轮练习的状态容器：进程被回收后仍能从 SavedStateHandle 取回原题。 */
    private PracticeSessionViewModel vm;

    private QuestionEngine engine;
    private QuestionEngine.Session session;
    private QuestionGenerator sceneGenerator;

    private List<Question> questions = new ArrayList<>();
    private int index = -1;
    private int correctCount = 0;
    /** 已作答的题数（中途退出时按它写复盘记录）。 */
    private int answeredCount = 0;
    /** 本轮是否已经走到结算页。没走到就退出时，已答题仍要入账。 */
    private boolean settled;
    private QuestionGenerator focusGen;
    /** 闯关模式：上一题题型（用于避免相邻题目重复）。 */
    private String lastLevelType;
    /** 当前练习模式（写入复盘记录）。 */
    private String currentMode = MODE_PRACTICE;
    /** 逐题作答快照，复盘页精确还原题目与孩子选择。 */
    private List<ProgressData.AnswerSnapshot> answerLog = new ArrayList<>();
    /** 当前题对应的快照（showNext 创建，onAnswer 填写）。 */
    private ProgressData.AnswerSnapshot currentSnapshot;
    private boolean locked; // 出题后锁定选项直到进入下一题（仅控制选项可点性，不再承担流程判断）

    /**
     * 答题流程状态机（S6-2）：唯一推进出口是 {@link #advance()}，且只有 FEEDBACK 期有效。
     * <p>
     * READING 题干朗读中 → ANSWERING 可作答 → FEEDBACK 反馈播报中 → DONE 已推进。
     * 三方（自然播完 / 保险超时 / 人为跳过）可能同帧触发，靠 phase 守卫保证只进一题。
     * 旧 {@code locked} 在 beginQuestion 里重置，挡不住跨题重入，故流程判断改走 phase。
     */
    private enum Phase { READING, ANSWERING, FEEDBACK, DONE }
    private Phase phase = Phase.READING;

    /** 推进原因，仅用于日志与语义区分，不影响 advance 的幂等性。 */
    private enum AdvanceReason { NATURAL, GUARD, SKIP }

    /** 保险定时器必须持有引用，切题/销毁时 removeCallbacks（文档 12.4.3）。 */
    private final Runnable advanceGuard = this::onGuardTimeout;

    /** S6-6：反馈期延迟 1.5s 才淡入「确定键跳过」，持引用以便切题/销毁时撤掉。 */
    private final Runnable showHintSkip = this::fadeInHintSkip;

    /**
     * 答对后的收尾停留：判定只有一句（约 1.2s），播完立刻切题会显得生硬，
     * 留一小段让孩子看到 ✓ 和选中项回弹，再进下一题。
     */
    private final Runnable advanceAfterCorrect = () -> advance(AdvanceReason.NATURAL);

    /**
     * 当前反馈的四段脚本，供反馈期点题干「重播反馈」使用（不推进）。
     * S6-4：重播必须和首播用同一份脚本，否则 answers 与判定语会对不上。
     */
    private List<String> currentFeedbackSpeech;

    /**
     * 输入冷却截止时刻：切题后一小段时间内吞掉所有选项点击。
     * <p>
     * 遥控器连按时，跳过反馈后的第 2、3 次「确定」会落到<b>新题</b>刚生成出来的选项上，
     * 被当成「新题已作答」——一次连点就能白答好几题。只拦机器级的连击（≤550ms），
     * 正常作答不受影响。
     */
    private static final long INPUT_COOLDOWN_MS = 550L;
    private long inputLockUntil;

    /**
     * 答对后的收尾停留：判定语只有一句（约 1.2s），播完立刻切题会显得生硬，
     * 留 400ms 让孩子看到 ✓ 与选中项回弹，再进下一题。
     */
    private static final long CORRECT_HOLD_MS = 400L;

    /**
     * 推进保险的硬上限时刻：估算时长只用来决定「最早什么时候可以推进」，
     * 真正是否播完看 {@link TtsManager#isBusy(Object)}；这里兜住「音频彻底卡死」。
     */
    private long guardHardDeadline;


    /**
     * 判定语池（S6-4，文档 12.5）：按 {@code answeredCount % 5} 轮换，
     * 保证同一卷 10 题内不连续重复。答错时取第 1 段。
     */
    private static final int[] JUDGE_POOL = {
            R.string.fb_judge_1, R.string.fb_judge_2, R.string.fb_judge_3,
            R.string.fb_judge_4, R.string.fb_judge_5
    };
    /** 页面参数（每日练习入口可能不带任何参数，需空参兜底）。 */
    private Bundle pageArgs = new Bundle();
    /** 当前练习的学科：数学走节奏编排，语言学科走学科内随机。 */
    private Subject subject = Subject.MATH;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPracticeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        engine = AppGraph.get(requireContext()).engine();
        vm = new ViewModelProvider(this).get(PracticeSessionViewModel.class);

        // 每日练习入口不带参数，requireArguments() 会抛异常，这里做空参兜底
        pageArgs = getArguments() != null ? getArguments() : new Bundle();
        subject = Subject.of(pageArgs.getString(ARG_SUBJECT, Subject.MATH.key));

        // 题干可聚焦点击：再听一遍。拼音听力题只播一次，孩子没听清就没法答，
        // 电视上又没有触摸屏，只能给题干本身挂一个重播入口。
        // 数的组成用分合树代替文字题干，树同样要能复读，否则换个题型就丢了重播
        View.OnClickListener replay = v -> {
            // 反馈期点题干 = 重播刚才的反馈，不重播题目、也不推进流程。
            // 否则题干会抢占反馈令牌（fire=false 不回调），题目本身又无 onDone → 流程卡死。
            if (phase == Phase.FEEDBACK) {
                replayFeedback();
                return;
            }
            if (index >= 0 && index < questions.size()) {
                speakQuestion(questions.get(index));
            }
        };
        binding.tvQuestion.setOnClickListener(replay);
        binding.composeTree.setOnClickListener(replay);
        binding.clockFace.setOnClickListener(replay);
        binding.btnAgain.setOnClickListener(v -> restart());
        binding.btnExit.setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack());

        if (vm.started()) {
            // 进程被回收后回来：题目、下标、已答记录都在，接着答
            restoreSession();
            return;
        }
        // 语言学科的题型由后台线程装配（见 AppGraph#startPreload）。不等就出题的话，
        // 学科池还是空的，engine.next(session, subject) 会 fallback 到全量池，
        // 把数学题塞进英语练习——而且不报错。
        // 这里不再阻塞主线程：先挂「正在准备」遮罩，装配完成后回到主线程再出题。
        AppGraph graph = AppGraph.get(requireContext());
        if (subject != Subject.MATH && !graph.isReady()) {
            StateOverlay.showLoading(requireActivity(), getString(R.string.state_preparing));
            graph.whenReady(() -> {
                if (binding == null || !isAdded()) {
                    return;
                }
                StateOverlay.hide(requireActivity());
                beginFreshSession();
            });
            return;
        }
        beginFreshSession();
    }

    /** 开一轮新会话：出题、登记到 ViewModel、画第一题。 */
    private void beginFreshSession() {
        String mode = pageArgs.getString(ARG_MODE, MODE_PRACTICE);
        prepareQuestions(mode, pageArgs);
        vm.begin(currentMode, binding.tvModeTitle.getText().toString(), questions);
        answerLog = vm.log();
        showNext();
    }

    /**
     * 恢复上一轮未结束的会话。
     * <p>
     * 两种情况：还在答题中 → 重画当前题（快照已在 answerLog 里，不会重复插入）；
     * 已经走到结算页 → 只重画结算卡，不重复写复盘记录与星数。
     */
    private void restoreSession() {
        questions = new ArrayList<>(vm.questions());
        index = vm.index();
        correctCount = vm.correct();
        answeredCount = vm.answered();
        settled = vm.settled();
        currentMode = vm.mode();
        answerLog = vm.log();
        String focusId = vm.focusId();
        focusGen = focusId.isEmpty() ? null : engine.generatorOf(focusId);
        // 题目已经存下来了，这里重建 Session 只是为了让复盘记录能带上 seed
        session = engine.sessionWithSeed(vm.seed());
        binding.tvModeTitle.setText(vm.title());

        if (settled || questions.isEmpty()) {
            // 已结算 → 只重画结果卡；空题库（异常兜底）→ 也走只读结算，避免写一条 0 题的记录
            finishSession(false);
        } else if (index >= 0 && index < questions.size()) {
            beginQuestion();
        } else {
            showNext();
        }
    }

    // ------------------------------------------------------------------
    // 出题准备
    // ------------------------------------------------------------------

    private void prepareQuestions(String mode, Bundle args) {
        currentMode = mode;
        answerLog.clear();
        currentSnapshot = null;
        List<Question> list = new ArrayList<>();
        switch (mode) {
            case MODE_LEVEL: {
                if (subject == Subject.LITERACY) {
                    list = litLevel(args);
                    break;
                }
                int levelIndex = Math.max(1,
                        Math.min(SubjectLevelPlan.LEVEL_COUNT, args.getInt(ARG_LEVEL_INDEX, 1)));
                binding.tvModeTitle.setText(getString(R.string.level_title, levelIndex));
                lastLevelType = null;
                // 关卡固定的是难度，不是题目：每次进入换 seed，重进同关重新出题。
                // 一轮之内 seed 恒定，SavedStateHandle 还会原样保存题目，进程恢复不变。
                session = engine.sessionWithSeed(
                        SubjectLevelPlan.freshSeed(subject, levelIndex));
                int difficulty = SubjectLevelPlan.difficultyOf(levelIndex);
                if (subject == Subject.MATH) {
                    for (int i = 0; i < COUNT_LEVEL; i++) {
                        list.add(generateAtLevel(session.random(), difficulty));
                    }
                } else {
                    // 拼音 / 英语：学科内题型轮转，出满 8 题
                    list.addAll(langLevel(levelIndex, difficulty));
                }
                break;
            }
            case MODE_REVIEW: {
                list = litReview();
                break;
            }
            case MODE_CHAR: {
                list = litChar(args.getString(ARG_CHAR, ""));
                break;
            }
            case MODE_SCENE: {
                sceneGenerator = new com.kidsmat.app.core.engine.generators.SceneGenerator(
                        args.getString(ARG_SCENE, "supermarket"));
                binding.tvModeTitle.setText(sceneGenerator.displayName());
                session = engine.newSession();
                for (int i = 0; i < COUNT_SCENE; i++) {
                    list.add(engine.next(session, sceneGenerator));
                }
                break;
            }
            case MODE_THEME: {
                // 主题练习：题型池按传入顺序轮转，10 题刚好每个题型两题。
                // 不逐个换难度——主题里的题型基础难度不同（分类天然比时钟简单），
                // 各用各的当前档，强行拉平只会让简单的更简单、难的白送
                String name = args.getString(ARG_THEME_NAME, getString(R.string.math_theme));
                binding.tvModeTitle.setText(getString(R.string.practice_focus_title, name));
                session = engine.newSession();
                List<QuestionGenerator> pool = new ArrayList<>();
                String raw = args.getString(ARG_THEME_TYPES, "");
                for (String id : raw.split(",")) {
                    QuestionGenerator g = engine.generatorOf(id.trim());
                    // 传错学科就跳过，避免把识字题塞进数学主题
                    if (g != null && g.subject() == subject) {
                        pool.add(g);
                    }
                }
                list.addAll(PreschoolPlanner.planTypes(engine, session, pool, COUNT_PRACTICE));
                break;
            }
            default: {
                // 语言学科：学科内按权重随机出题，不套幼小衔接的数学节奏编排
                if (subject != Subject.MATH) {
                    // 定向题型在语言学科同样生效：「听音选词」入口只出 en_listen
                    String focusType = pageArgs.getString(ARG_FOCUS_TYPE, null);
                    QuestionGenerator langFocus = focusType == null
                            ? null : engine.generatorOf(focusType);
                    // 传错学科就忽略，避免把数学题塞进英语练习
                    if (langFocus != null && langFocus.subject() != subject) {
                        langFocus = null;
                    }
                    binding.tvModeTitle.setText(languageTitle(langFocus));
                    session = engine.newSession();
                    for (int i = 0; i < COUNT_PRACTICE; i++) {
                        list.add(langFocus != null
                                ? engine.next(session, langFocus)
                                : engine.next(session, subject));
                    }
                    break;
                }
                String focusType = pageArgs.getString(ARG_FOCUS_TYPE, null);
                focusGen = focusType == null ? null : engine.generatorOf(focusType);
                if (focusGen != null) {
                    currentMode = "focus";
                }
                binding.tvModeTitle.setText(focusGen != null
                        ? getString(R.string.practice_focus_title, focusGen.displayName())
                        : getString(R.string.practice_title));
                session = engine.newSession();
                if (focusGen != null) {
                    // 专项训练也是「一次出满 10 题」：与每日练习同一套
                    // 「题库 → 顺序作答 → 结算」流程，不再逐题实时生成
                    list.addAll(PreschoolPlanner.planFocus(
                            engine, session, focusGen, COUNT_PRACTICE));
                } else {
                    // 幼小衔接出题节奏：摸底 → 热身 → 主练 → 挑战 → 收尾，
                    // 并按数感/运算/图形逻辑/生活应用配比轮转，避免整场同质化
                    list.addAll(PreschoolPlanner.plan(
                            engine, session, COUNT_PRACTICE));
                }
                break;
            }
        }
        questions = list;
    }

    /**
     * 拼音 / 英语闯关出题：学科内题型轮转，8 题、难度 = 关卡映射值。
     * <p>
     * 不用 {@code engine.next(session, subject)} 的加权随机，因为那会按自适应难度
     * 出题；闯关的难度只能由关卡决定，否则第一次进第 7 关会被拉回 L1。
     * 同关卡相邻两题尽量不重复题型，避免整关都在练同一种。
     */
    private List<Question> langLevel(int levelIndex, int difficulty) {
        List<QuestionGenerator> pool = engine.allGenerators(subject);
        List<Question> out = new ArrayList<>();
        String lastType = null;
        for (int i = 0; i < COUNT_LEVEL; i++) {
            List<QuestionGenerator> candidates = new ArrayList<>();
            for (QuestionGenerator g : pool) {
                if (!g.id().equals(lastType)) {
                    candidates.add(g);
                }
            }
            if (candidates.isEmpty()) {
                candidates = pool;
            }
            if (candidates.isEmpty()) {
                break;
            }
            QuestionGenerator g = candidates.get(session.random().nextInt(candidates.size()));
            Question q = g.generate(session.random(), difficulty);
            if (q == null) {
                q = engine.next(session, subject);
            }
            if (q != null) {
                lastType = q.genType == null ? g.id() : q.genType;
                out.add(q);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // 识字主线的三种出题方式（P4）
    // ------------------------------------------------------------------

    private LitDataRepository litRepo() {
        return LitDataRepository.get(requireContext());
    }

    /**
     * 识字闯关：本关 20 字为主、四分之一抽已学过的字，8 题，固定 seed 可复现。
     * <p>
     * 难度不由自适应控制器决定——关卡本身就是难度梯度，1~2 关 L1、3~4 关 L2……
     * 否则孩子第一次进第 7 关，会被自适应拉回 L1 出题。
     */
    private List<Question> litLevel(Bundle args) {
        LitDataRepository repo = litRepo();
        int levelIndex = Math.max(1,
                Math.min(LitLevelPlan.LEVEL_COUNT, args.getInt(ARG_LEVEL_INDEX, 1)));
        LitDataRepository.Level level = repo.level(levelIndex);
        binding.tvModeTitle.setText(getString(R.string.lit_level_title, levelIndex,
                level == null ? "" : level.title));
        session = engine.sessionWithSeed(2026120300L + levelIndex * 37L);
        return LitLevelPlan.forLevel(engine, session.random(), repo, levelIndex, COUNT_LEVEL);
    }

    /**
     * 识字复习：今天到期的字各出一题。
     * <p>
     * 没有到期的字时退回「常错字」（错得越多越先复习），再没有就用第 1 关的字
     * 兜底——复习入口不能因为「今天恰好没有到期」就变成一页空白。
     */
    private List<Question> litReview() {
        LitDataRepository repo = litRepo();
        ProgressData data = ProgressStore.get(requireContext()).data();
        List<String> due = LitLevelPlan.dueChars(data, 12);
        List<String> pool = due.isEmpty() ? wrongChars(data) : due;
        boolean fallback = due.isEmpty();
        if (pool.isEmpty()) {
            pool = repo.charsOfLevel(1);
        }
        binding.tvModeTitle.setText(fallback
                ? getString(R.string.lit_review_quiz_fallback)
                : getString(R.string.lit_review_quiz_title, due.size()));
        session = engine.newSession();
        return LitLevelPlan.forChars(engine, session.random(), repo, pool,
                LitLevelPlan.QUESTIONS_PER_REVIEW);
    }

    /** 常错字：答错次数降序，取前 10 个。 */
    private List<String> wrongChars(ProgressData data) {
        final List<String> out = new ArrayList<>();
        for (java.util.Map.Entry<String, ProgressData.CharMastery> e
                : data.charMastery.entrySet()) {
            if (e.getValue().wrong > 0) {
                out.add(e.getKey());
            }
        }
        java.util.Collections.sort(out, (a, b) -> {
            ProgressData.CharMastery ma = data.charMastery.get(a);
            ProgressData.CharMastery mb = data.charMastery.get(b);
            return ma.wrong != mb.wrong ? mb.wrong - ma.wrong : mb.seen - ma.seen;
        });
        return out.size() > 10 ? new ArrayList<>(out.subList(0, 10)) : out;
    }

    /** 单字练习：同一个字出 5 道不同类型的题（字卡详情页「练一练」）。 */
    private List<Question> litChar(String zi) {
        if (zi == null || zi.isEmpty()) {
            return new ArrayList<>();
        }
        LitDataRepository repo = litRepo();
        binding.tvModeTitle.setText(getString(R.string.lit_char_quiz_title, zi));
        session = engine.sessionWithSeed(2026120300L + zi.hashCode());
        List<Question> out = LitLevelPlan.forChar(engine, session.random(), repo, zi,
                LitLevelPlan.QUESTIONS_PER_CHAR);
        if (out.isEmpty()) {
            // 理论上不可能（认字题对所有字都成立），兜底防空白页
            out = LitLevelPlan.forChars(engine, session.random(), repo,
                    java.util.Collections.singletonList(zi), LitLevelPlan.QUESTIONS_PER_CHAR);
        }
        return out;
    }

    /** 语言学科的练习标题：定向题型用题型名，否则用学科闯关名。 */
    private String languageTitle(QuestionGenerator focus) {
        if (focus != null) {
            if (Subject.ENGLISH == subject && "en_listen".equals(focus.id())) {
                return getString(R.string.english_listen_title);
            }
            return getString(R.string.practice_focus_title, focus.displayName());
        }
        if (subject == Subject.PINYIN) {
            return getString(R.string.pinyin_quiz_title);
        }
        if (subject == Subject.ENGLISH) {
            return getString(R.string.english_quiz_title);
        }
        return getString(R.string.practice_title);
    }

    /** 闯关模式：用关卡等级直接生成，不受自适应难度影响。 */
    private Question generateAtLevel(SeedRandom rnd, int levelIndex) {
        String genType = weightedType(rnd);
        QuestionGenerator generator = engine.generatorOf(genType);
        return generator.generate(rnd, levelIndex);
    }

    /** 简化版加权选题（闯关模式内联实现）：避免与上一题题型重复。 */
    private String weightedType(SeedRandom rnd) {
        // 只取数学题型：语言题型注册进同一个引擎后，全量列表会把拼音/英语/识字题
        // 混进数学闯关（P4 修正）
        List<QuestionGenerator> math = engine.allGenerators(Subject.MATH);
        // 剔除场景题型，闯关只用常规数学题型
        for (int i = math.size() - 1; i >= 0; i--) {
            if (math.get(i).id().startsWith("scene_")) {
                math.remove(i);
            }
        }
        if (math.size() > 1 && lastLevelType != null) {
            for (int i = 0; i < math.size(); i++) {
                if (math.get(i).id().equals(lastLevelType)) {
                    math.remove(i);
                    break;
                }
            }
        }
        String id = math.get(rnd.nextInt(math.size())).id();
        lastLevelType = id;
        return id;
    }

    // ------------------------------------------------------------------
    // 答题流程
    // ------------------------------------------------------------------

    private void showNext() {
        index++;
        // 所有模式都是预生成题库：做完即结算
        if (index >= questions.size()) {
            finishSession();
            return;
        }
        beginQuestion();
    }

    /**
     * 渲染并播报当前题（{@link #index} 指向的这道）。
     * <p>
     * 与 {@code showNext} 分开，是为了让「恢复会话」能复用同一条渲染路径：
     * 恢复时不需要再 index++，但需要把题干、选项、快照、朗读全都重新走一遍。
     */
    private void beginQuestion() {
        handler.removeCallbacks(advanceGuard); // 上一题保险定时器不得跨题生效
        handler.removeCallbacks(showHintSkip); // S6-6：上一题的跳过提示不得跨题淡入
        handler.removeCallbacks(advanceAfterCorrect); // 上一题的收尾停留不得跨题触发
        locked = false;
        phase = Phase.ANSWERING;               // 题干开始朗读，同时开放作答（不等读完）
        // 切题冷却窗：连点跳过后的后续按键不得落到这一题的选项上
        inputLockUntil = SystemClock.uptimeMillis() + INPUT_COOLDOWN_MS;
        currentFeedbackSpeech = null;
        hideHintSkip();                        // S6-6：切回答题态立即收起提示
        Question q = questions.get(index);
        binding.areaQuiz.setVisibility(View.VISIBLE);
        binding.areaSummary.setVisibility(View.GONE);
        binding.tvProgress.setText(getString(R.string.quiz_progress, index + 1, questions.size()));
        binding.tvCorrect.setText(getString(R.string.quiz_correct_count, correctCount));
        renderQuestion(q);
        binding.tvFeedback.setText("");
        // 逐题快照：复盘页精确还原当时题目，不依赖后续难度/权重变化。
        // 幂等——恢复会话时这道题的快照已经在表里，复用而不是再插一条空快照
        if (answerLog.size() > index) {
            currentSnapshot = answerLog.get(index);
        } else {
            currentSnapshot = new ProgressData.AnswerSnapshot();
            currentSnapshot.genType = q.genType;
            currentSnapshot.level = q.level;
            currentSnapshot.title = q.title;
            currentSnapshot.options = new ArrayList<>(q.options);
            currentSnapshot.answer = q.answer;
            currentSnapshot.hint = q.hint;
            answerLog.add(currentSnapshot);
        }
        buildOptions(q);
        speakQuestion(q);
    }

    /**
     * 渲染题干：有分合树就画树、有钟面就画钟，否则走文字题干。
     * <p>
     * 三者互斥显示——图形已经把题目说清楚了，再叠一行
     * 「8 可以分成 3 和几？」「时针指向 3…」等于把同一句话讲两遍，
     * 还白占 48dp 高度。文字仍保留在 {@code Question#title} 里
     * 供朗读、复盘与读屏使用。
     */
    private void renderQuestion(Question q) {
        boolean showTree = q.composeTree != null && q.composeTree.isValid();
        boolean showClock = !showTree && q.clock != null && q.clock.isValid();
        boolean hasGraphic = showTree || showClock;
        binding.tvQuestion.setText(q.title);
        styleQuestion(q.title);
        binding.tvQuestion.setVisibility(hasGraphic ? View.GONE : View.VISIBLE);
        binding.composeTree.setVisibility(showTree ? View.VISIBLE : View.GONE);
        binding.clockFace.setVisibility(showClock ? View.VISIBLE : View.GONE);
        if (showTree) {
            binding.composeTree.setTree(q.composeTree);
            // 树本身没有文字节点可读，读屏必须拿到题干才能念出这道题
            binding.composeTree.setContentDescription(q.title);
        } else if (showClock) {
            binding.clockFace.setTime(q.clock);
            // 钟面上只有指针，读屏必须拿到题干才能念出「时针指向 3…」
            binding.clockFace.setContentDescription(q.title);
        }
        applyQuestionAreaMargin(hasGraphic);
    }

    /**
     * 题干区上边距：文字题干用 48dp 拉开与「第 N / 10 题」的距离；
     * 分合树与钟面都比一行文字高 100dp 以上，压到 12dp 才能把选项留在 TV 可视区内。
     * <p>
     * 图形题干时选项行的间距同步从 48dp 收到 24dp —— 图本身已经占了半个屏幕，
     * 再留 48dp 空档会把反馈行顶到屏幕底部之外。
     */
    private void applyQuestionAreaMargin(boolean compact) {
        ViewGroup.MarginLayoutParams lp =
                (ViewGroup.MarginLayoutParams) binding.questionArea.getLayoutParams();
        int target = getResources().getDimensionPixelSize(
                compact ? R.dimen.spacing_lg : R.dimen.spacing_huge);
        if (lp.topMargin != target) {
            lp.topMargin = target;
            binding.questionArea.setLayoutParams(lp);
        }

        ViewGroup.MarginLayoutParams op =
                (ViewGroup.MarginLayoutParams) binding.optionRow.getLayoutParams();
        int optionGap = getResources().getDimensionPixelSize(
                compact ? R.dimen.graphic_option_gap : R.dimen.spacing_huge);
        if (op.topMargin != optionGap) {
            op.topMargin = optionGap;
            binding.optionRow.setLayoutParams(op);
        }
    }

    /**
     * 题干自适应字号。
     * <p>
     * 算式题只有一行，保持 Display 大字；幼小衔接的图形题、情境题题干有多行
     * （对象行 + 问句行），TV 端 Display 为 48sp，四行会把选项按钮挤出屏幕，
     * 因此按行数与最长行长度自动降档。
     */
    private void styleQuestion(String title) {
        int lines = 1;
        int maxLineLen = 0;
        int cur = 0;
        for (int i = 0; i < title.length(); i++) {
            char c = title.charAt(i);
            if (c == '\n') {
                lines++;
                maxLineLen = Math.max(maxLineLen, cur);
                cur = 0;
            } else {
                cur++;
            }
        }
        maxLineLen = Math.max(maxLineLen, cur);

        float factor = 1f;
        if (lines >= 4) {
            factor = 0.5f;
        } else if (lines == 3) {
            factor = 0.6f;
        } else if (lines == 2) {
            factor = 0.72f;
        }
        // emoji 为代理对，按 char 计数会偏大，结果只会更保守，不会超宽
        if (maxLineLen > 16) {
            factor = Math.min(factor, 0.62f);
        } else if (maxLineLen > 11) {
            factor = Math.min(factor, 0.8f);
        }
        // 图形认识题整句题干就是一个几何符号（● ▲ ■ ★ ◆），28sp 下这个符号
        // 在 1080p 电视上只有 40px 左右，两米外看不清；单个字放得下，直接放大
        if (lines == 1 && maxLineLen == 1) {
            factor = Math.max(factor, 1.6f);
        }
        int base = getResources().getDimensionPixelSize(R.dimen.text_size_display);
        binding.tvQuestion.setTextSize(TypedValue.COMPLEX_UNIT_PX, base * factor);
    }

    /** 动态构建选项按钮（TV 可聚焦）。 */
    private void buildOptions(Question q) {
        binding.optionRow.removeAllViews();
        int size = q.options.size();
        int margin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_xl);
        for (int i = 0; i < size; i++) {
            final String option = q.options.get(i);
            TextView tv = new TextView(requireContext());
            tv.setText(option);
            tv.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
            // 英语的看图/听音题选项是 emoji，按文字字号只有 20sp，一张图还不如拇指大。
            // 纯 emoji 的选项放大到题干的两倍（约 56sp），孩子才看得清图上是什么
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, isEmojiOption(option)
                    ? getResources().getDimensionPixelSize(R.dimen.text_size_display) * 2f
                    : getResources().getDimensionPixelSize(R.dimen.text_size_headline));
            tv.setGravity(Gravity.CENTER);
            tv.setBackgroundResource(R.drawable.tv_focus_selector);
            tv.setFocusable(true);
            tv.setClickable(true);
            // 读屏要念「选项 A，3」，不能只念内容：四个选项内容相近时（比如 12 和 21），
            // 只听内容分不清当前停在哪个，也听不出「这是第几个选项」
            tv.setContentDescription(getString(R.string.a11y_option,
                    optionLabel(i), option));
            tv.setPadding(margin, margin / 2, margin, margin / 2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.setMarginStart(margin);
            }
            binding.optionRow.addView(tv, lp);
            tv.setOnClickListener(v -> onAnswer(tv, q, option));
        }
        if (binding.optionRow.getChildCount() > 0) {
            FocusUtil.requestFocusWhenReady(binding.optionRow.getChildAt(0));
        }
    }

    /** 选项序号 → A/B/C/D（读屏念「选项 A」，比念「第 1 个选项」更短且和孩子听到的一致）。 */
    private String optionLabel(int index) {
        return index >= 0 && index < 26
                ? String.valueOf((char) ('A' + index))
                : String.valueOf(index + 1);
    }

    /**
     * 选项是否为一个纯 emoji（英语看图/听音题用）。
     * <p>
     * 判据：长度不超过 8（含 ZWJ 组合序列）、不含 ASCII、不含汉字。
     * 拼音题的字母、数学题的算式都会因为含 ASCII 被判否，
     * 识字题的汉字会被 CJK 区间挡掉，不会误放大。
     */
    private boolean isEmojiOption(String s) {
        if (s == null || s.isEmpty() || s.length() > 8) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 0x2000) {
                return false;
            }
            if (c >= 0x4E00 && c <= 0x9FFF) {
                return false;
            }
        }
        return true;
    }

    private void onAnswer(View optionView, Question q, String selected) {
        if (SystemClock.uptimeMillis() < inputLockUntil) {
            // 切题瞬间的连击：这一下不属于新题，丢掉。否则一次连点会穿透作答好几题。
            return;
        }
        if (phase == Phase.FEEDBACK) {
            // 反馈期再按任意选项（遥控器确定键落在选项上）= 人为跳过，立即进下一题。
            // 系统绝不自作主张推进，只有人主动按键才走这条分支。
            skipFeedback(AdvanceReason.SKIP);
            return;
        }
        if (phase != Phase.ANSWERING || locked) {
            return;
        }
        locked = true;
        phase = Phase.FEEDBACK;
        boolean correct = q.check(selected);
        answeredCount++;
        if (correct) {
            correctCount++;
        }
        if (currentSnapshot != null) {
            currentSnapshot.selected = selected;
            currentSnapshot.correct = correct;
        }
        // 三通道反馈之「视觉 + 听觉 + 触觉」：选中方框变色（视觉静态）+ 回弹/轻抖
        // （视觉动态）+ 短音效与轻震（不占 TTS 队列，抢在语音前面给出即时反馈）
        if (correct) {
            optionView.setBackgroundResource(R.drawable.option_correct);
            playCorrectAnimation(optionView);
        } else {
            optionView.setBackgroundResource(R.drawable.option_wrong);
            playWrongAnimation(optionView);
            // 答错时把正确项也标绿：孩子答错那一刻最想知道「那到底选哪个」
            revealCorrectOption(optionView, q);
        }
        FeedbackFx.get(requireContext()).play(correct);
        binding.tvCorrect.setText(getString(R.string.quiz_correct_count, correctCount));

        // 读屏：把结果补进选项描述，否则读屏只会重念一遍题目内容，
        // 孩子听不出「我这一下选对了还是选错了」
        CharSequence optionDesc = optionView.getContentDescription();
        if (optionDesc != null) {
            optionView.setContentDescription(getString(
                    correct ? R.string.a11y_option_correct : R.string.a11y_option_wrong,
                    optionDesc));
        }

        // 统计与难度联动
        engine.onAnswered(q.genType, correct);
        ProgressData data = ProgressStore.get(requireContext()).data();
        data.addStat(q.genType, correct);
        // 识字题：按「被考的字」记掌握度（连对 3 次算掌握，答错当天重排）。
        // 拼音题答案是 pinyin、笔画题答案是数字，反解题干不可靠，所以生成器
        // 出题时就把被考的字挂在 Question#target 上
        if (subject == Subject.LITERACY && q.target != null && !q.target.isEmpty()) {
            data.recordChar(q.target, correct);
        }
        ProgressStore.get(requireContext()).save();

        // 反馈（文字 + 语音）；语音播报结束后再进入下一题
        if (correct) {
            binding.tvFeedback.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.state_success));
            binding.tvFeedback.setText(getString(R.string.quiz_correct));
        } else {
            binding.tvFeedback.setTextColor(
                    ContextCompat.getColor(requireContext(), R.color.error));
            binding.tvFeedback.setText(getString(R.string.quiz_wrong, q.answer,
                    q.hint == null ? "" : q.hint));
        }
        playFeedbackTextIn();
        TtsManager tts = TtsManager.get(requireContext());
        // S6-6：反馈期延迟 1.5s 淡入跳过提示。读屏开启时不显示——读屏下确定键
        // 需双击激活，且这条提示已对读屏隐藏，显示了也只有 sighted 用户看得见，
        // 反而和读屏的节奏不同步，索性统一走"读屏不显示跳过提示"。
        // 答对也不显示：反馈只有一句判定，1.5s 后题已经切走了，闪一下没有意义。
        if (!tts.isScreenReaderOn() && !correct) {
            handler.removeCallbacks(showHintSkip);
            handler.postDelayed(showHintSkip, 1500L);
        }

        // S6-4：反馈脚本（答对：一句判定；答错：判定 / 指认 / 正解 / 点拨），重播复用同一份。
        // 屏幕文案仍用 hint（看图需要），语音只走脚本字段，二者分工见文档 12.5。
        currentFeedbackSpeech = buildFeedbackScript(q, selected, correct);

        if (tts.isScreenReaderOn()) {
            // 读屏在念屏幕上的「✓ 答对啦 / ✗ 正确答案是…」，业务语音不再复述：
            // 两路共用同一个语音引擎，会互相打断，听感比单路更差。
            // 只把结果主动播报一次（读屏不一定知道 tvFeedback 变了），再留足朗读时间。
            binding.getRoot().announceForAccessibility(binding.tvFeedback.getText());
            // 读屏时长按可见文本字数估算（约 8 字/秒），与 TTS 共用同一个 advanceGuard。
            // 不再写死 1600——长反馈（含 hint）会在读屏念完前被掐掉。
            long srMs = (long) binding.tvFeedback.getText().length() * 125L + 600L;
            scheduleGuard(clampGuard(srMs));
        } else {
            // 自然播完才推进（onDone）；owner=this 让「人为跳过」能精确静音这条反馈。
            // S6-1 抢占改 fire=false：被题干/重播抢占时不会误推进，Phase 状态机兜底。
            // speakScript 整段共用一个令牌，lastDurationMs 累加各段真实时长。
            // 答对只剩一句判定，播完立刻切题太生硬——留 CORRECT_HOLD_MS 再走。
            Runnable onSpeechDone = correct
                    ? () -> handler.postDelayed(advanceAfterCorrect, CORRECT_HOLD_MS)
                    : () -> advance(AdvanceReason.NATURAL);
            tts.speakScript(currentFeedbackSpeech, TtsManager.Preset.TITLE, this, onSpeechDone);
            // 保险：speakScript 的时长是异步累加的，发起时拿不到本次值，
            // 按脚本字数保守估算（约 7 字/秒 + 0.9s 余量）。正常路径会被 onDone 抢先取消。
            long estMs = estimateSpeechMs(currentFeedbackSpeech);
            scheduleGuard(clampGuard(estMs));
        }
    }

    /**
     * 组装反馈脚本（S6-4 / 文档 12.5）。
     * <p>
     * <b>答对：只播判定</b>（{@code tts_correct}）。孩子已经选对，再念一遍
     * 「正确答案是 X」是重复他已知的信息，还把每题拖长 1.5~2 秒；
     * 屏幕上的 ✓ 已经把答案认出来了，语音只负责即时正反馈。
     * <p>
     * <b>答错：四段式</b>
     * <ol>
     *     <li>判定：取判定语池轮换；</li>
     *     <li>指认：你选的是「X」（念不出来的选项省略）；</li>
     *     <li>正解：正确答案是「X」——<b>绝不省略</b>，这是四段的核心；</li>
     *     <li>点拨：{@code explain} 优先，回落 {@code Speakable.plain(hint)}；超预算砍掉。</li>
     * </ol>
     * 所有选项/答案先过 {@link Speakable}：符号转口语、单字母避免被念成拼音呼读音。
     */
    private List<String> buildFeedbackScript(Question q, String selected, boolean correct) {
        List<String> parts = new ArrayList<>(4);
        if (correct) {
            // 答对只说一句判定就够：孩子已经选对了，再复述一遍「正确答案是 X」
            // 只是重复他已经知道的信息，还把每题拖长 1.5~2 秒。
            // 屏幕上的 ✓ 已经指认了正确答案，语音只负责即时正反馈。
            parts.add(getString(R.string.tts_correct));
            return parts;
        }
        String answer = speakableAnswer(q.answer);
        // 正解段整句可被生成器覆盖：音标题的 /s/ 无论交给中文还是英文音色都会读错
        // （「思」/ 字母名 ess），只能用「例词开头那个音」这种说法。
        String answerSentence = q.answerSpeech != null && !q.answerSpeech.trim().isEmpty()
                ? q.answerSpeech.trim() : null;
        // 答案是纯 emoji（听音选图的选项就是图）时朗读化为空串，
        // 套模板会念出「正确答案是「」」——只能换成一句不指名符号的说法。
        if (answerSentence == null) {
            answerSentence = answer.isEmpty()
                    ? getString(R.string.fb_answer_pic)
                    : getString(R.string.fb_answer_is, answer);
        }
        // 1 判定：answeredCount 已 ++ 过（1-based），减 1 后取池，第 1 题取第 1 条。
        int judgeIdx = (answeredCount - 1) % JUDGE_POOL.length;
        parts.add(getString(JUDGE_POOL[judgeIdx]));
        // 2 指认：念不出来的一律不念——音标 /p/ 会被读成「坡」或字母名，
        // 纯 emoji 选项朗读化后是空串（会念成「你选的是「」」）。
        // 答错时正确项已标绿、自己选的那项标红，视觉通道足以指认，语音省略这一段。
        String picked = Speakable.isIpa(selected) ? "" : speakableAnswer(selected);
        if (!picked.isEmpty()) {
            parts.add(getString(R.string.fb_you_picked, picked));
        }
        // 3 正解（绝不砍）
        parts.add(answerSentence);
        // 4 点拨：explain 优先，回落朗读化后的 hint；≤22 字约 2.2s，超预算砍掉。
        String explain = q.explain != null && !q.explain.trim().isEmpty()
                ? q.explain.trim() : Speakable.plain(requireContext(), q.hint);
        if (explain != null && !explain.isEmpty() && explain.length() <= 22) {
            parts.add(explain);
        }
        // 模板里的「」中文 TTS 按停顿处理，不必再整段 plain——
        // 否则已由 speakableAnswer 保留的英文单字母（如 b）会被二次转成呼读音「玻」。
        return parts;
    }

    /**
     * 答案/选项的朗读化：纯拉丁文本（英文单词/字母）保留原样交给英文音色，
     * 避免单个字母 b 被 {@link Speakable#plain(android.content.Context, String)}
     * 转成拼音呼读音「玻」；其余按口语规则转换。
     */
    private String speakableAnswer(String raw) {
        if (raw == null) {
            return "";
        }
        // 音标（/s/ /dʒ/ /kw/）：不是字母表里的字母，也不是拼音声母。
        // 交给拼音规则会读成「思」，交给英文音色会读成字母名，两个都错，
        // 于是只给中性指代——真正的说法由 Question#answerSpeech 负责。
        if (Speakable.isIpa(raw)) {
            return "这个音";
        }
        // 拼音题：答案是 b / zh / zhi 这类字母串，必须先换成教材呼读音（b → 玻）。
        // 不能交给英文音色——那会念成「必 / izzard / ziː eɪtʃ aɪ」，孩子对不上课本。
        if (subject == Subject.PINYIN) {
            PinyinRepository.Unit unit = PinyinRepository.get(requireContext()).unit(raw);
            if (unit != null && unit.call != null && !unit.call.isEmpty()) {
                return unit.call;
            }
        }
        // 英语题：纯拉丁文本保留原样，交给英文音色念单词本身
        if (Speakable.isLatinText(raw)) {
            return raw;
        }
        return Speakable.plain(requireContext(), raw);
    }

    /**
     * 脚本时长估算：<b>只用于决定「最早什么时候可以推进」</b>，不是真值。
     * <p>
     * 旧系数 145ms/字（≈6.9 字/秒）明显偏乐观：百度 TTS 中文实际约 3.5~4.5 字/秒，
     * 每段之间还有 MediaPlayer 重新装载的开销。四段反馈估算少了近 2 秒，
     * 保险定时器就会掐在「正解 / 点拨」段中间——孩子听到一半就跳下一题。
     * 现在按 280ms/字 + 每段 350ms + 1200ms 尾巴算，正常路径仍由 onDone 抢先推进。
     */
    private static long estimateSpeechMs(List<String> parts) {
        int chars = 0;
        int segs = 0;
        if (parts != null) {
            for (String p : parts) {
                if (p != null && !p.trim().isEmpty()) {
                    chars += p.length();
                    segs++;
                }
            }
        }
        return (long) chars * 280L + (long) segs * 350L + 1200L;
    }

    /** 保险定时区间：太短会掐断长反馈，太长会让异常卡太久。 */
    private static long clampGuard(long ms) {
        return Math.max(2500L, Math.min(20000L, ms));
    }

    /** 装保险定时器（先撤旧的后装新的，避免跨题残留叠加）。 */
    private void scheduleGuard(long delayMs) {
        handler.removeCallbacks(advanceGuard);
        // 硬上限：估算值再放宽一倍再加 4s，最长 30s。到点即强制推进，绝不允许卡死
        guardHardDeadline = SystemClock.uptimeMillis()
                + Math.min(30000L, delayMs * 2L + 4000L);
        handler.postDelayed(advanceGuard, delayMs);
    }

    /**
     * 保险到点：仍在反馈期且<b>真的还有声音在播</b>就续等，否则推进。
     * <p>
     * 为什么不再「到点就切」：估算必然有误差，任何偏差都直接变成「反馈被掐断」。
     * 语音没播完就不许换题——这才是孩子感知到的正确顺序；硬上限只为卡死兜底。
     */
    private void onGuardTimeout() {
        if (phase != Phase.FEEDBACK) {
            return;
        }
        if (SystemClock.uptimeMillis() < guardHardDeadline
                && TtsManager.get(requireContext()).isBusy(this)) {
            handler.postDelayed(advanceGuard, 700L);
            return;
        }
        advance(AdvanceReason.GUARD);
    }

    /** 人为跳过：立即静音当前反馈（只停自己发起的），再推进。 */
    private void skipFeedback(AdvanceReason reason) {
        TtsManager.get(requireContext()).stopPage(this);
        advance(reason);
    }

    /** 反馈期点题干：只重播整段反馈脚本，onDone 传 null——绝不推进流程。 */
    private void replayFeedback() {
        if (currentFeedbackSpeech == null || currentFeedbackSpeech.isEmpty()) {
            return;
        }
        TtsManager tts = TtsManager.get(requireContext());
        if (tts.isScreenReaderOn()) {
            binding.getRoot().announceForAccessibility(binding.tvFeedback.getText());
        } else {
            tts.speakScript(currentFeedbackSpeech, TtsManager.Preset.TITLE, this, null);
            // 重播比首播更晚结束：保险定时器必须跟着重装，否则旧时间点仍会提前掐断
            scheduleGuard(clampGuard(estimateSpeechMs(currentFeedbackSpeech)));
        }
    }

    /**
     * 唯一推进出口，幂等：三方同帧触发只有第一个生效。
     * phase 守卫不用 locked——后者在 beginQuestion 会被重置，挡不住跨题重入。
     */
    private void advance(AdvanceReason reason) {
        if (phase != Phase.FEEDBACK) {
            return;
        }
        phase = Phase.DONE;
        handler.removeCallbacks(advanceGuard);
        handler.removeCallbacks(showHintSkip);
        handler.removeCallbacks(advanceAfterCorrect);
        hideHintSkip();
        if (reason == AdvanceReason.GUARD) {
            // 硬上限强制推进：先把本页这条反馈静音，别让上一题的声音拖进下一题题干
            TtsManager.get(requireContext()).stopPage(this);
        }
        showNext();
    }

    // ------------------------------------------------------------------
    // 答题反馈动效（只动 transform / opacity，不触发重新布局）
    // ------------------------------------------------------------------

    /**
     * 答对：选中项回弹一下（约 200ms）。
     * <p>
     * 基准取「当前 scale」而不是写死 1.0——选项被选中时 {@code tv_focus_scale} 已把
     * 它放大到 1.04，若从 1.0 起跳会先缩回去再弹，看起来像卡了一下。
     */
    private void playCorrectAnimation(View v) {
        float base = v.getScaleX() > 0f ? v.getScaleX() : 1f;
        v.animate().cancel();
        v.animate()
                .scaleX(base * 1.07f)
                .scaleY(base * 1.07f)
                .setDuration(90)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> v.animate()
                        .scaleX(base)
                        .scaleY(base)
                        .setDuration(110)
                        .setInterpolator(new AccelerateDecelerateInterpolator())
                        .start())
                .start();
    }

    /** 答错：选中项 300ms 轻抖，只动 translationX——动 scale 会和焦点动画抢同一个属性。 */
    private void playWrongAnimation(View v) {
        v.animate().cancel();
        float d = ScreenConfig.dp(7f);
        ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0f, -d, d, -d * 0.6f, d * 0.6f, 0f)
                .setDuration(300)
                .start();
    }

    /**
     * 答错时把正确选项也标绿并轻脉冲一次。
     * <p>
     * 孩子答错那一刻最想知道「那到底该选哪个」，只说一句「答错了」等于把问题
     * 留给了他。答案文本对不上选项时（看图题答案是拼音、听音题答案是文字）跳过。
     */
    private void revealCorrectOption(View chosen, Question q) {
        if (q.answer == null || binding == null) {
            return;
        }
        String answer = q.answer.trim();
        for (int i = 0; i < binding.optionRow.getChildCount(); i++) {
            View child = binding.optionRow.getChildAt(i);
            if (child == chosen || !(child instanceof TextView)) {
                continue;
            }
            CharSequence text = ((TextView) child).getText();
            if (text == null || !answer.equals(text.toString().trim())) {
                continue;
            }
            child.setBackgroundResource(R.drawable.option_correct);
            // 光靠绿色描边不够：色盲/读屏用户拿不到「这是正确答案」这个信息
            CharSequence desc = child.getContentDescription();
            if (desc != null) {
                child.setContentDescription(getString(
                        R.string.a11y_option_answer, desc));
            }
            child.animate().cancel();
            child.animate()
                    .scaleX(1.06f)
                    .scaleY(1.06f)
                    .setDuration(140)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> child.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(160)
                            .setInterpolator(new AccelerateDecelerateInterpolator())
                            .start())
                    .start();
            return;
        }
    }

    /** 反馈文字淡入并轻微上浮，让「结果」从答题区里跳出来，而不是静悄悄换了行字。 */
    private void playFeedbackTextIn() {
        View tv = binding.tvFeedback;
        tv.animate().cancel();
        tv.setAlpha(0f);
        tv.setTranslationY(ScreenConfig.dp(8f));
        tv.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(180)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    /** S6-6：1.5s 后淡入「确定键跳过」——孩子想听答案时不被干扰，想跳过时正好读完判定语。 */
    private void fadeInHintSkip() {
        if (binding == null || phase != Phase.FEEDBACK) {
            return; // 反馈已结束（人为跳过/切题）就不补这行提示
        }
        View hint = binding.tvHintSkip;
        hint.setVisibility(View.VISIBLE);
        hint.animate().cancel();
        hint.setAlpha(0f);
        hint.animate().alpha(1f).setDuration(220)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    /** S6-6：切题/推进时立即收起跳过提示，取消未播完的淡入动画。 */
    private void hideHintSkip() {
        if (binding == null) {
            return;
        }
        View hint = binding.tvHintSkip;
        hint.animate().cancel();
        hint.setAlpha(0f);
        hint.setVisibility(View.GONE);
    }

    // ------------------------------------------------------------------
    // 结算
    // ------------------------------------------------------------------

    private void finishSession() {
        finishSession(true);
    }

    /**
     * 结算。
     *
     * @param persist 是否写入存储（复盘记录、关卡星数）。恢复一个「已经结算过」的会话时
     *                传 {@code false}——否则每切一次后台回来都会多一条一模一样的复盘记录
     */
    private void finishSession(boolean persist) {
        settled = true;
        if (persist) {
            vm.settled(true);
        }
        String mode = pageArgs.getString(ARG_MODE, MODE_PRACTICE);
        boolean mathLevel = MODE_LEVEL.equals(mode) && subject == Subject.MATH;
        boolean litLevel = MODE_LEVEL.equals(mode) && subject == Subject.LITERACY;
        boolean langLevel = MODE_LEVEL.equals(mode)
                && (subject == Subject.PINYIN || subject == Subject.ENGLISH);
        int stars = correctCount >= 7 ? 3 : (correctCount >= 5 ? 2 : 1);
        // 星级与明细分开收集：星级画成三颗星，明细是卡片底部的补充说明行
        boolean showStars = false;
        List<String> details = new ArrayList<>();

        // 语言学科的普通练习仍按正确数评星，但不解锁关卡；
        // 闯关模式（拼音/英语）走下面的 langLevel 分支落盘。
        // 复习与单字练习不评星：那不是「挑战」，给一星反而像差评
        if (subject != Subject.MATH && !MODE_REVIEW.equals(mode) && !MODE_CHAR.equals(mode)) {
            showStars = true;
        }

        if (mathLevel) {
            if (persist) {
                int levelIndex = pageArgs.getInt(ARG_LEVEL_INDEX, 1);
                ProgressData data = ProgressStore.get(requireContext()).data();
                SubjectLevelPlan.recordStars(data, Subject.MATH, levelIndex, stars);
                ProgressStore.get(requireContext()).save();
            }
            showStars = true;
        }

        if (langLevel) {
            int levelIndex = pageArgs.getInt(ARG_LEVEL_INDEX, 1);
            ProgressData data = ProgressStore.get(requireContext()).data();
            if (persist) {
                SubjectLevelPlan.recordStars(data, subject, levelIndex, stars);
                ProgressStore.get(requireContext()).save();
            }
            showStars = true;
            if (SubjectLevelPlan.unlocked(data, subject, levelIndex + 1)) {
                details.add(getString(R.string.lit_level_unlock, levelIndex + 1));
            }
        }

        if (litLevel) {
            int levelIndex = pageArgs.getInt(ARG_LEVEL_INDEX, 1);
            ProgressData data = ProgressStore.get(requireContext()).data();
            if (persist) {
                LitLevelPlan.recordStars(data, levelIndex, stars);
                ProgressStore.get(requireContext()).save();
            }
            showStars = true;
            // 结算页多给一行「本关已掌握 x/20」，把「这一关过了」变成
            // 「这 20 个字里我记住了几个」——星星是结果，掌握度才是目标
            LitDataRepository repo = litRepo();
            details.add(getString(R.string.lit_level_summary,
                    LitLevelPlan.masteredInLevel(data, repo, levelIndex),
                    repo.charsOfLevel(levelIndex).size()));
            if (LitLevelPlan.unlocked(data, levelIndex + 1)) {
                details.add(getString(R.string.lit_level_unlock, levelIndex + 1));
            }
        }

        if (MODE_REVIEW.equals(mode) || MODE_CHAR.equals(mode)) {
            // 复习与单字练习不评星，只报「这轮答对几题 + 今天还有几张待复习」
            ProgressData data = ProgressStore.get(requireContext()).data();
            details.add(getString(R.string.lit_review_summary, data.dueCount()));
        }

        // 写入复盘记录（保留最近 50 条）
        if (persist) {
            writeRecord(questions.size());
        }
        showSummary(showStars ? stars : 0, details);
    }

    /**
     * 渲染结算卡。
     * <p>
     * 旧版只有一行「答对 10 / 10 题」加两个系统默认按钮，孩子看不出「我哪题错了」，
     * 家长也读不出这一轮到底怎么样。现在按结果分四层：
     * <ol>
     *     <li><b>徽章 + 标题</b>——按正确率三档（全对 / ≥60% / 更低），先给情绪反馈；</li>
     *     <li><b>分数</b>——大号答对数 + 小号「/ 总题数 · 正确率」，一眼看出量级；</li>
     *     <li><b>逐题点位</b>——每题一个圆点，对绿错红未答灰，错在第几题不用翻记录；</li>
     *     <li><b>星星 / 明细</b>——有评星才画三星，闯关掌握度等补充信息单独成行。</li>
     * </ol>
     */
    private void showSummary(int stars, List<String> details) {
        binding.areaQuiz.setVisibility(View.GONE);
        binding.areaSummary.setVisibility(View.VISIBLE);

        int total = questions.size();
        int rate = total == 0 ? 0 : Math.round(correctCount * 100f / total);
        boolean perfect = total > 0 && correctCount == total;

        if (perfect) {
            binding.tvSummaryBadge.setText("🏆");
            binding.tvSummaryBadge.setBackgroundResource(R.drawable.badge_amber);
            binding.tvSummaryTitle.setText(R.string.summary_title_perfect);
        } else if (rate >= 60) {
            binding.tvSummaryBadge.setText("🌟");
            binding.tvSummaryBadge.setBackgroundResource(R.drawable.badge_blue);
            binding.tvSummaryTitle.setText(R.string.summary_title_good);
        } else {
            binding.tvSummaryBadge.setText("💪");
            binding.tvSummaryBadge.setBackgroundResource(R.drawable.badge_green);
            binding.tvSummaryTitle.setText(R.string.summary_title_keep);
        }

        renderScore(total, rate);
        renderDots();
        renderStars(stars);
        renderDetails(details);
        playSummaryEnter();

        FocusUtil.requestFocusWhenReady(binding.btnAgain);
        TtsManager.get(requireContext()).speak(
                perfect ? getString(R.string.tts_summary_perfect)
                        : getString(R.string.tts_summary, correctCount, total),
                TtsManager.Preset.SENTENCE);
    }

    /**
     * 卡片入场：从 0.94 倍稍微放大到 1 倍。
     * <p>
     * 答题区是整页切换过来的，硬切会让「这一轮结束了」感觉很生硬；
     * 180ms 的小幅放大足够提示「有新内容」，又不会拖慢连点「再来一轮」的孩子。
     */
    private void playSummaryEnter() {
        View card = binding.summaryCard;
        card.setAlpha(0f);
        card.setScaleX(0.94f);
        card.setScaleY(0.94f);
        card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(180)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    /** 分数行：大号答对数 + 缩小变淡的「/ 总题数 · 正确率」。 */
    private void renderScore(int total, int rate) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(String.valueOf(correctCount));
        int restStart = sb.length();
        sb.append(getString(R.string.summary_score_rest, total, rate));
        int small = getResources().getDimensionPixelSize(R.dimen.text_size_title);
        int muted = ContextCompat.getColor(requireContext(), R.color.text_body_secondary);
        sb.setSpan(new AbsoluteSizeSpan(small), restStart, sb.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(muted), restStart, sb.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.NORMAL), restStart, sb.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvSummaryScore.setText(sb);
    }

    /** 逐题点位：一题一个圆点，答对绿、答错红、未作答灰。 */
    private void renderDots() {
        LinearLayout row = binding.summaryDots;
        row.removeAllViews();
        int size = getResources().getDimensionPixelSize(R.dimen.summary_dot_size);
        int gap = getResources().getDimensionPixelSize(R.dimen.summary_dot_gap);
        int count = questions.size();
        for (int i = 0; i < count; i++) {
            ProgressData.AnswerSnapshot snap =
                    i < answerLog.size() ? answerLog.get(i) : null;
            // selected 为空说明这题没作答（中途退出后走到结算的极端情况），画灰点
            boolean answered = snap != null && snap.selected != null;
            boolean correct = answered && snap.correct;
            View dot = new View(requireContext());
            dot.setBackgroundResource(!answered ? R.drawable.dot_missing
                    : correct ? R.drawable.dot_correct : R.drawable.dot_wrong);
            dot.setContentDescription(getString(!answered ? R.string.summary_dot_missing
                    : correct ? R.string.summary_dot_correct : R.string.summary_dot_wrong, i + 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
            if (i > 0) {
                lp.setMarginStart(gap);
            }
            row.addView(dot, lp);
        }
        row.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
    }

    /** 星星：三颗固定位置，亮金表示已获得，灰表示没拿到（0 颗时整行不显示）。 */
    private void renderStars(int stars) {
        LinearLayout row = binding.summaryStars;
        row.removeAllViews();
        if (stars <= 0) {
            row.setVisibility(View.GONE);
            return;
        }
        row.setVisibility(View.VISIBLE);
        row.setContentDescription(getString(R.string.summary_stars_desc, stars));
        int size = getResources().getDimensionPixelSize(R.dimen.summary_star_text);
        int gap = getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        for (int i = 1; i <= 3; i++) {
            TextView star = new TextView(requireContext());
            star.setText("★");
            star.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
            star.setTextColor(ContextCompat.getColor(requireContext(),
                    i <= stars ? R.color.summary_star_on : R.color.summary_star_off));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 1) {
                lp.setMarginStart(gap);
            }
            row.addView(star, lp);
        }
    }

    /** 补充明细（掌握度 / 解锁 / 待复习）：一行一条，没内容时整块不显示。 */
    private void renderDetails(List<String> details) {
        LinearLayout box = binding.summaryDetails;
        box.removeAllViews();
        if (details.isEmpty()) {
            box.setVisibility(View.GONE);
            return;
        }
        box.setVisibility(View.VISIBLE);
        int textSize = getResources().getDimensionPixelSize(R.dimen.text_size_body);
        int color = ContextCompat.getColor(requireContext(), R.color.text_body_secondary);
        for (String line : details) {
            TextView tv = new TextView(requireContext());
            tv.setText(line);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, textSize);
            tv.setTextColor(color);
            tv.setGravity(Gravity.CENTER);
            box.addView(tv, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    /** 写入一次练习复盘记录（保留最近 50 条）。 */
    private void writeRecord(int total) {
        ProgressData data = ProgressStore.get(requireContext()).data();
        ProgressData.PracticeRecord record = new ProgressData.PracticeRecord();
        record.seed = session.seed;
        record.time = System.currentTimeMillis();
        record.total = total;
        record.correct = correctCount;
        record.genTypes = focusGen == null ? "" : focusGen.id();
        record.mode = currentMode;
        // 只保留本次已作答的快照（多出的未作答项不写入）
        record.answers = new ArrayList<>();
        for (int i = 0; i < Math.min(total, answerLog.size()); i++) {
            record.answers.add(answerLog.get(i));
        }
        data.records.add(record);
        if (data.records.size() > 50) {
            data.records.remove(0);
        }
        ProgressStore.get(requireContext()).save();
    }

    /** 再来一轮：重新出题。 */
    private void restart() {
        correctCount = 0;
        answeredCount = 0;
        settled = false;
        index = -1;
        prepareQuestions(pageArgs.getString(ARG_MODE, MODE_PRACTICE), pageArgs);
        // 新一轮的题库、标题、空记录整体覆盖上一轮（SavedStateHandle 里也一起换掉）
        vm.begin(currentMode, binding.tvModeTitle.getText().toString(), questions);
        answerLog = vm.log();
        showNext();
    }

    /**
     * 播报题干：按 {@link Question} 的脚本契约拼段（S6-3 / 文档 12.4.1）。
     * <ul>
     *     <li><b>拼音发音题</b>（{@link Question#audioUnit} 非空）：问句合成 +
     *         字母发音播 {@code res/raw} 真人录音。TTS 读单字母 {@code b} 是英文 /biː/，
     *         和孩子课本上的呼读音「玻」不是一个音；</li>
     *     <li><b>C 档听音题</b>（{@code repeat}）：发音播两遍、中间停 600ms。
     *         问句只说「听一听，是哪个字母」，不含答案；不念问句孩子不知道要做什么；</li>
     *     <li><b>B 档两段题</b>（{@code askSpeech} 非空）：材料 + 问句，
     *         {@code contentFirst} 决定先后。旧实现只播材料，孩子听到「挖」却听不到
     *         「是第几声？」——题干等于没念完；</li>
     *     <li><b>A 档单段题</b>：{@code speech} 本身就是完整一句，只播一段。</li>
     * </ul>
     * 音色交给 {@link TtsManager} 按段判定：英文段用英文音色且失败静音
     * （TV 盒子没英文语音包，本地 TTS 会把 cat 读成「卡特」），中文段允许本地降级。
     */
    private void speakQuestion(Question q) {
        TtsManager tts = TtsManager.get(requireContext());
        TtsManager.Preset preset = subject == Subject.ENGLISH
                ? TtsManager.Preset.CHAR : TtsManager.Preset.TITLE;
        Runnable onDone = () -> {
            // 英语段没合成出来（离线 / 失败被静音）：给一行灰字说明，别让孩子干瞪眼
            if (subject == Subject.ENGLISH && tts.lastScriptSilent()) {
                onEnglishSilent(q.genType);
            }
        };

        String ask = q.askSpeech == null ? "" : q.askSpeech.trim();
        // 拼音字母发音走本地真人录音（b.mp3 → 玻）：中文 TTS 会把单字母念成英文 /biː/。
        // 问句仍要合成——它是给孩子解释「这道题要做什么」，不念就等于题干没读。
        int rawId = resolveAudioUnit(q);
        boolean hasRaw = rawId != 0;
        if (hasRaw || q.repeat) {
            List<SpeechSegment> segs = new ArrayList<>(3);
            // 顺序与纯文本路径同一语义：contentFirst=true 先播材料、false 先播问句。
            // （这里曾经写反过：混合路径把 true 当成「问句先」，与字段注释和
            //  speakScript 路径相反。两个现有题型刚好按反语义写的，所以听感没错，
            //  但任何人按注释改就会立刻反过来——现在两条路径统一，改哪边都安全。）
            if (!ask.isEmpty() && !q.contentFirst) {
                segs.add(SpeechSegment.text(ask));
            }
            // 发音段：本地音频优先；资源缺失时回落 TTS 读呼读音汉字，宁可机器音也不能没声音
            int times = q.repeat ? 2 : 1;
            for (int i = 0; i < times; i++) {
                segs.add(hasRaw ? SpeechSegment.raw(rawId)
                        : SpeechSegment.text(q.speech));
            }
            if (!ask.isEmpty() && q.contentFirst) {
                segs.add(SpeechSegment.text(ask));
            }
            // 听音题两遍之间留 600ms，孩子才分得清是「又念了一遍」而不是连读
            tts.speakMixed(segs, q.repeat ? 600 : 0, preset, this, onDone);
            return;
        }

        List<String> parts = new ArrayList<>(2);
        if (ask.isEmpty()) {
            parts.add(q.speech);
        } else if (q.contentFirst) {
            parts.add(q.speech);
            parts.add(ask);
        } else {
            parts.add(ask);
            parts.add(q.speech);
        }
        tts.speakScript(parts, preset, this, onDone);
    }

    /**
     * 解析题干发音的本地音频资源。
     * <p>
     * 只有拼音学科、且生成器标了 {@link Question#audioUnit} 时才走本地录音；
     * {@code ü} 在 Android 资源名里非法，映射规则复用
     * {@link PinyinRepository#audioKeyOf(String)}（ü → v）。
     *
     * @return {@code R.raw.xxx}；0 表示没有本地音频（回落到 TTS）
     */
    private int resolveAudioUnit(Question q) {
        if (subject != Subject.PINYIN || q.audioUnit == null || q.audioUnit.isEmpty()) {
            return 0;
        }
        String key = PinyinRepository.audioKeyOf(q.audioUnit);
        if (key.isEmpty()) {
            return 0;
        }
        int id = getResources().getIdentifier(key, "raw", requireContext().getPackageName());
        if (id == 0) {
            Log.w("PracticeFragment", "缺少拼音发音资源: " + key);
        }
        return id;
    }

    /**
     * 英文发音播不出来（离线 / 合成失败）。
     * <p>
     * 不降级本地 TTS，但也不能让孩子干瞪眼：在反馈区给一行灰字，
     * 说明「听不到发音」，同时不挡答题——听力题靠蒙也比卡死强。
     */
    private void onEnglishSilent(String genType) {
        if (binding == null || locked) {
            return;
        }
        binding.tvFeedback.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.text_body_secondary));
        binding.tvFeedback.setText(getString("en_listen".equals(genType)
                ? R.string.english_tts_offline_quiz
                : R.string.english_tts_offline));
    }

    @Override
    public void onPause() {
        super.onPause();
        persistState();
        // 退到后台立即停播；令牌结算不触发 onDone，回来后由 restoreSession 重新朗读
        PageVoice.stop(this);
    }

    /**
     * 把当前进度写进 SavedStateHandle。
     * <p>
     * 只在 {@code onPause} 写：进程被回收前系统一定会先走 onPause，
     * 逐题写一遍没必要（题目本身在 begin 时已落盘，answerLog 是同一个列表实例，
     * 答题过程中的 add 已经写在里面了）。
     */
    private void persistState() {
        if (vm == null || !vm.started()) {
            return;
        }
        vm.index(index);
        vm.correct(correctCount);
        vm.answered(answeredCount);
        vm.settled(settled);
        vm.seed(session == null ? 0L : session.seed);
        vm.focusId(focusGen == null ? "" : focusGen.id());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        handler.removeCallbacksAndMessages(null); // 含 advanceGuard，切页时一并撤销
        // 装配还没完成就退出：把「正在准备」遮罩收掉，别留在下一张页面上
        StateOverlay.hide(requireActivity());
        PageVoice.stop(this);
        // 中途退出（没走到结算页）：已答的题仍写一条复盘记录。
        // 否则专项训练和每日练习的「做了几题、对几题」在家长报告里凭空消失。
        //
        // 但「视图被销毁」不等于「这轮结束了」。A1 之后会话可以恢复，下面三种情况
        // 都会重新走 onViewCreated 接着答，此时记账就会和最后的结算记录重复：
        //   1. 配置变更（夜间模式切换）；
        //   2. 开发者选项「不保留活动」——activity 在后台被销毁；
        //   3. 系统在其他情形下重建 activity。
        // 只在这轮真的走掉时记账：fragment 被移除（返回上一页）或 activity 正在结束。
        boolean configChange = getActivity() != null && getActivity().isChangingConfigurations();
        boolean leavingForGood = isRemoving() || (getActivity() != null && getActivity().isFinishing());
        if (!settled && answeredCount > 0 && !configChange && leavingForGood) {
            writeRecord(answeredCount);
        }
        binding = null;
    }
}
