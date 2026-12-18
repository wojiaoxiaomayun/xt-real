#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "ptts.h"

#define JNI(name) Java_dev_xt_real_NativeSpeech_##name

// The Java speech worker owns the handle. ptts_speak calls back on that same thread.
JNIEXPORT jlong JNICALL JNI(open)(JNIEnv *env, jclass cls, jstring path, jstring language, jstring speaker) {
    (void)cls;
    const char *dir = (*env)->GetStringUTFChars(env, path, NULL);
    if (!dir) return 0;
    const char *lang = (*env)->GetStringUTFChars(env, language, NULL);
    PttsHandle *h = NULL;
    if (lang) {
        h = ptts_new(dir, PTTS_UNIT_CPU, lang);
        (*env)->ReleaseStringUTFChars(env, language, lang);
    }
    (*env)->ReleaseStringUTFChars(env, path, dir);
    if (h && speaker) {
        const char *file = (*env)->GetStringUTFChars(env, speaker, NULL);
        bool ok = file && ptts_add_voice(h, "selected", file) && ptts_set_voice(h, "selected");
        if (file) (*env)->ReleaseStringUTFChars(env, speaker, file);
        if (!ok) { ptts_free(h); return 0; }
    }
    return (jlong)(intptr_t)h;
}

typedef struct {
    JNIEnv *env;
    jobject sink;
    jmethodID write;
} Sink;

static bool audio(const float *pcm, size_t n, void *data) {
    Sink *s = data;
    JNIEnv *env = s->env;
    if ((*env)->ExceptionCheck(env) || n > INT32_MAX) return false;
    jfloatArray samples = (*env)->NewFloatArray(env, (jsize)n);
    if (!samples) return false;
    (*env)->SetFloatArrayRegion(env, samples, 0, (jsize)n, pcm);
    jboolean more = JNI_FALSE;
    if (!(*env)->ExceptionCheck(env))
        more = (*env)->CallBooleanMethod(env, s->sink, s->write, samples);
    (*env)->DeleteLocalRef(env, samples);
    return !(*env)->ExceptionCheck(env) && more;
}

JNIEXPORT jboolean JNICALL JNI(speak)(JNIEnv *env, jclass cls, jlong handle, jbyteArray input, jobject sink) {
    (void)cls;
    if (!handle) return JNI_FALSE;
    jclass type = (*env)->GetObjectClass(env, sink);
    if (!type) return JNI_FALSE;
    Sink receiver = {env, sink, (*env)->GetMethodID(env, type, "write", "([F)Z")};
    if (!receiver.write) return JNI_FALSE;
    jsize len = (*env)->GetArrayLength(env, input);
    char *text = calloc((size_t)len + 1, 1);
    if (!text) return JNI_FALSE;
    (*env)->GetByteArrayRegion(env, input, 0, len, (jbyte *)text);
    PttsResult result = {0};
    bool ok = !(*env)->ExceptionCheck(env) &&
        ptts_speak((PttsHandle *)(intptr_t)handle, text, audio, &receiver, &result);
    free(text);
    return ok && result.samples > 0;
}

JNIEXPORT void JNICALL JNI(close)(JNIEnv *env, jclass cls, jlong handle) {
    (void)env;
    (void)cls;
    if (handle) ptts_free((PttsHandle *)(intptr_t)handle);
}
