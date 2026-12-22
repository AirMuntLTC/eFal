#include "feed_buffer.h"
#include "media_pipeline.h"
#include <jni.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <mutex>

namespace {
constexpr size_t kBloomBits = 65536; // 8 KB lock-free bitset
constexpr size_t kLruCapacity = 2048;

std::array<std::atomic<uint64_t>, kBloomBits / 64> gSeenBloomFilter{};
std::array<std::atomic<uint64_t>, kBloomBits / 64> gLikedCommentBloom{};
std::array<uint64_t, kLruCapacity> gLruRing{};
size_t gLruCursor = 0;
size_t gLruCount = 0;
std::mutex gLruMutex;

uint64_t fnv1a64(const char* data, size_t len, uint64_t seed = 0xcbf29ce484222325ULL) noexcept {
    uint64_t hash = seed;
    for (size_t i = 0; i < len; ++i) {
        hash ^= static_cast<uint8_t>(data[i]);
        hash *= 0x100000001b3ULL;
    }
    return hash;
}
} // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* /*vm*/, void* /*reserved*/) {
    return JNI_VERSION_1_6;
}

JNIEXPORT jboolean JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_isNeonEnabled(
        JNIEnv* /*env*/,
        jclass /*clazz*/) {
    return efal::media::hasNeonSupport() ? JNI_TRUE : JNI_FALSE;
}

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
                                + (static_cast<double>(comments) * 3.2)
                                + (static_cast<double>(shares) * 4.5);
    const double watchMultiplier = 1.0 + (clampedWatch * 0.70);
    const double verifiedBoost = (isVerified == JNI_TRUE) ? 1.15 : 1.0;
    const double hours = std::max(0.0, static_cast<double>(ageSeconds) / 3600.0);
    return (baseEngagement * watchMultiplier * verifiedBoost) / std::pow(hours + 1.0, 1.45);
}

JNIEXPORT jfloat JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_clampMediaAspectRatio(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jint widthPx,
        jint heightPx) {
    if (widthPx <= 0 || heightPx <= 0) return 0.8f;
    const float rawRatio = static_cast<float>(widthPx) / static_cast<float>(heightPx);
    return std::clamp(rawRatio, 0.8f, 1.91f);
}

JNIEXPORT jint JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_computeOptimalDecodeHeight(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jint targetWidthPx,
        jfloat clampedAspectRatio) {
    if (targetWidthPx <= 0 || clampedAspectRatio <= 0.01f) return 1350;
    return static_cast<jint>(std::round(static_cast<float>(targetWidthPx) / clampedAspectRatio));
}

JNIEXPORT void JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_markPostSeen(
        JNIEnv* env,
        jclass /*clazz*/,
        jstring postId) {
    if (postId == nullptr || env->ExceptionCheck()) return;
    const char* chars = env->GetStringUTFChars(postId, nullptr);
    const jsize len = env->GetStringUTFLength(postId);
    if (chars != nullptr) {
        const uint64_t h1 = fnv1a64(chars, static_cast<size_t>(len), 0xcbf29ce484222325ULL);
        const uint64_t h2 = fnv1a64(chars, static_cast<size_t>(len), 0x84222325cbf29ce4ULL);
        env->ReleaseStringUTFChars(postId, chars);

        const size_t b1 = static_cast<size_t>(h1 % kBloomBits);
        const size_t b2 = static_cast<size_t>(h2 % kBloomBits);
        gSeenBloomFilter[b1 / 64].fetch_or(1ULL << (b1 % 64), std::memory_order_relaxed);
        gSeenBloomFilter[b2 / 64].fetch_or(1ULL << (b2 % 64), std::memory_order_relaxed);

        std::lock_guard<std::mutex> lock(gLruMutex);
        gLruRing[gLruCursor] = h1;
        gLruCursor = (gLruCursor + 1) % kLruCapacity;
        if (gLruCount < kLruCapacity) ++gLruCount;
    }
}

JNIEXPORT jboolean JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_hasSeenPost(
        JNIEnv* env,
        jclass /*clazz*/,
        jstring postId) {
    if (postId == nullptr || env->ExceptionCheck()) return JNI_FALSE;
    const char* chars = env->GetStringUTFChars(postId, nullptr);
    const jsize len = env->GetStringUTFLength(postId);
    if (chars == nullptr) return JNI_FALSE;

    const uint64_t h1 = fnv1a64(chars, static_cast<size_t>(len), 0xcbf29ce484222325ULL);
    const uint64_t h2 = fnv1a64(chars, static_cast<size_t>(len), 0x84222325cbf29ce4ULL);
    env->ReleaseStringUTFChars(postId, chars);

    const size_t b1 = static_cast<size_t>(h1 % kBloomBits);
    const size_t b2 = static_cast<size_t>(h2 % kBloomBits);
    const bool bit1 = (gSeenBloomFilter[b1 / 64].load(std::memory_order_relaxed) & (1ULL << (b1 % 64))) != 0;
    const bool bit2 = (gSeenBloomFilter[b2 / 64].load(std::memory_order_relaxed) & (1ULL << (b2 % 64))) != 0;
    return (bit1 && bit2) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_clearSeenHistory(
        JNIEnv* /*env*/,
        jclass /*clazz*/) {
    for (auto& word : gSeenBloomFilter) {
        word.store(0ULL, std::memory_order_relaxed);
    }
    std::lock_guard<std::mutex> lock(gLruMutex);
    gLruCursor = 0;
    gLruCount = 0;
}

JNIEXPORT jint JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_getSeenCount(
        JNIEnv* /*env*/,
        jclass /*clazz*/) {
    std::lock_guard<std::mutex> lock(gLruMutex);
    return static_cast<jint>(gLruCount);
}

JNIEXPORT jboolean JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_nativeDownsampleRgbaDirectBuffer(
        JNIEnv* env,
        jclass /*clazz*/,
        jobject srcBuffer,
        jint srcW,
        jint srcH,
        jobject dstBuffer,
        jint dstW,
        jint dstH) {
    if (!srcBuffer || !dstBuffer || env->ExceptionCheck()) return JNI_FALSE;
    auto* srcPtr = static_cast<const uint8_t*>(env->GetDirectBufferAddress(srcBuffer));
    auto* dstPtr = static_cast<uint8_t*>(env->GetDirectBufferAddress(dstBuffer));
    const jlong srcCap = env->GetDirectBufferCapacity(srcBuffer);
    const jlong dstCap = env->GetDirectBufferCapacity(dstBuffer);

    const jlong reqSrc = static_cast<jlong>(srcW) * static_cast<jlong>(srcH) * 4L;
    const jlong reqDst = static_cast<jlong>(dstW) * static_cast<jlong>(dstH) * 4L;
    if (!srcPtr || !dstPtr || srcCap < reqSrc || dstCap < reqDst) return JNI_FALSE;

    return efal::media::downsampleRgbaBilinear(srcPtr, srcW, srcH, dstPtr, dstW, dstH)
        ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_nativeComputeBlurHashPreview(
        JNIEnv* env,
        jclass /*clazz*/,
        jobject srcBuffer,
        jint srcW,
        jint srcH,
        jobject dstBuffer,
        jint dstW,
        jint dstH) {
    if (!srcBuffer || !dstBuffer || env->ExceptionCheck()) return JNI_FALSE;
    auto* srcPtr = static_cast<const uint8_t*>(env->GetDirectBufferAddress(srcBuffer));
    auto* dstPtr = static_cast<uint8_t*>(env->GetDirectBufferAddress(dstBuffer));
    const jlong srcCap = env->GetDirectBufferCapacity(srcBuffer);
    const jlong dstCap = env->GetDirectBufferCapacity(dstBuffer);

    const jlong reqSrc = static_cast<jlong>(srcW) * static_cast<jlong>(srcH) * 4L;
    const jlong reqDst = static_cast<jlong>(dstW) * static_cast<jlong>(dstH) * 4L;
    if (!srcPtr || !dstPtr || srcCap < reqSrc || dstCap < reqDst) return JNI_FALSE;

    return efal::media::computeBlurPreview(srcPtr, srcW, srcH, dstPtr, dstW, dstH)
        ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_nativeParseFeedPacketHeader(
        JNIEnv* env,
        jclass /*clazz*/,
        jobject packetBuffer) {
    if (!packetBuffer || env->ExceptionCheck()) return -1L;
    auto* ptr = static_cast<const uint8_t*>(env->GetDirectBufferAddress(packetBuffer));
    const jlong cap = env->GetDirectBufferCapacity(packetBuffer);
    if (!ptr || cap < 16L) return -1L;

    efal::wire::FeedPacketHeader hdr{};
    if (!efal::wire::parseFeedPacketHeader(ptr, static_cast<size_t>(cap), hdr)) {
        return -1L;
    }
    return (static_cast<jlong>(hdr.itemCount) << 48) | (hdr.serverTimestampMs & 0x0000FFFFFFFFFFFFLL);
}

JNIEXPORT jstring JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_getCppEngineVersion(
        JNIEnv* env,
        jclass /*clazz*/) {
    return env->NewStringUTF("eFal C++20 NEON Media, Wire & Bloom Engine 3.0");
}

}

extern "C" {

JNIEXPORT jint JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_computeProfileGridTilePx(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jint screenWidthPx,
        jint columns,
        jint gapPx) {
    if (screenWidthPx <= 0 || columns <= 0) return 360;
    const int totalGap = std::max(0, columns - 1) * std::max(0, gapPx);
    return std::max(1, (screenWidthPx - totalGap) / columns);
}

JNIEXPORT jint JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_computeProfileEngagementRateBps(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jlong totalLikes,
        jlong totalComments,
        jlong followersCount) {
    if (followersCount <= 0) return 0;
    const double weighted = static_cast<double>(totalLikes) + (static_cast<double>(totalComments) * 2.5);
    const double bps = (weighted / static_cast<double>(followersCount)) * 10000.0;
    return static_cast<jint>(std::clamp(std::round(bps), 0.0, 100000.0));
}

}

extern "C" {

JNIEXPORT jdouble JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_computeCommentThreadScore(
        JNIEnv* /*env*/,
        jclass /*clazz*/,
        jlong likes,
        jlong repliesCount,
        jboolean isVerified,
        jlong ageSeconds) {
    const double engagement = static_cast<double>(std::max<jlong>(0, likes)) * 1.5
                            + static_cast<double>(std::max<jlong>(0, repliesCount)) * 2.8
                            + 1.0;
    const double verifiedBoost = (isVerified == JNI_TRUE) ? 1.18 : 1.0;
    const double mins = std::max(0.0, static_cast<double>(ageSeconds) / 60.0);
    return (engagement * verifiedBoost) / std::pow(1.0 + (mins / 45.0), 0.85);
}

JNIEXPORT jint JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_validateCommentLengthNative(
        JNIEnv* env,
        jclass /*clazz*/,
        jstring text,
        jint maxCodepoints) {
    if (text == nullptr || env->ExceptionCheck() || maxCodepoints <= 0) return -1;
    const char* chars = env->GetStringUTFChars(text, nullptr);
    const jsize byteLen = env->GetStringUTFLength(text);
    if (chars == nullptr) return -1;

    int codepoints = 0;
    bool hasNonWhitespace = false;
    for (jsize i = 0; i < byteLen; ++i) {
        const auto byte = static_cast<uint8_t>(chars[i]);
        if ((byte & 0xC0U) != 0x80U) {
            ++codepoints;
            if (byte > 0x20U) {
                hasNonWhitespace = true;
            }
        }
    }
    env->ReleaseStringUTFChars(text, chars);

    if (!hasNonWhitespace || codepoints > maxCodepoints) {
        return -1;
    }
    return static_cast<jint>(codepoints);
}

JNIEXPORT void JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_markCommentLikedNative(
        JNIEnv* env,
        jclass /*clazz*/,
        jstring targetId,
        jboolean liked) {
    if (targetId == nullptr || env->ExceptionCheck()) return;
    const char* chars = env->GetStringUTFChars(targetId, nullptr);
    const jsize len = env->GetStringUTFLength(targetId);
    if (chars != nullptr) {
        const uint64_t h1 = fnv1a64(chars, static_cast<size_t>(len), 0xcbf29ce484222325ULL);
        const uint64_t h2 = fnv1a64(chars, static_cast<size_t>(len), 0x84222325cbf29ce4ULL);
        env->ReleaseStringUTFChars(targetId, chars);

        const size_t b1 = static_cast<size_t>(h1 % kBloomBits);
        const size_t b2 = static_cast<size_t>(h2 % kBloomBits);
        if (liked == JNI_TRUE) {
            gLikedCommentBloom[b1 / 64].fetch_or(1ULL << (b1 % 64), std::memory_order_relaxed);
            gLikedCommentBloom[b2 / 64].fetch_or(1ULL << (b2 % 64), std::memory_order_relaxed);
        } else {
            gLikedCommentBloom[b1 / 64].fetch_and(~(1ULL << (b1 % 64)), std::memory_order_relaxed);
            gLikedCommentBloom[b2 / 64].fetch_and(~(1ULL << (b2 % 64)), std::memory_order_relaxed);
        }
    }
}

JNIEXPORT jboolean JNICALL
Java_com_efal_core_bridge_EfalNativeBridge_hasLikedCommentNative(
        JNIEnv* env,
        jclass /*clazz*/,
        jstring targetId) {
    if (targetId == nullptr || env->ExceptionCheck()) return JNI_FALSE;
    const char* chars = env->GetStringUTFChars(targetId, nullptr);
    const jsize len = env->GetStringUTFLength(targetId);
    if (chars == nullptr) return JNI_FALSE;

    const uint64_t h1 = fnv1a64(chars, static_cast<size_t>(len), 0xcbf29ce484222325ULL);
    const uint64_t h2 = fnv1a64(chars, static_cast<size_t>(len), 0x84222325cbf29ce4ULL);
    env->ReleaseStringUTFChars(targetId, chars);

    const size_t b1 = static_cast<size_t>(h1 % kBloomBits);
    const size_t b2 = static_cast<size_t>(h2 % kBloomBits);
    const bool bit1 = (gLikedCommentBloom[b1 / 64].load(std::memory_order_relaxed) & (1ULL << (b1 % 64))) != 0;
    const bool bit2 = (gLikedCommentBloom[b2 / 64].load(std::memory_order_relaxed) & (1ULL << (b2 % 64))) != 0;
    return (bit1 && bit2) ? JNI_TRUE : JNI_FALSE;
}

}
