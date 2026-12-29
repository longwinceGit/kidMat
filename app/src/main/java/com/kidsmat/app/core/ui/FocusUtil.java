package com.kidsmat.app.core.ui;

import android.view.View;

/**
 * TV 焦点工具。
 * <p>
 * 电视端没有触摸，「页面没有焦点」等于整个应用卡死——方向键不动、确定键没反应。
 * 进页面时主动聚焦本身不难，难的是时机：
 * <ul>
 *     <li>{@code onCreateView} 里直接 {@code requestFocus()} 一定失败，视图还没挂窗口；</li>
 *     <li>只 {@code post()} 一次也不稳——从返回栈恢复页面时，那一帧窗口焦点尚未就绪；</li>
 *     <li>Fragment 的 view 被复用（未重建）时，系统不一定把焦点还给子控件。</li>
 * </ul>
 * 这里把「立即 + 下一帧 + 挂载回调 + 200ms 兜底」四种时机一起试，任一次成功即可。
 */
public final class FocusUtil {

    private FocusUtil() {
    }

    /**
     * 尽量把焦点交给 target（多次重试，成功即停）。
     * <p>
     * 每次都「强制」而不是「只在没人拿焦点时才设」：进页面时框架会先把焦点
     * 给布局里第一个可聚焦控件（首页就是右上角家长胶囊），如果看到「已经有人
     * 拿着焦点」就放弃，焦点永远停在胶囊上，而胶囊只有长按才有反应。
     */
    public static void requestFocusWhenReady(final View target) {
        if (target == null) {
            return;
        }
        final Runnable focus = new Runnable() {
            @Override
            public void run() {
                if (target.isAttachedToWindow() && !target.isFocused()) {
                    target.requestFocus();
                }
            }
        };
        focus.run();
        target.post(focus);
        target.postDelayed(focus, 200);
        target.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                v.removeOnAttachStateChangeListener(this);
                v.post(focus);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                // 无需处理
            }
        });
    }

    /** 当前视图子树里是否已有焦点控件。 */
    public static boolean hasFocus(View root) {
        return root != null && root.findFocus() != null;
    }
}
