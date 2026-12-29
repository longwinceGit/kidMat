package com.kidsmat.app.ui.literacy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import com.kidsmat.app.R;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 极简 SVG 渲染 View：只支持网页版象形字数据用到的标签
 * （{@code <circle>} 和 {@code <path d="...">}，命令 M/L/Q/A/Z，
 * viewBox 固定 0 0 100 100）。用于展示「图画 → 古文字」的演变。
 */
public class SvgPathView extends View {

    private static final Pattern SHAPE = Pattern.compile(
            "<(circle|path)\\b([^>]*)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern NUMBERS = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private String svg = "";

    public SvgPathView(Context context) {
        super(context);
        init();
    }

    public SvgPathView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setSvg(String svg) {
        this.svg = svg == null ? "" : svg;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float scale = size / 100f;
        canvas.save();
        canvas.scale(scale, scale);

        Matcher m = SHAPE.matcher(svg);
        while (m.find()) {
            String tag = m.group(1).toLowerCase();
            String attrs = m.group(2);
            String fill = attr(attrs, "fill", "none");
            String stroke = attr(attrs, "stroke", null);
            float sw = floatAttr(attrs, "stroke-width", 3);
            if ("circle".equals(tag)) {
                float cx = floatAttr(attrs, "cx", 50);
                float cy = floatAttr(attrs, "cy", 50);
                float r = floatAttr(attrs, "r", 10);
                applyPaint(fill, stroke, sw, scale);
                if (!"none".equals(fill)) {
                    canvas.drawCircle(cx, cy, r, fillPaint);
                }
                if (stroke != null) {
                    canvas.drawCircle(cx, cy, r, strokePaint);
                }
            } else {
                String d = attr(attrs, "d", "");
                Path path = parsePath(d);
                applyPaint(fill, stroke, sw, scale);
                if (!"none".equals(fill)) {
                    canvas.drawPath(path, fillPaint);
                }
                if (stroke != null) {
                    canvas.drawPath(path, strokePaint);
                }
            }
        }
        canvas.restore();
    }

    private void applyPaint(String fill, String stroke, float sw, float scale) {
        fillPaint.setColor("none".equals(fill) ? Color.TRANSPARENT : parseColor(fill));
        fillPaint.setStyle(Paint.Style.FILL);
        if (stroke != null) {
            strokePaint.setColor(parseColor(stroke));
            strokePaint.setStrokeWidth(sw / scale);
        }
    }

    private static int parseColor(String s) {
        try {
            return Color.parseColor(s);
        } catch (Exception e) {
            return Color.GRAY;
        }
    }

    /** 解析 SVG path 的 M/L/Q/A/Z（绝对坐标），A 用二次贝塞尔近似。 */
    private static Path parsePath(String d) {
        Path path = new Path();
        java.util.regex.Matcher cmd = Pattern.compile("([MLQAZmlqaz])([^MLQAZmlqaz]*)")
                .matcher(d.replaceAll(",", " "));
        float cx = 0, cy = 0, sx = 0, sy = 0;
        while (cmd.find()) {
            String op = cmd.group(1);
            float[] n = numbers(cmd.group(2));
            switch (op) {
                case "M":
                    if (n.length >= 2) {
                        cx = n[0]; cy = n[1]; sx = cx; sy = cy; path.moveTo(cx, cy);
                    }
                    break;
                case "L":
                    for (int i = 0; i + 1 < n.length; i += 2) {
                        cx = n[i]; cy = n[i + 1]; path.lineTo(cx, cy);
                    }
                    break;
                case "Q":
                    for (int i = 0; i + 2 < n.length; i += 4) {
                        path.quadTo(n[i], n[i + 1], n[i + 2], n[i + 3]);
                        cx = n[i + 2]; cy = n[i + 3];
                    }
                    break;
                case "A":
                    // SVG 弧线参数：rx ry rot large sweep x y；用终点作直线近似（儿童插图足够）
                    for (int i = 0; i + 6 < n.length; i += 7) {
                        cx = n[i + 5]; cy = n[i + 6]; path.lineTo(cx, cy);
                    }
                    break;
                case "Z":
                    path.close(); cx = sx; cy = sy;
                    break;
                default:
                    break;
            }
        }
        return path;
    }

    private static float[] numbers(String s) {
        Matcher m = NUMBERS.matcher(s);
        java.util.List<Float> list = new java.util.ArrayList<>();
        while (m.find()) {
            list.add(Float.parseFloat(m.group()));
        }
        float[] out = new float[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = list.get(i);
        }
        return out;
    }

    private static String attr(String attrs, String name, String def) {
        Matcher m = Pattern.compile(name + "\\s*=\\s*\"([^\"]*)\"").matcher(attrs);
        return m.find() ? m.group(1) : def;
    }

    private static float floatAttr(String attrs, String name, float def) {
        String s = attr(attrs, name, null);
        if (s == null) {
            return def;
        }
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = (int) getResources().getDimension(R.dimen.spacing_xxxl) * 4;
        setMeasuredDimension(
                resolveSize(size, widthMeasureSpec),
                resolveSize(size, heightMeasureSpec));
    }
}
