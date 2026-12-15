package com.husir.whale.core

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 长按判定器：触摸与遥控器 OK 共用同一份计时与进度。
 *
 * - 按下即开始把 [progress] 从 0 线性推到 1，达到阈值立即回调；松手早于阈值则归零（可取消）。
 * - UI 用 [progress] 画环形进度，让「长按多久生效」可见。
 * - 触发后进度停在 1，等松手再归零，避免动画被打断。
 */
class HoldDetector internal constructor(
    private val scope: CoroutineScope,
    val thresholdMs: Int,
    private val onTriggered: () -> Unit,
) {

    val progress = Animatable(0f)

    private var job: Job? = null
    private var triggered = false

    fun press() {
        if (job != null) return
        triggered = false
        job = scope.launch {
            progress.animateTo(1f, tween(durationMillis = thresholdMs, easing = LinearEasing))
            triggered = true
            onTriggered()
        }
    }

    fun release() {
        val active = job
        job = null
        active?.cancel()
        if (triggered) {
            triggered = false
            scope.launch { progress.snapTo(0f) }
        } else {
            scope.launch { progress.animateTo(0f, tween(durationMillis = 140)) }
        }
    }
}

@Composable
fun rememberHoldDetector(thresholdMs: Int, onTriggered: () -> Unit): HoldDetector {
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(onTriggered)
    return remember(thresholdMs) {
        HoldDetector(scope, thresholdMs) { current() }
    }
}

/**
 * 触摸 + D-pad 的长按手势。短按（未达阈值即松手）回调 [onClick]，用于提示「长按试试」。
 * 只在按下/抬起时收发事件，不拦截其它按键，方向键导航不受影响。
 */
@Composable
fun Modifier.holdGesture(detector: HoldDetector, onClick: () -> Unit = {}): Modifier {
    val currentClick by rememberUpdatedState(onClick)
    return this
        .pointerInput(detector) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                detector.press()
                val up = waitForUpOrCancellation()
                detector.release()
                if (up != null && up.uptimeMillis - down.uptimeMillis < detector.thresholdMs) {
                    currentClick()
                }
            }
        }
        .onPreviewKeyEvent { event ->
            val activate = event.key == Key.DirectionCenter ||
                event.key == Key.Enter ||
                event.key == Key.NumPadEnter ||
                event.key == Key.Spacebar
            if (!activate) return@onPreviewKeyEvent false
            when (event.type) {
                KeyEventType.KeyDown -> {
                    if (event.nativeKeyEvent.repeatCount == 0) {
                        detector.press()
                    } else {
                        // 长按过程中系统持续下发重复事件，忽略但不放行，避免焦点跑走。
                        if (detector.progress.value <= 0f) return@onPreviewKeyEvent false
                    }
                    true
                }

                KeyEventType.KeyUp -> {
                    val completed = detector.progress.value >= 0.99f
                    detector.release()
                    if (!completed) currentClick()
                    true
                }

                else -> false
            }
        }
}
