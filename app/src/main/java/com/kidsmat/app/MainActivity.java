package com.kidsmat.app;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

/**
 * 全局唯一 Activity，作为 NavHost 宿主。
 * <p>
 * 针对 Android TV 大屏（遥控器）适配：
 * <ul>
 *     <li>横屏 + 沉浸式全屏，隐藏状态栏/导航栏；</li>
 *     <li>返回键由 NavController 接管（defaultNavHost），首页处返回即退出；</li>
 *     <li>确定键兜底触发当前焦点控件点击（部分遥控器不产生 KeyEvent 转点击）；</li>
 *     <li>切后台时持久化难度自适应状态，保证重启后延续。</li>
 * </ul>
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        enterImmersiveMode();
        // 初始化全局依赖（引擎 + 存储），提前完成难度状态恢复
        AppGraph.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        enterImmersiveMode();
    }

    @Override
    protected void onPause() {
        super.onPause();
        AppGraph.get(this).persistDifficulty();
    }

    /** 隐藏状态栏与导航栏，避免电视上出现与业务无关的系统 UI。 */
    private void enterImmersiveMode() {
        Window window = getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        if (controller != null) {
            controller.hide(WindowInsetsCompat.Type.statusBars()
                    | WindowInsetsCompat.Type.navigationBars());
            controller.setSystemBarsBehavior(
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    /** 部分电视遥控器按键需在此兜底；焦点导航本身由系统 DPAD 机制完成。 */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            View focused = getCurrentFocus();
            if (focused != null && focused.isClickable()) {
                focused.performClick();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }
}
