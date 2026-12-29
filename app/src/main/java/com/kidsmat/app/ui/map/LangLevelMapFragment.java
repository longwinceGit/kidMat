package com.kidsmat.app.ui.map;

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
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentLangLevelMapBinding;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.ui.common.LevelCardFactory;
import com.kidsmat.app.ui.practice.PracticeFragment;

/**
 * 拼音 / 英语闯关地图：与数学闯关同一套规则（{@link SubjectLevelPlan}）。
 * <p>
 * 页面本身不区分学科逻辑，只靠导航参数里的 {@link #ARG_SUBJECT} 决定标题、
 * 进度键和出题学科；两张地图共用这一份实现，避免复制两份 UI 代码。
 * 关卡固定难度但每次进入重新出题，见 {@link SubjectLevelPlan#freshSeed}。
 */
public class LangLevelMapFragment extends Fragment {

    /** 导航参数：学科，只接受拼音/英语。 */
    public static final String ARG_SUBJECT = "subject";

    private FragmentLangLevelMapBinding binding;
    private Subject subject = Subject.PINYIN;
    /** 关卡卡按关号索引（1..10）；每次 buildLevels 换成新的一批 View。 */
    private final View[] cards = new View[SubjectLevelPlan.LEVEL_COUNT + 1];
    /** 离开页面时焦点所在的关号（-1 表示没记录），返回时还回原卡，见 LevelMapFragment 同名注释。 */
    private int lastFocusedLevel = -1;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLangLevelMapBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        String key = getArguments() == null
                ? Subject.PINYIN.key : getArguments().getString(ARG_SUBJECT, Subject.PINYIN.key);
        subject = Subject.of(key);
        if (subject == Subject.MATH || subject == Subject.LITERACY) {
            subject = Subject.PINYIN;
        }
        binding.tvMapTitle.setText(subject == Subject.ENGLISH
                ? R.string.english_level_map_title : R.string.pinyin_level_map_title);
        buildLevels();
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
        if (binding != null) {
            buildLevels(); // 闯关回来刷新星数
        }
    }

    private void buildLevels() {
        binding.rowTop.removeAllViews();
        binding.rowBottom.removeAllViews();
        ProgressData data = ProgressStore.get(requireContext()).data();
        int margin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        final int columns = SubjectLevelPlan.LEVEL_COUNT / 2;

        for (int i = 1; i <= SubjectLevelPlan.LEVEL_COUNT; i++) {
            LinearLayout row = i <= columns ? binding.rowTop : binding.rowBottom;
            final int levelNo = i;
            int stars = SubjectLevelPlan.stars(data, subject, i);
            boolean unlocked = SubjectLevelPlan.unlocked(data, subject, i);

            LinearLayout card = LevelCardFactory.build(requireContext(), null,
                    getString(R.string.level_card_title, i), stars,
                    unlocked ? getString(R.string.level_card_difficulty,
                            SubjectLevelPlan.difficultyOf(i)) : getString(R.string.lit_map_locked),
                    unlocked, margin, () -> openLevel(levelNo));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            if (row.getChildCount() > 0) {
                lp.setMarginStart(margin);
            }
            cards[i] = card;
            row.addView(card, lp);
        }

        // 目标关：优先还回「刚才在的那一关」，没有记录时退回 nextLevel（全三星后回第 1 关）；
        // 锁定卡 focusable=false，方向键自动跳过
        int target = lastFocusedLevel > 0 && cards[lastFocusedLevel] != null
                && cards[lastFocusedLevel].isFocusable()
                ? lastFocusedLevel : SubjectLevelPlan.nextLevel(data, subject);
        FocusUtil.requestFocusWhenReady(cards[target]);
    }

    private void openLevel(int levelIndex) {
        // S6-5：关卡提示音降级为 UI 通道——已在播的内容（题干/欢迎语）不被它抢占，
        // 反过来它若碰到在播内容会被直接丢弃。拼音/英语地图共用本类。
        TtsManager.get(requireContext())
                .speakUi(getString(R.string.tts_level_start, levelIndex), TtsManager.Preset.SENTENCE, this);
        Bundle args = new Bundle();
        args.putString(PracticeFragment.ARG_SUBJECT, subject.key);
        args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_LEVEL);
        args.putInt(PracticeFragment.ARG_LEVEL_INDEX, levelIndex);
        // 不 setPopUpTo：地图留在回退栈，做题返回回到这里刷新星数
        NavHostFragment.findNavController(this)
                .navigate(R.id.practiceFragment, args);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // 离开页面立即停播，防止欢迎语/点读在返回后继续响
        PageVoice.stop(this);
        binding = null;
    }
}
