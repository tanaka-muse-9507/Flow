package io.github.aedev.flow.ui.startup

import android.app.Activity
import android.os.Build
import android.os.SystemClock
import androidx.core.splashscreen.SplashScreen
import io.github.aedev.flow.R

private const val MAX_HOLD_MS = 2_500L

/**
 * The platform splash, held until the first real screen can be drawn, so a cold start goes from the
 * splash straight to content with no blank frame between. The system plays its own exit: a custom
 * exit listener makes Android hand the splash to the app's main thread, which is still busy with
 * startup, and kept the splash up for seconds longer on device. [MAX_HOLD_MS] caps the hold so a
 * stalled start can never keep the app hidden.
 */
class SplashController(
    private val activity: Activity,
) {
    @Volatile
    var contentReady: Boolean = false

    private val startedAt = SystemClock.uptimeMillis()

    fun install(splash: SplashScreen) {
        splash.setKeepOnScreenCondition { !contentReady && SystemClock.uptimeMillis() - startedAt < MAX_HOLD_MS }
    }

    /**
     * 流光启动屏恒定奶油底+定版图标,不随应用明暗主题/图标别名变:下次冷启动钉回基础
     * Starting 主题(foss 覆盖为奶油底)。旧逻辑按 tone 持久化 Dark/Black 子主题,
     * 深色主题用户冷启动即黑底巨图标。参数保留供调用方不变,不再参与选主题。
     */
    fun rememberTheme(
        @Suppress("UNUSED_PARAMETER") tone: SplashTone,
        @Suppress("UNUSED_PARAMETER") iconSuffix: String,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.splashScreen.setSplashScreenTheme(R.style.Theme_Flow_Starting)
        }
    }
}
