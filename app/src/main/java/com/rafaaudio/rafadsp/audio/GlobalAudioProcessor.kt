package com.rafaaudio.rafadsp.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.min

/**
 * GlobalAudioProcessor
 *
 * Menangkap audio global dari aplikasi lain di HP (misalnya pemutar musik, YouTube, game)
 * menggunakan AudioPlaybackCaptureConfiguration + MediaProjection (Android 10 / API 29+),
 * memprosesnya melalui mesin DSP native (EQ + Limiter), lalu memutarnya kembali ke
 * output audio (speaker / headset / Bluetooth).
 *
 * Arsitektur:
 *   AudioRecord (capture global) -> DSP native (FloatArray L/R) -> AudioTrack (output)
 */
class GlobalAudioProcessor(
    private val context: Context,
    private val audioEngine: AudioEngineManager
) {
    companion object {
        private const val TAG = "GlobalAudioProcessor"
        const val SAMPLE_RATE = 44100
        const val CHANNEL_COUNT = 2
        private const val FRAMES_PER_BUFFER = 512
        private val REQUIRED_MIN_SDK = 29 // Android 10
    }

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _isSupported = MutableStateFlow(Build.VERSION.SDK_INT >= REQUIRED_MIN_SDK)
    val isSupported: StateFlow<Boolean> = _isSupported.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _capturedFrames = MutableStateFlow(0L)
    val capturedFrames: StateFlow<Long> = _capturedFrames.asStateFlow()

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var mediaProjection: MediaProjection? = null
    private var processorScope: CoroutineScope? = null

    private val lock = Any()

    /** Membuat konfigurasi MediaProjection untuk menangkap audio global (USAGE_MEDIA + GAME). */
    @SuppressLint("MissingPermission")
    private fun buildPlaybackCaptureConfig(projection: MediaProjection): AudioPlaybackCaptureConfiguration {
        return AudioPlaybackCaptureConfiguration.Builder(projection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
    }

    /**
     * Memulai pemrosesan audio global.
     * @param mediaProjectionToken hasil dari MediaProjectionManager.createScreenCaptureIntent()
     * @param resultCode resultCode dari ActivityResult
     * @param resultData data dari ActivityResult
     * @param onStart callback ketika berhasil mulai
     * @param onError callback ketika gagal (berisi pesan error)
     */
    @SuppressLint("MissingPermission")
    fun start(
        resultCode: Int,
        resultData: android.content.Intent,
        onStart: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        synchronized(lock) {
            if (_isRunning.value) {
                Log.w(TAG, "Global audio processor sudah berjalan")
                onStart()
                return
            }

            if (Build.VERSION.SDK_INT < REQUIRED_MIN_SDK) {
                val msg = "Membutuhkan Android 10 (API 29) atau lebih baru"
                _lastError.value = msg
                onError(msg)
                return
            }

            try {
                val projectionManager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                val projection = projectionManager.getMediaProjection(resultCode, resultData)
                if (projection == null) {
                    val msg = "MediaProjection tidak tersedia"
                    _lastError.value = msg
                    onError(msg)
                    return
                }
                mediaProjection = projection

                // --- 1. Siapkan AudioRecord (capture global) ---
                val captureConfig = buildPlaybackCaptureConfig(projection)
                val channelMask = AudioFormat.CHANNEL_IN_STEREO
                val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, channelMask, AudioFormat.ENCODING_PCM_FLOAT)
                if (minBufferSize <= 0) {
                    val msg = "Perangkat tidak mendukung capture audio float"
                    stopInternal()
                    _lastError.value = msg
                    onError(msg)
                    return
                }
                val recordBufferSize = maxOf(minBufferSize, FRAMES_PER_BUFFER * CHANNEL_COUNT * 4)

                val record = AudioRecord.Builder()
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(channelMask)
                            .build()
                    )
                    .setBufferSizeInBytes(recordBufferSize)
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .build()

                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    val msg = "Gagal inisialisasi AudioRecord (capture global)"
                    try { record.release() } catch (_: Throwable) {}
                    stopInternal()
                    _lastError.value = msg
                    onError(msg)
                    return
                }
                audioRecord = record

                // --- 2. Siapkan AudioTrack (output) ---
                val trackMinBuffer = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
                val trackBufferSize = maxOf(trackMinBuffer, FRAMES_PER_BUFFER * CHANNEL_COUNT * 4)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(trackBufferSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    val msg = "Gagal inisialisasi AudioTrack (output)"
                    try { track.release() } catch (_: Throwable) {}
                    try { record.release() } catch (_: Throwable) {}
                    stopInternal()
                    _lastError.value = msg
                    onError(msg)
                    return
                }
                audioTrack = track

                // --- 3. Mulai capture & playback ---
                track.play()
                record.startRecording()
                _isRunning.value = true
                _lastError.value = null
                _capturedFrames.value = 0L

                // --- 4. Jalankan thread pemrosesan ---
                val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
                processorScope = scope
                scope.launch {
                    runProcessingLoop(record, track)
                }

                Log.i(TAG, "Global audio processing dimulai (sr=$SAMPLE_RATE)")
                onStart()
            } catch (t: Throwable) {
                Log.e(TAG, "Gagal memulai global audio: ${t.message}", t)
                stopInternal()
                val msg = "Gagal memulai: ${t.message}"
                _lastError.value = msg
                onError(msg)
            }
        }
    }

    /** Loop utama: baca buffer global -> proses DSP -> tulis ke output. */
    private fun runProcessingLoop(record: AudioRecord, track: AudioTrack) {
        val frames = FRAMES_PER_BUFFER
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        val interleaved = FloatArray(frames * CHANNEL_COUNT)

        try {
            while (processorScope?.isActive == true && _isRunning.value) {
                val read = record.read(interleaved, 0, interleaved.size, AudioRecord.READ_BLOCKING)
                if (read > 0) {
                    val readFrames = minOf(read / CHANNEL_COUNT, frames)
                    if (readFrames <= 0) continue
                    // Deinterleave stereo -> L/R
                    for (i in 0 until readFrames) {
                        left[i] = interleaved[i * CHANNEL_COUNT]
                        right[i] = interleaved[i * CHANNEL_COUNT + 1]
                    }

                    // Proses melalui mesin DSP native (EQ + Limiter + Preamp)
                    audioEngine.processGlobalBuffer(left, right, readFrames)

                    // Re-interleave hasil
                    for (i in 0 until readFrames) {
                        interleaved[i * CHANNEL_COUNT] = left[i]
                        interleaved[i * CHANNEL_COUNT + 1] = right[i]
                    }

                    // Tulis ke output (blocking write agar tidak buffer overflow)
                    var offset = 0
                    var toWrite = readFrames * CHANNEL_COUNT
                    while (toWrite > 0 && _isRunning.value) {
                        val written = track.write(interleaved, offset, toWrite, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) break
                        offset += written
                        toWrite -= written
                    }

                    _capturedFrames.value = _capturedFrames.value + readFrames
                } else if (read < 0) {
                    Log.w(TAG, "AudioRecord.read error: $read")
                    _lastError.value = "Pembacaan audio global gagal ($read)"
                    break
                }
            }
        } catch (t: Throwable) {
            // Jangan biarkan exception di thread audio mematikan proses aplikasi.
            Log.e(TAG, "Loop pemrosesan audio global berhenti: ${t.message}", t)
            _lastError.value = "Pemrosesan audio global berhenti: ${t.message}"
        } finally {
            stopInternal()
        }
    }

    /** Menghentikan pemrosesan audio global dengan aman. */
    fun stop() {
        stopInternal()
    }

    private fun stopInternal() {
        synchronized(lock) {
            try {
                _isRunning.value = false
                processorScope?.cancel()
                processorScope = null

                val rec = audioRecord
                if (rec != null) {
                    try { rec.stop() } catch (_: Throwable) {}
                    try { rec.release() } catch (_: Throwable) {}
                }
                audioRecord = null

                val trk = audioTrack
                if (trk != null) {
                    try { trk.stop() } catch (_: Throwable) {}
                    try { trk.release() } catch (_: Throwable) {}
                }
                audioTrack = null

                val proj = mediaProjection
                if (proj != null) {
                    try { proj.stop() } catch (_: Throwable) {}
                }
                mediaProjection = null

                Log.i(TAG, "Global audio processing dihentikan")
            } catch (t: Throwable) {
                Log.w(TAG, "Error saat menghentikan global audio: ${t.message}")
            }
        }
    }
}
