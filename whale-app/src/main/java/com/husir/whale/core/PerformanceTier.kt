package com.husir.whale.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent

/**
 * 动效性能档位。电视盒子普遍是 2GB 内存 / 4 核 A53，装饰性动画必须能降级：
 * 低配判定后关掉无限循环动画（炫彩背景改为静态合成、蓝鲸停止呼吸、聆听波纹改为静态）。
 *
 * 判定依据与 :app 的 GlowTier 保持一致：低内存标记、物理内存 < 1.5GB、核心数 <= 2。
 * 另外支持 `adb shell am start ... --ez whale_reduce_motion true` 强制打开，方便在高端设备上验收降级路径。
 */
object PerformanceTier {

    const val EXTRA_REDUCE_MOTION = "whale_reduce_motion"

    private const val LOW_MEM_BYTES = 1536L * 1024 * 1024

    private var override: Boolean? = null
    private var cached: Boolean? = null

    fun readOverride(intent: Intent?) {
        if (intent != null && intent.hasExtra(EXTRA_REDUCE_MOTION)) {
            override = intent.getBooleanExtra(EXTRA_REDUCE_MOTION, false)
        }
    }

    fun isReduceMotion(context: Context): Boolean {
        override?.let { return it }
        cached?.let { return it }
        val low = detectLowEnd(context.applicationContext)
        cached = low
        return low
    }

    private fun detectLowEnd(context: Context): Boolean {
        if (Runtime.getRuntime().availableProcessors() <= 2) return true
        return try {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return false
            if (manager.isLowRamDevice) return true
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            info.totalMem in 1 until LOW_MEM_BYTES
        } catch (ignored: Throwable) {
            // 系统服务异常时按高配处理，避免把整站动效误关。
            false
        }
    }
}
