package com.kidsmat.app.ui.literacy;

import android.os.Bundle;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.R;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.ui.practice.PracticeFragment;
import com.kidsmat.app.databinding.FragmentCharDetailBinding;
import com.kidsmat.app.core.ui.LoadGuard;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 字卡详情页（P3）：一个字的信息一屏聚合，取代原来的 {@link LitUi#showWordDialog} 弹窗。
 * <p>
 * 设计要点：
 * <ul>
 *     <li><b>一屏不滚动</b> —— TV 可视高度只有约 379dp（411 - 上下越过扫描），
 *     纵向堆叠必然溢出，所以左栏放大字与演变、右栏放属性，左右并排；</li>
 *     <li><b>缺数据就藏那一行</b> —— 六个数据源覆盖的字并不一致（千字库 1000 字、
 *     主题 100 字、字族 96 字、象形 6 字），没有的字段不显示，也不拿占位符凑；</li>
 *     <li><b>同族/同音/形近都能点</b> —— 点一下就地换成那个字的字卡，不压栈，
 *     返回键直接回字图鉴，避免连点十下字族后要按十次返回。</li>
 * </ul>
 */
public class CharDetailFragment extends Fragment {

    /** 参数：要展示的汉字（单字）。 */
    public static final String ARG_ZI = "zi";

    /** 同音字最多展示 8 个，再多一屏放不下，也没必要。 */
    private static final int MAX_HOMOPHONE = 8;
    /** 形近字最多展示 6 个。 */
    private static final int MAX_CONFUSABLE = 5;

    private FragmentCharDetailBinding binding;
    private LitDataRepository repo;
    private String zi;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentCharDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        zi = getArguments() == null ? "" : getArguments().getString(ARG_ZI, "");
        if (zi.isEmpty()) {
            NavHostFragment.findNavController(this).popBackStack();
            return;
        }

        binding.btnBack.setOnClickListener(v ->
                NavHostFragment.findNavController(this).popBackStack());
        binding.btnSpeak.setOnClickListener(v -> speakCurrent());
        binding.btnSave.setOnClickListener(v -> toggleSave());
        // 看字 → 练字：以当前字为目标现场出 5 道题（P4 打通的最后一步）
        binding.btnPractice.setOnClickListener(v -> practiceChar());

        LoadGuard.run(this, () -> {
            repo = LitDataRepository.get(requireContext());
            render(zi);
            LitUi.focusWhenReady(binding.btnSpeak);
        });
    }

    /** 以当前字为目标练 5 题，回来还停在原来的字卡上。 */
    private void practiceChar() {
        Bundle args = new Bundle();
        args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_CHAR);
        args.putString(PracticeFragment.ARG_SUBJECT, Subject.LITERACY.key);
        args.putString(PracticeFragment.ARG_CHAR, zi);
        NavHostFragment.findNavController(this).navigate(R.id.practiceFragment, args);
    }

    /** 渲染某个字；同族/同音/形近点击时也走这里（就地替换，不新增返回栈）。 */
    private void render(String target) {
        zi = target;
        LitDataRepository.CharInfo info = repo.charInfo(target);
        binding.tvZi.setText(target);

        String pinyin = info == null ? "" : info.pinyin;
        binding.tvPinyin.setText(pinyin.isEmpty() ? "—" : pinyin);
        binding.tvTone.setText(pinyin.isEmpty()
                ? getString(R.string.char_detail_unknown_pinyin)
                : LitDataRepository.toneName(pinyin));

        renderEvolution(info == null ? null : info.evolution);
        renderWords(info);
        renderSentence(info);
        renderFamily(info, target);
        renderChips(binding.chipHomophone, binding.rowHomophone, homophoneCharsOf(info));
        renderConfusions(info);

        // 组词/例句是详情页的「正文」，两者都没有时给一行引导——
        // 只剩同音字的话页面太空，孩子会以为坏了
        boolean hasBody = binding.rowWords.getVisibility() == View.VISIBLE
                || binding.rowSentence.getVisibility() == View.VISIBLE;
        binding.tvEmpty.setVisibility(hasBody ? View.GONE : View.VISIBLE);

        refreshSaveButton();
    }

    // ------------------------------------------------------------------
    // 各区块渲染
    // ------------------------------------------------------------------

    /** 字形演变：图画 → 古文字 → 现代字。没有演变数据的字整块隐藏。 */
    private void renderEvolution(LitDataRepository.Evolution evolution) {
        binding.evoRow.removeAllViews();
        if (evolution == null) {
            binding.evoBlock.setVisibility(View.GONE);
            return;
        }
        binding.evoBlock.setVisibility(View.VISIBLE);
        int size = (int) getResources().getDimensionPixelSize(R.dimen.spacing_huge);
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_xs);

        addStage(evolution.pic, R.string.lit_evo_stage_pic, null, size, gap);
        addStage(evolution.old, R.string.lit_evo_stage_old, null, size, gap);
        addStage(null, R.string.lit_evo_stage_now, evolution.zi, size, 0);
    }

    private void addStage(String svg, int labelRes, String text, int size, int endMargin) {
        LinearLayout stage = new LinearLayout(requireContext());
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setGravity(android.view.Gravity.CENTER);
        stage.setClipChildren(false);

        if (text != null) {
            TextView now = new TextView(requireContext());
            now.setText(text);
            now.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    getResources().getDimensionPixelSize(R.dimen.lit_evo_now_text));
            now.setTextColor(getResources().getColor(R.color.kid_green));
            now.setGravity(android.view.Gravity.CENTER);
            stage.addView(now, new LinearLayout.LayoutParams(size, size));
        } else {
            SvgPathView picture = new SvgPathView(requireContext());
            picture.setSvg(svg == null ? "" : svg);
            stage.addView(picture, new LinearLayout.LayoutParams(size, size));
        }

        TextView label = new TextView(requireContext());
        label.setText(labelRes);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimensionPixelSize(R.dimen.text_size_caption));
        label.setTextColor(getResources().getColor(R.color.text_body_secondary));
        label.setGravity(android.view.Gravity.CENTER);
        label.setPadding(0, (int) getResources().getDimensionPixelSize(R.dimen.spacing_xs), 0, 0);
        stage.addView(label);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(endMargin);
        binding.evoRow.addView(stage, lp);
    }

    /** 组词数据（渲染与朗读共用，避免两边取值不一致）。 */
    public static List<String> wordsOf(LitDataRepository.CharInfo info) {
        List<String> words = new ArrayList<>();
        if (info != null) {
            words.addAll(info.words);
            if (words.isEmpty() && !info.word.isEmpty()) {
                words.add(info.word);
            }
        }
        return words;
    }

    private void renderWords(LitDataRepository.CharInfo info) {
        List<String> words = wordsOf(info);
        if (words.isEmpty()) {
            binding.rowWords.setVisibility(View.GONE);
            return;
        }
        binding.rowWords.setVisibility(View.VISIBLE);
        binding.tvWords.setText(android.text.TextUtils.join(" · ", words));
    }

    private void renderSentence(LitDataRepository.CharInfo info) {
        String sentence = info == null ? "" : info.sentence;
        if (sentence.isEmpty()) {
            binding.rowSentence.setVisibility(View.GONE);
            return;
        }
        binding.rowSentence.setVisibility(View.VISIBLE);
        binding.tvSentence.setText(sentence);
    }

    /** 字族数据（渲染与朗读共用）：根字排第一，去掉自己，最多 9 个。 */
    public static List<String> familyCharsOf(LitDataRepository.CharInfo info, String self) {
        List<String> out = new ArrayList<>();
        LitDataRepository.Family family = info == null ? null : info.family;
        if (family == null) {
            return out;
        }
        Set<String> chars = new LinkedHashSet<>();
        if (!family.root.equals(self)) {
            chars.add(family.root);
        }
        for (LitDataRepository.Petal p : family.petals) {
            if (!p.zi.equals(self)) {
                chars.add(p.zi);
            }
        }
        out.addAll(chars);
        return out;
    }

    private void renderFamily(LitDataRepository.CharInfo info, String self) {
        List<String> chars = familyCharsOf(info, self);
        if (chars.isEmpty()) {
            binding.rowFamily.setVisibility(View.GONE);
            return;
        }
        renderChips(binding.chipFamily, binding.rowFamily, chars);
    }

    /** 同音字数据（渲染与朗读共用）：仓库层已排除自身、限 8 个。 */
    public static List<String> homophoneCharsOf(LitDataRepository.CharInfo info) {
        List<String> out = new ArrayList<>();
        if (info != null) {
            out.addAll(info.homophones);
        }
        return out;
    }

    /** 通用 chip 行：列表为空则整行隐藏。 */
    private void renderChips(LinearLayout container, View row, List<String> chars) {
        container.removeAllViews();
        if (chars == null || chars.isEmpty()) {
            row.setVisibility(View.GONE);
            return;
        }
        row.setVisibility(View.VISIBLE);
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_xs);
        for (String c : chars) {
            TextView chip = LitUi.compactChar(requireContext(), c, R.dimen.char_detail_chip_text);
            chip.setOnClickListener(v -> {
                render(c);
                speakCurrent();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(gap);
            container.addView(chip, lp);
        }
    }

    /** 形近字的数据（渲染与朗读共用）：可能同属多组，合并去重后最多 5 个。 */
    public static List<String> confusableCharsOf(LitDataRepository.CharInfo info, String self) {
        List<String> out = new ArrayList<>();
        if (info == null || info.confusions.isEmpty()) {
            return out;
        }
        Set<String> others = new LinkedHashSet<>();
        for (LitDataRepository.Confusion c : info.confusions) {
            for (String z : c.others(self)) {
                if (others.size() < MAX_CONFUSABLE) {
                    others.add(z);
                }
            }
        }
        out.addAll(others);
        return out;
    }

    /** 形近字辨析口诀：取第一条非空。 */
    public static String confuseTipOf(LitDataRepository.CharInfo info) {
        if (info == null) {
            return "";
        }
        for (LitDataRepository.Confusion c : info.confusions) {
            if (!c.tip.isEmpty()) {
                return c.tip;
            }
        }
        return "";
    }

    private void renderConfusions(LitDataRepository.CharInfo info) {
        List<String> others = confusableCharsOf(info, zi);
        if (others.isEmpty()) {
            binding.rowConfusable.setVisibility(View.GONE);
            return;
        }
        String tip = confuseTipOf(info);
        binding.tvConfuseTip.setText(tip);
        binding.tvConfuseTip.setVisibility(tip.isEmpty() ? View.GONE : View.VISIBLE);
        renderChips(binding.chipConfusable, binding.rowConfusable, others);
    }

    // ------------------------------------------------------------------
    // 交互
    // ------------------------------------------------------------------

    /** 播报代数：换字或离开页面时 +1，让上一条播报链自然终止，避免串音。 */
    private int speakGeneration;

    /**
     * 听读音：字 + 拼音 + 所有「有内容」的区块，按顺序逐段读。
     * <p>
     * 不能一次性把所有文本拼成一段：TtsManager 是单 MediaPlayer，
     * 连续 speak 会 reset 上一个、只听到最后一句。这里用 onDone 串成链，
     * 每段播完再播下一段；没有内容的区块直接跳过。
     */
    private void speakCurrent() {
        final int generation = ++speakGeneration;
        LitDataRepository.CharInfo info = repo.charInfo(zi);
        List<String> parts = speakParts(info);
        speakChain(parts, 0, generation);
    }

    /** 按顺序播报；每段播完由 onDone 推进下一段。 */
    private void speakChain(List<String> parts, int index, int generation) {
        if (generation != speakGeneration || index >= parts.size()) {
            return;
        }
        // 句子类区块用 SENTENCE 语速；单字与组词用 CHAR 慢速，便于跟读
        TtsManager.Preset preset = index == 0 ? TtsManager.Preset.CHAR
                : TtsManager.Preset.SENTENCE;
        TtsManager.get(requireContext()).speak(parts.get(index), preset,
                () -> speakChain(parts, index + 1, generation));
    }

    /**
     * 构造播报串，顺序：字+拼音 → 组词 → 例句 → 字族 → 同音 → 形近（含口诀）。
     * 静态方法便于自检直接验证「有内容就读、没内容不读」。
     */
    public static List<String> speakParts(LitDataRepository.CharInfo info) {
        List<String> parts = new ArrayList<>();
        String zi = info == null ? "" : info.zi;
        String pinyin = info == null ? "" : info.pinyin;
        // 第一段读「字，拼音」；没有拼音时只读字，不编造
        parts.add(pinyin.isEmpty() || zi.isEmpty()
                ? zi : zi + "，" + pinyin);
        if (pinyin.isEmpty() || zi.isEmpty()) {
            return parts;
        }

        List<String> words = wordsOf(info);
        if (!words.isEmpty()) {
            parts.add("组词，" + android.text.TextUtils.join("、", words));
        }
        if (info.sentence != null && !info.sentence.isEmpty()) {
            parts.add("例句，" + info.sentence);
        }
        List<String> family = familyCharsOf(info, zi);
        if (!family.isEmpty()) {
            parts.add("字族，" + android.text.TextUtils.join("、", family));
        }
        List<String> homophones = homophoneCharsOf(info);
        if (!homophones.isEmpty()) {
            parts.add("同音，" + android.text.TextUtils.join("、", homophones));
        }
        List<String> confusables = confusableCharsOf(info, zi);
        if (!confusables.isEmpty()) {
            String tip = confuseTipOf(info);
            parts.add("形近，" + android.text.TextUtils.join("、", confusables)
                    + (tip.isEmpty() ? "" : "。" + tip));
        }
        return parts;
    }

    private void toggleSave() {
        boolean removed = LitUi.toggleSaved(requireContext(), zi);
        refreshSaveButton();
        // 按钮文字变了但焦点没动，读屏不会主动重念，这里主动播一次
        binding.btnSave.announceForAccessibility(
                getString(removed ? R.string.lit_removed_toast : R.string.lit_saved_toast));
        Toast.makeText(requireContext(),
                removed ? R.string.lit_removed_toast : R.string.lit_saved_toast,
                Toast.LENGTH_SHORT).show();
    }

    private void refreshSaveButton() {
        boolean saved = ProgressStore.get(requireContext()).data().savedChars.contains(zi);
        binding.btnSave.setText(saved ? R.string.lit_btn_saved : R.string.lit_btn_save);
    }

    @Override
    public void onDestroyView() {
        // 让进行中的播报链失效：onDone 回调里 generation 不匹配就不再往下播，
        // 避免返回上一页后还在读上一条字卡的内容
        speakGeneration++;
        PageVoice.stop(this);
        super.onDestroyView();
        binding = null;
    }
}
