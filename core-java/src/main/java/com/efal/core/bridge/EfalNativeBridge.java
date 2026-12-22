package com.efal.core.bridge;

import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;

public final class EfalNativeBridge {
    private static final AtomicBoolean CPP_READY = new AtomicBoolean(false);
    private static final AtomicBoolean RUST_READY = new AtomicBoolean(false);

    static {
        try {
            System.loadLibrary("efal_cpp");
            CPP_READY.set(true);
        } catch (UnsatisfiedLinkError ignored) {}

        try {
            System.loadLibrary("efal_rust");
            RUST_READY.set(true);
        } catch (UnsatisfiedLinkError ignored) {}
    }

    private EfalNativeBridge() {}

    public static boolean isCppReady() {
        return CPP_READY.get();
    }

    public static boolean isRustReady() {
        return RUST_READY.get();
    }

    public static boolean isEngineReady() {
        return CPP_READY.get() || RUST_READY.get();
    }

    // C++20 NDK Entrypoints (libefal_cpp.so)
    public static native boolean isNeonEnabled();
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
    public static native int computeProfileGridTilePx(int screenWidthPx, int columns, int gapPx);
    public static native int computeProfileEngagementRateBps(long totalLikes, long totalComments, long followersCount);
    public static native void markPostSeen(String postId);
    public static native boolean hasSeenPost(String postId);
    public static native void clearSeenHistory();
    public static native int getSeenCount();
    public static native boolean nativeDownsampleRgbaDirectBuffer(
            ByteBuffer srcBuffer,
            int srcW,
            int srcH,
            ByteBuffer dstBuffer,
            int dstW,
            int dstH
    );
    public static native boolean nativeComputeBlurHashPreview(
            ByteBuffer srcBuffer,
            int srcW,
            int srcH,
            ByteBuffer dstBuffer,
            int dstW,
            int dstH
    );
    public static native long nativeParseFeedPacketHeader(ByteBuffer packetBuffer);
    public static native double computeCommentThreadScore(
            long likes,
            long repliesCount,
            boolean isVerified,
            long ageSeconds
    );
    public static native int validateCommentLengthNative(String text, int maxCodepoints);
    public static native void markCommentLikedNative(String targetId, boolean liked);
    public static native boolean hasLikedCommentNative(String targetId);
    public static native String getCppEngineVersion();

    // Rust JNI Entrypoints (libefal_rust.so)
    public static native String encodePaginationCursor(long timestamp, String postId);
    public static native boolean verifyPaginationCursor(String cursorToken);
    public static native String decodeCursorPostId(String cursorToken);
    public static native double computeRustRankScore(
            long likes,
            long comments,
            long shares,
            double watchRatio,
            boolean isVerified,
            long ageSeconds,
            double affinityWeight
    );
    /** Scores every index of {@code out} in one call. All arrays must be the same length. */
    public static native void computeRustRankScoresBatch(
            long[] likes,
            long[] comments,
            long[] shares,
            double[] watchRatio,
            boolean[] verified,
            long[] ageSeconds,
            double[] affinity,
            double[] out
    );
    /** Upserts feed metadata. Pass at most 200 posts per call. */
    public static native void nativeUpsertFeedMetadata(
            String[] ids,
            String[] authors,
            long[] timestampsMs,
            long[] likes,
            long[] comments,
            long[] shares
    );
    public static native void nativeMarkFeedSeen(String postId);
    /** Returns the candidate ids that are not yet seen. Pass at most 200 ids per call. */
    public static native String[] nativeFilterUnseenIds(String[] candidateIds);
    public static native String computeContentFingerprint(String payload);
    public static native boolean validateActionBurst(long lastActionMs, long nowMs, long minIntervalMs);
    public static native boolean checkRateLimit(int actionType, long nowMs);
    public static native String sanitizeProfileHandle(String rawHandle);
    public static native String formatCompactCountNative(long count);
    public static native void nativeUpsertComment(
            String postId,
            String commentId,
            long likes,
            long repliesCount,
            boolean isVerified,
            boolean hasGif,
            long timestampMs
    );
    public static native long nativeToggleCommentLike(String targetId);
    public static native String[] nativeRankCommentIds(String[] candidateIds, long nowMs);
    public static native int nativeGetPostCommentCount(String postId);
    public static native void nativeRegisterCachedGif(String gifId);
    public static native boolean nativeIsGifCached(String gifId);
    public static native String nativeComputeCacheKeyHex(String rawKey);
    public static native String getRustEngineVersion();
}
