package com.kidsmat.app.core.ui;

import android.app.Activity;
import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.kidsmat.app.R;

/**
 * 全局「加载中 / 加载失败」遮罩。
 * <p>
 * 挂在 {@code activity_main} 的 NavHost 之上，是页面之外的一层，所以任何页面都能用同一套
 * 文案与焦点行为，不用每个 Fragment 自己画一遍空态。
 * <p>
 * 两个关键点：
 * <ul>
 *     <li><b>加载态延迟 200ms 出现</b>——本地装配通常几十毫秒就完成，立刻显示转圈只会
 *     造成一闪而过的闪烁；超过 200ms 才是孩子真的在等。</li>
 *     <li><b>遮罩期间焦点留在遮罩上</b>——可见时自己是可聚焦的，否则遥控器还能把焦点
 *     移到下面半透明的页面里，出现「看不见的选中框在乱跳」。</li>
 * </ul>
 */
public class StateOverlay extends FrameLayout {

    /** 加载态延迟显示时间（毫秒）。 */
    private static final long SHOW_DELAY_MS = 200L;
    /** 淡入淡出时长（毫秒）。 */
    private static final long FADE_MS = 140L;

    private final ProgressBar progress;
    private final TextView message;
    private final TextView hint;
    private final TextView retry;

    private boolean pending;

    public StateOverlay(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        LayoutInflater.from(context).inflate(R.layout.view_state_overlay, this, true);
        progress = findViewById(R.id.state_progress);
        message = findViewById(R.id.state_message);
        hint = findViewById(R.id.state_hint);
        retry = findViewById(R.id.state_retry);
        setClickable(true);
        setFocusable(true);
        setVisibility(GONE);
    }

    // ------------------------------------------------------------------
    // 对外：静态快捷入口（Activity 内按 id 找遮罩，找不到就静默跳过）
    // ------------------------------------------------------------------

    /** 显示「正在准备」；200ms 内被 {@link #hide(Activity)} 取消则完全不出现。 */
    public static void showLoading(Activity activity, CharSequence text) {
        StateOverlay o = find(activity);
        if (o != null) {
            o.loading(text);
        }
    }

    /** 显示错误 + 重试按钮；重试回调里通常会重跑失败的那段加载逻辑。 */
    public static void showError(Activity activity, CharSequence text, Runnable onRetry) {
        StateOverlay o = find(activity);
        if (o != null) {
            o.error(text, onRetry);
        }
    }

    /** 隐藏遮罩（先撤掉未显示的延迟任务，再淡出）。 */
    public static void hide(Activity activity) {
        StateOverlay o = find(activity);
        if (o != null) {
            o.dismiss();
        }
    }

    @Nullable
    public static StateOverlay find(@Nullable Activity activity) {
        if (activity == null) {
            return null;
        }
        View v = activity.findViewById(R.id.state_overlay);
        return v instanceof StateOverlay ? (StateOverlay) v : null;
    }

    // ------------------------------------------------------------------
    // 实例方法
    // ------------------------------------------------------------------

    private void loading(CharSequence text) {
        pending = true;
        removeCallbacks(showLoadingTask);
        postDelayed(showLoadingTask, SHOW_DELAY_MS);
        message.setText(text);
    }

    private final Runnable showLoadingTask = new Runnable() {
        @Override
        public void run() {
            if (!pending) {
                return;
            }
            progress.setVisibility(View.VISIBLE);
            hint.setVisibility(View.GONE);
            retry.setVisibility(View.GONE);
            reveal();
            // 加载期间焦点压在遮罩上，方向键不会跑到下面半透明的页面里
            requestFocus();
        }
    };

    private void error(CharSequence text, Runnable onRetry) {
        pending = false;
        removeCallbacks(showLoadingTask);
        message.setText(text);
        progress.setVisibility(View.GONE);
        hint.setVisibility(View.VISIBLE);
        retry.setVisibility(View.VISIBLE);
        retry.setOnClickListener(v -> {
            dismiss();
            if (onRetry != null) {
                onRetry.run();
            }
        });
        reveal();
        FocusUtil.requestFocusWhenReady(retry);
    }

    private void reveal() {
        if (getVisibility() != VISIBLE) {
            setAlpha(0f);
            setVisibility(VISIBLE);
        }
        animate().cancel();
        animate().alpha(1f).setDuration(FADE_MS).start();
    }

    private void dismiss() {
        pending = false;
        removeCallbacks(showLoadingTask);
        if (getVisibility() != VISIBLE) {
            return;
        }
        animate().cancel();
        animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
            setVisibility(GONE);
            // 让出焦点：页面自己的 FocusUtil 会把焦点还给首卡
            clearFocus();
        }).start();
    }

    /** 是否有可见的遮罩（自检 / 页面判断用）。 */
    public boolean isShowing() {
        return getVisibility() == VISIBLE || pending;
    }
}
