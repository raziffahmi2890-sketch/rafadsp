package com.rafaaudio.rafadsp.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi

/**
 * Thread-safe process-wide singleton for the global audio-effects chain attached
 * to audio session 0 (the system output mix).
 *
 * Android only allows one active effect chain on session 0. Before a new
 * [DynamicsProcessing] instance is created, every previously held
 * DynamicsProcessing, Equalizer and BassBoost instance is explicitly disabled
 * and released so stale native effects can neither keep processing system audio
 * nor play it twice.
 */
class DynamicsProcessingManager private constructor() {

    companion object {
        private const val TAG = "DynamicsProcessingManager"
        private const val GLOBAL_AUDIO_SESSION_ID = 0

        @Volatile
        private var instance: DynamicsProcessingManager? = null

        fun getInstance(): DynamicsProcessingManager {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: DynamicsProcessingManager().also { instance = it }
            }
        }
    }

    private val lock = Any()

    @Volatile
    private var dynamicsProcessing: DynamicsProcessing? = null

    @Volatile
    private var equalizer: Equalizer? = null

    @Volatile
    private var bassBoost: BassBoost? = null

    @Volatile
    var isInitialized: Boolean = false
        private set

    /**
     * True while a global (session 0) DynamicsProcessing effect is enabled.
     * When true, no local output stream may be started, otherwise system audio
     * would be played a second time on top of the globally processed mix.
     */
    @Volatile
    var isGlobalDspActive: Boolean = false
        private set

    /**
     * Releases any existing effect instances, then creates a fresh
     * `DynamicsProcessing(0)` instance. Safe to call from any thread.
     */
    fun initialize(): DynamicsProcessing? = synchronized(lock) {
        initializeLocked()
    }

    private fun initializeLocked(): DynamicsProcessing? {
        // Always tear down any existing global effects before creating a new one.
        releaseExistingEffectsLocked()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            Log.w(TAG, "DynamicsProcessing requires Android 9 (API 28)")
            isInitialized = false
            isGlobalDspActive = false
            return null
        }

        return try {
            createDynamicsProcessingLocked().also {
                isInitialized = true
                isGlobalDspActive = false
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to create global DynamicsProcessing(0): ${t.message}", t)
            isInitialized = false
            isGlobalDspActive = false
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun createDynamicsProcessingLocked(): DynamicsProcessing {
        val created = DynamicsProcessing(GLOBAL_AUDIO_SESSION_ID)
        try {
            // Never let a freshly created global effect alter audio until enabled.
            created.enabled = false
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to disable new DynamicsProcessing: ${t.message}", t)
        }
        dynamicsProcessing = created
        return created
    }

    /**
     * Enables or disables the global session-0 DSP chain.
     *
     * @return true when the requested state was applied successfully.
     */
    fun setGlobalDspEnabled(enabled: Boolean): Boolean = synchronized(lock) {
        if (!enabled) {
            disableDynamicsProcessingLocked()
            isGlobalDspActive = false
            return@synchronized true
        }

        val effect = dynamicsProcessing ?: initializeLocked() ?: return@synchronized false
        return@synchronized try {
            effect.enabled = true
            isGlobalDspActive = true
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to enable global DynamicsProcessing: ${t.message}", t)
            isGlobalDspActive = false
            false
        }
    }

    fun release() = synchronized(lock) {
        releaseExistingEffectsLocked()
        isInitialized = false
        isGlobalDspActive = false
    }

    /** Registers an existing Equalizer so it is disabled/released with the global chain. */
    fun adoptEqualizer(effect: Equalizer?) = synchronized(lock) {
        releaseEqualizerLocked()
        equalizer = effect
    }

    /** Registers an existing BassBoost so it is disabled/released with the global chain. */
    fun adoptBassBoost(effect: BassBoost?) = synchronized(lock) {
        releaseBassBoostLocked()
        bassBoost = effect
    }

    private fun disableDynamicsProcessingLocked() {
        val effect = dynamicsProcessing
        if (effect != null) {
            try {
                effect.enabled = false
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to disable DynamicsProcessing: ${t.message}", t)
            }
        }
    }

    private fun releaseExistingEffectsLocked() {
        releaseDynamicsProcessingLocked()
        releaseEqualizerLocked()
        releaseBassBoostLocked()
    }

    private fun releaseDynamicsProcessingLocked() {
        val existing = dynamicsProcessing
        dynamicsProcessing = null
        if (existing != null) {
            try {
                existing.enabled = false
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to disable existing DynamicsProcessing: ${t.message}", t)
            }
            try {
                existing.release()
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to release existing DynamicsProcessing: ${t.message}", t)
            }
        }
    }

    private fun releaseEqualizerLocked() {
        val existing = equalizer
        equalizer = null
        if (existing != null) {
            try {
                existing.enabled = false
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to disable existing Equalizer: ${t.message}", t)
            }
            try {
                existing.release()
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to release existing Equalizer: ${t.message}", t)
            }
        }
    }

    private fun releaseBassBoostLocked() {
        val existing = bassBoost
        bassBoost = null
        if (existing != null) {
            try {
                existing.enabled = false
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to disable existing BassBoost: ${t.message}", t)
            }
            try {
                existing.release()
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to release existing BassBoost: ${t.message}", t)
            }
        }
    }
}
