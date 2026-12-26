package com.rafaaudio.rafadsp.ui.components

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafaaudio.rafadsp.audio.AudioEngineManager
import com.rafaaudio.rafadsp.audio.GlobalAudioEffectManager
import com.rafaaudio.rafadsp.audio.GlobalAudioService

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

@Composable
fun RoutingScreen(
    audioEngine: AudioEngineManager,
    modifier: Modifier = Modifier
) {
    val bassEnhance by audioEngine.bassEnhanceEnabled.collectAsState()
    val surroundSound by audioEngine.stereoWidthEnabled.collectAsState()
    val stereoWidthActive by audioEngine.stereoWidthActive.collectAsState()

    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current

    val isGlobalRunning by GlobalAudioEffectManager.isRunning.collectAsState()
    val globalError by GlobalAudioEffectManager.lastError.collectAsState()

    // Daftar perangkat output nyata yang terhubung ke sistem (bukan daftar statis).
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

                if (outputDevices.isEmpty()) {
                    Text(
                        text = if (isInspection) "Speaker Bawaan" else "Tidak ada perangkat output terdeteksi",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                } else {
                    outputDevices.forEachIndexed { index, device ->
                        val typeLabel = audioDeviceTypeLabel(device.type)
                        val productName = device.productName?.toString()?.trim().orEmpty()
                        val name = if (productName.isNotEmpty() && productName != "unknown") productName else typeLabel
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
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
                                    imageVector = audioDeviceIcon(device.type),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "$typeLabel • Terhubung",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Daftar di atas dibaca langsung dari AudioManager. Pemilihan output aktif (Bluetooth/USB/Speaker) dikelola oleh sistem Android melalui pengaturan suara perangkat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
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
                        Text(
                            text = "Meningkatkan sub-harmonik 30Hz - 60Hz melalui band EQ rendah efek global",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = bassEnhance,
                        onCheckedChange = { audioEngine.setBassEnhance(it) }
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
                        Text(
                            text = when {
                                !surroundSound -> "Memperluas lebar panggung suara menggunakan Virtualizer global"
                                !isGlobalRunning -> "Aktif saat Global DSP Out dinyalakan"
                                stereoWidthActive -> "Virtualizer global aktif pada Session 0"
                                else -> "Virtualizer tidak didukung pada perangkat ini"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = surroundSound,
                        onCheckedChange = { audioEngine.setStereoWidth(it) }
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
                    text = "Memproses seluruh audio sistem (Spotify, YouTube, Game, Musik) langsung di dalam AudioFlinger tanpa re-recording (0% latensi tambahan & 0% gema/doubling). State EQ, preamp, limiter, bass, dan stereo width yang Anda atur langsung diterapkan ke Session 0.",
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
