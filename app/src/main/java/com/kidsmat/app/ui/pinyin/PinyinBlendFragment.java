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
import com.kidsmat.app.databinding.FragmentPinyinBlendBinding;
import com.kidsmat.app.core.ui.LoadGuard;
import com.kidsmat.app.core.ui.Ui;

/**
 * 拼读工厂：选声母 + 选韵母，实时拼出音节。
 * <p>
 * 教学逻辑就一条：<b>拼出来的音必须对应一个真实的字</b>。
 * 所以合成后立刻给出例字并朗读（{@code b + a = ba，像「八」}），
 * 让孩子把抽象的音节和已知的语音连起来；拼不成的情况（{@code b + ü}）
 * 明确提示「不能拼」，这本身也是拼音规则的一部分。
 *
 * <h3>为什么不朗读拼音串</h3>
 * 结果台的 {@code ba} 只用于显示，朗读一律播例字。把 {@code ba}
 * 交给中文 TTS 会被当作英文字母串读出来。
 */
public class PinyinBlendFragment extends Fragment {

    /** 声母行：教材前两周的八个声母，够玩且不会一上来就挫败。 */
    private static final String[] INITIALS = {"b", "p", "m", "f", "d", "t", "n", "l"};
    /** 韵母行：4 个单韵母 + 2 个复韵母 + 2 个鼻韵母，覆盖常见拼合。 */
    private static final String[] FINALS = {"a", "o", "e", "i", "u", "ü", "ai", "ao", "an", "en"};

    private FragmentPinyinBlendBinding binding;
    private PinyinRepository repo;
    private String selectedInitial = "b";
    private String selectedFinal = "a";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPinyinBlendBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        LoadGuard.run(this, () -> {
            repo = PinyinRepository.get(requireContext());
            buildRow(binding.rowInitial, INITIALS, true);
            buildRow(binding.rowFinal, FINALS, false);
            refresh(false);
        });
    }

    // ------------------------------------------------------------------
    // 选择行
    // ------------------------------------------------------------------

    private void buildRow(LinearLayout row, String[] items, boolean isInitial) {
        row.removeAllViews();
        for (String item : items) {
            TextView chip = new TextView(requireContext());
            chip.setText(item);
            Ui.textSize(chip, R.dimen.text_size_pinyin_chip);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(4), dp(8), dp(4), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(56), 1f);
            lp.setMarginEnd(dp(8));
            chip.setLayoutParams(lp);
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                if (isInitial) {
                    selectedInitial = item;
                } else {
                    selectedFinal = item;
                }
                styleRow(binding.rowInitial, INITIALS, selectedInitial);
                styleRow(binding.rowFinal, FINALS, selectedFinal);
                refresh(true);
            });
            row.addView(chip);
        }
        styleRow(row, items, isInitial ? selectedInitial : selectedFinal);
    }

    private void styleRow(LinearLayout row, String[] items, String selected) {
        for (int i = 0; i < row.getChildCount() && i < items.length; i++) {
            TextView chip = (TextView) row.getChildAt(i);
            boolean on = items[i].equals(selected);
            // 统一 tab 选中态：state_selected + 状态色文字（全 App 一套）
            chip.setSelected(on);
            chip.setBackgroundResource(R.drawable.tv_tab_selector);
            chip.setTextColor(ContextCompat.getColorStateList(requireContext(),
                    R.color.tv_tab_text_color));
        }
    }

    // ------------------------------------------------------------------
    // 合成
    // ------------------------------------------------------------------

    private void refresh(boolean speak) {
        String plain = plainOf(selectedInitial, selectedFinal);
        boolean legal = repo.isLegal(selectedInitial, selectedFinal);

        if (!legal) {
            binding.tvResult.setText(getString(R.string.pinyin_blend_cannot,
                    selectedInitial, selectedFinal));
            binding.tvExample.setText("");
            return;
        }

        binding.tvResult.setText(getString(R.string.pinyin_blend_result,
                selectedInitial, selectedFinal, plain));

        PinyinRepository.Syllable s = repo.syllable(plain);
        String zi = s != null && s.hasTones() ? s.tones.get(0) : null;
        if (zi == null) {
            binding.tvExample.setText("");
            return;
        }
        binding.tvExample.setText(getString(R.string.example_like, zi));
        if (speak) {
            // 只播例字，不播拼音串
            TtsManager.get(requireContext()).speak(zi, TtsManager.Preset.CHAR);
        }
    }

    /** 声母 + 韵母 的书写形式（j/q/x 遇 ü 去点，目前声母行没有 j/q/x，保留规则）。 */
    private String plainOf(String initial, String finalId) {
        String f = finalId;
        if (("j".equals(initial) || "q".equals(initial) || "x".equals(initial))
                && f.startsWith("ü")) {
            f = "u" + f.substring(1);
        }
        return initial + f;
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
