package com.kidsmat.app.ui.report;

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
import androidx.navigation.fragment.NavHostFragment;

import com.kidsmat.app.core.ui.FocusUtil;
import com.kidsmat.app.R;
import com.kidsmat.app.core.engine.DifficultyController;
import com.kidsmat.app.core.engine.LitLevelPlan;
import com.kidsmat.app.core.engine.QuestionEngine;
import com.kidsmat.app.core.engine.QuestionGenerator;
import com.kidsmat.app.core.engine.Subject;
import com.kidsmat.app.core.ui.ScreenConfig;
import com.kidsmat.app.core.ui.LoadGuard;
import com.kidsmat.app.AppGraph;
import com.kidsmat.app.data.LitDataRepository;
import com.kidsmat.app.data.ProgressStore;
import com.kidsmat.app.databinding.FragmentMathReportBinding;
import com.kidsmat.app.model.ProgressData;
import com.kidsmat.app.ui.practice.PracticeFragment;

import java.util.ArrayList;
import java.util.List;

/**
 * 学习报告：四学科 tab + 当前学科的题型表（累计题数、正确率、当前难度）。
 * <p>
 * P5 改版要点：四学科 40 个题型不再排进同一张表。原来做成「一屏 3 列铺满」，
 * 数学 19 个题型已经要 7 行，四学科混排是 14 行，电视端一屏放不下、
 * 一滚动又看不见表头。改成 tab 后每屏最多 19 个题型，且「本节共几题」
 * 这种按学科汇总的句子终于有地方放。
 * <p>
 * 类名保留 {@code MathReportFragment}：导航 id 与调用点都用这个名字，
 * 改名只收获一个更准的名字，代价是动 nav_graph 与自检，不划算。
 * <p>
 * <b>当前入口只有一个</b>：家长中心（{@code ParentFragment} 的「学习报告」卡）。
 * 数学乐园首页不再放入口 —— 正确率与薄弱点是家长视角的指标，摆在孩子每天路过的
 * 地方只会变成压力。同理，家长中心原来那份「成长报告」已删除，避免同一件事两套页面。
 * <p>
 * 正确率 < 70% 的题型标红为薄弱点；「定向练薄弱」只针对当前 tab 的学科，
 * 「加权出题」只有数学引擎支持，切到其他学科时按钮变淡并在点击时说明原因。
 */
public class MathReportFragment extends Fragment {

    /** 薄弱点判定阈值。 */
    private static final double WEAK_THRESHOLD = 0.7;

    /** 可选：进入时默认选中的学科（{@link Subject#key}）。 */
    public static final String ARG_SUBJECT = "reportSubject";

    private FragmentMathReportBinding binding;
    private Subject subject = Subject.MATH;
    /** 四个 tab 与 {@link Subject#values()} 同序。 */
    private TextView[] tabs;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMathReportBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        tabs = new TextView[]{binding.tabMath, binding.tabLit,
                binding.tabPinyin, binding.tabEnglish};
        // tabs 与 Subject.values() 同序，但两边长度必须显式取小值：
        // 之前这里直接 values()[i]，tab 数一旦多于学科数就是
        // ArrayIndexOutOfBoundsException（线上闪退过一次），保留防御。
        final Subject[] allSubjects = Subject.values();
        final int tabCount = Math.min(tabs.length, allSubjects.length);
        for (int i = 0; i < tabCount; i++) {
            final Subject s = allSubjects[i];
            tabs[i].setOnClickListener(v -> select(s));
        }

        Bundle args = getArguments();
        // 识字学科要取字库算掌握度，解析失败时转成错误页而不是闪退
        LoadGuard.run(this, () -> select(
                Subject.of(args == null ? null : args.getString(ARG_SUBJECT, Subject.MATH.key))));

        binding.btnWeakPractice.setOnClickListener(v -> startWeakPractice());
        binding.btnApplyWeight.setOnClickListener(v -> applyWeakWeight());
        FocusUtil.requestFocusWhenReady(binding.btnWeakPractice);
    }

    /** 切学科：更新 tab 选中态并重画表格。 */
    private void select(Subject s) {
        subject = s;
        final Subject[] allSubjects = Subject.values();
        final int tabCount = Math.min(tabs.length, allSubjects.length);
        for (int i = 0; i < tabCount; i++) {
            tabs[i].setSelected(allSubjects[i] == s);
        }
        // 加权出题只有数学引擎实现了 applyWeakWeights —— 视觉上先说明，不隐藏按钮，
        // 隐藏会让「定向练薄弱」右侧的 nextFocus 指向空 id，焦点链反而断掉
        binding.btnApplyWeight.setAlpha(s == Subject.MATH ? 1f : 0.55f);
        buildReport();
    }

    private void buildReport() {
        ProgressData data = ProgressStore.get(requireContext()).data();
        QuestionEngine engine = AppGraph.get(requireContext()).engine();
        DifficultyController difficulty = AppGraph.get(requireContext()).difficulty();

        int zebra = 0xFFF3F7FC; // 斑马纹偶数行底色

        List<QuestionGenerator> gens = engine.allGenerators(subject);
        int cols = (gens.size() > 16 && ScreenConfig.get().isTv()) ? 3 : 2;
        int rowCount = (gens.size() + cols - 1) / cols;
        int notPracticed = 0;
        int totalAll = 0;
        int correctAll = 0;
        for (QuestionGenerator g : gens) {
            int[] stat = data.typeStats.get(g.id());
            if (stat == null || stat[0] == 0) {
                notPracticed++;
            } else {
                totalAll += stat[0];
                correctAll += stat[1];
            }
        }

        binding.reportRows.removeAllViews();
        int padV = getResources().getDimensionPixelSize(R.dimen.spacing_sm);
        int gap = getResources().getDimensionPixelSize(R.dimen.spacing_md);

        // 顶部汇总：当前学科一共答了多少题、正确率多少
        if (totalAll == 0) {
            binding.tvSubjectSummary.setText(R.string.report_subject_summary_empty);
        } else {
            binding.tvSubjectSummary.setText(getString(R.string.report_subject_summary,
                    totalAll, Math.round(correctAll * 100.0 / totalAll) + "%"));
        }

        if (totalAll == 0) {
            // 一整片「—」比空态更让人困惑，直接给一句可行动的话
            TextView empty = new TextView(requireContext());
            empty.setText(getString(R.string.report_subject_empty, subjectLabel()));
            empty.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
            int pad = getResources().getDimensionPixelSize(R.dimen.spacing_lg);
            empty.setPadding(0, pad, 0, 0);
            binding.reportRows.addView(empty);

            TextView hint = new TextView(requireContext());
            hint.setText(R.string.report_subject_empty_hint);
            hint.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
            binding.reportRows.addView(hint);
            return;
        }

        // 表头：每列一组列名，列宽与下方格子对齐
        String[] headers = {getString(R.string.report_col_type),
                getString(R.string.report_col_total),
                getString(R.string.report_col_acc),
                getString(R.string.report_col_level)};
        float[] headWeights = {2.2f, 0.8f, 0.9f, 0.6f};
        LinearLayout headerLine = new LinearLayout(requireContext());
        headerLine.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        headerLine.setPadding(0, 0, 0, padV);
        for (int c = 0; c < cols; c++) {
            LinearLayout hcell = new LinearLayout(requireContext());
            hcell.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            hlp.setMarginStart(c == 0 ? 0 : gap);
            headerLine.addView(hcell, hlp);
            for (int i = 0; i < headers.length; i++) {
                TextView tv = new TextView(requireContext());
                tv.setText(headers[i]);
                tv.setMaxLines(1);
                tv.setGravity(i == 0 ? Gravity.START : Gravity.END);
                tv.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, headWeights[i]);
                hcell.addView(tv, lp);
            }
        }
        binding.reportRows.addView(headerLine);

        for (int r = 0; r < rowCount; r++) {
            LinearLayout line = new LinearLayout(requireContext());
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            line.setPadding(0, r == 0 ? 0 : padV, 0, 0);

            boolean zebraRow = r % 2 == 1;
            for (int c = 0; c < cols; c++) {
                int idx = r * cols + c;
                View cell;
                if (idx < gens.size()) {
                    QuestionGenerator g = gens.get(idx);
                    int[] stat = data.typeStats.get(g.id());
                    int total = stat == null ? 0 : stat[0];
                    double acc = data.accuracyOf(g.id());
                    int level = difficulty.levelFor(g.id());
                    String accText = acc < 0 ? "—" : Math.round(acc * 100) + "%";
                    boolean weak = acc >= 0 && acc < WEAK_THRESHOLD;
                    cell = cell(new String[]{g.displayName(),
                            total + "题", accText, "L" + level}, weak);
                } else {
                    cell = new View(requireContext()); // 空格占位保持左右等宽
                }
                if (zebraRow) {
                    cell.setBackgroundColor(zebra);
                }
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMarginStart(c == 0 ? 0 : gap);
                line.addView(cell, lp);
            }
            binding.reportRows.addView(line);
        }

        // 识字多一行掌握度：这是识字特有的「主线进度」，其他学科没有对应概念
        if (subject == Subject.LITERACY) {
            LitDataRepository litRepo = LitDataRepository.get(requireContext());
            TextView mastered = new TextView(requireContext());
            mastered.setText(getString(R.string.report_lit_mastered,
                    LitLevelPlan.masteredInLevels(data, litRepo),
                    litRepo.totalLevelChars(),
                    data.dueCount()));
            mastered.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
            int padTop = getResources().getDimensionPixelSize(R.dimen.spacing_lg);
            mastered.setPadding(0, padTop, 0, 0);
            binding.reportRows.addView(mastered);
        }

        // 底部汇总：移入卡片内末行，贴近数据上下文
        TextView note = new TextView(requireContext());
        note.setText(getString(R.string.report_note_summary, data.records.size(), notPracticed));
        note.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
        int padTop = getResources().getDimensionPixelSize(R.dimen.spacing_lg);
        note.setPadding(0, padTop, 0, 0);
        binding.reportRows.addView(note);
    }

    private String subjectLabel() {
        switch (subject) {
            case LITERACY:
                return getString(R.string.entry_literacy_title);
            case PINYIN:
                return getString(R.string.entry_pinyin_title);
            case ENGLISH:
                return getString(R.string.entry_english_title);
            default:
                return getString(R.string.entry_math_title);
        }
    }

    /** 构建一个统计格子：题型名 + 题数 + 正确率 + 难度（横向单行）。 */
    private LinearLayout cell(String[] cells, boolean weak) {
        LinearLayout cell = new LinearLayout(requireContext());
        cell.setOrientation(LinearLayout.HORIZONTAL);
        cell.setGravity(Gravity.CENTER_VERTICAL);
        float[] weights = {2.2f, 0.8f, 0.9f, 0.6f};
        for (int i = 0; i < cells.length; i++) {
            TextView tv = new TextView(requireContext());
            tv.setText(cells[i]);
            tv.setMaxLines(1);
            tv.setGravity(i == 0 ? Gravity.START : Gravity.END);
            tv.setTextAppearance(R.style.TextAppearance_KidsMat_Body);
            if (weak && i == 2) {
                tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.error));
                tv.setTypeface(null, android.graphics.Typeface.BOLD);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, weights[i]);
            cell.addView(tv, lp);
        }
        return cell;
    }

    /** 一键定向薄弱点练习：只在本学科内挑最弱题型。 */
    private void startWeakPractice() {
        ProgressData data = ProgressStore.get(requireContext()).data();
        QuestionEngine engine = AppGraph.get(requireContext()).engine();
        String weakest = null;
        double weakestAcc = 1;
        for (QuestionGenerator g : engine.allGenerators(subject)) {
            double acc = data.accuracyOf(g.id());
            if (acc >= 0 && acc < weakestAcc) {
                weakestAcc = acc;
                weakest = g.id();
            }
        }
        if (weakest == null) {
            android.widget.Toast.makeText(requireContext(),
                    R.string.report_no_weak, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        Bundle args = new Bundle();
        args.putString(PracticeFragment.ARG_MODE, PracticeFragment.MODE_PRACTICE);
        args.putString(PracticeFragment.ARG_FOCUS_TYPE, weakest);
        args.putString(PracticeFragment.ARG_SUBJECT, subject.key);
        // 不 popUpTo 数学首页：报告现在只从家长中心进，练完按返回正好回到报告，
        // 家长立刻能看到刷新后的正确率（onResume 会重建表格）
        NavHostFragment.findNavController(this).navigate(R.id.practiceFragment, args);
    }

    /** 加权出题：只有数学引擎实现了薄弱权重，其他学科给出说明而不是静默无效。 */
    private void applyWeakWeight() {
        if (subject != Subject.MATH) {
            android.widget.Toast.makeText(requireContext(),
                    R.string.report_weight_math_only, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        AppGraph.get(requireContext()).engine()
                .applyWeakWeights(ProgressStore.get(requireContext()).data());
        android.widget.Toast.makeText(requireContext(),
                R.string.report_weight_applied, android.widget.Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            buildReport(); // 练习回来刷新统计
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
