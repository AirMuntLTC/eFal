#include "media_pipeline.h"
#include "simd_neon_ops.h"

#include <algorithm>
#include <cstring>
#include <vector>

namespace efal::media {

bool hasNeonSupport() noexcept {
    return simd::neonAvailable();
}

bool downsampleRgbaBilinear(
    const uint8_t* src,
    int srcW,
    int srcH,
    uint8_t* dst,
    int dstW,
    int dstH
) noexcept {
    if (!src || !dst || srcW <= 0 || srcH <= 0 || dstW <= 0 || dstH <= 0) {
        return false;
    }

    const float xRatio = static_cast<float>(srcW - 1) / static_cast<float>(std::max(1, dstW - 1));
    const float yRatio = static_cast<float>(srcH - 1) / static_cast<float>(std::max(1, dstH - 1));

    for (int y = 0; y < dstH; ++y) {
        const float fy = y * yRatio;
        const int y0 = static_cast<int>(fy);
        const int y1 = std::min(y0 + 1, srcH - 1);
        const float dy = fy - static_cast<float>(y0);
        const uint32_t wy1 = static_cast<uint32_t>(dy * 256.0f);
        const uint32_t wy0 = 256U - wy1;

        const uint8_t* row0 = src + static_cast<size_t>(y0) * static_cast<size_t>(srcW) * 4U;
        const uint8_t* row1 = src + static_cast<size_t>(y1) * static_cast<size_t>(srcW) * 4U;
        uint8_t* outRow = dst + static_cast<size_t>(y) * static_cast<size_t>(dstW) * 4U;

        for (int x = 0; x < dstW; ++x) {
            const float fx = x * xRatio;
            const int x0 = static_cast<int>(fx);
            const int x1 = std::min(x0 + 1, srcW - 1);
            const float dx = fx - static_cast<float>(x0);
            const uint32_t wx1 = static_cast<uint32_t>(dx * 256.0f);
            const uint32_t wx0 = 256U - wx1;

            const uint8_t* p00 = row0 + static_cast<size_t>(x0) * 4U;
            const uint8_t* p10 = row0 + static_cast<size_t>(x1) * 4U;
            const uint8_t* p01 = row1 + static_cast<size_t>(x0) * 4U;
            const uint8_t* p11 = row1 + static_cast<size_t>(x1) * 4U;

            const uint32_t w00 = wx0 * wy0;
            const uint32_t w10 = wx1 * wy0;
            const uint32_t w01 = wx0 * wy1;
            const uint32_t w11 = wx1 * wy1;

            for (int c = 0; c < 4; ++c) {
                const uint32_t val = (p00[c] * w00 + p10[c] * w10 + p01[c] * w01 + p11[c] * w11) >> 16U;
                outRow[x * 4 + c] = static_cast<uint8_t>(std::min(255U, val));
            }
        }
    }
    return true;
}

bool yuv420ToRgba(
    const uint8_t* yPlane,
    const uint8_t* uPlane,
    const uint8_t* vPlane,
    int yStride,
    int uvStride,
    int uvPixelStride,
    uint8_t* dstRgba,
    int width,
    int height
) noexcept {
    return simd::yuv420ToRgbaNeon(
        yPlane, uPlane, vPlane, yStride, uvStride, uvPixelStride, dstRgba, width, height
    );
}

bool computeBlurPreview(
    const uint8_t* srcRgba,
    int srcW,
    int srcH,
    uint8_t* dstRgba,
    int dstW,
    int dstH
) noexcept {
    if (!downsampleRgbaBilinear(srcRgba, srcW, srcH, dstRgba, dstW, dstH)) {
        return false;
    }
    if (dstW < 3 || dstH < 3) {
        return true;
    }

    const size_t bytes = static_cast<size_t>(dstW) * static_cast<size_t>(dstH) * 4U;
    std::vector<uint8_t> blurred;
    try {
        blurred.resize(bytes);
    } catch (...) {
        // Allocation failed inside a noexcept call: keep the unblurred preview.
        return false;
    }

    // Blur into a separate buffer. Blurring in place would read neighbours that were already overwritten.
    if (!simd::boxBlur3x3Neon(dstRgba, blurred.data(), dstW, dstH)) {
        return false;
    }
    std::memcpy(dstRgba, blurred.data(), bytes);
    return true;
}

} // namespace efal::media
