package com.efal.core.bridge;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Polyglot comment coordinator bridging Java -> C++20 NDK + Rust JNI.
 * Falls back cleanly to pure Java if native libraries are offline.
 */
public final class EfalCommentBridge {
    public static final int ACTION_COMMENT = 1;
    public static final int MAX_COMMENT_CODEPOINTS = 500;

    private EfalCommentBridge() {}

    public static boolean isValidComment(String text, boolean hasGif) {
        if (hasGif) return true;
        if (text == null) return false;
        if (EfalNativeBridge.isCppReady()) {
            return EfalNativeBridge.validateCommentLengthNative(text, MAX_COMMENT_CODEPOINTS) > 0;
        }
        String trimmed = text.trim();
        return !trimmed.isEmpty() && trimmed.codePointCount(0, trimmed.length()) <= MAX_COMMENT_CODEPOINTS;
    }

    public static boolean allowCommentSubmit(long lastSubmitMs, long nowMs) {
        if (EfalNativeBridge.isRustReady()) {
            boolean burstOk = EfalNativeBridge.validateActionBurst(lastSubmitMs, nowMs, 350L);
            boolean rateOk = EfalNativeBridge.checkRateLimit(ACTION_COMMENT, nowMs);
            return burstOk && rateOk;
        }
        return (nowMs - lastSubmitMs) >= 350L;
    }

    public static void syncCommentMetadata(
            String postId,
            String commentId,
            long likes,
            long repliesCount,
            boolean isVerified,
            long timestampMs
    ) {
        if (EfalNativeBridge.isRustReady()) {
            EfalNativeBridge.nativeUpsertComment(
                    postId, commentId, likes, repliesCount, isVerified, timestampMs
            );
        }
    }

    /**
     * Toggles like state across both Rust CommentStore and C++20 Bloom bitset.
     * Returns packed long: bit 62 = liked (1/0), lower 62 bits = updated count.
     */
    public static long toggleLikeSynced(String targetId, boolean currentLiked, int currentCount) {
        if (EfalNativeBridge.isRustReady()) {
            long packed = EfalNativeBridge.nativeToggleCommentLike(targetId);
            boolean nowLiked = ((packed >>> 62) & 1L) == 1L;
            if (EfalNativeBridge.isCppReady()) {
                EfalNativeBridge.markCommentLikedNative(targetId, nowLiked);
            }
            return packed;
        }
        boolean nextLiked = !currentLiked;
        long nextCount = nextLiked ? (currentCount + 1L) : Math.max(0L, currentCount - 1L);
        if (EfalNativeBridge.isCppReady()) {
            EfalNativeBridge.markCommentLikedNative(targetId, nextLiked);
        }
        long flag = nextLiked ? (1L << 62) : 0L;
        return flag | (nextCount & 0x3FFF_FFFF_FFFF_FFFFL);
    }

    public static double scoreThreadSafe(
            long likes,
            long repliesCount,
            boolean isVerified,
            long ageSeconds
    ) {
        if (EfalNativeBridge.isCppReady()) {
            return EfalNativeBridge.computeCommentThreadScore(
                    likes, repliesCount, isVerified, ageSeconds
            );
        }
        double engagement = Math.max(0L, likes) * 1.5 + Math.max(0L, repliesCount) * 2.8 + 1.0;
        double verifiedBoost = isVerified ? 1.18 : 1.0;
        double mins = Math.max(0L, ageSeconds) / 60.0;
        return (engagement * verifiedBoost) / Math.pow(1.0 + (mins / 45.0), 0.85);
    }

    public static List<String> rankCommentIdsSafe(List<String> candidateIds, long nowMs) {
        if (candidateIds == null || candidateIds.isEmpty()) {
            return Collections.emptyList();
        }
        if (EfalNativeBridge.isRustReady() && candidateIds.size() <= 200) {
            String[] arr = candidateIds.toArray(new String[0]);
            String[] ranked = EfalNativeBridge.nativeRankCommentIds(arr, nowMs);
            if (ranked != null && ranked.length == arr.length) {
                return Arrays.asList(ranked);
            }
        }
        return candidateIds;
    }
}
