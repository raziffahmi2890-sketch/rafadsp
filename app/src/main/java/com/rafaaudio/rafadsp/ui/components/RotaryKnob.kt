package com.rafaaudio.rafadsp.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.*

/**
 * Rotary Knob DAW-Style yang stabil dan presisi.
 */
@Composable
fun RotaryKnob(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    knobColor: Color = Color(0xFF00E5FF)
) {
    val size = 48.dp
    
    Canvas(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    val center = Offset(size.toPx() / 2f, size.toPx() / 2f)
                    val dx = change.position.x - center.x
                    val dy = change.position.y - center.y
                    
                    // Sudut absolut: 0 derajat di posisi jam 12, berputar searah jarum jam
                    var degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                    if (degrees < 0) degrees += 360f
                    
                    // Range operasional knob (dari jam 7 sampai jam 5)
                    val clampedAngle = degrees.coerceIn(60f, 300f)
                    val fraction = (clampedAngle - 60f) / 240f
                    
                    val newValue = range.start + (fraction * (range.endInclusive - range.start))
                    onValueChange(newValue.coerceIn(range.start, range.endInclusive))
                }
            }
    ) {
        val strokeWidth = 4.dp.toPx()
        val arcRadius = (size.toPx() / 2f) - strokeWidth

        // Track latar belakang (Abu-abu DAW)
        drawArc(
            color = Color(0xFF1E2330),
            startAngle = 150f,
            sweepAngle = 240f,
            useCenter = false,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        // Indikator Nilai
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
