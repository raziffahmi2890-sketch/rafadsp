package com.rafaaudio.rafadsp.audio

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * GlobalAudioEffectManager (Thread-Safe Singleton)
 *
 * Mengatur pemrosesan audio global HP pada Session 0 (Global Output Mix)
 * menggunakan Android AudioEffects (DynamicsProcessing / Equalizer / BassBoost)
 * secara in-place di dalam AudioFlinger tanpa membuat aliran audio baru (0% Doubling / Echo).
 */
object GlobalAudioEffectManager {
    private const val TAG = "GlobalAudioEffectMgr"
    const val GLOBAL_AUDIO_SESSION_ID = 0

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    private var activeDynamicsProcessing: DynamicsProcessing? = null
    @Volatile
    private var activeEqualizer: Equalizer? = null
    @Volatile
    private var activeBassBoost: BassBoost? = null

    private var currentPreampDb = 0f
    private val currentBandGains = FloatArray(5) { 0f }
    private var currentLimiterEnabled = true
    private var currentLimiterThreshold = -0.5f
    private var currentLimiterRelease = 50f

    private val lock = Any()

    fun start(
        preampDb: Float = 0f,
        bandGainsDb: FloatArray = FloatArray(5) { 0f },
        limiterEnabled: Boolean = true,
        limiterThresholdDb: Float = -0.5f,
        limiterReleaseMs: Float = 50f
    ): Boolean {
        synchronized(lock) {
            currentPreampDb = preampDb
            bandGainsDb.copyInto(currentBandGains, 0, 0, minOf(bandGainsDb.size, 5))
            currentLimiterEnabled = limiterEnabled
            currentLimiterThreshold = limiterThresholdDb
            currentLimiterRelease = limiterReleaseMs

            if (_isRunning.value) {
                Log.w(TAG, "Global Audio Effect sudah berjalan, memperbarui parameter.")
                updateEqBands(currentPreampDb, currentBandGains)
                updateLimiter(currentLimiterEnabled, currentLimiterThreshold, currentLimiterRelease)
                return true
            }

            releaseAllExistingEffects()

            var success = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                success = initDynamicsProcessing(
                    sessionId = GLOBAL_AUDIO_SESSION_ID,
                    preampDb = currentPreampDb,
                    bandGainsDb = currentBandGains,
                    limiterEnabled = currentLimiterEnabled,
                    limiterThresholdDb = currentLimiterThreshold,
                    limiterReleaseMs = currentLimiterRelease
                )
            }

            if (!success) {
                success = initLegacyEqualizer(GLOBAL_AUDIO_SESSION_ID, currentBandGains)
            }

            if (success) {
                _isRunning.value = true
                _lastError.value = null
                Log.i(TAG, "Global Audio Effect (Session 0 In-Place) berhasil diaktifkan.")
            } else {
                val msg = "Gagal mengaktifkan efek audio global sistem"
                _lastError.value = msg
                Log.e(TAG, msg)
            }
            return success
        }
    }

    private fun releaseAllExistingEffects() {
        try {
            activeDynamicsProcessing?.let {
                try { it.setEnabled(false) } catch (_: Throwable) {}
                try { it.release() } catch (_: Throwable) {}
            }
            activeDynamicsProcessing = null

            activeEqualizer?.let {
                try { it.setEnabled(false) } catch (_: Throwable) {}
                try { it.release() } catch (_: Throwable) {}
            }
            activeEqualizer = null

            activeBassBoost?.let {
                try { it.setEnabled(false) } catch (_: Throwable) {}
                try { it.release() } catch (_: Throwable) {}
            }
            activeBassBoost = null
            Log.d(TAG, "Semua instance efek audio sebelumnya berhasil dilepaskan.")
        } catch (t: Throwable) {
            Log.w(TAG, "Error saat melepaskan efek audio lama: ${t.message}")
        }
    }

    private fun initDynamicsProcessing(
        sessionId: Int,
        preampDb: Float,
        bandGainsDb: FloatArray,
        limiterEnabled: Boolean,
        limiterThresholdDb: Float,
        limiterReleaseMs: Float
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            val channelCount = 2
            val numBands = 5
            val freqs = floatArrayOf(60f, 250f, 1000f, 4000f, 12000f)

            val configBuilder = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                channelCount,
                true,
                numBands,
                false,
                0,
                false,
                0,
                limiterEnabled
            )

            val dp = DynamicsProcessing(0, sessionId, configBuilder.build())

            for (i in 0 until numBands) {
                val gain = bandGainsDb.getOrElse(i) { 0f } + preampDb
                val band = DynamicsProcessing.EqBand(true, freqs[i], gain)
                dp.setPreEqBandAllChannelsTo(i, band)
            }

            val limiterConfig = DynamicsProcessing.Limiter(
                true,
                limiterEnabled,
                0,
                1f,
                limiterReleaseMs.coerceIn(5f, 1000f),
                10f,
                limiterThresholdDb,
                0f
            )
            dp.setLimiterAllChannelsTo(limiterConfig)

            dp.setEnabled(true)
            activeDynamicsProcessing = dp
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal inisialisasi DynamicsProcessing: ${t.message}")
            false
        }
    }

    private fun initLegacyEqualizer(sessionId: Int, bandGainsDb: FloatArray): Boolean {
        return try {
            val eq = Equalizer(0, sessionId)
            eq.setEnabled(true)
            val numBands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()

            for (i in 0 until numBands) {
                val gainDb = bandGainsDb.getOrElse(i) { 0f }
                val mb = (gainDb * 100f).toInt().coerceIn(minMb, maxMb)
                eq.setBandLevel(i.toShort(), mb.toShort())
            }
            activeEqualizer = eq
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal inisialisasi Legacy Equalizer: ${t.message}")
            false
        }
    }

    fun updatePreamp(preampDb: Float) {
        currentPreampDb = preampDb
        updateEqBands(currentPreampDb, currentBandGains)
    }

    fun updateBandGain(index: Int, gainDb: Float) {
        if (index in 0 until 5) {
            currentBandGains[index] = gainDb
            updateEqBands(currentPreampDb, currentBandGains)
        }
    }

    fun updateEqBands(preampDb: Float, bandGainsDb: FloatArray) {
        if (!_isRunning.value) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dp = activeDynamicsProcessing ?: return
            val freqs = floatArrayOf(60f, 250f, 1000f, 4000f, 12000f)
            for (i in 0 until 5) {
                try {
                    val gain = bandGainsDb.getOrElse(i) { 0f } + preampDb
                    val band = DynamicsProcessing.EqBand(true, freqs[i], gain)
                    dp.setPreEqBandAllChannelsTo(i, band)
                } catch (_: Throwable) {}
            }
        }
    }

    fun updateLimiter(enabled: Boolean, thresholdDb: Float, releaseMs: Float) {
        currentLimiterEnabled = enabled
        currentLimiterThreshold = thresholdDb
        currentLimiterRelease = releaseMs
        if (!_isRunning.value) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dp = activeDynamicsProcessing ?: return
            try {
                val limiter = DynamicsProcessing.Limiter(
                    true,
                    enabled,
                    0,
                    1f,
                    releaseMs.coerceIn(5f, 1000f),
                    10f,
                    thresholdDb,
                    0f
                )
                dp.setLimiterAllChannelsTo(limiter)
            } catch (_: Throwable) {}
        }
    }

    fun stop() {
        synchronized(lock) {
            try {
                releaseAllExistingEffects()
                _isRunning.value = false
                Log.i(TAG, "Global Audio Effect dihentikan sepenuhnya.")
            } catch (t: Throwable) {
                Log.w(TAG, "Error saat menghentikan Global Audio Effect: ${t.message}")
            }
        }
    }
}
