package com.kidsmat.app.ui.common;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.kidsmat.app.R;

/**
 * 三张闯关地图（数学 / 拼音英语 / 识字）共用的关卡卡片。
 * <p>
 * 原来三处各写一份：识字是「表情 + 第 N 关·主题 + 星星/掌握数」，数学和拼音英语是
 * 「第 N 关 + 星星 + 难度」，锁定态透明度还有 0.4 / 0.45 两个值。同一件事三种长相，
 * 孩子切模块要重新认一遍「哪个数字是星星、哪个是难度」。这里统一成固定三行：
 * <ol>
 *     <li><b>标题行</b>：可选表情 + 「第 N 关」（{@code CardTitle}）；</li>
 *     <li><b>星星行</b>：★★☆，三张地图同一个位置、同一个字号；</li>
 *     <li><b>副标题行</b>：难度 / 主题·掌握数 / 解锁条件，{@code Caption} 色。</li>
 * </ol>
 * 锁定态统一「0.45 透明度 + 不可聚焦 + 副标题写解锁条件」。
 */
public final class LevelCardFactory {

    private LevelCardFactory() {
    }

    /**
     * 造一张关卡卡。
     *
     * @param emoji    标题前的表情，可为 null（数学/拼音/英语不用）
     * @param stars    0~3
     * @param subtitle 第三行文字；锁定态由调用方传入「🔒 通关上一关」
     * @param unlocked 是否已解锁；false 时置灰且不可聚焦
     * @param margin   卡片内边距，调用方统一传 {@code spacing_lg}
     * @param onOpen   点击回调，可为 null（锁定态本来就不响应）
     */
    public static LinearLayout build(Context context, @Nullable String emoji, String title,
                                     int stars, String subtitle, boolean unlocked,
                                     int margin, @Nullable Runnable onOpen) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setBackgroundResource(R.drawable.tv_focus_selector);
        card.setPadding(margin, margin, margin, margin);

        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER);
        if (emoji != null && !emoji.isEmpty()) {
            TextView emojiView = new TextView(context);
            emojiView.setGravity(Gravity.CENTER);
            emojiView.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    context.getResources().getDimensionPixelSize(R.dimen.text_size_headline));
            emojiView.setText(emoji);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            elp.setMarginEnd(margin / 2);
            titleRow.addView(emojiView, elp);
        }
        TextView titleView = new TextView(context);
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextAppearance(R.style.TextAppearance_KidsMat_CardTitle);
        titleView.setText(title);
        titleRow.addView(titleView);
        card.addView(titleRow);

        TextView starRow = new TextView(context);
        starRow.setGravity(Gravity.CENTER);
        starRow.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimensionPixelSize(R.dimen.text_size_body));
        starRow.setText(starText(stars));
        starRow.setPadding(0, margin / 2, 0, 0);
        card.addView(starRow);

        TextView subRow = new TextView(context);
        subRow.setGravity(Gravity.CENTER);
        subRow.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                context.getResources().getDimensionPixelSize(R.dimen.text_size_caption));
        subRow.setTextColor(ContextCompat.getColor(context, R.color.text_caption));
        subRow.setText(subtitle);
        card.addView(subRow);

        card.setAlpha(unlocked ? 1f : 0.45f);
        card.setClickable(unlocked);
        card.setFocusable(unlocked);
        // 读屏只念节点文字的话会得到「第 3 关 ★★☆ 难度 L3」——★ 与 ☆ 在语音里
        // 不是一个稳定的「两颗星」，锁定态更是只能靠 0.45 透明度去猜。
        // 这里给整张卡一句完整描述：关卡 + 解锁状态 + 星级（或掌握数由调用方写进 subtitle）。
        card.setContentDescription(unlocked
                ? context.getString(R.string.a11y_level_open, title,
                        context.getString(R.string.a11y_stars, stars))
                : context.getString(R.string.a11y_level_locked, title));
        if (unlocked && onOpen != null) {
            card.setOnClickListener(v -> onOpen.run());
        }
        return card;
    }

    /** ★★☆ 形式的三星，比数字更快看懂。 */
    public static String starText(int stars) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            sb.append(i < stars ? "★" : "☆");
        }
        return sb.toString();
    }
}
