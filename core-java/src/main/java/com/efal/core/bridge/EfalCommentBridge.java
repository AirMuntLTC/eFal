package com.efal.core.bridge;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Polyglot comment & GIF coordinator bridging Java -> C++20 NDK + Rust JNI.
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
            boolean hasGif,
            long timestampMs
    ) {
        if (EfalNativeBridge.isRustReady()) {
            EfalNativeBridge.nativeUpsertComment(
                    postId, commentId, likes, repliesCount, isVerified, hasGif, timestampMs
            );
        }
    }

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

    public static void registerCachedGif(String gifId) {
        if (gifId != null && !gifId.isEmpty() && EfalNativeBridge.isRustReady()) {
            EfalNativeBridge.nativeRegisterCachedGif(gifId);
        }
    }

    public static boolean isGifCachedNative(String gifId) {
        if (gifId == null || gifId.isEmpty()) return false;
        return EfalNativeBridge.isRustReady() && EfalNativeBridge.nativeIsGifCached(gifId);
    }

    public static String fastCacheKeyHex(String rawKey) {
        String safe = rawKey == null ? "" : rawKey;
        if (EfalNativeBridge.isRustReady()) {
            String hex = EfalNativeBridge.nativeComputeCacheKeyHex(safe);
            if (hex != null && !hex.isEmpty()) return hex;
        }
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < safe.length(); i++) {
            hash ^= safe.charAt(i);
            hash *= 0x100000001b3L;
        }
        return String.format(Locale.US, "%016x", hash);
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
