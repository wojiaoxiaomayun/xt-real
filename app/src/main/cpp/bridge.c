#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "voxnexus-mt.h"

// C export of libggml.so. Backend plugins live next to it in nativeLibraryDir.
extern void ggml_backend_load_all_from_path(const char *dir);

#define JNI(name) Java_dev_xt_real_NativeMt_##name
#define CTX(h) ((voxnexus_mt_context *)(intptr_t)(h))

static void fail(JNIEnv *env, enum voxnexus_mt_status status) {
    if ((*env)->ExceptionCheck(env)) return;
    jclass type = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (type) (*env)->ThrowNew(env, type, voxnexus_mt_status_str(status));
}

// All operations except cancel are serialized on the engine worker.
JNIEXPORT jlong JNICALL JNI(open)(JNIEnv *env, jclass cls, jstring directory, jstring path) {
    (void)cls;
    static bool scanned;
    voxnexus_mt_set_log_level(VOXNEXUS_MT_LOG_NONE);
    if (!scanned) {
        const char *dir = (*env)->GetStringUTFChars(env, directory, NULL);
        if (!dir) return 0;
        ggml_backend_load_all_from_path(dir);
        (*env)->ReleaseStringUTFChars(env, directory, dir);
        scanned = true;
    }
    const char *file = (*env)->GetStringUTFChars(env, path, NULL);
    if (!file) return 0;
    struct voxnexus_mt_params params = voxnexus_mt_default_params();
    params.n_threads = 2;
    params.n_threads_batch = 3;
    params.repetition_penalty = 1.0f;
    voxnexus_mt_context *ctx = NULL;
    enum voxnexus_mt_status status = voxnexus_mt_init(file, &params, &ctx);
    (*env)->ReleaseStringUTFChars(env, path, file);
    if (status != VOXNEXUS_MT_OK) fail(env, status);
    return (jlong)(intptr_t)ctx;
}

typedef struct {
    JNIEnv *env;
    jobject receiver;
    jmethodID method;
} Stream;

// Send standard UTF-8, since JNI modified UTF-8 would corrupt emoji and rare CJK.
static bool emit(const char *text, void *data) {
    Stream *s = data;
    JNIEnv *env = s->env;
    if ((*env)->ExceptionCheck(env)) return false;
    jsize len = (jsize)strlen(text);
    jbyteArray bytes = (*env)->NewByteArray(env, len);
    if (!bytes) return false;
    (*env)->SetByteArrayRegion(env, bytes, 0, len, (const jbyte *)text);
    jboolean more = JNI_FALSE;
    if (!(*env)->ExceptionCheck(env))
        more = (*env)->CallBooleanMethod(env, s->receiver, s->method, bytes);
    (*env)->DeleteLocalRef(env, bytes);
    return !(*env)->ExceptionCheck(env) && more;
}

JNIEXPORT jint JNICALL JNI(run)(JNIEnv *env, jclass cls, jlong handle, jbyteArray input,
                               jstring from, jstring to, jobject receiver) {
    (void)cls;
    jclass type = (*env)->GetObjectClass(env, receiver);
    if (!type) return -1;
    Stream stream = {env, receiver, (*env)->GetMethodID(env, type, "update", "([B)Z")};
    if (!stream.method) return -1;
    jsize len = (*env)->GetArrayLength(env, input);
    char *text = calloc((size_t)len + 1, 1);
    if (!text) return VOXNEXUS_MT_ERROR_INFERENCE;
    (*env)->GetByteArrayRegion(env, input, 0, len, (jbyte *)text);
    const char *src = (*env)->ExceptionCheck(env) ? NULL : (*env)->GetStringUTFChars(env, from, NULL);
    const char *dst = src ? (*env)->GetStringUTFChars(env, to, NULL) : NULL;
    struct voxnexus_mt_result result = {0};
    int status = VOXNEXUS_MT_ERROR_INVALID_ARGUMENT;
    if (dst) {
        status = voxnexus_mt_translate_stream(CTX(handle), text, src, dst, emit, &stream, &result);
        if (status == VOXNEXUS_MT_OK && result.text) {
            emit(result.text, &stream);
            if (result.truncated) status = -2;
        }
        (*env)->ReleaseStringUTFChars(env, to, dst);
    }
    voxnexus_mt_result_free(&result);
    if (src) (*env)->ReleaseStringUTFChars(env, from, src);
    free(text);
    return status;
}

JNIEXPORT void JNICALL JNI(cancel)(JNIEnv *env, jclass cls, jlong handle) {
    (void)env; (void)cls;
    voxnexus_mt_cancel(CTX(handle));
}

JNIEXPORT void JNICALL JNI(close)(JNIEnv *env, jclass cls, jlong handle) {
    (void)env; (void)cls;
    voxnexus_mt_free(CTX(handle));
}
