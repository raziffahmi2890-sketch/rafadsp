package com.rafaaudio.rafadsp.audio

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

data class AudioOutputDevice(
    val id: Int,
    val name: String,
    val type: Int,
    val typeLabel: String
)

class AudioEngineManager private constructor(
    private val appContext: Context?,
    private val isInspectionMode: Boolean
) {
    constructor(isInspectionMode: Boolean) : this(null, isInspectionMode)

    companion object {
        private const val TAG = "AudioEngineManager"
        const val STATUS_IDLE = "Belum aktif"
        const val STATUS_RUNNING = "Memproses audio sistem → speaker"
        const val STATUS_STOPPED = "Pemrosesan dihentikan"

        private const val FRAMES_PER_BUFFER = 256

        @Volatile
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

        @Volatile
        private var instance: AudioEngineManager? = null

        fun getInstance(context: Context, isInspectionMode: Boolean = false): AudioEngineManager {
            val existing = instance
            if (existing != null) return existing
            return synchronized(this) {
                instance ?: AudioEngineManager(
                    context.applicationContext,
                    isInspectionMode
                ).also { instance = it }
            }
        }

        fun isNativeLibraryLoaded(): Boolean = isLibraryLoaded
    }

    private val nativeEngine: DspEngineNative? = if (isLibraryLoaded && !isInspectionMode) {
        try {
            DspEngineNative().takeIf { it.isReady() }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to instantiate DspEngineNative: ${t.message}")
            null
        }
    } else {
        null
    }

    val isNativeReady: Boolean
        get() = nativeEngine?.isReady() == true

    private val mainHandler = Handler(Looper.getMainLooper())
    private val resourceLock = Any()
    private val processingRunning = AtomicBoolean(false)
    private val startInProgress = AtomicBoolean(false)
    private val nativeDspInitialized = AtomicBoolean(false)

    @Volatile
    private var mediaProjection: MediaProjection? = null

    @Volatile
    private var projectionCallback: MediaProjection.Callback? = null

    @Volatile
    private var audioRecord: AudioRecord? = null

    @Volatile
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var processingThread: Thread? = null

    private val _preampDb = MutableStateFlow(0f)
    val preampDb: StateFlow<Float> = _preampDb.asStateFlow()

    private val _limiterEnabled = MutableStateFlow(true)
    val limiterEnabled: StateFlow<Boolean> = _limiterEnabled.asStateFlow()

    private val _limiterThresholdDb = MutableStateFlow(-0.5f)
    val limiterThresholdDb: StateFlow<Float> = _limiterThresholdDb.asStateFlow()

    private val _limiterReleaseMs = MutableStateFlow(50f)
    val limiterReleaseMs: StateFlow<Float> = _limiterReleaseMs.asStateFlow()

    private val _limiterCeilingDb = MutableStateFlow(-0.1f)
    val limiterCeilingDb: StateFlow<Float> = _limiterCeilingDb.asStateFlow()

    private val _gainReductionDb = MutableStateFlow(0f)
    val gainReductionDb: StateFlow<Float> = _gainReductionDb.asStateFlow()

    private val _levelLeftDb = MutableStateFlow(-120f)
    val levelLeftDb: StateFlow<Float> = _levelLeftDb.asStateFlow()

    private val _levelRightDb = MutableStateFlow(-120f)
    val levelRightDb: StateFlow<Float> = _levelRightDb.asStateFlow()

    private val _levelLufsDb = MutableStateFlow(-120f)
    val levelLufsDb: StateFlow<Float> = _levelLufsDb.asStateFlow()

    private val _currentPreset = MutableStateFlow("Flat")
    val currentPreset: StateFlow<String> = _currentPreset.asStateFlow()

    private val _presetRevision = MutableStateFlow(0)
    val presetRevision: StateFlow<Int> = _presetRevision.asStateFlow()

    private var lastAppliedPresetRevision: Int = -1

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _processingStatus = MutableStateFlow(STATUS_IDLE)
    val processingStatus: StateFlow<String> = _processingStatus.asStateFlow()

    private val _outputDevices = MutableStateFlow<List<AudioOutputDevice>>(emptyList())
    val outputDevices: StateFlow<List<AudioOutputDevice>> = _outputDevices.asStateFlow()

    private val _selectedOutputDeviceId = MutableStateFlow<Int?>(null)
    val selectedOutputDeviceId: StateFlow<Int?> = _selectedOutputDeviceId.asStateFlow()

    val availablePresets: Array<String> = try {
        nativeEngine?.getAvailablePresets()
            ?: arrayOf("Flat", "Bass Boost", "Electronic / Horeg", "Rock / Pop", "Vocal / Acoustic", "Classical")
    } catch (t: Throwable) {
        Log.w(TAG, "Error fetching presets: ${t.message}")
        arrayOf("Flat", "Bass Boost", "Electronic / Horeg", "Rock / Pop", "Vocal / Acoustic", "Classical")
    }

    init {
        // Note: global session-0 DSP is created lazily only when explicitly
        // enabled. Eagerly constructing DynamicsProcessing(0) at startup is
        // unnecessary and holds a global audio effect even when unused.
        if (!isInspectionMode) {
            initializeNativeDspOnce()
        }
    }

    private fun initializeNativeDspOnce() {
        if (!nativeDspInitialized.compareAndSet(false, true)) return
        try {
            nativeEngine?.setSampleRate(48000f)
            nativeEngine?.setNumBands(5)
            // 5-band parametric layout: Low Shelf, 3x Peaking, High Shelf.
            nativeEngine?.setBandParameters(0, 1, 60f, 1.4f, 0f, true)
            nativeEngine?.setBandParameters(1, 0, 250f, 1.4f, 0f, true)
            nativeEngine?.setBandParameters(2, 0, 1000f, 1.4f, 0f, true)
            nativeEngine?.setBandParameters(3, 0, 4000f, 1.4f, 0f, true)
            nativeEngine?.setBandParameters(4, 2, 12000f, 1.4f, 0f, true)
            nativeEngine?.setPreamp(0f)
            nativeEngine?.setLimiterEnabled(true)
            nativeEngine?.setLimiterThreshold(-0.5f)
            nativeEngine?.setLimiterRelease(50f)
            nativeEngine?.setLimiterCeiling(-0.1f)
        } catch (t: Throwable) {
            Log.w(TAG, "Error initializing native engine parameters: ${t.message}")
        }
    }

    /**
     * Enables or disables the global session-0 DSP chain.
     *
     * In global DSP mode the system mix is already processed by the platform
     * effect on audio session 0. Any local playback pipeline (capture -> playback
     * output) is stopped and refused, so system audio is never played twice.
     */
    fun setGlobalDspEnabled(enabled: Boolean): Boolean {
        val manager = DynamicsProcessingManager.getInstance()
        if (enabled) {
            stopPlaybackCaptureInternal(notify = false)
            val active = manager.setGlobalDspEnabled(true)
            if (active) {
                _isProcessing.value = false
                resetMeters()
                _processingStatus.value =
                    "DSP Global (sesi 0) aktif — output lokal dinonaktifkan agar audio tidak ganda"
            } else {
                _processingStatus.value = "Gagal mengaktifkan DSP Global (sesi 0)"
            }
            return active
        }

        val disabled = manager.setGlobalDspEnabled(false)
        if (disabled) {
            _processingStatus.value = STATUS_IDLE
        }
        return disabled
    }

    fun setStatusMessage(message: String) {
        _processingStatus.value = message
    }

    fun setPreamp(gainDb: Float) {
        _preampDb.value = gainDb
        try {
            nativeEngine?.setPreamp(gainDb)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting preamp: ${t.message}")
        }
    }

    fun setBand(index: Int, type: Int, freq: Float, q: Float, gainDb: Float, enabled: Boolean) {
        try {
            nativeEngine?.setBandParameters(index, type, freq, q, gainDb, enabled)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting band: ${t.message}")
        }
    }

    fun setLimiterEnabled(enabled: Boolean) {
        _limiterEnabled.value = enabled
        try {
            nativeEngine?.setLimiterEnabled(enabled)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter enabled: ${t.message}")
        }
    }

    fun setLimiterThreshold(thresholdDb: Float) {
        _limiterThresholdDb.value = thresholdDb
        try {
            nativeEngine?.setLimiterThreshold(thresholdDb)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter threshold: ${t.message}")
        }
    }

    fun setLimiterRelease(releaseMs: Float) {
        _limiterReleaseMs.value = releaseMs
        try {
            nativeEngine?.setLimiterRelease(releaseMs)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter release: ${t.message}")
        }
    }

    fun setLimiterCeiling(ceilingDb: Float) {
        _limiterCeilingDb.value = ceilingDb
        try {
            nativeEngine?.setLimiterCeiling(ceilingDb)
        } catch (t: Throwable) {
            Log.w(TAG, "Error setting limiter ceiling: ${t.message}")
        }
    }

    fun loadPreset(presetName: String) {
        _currentPreset.value = presetName
        _presetRevision.value = _presetRevision.value + 1
        try {
            nativeEngine?.loadPreset(presetName)
            val presetPreamp = when (presetName) {
                "Electronic / Horeg" -> 2.0f
                "Rock / Pop" -> 1.0f
                "Bass Boost" -> 0.0f
                else -> 0.0f
            }
            _preampDb.value = presetPreamp
            _gainReductionDb.value = nativeEngine?.getLimiterGainReductionDb() ?: 0f
        } catch (t: Throwable) {
            Log.w(TAG, "Error loading preset: ${t.message}")
        }
    }

    fun shouldApplyPresetInEqualizer(revision: Int): Boolean {
        if (lastAppliedPresetRevision == revision) return false
        lastAppliedPresetRevision = revision
        return true
    }

    fun getBandFreq(index: Int): Float =
        nativeEngine?.getBandFreq(index) ?: floatArrayOf(60f, 250f, 1000f, 4000f, 12000f).getOrElse(index) { 1000f }

    fun getBandGain(index: Int): Float = nativeEngine?.getBandGain(index) ?: 0f

    fun getBandQ(index: Int): Float = nativeEngine?.getBandQ(index) ?: 1.4f

    fun updateMeter() {
        val native = nativeEngine ?: return
        try {
            _gainReductionDb.value = native.getLimiterGainReductionDb()
            _levelLeftDb.value = native.getOutputLevelLeftDb()
            _levelRightDb.value = native.getOutputLevelRightDb()
            _levelLufsDb.value = native.getOutputLevelLufsDb()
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

    fun refreshOutputDevices() {
        val context = appContext ?: return
        try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val mapped = devices.mapNotNull { device ->
                val typeLabel = outputTypeLabel(device.type) ?: return@mapNotNull null
                val productName = device.productName?.toString()?.trim().orEmpty()
                AudioOutputDevice(
                    id = device.id,
                    name = productName.ifBlank { typeLabel },
                    type = device.type,
                    typeLabel = typeLabel
                )
            }.distinctBy { it.id }
            _outputDevices.value = mapped
        } catch (t: Throwable) {
            Log.w(TAG, "Error reading output devices: ${t.message}")
        }
    }

    fun selectOutputDevice(deviceId: Int?) {
        _selectedOutputDeviceId.value = deviceId
        try {
            val context = appContext ?: return
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (deviceId == null) {
                audioTrack?.setPreferredDevice(null)
                return
            }
            val device = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.id == deviceId } ?: return
            audioTrack?.setPreferredDevice(device)
        } catch (t: Throwable) {
            Log.w(TAG, "Error selecting output device: ${t.message}")
        }
    }

    /**
     * Starts capturing system/app playback audio (Android 10+), runs it through the
     * 32-bit float native DSP chain, and writes the processed result to the output speaker.
     * Must be called after [AudioCaptureService] has entered the foreground.
     */
    fun startPlaybackCapture(resultCode: Int, data: Intent): Boolean {
        // Global DSP mode already processes the system mix on session 0. Starting
        // a local output stream there would play system audio a second time.
        if (DynamicsProcessingManager.getInstance().isGlobalDspActive) {
            _processingStatus.value =
                "DSP Global (sesi 0) aktif — output lokal tidak dijalankan untuk mencegah audio ganda"
            return false
        }

        if (!startInProgress.compareAndSet(false, true)) {
            _processingStatus.value = "Pemrosesan audio sudah berjalan"
            return false
        }

        return try {
            startPlaybackCaptureInternal(resultCode, data)
        } finally {
            startInProgress.set(false)
        }
    }

    private fun startPlaybackCaptureInternal(resultCode: Int, data: Intent): Boolean {
        val context = appContext
        if (context == null || isInspectionMode) return false

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            _processingStatus.value = "Tangkap audio sistem memerlukan Android 10+"
            return false
        }

        if (!isNativeReady) {
            _processingStatus.value = "Pustaka DSP native tidak tersedia — audio tidak dapat diolah"
            return false
        }

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            _processingStatus.value = "Izin RECORD_AUDIO diperlukan untuk mengolah audio"
            return false
        }

        stopPlaybackCaptureInternal(notify = false)

        val projectionManager =
            context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (projectionManager == null) {
            _processingStatus.value = "Layanan MediaProjection tidak tersedia"
            return false
        }

        val projection = try {
            projectionManager.getMediaProjection(resultCode, data)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to get MediaProjection: ${t.message}", t)
            null
        }

        if (projection == null) {
            _processingStatus.value = "Izin tangkap audio tidak valid atau ditolak"
            return false
        }

        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                mainHandler.post { handleProjectionStopped() }
            }
        }

        try {
            projectionCallback = callback
            mediaProjection = projection
            projection.registerCallback(callback, mainHandler)

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val sampleRate = audioManager
                .getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)
                ?.toIntOrNull()
                ?.takeIf { it in 8000..192000 }
                ?: 48000

            val captureConfig = android.media.AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()

            val recordFormat = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .build()

            val minRecordBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minRecordBuffer <= 0) {
                throw IllegalStateException("Format capture tidak didukung perangkat")
            }
            val recordBufferBytes = maxOf(minRecordBuffer, FRAMES_PER_BUFFER * 2 * 2 * 4)

            val record = AudioRecord.Builder()
                .setAudioFormat(recordFormat)
                .setBufferSizeInBytes(recordBufferBytes)
                .setAudioPlaybackCaptureConfig(captureConfig)
                .build()

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                throw IllegalStateException("AudioRecord gagal diinisialisasi")
            }

            val trackResult = createOutputTrack(context, audioManager, sampleRate)
            val track = trackResult.first
            val useFloatOutput = trackResult.second

            // Re-check immediately before starting the output stream. If global
            // (session 0) DSP became active while the pipeline was being prepared,
            // release the output track and never call play().
            if (DynamicsProcessingManager.getInstance().isGlobalDspActive) {
                track.release()
                record.release()
                releaseResources()
                _processingStatus.value =
                    "DSP Global (sesi 0) aktif — output lokal dibatalkan untuk mencegah audio ganda"
                return false
            }

            audioRecord = record
            audioTrack = track

            nativeEngine?.setSampleRate(sampleRate.toFloat())

            record.startRecording()
            track.play()

            processingRunning.set(true)
            _isProcessing.value = true
            _processingStatus.value = "$STATUS_RUNNING (${sampleRate}Hz / 32-bit float DSP)"

            val captureChannels = record.channelCount.coerceAtLeast(1)
            val thread = Thread(
                {
                    audioLoop(record, track, useFloatOutput, captureChannels)
                },
                "RafaEQ-AudioPipeline"
            )
            processingThread = thread
            thread.start()
            return true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start playback capture: ${t.message}", t)
            processingRunning.set(false)
            releaseResources()
            _isProcessing.value = false
            resetMeters()
            _processingStatus.value = "Gagal memulai pemrosesan: ${t.message ?: "kesalahan tidak diketahui"}"
            return false
        }
    }

    private fun createOutputTrack(
        context: Context,
        audioManager: AudioManager,
        sampleRate: Int
    ): Pair<AudioTrack, Boolean> {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        fun buildTrack(encoding: Int, minBuffer: Int): AudioTrack {
            val bufferBytes = maxOf(minBuffer, FRAMES_PER_BUFFER * 2 * 4 * 4)
            val format = AudioFormat.Builder()
                .setEncoding(encoding)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()
            val builder = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            }
            return builder.build()
        }

        val minFloat = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        if (minFloat > 0) {
            try {
                val track = buildTrack(AudioFormat.ENCODING_PCM_FLOAT, minFloat)
                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    applyPreferredDevice(audioManager, track)
                    return track to true
                }
                track.release()
            } catch (t: Throwable) {
                Log.w(TAG, "Float AudioTrack unavailable, falling back to PCM 16-bit: ${t.message}")
            }
        }

        val minPcm16 = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minPcm16 <= 0) {
            throw IllegalStateException("AudioTrack output tidak didukung perangkat")
        }
        val track = buildTrack(AudioFormat.ENCODING_PCM_16BIT, minPcm16)
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            throw IllegalStateException("AudioTrack gagal diinisialisasi")
        }
        applyPreferredDevice(audioManager, track)
        return track to false
    }

    private fun applyPreferredDevice(audioManager: AudioManager, track: AudioTrack) {
        val selectedId = _selectedOutputDeviceId.value ?: return
        try {
            val device = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.id == selectedId } ?: return
            track.setPreferredDevice(device)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to apply preferred output device: ${t.message}")
        }
    }

    private fun audioLoop(
        record: AudioRecord,
        track: AudioTrack,
        useFloatOutput: Boolean,
        captureChannels: Int
    ) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)

        var errorMessage: String? = null

        try {
            val channels = if (captureChannels >= 2) 2 else 1
            val shortCapture = ShortArray(FRAMES_PER_BUFFER * channels)
            val leftDirect = ByteBuffer.allocateDirect(FRAMES_PER_BUFFER * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
            val rightDirect = ByteBuffer.allocateDirect(FRAMES_PER_BUFFER * Float.SIZE_BYTES)
                .order(ByteOrder.nativeOrder())
            val leftFloats = leftDirect.asFloatBuffer()
            val rightFloats = rightDirect.asFloatBuffer()
            val floatInterleaved =
                if (useFloatOutput) FloatArray(FRAMES_PER_BUFFER * 2) else FloatArray(0)
            val shortInterleaved =
                if (!useFloatOutput) ShortArray(FRAMES_PER_BUFFER * 2) else ShortArray(0)

            while (processingRunning.get() && !Thread.currentThread().isInterrupted) {
                val samplesRead = record.read(
                    shortCapture,
                    0,
                    shortCapture.size,
                    AudioRecord.READ_BLOCKING
                )
                if (samplesRead < 0) {
                    errorMessage = "AudioRecord error $samplesRead"
                    break
                }
                val frames = minOf(samplesRead / channels, FRAMES_PER_BUFFER)
                if (frames <= 0) continue

                if (channels == 2) {
                    for (i in 0 until frames) {
                        leftFloats.put(i, shortCapture[i * 2] / 32768.0f)
                        rightFloats.put(i, shortCapture[i * 2 + 1] / 32768.0f)
                    }
                } else {
                    for (i in 0 until frames) {
                        val sample = shortCapture[i] / 32768.0f
                        leftFloats.put(i, sample)
                        rightFloats.put(i, sample)
                    }
                }

                // Process through the native 32-bit floating point EQ + limiter chain
                // using pre-allocated direct buffers (no JNI copies on the audio thread).
                nativeEngine?.processBufferDirect(leftDirect, rightDirect, frames)

                val totalSamples = frames * 2
                if (useFloatOutput) {
                    for (i in 0 until frames) {
                        floatInterleaved[i * 2] = leftFloats.get(i)
                        floatInterleaved[i * 2 + 1] = rightFloats.get(i)
                    }
                    var offset = 0
                    while (offset < totalSamples && processingRunning.get()) {
                        val written = track.write(
                            floatInterleaved,
                            offset,
                            totalSamples - offset,
                            AudioTrack.WRITE_BLOCKING
                        )
                        if (written < 0) {
                            errorMessage = "AudioTrack error $written"
                            break
                        }
                        offset += written
                    }
                } else {
                    for (i in 0 until frames) {
                        shortInterleaved[i * 2] =
                            (leftFloats.get(i).coerceIn(-1.0f, 1.0f) * 32767.0f).roundToInt().toShort()
                        shortInterleaved[i * 2 + 1] =
                            (rightFloats.get(i).coerceIn(-1.0f, 1.0f) * 32767.0f).roundToInt().toShort()
                    }
                    var offset = 0
                    while (offset < totalSamples && processingRunning.get()) {
                        val written = track.write(
                            shortInterleaved,
                            offset,
                            totalSamples - offset,
                            AudioTrack.WRITE_BLOCKING
                        )
                        if (written < 0) {
                            errorMessage = "AudioTrack error $written"
                            break
                        }
                        offset += written
                    }
                }
                if (errorMessage != null) break
            }
        } catch (t: Throwable) {
            if (processingRunning.get()) {
                Log.e(TAG, "Audio pipeline error: ${t.message}", t)
                errorMessage = t.message ?: "kesalahan pipeline audio"
            }
        } finally {
            processingRunning.set(false)
            releaseResources()
            mainHandler.post {
                if (!processingRunning.get()) {
                    _isProcessing.value = false
                    resetMeters()
                    if (errorMessage != null) {
                        _processingStatus.value = "Pemrosesan berhenti: $errorMessage"
                        try {
                            appContext?.stopService(
                                Intent(appContext, AudioCaptureService::class.java)
                            )
                        } catch (_: Throwable) {
                        }
                    } else if (_processingStatus.value.startsWith("Memproses")) {
                        _processingStatus.value = STATUS_STOPPED
                    }
                }
            }
        }
    }

    fun stopPlaybackCapture() {
        stopPlaybackCaptureInternal(notify = true)
    }

    private fun stopPlaybackCaptureInternal(notify: Boolean) {
        val wasActive = processingRunning.getAndSet(false)
        val thread = processingThread
        val record = audioRecord
        val track = audioTrack

        try {
            record?.stop()
        } catch (_: Throwable) {
        }
        try {
            track?.stop()
        } catch (_: Throwable) {
        }

        if (thread != null && thread !== Thread.currentThread()) {
            try {
                thread.join(1500)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        releaseResources()
        processingThread = null

        if (notify && (wasActive || _isProcessing.value)) {
            _isProcessing.value = false
            resetMeters()
            _processingStatus.value = STATUS_STOPPED
        }
    }

    private fun handleProjectionStopped() {
        val wasActive = processingRunning.get()
        stopPlaybackCaptureInternal(notify = false)
        if (wasActive || _isProcessing.value) {
            _isProcessing.value = false
            resetMeters()
            _processingStatus.value = "Tangkapan audio dihentikan oleh sistem"
        }
        try {
            appContext?.stopService(Intent(appContext, AudioCaptureService::class.java))
        } catch (_: Throwable) {
        }
    }

    private fun resetMeters() {
        _gainReductionDb.value = 0f
        _levelLeftDb.value = -120f
        _levelRightDb.value = -120f
        _levelLufsDb.value = -120f
    }

    private fun releaseResources() {
        synchronized(resourceLock) {
            val record = audioRecord
            audioRecord = null
            if (record != null) {
                try {
                    record.release()
                } catch (_: Throwable) {
                }
            }
            val track = audioTrack
            audioTrack = null
            if (track != null) {
                try {
                    track.release()
                } catch (_: Throwable) {
                }
            }
            val callback = projectionCallback
            projectionCallback = null
            val projection = mediaProjection
            mediaProjection = null
            if (projection != null) {
                if (callback != null) {
                    try {
                        projection.unregisterCallback(callback)
                    } catch (_: Throwable) {
                    }
                }
                try {
                    projection.stop()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun outputTypeLabel(type: Int): String? = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker HP"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headset Kabel"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Headphone Kabel"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "DAC USB"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "Headset USB"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "Line Out"
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line Digital"
        else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        ) {
            "Bluetooth LE"
        } else {
            null
        }
    }

    fun release() {
        stopPlaybackCapture()
        try {
            nativeEngine?.release()
        } catch (t: Throwable) {
            Log.w(TAG, "Error releasing native engine: ${t.message}")
        }
        try {
            DynamicsProcessingManager.getInstance().release()
        } catch (t: Throwable) {
            Log.w(TAG, "Error releasing global DSP effects: ${t.message}")
        }
        if (instance === this) {
            instance = null
        }
    }
}
