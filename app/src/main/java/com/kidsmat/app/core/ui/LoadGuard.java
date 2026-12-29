package com.kidsmat.app.core.ui;

import android.app.Activity;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.kidsmat.app.R;

/**
 * 页面内容加载的「错误边界」。
 * <p>
 * 三个语言仓库在 assets 解析失败时直接抛 {@code IllegalStateException}
 * （见 {@code PinyinRepository} 构造），以前这一路会冒到主线程把 App 打死——
 * 孩子看到的是「一点就闪退」，家长也拿不到任何提示。
 * <p>
 * 用法：把「取仓库 + 建视图」的那段包进来。成功什么也不做；失败弹全局遮罩 +
 * 重试按钮，重试就是把这段再跑一遍。这不是兜底业务逻辑，只是把崩溃换成
 * 一句人话加一个可继续操作的出口。
 */
public final class LoadGuard {

    private static final String TAG = "LoadGuard";

    private LoadGuard() {
    }

    /**
     * 执行一段可能因数据缺失而失败的 UI 构建逻辑。
     *
     * @param fragment 当前页面（用于取 Activity 与判断是否还活着）
     * @param block    取数据 + 建视图
     * @return true 表示成功；false 表示已显示错误遮罩
     */
    public static boolean run(@Nullable Fragment fragment, @NonNull Runnable block) {
        if (fragment == null || !fragment.isAdded() || fragment.getView() == null) {
            return false;
        }
        try {
            block.run();
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "页面内容加载失败，已转为错误页", e);
            Activity activity = fragment.getActivity();
            if (activity == null) {
                return false;
            }
            hideOnLeave(fragment, activity);
            StateOverlay.showError(activity, activity.getString(R.string.state_load_failed),
                    () -> run(fragment, block));
            return false;
        }
    }

    /**
     * 页面销毁时收起遮罩。
     * <p>
     * 遮罩挂在 Activity 上、不在页面视图树里，页面走掉不会自动消失，
     * 于是失败过的页面一返回，错误遮罩还盖在新页面上——看起来就是「点哪里都没反应」。
     * 重试按钮同理：页面已经销毁，再点会去跑一段操作 null 视图的代码，直接闪退。
     */
    private static void hideOnLeave(@NonNull Fragment fragment, @NonNull Activity activity) {
        try {
            fragment.getViewLifecycleOwner().getLifecycle().addObserver(
                    new androidx.lifecycle.LifecycleEventObserver() {
                        @Override
                        public void onStateChanged(@NonNull androidx.lifecycle.LifecycleOwner source,
                                                   @NonNull androidx.lifecycle.Lifecycle.Event event) {
                            if (event == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) {
                                source.getLifecycle().removeObserver(this);
                                StateOverlay.hide(activity);
                            }
                        }
                    });
        } catch (IllegalStateException ignored) {
            // 视图生命周期已结束（页面刚被销毁），无需再挂监听
        }
    }
}
