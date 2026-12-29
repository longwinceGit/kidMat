package com.kidsmat.app.ui.literacy;

import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kidsmat.app.R;
import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.data.LitDataRepository;

import java.util.List;

/**
 * 象形字：6 个演变案例，顶部按字切 tab，下方左右两张卡——
 * 左侧「图画 → 古文字 → 现代字」三阶段，右侧字的读音、特点与来历故事。
 * <p>
 * 这个页面在 P3 合并识字入口时被并入字卡详情页的「字形演变」条，
 * 孩子就看不清「一个字是怎么变成今天这样」的完整因果（一段小图挤在字卡里，
 * 故事没地方放）。现在作为独立入口恢复，字卡里的演变条保留不变。
 * <p>
 * 朗读全部走 {@link TtsManager}（童声），「听故事」按钮是页面默认焦点。
 */
public class EvolutionFragment extends LitContentFragment {

    @Override
    protected int titleRes() {
        return R.string.lit_title_evo;
    }

    @Override
    protected int subtitleRes() {
        return R.string.lit_sub_evo;
    }

    @Override
    protected void buildContent() {
        List<LitDataRepository.Evolution> list =
                LitDataRepository.get(requireContext()).evolutions();
        for (LitDataRepository.Evolution e : list) {
            tab(e.zi, () -> show(e));
        }
        show(list.get(0));
    }

    private void show(LitDataRepository.Evolution e) {
        clearContent();

        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_lg);

        LinearLayout main = row();
        main.addView(evolutionCard(e), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1.25f));
        LinearLayout.LayoutParams storyLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        storyLp.setMarginStart(gap);
        main.addView(storyCard(e), storyLp);

        // 卡片撑满内容区，但底部留一段空白，避免圆角被底部提示行压住
        LinearLayout.LayoutParams mainLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT);
        mainLp.bottomMargin = (int) getResources().getDimensionPixelSize(R.dimen.spacing_xl);
        addView(main, mainLp);
    }

    /** 左侧：演变三阶段卡片。 */
    private LinearLayout evolutionCard(LitDataRepository.Evolution e) {
        LinearLayout card = card();

        TextView title = new TextView(requireContext());
        title.setText(R.string.lit_evo_from);
        title.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        LinearLayout stages = row();
        stages.setGravity(Gravity.CENTER);
        int gap = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);

        addStage(stages, e.pic, R.string.lit_evo_stage_pic, null, gap);
        addStage(stages, e.old, R.string.lit_evo_stage_old, null, gap);

        TextView nowZi = new TextView(requireContext());
        nowZi.setText(e.zi);
        nowZi.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                getResources().getDimensionPixelSize(R.dimen.lit_evo_now_text));
        nowZi.setTextColor(getResources().getColor(R.color.primary));
        nowZi.setGravity(Gravity.CENTER);
        addStage(stages, null, R.string.lit_evo_stage_now, nowZi, gap);

        card.addView(stages, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return card;
    }

    /** 添加一个阶段：图形 + 标签。custom 为 null 时用 SvgPathView 加载 svg。 */
    private void addStage(LinearLayout container, String svg,
                          int labelRes, TextView custom, int gap) {
        LinearLayout stage = new LinearLayout(requireContext());
        stage.setOrientation(LinearLayout.VERTICAL);
        stage.setGravity(Gravity.CENTER);
        stage.setClipChildren(false);

        int size = (int) getResources().getDimensionPixelSize(R.dimen.spacing_xxxl) * 3;
        if (custom != null) {
            stage.addView(custom, new LinearLayout.LayoutParams(size, size));
        } else {
            SvgPathView view = new SvgPathView(requireContext());
            view.setSvg(svg);
            stage.addView(view, new LinearLayout.LayoutParams(size, size));
        }

        TextView label = new TextView(requireContext());
        label.setText(labelRes);
        label.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, (int) getResources().getDimensionPixelSize(R.dimen.spacing_sm), 0, 0);
        stage.addView(label);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(gap);
        container.addView(stage, lp);
    }

    /** 右侧：字/拼音/来历故事/朗读卡片。 */
    private LinearLayout storyCard(LitDataRepository.Evolution e) {
        LinearLayout card = card();
        int pad = (int) getResources().getDimensionPixelSize(R.dimen.spacing_md);

        // 顶部行：左侧大字 + 拼音，右侧「听故事」按钮
        LinearLayout header = row();
        TextView zi = new TextView(requireContext());
        zi.setText(e.zi + "  " + e.pinyin);
        zi.setTextAppearance(R.style.TextAppearance_KidsMat_Display);
        zi.setTextColor(getResources().getColor(R.color.primary));
        header.addView(zi, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView speak = LitUi.button(requireContext(),
                getString(R.string.lit_evo_speak), R.dimen.lit_speak_text, 0);
        LinearLayout.LayoutParams speakLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        speakLp.gravity = Gravity.TOP | Gravity.END;
        speak.setOnClickListener(v -> TtsManager.get(requireContext()).speak(
                e.zi + "，" + e.story, TtsManager.Preset.SENTENCE));
        header.addView(speak, speakLp);
        card.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView desc = new TextView(requireContext());
        desc.setText(e.text);
        desc.setTextAppearance(R.style.TextAppearance_KidsMat_Body);
        card.addView(desc);

        TextView storyTitle = new TextView(requireContext());
        storyTitle.setText(R.string.lit_evo_story);
        storyTitle.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
        storyTitle.setPadding(0, pad, 0, 0);
        card.addView(storyTitle);

        TextView story = new TextView(requireContext());
        story.setText(e.story);
        story.setTextAppearance(R.style.TextAppearance_KidsMat_Body);
        card.addView(story, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        speak.requestFocus();
        return card;
    }

    /** 统一卡片样式。 */
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.lit_group_card);
        card.setClipChildren(false);
        card.setClipToPadding(false);
        int pad = (int) getResources().getDimensionPixelSize(R.dimen.spacing_xl);
        card.setPadding(pad, pad, pad, pad);
        return card;
    }
}
