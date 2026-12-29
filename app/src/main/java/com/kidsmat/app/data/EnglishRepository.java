package com.kidsmat.app.data;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 英语域数据仓库。
 * <p>
 * 数据文件（assets）：
 * <ul>
 *     <li>english_letters.json — 26 个字母（字母名 + 字母音 + 例词）；</li>
 *     <li>english_words.json — 80 个主题词（8 类 × 10 个，含 IPA 与 CVC 词族）；</li>
 *     <li>english_families.json — 20 组 CVC 词族（约 86 词，自然拼读用）；</li>
 *     <li>english_sentences.json — 20 条句型模板。</li>
 * </ul>
 *
 * <h3>字母名与字母音必须分开</h3>
 * 中国孩子最容易混淆的一点：{@code A} 叫 /eɪ/，但在 {@code apple} 里读 /æ/。
 * 数据里 {@link Letter#nameIpa} 与 {@link Letter#soundIpa} 是两个字段，
 * UI 也要分成两行两个喇叭，不能合并。
 */
public final class EnglishRepository {

    // ------------------------------------------------------------------
    // 数据模型
    // ------------------------------------------------------------------

    /** 一个英文字母。 */
    public static final class Letter {
        public final String upper;
        public final String lower;
        /** 字母名近似拼读（ei / bi / si），仅供展示与检索。 */
        public final String name;
        public final String nameIpa;
        /** 字母音（在单词里的常见读音）。 */
        public final String sound;
        public final String soundIpa;
        /** 例词。 */
        public final String word;
        public final String emoji;
        public final int level;

        Letter(String upper, String lower, String name, String nameIpa, String sound,
               String soundIpa, String word, String emoji, int level) {
            this.upper = upper;
            this.lower = lower;
            this.name = name;
            this.nameIpa = nameIpa;
            this.sound = sound;
            this.soundIpa = soundIpa;
            this.word = word;
            this.emoji = emoji;
            this.level = level;
        }
    }

    /** 一个主题单词。 */
    public static final class Word {
        public final String word;
        public final String ipa;
        public final String zh;
        public final String emoji;
        /** 主题键，见 {@link #themes()}。 */
        public final String theme;
        /** CVC 词族（-at / -ig），非 CVC 词为 null。 */
        public final String family;
        public final int level;

        Word(String word, String ipa, String zh, String emoji, String theme,
             String family, int level) {
            this.word = word;
            this.ipa = ipa;
            this.zh = zh;
            this.emoji = emoji;
            this.theme = theme;
            this.family = family;
            this.level = level;
        }

        public boolean isCvc() {
            return family != null;
        }
    }

    /**
     * CVC 词族（如 -at：cat / bat / hat / mat / rat）。
     * <p>
     * 与主题词是两个维度：主题词按生活场景组织（动物、水果），
     * 词族按拼读规律组织（同韵尾），自然拼读题从词族里抽。
     */
    public static final class Family {
        /** 词族名，如 "-at"。 */
        public final String family;
        /** 中间的元音，如 "a"，用于拼读拆解 c-a-t。 */
        public final String vowel;
        /** 族内单词。 */
        public final List<String> words = new ArrayList<>();
        /** 族内单词的中文释义，与 {@link #words} 一一对应。 */
        public final List<String> zh = new ArrayList<>();

        Family(String family, String vowel) {
            this.family = family;
            this.vowel = vowel;
        }

        /** 首字母（声母位），如 cat → "c"。 */
        public String onset(int index) {
            String w = words.get(index);
            return w.substring(0, 1);
        }

        /** 韵尾，如 cat → "at"。 */
        public String rime() {
            return family.substring(1);
        }
    }

    /** 句型模板，{@code pattern} 里的 {@code {0}} 用 {@link #answer} 替换。 */
    public static final class Sentence {
        public final String pattern;
        public final String answer;
        public final String theme;
        public final int level;

        Sentence(String pattern, String answer, String theme, int level) {
            this.pattern = pattern;
            this.answer = answer;
            this.theme = theme;
            this.level = level;
        }

        /** 填好答案的完整句子。 */
        public String filled() {
            return pattern.replace("{0}", answer);
        }

        /** 挖空后的句子（答案位置留 ___）。 */
        public String blank() {
            return pattern.replace("{0}", "___");
        }
    }

    // ------------------------------------------------------------------
    // 单例与数据
    // ------------------------------------------------------------------

    /**
     * 形近小写字母组（同组两两易混）。
     * <p>
     * 组内成员两两为「最小对立对」：{@code b/d/p/q} 只差方向、
     * {@code m/n/w} 只差笔画数、{@code i/j/l} 只差点和长度。
     * 这类干扰项才逼孩子真的看字形，随机字母做不到。
     */
    private static final String[] SHAPE_LOWER = {
            "b,d,p,q", "m,n,w", "u,v,y", "i,j,l", "c,e,o", "f,t",
            "g,q,y", "a,e,o", "h,n,r", "s,z", "k,x", "r,n"
    };

    /** 形近大写字母组。 */
    private static final String[] SHAPE_UPPER = {
            "B,D,P,Q,R", "M,N,W", "E,F", "C,G,O,Q", "I,J,L,T",
            "U,V,Y", "K,X", "A,V", "H,N", "S,Z"
    };

    /** 主题键 → 中文名（英文小屋的主题 tab 用）。 */
    private static final Map<String, String> THEME_NAMES = new LinkedHashMap<>();

    static {
        THEME_NAMES.put("animal", "动物");
        THEME_NAMES.put("fruit", "水果");
        THEME_NAMES.put("color", "颜色");
        THEME_NAMES.put("number", "数字");
        THEME_NAMES.put("body", "身体");
        THEME_NAMES.put("family", "家人");
        THEME_NAMES.put("vehicle", "交通");
        THEME_NAMES.put("weather", "天气");
    }

    private static volatile EnglishRepository instance;

    private final List<Letter> letters = new ArrayList<>();
    private final List<Word> words = new ArrayList<>();
    private final List<Sentence> sentences = new ArrayList<>();
    private final List<Family> families = new ArrayList<>();
    private final Map<String, Letter> letterIndex = new LinkedHashMap<>();
    private final Map<String, Word> wordIndex = new LinkedHashMap<>();
    private final List<String> themes = new ArrayList<>();

    private EnglishRepository(Context context) {
        try {
            loadLetters(AssetJson.read(context, "english_letters.json"));
            loadWords(AssetJson.read(context, "english_words.json"));
            loadSentences(AssetJson.read(context, "english_sentences.json"));
            loadFamilies(AssetJson.read(context, "english_families.json"));
        } catch (Exception e) {
            throw new IllegalStateException("英语元数据加载失败", e);
        }
    }

    public static EnglishRepository get(Context context) {
        if (instance == null) {
            synchronized (EnglishRepository.class) {
                if (instance == null) {
                    instance = new EnglishRepository(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    public List<Letter> letters() {
        return Collections.unmodifiableList(letters);
    }

    /** 按大写字母查（A~Z），无则 null。 */
    public Letter letter(String upper) {
        return upper == null ? null : letterIndex.get(upper.toUpperCase());
    }

    public List<Word> words() {
        return Collections.unmodifiableList(words);
    }

    public Word word(String w) {
        return w == null ? null : wordIndex.get(w.toLowerCase());
    }

    /** 主题键列表，按数据文件出现顺序。 */
    public List<String> themes() {
        return Collections.unmodifiableList(themes);
    }

    /** 某个主题的中文名（用于主题列表 tab）。 */
    public String themeName(String theme) {
        String name = THEME_NAMES.get(theme);
        return name == null ? theme : name;
    }

    /** 难度上限内的字母（{@code level <= maxLevel}）；L1 只有 13 个高频字母。 */
    public List<Letter> lettersOfLevel(int maxLevel) {
        List<Letter> list = new ArrayList<>();
        for (Letter l : letters) {
            if (l.level <= maxLevel) {
                list.add(l);
            }
        }
        return list;
    }

    /** 难度上限内的单词。 */
    public List<Word> wordsOfLevel(int maxLevel) {
        List<Word> list = new ArrayList<>();
        for (Word w : words) {
            if (w.level <= maxLevel) {
                list.add(w);
            }
        }
        return list;
    }

    /**
     * 与给定字母形近的字母（大小写自动跟随输入）。
     * <p>
     * 大小写配对题的干扰项必须从这里取：{@code b/d/p/q} 只差方向，
     * 孩子必须真的辨认字形才能答对；若用随机字母当干扰项，
     * 靠「形状差很远」就能排除，题目等于送分。
     *
     * @param glyph 单个字母（大写走大写表，小写走小写表）
     * @return 同组其他字母，不含自身；无同组返回空列表
     */
    public List<String> confusable(String glyph) {
        List<String> out = new ArrayList<>();
        if (glyph == null || glyph.isEmpty()) {
            return out;
        }
        boolean upper = Character.isUpperCase(glyph.charAt(0));
        String[] groups = upper ? SHAPE_UPPER : SHAPE_LOWER;
        for (String group : groups) {
            String[] members = group.split(",");
            boolean hit = false;
            for (String m : members) {
                if (m.equals(glyph)) {
                    hit = true;
                    break;
                }
            }
            if (!hit) {
                continue;
            }
            for (String m : members) {
                if (!m.equals(glyph) && !out.contains(m)) {
                    out.add(m);
                }
            }
        }
        return out;
    }

    /**
     * 字母音相同或相近、可作为 {@code en_sound} 干扰项的字母。
     * <p>
     * 同音（{@code c/k} 都读 /k/）不能同时出现在选项里 —— 那会出现两个正确答案，
     * 所以这里只取「音不同但同族易混」的，具体过滤在生成器内做。
     */
    public List<Letter> lettersBySoundFamily(Letter target) {
        List<Letter> list = new ArrayList<>();
        for (Letter l : letters) {
            if (l != target && !l.soundIpa.equals(target.soundIpa)) {
                list.add(l);
            }
        }
        return list;
    }

    public List<Word> wordsOfTheme(String theme) {
        List<Word> list = new ArrayList<>();
        for (Word w : words) {
            if (w.theme.equals(theme)) {
                list.add(w);
            }
        }
        return list;
    }

    public List<Word> wordsOfFamily(String family) {
        List<Word> list = new ArrayList<>();
        for (Word w : words) {
            if (family.equals(w.family)) {
                list.add(w);
            }
        }
        return list;
    }

    public List<Sentence> sentences() {
        return Collections.unmodifiableList(sentences);
    }

    /** 全部 CVC 词族（20 组）。 */
    public List<Family> families() {
        return Collections.unmodifiableList(families);
    }

    /** 按词族名查（"-at"），无则 null。 */
    public Family family(String name) {
        for (Family f : families) {
            if (f.family.equals(name)) {
                return f;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // JSON 解析
    // ------------------------------------------------------------------

    private void loadLetters(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Letter l = new Letter(
                    o.getString("upper"),
                    o.optString("lower", o.getString("upper").toLowerCase()),
                    o.optString("name", ""),
                    o.optString("nameIpa", ""),
                    o.optString("sound", ""),
                    o.optString("soundIpa", ""),
                    o.optString("word", ""),
                    o.optString("emoji", ""),
                    o.optInt("level", 1));
            letters.add(l);
            letterIndex.put(l.upper, l);
        }
    }

    private void loadWords(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String family = o.isNull("family") ? null : o.optString("family", null);
            if (family != null && family.isEmpty()) {
                family = null;
            }
            Word w = new Word(
                    o.getString("word"),
                    o.optString("ipa", ""),
                    o.optString("zh", ""),
                    o.optString("emoji", ""),
                    o.optString("theme", "animal"),
                    family,
                    o.optInt("level", 3));
            words.add(w);
            wordIndex.put(w.word.toLowerCase(), w);
            if (!themes.contains(w.theme)) {
                themes.add(w.theme);
            }
        }
    }

    private void loadSentences(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            sentences.add(new Sentence(
                    o.getString("pattern"),
                    o.getString("answer"),
                    o.optString("theme", ""),
                    o.optInt("level", 5)));
        }
    }

    private void loadFamilies(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Family f = new Family(o.getString("family"), o.optString("vowel", ""));
            JSONArray ws = o.optJSONArray("words");
            if (ws != null) {
                for (int j = 0; j < ws.length(); j++) {
                    JSONObject w = ws.getJSONObject(j);
                    f.words.add(w.getString("word"));
                    f.zh.add(w.optString("zh", ""));
                }
            }
            families.add(f);
        }
    }
}
