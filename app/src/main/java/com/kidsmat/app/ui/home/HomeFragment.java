package com.kidsmat.app.ui.home;

import android.app.Dialog;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.databinding.DialogParentConfirmBinding;
import com.kidsmat.app.databinding.FragmentHomeBinding;

/**
 * 首页：2×2 四学科入口（数学 / 识字 / 拼音 / 英语）+ 右上角家长胶囊 + 遥控器指南。
 * <p>
 * TV 焦点策略：进入页面自动聚焦首卡；确定键兜底由 Activity 统一处理；
 * 返回键在此页面两秒内按两次才退出，防孩子手滑把应用关掉。
 * <p>
 * 家长中心不占网格：四学科已经占满 2×2，且幼儿误入家长页会改设置、清数据。
 * 右上角小胶囊两种进入方式——长按（家长快捷路径，幼儿不会做这个动作）、
 * 单击（弹确认框，读屏与鼠标用户唯一的可达路径）。
 */
public class HomeFragment extends Fragment {

    private FragmentHomeBinding binding;
    private Dialog guideDialog;
    private Dialog parentDialog;
    /** 进子页面前焦点所在的卡，返回时还给它。 */
    private int lastFocusId = View.NO_ID;
    /**
     * 欢迎语只在这次进入应用时播一次。
     * <p>
     * 从子页面返回首页时 NavController 会重建首页的 view，{@code onViewCreated}
     * 会再来一次；但 Fragment 实例仍在回退栈里，这个标记能区分「刚进应用」和「返回首页」。
     * 不用 SharedPreferences：那样第二次冷启动也不播了，不符合「进入时播报」。
     */
    private boolean welcomePlayed;
    /** 上一次按返回键的时间（elapsedRealtime）；两次间隔超过阈值就重新计时。 */
    private long lastBackAt;
    /** 双击返回的间隔窗口。 */
    private static final long BACK_INTERVAL_MS = 2000;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        binding.cardMath.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_home_to_math));
        binding.cardLiteracy.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_home_to_literacy));
        binding.cardPinyin.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_home_to_pinyin));
        binding.cardEnglish.setOnClickListener(v ->
                NavHostFragment.findNavController(this).navigate(R.id.action_home_to_english));
        binding.btnGuide.setOnClickListener(v -> showGuideDialog());

        // 家长中心：单击弹确认、长按直进。
        // 原来单击只弹 Toast「按住不放就能进」，读屏用户与鼠标用户等于永远进不去；
        // 现在单击打开一个含「进入 / 返回」两个可聚焦按钮的确认框，任何输入方式都能到达，
        // 长按保留为家长的快捷路径。
        binding.btnParent.setOnClickListener(v -> showParentGate());
        binding.btnParent.setOnLongClickListener(v -> {
            openParent();
            return true;
        });

        // 指南按钮在两张下排卡之间，按「上」要回到「刚才是从哪张卡下去的」。
        // 原来 XML 里写死 nextFocusUp=card_pinyin，从英语卡按下来再按上，
        // 焦点会横跳到左边的拼音卡，孩子的定位感就断了。
        trackGuideReturn(binding.cardMath);
        trackGuideReturn(binding.cardLiteracy);
        trackGuideReturn(binding.cardPinyin);
        trackGuideReturn(binding.cardEnglish);

        // 首页按返回不再「一下就退出」：孩子手滑碰到返回键，整个应用直接没了，
        // 下次打开还得从头找。改成两秒内再按一次才退，第一次给一句提示。
        requireActivity().getOnBackPressedDispatcher().addCallback(
                getViewLifecycleOwner(), new OnBackPressedCallback(true) {
                    @Override
                    public void handleOnBackPressed() {
                        long now = SystemClock.elapsedRealtime();
                        if (now - lastBackAt <= BACK_INTERVAL_MS) {
                            // 第二次：交还给默认链路（NavController 在起始页会让 Activity 结束）
                            setEnabled(false);
                            requireActivity().getOnBackPressedDispatcher().onBackPressed();
                            return;
                        }
                        lastBackAt = now;
                        Toast.makeText(requireContext(),
                                R.string.home_back_confirm, Toast.LENGTH_SHORT).show();
                    }
                });

        // 页面加载后主动聚焦，避免刚进入时遥控器无焦点
        FocusUtil.requestFocusWhenReady(binding.cardMath);

        // 语音欢迎语（百度 TTS，失败自动降级本地 TTS）：只在进入应用时播，
        // 从数学乐园/识字花园等模块返回首页时 view 会重建，但不需要再念一遍
        // 语音欢迎语：播 res/raw 里预置的音频，不依赖网络合成。
        // 电视盒子第一次联网合成要 2~5 秒，加上转场动画期间页面切换，
        // 「进入时播报」几乎必然被掐掉；预置音频点开就响。
        if (!welcomePlayed) {
            welcomePlayed = true;
            TtsManager.get(requireContext()).speakRaw(R.raw.welcome_home, this);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        // 从子页面返回时 view 被复用，系统不一定把焦点还回来
        if (!FocusUtil.hasFocus(getView())) {
            View target = lastFocusId == View.NO_ID
                    ? null : getView().findViewById(lastFocusId);
            FocusUtil.requestFocusWhenReady(target == null ? binding.cardMath : target);
        }
    }

    @Override
    public void onPause() {
        View focused = getView() == null ? null : getView().findFocus();
        if (focused != null) {
            lastFocusId = focused.getId();
        }
        // 进入子模块立即停掉首页欢迎语，避免两层欢迎语叠播
        PageVoice.stop(this);
        super.onPause();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        PageVoice.stop(this);
        binding = null;
        if (guideDialog != null && guideDialog.isShowing()) {
            guideDialog.dismiss();
        }
        if (parentDialog != null && parentDialog.isShowing()) {
            parentDialog.dismiss();
        }
        parentDialog = null;
    }

    /**
     * 记住「从哪张卡按下来的」，让指南按钮的 nextFocusUp 跟着它走。
     * <p>
     * 只在获得焦点时更新：四张卡都指向同一个按钮，但按钮按「上」只能回一处，
     * 所以每次有卡拿到焦点就把它记成回程目标。按钮自己的 XML 默认值仍然保留，
     * 覆盖首帧「还没人拿过焦点」的那一瞬间。
     */
    private void trackGuideReturn(View card) {
        card.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && binding != null) {
                binding.btnGuide.setNextFocusUpId(v.getId());
            }
        });
    }

    /**
     * 家长门禁确认框：给孩子一道「你不是家长」的台阶，给读屏/鼠标用户一条能走的路。
     * <p>
     * 默认焦点放在「返回」上——误按确定也只是关掉弹窗，不会把幼儿送进家长页；
     * 家长嫌麻烦可以直接在首页长按胶囊，一步到位。
     */
    private void showParentGate() {
        if (parentDialog != null && parentDialog.isShowing()) {
            return;
        }
        DialogParentConfirmBinding dlg = DialogParentConfirmBinding.inflate(getLayoutInflater());
        dlg.tvConfirmTitle.setText(R.string.home_parent_gate_title);
        dlg.tvConfirmBody.setText(R.string.home_parent_gate_body);
        dlg.btnConfirmYes.setText(R.string.home_parent_gate_yes);
        dlg.btnConfirmNo.setText(R.string.home_parent_gate_no);

        parentDialog = new Dialog(requireContext(), R.style.Theme_KidsMat_Dialog_TV);
        parentDialog.setContentView(dlg.getRoot());
        parentDialog.setCancelable(true);

        Window window = parentDialog.getWindow();
        if (window != null) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = ScreenConfig.dp(520);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(lp);
        }

        dlg.btnConfirmNo.setOnClickListener(v -> parentDialog.dismiss());
        dlg.btnConfirmYes.setOnClickListener(v -> {
            parentDialog.dismiss();
            openParent();
        });

        parentDialog.show();
        // 用 FocusUtil 多时机重试：show() 之后立刻 requestFocus 会被窗口的首帧
        // 焦点分配覆盖掉，默认落到「进入」上——那正是我们想避免的误触方向
        FocusUtil.requestFocusWhenReady(dlg.btnConfirmNo);
    }

    private void openParent() {
        NavHostFragment.findNavController(this).navigate(R.id.action_home_to_parent);
    }

    /** 遥控器操作指南弹窗，关闭按钮同样可聚焦。 */
    private void showGuideDialog() {
        if (guideDialog != null && guideDialog.isShowing()) {
            return;
        }

        View dialogView = getLayoutInflater().inflate(R.layout.dialog_tv_guide, null);
        TextView content = dialogView.findViewById(R.id.tv_guide_content);
        content.setText(R.string.tv_guide_content);
        View close = dialogView.findViewById(R.id.btn_guide_close);
        close.setOnClickListener(v -> guideDialog.dismiss());

        guideDialog = new Dialog(requireContext(), R.style.Theme_KidsMat_Dialog_TV);
        guideDialog.setContentView(dialogView);
        guideDialog.setCancelable(true);

        Window window = guideDialog.getWindow();
        if (window != null) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(lp);
        }

        guideDialog.show();
        close.requestFocus();
    }
}
