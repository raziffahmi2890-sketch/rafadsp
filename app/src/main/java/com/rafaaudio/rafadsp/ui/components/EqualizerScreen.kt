package com.rafaaudio.rafadsp.ui.components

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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafaaudio.rafadsp.audio.AudioEngineManager
import kotlin.math.abs

private fun Float.safeRange(min: Float, max: Float, fallback: Float = 0f): Float =
    if (isFinite()) coerceIn(min, max) else fallback

private fun Float.safeFraction(): Float =
    if (isFinite()) coerceIn(0f, 1f) else 0f

data class ParametricBandState(
    val id: Int,
    val name: String,
    val color: Color,
    val defaultFreq: Float,
    val defaultGain: Float,
    val defaultQ: Float
)

@Composable
fun EqualizerScreen(
    audioEngine: AudioEngineManager,
    modifier: Modifier = Modifier
) {
    val presets = audioEngine.availablePresets
    val currentPreset by audioEngine.currentPreset.collectAsState()
    val preampDb by audioEngine.preampDb.collectAsState()
    val freqs by audioEngine.bandFreqs.collectAsState()
    val gains by audioEngine.bandGains.collectAsState()
    val qFactors by audioEngine.bandQs.collectAsState()

    val leftVuLevel by audioEngine.leftLevelDb.collectAsState()
    val rightVuLevel by audioEngine.rightLevelDb.collectAsState()
    val lufsLevel by audioEngine.lufsLevel.collectAsState()
    val meterAvailable by audioEngine.meterAvailable.collectAsState()
    val safePreampDb = preampDb.safeRange(-12f, 12f)

    val bands = remember {
        listOf(
            ParametricBandState(1, "Low Shelf", Color(0xFF00E5FF), 60f, 0f, 1.4f),
            ParametricBandState(2, "Low Mid", Color(0xFF00E676), 250f, 0f, 1.4f),
            ParametricBandState(3, "Mid", Color(0xFFFFEA00), 1000f, 0f, 1.4f),
            ParametricBandState(4, "High Mid", Color(0xFFFF9100), 4000f, 0f, 1.4f),
            ParametricBandState(5, "High Shelf", Color(0xFFFF1744), 12000f, 0f, 1.4f)
        )
    }

    var selectedBandIndex by remember { mutableStateOf(0) }
    var draggedNodeIndex by remember { mutableStateOf<Int?>(null) }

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
                        Text(
                            text = if (meterAvailable) "%.1f".format(lufsLevel) else "--",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00E5FF)
                        )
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
                        val frac = ((leftVuLevel + 20f) / 23f).safeFraction()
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
                        val frac = ((rightVuLevel + 20f) / 23f).safeFraction()
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(frac)
                                .background(Brush.horizontalGradient(listOf(Color(0xFF00E5FF), Color(0xFF00E676), Color(0xFFFF5722))))
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(text = "PREAMP: ${"%.1f".format(safePreampDb)}dB", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 10.sp)
                    Slider(
                        value = safePreampDb,
                        onValueChange = { audioEngine.setPreamp(it) },
                        valueRange = -12f..12f,
                        modifier = Modifier.width(85.dp).height(20.dp),
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF00E5FF), activeTrackColor = Color(0xFF00E5FF))
                    )
                }
            }
        }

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
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    val currentGains = audioEngine.bandGains.value
                                    for (i in 0 until 5) {
                                        val x = w * (i + 1) / 6f
                                        val y = h / 2f - ((currentGains.getOrElse(i) { 0f } / 15f) * (h * 0.4f))
                                        if (abs(offset.x - x) < 50f && abs(offset.y - y) < 50f) {
                                            draggedNodeIndex = i
                                            selectedBandIndex = i
                                            break
                                        }
                                    }
                                },
                                onDragEnd = { draggedNodeIndex = null },
                                onDragCancel = { draggedNodeIndex = null },
                                onDrag = { _, dragAmount ->
                                    draggedNodeIndex?.let { i ->
                                        val deltaGain = -dragAmount.y * 0.08f
                                        val current = audioEngine.bandGains.value.getOrElse(i) { 0f }
                                        val newGain = (current + deltaGain).coerceIn(-15f, 15f)
                                        audioEngine.setBandGain(i, newGain)
                                    }
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 20f) return@Canvas

                    for (i in 1..4) {
                        val y = h * i / 5f
                        drawLine(Color(0xFF1E2330), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                    }

                    // Bar dekoratif yang mengikuti nilai gain band sebenarnya (bukan animasi acak).
                    val barCount = 40
                    val barWidth = w / barCount
                    for (i in 0 until barCount) {
                        val bandIndex = (i * 5) / barCount
                        val bandImpact = abs(gains.getOrElse(bandIndex) { 0f }) / 15f
                        val barH = h * (0.08f + 0.22f * bandImpact)
                        drawRect(
                            color = bands[bandIndex].color.copy(alpha = 0.12f),
                            topLeft = Offset(i * barWidth + 1f, h - barH),
                            size = Size(barWidth - 2f, barH)
                        )
                    }

                    val path = Path()
                    val points = mutableListOf<Offset>()
                    for (px in 0..80) {
                        val x = w * px / 80f
                        var summedGain = 0f

                        for (i in 0 until 5) {
                            val nodeX = w * (i + 1) / 6f
                            val dist = abs(x - nodeX) / (w / 6f)
                            val weight = 1.0f / (1.0f + dist * dist * qFactors.getOrElse(i) { 1.4f } * 2f)
                            summedGain += gains.getOrElse(i) { 0f } * weight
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
                        val y = h / 2f - (gains.getOrElse(i) { 0f } / 15f) * (h * 0.4f)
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
                        text = "Gain: ${"%.1f".format(gains.getOrElse(selectedBandIndex) { 0f })}dB",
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
                    Text(text = "Frekuensi: ${freqs.getOrElse(selectedBandIndex) { activeBand.defaultFreq }.toInt()}Hz", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 11.sp)
                    Slider(
                        value = freqs.getOrElse(selectedBandIndex) { activeBand.defaultFreq }
                            .safeRange(20f, 20000f, activeBand.defaultFreq),
                        onValueChange = { newVal ->
                            audioEngine.setBandFreq(selectedBandIndex, newVal)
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
                    Text(text = "Gain: ${"%.1f".format(gains.getOrElse(selectedBandIndex) { 0f })}dB", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 11.sp)
                    Slider(
                        value = gains.getOrElse(selectedBandIndex) { 0f }.safeRange(-15f, 15f),
                        onValueChange = { newVal ->
                            audioEngine.setBandGain(selectedBandIndex, newVal)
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
                    Text(text = "Faktor Q: ${"%.2f".format(qFactors.getOrElse(selectedBandIndex) { activeBand.defaultQ })}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 11.sp)
                    Slider(
                        value = qFactors.getOrElse(selectedBandIndex) { activeBand.defaultQ }
                            .safeRange(0.5f, 10.0f, activeBand.defaultQ),
                        onValueChange = { newVal ->
                            audioEngine.setBandQ(selectedBandIndex, newVal)
                        },
                        valueRange = 0.5f..10.0f,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp).height(18.dp),
                        colors = SliderDefaults.colors(thumbColor = activeBand.color, activeTrackColor = activeBand.color)
                    )
                }

                Text(
                    text = "Q & bentuk filter halus disimpan untuk mesin native/UI; efek global Session 0 memakai EQ DynamicsProcessing.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8A94A6),
                    fontSize = 9.sp
                )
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

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, device = androidx.compose.ui.tooling.preview.Devices.PHONE)
@Composable
fun EqualizerScreenPreview() {
    com.rafaaudio.rafadsp.ui.theme.RafadspTheme(darkTheme = true) {
        EqualizerScreen(audioEngine = AudioEngineManager(true))
    }
}
