# Pro-Audio Equalizer & Limiter Implementation Plan

Implement a professional, dark-themed pro-audio DSP control interface for Android with Jetpack Compose, featuring an Equalizer tab (10 ISO band sliders, live Real-Time Spectrum Canvas Visualizer, Horeg & standard presets), a Limiter tab (Threshold, Release, Ceiling, and Live Gain Reduction Meter), and a top app bar with Credits & Licensing dialog, fully wired to `AudioEngineManager`.

## User Review Required

> [!IMPORTANT]
> The app features a professional dark-themed pro-audio UI with orange/amber accent LED lighting (`#FF9800` / `#FFB74D`), high contrast, and tactile feedback suitable for sound engineers and Horeg audio enthusiasts.

## Proposed Changes

### UI & Audio Integration

#### [NEW] [EqualizerScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/EqualizerScreen.kt)
- 10 ISO band vertical/horizontal frequency sliders (31.5Hz to 16kHz) with gain readout (-15dB to +15dB).
- Real-time spectrum canvas visualizer rendering animated EQ frequency bars/curves.
- Horeg & standard preset selector chips (Flat, Bass Boost, Electronic / Horeg, Rock / Pop, Vocal, Classical).
- Preamp gain slider (-12dB to +12dB).

#### [NEW] [LimiterScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/LimiterScreen.kt)
- Limiter Master Bypass toggle.
- Threshold slider (-20dB to 0dB).
- Release slider (10ms to 1000ms).
- Ceiling slider (-12dB to 0dB).
- Live animated Gain Reduction LED/Bar level meter.

#### [NEW] [CreditsScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/CreditsScreen.kt)
- Credits & Licensing dialog / bottom sheet showing audio engine info, native library details, open-source licenses, and creator credits.

#### [MODIFY] [MainActivity.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/MainActivity.kt)
- Integrate edge-to-edge UI, dark pro-audio theme (`RafadspTheme`), Top App Bar with overflow menu for Credits & Licensing.
- Material 3 `ScrollableTabRow` / `TabRow` switching between Equalizer and Limiter tabs.
- Instantiation and state management of `AudioEngineManager`.

## Verification Plan

### Automated Tests
- Run `./gradlew :app:assembleDebug` to verify compilation and JNI linking.
- Run `./gradlew :app:testDebugUnitTest` to test audio engine wrappers.

### Manual Verification
- Deploy to emulator/device, verify tab navigation, preset switching, slider controls updating native DSP parameters, and real-time spectrum visualizer rendering.
