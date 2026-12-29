package com.kidsmat.app.core.ui;

import android.content.Context;
import android.util.TypedValue;
import android.widget.TextView;

import androidx.annotation.DimenRes;

/**
 * 极小的视图工具：把「语义字号令牌」套到 TextView 上。
 * <p>
 * 为什么要这一层：{@code setTextSize(int)} 用的是 SP 单位且忽略 density 之外的限定符换算，
 * 而四档字号（手机 / 平板 / 720dp 大屏 / 电视）是通过 dimen 资源限定符分档的，
 * 必须先用 {@code getDimensionPixelSize} 取到当前档位的像素值，再以 PX 单位回填。
 * 直接写 {@code setTextSize(22)} 等于绕开分档，电视上字会偏小。
 */
public final class Ui {

    private Ui() {
    }

    /** 按语义字号令牌设字号（四档分档由资源限定符决定）。 */
    public static void textSize(TextView view, @DimenRes int dimenRes) {
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                view.getResources().getDimensionPixelSize(dimenRes));
    }

    /** 读当前档位的 dimens 像素值。 */
    public static int dimen(Context context, @DimenRes int dimenRes) {
        return context.getResources().getDimensionPixelSize(dimenRes);
    }
}
