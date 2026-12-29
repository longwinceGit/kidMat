package com.kidsmat.app.ui.math;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.kidsmat.app.R;
import com.kidsmat.app.model.Question;

/**
 * 数的组成：把「8 可以分成 3 和几？」画成一棵分合树。
 * <pre>
 *        8
 *       / \
 *      3   ?
 * </pre>
 * 为什么自绘：题干文本走 {@code TextAppearance.Display}（28sp），三行会被
 * {@code PracticeFragment#styleQuestion} 折到 16.8sp —— 比选项按钮的 20sp 还小，
 * 孩子看不清；而用三个 TextView 拼树，连线、对齐、未知位高亮都要多次测量才稳。
 * 自绘一棵固定尺寸的树，一次 draw 就定死，且不受字号自适应影响。
 * <p>
 * <b>尺寸固定</b>：{@code onMeasure} 只返回 {@code 2 节点 + 间距 + 焦点留边} 的
 * 常量尺寸，不随内容缩放。整树 162×154dp，答题页整屏约 343dp（TV 可视 357dp）。
 * <p>
 * <b>可聚焦</b>：树是答题页唯一「题干」控件，必须能拿焦点才能挂「点一下再听一遍」
 * （遥控器没有触摸屏，听不清就没法答题）。焦点态是整棵树坐进一张淡蓝焦点卡
 * （{@code primary_container} 底 + {@code primary} 边），与入口卡、选项按钮同一套
 * 焦点语言；系统默认焦点高亮已关闭，否则两层底色叠成脏色块。
 */
public class ComposeTreeView extends View {

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private final int nodeSize;
    private final int gap;
    private final int rowGap;
    private final int inset;

    private int whole;
    private int left;
    private int right;
    private int unknown = Question.ComposeTree.UNKNOWN_RIGHT;
    private boolean hasTree;

    public ComposeTreeView(Context context) {
        this(context, null);
    }

    public ComposeTreeView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ComposeTreeView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        nodeSize = dimen(R.dimen.compose_node_size);
        gap = dimen(R.dimen.compose_node_gap);
        rowGap = dimen(R.dimen.compose_node_row_gap);
        inset = dimen(R.dimen.compose_tree_inset);

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(dimen(R.dimen.compose_node_stroke));

        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(dimen(R.dimen.compose_line_stroke));
        linePaint.setStrokeCap(Paint.Cap.ROUND);
        linePaint.setColor(color(R.color.compose_line));

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(getResources().getDimension(R.dimen.compose_node_text));
        textPaint.setFakeBoldText(true);

        setFocusable(true);
        setClickable(true);
        setPadding(inset, inset, inset, inset);
        // 系统默认焦点高亮会给视图铺一层半透明底色，与本视图自绘的焦点卡叠加
        // 后会变成「脏色块」，必须关掉（API 26 起才有这个开关）
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            setDefaultFocusHighlightEnabled(false);
        }
    }

    // ------------------------------------------------------------------
    // 数据
    // ------------------------------------------------------------------

    /** 绑定一棵分合树；传入 null 或非法数据时视图不绘制任何内容。 */
    public void setTree(@Nullable Question.ComposeTree tree) {
        boolean valid = tree != null && tree.isValid();
        hasTree = valid;
        if (valid) {
            whole = tree.whole;
            left = tree.left;
            right = tree.right;
            unknown = tree.unknown;
        }
        invalidate();
    }

    /** 当前是否有一棵可绘制的树（自检用）。 */
    public boolean hasTree() {
        return hasTree;
    }

    /** 当前未知位（自检用）。 */
    public int unknownSlot() {
        return unknown;
    }

    // ------------------------------------------------------------------
    // 测量与绘制
    // ------------------------------------------------------------------

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = nodeSize * 2 + gap + getPaddingLeft() + getPaddingRight();
        int height = nodeSize * 2 + rowGap + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(resolveSize(width, widthMeasureSpec),
                resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!hasTree) {
            return;
        }

        float contentLeft = getPaddingLeft();
        float contentTop = getPaddingTop();
        float contentWidth = nodeSize * 2f + gap;

        // 焦点态：整棵树坐进一张淡蓝焦点卡里（与入口卡/选项同一套焦点语言），
        // 先铺卡再画树，卡只作背景，不遮挡任何节点
        if (isFocused()) {
            float r = dimen(R.dimen.radius_large);
            rect.set(getPaddingLeft() - 1, getPaddingTop() - 1,
                    getWidth() - getPaddingRight() + 1, getHeight() - getPaddingBottom() + 1);
            fillPaint.setColor(color(R.color.primary_container));
            canvas.drawRoundRect(rect, r, r, fillPaint);
            strokePaint.setColor(color(R.color.primary));
            canvas.drawRoundRect(rect, r, r, strokePaint);
        }

        // 三块节点区域：整体在上居中，两部分在下左右分开
        float rootLeft = contentLeft + contentWidth / 2f - nodeSize / 2f;
        float rootTop = contentTop;
        float childTop = contentTop + nodeSize + rowGap;
        float leftChildLeft = contentLeft;
        float rightChildLeft = contentLeft + nodeSize + gap;

        // 先连线后画节点：节点底色会盖住线头，树看起来是「接进框里」的
        float rootCx = rootLeft + nodeSize / 2f;
        float rootBottom = rootTop + nodeSize;
        canvas.drawLine(rootCx, rootBottom, leftChildLeft + nodeSize / 2f, childTop, linePaint);
        canvas.drawLine(rootCx, rootBottom, rightChildLeft + nodeSize / 2f, childTop, linePaint);

        drawNode(canvas, rootLeft, rootTop, whole,
                unknown == Question.ComposeTree.UNKNOWN_WHOLE);
        drawNode(canvas, leftChildLeft, childTop, left,
                unknown == Question.ComposeTree.UNKNOWN_LEFT);
        drawNode(canvas, rightChildLeft, childTop, right,
                unknown == Question.ComposeTree.UNKNOWN_RIGHT);
    }

    /** 画一个节点：{@code hidden} 为 true 时画未知位（淡黄底 + 橙边 + 问号）。 */
    private void drawNode(Canvas canvas, float x, float y, int value, boolean hidden) {
        rect.set(x, y, x + nodeSize, y + nodeSize);
        float radius = dimen(R.dimen.radius_large);

        fillPaint.setColor(color(hidden
                ? R.color.compose_unknown_container : R.color.compose_node_fill));
        canvas.drawRoundRect(rect, radius, radius, fillPaint);

        strokePaint.setColor(color(hidden
                ? R.color.compose_unknown_stroke : R.color.compose_node_stroke));
        canvas.drawRoundRect(rect, radius, radius, strokePaint);

        textPaint.setColor(color(hidden
                ? R.color.compose_unknown_text : R.color.compose_node_text));
        String text = hidden ? "?" : String.valueOf(value);
        float baseline = rect.centerY() - (textPaint.ascent() + textPaint.descent()) / 2f;
        canvas.drawText(text, rect.centerX(), baseline, textPaint);
    }

    private int dimen(int resId) {
        return getResources().getDimensionPixelSize(resId);
    }

    private int color(int resId) {
        return ContextCompat.getColor(getContext(), resId);
    }

    /** 读屏把整棵树播报成「按钮」，并念出题干文本（由答题页设置 contentDescription）。 */
    @Override
    public CharSequence getAccessibilityClassName() {
        return android.widget.Button.class.getName();
    }
}
