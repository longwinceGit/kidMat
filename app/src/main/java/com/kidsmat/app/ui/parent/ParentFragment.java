package com.kidsmat.app.ui.parent;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentParentBinding;
import com.kidsmat.app.model.ProgressData;

/**
 * 家长中心主页（P4）：学习概览 + 学习报告 / 练习复盘 / 家长设置三入口。
 */
public class ParentFragment extends Fragment {

    private FragmentParentBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentParentBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        buildEntries();
        if (binding.parentEntries.getChildCount() > 0) {
            FocusUtil.requestFocusWhenReady(binding.parentEntries.getChildAt(0));
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            buildStats();
        }
    }

    private void buildStats() {
        ProgressData data = ProgressStore.get(requireContext()).data();
        int total = 0;
        int correct = 0;
        for (int[] stat : data.typeStats.values()) {
            total += stat[0];
            correct += stat[1];
        }
        int stars = 0;
        for (Integer s : data.levelStars.values()) {
            stars += s == null ? 0 : s;
        }
        String acc = total == 0
                ? getString(R.string.parent_stat_empty)
                : Math.round(correct * 100f / total) + "%";

        binding.parentStats.removeAllViews();
        String[] values = {
                String.valueOf(total), acc, String.valueOf(stars),
                String.valueOf(data.savedChars.size())
        };
        String[] labels = {
                getString(R.string.parent_stat_total),
                getString(R.string.parent_stat_accuracy),
                // 空状态引导：没有星星时提示下一步去闯关（统计卡兼作行动入口文案）
                stars == 0
                        ? getString(R.string.parent_stat_stars_empty)
                        : getString(R.string.parent_stat_stars),
                getString(R.string.parent_stat_chars)
        };
        int[] valueColors = {R.color.kid_blue, R.color.kid_green,
                R.color.kid_amber, R.color.kid_purple};
        for (int i = 0; i < values.length; i++) {
            LinearLayout card = ParentUi.statCard(requireContext(), values[i], labels[i],
                    valueColors[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.setMarginStart((int) getResources().getDimensionPixelSize(R.dimen.spacing_md));
            }
            binding.parentStats.addView(card, lp);
        }
    }

    private void buildEntries() {
        binding.parentEntries.removeAllViews();
        String[] titles = {
                getString(R.string.parent_entry_report),
                getString(R.string.parent_entry_review),
                getString(R.string.parent_entry_settings)
        };
        String[] descs = {
                getString(R.string.parent_entry_report_desc),
                getString(R.string.parent_entry_review_desc),
                getString(R.string.parent_entry_settings_desc)
        };
        int[] actions = {
                R.id.action_parent_to_report,
                R.id.action_parent_to_review,
                R.id.action_parent_to_settings
        };
        String[] emojis = {"📊", "📋", "⚙️"};
        int[] badgeBgs = {R.color.kid_blue_container, R.color.kid_teal_container,
                R.color.kid_purple_container};
        int[] titleColors = {R.color.kid_blue, R.color.kid_teal, R.color.kid_purple};
        for (int i = 0; i < titles.length; i++) {
            final int actionId = actions[i];
            LinearLayout card = ParentUi.entryCardWithBadge(requireContext(), titles[i],
                    descs[i], emojis[i], badgeBgs[i], titleColors[i]);
            card.setOnClickListener(v ->
                    NavHostFragment.findNavController(this).navigate(actionId));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                lp.setMarginStart((int) getResources().getDimensionPixelSize(R.dimen.spacing_xl));
            }
            binding.parentEntries.addView(card, lp);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
