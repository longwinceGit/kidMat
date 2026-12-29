package com.kidsmat.app.ui.practice;

import androidx.lifecycle.SavedStateHandle;
import androidx.lifecycle.ViewModel;

import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.model.Question;

import java.util.ArrayList;
import java.util.List;

/**
 * 一轮练习的会话状态容器。
 * <p>
 * 存在的唯一理由：{@code PracticeFragment} 的题目、下标、已答记录都只是实例字段，
 * 进程被系统回收（电视盒子上很常见）后回来会从第 1 题重来，星星和复盘一起丢。
 * 把状态放进 {@link SavedStateHandle}，由系统在 {@code onSaveInstanceState} 时落盘。
 * <p>
 * 为什么直接存题目对象而不是种子：出题用的是「答题过程中会变的自适应难度」，
 * 同样的 seed 重放必然得到不同的题；识字复习还依赖当天日期。
 * 10 道题序列化后约 4 KB，远低于 Bundle 的 500 KB 上限，直接存原文最可靠。
 * <p>
 * 这里以 SavedStateHandle 为唯一真源，不做「字段 + 手工同步」的双份状态 ——
 * 双份状态在恢复路径上最容易出现「一半新一半旧」。
 */
public final class PracticeSessionViewModel extends ViewModel {

    private static final String K_STARTED = "started";
    private static final String K_MODE = "mode";
    private static final String K_TITLE = "title";
    private static final String K_QUESTIONS = "questions";
    private static final String K_INDEX = "index";
    private static final String K_CORRECT = "correct";
    private static final String K_ANSWERED = "answered";
    private static final String K_SETTLED = "settled";
    private static final String K_LOG = "answerLog";
    private static final String K_SEED = "seed";
    private static final String K_FOCUS = "focusId";

    private final SavedStateHandle state;

    public PracticeSessionViewModel(SavedStateHandle state) {
        this.state = state;
    }

    /** 是否有未结束的会话（进程回收后重建时用它分流）。 */
    public boolean started() {
        return Boolean.TRUE.equals(state.get(K_STARTED));
    }

    /** 开启一轮新会话：题目与模式一次性写入，旧的下标/记录一并清空。 */
    public void begin(String mode, String title, List<Question> questions) {
        state.set(K_STARTED, true);
        state.set(K_MODE, mode);
        state.set(K_TITLE, title);
        state.set(K_QUESTIONS, new ArrayList<>(questions));
        state.set(K_INDEX, -1);
        state.set(K_CORRECT, 0);
        state.set(K_ANSWERED, 0);
        state.set(K_SETTLED, false);
        state.set(K_LOG, new ArrayList<ProgressData.AnswerSnapshot>());
    }

    public String mode() {
        String v = state.get(K_MODE);
        return v == null ? PracticeFragment.MODE_PRACTICE : v;
    }

    /** 模式标题（「第 3 关」「图形与时间」等），恢复时原样写回标题栏。 */
    public String title() {
        String v = state.get(K_TITLE);
        return v == null ? "" : v;
    }

    @SuppressWarnings("unchecked")
    public List<Question> questions() {
        Object v = state.get(K_QUESTIONS);
        return v instanceof List ? (List<Question>) v : new ArrayList<>();
    }

    public int index() {
        Integer v = state.get(K_INDEX);
        return v == null ? -1 : v;
    }

    public void index(int value) {
        state.set(K_INDEX, value);
    }

    public int correct() {
        Integer v = state.get(K_CORRECT);
        return v == null ? 0 : v;
    }

    public void correct(int value) {
        state.set(K_CORRECT, value);
    }

    public int answered() {
        Integer v = state.get(K_ANSWERED);
        return v == null ? 0 : v;
    }

    public void answered(int value) {
        state.set(K_ANSWERED, value);
    }

    public boolean settled() {
        return Boolean.TRUE.equals(state.get(K_SETTLED));
    }

    public void settled(boolean value) {
        state.set(K_SETTLED, value);
    }

    /**
     * 本轮会话的随机种子。
     * <p>
     * 恢复时只用来重建 {@code Session} 让复盘记录能带上 seed（题目已经序列化存下来了，
     * 不依赖重放生成）。旧数据没有该字段时按 0 处理。
     */
    public long seed() {
        Long v = state.get(K_SEED);
        return v == null ? 0L : v;
    }

    public void seed(long value) {
        state.set(K_SEED, value);
    }

    /** 定向题型 id（专项训练用）；普通练习为空串。 */
    public String focusId() {
        String v = state.get(K_FOCUS);
        return v == null ? "" : v;
    }

    public void focusId(String value) {
        state.set(K_FOCUS, value == null ? "" : value);
    }

    /**
     * 逐题快照列表。
     * <p>
     * 返回的是 SavedStateHandle 里那个实例，调用方可以直接 {@code add} ——
     * 落盘时整表序列化，不需要每次增删都 set 一遍。
     */
    @SuppressWarnings("unchecked")
    public ArrayList<ProgressData.AnswerSnapshot> log() {
        Object v = state.get(K_LOG);
        if (v instanceof ArrayList) {
            return (ArrayList<ProgressData.AnswerSnapshot>) v;
        }
        ArrayList<ProgressData.AnswerSnapshot> list = new ArrayList<>();
        state.set(K_LOG, list);
        return list;
    }
}
