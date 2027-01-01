#include <jni.h>
#include "llama.h"
#include <memory>
#include <string>
#include <vector>
#include <chrono>
#include <mutex>

extern "C" JNIEXPORT jbyteArray JNICALL Java_dev_vox_Editor_generate(
        JNIEnv *env, jobject, jstring path, jbyteArray input, jobject signal) {
    try {
        static std::once_flag init;
        std::call_once(init, [] {
            llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
            llama_backend_init();
        });
        auto cancelled = env->GetMethodID(env->GetObjectClass(signal), "get", "()Z");
        if (!cancelled) return nullptr;
        auto limit = std::chrono::steady_clock::now() + std::chrono::seconds(90);
        auto abort = [&] {
            return std::chrono::steady_clock::now() > limit || env->CallBooleanMethod(signal, cancelled);
        };
        auto params = llama_model_default_params();
        params.n_gpu_layers = 0;
        auto filename = env->GetStringUTFChars(path, nullptr);
        if (!filename) return nullptr;
        auto raw = llama_model_load_from_file(filename, params);
        env->ReleaseStringUTFChars(path, filename);
        std::unique_ptr<llama_model, decltype(&llama_model_free)> model(raw, llama_model_free);
        if (!model || abort()) return nullptr;
        auto vocab = llama_model_get_vocab(raw);
        std::string prompt(env->GetArrayLength(input), 0);
        env->GetByteArrayRegion(input, 0, prompt.size(), reinterpret_cast<jbyte *>(prompt.data()));
        std::vector<llama_token> ids(640);
        int n = llama_tokenize(vocab, prompt.data(), prompt.size(), ids.data(), ids.size(), false, true);
        if (n <= 0 || n > int(ids.size())) return nullptr;
        auto cp = llama_context_default_params();
        cp.n_ctx = 1024;
        cp.n_batch = 128;
        cp.n_threads = cp.n_threads_batch = 3;
        std::unique_ptr<llama_context, decltype(&llama_free)> ctx(llama_init_from_model(raw,cp), llama_free);
        if (!ctx) return nullptr;
        for (int i = 0; i < n; i += 128) {
            if (abort() || llama_decode(ctx.get(), llama_batch_get_one(ids.data()+i, std::min(n-i,128)))) return nullptr;
        }
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(llama_sampler_init_greedy(), llama_sampler_free);
        if (!sampler) return nullptr;
        std::string answer;
        for (int i = 0; i < 384 && !abort(); ++i) {
            auto token = llama_sampler_sample(sampler.get(), ctx.get(), -1);
            if (llama_vocab_is_eog(vocab, token)) {
                auto bytes = env->NewByteArray(answer.size());
                if (bytes) env->SetByteArrayRegion(bytes,0,answer.size(),reinterpret_cast<const jbyte *>(answer.data()));
                return bytes;
            }
            char buf[512];
            auto len = llama_token_to_piece(vocab, token, buf, sizeof(buf), 0, false);
            if (len <= 0) return nullptr;
            answer.append(buf,len);
            if (llama_decode(ctx.get(),llama_batch_get_one(&token,1))) return nullptr;
        }
    } catch (...) {}
    return nullptr;
}
