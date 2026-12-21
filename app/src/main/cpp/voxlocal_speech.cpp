#include <jni.h>

#include <atomic>
#include <cstdint>
#include <mutex>
#include <new>
#include <string>
#include <vector>

#include "transcribe.h"

namespace {

constexpr int kSampleRateHz = 16000;

struct AbortState {
    std::atomic<bool> flag{false};
};

std::mutex g_abort_mu;
AbortState *g_abort = nullptr;

void silence_log(transcribe_log_level, const char *, void *) {}

void silence_once() {
    static std::once_flag once;
    std::call_once(once, [] { transcribe_log_set(silence_log, nullptr); });
}

bool backends_ready() {
    silence_once();
    static std::once_flag once;
    static std::atomic<bool> ready{false};
    std::call_once(once, [] {
        ready.store(transcribe_init_backends_default() == TRANSCRIBE_OK, std::memory_order_release);
    });
    return ready.load(std::memory_order_acquire);
}

void throw_code(JNIEnv *env, const char *code) {
    if (env->ExceptionCheck()) return;
    jclass type = env->FindClass("java/lang/IllegalStateException");
    if (type != nullptr) env->ThrowNew(type, code);
}

const char *code_for(transcribe_status status) {
    switch (status) {
        case TRANSCRIBE_ERR_OOM:
            return "OutOfMemory";
        case TRANSCRIBE_ERR_ABORTED:
            return "Cancelled";
        case TRANSCRIBE_ERR_INVALID_ARG:
        case TRANSCRIBE_ERR_SAMPLE_RATE:
        case TRANSCRIBE_ERR_INPUT_TOO_SHORT:
            return "InvalidAudio";
        default:
            return "Native";
    }
}

bool abort_cb(void *user) {
    return static_cast<AbortState *>(user)->flag.load(std::memory_order_relaxed);
}

jstring new_string(JNIEnv *env, const char *text) {
    if (text == nullptr) text = "";
    jstring out = env->NewStringUTF(text);
    if (out == nullptr) throw_code(env, "Native");
    return out;
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_app_voxlocal_engine_NativeBridge_nativeVersion(JNIEnv *env, jobject) {
    try {
        silence_once();
        return new_string(env, transcribe_version());
    } catch (const std::bad_alloc &) {
        throw_code(env, "OutOfMemory");
        return nullptr;
    } catch (...) {
        throw_code(env, "Native");
        return nullptr;
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_app_voxlocal_engine_NativeBridge_nativeLoad(JNIEnv *env, jobject, jstring path) {
    try {
        if (!backends_ready() || path == nullptr) return 0;
        const char *chars = env->GetStringUTFChars(path, nullptr);
        if (chars == nullptr) return 0;
        transcribe_model_load_params params;
        transcribe_model_load_params_init(&params);
        params.backend = TRANSCRIBE_BACKEND_CPU;
        transcribe_model *model = nullptr;
        const transcribe_status status = transcribe_model_load_file(chars, &params, &model);
        env->ReleaseStringUTFChars(path, chars);
        if (status != TRANSCRIBE_OK || model == nullptr) {
            if (model != nullptr) transcribe_model_free(model);
            return 0;
        }
        return reinterpret_cast<jlong>(model);
    } catch (const std::bad_alloc &) {
        throw_code(env, "OutOfMemory");
        return 0;
    } catch (...) {
        throw_code(env, "Native");
        return 0;
    }
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_app_voxlocal_engine_NativeBridge_nativeTranscribe(
    JNIEnv *env,
    jobject,
    jlong handle,
    jshortArray pcm,
    jint sample_rate,
    jboolean trim) {
    // trim is accepted and ignored. Voice-activity detection is a later commit.
    (void) trim;
    try {
        if (handle == 0 || pcm == nullptr) {
            throw_code(env, "Native");
            return nullptr;
        }
        if (sample_rate != kSampleRateHz) {
            throw_code(env, "InvalidAudio");
            return nullptr;
        }
        const jsize count = env->GetArrayLength(pcm);
        if (count <= 0) {
            throw_code(env, "InvalidAudio");
            return nullptr;
        }
        jshort *samples = env->GetShortArrayElements(pcm, nullptr);
        if (samples == nullptr) {
            throw_code(env, "OutOfMemory");
            return nullptr;
        }
        std::vector<float> floats;
        try {
            floats.resize(static_cast<size_t>(count));
            for (jsize i = 0; i < count; ++i) {
                floats[static_cast<size_t>(i)] = static_cast<float>(samples[i]) / 32768.0f;
            }
        } catch (...) {
            env->ReleaseShortArrayElements(pcm, samples, JNI_ABORT);
            throw;
        }
        env->ReleaseShortArrayElements(pcm, samples, JNI_ABORT);

        auto *model = reinterpret_cast<transcribe_model *>(handle);
        transcribe_session_params session_params;
        transcribe_session_params_init(&session_params);
        transcribe_session *session = nullptr;
        transcribe_status status = transcribe_session_init(model, &session_params, &session);
        if (status != TRANSCRIBE_OK || session == nullptr) {
            if (session != nullptr) transcribe_session_free(session);
            throw_code(env, code_for(status));
            return nullptr;
        }

        auto *state = new AbortState();
        AbortState *previous = nullptr;
        {
            std::lock_guard<std::mutex> lock(g_abort_mu);
            previous = g_abort;
            g_abort = state;
        }
        delete previous;
        transcribe_set_abort_callback(session, abort_cb, state);
        status = transcribe_run(session, floats.data(), static_cast<int>(count), nullptr);

        if (status != TRANSCRIBE_OK) {
            transcribe_session_free(session);
            throw_code(env, code_for(status));
            return nullptr;
        }
        const std::string text = transcribe_full_text(session) != nullptr ? transcribe_full_text(session) : "";
        const char *detected = transcribe_detected_language(session);
        const std::string language = detected != nullptr ? detected : "";
        transcribe_session_free(session);

        jclass string_class = env->FindClass("java/lang/String");
        if (string_class == nullptr) return nullptr;
        jobjectArray out = env->NewObjectArray(2, string_class, nullptr);
        if (out == nullptr) return nullptr;
        jstring text_string = new_string(env, text.c_str());
        jstring language_string = new_string(env, language.c_str());
        if (text_string == nullptr || language_string == nullptr) return nullptr;
        env->SetObjectArrayElement(out, 0, text_string);
        env->SetObjectArrayElement(out, 1, language_string);
        return out;
    } catch (const std::bad_alloc &) {
        throw_code(env, "OutOfMemory");
        return nullptr;
    } catch (...) {
        throw_code(env, "Native");
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_app_voxlocal_engine_NativeBridge_nativeUnload(JNIEnv *env, jobject, jlong handle) {
    try {
        if (handle == 0) return;
        transcribe_model_free(reinterpret_cast<transcribe_model *>(handle));
    } catch (...) {
        throw_code(env, "Native");
    }
}

extern "C" JNIEXPORT void JNICALL
Java_app_voxlocal_engine_NativeBridge_nativeCancel(JNIEnv *, jobject, jlong) {
    std::lock_guard<std::mutex> lock(g_abort_mu);
    if (g_abort != nullptr) g_abort->flag.store(true, std::memory_order_relaxed);
}
