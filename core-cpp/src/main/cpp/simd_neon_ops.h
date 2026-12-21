#pragma once

#include <cstdint>

namespace efal::simd {

bool neonAvailable() noexcept;

bool downsampleRgbaBilinearNeon(
    const uint8_t* src,
    int srcW,
    int srcH,
    uint8_t* dst,
    int dstW,
    int dstH
) noexcept;

bool yuv420ToRgbaNeon(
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

bool boxBlur3x3Neon(
    const uint8_t* src,
    uint8_t* dst,
    int width,
    int height
) noexcept;

} // namespace efal::simd
