package com.efal.core.bridge;

public final class EfalNativeBridge {
    private static boolean cppLoaded = false;
    private static boolean rustLoaded = false;

    static {
        try {
            System.loadLibrary("efal_cpp");
            cppLoaded = true;
        } catch (UnsatisfiedLinkError ignored) {}

        try {
            System.loadLibrary("efal_rust");
            rustLoaded = true;
        } catch (UnsatisfiedLinkError ignored) {}
    }

    private EfalNativeBridge() {}

    public static boolean isCppReady() {
        return cppLoaded;
    }

    public static boolean isRustReady() {
        return rustLoaded;
    }

    public static boolean isEngineReady() {
        return cppLoaded || rustLoaded;
    }

    // C++20 NDK JNI Entry Points
    public static native double computeFeedScore(long likes, long comments, long ageSeconds);
    public static native double computeAdvancedFeedScore(
            long likes,
            long comments,
            long shares,
            double watchCompletionRatio,
            boolean isVerified,
            long ageSeconds
    );
    public static native float clampMediaAspectRatio(int widthPx, int heightPx);
    public static native int computeOptimalDecodeHeight(int targetWidthPx, float clampedAspectRatio);
    public static native void markPostSeen(String postId);
    public static native boolean hasSeenPost(String postId);
    public static native void resetSeenFilter();
    public static native String getCppEngineVersion();

    // Rust JNI Entry Points
    public static native String encodePaginationCursor(long timestamp, String postId);
    public static native boolean verifyPaginationCursor(String cursor);
    public static native String computeContentFingerprint(String payload);
    public static native boolean validateActionBurst(long lastActionMs, long nowMs, long minIntervalMs);
    public static native String getRustEngineVersion();
}
