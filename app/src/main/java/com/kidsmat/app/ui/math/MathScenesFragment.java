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
import com.kidsmat.app.databinding.FragmentMathScenesBinding;
import com.kidsmat.app.ui.practice.PracticeFragment;

/**
 * 生活数学：3 个场景入口，跳转练习页（scene 模式）。
 */
public class MathScenesFragment extends Fragment {

    private FragmentMathScenesBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMathScenesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.sceneMarket.setOnClickListener(v -> openScene("supermarket", R.string.scene_market));
        binding.sceneShare.setOnClickListener(v -> openScene("share", R.string.scene_share));
        binding.sceneBuilding.setOnClickListener(v -> openScene("building", R.string.scene_building));
        FocusUtil.requestFocusWhenReady(binding.sceneMarket);
    }

    private void openScene(String sceneId, int nameRes) {
        TtsManager.get(requireContext())
                .speak(getString(R.string.tts_scene_start, getString(nameRes)),
                        TtsManager.Preset.SENTENCE);
        Bundle args = new Bundle();
        args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_SCENE);
        args.putString(PracticeFragment.ARG_SCENE, sceneId);
        // 不 setPopUpTo：生活数学页留在回退栈里，做题返回回到这里
        NavHostFragment.findNavController(this).navigate(R.id.practiceFragment, args);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // 离开页面立即停播，防止欢迎语/点读在返回后继续响
        PageVoice.stop(this);
        binding = null;
    }
}
