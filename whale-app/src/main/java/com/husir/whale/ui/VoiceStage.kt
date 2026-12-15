package com.husir.whale.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.husir.whale.model.VoiceCommand
import com.husir.whale.model.VoicePhase
import com.husir.whale.model.WhaleController
import com.husir.whale.model.WhaleUiState
import kotlinx.coroutines.delay

/**
 * 第三态：蓝鲸变形为「正在聆听」的形态。
 * 首版没有真实语音引擎，用状态机模拟聆听 -> 识别 -> 指令响应，
 * 两个内置指令（搜索 / 设置）都只做 mock 反馈。
 */
@Composable
fun VoiceStage(
    controller: WhaleController,
    state: WhaleUiState,
    reduceMotion: Boolean,
) {
    val listening = state.voicePhase == VoicePhase.LISTENING
    val recognized = state.voicePhase == VoicePhase.RECOGNIZED
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(state.voicePhase) {
        if (state.voicePhase == VoicePhase.RECOGNIZED) {
            delay(200)
            searchFocus.requestFocus()
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val whaleSize = minOf(maxWidth * 0.26f, maxHeight * 0.32f)

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text = when {
                    listening -> "正在聆听…"
                    recognized -> "我听到了"
                    else -> "语音交互"
                },
                style = TextStyle(
                    brush = Brush.horizontalGradient(listOf(WhaleColors.Cyan, WhaleColors.Pink)),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                ),
            )
            Spacer(Modifier.height(14.dp))

            ListeningWhale(
                whaleSize = whaleSize,
                listening = listening,
                reduceMotion = reduceMotion,
                onTap = { controller.restartListening() },
            )

            BasicText(
                text = if (recognized && state.recognizedText.isNotEmpty()) {
                    "「${state.recognizedText}」"
                } else {
                    "模拟识别中，请稍候…"
                },
                style = TextStyle(
                    color = WhaleColors.Text.copy(alpha = 0.92f),
                    fontSize = 19.sp,
                    textAlign = TextAlign.Center,
                ),
            )
            Spacer(Modifier.height(6.dp))
            BasicText(
                text = "内置指令（mock）：搜索 / 设置",
                style = TextStyle(color = WhaleColors.Muted, fontSize = 12.sp, letterSpacing = 1.sp),
            )

            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                WhalePill(
                    text = "搜索",
                    focusRequester = searchFocus,
                    leading = { SearchIcon(Modifier.size(18.dp), WhaleColors.Cyan) },
                    onClick = { controller.onVoiceCommand(VoiceCommand.SEARCH) },
                )
                WhalePill(
                    text = "设置",
                    leading = { SettingsIcon(Modifier.size(18.dp), WhaleColors.Mint) },
                    onClick = { controller.onVoiceCommand(VoiceCommand.SETTINGS) },
                )
            }

            state.voiceReply?.let { reply ->
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, WhaleColors.Mint.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = reply,
                        style = TextStyle(
                            color = WhaleColors.Text.copy(alpha = 0.9f),
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                        ),
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            BasicText(
                text = "返回键 / 点击空白 回到蓝鲸待机",
                style = TextStyle(color = WhaleColors.Muted.copy(alpha = 0.8f), fontSize = 13.sp),
            )
        }
    }
}

/** 聆听形态：蓝鲸本体 + 向外扩散的声波圈；点一下可重新聆听。 */
@Composable
private fun ListeningWhale(
    whaleSize: Dp,
    listening: Boolean,
    reduceMotion: Boolean,
    onTap: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(whaleSize * 1.55f)
            .pointerInput(Unit) { detectTapGestures(onTap = { onTap() }) },
        contentAlignment = Alignment.Center,
    ) {
        if (listening && !reduceMotion) {
            val transition = rememberInfiniteTransition(label = "whaleListen")
            val pulse by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "listenPulse",
            )
            Canvas(Modifier.fillMaxSize()) {
                val maxRadius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                listOf(0f, 0.33f, 0.66f).forEach { offset ->
                    val p = (pulse + offset) % 1f
                    drawCircle(
                        color = WhaleColors.Cyan.copy(alpha = 0.22f * (1f - p)),
                        radius = maxRadius * (0.50f + 0.50f * p),
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }
        WhaleMascot(modifier = Modifier.size(whaleSize), reduceMotion = reduceMotion)
    }
}
