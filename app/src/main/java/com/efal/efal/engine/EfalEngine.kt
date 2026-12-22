package com.efal.efal.engine

import com.efal.core.bridge.EfalCommentBridge
import com.efal.core.bridge.EfalNativeBridge
import com.efal.core.bridge.EfalRanker
import com.efal.core.bridge.EngineDiagnostics

data class RankInput(
    val id: String,
    val likes: Long,
    val comments: Long,
    val shares: Long,
    val watchRatio: Double,
    val verified: Boolean,
    val ageSeconds: Long,
    val affinity: Double = 1.0
)

/**
 * The one front door the UI uses for every native call.
 * Each function falls back safely when a library is not loaded.
 */
object EfalEngine {

    val cppReady: Boolean get() = EfalNativeBridge.isCppReady()
    val rustReady: Boolean get() = EfalNativeBridge.isRustReady()

    fun runtimeSummary(): String = EngineDiagnostics.getRuntimeSummary()

    /** Scores every input in one native call. */
    fun scoreAll(inputs: List<RankInput>): DoubleArray {
        val n = inputs.size
        if (n == 0) return DoubleArray(0)
        return EfalRanker.rankBatch(
            LongArray(n) { inputs[it].likes },
            LongArray(n) { inputs[it].comments },
            LongArray(n) { inputs[it].shares },
            DoubleArray(n) { inputs[it].watchRatio },
            BooleanArray(n) { inputs[it].verified },
            LongArray(n) { inputs[it].ageSeconds },
            DoubleArray(n) { inputs[it].affinity }
        )
    }

    private fun seenPenalty(postId: String): Double =
        if (cppReady && EfalNativeBridge.hasSeenPost(postId)) 0.65 else 1.0

    /** Feed order: highest score first, already-seen posts pushed down. */
    fun rankedIds(inputs: List<RankInput>): List<String> {
        val n = inputs.size
        if (n == 0) return emptyList()
        val scores = scoreAll(inputs)
        val penalties = DoubleArray(n) { seenPenalty(inputs[it].id) }
        return (0 until n)
            .sortedByDescending { scores[it] * penalties[it] }
            .map { inputs[it].id }
    }

    fun markSeen(postId: String) {
        if (cppReady) EfalNativeBridge.markPostSeen(postId)
    }

    /** Returns a verified cursor, or null when Rust is not loaded. Never a fake token. */
    fun cursorFor(postId: String): String? {
        if (!rustReady) return null
        val token = EfalNativeBridge.encodePaginationCursor(System.currentTimeMillis(), postId)
            ?: return null
        return if (EfalNativeBridge.verifyPaginationCursor(token)) token else null
    }

    /** Returns the post id inside a verified cursor, or null if the token is forged or invalid. */
    fun postIdFromCursor(token: String): String? {
        if (!rustReady) return null
        val id = EfalNativeBridge.decodeCursorPostId(token)
        return if (id.isNullOrEmpty()) null else id
    }

    fun canLike(lastLikeMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        !rustReady || EfalNativeBridge.validateActionBurst(lastLikeMs, nowMs, 180L)

    fun compactCount(count: Long): String = EngineDiagnostics.formatCountSafe(count)

    fun sanitizeHandle(raw: String): String = EngineDiagnostics.sanitizeHandleSafe(raw)

    fun gridTilePx(screenWidthPx: Int, columns: Int, gapPx: Int): Int =
        EngineDiagnostics.computeGridTilePxSafe(screenWidthPx, columns, gapPx)

    fun isValidComment(text: String, hasGif: Boolean): Boolean =
        EfalCommentBridge.isValidComment(text, hasGif)

    fun canSubmitComment(lastSubmitMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
        EfalCommentBridge.allowCommentSubmit(lastSubmitMs, nowMs)

    fun syncCommentNative(
        postId: String,
        commentId: String,
        likes: Long,
        repliesCount: Long,
        verified: Boolean,
        hasGif: Boolean = false,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        EfalCommentBridge.syncCommentMetadata(postId, commentId, likes, repliesCount, verified, hasGif, timestampMs)
    }

    fun toggleCommentLikeNative(targetId: String, currentLiked: Boolean, currentCount: Int): Pair<Boolean, Int> {
        val packed = EfalCommentBridge.toggleLikeSynced(targetId, currentLiked, currentCount)
        val liked = ((packed ushr 62) and 1L) == 1L
        val count = (packed and 0x3FFF_FFFF_FFFF_FFFFL).toInt()
        return liked to count
    }

    fun rankCommentIds(candidateIds: List<String>, nowMs: Long = System.currentTimeMillis()): List<String> =
        EfalCommentBridge.rankCommentIdsSafe(candidateIds, nowMs)
}
