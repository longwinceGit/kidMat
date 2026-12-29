package com.kidsmat.app.ui.common;

import android.animation.StateListAnimator;
import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.kidsmat.app.R;

/**
 * 入口卡：圆形彩色徽章（大 emoji）+ 标题（学科强调色）+ 一行描述。
 * <p>
 * 抽出来的原因：这套结构在 {@code fragment_home} 与四个学科首页里各写了一遍，
 * 一共 20 张卡、约 1200 行重复 XML。加第五个学科就要再抄一次，
 * 而任何一次「圆角 / 间距 / 焦点态」调整都要改 5 个文件。
 * <p>
 * <b>焦点行为与原布局逐项对齐</b>，这是抽取唯一有风险的地方：
 * <ul>
 *     <li>{@code clickable / focusable} —— 在构造函数里置 true，XML 里不用再写；</li>
 *     <li>{@code tv_focus_selector} 背景 + {@code tv_focus_scale} 缩放 —— 同原卡片；</li>
 *     <li>子 View 一律不可聚焦、不可点击，确定键事件由卡片自身接收；</li>
 *     <li>{@code nextFocus*} 仍由使用方在 XML 里声明 —— 方向取决于网格位置，
 *         控件本身不可能知道自己在第几行第几列。</li>
 * </ul>
 * 用法：
 * <pre>
 * &lt;com.kidsmat.app.ui.common.EntryCardView
 *     android:id="@+id/card_math"
 *     android:layout_width="0dp"
 *     android:layout_height="match_parent"
 *     android:layout_weight="1"
 *     app:entryEmoji="🧮"
 *     app:entryBadge="@drawable/badge_orange"
 *     app:entryTitle="@string/entry_math_title"
 *     app:entryTitleColor="@color/kid_orange"
 *     app:entryDesc="@string/entry_math_desc" /&gt;
 * </pre>
 */
public class EntryCardView extends LinearLayout {

    private LinearLayout badge;
    private TextView emoji;
    private TextView title;
    private TextView desc;
    private LinearLayout textBlock;
    private boolean dense;

    public EntryCardView(Context context) {
        this(context, null);
    }

    public EntryCardView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public EntryCardView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackgroundResource(R.drawable.tv_focus_selector);
        setClickable(true);
        setFocusable(true);
        // 与抽取前的入口卡一致：聚焦时整体放大，遥控器上才看得出焦点在哪
        StateListAnimator animator = loadFocusAnimator(context);
        if (animator != null) {
            setStateListAnimator(animator);
        }

        LayoutInflater.from(context).inflate(R.layout.view_entry_card, this, true);
        badge = findViewById(R.id.entry_badge);
        emoji = findViewById(R.id.entry_emoji);
        title = findViewById(R.id.entry_title);
        desc = findViewById(R.id.entry_desc);
        textBlock = findViewById(R.id.entry_text);

        TypedArray a = context.obtainStyledAttributes(
                attrs, R.styleable.EntryCardView, defStyleAttr, 0);
        try {
            dense = a.getBoolean(R.styleable.EntryCardView_entryDense, false);
            applyDensity();

            CharSequence e = a.getText(R.styleable.EntryCardView_entryEmoji);
            if (e != null) {
                emoji.setText(e);
            }
            int badgeRes = a.getResourceId(R.styleable.EntryCardView_entryBadge, 0);
            if (badgeRes != 0) {
                badge.setBackgroundResource(badgeRes);
            }
            CharSequence t = a.getText(R.styleable.EntryCardView_entryTitle);
            if (t != null) {
                title.setText(t);
            }
            int titleColor = a.getColor(R.styleable.EntryCardView_entryTitleColor, 0);
            if (titleColor != 0) {
                title.setTextColor(titleColor);
            }
            CharSequence d = a.getText(R.styleable.EntryCardView_entryDesc);
            if (d != null) {
                desc.setText(d);
            }
        } finally {
            a.recycle();
        }
        syncContentDescription();
    }

    /**
     * 卡片整体可聚焦且子 TextView 不可聚焦，无障碍树会把它们合并成一个节点 ——
     * 不主动拼 contentDescription 的话，读屏只会念出「按钮」两个字，
     * 标题和描述全部丢失。拼上之后读屏与 uiautomator 都能看到卡片文字。
     */
    private void syncContentDescription() {
        if (getContentDescription() != null) {
            return; // 使用方显式设置了就不覆盖
        }
        String t = title.getText().toString().trim();
        String d = desc.getText().toString().trim();
        if (t.isEmpty() && d.isEmpty()) {
            return;
        }
        setContentDescription(d.isEmpty() ? t : t + "，" + d);
    }

    /** 缩放动画取自 {@code animator/tv_focus_scale}；取不到时静默降级为无动画，不影响焦点。 */
    @Nullable
    private static StateListAnimator loadFocusAnimator(Context context) {
        try {
            return android.animation.AnimatorInflater
                    .loadStateListAnimator(context, R.animator.tv_focus_scale);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** 紧凑版只改两处：卡片内边距与「徽章→文字」的间距，视觉比例与原布局一致。 */
    private void applyDensity() {
        int pad = dimen(dense ? R.dimen.spacing_lg : R.dimen.spacing_xl);
        setPadding(pad, pad, pad, pad);

        LayoutParams lp = (LayoutParams) textBlock.getLayoutParams();
        lp.setMarginStart(dimen(dense ? R.dimen.spacing_lg : R.dimen.spacing_xl));
        textBlock.setLayoutParams(lp);

        LayoutParams dlp = (LayoutParams) desc.getLayoutParams();
        dlp.topMargin = dimen(dense ? R.dimen.spacing_xs : R.dimen.spacing_sm);
        desc.setLayoutParams(dlp);
    }

    private int dimen(int resId) {
        return getResources().getDimensionPixelSize(resId);
    }

    // ------------------------------------------------------------------
    // 运行期修改（XML 属性覆盖不了时才用，例如按学科动态换色）
    // ------------------------------------------------------------------

    public void setEntryEmoji(CharSequence text) {
        emoji.setText(text);
    }

    public void setEntryBadge(@DrawableRes int drawableRes) {
        badge.setBackgroundResource(drawableRes);
    }

    public void setEntryTitle(CharSequence text) {
        title.setText(text);
        syncContentDescription();
    }

    public void setEntryTitle(@StringRes int textRes) {
        title.setText(textRes);
    }

    public void setEntryTitleColor(@ColorInt int color) {
        title.setTextColor(color);
    }

    public void setEntryDesc(CharSequence text) {
        desc.setText(text);
        syncContentDescription();
    }

    public void setEntryDesc(@StringRes int textRes) {
        desc.setText(textRes);
    }

    /** 当前标题文本，自检用来核对 attrs 是否落到子控件上。 */
    public CharSequence entryTitleText() {
        return title.getText();
    }

    /** 当前描述文本。 */
    public CharSequence entryDescText() {
        return desc.getText();
    }

    /** 当前徽章 emoji。 */
    public CharSequence entryEmojiText() {
        return emoji.getText();
    }

    /** 是否紧凑版。 */
    public boolean isDense() {
        return dense;
    }

    /** 自检用：标题块（徽章右侧那一列）的实际起始间距。 */
    public int textBlockMarginStart() {
        return ((LayoutParams) textBlock.getLayoutParams()).getMarginStart();
    }

    /** 自检用：卡片四边内边距，用来确认 dense 生效。 */
    public int innerPadding() {
        return getPaddingStart();
    }

    /** 读屏把整张卡当按钮播报，而不是「LinearLayout」。 */
    @Override
    public CharSequence getAccessibilityClassName() {
        return android.widget.Button.class.getName();
    }
}
