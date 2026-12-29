package com.kidsmat.app.ui.pinyin;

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
import com.kidsmat.app.databinding.FragmentPinyinHomeBinding;

/**
 * 拼音城堡首页：4 个入口。
 * <ul>
 *     <li><b>拼音地图</b>——63 个元素的点读台（认）；</li>
 *     <li><b>拼读工厂</b>——两拼三拼的合成演示（拼）；</li>
 *     <li><b>声调舞台</b>——四声对照与标调口诀（调）；</li>
 *     <li><b>拼音闯关</b>——10 关闯关地图，攒星解锁（练）。</li>
 * </ul>
 * 顺序即学习路径：先认、再拼、后辨调、最后测。
 */
public class PinyinHomeFragment extends Fragment {

    private FragmentPinyinHomeBinding binding;
    /** 欢迎语只在进入模块时播一次；进子页返回时本 Fragment 实例复用，不重播。 */
    private boolean welcomePlayed = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPinyinHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.cardMap.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_pinyin_to_map));
        binding.cardBlend.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_pinyin_to_blend));
        binding.cardTone.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_pinyin_to_tone));
        binding.cardQuiz.setOnClickListener(v -> NavHostFragment.findNavController(this)
                .navigate(R.id.action_pinyin_to_level));
        FocusUtil.requestFocusWhenReady(binding.cardMap);

        if (!welcomePlayed) {
            welcomePlayed = true;
            // 预置音频：不依赖网络合成，进入即响
            TtsManager.get(requireContext()).speakRaw(R.raw.welcome_pinyin, this);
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
