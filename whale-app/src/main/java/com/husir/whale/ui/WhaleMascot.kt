package com.husir.whale.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import kotlin.math.cos
import kotlin.math.sin

/**
 * 首页主视觉：戴耳机的卡通蓝鲸，全部用 Canvas 画，不依赖位图资源。
 * 低配设备关掉呼吸动画，并少画一层外发光。
 */
@Composable
fun WhaleMascot(modifier: Modifier = Modifier, reduceMotion: Boolean) {
    if (reduceMotion) {
        Canvas(modifier) { drawWhale(pulse = 1f, lightEffects = false) }
    } else {
        val transition = rememberInfiniteTransition(label = "whaleBreath")
        val pulse by transition.animateFloat(
            initialValue = 0.985f,
            targetValue = 1.015f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "whalePulse",
        )
        Canvas(modifier) { drawWhale(pulse = pulse, lightEffects = true) }
    }
}

private fun DrawScope.drawWhale(pulse: Float, lightEffects: Boolean) {
    val w = size.width
    val h = size.height
    val unit = minOf(w, h)
    val center = Offset(w * 0.5f, h * 0.52f)

    if (lightEffects) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(WhaleColors.Cyan.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.58f),
                radius = unit * 0.56f,
            ),
            radius = unit * 0.56f,
            center = Offset(w * 0.5f, h * 0.58f),
        )
    }

    scale(pulse, pulse, pivot = center) {
        // 尾鳍（先画，被身体压住交接处）
        val tail = Path().apply {
            moveTo(w * 0.815f, h * 0.545f)
            cubicTo(w * 0.885f, h * 0.505f, w * 0.945f, h * 0.445f, w * 0.985f, h * 0.375f)
            cubicTo(w * 0.955f, h * 0.465f, w * 0.925f, h * 0.505f, w * 0.875f, h * 0.545f)
            cubicTo(w * 0.925f, h * 0.585f, w * 0.955f, h * 0.635f, w * 0.985f, h * 0.725f)
            cubicTo(w * 0.935f, h * 0.695f, w * 0.875f, h * 0.655f, w * 0.815f, h * 0.615f)
            close()
        }
        drawPath(
            path = tail,
            brush = Brush.linearGradient(
                colors = listOf(WhaleColors.Blue, WhaleColors.DeepBlue),
                start = Offset(w * 0.80f, h * 0.40f),
                end = Offset(w * 0.99f, h * 0.72f),
            ),
        )

        // 身体
        val body = Path().apply {
            moveTo(w * 0.135f, h * 0.555f)
            cubicTo(w * 0.135f, h * 0.325f, w * 0.325f, h * 0.225f, w * 0.545f, h * 0.235f)
            cubicTo(w * 0.775f, h * 0.245f, w * 0.865f, h * 0.425f, w * 0.855f, h * 0.575f)
            cubicTo(w * 0.845f, h * 0.735f, w * 0.675f, h * 0.805f, w * 0.485f, h * 0.790f)
            cubicTo(w * 0.295f, h * 0.775f, w * 0.135f, h * 0.715f, w * 0.135f, h * 0.555f)
            close()
        }
        drawPath(
            path = body,
            brush = Brush.verticalGradient(
                colors = listOf(WhaleColors.Cyan, WhaleColors.Blue, Color(0xFF2C5BD8)),
                startY = h * 0.22f,
                endY = h * 0.82f,
            ),
        )

        // 肚皮
        drawOval(
            color = Color.White.copy(alpha = 0.18f),
            topLeft = Offset(w * 0.245f, h * 0.545f),
            size = Size(w * 0.47f, h * 0.245f),
        )

        // 胸鳍
        drawOval(
            color = WhaleColors.DeepBlue.copy(alpha = 0.75f),
            topLeft = Offset(w * 0.315f, h * 0.665f),
            size = Size(w * 0.22f, h * 0.10f),
        )

        // 眼睛
        drawCircle(color = Color.White, radius = unit * 0.056f, center = Offset(w * 0.335f, h * 0.495f))
        drawCircle(color = WhaleColors.Night, radius = unit * 0.030f, center = Offset(w * 0.348f, h * 0.500f))
        drawCircle(
            color = Color.White.copy(alpha = 0.92f),
            radius = unit * 0.011f,
            center = Offset(w * 0.338f, h * 0.486f),
        )

        // 腮红
        drawCircle(color = WhaleColors.Pink.copy(alpha = 0.30f), radius = unit * 0.045f, center = Offset(w * 0.262f, h * 0.600f))

        // 嘴
        val mouth = Path().apply {
            moveTo(w * 0.275f, h * 0.618f)
            quadraticBezierTo(w * 0.365f, h * 0.685f, w * 0.455f, h * 0.628f)
        }
        drawPath(
            path = mouth,
            color = WhaleColors.Night.copy(alpha = 0.55f),
            style = Stroke(width = unit * 0.018f, cap = StrokeCap.Round),
        )

        // 耳机头梁
        val bandRadius = unit * 0.40f
        val bandCenter = Offset(w * 0.5f, h * 0.565f)
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(WhaleColors.Pink, WhaleColors.Violet),
                start = Offset(w * 0.12f, h * 0.20f),
                end = Offset(w * 0.88f, h * 0.42f),
            ),
            startAngle = 197f,
            sweepAngle = 146f,
            useCenter = false,
            topLeft = Offset(bandCenter.x - bandRadius, bandCenter.y - bandRadius),
            size = Size(bandRadius * 2f, bandRadius * 2f),
            style = Stroke(width = unit * 0.068f, cap = StrokeCap.Round),
        )

        // 左右耳罩
        val cupW = unit * 0.15f
        val cupH = unit * 0.22f
        val left = Offset(w * 0.5f + bandRadius * cos(197.0 * Math.PI / 180.0).toFloat(), h * 0.565f + bandRadius * sin(197.0 * Math.PI / 180.0).toFloat())
        val rightAngle = 343.0
        val right = Offset(
            w * 0.5f + bandRadius * cos(rightAngle * Math.PI / 180.0).toFloat(),
            h * 0.565f + bandRadius * sin(rightAngle * Math.PI / 180.0).toFloat(),
        )
        drawCup(left, cupW, cupH, -11f)
        drawCup(right, cupW, cupH, 11f)
    }
}

private fun DrawScope.drawCup(center: Offset, width: Float, height: Float, angle: Float) {
    rotate(degrees = angle, pivot = center) {
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(WhaleColors.Pink, WhaleColors.Violet),
                start = center.copy(x = center.x - width, y = center.y - height),
                end = center.copy(x = center.x + width, y = center.y + height),
            ),
            topLeft = Offset(center.x - width / 2f, center.y - height / 2f),
            size = Size(width, height),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(width * 0.45f),
        )
        drawCircle(
            color = WhaleColors.Night.copy(alpha = 0.35f),
            radius = width * 0.22f,
            center = center,
        )
    }
}
