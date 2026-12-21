#include "media_pipeline.h"
#include "simd_neon_ops.h"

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
    return simd::downsampleRgbaBilinearNeon(src, srcW, srcH, dst, dstW, dstH);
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
        return false;
    }

    if (!simd::boxBlur3x3Neon(dstRgba, blurred.data(), dstW, dstH)) {
        return false;
    }
    std::memcpy(dstRgba, blurred.data(), bytes);
    return true;
}

} // namespace efal::media
