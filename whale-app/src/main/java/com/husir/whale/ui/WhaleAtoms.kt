package com.husir.whale.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 通用胶囊按钮：遥控器 OK / 手机点击都能触发；焦点态用薄荷色描边表达。 */
@Composable
fun WhalePill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .height(52.dp)
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.07f))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) WhaleColors.Mint.copy(alpha = 0.95f) else Color.White.copy(alpha = 0.14f),
                shape = shape,
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.let {
            it()
            Spacer(Modifier.width(10.dp))
        }
        BasicText(
            text = text,
            style = TextStyle(
                color = WhaleColors.Text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

/** 结果提示条：明确标注 mock 数据，避免被误认为真实搜索。 */
@Composable
fun NoticeLine(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(WhaleColors.Cyan.copy(alpha = 0.10f))
            .border(1.dp, WhaleColors.Cyan.copy(alpha = 0.25f), shape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BoxDot(WhaleColors.Mint)
        Spacer(Modifier.width(8.dp))
        BasicText(
            text = text,
            style = TextStyle(color = WhaleColors.Muted, fontSize = 13.sp, lineHeight = 18.sp),
        )
    }
}

@Composable
private fun BoxDot(color: Color) {
    androidx.compose.foundation.Canvas(Modifier.width(7.dp).height(7.dp)) {
        drawCircle(color = color)
    }
}
