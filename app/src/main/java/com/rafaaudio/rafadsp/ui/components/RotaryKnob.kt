package com.rafaaudio.rafadsp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.*

/**
 * Komponen Rotary Knob profesional ala DAW.
 */
@Composable
fun RotaryKnob(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    knobColor: Color = Color(0xFF00E5FF)
) {
    var angle by remember { mutableStateOf(0f) }

    // Ukuran knob proporsional dengan layar
    val size = 56.dp
    
    Canvas(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    val center = Offset(size.toPx() / 2f, size.toPx() / 2f)
                    val angleOffset = atan2(change.position.y - center.y, change.position.x - center.x)
                    val newAngle = Math.toDegrees(angleOffset.toDouble()).toFloat() + 90f
                    
                    val fraction = (newAngle + 120f) / 300f
                    val newValue = range.start + (fraction * (range.endInclusive - range.start))
                    onValueChange(newValue.coerceIn(range.start, range.endInclusive))
                }
            }
    ) {
        val radius = size.toPx() / 2f - 4.dp.toPx()
        val center = Offset(size.toPx() / 2f, size.toPx() / 2f)
        val strokeWidth = 5.dp.toPx()


        // Track latar belakang
        drawArc(
            color = Color(0xFF1E2330),
            startAngle = 150f,
            sweepAngle = 240f,
            useCenter = false,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        // Indikator nilai
        val progress = ((value - range.start) / (range.endInclusive - range.start)) * 240f
        drawArc(
            color = knobColor,
            startAngle = 150f,
            sweepAngle = progress,
            useCenter = false,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}
