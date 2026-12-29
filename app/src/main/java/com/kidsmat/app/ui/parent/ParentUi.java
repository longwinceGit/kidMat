package com.kidsmat.app.ui.parent;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.kidsmat.app.R;

/**
 * 家长中心 UI 工具：统一 TV 可聚焦卡片、统计卡、说明行的构造。
 */
final class ParentUi {

    private ParentUi() {
    }

    /** 统计卡（数字 + 标签），不可聚焦。数字用彩色强调。 */
    static LinearLayout statCard(Context context, String value, String label, int valueColor) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.tv_focus_selector);
        card.setGravity(Gravity.CENTER);
        int pad = (int) context.getResources().getDimensionPixelSize(R.dimen.spacing_md);
        card.setPadding(pad * 2, pad, pad * 2, pad);

        TextView tvValue = new TextView(context);
        tvValue.setText(value);
        tvValue.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
        tvValue.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimensionPixelSize(R.dimen.text_size_title));
        tvValue.setTextColor(ContextCompat.getColor(context, valueColor));
        tvValue.setGravity(Gravity.CENTER);
        card.addView(tvValue);

        TextView tvLabel = new TextView(context);
        tvLabel.setText(label);
        tvLabel.setTextAppearance(R.style.TextAppearance_KidsMat_Caption);
        tvLabel.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = pad / 2;
        card.addView(tvLabel, lp);
        return card;
    }

    /** 入口卡：标题 + 描述，可聚焦。 */
    static LinearLayout entryCard(Context context, String title, String desc) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.tv_focus_selector);
        card.setFocusable(true);
        card.setClickable(true);
        card.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(
                context, R.animator.tv_focus_scale));
        int pad = (int) context.getResources().getDimensionPixelSize(R.dimen.spacing_xl);
        card.setPadding(pad, pad, pad, pad);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
        card.addView(tvTitle);

        TextView tvDesc = new TextView(context);
        tvDesc.setText(desc);
        tvDesc.setTextAppearance(R.style.TextAppearance_KidsMat_Caption);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = pad / 2;
        card.addView(tvDesc, lp);
        return card;
    }

    /**
     * 带彩色徽章的入口卡（家长中心首页三入口用）：横向 徽章 + 彩色标题 + 描述，
     * 与识字/数学花园入口卡同风格。
     */
    static LinearLayout entryCardWithBadge(Context context, String title, String desc,
                                           String emoji, int badgeBg, int titleColor) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.tv_focus_selector);
        card.setFocusable(true);
        card.setClickable(true);
        card.setStateListAnimator(android.animation.AnimatorInflater.loadStateListAnimator(
                context, R.animator.tv_focus_scale));
        int pad = (int) context.getResources().getDimensionPixelSize(R.dimen.spacing_xl);
        card.setPadding(pad, pad, pad, pad);

        int badgeSize = (int) context.getResources().getDimensionPixelSize(R.dimen.kid_badge_size);
        FrameLayout badge = new FrameLayout(context);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(ContextCompat.getColor(context, badgeBg));
        badge.setBackground(bg);
        TextView tvEmoji = new TextView(context);
        tvEmoji.setText(emoji);
        tvEmoji.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimensionPixelSize(R.dimen.kid_badge_emoji));
        tvEmoji.setGravity(Gravity.CENTER);
        badge.addView(tvEmoji, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        card.addView(badge, new LinearLayout.LayoutParams(badgeSize, badgeSize));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        colLp.setMarginStart(pad);
        card.addView(col, colLp);

        TextView tvTitle = new TextView(context);
        tvTitle.setText(title);
        tvTitle.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
        tvTitle.setTextColor(ContextCompat.getColor(context, titleColor));
        col.addView(tvTitle);

        TextView tvDesc = new TextView(context);
        tvDesc.setText(desc);
        tvDesc.setTextAppearance(R.style.TextAppearance_KidsMat_Caption);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = pad / 2;
        col.addView(tvDesc, descLp);
        return card;
    }

    /** 标题行（SectionTitle）。 */
    static TextView section(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextAppearance(R.style.TextAppearance_KidsMat_SectionTitle);
        return tv;
    }

    /** 普通说明行。 */
    static TextView note(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextAppearance(R.style.TextAppearance_KidsMat_BodySecondary);
        int pad = (int) context.getResources().getDimensionPixelSize(R.dimen.spacing_md);
        tv.setPadding(0, pad / 2, 0, pad / 2);
        return tv;
    }
}
