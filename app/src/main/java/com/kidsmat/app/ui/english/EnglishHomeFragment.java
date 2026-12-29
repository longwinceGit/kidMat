package com.kidsmat.app.ui.english;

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
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.databinding.FragmentEnglishHomeBinding;
import com.kidsmat.app.ui.practice.PracticeFragment;

/**
 * 英语小屋首页：4 个入口。
 * <ul>
 *     <li><b>字母乐园</b>——26 字母点读，字母名与字母音分开（认）；</li>
 *     <li><b>单词小屋</b>——8 主题 80 词，图文对照点读（学）；</li>
 *     <li><b>听音选词</b>——纯听力题，只听不看字（听）；</li>
 *     <li><b>英语闯关</b>——10 关闯关地图，攒星解锁（测）。</li>
 * </ul>
 * 顺序即学习路径：先认字母，再记单词，然后练听辨，最后综合测。
 */
public class EnglishHomeFragment extends Fragment {

    /** 听音选词只出 {@code en_listen} 一种题型。 */
    private static final String FOCUS_LISTEN = "en_listen";

    private FragmentEnglishHomeBinding binding;
    /** 欢迎语只在进入模块时播一次；进子页返回时本 Fragment 实例复用，不重播。 */
    private boolean welcomePlayed = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentEnglishHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.cardLetter.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_english_to_letter));
        binding.cardWord.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_english_to_word));
        binding.cardListen.setOnClickListener(v -> {
            // 复用练习壳：定向到听音题型，孩子一进来就只有听力题
            Bundle args = new Bundle();
            args.putString(PracticeFragment.ARG_SUBJECT, Subject.ENGLISH.key);
            args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_PRACTICE);
            args.putString(PracticeFragment.ARG_FOCUS_TYPE, FOCUS_LISTEN);
            NavHostFragment.findNavController(this)
                    .navigate(R.id.action_english_to_quiz, args);
        });
        binding.cardQuiz.setOnClickListener(v -> NavHostFragment.findNavController(this)
                .navigate(R.id.action_english_to_level));
        FocusUtil.requestFocusWhenReady(binding.cardLetter);

        if (!welcomePlayed) {
            welcomePlayed = true;
            // 英文欢迎语也用预置音频：电视盒子普遍没有英文语音包，
            // 本地 TTS 会把英文读成中式发音，在线合成又要等网络——两头都不合适。
            TtsManager.get(requireContext()).speakRaw(R.raw.welcome_english, this);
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
