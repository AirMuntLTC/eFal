package com.efal.core.bridge;

import android.os.Build;

public final class EngineDiagnostics {
    private EngineDiagnostics() {}

    public static String getRuntimeSummary() {
        String abi = (Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0)
                ? Build.SUPPORTED_ABIS[0]
                : "unknown";
        String cpp = EfalNativeBridge.isCppReady()
                ? EfalNativeBridge.getCppEngineVersion()
                : "C++ Offline";
        String rust = EfalNativeBridge.isRustReady()
                ? EfalNativeBridge.getRustEngineVersion()
                : "Rust Offline";
        return abi + " | " + cpp + " | " + rust;
    }

    public static double rankPostSafe(
            long likes,
            long comments,
            long shares,
            double watchRatio,
            boolean verified,
            long ageSeconds
    ) {
        if (EfalNativeBridge.isCppReady()) {
            return EfalNativeBridge.computeAdvancedFeedScore(
                    likes, comments, shares, watchRatio, verified, ageSeconds
            );
        }
        return likes + (comments * 2.5);
    }

    public static String createVerifiedCursor(String postId) {
        long now = System.currentTimeMillis();
        if (EfalNativeBridge.isRustReady()) {
            String cursor = EfalNativeBridge.encodePaginationCursor(now, postId);
            if (EfalNativeBridge.verifyPaginationCursor(cursor)) {
                return cursor;
            }
        }
        return "v1:" + now + ":" + postId + ":fallback";
    }
}
