#include <jni.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <string>

namespace {
constexpr size_t kBloomBits = 65536; // 8 KB lock-free bitset
std::array<std::atomic<uint64_t>, kBloomBits / 64> gSeenBloomFilter{};

uint32_t hashSeeded(const char* data, size_t len, uint32_t seed) {
    uint32_t h = seed ^ static_cast<uint32_t>(len);
    for (size_t i = 0; i < len; ++i) {
        h ^= static_cast<uint8_t>(data[i]);
        h *= 0x5bd1e995U;
        h ^= h >> 15;
    }
    return h;
}
} // namespace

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

JNIEXPORT jdouble JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_computeAdvancedFeedScore(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jlong likes,
        jlong comments,
        jlong shares,
        jdouble watchCompletionRatio,
        jboolean isVerified,
        jlong ageSeconds) {
    const double clampedWatch = std::clamp(watchCompletionRatio, 0.0, 1.0);
    const double baseEngagement = static_cast<double>(likes)
                                + (static_cast<double>(comments) * 2.8)
                                + (static_cast<double>(shares) * 3.5);
    const double watchMultiplier = 1.0 + (clampedWatch * 0.65);
    const double verifiedBoost = (isVerified == JNI_TRUE) ? 1.15 : 1.0;
    const double hours = std::max(0.5, static_cast<double>(ageSeconds) / 3600.0);
    return (baseEngagement * watchMultiplier * verifiedBoost) / std::pow(hours + 2.0, 1.45);
}

JNIEXPORT jfloat JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_clampMediaAspectRatio(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jint widthPx,
        jint heightPx) {
    if (widthPx <= 0 || heightPx <= 0) {
        return 0.8f; // Default 4:5 Instagram portrait ratio
    }
    const float rawRatio = static_cast<float>(widthPx) / static_cast<float>(heightPx);
    return std::clamp(rawRatio, 0.8f, 1.91f);
}

JNIEXPORT jint JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_computeOptimalDecodeHeight(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jint targetWidthPx,
        jfloat clampedAspectRatio) {
    if (targetWidthPx <= 0 || clampedAspectRatio <= 0.01f) {
        return 1350;
    }
    return static_cast<jint>(std::round(static_cast<float>(targetWidthPx) / clampedAspectRatio));
}

JNIEXPORT void JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_markPostSeen(
        JNIEnv* env,
        jclass /*clazz*/,
        jstring postId) {
    if (postId == nullptr) return;
    const char* chars = env->GetStringUTFChars(postId, nullptr);
    const jsize len = env->GetStringUTFLength(postId);
    if (chars != nullptr) {
        const uint32_t b1 = hashSeeded(chars, static_cast<size_t>(len), 0x9e3779b9U) % kBloomBits;
        const uint32_t b2 = hashSeeded(chars, static_cast<size_t>(len), 0x85ebca6bU) % kBloomBits;
        gSeenBloomFilter[b1 / 64].fetch_or(1ULL << (b1 % 64), std::memory_order_relaxed);
        gSeenBloomFilter[b2 / 64].fetch_or(1ULL << (b2 % 64), std::memory_order_relaxed);
        env->ReleaseStringUTFChars(postId, chars);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_hasSeenPost(
        JNIEnv* env,
        jclass /*clazz*/,
        jstring postId) {
    if (postId == nullptr) return JNI_FALSE;
    const char* chars = env->GetStringUTFChars(postId, nullptr);
    const jsize len = env->GetStringUTFLength(postId);
    bool seen = false;
    if (chars != nullptr) {
        const uint32_t b1 = hashSeeded(chars, static_cast<size_t>(len), 0x9e3779b9U) % kBloomBits;
        const uint32_t b2 = hashSeeded(chars, static_cast<size_t>(len), 0x85ebca6bU) % kBloomBits;
        const bool bit1 = (gSeenBloomFilter[b1 / 64].load(std::memory_order_relaxed) & (1ULL << (b1 % 64))) != 0;
        const bool bit2 = (gSeenBloomFilter[b2 / 64].load(std::memory_order_relaxed) & (1ULL << (b2 % 64))) != 0;
        seen = bit1 && bit2;
        env->ReleaseStringUTFChars(postId, chars);
    }
    return seen ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_resetSeenFilter(
        JNIEnv* /*env*/,
        jclass /*clazz*/) {
    for (auto& word : gSeenBloomFilter) {
        word.store(0ULL, std::memory_order_relaxed);
    }
}

JNIEXPORT jstring JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_getCppEngineVersion(
        JNIEnv* env,
        jclass /*clazz*/) {
    return env->NewStringUTF("eFal C++20 Media, Ranking & Bloom Engine 2.0");
}

}
