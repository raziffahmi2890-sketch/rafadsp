# Implementation Plan - Add Jetpack Compose @Preview Annotations

Add Jetpack Compose `@Preview` annotations and preview composables for `EqualizerScreen`, `LimiterScreen`, `CreditsDialog`, and `MainActivity` so they can be previewed directly in Android Studio.

## Proposed Changes

### [EqualizerScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/EqualizerScreen.kt)
- Add `@Preview(name = "Equalizer Screen Light", showBackground = true)` and `@Preview(name = "Equalizer Screen Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)` preview functions wrapping `EqualizerScreen` with a dummy/preview `AudioEngineManager`.

### [LimiterScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/LimiterScreen.kt)
- Add `@Preview(name = "Limiter Screen Light", showBackground = true)` and `@Preview(name = "Limiter Screen Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)` preview functions wrapping `LimiterScreen`.

### [CreditsDialog.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/CreditsDialog.kt)
- Add `@Preview(name = "Credits Dialog Light", showBackground = true)` and `@Preview(name = "Credits Dialog Dark", showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)` preview functions wrapping `CreditsDialog`.

### [MainActivity.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/MainActivity.kt)
- Extract the main UI content from `setContent` into a standalone composable function `MainAppContent(audioEngine: AudioEngineManager)` or similar, and add `@Preview(name = "Main App Preview", showBackground = true, device = Devices.PHONE)` previews.

## Verification Plan
- Run `./gradlew :app:assembleDebug` to verify successful compilation.
