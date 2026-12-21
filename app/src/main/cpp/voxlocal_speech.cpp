#ifndef _GNU_SOURCE
#define _GNU_SOURCE
#endif

#include <jni.h>

#include <atomic>
#include <cstdint>
#include <fstream>
#include <mutex>
#include <new>
#include <sched.h>
#include <string>
#include <vector>

#include "transcribe.h"

namespace {

constexpr int kSampleRateHz = 16000;
constexpr int kCpuScan = 32;

struct AbortState {
    std::atomic<bool> flag{false};
};

// The loaded file and its compute session. The session stays until unload so a
// later clip does not rebuild it. The pointer returned to Kotlin is this slot.
struct ModelSlot {
    transcribe_model *model = nullptr;
    transcribe_session *session = nullptr;
    AbortState abort;
};

struct FastCpus {
    cpu_set_t set{};
    int count = 0;
};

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

long long cpu_max_khz(int cpu) {
    const std::string dir = "/sys/devices/system/cpu/cpu" + std::to_string(cpu) + "/cpufreq/";
    for (const char *name : {"cpuinfo_max_freq", "scaling_max_freq"}) {
        std::ifstream in(dir + name);
        long long khz = 0;
        if (in >> khz && khz > 0) return khz;
    }
    return 0;
}

// Cores within two thirds of the fastest reported core. On a big.LITTLE phone
// that is the fast cluster. A uniform CPU set includes every core.
FastCpus fast_cpus() {
    FastCpus out;
    CPU_ZERO(&out.set);
    long long freq[kCpuScan] = {};
    long long max_freq = 0;
    for (int cpu = 0; cpu < kCpuScan; ++cpu) {
        freq[cpu] = cpu_max_khz(cpu);
        if (freq[cpu] > max_freq) max_freq = freq[cpu];
    }
    if (max_freq <= 0) return out;
    const long long floor = max_freq - max_freq / 3;
    for (int cpu = 0; cpu < kCpuScan; ++cpu) {
        if (freq[cpu] < floor) continue;
        CPU_SET(cpu, &out.set);
        ++out.count;
    }
    return out;
}

// Pins this thread to the fast cluster and returns how many threads to ask for.
// Zero keeps the library default. A failed pin also keeps that default, so the
// thread count is never larger than a mask the kernel rejected.
int pin_fast_cores() {
    const FastCpus cpus = fast_cpus();
    if (cpus.count <= 0) return 0;
    if (sched_setaffinity(0, sizeof(cpus.set), &cpus.set) != 0) return 0;
    return cpus.count;
}

void release_slot(ModelSlot *slot) {
    if (slot == nullptr) return;
    if (slot->session != nullptr) {
        transcribe_session_free(slot->session);
        slot->session = nullptr;
    }
    if (slot->model != nullptr) {
        transcribe_model_free(slot->model);
        slot->model = nullptr;
    }
    delete slot;
}

bool open_session(ModelSlot *slot) {
    if (slot->session != nullptr) return true;
    const int threads = pin_fast_cores();
    transcribe_session_params params;
    transcribe_session_params_init(&params);
    if (threads > 0) params.n_threads = threads;
    transcribe_session *session = nullptr;
    const transcribe_status status = transcribe_session_init(slot->model, &params, &session);
    if (status != TRANSCRIBE_OK || session == nullptr) {
        if (session != nullptr) transcribe_session_free(session);
        return false;
    }
    transcribe_set_abort_callback(session, abort_cb, &slot->abort);
    slot->session = session;
    return true;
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
    ModelSlot *slot = nullptr;
    try {
        if (!backends_ready() || path == nullptr) return 0;
        const char *chars = env->GetStringUTFChars(path, nullptr);
        if (chars == nullptr) return 0;
        bool release_chars = true;
        try {
            slot = new ModelSlot();
            transcribe_model_load_params params;
            transcribe_model_load_params_init(&params);
            params.backend = TRANSCRIBE_BACKEND_CPU;
            const transcribe_status status = transcribe_model_load_file(chars, &params, &slot->model);
            env->ReleaseStringUTFChars(path, chars);
            release_chars = false;
            if (status != TRANSCRIBE_OK || slot->model == nullptr || !open_session(slot)) {
                release_slot(slot);
                slot = nullptr;
                return 0;
            }
            const jlong owned = reinterpret_cast<jlong>(slot);
            slot = nullptr;
            return owned;
        } catch (...) {
            if (release_chars) env->ReleaseStringUTFChars(path, chars);
            throw;
        }
    } catch (const std::bad_alloc &) {
        release_slot(slot);
        throw_code(env, "OutOfMemory");
        return 0;
    } catch (...) {
        release_slot(slot);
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
    // trim is accepted and ignored. The pinned Whisper build has no VAD on this path.
    (void) trim;
    ModelSlot *slot = reinterpret_cast<ModelSlot *>(handle);
    try {
        if (slot == nullptr || slot->model == nullptr || pcm == nullptr) {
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

        pin_fast_cores();
        if (slot->session == nullptr && !open_session(slot)) {
            throw_code(env, "Native");
            return nullptr;
        }
        // A cancel from the previous clip must not abort this one.
        slot->abort.flag.store(false, std::memory_order_relaxed);

        // Dictation keeps the transcript only. Segment timestamps add decoder
        // tokens the screen never shows. Language stays unset so the multilingual
        // file can still detect it.
        transcribe_run_params run_params;
        transcribe_run_params_init(&run_params);
        run_params.timestamps = TRANSCRIBE_TIMESTAMPS_NONE;
        transcribe_status status = transcribe_run(
            slot->session,
            floats.data(),
            static_cast<int>(count),
            &run_params);
        if (status == TRANSCRIBE_ERR_BACKEND) {
            transcribe_session_free(slot->session);
            slot->session = nullptr;
            open_session(slot);
        }
        if (status != TRANSCRIBE_OK) {
            throw_code(env, code_for(status));
            return nullptr;
        }
        const char *full = transcribe_full_text(slot->session);
        const std::string text = full != nullptr ? full : "";
        const char *detected = transcribe_detected_language(slot->session);
        const std::string language = detected != nullptr ? detected : "";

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
        release_slot(reinterpret_cast<ModelSlot *>(handle));
    } catch (...) {
        throw_code(env, "Native");
    }
}

extern "C" JNIEXPORT void JNICALL
Java_app_voxlocal_engine_NativeBridge_nativeCancel(JNIEnv *, jobject, jlong handle) {
    if (handle == 0) return;
    auto *slot = reinterpret_cast<ModelSlot *>(handle);
    slot->abort.flag.store(true, std::memory_order_relaxed);
}
