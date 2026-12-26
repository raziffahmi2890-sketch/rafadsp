package com.rafaaudio.rafadsp.ui.components

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafaaudio.rafadsp.audio.AudioEngineManager
import com.rafaaudio.rafadsp.audio.GlobalAudioEffectManager
import com.rafaaudio.rafadsp.audio.GlobalAudioService
import com.rafaaudio.rafadsp.ui.components.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sin

private const val VU_MIN_DB = -60f
private const val VU_MAX_DB = 0f
private const val VU_LED_COUNT = 24

private fun Float.safeRange(min: Float, max: Float, fallback: Float = 0f): Float =
    if (isFinite()) coerceIn(min, max) else fallback

private fun Float.safeFraction(): Float =
    if (isFinite()) coerceIn(0f, 1f) else 0f

private fun audioDeviceTypeLabel(type: Int): String = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker Bawaan"
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headset Kabel"
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Headphone Kabel"
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
    AudioDeviceInfo.TYPE_USB_DEVICE -> "USB Audio"
    AudioDeviceInfo.TYPE_USB_HEADSET -> "USB Headset"
    AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB Accessory"
    AudioDeviceInfo.TYPE_HDMI -> "HDMI"
    AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line Out Analog"
    AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line Out Digital"
    AudioDeviceInfo.TYPE_AUX_LINE -> "Aux Line"
    AudioDeviceInfo.TYPE_BLE_HEADSET -> "Bluetooth LE Headset"
    AudioDeviceInfo.TYPE_BLE_SPEAKER -> "Bluetooth LE Speaker"
    else -> "Perangkat Audio"
}

private fun audioDeviceIcon(type: Int): ImageVector = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER -> Icons.Rounded.BluetoothAudio
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_USB_HEADSET -> Icons.Rounded.Headphones
    else -> Icons.Rounded.Speaker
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
private fun EqParamRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color(0xFF8A94A6),
            fontSize = 10.sp,
            modifier = Modifier.width(66.dp),
            maxLines = 1
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .height(18.dp),
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
        Text(
            text = valueText,
            color = Color(0xFFE5E7EB),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(58.dp),
            textAlign = TextAlign.End,
            maxLines = 1
        )
    }
}

@Composable
private fun CompactToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier
            .weight(1f)
            .padding(end = 8.dp)) {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
            Text(text = description, fontSize = 10.sp, color = Color(0xFF8A94A6))
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0B0D10),
                checkedTrackColor = Color(0xFF00E5FF)
            )
        )
    }
}

@Composable
private fun MixerLedVuChannel(
    channelLabel: String,
    levelDb: Float,
    peakHoldDb: Float,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val clampedLevel = if (active) levelDb.safeRange(VU_MIN_DB, VU_MAX_DB, VU_MIN_DB) else VU_MIN_DB
    val clampedPeak = if (active) peakHoldDb.safeRange(VU_MIN_DB, VU_MAX_DB, VU_MIN_DB) else VU_MIN_DB
    val levelFraction = ((clampedLevel - VU_MIN_DB) / (VU_MAX_DB - VU_MIN_DB)).safeFraction()
    val peakFraction = ((clampedPeak - VU_MIN_DB) / (VU_MAX_DB - VU_MIN_DB)).safeFraction()
    val litCount = if (active && levelFraction > 0.001f) {
        ceil(levelFraction * VU_LED_COUNT).toInt().coerceIn(1, VU_LED_COUNT)
    } else {
        0
    }
    val peakIndex = if (active && peakFraction > 0.001f) {
        (ceil(peakFraction * VU_LED_COUNT).toInt() - 1).coerceIn(0, VU_LED_COUNT - 1)
    } else {
        -1
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 18.dp, height = 14.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF1E2330)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = channelLabel,
                color = if (active) Color(0xFFE5E7EB) else Color(0xFF667085),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(14.dp)
        ) {
            if (size.width <= 0f || size.height <= 0f) return@Canvas
            val gap = 1.5.dp.toPx()
            val segWidth = ((size.width - gap * (VU_LED_COUNT - 1)) / VU_LED_COUNT)
                .coerceAtLeast(1f)
            val corner = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
            for (i in 0 until VU_LED_COUNT) {
                val segmentFraction = (i + 0.5f) / VU_LED_COUNT
                val segmentDb = VU_MIN_DB + segmentFraction * (VU_MAX_DB - VU_MIN_DB)
                val zoneColor = when {
                    segmentDb >= -3f -> Color(0xFFFF1744)
                    segmentDb >= -12f -> Color(0xFFFFC400)
                    else -> Color(0xFF00E676)
                }
                val isLit = i < litCount
                val isPeak = i == peakIndex
                val color = when {
                    isPeak -> Color(0xFFFFFFFF)
                    isLit -> zoneColor
                    else -> zoneColor.copy(alpha = 0.14f)
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(i * (segWidth + gap), 0f),
                    size = Size(segWidth, size.height),
                    cornerRadius = corner
                )
            }
        }
        Text(
            text = if (active && clampedLevel > VU_MIN_DB + 0.5f) {
                "%.1f dB".format(clampedLevel)
            } else {
                "-- dB"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (active) Color(0xFFE5E7EB) else Color(0xFF667085),
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(54.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun MixerVuScaleRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(modifier = Modifier.width(18.dp))
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("-60", "-30", "-12", "-3", "0").forEach { label ->
                Text(
                    text = label,
                    color = Color(0xFF667085),
                    fontSize = 8.sp,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.width(54.dp))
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
    val freqs by audioEngine.bandFreqs.collectAsState()
    val gains by audioEngine.bandGains.collectAsState()
    val qFactors by audioEngine.bandQs.collectAsState()

    val leftVuLevel by audioEngine.leftLevelDb.collectAsState()
    val rightVuLevel by audioEngine.rightLevelDb.collectAsState()
    val leftPeakHoldDb by audioEngine.leftPeakHoldDb.collectAsState()
    val rightPeakHoldDb by audioEngine.rightPeakHoldDb.collectAsState()
    val lufsLevel by audioEngine.lufsLevel.collectAsState()
    val meterAvailable by audioEngine.meterAvailable.collectAsState()
    val spectrumBars by audioEngine.spectrumBars.collectAsState()

    val bassEnhance by audioEngine.bassEnhanceEnabled.collectAsState()
    val surroundSound by audioEngine.stereoWidthEnabled.collectAsState()
    val stereoWidthActive by audioEngine.stereoWidthActive.collectAsState()
    val isGlobalRunning by GlobalAudioEffectManager.isRunning.collectAsState()
    val globalError by GlobalAudioEffectManager.lastError.collectAsState()

    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current
    val safePreampDb = preampDb.safeRange(-12f, 12f)

    val audioManager = remember(context) {
        try {
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        } catch (_: Throwable) {
            null
        }
    }
    var outputDevices by remember { mutableStateOf<List<AudioDeviceInfo>>(emptyList()) }

    DisposableEffect(audioManager, isInspection) {
        if (audioManager == null || isInspection) {
            onDispose { }
        } else {
            fun refresh() {
                try {
                    outputDevices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
                } catch (_: Throwable) {
                    outputDevices = emptyList()
                }
            }
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refresh()
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refresh()
            }
            var registered = false
            try {
                audioManager.registerAudioDeviceCallback(callback, null)
                registered = true
            } catch (_: Throwable) {
            }
            refresh()
            onDispose {
                if (registered) {
                    try { audioManager.unregisterAudioDeviceCallback(callback) } catch (_: Throwable) {}
                }
            }
        }
    }

    fun onGlobalToggled() {
        if (isInspection) return
        if (isGlobalRunning) {
            GlobalAudioEffectManager.stop()
            try {
                GlobalAudioService.stop(context)
            } catch (_: Throwable) {}
        } else {
            val success = try {
                GlobalAudioEffectManager.start()
            } catch (t: Throwable) {
                GlobalAudioEffectManager.reportError("Gagal memulai efek global: ${t.message}")
                false
            }
            if (success) {
                try {
                    GlobalAudioService.start(context)
                } catch (t: Throwable) {
                    GlobalAudioEffectManager.stop()
                    GlobalAudioEffectManager.reportError(
                        "Gagal menjalankan layanan latar depan: ${t.message}"
                    )
                }
            }
        }
    }

    // Meter real-time (Visualizer Session 0) aktif selama layar OUTPUT UTAMA terlihat,
    // termasuk saat Global DSP Out nonaktif; saat DSP aktif meter tetap berjalan.
    DisposableEffect(isInspection) {
        if (!isInspection) audioEngine.setRealtimeMetering(true)
        onDispose {
            if (!isInspection) audioEngine.setRealtimeMetering(false)
        }
    }
    LaunchedEffect(isInspection) {
        if (isInspection) return@LaunchedEffect
        // Coba ulang singkat bila Visualizer gagal karena izin RECORD_AUDIO belum diberikan.
        repeat(20) {
            if (audioEngine.meterAvailable.value) return@LaunchedEffect
            delay(500)
            audioEngine.setRealtimeMetering(true)
        }
    }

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
        // ===== KARTU STATUS UTAMA & GLOBAL DSP OUT =====
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (isGlobalRunning) Color(0xFF00E5FF) else Color(0xFF8A94A6),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(text = "GLOBAL DSP OUT", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 9.sp)
                            }
                            Text(
                                text = if (isGlobalRunning) "AKTIF • Session 0" else "Nonaktif",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isGlobalRunning) Color(0xFF00E676) else Color(0xFF8A94A6),
                                fontSize = 10.sp
                            )
                        }
                        Switch(
                            checked = isGlobalRunning,
                            onCheckedChange = { onGlobalToggled() },
                            enabled = !isInspection,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF0B0D10),
                                checkedTrackColor = Color(0xFF00E5FF)
                            )
                        )
                    }
                }

                if (globalError != null && !isGlobalRunning) {
                    Text(
                        text = "Error: $globalError",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFF5722),
                        fontSize = 10.sp
                    )
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF0E1117),
                    border = BorderStroke(1.dp, Color(0xFF1E2330))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "VU KIRI / KANAN",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF8A94A6),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (meterAvailable) Color(0xFF00E676)
                                            else Color(0xFF4B5565)
                                        )
                                )
                                Text(
                                    text = if (meterAvailable) "LED REAL-TIME" else "STANDBY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (meterAvailable) Color(0xFF00E676)
                                    else Color(0xFF8A94A6),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        MixerLedVuChannel(
                            channelLabel = "L",
                            levelDb = leftVuLevel,
                            peakHoldDb = leftPeakHoldDb,
                            active = meterAvailable
                        )
                        MixerLedVuChannel(
                            channelLabel = "R",
                            levelDb = rightVuLevel,
                            peakHoldDb = rightPeakHoldDb,
                            active = meterAvailable
                        )
                        MixerVuScaleRow()
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PREAMP",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8A94A6),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Slider(
                        value = safePreampDb,
                        onValueChange = { audioEngine.setPreamp(it) },
                        valueRange = -12f..12f,
                        modifier = Modifier
                            .weight(1f)
                            .height(20.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color(0xFF00E5FF),
                            activeTrackColor = Color(0xFF00E5FF)
                        )
                    )
                    Text(
                        text = "${"%.1f".format(safePreampDb)} dB",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE5E7EB),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(54.dp),
                        maxLines = 1
                    )
                }
            }
        }

        // ===== PEMILIH BAND EQ (5 band sejajar, muat penuh di layar) =====
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            bands.forEachIndexed { index, band ->
                val isSelected = selectedBandIndex == index
                Surface(
                    onClick = { selectedBandIndex = index },
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) band.color else Color(0xFF14171F),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) band.color else Color(0xFF1E2330)
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = band.name.replace(" ", "\n"),
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) Color(0xFF0B0D10) else Color(0xFF8A94A6),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // ===== VISUALISATOR SPEKTRUM (Modern & Ringan) =====
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .padding(horizontal = 8.dp),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 8.dp)) {
                    AudioSpectrumVisualizer()
                }
            }
        }

        // ===== KURVA RESPONS EQ 5-BAND =====
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                // Layer 1: Visualizer di paling belakang
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    AudioSpectrumVisualizer(modifier = Modifier.fillMaxSize())
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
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

                    // Gunakan data dari spectrumBars jika ada, jika tidak, gambar animasi spektrum statis yang responsif terhadap gain.
                    val spectrum = spectrumBars
                    val barCount = 64
                    val barWidth = w / barCount
                    val maxBarHeight = h * 0.8f
                    
                    if (spectrum.isNotEmpty()) {
                        for (i in 0 until barCount) {
                            val level = spectrum.getOrElse(i) { 0f }.safeFraction()
                            val barH = maxBarHeight * level
                            if (barH <= 1f) continue
                            val barColor = Color(0xFF00E5FF).copy(alpha = 0.6f)
                            drawRect(
                                color = barColor,
                                topLeft = Offset(i * barWidth + 1f, h / 2f - barH / 2f),
                                size = Size(barWidth - 2f, barH)
                            )
                        }
                    } else {
                        // Visualisasi fallback saat Visualizer Session 0 diblokir sistem
                        val time = System.currentTimeMillis() / 200f
                        for (i in 0 until barCount) {
                            val wave = sin(i.toFloat() * 0.2f + time) * 0.3f + 0.5f
                            val barH = maxBarHeight * wave * 0.5f
                            drawRect(
                                color = Color(0xFF00E5FF).copy(alpha = 0.2f),
                                topLeft = Offset(i * barWidth + 1f, h / 2f - barH / 2f),
                                size = Size(barWidth - 2f, barH)
                            )
                        }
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

                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (meterAvailable) Color(0xFF00E676)
                                else Color(0xFF8A94A6)
                            )
                    )
                    Text(
                        text = if (meterAvailable) "SPEKTRUM FFT REAL-TIME"
                        else "SPEKTRUM FFT — MENUNGGU AUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (meterAvailable) Color(0xFF00E5FF) else Color(0xFF8A94A6),
                        fontSize = 9.sp
                    )
                }
            }
        }

        // ===== PARAMETER BAND AKTIF =====
        val activeBand = bands[selectedBandIndex]
        val activeFreq = freqs.getOrElse(selectedBandIndex) { activeBand.defaultFreq }
            .safeRange(20f, 20000f, activeBand.defaultFreq)
        val activeGain = gains.getOrElse(selectedBandIndex) { 0f }.safeRange(-15f, 15f)
        val activeQ = qFactors.getOrElse(selectedBandIndex) { activeBand.defaultQ }
            .safeRange(0.5f, 10.0f, activeBand.defaultQ)

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(activeBand.color)
                        )
                        Column {
                            Text(text = "Band ${activeBand.id} • ${activeBand.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                            val filterTypeLabel = when (activeBand.id) {
                                1 -> "Rak Rendah (Low Shelf)"
                                5 -> "Rak Tinggi (High Shelf)"
                                else -> "Puncak (Peaking)"
                            }
                            Text(text = "Tipe Filter: $filterTypeLabel", style = MaterialTheme.typography.labelSmall, color = Color(0xFF8A94A6), fontSize = 9.sp)
                        }
                    }
                    Text(
                        text = "Gain: ${"%.1f".format(gains.getOrElse(selectedBandIndex) { 0f })}dB",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = activeBand.color,
                        fontSize = 11.sp
                    )
                }

                // Frekuensi & Gain dengan RotaryKnob
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RotaryKnob(
                            value = activeFreq,
                            range = 20f..20000f,
                            onValueChange = { audioEngine.setBandFreq(selectedBandIndex, it) },
                            knobColor = activeBand.color
                        )
                        Text("Freq", color = Color(0xFF8A94A6), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RotaryKnob(
                            value = activeGain + 15f,
                            range = 0f..30f,
                            onValueChange = { audioEngine.setBandGain(selectedBandIndex, it - 15f) },
                            knobColor = activeBand.color
                        )
                        Text("Gain", color = Color(0xFF8A94A6), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        RotaryKnob(
                            value = activeQ,
                            range = 0.5f..10.0f,
                            onValueChange = { audioEngine.setBandQ(selectedBandIndex, it) },
                            knobColor = activeBand.color
                        )
                        Text("Q", color = Color(0xFF8A94A6), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "Q & bentuk filter disimpan untuk mesin native/UI; efek global Session 0 memakai EQ DynamicsProcessing.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8A94A6),
                    fontSize = 9.sp
                )
            }
        }

        // ===== PRESET CEPAT =====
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

        // ===== PERUTEAN, PERANGKAT OUTPUT & PENGUATAN DSP =====
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF14171F))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "PERUTEAN & PERANGKAT OUTPUT",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF8A94A6),
                    fontSize = 10.sp
                )

                if (outputDevices.isEmpty()) {
                    Text(
                        text = if (isInspection) "Speaker Bawaan" else "Tidak ada perangkat output terdeteksi",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF8A94A6),
                        fontSize = 11.sp
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        outputDevices.forEach { device ->
                            val typeLabel = audioDeviceTypeLabel(device.type)
                            val productName = device.productName?.toString()?.trim().orEmpty()
                            val name = if (productName.isNotEmpty() && productName != "unknown") productName else typeLabel
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF1E2330),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = audioDeviceIcon(device.type),
                                        contentDescription = null,
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$typeLabel • Terhubung",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF8A94A6),
                                            fontSize = 9.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Daftar dibaca langsung dari AudioManager; output aktif dikelola sistem Android.",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8A94A6),
                    fontSize = 9.sp
                )

                HorizontalDivider(color = Color(0xFF1E2330))

                CompactToggleRow(
                    title = "Resonansi Sub-Bass Horeg",
                    description = "Sub-harmonik 30–60 Hz via band EQ rendah",
                    checked = bassEnhance,
                    onCheckedChange = { audioEngine.setBassEnhance(it) }
                )

                HorizontalDivider(color = Color(0xFF1E2330))

                CompactToggleRow(
                    title = "Pencitraan Stereo Luas",
                    description = when {
                        !surroundSound -> "Memperluas panggung suara via Virtualizer global"
                        !isGlobalRunning -> "Aktif saat Global DSP Out dinyalakan"
                        stereoWidthActive -> "Virtualizer global aktif pada Session 0"
                        else -> "Virtualizer tidak didukung pada perangkat ini"
                    },
                    checked = surroundSound,
                    onCheckedChange = { audioEngine.setStereoWidth(it) }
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
