#pragma once

#include <cstdint>

namespace efal::media {

bool hasNeonSupport() noexcept;

bool downsampleRgbaBilinear(
    const uint8_t* src,
    int srcW,
    int srcH,
    uint8_t* dst,
    int dstW,
    int dstH
) noexcept;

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
) noexcept;

bool computeBlurPreview(
    const uint8_t* srcRgba,
    int srcW,
    int srcH,
    uint8_t* dstRgba,
    int dstW,
    int dstH
) noexcept;

} // namespace efal::media
