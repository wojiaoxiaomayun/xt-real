#include <jni.h>
#include <memory>
#include <sstream>
#include <stdexcept>
#include "fasttext/fasttext.h"

namespace {
class Detector final : public fasttext::FastText {
public:
    explicit Detector(const std::string& bytes) {
        std::istringstream in(bytes, std::ios::in | std::ios::binary);
        if (!checkModel(in)) throw std::invalid_argument("invalid language model");
        loadModel(in);
    }
};

// Accessed only on the serial translation worker. No input strings are cached.
std::unique_ptr<Detector> detector;

std::string bytes(JNIEnv* env, jbyteArray input) {
    jsize n = env->GetArrayLength(input);
    std::string data(n, '\0');
    env->GetByteArrayRegion(input, 0, n, reinterpret_cast<jbyte*>(&data[0]));
    return data;
}
}

extern "C" JNIEXPORT void JNICALL Java_dev_xt_real_FastText_init(
        JNIEnv* env, jclass, jbyteArray data) {
    try {
        if (!detector) detector = std::make_unique<Detector>(bytes(env, data));
    } catch (...) {
        if (!env->ExceptionCheck())
            env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), "language model unavailable");
    }
}

// Labels are ASCII. The accompanying scores come back in the same rank order.
extern "C" JNIEXPORT jobjectArray JNICALL Java_dev_xt_real_FastText_rank(
        JNIEnv* env, jclass, jbyteArray input, jfloatArray scores) {
    try {
        if (!detector) return nullptr;
        std::istringstream line(bytes(env, input));
        std::vector<std::pair<fasttext::real, std::string>> predictions;
        detector->predictLine(line, predictions, env->GetArrayLength(scores), 0.0f);
        auto labels = env->NewObjectArray(predictions.size(), env->FindClass("java/lang/String"), nullptr);
        if (!labels) return nullptr;
        for (jsize i = 0; i < static_cast<jsize>(predictions.size()); i++) {
            const auto& item = predictions[i];
            jstring code = env->NewStringUTF(item.second.substr(9).c_str()); // strip "__label__"
            if (!code) return nullptr;
            env->SetObjectArrayElement(labels, i, code);
            env->DeleteLocalRef(code);
            env->SetFloatArrayRegion(scores, i, 1, &item.first);
            if (env->ExceptionCheck()) return nullptr;
        }
        return labels;
    } catch (...) {
        return nullptr;
    }
}
