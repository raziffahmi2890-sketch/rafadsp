package com.rafaaudio.rafadsp.audio

import android.util.Log

class DspEngineNative {
    companion object {
        private const val TAG = "DspEngineNative"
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

    // Semua pemanggilan JNI diserialisasi agar release() tidak pernah berjalan
    // bersamaan dengan pemrosesan/setter di thread lain (mencegah use-after-free).
    private val nativeLock = Any()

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

    private fun <T> withHandle(fallback: T, action: (Long) -> T): T {
        synchronized(nativeLock) {
            val handle = nativeHandle
            if (handle == 0L) return fallback
            return try {
                action(handle)
            } catch (t: Throwable) {
                Log.e(TAG, "Native DSP call failed: ${t.message}", t)
                fallback
            }
        }
    }

    private fun defaultPresets(): Array<String> = DspPresets.names.toTypedArray()

    fun setSampleRate(sampleRate: Float) {
        if (!sampleRate.isFinite() || sampleRate <= 0f) return
        withHandle(Unit) { nativeSetSampleRate(it, sampleRate) }
    }

    fun setNumBands(numBands: Int) {
        if (numBands <= 0) return
        withHandle(Unit) { nativeSetNumBands(it, numBands) }
    }

    fun setBandParameters(bandIndex: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        if (bandIndex < 0 || !freq.isFinite() || !q.isFinite() || !gainDb.isFinite()) return
        withHandle(Unit) { nativeSetBandParameters(it, bandIndex, type, freq, q, gainDb, enabled) }
    }

    fun setBandFreq(bandIndex: Int, freq: Float) {
        if (bandIndex < 0 || !freq.isFinite()) return
        withHandle(Unit) { nativeSetBandFreq(it, bandIndex, freq) }
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        if (bandIndex < 0 || !gainDb.isFinite()) return
        withHandle(Unit) { nativeSetBandGain(it, bandIndex, gainDb) }
    }

    fun setBandQ(bandIndex: Int, q: Float) {
        if (bandIndex < 0 || !q.isFinite()) return
        withHandle(Unit) { nativeSetBandQ(it, bandIndex, q) }
    }

    fun getBandFreq(bandIndex: Int): Float {
        if (bandIndex < 0) return 1000.0f
        return withHandle(1000.0f) { nativeGetBandFreq(it, bandIndex) }
    }

    fun getBandGain(bandIndex: Int): Float {
        if (bandIndex < 0) return 0.0f
        return withHandle(0.0f) { nativeGetBandGain(it, bandIndex) }
    }

    fun getBandQ(bandIndex: Int): Float {
        if (bandIndex < 0) return 1.414f
        return withHandle(1.414f) { nativeGetBandQ(it, bandIndex) }
    }

    fun setPreamp(gainDb: Float) {
        if (!gainDb.isFinite()) return
        withHandle(Unit) { nativeSetPreamp(it, gainDb) }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        withHandle(Unit) { nativeSetLimiterEnabled(it, enabled) }
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        if (!thresholdDb.isFinite()) return
        withHandle(Unit) { nativeSetLimiterThreshold(it, thresholdDb) }
    }

    fun setLimiterRelease(releaseMs: Float) {
        if (!releaseMs.isFinite()) return
        withHandle(Unit) { nativeSetLimiterRelease(it, releaseMs) }
    }

    fun getLimiterGainReductionDb(): Float =
        withHandle(0.0f) { nativeGetLimiterGainReductionDb(it) }

    fun getAvailablePresets(): Array<String> =
        withHandle(defaultPresets()) { nativeGetAvailablePresets(it) ?: defaultPresets() }

    fun loadPreset(presetName: String) {
        withHandle(Unit) { nativeLoadPreset(it, presetName) }
    }

    fun processBuffer(left: FloatArray, right: FloatArray, numFrames: Int) {
        val frames = minOf(numFrames, left.size, right.size)
        if (frames <= 0) return
        withHandle(Unit) { nativeProcessBuffer(it, left, right, frames) }
    }

    fun release() {
        synchronized(nativeLock) {
            val handle = nativeHandle
            if (handle != 0L) {
                try {
                    nativeDestroyEngine(handle)
                } catch (t: Throwable) {
                    Log.e(TAG, "Error in release: ${t.message}", t)
                } finally {
                    nativeHandle = 0L
                }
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
