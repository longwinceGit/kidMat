package com.kidsmat.app.ui.literacy;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.PageVoice;
import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.databinding.FragmentLitContentBinding;
import com.kidsmat.app.core.ui.LoadGuard;

/**
 * 识字域内容页基类：统一标题/副标题/tab 行/内容区与返回逻辑。
 * 子类在 {@link #buildContent()} 中用 {@link #tab(String, Runnable)} 与
 * {@link #addView(android.view.View)} 构建页面。
 */
abstract class LitContentFragment extends Fragment {

    private FragmentLitContentBinding binding;

    /** 页面标题资源。 */
    protected abstract int titleRes();

    /** 页面副标题资源。 */
    protected abstract int subtitleRes();

    /** 是否显示顶部大标题，默认显示；主题导图页隐藏以免与 tab 重复。 */
    protected boolean showTitle() {
        return true;
    }

    /** 构建内容（onViewCreated 时调用一次）。 */
    protected abstract void buildContent();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLitContentBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.tvLitTitle.setVisibility(showTitle() ? View.VISIBLE : View.GONE);
        binding.tvLitTitle.setText(titleRes());
        binding.tvLitSubtitle.setText(subtitleRes());
        // 子类 buildContent() 会取仓库（解析失败会抛），统一在这里转成错误页
        LoadGuard.run(this, this::buildContent);
    }

    /** 添加一个 tab 按钮，点击时执行 action（action 为 null 时仅作显示）。 */
    protected TextView tab(String text, Runnable action) {
        TextView tv = LitUi.tab(requireContext(), text);
        if (action != null) {
            tv.setOnClickListener(v -> action.run());
        }
        binding.litTabRow.addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return tv;
    }

    /** 清空 tab 行（切换数据集前调用）。 */
    protected void clearTabs() {
        binding.litTabRow.removeAllViews();
    }

    /** 清空内容区（切换 tab 时调用）。 */
    protected void clearContent() {
        binding.litContent.removeAllViews();
    }

    /** 向内容区添加视图。 */
    protected void addView(View view) {
        binding.litContent.addView(view, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    /** 向内容区添加视图并指定布局参数（如行间距）。 */
    protected void addView(View view, LinearLayout.LayoutParams lp) {
        binding.litContent.addView(view, lp);
    }

    /** 添加居中按钮（宽度自适应，不占满整行）。 */
    protected void addButton(android.view.View view) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        binding.litContent.addView(view, lp);
    }

    /** 从内容区移除视图。 */
    protected void removeView(View view) {
        if (view != null && view.getParent() != null) {
            binding.litContent.removeView(view);
        }
    }

    /** 内容区横向排列的一行（可设置 clipChildren=false 保证聚焦缩放不被裁）。 */
    protected LinearLayout row() {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        return row;
    }

    /** 返回入口。 */
    protected void back() {
        NavHostFragment.findNavController(this).popBackStack();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // 字卡弹窗朗读/象形字故事可能还在播，离开统一停掉
        PageVoice.stop(this);
        binding = null;
    }
}
