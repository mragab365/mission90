package com.mission90.tracker.voice

import android.content.Context
import java.io.File

/** On-phone speech recognition (whisper.cpp, multilingual base model). Works offline, any language. */
object WhisperEngine {
    private const val MODEL_ASSET = "whisper-model.bin"

    private var loaded: Boolean? = null
    private var handle = 0L

    @JvmStatic private external fun nativeInit(path: String): Long
    @JvmStatic private external fun nativeFree(handle: Long)
    @JvmStatic private external fun nativeTranscribe(
        handle: Long, audio: FloatArray, threads: Int, prompt: String?, audioCtx: Int
    ): ByteArray?

    /** True when the native library and the model are inside this APK. */
    fun available(ctx: Context): Boolean {
        if (loaded == null) {
            loaded = try {
                System.loadLibrary("m90whisper")
                true
            } catch (t: Throwable) {
                false
            }
        }
        if (loaded != true) return false
        return try {
            ctx.assets.openFd(MODEL_ASSET).close()
            true
        } catch (e: Exception) {
            try {
                ctx.assets.open(MODEL_ASSET).close()
                true
            } catch (e2: Exception) {
                false
            }
        }
    }

    /** Copies the model out of the APK once, then loads it. Call from a background thread. */
    @Synchronized
    fun ensureLoaded(ctx: Context): Boolean {
        if (handle != 0L) return true
        if (!available(ctx)) return false
        val file = File(ctx.filesDir, MODEL_ASSET)
        val size = try {
            ctx.assets.openFd(MODEL_ASSET).use { it.length }
        } catch (e: Exception) {
            -1L
        }
        if (!file.exists() || (size > 0 && file.length() != size)) {
            val tmp = File(ctx.filesDir, "$MODEL_ASSET.tmp")
            ctx.assets.open(MODEL_ASSET).use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } }
            tmp.renameTo(file)
        }
        handle = nativeInit(file.absolutePath)
        return handle != 0L
    }

    fun isReady() = handle != 0L

    /** 16 kHz mono float samples -> text. Call from a background thread. */
    @Synchronized
    fun transcribe(samples: FloatArray): String? {
        if (handle == 0L) return null
        val seconds = samples.size / 16000.0
        // Shorter audio context = much faster on short clips.
        val audioCtx = ((seconds * 50).toInt() + 64).coerceIn(256, 1500)
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        // No numbers in the prompt, so silence can never turn into a fake weight.
        val prompt = "Body weight in kilograms. الوزن بالكيلو."
        val bytes = nativeTranscribe(handle, samples, threads, prompt, audioCtx) ?: return null
        return String(bytes, Charsets.UTF_8).trim()
    }
}
