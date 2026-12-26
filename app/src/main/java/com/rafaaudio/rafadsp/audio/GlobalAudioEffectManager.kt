package com.rafaaudio.rafadsp.audio

import android.annotation.SuppressLint
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.os.Build
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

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
    const val SPECTRUM_BAR_COUNT = 40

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

    private val _leftPeakHoldDb = MutableStateFlow(-96f)
    val leftPeakHoldDb: StateFlow<Float> = _leftPeakHoldDb.asStateFlow()

    private val _rightPeakHoldDb = MutableStateFlow(-96f)
    val rightPeakHoldDb: StateFlow<Float> = _rightPeakHoldDb.asStateFlow()

    private val _lufsLevel = MutableStateFlow(-96f)
    val lufsLevel: StateFlow<Float> = _lufsLevel.asStateFlow()

    // Estimasi gain reduction dari peak output Visualizer dibanding threshold limiter.
    // API DynamicsProcessing tidak menyediakan nilai gain reduction secara langsung.
    private val _gainReductionDb = MutableStateFlow(0f)
    val gainReductionDb: StateFlow<Float> = _gainReductionDb.asStateFlow()

    // Spektrum FFT nyata dari Visualizer Session 0 untuk visualizer real-time.
    private val _spectrumBars = MutableStateFlow<List<Float>>(emptyList())
    val spectrumBars: StateFlow<List<Float>> = _spectrumBars.asStateFlow()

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
    @Volatile
    private var meterGeneration = 0L
    // True saat UI OUTPUT UTAMA meminta meter real-time tetap hidup meski DSP global nonaktif.
    private var realtimeMeteringRequested = false

    // Semua operasi Visualizer dijalankan berurutan pada satu thread khusus agar
    // tidak ada akses/release bersamaan dari thread berbeda (penyebab native crash).
    private val meterDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "RafaDspMeter").apply { isDaemon = true }
    }.asCoroutineDispatcher()
    private val meterScope = CoroutineScope(SupervisorJob() + meterDispatcher)

    private fun sanitizeFloat(value: Float, min: Float, max: Float, fallback: Float = 0f): Float =
        if (value.isFinite()) value.coerceIn(min, max) else fallback

    fun reportError(message: String) {
        synchronized(lock) {
            _lastError.value = message
        }
    }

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
            _preampDb.value = sanitizeFloat(preampDb, -24f, 24f, 0f)
            _bandGains.value = normalizeList(bandGainsDb, List(BAND_COUNT) { 0f }, -24f, 24f)
            _bandFreqs.value = normalizeList(bandFreqsHz, defaultBandFreqs, 20f, 20000f)
            _bandQs.value = normalizeList(bandQsList, defaultBandQs, 0.3f, 12f)
            _limiterEnabled.value = limiterEnabled
            _limiterThresholdDb.value = sanitizeFloat(limiterThresholdDb, -60f, 0f, -0.5f)
            _limiterCeilingDb.value = sanitizeFloat(limiterCeilingDb, -60f, 0f, -0.1f)
            _limiterReleaseMs.value = sanitizeFloat(limiterReleaseMs, 5f, 1000f, 50f)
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
        val fallbackValue = fallback.getOrElse(i) { 0f }
        val raw = source.getOrElse(i) { fallbackValue }
        sanitizeFloat(raw, min, max, sanitizeFloat(fallbackValue, min, max, 0f))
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
                if (!realtimeMeteringRequested) {
                    stopMeteringLocked()
                }
                releaseAllExistingEffectsLocked()
                _isRunning.value = false
                Log.i(TAG, "Global Audio Effect dihentikan sepenuhnya.")
            } catch (t: Throwable) {
                Log.w(TAG, "Error saat menghentikan Global Audio Effect: ${t.message}")
            }
        }
    }

    /**
     * Mengaktifkan/menonaktifkan meter real-time (Visualizer Session 0) dari UI.
     * Meter tetap berjalan selama DSP global aktif, dan dapat berjalan mandiri
     * saat layar OUTPUT UTAMA terbuka meskipun Global DSP Out sedang dimatikan.
     */
    fun setRealtimeMeteringEnabled(enabled: Boolean) {
        synchronized(lock) {
            realtimeMeteringRequested = enabled
            if (enabled) {
                if (meterJob?.isActive != true) {
                    startMeteringLocked()
                }
            } else if (!_isRunning.value) {
                stopMeteringLocked()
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
        dp.setInputGainAllChannelsTo(sanitizeFloat(_preampDb.value, -24f, 24f, 0f))

        // Band frekuensi harus tidak menurun (monoton) untuk DynamicsProcessing.
        val cutoffs = sanitizedCutoffs()
        val gains = _bandGains.value
        val bass = bassBoostPerBand()
        for (i in 0 until BAND_COUNT) {
            val gain = sanitizeFloat(
                gains.getOrElse(i) { 0f } + bass.getOrElse(i) { 0f },
                -24f, 24f, 0f
            )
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
            sanitizeFloat(_limiterReleaseMs.value, 5f, 1000f, 50f),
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
            val fallback = defaultBandFreqs.getOrElse(i) { 1000f }
            val f = sanitizeFloat(freqs.getOrElse(i) { fallback }, 20f, 20000f, fallback)
            out[i] = maxOf(f, previous)
            previous = out[i]
        }
        return out
    }

    private fun effectiveLimiterThresholdDb(): Float = sanitizeFloat(
        minOf(
            sanitizeFloat(_limiterThresholdDb.value, -60f, 0f, -0.5f),
            sanitizeFloat(_limiterCeilingDb.value, -60f, 0f, -0.1f)
        ),
        -60f, 0f, -0.5f
    )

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
        _spectrumBars.value = emptyList()
        val generation = ++meterGeneration

        // Pilih ukuran capture FFT yang aman sesuai rentang perangkat (128..1024, pangkat dua).
        val captureSize = try {
            val range = Visualizer.getCaptureSizeRange()
            val maxSize = range.getOrNull(1) ?: 1024
            when {
                maxSize >= 1024 -> 1024
                maxSize >= 512 -> 512
                maxSize >= 256 -> 256
                else -> 128
            }
        } catch (_: Throwable) {
            1024
        }
        val captureRate = try {
            Visualizer.getMaxCaptureRate().coerceAtLeast(1000)
        } catch (_: Throwable) {
            10000
        }

        // Coroutine dikelola penuh oleh thread metering: hanya coroutine ini yang
        // membuat, memakai, dan melepaskan Visualizer (mencegah double release).
        val job = meterScope.launch(start = CoroutineStart.LAZY) {
            var vis: Visualizer? = null
            val smoothedBars = FloatArray(SPECTRUM_BAR_COUNT)
            try {
                vis = Visualizer(GLOBAL_AUDIO_SESSION_ID)
                try {
                    vis.setCaptureSize(captureSize)
                } catch (t: Throwable) {
                    Log.w(TAG, "Visualizer setCaptureSize gagal: ${t.message}")
                }
                val modeResult = vis.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS)
                if (modeResult != Visualizer.SUCCESS) {
                    Log.w(TAG, "Visualizer setMeasurementMode gagal: $modeResult")
                    return@launch
                }

                val captureListener = object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) = Unit

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int
                    ) {
                        if (meterGeneration != generation) return
                        val data = fft ?: return
                        if (data.isEmpty() || samplingRate <= 0) return
                        try {
                            val out = FloatArray(SPECTRUM_BAR_COUNT)
                            computeSpectrumBars(data, samplingRate, smoothedBars, out)
                            if (meterGeneration == generation) {
                                _spectrumBars.value = out.toList()
                            }
                        } catch (_: Throwable) {
                        }
                    }
                }
                val captureStatus = try {
                    vis.setDataCaptureListener(captureListener, captureRate, false, true)
                } catch (t: Throwable) {
                    Log.w(TAG, "Visualizer setDataCaptureListener gagal: ${t.message}")
                    -1
                }
                if (captureStatus != Visualizer.SUCCESS) {
                    Log.w(TAG, "Visualizer FFT capture tidak aktif: $captureStatus")
                }

                activeVisualizer = vis
                vis.setEnabled(true)
                if (!vis.getEnabled()) {
                    Log.w(TAG, "Visualizer tidak dapat diaktifkan")
                    return@launch
                }

                if (meterGeneration == generation) {
                    _meterAvailable.value = true
                }
                val measurement = Visualizer.MeasurementPeakRms()
                var smoothedLevel = -96f
                var smoothedLufs = -96f
                var smoothedGr = 0f
                var peakHoldDb = -96f
                var peakHoldUntilMs = 0L
                val frameDelayMs = 33L

                while (isActive && meterGeneration == generation) {
                    val status = vis.getMeasurementPeakRms(measurement)
                    if (status == Visualizer.SUCCESS) {
                        // mPeak / mRms dalam millibels (mB), 0 mB = full scale.
                        val peakDb = (measurement.mPeak / 100f).coerceIn(-96f, 6f)
                        val rmsDb = (measurement.mRms / 100f).coerceIn(-96f, 6f)

                        // Ballistik VU: attack cepat, release halus agar LED mixer responsif.
                        smoothedLevel = if (rmsDb > smoothedLevel) {
                            smoothedLevel + (rmsDb - smoothedLevel) * 0.55f
                        } else {
                            smoothedLevel + (rmsDb - smoothedLevel) * 0.18f
                        }
                        // Estimasi loudness dari RMS terukur (bukan hasil random).
                        smoothedLufs = 0.15f * rmsDb + 0.85f * smoothedLufs

                        // Peak hold nyata dari mPeak Visualizer untuk penanda puncak LED mixer.
                        val nowMs = SystemClock.elapsedRealtime()
                        if (peakDb >= peakHoldDb) {
                            peakHoldDb = peakDb
                            peakHoldUntilMs = nowMs + 800L
                        } else if (nowMs >= peakHoldUntilMs) {
                            peakHoldDb = (peakHoldDb - 0.5f).coerceAtLeast(-96f)
                        }

                        val threshold = effectiveLimiterThresholdDb()
                        val targetGr = if (_limiterEnabled.value) {
                            -(peakDb - threshold).coerceIn(0f, 12f)
                        } else {
                            0f
                        }
                        smoothedGr = 0.30f * targetGr + 0.70f * smoothedGr

                        if (meterGeneration == generation) {
                            _leftLevelDb.value = smoothedLevel
                            _rightLevelDb.value = smoothedLevel
                            _leftPeakHoldDb.value = peakHoldDb
                            _rightPeakHoldDb.value = peakHoldDb
                            _lufsLevel.value = smoothedLufs
                            _gainReductionDb.value = smoothedGr
                        }
                    }
                    delay(frameDelayMs)
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                Log.w(TAG, "Visualizer global tidak dapat digunakan: ${t.message}")
            } finally {
                try { vis?.setDataCaptureListener(null, captureRate, false, false) } catch (_: Throwable) {}
                try { vis?.setEnabled(false) } catch (_: Throwable) {}
                try { vis?.release() } catch (_: Throwable) {}
                if (activeVisualizer === vis) activeVisualizer = null
                if (meterGeneration == generation) {
                    _meterAvailable.value = false
                    _leftLevelDb.value = -96f
                    _rightLevelDb.value = -96f
                    _leftPeakHoldDb.value = -96f
                    _rightPeakHoldDb.value = -96f
                    _lufsLevel.value = -96f
                    _gainReductionDb.value = 0f
                    _spectrumBars.value = emptyList()
                }
            }
        }
        meterJob = job
        job.start()
    }

    /**
     * Mengubah FFT 8-bit dari Visualizer (rentang 0..255) menjadi bar spektrum
     * berjarak logaritmik 40 Hz..16 kHz. Nilai selalu berasal dari audio nyata;
     * tidak ada simulasi/acak. Attack cepat dan decay lambat agar stabil dibaca.
     */
    private fun computeSpectrumBars(
        fft: ByteArray,
        samplingRate: Int,
        smoothed: FloatArray,
        out: FloatArray
    ) {
        val binCount = fft.size
        if (binCount <= 1) return
        val nyquist = samplingRate.coerceAtLeast(8000) / 2f
        val minFreq = 40f
        val maxFreq = minOf(nyquist, 16000f).coerceAtLeast(minFreq * 2f)
        val logRange = maxFreq / minFreq

        for (i in 0 until SPECTRUM_BAR_COUNT) {
            val f0 = minFreq * logRange.pow(i.toFloat() / SPECTRUM_BAR_COUNT)
            val f1 = minFreq * logRange.pow((i + 1).toFloat() / SPECTRUM_BAR_COUNT)
            val b0 = ((f0 / nyquist) * binCount).toInt().coerceIn(1, binCount - 1)
            val b1 = ((f1 / nyquist) * binCount).toInt().coerceIn(b0, binCount - 1)

            var peak = 0f
            for (b in b0..b1) {
                // Gunakan logaritma untuk memperhalus sensitivitas spektrum
                val magnitude = (fft[b].toInt() and 0xFF) / 255f
                if (magnitude > peak) peak = magnitude
            }
            
            // Terapkan scaling logaritmik agar frekuensi tinggi tidak terlalu redup
            val target = (sqrt(peak) * 1.5f).coerceIn(0f, 1f)
            
            // Decay lebih cepat agar responsif
            val previous = smoothed[i]
            val next = if (target > previous) {
                target // Attack instan
            } else {
                previous * 0.70f // Decay halus
            }
            smoothed[i] = if (next < 0.05f) 0f else next
            out[i] = smoothed[i]
        }
    }

    private fun stopMeteringLocked() {
        // Cukup batalkan job; pelepasan Visualizer dilakukan di blok finally
        // pada thread metering agar tidak terjadi akses/release bersamaan.
        meterGeneration++
        try { meterJob?.cancel() } catch (_: Throwable) {}
        meterJob = null
        _meterAvailable.value = false
        _leftLevelDb.value = -96f
        _rightLevelDb.value = -96f
        _leftPeakHoldDb.value = -96f
        _rightPeakHoldDb.value = -96f
        _lufsLevel.value = -96f
        _gainReductionDb.value = 0f
        _spectrumBars.value = emptyList()
    }

    // =====================================================================
    // Setter state (selalu menyimpan & menerapkan ke efek global)
    // =====================================================================
    fun setPreamp(value: Float) {
        synchronized(lock) {
            _preampDb.value = sanitizeFloat(value, -24f, 24f, 0f)
            applyEqLimiterLocked()
        }
    }

    fun setBandGain(index: Int, gainDb: Float) {
        if (index !in 0 until BAND_COUNT) return
        synchronized(lock) {
            _bandGains.value = _bandGains.value.toMutableList().also {
                it[index] = sanitizeFloat(gainDb, -24f, 24f, 0f)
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
            val fallback = defaultBandFreqs.getOrElse(index) { 1000f }
            _bandFreqs.value = _bandFreqs.value.toMutableList().also {
                it[index] = sanitizeFloat(freqHz, 20f, 20000f, fallback)
            }
            applyEqLimiterLocked()
        }
    }

    fun setBandQ(index: Int, q: Float) {
        if (index !in 0 until BAND_COUNT) return
        // DynamicsProcessing EqBand tidak memiliki parameter Q; nilai tetap disimpan
        // untuk mesin native dan kurva respons di UI.
        synchronized(lock) {
            _bandQs.value = _bandQs.value.toMutableList().also {
                it[index] = sanitizeFloat(q, 0.3f, 12f, 1.4f)
            }
        }
    }

    fun setBand(index: Int, freqHz: Float, q: Float, gainDb: Float) {
        if (index !in 0 until BAND_COUNT) return
        synchronized(lock) {
            val freqs = _bandFreqs.value.toMutableList()
            val qs = _bandQs.value.toMutableList()
            val gains = _bandGains.value.toMutableList()
            val fallbackFreq = defaultBandFreqs.getOrElse(index) { 1000f }
            freqs[index] = sanitizeFloat(freqHz, 20f, 20000f, fallbackFreq)
            qs[index] = sanitizeFloat(q, 0.3f, 12f, 1.4f)
            gains[index] = sanitizeFloat(gainDb, -24f, 24f, 0f)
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
            _limiterThresholdDb.value = sanitizeFloat(thresholdDb, -60f, 0f, -0.5f)
            applyEqLimiterLocked()
        }
    }

    fun setLimiterCeiling(ceilingDb: Float) {
        synchronized(lock) {
            _limiterCeilingDb.value = sanitizeFloat(ceilingDb, -60f, 0f, -0.1f)
            applyEqLimiterLocked()
        }
    }

    fun setLimiterRelease(releaseMs: Float) {
        synchronized(lock) {
            _limiterReleaseMs.value = sanitizeFloat(releaseMs, 5f, 1000f, 50f)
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
