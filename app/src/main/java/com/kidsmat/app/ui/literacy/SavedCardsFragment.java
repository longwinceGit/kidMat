package com.kidsmat.app.ui.literacy;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.R;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.model.ProgressData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 复习卡（P3：由「我的字卡」改造）。
 * <p>
 * 原来的收藏夹是死的——只有列表和「随机抽一张」，不构成复习。现在按三档排队：
 * <ol>
 *     <li><b>今天该复习</b> —— {@link ProgressData.CharMastery#dueDay} 到期的字，
 *     间隔 1/2/4/7/15 天递增，掌握后 30 天；</li>
 *     <li><b>常错的字</b> —— 累计答错次数 Top 10，错得越多越靠前；</li>
 *     <li><b>收藏的字</b> —— 手动收藏，保留给孩子自己挑的自由。</li>
 * </ol>
 * 点任意字进字卡详情页（听读音、看组词、跳同族/形近）。收藏功能未丢：清空、随机抽都在。
 */
public class SavedCardsFragment extends LitContentFragment {

    /** 每行字卡数（与千字库一致，8 列）。 */
    private static final int COLS = 8;
    /** 常错字最多列 10 个。 */
    private static final int MAX_WRONG = 10;
    /** 到期复习最多列 12 个，再多一屏放不下。 */
    private static final int MAX_DUE = 12;

    @Override
    protected int titleRes() {
        return R.string.lit_review_title;
    }

    @Override
    protected int subtitleRes() {
        return R.string.lit_review_sub;
    }

    @Override
    protected void buildContent() {
        build();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (isAdded() && getView() != null) {
            clearContent();
            clearTabs();
            build();
        }
    }

    private void build() {
        ProgressData data = ProgressStore.get(requireContext()).data();
        List<String> due = dueChars(data);
        List<String> wrong = wrongChars(data);
        List<String> saved = new ArrayList<>(data.savedChars);

        if (due.isEmpty() && wrong.isEmpty() && saved.isEmpty()) {
            TextView empty = new TextView(requireContext());
            empty.setText(R.string.lit_review_empty);
            empty.setTextAppearance(R.style.TextAppearance_KidsMat_Body);
            empty.setGravity(Gravity.CENTER);
            addView(empty);
            addActions();
        } else {
            // 按钮放在最上面：进这一页的第一件事是「开始复习」，
            // 放在底部时焦点会把列表滚上去，反而把「今天该复习（N）」挤出屏幕
            addActions();
            section(getString(R.string.lit_review_due, due.size()), due, false);
            section(getString(R.string.lit_review_wrong, wrong.size()), wrong, false);
            section(getString(R.string.lit_review_saved, saved.size()), saved, false);
        }
    }

    /** 今天到期的字，按到期日升序（拖得越久越靠前）。 */
    private List<String> dueChars(ProgressData data) {
        long today = ProgressData.dayIndex(System.currentTimeMillis());
        List<String> out = new ArrayList<>();
        for (java.util.Map.Entry<String, ProgressData.CharMastery> e : data.charMastery.entrySet()) {
            if (e.getValue().dueDay <= today) {
                out.add(e.getKey());
            }
        }
        Collections.sort(out, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                long da = data.charMastery.get(a).dueDay;
                long db = data.charMastery.get(b).dueDay;
                return Long.compare(da, db);
            }
        });
        return out.size() > MAX_DUE ? new ArrayList<>(out.subList(0, MAX_DUE)) : out;
    }

    /** 常错字：答错次数降序，同次数按出现次数降序。 */
    private List<String> wrongChars(ProgressData data) {
        List<String> out = new ArrayList<>();
        for (java.util.Map.Entry<String, ProgressData.CharMastery> e : data.charMastery.entrySet()) {
            if (e.getValue().wrong > 0) {
                out.add(e.getKey());
            }
        }
        Collections.sort(out, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                ProgressData.CharMastery ma = data.charMastery.get(a);
                ProgressData.CharMastery mb = data.charMastery.get(b);
                if (ma.wrong != mb.wrong) {
                    return mb.wrong - ma.wrong;
                }
                return mb.seen - ma.seen;
            }
        });
        return out.size() > MAX_WRONG ? new ArrayList<>(out.subList(0, MAX_WRONG)) : out;
    }

    /** 一个分区：标题 + 字卡网格。没有字就整块不显示。 */
    private void section(String title, List<String> chars, boolean focusFirst) {
        if (chars.isEmpty()) {
            return;
        }
        TextView label = new TextView(requireContext());
        label.setText(title);
        label.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);
        addView(label, lp);

        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        for (int i = 0; i < chars.size(); i += COLS) {
            LinearLayout gridRow = row();
            int filled = 0;
            for (int c = 0; c < COLS && i + c < chars.size(); c++, filled++) {
                final String zi = chars.get(i + c);
                TextView btn = LitUi.compactChar(requireContext(), zi, R.dimen.lit_char_big_text);
                btn.setOnClickListener(v -> openDetail(zi));
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                cellLp.setMarginEnd(gap);
                gridRow.addView(btn, cellLp);
                if (focusFirst && i == 0 && c == 0) {
                    LitUi.focusWhenReady(btn);
                }
            }
            // 末行补空位：否则 1 个字会被权重拉成整行宽
            for (int c = filled; c < COLS; c++) {
                android.view.View spacer = new android.view.View(requireContext());
                LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                        0, 1, 1f);
                sp.setMarginEnd(gap);
                gridRow.addView(spacer, sp);
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.bottomMargin = gap;
            addView(gridRow, rowLp);
        }
    }

    private void addActions() {
        LinearLayout actions = row();
        actions.setGravity(Gravity.CENTER_HORIZONTAL);
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_xl);

        // 「开始复习」是复习卡真正的主按钮：把到期的字变成 8 道题，
        // 而不是让孩子自己决定「今天复习哪几个」。没有它，这一页仍然只是列表
        TextView review = LitUi.button(requireContext(),
                getString(R.string.lit_review_start), R.dimen.lit_action_text, 0);
        review.setOnClickListener(v -> startReview());
        actions.addView(review);

        TextView random = LitUi.button(requireContext(),
                getString(R.string.lit_cards_random), R.dimen.lit_action_text, 0);
        LinearLayout.LayoutParams randomLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        randomLp.setMarginStart(gap);
        actions.addView(random, randomLp);
        random.setOnClickListener(v -> {
            ProgressData data = ProgressStore.get(requireContext()).data();
            List<String> pool = new ArrayList<>(data.charMastery.keySet());
            if (pool.isEmpty()) {
                pool.addAll(data.savedChars);
            }
            if (pool.isEmpty()) {
                Toast.makeText(requireContext(), R.string.lit_review_empty,
                        Toast.LENGTH_SHORT).show();
                return;
            }
            String zi = pool.get(new Random().nextInt(pool.size()));
            LitUi.speakZi(requireContext(), zi);
            Toast.makeText(requireContext(), zi, Toast.LENGTH_LONG).show();
        });

        TextView clear = LitUi.button(requireContext(),
                getString(R.string.lit_cards_clear), R.dimen.lit_action_text, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginStart(gap);
        clear.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                .setMessage(R.string.lit_cards_clear)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    ProgressData data = ProgressStore.get(requireContext()).data();
                    data.savedChars.clear();
                    ProgressStore.get(requireContext()).save();
                    clearContent();
                    clearTabs();
                    build();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
        actions.addView(clear, lp);

        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_xl);
        addView(actions, actionsLp);
        // 焦点落在「开始复习」：进这一页就是为了复习，不是来清空收藏的
        LitUi.focusWhenReady(review);
    }

    /** 开始复习：今天到期的字各出一题；没有到期的字时由答题页退回常错字。 */
    private void startReview() {
        ProgressData data = ProgressStore.get(requireContext()).data();
        if (data.charMastery.isEmpty()) {
            Toast.makeText(requireContext(), R.string.lit_review_none,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Bundle args = new Bundle();
        args.putString(com.kidsmat.app.ui.practice.PracticeFragment.ARG_MODE,
                com.kidsmat.app.ui.practice.PracticeFragment.MODE_REVIEW);
        args.putString(com.kidsmat.app.ui.practice.PracticeFragment.ARG_SUBJECT,
                com.kidsmat.app.core.engine.Subject.LITERACY.key);
        NavHostFragment.findNavController(this).navigate(R.id.practiceFragment, args);
    }

    private void openDetail(String zi) {
        Bundle args = new Bundle();
        args.putString(CharDetailFragment.ARG_ZI, zi);
        NavHostFragment.findNavController(this).navigate(R.id.charDetailFragment, args);
    }
}
