# Keep JNI classes and native methods to prevent R8 from obfuscating native bindings
-keep class com.rafaaudio.rafadsp.audio.DspEngineNative {
    native <methods>;
    *;
}
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep Compose composable functions
-keepclassmembers class * {
    @androidx.compose.runtime.Composable *;
}
