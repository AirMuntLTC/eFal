#include "media_pipeline.h"
#include <algorithm>
#include <cmath>
#include <cstring>

#if defined(__ARM_NEON) || defined(__ARM_NEON__)
#include <arm_neon.h>
#define EFAL_HAS_NEON 1
#else
#define EFAL_HAS_NEON 0
#endif

namespace efal::media {

bool hasNeonSupport() noexcept {
    return EFAL_HAS_NEON == 1;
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
    if (!yPlane || !uPlane || !vPlane || !dstRgba || width <= 0 || height <= 0) {
        return false;
    }

    for (int y = 0; y < height; ++y) {
        const uint8_t* yRow = yPlane + static_cast<size_t>(y) * static_cast<size_t>(yStride);
        const uint8_t* uRow = uPlane + static_cast<size_t>(y >> 1) * static_cast<size_t>(uvStride);
        const uint8_t* vRow = vPlane + static_cast<size_t>(y >> 1) * static_cast<size_t>(uvStride);
        uint8_t* outRow = dstRgba + static_cast<size_t>(y) * static_cast<size_t>(width) * 4U;

        for (int x = 0; x < width; ++x) {
            const int uvIdx = (x >> 1) * uvPixelStride;
            const int Y = static_cast<int>(yRow[x]) - 16;
            const int U = static_cast<int>(uRow[uvIdx]) - 128;
            const int V = static_cast<int>(vRow[uvIdx]) - 128;

            const int c = std::max(0, Y) * 298;
            const int r = (c + 409 * V + 128) >> 8;
            const int g = (c - 100 * U - 208 * V + 128) >> 8;
            const int b = (c + 516 * U + 128) >> 8;

            outRow[x * 4 + 0] = static_cast<uint8_t>(std::clamp(r, 0, 255));
            outRow[x * 4 + 1] = static_cast<uint8_t>(std::clamp(g, 0, 255));
            outRow[x * 4 + 2] = static_cast<uint8_t>(std::clamp(b, 0, 255));
            outRow[x * 4 + 3] = 255U;
        }
    }
    return true;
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
    // Single-pass 3x3 box blur for smooth progressive placeholder
    for (int y = 1; y < dstH - 1; ++y) {
        for (int x = 1; x < dstW - 1; ++x) {
            for (int c = 0; c < 3; ++c) {
                uint32_t sum = 0;
                for (int ky = -1; ky <= 1; ++ky) {
                    for (int kx = -1; kx <= 1; ++kx) {
                        sum += dstRgba[((y + ky) * dstW + (x + kx)) * 4 + c];
                    }
                }
                dstRgba[(y * dstW + x) * 4 + c] = static_cast<uint8_t>(sum / 9U);
            }
        }
    }
    return true;
}

} // namespace efal::media
