package com.kupymusic.eq

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect

/**
 * Listens for music player apps (e.g., Spotify, YouTube Music on supported builds, local players)
 * broadcasting their AudioEffect session IDs so kupy music can attach the 31-band EQ automatically.
 */
class SessionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
        val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) ?: "Unknown App"
        if (sessionId == AudioEffect.ERROR || sessionId <= 0) return

        when (intent.action) {
            AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                KupyAudioEngine.onSessionOpened(context, sessionId, pkg)
                KupyEqService.start(context)
            }

            AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                KupyAudioEngine.onSessionClosed(context, sessionId)
            }
        }
    }
}
