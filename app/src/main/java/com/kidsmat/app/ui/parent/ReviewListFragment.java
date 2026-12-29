package com.kidsmat.app.ui.parent;

import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentReviewListBinding;
import com.kidsmat.app.model.ProgressData;

import java.util.Locale;

/**
 * 家长中心·练习复盘列表：倒序列出最近 50 轮练习，点击进入逐题复盘。
 */
public class ReviewListFragment extends Fragment {

    /** 复盘详情参数：记录在 ProgressData.records 中的下标。 */
    public static final String ARG_RECORD_INDEX = "recordIndex";

    private FragmentReviewListBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentReviewListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        buildList();
    }

    private void buildList() {
        binding.reviewRows.removeAllViews();
        java.util.List<ProgressData.PracticeRecord> records =
                ProgressStore.get(requireContext()).data().records;
        if (records.isEmpty()) {
            binding.reviewRows.addView(ParentUi.note(requireContext(),
                    getString(R.string.parent_review_empty)));
            return;
        }
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);
        for (int i = records.size() - 1; i >= 0; i--) {
            final int index = i;
            ProgressData.PracticeRecord record = records.get(i);
            String time = DateFormat.format("MM-dd HH:mm", record.time).toString();
            String mode = modeName(record);
            String title = time + " · "
                    + getString(R.string.parent_review_item,
                            mode, record.total, record.correct);
            LinearLayout card = ParentUi.entryCard(requireContext(), title,
                    getString(R.string.parent_review_seed, record.seed));
            card.setOnClickListener(v -> {
                Bundle args = new Bundle();
                args.putInt(ARG_RECORD_INDEX, index);
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_review_to_detail, args);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = gap;
            binding.reviewRows.addView(card, lp);
        }
        if (binding.reviewRows.getChildCount() > 0) {
            FocusUtil.requestFocusWhenReady(binding.reviewRows.getChildAt(0));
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
        binding = null;
    }
}
