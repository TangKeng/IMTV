package com.husir.whale

import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.husir.whale.core.PerformanceTier
import com.husir.whale.model.WhaleController
import com.husir.whale.ui.WhaleApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/** 蓝鲸TV 首版唯一入口：整个首页就是一个 Compose 舞台，三态由 WhaleController 驱动。 */
class WhaleActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var controller: WhaleController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PerformanceTier.readOverride(intent)
        controller = WhaleController(scope)

        if (BuildConfig.FLAVOR == "leanback") {
            applyTvWindow()
        }

        setContentView(
            ComposeView(this).apply {
                setContent { WhaleApp(controller = controller) }
            },
        )

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // 逐级回退：VOICE -> EDIT -> HOME -> 退出。
                    if (!controller.back()) finish()
                }
            },
        )
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun applyTvWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
