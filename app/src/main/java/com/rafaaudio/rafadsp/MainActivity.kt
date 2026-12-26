package com.rafaaudio.rafadsp

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rafaaudio.rafadsp.audio.AudioCaptureService
import com.rafaaudio.rafadsp.audio.AudioEngineManager
import com.rafaaudio.rafadsp.audio.DspEngineNative
import com.rafaaudio.rafadsp.ui.components.*
import com.rafaaudio.rafadsp.ui.theme.RafadspTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var audioEngineManager: AudioEngineManager

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchProjectionConsent()
        } else {
            audioEngineManager.setStatusMessage(
                "Izin RECORD_AUDIO ditolak — pemrosesan audio tidak dapat berjalan"
            )
        }
    }

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            try {
                audioEngineManager.setStatusMessage("Meminta izin tangkap audio...")
                AudioCaptureService.start(
                    applicationContext,
                    result.resultCode,
                    result.data!!
                )
            } catch (t: Throwable) {
                Log.e("MainActivity", "Failed to start capture service: ${t.message}", t)
                audioEngineManager.setStatusMessage(
                    "Gagal memulai layanan audio: ${t.message ?: "kesalahan tidak diketahui"}"
                )
            }
        } else {
            audioEngineManager.setStatusMessage("Izin tangkap audio dibatalkan")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            audioEngineManager = AudioEngineManager.getInstance(applicationContext)
        } catch (t: Throwable) {
            Log.e("MainActivity", "Failed to initialize AudioEngineManager: ${t.message}", t)
            audioEngineManager = AudioEngineManager(isInspectionMode = true)
        }
        if (!audioEngineManager.isNativeReady) {
            audioEngineManager.setStatusMessage(
                "Pustaka DSP native gagal dimuat — audio tidak dapat diolah"
            )
        }
        enableEdgeToEdge()

        setContent {
            RafadspTheme(darkTheme = true) {
                val isProcessing by audioEngineManager.isProcessing.collectAsState()
                val processingStatus by audioEngineManager.processingStatus.collectAsState()
                var showWelcome by remember { mutableStateOf(true) }
                var selectedTab by remember { mutableStateOf(0) }
                var showCreditsDialog by remember { mutableStateOf(false) }
                var showMenu by remember { mutableStateOf(false) }

                LaunchedEffect(isProcessing) {
                    if (!isProcessing) return@LaunchedEffect
                    while (true) {
                        audioEngineManager.updateMeter()
                        delay(50)
                    }
                }

                if (showWelcome) {
                    WelcomeScreen(
                        onGetStartedClick = {
                            showWelcome = false
                        }
                    )
                } else {
                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        containerColor = Color(0xFF0B0D10),
                        topBar = {
                            @OptIn(ExperimentalMaterial3Api::class)
                            TopAppBar(
                                title = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = Color(0xFF00E5FF)
                                        )
                                        Column {
                                            Text(
                                                text = "RQpro",
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFFFFFFF)
                                            )
                                            Text(
                                                text = processingStatus,
                                                color = if (isProcessing) Color(0xFF00E676) else Color(0xFF8A94A6),
                                                fontSize = 9.sp,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                },
                                actions = {
                                    IconButton(
                                        onClick = {
                                            if (isProcessing) stopCapture() else requestStartCapture()
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isProcessing) {
                                                Icons.Rounded.Stop
                                            } else {
                                                Icons.Rounded.PlayArrow
                                            },
                                            contentDescription = if (isProcessing) {
                                                "Hentikan pemrosesan audio"
                                            } else {
                                                "Mulai pemrosesan audio"
                                            },
                                            tint = if (isProcessing) Color(0xFFFF5722) else Color(0xFF00E676)
                                        )
                                    }
                                    IconButton(onClick = { showMenu = !showMenu }) {
                                        Icon(
                                            Icons.Default.MoreVert,
                                            contentDescription = "Menu Kredit & Perizinan",
                                            tint = Color(0xFF8A94A6)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Kredit & Perizinan") },
                                            onClick = {
                                                showMenu = false
                                                showCreditsDialog = true
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.Info,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        )
                                    }
                                },
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = Color(0xFF14171F),
                                    titleContentColor = Color(0xFFFFFFFF)
                                )
                            )
                        },
                        bottomBar = {
                            NavigationBar(
                                containerColor = Color(0xFF14171F),
                                tonalElevation = 8.dp
                            ) {
                                NavigationBarItem(
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    icon = { Icon(Icons.Rounded.Equalizer, contentDescription = "Equalizer") },
                                    label = { Text("EQ") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00E5FF),
                                        selectedTextColor = Color(0xFF00E5FF),
                                        unselectedIconColor = Color(0xFF8A94A6),
                                        unselectedTextColor = Color(0xFF8A94A6),
                                        indicatorColor = Color(0xFF1E2330)
                                    )
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    icon = { Icon(Icons.Rounded.Tune, contentDescription = "Dinamika") },
                                    label = { Text("Dinamika") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00E5FF),
                                        selectedTextColor = Color(0xFF00E5FF),
                                        unselectedIconColor = Color(0xFF8A94A6),
                                        unselectedTextColor = Color(0xFF8A94A6),
                                        indicatorColor = Color(0xFF1E2330)
                                    )
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 2,
                                    onClick = { selectedTab = 2 },
                                    icon = { Icon(Icons.Rounded.Layers, contentDescription = "Perutean") },
                                    label = { Text("Perutean") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00E5FF),
                                        selectedTextColor = Color(0xFF00E5FF),
                                        unselectedIconColor = Color(0xFF8A94A6),
                                        unselectedTextColor = Color(0xFF8A94A6),
                                        indicatorColor = Color(0xFF1E2330)
                                    )
                                )
                                NavigationBarItem(
                                    selected = selectedTab == 3,
                                    onClick = { selectedTab = 3 },
                                    icon = { Icon(Icons.Rounded.Vibration, contentDescription = "Preset") },
                                    label = { Text("Preset") },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF00E5FF),
                                        selectedTextColor = Color(0xFF00E5FF),
                                        unselectedIconColor = Color(0xFF8A94A6),
                                        unselectedTextColor = Color(0xFF8A94A6),
                                        indicatorColor = Color(0xFF1E2330)
                                    )
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (selectedTab) {
                                0 -> EqualizerScreen(audioEngine = audioEngineManager)
                                1 -> LimiterScreen(audioEngine = audioEngineManager)
                                2 -> RoutingScreen(
                                    audioEngine = audioEngineManager,
                                    onStartProcessing = { requestStartCapture() },
                                    onStopProcessing = { stopCapture() }
                                )
                                3 -> PresetsScreen(audioEngine = audioEngineManager)
                            }
                        }

                        if (showCreditsDialog) {
                            CreditsDialog(onDismiss = { showCreditsDialog = false })
                        }
                    }
                }
            }
        }
    }

    private fun requestStartCapture() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            audioEngineManager.setStatusMessage(
                "Olah audio output memerlukan Android 10 (API 29) atau lebih baru"
            )
            return
        }
        if (!DspEngineNative.isNativeSupported() || !audioEngineManager.isNativeReady) {
            audioEngineManager.setStatusMessage(
                "Pustaka DSP native tidak tersedia — pemrosesan dibatalkan"
            )
            return
        }
        val permission = Manifest.permission.RECORD_AUDIO
        if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
            audioEngineManager.setStatusMessage("Meminta izin audio...")
            audioPermissionLauncher.launch(permission)
        } else {
            launchProjectionConsent()
        }
    }

    private fun launchProjectionConsent() {
        try {
            val projectionManager =
                getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projectionLauncher.launch(projectionManager.createScreenCaptureIntent())
        } catch (t: Throwable) {
            Log.e("MainActivity", "Failed to launch projection consent: ${t.message}", t)
            audioEngineManager.setStatusMessage(
                "Gagal membuka izin tangkap audio: ${t.message ?: "kesalahan tidak diketahui"}"
            )
        }
    }

    private fun stopCapture() {
        AudioCaptureService.stop(applicationContext)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Do not release AudioEngineManager here: it is an application-scoped
        // singleton shared with AudioCaptureService. Releasing it from the
        // Activity would tear down DSP while the service is active and force a
        // duplicate DSP initialization on restart.
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "MainActivity Main Flow Preview", showBackground = true, device = androidx.compose.ui.tooling.preview.Devices.PHONE)
@Composable
fun MainActivityPreview() {
    RafadspTheme(darkTheme = true) {
        val inspection = LocalInspectionMode.current
        val manager = remember { AudioEngineManager(isInspectionMode = inspection) }
        Scaffold(
            bottomBar = {
                NavigationBar(containerColor = Color(0xFF14171F)) {
                    NavigationBarItem(selected = true, onClick = {}, icon = { Icon(Icons.Rounded.Equalizer, null) }, label = { Text("EQ") })
                    NavigationBarItem(selected = false, onClick = {}, icon = { Icon(Icons.Rounded.Tune, null) }, label = { Text("Dinamika") })
                }
            }
        ) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                EqualizerScreen(audioEngine = manager)
            }
        }
    }
}
