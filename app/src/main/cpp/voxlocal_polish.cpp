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

#include "llama.h"

namespace {

constexpr int kContext = 512;
constexpr int kMaxPromptTokens = 480;
constexpr int kMaxNewTokens = 96;
constexpr int kMaxTranscriptChars = 4000;
constexpr int kCpuScan = 32;

const char *kSystemPrompt =
    "You edit dictated text. Return only the edited text. "
    "Remove fillers. Fix punctuation and capitalization. "
    "If the speaker corrects themselves, keep only the correction. "
    "Format a spoken list as a list. "
    "Do not add facts, answer, translate, or explain.";

struct PolishSlot {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    llama_sampler *sampler = nullptr;
    std::atomic<bool> abort{false};
};

struct FastCpus {
    cpu_set_t set{};
    int count = 0;
};

std::mutex g_life;
PolishSlot *g_published = nullptr;

void silence_log(ggml_log_level, const char *, void *) {}

void prepare_runtime() {
    static std::once_flag once;
    std::call_once(once, [] {
        llama_log_set(silence_log, nullptr);
        llama_backend_init();
    });
}

void throw_code(JNIEnv *env, const char *code) {
    if (env->ExceptionCheck()) return;
    jclass type = env->FindClass("java/lang/IllegalStateException");
    if (type != nullptr) env->ThrowNew(type, code);
}

jstring new_string(JNIEnv *env, const char *text) {
    if (text == nullptr) text = "";
    jstring out = env->NewStringUTF(text);
    if (out == nullptr && !env->ExceptionCheck()) throw_code(env, "Native");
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

int pin_fast_cores() {
    const FastCpus cpus = fast_cpus();
    if (cpus.count <= 0) return 0;
    if (sched_setaffinity(0, sizeof(cpus.set), &cpus.set) != 0) return 0;
    return cpus.count;
}

bool abort_cb(void *user) {
    return static_cast<PolishSlot *>(user)->abort.load(std::memory_order_relaxed);
}

void release_slot(PolishSlot *slot) {
    if (slot == nullptr) return;
    {
        std::lock_guard<std::mutex> lock(g_life);
        if (g_published == slot) g_published = nullptr;
    }
    if (slot->sampler != nullptr) {
        llama_sampler_free(slot->sampler);
        slot->sampler = nullptr;
    }
    if (slot->ctx != nullptr) {
        llama_free(slot->ctx);
        slot->ctx = nullptr;
    }
    if (slot->model != nullptr) {
        llama_model_free(slot->model);
        slot->model = nullptr;
    }
    delete slot;
}

std::string qwen_prompt(const std::string &transcript) {
    return std::string("<|im_start|>system\n") + kSystemPrompt + "<|im_end|>\n"
        + "<|im_start|>user\n" + transcript + "<|im_end|>\n"
        + "<|im_start|>assistant\n";
}

std::string format_prompt(llama_model *model, const std::string &transcript) {
    const char *tmpl = llama_model_chat_template(model, nullptr);
    if (tmpl == nullptr || tmpl[0] == '\0') return qwen_prompt(transcript);
    llama_chat_message messages[2] = {
        {"system", kSystemPrompt},
        {"user", transcript.c_str()},
    };
    const int32_t guess = static_cast<int32_t>(
        (std::char_traits<char>::length(kSystemPrompt) + transcript.size() + 128) * 2);
    std::string buf(static_cast<size_t>(guess > 0 ? guess : 256), '\0');
    int32_t wrote = llama_chat_apply_template(tmpl, messages, 2, true, buf.data(), static_cast<int32_t>(buf.size()));
    if (wrote > static_cast<int32_t>(buf.size())) {
        buf.assign(static_cast<size_t>(wrote), '\0');
        wrote = llama_chat_apply_template(tmpl, messages, 2, true, buf.data(), wrote);
    }
    if (wrote <= 0) return qwen_prompt(transcript);
    buf.resize(static_cast<size_t>(wrote));
    return buf;
}

std::string piece_of(const llama_vocab *vocab, llama_token token) {
    char small[256];
    int32_t n = llama_token_to_piece(vocab, token, small, static_cast<int32_t>(sizeof(small)), 0, false);
    if (n < 0) {
        const int32_t need = -n;
        std::string bigger(static_cast<size_t>(need), '\0');
        n = llama_token_to_piece(vocab, token, bigger.data(), need, 0, false);
        if (n < 0) return {};
        bigger.resize(static_cast<size_t>(n));
        return bigger;
    }
    if (n == 0) return {};
    return std::string(small, small + n);
}

int32_t decode_tokens(
    llama_context *ctx,
    llama_batch_ext *batch,
    const llama_token *tokens,
    int32_t count,
    llama_pos start
) {
    llama_batch_ext_clear(batch);
    for (int32_t i = 0; i < count; ++i) {
        const int32_t idx = llama_batch_ext_add_token(batch, 0, tokens[i]);
        if (idx < 0) return -1;
        const llama_pos pos = start + i;
        if (!llama_batch_ext_set_pos(batch, idx, &pos)) return -1;
        const bool logits = i == count - 1;
        if (!llama_batch_ext_set_output_logits(batch, idx, logits)) return -1;
    }
    return llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, batch);
}

bool accept_status(JNIEnv *env, int32_t status) {
    if (status == 0 || status > 2) return true;
    if (status == 2) {
        throw_code(env, "Cancelled");
        return false;
    }
    if (status > 0) return true;
    throw_code(env, "Native");
    return false;
}

bool is_stop(const llama_vocab *vocab, llama_token token) {
    const llama_token eot = llama_vocab_eot(vocab);
    return token == llama_vocab_eos(vocab) || (eot >= 0 && token == eot) || llama_vocab_is_eog(vocab, token);
}

std::string complete_slot(JNIEnv *env, PolishSlot *slot, const std::string &transcript) {
    const int threads = pin_fast_cores();
    if (threads > 0) llama_set_n_threads(slot->ctx, threads, threads);
    llama_memory_t memory = llama_get_memory(slot->ctx);
    if (memory == nullptr || slot->sampler == nullptr) {
        throw_code(env, "Native");
        return "";
    }
    llama_memory_clear(memory, true);
    llama_sampler_reset(slot->sampler);
    if (slot->abort.load(std::memory_order_relaxed)) {
        throw_code(env, "Cancelled");
        return "";
    }

    const std::string prompt = format_prompt(slot->model, transcript);
    const llama_vocab *vocab = llama_model_get_vocab(slot->model);
    if (prompt.empty() || vocab == nullptr) return "";

    std::vector<llama_token> tokens(static_cast<size_t>(kContext));
    const int32_t count = llama_tokenize(
        vocab,
        prompt.data(),
        static_cast<int32_t>(prompt.size()),
        tokens.data(),
        kContext,
        false,
        true);
    if (count <= 0 || count > kMaxPromptTokens) return "";

    llama_batch_ext *batch = llama_batch_ext_init(slot->ctx);
    if (batch == nullptr) {
        throw_code(env, "OutOfMemory");
        return "";
    }
    struct BatchGuard {
        llama_batch_ext *batch;
        ~BatchGuard() {
            if (batch != nullptr) llama_batch_ext_free(batch);
        }
    } guard{batch};

    if (!accept_status(env, decode_tokens(slot->ctx, batch, tokens.data(), count, 0))) return "";

    std::string generated;
    generated.reserve(256);
    llama_pos cursor = count;
    for (int i = 0; i < kMaxNewTokens; ++i) {
        if (slot->abort.load(std::memory_order_relaxed)) {
            throw_code(env, "Cancelled");
            return "";
        }
        const llama_token token = llama_sampler_sample(slot->sampler, slot->ctx, -1);
        if (is_stop(vocab, token)) break;
        generated += piece_of(vocab, token);
        if (i + 1 == kMaxNewTokens) break;
        if (!accept_status(env, decode_tokens(slot->ctx, batch, &token, 1, cursor))) return "";
        cursor += 1;
    }
    return generated;
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_app_voxlocal_engine_PolishNativeBridge_nativePolishVersion(JNIEnv *env, jobject) {
    try {
        prepare_runtime();
        return new_string(env, llama_version());
    } catch (const std::bad_alloc &) {
        throw_code(env, "OutOfMemory");
        return nullptr;
    } catch (...) {
        throw_code(env, "Native");
        return nullptr;
    }
}

extern "C" JNIEXPORT jlong JNICALL
Java_app_voxlocal_engine_PolishNativeBridge_nativePolishLoad(JNIEnv *env, jobject, jstring path) {
    PolishSlot *slot = nullptr;
    try {
        prepare_runtime();
        if (path == nullptr) return 0;
        const char *chars = env->GetStringUTFChars(path, nullptr);
        if (chars == nullptr) return 0;
        std::string owned_path(chars);
        env->ReleaseStringUTFChars(path, chars);

        slot = new PolishSlot();
        const int threads = pin_fast_cores();
        llama_model_params model_params = llama_model_default_params();
        model_params.n_gpu_layers = 0;
        slot->model = llama_model_load_from_file(owned_path.c_str(), model_params);
        if (slot->model == nullptr) {
            release_slot(slot);
            throw_code(env, "Native");
            return 0;
        }

        llama_context_params context_params = llama_context_default_params();
        context_params.n_ctx = kContext;
        context_params.n_batch = kContext;
        context_params.n_ubatch = kContext;
        if (threads > 0) {
            context_params.n_threads = threads;
            context_params.n_threads_batch = threads;
        }
        slot->ctx = llama_init_from_model(slot->model, context_params);
        if (slot->ctx == nullptr) {
            release_slot(slot);
            throw_code(env, "Native");
            return 0;
        }

        const llama_sampler_chain_params sampler_params = llama_sampler_chain_default_params();
        slot->sampler = llama_sampler_chain_init(sampler_params);
        if (slot->sampler == nullptr) {
            release_slot(slot);
            throw_code(env, "Native");
            return 0;
        }
        llama_sampler_chain_add(slot->sampler, llama_sampler_init_greedy());
        llama_set_abort_callback(slot->ctx, abort_cb, slot);
        {
            std::lock_guard<std::mutex> lock(g_life);
            g_published = slot;
        }
        const jlong handle = reinterpret_cast<jlong>(slot);
        slot = nullptr;
        return handle;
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

extern "C" JNIEXPORT jstring JNICALL
Java_app_voxlocal_engine_PolishNativeBridge_nativePolishComplete(
    JNIEnv *env,
    jobject,
    jlong handle,
    jstring text
) {
    try {
        if (handle == 0 || text == nullptr) return new_string(env, "");
        if (env->GetStringLength(text) > kMaxTranscriptChars) return new_string(env, "");
        auto *slot = reinterpret_cast<PolishSlot *>(handle);
        slot->abort.store(false, std::memory_order_relaxed);
        const char *chars = env->GetStringUTFChars(text, nullptr);
        if (chars == nullptr) return nullptr;
        std::string transcript(chars);
        env->ReleaseStringUTFChars(text, chars);
        const std::string out = complete_slot(env, slot, transcript);
        if (env->ExceptionCheck()) return nullptr;
        return new_string(env, out.c_str());
    } catch (const std::bad_alloc &) {
        throw_code(env, "OutOfMemory");
        return nullptr;
    } catch (...) {
        throw_code(env, "Native");
        return nullptr;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_app_voxlocal_engine_PolishNativeBridge_nativePolishUnload(JNIEnv *, jobject, jlong handle) {
    if (handle == 0) return;
    release_slot(reinterpret_cast<PolishSlot *>(handle));
}

extern "C" JNIEXPORT void JNICALL
Java_app_voxlocal_engine_PolishNativeBridge_nativePolishCancel(JNIEnv *, jobject, jlong handle) {
    if (handle == 0) return;
    auto *slot = reinterpret_cast<PolishSlot *>(handle);
    std::lock_guard<std::mutex> lock(g_life);
    if (g_published == slot) slot->abort.store(true, std::memory_order_relaxed);
}
