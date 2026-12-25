package com.rafaaudio.rafadsp.audio

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioEngineManager(private val isInspectionMode: Boolean = false) {
    companion object {
        private const val TAG = "AudioEngineManager"
        private var isLibraryLoaded = false

        init {
            try {
                System.loadLibrary("rafaeq_dsp")
                isLibraryLoaded = true
            } catch (e: UnsatisfiedLinkError) {
                Log.w(TAG, "Failed to load native library rafaeq_dsp (likely in Compose Preview / Inspection mode): ${e.message}")
            }
        }
    }

    private val nativeEngine: DspEngineNative? = if (isLibraryLoaded && !isInspectionMode) {
        try {
            DspEngineNative()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to instantiate DspEngineNative: ${e.message}")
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

    val availablePresets: Array<String> = nativeEngine?.getAvailablePresets() ?: arrayOf("Flat", "Bass Boost", "Electronic / Horeg", "Rock / Pop", "Vocal / Acoustic", "Classical")

    init {
        try {
            nativeEngine?.setSampleRate(44100f)
            nativeEngine?.setNumBands(10)
        } catch (e: Exception) {
            Log.w(TAG, "Error initializing native engine parameters: ${e.message}")
        }
    }

    fun setPreamp(gainDb: Float) {
        _preampDb.value = gainDb
        try {
            nativeEngine?.setPreamp(gainDb)
        } catch (e: Exception) {
            Log.w(TAG, "Error setting preamp: ${e.message}")
        }
    }

    fun setBand(index: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        try {
            nativeEngine?.setBandParameters(index, type, freq, q, gainDb, enabled)
        } catch (e: Exception) {
            Log.w(TAG, "Error setting band: ${e.message}")
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        _limiterEnabled.value = enabled
        try {
            nativeEngine?.setLimiterEnabled(enabled)
        } catch (e: Exception) {
            Log.w(TAG, "Error setting limiter enabled: ${e.message}")
        }
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        _limiterThresholdDb.value = thresholdDb
        try {
            nativeEngine?.setLimiterThreshold(thresholdDb)
        } catch (e: Exception) {
            Log.w(TAG, "Error setting limiter threshold: ${e.message}")
        }
    }

    fun setLimiterRelease(releaseMs: Float) {
        _limiterReleaseMs.value = releaseMs
        try {
            nativeEngine?.setLimiterRelease(releaseMs)
        } catch (e: Exception) {
            Log.w(TAG, "Error setting limiter release: ${e.message}")
        }
    }

    fun loadPreset(presetName: String) {
        _currentPreset.value = presetName
        try {
            nativeEngine?.loadPreset(presetName)
            _gainReductionDb.value = nativeEngine?.getLimiterGainReductionDb() ?: 0f
        } catch (e: Exception) {
            Log.w(TAG, "Error loading preset: ${e.message}")
        }
    }

    fun updateMeter() {
        try {
            _gainReductionDb.value = nativeEngine?.getLimiterGainReductionDb() ?: 0f
        } catch (e: Exception) {
            Log.w(TAG, "Error updating meter: ${e.message}")
        }
    }

    fun processTestBuffer(left: FloatArray, right: FloatArray) {
        try {
            nativeEngine?.processBuffer(left, right, left.size)
            updateMeter()
        } catch (e: Exception) {
            Log.w(TAG, "Error processing test buffer: ${e.message}")
        }
    }

    fun release() {
        try {
            nativeEngine?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing native engine: ${e.message}")
        }
    }
}
