package com.kidsmat.app.ui.literacy;

import android.app.Dialog;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.DialogLitWordBinding;

/**
 * 识字域 UI 工具：动态聚焦按钮、汉字详情弹窗、字卡收藏。
 * <p>
 * 所有汉字朗读统一走 {@link TtsManager}（度丫丫童声），收藏写入
 * {@link com.kidsmat.app.model.ProgressData#savedChars}。
 */
final class LitUi {

    private LitUi() {
    }

    /** 创建一个 TV 可聚焦的卡片按钮（文字 + 缩放动画 + 高亮描边）。字号传 dimens 令牌。 */
    static TextView button(Context context, String text, int textSizeRes, int minWidthDp) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimensionPixelSize(textSizeRes));
        tv.setGravity(Gravity.CENTER);
        tv.setBackgroundResource(R.drawable.tv_focus_selector);
        tv.setFocusable(true);
        tv.setClickable(true);
        int pad = (int) context.getResources().getDimensionPixelSize(R.dimen.spacing_md);
        tv.setPadding(pad * 2, pad, pad * 2, pad);
        // 最小高度随屏幕档位动态（手机 48dp / 大屏 64dp），避免汉字底部被裁剪
        tv.setMinHeight((int) context.getResources().getDimensionPixelSize(
                R.dimen.tv_button_min_height));
        if (minWidthDp > 0) {
            tv.setMinWidth(ScreenConfig.dp(minWidthDp));
        }
        tv.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(
                context, R.animator.tv_focus_scale));
        return tv;
    }

    /** 创建 tab 按钮（普通焦点态）。 */
    static TextView tab(Context context, String text) {
        return button(context, text, R.dimen.lit_tab_text, 0);
    }

    /**
     * 紧凑字卡按钮：主题导图分支字卡专用，缩小字号与内边距，
     * 让 4 个分支 + 寻宝区尽量在一屏内可见（TV 上原 button 单字 172px 过高）。
     */
    static TextView compactChar(Context context, String zi) {
        return compactChar(context, zi, R.dimen.lit_char_text);
    }

    /** 紧凑字卡按钮（可指定字号令牌），千字库/我的字卡用更大的字。 */
    static TextView compactChar(Context context, String zi, int textSizeRes) {
        TextView tv = new TextView(context);
        tv.setText(zi);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimensionPixelSize(textSizeRes));
        tv.setGravity(Gravity.CENTER);
        tv.setBackgroundResource(R.drawable.tv_focus_selector);
        tv.setFocusable(true);
        tv.setClickable(true);
        int padH = (int) context.getResources().getDimensionPixelSize(R.dimen.spacing_md);
        int padV = (int) context.getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        tv.setPadding(padH, padV, padH, padV);
        tv.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(
                context, R.animator.tv_focus_scale));
        return tv;
    }

    /** 弹窗显示汉字详情，支持朗读与收藏。 */
    static void showWordDialog(Fragment fragment, LitDataRepository.Word word) {
        Context context = fragment.requireContext();
        Dialog dialog = new Dialog(context, R.style.Theme_KidsMat_Dialog_TV);
        DialogLitWordBinding binding = DialogLitWordBinding.inflate(fragment.getLayoutInflater());
        dialog.setContentView(binding.getRoot());
        if (dialog.getWindow() != null) {
            int width = ScreenConfig.dp(320);
            dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            dialog.getWindow().setDimAmount(0.5f);
        }
        binding.tvWordZi.setText(word.zi);
        binding.tvWordPinyin.setText(word.pinyin);
        binding.tvWordWord.setText(word.word);
        binding.tvWordSentence.setText(word.sentence);

        binding.btnWordSpeak.setOnClickListener(v ->
                TtsManager.get(context).speak(word.speech(), TtsManager.Preset.CHAR));
        refreshSaveButton(context, binding.btnWordSave, word.zi, false);
        binding.btnWordSave.setOnClickListener(v -> {
            boolean removed = toggleSaved(context, word.zi);
            refreshSaveButton(context, binding.btnWordSave, word.zi, true);
            Toast.makeText(context, removed ? R.string.lit_removed_toast : R.string.lit_saved_toast,
                    Toast.LENGTH_SHORT).show();
            if (!removed) {
                TtsManager.get(context).speak(word.zi, TtsManager.Preset.CHAR);
            }
        });
        dialog.show();
        binding.btnWordSpeak.requestFocus();
    }

    /**
     * 刷新收藏按钮的文字与无障碍播报。
     * <p>
     * {@code announce} 只在「用户刚按下按钮」时为 true：按钮文字变了但焦点没动，
     * 读屏不会主动重念，得主动播报一次；打开页面时的初始刷新不能播，
     * 否则一进字卡就听到一句莫名其妙的「已加入收藏」。
     */
    private static void refreshSaveButton(Context context, TextView button, String zi,
                                          boolean announce) {
        boolean saved = ProgressStore.get(context).data().savedChars.contains(zi);
        button.setText(saved ? R.string.lit_btn_saved : R.string.lit_btn_save);
        if (announce) {
            button.announceForAccessibility(context.getString(
                    saved ? R.string.lit_saved_toast : R.string.lit_removed_toast));
        }
    }

    /** 切换字卡收藏，返回 true 表示移除，false 表示新增。 */
    static boolean toggleSaved(Context context, String zi) {
        com.kidsmat.app.model.ProgressData data = ProgressStore.get(context).data();
        boolean removed = data.savedChars.remove(zi);
        if (!removed) {
            data.savedChars.add(zi);
        }
        ProgressStore.get(context).save();
        return removed;
    }

    /** 朗读单字（千字库/字根/字卡共用）。 */
    static void speakZi(Context context, String zi) {
        String speech = zi;
        LitDataRepository.BankChar entry = LitDataRepository.get(context).bankChar(zi);
        if (entry != null) {
            speech = entry.zi + "，" + entry.pinyin;
        }
        TtsManager.get(context).speak(speech, TtsManager.Preset.CHAR);
    }

    /**
     * 等控件真正挂到窗口后再抢焦点。
     * <p>
     * TV 无触摸，页面没有焦点等于卡死。直接 {@code post(requestFocus)} 在
     * 「从返回栈恢复页面」时经常落空——那一刻视图树还没挂上窗口，请求被丢弃。
     * 挂载回调里请求一次最稳。
     */
    static void focusWhenReady(android.view.View target) {
        com.kidsmat.app.core.ui.FocusUtil.requestFocusWhenReady(target);
    }

    /** 当前页面内是否已有焦点控件。 */
    static boolean hasFocus(android.view.View root) {
        return com.kidsmat.app.core.ui.FocusUtil.hasFocus(root);
    }
}
