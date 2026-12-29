package com.kidsmat.app.ui.math;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.R;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.core.engine.SubjectLevelPlan;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentLevelMapBinding;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.ui.common.LevelCardFactory;
import com.kidsmat.app.ui.practice.PracticeFragment;

/**
 * 闯关地图：{@value SubjectLevelPlan#LEVEL_COUNT} 关网格卡片，星数解锁。
 * <p>
 * 解锁规则：第 1 关始终开放；第 N 关需第 N-1 关至少 1 星。
 * 每关固定的是<b>难度</b>而非题目：难度按 {@link SubjectLevelPlan#difficultyOf(int)}
 * 映射到 L1~L5（每档 2 关），题目每次进入重出（{@link SubjectLevelPlan#freshSeed}），
 * 星数取历史最高。
 */
public class LevelMapFragment extends Fragment {

    private FragmentLevelMapBinding binding;
    /** 关卡卡按关号索引（1..10）；重建时会换成新的一批 View。 */
    private final View[] cards = new View[SubjectLevelPlan.LEVEL_COUNT + 1];
    /**
     * 离开页面时焦点所在的关号，-1 表示没有记录。
     * <p>
     * 原来 onResume 无条件重建后把焦点抢到「下一关」，孩子从第 3 关做完题返回，
     * 焦点直接跳到第 4 关，刚才那一关的星星涨没涨根本看不到，也有「我被挪走了」的失位感。
     * 现在按关号记住位置，返回时还回原卡。
     */
    private int lastFocusedLevel = -1;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLevelMapBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        buildLevels();
    }

    private void buildLevels() {
        binding.rowTop.removeAllViews();
        binding.rowBottom.removeAllViews();
        // 焦点目标延后到循环结束再请求：卡片此刻还没 addView，requestFocus 必然失败，
        // 结果是进了闯关页按方向键之前完全没焦点（真机走查发现）
        ProgressData data = ProgressStore.get(requireContext()).data();
        int margin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        // 与布局一致：固定 5 列 × 2 行，每行 5 关
        final int columns = SubjectLevelPlan.LEVEL_COUNT / 2;
        // 与识字花园一致：锁定卡 focusable=false，方向键由系统默认焦点搜索跳过，
        // 不需要手写 nextFocus* 链（手写链在动态 addView 场景下容易指向失效 id）
        for (int i = 1; i <= SubjectLevelPlan.LEVEL_COUNT; i++) {
            LinearLayout row = i <= columns ? binding.rowTop : binding.rowBottom;
            final int levelNo = i;
            int stars = SubjectLevelPlan.stars(data, Subject.MATH, i);
            boolean unlocked = SubjectLevelPlan.unlocked(data, Subject.MATH, i);

            // 卡片长相由 LevelCardFactory 统一（三张地图同一套三行结构）
            String subtitle = unlocked
                    ? getString(R.string.level_card_difficulty, SubjectLevelPlan.difficultyOf(i))
                    : getString(R.string.lit_map_locked);
            LinearLayout card = LevelCardFactory.build(requireContext(), null,
                    getString(R.string.level_card_title, i), stars, subtitle, unlocked,
                    margin, () -> openLevel(levelNo));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (row.getChildCount() > 0) {
                lp.setMarginStart(margin);
            }
            cards[i] = card;
            row.addView(card, lp);
        }

        // 目标关：优先「刚才在的那一关」；没有记录或它已不可聚焦时，
        // 退回 nextLevel（全三星后回第 1 关）。目标卡此刻已 addView，可以安全请求焦点
        int target = lastFocusedLevel > 0 && cards[lastFocusedLevel] != null
                && cards[lastFocusedLevel].isFocusable()
                ? lastFocusedLevel : SubjectLevelPlan.nextLevel(data, Subject.MATH);
        FocusUtil.requestFocusWhenReady(cards[target]);
    }

    private void openLevel(int levelIndex) {
        // S6-5：关卡提示音降级为 UI 通道——已在播的内容（题干/欢迎语）不被它抢占，
        // 反过来它若碰到在播内容会被直接丢弃。进关后题干照常播，不会"播一半被提示音截断"。
        TtsManager.get(requireContext())
                .speakUi(getString(R.string.tts_level_start, levelIndex), TtsManager.Preset.SENTENCE, this);
        Bundle args = new Bundle();
        args.putString(PracticeFragment.ARG_SUBJECT, Subject.MATH.key);
        args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_LEVEL);
        args.putInt(PracticeFragment.ARG_LEVEL_INDEX, levelIndex);
        // 不 setPopUpTo：闯关地图留在回退栈里，做题返回回到这里（onResume 刷新星数）
        NavHostFragment.findNavController(this)
                .navigate(R.id.practiceFragment, args);
    }

    @Override
    public void onPause() {
        super.onPause();
        // 进做题页前先记下焦点在哪一关，返回时 buildLevels 会还回去
        for (int i = 1; i < cards.length; i++) {
            if (cards[i] != null && cards[i].isFocused()) {
                lastFocusedLevel = i;
                break;
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        buildLevels(); // 闯关回来刷新星数
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // 离开页面立即停播，防止欢迎语/点读在返回后继续响
        PageVoice.stop(this);
        binding = null;
    }
}
