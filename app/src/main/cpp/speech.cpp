#include <jni.h>
#include "whisper.h"
#include <algorithm>
#include <atomic>
#include <string>
#include <thread>
#include <vector>

struct Session {
    whisper_context *ctx;
    std::atomic<bool> stopped{false};
};

extern "C" JNIEXPORT jlong JNICALL Java_com_quran_chroma_LocalSpeech_open(JNIEnv *env, jobject, jstring path) {
    const char *name = env->GetStringUTFChars(path, nullptr);
    auto params = whisper_context_default_params();
    params.use_gpu = false;
    auto *ctx = whisper_init_from_file_with_params(name, params);
    env->ReleaseStringUTFChars(path, name);
    return ctx ? reinterpret_cast<jlong>(new Session{ctx}) : 0;
}
extern "C" JNIEXPORT void JNICALL Java_com_quran_chroma_LocalSpeech_stop(JNIEnv *, jobject, jlong handle) {
    reinterpret_cast<Session*>(handle)->stopped.store(true);
}
extern "C" JNIEXPORT void JNICALL Java_com_quran_chroma_LocalSpeech_close(JNIEnv *, jobject, jlong handle) {
    auto *session = reinterpret_cast<Session*>(handle);
    whisper_free(session->ctx);
    delete session;
}
extern "C" JNIEXPORT jbyteArray JNICALL Java_com_quran_chroma_LocalSpeech_recognize(JNIEnv *env, jobject, jlong handle, jfloatArray pcm, jint count, jboolean fitContext) {
    auto *session = reinterpret_cast<Session*>(handle);
    if (count <= 0 || count > env->GetArrayLength(pcm)) return nullptr;
    std::vector<float> audio(count);
    env->GetFloatArrayRegion(pcm, 0, count, audio.data());
    auto p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    if (fitContext) {
        // Each encoder position covers 20 ms of 16 kHz audio. Keep two
        // seconds of trailing context and round up to a whole second.
        const int seconds = (count + 15999) / 16000;
        p.audio_ctx = std::min(whisper_n_audio_ctx(session->ctx), 50 * std::max(8, seconds + 2));
    }
    p.language = "ar";
    p.translate = false;
    p.no_context = true;
    p.n_threads = std::min(4u, std::max(1u, std::thread::hardware_concurrency()));
    p.print_progress = p.print_realtime = p.print_timestamps = false;
    p.token_timestamps = true;
    p.split_on_word = true;
    p.max_len = 32;
    p.abort_callback = [](void *data) { return static_cast<Session*>(data)->stopped.load(); };
    p.abort_callback_user_data = session;
    if (whisper_full(session->ctx, p, audio.data(), count) != 0) return nullptr;
    std::string lines;
    for (int i=0; i<whisper_full_n_segments(session->ctx); ++i) {
        std::string text = whisper_full_get_segment_text(session->ctx,i);
        std::replace(text.begin(), text.end(), '\n',' ');
        // Token text may split a UTF-8 character. Count whitespace-delimited
        // words on the original bytes, without decoding token fragments.
        std::string times;
        bool inWord = false;
        int64_t first = -1, last = -1;
        auto finishWord = [&]() {
            if (inWord) times += std::to_string(first * 10) + ":" + std::to_string(last * 10) + ",";
            inWord = false;
        };
        for (int j = 0; j < whisper_full_n_tokens(session->ctx, i); ++j) {
            auto token = whisper_full_get_token_data(session->ctx, i, j);
            if (token.id >= whisper_token_eot(session->ctx)) continue;
            const char *piece = whisper_full_get_token_text(session->ctx, i, j);
            for (; *piece; ++piece) {
                if (static_cast<unsigned char>(*piece) <= 32) { finishWord(); continue; }
                if (!inWord) first = token.t0;
                last = token.t1;
                inWord = true;
            }
        }
        finishWord();
        std::replace(text.begin(), text.end(), '\t', ' ');
        lines += std::to_string(10*whisper_full_get_segment_t0(session->ctx,i)) + "\t" +
            std::to_string(10*whisper_full_get_segment_t1(session->ctx,i)) + "\t" + times + "\t" + text + "\n";
    }
    auto result=env->NewByteArray(lines.size());
    if(result) env->SetByteArrayRegion(result,0,lines.size(),reinterpret_cast<const jbyte*>(lines.data()));
    return result;
}
