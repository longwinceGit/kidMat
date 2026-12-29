package com.kidsmat.app.ui.english;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.databinding.FragmentWordHouseBinding;
import com.kidsmat.app.core.ui.LoadGuard;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.core.ui.Ui;

import java.util.List;

/**
 * 单词小屋：8 个主题 × 10 个词，图文对照点读。
 * <p>
 * 左栏主题、右栏 5×2 词格。点词 = 播英文 + 底部显示音标与中文，
 * 一屏之内「看到图 → 听到音 → 知道意思」三件事同时完成。
 *
 * <h3>为什么按主题而不是按字母序</h3>
 * 启蒙阶段记单词靠的是「场景挂钩」：{@code cat/dog/pig/fish} 一起记，
 * 孩子脑子里是一幅农场图；按字母序 {@code apple/cat/dog} 之间没有语义联系，
 * 记忆成本高得多。8 个主题正好覆盖幼儿生活半径。
 */
public class WordHouseFragment extends Fragment {

    /** 每行 5 个词，10 个词正好两行。 */

    private FragmentWordHouseBinding binding;
    private EnglishRepository repo;
    private String currentTheme;
    private View currentThemeView;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentWordHouseBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        LoadGuard.run(this, () -> {
            repo = EnglishRepository.get(requireContext());
            buildThemes();
            if (!repo.themes().isEmpty()) {
                // 首个主题的选中态要落到第一张 tab 上，否则进页面看不出「当前是哪个分类」
                selectTheme(repo.themes().get(0),
                        binding.themeRow.getChildCount() > 0 ? binding.themeRow.getChildAt(0) : null);
            }
        });
    }

    // ------------------------------------------------------------------
    // 主题列
    // ------------------------------------------------------------------

    private void buildThemes() {
        binding.themeRow.removeAllViews();
        for (String theme : repo.themes()) {
            TextView tab = new TextView(requireContext());
            tab.setText(repo.themeName(theme));
            Ui.textSize(tab, R.dimen.text_size_title_card);
            tab.setGravity(Gravity.CENTER);
            tab.setIncludeFontPadding(false);
            tab.setSingleLine(true);
            tab.setEllipsize(android.text.TextUtils.TruncateAt.END);
            // 统一走 tv_tab_selector：选中态 = state_selected（与拼音/报告的 tab 一致），
            // 不再用主按钮冒充选中。tv_tab_selector 不带内边距，下面的 setPadding 才是最终值。
            tab.setPadding(dp(4), dp(4), dp(4), dp(4));
            tab.setMinHeight(dp(40));
            tab.setFocusable(true);
            tab.setClickable(true);
            tab.setBackgroundResource(R.drawable.tv_tab_selector);
            tab.setTextColor(ContextCompat.getColorStateList(requireContext(),
                    R.color.tv_tab_text_color));
            // 8 个 tab 等分整行宽度；高度随内容自适应，最小 40dp 保证描边与文字余量
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            tab.setLayoutParams(lp);
            tab.setOnClickListener(v -> {
                if (theme.equals(currentTheme)) {
                    return;
                }
                selectTheme(theme, tab);
            });
            binding.themeRow.addView(tab);
        }
        // TV 无触摸：进页面先给第一个主题焦点，遥控器才动得起来
        if (binding.themeRow.getChildCount() > 0) {
            FocusUtil.requestFocusWhenReady(binding.themeRow.getChildAt(0));
        }
    }

    private void selectTheme(String theme, View view) {
        currentTheme = theme;
        if (currentThemeView != null) {
            currentThemeView.setSelected(false);
        }
        currentThemeView = view;
        if (view != null) {
            view.setSelected(true);
        }
        renderWords(theme);
        binding.tvDetail.setText(getString(R.string.english_word_pick));
    }

    // ------------------------------------------------------------------
    // 词格
    // ------------------------------------------------------------------

    private void renderWords(String theme) {
        binding.wordGrid.removeAllViews();
        List<EnglishRepository.Word> words = repo.wordsOfTheme(theme);
        // 列数按档位来：手机 2 / 平板 3 / 电视 5（见 ScreenConfig#wordColumns）
        final int columns = ScreenConfig.get().wordColumns();
        for (int i = 0; i < words.size(); i += columns) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            // 行高按剩余空间均分（0dp + weight），两行永远刚好填满，不会溢出
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            for (int j = i; j < Math.min(i + columns, words.size()); j++) {
                row.addView(buildCell(words.get(j)));
            }
            for (int j = words.size() - i; j < columns; j++) {
                View placeholder = new View(requireContext());
                placeholder.setLayoutParams(cellParams());
                row.addView(placeholder);
            }
            binding.wordGrid.addView(row);
        }
    }

    private LinearLayout.LayoutParams cellParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        return lp;
    }

    private View buildCell(EnglishRepository.Word word) {
        Context ctx = requireContext();
        LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setLayoutParams(cellParams());
        cell.setBackgroundResource(R.drawable.tv_focus_selector);
        cell.setClickable(true);
        cell.setFocusable(true);
        cell.setPadding(dp(6), dp(6), dp(6), dp(6));

        TextView emoji = new TextView(ctx);
        emoji.setText(word.emoji);
        Ui.textSize(emoji, R.dimen.text_size_display);
        emoji.setIncludeFontPadding(false);
        emoji.setGravity(Gravity.CENTER);
        cell.addView(emoji);

        TextView text = new TextView(ctx);
        text.setText(word.word);
        Ui.textSize(text, R.dimen.text_size_word_en);
        text.setIncludeFontPadding(false);
        text.setTextColor(ContextCompat.getColor(ctx, R.color.kid_teal));
        text.setGravity(Gravity.CENTER);
        cell.addView(text);

        TextView zh = new TextView(ctx);
        zh.setText(word.zh);
        Ui.textSize(zh, R.dimen.text_size_word_zh);
        zh.setIncludeFontPadding(false);
        zh.setTextColor(ContextCompat.getColor(ctx, R.color.text_body_secondary));
        zh.setGravity(Gravity.CENTER);
        cell.addView(zh);

        cell.setOnClickListener(v -> onWordClick(word));
        return cell;
    }

    private void onWordClick(EnglishRepository.Word word) {
        StringBuilder sb = new StringBuilder();
        sb.append(word.emoji).append("  ").append(word.word);
        if (!word.ipa.isEmpty()) {
            sb.append("  ").append(word.ipa);
        }
        sb.append("  ").append(word.zh);
        if (word.isCvc()) {
            // CVC 词顺带提示词族，为「拼读合词」题型预埋认知
            sb.append("  ·  词族 ").append(word.family);
        }
        binding.tvDetail.setText(sb.toString());

        TtsManager.get(requireContext()).speakEnglish(
                word.word, TtsManager.Preset.CHAR, this::toastOffline);
    }

    private void toastOffline() {
        if (binding == null) {
            return;
        }
        Toast.makeText(requireContext(), R.string.english_tts_offline, Toast.LENGTH_SHORT).show();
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
