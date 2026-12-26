package com.rafaaudio.rafadsp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafaaudio.rafadsp.audio.AudioEngineManager
import com.rafaaudio.rafadsp.audio.GlobalAudioEffectManager
import com.rafaaudio.rafadsp.audio.GlobalAudioService

@Composable
fun RoutingScreen(
    audioEngine: AudioEngineManager,
    modifier: Modifier = Modifier
) {
    var selectedOutput by remember { mutableStateOf("Speaker / Headset Bawaan") }
    var bassEnhance by remember { mutableStateOf(true) }
    var surroundSound by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current

    val isGlobalRunning by GlobalAudioEffectManager.isRunning.collectAsState()
    val globalError by GlobalAudioEffectManager.lastError.collectAsState()

    fun onGlobalToggled() {
        if (isInspection) return
        if (isGlobalRunning) {
            GlobalAudioEffectManager.stop()
            try {
                GlobalAudioService.stop(context)
            } catch (_: Throwable) {}
        } else {
            val success = GlobalAudioEffectManager.start()
            if (success) {
                try {
                    GlobalAudioService.start(context)
                } catch (_: Throwable) {}
            }
        }
    }

    val verticalScrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(verticalScrollState)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Perutean & Perangkat Output Audio",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp
                )

                val outputs = listOf(
                    "Speaker / Headset Bawaan" to Icons.Rounded.Headphones,
                    "Bluetooth A2DP / TWS" to Icons.Rounded.BluetoothAudio,
                    "DAC USB Eksternal / Soundcard" to Icons.Rounded.Speaker
                )

                outputs.forEach { (name, icon) ->
                    val selected = selectedOutput == name
                    Surface(
                        onClick = { selectedOutput = name },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = if (selected) "Aktif" else "Tersedia",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            RadioButton(
                                selected = selected,
                                onClick = { selectedOutput = name }
                            )
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Peningkatan DSP",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Resonansi Sub-Bass Horeg", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(text = "Meningkatkan sub-harmonik 30Hz - 60Hz untuk sound system lapangan", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    Switch(
                        checked = bassEnhance,
                        onCheckedChange = { bassEnhance = it }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.surface)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(text = "Pencitraan Stereo Luas", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text(text = "Memperluas lebar panggung suara menggunakan pemrosesan mid-side", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                    Switch(
                        checked = surroundSound,
                        onCheckedChange = { surroundSound = it }
                    )
                }
            }
        }

        // ===== KARTU GLOBAL DSP OUT (In-Place AudioFlinger Session 0) =====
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = if (isGlobalRunning) Color(0xFF00E5FF) else Color(0xFF8A94A6),
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Global DSP Out (Session 0)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFFFFFFFF)
                            )
                            Text(
                                text = if (isGlobalRunning) "AKTIF — In-Place System Mix (Tanpa Doubling)" else "Nonaktif",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isGlobalRunning) Color(0xFF00E676) else Color(0xFF8A94A6),
                                fontSize = 11.sp
                            )
                        }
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

                Text(
                    text = "Memproses seluruh audio sistem (Spotify, YouTube, Game, Musik) langsung di dalam AudioFlinger tanpa re-recording (0% latensi tambahan & 0% gema/doubling).",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF8A94A6),
                    fontSize = 11.sp
                )

                if (globalError != null && !isGlobalRunning) {
                    Text(
                        text = "Error: $globalError",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFF5722),
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun RoutingScreenPreview() {
    com.rafaaudio.rafadsp.ui.theme.RafadspTheme(darkTheme = true) {
        RoutingScreen(audioEngine = AudioEngineManager(true))
    }
}
