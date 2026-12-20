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

    public static boolean isEngineReady() {
        return cppLoaded || rustLoaded;
    }

    // C++20 JNI calls (Feed ranking & media dimensions)
    public static native double computeFeedScore(long likes, long comments, long ageSeconds);
    public static native String getCppEngineVersion();

    // Rust JNI calls (Pagination cursor & payload integrity)
    public static native String encodePaginationCursor(long timestamp, String postId);
    public static native String getRustEngineVersion();
}
