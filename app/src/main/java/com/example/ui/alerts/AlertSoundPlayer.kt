package com.example.ui.alerts

import android.content.Context
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/**
 * Plays a short audible alert sound locally on the phone when a forbidden person is recognized.
 */
object AlertSoundPlayer {

    fun playAlertSound(context: Context) {
        try {
            val toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            toneGenerator.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 900)
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    toneGenerator.release()
                } catch (_: Exception) {
                }
            }, 1100)
        } catch (_: Exception) {
            // Fallback to default notification sound if alarm tone stream is unavailable
            try {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri)
                ringtone?.play()
            } catch (_: Exception) {
            }
        }
    }
}
