# Implementation Plan - RafaEQ Android Application

RafaEQ is a high-performance Android audio DSP application featuring a 32-bit floating-point low-latency audio processing pipeline (AAudio/AudioTrack low-latency mode), multi-band parametric & graphic Equalizer with real-time spectrum visualization, Limiter with threshold, release, and ceiling controls alongside a live gain reduction meter, Horeg preset feature (optimized for high-SPL outdoor/custom sound systems with distinct bass boost and mid/high punch), and a top-right Credits & Licensing menu.

## User Review Required

> [!IMPORTANT]
> - **Audio Engine Implementation**: The app uses Android's `AudioTrack` in low-latency float mode (`AudioFormat.ENCODING_PCM_FLOAT`) backed by Kotlin Coroutines and a 32-bit floating-point DSP processing pipeline (BiQuad IIR filters for Parametric/Graphic EQ, Peak/RMS Envelope Follower, and Soft-Knee Lookahead Limiter).
> - **Navigation & UI**: Built using Jetpack Navigation 3 (`androidx.navigation3`) and Jetpack Compose Material 3 with edge-to-edge support and dynamic color styling.

## Proposed Changes

### Audio DSP Engine & Core Logic
#### [NEW] [AudioEngine.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/audio/AudioEngine.kt)
- Manages `AudioTrack` setup with low-latency performance mode (`PERFORMANCE_MODE_LOW_LATENCY`) and float encoding (`AudioFormat.ENCODING_PCM_FLOAT`).
- Provides 32-bit floating-point buffer processing, real-time parametric/graphic EQ biquad filter calculations, limiter dynamics processing, and FFT spectrum analysis for visualization.

#### [NEW] [DspState.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/audio/DspState.kt)
- Data models for EQ bands, Limiter parameters (threshold, release, ceiling, live gain reduction), and Horeg preset definitions.

### UI & Navigation
#### [NEW] [MainActivity.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/MainActivity.kt)
- Updates `MainActivity` to enable edge-to-edge (`enableEdgeToEdge()`), host the Navigation 3 graph, and manage app state.

#### [NEW] [RafaNav.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/navigation/RafaNav.kt)
- Defines Navigation 3 routes (`@Serializable data object` / `NavKey`) for Equalizer tab, Limiter tab, Horeg Presets, and Credits & Licensing dialog/screen.

#### [NEW] [EqualizerScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/screens/EqualizerScreen.kt)
- Multi-band parametric & graphic EQ controls with real-time canvas spectrum visualization and preset selection (including Horeg presets).

#### [NEW] [LimiterScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/screens/LimiterScreen.kt)
- Threshold, release, and ceiling controls with a live gain reduction meter and dynamic compression visualizer.

#### [NEW] [HoregPresetsScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/screens/HoregPresetsScreen.kt)
- Dedicated Horeg sound profile preset selector (Sub Bass Heavy, Extreme SPL, Carnival Punch, etc.) with custom intensity sliders.

#### [NEW] [CreditsDialog.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/CreditsDialog.kt)
- Top-right menu dialog showing app credits, version, open-source licenses, and audio engine status.

## Verification Plan

### Automated Tests
- Build verification via `./gradlew :app:assembleDebug`.
- Unit tests for DSP filters and limiter calculations in `app/src/test/java/com/rafaaudio/rafadsp/AudioEngineTest.kt`.

### Manual Verification
- Deploy to emulator / physical device, verify low-latency audio playback, responsive EQ adjustments, live spectrum analyzer, limiter gain reduction meter, Horeg presets, and Credits menu.
