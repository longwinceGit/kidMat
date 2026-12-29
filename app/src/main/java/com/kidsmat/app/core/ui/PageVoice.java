package com.kidsmat.app.core.ui;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.kidsmat.app.core.tts.TtsManager;

/**
 * 页面级语音收尾。
 * <p>
 * <b>为什么需要这一层</b>：带转场动画的导航里，两个页面会短暂共存——
 * 新页面 {@code onViewCreated} 先播欢迎语，旧页面的 {@code onDestroyView}
 * 要等退出动画跑完才执行。如果旧页面在 onDestroyView 里无条件停播，
 * 就会把新页面刚开口的那一句掐掉。真机首次要联网合成（2~5 秒），
 * 动画早就结束了，于是表现成「进入四个乐园完全没有语音」。
 * <p>
 * 所以停播必须带归属：{@link TtsManager#stopPage(Object)} 只在当前这条播报
 * 确实属于本页面时才停。另外这里用 {@link Fragment#getContext()} 而不是
 * {@code requireContext()}——onDestroyView 阶段 Fragment 有可能已经 detach，
 * require 版本会抛 {@code IllegalStateException} 直接闪退。
 */
public final class PageVoice {

    private PageVoice() {
    }

    /**
     * 离开页面时调用（onDestroyView / onPause）。
     *
     * @param fragment 当前页面；已销毁或未附加时安全跳过
     */
    public static void stop(@Nullable Fragment fragment) {
        if (fragment == null) {
            return;
        }
        Context context = fragment.getContext();
        if (context == null) {
            // 已经 detach：没有播报归属可停，TtsManager 是 App 级单例，不需要释放
            return;
        }
        TtsManager.get(context).stopPage(fragment);
    }
}
