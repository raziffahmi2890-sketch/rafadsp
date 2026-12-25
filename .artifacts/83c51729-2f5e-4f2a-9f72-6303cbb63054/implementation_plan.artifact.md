# Analog VUMeter Implementation Plan

Create a professional Analog VUMeter composable featuring dual analog VU meter dials (Left & Right channels with warm golden metallic background, needle indicator, scale markings from -20 to +3, red danger zone, and glass reflection effect) matching the reference image. Place this stereo analog VU meter component right above the 5-band Parametric EQ curve in EqualizerScreen.kt.

## User Review Required

> [!NOTE]
> The stereo analog VU meter will feature dual dials (Left and Right channels), warm golden/champagne brushed metallic gradient background, crisp black scale markings (-20, -10, -7, -5, -3, -1, 0, +1, +3), a red danger zone from +0 to +3, smooth rotating needle with physics spring/damping animation, and a realistic diagonal glass reflection gradient overlay.

## Proposed Changes

### UI Components

#### [MODIFY] [EqualizerScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/EqualizerScreen.kt)
- Add `StereoAnalogVUMeter` composable and single `AnalogVUMeter` dial composable.
- Insert `StereoAnalogVUMeter` right above the 5-band Parametric EQ interactive response card in `EqualizerScreen`.
- Support `LocalInspectionMode` and add `@Preview` annotations for validation.

## Verification Plan

### Automated Tests
- Run `./gradlew :app:assembleDebug` to verify compilation and successful build.

### Manual Verification
- Verify Compose preview and UI rendering.
