package com.husir.whale.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable
fun MicIcon(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val u = minOf(w, h)
        val capsuleW = u * 0.26f
        val capsuleH = u * 0.42f
        drawRoundRect(
            color = color,
            topLeft = Offset((w - capsuleW) / 2f, h * 0.10f),
            size = Size(capsuleW, capsuleH),
            cornerRadius = CornerRadius(capsuleW / 2f),
        )
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w / 2f - u * 0.225f, h * 0.30f),
            size = Size(u * 0.45f, u * 0.36f),
            style = Stroke(width = u * 0.055f, cap = StrokeCap.Round),
        )
        drawLine(
            color = color,
            start = Offset(w / 2f, h * 0.66f),
            end = Offset(w / 2f, h * 0.82f),
            strokeWidth = u * 0.055f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(w / 2f - u * 0.13f, h * 0.86f),
            end = Offset(w / 2f + u * 0.13f, h * 0.86f),
            strokeWidth = u * 0.055f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun SearchIcon(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val u = minOf(size.width, size.height)
        val radius = u * 0.30f
        val center = Offset(u * 0.44f, u * 0.44f)
        drawCircle(color = color, radius = radius, center = center, style = Stroke(width = u * 0.09f))
        drawLine(
            color = color,
            start = Offset(center.x + radius * 0.72f, center.y + radius * 0.72f),
            end = Offset(u * 0.90f, u * 0.90f),
            strokeWidth = u * 0.09f,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun SettingsIcon(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val u = minOf(size.width, size.height)
        val stroke = u * 0.075f
        val rows = listOf(0.26f to 0.34f, 0.50f to 0.66f, 0.74f to 0.44f)
        rows.forEach { (y, knob) ->
            drawLine(
                color = color.copy(alpha = 0.85f),
                start = Offset(u * 0.12f, u * y),
                end = Offset(u * 0.88f, u * y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawCircle(color = color, radius = u * 0.10f, center = Offset(u * knob, u * y))
        }
    }
}

@Composable
fun ChevronIcon(modifier: Modifier = Modifier, color: Color) {
    Canvas(modifier) {
        val u = minOf(size.width, size.height)
        drawLine(
            color = color,
            start = Offset(u * 0.36f, u * 0.28f),
            end = Offset(u * 0.62f, u * 0.50f),
            strokeWidth = u * 0.09f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(u * 0.62f, u * 0.50f),
            end = Offset(u * 0.36f, u * 0.72f),
            strokeWidth = u * 0.09f,
            cap = StrokeCap.Round,
        )
    }
}
