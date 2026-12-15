package com.husir.whale.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.husir.whale.core.holdGesture
import com.husir.whale.core.rememberHoldDetector
import com.husir.whale.model.MockVideo
import com.husir.whale.model.WhaleController
import com.husir.whale.model.WhaleUiState
import kotlinx.coroutines.delay

/**
 * 第二态：居中文本编辑框（语音图标在框内右侧）。
 * - 触摸：点框输入；长按语音图标进入语音态。
 * - 遥控：OK 输入（弹出系统输入法），↓ 到搜索按钮，→ 在光标结尾时跳到语音图标。
 */
@Composable
fun EditStage(
    controller: WhaleController,
    state: WhaleUiState,
    holdMs: Int,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val fieldFocus = remember { FocusRequester() }
    val micFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val firstResultFocus = remember { FocusRequester() }
    val micInteraction = remember { MutableInteractionSource() }
    val micFocused by micInteraction.collectIsFocusedAsState()
    val hold = rememberHoldDetector(holdMs) { controller.onMicLongPress() }
    val progress by hold.progress.asState()
    var hint by remember { mutableStateOf<String?>(null) }

    var value by remember {
        mutableStateOf(TextFieldValue(state.query, TextRange(state.query.length)))
    }
    // 语音指令回填关键词时同步输入框（输入框自身不成为唯一数据源）。
    LaunchedEffect(state.query) {
        if (value.text != state.query) {
            value = TextFieldValue(state.query, TextRange(state.query.length))
        }
    }
    LaunchedEffect(Unit) {
        // 进入编辑态先聚焦麦克风，不自动弹输入法：电视上输入法会盖住整屏，
        // 也拿不到长按事件；需要打字时再按 → 或点击输入框。
        delay(180)
        micFocus.requestFocus()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val contentWidth = minOf(maxWidth * 0.78f, 780.dp)
        val resultsMaxHeight = maxHeight * 0.36f

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .width(contentWidth),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text = "想看点什么呢？",
                style = TextStyle(
                    brush = Brush.horizontalGradient(listOf(WhaleColors.Cyan, WhaleColors.Mint)),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                ),
            )
            Spacer(Modifier.height(20.dp))

            val boxShape = RoundedCornerShape(34.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .clip(boxShape)
                    .background(Color.White.copy(alpha = 0.09f))
                    .border(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                WhaleColors.Cyan.copy(alpha = 0.65f),
                                WhaleColors.Violet.copy(alpha = 0.55f),
                                WhaleColors.Pink.copy(alpha = 0.45f),
                            ),
                        ),
                        shape = boxShape,
                    )
                    // 点框体 = 聚焦输入框。用 pointerInput 而不是 clickable，
                    // 避免框体自己变成一个没有视觉反馈的焦点停靠点。
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { fieldFocus.requestFocus() })
                    }
                    .padding(start = 26.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.text.isEmpty()) {
                        BasicText(
                            text = "输入片名、演员或类型",
                            style = TextStyle(color = WhaleColors.Muted.copy(alpha = 0.8f), fontSize = 19.sp),
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = { updated ->
                            value = updated
                            controller.onQueryChange(updated.text)
                            hint = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(fieldFocus)
                            .onPreviewKeyEvent { event ->
                                val atEnd = value.selection.collapsed && value.selection.end == value.text.length
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight && atEnd) {
                                    micFocus.requestFocus()
                                    true
                                } else {
                                    false
                                }
                            },
                        textStyle = TextStyle(color = WhaleColors.Text, fontSize = 20.sp),
                        singleLine = true,
                        cursorBrush = SolidColor(WhaleColors.Cyan),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                controller.submitSearch()
                                keyboard?.hide()
                            },
                        ),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                inner()
                            }
                        },
                    )
                }

                Spacer(Modifier.width(8.dp))

                // 语音图标：长按进入语音态，短按给提示；焦点态画薄荷色圆环。
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(
                            if (micFocused) {
                                Brush.linearGradient(listOf(WhaleColors.Cyan.copy(alpha = 0.35f), WhaleColors.Violet.copy(alpha = 0.35f)))
                            } else {
                                Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.06f)))
                            },
                        )
                        .border(
                            width = if (micFocused) 2.dp else 1.dp,
                            color = if (micFocused) WhaleColors.Mint.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.18f),
                            shape = CircleShape,
                        )
                        .focusRequester(micFocus)
                        .focusable(interactionSource = micInteraction)
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                                fieldFocus.requestFocus()
                                true
                            } else {
                                false
                            }
                        }
                        .holdGesture(hold) { hint = "长按麦克风，进入语音交互" },
                    contentAlignment = Alignment.Center,
                ) {
                    if (progress > 0.001f) {
                        androidx.compose.foundation.Canvas(Modifier.size(52.dp)) {
                            drawArc(
                                color = WhaleColors.Mint,
                                startAngle = -90f,
                                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                                useCenter = false,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(
                                    width = 3.dp.toPx(),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                ),
                            )
                        }
                    }
                    MicIcon(
                        modifier = Modifier.size(24.dp),
                        color = if (micFocused) WhaleColors.Mint else WhaleColors.Text,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                WhalePill(
                    text = "搜索",
                    focusRequester = searchFocus,
                    leading = { SearchIcon(Modifier.size(18.dp), WhaleColors.Cyan) },
                    onClick = {
                        controller.submitSearch()
                        keyboard?.hide()
                    },
                )
                Spacer(Modifier.width(18.dp))
                BasicText(
                    text = hint ?: "长按框内麦克风说话　·　返回键回首页",
                    style = TextStyle(color = WhaleColors.Muted, fontSize = 13.sp),
                )
            }

            if (state.notice != null) {
                Spacer(Modifier.height(16.dp))
                NoticeLine(text = state.notice)
            }

            val results = state.results
            if (!results.isNullOrEmpty()) {
                Spacer(Modifier.height(16.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = resultsMaxHeight),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(results) { index, video ->
                        ResultRow(
                            video = video,
                            modifier = if (index == 0) Modifier.focusRequester(firstResultFocus) else Modifier,
                            onClick = { controller.onPick(video) },
                        )
                    }
                }
                LaunchedEffect(results.first().title) {
                    delay(120)
                    firstResultFocus.requestFocus()
                }
            }
        }
    }
}

@Composable
private fun ResultRow(
    video: MockVideo,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f))
            .border(
                width = 1.dp,
                color = if (focused) WhaleColors.Cyan.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                shape = shape,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(
                text = video.title,
                style = TextStyle(
                    color = WhaleColors.Text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = "${video.year} · ${video.subtitle} · ${video.length}",
                style = TextStyle(color = WhaleColors.Muted, fontSize = 12.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = "★ ${video.rating}",
            style = TextStyle(color = WhaleColors.Mint, fontSize = 14.sp, fontWeight = FontWeight.Medium),
        )
        Spacer(Modifier.width(14.dp))
        BasicText(
            text = video.tags.firstOrNull().orEmpty(),
            style = TextStyle(color = WhaleColors.Cyan.copy(alpha = 0.9f), fontSize = 12.sp),
        )
    }
}
