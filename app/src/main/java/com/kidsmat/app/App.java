package com.kidsmat.app;

import android.app.Application;

import com.kidsmat.app.core.tts.TtsManager;
import com.kidsmat.app.core.ui.ScreenConfig;

/**
 * 全局 Application：负责启动期初始化屏幕分级器等全局单例依赖。
 */
public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        ScreenConfig.init(this);
        // 接线层在这里初始化，而不是等 MainActivity：语言字典的装配要跑 14 个 assets JSON，
        // 越早开始，孩子点进拼音/英语/识字时越不需要等（见 AppGraph#startPreload）
        AppGraph.get(this);
        // 语音预热：提前初始化本地 TTS 引擎并预取 token，避免第一句欢迎语卡在网络超时。
        // warmUp 内部只做后台初始化，不发声、不阻塞启动。
        TtsManager.get(this).warmUp();
        if (BuildConfig.DEBUG) {
            runSelfTest();
        }
    }

    /**
     * debug 构建下跑语言模块地基自检，结果只打日志（{@code adb logcat -s P0SelfTest}）。
     * <p>
     * 用反射而不是直接调用：{@code P0SelfTest} 只存在于 {@code src/debug}，
     * release 编译时该类不存在，直接引用会导致 release 编译失败。
     */
    private void runSelfTest() {
        try {
            Class.forName("com.kidsmat.app.P0SelfTest")
                    .getMethod("run", android.content.Context.class)
                    .invoke(null, this);
        } catch (Throwable ignored) {
            // release 包不含自检类，或自检自身异常，均不影响应用启动
        }
    }
}
