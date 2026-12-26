package com.rafaaudio.rafadsp.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log

class GlobalAudioService : Service() {

    companion object {
        private const val TAG = "GlobalAudioService"
        private const val CHANNEL_ID = "global_audio_channel"
        private const val NOTIFICATION_ID = 9101

        const val ACTION_START = "com.rafaaudio.rafadsp.audio.START"
        const val ACTION_STOP = "com.rafaaudio.rafadsp.audio.STOP"

        fun start(context: Context) {
            val intent = Intent(context, GlobalAudioService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            try {
                GlobalAudioEffectManager.stop()
            } catch (t: Throwable) {
                Log.w(TAG, "Error stopping effect manager: ${t.message}")
            }
            try {
                context.stopService(Intent(context, GlobalAudioService::class.java))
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
                GlobalAudioEffectManager.stop()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (!startForegroundCompat()) {
                    GlobalAudioEffectManager.reportError(
                        "Gagal menampilkan notifikasi layanan latar depan"
                    )
                    GlobalAudioEffectManager.stop()
                    stopSelf()
                    return START_NOT_STICKY
                }
                // Requirement 3: Prevent duplicate DSP initialization between MainActivity/ViewModel and the ForegroundService onStartCommand
                if (!GlobalAudioEffectManager.isRunning.value) {
                    if (!GlobalAudioEffectManager.start()) {
                        stopForegroundCompat()
                        stopSelf()
                        return START_NOT_STICKY
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Paksa layanan tetap aktif di latar belakang meski aplikasi dihapus dari recents.
        Log.i(TAG, "Task dihapus; mempertahankan Global DSP di latar belakang")
        try {
            if (!startForegroundCompat()) {
                Log.w(TAG, "Gagal menegaskan ulang foreground notification")
            }
            if (!GlobalAudioEffectManager.isRunning.value) {
                GlobalAudioEffectManager.start()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error onTaskRemoved: ${t.message}")
        }
        super.onTaskRemoved(rootIntent)
    }

    @Suppress("DEPRECATION")
    private fun startForegroundCompat(): Boolean {
        return try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            Log.i(TAG, "Foreground service dimulai")
            true
        } catch (t: Throwable) {
            Log.e(TAG, "Gagal start foreground: ${t.message}", t)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                stopForeground(true)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error stop foreground: ${t.message}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Global DSP Audio",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Menampilkan notifikasi saat pemrosesan audio global aktif"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                manager.createNotificationChannel(channel)
            } catch (t: Throwable) {
                Log.w(TAG, "Gagal membuat channel notifikasi: ${t.message}")
            }
        }
    }

    private fun buildNotification(): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        builder
            .setContentTitle("RQpro Global DSP Aktif")
            .setContentText("Memproses audio global sistem secara in-place (Tanpa Doubling)")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    override fun onDestroy() {
        try {
            stopForegroundCompat()
            GlobalAudioEffectManager.stop()
        } catch (t: Throwable) {
            Log.w(TAG, "Error saat membersihkan service: ${t.message}")
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
