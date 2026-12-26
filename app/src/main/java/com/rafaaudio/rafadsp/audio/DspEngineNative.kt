package com.rafaaudio.rafadsp.audio

import android.util.Log

class DspEngineNative {
    companion object {
        private const val TAG = "DspEngineNative"
        private val DEFAULT_PRESETS = arrayOf(
            "Flat",
            "Bass Boost",
            "Electronic / Horeg",
            "Rock / Pop",
            "Vocal / Acoustic",
            "Classical"
        )
        private var isLibraryLoaded = false

        init {
            try {
                System.loadLibrary("rafaeq_dsp")
                isLibraryLoaded = true
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to load native library rafaeq_dsp: ${t.message}", t)
                isLibraryLoaded = false
            }
        }

        fun isNativeSupported(): Boolean = isLibraryLoaded
    }

    private var numBands: Int = 10

    private var nativeHandle: Long = if (isLibraryLoaded) {
        try {
            nativeCreateEngine()
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to create native engine: ${t.message}", t)
            0L
        }
    } else {
        0L
    }

    private fun isValidHandle(): Boolean = nativeHandle != 0L

    private fun safeFloat(value: Float, fallback: Float, min: Float, max: Float): Float {
        if (!value.isFinite()) return fallback
        return value.coerceIn(min, max)
    }

    private fun isValidBandIndex(bandIndex: Int): Boolean =
        bandIndex >= 0 && bandIndex < numBands

    fun setSampleRate(sampleRate: Float) {
        if (!isValidHandle()) return
        val safeSampleRate = safeFloat(sampleRate, 44100f, 8000f, 384000f)
        try {
            nativeSetSampleRate(nativeHandle, safeSampleRate)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setSampleRate: ${t.message}")
        }
    }

    fun setNumBands(numBands: Int) {
        if (!isValidHandle()) return
        val safeNumBands = numBands.coerceIn(1, 64)
        try {
            nativeSetNumBands(nativeHandle, safeNumBands)
            this.numBands = safeNumBands
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setNumBands: ${t.message}")
        }
    }

    fun setBandParameters(bandIndex: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        if (!isValidHandle() || !isValidBandIndex(bandIndex)) return
        val safeType = type.coerceIn(0, 4)
        val safeFreq = safeFloat(freq, 1000f, 20f, 20000f)
        val safeQ = safeFloat(q, 1.414f, 0.1f, 30f)
        val safeGain = safeFloat(gainDb, 0f, -60f, 60f)
        try {
            nativeSetBandParameters(nativeHandle, bandIndex, safeType, safeFreq, safeQ, safeGain, enabled)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setBandParameters: ${t.message}")
        }
    }

    fun setBandFreq(bandIndex: Int, freq: Float) {
        if (!isValidHandle() || !isValidBandIndex(bandIndex)) return
        val safeFreq = safeFloat(freq, 1000f, 20f, 20000f)
        try {
            nativeSetBandFreq(nativeHandle, bandIndex, safeFreq)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setBandFreq: ${t.message}")
        }
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        if (!isValidHandle() || !isValidBandIndex(bandIndex)) return
        val safeGain = safeFloat(gainDb, 0f, -60f, 60f)
        try {
            nativeSetBandGain(nativeHandle, bandIndex, safeGain)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setBandGain: ${t.message}")
        }
    }

    fun setBandQ(bandIndex: Int, q: Float) {
        if (!isValidHandle() || !isValidBandIndex(bandIndex)) return
        val safeQ = safeFloat(q, 1.414f, 0.1f, 30f)
        try {
            nativeSetBandQ(nativeHandle, bandIndex, safeQ)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setBandQ: ${t.message}")
        }
    }

    fun getBandFreq(bandIndex: Int): Float {
        if (!isValidHandle() || !isValidBandIndex(bandIndex)) return 1000.0f
        return try {
            val value = nativeGetBandFreq(nativeHandle, bandIndex)
            safeFloat(value, 1000f, 20f, 20000f)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getBandFreq: ${t.message}")
            1000.0f
        }
    }

    fun getBandGain(bandIndex: Int): Float {
        if (!isValidHandle() || !isValidBandIndex(bandIndex)) return 0.0f
        return try {
            val value = nativeGetBandGain(nativeHandle, bandIndex)
            safeFloat(value, 0f, -60f, 60f)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getBandGain: ${t.message}")
            0.0f
        }
    }

    fun getBandQ(bandIndex: Int): Float {
        if (!isValidHandle() || !isValidBandIndex(bandIndex)) return 1.414f
        return try {
            val value = nativeGetBandQ(nativeHandle, bandIndex)
            safeFloat(value, 1.414f, 0.1f, 30f)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getBandQ: ${t.message}")
            1.414f
        }
    }

    fun setPreamp(gainDb: Float) {
        if (!isValidHandle()) return
        val safeGain = safeFloat(gainDb, 0f, -60f, 60f)
        try {
            nativeSetPreamp(nativeHandle, safeGain)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setPreamp: ${t.message}")
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        if (!isValidHandle()) return
        try {
            nativeSetLimiterEnabled(nativeHandle, enabled)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setLimiterEnabled: ${t.message}")
        }
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        if (!isValidHandle()) return
        val safeThreshold = safeFloat(thresholdDb, -0.5f, -60f, 0f)
        try {
            nativeSetLimiterThreshold(nativeHandle, safeThreshold)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setLimiterThreshold: ${t.message}")
        }
    }

    fun setLimiterRelease(releaseMs: Float) {
        if (!isValidHandle()) return
        val safeRelease = safeFloat(releaseMs, 50f, 0.5f, 5000f)
        try {
            nativeSetLimiterRelease(nativeHandle, safeRelease)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setLimiterRelease: ${t.message}")
        }
    }

    fun getLimiterGainReductionDb(): Float {
        if (!isValidHandle()) return 0.0f
        return try {
            val value = nativeGetLimiterGainReductionDb(nativeHandle)
            safeFloat(value, 0f, -120f, 0f)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getLimiterGainReductionDb: ${t.message}")
            0.0f
        }
    }

    fun getAvailablePresets(): Array<String> {
        if (!isValidHandle()) return DEFAULT_PRESETS
        return try {
            val presetArray = nativeGetAvailablePresets(nativeHandle)
            val sanitized = presetArray
                ?.mapNotNull { it?.takeIf { name -> name.isNotBlank() } }
                ?.toTypedArray()
            if (sanitized.isNullOrEmpty()) DEFAULT_PRESETS else sanitized
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getAvailablePresets: ${t.message}")
            DEFAULT_PRESETS
        }
    }

    fun loadPreset(presetName: String) {
        if (!isValidHandle() || presetName.isBlank()) return
        try {
            nativeLoadPreset(nativeHandle, presetName)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in loadPreset: ${t.message}")
        }
    }

    fun processBuffer(left: FloatArray, right: FloatArray, numFrames: Int) {
        if (!isValidHandle()) return
        val frames = minOf(numFrames, left.size, right.size)
        if (frames <= 0) return
        try {
            nativeProcessBuffer(nativeHandle, left, right, frames)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in processBuffer: ${t.message}")
        }
    }

    fun release() {
        if (nativeHandle != 0L) {
            val handle = nativeHandle
            nativeHandle = 0L
            try {
                nativeDestroyEngine(handle)
            } catch (t: Throwable) {
                Log.e(TAG, "Error in release: ${t.message}")
            }
        }
    }

    private external fun nativeCreateEngine(): Long
    private external fun nativeDestroyEngine(handle: Long)
    private external fun nativeSetSampleRate(handle: Long, sampleRate: Float)
    private external fun nativeSetNumBands(handle: Long, numBands: Int)
    private external fun nativeSetBandParameters(handle: Long, bandIndex: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean)
    private external fun nativeSetBandFreq(handle: Long, bandIndex: Int, freq: Float)
    private external fun nativeSetBandGain(handle: Long, bandIndex: Int, gainDb: Float)
    private external fun nativeSetBandQ(handle: Long, bandIndex: Int, q: Float)
    private external fun nativeGetBandFreq(handle: Long, bandIndex: Int): Float
    private external fun nativeGetBandGain(handle: Long, bandIndex: Int): Float
    private external fun nativeGetBandQ(handle: Long, bandIndex: Int): Float
    private external fun nativeSetPreamp(handle: Long, gainDb: Float)
    private external fun nativeSetLimiterEnabled(handle: Long, enabled: Boolean)
    private external fun nativeSetLimiterThreshold(handle: Long, thresholdDb: Float)
    private external fun nativeSetLimiterRelease(handle: Long, releaseMs: Float)
    private external fun nativeGetLimiterGainReductionDb(handle: Long): Float
    private external fun nativeGetAvailablePresets(handle: Long): Array<String>?
    private external fun nativeLoadPreset(handle: Long, presetName: String)
    private external fun nativeProcessBuffer(handle: Long, left: FloatArray, right: FloatArray, numFrames: Int)
}
