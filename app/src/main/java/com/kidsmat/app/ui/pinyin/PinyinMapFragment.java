package com.kidsmat.app.ui.pinyin;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.pinyin.PinyinAudioPlayer;
import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.data.PinyinRepository;
import com.kidsmat.app.databinding.FragmentPinyinMapBinding;
import com.kidsmat.app.core.ui.LoadGuard;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.core.ui.Ui;

import java.util.List;

/**
 * 拼音地图：63 个元素的点读台。
 * <p>
 * 按教学分类切成六个 tab（声母 / 单韵母 / 复韵母 / 前鼻韵母 / 后鼻韵母 /
 * 整体认读音节），一次只显示一类，避免纵向堆叠撑爆 TV 一屏。
 * <p>
 * <b>发音一律走点读音频</b>：每个分类有名称提示音，每个字母有声母/韵母真人发音。
 * 不再把字母交给 TTS——中文 TTS 读 {@code b} 会念成英文 /biː/。
 */
public class PinyinMapFragment extends Fragment {

    /**
     * 每行格数：按档位取（电视 8 / 平板 6 / 手机 4），见 ScreenConfig#pinyinColumns。
     * <p>
     * 电视档最大的「声母」23 个按 8 列排是 3 行，一屏放得下；
     * 手机档按 4 列会排到 6 行，靠外层 ScrollView 滚动兜底。
     */

    private FragmentPinyinMapBinding binding;
    private PinyinRepository repo;
    private String currentGroup = PinyinRepository.GROUP_INITIAL;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentPinyinMapBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        // 字典解析失败不再闪退：LoadGuard 转成全局错误页 + 重试
        LoadGuard.run(this, () -> {
            repo = PinyinRepository.get(requireContext());
            buildTabs();
            render(currentGroup);
        });
    }

    // ------------------------------------------------------------------
    // tab
    // ------------------------------------------------------------------

    private void buildTabs() {
        binding.tabRow.removeAllViews();
        addTab(R.string.pinyin_group_initial, PinyinRepository.GROUP_INITIAL);
        addTab(R.string.pinyin_group_simple_final, PinyinRepository.GROUP_SIMPLE_FINAL);
        addTab(R.string.pinyin_group_compound_final, PinyinRepository.GROUP_COMPOUND_FINAL);
        addTab(R.string.pinyin_group_front_nasal, PinyinRepository.GROUP_FRONT_NASAL);
        addTab(R.string.pinyin_group_back_nasal, PinyinRepository.GROUP_BACK_NASAL);
        addTab(R.string.pinyin_group_whole, PinyinRepository.GROUP_WHOLE);
    }

    private void addTab(int labelRes, String group) {
        TextView tab = new TextView(requireContext());
        tab.setText(labelRes);
        Ui.textSize(tab, R.dimen.text_size_title_card);
        tab.setGravity(Gravity.CENTER);
        // 六个 tab 要在一屏放下，左右留白与字号都要比原来的三 tab 紧凑
        tab.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(6));
        tab.setLayoutParams(lp);
        tab.setFocusable(true);
        tab.setClickable(true);
        styleTab(tab, group.equals(currentGroup));
        tab.setOnClickListener(v -> {
            // 点已选中的分类也要发声提示，只是不重复渲染
            if (!group.equals(currentGroup)) {
                currentGroup = group;
                for (int i = 0; i < binding.tabRow.getChildCount(); i++) {
                    View child = binding.tabRow.getChildAt(i);
                    styleTab((TextView) child, child == tab);
                }
                // 切 tab 时焦点留在 tab 上（否则连按两下 tab 得先按上键回到 tab 行）
                render(currentGroup, false);
                tab.requestFocus();
            }
            PinyinAudioPlayer.get(requireContext()).playGroup(group);
        });
        binding.tabRow.addView(tab);
    }

    private void styleTab(TextView tab, boolean selected) {
        // 选中态统一走 tv_tab_selector 的 state_selected（与学习报告的学科 tab 同一套视觉），
        // 不再拿主按钮 btn_kid_primary 冒充：主按钮没有内边距，选中/未选中两种 drawable
        // 的 padding 不一样，tab 高度会在点选瞬间跳一下。文字色交给状态色 selector。
        tab.setSelected(selected);
        tab.setBackgroundResource(R.drawable.tv_tab_selector);
        tab.setTextColor(ContextCompat.getColorStateList(requireContext(),
                R.color.tv_tab_text_color));
    }

    // ------------------------------------------------------------------
    // 网格
    // ------------------------------------------------------------------

    private void render(String group) {
        render(group, true);
    }

    /**
     * @param focusGrid 渲染后是否把焦点放到第一个格子。
     *                  首次进页面必须放；切 tab 时不能放，否则焦点从 tab 被抢走。
     */
    private void render(String group, boolean focusGrid) {
        binding.grid.removeAllViews();
        List<PinyinRepository.Unit> units = repo.unitsOfGroup(group);
        View first = null;
        // 列数按档位来：手机 4 / 平板 6 / 电视 8（见 ScreenConfig#pinyinColumns）
        final int columns = ScreenConfig.get().pinyinColumns();
        for (int i = 0; i < units.size(); i += columns) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            for (int j = i; j < Math.min(i + columns, units.size()); j++) {
                View cell = buildCell(units.get(j));
                if (first == null) {
                    first = cell;
                }
                row.addView(cell);
            }
            // 末行补空位，保证格子宽度与上一行一致
            for (int j = units.size() - i; j < columns; j++) {
                View placeholder = new View(requireContext());
                placeholder.setLayoutParams(cellParams());
                row.addView(placeholder);
            }
            binding.grid.addView(row);
        }
        // TV 没有触摸：进页面（含切换 tab 后）都必须主动给焦点，
        // 否则遥控器方向键和确定键全都没反应，页面等于卡死
        final View target = first;
        if (focusGrid) {
            FocusUtil.requestFocusWhenReady(target);
        }
    }

    private LinearLayout.LayoutParams cellParams() {
        // 格高 62dp + 上下 4dp 间距 = 70dp/行，三行 210dp：
        // 电视档：声母 23 个按 8 列是三行，一屏放得下（手机档靠 ScrollView 滚动）
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, dp(62), 1f);
        lp.setMargins(dp(6), dp(4), dp(6), dp(4));
        return lp;
    }

    private View buildCell(PinyinRepository.Unit u) {
        Context ctx = requireContext();
        LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setLayoutParams(cellParams());
        cell.setBackgroundResource(R.drawable.tv_focus_selector);
        cell.setClickable(true);
        cell.setFocusable(true);
        cell.setPadding(dp(4), dp(2), dp(4), dp(2));

        TextView glyph = new TextView(ctx);
        glyph.setText(u.id);
        Ui.textSize(glyph, R.dimen.text_size_pinyin_glyph);
        // 关掉字体额外留白：格高只有 62dp，多出来的 padding 会把下面的读音挤掉
        glyph.setIncludeFontPadding(false);
        glyph.setTextColor(getResources().getColor(R.color.kid_amber, null));
        glyph.setGravity(Gravity.CENTER);
        cell.addView(glyph);

        TextView call = new TextView(ctx);
        call.setText(u.call);
        Ui.textSize(call, R.dimen.text_size_pron);
        call.setIncludeFontPadding(false);
        call.setTextColor(getResources().getColor(R.color.text_body_secondary, null));
        call.setGravity(Gravity.CENTER);
        cell.addView(call);

        cell.setOnClickListener(v -> onCellClick(u));
        return cell;
    }

    private void onCellClick(PinyinRepository.Unit u) {
        // 播真人点读音频，不再用 TTS 读呼读音汉字
        PinyinAudioPlayer.get(requireContext()).playUnit(u.id);

        StringBuilder sb = new StringBuilder();
        sb.append(u.id).append(" 读作「").append(u.call).append("」");
        if (u.exampleZi != null && !u.exampleZi.isEmpty()) {
            sb.append(" · 例：「").append(u.exampleZi).append("」");
            if (u.exampleSyllable != null && !u.exampleSyllable.isEmpty()) {
                sb.append("（").append(u.exampleSyllable).append("）");
            }
        }
        if (u.tip != null && !u.tip.isEmpty()) {
            sb.append(" · ").append(u.tip);
        }
        binding.tvHint.setText(sb.toString());
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    public void onDestroyView() {
        // 离开页面立刻停掉点读音频，避免返回后还在响。
        // 用 getContext() 判空而不是 requireContext()：销毁阶段 Fragment 可能已 detach，
        // require 版本会抛 IllegalStateException 直接闪退。
        android.content.Context ctx = getContext();
        if (ctx != null) {
            PinyinAudioPlayer.get(ctx).stop();
        }
        super.onDestroyView();
        binding = null;
    }
}
