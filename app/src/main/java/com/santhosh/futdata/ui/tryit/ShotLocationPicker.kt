package com.santhosh.futdata.ui.tryit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.santhosh.futdata.ui.theme.LimeAccent

private const val PITCH_LENGTH = 120f
private const val PITCH_WIDTH = 80f
private const val HALF_PITCH_START = 60f

/**
 * Half-pitch, attacking goal at top, in the same orientation as the player
 * shot map. Taps are converted to StatsBomb coordinates (x in [60,120],
 * y in [0,80]) and reported via [onTap]; the caller owns [x]/[y] state so
 * this composable can be reused anywhere a shot location needs to be picked.
 */
@Composable
fun ShotLocationPicker(
    x: Float?,
    y: Float?,
    onTap: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(PITCH_WIDTH / (PITCH_LENGTH - HALF_PITCH_START))
            .clipToBounds()
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val scale = size.width / PITCH_WIDTH
                    val sbY = (offset.x / scale).coerceIn(0f, PITCH_WIDTH)
                    val sbX = (PITCH_LENGTH - offset.y / scale).coerceIn(HALF_PITCH_START, PITCH_LENGTH)
                    onTap(sbX, sbY)
                }
            }
    ) {
        drawHalfPitchLines(lineColor)
        if (x != null && y != null) {
            val scale = size.width / PITCH_WIDTH
            drawCircle(
                color = LimeAccent,
                radius = 8.dp.toPx(),
                center = Offset(y * scale, (PITCH_LENGTH - x) * scale)
            )
        }
    }
}

private fun DrawScope.drawHalfPitchLines(color: Color) {
    val scale = size.width / PITCH_WIDTH
    val stroke = 1.5.dp.toPx()

    drawRect(color = color, topLeft = Offset.Zero, size = size, style = Stroke(stroke))
    drawRect(
        color = color,
        topLeft = Offset(18f * scale, 0f),
        size = Size(44f * scale, 18f * scale),
        style = Stroke(stroke)
    )
    drawRect(
        color = color,
        topLeft = Offset(30f * scale, 0f),
        size = Size(20f * scale, 6f * scale),
        style = Stroke(stroke)
    )
    drawLine(
        color = color,
        start = Offset(36f * scale, 0f),
        end = Offset(44f * scale, 0f),
        strokeWidth = stroke * 2
    )
    val centerX = 40f * scale
    val centerY = size.height
    val radius = 9.15f * scale
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(centerX - radius, centerY - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(stroke)
    )
}
