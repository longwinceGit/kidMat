package com.kidsmat.app.data;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 识字域数据仓库：读取 assets 中的识字元数据（从 literacy.html 迁移）。
 * <p>
 * 数据文件：
 * <ul>
 *     <li>lit_bank.json — 千字库 [no, zi, pinyin]</li>
 *     <li>lit_themes.json — 主题导图（主题 → 分支 → 字 + 谜语）</li>
 *     <li>lit_families.json — 字根家族（12 组形近/音近字）</li>
 *     <li>lit_radicals.json — 偏旁小树林（6 组偏旁）</li>
 *     <li>lit_evolutions.json — 象形字演变（6 字）</li>
 *     <li>lit_confusions.json — 形近字表（105 组，P0 新增）</li>
 *     <li>lit_levels.json — 闯关地图 10 关 × 20 字（P4 新增）</li>
 *     <li>lit_strokes.json — 200 个关卡字的笔画数（P4 新增，取自 Unihan）</li>
 * </ul>
 * 单例，首次访问时一次性载入内存，之后直接返回缓存。
 * <p>
 * P3 起额外维护一份<b>按字合并</b>的索引 {@link #charInfo(String)}：同一个字在千字库、
 * 主题、字族、偏旁、象形、形近表里的信息原本分散在六份数据中，详情页需要一次取全。
 * 索引在构造时一次性建好，避免详情页每次翻 1000 字找拼音。
 */
public final class LitDataRepository {

    // ------------------------------------------------------------------
    // 数据模型
    // ------------------------------------------------------------------

    /** 千字库条目。 */
    public static final class BankChar {
        public final int no;
        public final String zi;
        public final String pinyin;

        BankChar(int no, String zi, String pinyin) {
            this.no = no;
            this.zi = zi;
            this.pinyin = pinyin;
        }
    }

    /** 导图上的字（含拼音、组词、例句）。 */
    public static final class Word {
        public final String zi;
        public final String pinyin;
        public final String word;
        public final String sentence;

        public Word(String zi, String pinyin, String word, String sentence) {
            this.zi = zi;
            this.pinyin = pinyin;
            this.word = word;
            this.sentence = sentence;
        }

        /** 朗读文本：字 + 拼音 + 组词 + 例句。 */
        public String speech() {
            return zi + "，" + pinyin + "。" + word + "。" + sentence;
        }
    }

    /** 主题分支。 */
    public static final class Branch {
        public final String title;
        public final List<Word> words = new ArrayList<>();

        Branch(String title) {
            this.title = title;
        }
    }

    /** 主题（导图一级节点）。 */
    public static final class Theme {
        public final String id;
        public final String name;
        public final String icon;
        public final String color;
        public final List<Branch> branches = new ArrayList<>();
        /** 字谜：[字, 谜面]。 */
        public final List<String[]> riddles = new ArrayList<>();

        Theme(String id, String name, String icon, String color) {
            this.id = id;
            this.name = name;
            this.icon = icon;
            this.color = color;
        }
    }

    /** 字根家族的花瓣字。 */
    public static final class Petal {
        public final String zi;
        public final String pinyin;
        public final String word;

        Petal(String zi, String pinyin, String word) {
            this.zi = zi;
            this.pinyin = pinyin;
            this.word = word;
        }
    }

    /** 字根家族。 */
    public static final class Family {
        public final String root;
        public final String pinyin;
        public final String name;
        public final String tip;
        public final List<Petal> petals = new ArrayList<>();

        Family(String root, String pinyin, String name, String tip) {
            this.root = root;
            this.pinyin = pinyin;
            this.name = name;
            this.tip = tip;
        }
    }

    /** 偏旁分组。 */
    public static final class Radical {
        public final String label;
        public final String color;
        public final String note;
        public final List<String> chars = new ArrayList<>();

        Radical(String label, String color, String note) {
            this.label = label;
            this.color = color;
            this.note = note;
        }
    }

    /** 象形字演变。 */
    public static final class Evolution {
        public final String zi;
        public final String pinyin;
        /** 图画 SVG 片段（Web 版原始）。 */
        public final String pic;
        /** 古文字 SVG 片段。 */
        public final String old;
        public final String text;
        public final String story;

        Evolution(String zi, String pinyin, String pic, String old, String text, String story) {
            this.zi = zi;
            this.pinyin = pinyin;
            this.pic = pic;
            this.old = old;
            this.text = text;
            this.story = story;
        }
    }

    /**
     * 闯关的一关（20 字）。
     * <p>
     * 关卡字表是课程内容，不是算法产物：前 5 关复用主题数据里的 100 个有组词例句的字，
     * 后 5 关从千字库补 100 个高频字（数字、方位、人称、常用动作），
     * 保证「已掌握 N/200」有确定的分母。
     */
    public static final class Level {
        /** 关号，1~10。 */
        public final int index;
        public final String title;
        public final String emoji;
        public final String color;
        public final List<String> chars = new ArrayList<>();
        /** 字 → 本关给的组词（一定包含该字本身，可直接挖空）。 */
        public final Map<String, String> words = new LinkedHashMap<>();

        Level(int index, String title, String emoji, String color) {
            this.index = index;
            this.title = title;
            this.emoji = emoji;
            this.color = color;
        }
    }

    /** 形近/易混字组（一组 2~3 个字 + 辨析口诀）。 */
    public static final class Confusion {
        /** 组内全部字，首字为「锚字」。 */
        public final List<String> group;
        /** shape（形近）/ sound（音近）/ both。 */
        public final String kind;
        /** 一句话辨析，如「日里一横，目里两横」。 */
        public final String tip;

        Confusion(List<String> group, String kind, String tip) {
            this.group = Collections.unmodifiableList(group);
            this.kind = kind;
            this.tip = tip;
        }

        /** 除 anchor 以外的同组字。 */
        public List<String> others(String anchor) {
            List<String> out = new ArrayList<>(group.size());
            for (String z : group) {
                if (!z.equals(anchor)) {
                    out.add(z);
                }
            }
            return out;
        }
    }

    /**
     * 单字聚合信息（字卡详情页的唯一数据源）。
     * <p>
     * 六个数据源里同一个字的信息是碎片的：千字库有拼音、主题有组词例句、字族有同族字、
     * 象形有字形演变、偏旁有归属、形近表有辨析。这里合并成一份，字段缺就留空，
     * 详情页据「有无」决定显不显示某一行——不编造数据。
     */
    public static final class CharInfo {
        public final String zi;
        /** 带声调拼音，可能为空（只在形近表里出现的字）。 */
        public String pinyin = "";
        /** 首选组词，可能为空。 */
        public String word = "";
        /** 例句，可能为空。 */
        public String sentence = "";
        /** 字形演变（仅 6 个象形字有）。 */
        public Evolution evolution;
        /** 所属字族（仅 96 个花瓣字有）。 */
        public Family family;
        /** 全部组词（去重，最多 3 个）。 */
        public final List<String> words = new ArrayList<>();
        /** 所在偏旁组标签，如「氵」。 */
        public final List<String> radicalLabels = new ArrayList<>();
        /** 所属主题名，如「🌳 大自然」。 */
        public final List<String> themeNames = new ArrayList<>();
        /** 所在形近组（可能多组）。 */
        public final List<Confusion> confusions = new ArrayList<>();
        /** 同音字（同拼音不同字，最多 8 个）。 */
        public final List<String> homophones = new ArrayList<>();

        CharInfo(String zi) {
            this.zi = zi;
        }

        /** 是否有除字形外可展示的扩展信息。 */
        public boolean hasDetail() {
            return !pinyin.isEmpty() || !words.isEmpty() || !sentence.isEmpty()
                    || evolution != null || family != null || !confusions.isEmpty();
        }
    }

    // ------------------------------------------------------------------
    // 单例与数据
    // ------------------------------------------------------------------

    private static volatile LitDataRepository instance;

    private final List<BankChar> bank = new ArrayList<>();
    private final List<Theme> themes = new ArrayList<>();
    private final List<Family> families = new ArrayList<>();
    private final List<Radical> radicals = new ArrayList<>();
    private final List<Evolution> evolutions = new ArrayList<>();
    private final List<Confusion> confusions = new ArrayList<>();
    private final List<Level> levels = new ArrayList<>();

    /** 字 → 聚合信息，插入顺序 = 千字库顺序。 */
    private final Map<String, CharInfo> charIndex = new LinkedHashMap<>();
    /** 千字库条目索引（按字）。 */
    private final Map<String, BankChar> bankByZi = new LinkedHashMap<>();
    /** 拼音 → 同音字（按千字库顺序）。 */
    private final Map<String, List<String>> byPinyin = new LinkedHashMap<>();
    /** 拼音首字母 → 千字库里的字（用于千字库 A-Z 跳转）。 */
    private final Map<Character, List<String>> byInitial = new LinkedHashMap<>();
    /** 字 → 关号（不在 200 字里返回 0）。 */
    private final Map<String, Integer> levelOfChar = new LinkedHashMap<>();
    /** 字 → 笔画数（只覆盖 200 个关卡字）。 */
    private final Map<String, Integer> strokes = new LinkedHashMap<>();

    private LitDataRepository(Context context) {
        try {
            loadBank(readAssets(context, "lit_bank.json"));
            loadThemes(readAssets(context, "lit_themes.json"));
            loadFamilies(readAssets(context, "lit_families.json"));
            loadRadicals(readAssets(context, "lit_radicals.json"));
            loadEvolutions(readAssets(context, "lit_evolutions.json"));
            loadConfusions(readAssets(context, "lit_confusions.json"));
            loadLevels(readAssets(context, "lit_levels.json"));
            loadStrokes(readAssets(context, "lit_strokes.json"));
            buildCharIndex();
        } catch (Exception e) {
            throw new IllegalStateException("识字元数据加载失败", e);
        }
    }

    public static LitDataRepository get(Context context) {
        if (instance == null) {
            synchronized (LitDataRepository.class) {
                if (instance == null) {
                    instance = new LitDataRepository(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    public List<BankChar> bank() {
        return Collections.unmodifiableList(bank);
    }

    public List<Theme> themes() {
        return Collections.unmodifiableList(themes);
    }

    public List<Family> families() {
        return Collections.unmodifiableList(families);
    }

    public List<Radical> radicals() {
        return Collections.unmodifiableList(radicals);
    }

    public List<Evolution> evolutions() {
        return Collections.unmodifiableList(evolutions);
    }

    /** 闯关地图的 10 关（按关号升序）。 */
    public List<Level> levels() {
        return Collections.unmodifiableList(levels);
    }

    /** 关号取关卡，越界返回 null。 */
    public Level level(int index) {
        for (Level l : levels) {
            if (l.index == index) {
                return l;
            }
        }
        return null;
    }

    /** 本关的 20 个字。 */
    public List<String> charsOfLevel(int index) {
        Level l = level(index);
        return l == null ? Collections.<String>emptyList()
                : Collections.unmodifiableList(l.chars);
    }

    /**
     * 第 1~index-1 关学过的字（不含本关）。
     * <p>
     * 闯关出题范围是「本关 20 字 + 已学过的字」，旧字自然复现，不用另做复习机制。
     */
    public List<String> learnedBefore(int index) {
        List<String> out = new ArrayList<>();
        for (Level l : levels) {
            if (l.index < index) {
                out.addAll(l.chars);
            }
        }
        return out;
    }

    /** 全部 200 个关卡字（按关号顺序）。 */
    public List<String> allLevelChars() {
        List<String> out = new ArrayList<>();
        for (Level l : levels) {
            out.addAll(l.chars);
        }
        return out;
    }

    /** 关卡字总数（「已掌握 N/200」的分母）。 */
    public int totalLevelChars() {
        int n = 0;
        for (Level l : levels) {
            n += l.chars.size();
        }
        return n;
    }

    /** 该字属于第几关，不在 200 字里返回 0。 */
    public int levelOf(String zi) {
        Integer v = levelOfChar.get(zi);
        return v == null ? 0 : v;
    }

    /**
     * 笔画数，未收录返回 0。
     * <p>
     * 只给 200 个关卡字备了数（Unihan 的 kTotalStrokes），其余字不猜——
     * 数笔画题宁可不出，也不能教错。
     */
    public int strokeOf(String zi) {
        Integer v = strokes.get(zi);
        return v == null ? 0 : v;
    }

    /** 按字查千字库条目（无则 null）。 */
    public BankChar bankChar(String zi) {
        return bankByZi.get(zi);
    }

    /** 单字聚合信息（任何数据集里出现过的字都有条目，未知字返回 null）。 */
    public CharInfo charInfo(String zi) {
        return charIndex.get(zi);
    }

    /** 形近字表（105 组）。 */
    public List<Confusion> confusions() {
        return Collections.unmodifiableList(confusions);
    }

    /** 带组词的字（lit_word / lit_same 的可用池）。 */
    public List<String> charsWithWord() {
        List<String> out = new ArrayList<>();
        for (CharInfo ci : charIndex.values()) {
            if (!ci.word.isEmpty() && ci.word.contains(ci.zi)) {
                out.add(ci.zi);
            }
        }
        return out;
    }

    /** 带整句例句的字（lit_word 挖空例句用，只有主题字有）。 */
    public List<String> charsWithSentence() {
        List<String> out = new ArrayList<>();
        for (CharInfo ci : charIndex.values()) {
            if (!ci.sentence.isEmpty() && ci.sentence.contains(ci.zi)) {
                out.add(ci.zi);
            }
        }
        return out;
    }

    /** 有同音字的字（lit_same 用）。 */
    public List<String> charsWithHomophone() {
        List<String> out = new ArrayList<>();
        for (CharInfo ci : charIndex.values()) {
            if (!ci.homophones.isEmpty() && !ci.word.isEmpty() && ci.word.contains(ci.zi)) {
                out.add(ci.zi);
            }
        }
        return out;
    }

    /**
     * 千字库按拼音首字母分桶，键为 {@code a}~{@code z}（无声母的「啊」归 a、韵母归各自首元音）。
     * 返回值只含真实存在的字母，顺序按字母表。
     */
    public Map<Character, List<String>> initialIndex() {
        return Collections.unmodifiableMap(byInitial);
    }

    /** 含该首字母的字数，没有则 0。 */
    public int initialCount(char letter) {
        List<String> list = byInitial.get(Character.toLowerCase(letter));
        return list == null ? 0 : list.size();
    }

    /**
     * 这个读音是否真实存在（有字这么读）。
     * <p>
     * 拼音题的干扰项必须来自真实读音：「rì」的错项要是「rè / rǔ / rén」，
     * 不能凭空造一个「rìe」出来，否则孩子一眼就能排除。
     */
    public boolean isRealPinyin(String pinyin) {
        return pinyin != null && byPinyin.containsKey(pinyin);
    }

    /** 该字在千字库里的序号（从 0 开始），不在库里返回 -1。 */
    public int bankPosition(String zi) {
        BankChar c = bankByZi.get(zi);
        return c == null ? -1 : c.no - 1;
    }

    /**
     * 找一个「包含该字」的组词（挖空题用）。
     * <p>
     * 主题数据里的组词不一定含该字——「日」配的是「太阳」，挖空会变成「__阳」，
     * 与日无关。关卡数据补的「日出」才是能挖的词，因此这里按「首选词 → 全部组词」
     * 依次找，找不到返回 null（调用方跳过这个字，不硬编一道假题）。
     */
    public String wordContaining(String zi) {
        CharInfo ci = charIndex.get(zi);
        if (ci == null) {
            return null;
        }
        if (!ci.word.isEmpty() && ci.word.contains(zi) && ci.word.length() >= 2) {
            return ci.word;
        }
        for (String w : ci.words) {
            if (w != null && w.length() >= 2 && w.contains(zi)) {
                return w;
            }
        }
        return null;
    }

    /** 该字的例句，没有返回 null。 */
    public String sentenceOf(String zi) {
        CharInfo ci = charIndex.get(zi);
        return ci == null || ci.sentence.isEmpty() ? null : ci.sentence;
    }

    // ------------------------------------------------------------------
    // 拼音工具
    // ------------------------------------------------------------------

    /** 去掉声调符号，得到纯字母拼音（āi → ai）。 */
    public static String plainPinyin(String pinyin) {
        if (pinyin == null || pinyin.isEmpty()) {
            return "";
        }
        String nfd = Normalizer.normalize(pinyin, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(nfd.length());
        for (int i = 0; i < nfd.length(); i++) {
            char c = nfd.charAt(i);
            // 组合用声调符号（U+0300~U+036F）直接丢掉
            if (c < 0x0300 || c > 0x036F) {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase();
    }

    /** 拼音首字母（a~z），空拼音返回 0。 */
    public static char initial(String pinyin) {
        String plain = plainPinyin(pinyin);
        for (int i = 0; i < plain.length(); i++) {
            char c = plain.charAt(i);
            if (c >= 'a' && c <= 'z') {
                return c;
            }
        }
        return 0;
    }

    /**
     * 声调名称（第一声~第四声 / 轻声）。
     * <p>
     * 数据里的拼音都带调号，按调号判断比按数字可靠——不用给 1000 个字补数字声调。
     */
    public static String toneName(String pinyin) {
        if (pinyin == null || pinyin.isEmpty()) {
            return "";
        }
        for (int i = 0; i < pinyin.length(); i++) {
            switch (pinyin.charAt(i)) {
                case 'ā': case 'ē': case 'ī': case 'ō': case 'ū': case 'ǖ':
                    return "第一声";
                case 'á': case 'é': case 'í': case 'ó': case 'ú': case 'ǘ':
                    return "第二声";
                case 'ǎ': case 'ě': case 'ǐ': case 'ǒ': case 'ǔ': case 'ǚ':
                    return "第三声";
                case 'à': case 'è': case 'ì': case 'ò': case 'ù': case 'ǜ':
                    return "第四声";
                default:
                    break;
            }
        }
        return "轻声";
    }

    // ------------------------------------------------------------------
    // 索引构建
    // ------------------------------------------------------------------

    /** 取（或新建）某字的聚合条目。 */
    private CharInfo info(String zi) {
        CharInfo ci = charIndex.get(zi);
        if (ci == null) {
            ci = new CharInfo(zi);
            charIndex.put(zi, ci);
        }
        return ci;
    }

    private static void addDistinct(List<String> list, String value, int max) {
        if (value == null || value.isEmpty() || list.contains(value) || list.size() >= max) {
            return;
        }
        list.add(value);
    }

    /**
     * 把六个数据源按字合并。
     * <p>
     * 顺序有意义：千字库先建（1000 个条目按部首序），后面的数据集只补空缺字段，
     * 不覆盖——主题里「日」的组词是「太阳」，千字库没有组词，正好互补。
     */
    private void buildCharIndex() {
        for (BankChar c : bank) {
            info(c.zi).pinyin = c.pinyin;
        }
        for (Theme t : themes) {
            for (Branch b : t.branches) {
                for (Word w : b.words) {
                    CharInfo ci = info(w.zi);
                    if (ci.pinyin.isEmpty()) {
                        ci.pinyin = w.pinyin;
                    }
                    if (ci.word.isEmpty()) {
                        ci.word = w.word;
                    }
                    if (ci.sentence.isEmpty()) {
                        ci.sentence = w.sentence;
                    }
                    addDistinct(ci.words, w.word, 3);
                    addDistinct(ci.themeNames, t.name, 2);
                }
            }
        }
        for (Family f : families) {
            CharInfo root = info(f.root);
            if (root.pinyin.isEmpty()) {
                root.pinyin = f.pinyin;
            }
            if (root.family == null) {
                root.family = f;
            }
            for (Petal p : f.petals) {
                CharInfo ci = info(p.zi);
                if (ci.pinyin.isEmpty()) {
                    ci.pinyin = p.pinyin;
                }
                if (ci.word.isEmpty()) {
                    ci.word = p.word;
                }
                if (ci.family == null) {
                    ci.family = f;
                }
                addDistinct(ci.words, p.word, 3);
            }
        }
        for (Radical r : radicals) {
            for (String zi : r.chars) {
                addDistinct(info(zi).radicalLabels, r.label, 2);
            }
        }
        for (Evolution e : evolutions) {
            CharInfo ci = info(e.zi);
            if (ci.pinyin.isEmpty()) {
                ci.pinyin = e.pinyin;
            }
            ci.evolution = e;
        }
        // 关卡字的组词：一律包含该字本身，可直接做「__出」「口__」这类挖空题
        for (Level l : levels) {
            for (String zi : l.chars) {
                String word = l.words.get(zi);
                CharInfo ci = info(zi);
                if (ci.word.isEmpty() && word != null) {
                    ci.word = word;
                }
                if (word != null) {
                    addDistinct(ci.words, word, 3);
                }
            }
        }
        for (Confusion c : confusions) {
            for (String zi : c.group) {
                info(zi).confusions.add(c);
            }
        }

        // 同音字按「全部有拼音的字」建桶：关卡字里有 44 个不在千字库里，
        // 只用千字库建桶会让这些字的同音题直接消失
        for (CharInfo ci : charIndex.values()) {
            if (!ci.pinyin.isEmpty()) {
                byPinyin.computeIfAbsent(ci.pinyin, k -> new ArrayList<>()).add(ci.zi);
            }
        }
        // 首字母桶只统计千字库——千字库页面的分页大小与「共 N 字」都以它为准
        for (BankChar c : bank) {
            char head = initial(c.pinyin);
            if (head != 0) {
                byInitial.computeIfAbsent(head, k -> new ArrayList<>()).add(c.zi);
            }
        }
        for (CharInfo ci : charIndex.values()) {
            if (ci.pinyin.isEmpty()) {
                continue;
            }
            List<String> same = byPinyin.get(ci.pinyin);
            if (same != null) {
                for (String other : same) {
                    addDistinct(ci.homophones, other, 9);
                }
            }
            // 自己不出现在同音列表里
            ci.homophones.remove(ci.zi);
        }
    }

    // ------------------------------------------------------------------
    // JSON 解析
    // ------------------------------------------------------------------

    private static String readAssets(Context context, String name) throws IOException {
        return AssetJson.read(context, name);
    }

    /**
     * 千字库原始数据里少数常见的多音字只收了生僻读音（字典按部首序照抄所致）。
     * 这几个字学前就会碰到，读音错了会直接教错，这里按常用读音覆盖。
     * 只改「常用读音与数据不一致」的字，不做全面校对。
     */
    private static final Map<String, String> PINYIN_FIX = new LinkedHashMap<>();

    static {
        PINYIN_FIX.put("万", "wàn");   // 数据给的是万俟的 mò
        PINYIN_FIX.put("正", "zhèng"); // 数据给的是正月的 zhēng
        PINYIN_FIX.put("区", "qū");    // 数据给的是姓 ōu
        PINYIN_FIX.put("朴", "pǔ");    // 数据给的是姓 piáo
        PINYIN_FIX.put("叶", "yè");    // 数据给的是叶韵的 xié，主题数据里也写的是 yè
    }

    private void loadBank(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String zi = o.getString("zi");
            String pinyin = PINYIN_FIX.containsKey(zi)
                    ? PINYIN_FIX.get(zi) : o.getString("pinyin");
            BankChar c = new BankChar(o.getInt("no"), zi, pinyin);
            bank.add(c);
            bankByZi.put(c.zi, c);
        }
    }

    private void loadConfusions(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            JSONArray group = o.getJSONArray("group");
            List<String> chars = new ArrayList<>(group.length());
            for (int j = 0; j < group.length(); j++) {
                chars.add(group.getString(j));
            }
            if (chars.size() >= 2) {
                confusions.add(new Confusion(chars, o.optString("kind", "shape"),
                        o.optString("tip", "")));
            }
        }
    }

    private void loadThemes(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Theme t = new Theme(o.getString("id"), o.getString("name"),
                    o.optString("icon", ""), o.optString("color", "#22B89A"));
            JSONArray branches = o.optJSONArray("branches");
            if (branches != null) {
                for (int j = 0; j < branches.length(); j++) {
                    JSONObject bo = branches.getJSONObject(j);
                    Branch b = new Branch(bo.getString("title"));
                    JSONArray chars = bo.optJSONArray("chars");
                    if (chars != null) {
                        for (int k = 0; k < chars.length(); k++) {
                            JSONArray c = chars.getJSONArray(k);
                            b.words.add(new Word(c.getString(0), c.getString(1),
                                    c.getString(2), c.optString(3, "")));
                        }
                    }
                    t.branches.add(b);
                }
            }
            JSONArray riddles = o.optJSONArray("riddles");
            if (riddles != null) {
                for (int j = 0; j < riddles.length(); j++) {
                    JSONArray r = riddles.getJSONArray(j);
                    t.riddles.add(new String[]{r.getString(0), r.getString(1)});
                }
            }
            themes.add(t);
        }
    }

    private void loadFamilies(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Family f = new Family(o.getString("root"), o.getString("py"),
                    o.getString("name"), o.optString("tip", ""));
            JSONArray petals = o.optJSONArray("petals");
            if (petals != null) {
                for (int j = 0; j < petals.length(); j++) {
                    JSONArray p = petals.getJSONArray(j);
                    f.petals.add(new Petal(p.getString(0), p.getString(1), p.getString(2)));
                }
            }
            families.add(f);
        }
    }

    private void loadRadicals(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Radical r = new Radical(o.getString("label"), o.optString("color", "#5B6CF6"),
                    o.optString("note", ""));
            JSONArray chars = o.optJSONArray("chars");
            if (chars != null) {
                for (int j = 0; j < chars.length(); j++) {
                    r.chars.add(chars.getString(j));
                }
            }
            radicals.add(r);
        }
    }

    private void loadEvolutions(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            evolutions.add(new Evolution(o.getString("zi"), o.getString("py"),
                    o.optString("pic", ""), o.optString("old", ""),
                    o.optString("text", ""), o.optString("story", "")));
        }
    }

    private void loadLevels(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Level l = new Level(o.getInt("level"), o.getString("title"),
                    o.optString("emoji", ""), o.optString("color", "#22B89A"));
            JSONArray chars = o.getJSONArray("chars");
            for (int j = 0; j < chars.length(); j++) {
                JSONArray pair = chars.getJSONArray(j);
                String zi = pair.getString(0);
                if (!l.chars.contains(zi)) {
                    l.chars.add(zi);
                }
                if (pair.length() > 1 && !pair.getString(1).isEmpty()) {
                    l.words.put(zi, pair.getString(1));
                }
                // 关卡字必须能查到归属，否则地图上的掌握数会漏算
                if (!levelOfChar.containsKey(zi)) {
                    levelOfChar.put(zi, l.index);
                }
            }
            levels.add(l);
        }
    }

    private void loadStrokes(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONArray pair = arr.getJSONArray(i);
            String zi = pair.getString(0);
            int n = pair.getInt(1);
            if (n > 0) {
                strokes.put(zi, n);
            }
        }
    }
}
