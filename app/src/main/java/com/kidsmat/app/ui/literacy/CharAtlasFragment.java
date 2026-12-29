package com.kidsmat.app.ui.literacy;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.R;
import com.kidsmat.app.data.LitDataRepository;


/**
 * 识字查阅页：同一份数据、三个视图，按 {@link #ARG_VIEW} 决定首页入口看到哪一个。
 * <p>
 * 历史：原先是「主题导图 / 字根花园 / 象形字」三个独立入口，P3 合并成一页三视图
 * （对外叫「字图鉴」）。合并后孩子找不到原来的两个入口，于是又把它们拆回首页的
 * 两张卡——但页面实现不复制一份：同一个 Fragment 带参数进来，只装配对应的视图。
 * <ul>
 *     <li>{@link #VIEW_THEME}：5 个主题 tab（原主题导图），默认；</li>
 *     <li>{@link #VIEW_FAMILY}：字族 / 偏旁 两个 tab（原字根花园）；</li>
 *     <li>{@link #VIEW_ALL}：三视图全开，保留给旧的单一入口与调试。</li>
 * </ul>
 * 象形数据仍不进本页，它在字卡详情页的「字形演变」条里。
 */
public class CharAtlasFragment extends LitContentFragment {

    /** 视图参数：进入本页时只看哪一部分。 */
    public static final String ARG_VIEW = "view";
    /** 只看主题导图（5 主题 tab）。 */
    public static final String VIEW_THEME = "theme";
    /** 只看字根花园（字族 + 偏旁 tab）。 */
    public static final String VIEW_FAMILY = "family";
    /** 三视图全开。 */
    public static final String VIEW_ALL = "all";

    /** 4 个分支标题的强调色，帮助孩子按颜色区分分组。 */
    private static final int[] BRANCH_COLORS = {
            Color.parseColor("#1565C0"), // 蓝
            Color.parseColor("#E65100"), // 橙
            Color.parseColor("#2E7D32"), // 绿
            Color.parseColor("#6A1B9A")  // 紫
    };

    private LitDataRepository repo;
    /** 页面进入时聚焦的字卡（避免焦点落在屏幕外按钮）。 */
    private TextView firstChip;
    /** 当前视图，默认全开。 */
    private String view = VIEW_ALL;

    @Override
    public void onCreate(@androidx.annotation.Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null) {
            view = args.getString(ARG_VIEW, VIEW_ALL);
        }
    }

    @Override
    protected int titleRes() {
        return VIEW_FAMILY.equals(view) ? R.string.lit_family_title : R.string.lit_theme_title;
    }

    @Override
    protected int subtitleRes() {
        if (VIEW_FAMILY.equals(view)) {
            return R.string.lit_family_sub;
        }
        return VIEW_THEME.equals(view) ? R.string.lit_theme_sub : R.string.lit_atlas_sub;
    }

    @Override
    protected void buildContent() {
        repo = LitDataRepository.get(requireContext());

        if (VIEW_FAMILY.equals(view)) {
            tab(getString(R.string.lit_atlas_family_tab), this::showFamilies);
            tab(getString(R.string.lit_atlas_radical_tab), this::showRadicals);
            showFamilies();
            return;
        }

        for (LitDataRepository.Theme t : repo.themes()) {
            tab(t.name, () -> showTheme(t));
        }
        if (!VIEW_THEME.equals(view)) {
            tab(getString(R.string.lit_atlas_family_tab), this::showFamilies);
            tab(getString(R.string.lit_atlas_radical_tab), this::showRadicals);
        }
        showTheme(repo.themes().get(0));
    }

    // ------------------------------------------------------------------
    // 视图一：主题（原主题导图）
    // ------------------------------------------------------------------

    private void showTheme(LitDataRepository.Theme theme) {
        clearContent();
        firstChip = null;

        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        for (int i = 0; i < theme.branches.size(); i += 2) {
            LinearLayout gridRow = row();
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                rowLp.topMargin = gap;
            }
            for (int j = i; j < Math.min(i + 2, theme.branches.size()); j++) {
                LinearLayout card = branchCard(theme.branches.get(j),
                        BRANCH_COLORS[j % BRANCH_COLORS.length]);
                LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (j == i + 1) {
                    cardLp.setMarginStart(gap);
                }
                gridRow.addView(card, cardLp);
            }
            addView(gridRow, rowLp);
        }
        focusFirst();
    }

    /** 单个分组卡片：顶部彩色标题 + 一行均分字卡。 */
    private LinearLayout branchCard(LitDataRepository.Branch branch, int color) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.lit_group_card);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        int pad = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);
        card.setPadding(pad * 2, pad, pad * 2, pad * 2);

        TextView branchTitle = new TextView(requireContext());
        branchTitle.setText(branch.title);
        branchTitle.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
        branchTitle.setTextColor(color);
        branchTitle.setPadding(pad, 0, 0, pad);
        card.addView(branchTitle);

        LinearLayout charsRow = row();
        int margin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        for (LitDataRepository.Word word : branch.words) {
            TextView btn = chip(word.zi, R.dimen.lit_char_text);
            btn.setOnClickListener(v -> openDetail(word.zi));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(margin);
            charsRow.addView(btn, lp);
            if (firstChip == null) {
                firstChip = btn;
            }
        }
        card.addView(charsRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return card;
    }

    // ------------------------------------------------------------------
    // 视图二：字族（原字根花园）
    // ------------------------------------------------------------------

    /**
     * 12 个字族：先选根字，再看这一家子。
     * <p>
     * 没有做成 12 张卡纵向排列——TV 可视高度约 379dp，12 张卡要滚动，
     * 遥控器在长列表里定位很难受。根字横排一行（12 个刚好放得下），选中后再出花瓣。
     * 选中某个根字后重建整页并把焦点留在它身上，方向键可以继续左右挑。
     */
    private void showFamilies() {
        showFamilies(0);
    }

    private void showFamilies(int selected) {
        clearContent();
        firstChip = null;

        TextView hint = new TextView(requireContext());
        hint.setText(R.string.lit_family_pick);
        hint.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
        addView(hint);

        LinearLayout rootRow = row();
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        for (int i = 0; i < repo.families().size(); i++) {
            final int index = i;
            LitDataRepository.Family f = repo.families().get(i);
            TextView btn = chip(f.root, R.dimen.lit_petal_text);
            btn.setOnClickListener(v -> showFamilies(index));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(gap);
            rootRow.addView(btn, lp);
        }
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = gap;
        addView(rootRow, rowLp);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        addView(familyCard(repo.families().get(selected)), cardLp);

        if (rootRow.getChildCount() > 0) {
            LitUi.focusWhenReady(rootRow.getChildAt(
                    Math.min(selected, rootRow.getChildCount() - 1)));
        }
    }

    private LinearLayout familyCard(LitDataRepository.Family family) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.lit_group_card);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        int pad = (int) getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        card.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(requireContext());
        title.setText(family.root + " " + family.pinyin + " · " + family.name);
        title.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
        card.addView(title);

        TextView tip = new TextView(requireContext());
        tip.setText(family.tip);
        tip.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
        card.addView(tip);

        TextView label = new TextView(requireContext());
        label.setText(R.string.lit_family_petals);
        label.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
        int padTop = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);
        label.setPadding(0, padTop, 0, padTop);
        card.addView(label);

        LinearLayout row = row();
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        // 根字也放进来，点击可以看它自己的字卡
        TextView root = chip(family.root, R.dimen.lit_petal_text);
        root.setOnClickListener(v -> openDetail(family.root));
        LinearLayout.LayoutParams rootLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rootLp.setMarginEnd(gap);
        row.addView(root, rootLp);

        for (LitDataRepository.Petal p : family.petals) {
            TextView btn = chip(p.zi, R.dimen.lit_petal_text);
            btn.setOnClickListener(v -> openDetail(p.zi));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMarginEnd(gap);
            row.addView(btn, lp);
        }
        card.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return card;
    }

    // ------------------------------------------------------------------
    // 视图三：偏旁（原字根页里的偏旁小树林）
    // ------------------------------------------------------------------

    private void showRadicals() {
        clearContent();
        firstChip = null;
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        for (LitDataRepository.Radical r : repo.radicals()) {
            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.lit_group_card);
            int pad = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);
            card.setPadding(pad * 2, pad, pad * 2, pad);

            TextView title = new TextView(requireContext());
            title.setText(r.label + " · " + r.note);
            title.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
            title.setTextColor(Color.parseColor(r.color));
            title.setMinWidth((int) getResources().getDimensionPixelSize(R.dimen.spacing_huge) * 5);
            card.addView(title);

            LinearLayout charsRow = row();
            int margin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_sm);
            for (String zi : r.chars) {
                TextView btn = chip(zi, R.dimen.lit_char_text);
                btn.setOnClickListener(v -> openDetail(zi));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMarginEnd(margin);
                charsRow.addView(btn, lp);
                if (firstChip == null) {
                    firstChip = btn;
                }
            }
            card.addView(charsRow, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = gap;
            addView(card, cardLp);
        }
        focusFirst();
    }

    // ------------------------------------------------------------------
    // 公共
    // ------------------------------------------------------------------

    private TextView chip(String zi, int textSizeRes) {
        TextView tv = LitUi.compactChar(requireContext(), zi, textSizeRes);
        tv.setGravity(Gravity.CENTER);
        tv.setMinHeight((int) getResources().getDimensionPixelSize(R.dimen.tv_button_min_height));
        return tv;
    }

    /** 打开字卡详情页：直接按 destination 导航，返回键回到本页。 */
    private void openDetail(String zi) {
        Bundle args = new Bundle();
        args.putString(CharDetailFragment.ARG_ZI, zi);
        NavHostFragment.findNavController(this)
                .navigate(R.id.charDetailFragment, args);
    }

    private void focusFirst() {
        LitUi.focusWhenReady(firstChip);
    }

    @Override
    public void onResume() {
        super.onResume();
        // 从字卡页返回时视图是重建的，焦点可能落空；没有焦点就补一个
        if (!LitUi.hasFocus(getView())) {
            focusFirst();
        }
    }
}
