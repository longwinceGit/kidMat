package com.kidsmat.app.ui.math;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.databinding.FragmentMathHomeBinding;
import com.kidsmat.app.ui.practice.PracticeFragment;

/**
 * 数学乐园首页：4 个入口（每日练习 / 闯关地图 / 生活数学 / 图形与时间）。
 * <p>
 * 学习报告不在这里：正确率与薄弱点是家长视角的指标，放在孩子每天都会路过的地方
 * 只会变成压力；入口统一收到家长中心（{@code ParentFragment}）。
 * 第四格换成「图形与时间」主题练习：图形 / 规律 / 分类 / 排序 / 认识时间五类
 * 题在每日练习的领域轮转里一整场只轮到一次，单独入口把这条课程线补齐。
 */
public class MathHomeFragment extends Fragment {

    /** 「图形与时间」主题包含的题型（顺序即轮转顺序）。 */
    private static final String THEME_TYPES = "shape,pattern,classify,ordering,clock";

    private FragmentMathHomeBinding binding;
    /** 欢迎语只在进入模块时播一次；进子页返回时本 Fragment 实例复用，不重播。 */
    private boolean welcomePlayed = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMathHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.cardPractice.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_math_to_practice));
        binding.cardLevel.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_math_to_level));
        binding.cardScene.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_math_to_scene));
        binding.cardTheme.setOnClickListener(v -> {
            Bundle args = new Bundle();
            args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_THEME);
            args.putString(PracticeFragment.ARG_THEME_TYPES, THEME_TYPES);
            args.putString(PracticeFragment.ARG_THEME_NAME, getString(R.string.math_theme));
            NavHostFragment.findNavController(this)
                    .navigate(R.id.practiceFragment, args);
        });
        FocusUtil.requestFocusWhenReady(binding.cardPractice);

        if (!welcomePlayed) {
            welcomePlayed = true;
            // 欢迎语播预置音频：弱网/无网电视上也能出声（走向上合成首次要 2~5 秒）
            TtsManager.get(requireContext()).speakRaw(R.raw.welcome_math, this);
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
