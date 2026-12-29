package com.kidsmat.app.ui.pinyin;

import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.databinding.FragmentPinyinToneBinding;
import com.kidsmat.app.core.ui.LoadGuard;
import com.kidsmat.app.core.ui.Ui;

/**
 * 声调舞台：同一个音节的四个声调纵向对照。
 * <p>
 * 幼小衔接阶段孩子分不清二声和三声，光讲「上扬」「先降后升」没用，
 * 必须把 {@code bā bá bǎ bà} 摆在一起，配上「八 拔 把 爸」四个熟悉的字，
 * 让抽象的调号落在具体的语音上。
 * <p>
 * 调号一律由 {@link PinyinRepository#withTone} 现场生成，
 * 数据里不存带调字符串，避免出现 {@code a} + 组合符 这种在电视上渲染成方块的写法。
 */
public class PinyinToneFragment extends Fragment {

    /** 八个带完整四声例字的常用音节，覆盖单韵母、复韵母、鼻韵母。 */
    private static final String[] SYLLABLES = {"ba", "ma", "pao", "mao", "fei", "fan", "bi", "mi"};

    private static final String[] TONE_NAMES = {"第一声", "第二声", "第三声", "第四声"};

    private FragmentPinyinToneBinding binding;
    private PinyinRepository repo;
    private String selected = "ba";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPinyinToneBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        LoadGuard.run(this, () -> {
            repo = PinyinRepository.get(requireContext());
            buildSyllableRow();
            render(selected);
        });
    }

    // ------------------------------------------------------------------
    // 音节选择
    // ------------------------------------------------------------------

    private void buildSyllableRow() {
        LinearLayout row = binding.rowSyllable;
        row.removeAllViews();
        for (String s : SYLLABLES) {
            TextView chip = new TextView(requireContext());
            chip.setText(s);
            Ui.textSize(chip, R.dimen.text_size_pinyin_chip);
            chip.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1f);
            lp.setMarginEnd(dp(8));
            chip.setLayoutParams(lp);
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                selected = s;
                styleRow();
                render(s);
            });
            row.addView(chip);
        }
        styleRow();
    }

    private void styleRow() {
        LinearLayout row = binding.rowSyllable;
        for (int i = 0; i < row.getChildCount() && i < SYLLABLES.length; i++) {
            TextView chip = (TextView) row.getChildAt(i);
            boolean on = SYLLABLES[i].equals(selected);
            // 统一 tab 选中态：state_selected + 状态色文字（全 App 一套）
            chip.setSelected(on);
            chip.setBackgroundResource(R.drawable.tv_tab_selector);
            chip.setTextColor(ContextCompat.getColorStateList(requireContext(),
                    R.color.tv_tab_text_color));
        }
    }

    // ------------------------------------------------------------------
    // 四声对照
    // ------------------------------------------------------------------

    private void render(String plain) {
        LinearLayout list = binding.toneList;
        list.removeAllViews();

        PinyinRepository.Syllable s = repo.syllable(plain);
        if (s == null || !s.hasTones()) {
            return;
        }

        for (int tone = 1; tone <= 4; tone++) {
            String marked = PinyinRepository.withTone(plain, tone);
            String zi = s.tones.get(tone - 1);
            list.addView(buildToneRow(tone, marked, zi));
        }
    }

    private View buildToneRow(int tone, String marked, String zi) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // 行高 58dp：四行 4×(58+4)=248dp，加上标题、音节行、口诀条
        // 刚好一屏放下；用 72dp 时第四声会被挤到屏幕外
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(58));
        lp.setMargins(0, dp(2), 0, dp(2));
        row.setLayoutParams(lp);
        row.setBackgroundResource(R.drawable.tv_focus_selector);
        row.setClickable(true);
        row.setFocusable(true);
        row.setPadding(dp(20), 0, dp(20), 0);

        TextView name = new TextView(requireContext());
        name.setText(TONE_NAMES[tone - 1]);
        Ui.textSize(name, R.dimen.text_size_title);
        name.setTextColor(getResources().getColor(R.color.text_body_secondary, null));
        name.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(name);

        TextView glyph = new TextView(requireContext());
        glyph.setText(marked);
        Ui.textSize(glyph, R.dimen.text_size_pinyin_tone_glyph);
        glyph.setTextColor(getResources().getColor(R.color.kid_teal, null));
        glyph.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        glyph.setGravity(Gravity.CENTER);
        row.addView(glyph);

        TextView example = new TextView(requireContext());
        example.setText(getString(R.string.example_like, zi));
        Ui.textSize(example, R.dimen.text_size_title_card);
        example.setTextColor(getResources().getColor(R.color.text_body, null));
        example.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(example);

        row.setOnClickListener(v -> {
            // 播例字而不是带调拼音串
            TtsManager.get(requireContext()).speak(zi, TtsManager.Preset.CHAR);
            binding.getRoot().announceForAccessibility(zi);
        });
        return row;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // 离开页面立即停播，防止欢迎语/点读在返回后继续响
        PageVoice.stop(this);
        binding = null;
    }
}
