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
extern "C" JNIEXPORT jbyteArray JNICALL Java_com_quran_chroma_LocalSpeech_recognize(JNIEnv *env, jobject, jlong handle, jfloatArray pcm, jint count) {
    auto *session = reinterpret_cast<Session*>(handle);
    if (count <= 0 || count > env->GetArrayLength(pcm)) return nullptr;
    std::vector<float> audio(count);
    env->GetFloatArrayRegion(pcm, 0, count, audio.data());
    auto p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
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
        lines += std::to_string(10*whisper_full_get_segment_t0(session->ctx,i)) + "\t" +
            std::to_string(10*whisper_full_get_segment_t1(session->ctx,i)) + "\t" + text + "\n";
    }
    auto result=env->NewByteArray(lines.size());
    if(result) env->SetByteArrayRegion(result,0,lines.size(),reinterpret_cast<const jbyte*>(lines.data()));
    return result;
}
