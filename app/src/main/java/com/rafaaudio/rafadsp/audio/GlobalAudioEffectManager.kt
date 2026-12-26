package com.rafaaudio.rafadsp.audio

import android.annotation.SuppressLint
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * GlobalAudioEffectManager (Thread-Safe Singleton)
 *
 * Mengatur pemrosesan audio global HP pada Session 0 (Global Output Mix)
 * menggunakan Android AudioEffects (DynamicsProcessing / Equalizer / Virtualizer)
 * secara in-place di dalam AudioFlinger tanpa membuat aliran audio baru (0% Doubling / Echo).
 *
 * Seluruh state DSP disimpan di sini sebagai sumber kebenaran tunggal sehingga
 * perubahan dari UI selalu tersinkron ke efek global meskipun efek belum berjalan,
 * dan tetap bertahan ketika layar/tab Compose dibuat ulang.
 */
object GlobalAudioEffectManager {
    private const val TAG = "GlobalAudioEffectMgr"
    const val GLOBAL_AUDIO_SESSION_ID = 0
    const val BAND_COUNT = 5

    val defaultBandFreqs: List<Float> = listOf(60f, 250f, 1000f, 4000f, 12000f)
    private val defaultBandQs: List<Float> = listOf(1.4f, 1.4f, 1.4f, 1.4f, 1.4f)

    private val lock = Any()

    // ----- State DSP (sumber kebenaran tunggal) -----
    private val _preampDb = MutableStateFlow(0f)
    val preampDb: StateFlow<Float> = _preampDb.asStateFlow()

    private val _bandGains = MutableStateFlow(List(BAND_COUNT) { 0f })
    val bandGains: StateFlow<List<Float>> = _bandGains.asStateFlow()

    private val _bandFreqs = MutableStateFlow(defaultBandFreqs)
    val bandFreqs: StateFlow<List<Float>> = _bandFreqs.asStateFlow()

    private val _bandQs = MutableStateFlow(defaultBandQs)
    val bandQs: StateFlow<List<Float>> = _bandQs.asStateFlow()

    private val _limiterEnabled = MutableStateFlow(true)
    val limiterEnabled: StateFlow<Boolean> = _limiterEnabled.asStateFlow()

    private val _limiterThresholdDb = MutableStateFlow(-0.5f)
    val limiterThresholdDb: StateFlow<Float> = _limiterThresholdDb.asStateFlow()

    private val _limiterCeilingDb = MutableStateFlow(-0.1f)
    val limiterCeilingDb: StateFlow<Float> = _limiterCeilingDb.asStateFlow()

    private val _limiterReleaseMs = MutableStateFlow(50f)
    val limiterReleaseMs: StateFlow<Float> = _limiterReleaseMs.asStateFlow()

    private val _bassEnhanceEnabled = MutableStateFlow(false)
    val bassEnhanceEnabled: StateFlow<Boolean> = _bassEnhanceEnabled.asStateFlow()

    private val _stereoWidthEnabled = MutableStateFlow(false)
    val stereoWidthEnabled: StateFlow<Boolean> = _stereoWidthEnabled.asStateFlow()

    // True hanya jika Virtualizer global berhasil diaktifkan pada perangkat ini.
    private val _stereoWidthActive = MutableStateFlow(false)
    val stereoWidthActive: StateFlow<Boolean> = _stereoWidthActive.asStateFlow()

    // ----- Status global -----
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    // ----- Meter nyata dari Visualizer Session 0 -----
    private val _meterAvailable = MutableStateFlow(false)
    val meterAvailable: StateFlow<Boolean> = _meterAvailable.asStateFlow()

    private val _leftLevelDb = MutableStateFlow(-96f)
    val leftLevelDb: StateFlow<Float> = _leftLevelDb.asStateFlow()

    private val _rightLevelDb = MutableStateFlow(-96f)
    val rightLevelDb: StateFlow<Float> = _rightLevelDb.asStateFlow()

    private val _lufsLevel = MutableStateFlow(-96f)
    val lufsLevel: StateFlow<Float> = _lufsLevel.asStateFlow()

    // Estimasi gain reduction dari peak output Visualizer dibanding threshold limiter.
    // API DynamicsProcessing tidak menyediakan nilai gain reduction secara langsung.
    private val _gainReductionDb = MutableStateFlow(0f)
    val gainReductionDb: StateFlow<Float> = _gainReductionDb.asStateFlow()

    // ----- Efek aktif -----
    @Volatile
    private var activeDynamicsProcessing: DynamicsProcessing? = null
    @Volatile
    private var activeEqualizer: Equalizer? = null
    @Volatile
    private var activeVirtualizer: Virtualizer? = null
    @Volatile
    private var activeVisualizer: Visualizer? = null

    private var meterJob: Job? = null
    private val meterScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // =====================================================================
    // Restore state (dipakai saat memuat preferensi tersimpan)
    // =====================================================================
    fun restoreState(
        preampDb: Float,
        bandGainsDb: List<Float>,
        bandFreqsHz: List<Float>,
        bandQsList: List<Float>,
        limiterEnabled: Boolean,
        limiterThresholdDb: Float,
        limiterCeilingDb: Float,
        limiterReleaseMs: Float,
        bassEnhanceEnabled: Boolean,
        stereoWidthEnabled: Boolean
    ) {
        synchronized(lock) {
            _preampDb.value = preampDb.coerceIn(-24f, 24f)
            _bandGains.value = normalizeList(bandGainsDb, List(BAND_COUNT) { 0f }, -24f, 24f)
            _bandFreqs.value = normalizeList(bandFreqsHz, defaultBandFreqs, 20f, 20000f)
            _bandQs.value = normalizeList(bandQsList, defaultBandQs, 0.3f, 12f)
            _limiterEnabled.value = limiterEnabled
            _limiterThresholdDb.value = limiterThresholdDb.coerceIn(-60f, 0f)
            _limiterCeilingDb.value = limiterCeilingDb.coerceIn(-60f, 0f)
            _limiterReleaseMs.value = limiterReleaseMs.coerceIn(5f, 1000f)
            _bassEnhanceEnabled.value = bassEnhanceEnabled
            _stereoWidthEnabled.value = stereoWidthEnabled
            if (_isRunning.value) {
                applyEqLimiterLocked()
                applyVirtualizerLocked()
            }
        }
    }

    private fun normalizeList(
        source: List<Float>,
        fallback: List<Float>,
        min: Float,
        max: Float
    ): List<Float> = List(BAND_COUNT) { i ->
        source.getOrElse(i) { fallback.getOrElse(i) { 0f } }.coerceIn(min, max)
    }

    // =====================================================================
    // Start / Stop
    // =====================================================================
    fun start(): Boolean {
        synchronized(lock) {
            if (_isRunning.value) {
                Log.w(TAG, "Global Audio Effect sudah berjalan, menerapkan state terkini.")
                applyEqLimiterLocked()
                applyVirtualizerLocked()
                return true
            }

            releaseAllExistingEffectsLocked()

            var success = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                success = initDynamicsProcessingLocked()
            }
            if (!success) {
                success = initLegacyEqualizerLocked()
            }

            if (success) {
                _isRunning.value = true
                _lastError.value = null
                applyEqLimiterLocked()
                applyVirtualizerLocked()
                startMeteringLocked()
                Log.i(TAG, "Global Audio Effect (Session 0 In-Place) berhasil diaktifkan.")
            } else {
                val msg = "Gagal mengaktifkan efek audio global sistem"
                _lastError.value = msg
                Log.e(TAG, msg)
            }
            return success
        }
    }

    fun stop() {
        synchronized(lock) {
            try {
                stopMeteringLocked()
                releaseAllExistingEffectsLocked()
                _isRunning.value = false
                Log.i(TAG, "Global Audio Effect dihentikan sepenuhnya.")
            } catch (t: Throwable) {
                Log.w(TAG, "Error saat menghentikan Global Audio Effect: ${t.message}")
            }
        }
    }

    private fun releaseAllExistingEffectsLocked() {
        try {
            releaseVirtualizerLocked()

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
            Log.d(TAG, "Semua instance efek audio sebelumnya berhasil dilepaskan.")
        } catch (t: Throwable) {
            Log.w(TAG, "Error saat melepaskan efek audio lama: ${t.message}")
        }
    }

    // =====================================================================
    // Inisialisasi DynamicsProcessing (API 28+)
    // =====================================================================
    private fun initDynamicsProcessingLocked(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            val channelCount = 2
            val configBuilder = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                channelCount,
                true,               // preEqInUse
                BAND_COUNT,         // preEqBandCount
                false,              // mbcInUse
                0,
                false,              // postEqInUse
                0,
                true                // limiterInUse (selalu stage aktif agar toggle runtime berfungsi)
            )

            val dp = DynamicsProcessing(0, GLOBAL_AUDIO_SESSION_ID, configBuilder.build())
            activeDynamicsProcessing = dp
            // Terapkan seluruh state sebelum enable agar tidak ada suara tanpa proses.
            applyDynamicsLocked(dp)
            dp.setEnabled(true)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal inisialisasi DynamicsProcessing: ${t.message}")
            try { activeDynamicsProcessing?.release() } catch (_: Throwable) {}
            activeDynamicsProcessing = null
            false
        }
    }

    private fun initLegacyEqualizerLocked(): Boolean {
        return try {
            val eq = Equalizer(0, GLOBAL_AUDIO_SESSION_ID)
            activeEqualizer = eq
            applyLegacyEqLocked(eq)
            eq.setEnabled(true)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal inisialisasi Legacy Equalizer: ${t.message}")
            try { activeEqualizer?.release() } catch (_: Throwable) {}
            activeEqualizer = null
            false
        }
    }

    // =====================================================================
    // Penerapan state ke efek aktif
    // =====================================================================
    private fun applyEqLimiterLocked() {
        if (!_isRunning.value) return
        try {
            val dp = activeDynamicsProcessing
            if (dp != null) {
                applyDynamicsLocked(dp)
                return
            }
            activeEqualizer?.let { applyLegacyEqLocked(it) }
        } catch (t: Throwable) {
            Log.w(TAG, "Gagal menerapkan state DSP global: ${t.message}")
        }
    }

    private fun bassBoostPerBand(): List<Float> =
        if (_bassEnhanceEnabled.value) listOf(5f, 2f, 0f, 0f, 0f) else List(BAND_COUNT) { 0f }

    private fun applyDynamicsLocked(dp: DynamicsProcessing) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return

        // Preamp memakai input gain (dB) sehingga terpisah dari kurva EQ.
        dp.setInputGainAllChannelsTo(_preampDb.value.coerceIn(-24f, 24f))

        // Band frekuensi harus tidak menurun (monoton) untuk DynamicsProcessing.
        val cutoffs = sanitizedCutoffs()
        val gains = _bandGains.value
        val bass = bassBoostPerBand()
        for (i in 0 until BAND_COUNT) {
            val gain = (gains.getOrElse(i) { 0f } + bass.getOrElse(i) { 0f }).coerceIn(-24f, 24f)
            val band = DynamicsProcessing.EqBand(true, cutoffs[i], gain)
            dp.setPreEqBandAllChannelsTo(i, band)
        }

        // Limiter selalu inUse; enabled mengikuti toggle pengguna.
        val effectiveThreshold = effectiveLimiterThresholdDb()
        val limiter = DynamicsProcessing.Limiter(
            true,
            _limiterEnabled.value,
            0,                                  // linkGroup: kanan-kiri tertaut
            1f,                                 // attackTime (ms)
            _limiterReleaseMs.value.coerceIn(5f, 1000f),
            20f,                                // ratio N:1
            effectiveThreshold,
            0f                                  // postGain
        )
        dp.setLimiterAllChannelsTo(limiter)
    }

    private fun sanitizedCutoffs(): FloatArray {
        val freqs = _bandFreqs.value
        val out = FloatArray(BAND_COUNT)
        var previous = 20f
        for (i in 0 until BAND_COUNT) {
            val f = freqs.getOrElse(i) { defaultBandFreqs[i] }.coerceIn(20f, 20000f)
            out[i] = maxOf(f, previous)
            previous = out[i]
        }
        return out
    }

    private fun effectiveLimiterThresholdDb(): Float =
        minOf(_limiterThresholdDb.value, _limiterCeilingDb.value).coerceIn(-60f, 0f)

    private fun applyLegacyEqLocked(eq: Equalizer) {
        val numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
        val range = eq.bandLevelRange
        val minMb = range[0].toInt()
        val maxMb = range[1].toInt()
        val gains = _bandGains.value
        val freqs = _bandFreqs.value
        val bass = bassBoostPerBand()
        val preamp = _preampDb.value

        for (i in 0 until numBands) {
            val centerHz = try { eq.getCenterFreq(i.toShort()) / 1000f } catch (_: Throwable) { 1000f }
            // Pilih band DSP global dengan frekuensi terdekat.
            var nearest = 0
            var bestDiff = Float.MAX_VALUE
            for (b in 0 until BAND_COUNT) {
                val diff = kotlin.math.abs(freqs.getOrElse(b) { defaultBandFreqs[b] } - centerHz)
                if (diff < bestDiff) {
                    bestDiff = diff
                    nearest = b
                }
            }
            val gainDb = (gains.getOrElse(nearest) { 0f } + bass.getOrElse(nearest) { 0f } + preamp)
            val mb = (gainDb * 100f).roundToInt().coerceIn(minMb, maxMb)
            eq.setBandLevel(i.toShort(), mb.toShort())
        }
    }

    // =====================================================================
    // Virtualizer (Stereo Width) - efek global Session 0
    // =====================================================================
    private fun applyVirtualizerLocked() {
        if (!_stereoWidthEnabled.value || !_isRunning.value) {
            releaseVirtualizerLocked()
            return
        }
        try {
            val v = activeVirtualizer ?: Virtualizer(0, GLOBAL_AUDIO_SESSION_ID).also {
                activeVirtualizer = it
            }
            v.setStrength(800)
            v.setEnabled(true)
            _stereoWidthActive.value = true
        } catch (t: Throwable) {
            Log.w(TAG, "Virtualizer global tidak didukung pada perangkat ini: ${t.message}")
            releaseVirtualizerLocked()
        }
    }

    private fun releaseVirtualizerLocked() {
        try {
            activeVirtualizer?.let {
                try { it.setEnabled(false) } catch (_: Throwable) {}
                try { it.release() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {
        } finally {
            activeVirtualizer = null
            _stereoWidthActive.value = false
        }
    }

    // =====================================================================
    // Metering nyata: Visualizer Session 0 (Peak/RMS)
    // =====================================================================
    @SuppressLint("MissingPermission")
    private fun startMeteringLocked() {
        stopMeteringLocked()
        _meterAvailable.value = false

        val job = meterScope.launch {
            val myJob = coroutineContext[Job]
            var vis: Visualizer? = null
            try {
                vis = Visualizer(GLOBAL_AUDIO_SESSION_ID)
                val modeResult = vis.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS)
                if (modeResult != Visualizer.SUCCESS) {
                    Log.w(TAG, "Visualizer setMeasurementMode gagal: $modeResult")
                    return@launch
                }
                vis.setEnabled(true)
                if (!vis.getEnabled()) {
                    Log.w(TAG, "Visualizer tidak dapat diaktifkan")
                    return@launch
                }

                activeVisualizer = vis
                _meterAvailable.value = true
                val measurement = Visualizer.MeasurementPeakRms()
                var smoothedLevel = -96f
                var smoothedLufs = -96f
                var smoothedGr = 0f

                while (isActive) {
                    val status = vis.getMeasurementPeakRms(measurement)
                    if (status == Visualizer.SUCCESS) {
                        // mPeak / mRms dalam millibels (mB), 0 mB = full scale.
                        val peakDb = (measurement.mPeak / 100f).coerceIn(-96f, 6f)
                        val rmsDb = (measurement.mRms / 100f).coerceIn(-96f, 6f)

                        smoothedLevel = 0.35f * rmsDb + 0.65f * smoothedLevel
                        // Estimasi loudness dari RMS terukur (bukan hasil random).
                        smoothedLufs = 0.15f * rmsDb + 0.85f * smoothedLufs

                        val threshold = effectiveLimiterThresholdDb()
                        val targetGr = if (_limiterEnabled.value) {
                            -(peakDb - threshold).coerceIn(0f, 12f)
                        } else {
                            0f
                        }
                        smoothedGr = 0.30f * targetGr + 0.70f * smoothedGr

                        _leftLevelDb.value = smoothedLevel
                        _rightLevelDb.value = smoothedLevel
                        _lufsLevel.value = smoothedLufs
                        _gainReductionDb.value = smoothedGr
                    }
                    delay(80)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Visualizer global tidak dapat digunakan: ${t.message}")
            } finally {
                try { vis?.setEnabled(false) } catch (_: Throwable) {}
                try { vis?.release() } catch (_: Throwable) {}
                if (activeVisualizer === vis) activeVisualizer = null
                if (meterJob === myJob) {
                    _meterAvailable.value = false
                    _leftLevelDb.value = -96f
                    _rightLevelDb.value = -96f
                    _lufsLevel.value = -96f
                    _gainReductionDb.value = 0f
                }
            }
        }
        meterJob = job
    }

    private fun stopMeteringLocked() {
        try { meterJob?.cancel() } catch (_: Throwable) {}
        meterJob = null
        try {
            activeVisualizer?.let {
                try { it.setEnabled(false) } catch (_: Throwable) {}
                try { it.release() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {
        } finally {
            activeVisualizer = null
        }
        _meterAvailable.value = false
        _leftLevelDb.value = -96f
        _rightLevelDb.value = -96f
        _lufsLevel.value = -96f
        _gainReductionDb.value = 0f
    }

    // =====================================================================
    // Setter state (selalu menyimpan & menerapkan ke efek global)
    // =====================================================================
    fun setPreamp(value: Float) {
        synchronized(lock) {
            _preampDb.value = value.coerceIn(-24f, 24f)
            applyEqLimiterLocked()
        }
    }

    fun setBandGain(index: Int, gainDb: Float) {
        if (index !in 0 until BAND_COUNT) return
        synchronized(lock) {
            _bandGains.value = _bandGains.value.toMutableList().also {
                it[index] = gainDb.coerceIn(-24f, 24f)
            }
            applyEqLimiterLocked()
        }
    }

    fun setBandGains(gainsDb: List<Float>) {
        synchronized(lock) {
            _bandGains.value = normalizeList(gainsDb, List(BAND_COUNT) { 0f }, -24f, 24f)
            applyEqLimiterLocked()
        }
    }

    fun setBandFreq(index: Int, freqHz: Float) {
        if (index !in 0 until BAND_COUNT) return
        synchronized(lock) {
            _bandFreqs.value = _bandFreqs.value.toMutableList().also {
                it[index] = freqHz.coerceIn(20f, 20000f)
            }
            applyEqLimiterLocked()
        }
    }

    fun setBandQ(index: Int, q: Float) {
        if (index !in 0 until BAND_COUNT) return
        // DynamicsProcessing EqBand tidak memiliki parameter Q; nilai tetap disimpan
        // untuk mesin native dan kurva respons di UI.
        _bandQs.value = _bandQs.value.toMutableList().also {
            it[index] = q.coerceIn(0.3f, 12f)
        }
    }

    fun setBand(index: Int, freqHz: Float, q: Float, gainDb: Float) {
        if (index !in 0 until BAND_COUNT) return
        synchronized(lock) {
            val freqs = _bandFreqs.value.toMutableList()
            val qs = _bandQs.value.toMutableList()
            val gains = _bandGains.value.toMutableList()
            freqs[index] = freqHz.coerceIn(20f, 20000f)
            qs[index] = q.coerceIn(0.3f, 12f)
            gains[index] = gainDb.coerceIn(-24f, 24f)
            _bandFreqs.value = freqs
            _bandQs.value = qs
            _bandGains.value = gains
            applyEqLimiterLocked()
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        synchronized(lock) {
            _limiterEnabled.value = enabled
            applyEqLimiterLocked()
        }
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        synchronized(lock) {
            _limiterThresholdDb.value = thresholdDb.coerceIn(-60f, 0f)
            applyEqLimiterLocked()
        }
    }

    fun setLimiterCeiling(ceilingDb: Float) {
        synchronized(lock) {
            _limiterCeilingDb.value = ceilingDb.coerceIn(-60f, 0f)
            applyEqLimiterLocked()
        }
    }

    fun setLimiterRelease(releaseMs: Float) {
        synchronized(lock) {
            _limiterReleaseMs.value = releaseMs.coerceIn(5f, 1000f)
            applyEqLimiterLocked()
        }
    }

    fun setBassEnhance(enabled: Boolean) {
        synchronized(lock) {
            _bassEnhanceEnabled.value = enabled
            applyEqLimiterLocked()
        }
    }

    fun setStereoWidth(enabled: Boolean) {
        synchronized(lock) {
            _stereoWidthEnabled.value = enabled
            applyVirtualizerLocked()
        }
    }
}
