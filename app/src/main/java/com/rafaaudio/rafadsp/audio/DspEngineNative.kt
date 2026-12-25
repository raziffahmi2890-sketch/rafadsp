package com.rafaaudio.rafadsp.audio

class DspEngineNative {
    companion object {
        init {
            System.loadLibrary("rafaeq_dsp")
        }
    }

    private var nativeHandle: Long = nativeCreateEngine()

    fun setSampleRate(sampleRate: Float) {
        nativeSetSampleRate(nativeHandle, sampleRate)
    }

    fun setNumBands(numBands: Int) {
        nativeSetNumBands(nativeHandle, numBands)
    }

    fun setBandParameters(bandIndex: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        nativeSetBandParameters(nativeHandle, bandIndex, type, freq, q, gainDb, enabled)
    }

    fun setBandFreq(bandIndex: Int, freq: Float) {
        nativeSetBandFreq(nativeHandle, bandIndex, freq)
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        nativeSetBandGain(nativeHandle, bandIndex, gainDb)
    }

    fun setBandQ(bandIndex: Int, q: Float) {
        nativeSetBandQ(nativeHandle, bandIndex, q)
    }

    fun getBandFreq(bandIndex: Int): Float {
        return nativeGetBandFreq(nativeHandle, bandIndex)
    }

    fun getBandGain(bandIndex: Int): Float {
        return nativeGetBandGain(nativeHandle, bandIndex)
    }

    fun getBandQ(bandIndex: Int): Float {
        return nativeGetBandQ(nativeHandle, bandIndex)
    }

    fun setPreamp(gainDb: Float) {
        nativeSetPreamp(nativeHandle, gainDb)
    }

    fun setLimiterEnabled(enabled: Boolean) {
        nativeSetLimiterEnabled(nativeHandle, enabled)
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        nativeSetLimiterThreshold(nativeHandle, thresholdDb)
    }

    fun setLimiterRelease(releaseMs: Float) {
        nativeSetLimiterRelease(nativeHandle, releaseMs)
    }

    fun getLimiterGainReductionDb(): Float {
        return nativeGetLimiterGainReductionDb(nativeHandle)
    }

    fun getAvailablePresets(): Array<String> {
        return nativeGetAvailablePresets(nativeHandle) ?: emptyArray()
    }

    fun loadPreset(presetName: String) {
        nativeLoadPreset(nativeHandle, presetName)
    }

    fun processBuffer(left: FloatArray, right: FloatArray, numFrames: Int) {
        nativeProcessBuffer(nativeHandle, left, right, numFrames)
    }

    fun release() {
        if (nativeHandle != 0L) {
            nativeDestroyEngine(nativeHandle)
            nativeHandle = 0L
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
