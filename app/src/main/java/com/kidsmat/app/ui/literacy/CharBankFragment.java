package com.kidsmat.app.ui.literacy;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.R;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.model.ProgressData;

import java.util.ArrayList;
import java.util.List;

/**
 * 千字库（P3 改造）：从「学习入口」降级为「字典工具」。
 * <p>
 * 改了三处：
 * <ul>
 *     <li><b>每页 32 字（8 列 × 4 行）</b> —— 原来 40 字（10 列）时字卡只有拇指宽，
 *     5~6 岁孩子点不准；</li>
 *     <li><b>拼音首字母跳转</b> —— 25 页线性翻页找字极慢，A-Z 一屏 26 格，一下跳过去；</li>
 *     <li><b>按掌握度筛选</b> —— 全部 / 已掌握 / 未掌握 / 收藏，回答「我学到哪了」。</li>
 * </ul>
 * 点字统一进 {@link CharDetailFragment}，不再弹窗。
 */
public class CharBankFragment extends LitContentFragment {

    /**
     * 当前筛选。文案绑在枚举上，新增筛选项只改这一处，
     * 不会出现「加了枚举忘了加 label」导致数组越界。
     */
    private enum Filter {
        ALL(R.string.lit_filter_all),
        MASTERED(R.string.lit_filter_mastered),
        UNMASTERED(R.string.lit_filter_unmastered),
        SAVED(R.string.lit_filter_saved),
        INITIAL(0); // 首字母筛选借 indexTab 显示，没有常驻 tab

        final int labelRes;

        Filter(int labelRes) {
            this.labelRes = labelRes;
        }
    }

    /** 常驻筛选 tab 的顺序（INITIAL 不在此列）。 */
    private static final Filter[] FILTER_TABS = {
            Filter.ALL, Filter.MASTERED, Filter.UNMASTERED, Filter.SAVED
    };

    /** 单页行数；列数取设备档位但不超过 8（超过字号就太小）。 */
    private static final int ROWS = 4;
    private static final int MAX_COLS = 8;

    /** 首字母索引布局：每行 13 个 × 2 行 = 26 个字母。 */
    private static final int INDEX_COLS = 13;

    private LitDataRepository repo;
    private Filter filter = Filter.ALL;
    /** 当前筛选后的字表。 */
    private final List<LitDataRepository.BankChar> shown = new ArrayList<>();

    private int currentPage;
    private int totalPages = 1;
    private TextView pageLabel;
    private TextView indexTab;
    /** 首字母筛选时的字母（仅 {@link Filter#INITIAL} 有效）。 */
    private char letterFilter;
    private final List<TextView> filterTabs = new ArrayList<>();
    /** 上次渲染时的数据指纹，用来判断从字卡页回来要不要重算。 */
    private String signature;

    @Override
    protected int titleRes() {
        return R.string.lit_title_bank;
    }

    @Override
    protected int subtitleRes() {
        return R.string.lit_sub_bank;
    }

    @Override
    protected void buildContent() {
        repo = LitDataRepository.get(requireContext());

        // 基类 onViewCreated 每次视图重建都会调这里，filterTabs 是实例字段：
        // 不清空会累积旧视图的 TextView 引用，导致样式错乱甚至越界。
        // tab 定义改为静态常量 FILTER_TABS，不再在运行时往实例字段里 add。
        filterTabs.clear();

        for (Filter f : FILTER_TABS) {
            TextView tv = tab(getString(f.labelRes), () -> applyFilter(f, false));
            filterTabs.add(tv);
        }

        indexTab = tab(getString(R.string.lit_zoom_index), this::showIndex);
        tab("◀", () -> flip(-1));
        pageLabel = tab("", null);
        tab("▶", () -> flip(1));

        applyFilter(Filter.ALL, true);
    }

    private int cols() {
        return Math.min(ScreenConfig.get().charGridColumns(), MAX_COLS);
    }

    private int pageSize() {
        return cols() * ROWS;
    }

    // ------------------------------------------------------------------
    // 筛选与分页
    // ------------------------------------------------------------------

    /**
     * @param focusGrid 渲染后是否把焦点放到第一个字卡。
     *                  点筛选 tab 时不能抢——焦点得留在 tab 上，否则连续筛选要重新找。
     */
    private void applyFilter(Filter f, boolean focusGrid) {
        filter = f;
        shown.clear();
        shown.addAll(filtered(f));
        totalPages = Math.max(1, (shown.size() + pageSize() - 1) / pageSize());
        currentPage = 0;
        styleTabs();
        refresh(focusGrid);
    }

    private List<LitDataRepository.BankChar> filtered(Filter f) {
        List<LitDataRepository.BankChar> all = repo.bank();
        if (f == Filter.ALL) {
            return all;
        }
        ProgressData data = ProgressStore.get(requireContext()).data();
        List<LitDataRepository.BankChar> out = new ArrayList<>();
        for (LitDataRepository.BankChar c : all) {
            ProgressData.CharMastery m = data.charMastery.get(c.zi);
            boolean keep;
            switch (f) {
                case MASTERED:
                    keep = m != null && m.mastered;
                    break;
                case UNMASTERED:
                    keep = m == null || !m.mastered;
                    break;
                case SAVED:
                    keep = data.savedChars.contains(c.zi);
                    break;
                case INITIAL:
                    keep = LitDataRepository.initial(c.pinyin) == letterFilter;
                    break;
                default:
                    keep = true;
            }
            if (keep) {
                out.add(c);
            }
        }
        return out;
    }

    private void styleTabs() {
        for (int i = 0; i < filterTabs.size(); i++) {
            TextView tv = filterTabs.get(i);
            styleTab(tv, FILTER_TABS[i] == filter);
        }
        // 首字母筛选没有独立的常驻 tab，借「首字母」这一项表示当前状态
        if (indexTab != null) {
            styleTab(indexTab, filter == Filter.INITIAL);
        }
    }

    private void styleTab(TextView tv, boolean selected) {
        // 与拼音/单词/报告的 tab 同一套选中视觉（state_selected + 状态色文字），
        // 不再用主按钮冒充选中——主按钮无内边距，切换时高度会跳
        tv.setSelected(selected);
        tv.setBackgroundResource(R.drawable.tv_tab_selector);
        tv.setTextColor(ContextCompat.getColorStateList(requireContext(),
                R.color.tv_tab_text_color));
    }

    private void refresh(boolean focusGrid) {
        String head = filter == Filter.INITIAL
                ? String.valueOf(Character.toUpperCase(letterFilter)) + " · "
                : "";
        pageLabel.setText(head + (totalPages <= 1
                ? getString(R.string.lit_bank_count, shown.size())
                : getString(R.string.lit_bank_total, shown.size(), currentPage + 1, totalPages)));
        showPage(focusGrid);
        signature = signature();
    }

    /** 数据指纹：掌握数 + 收藏数 + 当前筛选。变了才需要重算。 */
    private String signature() {
        ProgressData data = ProgressStore.get(requireContext()).data();
        return filter + (filter == Filter.INITIAL ? String.valueOf(letterFilter) : "")
                + "|" + data.masteredCount() + "|" + data.savedChars.size();
    }

    private void flip(int delta) {
        int next = currentPage + delta;
        if (next < 0 || next >= totalPages) {
            return;
        }
        currentPage = next;
        refresh(true);
    }

    // ------------------------------------------------------------------
    // 内容区
    // ------------------------------------------------------------------

    private void showPage(boolean focusGrid) {
        clearContent();
        if (shown.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.lit_bank_empty);
            empty.setTextAppearance(R.style.TextAppearance_KidsMat_Body);
            empty.setGravity(Gravity.CENTER);
            addView(empty);
            return;
        }
        ProgressData data = ProgressStore.get(requireContext()).data();
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        int from = currentPage * pageSize();
        int to = Math.min(from + pageSize(), shown.size());

        TextView first = null;
        int index = from;
        while (index < to) {
            LinearLayout gridRow = row();
            int filled = 0;
            for (int c = 0; c < cols() && index < to; c++, index++, filled++) {
                TextView btn = charChip(shown.get(index), data);
                if (first == null) {
                    first = btn;
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMarginEnd(gap);
                gridRow.addView(btn, lp);
            }
            // 末行补空位，保持每格宽度一致
            for (int c = filled; c < cols(); c++) {
                android.view.View spacer = new android.view.View(requireContext());
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, 1, 1f);
                sp.setMarginEnd(gap);
                gridRow.addView(spacer, sp);
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = gap;
            addView(gridRow, rowLp);
        }
        if (focusGrid) {
            LitUi.focusWhenReady(first);
        }
    }

    /** 单个字卡：已掌握描绿并加粗、已收藏描金，状态同时有颜色与字形两个通道。 */
    private TextView charChip(LitDataRepository.BankChar entry, ProgressData data) {
        TextView btn = LitUi.compactChar(requireContext(), entry.zi, R.dimen.lit_char_big_text);
        ProgressData.CharMastery m = data.charMastery.get(entry.zi);
        if (m != null && m.mastered) {
            btn.setTextColor(ContextCompat.getColor(requireContext(), R.color.state_success));
            // 只改颜色的话，色弱孩子与读屏用户都拿不到「已掌握」这件事：
            // 加粗是第二条视觉通道，contentDescription 补第三条（语音）通道
            btn.setTypeface(null, android.graphics.Typeface.BOLD);
            btn.setContentDescription(getString(R.string.a11y_char_mastered, entry.zi));
        } else if (data.savedChars.contains(entry.zi)) {
            btn.setTextColor(ContextCompat.getColor(requireContext(), R.color.kid_amber));
            btn.setContentDescription(getString(R.string.a11y_char_saved, entry.zi));
        }
        btn.setOnClickListener(v -> openDetail(entry.zi));
        return btn;
    }

    // ------------------------------------------------------------------
    // 首字母索引
    // ------------------------------------------------------------------

    /** 26 个字母一屏两行，点一个跳到该字母开头的第一页。 */
    private void showIndex() {
        clearContent();

        TextView hint = new TextView(requireContext());
        hint.setText(R.string.lit_bank_index_hint);
        hint.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
        addView(hint);

        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        LinearLayout indexRow = null;
        TextView firstEnabled = null;

        for (char letter = 'a'; letter <= 'z'; letter++) {
            if ((letter - 'a') % INDEX_COLS == 0) {
                indexRow = row();
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                rowLp.topMargin = gap;
                addView(indexRow, rowLp);
            }
            int count = repo.initialCount(letter);
            final char target = letter;
            TextView btn = LitUi.compactChar(requireContext(),
                    String.valueOf(letter).toUpperCase(), R.dimen.lit_char_big_text);
            if (count == 0) {
                btn.setEnabled(false);
                btn.setFocusable(false);
                btn.setAlpha(0.3f);
            } else {
                btn.setOnClickListener(v -> jumpToLetter(target));
                if (firstEnabled == null) {
                    firstEnabled = btn;
                }
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(gap);
            if (indexRow != null) {
                indexRow.addView(btn, lp);
            }
        }
        LitUi.focusWhenReady(firstEnabled);
    }

    /**
     * 按首字母筛选。
     * <p>
     * 不做「跳到该字母第一个字所在页」——千字库按部首序排，同一字母的字散落在几十页里，
     * 跳过去看到的还是一堆不相干的字。直接筛成「W 开头的 43 个字」，翻两页就看完。
     */
    private void jumpToLetter(char letter) {
        if (repo.initialCount(letter) == 0) {
            return;
        }
        letterFilter = letter;
        applyFilter(Filter.INITIAL, true);
    }

    private void openDetail(String zi) {
        Bundle args = new Bundle();
        args.putString(CharDetailFragment.ARG_ZI, zi);
        NavHostFragment.findNavController(this).navigate(R.id.charDetailFragment, args);
    }

    @Override
    public void onResume() {
        super.onResume();
        // 从字卡页收藏/掌握状态会变；没变就不重渲染，免得焦点丢失
        if (repo == null) {
            return;
        }
        if (signature != null && !signature.equals(signature())) {
            applyFilter(filter, true);
        } else if (!LitUi.hasFocus(getView())) {
            // 视图重建过但数据没变：只补焦点，不重排
            refresh(true);
        }
    }
}
