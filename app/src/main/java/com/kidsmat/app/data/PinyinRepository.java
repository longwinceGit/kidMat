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
 * 拼音域数据仓库。
 * <p>
 * 数据文件（assets）：
 * <ul>
 *     <li>pinyin_units.json — 63 个元素（23 声母 / 24 韵母 / 16 整体认读）；</li>
 *     <li>pinyin_syllables.json — 407 个合法音节白名单（含三拼），部分带四声例字；</li>
 *     <li>pinyin_confusions.json — 30 组最小对立对（送气/平翘舌/前后鼻音/形近）。</li>
 * </ul>
 *
 * <h3>为什么音节要用白名单</h3>
 * 不能按「声母 × 韵母」算法枚举，否则会出现 {@code bün}、{@code jua}、{@code fē}
 * 这类汉语里根本不存在的音节。出题前一律用 {@link #isLegal(String, String)} 校验。
 *
 * <h3>为什么朗读不传拼音串</h3>
 * 中文 TTS 读单个字母 {@code b} 会念成英文 /biː/。字母认读传呼读音汉字
 * （{@code b} → 「玻」，见 {@link Unit#call}），带调音节传例字
 * （{@code bā} → 「八」，见 {@link Syllable#tones}）。
 */
public final class PinyinRepository {

    /** 元素类型：声母。 */
    public static final String TYPE_INITIAL = "initial";
    /** 元素类型：韵母。 */
    public static final String TYPE_FINAL = "final";
    /** 元素类型：整体认读。 */
    public static final String TYPE_WHOLE = "whole";

    // ------------------------------------------------------------------
    // 拼音地图六类分组
    // ------------------------------------------------------------------
    // type 只有三类（供出题使用）；地图点读台按教学分类细分为六类。
    // 声母/整体认读与 TYPE_* 同值，兼容旧的 units(type) 调用。

    /** 声母（23）。 */
    public static final String GROUP_INITIAL = TYPE_INITIAL;
    /** 单韵母（6）。 */
    public static final String GROUP_SIMPLE_FINAL = "simple_final";
    /** 复韵母（9）。 */
    public static final String GROUP_COMPOUND_FINAL = "compound_final";
    /** 前鼻韵母（5）。 */
    public static final String GROUP_FRONT_NASAL = "front_nasal";
    /** 后鼻韵母（4）。 */
    public static final String GROUP_BACK_NASAL = "back_nasal";
    /** 整体认读音节（16）。 */
    public static final String GROUP_WHOLE = TYPE_WHOLE;

    /** 地图 tab 顺序：声母 → 单韵母 → 复韵母 → 前鼻 → 后鼻 → 整体认读。 */
    public static final String[] MAP_GROUPS = {
            GROUP_INITIAL, GROUP_SIMPLE_FINAL, GROUP_COMPOUND_FINAL,
            GROUP_FRONT_NASAL, GROUP_BACK_NASAL, GROUP_WHOLE
    };

    private static final String[] SIMPLE_FINALS = {"a", "o", "e", "i", "u", "ü"};
    private static final String[] COMPOUND_FINALS = {
            "ai", "ei", "ui", "ao", "ou", "iu", "ie", "üe", "er"
    };
    private static final String[] FRONT_NASALS = {"an", "en", "in", "un", "ün"};
    private static final String[] BACK_NASALS = {"ang", "eng", "ing", "ong"};

    // ------------------------------------------------------------------
    // 数据模型
    // ------------------------------------------------------------------

    /** 拼音元素：一个声母、韵母或整体认读音节。 */
    public static final class Unit {
        public final String id;
        /** {@link #TYPE_INITIAL} / {@link #TYPE_FINAL} / {@link #TYPE_WHOLE}。 */
        public final String type;
        /** 朗读用呼读音汉字（b → 玻、p → 坡）。 */
        public final String call;
        public final int order;
        public final String exampleSyllable;
        public final String exampleZi;
        public final String exampleEmoji;
        public final String tip;

        Unit(String id, String type, String call, int order, String exampleSyllable,
             String exampleZi, String exampleEmoji, String tip) {
            this.id = id;
            this.type = type;
            this.call = call;
            this.order = order;
            this.exampleSyllable = exampleSyllable;
            this.exampleZi = exampleZi;
            this.exampleEmoji = exampleEmoji;
            this.tip = tip;
        }

        public boolean isInitial() {
            return TYPE_INITIAL.equals(type);
        }

        public boolean isFinal() {
            return TYPE_FINAL.equals(type);
        }

        public boolean isWhole() {
            return TYPE_WHOLE.equals(type);
        }
    }

    /** 一个合法音节（无声调）。 */
    public static final class Syllable {
        /** 书写形式，如 ba / jue / nü。 */
        public final String plain;
        /** 声母，零声母为空串。 */
        public final String initial;
        /**
         * 韵母。注意三拼音节的韵母含介母（如 jia 的韵母记为 ia），
         * 拆题时若 {@code final.length() > 2} 或首字符是 i/u/ü，应按下"介母 + 韵母"处理。
         */
        public final String finalId;
        /** 建议难度 L1~L4。 */
        public final int level;
        /** 四声例字，缺省为空列表（表示该音节没有配套的四声字）。 */
        public final List<String> tones;

        Syllable(String plain, String initial, String finalId, int level, List<String> tones) {
            this.plain = plain;
            this.initial = initial;
            this.finalId = finalId;
            this.level = level;
            this.tones = tones;
        }

        /** 是否具备完整四声例字（可直接出"听音选调"题）。 */
        public boolean hasTones() {
            return tones.size() == 4;
        }
    }

    /** 最小对立对。 */
    public static final class Confusion {
        public final String a;
        public final String b;
        /** aspirate 送气 / flat_curl 平翘舌 / nasal 前后鼻音 / shape 形近。 */
        public final String kind;
        public final String tip;

        Confusion(String a, String b, String kind, String tip) {
            this.a = a;
            this.b = b;
            this.kind = kind;
            this.tip = tip;
        }
    }

    // ------------------------------------------------------------------
    // 单例与数据
    // ------------------------------------------------------------------

    private static volatile PinyinRepository instance;

    private final List<Unit> units = new ArrayList<>();
    private final List<Syllable> syllables = new ArrayList<>();
    private final List<Confusion> confusions = new ArrayList<>();
    private final Map<String, Unit> unitIndex = new LinkedHashMap<>();
    private final Map<String, Syllable> syllableIndex = new LinkedHashMap<>();

    private PinyinRepository(Context context) {
        try {
            loadUnits(AssetJson.read(context, "pinyin_units.json"));
            loadSyllables(AssetJson.read(context, "pinyin_syllables.json"));
            loadConfusions(AssetJson.read(context, "pinyin_confusions.json"));
        } catch (Exception e) {
            throw new IllegalStateException("拼音元数据加载失败", e);
        }
    }

    public static PinyinRepository get(Context context) {
        if (instance == null) {
            synchronized (PinyinRepository.class) {
                if (instance == null) {
                    instance = new PinyinRepository(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    public List<Unit> units() {
        return Collections.unmodifiableList(units);
    }

    /** 按类型取元素（声母/韵母/整体认读），保持文件顺序。 */
    public List<Unit> units(String type) {
        List<Unit> list = new ArrayList<>();
        for (Unit u : units) {
            if (u.type.equals(type)) {
                list.add(u);
            }
        }
        return list;
    }

    public Unit unit(String id) {
        return unitIndex.get(id);
    }

    // ------------------------------------------------------------------
    // 六类分组查询（拼音地图专用）
    // ------------------------------------------------------------------

    /** 按地图六类取元素；未知分组返回空列表。顺序沿用数据文件。 */
    public List<Unit> unitsOfGroup(String group) {
        if (group == null) {
            return new ArrayList<>();
        }
        switch (group) {
            case GROUP_INITIAL:
                return units(TYPE_INITIAL);
            case GROUP_WHOLE:
                return units(TYPE_WHOLE);
            case GROUP_SIMPLE_FINAL:
                return unitsOfIds(SIMPLE_FINALS);
            case GROUP_COMPOUND_FINAL:
                return unitsOfIds(COMPOUND_FINALS);
            case GROUP_FRONT_NASAL:
                return unitsOfIds(FRONT_NASALS);
            case GROUP_BACK_NASAL:
                return unitsOfIds(BACK_NASALS);
            default:
                return new ArrayList<>();
        }
    }

    private List<Unit> unitsOfIds(String[] ids) {
        List<Unit> list = new ArrayList<>();
        for (String id : ids) {
            Unit u = unitIndex.get(id);
            if (u != null) {
                list.add(u);
            }
        }
        return list;
    }

    /** 单元 id → raw 音频资源名（不含扩展名）。ü 在 Android 资源名里非法，映射为 v。 */
    public static String audioKeyOf(String unitId) {
        if (unitId == null || unitId.isEmpty()) {
            return "";
        }
        return unitId.replace('ü', 'v');
    }

    /** 六类分组 → 类别提示音 raw 资源名（不含扩展名）。 */
    public static String groupAudioKeyOf(String group) {
        if (group == null) {
            return "";
        }
        switch (group) {
            case GROUP_INITIAL:
                return "py_group_shengmu";
            case GROUP_SIMPLE_FINAL:
                return "py_group_danyunmu";
            case GROUP_COMPOUND_FINAL:
                return "py_group_fuyunmu";
            case GROUP_FRONT_NASAL:
                return "py_group_qianbiyunmu";
            case GROUP_BACK_NASAL:
                return "py_group_houbiyunmu";
            case GROUP_WHOLE:
                return "py_group_zhengtiren";
            default:
                return "";
        }
    }

    public List<Syllable> syllables() {
        return Collections.unmodifiableList(syllables);
    }

    public Syllable syllable(String plain) {
        return syllableIndex.get(plain);
    }

    /** 某难度的全部合法音节。 */
    public List<Syllable> syllablesOfLevel(int level) {
        List<Syllable> list = new ArrayList<>();
        for (Syllable s : syllables) {
            if (s.level == level) {
                list.add(s);
            }
        }
        return list;
    }

    /** 有完整四声例字的音节（听音选调题专用）。 */
    public List<Syllable> tonedSyllables() {
        List<Syllable> list = new ArrayList<>();
        for (Syllable s : syllables) {
            if (s.hasTones()) {
                list.add(s);
            }
        }
        return list;
    }

    /**
     * 声母 + 韵母 是否为合法组合。
     * <p>
     * 零声母传空串；{@code finalId} 用数据里的韵母写法（ü / üe / ian …）。
     */
    public boolean isLegal(String initial, String finalId) {
        String init = initial == null ? "" : initial;
        for (Syllable s : syllables) {
            if (s.initial.equals(init) && s.finalId.equals(finalId)) {
                return true;
            }
        }
        return false;
    }

    public List<Confusion> confusions() {
        return Collections.unmodifiableList(confusions);
    }

    /** 某音节的第 tone 声例字，没有返回 null。 */
    public String toneExample(String plain, int tone) {
        Syllable s = syllableIndex.get(plain);
        if (s == null || !s.hasTones() || tone < 1 || tone > 4) {
            return null;
        }
        return s.tones.get(tone - 1);
    }

    // ------------------------------------------------------------------
    // 标调
    // ------------------------------------------------------------------

    /** 四声调号表，行序：a o e i u ü。 */
    private static final char[][] TONE_MARKS = {
            {'ā', 'á', 'ǎ', 'à'},
            {'ō', 'ó', 'ǒ', 'ò'},
            {'ē', 'é', 'ě', 'è'},
            {'ī', 'í', 'ǐ', 'ì'},
            {'ū', 'ú', 'ǔ', 'ù'},
            {'ǖ', 'ǘ', 'ǚ', 'ǜ'},
    };

    /**
     * 给无声调音节加调号。
     * <p>
     * 标调口诀：<b>有 a 别放过，没 a 找 o e，i u 并列标在后。</b>
     * 调号一律用预组合字符（{@code ā} = U+0101），不要用「基字符 + 组合符」，
     * 部分电视字体会把组合符渲染成独立方块。
     *
     * @param plain 无声调音节，如 ba / liu / gui / nü
     * @param tone  1~4，越界原样返回
     */
    public static String withTone(String plain, int tone) {
        if (plain == null || plain.isEmpty() || tone < 1 || tone > 4) {
            return plain;
        }
        int idx = markIndex(plain);
        if (idx < 0) {
            return plain;
        }
        int row = rowOf(plain.charAt(idx));
        if (row < 0) {
            return plain;
        }
        return plain.substring(0, idx) + TONE_MARKS[row][tone - 1] + plain.substring(idx + 1);
    }

    /** 调号该标在哪个下标上。 */
    private static int markIndex(String s) {
        int i = s.indexOf('a');
        if (i >= 0) {
            return i;
        }
        i = s.indexOf('o');
        if (i >= 0) {
            return i;
        }
        i = s.indexOf('e');
        if (i >= 0) {
            return i;
        }
        // iu 标在 u，ui 标在 i
        i = s.indexOf("iu");
        if (i >= 0) {
            return i + 1;
        }
        i = s.indexOf("ui");
        if (i >= 0) {
            return i + 1;
        }
        for (int k = s.length() - 1; k >= 0; k--) {
            if (rowOf(s.charAt(k)) >= 0) {
                return k;
            }
        }
        return -1;
    }

    /** 字符属于哪一行调号表，不属于返回 -1。 */
    private static int rowOf(char c) {
        switch (c) {
            case 'a':
                return 0;
            case 'o':
                return 1;
            case 'e':
                return 2;
            case 'i':
                return 3;
            case 'u':
                return 4;
            case 'ü':
                return 5;
            default:
                return -1;
        }
    }

    // ------------------------------------------------------------------
    // JSON 解析
    // ------------------------------------------------------------------

    private void loadUnits(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            JSONObject ex = o.optJSONObject("example");
            Unit u = new Unit(
                    o.getString("id"),
                    o.optString("type", TYPE_INITIAL),
                    o.optString("call", o.getString("id")),
                    o.optInt("order", i + 1),
                    ex == null ? "" : ex.optString("syllable", ""),
                    ex == null ? "" : ex.optString("zi", ""),
                    ex == null ? "" : ex.optString("emoji", ""),
                    o.optString("tip", ""));
            units.add(u);
            unitIndex.put(u.id, u);
        }
    }

    private void loadSyllables(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            List<String> tones = new ArrayList<>();
            JSONArray ta = o.optJSONArray("tones");
            if (ta != null && ta.length() == 4) {
                for (int j = 0; j < 4; j++) {
                    tones.add(ta.getString(j));
                }
            }
            Syllable s = new Syllable(
                    o.getString("s"),
                    o.optString("initial", ""),
                    o.optString("final", ""),
                    o.optInt("level", 2),
                    tones);
            syllables.add(s);
            syllableIndex.put(s.plain, s);
        }
    }

    private void loadConfusions(String json) throws JSONException {
        JSONArray arr = new JSONArray(json);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            confusions.add(new Confusion(
                    o.getString("a"),
                    o.getString("b"),
                    o.optString("kind", "shape"),
                    o.optString("tip", "")));
        }
    }
}
