package com.kidsmat.app.ui.parent;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentReviewDetailBinding;
import com.kidsmat.app.model.ProgressData;

import java.util.List;

/**
 * 家长中心·逐题复盘：按快照还原当时题目与孩子选择，按确定键朗读。
 */
public class ReviewDetailFragment extends Fragment {

    private FragmentReviewDetailBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentReviewDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        List<ProgressData.PracticeRecord> records =
                ProgressStore.get(requireContext()).data().records;
        int index = getArguments() == null ? -1
                : getArguments().getInt(ReviewListFragment.ARG_RECORD_INDEX, -1);
        if (index < 0 || index >= records.size()) {
            binding.tvDetailSummary.setText(R.string.parent_review_empty);
            return;
        }
        ProgressData.PracticeRecord record = records.get(index);
        binding.tvDetailSummary.setText(getString(R.string.parent_review_summary,
                modeName(record), record.total, record.correct));

        List<ProgressData.AnswerSnapshot> answers = record.answers;
        if (answers == null || answers.isEmpty()) {
            binding.detailRows.addView(ParentUi.note(requireContext(),
                    getString(R.string.parent_review_legacy)));
            return;
        }

        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);
        for (int i = 0; i < answers.size(); i++) {
            ProgressData.AnswerSnapshot a = answers.get(i);
            String title = getString(R.string.parent_review_q, i + 1)
                    + "  " + getString(a.correct
                            ? R.string.parent_review_right : R.string.parent_review_wrong);
            String body = a.title
                    + "\n" + getString(R.string.parent_review_your_answer,
                            a.selected == null ? "—" : a.selected)
                    + "\n" + getString(R.string.parent_review_correct_answer, a.answer)
                    + (a.hint == null || a.hint.isEmpty()
                            ? "" : "\n" + a.hint)
                    + "\n" + getString(R.string.parent_review_speak);
            LinearLayout card = ParentUi.entryCard(requireContext(), title, body);
            TextView titleView = (TextView) card.getChildAt(0);
            titleView.setTextColor(ContextCompat.getColor(requireContext(),
                    a.correct ? R.color.state_success : R.color.error));
            final String speech = a.title + "。" + getString(
                    R.string.parent_review_correct_answer, a.answer);
            card.setOnClickListener(v ->
                    TtsManager.get(requireContext()).speak(
                            speech, TtsManager.Preset.TITLE));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = gap;
            binding.detailRows.addView(card, lp);
        }
        if (binding.detailRows.getChildCount() > 0) {
            FocusUtil.requestFocusWhenReady(binding.detailRows.getChildAt(0));
        }
    }

    private String modeName(ProgressData.PracticeRecord record) {
        String mode = record.mode;
        if (mode == null) {
            return getString(R.string.parent_review_mode_practice);
        }
        switch (mode) {
            case "level":
                return getString(R.string.parent_review_mode_level);
            case "scene":
                return getString(R.string.parent_review_mode_scene);
            case "focus":
                return getString(R.string.parent_review_mode_focus);
            case "lit":
                return getString(R.string.parent_review_mode_lit);
            case "theme":
                return getString(R.string.parent_review_mode_theme);
            default:
                return getString(R.string.parent_review_mode_practice);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // 离开页面立即停播，防止欢迎语/点读在返回后继续响
        PageVoice.stop(this);
        binding = null;
    }
}
