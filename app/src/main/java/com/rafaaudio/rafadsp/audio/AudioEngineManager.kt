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
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to load native library rafaeq_dsp: ${t.message}")
                isLibraryLoaded = false
            }
        }
    }

    private val nativeEngine: DspEngineNative? = if (isLibraryLoaded && !isInspectionMode) {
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
        nativeEngine?.getAvailablePresets() ?: arrayOf("Flat", "Bass Boost", "Electronic / Horeg", "Rock / Pop", "Vocal / Acoustic", "Classical")
    } catch (t: Throwable) {
        Log.w(TAG, "Error fetching presets: ${t.message}")
        arrayOf("Flat", "Bass Boost", "Electronic / Horeg", "Rock / Pop", "Vocal / Acoustic", "Classical")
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
        _preampDb.value = gainDb
        try {
            nativeEngine?.setPreamp(gainDb)
            if (GlobalAudioEffectManager.isRunning.value) {
                GlobalAudioEffectManager.updatePreamp(gainDb)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting preamp: ${t.message}")
        }
    }

    fun setBand(index: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        try {
            nativeEngine?.setBandParameters(index, type, freq, q, gainDb, enabled)
            if (GlobalAudioEffectManager.isRunning.value && index in 0 until 5) {
                GlobalAudioEffectManager.updateBandGain(index, gainDb)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting band: ${t.message}")
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        _limiterEnabled.value = enabled
        try {
            nativeEngine?.setLimiterEnabled(enabled)
            if (GlobalAudioEffectManager.isRunning.value) {
                GlobalAudioEffectManager.updateLimiter(enabled, _limiterThresholdDb.value, _limiterReleaseMs.value)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter enabled: ${t.message}")
        }
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        _limiterThresholdDb.value = thresholdDb
        try {
            nativeEngine?.setLimiterThreshold(thresholdDb)
            if (GlobalAudioEffectManager.isRunning.value) {
                GlobalAudioEffectManager.updateLimiter(_limiterEnabled.value, thresholdDb, _limiterReleaseMs.value)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter threshold: ${t.message}")
        }
    }

    fun setLimiterRelease(releaseMs: Float) {
        _limiterReleaseMs.value = releaseMs
        try {
            nativeEngine?.setLimiterRelease(releaseMs)
            if (GlobalAudioEffectManager.isRunning.value) {
                GlobalAudioEffectManager.updateLimiter(_limiterEnabled.value, _limiterThresholdDb.value, releaseMs)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter release: ${t.message}")
        }
    }

    fun loadPreset(presetName: String) {
        _currentPreset.value = presetName
        try {
            nativeEngine?.loadPreset(presetName)
            _gainReductionDb.value = nativeEngine?.getLimiterGainReductionDb() ?: 0f
            if (GlobalAudioEffectManager.isRunning.value) {
                // Sync preset or restart global effects with preset gains
                GlobalAudioEffectManager.start(
                    preampDb = _preampDb.value,
                    limiterEnabled = _limiterEnabled.value,
                    limiterThresholdDb = _limiterThresholdDb.value,
                    limiterReleaseMs = _limiterReleaseMs.value
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error loading preset: ${t.message}")
        }
    }

    fun updateMeter() {
        try {
            _gainReductionDb.value = nativeEngine?.getLimiterGainReductionDb() ?: 0f
        } catch (t: Throwable) {
            Log.w(TAG, "Error updating meter: ${t.message}")
        }
    }

    fun processTestBuffer(left: FloatArray, right: FloatArray) {
        try {
            nativeEngine?.processBuffer(left, right, left.size)
            updateMeter()
        } catch (t: Throwable) {
            Log.w(TAG, "Error processing test buffer: ${t.message}")
        }
    }

    fun processGlobalBuffer(left: FloatArray, right: FloatArray, numFrames: Int) {
        try {
            nativeEngine?.processBuffer(left, right, numFrames)
        } catch (t: Throwable) {
            Log.w(TAG, "Error processing global buffer: ${t.message}")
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
