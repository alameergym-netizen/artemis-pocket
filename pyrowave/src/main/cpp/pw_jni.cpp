// SPDX-License-Identifier: GPL-3.0-or-later
// Pocket Nexus: the Java side of the PyroWave decoder (com.limelight.pyrowave.PyroWave).
#include <jni.h>
#include <android/native_window_jni.h>

#include <string>
#include <vector>

#include "pw_session.hpp"

namespace {

std::string g_probeError;

struct Handle {
    PwSession::Session* session = nullptr;
    std::vector<uint8_t> frame;
};

}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_limelight_pyrowave_PyroWave_nativeProbe(JNIEnv*, jclass)
{
    std::string why;
    bool ok = PwSession::probe(&why);
    g_probeError = ok ? std::string() : why;
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_limelight_pyrowave_PyroWave_nativeProbeError(JNIEnv* env, jclass)
{
    return env->NewStringUTF(g_probeError.c_str());
}

JNIEXPORT jlong JNICALL
Java_com_limelight_pyrowave_PyroWave_nativeCreate(JNIEnv* env, jclass, jobject surface, jint width, jint height,
                                                 jint colorSpace, jboolean fullRange)
{
    ANativeWindow* window = surface ? ANativeWindow_fromSurface(env, surface) : nullptr;
    PwSession::Config config;
    config.width = width;
    config.height = height;
    config.colorSpace = colorSpace;
    config.fullRange = fullRange == JNI_TRUE;
    std::string why;
    PwSession::Session* s = PwSession::create(window, config, &why);
    if (window) {
        // The session took its own reference
        ANativeWindow_release(window);
    }
    if (!s) {
        g_probeError = why;
        return 0;
    }
    auto* h = new Handle();
    h->session = s;
    return reinterpret_cast<jlong>(h);
}

JNIEXPORT jint JNICALL
Java_com_limelight_pyrowave_PyroWave_nativeDecode(JNIEnv* env, jclass, jlong handle, jbyteArray data, jint length)
{
    auto* h = reinterpret_cast<Handle*>(handle);
    if (!h || !data || length <= 0) {
        return PwSession::DROPPED;
    }
    if (h->frame.size() < size_t(length)) {
        h->frame.resize(size_t(length));
    }
    env->GetByteArrayRegion(data, 0, length, reinterpret_cast<jbyte*>(h->frame.data()));
    return PwSession::decode(h->session, h->frame.data(), size_t(length));
}

JNIEXPORT jstring JNICALL
Java_com_limelight_pyrowave_PyroWave_nativeLastError(JNIEnv* env, jclass, jlong handle)
{
    auto* h = reinterpret_cast<Handle*>(handle);
    return env->NewStringUTF(h ? PwSession::lastError(h->session).c_str() : g_probeError.c_str());
}

JNIEXPORT void JNICALL
Java_com_limelight_pyrowave_PyroWave_nativeDestroy(JNIEnv*, jclass, jlong handle)
{
    auto* h = reinterpret_cast<Handle*>(handle);
    if (h) {
        PwSession::destroy(h->session);
        delete h;
    }
}

}
