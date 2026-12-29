package com.kidsmat.app;

import android.content.Context;
import android.util.Log;

import com.google.gson.Gson;
import com.kidsmat.app.core.engine.DifficultyController;
import com.kidsmat.app.core.engine.QuestionEngine;
import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.PreschoolPlanner;
import com.kidsmat.app.core.engine.LitLevelPlan;
import com.kidsmat.app.core.engine.SubjectLevelPlan;
import com.kidsmat.app.core.engine.generators.LitAntonymGenerator;
import com.kidsmat.app.core.engine.generators.LitCharGenerator;
import com.kidsmat.app.core.engine.generators.LitEvoGenerator;
import com.kidsmat.app.core.engine.generators.LitPinyinGenerator;
import com.kidsmat.app.core.engine.generators.LitRadicalGenerator;
import com.kidsmat.app.core.engine.generators.LitSameGenerator;
import com.kidsmat.app.core.engine.generators.LitStrokeGenerator;
import com.kidsmat.app.core.engine.generators.LitWordGenerator;
import com.kidsmat.app.core.engine.SeedRandom;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.core.engine.generators.EnCvcGenerator;
import com.kidsmat.app.core.engine.generators.EnLetterGenerator;
import com.kidsmat.app.core.engine.generators.EnListenGenerator;
import com.kidsmat.app.core.engine.generators.EnPicwordGenerator;
import com.kidsmat.app.core.engine.generators.EnSightGenerator;
import com.kidsmat.app.core.engine.generators.EnSoundGenerator;
import com.kidsmat.app.core.engine.generators.PyBlendGenerator;
import com.kidsmat.app.core.engine.generators.PyConfuseGenerator;
import com.kidsmat.app.core.engine.generators.PyListenGenerator;
import com.kidsmat.app.core.engine.generators.PyReadGenerator;
import com.kidsmat.app.core.engine.generators.PySplitGenerator;
import com.kidsmat.app.core.engine.generators.PyToneGenerator;
import com.kidsmat.app.core.engine.generators.PyWholeGenerator;
import com.kidsmat.app.core.tts.Speakable;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.model.Question;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * P0 地基自检（仅 debug 构建，release 不编译本文件）。
 * <p>
 * 由 {@code App.onCreate()} 通过反射调用，验证语言模块底座在真实 Android
 * 运行时可用：assets 解析、拼音标调、英语索引、学科隔离、掌握度与序列化。
 * 结果只打日志，不弹窗、不阻断启动。
 * <p>
 * 排查：{@code adb logcat -s P0SelfTest}
 */
public final class P0SelfTest {

    private static final String TAG = "P0SelfTest";

    private static int pass;
    private static int fail;

    private P0SelfTest() {
    }

    public static void run(Context context) {
        // 后台线程执行：自检要加载全部 assets 并连出 300 题（约 1.4s），
        // 放在主线程会拖慢冷启动，debug 包的启动体验应与 release 一致
        final Context app = context.getApplicationContext();
        new Thread(() -> doRun(app), "p0-selftest").start();
    }

    private static void doRun(Context context) {
        long start = System.currentTimeMillis();
        pass = 0;
        fail = 0;
        Log.i(TAG, "===== P0 自检开始 =====");

        // 语言学科由后台线程装配（AppGraph#startPreload）。自检要断言「接线层题型数」，
        // 不等就断言会读到只注册了数学的引擎，得到 0 个拼音题型这种假失败
        boolean ready = AppGraph.get(context).awaitReady(20000);
        check("语言学科预加载就绪", ready);

        step("拼音数据", () -> checkPinyin(context));
        step("英语数据", () -> checkEnglish(context));
        step("学科隔离", P0SelfTest::checkEngine);
        step("拼音题型", () -> checkPinyinGenerators(context));
        step("英语题型", () -> checkEnglishGenerators(context));
        step("掌握度", P0SelfTest::checkMastery);
        step("会话序列化", P0SelfTest::checkSessionSerializable);
        step("TTS 语言", P0SelfTest::checkTtsLocale);
        step("S1 语音可靠性", () -> checkVoiceSettings(context));
        step("S6-3 播报脚本", () -> checkSpeechScripts(context));
        step("识字索引", () -> checkLiteracy(context));
        step("识字题型", () -> checkLitGenerators(context));
        step("识字闯关", () -> checkLitLevels(context));
        step("焦点链", () -> checkFocusChains(context));
        step("S2 焦点规范", () -> checkFocusRules(context));
        step("S3 反馈与状态", () -> checkFeedbackStates(context));
        step("S4 适配与无障碍", () -> checkAdaptiveA11y(context));
        step("S5 观感与技术债", () -> checkPolishAndDebt(context));
        step("练习题库", () -> checkPracticePlans(context));
        step("数学闯关", () -> checkMathLevels(context));
        step("语言闯关", () -> checkLangLevels(context));

        Log.i(TAG, "SUMMARY pass=" + pass + " fail=" + fail
                + " cost=" + (System.currentTimeMillis() - start) + "ms");
        Log.i(TAG, "===== P0 自检结束 =====");
    }

    // ------------------------------------------------------------------
    // 拼音
    // ------------------------------------------------------------------

    private static void checkPinyin(Context context) {
        PinyinRepository repo = PinyinRepository.get(context);

        eq("units 总数", 63, repo.units().size());
        eq("声母数", 23, repo.units(PinyinRepository.TYPE_INITIAL).size());
        eq("韵母数", 24, repo.units(PinyinRepository.TYPE_FINAL).size());
        eq("整体认读数", 16, repo.units(PinyinRepository.TYPE_WHOLE).size());
        eq("合法音节数", 407, repo.syllables().size());
        eq("带调音节数", 88, repo.tonedSyllables().size());
        eq("混淆组数", 30, repo.confusions().size());

        // 每个元素都要有呼读音和例字，否则点读会静音
        int broken = 0;
        for (PinyinRepository.Unit u : repo.units()) {
            if (u.call == null || u.call.isEmpty() || u.exampleZi == null || u.exampleZi.isEmpty()) {
                broken++;
                Log.w(TAG, "FAIL 元素缺呼读音或例字: " + u.id);
            }
        }
        eq("元素字段完整", 0, broken);

        // 六类分组（拼音地图 tab）：六类互斥覆盖全部 63 个单元
        eq("地图分组数", 6, PinyinRepository.MAP_GROUPS.length);
        eq("单韵母数", 6, repo.unitsOfGroup(PinyinRepository.GROUP_SIMPLE_FINAL).size());
        eq("复韵母数", 9, repo.unitsOfGroup(PinyinRepository.GROUP_COMPOUND_FINAL).size());
        eq("前鼻韵母数", 5, repo.unitsOfGroup(PinyinRepository.GROUP_FRONT_NASAL).size());
        eq("后鼻韵母数", 4, repo.unitsOfGroup(PinyinRepository.GROUP_BACK_NASAL).size());
        Set<String> seenGroups = new java.util.HashSet<>();
        int dupGroup = 0;
        for (String g : PinyinRepository.MAP_GROUPS) {
            for (PinyinRepository.Unit u : repo.unitsOfGroup(g)) {
                if (!seenGroups.add(u.id)) {
                    dupGroup++;
                }
            }
        }
        eq("地图六类分组无重复", 0, dupGroup);
        eq("地图六类覆盖全部单元", 63, seenGroups.size());

        // 点读音频：63 个单元 + 6 个分类提示音都必须在 raw 里真实存在
        int missingAudio = 0;
        for (PinyinRepository.Unit u : repo.units()) {
            String key = PinyinRepository.audioKeyOf(u.id);
            if (context.getResources().getIdentifier(key, "raw", context.getPackageName()) == 0) {
                missingAudio++;
                Log.w(TAG, "FAIL 缺单元音频: " + u.id + " → " + key);
            }
        }
        for (String g : PinyinRepository.MAP_GROUPS) {
            String key = PinyinRepository.groupAudioKeyOf(g);
            if (key.isEmpty()
                    || context.getResources().getIdentifier(key, "raw", context.getPackageName()) == 0) {
                missingAudio++;
                Log.w(TAG, "FAIL 缺分类音频: " + g + " → " + key);
            }
        }
        eq("点读音频齐全", 0, missingAudio);
        eq("ü→v 资源映射", "v", PinyinRepository.audioKeyOf("ü"));
        eq("ün→vn 资源映射", "vn", PinyinRepository.audioKeyOf("ün"));

        // 白名单判定：合法组合通过，非法组合必须拒绝
        check("isLegal(b,a)", repo.isLegal("b", "a"));
        check("isLegal(z,ang)", repo.isLegal("z", "ang"));
        check("isLegal(零声母,a)", repo.isLegal("", "a"));
        check("isLegal(j,ü)=ju", repo.isLegal("j", "ü"));
        check("isLegal(b,ün) 非法", !repo.isLegal("b", "ün"));
        check("isLegal(j,ua) 非法", !repo.isLegal("j", "ua"));

        // 标调口诀：有 a 别放过 / 没 a 找 o e / iu 标 u / ui 标 i
        eq("标调 ba2", "bá", PinyinRepository.withTone("ba", 2));
        eq("标调 liu2", "liú", PinyinRepository.withTone("liu", 2));
        eq("标调 gui2", "guí", PinyinRepository.withTone("gui", 2));
        eq("标调 jiu3", "jiǔ", PinyinRepository.withTone("jiu", 3));
        eq("标调 nü3", "nǚ", PinyinRepository.withTone("nü", 3));
        eq("标调 xue3", "xuě", PinyinRepository.withTone("xue", 3));
        eq("标调 hao2", "háo", PinyinRepository.withTone("hao", 2));
        eq("标调 shui2", "shuí", PinyinRepository.withTone("shui", 2));
        eq("标调 er2", "ér", PinyinRepository.withTone("er", 2));
        eq("标调越界原样", "ba", PinyinRepository.withTone("ba", 9));

        // 四声例字：toneExample 必须与 tones 列表逐项一致
        int mismatch = 0;
        List<PinyinRepository.Syllable> toned = repo.tonedSyllables();
        for (int i = 0; i < Math.min(10, toned.size()); i++) {
            PinyinRepository.Syllable s = toned.get(i);
            for (int t = 1; t <= 4; t++) {
                if (!s.tones.get(t - 1).equals(repo.toneExample(s.plain, t))) {
                    mismatch++;
                }
            }
        }
        eq("四声例字一致(前10音节)", 0, mismatch);
    }

    // ------------------------------------------------------------------
    // 英语
    // ------------------------------------------------------------------

    private static void checkEnglish(Context context) {
        EnglishRepository repo = EnglishRepository.get(context);

        eq("字母数", 26, repo.letters().size());
        eq("主题词数", 80, repo.words().size());
        eq("主题数", 8, repo.themes().size());
        eq("词族数", 20, repo.families().size());
        eq("句型数", 20, repo.sentences().size());

        check("查字母 A", repo.letter("A") != null && "a".equals(repo.letter("A").lower));
        check("查字母小写 a", repo.letter("a") != null);
        check("查词 cat", repo.word("cat") != null);
        check("查词大小写不敏感", repo.word("CAT") != null);

        // 字母名与字母音必须分开且都非空
        int broken = 0;
        for (EnglishRepository.Letter l : repo.letters()) {
            if (l.name.isEmpty() || l.sound.isEmpty() || l.word.isEmpty() || l.emoji.isEmpty()) {
                broken++;
                Log.w(TAG, "FAIL 字母字段残缺: " + l.upper);
            }
            if (l.name.equals(l.sound)) {
                broken++;
                Log.w(TAG, "FAIL 字母名与字母音相同: " + l.upper);
            }
        }
        eq("字母字段完整", 0, broken);

        // 8 个主题各 10 词
        int themeBad = 0;
        for (String theme : repo.themes()) {
            int n = repo.wordsOfTheme(theme).size();
            if (n != 10) {
                themeBad++;
                Log.w(TAG, "FAIL 主题词数异常: " + theme + "=" + n);
            }
        }
        eq("每主题 10 词", 0, themeBad);

        int wordBad = 0;
        for (EnglishRepository.Word w : repo.words()) {
            if (w.ipa.isEmpty() || w.zh.isEmpty() || w.emoji.isEmpty()) {
                wordBad++;
            }
        }
        eq("主题词字段完整", 0, wordBad);

        // 词族：总词数 75，且族名词与词尾一致
        int familyWords = 0;
        int familyBad = 0;
        for (EnglishRepository.Family f : repo.families()) {
            familyWords += f.words.size();
            String rime = f.rime();
            for (int i = 0; i < f.words.size(); i++) {
                if (!f.words.get(i).endsWith(rime)) {
                    familyBad++;
                }
                if (f.onset(i).length() != 1) {
                    familyBad++;
                }
            }
        }
        eq("词族总词数", 75, familyWords);
        eq("词族词尾与首字母", 0, familyBad);

        // 句型填充
        int sentenceBad = 0;
        for (EnglishRepository.Sentence s : repo.sentences()) {
            if (s.filled().contains("{0}") || !s.blank().contains("___")) {
                sentenceBad++;
            }
        }
        eq("句型占位符替换", 0, sentenceBad);
    }

    // ------------------------------------------------------------------
    // 拼音题型
    // ------------------------------------------------------------------

    private static void checkPinyinGenerators(Context context) {
        PinyinRepository repo = PinyinRepository.get(context);
        QuestionEngine engine = new QuestionEngine(new DifficultyController());
        engine.register(new PyReadGenerator(repo));
        engine.register(new PyListenGenerator(repo));
        engine.register(new PyToneGenerator(repo));
        engine.register(new PyBlendGenerator(repo));
        engine.register(new PySplitGenerator(repo));
        engine.register(new PyWholeGenerator(repo));
        engine.register(new PyConfuseGenerator(repo));

        eq("拼音题型数", 7, engine.allGenerators(Subject.PINYIN).size());
        eq("数学池不受拼音影响", 19, engine.allGenerators(Subject.MATH).size());

        // 真实接线层：AppGraph 里注册后数学 19 + 拼音 7，互不污染
        QuestionEngine real = AppGraph.get(context).engine();
        eq("接线层拼音题型", 7, real.allGenerators(Subject.PINYIN).size());
        eq("接线层数学题型", 19, real.allGenerators(Subject.MATH).size());

        for (QuestionGenerator g : engine.allGenerators(Subject.PINYIN)) {
            int bad = 0;
            int latinInSpeech = 0;
            for (int lv = 1; lv <= 5; lv++) {
                SeedRandom rnd = new SeedRandom(7919L * lv + 13);
                for (int i = 0; i < 40; i++) {
                    Question q = g.generate(rnd, lv);
                    Set<String> set = new HashSet<>(q.options);
                    if (q.options.size() != 4) {
                        bad++;
                    }
                    if (set.size() != q.options.size()) {
                        bad++;
                    }
                    if (!q.options.contains(q.answer)) {
                        bad++;
                    }
                    if (q.title == null || q.title.isEmpty()
                            || q.speech == null || q.speech.isEmpty()) {
                        bad++;
                    }
                    // 朗读文本绝不能含拉丁字母：会把 b 念成英文 /biː/
                    if (containsLatin(q.speech)) {
                        latinInSpeech++;
                    }
                }
            }
            eq(g.id() + " 选项质量(5档×40题)", 0, bad);
            eq(g.id() + " 朗读无拼音串", 0, latinInSpeech);
        }

        // 数学池不能漏出拼音题
        QuestionEngine.Session session = engine.sessionWithSeed(20261202999L);
        int leaked = 0;
        for (int i = 0; i < 100; i++) {
            if (engine.next(session, Subject.MATH).genType.startsWith("py_")) {
                leaked++;
            }
        }
        eq("数学随机不出拼音题", 0, leaked);
    }

    private static boolean containsLatin(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 英语题型
    // ------------------------------------------------------------------

    private static void checkEnglishGenerators(Context context) {
        EnglishRepository repo = EnglishRepository.get(context);
        QuestionEngine engine = new QuestionEngine(new DifficultyController());
        engine.register(new EnLetterGenerator(repo));
        engine.register(new EnSoundGenerator(repo));
        engine.register(new EnListenGenerator(repo));
        engine.register(new EnPicwordGenerator(repo));
        engine.register(new EnCvcGenerator(repo));
        engine.register(new EnSightGenerator(repo));

        eq("英语题型数", 6, engine.allGenerators(Subject.ENGLISH).size());
        eq("加英语后数学池仍是 19", 19, engine.allGenerators(Subject.MATH).size());

        QuestionEngine real = AppGraph.get(context).engine();
        eq("接线层英语题型", 6, real.allGenerators(Subject.ENGLISH).size());
        // 四个学科各自的池子必须严格隔离：英语注册进来不能挤掉拼音
        eq("接线层拼音池仍有 7", 7, real.allGenerators(Subject.PINYIN).size());
        eq("接线层数学池仍有 19", 19, real.allGenerators(Subject.MATH).size());

        // 形近字母表：同组必须能互查，且不含自身
        check("形近 b→d,p,q", repo.confusable("b").contains("d")
                && repo.confusable("b").contains("p") && repo.confusable("b").contains("q"));
        check("形近不含自身", !repo.confusable("b").contains("b"));
        check("大写形近 B→D,P", repo.confusable("B").contains("D")
                && repo.confusable("B").contains("P"));
        // 26 个小写 + 26 个大写都必须有形近伙伴，否则大小写配对题会退化成随机干扰
        int lonely = 0;
        for (EnglishRepository.Letter l : repo.letters()) {
            if (repo.confusable(l.lower).isEmpty() || repo.confusable(l.upper).isEmpty()) {
                lonely++;
            }
        }
        eq("缺形近组的字母", 0, lonely);

        for (QuestionGenerator g : engine.allGenerators(Subject.ENGLISH)) {
            int bad = 0;
            int wrongSpeechLang = 0;
            for (int lv = 1; lv <= 5; lv++) {
                SeedRandom rnd = new SeedRandom(104729L * lv + 31);
                for (int i = 0; i < 40; i++) {
                    Question q = g.generate(rnd, lv);
                    Set<String> set = new HashSet<>(q.options);
                    if (q.options.size() != 4
                            || set.size() != q.options.size()
                            || !q.options.contains(q.answer)) {
                        bad++;
                    }
                    if (q.title == null || q.title.isEmpty()
                            || q.speech == null || q.speech.isEmpty()) {
                        bad++;
                    }
                    if (!speechLangOk(q.genType, q.speech)) {
                        wrongSpeechLang++;
                    }
                }
            }
            eq(g.id() + " 选项质量(5档×40题)", 0, bad);
            eq(g.id() + " 播报语言正确", 0, wrongSpeechLang);
        }

        // 字母音题的选项必须都是真实存在的字母音（防止干扰项凭空造音标）
        Set<String> allSounds = new HashSet<>();
        for (EnglishRepository.Letter l : repo.letters()) {
            if (!l.soundIpa.isEmpty()) {
                allSounds.add(l.soundIpa);
            }
        }
        int fakeSound = 0;
        for (int lv = 2; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(3571L * lv + 3);
            for (int i = 0; i < 30; i++) {
                for (String o : engine.generatorOf("en_sound").generate(rnd, lv).options) {
                    if (!allSounds.contains(o)) {
                        fakeSound++;
                    }
                }
            }
        }
        eq("字母音题选项都是真实音标", 0, fakeSound);

        // 大小写配对题的干扰项必须来自形近组，否则「长得像」这个考点就没了
        int weakLetter = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(6151L * lv + 7);
            for (int i = 0; i < 40; i++) {
                Question q = engine.generatorOf("en_letter").generate(rnd, lv);
                int hits = 0;
                for (String o : q.options) {
                    if (repo.confusable(q.answer).contains(o)) {
                        hits++;
                    }
                }
                int need = Math.min(2, repo.confusable(q.answer).size());
                if (hits < need) {
                    weakLetter++;
                }
            }
        }
        eq("大小写题干扰项够形近", 0, weakLetter);

        // 数学池不能漏出英语题
        QuestionEngine.Session session = engine.sessionWithSeed(20261202001L);
        int leaked = 0;
        for (int i = 0; i < 100; i++) {
            if (engine.next(session, Subject.MATH).genType.startsWith("en_")) {
                leaked++;
            }
        }
        eq("数学随机不出英语题", 0, leaked);

        // 英语池也不能漏出数学/拼音题
        int cross = 0;
        for (int i = 0; i < 100; i++) {
            String id = engine.next(session, Subject.ENGLISH).genType;
            if (!id.startsWith("en_")) {
                cross++;
            }
        }
        eq("英语随机只出英语题", 0, cross);

        // TTS 语言判定：英文音色只给纯拉丁文本，含汉字必须走中文
        check("isLatinText(cat)", Speakable.isLatinText("cat"));
        check("isLatinText(B)", Speakable.isLatinText("B"));
        check("isLatinText 中文判否", !Speakable.isLatinText("看看这张图"));
        check("isLatinText 中英混排判否", !Speakable.isLatinText("I 是哪个单词"));
    }

    /**
     * 播报语言是否符合约定：
     * 听力/字母音/字母名必须走英文音色（纯拉丁），
     * 看图选词/拼读/句型必须走中文音色（含汉字）——否则会把答案念出来，或读成中式英语。
     */
    private static boolean speechLangOk(String genType, String speech) {
        switch (genType) {
            case "en_letter":
            case "en_sound":
            case "en_listen":
                return Speakable.isLatinText(speech);
            default:
                return !Speakable.isLatinText(speech);
        }
    }

    // ------------------------------------------------------------------
    // 学科隔离
    // ------------------------------------------------------------------

    private static void checkEngine() {
        QuestionEngine engine = new QuestionEngine(new DifficultyController());
        List<QuestionGenerator> all = engine.allGenerators();

        eq("题型总数", 19, all.size());

        int notMath = 0;
        Set<String> mathIds = new HashSet<>();
        for (QuestionGenerator g : all) {
            mathIds.add(g.id());
            if (g.subject() != Subject.MATH) {
                notMath++;
                Log.w(TAG, "FAIL 既有题型学科不是 MATH: " + g.id() + " -> " + g.subject());
            }
        }
        eq("既有题型默认学科 MATH", 0, notMath);
        eq("数学池=全量", all.size(), engine.allGenerators(Subject.MATH).size());

        check("拼音池为空(未注册)", engine.allGenerators(Subject.PINYIN).isEmpty());
        check("英语池为空(未注册)", engine.allGenerators(Subject.ENGLISH).isEmpty());
        check("识字池为空(未注册)", engine.allGenerators(Subject.LITERACY).isEmpty());

        // 连出 300 题，必须全部落在数学题型内，且不出语言前缀
        QuestionEngine.Session session = engine.sessionWithSeed(20261202001L);
        int leaked = 0;
        int badLevel = 0;
        for (int i = 0; i < 300; i++) {
            Question q = engine.next(session, Subject.MATH);
            if (!mathIds.contains(q.genType)) {
                leaked++;
                Log.w(TAG, "FAIL 数学池漏出题型: " + q.genType);
            }
            if (q.genType.startsWith("py_") || q.genType.startsWith("en_")
                    || q.genType.startsWith("lit_")) {
                leaked++;
                Log.w(TAG, "FAIL 数学池出了语言题: " + q.genType);
            }
            if (q.level < 1 || q.level > 5) {
                badLevel++;
            }
        }
        eq("300 题全部为数学题型", 0, leaked);
        eq("300 题难度区间合法", 0, badLevel);

        // 空学科兜底：不抛异常（P1 注册前调用也不应崩）
        boolean safe;
        try {
            Question q = engine.next(engine.sessionWithSeed(7L), Subject.PINYIN);
            safe = q != null && q.genType != null;
        } catch (Throwable t) {
            safe = false;
            Log.w(TAG, "FAIL 空学科兜底抛异常", t);
        }
        check("空学科兜底不崩溃", safe);

        eq("Subject 反查 pinyin", Subject.PINYIN, Subject.of("pinyin"));
        eq("Subject 反查未知回退 MATH", Subject.MATH, Subject.of("unknown"));
        eq("Subject 反查 null 回退 MATH", Subject.MATH, Subject.of(null));
    }

    // ------------------------------------------------------------------
    // 掌握度
    // ------------------------------------------------------------------

    /**
     * 会话状态序列化（阶段 A1）。
     * <p>
     * 练习中途进程被回收时，整轮题目与已答快照要随 SavedStateHandle 落盘再取回。
     * 这里验证「取回来的还是同一道题」——尤其图形题干（分合树/钟面）是嵌套对象，
     * 漏一个 Serializable 就会在恢复时变成 null，孩子看到的题干直接空白。
     */
    private static void checkSessionSerializable() {
        Question q = new Question("compose", 2, "8 可以分成 3 和几？",
                "8 可以分成 3 和几", Arrays.asList("4", "5"), "5", "3 加 5 等于 8");
        q.composeTree = new Question.ComposeTree(8, 3, 5, Question.ComposeTree.UNKNOWN_RIGHT);
        q.clock = new Question.ClockFace(10, 30);
        q.target = "八";

        Question back = roundTrip(q, Question.class);
        check("会话序列化：题干还原", back != null && "8 可以分成 3 和几？".equals(back.title));
        check("会话序列化：选项还原", back != null && back.options.equals(q.options));
        check("会话序列化：答案还原", back != null && "5".equals(back.answer));
        check("会话序列化：分合树还原",
                back != null && back.composeTree != null && back.composeTree.isValid()
                        && back.composeTree.unknownValue() == 5);
        check("会话序列化：钟面还原",
                back != null && back.clock != null && back.clock.minute == 30);
        check("会话序列化：目标字还原", back != null && "八".equals(back.target));

        ProgressData.AnswerSnapshot snap = new ProgressData.AnswerSnapshot();
        snap.genType = "compose";
        snap.level = 2;
        snap.title = q.title;
        snap.options = new ArrayList<>(q.options);
        snap.answer = q.answer;
        snap.selected = "4";
        snap.correct = false;
        snap.hint = q.hint;
        ProgressData.AnswerSnapshot snapBack =
                roundTrip(snap, ProgressData.AnswerSnapshot.class);
        check("快照序列化：选择与判定还原",
                snapBack != null && "4".equals(snapBack.selected) && !snapBack.correct);
        check("快照序列化：题干还原",
                snapBack != null && q.title.equals(snapBack.title));
    }

    /** Java 序列化往返（仅用于验证 SavedStateHandle 的落盘路径可行）。 */
    private static <T> T roundTrip(T src, Class<T> type) {
        try {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            try (java.io.ObjectOutputStream out = new java.io.ObjectOutputStream(bytes)) {
                out.writeObject(src);
            }
            try (java.io.ObjectInputStream in = new java.io.ObjectInputStream(
                    new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
                return type.cast(in.readObject());
            }
        } catch (Throwable t) {
            Log.e(TAG, "FAIL 序列化往返异常", t);
            return null;
        }
    }

    private static void checkMastery() {
        ProgressData data = new ProgressData();
        long today = 20000L;

        // 第 1 次答对：间隔 1 天
        ProgressData.CharMastery s1 = data.recordChar("日", true, today);
        eq("首答 streak", 1, s1.streak);
        eq("首答 dueDay=today+1", today + 1, s1.dueDay);
        check("首答未掌握", !s1.mastered);

        // 第 2 次：间隔 2 天
        ProgressData.CharMastery s2 = data.recordChar("日", true, today + 1);
        eq("二答 dueDay=today+1+2", today + 3, s2.dueDay);

        // 第 3 次：达到掌握线，间隔 4 天
        ProgressData.CharMastery s3 = data.recordChar("日", true, today + 3);
        eq("三答 streak", 3, s3.streak);
        check("三答已掌握", s3.mastered);
        eq("三答 dueDay=today+3+4", today + 7, s3.dueDay);
        eq("masteredCount=1", 1, data.masteredCount());

        // 答错：清零、取消掌握、当天重排
        ProgressData.CharMastery s4 = data.recordChar("日", false, today + 7);
        eq("答错 streak 清零", 0, s4.streak);
        eq("答错 wrong=1", 1, s4.wrong);
        check("答错取消掌握", !s4.mastered);
        check("答错当天到期", data.isDue("日", today + 7));
        eq("masteredCount 回落", 0, data.masteredCount());

        check("没学过的字不排复习", !data.isDue("月", today));

        // 连续答对 5 次后进入 30 天长间隔
        ProgressData pd = new ProgressData();
        long day = 30000L;
        long lastToday = day;
        for (int i = 0; i < 5; i++) {
            lastToday = day;
            pd.recordChar("山", true, day);
            day = pd.charMastery.get("山").dueDay;
        }
        ProgressData.CharMastery m5 = pd.charMastery.get("山");
        eq("五连对 streak", 5, m5.streak);
        check("五连对已掌握", m5.mastered);
        eq("已掌握后间隔 30 天", 30L, m5.dueDay - lastToday);

        // Gson 往返：掌握度必须完整保留
        ProgressData restored = new Gson().fromJson(new Gson().toJson(pd), ProgressData.class);
        check("Gson 往返非空", restored != null);
        if (restored != null) {
            eq("Gson 往返条目数", pd.charMastery.size(), restored.charMastery.size());
            ProgressData.CharMastery r = restored.charMastery.get("山");
            check("Gson 往返条目存在", r != null);
            if (r != null) {
                eq("Gson 往返 streak", m5.streak, r.streak);
                eq("Gson 往返 dueDay", m5.dueDay, r.dueDay);
                eq("Gson 往返 mastered", m5.mastered, r.mastered);
            }
        }

        // deepCopy 必须独立，改副本不影响原件（后台序列化依赖这一点）
        ProgressData copy = pd.deepCopy();
        copy.recordChar("山", false, day);
        check("deepCopy 独立", pd.charMastery.get("山").mastered);
    }

    // ------------------------------------------------------------------
    // TTS
    // ------------------------------------------------------------------

    private static void checkTtsLocale() {
        boolean found = false;
        for (Method m : TtsManager.class.getDeclaredMethods()) {
            if (!"speak".equals(m.getName())) {
                continue;
            }
            for (Class<?> c : m.getParameterTypes()) {
                if (c == Locale.class) {
                    found = true;
                }
            }
        }
        check("TTS 存在带 Locale 的 speak 重载", found);
    }

    /**
     * S6-3：B/C 档播报脚本字段（12.9 断言 4/5/6/11）。
     * <p>
     * 用真实接线层 generatorOf 逐个生成；B 档允许个别难度回落 A 档（无例字等），
     * 故按"多次生成至少一次命中"断言，既覆盖配方又不因数据边界假失败。
     */
    private static void checkSpeechScripts(Context context) {
        QuestionEngine engine = AppGraph.get(context).engine();

        // 断言 11：Question 四字段存在，默认值等于 A 档单段
        Question def = new Question("probe", 1, "题干", "题干", null, "答案", null);
        check("Question 默认 askSpeech=null", def.askSpeech == null);
        check("Question 默认 contentFirst=true", def.contentFirst);
        check("Question 默认 repeat=false", !def.repeat);
        check("Question 默认 explain=null", def.explain == null);

        // 断言 4：B 档 10 个生成器——askSpeech 非空且 speech 非空
        String[] bTypes = {"py_read", "py_confuse", "py_tone", "py_split", "py_blend",
                "en_letter", "en_sound", "en_sight", "en_cvc", "lit_word"};
        for (String type : bTypes) {
            int asked = 0;
            int generated = 0;
            int emptySpeech = 0;
            for (int lv = 1; lv <= 5; lv++) {
                SeedRandom rnd = new SeedRandom(31337L * lv + type.hashCode());
                for (int i = 0; i < 24; i++) {
                    Question q = engine.generatorOf(type).generate(rnd, lv);
                    if (q == null) {
                        continue;
                    }
                    generated++;
                    if (q.speech == null || q.speech.isEmpty()) {
                        emptySpeech++;
                    }
                    if (q.askSpeech != null && !q.askSpeech.isEmpty()) {
                        asked++;
                    }
                }
            }
            check("B 档脚本已补 " + type, generated > 0 && asked > 0);
            check("B 档 speech 非空 " + type, emptySpeech == 0);
        }

        // 断言 5/6：C 档 4 个——repeat=true（发音播两遍）
        String[] cTypes = {"py_listen", "en_listen", "lit_char", "lit_same"};
        for (String type : cTypes) {
            int repeated = 0;
            int generated = 0;
            for (int lv = 1; lv <= 5; lv++) {
                SeedRandom rnd = new SeedRandom(7919L * lv + type.hashCode());
                for (int i = 0; i < 24; i++) {
                    Question q = engine.generatorOf(type).generate(rnd, lv);
                    if (q == null) {
                        continue;
                    }
                    generated++;
                    if (q.repeat) {
                        repeated++;
                    }
                }
            }
            check("C 档 repeat 已设 " + type, generated > 0 && repeated == generated);
        }

        // 听音题问句：只说「要做什么」，绝不说答案方向的话术。
        // 识字两个不用问句——题干文字已经把任务写在屏幕正中，答案就是被挖的字。
        for (String type : new String[]{"lit_char", "lit_same"}) {
            int withAsk = 0;
            int generated = 0;
            for (int lv = 1; lv <= 5; lv++) {
                SeedRandom rnd = new SeedRandom(7919L * lv + type.hashCode());
                for (int i = 0; i < 24; i++) {
                    Question q = engine.generatorOf(type).generate(rnd, lv);
                    if (q == null) {
                        continue;
                    }
                    generated++;
                    if (q.askSpeech != null && !q.askSpeech.trim().isEmpty()) {
                        withAsk++;
                    }
                }
            }
            check("听音题无冗余问句 " + type, generated > 0 && withAsk == 0);
        }
        // 拼音听音：问句必须有，且不能把答案方向说出来（否则听觉训练失效）
        int pyListenAsked = 0;
        int pyListenTotal = 0;
        boolean pyListenNoLeak = true;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(7919L * lv + "py_listen".hashCode());
            for (int i = 0; i < 24; i++) {
                Question q = engine.generatorOf("py_listen").generate(rnd, lv);
                if (q == null) {
                    continue;
                }
                pyListenTotal++;
                if (q.askSpeech != null && !q.askSpeech.trim().isEmpty()) {
                    pyListenAsked++;
                    // 问句里出现答案字母，等于把答案念出来了（空串必须排除：
                    // contains("") 恒为真）。不查呼读音汉字——整体认读 zi 的
                    // 呼读音就是「字」，与中文问句「哪个字母」撞字属巧合，不是泄题。
                    if (!q.answer.isEmpty() && q.askSpeech.contains(q.answer)) {
                        pyListenNoLeak = false;
                    }
                }
            }
        }
        check("拼音听音有问句", pyListenTotal > 0 && pyListenAsked == pyListenTotal);
        check("拼音听音问句不泄题", pyListenNoLeak);

        // 英语听音：问句必须有。屏幕上那句「🔊 听一听，是哪一个？」只是视觉说明，
        // 孩子背对着屏幕或走神时，只听到「cat … cat」完全不知道要做什么——
        // 实测就是这么反馈的（听音选词只念单词、不念题目）。
        // 顺序也要固定：问句在前、发音在后，否则等于先说答案再提问。
        int enListenAsked = 0;
        int enListenTotal = 0;
        boolean enListenNoLeak = true;
        boolean enListenAskFirst = true;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(7919L * lv + "en_listen".hashCode());
            for (int i = 0; i < 24; i++) {
                Question q = engine.generatorOf("en_listen").generate(rnd, lv);
                if (q == null) {
                    continue;
                }
                enListenTotal++;
                if (q.contentFirst) {
                    enListenAskFirst = false;
                }
                if (q.askSpeech != null && !q.askSpeech.trim().isEmpty()) {
                    enListenAsked++;
                    // 问句里出现被听的那个单词，等于把答案念出来了
                    if (q.speech != null && !q.speech.isEmpty()
                            && q.askSpeech.toLowerCase().contains(q.speech.toLowerCase())) {
                        enListenNoLeak = false;
                    }
                }
            }
        }
        check("英语听音有问句", enListenTotal > 0 && enListenAsked == enListenTotal);
        check("英语听音问句不泄题", enListenNoLeak);
        check("英语听音问句在前", enListenAskFirst);

        // ---- 拼音字母发音走本地真人录音 ----
        // TTS 读单字母 b 是英文 /biː/，与课本呼读音「玻」不是一个音，
        // 因此发音必须来自 res/raw/b.mp3；缺资源就等于这道题没法听。
        check("Question 默认 audioUnit=null", def.audioUnit == null);
        for (String type : new String[]{"py_listen", "py_read"}) {
            int tagged = 0;
            int generated = 0;
            int missingRes = 0;
            for (int lv = 1; lv <= 5; lv++) {
                SeedRandom rnd = new SeedRandom(104729L * lv + type.hashCode());
                for (int i = 0; i < 12; i++) {
                    Question q = engine.generatorOf(type).generate(rnd, lv);
                    if (q == null) {
                        continue;
                    }
                    generated++;
                    if (q.audioUnit == null || q.audioUnit.isEmpty()) {
                        continue;
                    }
                    tagged++;
                    String key = PinyinRepository.audioKeyOf(q.audioUnit);
                    if (context.getResources().getIdentifier(key, "raw",
                            context.getPackageName()) == 0) {
                        missingRes++;
                    }
                }
            }
            check("拼音发音标注齐全 " + type, generated > 0 && tagged == generated);
            check("拼音发音资源齐全 " + type, missingRes == 0);
        }
        check("TTS 支持混排本地音频段", hasMethod(
                "com.kidsmat.app.core.tts.TtsManager", "speakMixed"));
        check("答题页有本地发音解析", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "resolveAudioUnit"));

        // ---- 音标答案不许按拼音朗读 ----
        // 中文 TTS 把 /s/ 里的 s 当拼音声母读成「思」，英文音色读成字母名 /es/，
        // 两种都正好否掉了本题考点（字母音 ≠ 字母名），所以正解段必须整句替换。
        check("音标判定 /s/", Speakable.isIpa("/s/"));
        check("音标判定 /dʒ/", Speakable.isIpa("/dʒ/"));
        check("音标判定排除普通词", !Speakable.isIpa("cat") && !Speakable.isIpa("b"));
        check("单字母 s 照旧拼音化（对照组）", Speakable.plain(context, "s").equals("思"));
        check("音标内字母不被拼音化", !Speakable.plain(context, "/s/").contains("思"));
        check("Question 默认 answerSpeech=null", def.answerSpeech == null);
        int soundTotal = 0;
        int soundNoSentence = 0;
        int soundLeak = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(15485863L * lv + "en_sound".hashCode());
            for (int i = 0; i < 24; i++) {
                Question q = engine.generatorOf("en_sound").generate(rnd, lv);
                if (q == null) {
                    continue;
                }
                soundTotal++;
                if (q.answerSpeech == null || q.answerSpeech.trim().isEmpty()) {
                    soundNoSentence++;
                } else if (q.answerSpeech.contains("/")) {
                    soundLeak++;
                }
            }
        }
        check("字母音题有正解朗读句", soundTotal > 0 && soundNoSentence == 0);
        check("正解朗读句不含音标", soundLeak == 0);

        // ---- 图答案（听音选图）不能念成空引号 ----
        // en_listen 的选项就是 emoji，答案也是 emoji：朗读化会把 emoji 吞掉，
        // 老路径于是念出「正确答案是「」」。现在答案念不出时改说「正确答案就是这张图」。
        check("emoji 朗读化为空（复现根因）", Speakable.plain(context, "🐱").isEmpty());
        check("图答案兜底模板存在", context.getString(R.string.fb_answer_pic).contains("图"));
        int listenPicAnswers = 0;
        int listenTotal = 0;
        for (int lv = 3; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(32452843L * lv + "en_listen".hashCode());
            for (int i = 0; i < 12; i++) {
                Question q = engine.generatorOf("en_listen").generate(rnd, lv);
                if (q == null) {
                    continue;
                }
                listenTotal++;
                if (q.answer != null && Speakable.plain(context, q.answer).isEmpty()) {
                    listenPicAnswers++;
                }
            }
        }
        check("听音选图答案是图（需要兜底 " + listenPicAnswers + "/" + listenTotal + "）",
                listenTotal > 0 && listenPicAnswers > 0);

        // ---- S6-4 四段反馈 + 判定语池 ----
        int[] judges = {
                R.string.fb_judge_1, R.string.fb_judge_2, R.string.fb_judge_3,
                R.string.fb_judge_4, R.string.fb_judge_5
        };
        check("判定语池长度 ≥5", judges.length >= 5);
        // 每条判定语 ≤6 字（0.6s 预算），且 5 条互不相同（同卷不连续重复的必要条件）
        boolean distinct = true;
        boolean shortEnough = true;
        for (int i = 0; i < judges.length; i++) {
            String a = context.getString(judges[i]);
            if (a.length() > 6) {
                shortEnough = false;
            }
            for (int j = i + 1; j < judges.length; j++) {
                if (a.equals(context.getString(judges[j]))) {
                    distinct = false;
                }
            }
        }
        check("判定语每条 ≤6 字", shortEnough);
        check("判定语池 5 条互不相同", distinct);
        // 轮转公式 (n-1)%5：连续 10 题相邻不重复
        boolean noRepeat = true;
        for (int n = 1; n < 10; n++) {
            if ((n - 1) % judges.length == n % judges.length) {
                noRepeat = false;
            }
        }
        check("连续 10 题判定语不相邻重复", noRepeat);
        // 模板资源存在（指认 + 正解两段）
        check("反馈模板「你选的是」存在",
                context.getString(R.string.fb_you_picked, "甲").contains("甲"));
        check("反馈模板「正确答案是」存在",
                context.getString(R.string.fb_answer_is, "乙").contains("乙"));
        // 四段脚本构建器与判定语池字段在答题页就位（反射，防止重构丢失）
        check("答题页有四段脚本构建器", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "buildFeedbackScript"));
        check("答题页有判定语池字段", hasField(
                "com.kidsmat.app.ui.practice.PracticeFragment", "JUDGE_POOL"));
    }

    /** S1：语音总开关 / 语速持久化、令牌调度接口、点读播放器串行化。 */
    private static void checkVoiceSettings(Context context) {
        // 1. 默认开启、默认标准语速（老数据缺字段时 Gson 保留字段初值）
        ProgressData d = new ProgressData();
        check("语音默认开启", d.voiceEnabled);
        eq("语速默认标准", 1, d.voiceRate);

        // 2. deepCopy 带上语音设置，且改副本不影响原件
        d.voiceEnabled = false;
        d.voiceRate = 2;
        ProgressData c = d.deepCopy();
        check("deepCopy 保留语音开关", !c.voiceEnabled);
        eq("deepCopy 保留语速", 2, c.voiceRate);
        c.voiceEnabled = true;
        c.voiceRate = 0;
        check("deepCopy 语音字段独立", !d.voiceEnabled && d.voiceRate == 2);

        // 3. TtsManager 具备 S1 调度接口
        java.util.Set<String> methods = new java.util.HashSet<>();
        for (Method m : TtsManager.class.getDeclaredMethods()) {
            methods.add(m.getName());
        }
        check("TTS 有 warmUp 预热", methods.contains("warmUp"));
        check("TTS 有同步 stop", methods.contains("stop"));
        check("TTS 有 cancelAll 清场", methods.contains("cancelAll"));
        check("TTS 有语音开关读取", methods.contains("isVoiceEnabled"));
        check("TTS 有令牌安装", methods.contains("installToken"));

        // 3.1 页面归属停播 + 预置欢迎语
        // 这是「进入四个乐园没声音」的回归点：旧页面在 onDestroyView 里无条件 cancelAll，
        // 会把新页面刚开口的欢迎语掐掉；欢迎语改成本地预置音频后也不再依赖网络合成。
        check("TTS 有页面归属停播", methods.contains("stopPage"));
        check("TTS 有预置音频播报", methods.contains("speakRaw"));
        check("页面语音收尾有 stop", hasMethod("com.kidsmat.app.core.ui.PageVoice", "stop"));

        // 3.2 S6-1 内核：朗读化转换器（12.9 断言 1/2/3）
        String mathPlain = Speakable.plain("8 + 2 = 10");
        check("朗读化去数学符号", !mathPlain.contains("+") && !mathPlain.contains("="));
        String emojiPlain = Speakable.plain("🐱 是哪个单词？");
        check("朗读化去 emoji", !emojiPlain.contains("🐱"));
        check("朗读化去带调拼音", !Speakable.plain("读 yuè").contains("yuè"));
        check("朗读化填空转什么", Speakable.plain("I ___ a cat").contains("什么"));
        check("英文段不转换", Speakable.plain("cat").equals("cat"));
        check("拉丁判定下沉 Speakable", Speakable.isLatinText("cat")
                && !Speakable.isLatinText("看看这张图"));

        // 3.3 S6-1 内核：两级通道 + 序列播报接口（12.9 断言 10/12）
        check("TTS 有 UI 通道播报", methods.contains("speakUi"));
        check("TTS 有序列播报", methods.contains("speakScript"));
        check("TTS 有重复播报", methods.contains("speakRepeated"));
        check("TTS 有整段时长", methods.contains("lastDurationMs"));
        check("SpeakToken 带通道字段", hasField(
                "com.kidsmat.app.core.tts.TtsManager$SpeakToken", "channel"));
        check("SpeakToken 带脚本字段", hasField(
                "com.kidsmat.app.core.tts.TtsManager$SpeakToken", "script"));

        // 3.4 S6-2 答题页 Phase 状态机（12.9 断言 9 的运行时替代表）
        check("TTS 有 owner+onDone 播报", methodCount("com.kidsmat.app.core.tts.TtsManager",
                "speak") >= 4);
        check("答题页有 Phase 状态机", enumExists("com.kidsmat.app.ui.practice.PracticeFragment$Phase"));
        check("答题页有 advanceGuard 引用", hasField(
                "com.kidsmat.app.ui.practice.PracticeFragment", "advanceGuard"));
        check("答题页有唯一推进出口", hasMethod("com.kidsmat.app.ui.practice.PracticeFragment",
                "advance"));
        check("答题页有跳过入口", hasMethod("com.kidsmat.app.ui.practice.PracticeFragment",
                "skipFeedback"));
        // 12.12.13 真机缺陷修复：连点穿透 / 反馈被掐断 / 播放器过期回调
        check("答题页有切题输入冷却窗", hasField(
                "com.kidsmat.app.ui.practice.PracticeFragment", "inputLockUntil"));
        check("答题页有推进硬上限", hasField(
                "com.kidsmat.app.ui.practice.PracticeFragment", "guardHardDeadline"));
        check("TTS 有在播查询", hasMethod("com.kidsmat.app.core.tts.TtsManager", "isBusy"));
        check("TTS 有播放代次校验", hasField(
                "com.kidsmat.app.core.tts.TtsManager", "playGen"));
        // 12.12.14 题干脚本闭环：askSpeech 两段 / repeat 两遍 / 英文段静音标志
        check("TTS 有脚本静音标志", hasMethod(
                "com.kidsmat.app.core.tts.TtsManager", "lastScriptSilent"));
        int[] welcomes = {R.raw.welcome_home, R.raw.welcome_math, R.raw.welcome_lit,
                R.raw.welcome_pinyin, R.raw.welcome_english};
        String[] welcomeNames = {"首页", "数学", "识字", "拼音", "英语"};
        for (int i = 0; i < welcomes.length; i++) {
            check("欢迎语已打包 " + welcomeNames[i], rawExists(context, welcomes[i]));
            long ms = rawDurationMs(context, welcomes[i]);
            check("欢迎语时长足够 " + welcomeNames[i] + "(" + ms + "ms)", ms >= 1200);
        }

        // 4. 点读播放器仍提供播放/停止入口，且不破坏既有调用
        java.util.Set<String> playerMethods = new java.util.HashSet<>();
        for (Method m : com.kidsmat.app.core.tts.pinyin.PinyinAudioPlayer.class
                .getDeclaredMethods()) {
            playerMethods.add(m.getName());
        }
        check("点读播放器有 playUnit", playerMethods.contains("playUnit"));
        check("点读播放器有 playGroup", playerMethods.contains("playGroup"));
        check("点读播放器有 stop", playerMethods.contains("stop"));
    }

    // ------------------------------------------------------------------
    // 识字索引（P3）
    // ------------------------------------------------------------------

    /**
     * 字卡详情页的数据全来自 {@link LitDataRepository#charInfo} 这一份聚合索引。
     * 这里校验索引本身：拼音覆盖、同音/形近互查、首字母分桶、详情可组装。
     */
    private static void checkLiteracy(Context context) {
        LitDataRepository repo = LitDataRepository.get(context);

        eq("千字库字数", 1000, repo.bank().size());
        eq("形近字组数", 105, repo.confusions().size());

        // 1. 千字库里每个字都能组出详情（拼音是详情页的必要字段）
        int noPinyin = 0;
        int noInfo = 0;
        for (LitDataRepository.BankChar c : repo.bank()) {
            LitDataRepository.CharInfo info = repo.charInfo(c.zi);
            if (info == null) {
                noInfo++;
            } else if (info.pinyin.isEmpty()) {
                noPinyin++;
            }
        }
        eq("千字库字都有聚合条目", 0, noInfo);
        eq("千字库字都有拼音", 0, noPinyin);

        // 2. 首字母分桶：每种字母的桶加起来必须等于 1000，不能漏字也不能重复
        int bucketTotal = 0;
        boolean allLettersLegal = true;
        for (java.util.Map.Entry<Character, List<String>> e : repo.initialIndex().entrySet()) {
            if (e.getKey() < 'a' || e.getKey() > 'z') {
                allLettersLegal = false;
            }
            bucketTotal += e.getValue().size();
        }
        eq("首字母分桶总和 = 千字库字数", 1000, bucketTotal);
        check("首字母分桶只有 a~z", allLettersLegal);
        // I / U / V 在汉语拼音里不作声母，桶应当为空
        eq("I 桶为空", 0, repo.initialCount('i'));
        eq("U 桶为空", 0, repo.initialCount('u'));
        eq("V 桶为空", 0, repo.initialCount('v'));

        // 3. 拼音工具
        eq("去声调 rì→ri", "ri", LitDataRepository.plainPinyin("rì"));
        eq("去声调 zhōng→zhong", "zhong", LitDataRepository.plainPinyin("zhōng"));
        eq("首字母 zhōng→z", 'z', LitDataRepository.initial("zhōng"));
        eq("零声母 ài→a", 'a', LitDataRepository.initial("ài"));
        eq("轻声无调号", "轻声", LitDataRepository.toneName("de"));
        eq("一声 mā", "第一声", LitDataRepository.toneName("mā"));
        eq("二声 rén", "第二声", LitDataRepository.toneName("rén"));
        eq("三声 nǐ", "第三声", LitDataRepository.toneName("nǐ"));
        eq("四声 rì", "第四声", LitDataRepository.toneName("rì"));

        // 4. 同音字：不能包含自己，且拼音必须相同
        LitDataRepository.CharInfo shi = repo.charInfo("十");
        check("「十」有同音字", shi != null && !shi.homophones.isEmpty());
        check("「十」的同音字不含自己", shi != null && !shi.homophones.contains("十"));
        boolean samePinyin = true;
        if (shi != null) {
            for (String other : shi.homophones) {
                LitDataRepository.CharInfo o = repo.charInfo(other);
                if (o == null || !o.pinyin.equals(shi.pinyin)) {
                    samePinyin = false;
                }
            }
        }
        check("同音字拼音一致", samePinyin);

        // 5. 形近组：组内任意一个字的详情里都能找到同组的其他字
        boolean mutual = true;
        int badGroup = 0;
        for (LitDataRepository.Confusion c : repo.confusions()) {
            if (c.group.size() < 2 || c.tip.isEmpty()) {
                badGroup++;
                continue;
            }
            for (String zi : c.group) {
                LitDataRepository.CharInfo info = repo.charInfo(zi);
                if (info == null || !info.confusions.contains(c)) {
                    mutual = false;
                }
            }
        }
        eq("形近组结构完整", 0, badGroup);
        check("形近组双向可达", mutual);
        LitDataRepository.CharInfo mu = repo.charInfo("目");
        check("「目」的形近组含「日」",
                mu != null && mu.confusions.get(0).others("目").contains("日"));

        // 6. 主题 / 字族 / 象形 / 偏旁都能并入详情
        int themeNoPinyin = 0;
        for (LitDataRepository.Theme t : repo.themes()) {
            for (LitDataRepository.Branch b : t.branches) {
                for (LitDataRepository.Word w : b.words) {
                    LitDataRepository.CharInfo info = repo.charInfo(w.zi);
                    if (info == null || info.pinyin.isEmpty()) {
                        themeNoPinyin++;
                    }
                }
            }
        }
        eq("主题字都有拼音", 0, themeNoPinyin);
        check("象形字带演变数据", repo.charInfo("日") != null
                && repo.charInfo("日").evolution != null);
        check("字族成员带字族数据", repo.charInfo("清") != null
                && repo.charInfo("清").family != null);
        check("偏旁组员带偏旁标签", repo.charInfo("河") != null
                && repo.charInfo("河").radicalLabels.contains("氵"));
        check("库外的字也能打开详情", repo.charInfo("清") != null
                && !repo.charInfo("清").pinyin.isEmpty());

        // 7. 多音字读音修正
        eq("「万」按常用读音 wàn", "wàn", repo.bankChar("万").pinyin);
        eq("「正」按常用读音 zhèng", "zhèng", repo.bankChar("正").pinyin);

        // 8. 不存在的字不能编造详情
        check("未知字返回 null", repo.charInfo("龘") == null);

        // 9. 千字库筛选 tab：每个常驻筛选项都必须配文案。
        //    以前 filterOrder 和 labels 是两套平行数组，加筛选项忘配文案时
        //    buildContent 数组越界崩溃（实测进字详情再返回必崩）。
        //    现在文案绑在枚举上，这里反射校验 labelRes 非 0，防再次漏配。
        try {
            Class<?> filterCls = Class.forName(
                    "com.kidsmat.app.ui.literacy.CharBankFragment$Filter");
            Object[] filters = filterCls.getEnumConstants();
            java.lang.reflect.Field label = filterCls.getDeclaredField("labelRes");
            label.setAccessible(true);
            int missingLabel = 0;
            for (Object f : filters) {
                String name = ((Enum<?>) f).name();
                if (!"INITIAL".equals(name) && label.getInt(f) == 0) {
                    missingLabel++;
                }
            }
            eq("千字库筛选 tab 文案齐全", 0, missingLabel);
        } catch (Exception e) {
            check("千字库筛选 tab 结构可反射校验", false);
        }

        // 10. 字卡听读音：字/拼音始终读，组词/例句/字族/同音/形近有内容才读，顺序固定
        LitDataRepository.CharInfo ri = repo.charInfo("日");
        if (ri != null) {
            List<String> parts = com.kidsmat.app.ui.literacy.CharDetailFragment.speakParts(ri);
            check("字卡播报首段是字和拼音", !parts.isEmpty() && parts.get(0).startsWith("日"));
            boolean hasWords = !com.kidsmat.app.ui.literacy.CharDetailFragment.wordsOf(ri).isEmpty();
            boolean hasSentence = ri.sentence != null && !ri.sentence.isEmpty();
            boolean hasFamily = !com.kidsmat.app.ui.literacy.CharDetailFragment.familyCharsOf(ri, "日").isEmpty();
            boolean hasHomophone = !com.kidsmat.app.ui.literacy.CharDetailFragment.homophoneCharsOf(ri).isEmpty();
            boolean hasConfusable = !com.kidsmat.app.ui.literacy.CharDetailFragment
                    .confusableCharsOf(ri, "日").isEmpty();
            int expected = 1 + (hasWords ? 1 : 0) + (hasSentence ? 1 : 0)
                    + (hasFamily ? 1 : 0) + (hasHomophone ? 1 : 0) + (hasConfusable ? 1 : 0);
            eq("字卡播报段数=有内容的区块数", expected, parts.size());
            check("字卡播报组词段带引导词", !hasWords || containsPrefix(parts, "组词，"));
            check("字卡播报例句段带引导词", !hasSentence || containsPrefix(parts, "例句，"));
            check("字卡播报字族段带引导词", !hasFamily || containsPrefix(parts, "字族，"));
            check("字卡播报同音段带引导词", !hasHomophone || containsPrefix(parts, "同音，"));
            check("字卡播报形近段带引导词", !hasConfusable || containsPrefix(parts, "形近，"));
        }
        // 用确定有同音字的「十」验证：有同音内容时播报串里一定出现同音段，
        // 而不是空断言（「日」未必有同音字）
        LitDataRepository.CharInfo shi10 = repo.charInfo("十");
        if (shi10 != null && !com.kidsmat.app.ui.literacy.CharDetailFragment.homophoneCharsOf(shi10).isEmpty()) {
            check("有同音字时播报含同音段", containsPrefix(
                    com.kidsmat.app.ui.literacy.CharDetailFragment.speakParts(shi10), "同音，"));
        }
    }

    /** parts 中是否有以 prefix 开头的段。 */
    private static boolean containsPrefix(List<String> parts, String prefix) {
        for (String p : parts) {
            if (p.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 识字题型（P4）
    // ------------------------------------------------------------------

    private static void checkLitGenerators(Context context) {
        LitDataRepository repo = LitDataRepository.get(context);
        QuestionEngine engine = new QuestionEngine(new DifficultyController());
        engine.register(new LitCharGenerator(repo));
        engine.register(new LitPinyinGenerator(repo));
        engine.register(new LitSameGenerator(repo));
        engine.register(new LitWordGenerator(repo));
        engine.register(new LitRadicalGenerator(repo));
        engine.register(new LitEvoGenerator(repo));
        engine.register(new LitAntonymGenerator(repo));
        engine.register(new LitStrokeGenerator(repo));

        eq("识字题型数", 8, engine.allGenerators(Subject.LITERACY).size());
        eq("加识字后数学池仍是 19", 19, engine.allGenerators(Subject.MATH).size());

        QuestionEngine real = AppGraph.get(context).engine();
        eq("接线层识字题型", 8, real.allGenerators(Subject.LITERACY).size());
        eq("接线层拼音池仍有 7", 7, real.allGenerators(Subject.PINYIN).size());
        eq("接线层英语池仍有 6", 6, real.allGenerators(Subject.ENGLISH).size());

        for (QuestionGenerator g : engine.allGenerators(Subject.LITERACY)) {
            int bad = 0;
            int noTarget = 0;
            int latinSpeech = 0;
            for (int lv = 1; lv <= 5; lv++) {
                SeedRandom rnd = new SeedRandom(104729L * lv + 97);
                for (int i = 0; i < 40; i++) {
                    Question q = g.generate(rnd, lv);
                    if (q == null) {
                        bad++;
                        continue;
                    }
                    Set<String> set = new HashSet<>(q.options);
                    if (q.options.size() != 4
                            || set.size() != q.options.size()
                            || !q.options.contains(q.answer)) {
                        bad++;
                    }
                    if (q.title == null || q.title.isEmpty()
                            || q.speech == null || q.speech.isEmpty()) {
                        bad++;
                    }
                    // 被考的字必须挂在 target 上，否则答题页记不了掌握度
                    if (q.target == null || q.target.isEmpty()) {
                        noTarget++;
                    }
                    // 识字题是中文题：朗读里出现拉丁字母说明把拼音串丢给了 TTS
                    if (containsLatin(q.speech)) {
                        latinSpeech++;
                    }
                }
            }
            eq(g.id() + " 选项质量(5档×40题)", 0, bad);
            eq(g.id() + " 都带 target", 0, noTarget);
            eq(g.id() + " 朗读无拼音串", 0, latinSpeech);
        }

        // 拼音题：选项必须是真实存在的读音（有字这么读），不能凭空造一个
        int fakePinyin = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(8017L * lv + 5);
            for (int i = 0; i < 40; i++) {
                Question q = engine.generatorOf("lit_pinyin").generate(rnd, lv);
                for (String o : q.options) {
                    if (!repo.isRealPinyin(o)) {
                        fakePinyin++;
                    }
                }
            }
        }
        eq("读音题选项都是真实拼音", 0, fakePinyin);

        // 例句挖空题的答错反馈：例句自带「。」，外层再补一个会念成「小草绿绿的。。」
        int doubleEnd = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(9113L * lv + 7);
            for (int i = 0; i < 40; i++) {
                Question q = engine.generatorOf("lit_word").generate(rnd, lv);
                if (q == null || q.explain == null || q.explain.isEmpty()) {
                    continue;
                }
                if (q.explain.contains("。。") || q.explain.contains("！。")
                        || q.explain.contains("。！")) {
                    doubleEnd++;
                }
            }
        }
        eq("例句题反馈不重复句末标点", 0, doubleEnd);

        // 同音辨字：题干必须挖空，且答案是同音字之一
        int sameBad = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(3571L * lv + 11);
            for (int i = 0; i < 30; i++) {
                Question q = engine.generatorOf("lit_same").generate(rnd, lv);
                if (!q.title.contains("□")) {
                    sameBad++;
                }
                LitDataRepository.CharInfo ci = repo.charInfo(q.target);
                if (ci == null || !ci.pinyin.equals(repo.charInfo(q.answer).pinyin)) {
                    sameBad++;
                }
            }
        }
        eq("同音题挖空且同音", 0, sameBad);

        // 数笔画：答案必须与数据一致，不能是编出来的数字
        int strokeBad = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(6151L * lv + 13);
            for (int i = 0; i < 30; i++) {
                Question q = engine.generatorOf("lit_stroke").generate(rnd, lv);
                int expect = repo.strokeOf(q.target);
                if (expect <= 0 || !String.valueOf(expect).equals(q.answer)) {
                    strokeBad++;
                }
            }
        }
        eq("数笔画答案与数据一致", 0, strokeBad);

        // 反义词：答案不能等于被考的字，且两个字的读音都存在
        int antonymBad = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(7919L * lv + 17);
            for (int i = 0; i < 30; i++) {
                Question q = engine.generatorOf("lit_antonym").generate(rnd, lv);
                if (q.answer.equals(q.target) || repo.charInfo(q.answer) == null) {
                    antonymBad++;
                }
            }
        }
        eq("反义词题答案合法", 0, antonymBad);

        // 偏旁题：干扰项不能和答案同组，否则有两个正确答案
        int radicalBad = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(2027L * lv + 19);
            for (int i = 0; i < 20; i++) {
                Question q = engine.generatorOf("lit_radical").generate(rnd, lv);
                for (String o : q.options) {
                    if (o.equals(q.answer)) {
                        continue;
                    }
                    if (sameRadicalGroup(repo, q.target, o)) {
                        radicalBad++;
                    }
                }
            }
        }
        eq("偏旁题干扰项不同组", 0, radicalBad);

        // 学科隔离：识字池只出 lit_*，数学池不出识字题
        QuestionEngine.Session session = engine.sessionWithSeed(20261203101L);
        int cross = 0;
        for (int i = 0; i < 100; i++) {
            if (!engine.next(session, Subject.LITERACY).genType.startsWith("lit_")) {
                cross++;
            }
        }
        eq("识字随机只出识字题", 0, cross);
        int leaked = 0;
        for (int i = 0; i < 100; i++) {
            if (engine.next(session, Subject.MATH).genType.startsWith("lit_")) {
                leaked++;
            }
        }
        eq("数学随机不出识字题", 0, leaked);
    }

    /** 两个字是否属于同一个偏旁组。 */
    private static boolean sameRadicalGroup(LitDataRepository repo, String a, String b) {
        for (LitDataRepository.Radical r : repo.radicals()) {
            if (r.chars.contains(a) && r.chars.contains(b)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 识字闯关与掌握度（P4）
    // ------------------------------------------------------------------

    private static void checkLitLevels(Context context) {
        LitDataRepository repo = LitDataRepository.get(context);
        QuestionEngine engine = new QuestionEngine(new DifficultyController());
        engine.register(new LitCharGenerator(repo));
        engine.register(new LitPinyinGenerator(repo));
        engine.register(new LitSameGenerator(repo));
        engine.register(new LitWordGenerator(repo));
        engine.register(new LitRadicalGenerator(repo));
        engine.register(new LitEvoGenerator(repo));
        engine.register(new LitAntonymGenerator(repo));
        engine.register(new LitStrokeGenerator(repo));

        // 1. 关卡数据：10 关 × 20 字，200 字不重复
        eq("关卡数", 10, repo.levels().size());
        eq("关卡字总数", 200, repo.totalLevelChars());
        int badLevel = 0;
        Set<String> all = new HashSet<>();
        for (LitDataRepository.Level l : repo.levels()) {
            if (l.chars.size() != 20 || l.title.isEmpty() || l.emoji.isEmpty()) {
                badLevel++;
                Log.w(TAG, "FAIL 关卡数据残缺: " + l.index + " 字数=" + l.chars.size());
            }
            for (String zi : l.chars) {
                if (!all.add(zi)) {
                    badLevel++;
                    Log.w(TAG, "FAIL 关卡字重复: " + zi);
                }
                if (repo.levelOf(zi) != l.index) {
                    badLevel++;
                }
                if (repo.charInfo(zi) == null || repo.charInfo(zi).pinyin.isEmpty()) {
                    badLevel++;
                    Log.w(TAG, "FAIL 关卡字没有读音: " + zi);
                }
                // 挖空题依赖「组词包含该字本身」
                String word = repo.wordContaining(zi);
                if (word == null || !word.contains(zi)) {
                    badLevel++;
                    Log.w(TAG, "FAIL 关卡字没有可用组词: " + zi);
                }
            }
        }
        eq("关卡数据自洽", 0, badLevel);
        eq("关卡字去重后仍是 200", 200, all.size());
        eq("第 1 关 20 字", 20, repo.charsOfLevel(1).size());
        eq("第 10 关 20 字", 20, repo.charsOfLevel(10).size());
        eq("learnedBefore(1) 为空", 0, repo.learnedBefore(1).size());
        eq("learnedBefore(3) 有 40 字", 40, repo.learnedBefore(3).size());
        eq("levelOf 库外字为 0", 0, repo.levelOf("清"));

        // 2. 出题：一关 8 题，target 必须落在本关或已学过的字里
        int outOfScope = 0;
        int emptyLevel = 0;
        for (int lv = 1; lv <= 10; lv++) {
            SeedRandom rnd = new SeedRandom(2026120300L + lv * 37L);
            List<Question> qs = LitLevelPlan.forLevel(engine, rnd, repo, lv, 8);
            if (qs.size() != 8) {
                emptyLevel++;
                Log.w(TAG, "FAIL 第 " + lv + " 关只出了 " + qs.size() + " 题");
            }
            Set<String> allowed = new HashSet<>(repo.charsOfLevel(lv));
            allowed.addAll(repo.learnedBefore(lv));
            for (Question q : qs) {
                if (q.target == null || !allowed.contains(q.target)) {
                    outOfScope++;
                    Log.w(TAG, "FAIL 第 " + lv + " 关出了范围外的字: " + q.target);
                }
            }
        }
        eq("10 关各出 8 题", 0, emptyLevel);
        eq("闯关题不越界", 0, outOfScope);

        // 3. 单字练习：5 题都问同一个字，且题型不全相同
        List<Question> five = LitLevelPlan.forChar(engine,
                new SeedRandom(20261203999L), repo, "日", 5);
        eq("单字练一练 5 题", 5, five.size());
        int wrongTarget = 0;
        Set<String> types = new HashSet<>();
        for (Question q : five) {
            if (!"日".equals(q.target)) {
                wrongTarget++;
            }
            types.add(q.genType);
        }
        eq("练一练都问同一个字", 0, wrongTarget);
        check("练一练题型至少 4 种", types.size() >= 4);

        // 4. 复习队列：答错的字当天到期，答对后按 1/2/4 天递增
        ProgressData data = new ProgressData();
        long today = ProgressData.dayIndex(System.currentTimeMillis());
        data.recordChar("日", false, today);
        check("答错的字当天到期", data.isDue("日", today));
        eq("到期队列 1 个字", 1, data.dueCount());
        data.recordChar("日", true, today);
        check("答对后今天不再到期", !data.isDue("日", today));
        eq("答对后到期队列清空", 0, data.dueCount());

        // 5. 掌握度统计只数 200 个关卡字，库外的字不算进分母
        ProgressData m = new ProgressData();
        for (int i = 0; i < 3; i++) {
            m.recordChar("日", true, today + i);
        }
        eq("已掌握 1 个字", 1, LitLevelPlan.masteredInLevels(m, repo));
        eq("第 1 关已掌握 1 个字", 1, LitLevelPlan.masteredInLevel(m, repo, 1));
        for (int i = 0; i < 3; i++) {
            m.recordChar("清", true, today + i);
        }
        eq("库外字不计入 200", 1, LitLevelPlan.masteredInLevels(m, repo));

        // 6. 解锁：第 1 关常开，第 2 关要第 1 关至少 1 星
        ProgressData unlock = new ProgressData();
        check("第 1 关默认解锁", LitLevelPlan.unlocked(unlock, 1));
        check("第 2 关默认锁定", !LitLevelPlan.unlocked(unlock, 2));
        LitLevelPlan.recordStars(unlock, 1, 1);
        check("1 星后第 2 关解锁", LitLevelPlan.unlocked(unlock, 2));
        check("第 3 关仍需第 2 关", !LitLevelPlan.unlocked(unlock, 3));
        LitLevelPlan.recordStars(unlock, 1, 3);
        eq("星星取历史最高", 3, LitLevelPlan.stars(unlock, 1));
        LitLevelPlan.recordStars(unlock, 1, 1);
        eq("重玩低星不覆盖高星", 3, LitLevelPlan.stars(unlock, 1));
        eq("下一关指向第 2 关", 2, LitLevelPlan.nextLevel(unlock));
        // 数学关卡的键与识字互不干扰
        unlock.levelStars.put("level_1", 3);
        eq("识字星星不受数学影响", 3, LitLevelPlan.stars(unlock, 1));
        check("识字键与数学键不同", !LitLevelPlan.key(1).equals("level_1"));
    }

    // ------------------------------------------------------------------
    // 布局与遥控器焦点链（P5）
    // ------------------------------------------------------------------

    /** 五个入口页 + 学习报告页：全部有遥控器焦点链要验。 */
    /**
     * 练习出题规划：专项与每日练习都必须是「一次出满的题库」。
     * <p>
     * 早期专项训练是逐题实时生成、没有终点：进度只有「已做第 N 题」，
     * 没有结算页，复盘记录也写不出来。改为 {[@code planFocus]} 后，
     * 这里守住三条约束：题量等于 10、题型全是所选专项、难度整轮固定。
     */
    /** 数学闯关：10 关难度映射单调不倒退、seed 唯一、每关出题合法。 */
    private static void checkMathLevels(Context context) {
        eq("数学闯关总数", 10, SubjectLevelPlan.LEVEL_COUNT);
        eq("数学进度键兼容老存档", "level_1", SubjectLevelPlan.key(Subject.MATH, 1));

        int wrongMapping = 0;
        int notMonotonic = 0;
        int outOfRange = 0;
        int prev = 0;
        java.util.Set<Long> seeds = new java.util.HashSet<>();
        for (int i = 1; i <= SubjectLevelPlan.LEVEL_COUNT; i++) {
            int d = SubjectLevelPlan.difficultyOf(i);
            if (d != (i + 1) / 2) {
                wrongMapping++;
            }
            if (d < 1 || d > DifficultyController.MAX_LEVEL) {
                outOfRange++;
            }
            if (d < prev) {
                notMonotonic++;
            }
            prev = d;
            seeds.add(SubjectLevelPlan.seedBase(Subject.MATH, i));
        }
        eq("关卡难度映射=每档2关", 0, wrongMapping);
        eq("关卡难度不越界", 0, outOfRange);
        eq("关卡难度单调不减", 0, notMonotonic);
        eq("关卡基准 seed 全不同", SubjectLevelPlan.LEVEL_COUNT, seeds.size());
        check("重进同关换 seed",
                SubjectLevelPlan.freshSeed(Subject.MATH, 1)
                        != SubjectLevelPlan.freshSeed(Subject.MATH, 1));
        check("末关无下一关", !SubjectLevelPlan.hasNext(SubjectLevelPlan.LEVEL_COUNT));

        // 每关实际出题：难度必须落在映射值、题干非空、选项含答案
        QuestionEngine engine = AppGraph.get(context).engine();
        int wrongLevel = 0;
        int badQuestion = 0;
        for (int i = 1; i <= SubjectLevelPlan.LEVEL_COUNT; i++) {
            int d = SubjectLevelPlan.difficultyOf(i);
            SeedRandom rnd = new SeedRandom(SubjectLevelPlan.seedBase(Subject.MATH, i));
            for (int n = 0; n < 8; n++) {
                List<QuestionGenerator> math = engine.allGenerators(Subject.MATH);
                List<QuestionGenerator> usable = new ArrayList<>();
                for (QuestionGenerator g : math) {
                    if (!g.id().startsWith("scene_")) {
                        usable.add(g);
                    }
                }
                if (usable.isEmpty()) {
                    break;
                }
                QuestionGenerator g = usable.get(rnd.nextInt(usable.size()));
                Question q = g.generate(rnd, d);
                boolean answerOk = q == null || q.answer == null || q.answer.isEmpty()
                        ? false : (q.options.isEmpty() || q.options.contains(q.answer));
                if (q == null || q.title == null || q.title.isEmpty() || !answerOk) {
                    badQuestion++;
                    continue;
                }
                if (q.level != d) {
                    wrongLevel++;
                }
            }
        }
        eq("闯关出题难度=映射值", 0, wrongLevel);
        eq("闯关出题合法", 0, badQuestion);
    }

    private static void checkLangLevels(Context context) {
        eq("语言闯关总数", 10, SubjectLevelPlan.LEVEL_COUNT);
        check("拼音英语进度键不同", !SubjectLevelPlan.key(Subject.PINYIN, 1)
                .equals(SubjectLevelPlan.key(Subject.ENGLISH, 1)));

        QuestionEngine engine = AppGraph.get(context).engine();
        Subject[] subjects = {Subject.PINYIN, Subject.ENGLISH};
        for (Subject subject : subjects) {
            String name = subject == Subject.PINYIN ? "拼音" : "英语";
            int wrongMapping = 0;
            int notMonotonic = 0;
            int outOfRange = 0;
            int prev = 0;
            java.util.Set<String> keys = new java.util.HashSet<>();
            java.util.Set<Long> seeds = new java.util.HashSet<>();
            for (int i = 1; i <= SubjectLevelPlan.LEVEL_COUNT; i++) {
                int d = SubjectLevelPlan.difficultyOf(i);
                if (d != (i + 1) / 2) {
                    wrongMapping++;
                }
                if (d < 1 || d > DifficultyController.MAX_LEVEL) {
                    outOfRange++;
                }
                if (d < prev) {
                    notMonotonic++;
                }
                prev = d;
                keys.add(SubjectLevelPlan.key(subject, i));
                seeds.add(SubjectLevelPlan.seedBase(subject, i));
            }
            eq(name + "关卡难度映射", 0, wrongMapping);
            eq(name + "关卡难度不越界", 0, outOfRange);
            eq(name + "关卡难度单调不减", 0, notMonotonic);
            eq(name + "进度键全不同", SubjectLevelPlan.LEVEL_COUNT, keys.size());
            eq(name + "基准 seed 全不同", SubjectLevelPlan.LEVEL_COUNT, seeds.size());
            check(name + "重进同关换 seed",
                    SubjectLevelPlan.freshSeed(subject, 1) != SubjectLevelPlan.freshSeed(subject, 1));
            check(name + "末关无下一关",
                    !SubjectLevelPlan.hasNext(SubjectLevelPlan.LEVEL_COUNT));

            // 解锁 / 星数取最高 / 全三星回第 1 关
            ProgressData data = new ProgressData();
            check(name + "第1关解锁", SubjectLevelPlan.unlocked(data, subject, 1));
            check(name + "第2关初始锁定", !SubjectLevelPlan.unlocked(data, subject, 2));
            SubjectLevelPlan.recordStars(data, subject, 1, 2);
            SubjectLevelPlan.recordStars(data, subject, 1, 1);
            eq(name + "星数取历史最高", 2, SubjectLevelPlan.stars(data, subject, 1));
            check(name + "得星后解锁下一关", SubjectLevelPlan.unlocked(data, subject, 2));
            for (int i = 1; i <= SubjectLevelPlan.LEVEL_COUNT; i++) {
                SubjectLevelPlan.recordStars(data, subject, i, 3);
            }
            eq(name + "全三星焦点回第1关", 1, SubjectLevelPlan.nextLevel(data, subject));

            // 每关实际出题：题干非空、选项题答案在选项里
            List<QuestionGenerator> pool = engine.allGenerators(subject);
            check(name + "题型已装配", !pool.isEmpty());
            int badQuestion = 0;
            SeedRandom rnd = new SeedRandom(SubjectLevelPlan.seedBase(subject, 1));
            for (int n = 0; n < 8 && !pool.isEmpty(); n++) {
                QuestionGenerator g = pool.get(rnd.nextInt(pool.size()));
                Question q = g.generate(rnd, SubjectLevelPlan.difficultyOf(1));
                boolean answerOk = q != null && q.answer != null && !q.answer.isEmpty()
                        && (q.options == null || q.options.isEmpty()
                        || q.options.contains(q.answer));
                if (!answerOk || q.title == null || q.title.isEmpty()) {
                    badQuestion++;
                }
            }
            eq(name + "闯关出题合法", 0, badQuestion);
        }
    }

    private static void checkPracticePlans(Context context) {
        QuestionEngine engine = AppGraph.get(context).engine();

        List<Question> random = PreschoolPlanner.plan(
                engine, engine.sessionWithSeed(2026120300L), 10);
        eq("每日练习题量", 10, random.size());
        int randomDup = 0;
        java.util.Set<String> randomTitles = new HashSet<>();
        for (Question q : random) {
            if (!randomTitles.add(q.title)) {
                randomDup++;
            }
        }
        check("每日练习题干不重复(重复 " + randomDup + ")", randomDup == 0);

        for (String type : new String[]{"add_10", "counting", "compare"}) {
            QuestionGenerator g = engine.generatorOf(type);
            if (g == null) {
                check("专项生成器存在 " + type, false);
                continue;
            }
            QuestionEngine.Session session =
                    engine.sessionWithSeed(2026120300L + type.hashCode());
            List<Question> plan = PreschoolPlanner.planFocus(engine, session, g, 10);
            eq("专项题量 " + type, 10, plan.size());

            int wrongType = 0;
            int wrongLevel = 0;
            int dup = 0;
            int level = engine.levelOf(type);
            java.util.Set<String> titles = new HashSet<>();
            for (Question q : plan) {
                if (!type.equals(q.genType)) {
                    wrongType++;
                }
                if (q.level != level) {
                    wrongLevel++;
                }
                if (!titles.add(q.title)) {
                    dup++;
                }
            }
            eq("专项题型一致 " + type, 0, wrongType);
            eq("专项难度整轮固定 " + type, 0, wrongLevel);
            // 同题型题池可能较小，去重后仍偶有重复，允许 2 题以内
            check("专项题干重复≤2 " + type + "(实际 " + dup + ")", dup <= 2);
        }

        // 主题练习（图形与时间）：一组题型轮转出满 10 题，题型不越界、覆盖全部
        java.util.List<QuestionGenerator> themePool = new java.util.ArrayList<>();
        for (String id : new String[]{"shape", "pattern", "classify", "ordering", "clock"}) {
            QuestionGenerator g = engine.generatorOf(id);
            if (g != null) {
                themePool.add(g);
            }
        }
        eq("图形时间主题可用题型数", 5, themePool.size());
        java.util.Set<String> poolIds = new HashSet<>();
        for (QuestionGenerator g : themePool) {
            poolIds.add(g.id());
        }
        List<Question> theme = PreschoolPlanner.planTypes(engine,
                engine.sessionWithSeed(2026120301L), themePool, 10);
        eq("图形时间主题题量", 10, theme.size());
        int offPool = 0;
        int themeDup = 0;
        java.util.Set<String> seenTypes = new HashSet<>();
        java.util.Set<String> seenTitles = new HashSet<>();
        for (Question q : theme) {
            if (!poolIds.contains(q.genType)) {
                offPool++;
            }
            seenTypes.add(q.genType);
            if (!seenTitles.add(q.title)) {
                themeDup++;
            }
        }
        eq("图形时间主题题型越界", 0, offPool);
        // 10 题 / 5 题型 = 各 2 题：轮转顺序错位或去重退化成单题型都会在这里露出来
        eq("图形时间主题覆盖题型数", themePool.size(), seenTypes.size());
        check("图形时间主题题干重复≤2(实际 " + themeDup + ")", themeDup <= 2);

        // 数的组成：分合树数据必须自洽（整体 = 左 + 右，未知位数值 = answer），
        // 且「合成 / 分解」两种问法都要出得到 —— 只出分解会练成「总减已知」的单向套路
        QuestionGenerator compose = engine.generatorOf("compose");
        if (compose == null) {
            check("数的组成生成器存在", false);
            return;
        }
        int missing = 0;
        int invalid = 0;
        int answerMismatch = 0;
        int sawWhole = 0;
        int sawRight = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(3571L * lv + 23);
            for (int i = 0; i < 40; i++) {
                Question q = compose.generate(rnd, lv);
                Question.ComposeTree tree = q.composeTree;
                if (tree == null) {
                    missing++;
                    continue;
                }
                if (!tree.isValid()) {
                    invalid++;
                }
                if (tree.unknown == Question.ComposeTree.UNKNOWN_WHOLE) {
                    sawWhole++;
                } else if (tree.unknown == Question.ComposeTree.UNKNOWN_RIGHT) {
                    sawRight++;
                }
                if (!String.valueOf(tree.unknownValue()).equals(q.answer)) {
                    answerMismatch++;
                }
            }
        }
        eq("数的组成缺树", 0, missing);
        eq("数的组成树自相矛盾(整体≠左+右)", 0, invalid);
        eq("数的组成未知位≠答案", 0, answerMismatch);
        check("数的组成两种问法都有(合成 " + sawWhole + " / 分解 " + sawRight + ")",
                sawWhole > 0 && sawRight > 0);

        // 视图尺寸必须固定且非零：onMeasure 写错会让题干区塌成 0 高，
        // 而数据层断言全绿 —— 只有量一次才发现
        android.content.Context themed = new android.view.ContextThemeWrapper(
                context, R.style.Theme_KidsMat);
        com.kidsmat.app.ui.math.ComposeTreeView treeView =
                new com.kidsmat.app.ui.math.ComposeTreeView(themed);
        treeView.setTree(new Question.ComposeTree(8, 3, 5,
                Question.ComposeTree.UNKNOWN_RIGHT));
        int spec = android.view.View.MeasureSpec.makeMeasureSpec(
                0, android.view.View.MeasureSpec.UNSPECIFIED);
        treeView.measure(spec, spec);
        check("分合树可绘制", treeView.hasTree());
        check("分合树尺寸固定(" + treeView.getMeasuredWidth() + "x"
                        + treeView.getMeasuredHeight() + ")",
                treeView.getMeasuredWidth() > 0 && treeView.getMeasuredHeight() > 0);

        // 认识时间：L1 整时 / L2 半时 / L3 经过时间都必须带钟面（读钟与找起点
        // 都要看得见表盘）；L4/L5 星期推算与 L3 的时间单位换算没有钟面可读 ——
        // 多画一个钟只会让孩子去找一个不存在的时刻
        QuestionGenerator clock = engine.generatorOf("clock");
        if (clock == null) {
            check("认识时间生成器存在", false);
            return;
        }
        int clockMissing = 0;
        int clockExtra = 0;
        int clockInvalid = 0;
        int clockMismatch = 0;
        int unitCount = 0;
        int elapsedCount = 0;
        int sawSecondUnit = 0;
        int sawMinuteUnit = 0;
        for (int lv = 1; lv <= 5; lv++) {
            SeedRandom rnd = new SeedRandom(9137L * lv + 41);
            for (int i = 0; i < 40; i++) {
                Question q = clock.generate(rnd, lv);
                Question.ClockFace face = q.clock;
                // 单位换算的题干里不会出现「时/分/秒」之外的具体时刻
                boolean unit = q.title.contains("多少秒") || q.title.contains("多少分钟")
                        || q.title.contains("是几分钟") || q.title.contains("是几小时");
                boolean needClock = lv <= 2 || (lv == 3 && !unit);
                if (needClock) {
                    if (face == null) {
                        clockMissing++;
                        continue;
                    }
                } else if (face != null) {
                    clockExtra++;
                    continue;
                }

                if (unit) {
                    unitCount++;
                    if (q.title.contains("秒")) {
                        sawSecondUnit++;
                    }
                    if (q.title.contains("小时")) {
                        sawMinuteUnit++;
                    }
                    continue;
                }
                if (face == null) {
                    // L4/L5 的星期推算：本来就不带钟面
                    continue;
                }
                if (lv == 3) {
                    elapsedCount++;
                }

                if (!face.isValid()) {
                    clockInvalid++;
                }
                // 钟面与答案必须对得上：L1 整点、L2 半点、L3 起始整点，
                // 指针画错但选项照旧答对的话，孩子学到的就是错的读法
                String expect;
                if (lv == 1) {
                    expect = face.hour + " 点";
                } else if (lv == 2) {
                    expect = face.hour + " 点半";
                } else {
                    expect = null;
                }
                if (expect != null && !expect.equals(q.answer)) {
                    clockMismatch++;
                }
                if (lv == 2 && face.minute != 30) {
                    clockMismatch++;
                }
                if (lv == 1 && face.minute != 0) {
                    clockMismatch++;
                }
                if (lv == 3
                        && (!q.title.contains("现在是 " + face.hour + " 点")
                        || face.minute != 0)) {
                    clockMismatch++;
                }
            }
        }
        eq("认识时间 L1~L3 缺钟面", 0, clockMissing);
        eq("认识时间 L4/L5 与单位换算多出钟面", 0, clockExtra);
        eq("认识时间钟面非法(小时/分钟越界)", 0, clockInvalid);
        eq("认识时间钟面与答案不一致", 0, clockMismatch);
        check("时间单位换算有出题(共 " + unitCount + " 题)", unitCount > 0);
        check("经过时间题有出题(共 " + elapsedCount + " 题)", elapsedCount > 0);
        check("单位换算含秒(" + sawSecondUnit + ")与整时(" + sawMinuteUnit + ")两种问法",
                sawSecondUnit > 0 && sawMinuteUnit > 0);

        com.kidsmat.app.ui.math.ClockView clockView =
                new com.kidsmat.app.ui.math.ClockView(themed);
        clockView.setTime(new Question.ClockFace(3, 30));
        clockView.measure(spec, spec);
        check("钟面可绘制", clockView.hasClock());
        check("钟面指针数据(3 点 30 分)",
                clockView.hour() == 3 && clockView.minute() == 30);
        check("钟面尺寸固定(" + clockView.getMeasuredWidth() + "x"
                        + clockView.getMeasuredHeight() + ")",
                clockView.getMeasuredWidth() > 0 && clockView.getMeasuredHeight() > 0);
    }

    /**
     * S2 焦点规范自检：把「按上跳错地方」这类只能靠真人按遥控器才发现的问题变成断言。
     * <p>
     * 覆盖四处改动：结算页按钮任方向都有落点、报告表按上交给系统就近搜索、
     * 指南按钮保留默认回程目标、死 action 已删除；外加三个列表页的焦点记忆。
     */
    private static void checkFocusRules(Context context) {
        android.content.Context themed =
                new android.view.ContextThemeWrapper(context, R.style.Theme_KidsMat);
        android.view.LayoutInflater inflater = android.view.LayoutInflater.from(themed);

        // 1. 结算页：原来只有左右互指，进结算强制聚焦后按「上」「下」毫无反应
        android.view.View practice = inflater.inflate(R.layout.fragment_practice, null);
        android.view.View again = practice.findViewById(R.id.btn_again);
        android.view.View exit = practice.findViewById(R.id.btn_exit);
        if (again != null && exit != null) {
            check("结算页「再来一轮」按上/下都有落点",
                    again.getNextFocusUpId() != android.view.View.NO_ID
                            && again.getNextFocusDownId() != android.view.View.NO_ID);
            check("结算页「返回」按上/下都有落点",
                    exit.getNextFocusUpId() != android.view.View.NO_ID
                            && exit.getNextFocusDownId() != android.view.View.NO_ID);
            eq("结算页向上环绕到兄弟按钮", exit.getId(), again.getNextFocusUpId());
            eq("结算页向下环绕到兄弟按钮", again.getId(), exit.getNextFocusDownId());
            eq("结算页左右仍对称", again.getId(), exit.getNextFocusLeftId());
        } else {
            check("结算页能 inflate 出两个按钮", false);
        }

        // 2. 报告表：去掉指回 tab_math 的硬编码，改为系统按几何就近（从哪个 tab 下来回哪个）
        android.view.View report = inflater.inflate(R.layout.fragment_math_report, null);
        android.view.View scroll = report.findViewById(R.id.report_scroll);
        if (scroll != null) {
            eq("报告表按上交给系统默认搜索",
                    android.view.View.NO_ID, scroll.getNextFocusUpId());
        } else {
            check("报告页能 inflate 出表格容器", false);
        }

        // 3. 首页指南按钮：动态覆盖之前，XML 默认值必须指向一张真卡
        android.view.View home = inflater.inflate(R.layout.fragment_home, null);
        android.view.View guide = home.findViewById(R.id.btn_guide);
        if (guide != null) {
            eq("指南按钮有默认回程目标", R.id.card_pinyin, guide.getNextFocusUpId());
        } else {
            check("首页能 inflate 出指南按钮", false);
        }

        // 4. 死 action：声明了却从没 navigate 过，只会误导后来的人
        check("死 action 已删除", !hasRId("action_pinyin_to_quiz"));
        check("活 action 仍在(对照)", hasRId("action_pinyin_to_level"));

        // 5. 焦点位置恢复：三个动态网格页都要在离开时记下焦点
        check("题型页记录离开时焦点",
                declaresMethod("com.kidsmat.app.ui.math.TypeSelectFragment", "onPause"));
        check("数学闯关页记录离开时焦点",
                declaresMethod("com.kidsmat.app.ui.math.LevelMapFragment", "onPause"));
        check("语言闯关页记录离开时焦点",
                declaresMethod("com.kidsmat.app.ui.map.LangLevelMapFragment", "onPause"));

        // 6. S6-5 三张地图行为对齐：三张都有 openLevel，识字页也补了 onDestroyView 停播。
        //    提示音走 UI 通道由 TtsManager.speakUi 的三参签名保证（owner 用于精确停播）。
        check("数学闯关页有进关入口",
                hasMethod("com.kidsmat.app.ui.math.LevelMapFragment", "openLevel"));
        check("语言闯关页有进关入口",
                hasMethod("com.kidsmat.app.ui.map.LangLevelMapFragment", "openLevel"));
        check("识字闯关页有进关入口",
                hasMethod("com.kidsmat.app.ui.literacy.LitLevelMapFragment", "openLevel"));
        check("识字闯关页有离开停播",
                declaresMethod("com.kidsmat.app.ui.literacy.LitLevelMapFragment", "onDestroyView"));
        check("关卡提示音走 UI 通道（三参）", hasMethod(
                "com.kidsmat.app.core.tts.TtsManager", "speakUi"));
    }

    // ------------------------------------------------------------------
    // S3：答题反馈三通道 / 加载错误态 / 一致性收口
    // ------------------------------------------------------------------

    /**
     * S3 自检：把「看得见但容易回归」的东西钉住。
     * <ol>
     *     <li>音效文件真的打进包、时长在「一听就完」的区间（>600ms 会拖慢进入下一题）；</li>
     *     <li>VIBRATE 权限声明还在（漏了不会崩，只是手机端悄悄不震）；</li>
     *     <li>反馈动效与加载遮罩的关键方法/视图还在（被后续重构删掉时无人察觉）；</li>
     *     <li>三张关卡地图共用同一个卡片工厂，锁定态/解锁态的视觉约定一致；</li>
     *     <li>tab 选中态统一走 tv_tab_selector（不再拿主按钮冒充）。</li>
     * </ol>
     */
    private static void checkFeedbackStates(Context context) {
        android.content.Context themed =
                new android.view.ContextThemeWrapper(context, R.style.Theme_KidsMat);

        // 1. 音效资源：raw 里真实存在且能取到文件描述符
        check("答对音效已打包", rawExists(context, R.raw.sfx_correct));
        check("答错音效已打包", rawExists(context, R.raw.sfx_wrong));
        long correctMs = rawDurationMs(context, R.raw.sfx_correct);
        long wrongMs = rawDurationMs(context, R.raw.sfx_wrong);
        check("答对音效时长 80~500ms", correctMs >= 80 && correctMs <= 500);
        check("答错音效时长 80~600ms", wrongMs >= 80 && wrongMs <= 600);

        // S6-6：反馈期「确定键跳过」提示——文案/资源/淡入方法/延迟任务引用齐备。
        // 布局含 ConstraintLayout 依赖 FragmentActivity，自检不直接 inflate，
        // 故用资源存在性 + 反射钉住关键接线。
        check("跳过提示文案存在", themed.getString(R.string.hint_skip).contains("跳过"));
        check("答题页有跳过提示淡入方法", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "fadeInHintSkip"));
        check("答题页有跳过提示收起方法", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "hideHintSkip"));
        check("答题页有跳过提示延迟任务", hasField(
                "com.kidsmat.app.ui.practice.PracticeFragment", "showHintSkip"));

        // 2. 触觉通道：权限必须在 manifest 里声明
        boolean vibrate = false;
        try {
            android.content.pm.PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(),
                            android.content.pm.PackageManager.GET_PERMISSIONS);
            for (String p : info.requestedPermissions == null
                    ? new String[0] : info.requestedPermissions) {
                if ("android.permission.VIBRATE".equals(p)) {
                    vibrate = true;
                    break;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "读权限失败", e);
        }
        check("已声明 VIBRATE 权限", vibrate);

        // 3. 关键方法仍在（删掉就等于反馈通道断了，但编译不报错）
        // 注意：这几个方法都有参数，不能按「无参方法名」找，用 hasMethod 按名字扫
        check("FeedbackFx 可播放", hasMethod(
                "com.kidsmat.app.core.fx.FeedbackFx", "play"));
        check("答题页有答对动效", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "playCorrectAnimation"));
        check("答题页有答错轻抖动效", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "playWrongAnimation"));
        check("答错时揭示正确项", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "revealCorrectOption"));
        check("AppGraph 支持异步就绪", hasMethod(
                "com.kidsmat.app.AppGraph", "whenReady"));
        check("练习页出题抽成 beginFreshSession", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "beginFreshSession"));
        check("LoadGuard 错误边界在", hasMethod(
                "com.kidsmat.app.core.ui.LoadGuard", "run"));

        // 4. 加载遮罩：默认隐藏、自身可聚焦（挡住底下的按键）、错误态有可聚焦的「重试」
        // activity_main 里有 FragmentContainerView，脱离 FragmentActivity 直接 inflate 会抛，
        // 所以这里只断言 id 存在 + 遮罩自身的行为
        check("activity_main 上有遮罩 id", hasRId("state_overlay"));
        com.kidsmat.app.core.ui.StateOverlay overlay =
                new com.kidsmat.app.core.ui.StateOverlay(themed, null);
        check("遮罩默认隐藏", overlay.getVisibility() == android.view.View.GONE);
        check("遮罩自身可聚焦", overlay.isFocusable() && overlay.isClickable());
        android.view.View retry = overlay.findViewById(R.id.state_retry);
        check("错误态有可聚焦重试按钮", retry != null && retry.isFocusable()
                && retry.isClickable());
        check("加载态有进度条", overlay.findViewById(R.id.state_progress) != null);
        check("错误态提示默认隐藏",
                overlay.findViewById(R.id.state_hint).getVisibility() == android.view.View.GONE);

        // 5. 关卡卡工厂：三张地图共用一套三行结构与锁定约定
        android.widget.LinearLayout unlocked = com.kidsmat.app.ui.common.LevelCardFactory.build(
                themed, "📖", "第 1 关", 2, "主题 · 12/20", true, 8, null);
        eq("关卡卡固定三行", 3, unlocked.getChildCount());
        check("解锁卡可聚焦", unlocked.isFocusable() && unlocked.isClickable());
        eq("解锁卡不透明", 1f, unlocked.getAlpha());
        eq("星星行三颗", "★★☆",
                ((android.widget.TextView) unlocked.getChildAt(1)).getText().toString());

        android.widget.LinearLayout locked = com.kidsmat.app.ui.common.LevelCardFactory.build(
                themed, "🔒", "第 2 关", 0, "🔒 通关上一关", false, 8, null);
        check("锁定卡不可聚焦", !locked.isFocusable() && !locked.isClickable());
        eq("锁定卡统一 0.45 透明度", 0.45f, locked.getAlpha());

        // 6. tab 选中态统一：样式背景指向 tv_tab_selector
        android.content.res.TypedArray ta = themed.obtainStyledAttributes(
                R.style.Widget_KidsMat_SubjectTab, new int[]{android.R.attr.background});
        int bg = ta.getResourceId(0, 0);
        ta.recycle();
        eq("学科 tab 背景统一", R.drawable.tv_tab_selector, bg);
        check("tab 文本色走状态色", hasRColor("tv_tab_text_color"));
    }

    // ------------------------------------------------------------------
    // S4 适配与无障碍
    // ------------------------------------------------------------------

    private static void checkAdaptiveA11y(Context context) {
        android.content.Context themed =
                new android.view.ContextThemeWrapper(context, R.style.Theme_KidsMat);
        android.content.res.Resources res = context.getResources();

        // 1. 字号令牌四档齐备（缺一档会在某个屏宽上直接找不到资源崩掉）
        String[] tokens = {
                "text_size_letter_glyph", "text_size_pron", "text_size_pinyin_glyph",
                "text_size_pinyin_tone_glyph", "text_size_pinyin_chip",
                "text_size_word_en", "text_size_word_zh", "letter_cell_min_height",
                "text_size_hint_skip", // S6-6：反馈期「确定键跳过」小字
        };
        for (String t : tokens) {
            check("字号令牌 " + t, hasR("dimen", t));
        }

        // 2. 令牌确实按档位取值，且没有小到读不清（22sp 是电视可读下限）
        float glyphSp = res.getDimension(R.dimen.text_size_letter_glyph)
                / res.getDisplayMetrics().scaledDensity;
        check("字母字号 >= 17sp（实测 " + Math.round(glyphSp) + "sp）", glyphSp >= 17.5f);
        float pronSp = res.getDimension(R.dimen.text_size_pron)
                / res.getDisplayMetrics().scaledDensity;
        check("音标字号 >= 11sp（实测 " + Math.round(pronSp) + "sp）", pronSp >= 10.5f);
        float cellDp = res.getDimension(R.dimen.letter_cell_min_height)
                / res.getDisplayMetrics().density;
        check("字母格高 >= 62dp（实测 " + Math.round(cellDp) + "dp）", cellDp >= 61.5f);

        // 3. 网格列数：既不能一屏放不下（列太少），也不能窄到把字裁掉（列太多）
        com.kidsmat.app.core.ui.ScreenConfig sc = com.kidsmat.app.core.ui.ScreenConfig.get();
        check("ScreenConfig 已初始化", sc != null);
        if (sc != null) {
            int letters = sc.letterColumns();
            check("字母列数为 13 或 15（实测 " + letters + "）", letters == 13 || letters == 15);
            check("26 字母不超过 4 行（实测 "
                    + ((26 + letters - 1) / letters) + " 行）",
                    (26 + letters - 1) / letters <= 4);
            int pinyin = sc.pinyinColumns();
            check("拼音列数为 8 或 10（实测 " + pinyin + "）", pinyin == 8 || pinyin == 10);
            // 声母 23 个必须 3 行放得下，否则最后一行会被底部提示条压住
            check("声母 23 个不超过 3 行（实测 "
                    + ((23 + pinyin - 1) / pinyin) + " 行）",
                    (23 + pinyin - 1) / pinyin <= 3);
            int words = sc.wordColumns();
            check("单词列数为 5 或 6（实测 " + words + "）", words == 5 || words == 6);
            check("10 词不超过 5 行（实测 "
                    + ((10 + words - 1) / words) + " 行）",
                    (10 + words - 1) / words <= 5);
        }

        // 4. 暗色容器色：同一 id 在 night 配置下必须解析出不同值，
        //    否则说明 values-night 漏了定义、暗色下会拿到刺眼的浅色
        int[] nightSensitive = {
                R.color.success_container, R.color.error_container,
                R.color.kid_orange_container, R.color.kid_green_container,
                R.color.kid_purple_container, R.color.kid_blue_container,
                R.color.kid_amber_container, R.color.kid_pink_container,
                R.color.kid_teal_container,
        };
        android.content.res.Configuration nightCfg =
                new android.content.res.Configuration(res.getConfiguration());
        nightCfg.uiMode = (nightCfg.uiMode
                & ~android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                | android.content.res.Configuration.UI_MODE_NIGHT_YES;
        android.content.res.Resources nightRes =
                context.createConfigurationContext(nightCfg).getResources();
        for (int id : nightSensitive) {
            int day = res.getColor(id);
            int night = nightRes.getColor(id);
            check("暗色有独立容器色 " + res.getResourceEntryName(id), day != night);
            // 暗色容器必须比浅色档更暗（亮度低），否则「暗色版」名不副实
            check("暗色容器确实更暗 " + res.getResourceEntryName(id),
                    luminance(night) < luminance(day));
        }

        // 5. 无障碍：关卡卡的描述必须说清「解锁与否 + 星级」，不能只剩星星符号
        android.widget.LinearLayout lv = com.kidsmat.app.ui.common.LevelCardFactory.build(
                themed, "📖", "第 1 关", 2, "主题", true, 8, null);
        String lvDesc = String.valueOf(lv.getContentDescription());
        check("解锁卡描述含关卡", lvDesc.contains("第 1 关"));
        check("解锁卡描述含星级", lvDesc.contains("2 颗星"));
        android.widget.LinearLayout lvLocked = com.kidsmat.app.ui.common.LevelCardFactory.build(
                themed, "🔒", "第 2 关", 0, "🔒 通关上一关", false, 8, null);
        check("锁定卡描述含未解锁",
                String.valueOf(lvLocked.getContentDescription()).contains("未解锁"));

        // 6. 选项语义模板可用（答对/答错要能拼出一句完整中文）
        String opt = themed.getString(R.string.a11y_option, "A", "3");
        check("选项描述含序号", opt.contains("A"));
        check("选项描述含内容", opt.contains("3"));
        check("答对描述模板可用",
                themed.getString(R.string.a11y_option_correct, opt).contains("正确"));
        check("答错描述模板可用",
                themed.getString(R.string.a11y_option_wrong, opt).contains("错误"));

        // 7. 读屏避让入口存在（有它才能让业务 TTS 不与 TalkBack 抢语音引擎）
        check("TtsManager 能识别读屏", hasMethod(
                "com.kidsmat.app.core.tts.TtsManager", "isScreenReaderOn"));
        check("选项序号方法在", hasMethod(
                "com.kidsmat.app.ui.practice.PracticeFragment", "optionLabel"));
        check("字卡有掌握/收藏语义", hasR("string", "a11y_char_mastered")
                && hasR("string", "a11y_char_saved"));
    }

    /** 相对亮度（WCAG 公式），只用来比较「哪个更暗」，不做对比度判定。 */
    private static double luminance(int color) {
        double r = ((color >> 16) & 0xFF) / 255.0;
        double g = ((color >> 8) & 0xFF) / 255.0;
        double b = (color & 0xFF) / 255.0;
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }

    // ------------------------------------------------------------------
    // S5 观感与技术债
    // ------------------------------------------------------------------

    private static void checkPolishAndDebt(Context context) {
        // 1. 转场：四个方向动画都在，且 nav_graph 的每个 action 都挂上了
        check("进入动画", hasR("anim", "nav_enter"));
        check("退出动画", hasR("anim", "nav_exit"));
        check("返回进入动画", hasR("anim", "nav_pop_enter"));
        check("返回退出动画", hasR("anim", "nav_pop_exit"));
        check("弹窗进入动画", hasR("anim", "dialog_in"));
        check("弹窗退出动画", hasR("anim", "dialog_out"));
        check("弹窗动效样式", hasR("style", "Animation_KidsMat_Dialog"));

        // 2. 死资源已清（这几个是模板遗留的纯白图标，全 App 零引用）
        String[] deadDrawables = {"ic_add", "ic_arrow_back", "ic_home", "ic_search"};
        for (String d : deadDrawables) {
            check("死图标已删除 " + d, !hasR("drawable", d));
        }
        String[] deadStrings = {
                "placeholder_subtitle", "type_mixed_desc", "report_weak_hint",
                "lit_atlas_title", "parent_review_date",
                // 欢迎语已录成 raw 音频，这五条字符串不该再回来（回来就说明有人改回了走向上合成）
                "tts_welcome", "tts_math_welcome", "tts_lit_welcome",
                "tts_pinyin_welcome", "tts_english_welcome",
                // S6-4：答错反馈改为四段脚本 + 判定语池，旧的单句模板不再使用
                "tts_wrong",
        };
        for (String s : deadStrings) {
            check("死文案已删除 " + s, !hasR("string", s));
        }

        // 3. 关键资源没被误删（清理死资源容易连坐）
        check("报告卡背景还在", hasR("drawable", "bg_report_card"));
        check("焦点选择器还在", hasR("drawable", "tv_focus_selector"));
        check("tab 选择器还在", hasR("drawable", "tv_tab_selector"));
    }

    /** R.<kind> 里是否有这个资源名。 */
    private static boolean hasR(String kind, String name) {
        try {
            Class.forName("com.kidsmat.app.R$" + kind).getField(name);
            return true;
        } catch (ClassNotFoundException | NoSuchFieldException e) {
            return false;
        }
    }

    /** raw 资源是否存在且能打开。 */    private static boolean rawExists(Context context, int resId) {
        try (java.io.InputStream in = context.getResources().openRawResource(resId)) {
            return in.read() >= 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** 读音频时长（毫秒）；读不到返回 -1。 */
    private static long rawDurationMs(Context context, int resId) {
        android.media.MediaMetadataRetriever mmr = new android.media.MediaMetadataRetriever();
        try (android.content.res.AssetFileDescriptor afd =
                     context.getResources().openRawResourceFd(resId)) {
            if (afd == null) {
                return -1;
            }
            mmr.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            return Long.parseLong(mmr.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
        } catch (Exception e) {
            return -1;
        } finally {
            try {
                mmr.release();
            } catch (Exception ignored) {
                // 释放失败不影响断言
            }
        }
    }

    private static boolean hasRColor(String name) {
        try {
            Class.forName("com.kidsmat.app.R$color").getField(name);
            return true;
        } catch (ClassNotFoundException | NoSuchFieldException e) {
            return false;
        }
    }

    /** R.id 里是否有这个资源名（被删掉之后就该是 false）。 */    private static boolean hasRId(String name) {
        try {
            Class.forName("com.kidsmat.app.R$id").getField(name);
            return true;
        } catch (ClassNotFoundException | NoSuchFieldException e) {
            return false;
        }
    }

    /** 类里是否有这个同名方法（不限参数；有参数的方法用不了 getDeclaredMethod(name)）。 */
    private static boolean hasMethod(String className, String method) {
        try {
            for (java.lang.reflect.Method m : Class.forName(className).getDeclaredMethods()) {
                if (m.getName().equals(method)) {
                    return true;
                }
            }
            return false;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /** 同名方法个数（用于区分重载是否补齐，如 speak 的 owner+onDone 版本）。 */
    private static int methodCount(String className, String method) {
        try {
            int n = 0;
            for (java.lang.reflect.Method m : Class.forName(className).getDeclaredMethods()) {
                if (m.getName().equals(method)) {
                    n++;
                }
            }
            return n;
        } catch (ClassNotFoundException e) {
            return 0;
        }
    }

    /** 嵌套枚举是否存在（S6-2 Phase 状态机的运行时替代表断言）。 */
    private static boolean enumExists(String className) {
        try {
            return Class.forName(className).isEnum();
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /** 类（含私有内部类）是否声明了某个字段，用于反射断言数据结构未在重构中丢失。 */
    private static boolean hasField(String className, String field) {
        try {
            Class.forName(className).getDeclaredField(field);
            return true;
        } catch (ClassNotFoundException | NoSuchFieldException e) {
            return false;
        }
    }

    /** 类里是否自己声明了这个方法（用来确认重写还在，没被后续重构顺手删掉）。 */
    private static boolean declaresMethod(String className, String method) {
        try {
            Class<?> clazz = Class.forName(className);
            clazz.getDeclaredMethod(method);
            return true;
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            return false;
        }
    }

    private static final int[] FOCUS_LAYOUTS = {
            R.layout.fragment_home,
            R.layout.fragment_math_home,
            R.layout.fragment_lit_home,
            R.layout.fragment_pinyin_home,
            R.layout.fragment_english_home,
            R.layout.fragment_math_report,
    };

    /**
     * 焦点链自检：inflate 六个布局，验证三件事。
     * <ol>
     *     <li>{@code nextFocus*} 不能悬空 —— 指向不存在的 id 时方向键会卡住不动，
     *         而画面看起来完全正常，只有真人按遥控器才发现；</li>
     *     <li>从首卡出发沿 {@code nextFocus*} 能走到每一个可聚焦控件 ——
     *         「遥控器全路径焦点不漏」的可执行版本；</li>
     *     <li>入口卡（EntryCardView）必须带读屏文本 —— 卡片整体可聚焦，
     *         子 TextView 会被无障碍树合并，不拼 contentDescription 就只剩「按钮」。</li>
     * </ol>
     */
    private static void checkFocusChains(Context context) {
        android.content.Context themed =
                new android.view.ContextThemeWrapper(context, R.style.Theme_KidsMat);
        android.view.LayoutInflater inflater = android.view.LayoutInflater.from(themed);

        for (int layout : FOCUS_LAYOUTS) {
            String name = themed.getResources().getResourceEntryName(layout);
            android.view.View root;
            try {
                root = inflater.inflate(layout, null);
                check("布局可 inflate " + name, true);
            } catch (Throwable t) {
                check("布局可 inflate " + name, false);
                continue;
            }

            List<android.view.View> focusables = new java.util.ArrayList<>();
            collectFocusables(root, focusables);
            boolean allHasId = true;
            for (android.view.View v : focusables) {
                if (v.getId() == android.view.View.NO_ID) {
                    allHasId = false;
                }
            }
            check(name + " 可聚焦控件都有 id", allHasId);
            check(name + " 至少有 4 个可聚焦控件", focusables.size() >= 4);

            // 1. nextFocus 悬空检查
            int dangling = 0;
            int links = 0;
            for (android.view.View v : focusables) {
                for (int id : nextFocusIds(v)) {
                    if (id == android.view.View.NO_ID) {
                        continue;
                    }
                    links++;
                    android.view.View target = root.findViewById(id);
                    if (target == null || !target.isFocusable()) {
                        dangling++;
                        Log.e(TAG, "  悬空 nextFocus: " + name + " "
                                + idName(themed, v.getId()) + " → " + idName(themed, id));
                    }
                }
            }
            check(name + " 有 nextFocus 声明(" + links + " 条)", links >= 4);
            eq(name + " nextFocus 无悬空", 0, dangling);

            // 2. 焦点图连通性：从首卡出发沿 nextFocus 能到所有可聚焦控件
            eq(name + " 焦点图连通", focusables.size(), reachableCount(root, focusables.get(0)));

            // 3. 入口卡读屏文本
            List<com.kidsmat.app.ui.common.EntryCardView> cards = new java.util.ArrayList<>();
            collectEntryCards(root, cards);
            int blankCards = 0;
            for (com.kidsmat.app.ui.common.EntryCardView card : cards) {
                CharSequence cd = card.getContentDescription();
                if (cd == null || cd.length() == 0) {
                    blankCards++;
                }
                if (card.entryEmojiText().length() == 0) {
                    blankCards++;
                }
            }
            eq(name + " 入口卡读屏与徽章完整(共 " + cards.size() + " 张)", 0, blankCards);
        }
    }

    private static void collectFocusables(android.view.View v, List<android.view.View> out) {
        if (v.isFocusable() && v.getVisibility() == android.view.View.VISIBLE) {
            out.add(v);
            return; // 可聚焦容器内部的控件不会单独获得焦点，不重复计入
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectFocusables(g.getChildAt(i), out);
            }
        }
    }

    private static void collectEntryCards(android.view.View v,
                                          List<com.kidsmat.app.ui.common.EntryCardView> out) {
        if (v instanceof com.kidsmat.app.ui.common.EntryCardView) {
            out.add((com.kidsmat.app.ui.common.EntryCardView) v);
            return;
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectEntryCards(g.getChildAt(i), out);
            }
        }
    }

    private static int[] nextFocusIds(android.view.View v) {
        return new int[]{v.getNextFocusLeftId(), v.getNextFocusRightId(),
                v.getNextFocusUpId(), v.getNextFocusDownId()};
    }

    /** 从 start 出发沿 nextFocus 边做 BFS，返回到达的控件数（按 id 去重）。 */
    private static int reachableCount(android.view.View root, android.view.View start) {
        java.util.Set<Integer> seen = new HashSet<>();
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        seen.add(start.getId());
        queue.add(start.getId());
        while (!queue.isEmpty()) {
            int cur = queue.poll();
            android.view.View v = root.findViewById(cur);
            if (v == null) {
                continue;
            }
            for (int id : nextFocusIds(v)) {
                if (id == android.view.View.NO_ID || !seen.add(id)) {
                    continue;
                }
                if (root.findViewById(id) != null) {
                    queue.add(id);
                } else {
                    seen.remove(id);
                }
            }
        }
        return seen.size();
    }

    private static String idName(Context context, int id) {
        try {
            return context.getResources().getResourceEntryName(id);
        } catch (RuntimeException e) {
            return String.valueOf(id);
        }
    }

    // ------------------------------------------------------------------
    // 断言工具
    // ------------------------------------------------------------------
    private static void step(String name, Runnable body) {
        try {
            body.run();
        } catch (Throwable t) {
            fail++;
            Log.e(TAG, "FAIL [" + name + "] 执行异常", t);
        }
    }

    private static void check(String name, boolean ok) {
        if (ok) {
            pass++;
            Log.i(TAG, "PASS " + name);
        } else {
            fail++;
            Log.e(TAG, "FAIL " + name);
        }
    }

    private static void eq(String name, Object expect, Object actual) {
        boolean ok;
        if (expect instanceof Number && actual instanceof Number) {
            // 直接 equals 会因 Integer(30) 与 Long(30) 不等而误报，数值统一按 double 比较
            ok = Double.compare(((Number) expect).doubleValue(),
                    ((Number) actual).doubleValue()) == 0;
        } else {
            ok = expect == null ? actual == null : expect.equals(actual);
        }
        if (ok) {
            pass++;
            Log.i(TAG, "PASS " + name);
        } else {
            fail++;
            Log.e(TAG, "FAIL " + name + " 期望=" + expect + " 实际=" + actual);
        }
    }
}
