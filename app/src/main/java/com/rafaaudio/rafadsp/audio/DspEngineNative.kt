package com.rafaaudio.rafadsp.audio

import android.util.Log
import java.nio.ByteBuffer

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

    fun isReady(): Boolean = nativeHandle != 0L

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

    fun setSampleRate(sampleRate: Float) {
        if (nativeHandle == 0L) return
        try {
            nativeSetSampleRate(nativeHandle, sampleRate)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setSampleRate: ${t.message}")
        }
    }

    fun setNumBands(numBands: Int) {
        if (nativeHandle == 0L) return
        try {
            nativeSetNumBands(nativeHandle, numBands)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setNumBands: ${t.message}")
        }
    }

    fun setBandParameters(bandIndex: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        if (nativeHandle == 0L) return
        try {
            nativeSetBandParameters(nativeHandle, bandIndex, type, freq, q, gainDb, enabled)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setBandParameters: ${t.message}")
        }
    }

    fun setBandFreq(bandIndex: Int, freq: Float) {
        if (nativeHandle == 0L) return
        try {
            nativeSetBandFreq(nativeHandle, bandIndex, freq)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setBandFreq: ${t.message}")
        }
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        if (nativeHandle == 0L) return
        try {
            nativeSetBandGain(nativeHandle, bandIndex, gainDb)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setBandGain: ${t.message}")
        }
    }

    fun setBandQ(bandIndex: Int, q: Float) {
        if (nativeHandle == 0L) return
        try {
            nativeSetBandQ(nativeHandle, bandIndex, q)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setBandQ: ${t.message}")
        }
    }

    fun getBandFreq(bandIndex: Int): Float {
        if (nativeHandle == 0L) return 1000.0f
        return try {
            nativeGetBandFreq(nativeHandle, bandIndex)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getBandFreq: ${t.message}")
            1000.0f
        }
    }

    fun getBandGain(bandIndex: Int): Float {
        if (nativeHandle == 0L) return 0.0f
        return try {
            nativeGetBandGain(nativeHandle, bandIndex)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getBandGain: ${t.message}")
            0.0f
        }
    }

    fun getBandQ(bandIndex: Int): Float {
        if (nativeHandle == 0L) return 1.414f
        return try {
            nativeGetBandQ(nativeHandle, bandIndex)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getBandQ: ${t.message}")
            1.414f
        }
    }

    fun setPreamp(gainDb: Float) {
        if (nativeHandle == 0L) return
        try {
            nativeSetPreamp(nativeHandle, gainDb)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setPreamp: ${t.message}")
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        if (nativeHandle == 0L) return
        try {
            nativeSetLimiterEnabled(nativeHandle, enabled)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setLimiterEnabled: ${t.message}")
        }
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        if (nativeHandle == 0L) return
        try {
            nativeSetLimiterThreshold(nativeHandle, thresholdDb)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setLimiterThreshold: ${t.message}")
        }
    }

    fun setLimiterRelease(releaseMs: Float) {
        if (nativeHandle == 0L) return
        try {
            nativeSetLimiterRelease(nativeHandle, releaseMs)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setLimiterRelease: ${t.message}")
        }
    }

    fun setLimiterCeiling(ceilingDb: Float) {
        if (nativeHandle == 0L) return
        try {
            nativeSetLimiterCeiling(nativeHandle, ceilingDb)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in setLimiterCeiling: ${t.message}")
        }
    }

    fun getLimiterGainReductionDb(): Float {
        if (nativeHandle == 0L) return 0.0f
        return try {
            nativeGetLimiterGainReductionDb(nativeHandle)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getLimiterGainReductionDb: ${t.message}")
            0.0f
        }
    }

    fun getOutputLevelLeftDb(): Float {
        if (nativeHandle == 0L) return -120.0f
        return try {
            nativeGetOutputLevelLeftDb(nativeHandle)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getOutputLevelLeftDb: ${t.message}")
            -120.0f
        }
    }

    fun getOutputLevelRightDb(): Float {
        if (nativeHandle == 0L) return -120.0f
        return try {
            nativeGetOutputLevelRightDb(nativeHandle)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getOutputLevelRightDb: ${t.message}")
            -120.0f
        }
    }

    fun getOutputLevelLufsDb(): Float {
        if (nativeHandle == 0L) return -120.0f
        return try {
            nativeGetOutputLevelLufsDb(nativeHandle)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getOutputLevelLufsDb: ${t.message}")
            -120.0f
        }
    }

    fun getAvailablePresets(): Array<String> {
        if (nativeHandle == 0L) return arrayOf("Flat", "Bass Boost", "Electronic / Horeg", "Rock / Pop", "Vocal / Acoustic", "Classical")
        return try {
            nativeGetAvailablePresets(nativeHandle) ?: arrayOf("Flat", "Bass Boost", "Electronic / Horeg", "Rock / Pop", "Vocal / Acoustic", "Classical")
        } catch (t: Throwable) {
            Log.e(TAG, "Error in getAvailablePresets: ${t.message}")
            arrayOf("Flat", "Bass Boost", "Electronic / Horeg", "Rock / Pop", "Vocal / Acoustic", "Classical")
        }
    }

    fun loadPreset(presetName: String) {
        if (nativeHandle == 0L) return
        try {
            nativeLoadPreset(nativeHandle, presetName)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in loadPreset: ${t.message}")
        }
    }

    fun processBuffer(left: FloatArray, right: FloatArray, numFrames: Int) {
        if (nativeHandle == 0L) return
        try {
            nativeProcessBuffer(nativeHandle, left, right, numFrames)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in processBuffer: ${t.message}")
        }
    }

    /**
     * Real-time-safe processing path using pre-allocated direct FloatBuffers.
     * No Java array pinning/copy is performed by JNI on the audio thread.
     */
    fun processBufferDirect(left: ByteBuffer, right: ByteBuffer, numFrames: Int) {
        if (nativeHandle == 0L) return
        try {
            nativeProcessDirect(nativeHandle, left, right, numFrames)
        } catch (t: Throwable) {
            Log.e(TAG, "Error in processBufferDirect: ${t.message}")
        }
    }

    fun release() {
        if (nativeHandle != 0L) {
            try {
                nativeDestroyEngine(nativeHandle)
            } catch (t: Throwable) {
                Log.e(TAG, "Error in release: ${t.message}")
            } finally {
                nativeHandle = 0L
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
    private external fun nativeSetLimiterCeiling(handle: Long, ceilingDb: Float)
    private external fun nativeGetLimiterGainReductionDb(handle: Long): Float
    private external fun nativeGetOutputLevelLeftDb(handle: Long): Float
    private external fun nativeGetOutputLevelRightDb(handle: Long): Float
    private external fun nativeGetOutputLevelLufsDb(handle: Long): Float
    private external fun nativeGetAvailablePresets(handle: Long): Array<String>?
    private external fun nativeLoadPreset(handle: Long, presetName: String)
    private external fun nativeProcessBuffer(handle: Long, left: FloatArray, right: FloatArray, numFrames: Int)
    private external fun nativeProcessDirect(handle: Long, left: ByteBuffer, right: ByteBuffer, numFrames: Int)
}
