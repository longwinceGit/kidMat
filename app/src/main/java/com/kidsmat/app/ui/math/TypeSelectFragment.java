package com.kidsmat.app.ui.math;

import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.core.engine.DifficultyController;
import com.kidsmat.app.core.engine.QuestionEngine;
import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.AppGraph;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentTypeSelectBinding;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.ui.practice.PracticeFragment;

import java.util.ArrayList;
import java.util.List;

/**
 * 题型选择页：每日练习的专项训练入口（一屏版 · 徽章卡风格）。
 * <p>
 * 🎲随机混合 + 19 个幼小衔接题型卡按网格生成（行优先，电视端自动扩列保持一屏），
 * 与首页入口卡同语言：彩色圆形 emoji 徽章 + 题型名 + 双彩 pill（难度色 / 正确率色）。
 * 难度：L1 绿 / L2 黄 / L3 紫；正确率：≥80% 绿、70~79% 黄、&lt;70% 红 + ⚠。
 * 尾部空位放虚线「敬请期待」幽灵卡补齐，保持网格饱满。
 */
public class TypeSelectFragment extends Fragment {

    /** 薄弱点判定阈值（与学习报告一致）。 */
    private static final double WEAK_THRESHOLD = 0.7;
    /** 徽章底色轮换（马卡龙淡色），与首页入口卡同色系。 */
    private static final int[] BADGE_BGS = {
            R.color.kid_orange_container, R.color.kid_green_container,
            R.color.kid_purple_container, R.color.kid_blue_container,
            R.color.kid_amber_container, R.color.kid_pink_container,
            R.color.kid_teal_container};

    private FragmentTypeSelectBinding binding;
    /**
     * 本次构建出来的可聚焦卡（按网格顺序），以及离开时焦点在第几张。
     * <p>
     * 原来 onResume 重建后一律聚焦第一张，孩子点第 12 个题型做完 5 题回来，
     * 焦点被拽回「随机混合」，还得重新找一遍刚才的角度。现在按序号还回去。
     */
    private final List<View> cardViews = new ArrayList<>();
    private int lastFocusIndex = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentTypeSelectBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        buildGrid();
        restoreFocus();
    }

    private void buildGrid() {
        binding.typeGrid.removeAllViews();
        cardViews.clear();
        QuestionEngine engine = AppGraph.get(requireContext()).engine();
        DifficultyController difficulty = AppGraph.get(requireContext()).difficulty();
        ProgressData data = ProgressStore.get(requireContext()).data();

        // 仅常规数学题型（排除场景题型）
        List<QuestionGenerator> math = new ArrayList<>();
        // 题型页只列数学题型（语言学科各有自己的练习入口）
        for (QuestionGenerator g : engine.allGenerators(com.kidsmat.app.core.engine.Subject.MATH)) {
            if (!g.id().startsWith("scene_")) {
                math.add(g);
            }
        }

        int gap = dp(12);
        int rowGap = dp(8);
        // 卡高 72dp：TV_LARGE（5 列）时 4 行网格恰好一屏
        int cardHeight = dp(72);
        // 列数按设备档位自适应：手机 2 / 平板 3 / 小电视 3 / 大电视 4 / 超大屏 6。
        // 幼小衔接题型增至 19 个后，小电视（3 列）会变成 7 行超出屏幕，
        // 电视端最少保证 4 列（5 行 = 20 格），大电视本来就是 4 列不受影响。
        int columns = ScreenConfig.get().gridColumns();
        int total = math.size() + 1;
        if (total > 16 && ScreenConfig.get().isTv() && columns < 4) {
            columns = 4;
        }

        // 总格数 = 随机混合 + 题型数；行优先排布，尾部幽灵卡补齐
        int rowCount = (total + columns - 1) / columns;

        for (int r = 0; r < rowCount; r++) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            if (r > 0) {
                row.setPadding(0, rowGap, 0, 0);
            }
            binding.typeGrid.addView(row);

            for (int c = 0; c < columns; c++) {
                int idx = r * columns + c;
                View card;
                if (idx == 0) {
                    card = mixedCard(cardHeight);
                } else if (idx < total) {
                    card = typeCard(math.get(idx - 1), data, difficulty,
                            idx - 1, cardHeight);
                } else {
                    card = ghostCard(cardHeight);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, cardHeight, 1f);
                if (c > 0) {
                    lp.setMarginStart(gap);
                }
                row.addView(card, lp);
                // 幽灵卡只是占位装饰，不参与焦点记忆
                if (card.isFocusable()) {
                    cardViews.add(card);
                }
            }
        }
    }

    /** 🎲 随机混合卡：蓝色徽章 + 智能混合 pill。 */
    private LinearLayout mixedCard(int cardHeight) {
        LinearLayout card = cardShell(cardHeight);
        card.setOnClickListener(v -> startPractice(null));

        card.addView(badge("🎲", color(R.color.kid_blue_container)));
        card.addView(textColumn("随机混合",
                new TextView[]{chip(getString(R.string.type_mixed_chip),
                        color(R.color.kid_blue_container), color(R.color.kid_blue), true)}));
        return card;
    }

    /** 题型卡：彩色 emoji 徽章 + 题型名 + 难度/正确率双 pill。 */
    private LinearLayout typeCard(QuestionGenerator g, ProgressData data,
                                  DifficultyController difficulty, int index, int cardHeight) {
        double acc = data.accuracyOf(g.id());
        int level = difficulty.levelFor(g.id());
        boolean weak = acc >= 0 && acc < WEAK_THRESHOLD;

        // 难度 pill：L1 绿 / L2 黄 / L3 紫
        int levelFg = level >= 3 ? R.color.kid_purple
                : level == 2 ? R.color.kid_amber : R.color.kid_green;
        int levelBg = level >= 3 ? R.color.kid_purple_container
                : level == 2 ? R.color.kid_amber_container : R.color.kid_green_container;

        // 正确率 pill：未练灰 / <70% 红+⚠ / 70~79% 黄 / ≥80% 绿
        String accText;
        int accFg;
        int accBg;
        if (acc < 0) {
            accText = getString(R.string.type_not_tried);
            accFg = color(R.color.text_body_secondary);
            accBg = 0xFFF1F4F8;
        } else if (weak) {
            accText = getString(R.string.type_acc, Math.round(acc * 100))
                    + getString(R.string.type_weak_mark);
            accFg = color(R.color.error);
            accBg = color(R.color.error_container);
        } else if (acc < 0.8) {
            accText = getString(R.string.type_acc, Math.round(acc * 100));
            accFg = color(R.color.kid_amber);
            accBg = color(R.color.kid_amber_container);
        } else {
            accText = getString(R.string.type_acc, Math.round(acc * 100));
            accFg = color(R.color.kid_green);
            accBg = color(R.color.kid_green_container);
        }

        LinearLayout card = cardShell(cardHeight);
        card.setOnClickListener(v -> startPractice(g.id()));

        card.addView(badge(emojiOf(g.displayName()), color(BADGE_BGS[index % BADGE_BGS.length])));
        card.addView(textColumn(g.displayName(), new TextView[]{
                chip("L" + level, color(levelBg), color(levelFg), true),
                chip(accText, accBg, accFg, weak)}));
        return card;
    }

    /** 卡片公共底座：白底焦点描边 + 聚焦缩放 + 固定高度（同行等高）。 */
    private LinearLayout cardShell(int cardHeight) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.tv_focus_selector);
        card.setPadding(dp(14), dp(8), dp(14), dp(8));
        card.setClickable(true);
        card.setFocusable(true);
        // 不用 tv_focus_scale 缩放动画：硬件加速下 scale 溢出不受 clip 裁剪，
        // 滚动时会浮出 ScrollView 遮挡标题；聚焦反馈交给 tv_focus_selector 高亮描边。
        card.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, cardHeight));
        return card;
    }

    /** 彩色圆形 emoji 徽章。 */
    private View badge(String emoji, int bgColor) {
        FrameLayout f = new FrameLayout(requireContext());
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(bgColor);
        f.setBackground(bg);
        TextView tv = new TextView(requireContext());
        tv.setText(emoji);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimensionPixelSize(R.dimen.text_size_title_card));
        tv.setGravity(Gravity.CENTER);
        f.addView(tv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(52));
        lp.setMarginEnd(dp(12));
        f.setLayoutParams(lp);
        return f;
    }

    /** 徽章右侧文本列：题型名 + pill 行。 */
    private View textColumn(String name, TextView[] chips) {
        LinearLayout col = new LinearLayout(requireContext());
        col.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(requireContext());
        title.setText(name);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimensionPixelSize(R.dimen.text_size_body_sm));
        title.setMaxLines(1);
        title.setTextColor(color(R.color.text_title));
        title.setTypeface(null, Typeface.BOLD);
        col.addView(title);

        LinearLayout chipRow = new LinearLayout(requireContext());
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(6);
        chipRow.setLayoutParams(rowLp);
        for (int i = 0; i < chips.length; i++) {
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                clp.setMarginStart(dp(6));
            }
            chipRow.addView(chips[i], clp);
        }
        col.addView(chipRow);
        return col;
    }

    /** 彩色圆角 pill 徽标。 */
    private TextView chip(String text, int bgColor, int fgColor, boolean bold) {
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimensionPixelSize(R.dimen.text_size_tag));
        tv.setMaxLines(1);
        tv.setGravity(Gravity.CENTER);
        tv.setTextColor(fgColor);
        if (bold) {
            tv.setTypeface(null, Typeface.BOLD);
        }
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(99));
        tv.setBackground(bg);
        tv.setPadding(dp(10), dp(4), dp(10), dp(4));
        return tv;
    }

    /** 网格尾部空位：虚线幽灵卡（装饰性，不可交互）。 */
    private View ghostCard(int cardHeight) {
        TextView tv = new TextView(requireContext());
        tv.setText(R.string.type_coming_soon);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimensionPixelSize(R.dimen.text_size_caption));
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        tv.setTextColor(color(R.color.text_caption));
        tv.setBackgroundResource(R.drawable.bg_ghost_card);
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, cardHeight));
        return tv;
    }

    /** 按题型名匹配徽章 emoji。 */
    private static String emojiOf(String name) {
        if (name.contains("加法")) {
            return "➕";
        }
        if (name.contains("减法")) {
            return "➖";
        }
        if (name.contains("比大小")) {
            return "🔍";
        }
        if (name.contains("比多少")) {
            return "⚖️";
        }
        if (name.contains("数一数")) {
            return "🔢";
        }
        if (name.contains("第几个")) {
            return "🏅";
        }
        if (name.contains("相邻数")) {
            return "🔗";
        }
        if (name.contains("图形")) {
            return "🔷";
        }
        if (name.contains("找规律")) {
            return "🔁";
        }
        if (name.contains("混合")) {
            return "🌀";
        }
        if (name.contains("填空")) {
            return "✏️";
        }
        if (name.contains("看图列式")) {
            return "🖼️";
        }
        if (name.contains("应用题")) {
            return "📖";
        }
        if (name.contains("排序")) {
            return "🚦";
        }
        if (name.contains("组成")) {
            return "🧱";
        }
        if (name.contains("分类")) {
            return "🧺";
        }
        if (name.contains("时间")) {
            return "⏰";
        }
        return "⭐";
    }

    /**
     * 还焦点：优先上次离开时那张卡，越界或已不可聚焦时退回第一张。
     * <p>
     * 网格按「行优先」稳定重建，同一题型每次落在同一序号，所以记住序号就够，
     * 不必给动态生成的卡分配 id。
     */
    private void restoreFocus() {
        View target = null;
        if (lastFocusIndex >= 0 && lastFocusIndex < cardViews.size()) {
            target = cardViews.get(lastFocusIndex);
        }
        if (target == null && !cardViews.isEmpty()) {
            target = cardViews.get(0);
        }
        FocusUtil.requestFocusWhenReady(target);
    }

    /** 记下当前焦点在第几张卡，供下次 onResume 还原。 */
    private void captureFocus() {
        if (binding == null) {
            return;
        }
        View focused = binding.getRoot().findFocus();
        if (focused == null) {
            return;
        }
        int index = cardViews.indexOf(focused);
        if (index >= 0) {
            lastFocusIndex = index;
        }
    }

    private int color(int res) {
        return ContextCompat.getColor(requireContext(), res);
    }

    private int dp(float v) {
        return ScreenConfig.dp(v);
    }

    private void startPractice(@Nullable String focusType) {
        Bundle args = new Bundle();
        args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_PRACTICE);
        if (focusType != null) {
            args.putString(PracticeFragment.ARG_FOCUS_TYPE, focusType);
        }
        // 不 setPopUpTo：题型选择页要留在回退栈里，做题返回回到这里（onResume 刷新正确率）
        NavHostFragment.findNavController(this)
                .navigate(R.id.practiceFragment, args);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            buildGrid();  // 练习回来刷新正确率
            restoreFocus(); // 还回原来那张题型卡，不把孩子拽回第一张
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        captureFocus();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
