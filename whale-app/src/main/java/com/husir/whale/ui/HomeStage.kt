package com.husir.whale.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.husir.whale.core.holdGesture
import com.husir.whale.core.rememberHoldDetector
import com.husir.whale.model.WhaleController

/** 三态中的第一态：炫彩背景 + 居中蓝鲸。长按蓝鲸（触摸/遥控器 OK）进入编辑态。 */
@Composable
fun HomeStage(
    controller: WhaleController,
    reduceMotion: Boolean,
    holdMs: Int,
) {
    val focusRequester = remember { FocusRequester() }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hold = rememberHoldDetector(holdMs) { controller.onWhaleLongPress() }
    val progress by hold.progress.asState()
    var showTapHint by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(60)
        focusRequester.requestFocus()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val whaleSize = minOf(maxWidth * 0.30f, maxHeight * 0.50f)

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 40.dp, top = 32.dp),
        ) {
            BasicText(
                text = "蓝鲸TV",
                style = TextStyle(
                    brush = Brush.horizontalGradient(listOf(WhaleColors.Mint, WhaleColors.Cyan, WhaleColors.Pink)),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                ),
            )
            Spacer(Modifier.height(6.dp))
            BasicText(
                text = "BLUE WHALE TV · 0.1 原型",
                style = TextStyle(color = WhaleColors.Muted, fontSize = 12.sp, letterSpacing = 3.sp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .focusRequester(focusRequester)
                .focusable(interactionSource = interaction)
                .holdGesture(hold) { showTapHint = true },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(whaleSize * 1.30f),
                contentAlignment = Alignment.Center,
            ) {
                if (focused) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(2.dp, WhaleColors.Mint.copy(alpha = 0.30f), CircleShape),
                    )
                }
                HoldRing(progress = progress, diameter = whaleSize * 1.14f)
                WhaleMascot(modifier = Modifier.size(whaleSize), reduceMotion = reduceMotion)
            }

            Spacer(Modifier.height(20.dp))
            BasicText(
                text = "蓝鲸TV",
                style = TextStyle(
                    color = WhaleColors.Text,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 4.sp,
                    textAlign = TextAlign.Center,
                ),
            )
            Spacer(Modifier.height(10.dp))
            BasicText(
                text = if (showTapHint) "按住别松手：0.6 秒后进入搜索" else "长按蓝鲸，说出你想看的",
                style = TextStyle(
                    color = if (showTapHint) WhaleColors.Mint else WhaleColors.Muted,
                    fontSize = 16.sp,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                ),
            )
        }

        BasicText(
            text = "遥控器：长按 OK　·　手机：长按蓝鲸",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 30.dp),
            style = TextStyle(color = WhaleColors.Muted.copy(alpha = 0.75f), fontSize = 13.sp),
        )
    }
}

/** 长按进度环：0.6 秒内扫满一圈，松手立即回退，长按判定完全可见。 */
@Composable
private fun HoldRing(progress: Float, diameter: Dp) {
    Canvas(Modifier.size(diameter)) {
        val stroke = 3.dp.toPx()
        if (progress <= 0.001f) {
            drawCircle(
                color = WhaleColors.Mint.copy(alpha = 0.08f),
                radius = size.minDimension / 2f - stroke,
                style = Stroke(width = stroke),
            )
            return@Canvas
        }
        drawCircle(
            color = WhaleColors.Mint.copy(alpha = 0.12f),
            radius = size.minDimension / 2f - stroke,
            style = Stroke(width = stroke),
        )
        drawArc(
            brush = Brush.sweepGradient(
                listOf(WhaleColors.Mint, WhaleColors.Cyan, WhaleColors.Pink, WhaleColors.Mint),
            ),
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            topLeft = Offset(stroke, stroke),
            size = Size(size.width - stroke * 2f, size.height - stroke * 2f),
            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
