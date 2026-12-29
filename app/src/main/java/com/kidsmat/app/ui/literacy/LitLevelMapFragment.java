package com.kidsmat.app.ui.literacy;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.R;
import com.kidsmat.app.core.engine.LitLevelPlan;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentLitLevelMapBinding;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.ui.common.LevelCardFactory;
import com.kidsmat.app.ui.practice.PracticeFragment;
import com.kidsmat.app.core.ui.LoadGuard;

/**
 * 识字闯关地图（P4）：10 关 × 20 字，每关 8 题，三星解锁下一关。
 * <p>
 * 这张图是识字模块的主线，首页「闯关地图」卡指向它。进页面只靠视觉呈现
 * 关卡与星星——孩子扫一眼就知道<b>今天继续哪一关</b>；点开关卡时才通过
 * UI 通道播一句「第 N 关」，与另外三张地图一致（S6-5）。
 * <p>
 * 卡片上的「12/20」是本关已掌握的字数（连对 3 次算掌握），
 * 顶部「已掌握 N/200」是全模块进度。星星只说明「这轮答对了几题」，
 * 掌握度才说明「这些字记住了几个」，所以两个数都要显示。
 */
public class LitLevelMapFragment extends Fragment {

    private FragmentLitLevelMapBinding binding;
    /** 关卡卡按关号索引（1..10）；每次 build 换成新的一批 View。 */
    private final View[] cards = new View[LitLevelPlan.LEVEL_COUNT + 1];
    /** 离开页面时焦点所在的关号（-1 表示没记录），返回时还回原卡。 */
    private int lastFocusedLevel = -1;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLitLevelMapBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        LoadGuard.run(this, this::build);
    }

    @Override
    public void onPause() {
        super.onPause();
        // 进关前记下焦点在哪一关，返回时 build() 会还回去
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
        // 从闯关回来，星星和掌握数都会变
        if (binding != null) {
            build();
        }
    }

    private void build() {
        LitDataRepository repo = LitDataRepository.get(requireContext());
        ProgressData data = ProgressStore.get(requireContext()).data();
        binding.rowTop.removeAllViews();
        binding.rowBottom.removeAllViews();
        binding.tvMapProgress.setText(getString(R.string.lit_map_progress,
                LitLevelPlan.masteredInLevels(data, repo), repo.totalLevelChars()));

        int current = LitLevelPlan.nextLevel(data);
        View focusTarget = null;
        int margin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        for (int i = 1; i <= LitLevelPlan.LEVEL_COUNT; i++) {
            LitDataRepository.Level level = repo.level(i);
            boolean unlocked = LitLevelPlan.unlocked(data, i);
            View card = card(repo, data, i, level, unlocked, margin);
            LinearLayout row = i <= 5 ? binding.rowTop : binding.rowBottom;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (row.getChildCount() > 0) {
                lp.setMarginStart(margin);
            }
            row.addView(card, lp);
            cards[i] = card;
            if (unlocked && i == current) {
                focusTarget = card;
            }
        }
        // 优先还回「刚才在的那一关」；没有记录时退到「当前该打的那一关」，全三星后回第 1 关
        View remembered = lastFocusedLevel > 0 ? cards[lastFocusedLevel] : null;
        if (remembered != null && remembered.isFocusable()) {
            focusTarget = remembered;
        } else if (focusTarget == null) {
            focusTarget = binding.rowTop.getChildAt(0);
        }
        FocusUtil.requestFocusWhenReady(focusTarget);
    }

    /**
     * 一关的卡片（与数学/拼音英语地图同一套长相，见 {@link LevelCardFactory}）：
     * 标题行「📖 第 N 关」+ 星星行 + 副标题「主题 · 已掌握/本关字数」。
     * 锁定态置灰且不可聚焦，副标题换成解锁条件。
     */
    private View card(LitDataRepository repo, ProgressData data, int levelIndex,
                      LitDataRepository.Level level, boolean unlocked, int margin) {
        int stars = LitLevelPlan.stars(data, levelIndex);
        int mastered = LitLevelPlan.masteredInLevel(data, repo, levelIndex);
        int total = repo.charsOfLevel(levelIndex).size();
        String subtitle = unlocked
                ? (level == null ? "" : level.title) + " · " + mastered + "/" + total
                : getString(R.string.lit_map_locked);
        View card = LevelCardFactory.build(requireContext(),
                unlocked && level != null ? level.emoji : "🔒",
                getString(R.string.level_card_title, levelIndex),
                unlocked ? stars : 0, subtitle, unlocked, margin,
                () -> openLevel(levelIndex));
        // 识字卡片对孩子的关键是「这一关我还差几个字」，只念星星不够，
        // 所以把工厂给的通用描述换成「已掌握 X 个字，共 Y 个」
        if (unlocked) {
            card.setContentDescription(getString(R.string.a11y_lit_level_open,
                    getString(R.string.level_card_title, levelIndex), mastered, total));
        }
        return card;
    }

    /**
     * 进关：留在返回栈里，退出练习后回到地图继续挑下一关。
     * <p>
     * 三张地图现在都用同一套写法（不 setPopUpTo）：回退落回地图，
     * {@code onResume} 刷新星数并还回原卡焦点。识字一共 10 关，逐关往下打是常态，
     * 回地图比回首页顺手。
     */
    private void openLevel(int levelIndex) {
        // S6-5：与数学/拼音/英语三张地图行为对齐——进关播"第 N 关"提示音。
        // 走 UI 通道：不抢占在播题干，遇到在播内容直接丢弃。
        TtsManager.get(requireContext())
                .speakUi(getString(R.string.tts_level_start, levelIndex), TtsManager.Preset.SENTENCE, this);
        Bundle args = new Bundle();
        args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_LEVEL);
        args.putString(PracticeFragment.ARG_SUBJECT, Subject.LITERACY.key);
        args.putInt(PracticeFragment.ARG_LEVEL_INDEX, levelIndex);
        NavHostFragment.findNavController(this)
                .navigate(R.id.practiceFragment, args);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // S6-5：本页现在也播 UI 提示音了，离开时与另两张地图一样立即停播，
        // 防止返回后提示音残留。
        PageVoice.stop(this);
        binding = null;
    }
}
