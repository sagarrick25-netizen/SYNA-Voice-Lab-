// JNI bridge for com.syna.voicelab.engine.DhVaaniNativeBridge.
// No C++ exception is allowed to cross the JNI boundary; every entry point
// catches, records a readable error, and returns a safe sentinel.
#include <jni.h>

#include <android/log.h>
#include <algorithm>
#include <cstring>
#include <exception>
#include <memory>
#include <new>
#include <string>
#include <vector>

#include "dhvaani.h"

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "DhVaani", __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "DhVaani", __VA_ARGS__)

namespace {

struct Handle {
    dhvaani::Engine engine;
    std::string lastError;
};

inline Handle* toHandle(jlong p) { return reinterpret_cast<Handle*>(p); }

std::string jstr(JNIEnv* env, jstring s) {
    if (s == nullptr) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (c == nullptr) {
        if (env->ExceptionCheck()) env->ExceptionClear();
        return {};
    }
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

// Calls back into Kotlin: boolean onProgress(String stage, int cur, int total)
struct ProgressBridge {
    JNIEnv* env = nullptr;
    jobject cb = nullptr;
    jmethodID method = nullptr;

    bool valid() const { return env && cb && method; }

    bool call(const char* stage, int cur, int total) {
        if (!valid()) return true;
        jstring js = env->NewStringUTF(stage ? stage : "");
        if (js == nullptr) {
            if (env->ExceptionCheck()) env->ExceptionClear();
            return false;
        }
        jboolean keep = env->CallBooleanMethod(cb, method, js, jint(cur), jint(total));
        env->DeleteLocalRef(js);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return false;
        }
        return keep == JNI_TRUE;
    }
};

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeCreate(
        JNIEnv* env, jobject, jstring modelDir, jint numThread, jint precision,
        jboolean useGpu, jboolean lowMemory) {
    try {
        auto h = std::make_unique<Handle>();
        dhvaani::Config cfg;
        cfg.numThread = std::max(1, std::min(4, int(numThread)));
        cfg.precision = (precision >= 0 && precision <= 2) ? int(precision) : 2;
        cfg.useGpu = (useGpu == JNI_TRUE);
        cfg.lowMemory = (lowMemory == JNI_TRUE);

        std::string err;
        const std::string dir = jstr(env, modelDir);
        if (!h->engine.init(dir, cfg, &err)) {
            LOGE("init failed: %s", err.c_str());
            h->lastError = err.empty() ? "native DhVaani init failed" : err;
            // Hand the failed handle back so Kotlin can read lastError() and
            // destroy it; no native modules stay reachable after close().
            return reinterpret_cast<jlong>(h.release());
        }
        LOGI("engine ready (%s), models in %s", dhvaani::Engine::version().c_str(), dir.c_str());
        return reinterpret_cast<jlong>(h.release());
    } catch (const std::bad_alloc&) {
        LOGE("nativeCreate out of memory");
        return 0;
    } catch (const std::exception& e) {
        LOGE("nativeCreate failed: %s", e.what());
        return 0;
    } catch (...) {
        LOGE("nativeCreate failed with unknown exception");
        return 0;
    }
}

JNIEXPORT void JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeDestroy(JNIEnv*, jobject, jlong p) {
    try {
        delete toHandle(p);
    } catch (...) {
        // Destructors must not throw; never let an exception cross JNI.
    }
}

JNIEXPORT jboolean JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeIsReady(JNIEnv*, jobject, jlong p) {
    auto* h = toHandle(p);
    return (h && h->engine.isReady()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeLastError(JNIEnv* env, jobject, jlong p) {
    auto* h = toHandle(p);
    const char* message = h ? h->lastError.c_str() : "null handle";
    return env->NewStringUTF(message);
}

JNIEXPORT jboolean JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeSetPrompt(
        JNIEnv* env, jobject, jlong p, jfloatArray pcm, jint sampleRate, jstring text) {
    try {
        auto* h = toHandle(p);
        if (!h || !h->engine.isReady()) {
            if (h) h->lastError = "engine not loaded";
            return JNI_FALSE;
        }
        if (pcm == nullptr) {
            h->lastError = "reference audio array is missing";
            return JNI_FALSE;
        }
        const jsize n = env->GetArrayLength(pcm);
        if (n <= 0 || n > 24000 * 30) {
            h->lastError = "reference audio length is out of range";
            return JNI_FALSE;
        }
        std::vector<float> buf(static_cast<size_t>(n), 0.0f);
        env->GetFloatArrayRegion(pcm, 0, n, buf.data());
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            h->lastError = "failed to read reference audio array";
            return JNI_FALSE;
        }
        std::string err;
        if (!h->engine.setPrompt(buf, sampleRate, jstr(env, text), &err)) {
            h->lastError = err.empty() ? "reference prompt rejected" : err;
            LOGE("setPrompt failed: %s", h->lastError.c_str());
            return JNI_FALSE;
        }
        return JNI_TRUE;
    } catch (const std::bad_alloc&) {
        auto* h = toHandle(p);
        if (h) h->lastError = "out of memory while preparing reference audio";
        return JNI_FALSE;
    } catch (const std::exception& e) {
        auto* h = toHandle(p);
        if (h) h->lastError = std::string("setPrompt failed: ") + e.what();
        return JNI_FALSE;
    } catch (...) {
        auto* h = toHandle(p);
        if (h) h->lastError = "setPrompt failed with unknown error";
        return JNI_FALSE;
    }
}

JNIEXPORT void JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeConfigure(
        JNIEnv*, jobject, jlong p, jint numStep, jfloat guidance, jfloat speed, jint seed) {
    auto* h = toHandle(p);
    if (!h) return;
    try {
        dhvaani::Config c = h->engine.config();
        if (numStep >= 1 && numStep <= 50) c.numStep = numStep;
        if (guidance > 0.0f && guidance <= 10.0f) c.guidanceScale = guidance;
        if (speed > 0.1f && speed <= 4.0f) c.speed = speed;
        c.seed = seed;
        h->engine.setConfig(c);
    } catch (...) {
        h->lastError = "configure failed";
    }
}

JNIEXPORT jboolean JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeWarmup(JNIEnv*, jobject, jlong p) {
    auto* h = toHandle(p);
    if (!h) return JNI_FALSE;
    try {
        h->engine.warmup();
        return JNI_TRUE;
    } catch (...) {
        h->lastError = "warmup failed";
        return JNI_FALSE;
    }
}

JNIEXPORT jfloatArray JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeSynthesize(
        JNIEnv* env, jobject, jlong p, jstring text, jobject progressCb) {
    try {
        auto* h = toHandle(p);
        if (!h || !h->engine.isReady()) return nullptr;

        ProgressBridge pb;
        if (progressCb != nullptr) {
            jclass cls = env->GetObjectClass(progressCb);
            if (cls != nullptr) {
                pb.env = env;
                pb.cb = progressCb;
                pb.method = env->GetMethodID(cls, "onProgress", "(Ljava/lang/String;II)Z");
                env->DeleteLocalRef(cls);
                if (env->ExceptionCheck()) {
                    env->ExceptionClear();
                    pb.method = nullptr;
                }
            }
        }

        dhvaani::ProgressFn fn = nullptr;
        if (pb.valid()) {
            fn = [&pb](const char* s, int c, int t) { return pb.call(s, c, t); };
        }

        auto r = h->engine.synthesize(jstr(env, text), fn);
        if (!r.ok) {
            h->lastError = r.error.empty() ? "native synthesis failed" : r.error;
            LOGE("synthesize failed: %s", h->lastError.c_str());
            return nullptr;
        }
        if (r.samples.empty()) {
            h->lastError = "native synthesis returned empty audio";
            return nullptr;
        }
        LOGI("synthesized %.2fs audio, RTF=%.2f", r.samples.size() / float(r.sampleRate), r.rtf);
        h->lastError.clear();

        jfloatArray out = env->NewFloatArray(jsize(r.samples.size()));
        if (out == nullptr) {
            if (env->ExceptionCheck()) env->ExceptionClear();
            h->lastError = "out of memory allocating native audio result";
            return nullptr;
        }
        env->SetFloatArrayRegion(out, 0, jsize(r.samples.size()), r.samples.data());
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            h->lastError = "failed to copy native audio result";
            return nullptr;
        }
        return out;
    } catch (const std::bad_alloc&) {
        auto* h = toHandle(p);
        if (h) h->lastError = "out of memory (bad_alloc)";
        return nullptr;
    } catch (const std::exception& e) {
        auto* h = toHandle(p);
        if (h) h->lastError = std::string("native synthesis exception: ") + e.what();
        return nullptr;
    } catch (...) {
        auto* h = toHandle(p);
        if (h) h->lastError = "native synthesis failed with unknown exception";
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL
Java_com_syna_voicelab_engine_DhVaaniNativeBridge_nativeVersion(JNIEnv* env, jclass) {
    return env->NewStringUTF(dhvaani::Engine::version().c_str());
}

}  // extern "C"
