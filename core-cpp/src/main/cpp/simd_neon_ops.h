#pragma once

#include <cstdint>

namespace efal::simd {

/// True when this build was compiled with ARM NEON intrinsics available.
bool neonAvailable() noexcept;

/// BT.601 YUV 4:2:0 to RGBA8888. Processes 16 pixels per iteration on NEON,
/// falls back to scalar for the tail and on builds without NEON.
/// uvPixelStride must be 1 (planar) or 2 (semi-planar); other values use scalar.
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

/// 3x3 box blur over an RGBA8888 image. Reads from src and writes to dst,
/// which must be a different buffer. Border pixels are copied unchanged.
bool boxBlur3x3Neon(
    const uint8_t* src,
    uint8_t* dst,
    int width,
    int height
) noexcept;

} // namespace efal::simd
