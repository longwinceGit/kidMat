package com.kidsmat.app.model;

/**
 * 学习进度存储的聚合根（Gson 序列化进 SharedPreferences）。
 * <p>
 * 覆盖：闯关星数、题型答题统计、已存字卡、薄弱点权重。
 * 难度滑窗状态由 DifficultyController.State 承载，一并序列化。
 */
public class ProgressData {

    /**
     * 当前存储结构版本。
     * <p>
     * v1（无字段）：早期版本，字段与 v2 兼容，但没有版本号、记录数可能超过上限；
     * v2：写入 {@link #schemaVersion}，并在迁移时截断超量记录、归一非法难度值。
     * <p>
     * 以后每次改动字段语义（不是新增字段）都必须 +1，并在
     * {@code ProgressMigrator} 里补一段 from → from+1 的迁移。
     */
    public static final int SCHEMA_VERSION = 2;

    /**
     * 存储结构版本；历史数据反序列化后为 {@link #SCHEMA_VERSION}（Gson 会执行字段初始化）。
     * <p>
     * 「旧数据有没有版本号」这件事由 {@code ProgressMigrator#versionOf} 读原始 JSON 判断，
     * 不能靠这个字段自己——缺失字段时它已经是当前版本了。
     */
    public int schemaVersion = SCHEMA_VERSION;

    /** 关卡星数：levelId → 星数（1~3）。 */
    public java.util.Map<String, Integer> levelStars = new java.util.HashMap<>();

    /** 题型累计统计：genType → [总题数, 答对数]。 */
    public java.util.Map<String, int[]> typeStats = new java.util.HashMap<>();

    /** 难度滑窗状态：genType → JSON 化的 recent 数组与 level。 */
    public java.util.Map<String, LevelState> difficultyStates = new java.util.HashMap<>();

    /** 我的字卡（收藏的汉字）。 */
    public java.util.List<String> savedChars = new java.util.ArrayList<>();

    /** 每次练习的会话记录（seed + 题目数），供家长复盘，最多保留 50 条。 */
    public java.util.List<PracticeRecord> records = new java.util.ArrayList<>();

    /**
     * 汉字掌握状态：字 → 状态。
     * <p>
     * 只记录接触过的字（通常 < 300 条），未出现的字视为"未学"，
     * 因此不需要给 1000 个汉字预建条目。
     */
    public java.util.Map<String, CharMastery> charMastery = new java.util.HashMap<>();

    /** 间隔重复的天数阶梯：连续答对第 1/2/3/4/5 次后的复习间隔。 */
    private static final int[] SRS_INTERVALS = {1, 2, 4, 7, 15};

    /** 已掌握的字再复习的间隔（天）。 */
    private static final int SRS_MASTERED_DAYS = 30;

    /** 连续答对多少次算掌握。 */
    public static final int MASTER_STREAK = 3;

    /** TTS access_token 缓存。 */
    public String ttsToken;
    /** token 过期时间戳（毫秒）。 */
    public long ttsTokenExpire;

    /** 家长设置：语音播报总开关。默认开启；老数据缺字段时 Gson 会保留此初值。 */
    public boolean voiceEnabled = true;
    /** 家长设置：语速档位，0=慢、1=标准、2=快；默认标准。老数据缺字段时保留此初值。 */
    public int voiceRate = 1;

    /** 难度状态持久化结构。 */
    public static final class LevelState {
        public int level = 1;
        public boolean[] recent = new boolean[0];
    }

    /** 一次练习会话的复盘记录。 */
    public static final class PracticeRecord {
        public long seed;
        public long time;
        public int total;
        public int correct;
        public String genTypes;
        /** 练习模式：practice / level / scene / focus（旧记录可能为空）。 */
        public String mode;
        /** 逐题作答快照，精确还原当时题目与孩子的选择；旧记录可能为空。 */
        public java.util.List<AnswerSnapshot> answers = new java.util.ArrayList<>();
    }

    /** 单题作答快照：复盘用，不依赖难度状态重算。 */
    public static final class AnswerSnapshot implements java.io.Serializable {

        private static final long serialVersionUID = 1L;

        /** 题型 id。 */
        public String genType;
        /** 当时的难度等级。 */
        public int level;
        /** 题干原文。 */
        public String title;
        /** 选项列表。 */
        public java.util.List<String> options = new java.util.ArrayList<>();
        /** 正确答案。 */
        public String answer;
        /** 孩子选择的答案（未作答为 null）。 */
        public String selected;
        /** 是否正确。 */
        public boolean correct;
        /** 答错提示语。 */
        public String hint;
    }

    /**
     * 单个汉字的掌握状态与复习计划。
     * <p>
     * 用「天序号」而不是 Date/LocalDate：minSdk 21 不支持 java.time，
     * 而复习调度只需要日期粒度，天序号跨时区的误差对结果无影响。
     */
    public static final class CharMastery {
        /** 出现次数。 */
        public int seen;
        /** 连续答对次数，答错清零。 */
        public int streak;
        /** 累计答错次数。 */
        public int wrong;
        /** 下次复习的天序号（见 {@link #dayIndex(long)}）。 */
        public long dueDay;
        /** 是否已掌握（连续答对 {@link #MASTER_STREAK} 次）。 */
        public boolean mastered;

        /** 该字的历史正确率，未出现过返回 -1。 */
        public double accuracy() {
            return seen == 0 ? -1 : (seen - wrong) * 1.0 / seen;
        }
    }

    /** 时间戳对应的天序号（UTC 天，用于间隔重复）。 */
    public static long dayIndex(long millis) {
        return millis / 86400000L;
    }

    /**
     * 记录一次汉字作答，按间隔重复规则更新掌握状态。
     * <p>
     * 「写时整体替换」：状态对象不在原对象上改，而是复制一份新的再放回 map，
     * 这样后台线程序列化旧快照时读到的一定是自洽的旧状态。
     *
     * @param zi      汉字
     * @param correct 本次是否答对
     * @return 更新后的状态（新字会创建条目）
     */
    public CharMastery recordChar(String zi, boolean correct) {
        return recordChar(zi, correct, dayIndex(System.currentTimeMillis()));
    }

    /** 指定「今天」的版本，便于测试与历史回放。 */
    public CharMastery recordChar(String zi, boolean correct, long today) {
        CharMastery old = charMastery.get(zi);
        CharMastery s = new CharMastery();
        if (old != null) {
            s.seen = old.seen;
            s.streak = old.streak;
            s.wrong = old.wrong;
            s.dueDay = old.dueDay;
            s.mastered = old.mastered;
        }
        s.seen++;
        if (correct) {
            s.streak++;
            if (s.streak >= MASTER_STREAK) {
                s.mastered = true;
            }
            int step = Math.min(s.streak, SRS_INTERVALS.length) - 1;
            int days = SRS_INTERVALS[Math.max(0, step)];
            if (s.mastered && s.streak >= SRS_INTERVALS.length) {
                days = SRS_MASTERED_DAYS;
            }
            s.dueDay = today + days;
        } else {
            s.streak = 0;
            s.wrong++;
            s.mastered = false;
            s.dueDay = today; // 答错的字当天重新排队
        }
        charMastery.put(zi, s);
        return s;
    }

    /** 某字今天是否该复习（没学过返回 false）。 */
    public boolean isDue(String zi, long today) {
        CharMastery s = charMastery.get(zi);
        return s != null && s.dueDay <= today;
    }

    /** 已掌握的字数（首页进度与家长报告用）。 */
    public int masteredCount() {
        int n = 0;
        for (CharMastery s : charMastery.values()) {
            if (s.mastered) {
                n++;
            }
        }
        return n;
    }

    /** 今天到期需要复习的字数（首页今日任务条用）。 */
    public int dueCount() {
        long today = dayIndex(System.currentTimeMillis());
        int n = 0;
        for (CharMastery s : charMastery.values()) {
            if (s.dueDay <= today) {
                n++;
            }
        }
        return n;
    }

    /** 累计某题型一次答题。 */
    public void addStat(String genType, boolean correct) {
        int[] stat = typeStats.computeIfAbsent(genType, k -> new int[2]);
        stat[0]++;
        if (correct) {
            stat[1]++;
        }
    }

    /** 某题型正确率（无记录返回 -1）。 */
    public double accuracyOf(String genType) {
        int[] stat = typeStats.get(genType);
        if (stat == null || stat[0] == 0) {
            return -1;
        }
        return stat[1] * 1.0 / stat[0];
    }

    /**
     * 轻量深拷贝：容器层复制、元素引用共享。
     * <p>
     * 用于持久化快照——调用线程先拷出稳定快照，后台线程再慢慢序列化，
     * 序列化期间主线程可继续修改原对象。元素对象（int[]/LevelState/记录）
     * 按「写时整体替换、不原地改」的约定共享引用即安全。
     */
    public ProgressData deepCopy() {
        ProgressData c = new ProgressData();
        c.schemaVersion = schemaVersion;
        c.levelStars.putAll(levelStars);
        c.typeStats.putAll(typeStats);
        c.difficultyStates.putAll(difficultyStates);
        c.savedChars.addAll(savedChars);
        c.records.addAll(records);
        c.charMastery.putAll(charMastery);
        c.ttsToken = ttsToken;
        c.ttsTokenExpire = ttsTokenExpire;
        c.voiceEnabled = voiceEnabled;
        c.voiceRate = voiceRate;
        return c;
    }
}
