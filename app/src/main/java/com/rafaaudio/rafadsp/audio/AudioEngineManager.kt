package com.rafaaudio.rafadsp.audio

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioEngineManager(private val isInspectionMode: Boolean = false) {
    companion object {
        private const val TAG = "AudioEngineManager"
        private val DEFAULT_PRESETS = arrayOf(
            "Flat",
            "Bass Boost",
            "Electronic / Horeg",
            "Rock / Pop",
            "Vocal / Acoustic",
            "Classical"
        )

        private fun safeFloat(value: Float, fallback: Float, min: Float, max: Float): Float {
            if (!value.isFinite()) return fallback
            return value.coerceIn(min, max)
        }
    }

    private val nativeEngine: DspEngineNative? = if (!isInspectionMode && DspEngineNative.isNativeSupported()) {
        try {
            DspEngineNative()
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to instantiate DspEngineNative: ${t.message}")
            null
        }
    } else {
        null
    }

    private val _preampDb = MutableStateFlow(0f)
    val preampDb: StateFlow<Float> = _preampDb.asStateFlow()

    private val _limiterEnabled = MutableStateFlow(true)
    val limiterEnabled: StateFlow<Boolean> = _limiterEnabled.asStateFlow()

    private val _limiterThresholdDb = MutableStateFlow(-0.5f)
    val limiterThresholdDb: StateFlow<Float> = _limiterThresholdDb.asStateFlow()

    private val _limiterReleaseMs = MutableStateFlow(50f)
    val limiterReleaseMs: StateFlow<Float> = _limiterReleaseMs.asStateFlow()

    private val _gainReductionDb = MutableStateFlow(0f)
    val gainReductionDb: StateFlow<Float> = _gainReductionDb.asStateFlow()

    private val _currentPreset = MutableStateFlow("Flat")
    val currentPreset: StateFlow<String> = _currentPreset.asStateFlow()

    val availablePresets: Array<String> = try {
        val presets = nativeEngine?.getAvailablePresets()
        if (presets.isNullOrEmpty()) DEFAULT_PRESETS else presets
    } catch (t: Throwable) {
        Log.w(TAG, "Error fetching presets: ${t.message}")
        DEFAULT_PRESETS
    }

    init {
        try {
            nativeEngine?.setSampleRate(44100f)
            nativeEngine?.setNumBands(10)
        } catch (t: Throwable) {
            Log.w(TAG, "Error initializing native engine parameters: ${t.message}")
        }
    }

    fun setPreamp(gainDb: Float) {
        val safeGain = safeFloat(gainDb, _preampDb.value, -24f, 24f)
        _preampDb.value = safeGain
        try {
            nativeEngine?.setPreamp(safeGain)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting preamp: ${t.message}")
        }
    }

    fun setBand(index: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        try {
            nativeEngine?.setBandParameters(
                index,
                type,
                safeFloat(freq, 1000f, 20f, 20000f),
                safeFloat(q, 1.414f, 0.1f, 30f),
                safeFloat(gainDb, 0f, -60f, 60f),
                enabled
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting band: ${t.message}")
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        _limiterEnabled.value = enabled
        try {
            nativeEngine?.setLimiterEnabled(enabled)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter enabled: ${t.message}")
        }
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        val safeThreshold = safeFloat(thresholdDb, _limiterThresholdDb.value, -60f, 0f)
        _limiterThresholdDb.value = safeThreshold
        try {
            nativeEngine?.setLimiterThreshold(safeThreshold)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter threshold: ${t.message}")
        }
    }

    fun setLimiterRelease(releaseMs: Float) {
        val safeRelease = safeFloat(releaseMs, _limiterReleaseMs.value, 0.5f, 5000f)
        _limiterReleaseMs.value = safeRelease
        try {
            nativeEngine?.setLimiterRelease(safeRelease)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter release: ${t.message}")
        }
    }

    fun loadPreset(presetName: String) {
        if (presetName.isBlank()) return
        _currentPreset.value = presetName
        try {
            nativeEngine?.loadPreset(presetName)
            updateMeter()
        } catch (t: Throwable) {
            Log.w(TAG, "Error loading preset: ${t.message}")
        }
    }

    fun updateMeter() {
        try {
            val value = nativeEngine?.getLimiterGainReductionDb() ?: 0f
            _gainReductionDb.value = safeFloat(value, 0f, -120f, 0f)
        } catch (t: Throwable) {
            Log.w(TAG, "Error updating meter: ${t.message}")
        }
    }

    fun processTestBuffer(left: FloatArray, right: FloatArray) {
        try {
            val frames = minOf(left.size, right.size)
            if (frames <= 0) return
            nativeEngine?.processBuffer(left, right, frames)
            updateMeter()
        } catch (t: Throwable) {
            Log.w(TAG, "Error processing test buffer: ${t.message}")
        }
    }

    fun release() {
        try {
            nativeEngine?.release()
        } catch (t: Throwable) {
            Log.w(TAG, "Error releasing native engine: ${t.message}")
        }
    }
}
