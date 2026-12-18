package com.mission90.tracker.water

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import com.mission90.tracker.R
import java.util.Locale

/** Keeps the water reminder on screen and speaks it until the user taps OK. */
class WaterService : Service(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speakPending = false
    private var text = EN_TEXT
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())

    private val repeat = object : Runnable {
        override fun run() {
            if (!Water.pending(this@WaterService)) {
                stopSelf()
                return
            }
            // No limit: keep speaking until the user taps OK.
            speak()
            handler.postDelayed(this, REPEAT_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Restarted by Android after being killed, but the user already tapped OK: nothing to do.
        if (intent == null && !Water.pending(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        Water.ensureChannel(this)
        val n = Water.buildNotification(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Water.NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Water.NOTIF_ID, n)
        }
        Water.setPending(this, true)
        holdWakeLock()
        handler.removeCallbacks(repeat)
        speak()
        handler.postDelayed(repeat, REPEAT_MS)
        // If Android kills the service, start it again so the reminder keeps talking.
        return START_STICKY
    }

    /** Keeps the CPU awake while the reminder is open, so repeats continue with the screen off. */
    private fun holdWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Mission90:water").apply {
            setReferenceCounted(false)
            acquire(WAKE_MAX_MS)
        }
    }

    private fun speak() {
        if (!Water.voice(this)) return
        val t = tts
        when {
            t == null -> {
                speakPending = true
                tts = TextToSpeech(applicationContext, this)
            }
            ttsReady -> t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "water")
            else -> speakPending = true
        }
    }

    override fun onInit(status: Int) {
        val t = tts ?: return
        if (status != TextToSpeech.SUCCESS) return
        ttsReady = true
        val arabic = resources.configuration.locales[0].language == "ar"
        text = EN_TEXT
        if (arabic) {
            val r = t.setLanguage(Locale("ar"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                t.setLanguage(Locale.US)
            } else {
                text = getString(R.string.water_speech)
            }
        } else {
            t.setLanguage(Locale.US)
        }
        t.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        if (speakPending) {
            speakPending = false
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "water")
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(repeat)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val EN_TEXT = "Time to drink water. Please drink a glass of water now."
        private const val REPEAT_MS = 15_000L
        private const val WAKE_MAX_MS = 4 * 60 * 60 * 1000L
    }
}
