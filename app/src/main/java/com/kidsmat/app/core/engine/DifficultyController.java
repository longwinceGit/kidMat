package com.kidsmat.app.core.engine;

/**
 * 动态难度控制器。
 * <p>
 * 每个题型独立维护 L1~L5 难度等级，基于滑动正确率自适应升降级：
 * <ul>
 *     <li>最近 {@link #WINDOW} 题正确率 ≥ 80% 升一级；</li>
 *     <li>最近 {@link #WINDOW} 题正确率 ≤ 50% 降一级（不低于 L1）；</li>
 *     <li>窗口未满时维持当前难度。</li>
 * </ul>
 * 状态由 {@code ProgressStore} 持久化，App 重启后延续。
 */
public class DifficultyController {

    public static final int MIN_LEVEL = 1;
    public static final int MAX_LEVEL = 5;
    /** 自适应统计窗口长度。 */
    public static final int WINDOW = 6;
    /** 升级正确率阈值。 */
    private static final double UP_THRESHOLD = 0.8;
    /**
     * 降级正确率阈值。
     * <p>
     * 幼小衔接（5~6 岁）孩子抗挫能力弱，一次走神或手滑就可能连错两题；
     * 若沿用 60% 降级，孩子容易被反复打回低难度、失去挑战意愿。
     * 因此改为窗口内错到 3 题（正确率 ≤50%）才降一级。
     */
    private static final double DOWN_THRESHOLD = 0.5;

    /** 单个题型的难度状态：当前等级 + 滑动窗口内的对错序列。 */
    public static final class State {
        public int level = MIN_LEVEL;
        /** 滑动窗口内的答题结果，true 为答对；最长保留 WINDOW 条。 */
        public boolean[] recent = new boolean[0];

        public void record(boolean correct) {
            boolean[] next;
            if (recent.length >= WINDOW) {
                // 窗口已满：整体前移一位，末尾放入新结果
                next = new boolean[WINDOW];
                System.arraycopy(recent, 1, next, 0, WINDOW - 1);
                next[WINDOW - 1] = correct;
            } else {
                next = new boolean[recent.length + 1];
                System.arraycopy(recent, 0, next, 0, recent.length);
                next[recent.length] = correct;
            }
            recent = next;
        }

        /** 根据窗口正确率调整等级，返回调整后的等级。 */
        public int adjust() {
            if (recent.length < WINDOW) {
                return level;
            }
            int correct = 0;
            for (boolean b : recent) {
                if (b) {
                    correct++;
                }
            }
            double rate = correct * 1.0 / WINDOW;
            if (rate >= UP_THRESHOLD && level < MAX_LEVEL) {
                level++;
                recent = new boolean[0];
            } else if (rate <= DOWN_THRESHOLD && level > MIN_LEVEL) {
                level--;
                recent = new boolean[0];
            }
            return level;
        }

        public boolean[] getRecent() {
            return recent;
        }

        public void setRecent(boolean[] recent) {
            this.recent = recent == null ? new boolean[0] : recent;
        }
    }

    /** 题型 id → 难度状态。 */
    private final java.util.Map<String, State> states = new java.util.HashMap<>();

    /** 取某题型当前难度（无记录则返回默认 L1 并登记）。 */
    public int levelFor(String genType) {
        return states.computeIfAbsent(genType, k -> new State()).level;
    }

    /** 记录一次答题并返回可能调整后的难度。 */
    public int recordResult(String genType, boolean correct) {
        State state = states.computeIfAbsent(genType, k -> new State());
        state.record(correct);
        return state.adjust();
    }

    public State stateOf(String genType) {
        return states.computeIfAbsent(genType, k -> new State());
    }

    public void restore(String genType, State state) {
        states.put(genType, state);
    }

    public java.util.Set<String> trackedTypes() {
        return states.keySet();
    }

    /** 清空内存中的全部难度状态（家长中心「清空全部数据」用）。 */
    public void reset() {
        states.clear();
    }
}
