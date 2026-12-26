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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafaaudio.rafadsp.audio.AudioEngineManager

@Composable
fun LimiterScreen(
    audioEngine: AudioEngineManager,
    modifier: Modifier = Modifier
) {
    val limiterEnabled by audioEngine.limiterEnabled.collectAsState()
    val thresholdDb by audioEngine.limiterThresholdDb.collectAsState()
    val releaseMs by audioEngine.limiterReleaseMs.collectAsState()
    val gainReductionDb by audioEngine.gainReductionDb.collectAsState()
    val ceilingDb by audioEngine.limiterCeilingDb.collectAsState()
    val levelLeftDb by audioEngine.levelLeftDb.collectAsState()
    val levelRightDb by audioEngine.levelRightDb.collectAsState()
    val levelLufsDb by audioEngine.levelLufsDb.collectAsState()
    val effectiveLimitDb = minOf(thresholdDb, ceilingDb)

    // Interactive draggable marker point input level in dB (-48f to 0f)
    var markerInputDb by remember { mutableStateOf(-12f) }
    var isDraggingMarker by remember { mutableStateOf(false) }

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
                        text = "Limiter Brickwall Peak",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFFFFF),
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (limiterEnabled) "AKTIF — Pembatasan puncak sampel" else "NONAKTIF",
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
                    val thresholdX = dbToX(thresholdDb)
                    val thresholdY = dbToY(thresholdDb)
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
                        // Transfer function: below threshold = 1:1, above threshold = limited at min(threshold, ceiling)
                        val outDb = if (inDb <= thresholdDb) inDb else thresholdDb
                        val limitedOutDb = minOf(outDb, ceilingDb)
                        val x = dbToX(inDb)
                        val y = dbToY(limitedOutDb)
                        if (i == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
                    }

                    // Ceiling reference line
                    val ceilingY = dbToY(ceilingDb.coerceIn(minDb, maxDb))
                    drawLine(
                        color = Color(0xFFFF5722).copy(alpha = 0.7f),
                        start = Offset(0f, ceilingY),
                        end = Offset(w, ceilingY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashedEffect
                    )

                    drawPath(
                        path = curvePath,
                        color = Color(0xFF00E5FF),
                        style = Stroke(width = 3.dp.toPx())
                    )

                    // 5. Interactive Draggable Marker Point
                    val markerOutDb = minOf(markerInputDb, effectiveLimitDb)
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
                            minOf(markerInputDb, thresholdDb, ceilingDb)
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
                        text = "%.2f dB".format(gainReductionDb),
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
                    val currentGr = gainReductionDb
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

        // Live Output Level Meter (RMS L/R + combined)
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
                    Text(text = "LEVEL OUTPUT (RMS)", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 11.sp)
                    Text(
                        text = if (levelLufsDb > -100f) "%.1f dBFS".format(levelLufsDb) else "-- dBFS",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF),
                        fontSize = 13.sp
                    )
                }
                OutputLevelBar(label = "L", levelDb = levelLeftDb)
                OutputLevelBar(label = "R", levelDb = levelRightDb)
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
                        Text(text = "%.1f dBFS".format(ceilingDb), color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Slider(
                        value = ceilingDb,
                        onValueChange = { audioEngine.setLimiterCeiling(it) },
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
                        Text(text = "%.1f dB".format(thresholdDb), color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Slider(
                        value = thresholdDb,
                        onValueChange = { audioEngine.setLimiterThreshold(it) },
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
                        Text(text = "%.0f ms".format(releaseMs), color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Slider(
                        value = releaseMs,
                        onValueChange = { audioEngine.setLimiterRelease(it) },
                        valueRange = 5.0f..500.0f,
                        modifier = Modifier.height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                    )
                }
            }
        }
    }
}

@Composable
private fun OutputLevelBar(
    label: String,
    levelDb: Float
) {
    val fraction = ((levelDb + 60f) / 60f).coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF8A94A6),
            fontSize = 11.sp
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(12.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF1E2330))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF00E5FF), Color(0xFF00E676), Color(0xFFFFC107))
                        )
                    )
            )
        }
        Text(
            text = if (levelDb > -100f) "%.1f".format(levelDb) else "--",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF00E5FF),
            fontSize = 10.sp
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, device = androidx.compose.ui.tooling.preview.Devices.PHONE)
@Composable
fun LimiterScreenPreview() {
    com.rafaaudio.rafadsp.ui.theme.RafadspTheme(darkTheme = true) {
        LimiterScreen(audioEngine = AudioEngineManager(true))
    }
}
