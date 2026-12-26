package com.rafaaudio.rafadsp.audio

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AudioEngineManager(
    private val isInspectionMode: Boolean = false,
    context: Context? = null
) {
    companion object {
        private const val TAG = "AudioEngineManager"
        private const val PREFS_NAME = "rafadsp_dsp_state"

        private const val KEY_PREAMP = "preamp_db"
        private const val KEY_GAINS = "band_gains"
        private const val KEY_FREQS = "band_freqs"
        private const val KEY_QS = "band_qs"
        private const val KEY_LIMITER_ENABLED = "limiter_enabled"
        private const val KEY_LIMITER_THRESHOLD = "limiter_threshold"
        private const val KEY_LIMITER_CEILING = "limiter_ceiling"
        private const val KEY_LIMITER_RELEASE = "limiter_release"
        private const val KEY_BASS_ENHANCE = "bass_enhance"
        private const val KEY_STEREO_WIDTH = "stereo_width"
        private const val KEY_PRESET = "current_preset"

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

    private val prefs: SharedPreferences? = if (!isInspectionMode && context != null) {
        try {
            (context.applicationContext ?: context)
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal membuka preferensi DSP: ${t.message}")
            null
        }
    } else {
        null
    }

    // ===== State DSP diteruskan dari GlobalAudioEffectManager (sumber kebenaran tunggal) =====
    val preampDb: StateFlow<Float> = GlobalAudioEffectManager.preampDb
    val bandGains: StateFlow<List<Float>> = GlobalAudioEffectManager.bandGains
    val bandFreqs: StateFlow<List<Float>> = GlobalAudioEffectManager.bandFreqs
    val bandQs: StateFlow<List<Float>> = GlobalAudioEffectManager.bandQs

    val limiterEnabled: StateFlow<Boolean> = GlobalAudioEffectManager.limiterEnabled
    val limiterThresholdDb: StateFlow<Float> = GlobalAudioEffectManager.limiterThresholdDb
    val limiterCeilingDb: StateFlow<Float> = GlobalAudioEffectManager.limiterCeilingDb
    val limiterReleaseMs: StateFlow<Float> = GlobalAudioEffectManager.limiterReleaseMs

    val gainReductionDb: StateFlow<Float> = GlobalAudioEffectManager.gainReductionDb

    val bassEnhanceEnabled: StateFlow<Boolean> = GlobalAudioEffectManager.bassEnhanceEnabled
    val stereoWidthEnabled: StateFlow<Boolean> = GlobalAudioEffectManager.stereoWidthEnabled
    val stereoWidthActive: StateFlow<Boolean> = GlobalAudioEffectManager.stereoWidthActive

    val meterAvailable: StateFlow<Boolean> = GlobalAudioEffectManager.meterAvailable
    val leftLevelDb: StateFlow<Float> = GlobalAudioEffectManager.leftLevelDb
    val rightLevelDb: StateFlow<Float> = GlobalAudioEffectManager.rightLevelDb
    val leftPeakHoldDb: StateFlow<Float> = GlobalAudioEffectManager.leftPeakHoldDb
    val rightPeakHoldDb: StateFlow<Float> = GlobalAudioEffectManager.rightPeakHoldDb
    val lufsLevel: StateFlow<Float> = GlobalAudioEffectManager.lufsLevel
    val spectrumBars: StateFlow<List<Float>> = GlobalAudioEffectManager.spectrumBars

    private val _currentPreset = MutableStateFlow("Flat")
    val currentPreset: StateFlow<String> = _currentPreset.asStateFlow()

    val availablePresets: Array<String> = try {
        nativeEngine?.getAvailablePresets() ?: DspPresets.names.toTypedArray()
    } catch (t: Throwable) {
        Log.w(TAG, "Error fetching presets: ${t.message}")
        DspPresets.names.toTypedArray()
    }

    init {
        try {
            nativeEngine?.setSampleRate(44100f)
            nativeEngine?.setNumBands(10)
        } catch (t: Throwable) {
            Log.w(TAG, "Error initializing native engine parameters: ${t.message}")
        }
        restoreState()
    }

    // ===== Persistensi state DSP =====
    private fun restoreState() {
        val p = prefs ?: return
        try {
            val preamp = p.getFloat(KEY_PREAMP, 0f)
            val gains = parseFloats(
                p.getString(KEY_GAINS, null),
                List(GlobalAudioEffectManager.BAND_COUNT) { 0f }
            )
            val freqs = parseFloats(
                p.getString(KEY_FREQS, null),
                GlobalAudioEffectManager.defaultBandFreqs
            )
            val qs = parseFloats(
                p.getString(KEY_QS, null),
                List(GlobalAudioEffectManager.BAND_COUNT) { 1.4f }
            )
            GlobalAudioEffectManager.restoreState(
                preampDb = preamp,
                bandGainsDb = gains,
                bandFreqsHz = freqs,
                bandQsList = qs,
                limiterEnabled = p.getBoolean(KEY_LIMITER_ENABLED, true),
                limiterThresholdDb = p.getFloat(KEY_LIMITER_THRESHOLD, -0.5f),
                limiterCeilingDb = p.getFloat(KEY_LIMITER_CEILING, -0.1f),
                limiterReleaseMs = p.getFloat(KEY_LIMITER_RELEASE, 50f),
                bassEnhanceEnabled = p.getBoolean(KEY_BASS_ENHANCE, false),
                stereoWidthEnabled = p.getBoolean(KEY_STEREO_WIDTH, false)
            )
            _currentPreset.value = p.getString(KEY_PRESET, "Flat") ?: "Flat"
            syncNativeFromState()
        } catch (t: Throwable) {
            Log.w(TAG, "Error restore state DSP: ${t.message}")
        }
    }

    private fun persistState() {
        val p = prefs ?: return
        try {
            p.edit()
                .putFloat(KEY_PREAMP, GlobalAudioEffectManager.preampDb.value)
                .putString(KEY_GAINS, encodeFloats(GlobalAudioEffectManager.bandGains.value))
                .putString(KEY_FREQS, encodeFloats(GlobalAudioEffectManager.bandFreqs.value))
                .putString(KEY_QS, encodeFloats(GlobalAudioEffectManager.bandQs.value))
                .putBoolean(KEY_LIMITER_ENABLED, GlobalAudioEffectManager.limiterEnabled.value)
                .putFloat(KEY_LIMITER_THRESHOLD, GlobalAudioEffectManager.limiterThresholdDb.value)
                .putFloat(KEY_LIMITER_CEILING, GlobalAudioEffectManager.limiterCeilingDb.value)
                .putFloat(KEY_LIMITER_RELEASE, GlobalAudioEffectManager.limiterReleaseMs.value)
                .putBoolean(KEY_BASS_ENHANCE, GlobalAudioEffectManager.bassEnhanceEnabled.value)
                .putBoolean(KEY_STEREO_WIDTH, GlobalAudioEffectManager.stereoWidthEnabled.value)
                .putString(KEY_PRESET, _currentPreset.value)
                .apply()
        } catch (t: Throwable) {
            Log.w(TAG, "Error persist state DSP: ${t.message}")
        }
    }

    private fun parseFloats(raw: String?, fallback: List<Float>): List<Float> {
        if (raw.isNullOrBlank()) return fallback
        return try {
            val parsed = raw.split(",").map { token ->
                val value = token.trim().toFloat()
                if (value.isFinite()) value else null
            }
            List(fallback.size) { i -> parsed.getOrNull(i) ?: fallback[i] }
        } catch (_: Throwable) {
            fallback
        }
    }

    private fun encodeFloats(values: List<Float>): String =
        values.joinToString(",") { it.toString() }

    private fun syncNativeFromState() {
        try {
            val freqs = GlobalAudioEffectManager.bandFreqs.value
            val qs = GlobalAudioEffectManager.bandQs.value
            val gains = GlobalAudioEffectManager.bandGains.value
            nativeEngine?.setPreamp(GlobalAudioEffectManager.preampDb.value)
            for (i in 0 until GlobalAudioEffectManager.BAND_COUNT) {
                nativeEngine?.setBandParameters(
                    i, 0,
                    freqs.getOrElse(i) { GlobalAudioEffectManager.defaultBandFreqs[i] },
                    qs.getOrElse(i) { 1.4f },
                    gains.getOrElse(i) { 0f },
                    true
                )
            }
            nativeEngine?.setLimiterEnabled(GlobalAudioEffectManager.limiterEnabled.value)
            nativeEngine?.setLimiterThreshold(GlobalAudioEffectManager.limiterThresholdDb.value)
            nativeEngine?.setLimiterRelease(GlobalAudioEffectManager.limiterReleaseMs.value)
        } catch (t: Throwable) {
            Log.w(TAG, "Error sync native engine: ${t.message}")
        }
    }

    // ===== Preamp =====
    fun setPreamp(gainDb: Float) {
        GlobalAudioEffectManager.setPreamp(gainDb)
        try {
            nativeEngine?.setPreamp(GlobalAudioEffectManager.preampDb.value)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting preamp: ${t.message}")
        }
        persistState()
    }

    // ===== Band EQ =====
    fun setBandGain(index: Int, gainDb: Float) {
        if (index !in 0 until GlobalAudioEffectManager.BAND_COUNT) return
        GlobalAudioEffectManager.setBandGain(index, gainDb)
        val freqs = GlobalAudioEffectManager.bandFreqs.value
        val qs = GlobalAudioEffectManager.bandQs.value
        val g = GlobalAudioEffectManager.bandGains.value
        try {
            nativeEngine?.setBandParameters(
                index, 0,
                freqs.getOrElse(index) { GlobalAudioEffectManager.defaultBandFreqs[index] },
                qs.getOrElse(index) { 1.4f },
                g.getOrElse(index) { 0f },
                true
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting band gain: ${t.message}")
        }
        persistState()
    }

    fun setBandFreq(index: Int, freqHz: Float) {
        if (index !in 0 until GlobalAudioEffectManager.BAND_COUNT) return
        GlobalAudioEffectManager.setBandFreq(index, freqHz)
        try {
            nativeEngine?.setBandFreq(index, freqHz)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting band freq: ${t.message}")
        }
        persistState()
    }

    fun setBandQ(index: Int, q: Float) {
        if (index !in 0 until GlobalAudioEffectManager.BAND_COUNT) return
        GlobalAudioEffectManager.setBandQ(index, q)
        try {
            nativeEngine?.setBandQ(index, q)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting band Q: ${t.message}")
        }
        persistState()
    }

    fun setBand(index: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        GlobalAudioEffectManager.setBand(index, freq, q, gainDb)
        try {
            nativeEngine?.setBandParameters(index, type, freq, q, gainDb, enabled)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting band: ${t.message}")
        }
        persistState()
    }

    // ===== Limiter =====
    fun setLimiterEnabled(enabled: Boolean) {
        GlobalAudioEffectManager.setLimiterEnabled(enabled)
        try {
            nativeEngine?.setLimiterEnabled(enabled)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter enabled: ${t.message}")
        }
        persistState()
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        GlobalAudioEffectManager.setLimiterThreshold(thresholdDb)
        try {
            nativeEngine?.setLimiterThreshold(GlobalAudioEffectManager.limiterThresholdDb.value)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter threshold: ${t.message}")
        }
        persistState()
    }

    fun setLimiterCeiling(ceilingDb: Float) {
        GlobalAudioEffectManager.setLimiterCeiling(ceilingDb)
        try {
            val threshold = GlobalAudioEffectManager.limiterThresholdDb.value
            val ceiling = GlobalAudioEffectManager.limiterCeilingDb.value
            nativeEngine?.setLimiterThreshold(minOf(threshold, ceiling))
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter ceiling: ${t.message}")
        }
        persistState()
    }

    fun setLimiterRelease(releaseMs: Float) {
        GlobalAudioEffectManager.setLimiterRelease(releaseMs)
        try {
            nativeEngine?.setLimiterRelease(GlobalAudioEffectManager.limiterReleaseMs.value)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter release: ${t.message}")
        }
        persistState()
    }

    // ===== Bass Enhance & Stereo Width =====
    fun setBassEnhance(enabled: Boolean) {
        GlobalAudioEffectManager.setBassEnhance(enabled)
        persistState()
    }

    fun setStereoWidth(enabled: Boolean) {
        GlobalAudioEffectManager.setStereoWidth(enabled)
        persistState()
    }

    // ===== Preset =====
    fun loadPreset(presetName: String) {
        _currentPreset.value = presetName
        val gains = DspPresets.gainsFor(presetName)
        GlobalAudioEffectManager.setBandGains(gains)
        try {
            nativeEngine?.loadPreset(presetName)
            nativeEngine?.setPreamp(GlobalAudioEffectManager.preampDb.value)
            val freqs = GlobalAudioEffectManager.bandFreqs.value
            val qs = GlobalAudioEffectManager.bandQs.value
            for (i in 0 until GlobalAudioEffectManager.BAND_COUNT) {
                nativeEngine?.setBandParameters(
                    i, 0,
                    freqs.getOrElse(i) { GlobalAudioEffectManager.defaultBandFreqs[i] },
                    qs.getOrElse(i) { 1.4f },
                    gains.getOrElse(i) { 0f },
                    true
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error loading preset: ${t.message}")
        }
        persistState()
    }

    fun setRealtimeMetering(enabled: Boolean) {
        GlobalAudioEffectManager.setRealtimeMeteringEnabled(enabled)
    }

    fun updateMeter() {
        // Meter global (VU/LUFS/GR) kini diperbarui oleh GlobalAudioEffectManager
        // dari Visualizer Session 0, bukan dari buffer uji native.
    }

    fun processTestBuffer(left: FloatArray, right: FloatArray) {
        try {
            val frames = minOf(left.size, right.size)
            if (frames > 0) nativeEngine?.processBuffer(left, right, frames)
            updateMeter()
        } catch (t: Throwable) {
            Log.w(TAG, "Error processing test buffer: ${t.message}")
        }
    }

    fun processGlobalBuffer(left: FloatArray, right: FloatArray, numFrames: Int) {
        try {
            val frames = minOf(numFrames, left.size, right.size)
            if (frames > 0) nativeEngine?.processBuffer(left, right, frames)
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
