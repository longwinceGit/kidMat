package com.kidsmat.app.ui.parent;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.DialogParentConfirmBinding;
import com.kidsmat.app.databinding.DialogVoiceSettingsBinding;
import com.kidsmat.app.databinding.FragmentParentSettingsBinding;

/**
 * 家长中心·设置：童声试听 / 遥控器指南 / 清空学习数据（需二次确认）。
 */
public class ParentSettingsFragment extends Fragment {

    private FragmentParentSettingsBinding binding;
    private Dialog confirmDialog;
    private Dialog guideDialog;
    private Dialog voiceDialog;
    /** 语速档位临时值（弹窗内切换用，确认后写 ProgressData）。 */
    private int pendingVoiceRate;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentParentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        String[] titles = {
                getString(R.string.parent_settings_voice),
                getString(R.string.parent_settings_guide),
                getString(R.string.parent_settings_clear_records),
                getString(R.string.parent_settings_clear_cards),
                getString(R.string.parent_settings_clear_all)
        };
        String[] descs = {
                getString(R.string.parent_settings_voice_desc),
                getString(R.string.parent_settings_guide_desc),
                "", "", ""
        };
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);
        // 两列网格：前 4 项 2×2，第 5 项独占一行；避免纵向堆叠挤出屏幕
        LinearLayout currentRow = null;
        for (int i = 0; i < titles.length; i++) {
            if (i % 2 == 0) {
                currentRow = new LinearLayout(requireContext());
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                currentRow.setClipChildren(false);
                currentRow.setClipToPadding(false);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                rowLp.bottomMargin = gap;
                binding.settingsRows.addView(currentRow, rowLp);
            }
            final int pos = i;
            LinearLayout card = ParentUi.entryCard(requireContext(), titles[i], descs[i]);
            card.setOnClickListener(v -> {
                switch (pos) {
                    case 0:
                        showVoiceDialog();
                        break;
                    case 1:
                        showGuideDialog();
                        break;
                    case 2:
                        showConfirm(R.string.parent_confirm_clear_records, () -> {
                            ProgressStore.get(requireContext()).data().records.clear();
                            ProgressStore.get(requireContext()).save();
                        });
                        break;
                    case 3:
                        showConfirm(R.string.parent_confirm_clear_cards, () -> {
                            ProgressStore.get(requireContext()).data().savedChars.clear();
                            ProgressStore.get(requireContext()).save();
                        });
                        break;
                    case 4:
                        showConfirm(R.string.parent_confirm_clear_all, this::clearAll);
                        break;
                    default:
                        break;
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 == 0) {
                lp.setMarginEnd(gap / 2);
            } else {
                lp.setMarginStart(gap / 2);
            }
            currentRow.addView(card, lp);
        }
        if (binding.settingsRows.getChildCount() > 0) {
            LinearLayout firstRow = (LinearLayout) binding.settingsRows.getChildAt(0);
            FocusUtil.requestFocusWhenReady(firstRow.getChildAt(0));
        }
    }

    private interface Action {
        void run();
    }

    /** 二次确认弹窗：数据清空不可恢复。 */
    private void showConfirm(int bodyRes, Action action) {
        if (confirmDialog != null && confirmDialog.isShowing()) {
            return;
        }
        DialogParentConfirmBinding dlg = DialogParentConfirmBinding.inflate(getLayoutInflater());
        dlg.tvConfirmBody.setText(bodyRes);
        confirmDialog = new Dialog(requireContext(), R.style.Theme_KidsMat_Dialog_TV);
        confirmDialog.setContentView(dlg.getRoot());
        confirmDialog.setCancelable(true);
        sizeDialog(confirmDialog, 520);
        dlg.btnConfirmNo.setOnClickListener(v -> confirmDialog.dismiss());
        dlg.btnConfirmYes.setOnClickListener(v -> {
            action.run();
            confirmDialog.dismiss();
            Toast.makeText(requireContext(), R.string.parent_cleared, Toast.LENGTH_SHORT).show();
        });
        confirmDialog.show();
        dlg.btnConfirmNo.requestFocus();
    }

    /** 语音设置弹窗：总开关 / 语速 / 试听，三项即时生效并落盘。 */
    private void showVoiceDialog() {
        if (voiceDialog != null && voiceDialog.isShowing()) {
            return;
        }
        DialogVoiceSettingsBinding dlg =
                DialogVoiceSettingsBinding.inflate(getLayoutInflater());
        voiceDialog = new Dialog(requireContext(), R.style.Theme_KidsMat_Dialog_TV);
        voiceDialog.setContentView(dlg.getRoot());
        voiceDialog.setCancelable(true);
        sizeDialog(voiceDialog, 520);

        Runnable refresh = () -> {
            boolean on = TtsManager.get(requireContext()).isVoiceEnabled();
            dlg.btnVoiceToggle.setText(on
                    ? R.string.voice_toggle_on : R.string.voice_toggle_off);
            int rateLabel = pendingVoiceRate == 0 ? R.string.voice_rate_slow
                    : (pendingVoiceRate == 2 ? R.string.voice_rate_fast
                    : R.string.voice_rate_normal);
            dlg.btnVoiceRate.setText(rateLabel);
        };
        pendingVoiceRate = ProgressStore.get(requireContext()).data().voiceRate;

        dlg.btnVoiceToggle.setOnClickListener(v -> {
            com.kidsmat.app.model.ProgressData data =
                    ProgressStore.get(requireContext()).data();
            data.voiceEnabled = !data.voiceEnabled;
            ProgressStore.get(requireContext()).save();
            if (!data.voiceEnabled) {
                PageVoice.stop(this);
            }
            refresh.run();
        });
        dlg.btnVoiceRate.setOnClickListener(v -> {
            pendingVoiceRate = (pendingVoiceRate + 1) % 3;
            ProgressStore.get(requireContext()).data().voiceRate = pendingVoiceRate;
            ProgressStore.get(requireContext()).save();
            refresh.run();
        });
        dlg.btnVoiceSample.setOnClickListener(v -> {
            TtsManager.get(requireContext()).speak(
                    getString(R.string.parent_settings_tts_sample),
                    TtsManager.Preset.SENTENCE);
        });
        dlg.btnVoiceClose.setOnClickListener(v -> voiceDialog.dismiss());

        voiceDialog.setOnDismissListener(d -> voiceDialog = null);
        refresh.run();
        voiceDialog.show();
        dlg.btnVoiceToggle.requestFocus();
    }

    private void showGuideDialog() {
        if (guideDialog != null && guideDialog.isShowing()) {
            return;
        }
        View view = getLayoutInflater().inflate(R.layout.dialog_tv_guide, null);
        ((TextView) view.findViewById(R.id.tv_guide_content)).setText(R.string.tv_guide_content);
        View close = view.findViewById(R.id.btn_guide_close);
        guideDialog = new Dialog(requireContext(), R.style.Theme_KidsMat_Dialog_TV);
        guideDialog.setContentView(view);
        guideDialog.setCancelable(true);
        sizeDialog(guideDialog, 520);
        close.setOnClickListener(v -> guideDialog.dismiss());
        guideDialog.show();
        close.requestFocus();
    }

    private void sizeDialog(Dialog dialog, int widthDp) {
        Window window = dialog.getWindow();
        if (window != null) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.width = ScreenConfig.dp(widthDp);
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(lp);
        }
    }

    private void clearAll() {
        ProgressStore.get(requireContext()).data().levelStars.clear();
        ProgressStore.get(requireContext()).data().typeStats.clear();
        ProgressStore.get(requireContext()).data().difficultyStates.clear();
        ProgressStore.get(requireContext()).data().savedChars.clear();
        ProgressStore.get(requireContext()).data().records.clear();
        ProgressStore.get(requireContext()).save();
        // 难度内存态同步重置（下次进入 App 会按空状态重建）
        com.kidsmat.app.AppGraph.get(requireContext()).difficulty().reset();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        PageVoice.stop(this);
        if (confirmDialog != null && confirmDialog.isShowing()) {
            confirmDialog.dismiss();
        }
        if (guideDialog != null && guideDialog.isShowing()) {
            guideDialog.dismiss();
        }
        if (voiceDialog != null && voiceDialog.isShowing()) {
            voiceDialog.dismiss();
        }
        confirmDialog = null;
        guideDialog = null;
        voiceDialog = null;
        binding = null;
    }
}
