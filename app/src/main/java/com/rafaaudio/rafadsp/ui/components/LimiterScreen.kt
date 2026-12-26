package com.rafaaudio.rafadsp.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafaaudio.rafadsp.audio.AudioEngineManager
import kotlinx.coroutines.delay
import kotlin.math.abs

private fun safeFloat(value: Float, fallback: Float, min: Float, max: Float): Float {
    if (!value.isFinite()) return fallback
    return value.coerceIn(min, max)
}

@Composable
fun LimiterScreen(
    audioEngine: AudioEngineManager,
    modifier: Modifier = Modifier
) {
    val limiterEnabled by audioEngine.limiterEnabled.collectAsState()
    val thresholdDb by audioEngine.limiterThresholdDb.collectAsState()
    val releaseMs by audioEngine.limiterReleaseMs.collectAsState()
    val gainReductionDb by audioEngine.gainReductionDb.collectAsState()
    val isInspection = LocalInspectionMode.current

    var ceilingDb by remember { mutableStateOf(-0.1f) }
    var simGainReduction by remember { mutableStateOf(0f) }
    
    // Interactive draggable marker point input level in dB (-48f to 0f)
    var markerInputDb by remember { mutableStateOf(-12f) }
    var isDraggingMarker by remember { mutableStateOf(false) }

    if (!isInspection) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(60)
                simGainReduction = if (limiterEnabled) (-6f * Math.random().toFloat()).coerceIn(-12f, 0f) else 0f
            }
        }
    }

    val verticalScrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .verticalScroll(verticalScrollState)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Master Bypass & Status Header Card (Compact)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Limiter Brickwall True-Peak",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFFFFF),
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (limiterEnabled) "AKTIF — Perlindungan puncak antar-sampel" else "NONAKTIF",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (limiterEnabled) Color(0xFF00E676) else Color(0xFFFF5722),
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = limiterEnabled,
                    onCheckedChange = { audioEngine.setLimiterEnabled(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF0B0D10),
                        checkedTrackColor = Color(0xFF00E5FF)
                    )
                )
            }
        }

        // Interactive Transfer Function Curve Canvas Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    isDraggingMarker = true
                                    val w = size.width.toFloat()
                                    val fraction = (offset.x / w).coerceIn(0f, 1f)
                                    markerInputDb = -48f + fraction * 48f
                                },
                                onDragEnd = { isDraggingMarker = false },
                                onDragCancel = { isDraggingMarker = false },
                                onDrag = { change, dragAmount ->
                                    val w = size.width.toFloat()
                                    val fraction = (change.position.x / w).coerceIn(0f, 1f)
                                    markerInputDb = -48f + fraction * 48f
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val minDb = -48f
                    val maxDb = 0f
                    val dbRange = maxDb - minDb // 48 dB

                    fun dbToX(db: Float): Float {
                        return ((db - minDb) / dbRange) * w
                    }

                    fun dbToY(db: Float): Float {
                        // 0 dB is at top (y = 0), minDb (-48) is at bottom (y = h)
                        return h - ((db - minDb) / dbRange) * h
                    }

                    // 1. Background Grid (horizontal & vertical grid lines)
                    val gridSteps = listOf(-36f, -24f, -12f, 0f)
                    for (db in gridSteps) {
                        val x = dbToX(db)
                        val y = dbToY(db)
                        // Vertical grid line
                        drawLine(
                            color = Color(0xFF1E2330),
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = 1.dp.toPx()
                        )
                        // Horizontal grid line
                        drawLine(
                            color = Color(0xFF1E2330),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // 2. Diagonal Input/Output Reference Line (y = x, 1:1 line)
                    drawLine(
                        color = Color(0xFF374151),
                        start = Offset(0f, h),
                        end = Offset(w, 0f),
                        strokeWidth = 1.5.dp.toPx()
                    )

                    // 3. Dashed Yellow Crosshair / Threshold Lines
                    val safeThreshold = safeFloat(thresholdDb, -0.5f, minDb, maxDb)
                    val thresholdX = dbToX(safeThreshold)
                    val thresholdY = dbToY(safeThreshold)
                    val dashedEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)

                    // Vertical dashed line at threshold
                    drawLine(
                        color = Color(0xFFFFC107).copy(alpha = 0.7f),
                        start = Offset(thresholdX, 0f),
                        end = Offset(thresholdX, h),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashedEffect
                    )

                    // Horizontal dashed line at threshold/ceiling intersection
                    drawLine(
                        color = Color(0xFFFFC107).copy(alpha = 0.7f),
                        start = Offset(0f, thresholdY),
                        end = Offset(w, thresholdY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashedEffect
                    )

                    // 4. Cyan Response Curve reflecting the threshold setting
                    val curvePath = Path()
                    val stepCount = 100
                    for (i in 0..stepCount) {
                        val fraction = i.toFloat() / stepCount
                        val inDb = minDb + fraction * dbRange
                        // Transfer function: below threshold = 1:1 (outDb = inDb), above threshold = limited at thresholdDb (or ceilingDb)
                        val outDb = if (inDb <= safeThreshold) inDb else safeThreshold
                        val x = dbToX(inDb)
                        val y = dbToY(outDb)
                        if (i == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
                    }

                    drawPath(
                        path = curvePath,
                        color = Color(0xFF00E5FF),
                        style = Stroke(width = 3.dp.toPx())
                    )

                    // 5. Interactive Draggable Marker Point
                    val markerOutDb = if (markerInputDb <= safeThreshold) markerInputDb else safeThreshold
                    val markerX = dbToX(markerInputDb)
                    val markerY = dbToY(markerOutDb)

                    // Crosshair lines from marker to axes
                    drawLine(
                        color = Color(0xFF00E5FF).copy(alpha = 0.4f),
                        start = Offset(markerX, markerY),
                        end = Offset(markerX, h),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashedEffect
                    )
                    drawLine(
                        color = Color(0xFF00E5FF).copy(alpha = 0.4f),
                        start = Offset(markerX, markerY),
                        end = Offset(0f, markerY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashedEffect
                    )

                    // Marker outer glow / pulsing circle
                    drawCircle(
                        color = Color(0xFF00E5FF).copy(alpha = 0.3f),
                        radius = 12.dp.toPx(),
                        center = Offset(markerX, markerY)
                    )
                    // Marker solid center
                    drawCircle(
                        color = Color(0xFF00E5FF),
                        radius = 6.dp.toPx(),
                        center = Offset(markerX, markerY)
                    )
                    drawCircle(
                        color = Color(0xFF0B0D10),
                        radius = 3.dp.toPx(),
                        center = Offset(markerX, markerY)
                    )
                }

                // Overlay labels on top of Canvas
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FUNGSI TRANSFER (I/O)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8A94A6),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "IN: %.1f dB | OUT: %.1f dB".format(
                            markerInputDb,
                            if (markerInputDb <= safeFloat(thresholdDb, -0.5f, -48f, 0f)) markerInputDb else safeFloat(thresholdDb, -0.5f, -48f, 0f)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF00E5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Live Gain Reduction Level Meter
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "REDUKSI PENGUATAN (GR)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 11.sp)
                    Text(
                        text = "%.2f dB".format(safeFloat(if (isInspection) gainReductionDb else simGainReduction, 0f, -120f, 0f)),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFF5722),
                        fontSize = 13.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF1E2330)),
                    contentAlignment = Alignment.CenterStart
                ) {
                    val currentGr = safeFloat(if (isInspection) gainReductionDb else simGainReduction, 0f, -120f, 0f)
                    val fraction = (kotlin.math.abs(currentGr) / 12f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF00E5FF), Color(0xFFFFC107), Color(0xFFFF5722))
                                )
                            )
                    )
                }
            }
        }

        // Limiter Dials (Ceiling, Threshold, Release) - Compact & Scaled
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "DINAMIKA & PARAMETER LIMITER",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8A94A6),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )

                // Ceiling
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Batas Output (Ceiling)", fontWeight = FontWeight.Bold, color = Color(0xFFFFFFFF), fontSize = 12.sp)
                        Text(text = "%.1f dBFS".format(safeFloat(ceilingDb, -0.1f, -6f, 0f)), color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Slider(
                        value = safeFloat(ceilingDb, -0.1f, -6f, 0f),
                        onValueChange = { ceilingDb = safeFloat(it, ceilingDb, -6f, 0f) },
                        valueRange = -6.0f..0.0f,
                        modifier = Modifier.height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                    )
                }

                // Threshold
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Ambang Batas (Threshold)", fontWeight = FontWeight.Bold, color = Color(0xFFFFFFFF), fontSize = 12.sp)
                        Text(text = "%.1f dB".format(safeFloat(thresholdDb, -0.5f, -24f, 0f)), color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Slider(
                        value = safeFloat(thresholdDb, -0.5f, -24f, 0f),
                        onValueChange = { audioEngine.setLimiterThreshold(safeFloat(it, thresholdDb, -24f, 0f)) },
                        valueRange = -24.0f..0.0f,
                        modifier = Modifier.height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                    )
                }

                // Release
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Waktu Lepas (Release)", fontWeight = FontWeight.Bold, color = Color(0xFFFFFFFF), fontSize = 12.sp)
                        Text(text = "%.0f ms".format(safeFloat(releaseMs, 50f, 5f, 500f)), color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Slider(
                        value = safeFloat(releaseMs, 50f, 5f, 500f),
                        onValueChange = { audioEngine.setLimiterRelease(safeFloat(it, releaseMs, 5f, 500f)) },
                        valueRange = 5.0f..500.0f,
                        modifier = Modifier.height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                    )
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, device = androidx.compose.ui.tooling.preview.Devices.PHONE)
@Composable
fun LimiterScreenPreview() {
    com.rafaaudio.rafadsp.ui.theme.RafadspTheme(darkTheme = true) {
        LimiterScreen(audioEngine = AudioEngineManager(true))
    }
}
