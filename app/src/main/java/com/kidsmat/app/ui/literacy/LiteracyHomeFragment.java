package com.kidsmat.app.ui.literacy;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.databinding.FragmentLitHomeBinding;

/**
 * 识字花园首页：6 个入口，按先学后测铺成 2 列 × 3 行——
 * 主题导图 / 字根花园 → 象形字 / 千字库 → 闯关地图 / 复习卡。
 * <p>
 * 主题导图、字根花园、象形字是三种「认字的角度」——场景、同根、来历；
 * 千字库按拼音索引；闯关地图放倒数第二张做主线检验，复习卡收尾按掌握度排队。
 * 主题导图与字根花园共用一个查阅页，靠 {@code view} 参数决定装配哪一部分。
 * <p>
 * 顶部原先还有一条「今日任务」条（第几关 + 掌握数 + 待复习 + 继续闯关按钮），
 * 已删除：它的落点和「闯关地图」卡完全一样，同一个入口写两遍没有信息增量，
 * 还要占掉约 64dp。孩子的进度在闯关地图里一眼就能看到，不必在首页再念一遍。
 */
public class LiteracyHomeFragment extends Fragment {

    private FragmentLitHomeBinding binding;
    /** 进子页面前焦点所在的卡，返回时还给它（否则每次都跳回第一张卡）。 */
    private int lastFocusId = View.NO_ID;
    /** 欢迎语只在进入模块时播一次；进子页返回时本 Fragment 实例复用，不重播。 */
    private boolean welcomePlayed = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLitHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.cardQuiz.setOnClickListener(v -> navigate(R.id.action_lit_home_to_level_map));
        binding.cardAtlas.setOnClickListener(v -> navigate(R.id.action_lit_home_to_theme));
        binding.cardFamily.setOnClickListener(v -> navigate(R.id.action_lit_home_to_family));
        binding.cardEvo.setOnClickListener(v -> navigate(R.id.action_lit_home_to_evo));
        binding.cardBank.setOnClickListener(v -> navigate(R.id.action_lit_home_to_bank));
        binding.cardReview.setOnClickListener(v -> navigate(R.id.action_lit_home_to_cards));
        // 首焦点落在第一张卡（主题导图），不再默认指向闯关地图
        LitUi.focusWhenReady(binding.cardAtlas);

        if (!welcomePlayed) {
            welcomePlayed = true;
            // 预置音频：不依赖网络合成，进入即响
            TtsManager.get(requireContext()).speakRaw(R.raw.welcome_lit, this);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // 从子页面返回时视图是复用的，系统不一定把焦点还回来；没焦点遥控器就等于失灵
        if (!LitUi.hasFocus(getView())) {
            View target = lastFocusId == View.NO_ID
                    ? null : getView().findViewById(lastFocusId);
            LitUi.focusWhenReady(target == null ? binding.cardAtlas : target);
        }
    }

    @Override
    public void onPause() {
        View focused = getView() == null ? null : getView().findFocus();
        if (focused != null) {
            lastFocusId = focused.getId();
        }
        PageVoice.stop(this);
        super.onPause();
    }

    private void navigate(int actionId) {
        NavHostFragment.findNavController(this).navigate(actionId);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        PageVoice.stop(this);
        binding = null;
    }
}
