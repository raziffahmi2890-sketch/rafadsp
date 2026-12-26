package com.rafaaudio.rafadsp.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafaaudio.rafadsp.audio.AudioEngineManager
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private fun bandFilterType(bandIndex: Int): Int = when (bandIndex) {
    0 -> 1 // LOW_SHELF
    4 -> 2 // HIGH_SHELF
    else -> 0 // PEAK
}

private fun safeFloat(value: Float, fallback: Float, min: Float, max: Float): Float {
    if (!value.isFinite()) return fallback
    return value.coerceIn(min, max)
}

data class ParametricBandState(
    val id: Int,
    val name: String,
    val color: Color,
    val defaultFreq: Float,
    val defaultGain: Float,
    val defaultQ: Float
)

@Composable
fun StereoAnalogVUMeter(
    leftLevelDb: Float,
    rightLevelDb: Float,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFFB300))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.radialGradient(listOf(Color.White, Color(0xFFFFB300))))
                        )
                    }
                    Text(
                        text = "ANALOG STEREO VU METER",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFD4AF37),
                        fontSize = 11.sp
                    )
                }
                Text(
                    text = "CLASS-A TUBE MONITOR",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8A94A6),
                    fontSize = 9.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AnalogVUMeter(channelName = "L", levelDb = leftLevelDb)
                }
                Box(modifier = Modifier.weight(1f)) {
                    AnalogVUMeter(channelName = "R", levelDb = rightLevelDb)
                }
            }
        }
    }
}

@Composable
fun AnalogVUMeter(
    channelName: String,
    levelDb: Float,
    modifier: Modifier = Modifier
) {
    // Smooth spring animation for needle
    val animatedLevel by animateFloatAsState(
        targetValue = levelDb,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "vuNeedleAnim"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(115.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF2A2315),
                        Color(0xFF1D180F),
                        Color(0xFF120E08)
                    )
                )
            )
            .padding(4.dp)
    ) {
        // Inner golden dial background with vintage lamp glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp))
                .background(
                    Brush.radialGradient(
                        listOf(
                            Color(0xFFFFF1C1).copy(alpha = 0.85f),
                            Color(0xFFE5C158).copy(alpha = 0.90f),
                            Color(0xFFB8860B).copy(alpha = 0.95f)
                        )
                    )
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val width = size.width
                val height = size.height

                // Pivot point for needle at bottom center
                val pivotX = width / 2f
                val pivotY = height * 1.55f
                val radius = height * 1.25f

                // Draw Scale Arcs & Tick Marks (-20 to +3 dB)
                val minDb = -20f
                val maxDb = 3f

                val ticks = listOf(-20f, -10f, -7f, -5f, -3f, -1f, 0f, 1f, 3f)

                ticks.forEach { db ->
                    val fraction = ((db - minDb) / (maxDb - minDb)).coerceIn(0f, 1f)
                    val angleDeg = -42f + fraction * 84f
                    val angleRad = Math.toRadians(angleDeg.toDouble())

                    // Tick line coordinates
                    val innerR = radius - 18f
                    val outerR = radius - 10f

                    val startX = pivotX + (innerR * sin(angleRad)).toFloat()
                    val startY = pivotY - (innerR * cos(angleRad)).toFloat()
                    val endX = pivotX + (outerR * sin(angleRad)).toFloat()
                    val endY = pivotY - (outerR * cos(angleRad)).toFloat()

                    val isRedZone = db >= 0f
                    val tickColor = if (isRedZone) Color(0xFFD32F2F) else Color(0xFF1A1A1A)
                    val strokeW = if (db == 0f || db == -20f || db == -10f) 2.dp.toPx() else 1.dp.toPx()

                    drawLine(
                        color = tickColor,
                        start = Offset(startX, startY),
                        end = Offset(endX, endY),
                        strokeWidth = strokeW
                    )
                }

                // Red Danger Zone Arc band between 0dB and +3dB
                val zeroFraction = ((0f - minDb) / (maxDb - minDb))
                val maxFraction = 1f
                val startArcAngle = -42f + zeroFraction * 84f
                val sweepArcAngle = (maxFraction - zeroFraction) * 84f

                drawArc(
                    color = Color(0xFFD32F2F).copy(alpha = 0.65f),
                    startAngle = -90f + startArcAngle,
                    sweepAngle = sweepArcAngle,
                    useCenter = false,
                    topLeft = Offset(pivotX - radius + 22f, pivotY - radius + 22f),
                    size = Size((radius - 22f) * 2f, (radius - 22f) * 2f),
                    style = Stroke(width = 4.dp.toPx())
                )

                // Draw Needle
                val needleFraction = ((animatedLevel - minDb) / (maxDb - minDb)).coerceIn(0f, 1f)
                val needleAngle = -42f + needleFraction * 84f

                rotate(degrees = needleAngle, pivot = Offset(pivotX, pivotY)) {
                    // Needle stem
                    drawLine(
                        color = Color(0xFF111111),
                        start = Offset(pivotX, pivotY),
                        end = Offset(pivotX, pivotY - radius + 12f),
                        strokeWidth = 1.5.dp.toPx()
                    )
                    // Needle tip accent
                    drawLine(
                        color = Color(0xFFD32F2F),
                        start = Offset(pivotX, pivotY - radius + 30f),
                        end = Offset(pivotX, pivotY - radius + 12f),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Pivot cap pin
                drawCircle(
                    color = Color(0xFF2C2C2C),
                    radius = 7.dp.toPx(),
                    center = Offset(pivotX, pivotY)
                )
                drawCircle(
                    color = Color(0xFFE5C158),
                    radius = 4.dp.toPx(),
                    center = Offset(pivotX, pivotY)
                )
            }

            // Labels overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                // Channel Tag
                Text(
                    text = channelName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1A1A1A),
                    fontSize = 11.sp,
                    modifier = Modifier.align(Alignment.TopStart)
                )

                // VU Meter Branding Text
                Column(
                    modifier = Modifier.align(Alignment.TopCenter),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "VU",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1A1A1A),
                        fontSize = 12.sp,
                        letterSpacing = 2.sp
                    )
                    Text(
                        text = "STEREO",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF555555),
                        fontSize = 7.sp,
                        letterSpacing = 1.sp
                    )
                }

                // dB Markings Text
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "-20", color = Color(0xFF1A1A1A), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(text = "-10", color = Color(0xFF1A1A1A), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(text = "-5", color = Color(0xFF1A1A1A), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(text = "0", color = Color(0xFF1A1A1A), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    Text(text = "+3", color = Color(0xFFD32F2F), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Glass Reflection Effect (Diagonal gradient overlay)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.35f),
                                Color.White.copy(alpha = 0.10f),
                                Color.Transparent,
                                Color.White.copy(alpha = 0.05f)
                            ),
                            start = Offset(0f, 0f),
                            end = Offset(400f, 400f)
                        )
                    )
            )
        }
    }
}

@Composable
fun EqualizerScreen(
    audioEngine: AudioEngineManager,
    modifier: Modifier = Modifier
) {
    val presets = audioEngine.availablePresets
    val currentPreset by audioEngine.currentPreset.collectAsState()
    val preampDb by audioEngine.preampDb.collectAsState()
    val isInspection = LocalInspectionMode.current

    val bands = remember {
        listOf(
            ParametricBandState(1, "Low Shelf", Color(0xFF00E5FF), 60f, 0f, 1.4f),
            ParametricBandState(2, "Low Mid", Color(0xFF00E676), 250f, 0f, 1.4f),
            ParametricBandState(3, "Mid", Color(0xFFFFEA00), 1000f, 0f, 1.4f),
            ParametricBandState(4, "High Mid", Color(0xFFFF9100), 4000f, 0f, 1.4f),
            ParametricBandState(5, "High Shelf", Color(0xFFFF1744), 12000f, 0f, 1.4f)
        )
    }

    var freqs = remember { mutableStateOf(FloatArray(5) { bands[it].defaultFreq }) }
    var gains = remember { mutableStateOf(FloatArray(5) { bands[it].defaultGain }) }
    var qFactors = remember { mutableStateOf(FloatArray(5) { bands[it].defaultQ }) }

    var selectedBandIndex by remember { mutableStateOf(0) }
    var draggedNodeIndex by remember { mutableStateOf<Int?>(null) }

    var leftVuLevel by remember { mutableStateOf(-12f) }
    var rightVuLevel by remember { mutableStateOf(-15f) }
    var lufsLevel by remember { mutableStateOf(-14.2f) }

    if (!isInspection) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(80)
                leftVuLevel = (-20f + (Math.random() * 23f).toFloat()).coerceIn(-20f, 3f)
                rightVuLevel = (-22f + (Math.random() * 24f).toFloat()).coerceIn(-20f, 3f)
                lufsLevel = (-16f + (Math.random() * 4f).toFloat()).coerceIn(-24f, -6f)
            }
        }
    }

    LaunchedEffect(currentPreset) {
        val newGains = FloatArray(5) { 0f }
        val newFreqs = FloatArray(5) { bands[it].defaultFreq }
        val newQ = FloatArray(5) { bands[it].defaultQ }
        when (currentPreset) {
            "Bass Boost" -> { newGains[0] = 6.0f; newGains[1] = 4.0f; newGains[2] = 1.0f }
            "Electronic / Horeg" -> { newGains[0] = 8.0f; newGains[1] = 5.5f; newGains[2] = 2.0f; newGains[3] = 4.5f; newGains[4] = 7.0f }
            "Rock / Pop" -> { newGains[0] = 5.0f; newGains[1] = 2.5f; newGains[2] = 0.0f; newGains[3] = 3.5f; newGains[4] = 6.0f }
            "Vocal / Acoustic" -> { newGains[0] = -1.0f; newGains[1] = 2.0f; newGains[2] = 5.0f; newGains[3] = 3.5f; newGains[4] = 1.0f }
            "Classical" -> { newGains[0] = 3.0f; newGains[1] = 1.5f; newGains[2] = 0.0f; newGains[3] = 2.0f; newGains[4] = 3.5f }
            else -> {}
        }
        gains.value = newGains
        freqs.value = newFreqs
        qFactors.value = newQ
        for (i in 0 until 5) {
            audioEngine.setBand(i, bandFilterType(i), newFreqs[i], newQ[i], newGains[i], true)
        }
    }

    val verticalScrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D10))
            .verticalScroll(verticalScrollState)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Master Dashboard Status Card (Compact Padding & Scaled Sliders)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(text = "OUTPUT UTAMA", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 10.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                        Text(text = "%.1f".format(lufsLevel), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF00E5FF))
                        Text(text = "LUFS", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8A94A6), fontSize = 10.sp, modifier = Modifier.padding(bottom = 2.dp))
                    }
                }

                Column(modifier = Modifier.width(95.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = "K", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 9.sp)
                        Text(text = "D", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 9.sp)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0xFF1E2330))
                    ) {
                        val frac = ((leftVuLevel + 20f) / 23f).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(frac)
                                .background(Brush.horizontalGradient(listOf(Color(0xFF00E5FF), Color(0xFF00E676), Color(0xFFFF5722))))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0xFF1E2330))
                    ) {
                        val frac = ((rightVuLevel + 20f) / 23f).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(frac)
                                .background(Brush.horizontalGradient(listOf(Color(0xFF00E5FF), Color(0xFF00E676), Color(0xFFFF5722))))
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(text = "PREAMP: ${"%.1f".format(preampDb)}dB", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 10.sp)
                    Slider(
                        value = safeFloat(preampDb, 0f, -12f, 12f),
                        onValueChange = { audioEngine.setPreamp(it) },
                        valueRange = -12f..12f,
                        modifier = Modifier.width(85.dp).height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                    )
                }
            }
        }

        // Stereo Analog VU Meter placed right above the 5-band Parametric EQ curve
        StereoAnalogVUMeter(
            leftLevelDb = leftVuLevel,
            rightLevelDb = rightVuLevel
        )

        // 5-Band Parametric EQ Interactive Response Canvas
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(6.dp)
            ) {
                val infiniteTransition = rememberInfiniteTransition(label = "EqSpectrumAnim")
                val phaseAnim = infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 6.28f,
                    animationSpec = infiniteRepeatable(animation = tween(2500, easing = LinearEasing)),
                    label = "eqPhase"
                )

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    for (i in 0 until 5) {
                                        val x = w * (i + 1) / 6f
                                        val y = h / 2f - (gains.value[i] / 15f) * (h * 0.4f)
                                        if (abs(offset.x - x) < 50f && abs(offset.y - y) < 50f) {
                                            draggedNodeIndex = i
                                            selectedBandIndex = i
                                            break
                                        }
                                    }
                                },
                                onDragEnd = { draggedNodeIndex = null },
                                onDragCancel = { draggedNodeIndex = null },
                                onDrag = { change, dragAmount ->
                                    draggedNodeIndex?.let { i ->
                                        val deltaGain = -dragAmount.y * 0.08f
                                        val updatedGains = gains.value.clone()
                                        updatedGains[i] = (updatedGains[i] + deltaGain).coerceIn(-15f, 15f)
                                        gains.value = updatedGains
                                        audioEngine.setBand(i, bandFilterType(i), freqs.value[i], qFactors.value[i], updatedGains[i], true)
                                    }
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height

                    for (i in 1..4) {
                        val y = h * i / 5f
                        drawLine(Color(0xFF1E2330), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                    }

                    val barCount = 40
                    val barWidth = w / barCount
                    for (i in 0 until barCount) {
                        val noise = sin(phaseAnim.value + i * 0.25f)
                        val bandImpact = abs(gains.value[(i % 5)]) / 15f
                        val barH = h * (0.15f + 0.25f * abs(noise) + 0.15f * bandImpact)
                        drawRect(
                            color = bands[i % 5].color.copy(alpha = 0.12f),
                            topLeft = Offset(i * barWidth + 1f, h - barH),
                            size = Size(barWidth - 2f, barH)
                        )
                    }

                    val path = Path()
                    val points = mutableListOf<Offset>()
                    for (px in 0..80) {
                        val x = w * px / 80f
                        var summedGain = 0f
                        val currentFreqs = freqs.value
                        val currentGains = gains.value
                        val currentQs = qFactors.value

                        for (i in 0 until 5) {
                            val nodeX = w * (i + 1) / 6f
                            val dist = abs(x - nodeX) / (w / 6f)
                            val weight = 1.0f / (1.0f + dist * dist * currentQs[i] * 2f)
                            summedGain += currentGains[i] * weight
                        }

                        val y = h / 2f - (summedGain / 15f) * (h * 0.4f)
                        points.add(Offset(x, y.coerceIn(10f, h - 10f)))
                    }

                    if (points.isNotEmpty()) {
                        path.moveTo(points[0].x, points[0].y)
                        for (p in points) {
                            path.lineTo(p.x, p.y)
                        }
                    }

                    drawPath(
                        path = path,
                        brush = Brush.horizontalGradient(bands.map { it.color }),
                        style = Stroke(width = 3.dp.toPx())
                    )

                    for (i in 0 until 5) {
                        val x = w * (i + 1) / 6f
                        val y = h / 2f - (gains.value[i] / 15f) * (h * 0.4f)
                        val isSelected = selectedBandIndex == i

                        if (isSelected) {
                            drawCircle(bands[i].color.copy(alpha = 0.4f), radius = 14.dp.toPx(), center = Offset(x, y))
                        }
                        drawCircle(bands[i].color, radius = 6.dp.toPx(), center = Offset(x, y))
                        drawCircle(Color.White, radius = 2.5.dp.toPx(), center = Offset(x, y))
                    }
                }
            }
        }

        // Active Band Parametric Tuning Controls Card
        val activeBand = bands[selectedBandIndex]
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(activeBand.color)
                        )
                        val filterTypeLabel = when (activeBand.id) {
                            1 -> "Rak Rendah (Low Shelf)"
                            5 -> "Rak Tinggi (High Shelf)"
                            else -> "Puncak (Peaking)"
                        }
                        Column {
                            Text(text = "Band ${activeBand.id} • ${activeBand.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                            Text(text = "Tipe Filter: $filterTypeLabel", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 10.sp)
                        }
                    }
                    Text(
                        text = "Gain: ${"%.1f".format(gains.value[selectedBandIndex])}dB",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = activeBand.color
                    )
                }

                // Freq Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Frekuensi: ${freqs.value[selectedBandIndex].toInt()}Hz", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 11.sp)
                    Slider(
                        value = safeFloat(freqs.value[selectedBandIndex], bands[selectedBandIndex].defaultFreq, 20f, 20000f),
                        onValueChange = { newVal ->
                            val safeFreq = safeFloat(newVal, freqs.value[selectedBandIndex], 20f, 20000f)
                            val updated = freqs.value.clone()
                            updated[selectedBandIndex] = safeFreq
                            freqs.value = updated
                            audioEngine.setBand(selectedBandIndex, bandFilterType(selectedBandIndex), safeFreq, qFactors.value[selectedBandIndex], gains.value[selectedBandIndex], true)
                        },
                        valueRange = 20f..20000f,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).height(18.dp),
                        colors = SliderDefaults.colors(thumbColor = activeBand.color, activeTrackColor = activeBand.color)
                    )
                }

                // Gain Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Gain: ${"%.1f".format(gains.value[selectedBandIndex])}dB", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 11.sp)
                    Slider(
                        value = safeFloat(gains.value[selectedBandIndex], 0f, -15f, 15f),
                        onValueChange = { newVal ->
                            val safeGain = safeFloat(newVal, gains.value[selectedBandIndex], -15f, 15f)
                            val updated = gains.value.clone()
                            updated[selectedBandIndex] = safeGain
                            gains.value = updated
                            audioEngine.setBand(selectedBandIndex, bandFilterType(selectedBandIndex), freqs.value[selectedBandIndex], qFactors.value[selectedBandIndex], safeGain, true)
                        },
                        valueRange = -15f..15f,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).height(18.dp),
                        colors = SliderDefaults.colors(thumbColor = activeBand.color, activeTrackColor = activeBand.color)
                    )
                }

                // Q Factor Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Faktor Q: ${"%.2f".format(qFactors.value[selectedBandIndex])}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 11.sp)
                    Slider(
                        value = safeFloat(qFactors.value[selectedBandIndex], bands[selectedBandIndex].defaultQ, 0.5f, 10f),
                        onValueChange = { newVal ->
                            val safeQ = safeFloat(newVal, qFactors.value[selectedBandIndex], 0.5f, 10f)
                            val updated = qFactors.value.clone()
                            updated[selectedBandIndex] = safeQ
                            qFactors.value = updated
                            audioEngine.setBand(selectedBandIndex, bandFilterType(selectedBandIndex), freqs.value[selectedBandIndex], safeQ, gains.value[selectedBandIndex], true)
                        },
                        valueRange = 0.5f..10.0f,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).height(18.dp),
                        colors = SliderDefaults.colors(thumbColor = activeBand.color, activeTrackColor = activeBand.color)
                    )
                }
            }
        }

        // Horizontal Scrollable Preset Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { preset ->
                FilterChip(
                    selected = currentPreset == preset,
                    onClick = { audioEngine.loadPreset(preset) },
                    label = { Text(preset, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color(0xFF14171F),
                        selectedContainerColor = Color(0xFF00E5FF),
                        selectedLabelColor = Color(0xFF0B0D10),
                        labelColor = Color(0xFF8A94A6)
                    )
                )
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Stereo Analog VU Meter", showBackground = true, backgroundColor = 0xFF0B0D10)
@Composable
fun StereoAnalogVUMeterPreview() {
    com.rafaaudio.rafadsp.ui.theme.RafadspTheme(darkTheme = true) {
        Box(modifier = Modifier.padding(16.dp)) {
            StereoAnalogVUMeter(leftLevelDb = -3.5f, rightLevelDb = 1.2f)
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, device = androidx.compose.ui.tooling.preview.Devices.PHONE)
@Composable
fun EqualizerScreenPreview() {
    com.rafaaudio.rafadsp.ui.theme.RafadspTheme(darkTheme = true) {
        EqualizerScreen(audioEngine = AudioEngineManager(true))
    }
}
