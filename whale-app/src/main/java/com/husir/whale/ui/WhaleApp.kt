package com.husir.whale.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.husir.whale.core.PerformanceTier
import com.husir.whale.model.WhaleController
import com.husir.whale.model.WhaleMode

/** 长按阈值：0.6s，触摸与遥控器一致。 */
private const val HOLD_MS = 600

@Composable
fun WhaleApp(controller: WhaleController) {
    val state = controller.state
    val context = LocalContext.current
    val reduceMotion = remember(context) { PerformanceTier.isReduceMotion(context) }
    val motionMs = if (reduceMotion) 140 else 320

    Box(
        Modifier
            .fillMaxSize()
            .background(WhaleColors.Night)
            // 点击空白：回到蓝鲸待机。子元素（入口、编辑框、结果行、按钮）会消费点击，不会误触。
            .then(
                if (state.mode != WhaleMode.HOME || state.menuOpen) {
                    Modifier.pointerInput(Unit) { detectTapGestures(onTap = { controller.back() }) }
                } else {
                    Modifier
                },
            ),
    ) {
        AuroraBackground(reduceMotion = reduceMotion)

        AnimatedContent(
            targetState = state.mode,
            transitionSpec = {
                (
                    (fadeIn(tween(motionMs)) +
                        scaleIn(initialScale = 0.92f, animationSpec = tween(motionMs))) togetherWith
                        (fadeOut(tween(motionMs / 2)) +
                            scaleOut(targetScale = 1.05f, animationSpec = tween(motionMs)))
                    ).using(SizeTransform(clip = false))
            },
            contentAlignment = Alignment.Center,
            label = "whaleStage",
        ) { mode ->
            when (mode) {
                WhaleMode.HOME -> HomeStage(controller, state, reduceMotion, HOLD_MS)
                WhaleMode.EDIT -> EditStage(controller, state, HOLD_MS)
                WhaleMode.VOICE -> VoiceStage(controller, state, reduceMotion)
            }
        }

        if (reduceMotion) {
            BasicText(
                text = "性能模式 · 动效已降级",
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 34.dp, end = 32.dp),
                style = TextStyle(
                    brush = Brush.horizontalGradient(listOf(WhaleColors.Muted, WhaleColors.Cyan)),
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                ),
            )
        }
    }
}
