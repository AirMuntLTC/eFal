package com.efal.core.bridge;

import android.os.Build;
import java.nio.ByteBuffer;

public final class EngineDiagnostics {
    private EngineDiagnostics() {}

    public static String getRuntimeSummary() {
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS[0]
                : "unknown";
        boolean neon = EfalNativeBridge.isCppReady() && EfalNativeBridge.isNeonEnabled();
        String cpp = EfalNativeBridge.isCppReady()
                ? EfalNativeBridge.getCppEngineVersion()
                : "C++ Offline";
        String rust = EfalNativeBridge.isRustReady()
                ? EfalNativeBridge.getRustEngineVersion()
                : "Rust Offline";
        return abi + " (NEON=" + neon + ") | " + cpp + " | " + rust + " | " + DirectBufferPool.getTelemetryStats();
    }

    public static double rankPostSafe(
            long likes,
            long comments,
            long shares,
            double watchRatio,
            boolean verified,
            long ageSeconds
    ) {
        if (EfalNativeBridge.isRustReady()) {
            return EfalNativeBridge.computeRustRankScore(
                    likes, comments, shares, watchRatio, verified, ageSeconds, 1.0
            );
        }
        if (EfalNativeBridge.isCppReady()) {
            return EfalNativeBridge.computeAdvancedFeedScore(
                    likes, comments, shares, watchRatio, verified, ageSeconds
            );
        }
        return likes + (comments * 3.2) + (shares * 4.5);
    }

    public static String createVerifiedCursor(String postId) {
        long now = System.currentTimeMillis();
        if (EfalNativeBridge.isRustReady()) {
            String cursor = EfalNativeBridge.encodePaginationCursor(now, postId);
            if (cursor != null && EfalNativeBridge.verifyPaginationCursor(cursor)) {
                return cursor;
            }
        }
        return "v2|" + now + "|" + postId + "|fallback";
    }

    public static String formatCountSafe(long count) {
        if (EfalNativeBridge.isRustReady()) {
            String res = EfalNativeBridge.formatCompactCountNative(count);
            if (res != null && !res.isEmpty()) return res;
        }
        return String.valueOf(Math.max(0L, count));
    }

    public static String sanitizeHandleSafe(String rawHandle) {
        if (EfalNativeBridge.isRustReady()) {
            String res = EfalNativeBridge.sanitizeProfileHandle(rawHandle);
            if (res != null && !res.isEmpty()) return res;
        }
        String cleaned = rawHandle == null ? "" : rawHandle.trim().replace("@", "");
        return cleaned.isEmpty() ? "@efal_user" : "@" + cleaned.toLowerCase();
    }

    public static int computeGridTilePxSafe(int screenWidthPx, int columns, int gapPx) {
        if (EfalNativeBridge.isCppReady()) {
            return EfalNativeBridge.computeProfileGridTilePx(screenWidthPx, columns, gapPx);
        }
        return Math.max(1, (screenWidthPx - (columns - 1) * gapPx) / Math.max(1, columns));
    }

    public static ByteBuffer downsampleFrameZeroCopy(
            ByteBuffer srcRgba,
            int srcW,
            int srcH,
            int dstW,
            int dstH
    ) {
        int dstBytes = dstW * dstH * 4;
        ByteBuffer dstRgba = DirectBufferPool.acquire(dstBytes);
        if (EfalNativeBridge.isCppReady() && srcRgba != null && srcRgba.isDirect()) {
            boolean ok = EfalNativeBridge.nativeDownsampleRgbaDirectBuffer(
                    srcRgba, srcW, srcH, dstRgba, dstW, dstH
            );
            if (ok) {
                dstRgba.limit(dstBytes);
                return dstRgba;
            }
        }
        return dstRgba;
    }
}
