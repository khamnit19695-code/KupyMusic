package com.kupymusic.eq

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the 31-band DynamicsProcessing EQ alive in the background while listening to music.
 */
class KupyEqService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        KupyAudioEngine.init(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            KupyAudioEngine.setEqEnabled(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        startForeground(NOTIFICATION_ID, notification)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "kupy music EQ",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "แสดงสถานะการทำงานของอีควอไลเซอร์ 31 แบนด์ในพื้นหลัง"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, KupyEqService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val state = KupyAudioEngine.state.value
        val subtitle = if (state.eqEnabled) {
            "Preset: ${state.activePreset} · ${state.attachedPackage}"
        } else {
            "EQ ปิดอยู่ (Bypass)"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("kupy music · 31-Band EQ")
            .setContentText(subtitle)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, "ปิด EQ", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "kupy_eq_channel"
        private const val NOTIFICATION_ID = 3101
        private const val ACTION_STOP = "com.kupymusic.eq.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, KupyEqService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(context, intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
