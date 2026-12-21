package com.mission90.tracker.water

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationManagerCompat
import com.mission90.tracker.R
import java.util.Locale

/**
 * Runs all the time while water reminders are ON (quiet status notification), so vivo keeps the app alive.
 * When a reminder is due it shows the reminder and speaks every 15 s until the user taps OK.
 */
class WaterService : Service(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speakPending = false
    private var text = EN_TEXT
    private var wakeLock: PowerManager.WakeLock? = null
    private var reminding = false
    private val handler = Handler(Looper.getMainLooper())

    private val repeat = object : Runnable {
        override fun run() {
            if (!Water.pending(this@WaterService)) {
                stopReminding()
                return
            }
            speak()
            handler.postDelayed(this, repeatMs())
        }
    }

    /**
     * Keep-alive: an endless *silent* sound. vivo does not freeze apps that are playing sound,
     * so the app stays awake and its own timer can ring exactly on time.
     */
    private var silent: AudioTrack? = null

    private fun updateKeepAlive() {
        val want = Water.enabled(this) && Water.keepMode(this) == "max"
        if (want && silent == null) {
            try {
                val rate = 8000
                val n = rate // 1 second of silence, looped forever
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(n * 2)
                    .build()
                track.write(ShortArray(n), 0, n)
                track.setLoopPoints(0, n, -1)
                track.play()
                silent = track
                Water.log(this, "Keep-alive ON")
            } catch (e: Exception) {
                Water.log(this, "Keep-alive failed: " + e.javaClass.simpleName)
            }
        } else if (!want && silent != null) {
            stopKeepAlive()
            Water.log(this, "Keep-alive OFF")
        }
    }

    /**
     * Battery saver: a 2-second silent sound at every 5-minute wake-up. vivo sees recent activity and
     * does not freeze the app, but the phone sleeps normally in between.
     */
    private fun pulse() {
        if (!Water.enabled(this) || Water.keepMode(this) != "saver" || silent != null) return
        val pm = getSystemService(PowerManager::class.java)
        val wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Mission90:pulse")
        wl?.acquire(6_000L)
        try {
            val rate = 8000
            val n = rate * 2 // 2 seconds of silence
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(rate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(n * 2)
                .build()
            track.write(ShortArray(n), 0, n)
            track.play()
            handler.postDelayed({
                try { track.stop() } catch (e: Exception) {}
                track.release()
            }, 2_500L)
        } catch (e: Exception) {
            // ignore: the heartbeat alarm itself still wakes the app
        }
    }

    private fun stopKeepAlive() {
        silent?.let {
            try { it.stop() } catch (e: Exception) {}
            it.release()
        }
        silent = null
    }

    /** Every 15 s while alive: ring if a reminder time has passed, and re-set the alarms. */
    private var watchdogRuns = 0
    private val watchdog = object : Runnable {
        override fun run() {
            // With keep-alive the app is awake, so its own timer rings right on time.
            Water.handleDue(this@WaterService, if (silent != null) "timer" else "watchdog")
            watchdogRuns++
            if (watchdogRuns % 20 == 0 && Water.enabled(this@WaterService) && Water.nextAt(this@WaterService) > 0) {
                Water.arm(this@WaterService, Water.nextAt(this@WaterService))
            }
            handler.postDelayed(this, watchdogMs())
        }
    }

    private fun watchdogMs(): Long = if (silent != null) WATCHDOG_MS else WATCHDOG_SAVER_MS

    private fun repeatMs(): Long = Water.repeatSec(this) * 1000L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Water.log(this, "Service started")
    }

    /** User swiped the app away in recent apps: keep the alarms set. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Water.log(this, "App swiped from recents")
        if (Water.enabled(this) && Water.nextAt(this) > 0) Water.arm(this, Water.nextAt(this))
        super.onTaskRemoved(rootIntent)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Water.ensureChannel(this)
        goForeground(Water.statusNotification(this))

        when (intent?.action) {
            Water.ACTION_FIRE -> Water.handleDue(this, "alarm")
            Water.ACTION_HEARTBEAT -> {
                pulse()
                Water.handleDue(this, "heartbeat")
                val due = Water.nextAt(this)
                if (Water.enabled(this) && due > 0) Water.arm(this, due)
            }
            Water.ACTION_REMIND -> startReminding()
            Water.ACTION_CONFIRM -> stopReminding()
            null -> {
                // Android restarted the service after vivo killed it: catch up anything missed.
                Water.log(this, "Service restarted by Android")
                if (Water.pending(this) && !reminding) startReminding()
                Water.handleDue(this, "restart")
            }
            else -> if (Water.pending(this) && !reminding) startReminding()
        }
        updateKeepAlive()
        Water.armHeartbeat(this)
        handler.removeCallbacks(watchdog)
        handler.postDelayed(watchdog, watchdogMs())

        if (!Water.enabled(this) && !Water.pending(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun goForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(Water.STATUS_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(Water.STATUS_ID, n)
        }
    }

    private fun startReminding() {
        reminding = true
        Water.setPending(this, true)
        try {
            NotificationManagerCompat.from(this).notify(Water.NOTIF_ID, Water.buildNotification(this))
        } catch (e: SecurityException) {
        }
        holdWakeLock()
        handler.removeCallbacks(repeat)
        speak()
        handler.postDelayed(repeat, repeatMs())
    }

    private fun stopReminding() {
        reminding = false
        handler.removeCallbacks(repeat)
        tts?.stop()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        NotificationManagerCompat.from(this).cancel(Water.NOTIF_ID)
        if (!Water.enabled(this)) stopSelf()
    }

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
        if (speakPending && Water.pending(this)) {
            speakPending = false
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "water")
        }
    }

    override fun onDestroy() {
        if (Water.enabled(this)) Water.log(this, "Service stopped")
        handler.removeCallbacks(repeat)
        handler.removeCallbacks(watchdog)
        stopKeepAlive()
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
        private const val WATCHDOG_MS = 15_000L
        private const val WATCHDOG_SAVER_MS = 60_000L
        private const val WAKE_MAX_MS = 4 * 60 * 60 * 1000L
    }
}
