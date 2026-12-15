package com.husir.whale.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 首页炫彩背景：深色渐变底 + 三团缓慢漂移的彩色光斑 + 底部压暗。
 * 低配设备（[reduceMotion]）只画一帧静态合成，不再驱动无限动画。
 */
@Composable
fun AuroraBackground(reduceMotion: Boolean, modifier: Modifier = Modifier) {
    if (reduceMotion) {
        Canvas(modifier.fillMaxSize()) { drawBackdrop(0.28f, reduceMotion = true) }
    } else {
        val transition = rememberInfiniteTransition(label = "aurora")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 28000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "auroraPhase",
        )
        Canvas(modifier.fillMaxSize()) { drawBackdrop(phase, reduceMotion = false) }
    }
}

private fun DrawScope.drawBackdrop(phase: Float, reduceMotion: Boolean) {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(WhaleColors.Night, WhaleColors.DeepBlue, WhaleColors.Indigo),
        ),
    )

    val w = size.width
    val h = size.height
    val unit = minOf(w, h)
    val angle = phase * 2.0 * PI
    val sway = if (reduceMotion) 0.0 else 0.5

    drawBlob(
        center = Offset(
            x = w * (0.22f + (sway * sin(angle)).toFloat()),
            y = h * (0.26f + (sway * 0.6 * cos(angle)).toFloat()),
        ),
        radius = unit * 0.62f,
        color = WhaleColors.Cyan.copy(alpha = 0.20f),
    )
    drawBlob(
        center = Offset(
            x = w * (0.78f - (sway * 0.7 * cos(angle * 0.8)).toFloat()),
            y = h * (0.24f + (sway * sin(angle * 1.3)).toFloat()),
        ),
        radius = unit * 0.58f,
        color = WhaleColors.Violet.copy(alpha = 0.22f),
    )
    drawBlob(
        center = Offset(
            x = w * (0.52f + (sway * 0.9 * sin(angle * 0.6 + 1.2)).toFloat()),
            y = h * (0.86f + (sway * 0.3 * cos(angle)).toFloat()),
        ),
        radius = unit * 0.72f,
        color = WhaleColors.Pink.copy(alpha = 0.14f),
    )

    // 底部压暗，保证提示文字与结果列表可读。
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, WhaleColors.Night.copy(alpha = 0.88f)),
            startY = h * 0.48f,
            endY = h,
        ),
    )
}

private fun DrawScope.drawBlob(center: Offset, radius: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color, Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}
