// Small JNI bridge between the app and whisper.cpp (on-phone speech recognition).
#include <jni.h>
#include <string.h>
#include <stdlib.h>
#include "whisper.h"

JNIEXPORT jlong JNICALL
Java_com_mission90_tracker_voice_WhisperEngine_nativeInit(JNIEnv *env, jclass cls, jstring path) {
    const char *p = (*env)->GetStringUTFChars(env, path, NULL);
    struct whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    struct whisper_context *ctx = whisper_init_from_file_with_params(p, cp);
    (*env)->ReleaseStringUTFChars(env, path, p);
    return (jlong) (intptr_t) ctx;
}

JNIEXPORT void JNICALL
Java_com_mission90_tracker_voice_WhisperEngine_nativeFree(JNIEnv *env, jclass cls, jlong handle) {
    struct whisper_context *ctx = (struct whisper_context *) (intptr_t) handle;
    if (ctx) whisper_free(ctx);
}

// Returns the recognised text as UTF-8 bytes (Arabic safe), or null on failure.
JNIEXPORT jbyteArray JNICALL
Java_com_mission90_tracker_voice_WhisperEngine_nativeTranscribe(
        JNIEnv *env, jclass cls, jlong handle, jfloatArray audio, jint threads, jstring prompt, jint audioCtx) {
    struct whisper_context *ctx = (struct whisper_context *) (intptr_t) handle;
    if (!ctx) return NULL;

    struct whisper_full_params wp = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    wp.print_realtime = false;
    wp.print_progress = false;
    wp.print_timestamps = false;
    wp.print_special = false;
    wp.translate = false;
    wp.language = "auto";        // any language
    wp.detect_language = false;
    wp.n_threads = threads;
    wp.no_context = true;
    wp.single_segment = true;
    wp.no_timestamps = true;
    wp.audio_ctx = audioCtx;

    const char *pr = NULL;
    if (prompt != NULL) {
        pr = (*env)->GetStringUTFChars(env, prompt, NULL);
        wp.initial_prompt = pr;
    }

    jsize n = (*env)->GetArrayLength(env, audio);
    jfloat *data = (*env)->GetFloatArrayElements(env, audio, NULL);
    int rc = whisper_full(ctx, wp, data, n);
    (*env)->ReleaseFloatArrayElements(env, audio, data, JNI_ABORT);
    if (pr) (*env)->ReleaseStringUTFChars(env, prompt, pr);
    if (rc != 0) return NULL;

    size_t cap = 1024, len = 0;
    char *buf = (char *) malloc(cap);
    if (!buf) return NULL;
    buf[0] = 0;
    int segs = whisper_full_n_segments(ctx);
    for (int i = 0; i < segs; i++) {
        const char *t = whisper_full_get_segment_text(ctx, i);
        size_t tl = strlen(t);
        if (len + tl + 2 > cap) {
            cap = (len + tl + 2) * 2;
            char *nb = (char *) realloc(buf, cap);
            if (!nb) { free(buf); return NULL; }
            buf = nb;
        }
        memcpy(buf + len, t, tl);
        len += tl;
        buf[len++] = ' ';
        buf[len] = 0;
    }
    jbyteArray out = (*env)->NewByteArray(env, (jsize) len);
    (*env)->SetByteArrayRegion(env, out, 0, (jsize) len, (const jbyte *) buf);
    free(buf);
    return out;
}
