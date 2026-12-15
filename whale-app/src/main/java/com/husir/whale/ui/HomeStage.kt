package com.husir.whale.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.husir.whale.core.holdGesture
import com.husir.whale.core.rememberHoldDetector
import com.husir.whale.model.WhaleController
import com.husir.whale.model.WhaleUiState
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/**
 * 第一态：炫彩背景 + 居中蓝鲸。
 *
 * 长按蓝鲸（触摸或遥控 OK）后蓝鲸跳一下，随后左右弹出「搜索」「语音」两个圆形入口，
 * 菜单常驻。遥控把焦点移到左/右入口即触发变形；手机点按入口触发；菜单展开时
 * 从蓝鲸向左/右滑动也能触发。
 */
@Composable
fun HomeStage(
    controller: WhaleController,
    state: WhaleUiState,
    reduceMotion: Boolean,
    holdMs: Int,
) {
    val focusRequester = remember { FocusRequester() }
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val hold = rememberHoldDetector(holdMs) { controller.onWhaleLongPress() }
    val progress by hold.progress.asState()
    var showTapHint by remember { mutableStateOf(false) }
    val menuOpen = state.menuOpen

    LaunchedEffect(Unit) {
        delay(60)
        focusRequester.requestFocus()
    }
    // 菜单展开/收起都把焦点交回蓝鲸，避免焦点停在已失效的入口上。
    LaunchedEffect(menuOpen) {
        delay(30)
        focusRequester.requestFocus()
    }

    // 长按完成后的“跳跃”：0 -> 1 走一遍 sin 曲线，落回原位。
    val hop = remember { Animatable(0f) }
    LaunchedEffect(menuOpen, reduceMotion) {
        if (menuOpen && !reduceMotion) {
            hop.snapTo(0f)
            hop.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
        } else {
            hop.snapTo(0f)
        }
    }
    val hopOffset: Dp = 16.dp * (-sin(hop.value * PI).toFloat())

    val menu by animateFloatAsState(
        targetValue = if (menuOpen) 1f else 0f,
        animationSpec = if (reduceMotion) {
            tween(durationMillis = 0)
        } else {
            spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "whaleMenu",
    )

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val whaleSize = minOf(maxWidth * 0.30f, maxHeight * 0.42f)
        val iconSize = minOf(maxOf(whaleSize * 0.36f, 58.dp), 86.dp)
        val radius = whaleSize * 0.58f + iconSize * 0.62f
        val stageWidth = maxOf(whaleSize * 1.34f, (radius + iconSize * 0.55f) * 2f)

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
                modifier = Modifier.size(stageWidth, whaleSize * 1.40f),
                contentAlignment = Alignment.Center,
            ) {
                if (focused) {
                    Box(
                        modifier = Modifier
                            .size(whaleSize * 1.28f)
                            .border(2.dp, WhaleColors.Mint.copy(alpha = 0.30f), CircleShape),
                    )
                }
                HoldRing(progress = progress, diameter = whaleSize * 1.12f)

                Box(modifier = Modifier.offset(y = hopOffset)) {
                    WhaleMascot(
                        modifier = Modifier
                            .size(whaleSize)
                            .pointerInput(menuOpen) {
                                if (!menuOpen) return@pointerInput
                                var total = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { total = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        total += dragAmount
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        val threshold = 48.dp.toPx()
                                        when {
                                            total > threshold -> controller.onSearchEntry()
                                            total < -threshold -> controller.onVoiceEntry()
                                        }
                                    },
                                )
                            },
                        reduceMotion = reduceMotion,
                    )
                }

                // 左侧：搜索入口
                MenuEntry(
                    label = "搜索",
                    iconColor = WhaleColors.Cyan,
                    menuProgress = menu,
                    enabled = menuOpen,
                    iconSize = iconSize,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(x = radius * menu * -1f),
                    onTrigger = { controller.onSearchEntry() },
                ) {
                    SearchIcon(Modifier.size(iconSize * 0.42f), WhaleColors.Cyan)
                }

                // 右侧：语音入口（独立路径）
                MenuEntry(
                    label = "语音",
                    iconColor = WhaleColors.Pink,
                    menuProgress = menu,
                    enabled = menuOpen,
                    iconSize = iconSize,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(x = radius * menu),
                    onTrigger = { controller.onVoiceEntry() },
                ) {
                    MicIcon(Modifier.size(iconSize * 0.42f), WhaleColors.Pink)
                }
            }

            Spacer(Modifier.height(14.dp))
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
                text = when {
                    menuOpen -> if (showTapHint) "已展开：选一个入口" else "← 搜索　·　语音 →"
                    showTapHint -> "按住别松手：0.6 秒后展开入口"
                    else -> "长按蓝鲸，说出你想看的"
                },
                style = TextStyle(
                    color = if (menuOpen || showTapHint) WhaleColors.Mint else WhaleColors.Muted,
                    fontSize = 16.sp,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                ),
            )
            if (menuOpen) {
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = "遥控器左右移动焦点，或点按圆形图标",
                    style = TextStyle(
                        color = WhaleColors.Muted.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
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

/**
 * 左右两个圆形入口：TV 焦点进入即触发变形，手机点按触发。
 * 用 [menuProgress] 做弹出/收回的位移、缩放与透明度。
 */
@Composable
private fun MenuEntry(
    label: String,
    iconColor: Color,
    menuProgress: Float,
    enabled: Boolean,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    onTrigger: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()

    Column(
        modifier = modifier.graphicsLayer {
            alpha = menuProgress.coerceIn(0f, 1f)
            scaleX = 0.55f + 0.45f * menuProgress
            scaleY = 0.55f + 0.45f * menuProgress
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(iconSize)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            iconColor.copy(alpha = 0.22f),
                            WhaleColors.Violet.copy(alpha = 0.18f),
                        ),
                    ),
                )
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) WhaleColors.Mint else iconColor.copy(alpha = 0.55f),
                    shape = CircleShape,
                )
                // 焦点一进入就变形；触摸点按同样触发。
                .onFocusChanged { if (it.isFocused) onTrigger() }
                .clickable(
                    enabled = enabled,
                    interactionSource = interaction,
                    indication = null,
                    onClick = onTrigger,
                ),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        Spacer(Modifier.height(6.dp))
        BasicText(
            text = label,
            style = TextStyle(
                color = if (focused) WhaleColors.Mint else WhaleColors.Muted,
                fontSize = 13.sp,
                letterSpacing = 1.sp,
            ),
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
