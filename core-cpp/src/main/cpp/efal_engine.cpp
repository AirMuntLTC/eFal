#include <jni.h>
#include <cmath>
#include <string>

extern "C" {

JNIEXPORT jdouble JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_computeFeedScore(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jlong likes,
        jlong comments,
        jlong ageSeconds) {
    const double engagement = static_cast<double>(likes) + (static_cast<double>(comments) * 2.5);
    const double hours = std::max(1.0, static_cast<double>(ageSeconds) / 3600.0);
    return engagement / std::pow(hours + 2.0, 1.5);
}

JNIEXPORT jstring JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_getCppEngineVersion(
        JNIEnv* env,
        jclass /*clazz*/) {
    return env->NewStringUTF("eFal C++20 NDK Engine 1.0");
}

}
