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
import androidx.fragment.app.Fragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.EnglishRepository;
import com.kidsmat.app.databinding.FragmentLetterGardenBinding;
import com.kidsmat.app.core.ui.LoadGuard;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.core.ui.Ui;

import java.util.List;

/**
 * 字母乐园：26 个字母的点读台。
 * <p>
 * 页面结构照抄 {@code PinyinMapFragment}：网格点选 + 底部详情条。
 * 格子内字母与音标两行用 weight 分配高度，并显式设 padding 覆盖
 * {@code tv_focus_selector} 自带的 12dp 内边距，避免 TV 上音标被裁。
 * <p>
 * 但多了一个关键设计——<b>字母名与字母音是两个按钮</b>。
 *
 * <h3>为什么必须分开</h3>
 * 中国孩子学英语最常见的错误，是把字母名当成字母音：
 * {@code A} 叫 /eɪ/，可是在 {@code apple} 里读 /æ/。
 * 如果 UI 只有一个喇叭，孩子点一下听到 /eɪ/，就会认为 A 在单词里也读 /eɪ/，
 * 之后 {@code cat} 会被读成 /siː-eɪ-tiː/，自然拼读根本建立不起来。
 * <p>
 * 所以这里做成两个并列按钮，标签直接写明「字母名」「字母音」，
 * 视觉上就不允许混为一谈。
 *
 * <h3>朗读</h3>
 * 一律走 {@link TtsManager#speakEnglish}：在线合成 + 缓存，失败静音。
 * 字母名播大写字母本身（英文 TTS 读单个字母即标准读音 /biː/），
 * 字母音播例词（{@code ball}）—— 音标符号 TTS 读不出来。
 */
public class LetterGardenFragment extends Fragment {

    /** 26 个字母恒为 2 行（列数见 ScreenConfig#letterColumns），窄屏靠字号降档避免裁字。 */

    private FragmentLetterGardenBinding binding;
    private EnglishRepository repo;
    private EnglishRepository.Letter current;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLetterGardenBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        LoadGuard.run(this, () -> {
            repo = EnglishRepository.get(requireContext());
            buildGrid();
        });

        binding.btnName.setOnClickListener(v -> speakName());
        binding.btnSound.setOnClickListener(v -> speakSound());
    }

    // ------------------------------------------------------------------
    // 网格
    // ------------------------------------------------------------------

    private void buildGrid() {
        binding.grid.removeAllViews();
        List<EnglishRepository.Letter> letters = repo.letters();
        // 列数按档位来：手机 7 / 平板 9 / 电视 13（见 ScreenConfig#letterColumns）
        final int columns = ScreenConfig.get().letterColumns();
        View first = null;
        for (int i = 0; i < letters.size(); i += columns) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            for (int j = i; j < Math.min(i + columns, letters.size()); j++) {
                View cell = buildCell(letters.get(j));
                if (first == null) {
                    first = cell;
                }
                row.addView(cell);
            }
            // 末行补空位，保证格宽与上一行完全一致（26 不是 13 的整数倍也无所谓）
            for (int j = letters.size() - i; j < columns; j++) {
                View placeholder = new View(requireContext());
                placeholder.setLayoutParams(cellParams());
                row.addView(placeholder);
            }
            binding.grid.addView(row);
        }
        // TV 没有触摸，进页面必须主动给焦点，否则遥控器按确定毫无反应
        FocusUtil.requestFocusWhenReady(first);
    }

    private LinearLayout.LayoutParams cellParams() {
        // 格子高度走 letter_cell_min_height 令牌：手机 62 / 平板 72 / 电视 72dp。
        // 电视两行合计 144dp + 行间 margin 16dp = 160dp，grid 区约 171dp 放得下；
        // 再高就会把第二行挤出去，所以电视档刻意不随字号一起放大。
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, Ui.dimen(requireContext(), R.dimen.letter_cell_min_height), 1f);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        return lp;
    }

    private View buildCell(EnglishRepository.Letter letter) {
        Context ctx = requireContext();
        LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setLayoutParams(cellParams());
        cell.setBackgroundResource(R.drawable.tv_focus_selector);
        // 必须显式设 padding：tv_focus_selector 自带 tv_focus_padding（TV 上 12dp），
        // 62dp 高的格子减掉上下各 12dp 只剩 38dp，音标那行会被裁掉。
        cell.setPadding(dp(4), dp(6), dp(4), dp(6));
        cell.setClickable(true);
        cell.setFocusable(true);

        // 两行按 weight 分配格子内部高度，各自居中，互不挤压
        TextView glyph = new TextView(ctx);
        glyph.setText(letter.upper + letter.lower);
        Ui.textSize(glyph, R.dimen.text_size_letter_glyph);
        glyph.setIncludeFontPadding(false);
        glyph.setTextColor(getResources().getColor(R.color.kid_blue, null));
        glyph.setGravity(Gravity.CENTER);
        glyph.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.2f));
        cell.addView(glyph);

        TextView name = new TextView(ctx);
        name.setText(letter.nameIpa);
        // 音标宽度受限（/eɪ/、/ˈæpl/），单列令牌分档，并独占一行防裁切
        Ui.textSize(name, R.dimen.text_size_pron);
        name.setIncludeFontPadding(false);
        name.setTextColor(getResources().getColor(R.color.text_body_secondary, null));
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.8f));
        cell.addView(name);

        cell.setOnClickListener(v -> select(letter));
        return cell;
    }

    // ------------------------------------------------------------------
    // 详情
    // ------------------------------------------------------------------

    private void select(EnglishRepository.Letter letter) {
        current = letter;
        binding.tvBigLetter.setText(letter.upper + letter.lower);
        binding.tvWord.setText(letter.emoji + "  " + letter.word);
        binding.btnName.setText(getString(R.string.english_letter_name) + " " + letter.nameIpa);
        binding.btnSound.setText(getString(R.string.english_letter_sound) + " " + letter.soundIpa);
        speakName();
    }

    /** 播字母名：读大写字母本身，英文 TTS 自然给出 /biː/。 */
    private void speakName() {
        if (current == null) {
            return;
        }
        TtsManager.get(requireContext()).speakEnglish(
                current.upper, TtsManager.Preset.CHAR, this::toastOffline);
    }

    /** 播字母音：读音标读不出来，改播例词，孩子从例词开头取音。 */
    private void speakSound() {
        if (current == null) {
            return;
        }
        TtsManager.get(requireContext()).speakEnglish(
                current.word, TtsManager.Preset.CHAR, this::toastOffline);
    }

    /** 英语不降级本地 TTS（TV 盒子英文包缺失会读成中式发音），所以只提示不发音。 */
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
