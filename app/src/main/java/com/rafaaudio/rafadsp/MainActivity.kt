package com.rafaaudio.rafadsp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.rafaaudio.rafadsp.audio.AudioEngineManager
import com.rafaaudio.rafadsp.ui.components.*
import com.rafaaudio.rafadsp.ui.theme.RafadspTheme

class MainActivity : ComponentActivity() {
    private lateinit var audioEngineManager: AudioEngineManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isInspection = false
        try {
            audioEngineManager = AudioEngineManager(
                isInspectionMode = isInspection,
                context = applicationContext
            )
        } catch (t: Throwable) {
            Log.e("MainActivity", "Failed to initialize AudioEngineManager: ${t.message}", t)
            audioEngineManager = AudioEngineManager(isInspectionMode = true)
        }
        enableEdgeToEdge()

        setContent {
            RafadspTheme(darkTheme = true) {
                var showWelcome by remember { mutableStateOf(true) }
                var selectedTab by remember { mutableStateOf(0) }
                var showCreditsDialog by remember { mutableStateOf(false) }
                var showMenu by remember { mutableStateOf(false) }

                val permissionContext = LocalContext.current
                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { }

                LaunchedEffect(showWelcome) {
                    if (!showWelcome) {
                        val needed = buildList {
                            if (ContextCompat.checkSelfPermission(
                                    permissionContext,
                                    Manifest.permission.RECORD_AUDIO
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                add(Manifest.permission.RECORD_AUDIO)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(
                                    permissionContext,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        if (needed.isNotEmpty()) {
                            permissionLauncher.launch(needed.toTypedArray())
                        }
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
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = Color(0xFF00E5FF)
                                        )
                                        Text(
                                            text = "RQpro",
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFFFFFFF)
                                        )
                                    }
                                },
                                actions = {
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
                                2 -> RoutingScreen(audioEngine = audioEngineManager)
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

    override fun onDestroy() {
        super.onDestroy()
        try {
            audioEngineManager.release()
        } catch (t: Throwable) {
            Log.w("MainActivity", "Error releasing audioEngineManager: ${t.message}")
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "MainActivity Main Flow Preview", showBackground = true, device = androidx.compose.ui.tooling.preview.Devices.PHONE)
@Composable
fun MainActivityPreview() {
    RafadspTheme(darkTheme = true) {
        val inspection = LocalInspectionMode.current
        val manager = remember { AudioEngineManager(isInspectionMode = inspection) }
        var selectedTab by remember { mutableStateOf(0) }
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
