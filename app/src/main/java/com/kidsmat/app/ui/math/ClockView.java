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
 * 认识时间：把「时针指向 3，分针指向 12」画成一个石英钟钟面。
 * <p>
 * 为什么自绘：读钟题的信息全在两根针的位置上，用文字写「时针指向 3，分针指向 12」
 * 等于让孩子自己在脑子里摆一个钟；TV 端又没有一个能画圆表盘的现成控件。
 * 这和分合树（{@link ComposeTreeView}）是同一类问题，解法也一致：固定尺寸自绘，
 * 一次 draw 定死，不受题干字号自适应影响。
 * <p>
 * <b>只有整时与半时带钟面</b>：L3 的「再过 1 小时是几点」、L4/L5 的星期推算
 * 没有钟面可读，强行画一个只会增加干扰。
 * <p>
 * <b>指针角度按真实时钟算</b>：半时的时针必须停在 3 和 4 中间。若简化成
 * 「时针指整点」，孩子看到的图就是错的 —— 这正是半时最容易错的地方。
 * <p>
 * <b>可聚焦</b>：同分合树，钟面是题干本体，要能挂「点一下再听一遍」。
 * 焦点态是一张淡蓝焦点卡垫在表盘后面，系统默认焦点高亮已关闭。
 */
public class ClockView extends View {

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint minorTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private final int dialSize;
    private final int cardGap;
    private final int numberRadius;

    private int hour = 12;
    private int minute;
    private boolean hasClock;

    public ClockView(Context context) {
        this(context, null);
    }

    public ClockView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public ClockView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);

        int inset = dimen(R.dimen.clock_inset);
        dialSize = dimen(R.dimen.clock_dial_size);
        cardGap = dimen(R.dimen.clock_card_gap);
        // 数字环半径由表盘半径推出来，别写死：写死 30dp 会让 12 个数字
        // 全挤在表盘中间一小圈，互相粘连
        numberRadius = dialSize / 2 - cardGap - dimen(R.dimen.clock_number_inset);

        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);

        handPaint.setStyle(Paint.Style.STROKE);
        handPaint.setStrokeCap(Paint.Cap.ROUND);
        handPaint.setColor(color(R.color.clock_hand));

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(getResources().getDimension(R.dimen.clock_number_text));
        textPaint.setFakeBoldText(true);
        textPaint.setColor(color(R.color.clock_number));

        // 非主方位数字：不粗、字号小一档。12 个数字要在一圈里排开，
        // 全用粗体大字会互相挤到一起
        minorTextPaint.setTextAlign(Paint.Align.CENTER);
        minorTextPaint.setTextSize(getResources().getDimension(R.dimen.clock_number_text_minor));
        minorTextPaint.setFakeBoldText(false);
        minorTextPaint.setColor(color(R.color.clock_number));

        setFocusable(true);
        setClickable(true);
        setPadding(inset, inset, inset, inset);
        // 系统默认焦点高亮会铺一层半透明底色，与本视图自绘的焦点卡叠加成脏色块
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            setDefaultFocusHighlightEnabled(false);
        }
    }

    // ------------------------------------------------------------------
    // 数据
    // ------------------------------------------------------------------

    /** 绑定一个钟面时间；传入 null 或非法数据时视图不绘制任何内容。 */
    public void setTime(@Nullable Question.ClockFace face) {
        boolean valid = face != null && face.isValid();
        hasClock = valid;
        if (valid) {
            hour = face.hour;
            minute = face.minute;
        }
        invalidate();
    }

    /** 当前是否有可绘制的钟面（自检用）。 */
    public boolean hasClock() {
        return hasClock;
    }

    /** 时针所指小时（自检用）。 */
    public int hour() {
        return hour;
    }

    /** 分针所指分钟（自检用）。 */
    public int minute() {
        return minute;
    }

    // ------------------------------------------------------------------
    // 测量与绘制
    // ------------------------------------------------------------------

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = dialSize + getPaddingLeft() + getPaddingRight();
        int height = dialSize + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(resolveSize(size, widthMeasureSpec),
                resolveSize(height, heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!hasClock) {
            return;
        }

        float cx = getPaddingLeft() + dialSize / 2f;
        float cy = getPaddingTop() + dialSize / 2f;
        // 表盘比自绘的外框小一圈，焦点卡才不会正切在圆周上
        float r = dialSize / 2f - cardGap;

        // 焦点态：整只钟坐进淡蓝焦点卡（与入口卡/选项同一套焦点语言），先铺卡再画钟
        if (isFocused()) {
            float cardRadius = dimen(R.dimen.radius_large);
            rect.set(getPaddingLeft() - 1, getPaddingTop() - 1,
                    getWidth() - getPaddingRight() + 1, getHeight() - getPaddingBottom() + 1);
            fillPaint.setColor(color(R.color.primary_container));
            canvas.drawRoundRect(rect, cardRadius, cardRadius, fillPaint);
            strokePaint.setStrokeWidth(dimen(R.dimen.tv_focus_stroke));
            strokePaint.setColor(color(R.color.primary));
            canvas.drawRoundRect(rect, cardRadius, cardRadius, strokePaint);
        }

        // 表盘
        fillPaint.setColor(color(R.color.clock_face_fill));
        canvas.drawCircle(cx, cy, r, fillPaint);
        strokePaint.setStrokeWidth(dimen(R.dimen.clock_rim_stroke));
        strokePaint.setColor(color(R.color.clock_face_stroke));
        canvas.drawCircle(cx, cy, r - dimen(R.dimen.clock_rim_stroke) / 2f, strokePaint);

        drawMarks(canvas, cx, cy, r);
        drawHands(canvas, cx, cy, r);
    }

    /**
     * 刻度与数字：12 个数字全部画上，3 / 6 / 9 / 12 加粗放大，其余缩小变细。
     * <p>
     * 为什么不按「只写四个数字」偷懒：孩子认读时是顺着数字找的
     * （「时针在 7 和 8 中间」），缺了 7、8 就只能靠刻度目测，反而更难。
     * 四个主方位加粗，是为了让「3、6、9、12」先形成方位锚点。
     */
    private void drawMarks(Canvas canvas, float cx, float cy, float r) {
        float outer = r - dimen(R.dimen.clock_tick_gap);
        float inner = outer - dimen(R.dimen.clock_tick_len);
        strokePaint.setStrokeWidth(dimen(R.dimen.clock_tick_stroke));
        strokePaint.setColor(color(R.color.clock_mark));

        for (int i = 0; i < 12; i++) {
            double angle = Math.toRadians(i * 30 - 90);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);

            // 外圈刻度：每 30° 一根，画在数字与表盘边缘之间，不会压到数字
            canvas.drawLine(cx + cos * inner, cy + sin * inner,
                    cx + cos * outer, cy + sin * outer, strokePaint);

            boolean major = i % 3 == 0;
            Paint text = major ? textPaint : minorTextPaint;
            String label = String.valueOf(i == 0 ? 12 : i);
            float baseline = cy + sin * numberRadius
                    - (text.ascent() + text.descent()) / 2f;
            canvas.drawText(label, cx + cos * numberRadius, baseline, text);
        }
    }

    /** 两根针：时针短粗、分针细长；先画时针，分针压在上层。 */
    private void drawHands(Canvas canvas, float cx, float cy, float r) {
        // 时针每小时 30°，且要随分钟偏移 —— 半时时停在两个数字正中间
        double hourAngle = Math.toRadians((hour % 12 + minute / 60f) * 30 - 90);
        double minuteAngle = Math.toRadians(minute * 6 - 90);

        handPaint.setStrokeWidth(dimen(R.dimen.clock_hour_hand_stroke));
        handPaint.setColor(color(R.color.clock_hand));
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(hourAngle) * dimen(R.dimen.clock_hour_hand_len),
                cy + (float) Math.sin(hourAngle) * dimen(R.dimen.clock_hour_hand_len),
                handPaint);

        handPaint.setStrokeWidth(dimen(R.dimen.clock_minute_hand_stroke));
        canvas.drawLine(cx, cy,
                cx + (float) Math.cos(minuteAngle) * dimen(R.dimen.clock_minute_hand_len),
                cy + (float) Math.sin(minuteAngle) * dimen(R.dimen.clock_minute_hand_len),
                handPaint);

        // 中心轴：盖住两根针的起点
        fillPaint.setColor(color(R.color.clock_hand));
        canvas.drawCircle(cx, cy, dimen(R.dimen.clock_center_dot), fillPaint);
    }

    private int dimen(int resId) {
        return getResources().getDimensionPixelSize(resId);
    }

    private int color(int resId) {
        return ContextCompat.getColor(getContext(), resId);
    }

    /** 读屏把钟面播报成「按钮」，并念出题干文本（由答题页设置 contentDescription）。 */
    @Override
    public CharSequence getAccessibilityClassName() {
        return android.widget.Button.class.getName();
    }
}
