package com.rafaaudio.rafadsp.audio

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rafaaudio.rafadsp.MainActivity
import com.rafaaudio.rafadsp.R

/**
 * Foreground service (mediaProjection type) required by Android for capturing
 * device playback audio and routing the DSP-processed result back to the speaker.
 */
class AudioCaptureService : Service() {

    companion object {
        private const val TAG = "AudioCaptureService"
        private const val CHANNEL_ID = "rafaeq_audio_capture"
        private const val NOTIFICATION_ID = 1001

        private const val ACTION_START = "com.rafaaudio.rafadsp.action.START_CAPTURE"
        private const val ACTION_STOP = "com.rafaaudio.rafadsp.action.STOP_CAPTURE"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_PROJECTION_DATA = "extra_projection_data"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, AudioCaptureService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_PROJECTION_DATA, data)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            try {
                AudioEngineManager.getInstance(context).stopPlaybackCapture()
            } catch (t: Throwable) {
                Log.w(TAG, "Error stopping engine: ${t.message}")
            }
            try {
                context.stopService(Intent(context, AudioCaptureService::class.java))
            } catch (t: Throwable) {
                Log.w(TAG, "Error stopping service: ${t.message}")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                AudioEngineManager.getInstance(applicationContext).stopPlaybackCapture()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val engine = AudioEngineManager.getInstance(applicationContext)
                if (engine.isProcessing.value) {
                    // Duplicate start command: DSP is already initialized and the
                    // pipeline is running. Do not initialize/start it a second time.
                    return START_NOT_STICKY
                }

                val notification = buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val projectionData = getProjectionData(intent)
                if (resultCode != Activity.RESULT_OK || projectionData == null) {
                    engine.setStatusMessage(
                        "Izin tangkap audio tidak tersedia"
                    )
                    stopForegroundCompat()
                    stopSelf()
                    return START_NOT_STICKY
                }

                val started = engine.startPlaybackCapture(resultCode, projectionData)
                if (!started) {
                    stopForegroundCompat()
                    stopSelf()
                }
            }

            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try {
            AudioEngineManager.getInstance(applicationContext).stopPlaybackCapture()
        } catch (t: Throwable) {
            Log.w(TAG, "Error stopping capture in onDestroy: ${t.message}")
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun getProjectionData(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
        }
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Pemrosesan Audio RQpro",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menampilkan status pemrosesan audio output secara real-time"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AudioCaptureService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("RQpro — Audio DSP aktif")
            .setContentText("Audio output diolah EQ & Limiter lalu dikirim ke speaker")
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Hentikan", stopPending)
            .build()
    }
}
