#include "simd_neon_ops.h"

#include <algorithm>
#include <cstddef>
#include <cstring>

#if defined(__ARM_NEON) || defined(__ARM_NEON__)
#include <arm_neon.h>
#define EFAL_SIMD_NEON 1
#else
#define EFAL_SIMD_NEON 0
#endif

namespace efal::simd {

namespace {

inline uint8_t clampU8(int value) noexcept {
    return static_cast<uint8_t>(std::clamp(value, 0, 255));
}

void yuvRowScalar(
    const uint8_t* yRow,
    const uint8_t* uRow,
    const uint8_t* vRow,
    int uvPixelStride,
    uint8_t* out,
    int x0,
    int x1
) noexcept {
    for (int x = x0; x < x1; ++x) {
        const int uvIdx = (x >> 1) * uvPixelStride;
        const int Y = std::max(0, static_cast<int>(yRow[x]) - 16);
        const int U = static_cast<int>(uRow[uvIdx]) - 128;
        const int V = static_cast<int>(vRow[uvIdx]) - 128;
        const int c = Y * 298;

        out[x * 4 + 0] = clampU8((c + 409 * V + 128) >> 8);
        out[x * 4 + 1] = clampU8((c - 100 * U - 208 * V + 128) >> 8);
        out[x * 4 + 2] = clampU8((c + 516 * U + 128) >> 8);
        out[x * 4 + 3] = 255U;
    }
}

void boxPixelScalar(
    const uint8_t* top,
    const uint8_t* mid,
    const uint8_t* bot,
    int x,
    uint8_t* out
) noexcept {
    for (int c = 0; c < 4; ++c) {
        const int idx = x * 4 + c;
        const uint32_t sum =
            static_cast<uint32_t>(top[idx - 4]) + top[idx] + top[idx + 4] +
            static_cast<uint32_t>(mid[idx - 4]) + mid[idx] + mid[idx + 4] +
            static_cast<uint32_t>(bot[idx - 4]) + bot[idx] + bot[idx + 4];
        out[idx] = static_cast<uint8_t>(sum / 9U);
    }
}

#if EFAL_SIMD_NEON

inline void convert4(
    int16x4_t y,
    int16x4_t u,
    int16x4_t v,
    int32x4_t& r,
    int32x4_t& g,
    int32x4_t& b
) noexcept {
    const int32x4_t c = vmulq_n_s32(vmovl_s16(y), 298);
    const int32x4_t base = vaddq_s32(c, vdupq_n_s32(128));
    const int32x4_t ui = vmovl_s16(u);
    const int32x4_t vi = vmovl_s16(v);
    r = vshrq_n_s32(vmlaq_n_s32(base, vi, 409), 8);
    g = vshrq_n_s32(vmlaq_n_s32(vmlaq_n_s32(base, ui, -100), vi, -208), 8);
    b = vshrq_n_s32(vmlaq_n_s32(base, ui, 516), 8);
}

inline void convert8(
    uint8x8_t y8,
    uint8x8_t u8,
    uint8x8_t v8,
    uint8x8_t& r8,
    uint8x8_t& g8,
    uint8x8_t& b8
) noexcept {
    const int16x8_t y16 = vmaxq_s16(
        vsubq_s16(vreinterpretq_s16_u16(vmovl_u8(y8)), vdupq_n_s16(16)),
        vdupq_n_s16(0)
    );
    const int16x8_t u16 = vsubq_s16(vreinterpretq_s16_u16(vmovl_u8(u8)), vdupq_n_s16(128));
    const int16x8_t v16 = vsubq_s16(vreinterpretq_s16_u16(vmovl_u8(v8)), vdupq_n_s16(128));

    int32x4_t rl, gl, bl, rh, gh, bh;
    convert4(vget_low_s16(y16), vget_low_s16(u16), vget_low_s16(v16), rl, gl, bl);
    convert4(vget_high_s16(y16), vget_high_s16(u16), vget_high_s16(v16), rh, gh, bh);

    r8 = vqmovun_s16(vcombine_s16(vmovn_s32(rl), vmovn_s32(rh)));
    g8 = vqmovun_s16(vcombine_s16(vmovn_s32(gl), vmovn_s32(gh)));
    b8 = vqmovun_s16(vcombine_s16(vmovn_s32(bl), vmovn_s32(bh)));
}

inline void addColumn3(
    const uint8_t* a,
    const uint8_t* b,
    const uint8_t* c,
    uint16x8_t& lo,
    uint16x8_t& hi
) noexcept {
    const uint8x16_t va = vld1q_u8(a);
    const uint8x16_t vb = vld1q_u8(b);
    const uint8x16_t vc = vld1q_u8(c);
    lo = vaddq_u16(lo, vaddl_u8(vget_low_u8(va), vget_low_u8(vb)));
    lo = vaddq_u16(lo, vmovl_u8(vget_low_u8(vc)));
    hi = vaddq_u16(hi, vaddl_u8(vget_high_u8(va), vget_high_u8(vb)));
    hi = vaddq_u16(hi, vmovl_u8(vget_high_u8(vc)));
}

inline uint8x16_t divNine(uint16x8_t lo, uint16x8_t hi) noexcept {
    const uint16x4_t k = vdup_n_u16(7282);
    const uint16x4_t a0 = vshrn_n_u32(vmull_u16(vget_low_u16(lo), k), 16);
    const uint16x4_t a1 = vshrn_n_u32(vmull_u16(vget_high_u16(lo), k), 16);
    const uint16x4_t b0 = vshrn_n_u32(vmull_u16(vget_low_u16(hi), k), 16);
    const uint16x4_t b1 = vshrn_n_u32(vmull_u16(vget_high_u16(hi), k), 16);
    return vcombine_u8(
        vmovn_u16(vcombine_u16(a0, a1)),
        vmovn_u16(vcombine_u16(b0, b1))
    );
}

#endif // EFAL_SIMD_NEON

} // namespace

bool neonAvailable() noexcept {
    return EFAL_SIMD_NEON == 1;
}

bool downsampleRgbaBilinearNeon(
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
        const uint16_t wy1 = static_cast<uint16_t>(dy * 256.0f);
        const uint16_t wy0 = static_cast<uint16_t>(256U - wy1);

        const uint8_t* row0 = src + static_cast<size_t>(y0) * static_cast<size_t>(srcW) * 4U;
        const uint8_t* row1 = src + static_cast<size_t>(y1) * static_cast<size_t>(srcW) * 4U;
        uint8_t* outRow = dst + static_cast<size_t>(y) * static_cast<size_t>(dstW) * 4U;

        for (int x = 0; x < dstW; ++x) {
            const float fx = x * xRatio;
            const int x0 = static_cast<int>(fx);
            const int x1 = std::min(x0 + 1, srcW - 1);
            const float dx = fx - static_cast<float>(x0);
            const uint16_t wx1 = static_cast<uint16_t>(dx * 256.0f);
            const uint16_t wx0 = static_cast<uint16_t>(256U - wx1);

            const uint8_t* p00 = row0 + static_cast<size_t>(x0) * 4U;
            const uint8_t* p10 = row0 + static_cast<size_t>(x1) * 4U;
            const uint8_t* p01 = row1 + static_cast<size_t>(x0) * 4U;
            const uint8_t* p11 = row1 + static_cast<size_t>(x1) * 4U;

#if EFAL_SIMD_NEON
            // Horizontal blend for top and bottom pairs in 16-bit NEON lanes
            uint8_t topPair[8] = { p00[0], p00[1], p00[2], p00[3], p10[0], p10[1], p10[2], p10[3] };
            uint8_t botPair[8] = { p01[0], p01[1], p01[2], p01[3], p11[0], p11[1], p11[2], p11[3] };

            const uint8x8_t vTop = vld1_u8(topPair);
            const uint8x8_t vBot = vld1_u8(botPair);

            const uint16x4_t top0 = vget_low_u16(vmovl_u8(vTop));
            const uint16x4_t top1 = vget_high_u16(vmovl_u8(vTop));
            const uint16x4_t bot0 = vget_low_u16(vmovl_u8(vBot));
            const uint16x4_t bot1 = vget_high_u16(vmovl_u8(vBot));

            const uint16x4_t hTop = vshr_n_u16(vmla_n_u16(vmul_n_u16(top0, wx0), top1, wx1), 8);
            const uint16x4_t hBot = vshr_n_u16(vmla_n_u16(vmul_n_u16(bot0, wx0), bot1, wx1), 8);

            const uint16x4_t blended = vshr_n_u16(vmla_n_u16(vmul_n_u16(hTop, wy0), hBot, wy1), 8);
            const uint8x8_t packed = vqmovn_u16(vcombine_u16(blended, blended));
            vst1_lane_u32(reinterpret_cast<uint32_t*>(outRow + x * 4), vreinterpret_u32_u8(packed), 0);
#else
            const uint32_t w00 = static_cast<uint32_t>(wx0) * wy0;
            const uint32_t w10 = static_cast<uint32_t>(wx1) * wy0;
            const uint32_t w01 = static_cast<uint32_t>(wx0) * wy1;
            const uint32_t w11 = static_cast<uint32_t>(wx1) * wy1;

            for (int c = 0; c < 4; ++c) {
                const uint32_t val = (p00[c] * w00 + p10[c] * w10 + p01[c] * w01 + p11[c] * w11) >> 16U;
                outRow[x * 4 + c] = static_cast<uint8_t>(std::min(255U, val));
            }
#endif
        }
    }
    return true;
}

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
) noexcept {
    if (!yPlane || !uPlane || !vPlane || !dstRgba || width <= 0 || height <= 0) {
        return false;
    }

    for (int y = 0; y < height; ++y) {
        const uint8_t* yRow = yPlane + static_cast<size_t>(y) * static_cast<size_t>(yStride);
        const uint8_t* uRow = uPlane + static_cast<size_t>(y >> 1) * static_cast<size_t>(uvStride);
        const uint8_t* vRow = vPlane + static_cast<size_t>(y >> 1) * static_cast<size_t>(uvStride);
        uint8_t* out = dstRgba + static_cast<size_t>(y) * static_cast<size_t>(width) * 4U;

        int x = 0;
#if EFAL_SIMD_NEON
        if (uvPixelStride == 1 || uvPixelStride == 2) {
            for (; x + 18 <= width; x += 16) {
                const uint8x16_t yv = vld1q_u8(yRow + x);

                uint8x8_t u8;
                uint8x8_t v8;
                if (uvPixelStride == 1) {
                    u8 = vld1_u8(uRow + (x >> 1));
                    v8 = vld1_u8(vRow + (x >> 1));
                } else {
                    u8 = vld2_u8(uRow + x).val[0];
                    v8 = vld2_u8(vRow + x).val[0];
                }

                const uint8x8x2_t uz = vzip_u8(u8, u8);
                const uint8x8x2_t vz = vzip_u8(v8, v8);
                const uint8x16_t uFull = vcombine_u8(uz.val[0], uz.val[1]);
                const uint8x16_t vFull = vcombine_u8(vz.val[0], vz.val[1]);

                uint8x8_t r0, g0, b0, r1, g1, b1;
                convert8(vget_low_u8(yv), vget_low_u8(uFull), vget_low_u8(vFull), r0, g0, b0);
                convert8(vget_high_u8(yv), vget_high_u8(uFull), vget_high_u8(vFull), r1, g1, b1);

                uint8x16x4_t rgba;
                rgba.val[0] = vcombine_u8(r0, r1);
                rgba.val[1] = vcombine_u8(g0, g1);
                rgba.val[2] = vcombine_u8(b0, b1);
                rgba.val[3] = vdupq_n_u8(255);
                vst4q_u8(out + static_cast<size_t>(x) * 4U, rgba);
            }
        }
#endif
        if (x < width) {
            yuvRowScalar(yRow, uRow, vRow, uvPixelStride, out, x, width);
        }
    }
    return true;
}

bool boxBlur3x3Neon(
    const uint8_t* src,
    uint8_t* dst,
    int width,
    int height
) noexcept {
    if (!src || !dst || width <= 0 || height <= 0) {
        return false;
    }

    const size_t stride = static_cast<size_t>(width) * 4U;

    std::memcpy(dst, src, stride);
    if (height > 1) {
        std::memcpy(dst + (static_cast<size_t>(height) - 1U) * stride,
                    src + (static_cast<size_t>(height) - 1U) * stride,
                    stride);
    }

    for (int y = 1; y < height - 1; ++y) {
        const uint8_t* top = src + static_cast<size_t>(y - 1) * stride;
        const uint8_t* mid = src + static_cast<size_t>(y) * stride;
        const uint8_t* bot = src + static_cast<size_t>(y + 1) * stride;
        uint8_t* out = dst + static_cast<size_t>(y) * stride;

        std::memcpy(out, mid, 4U);
        if (width > 1) {
            std::memcpy(out + stride - 4U, mid + stride - 4U, 4U);
        }
        if (width < 3) {
            continue;
        }

        int x = 1;
#if EFAL_SIMD_NEON
        for (; x + 4 <= width - 1; x += 4) {
            const ptrdiff_t b = static_cast<ptrdiff_t>(x) * 4;
            uint16x8_t lo = vdupq_n_u16(0);
            uint16x8_t hi = vdupq_n_u16(0);
            addColumn3(top + b - 4, mid + b - 4, bot + b - 4, lo, hi);
            addColumn3(top + b,     mid + b,     bot + b,     lo, hi);
            addColumn3(top + b + 4, mid + b + 4, bot + b + 4, lo, hi);
            vst1q_u8(out + b, divNine(lo, hi));
        }
#endif
        for (; x <= width - 2; ++x) {
            boxPixelScalar(top, mid, bot, x, out);
        }
    }
    return true;
}

} // namespace efal::simd
