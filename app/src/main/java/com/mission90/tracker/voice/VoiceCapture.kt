package com.mission90.tracker.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.mission90.tracker.R
import java.util.concurrent.Executors
import kotlin.math.sqrt

/**
 * Own mic screen (no Google popup): records up to 8 s, stops by itself after you finish talking,
 * then the on-phone AI turns the speech into text.
 */
class VoiceCapture(private val activity: AppCompatActivity) {

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    @Volatile private var stopRequested = false
    @Volatile private var cancelled = false
    private var dialog: AlertDialog? = null
    private lateinit var status: TextView

    /** onText(null) = nothing understood / cancelled. */
    fun start(onText: (String?) -> Unit) {
        stopRequested = false
        cancelled = false
        showDialog()
        worker.execute {
            val ctx = activity.applicationContext
            if (!WhisperEngine.isReady()) {
                post { status.setText(R.string.voice_loading) }
                if (!WhisperEngine.ensureLoaded(ctx)) {
                    finish(null, onText)
                    return@execute
                }
            }
            post { status.setText(R.string.voice_listening) }
            val audio = record()
            if (cancelled || audio == null) {
                finish(null, onText)
                return@execute
            }
            post { status.setText(R.string.voice_thinking) }
            val text = try {
                WhisperEngine.transcribe(audio)
            } catch (t: Throwable) {
                null
            }
            finish(text, onText)
        }
    }

    private fun post(r: () -> Unit) = main.post { if (!activity.isFinishing) r() }

    private fun finish(text: String?, onText: (String?) -> Unit) {
        main.post {
            dialog?.dismiss()
            dialog = null
            if (!cancelled && !activity.isFinishing) onText(text)
        }
    }

    private fun showDialog() {
        val pad = (24 * activity.resources.displayMetrics.density).toInt()
        val box = LinearLayout(activity)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(pad, pad, pad, pad / 2)
        val mic = TextView(activity)
        mic.text = "🎤"
        mic.textSize = 56f
        mic.gravity = Gravity.CENTER
        status = TextView(activity)
        status.textSize = 18f
        status.gravity = Gravity.CENTER
        status.setText(R.string.voice_listening)
        val hint = TextView(activity)
        hint.textSize = 13f
        hint.gravity = Gravity.CENTER
        hint.setText(R.string.voice_any_lang)
        val bar = ProgressBar(activity)
        box.addView(mic)
        box.addView(status)
        box.addView(hint)
        box.addView(bar)
        dialog = AlertDialog.Builder(activity)
            .setView(box)
            .setCancelable(false)
            .setPositiveButton(R.string.voice_stop) { _, _ -> stopRequested = true }
            .setNegativeButton(R.string.cancel) { _, _ ->
                cancelled = true
                stopRequested = true
            }
            .show()
        // Keep the dialog open when "Done" is tapped (it closes after the AI answers).
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener { stopRequested = true }
    }

    /** Returns 16 kHz mono float audio, or null if nothing was said. */
    @SuppressLint("MissingPermission")
    private fun record(): FloatArray? {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, rate)
            )
        } catch (e: Exception) {
            return null
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            return null
        }
        val maxSamples = rate * 8
        val all = ShortArray(maxSamples)
        var total = 0
        val chunk = ShortArray(rate / 10) // 100 ms
        var heardSpeech = false
        var quietChunks = 0
        var noiseFloor = 0.0
        var chunks = 0
        rec.startRecording()
        try {
            while (!stopRequested && total < maxSamples) {
                val n = rec.read(chunk, 0, chunk.size)
                if (n <= 0) break
                val copy = minOf(n, maxSamples - total)
                System.arraycopy(chunk, 0, all, total, copy)
                total += copy
                var sum = 0.0
                for (i in 0 until n) sum += chunk[i].toDouble() * chunk[i]
                val rms = sqrt(sum / n)
                chunks++
                if (chunks <= 3) {
                    noiseFloor = maxOf(noiseFloor, rms)
                    continue
                }
                val loud = rms > maxOf(600.0, noiseFloor * 2.5)
                if (loud) {
                    heardSpeech = true
                    quietChunks = 0
                } else if (heardSpeech) {
                    quietChunks++
                    if (quietChunks >= 12) break // 1.2 s of quiet after talking = done
                }
                if (!heardSpeech && chunks > 60) break // 6 s and nothing said
            }
        } finally {
            try { rec.stop() } catch (e: Exception) {}
            rec.release()
        }
        if (!heardSpeech || total < rate / 2) return null
        val out = FloatArray(maxOf(total, rate)) // at least 1 s
        for (i in 0 until total) out[i] = all[i] / 32768f
        return out
    }
}
