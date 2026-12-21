package com.efal.efal.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.efal.core.bridge.DirectBufferPool
import com.efal.core.bridge.EfalNativeBridge
import com.efal.core.bridge.NativeTaskDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

data class ProcessedPhotoResult(
    val outputFile: File,
    val widthPx: Int,
    val heightPx: Int,
    val clampedAspectRatio: Float,
    val blurPreviewBitmap: Bitmap?
)

data class ProcessedVideoPosterResult(
    val posterFile: File,
    val widthPx: Int,
    val heightPx: Int,
    val clampedAspectRatio: Float,
    val durationMs: Long
)

/**
 * Processes gallery photos and video keyframes off the main thread using
 * DirectBufferPool slabs and C++20 NEON bilinear downsampling + 3x3 box blur.
 */
object MediaUploadProcessor {

    private const val MAX_TARGET_WIDTH = 1080
    private const val WEBP_QUALITY = 84

    suspend fun processPhotoForUpload(
        context: Context,
        sourceUri: Uri
    ): ProcessedPhotoResult? = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        if (rawW <= 0 || rawH <= 0) return@withContext null

        val aspectRatio = if (EfalNativeBridge.isCppReady()) {
            EfalNativeBridge.clampMediaAspectRatio(rawW, rawH)
        } else {
            (rawW.toFloat() / rawH.toFloat()).coerceIn(0.8f, 1.91f)
        }

        val targetW = minOf(rawW, MAX_TARGET_WIDTH)
        val targetH = if (EfalNativeBridge.isCppReady()) {
            EfalNativeBridge.computeOptimalDecodeHeight(targetW, aspectRatio)
        } else {
            (targetW / aspectRatio).roundToInt().coerceAtLeast(1)
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(rawW, rawH, targetW, targetH)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val srcW = decoded.width
        val srcH = decoded.height
        val srcBytes = srcW * srcH * 4
        val dstBytes = targetW * targetH * 4

        var srcSlab: ByteBuffer? = null
        var dstSlab: ByteBuffer? = null
        var blurSlab: ByteBuffer? = null

        try {
            val finalBitmap: Bitmap
            val blurBitmap: Bitmap?

            if (EfalNativeBridge.isCppReady() && srcBytes <= DirectBufferPool.TIER_8MB && dstBytes <= DirectBufferPool.TIER_8MB) {
                srcSlab = DirectBufferPool.acquire(srcBytes)
                dstSlab = DirectBufferPool.acquire(dstBytes)
                decoded.copyPixelsToBuffer(srcSlab)
                srcSlab.rewind()

                val resizedOk = NativeTaskDispatcher.downsampleRgbaAsync(
                    srcSlab, srcW, srcH, dstSlab, targetW, targetH
                ).get(3, TimeUnit.SECONDS)

                if (resizedOk) {
                    dstSlab.position(0).limit(dstBytes)
                    finalBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).apply {
                        copyPixelsFromBuffer(dstSlab)
                    }

                    // Generate 32px wide progressive BlurHash preview in C++ NEON
                    val blurW = 32
                    val blurH = max(16, (blurW / aspectRatio).roundToInt())
                    val blurBytes = blurW * blurH * 4
                    blurSlab = DirectBufferPool.acquire(blurBytes)
                    srcSlab.rewind()
                    val blurOk = NativeTaskDispatcher.blurHashPreviewAsync(
                        srcSlab, srcW, srcH, blurSlab, blurW, blurH
                    ).get(2, TimeUnit.SECONDS)

                    blurBitmap = if (blurOk) {
                        blurSlab.position(0).limit(blurBytes)
                        Bitmap.createBitmap(blurW, blurH, Bitmap.Config.ARGB_8888).apply {
                            copyPixelsFromBuffer(blurSlab)
                        }
                    } else null
                } else {
                    finalBitmap = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                    blurBitmap = null
                }
            } else {
                finalBitmap = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                blurBitmap = null
            }

            if (finalBitmap !== decoded) {
                decoded.recycle()
            }

            val outDir = File(context.applicationContext.cacheDir, "efal_processed_media").apply { mkdirs() }
            val outFile = File(outDir, "photo_${System.currentTimeMillis()}.webp")
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            FileOutputStream(outFile).use { fos ->
                finalBitmap.compress(format, WEBP_QUALITY, fos)
            }
            finalBitmap.recycle()

            ProcessedPhotoResult(
                outputFile = outFile,
                widthPx = targetW,
                heightPx = targetH,
                clampedAspectRatio = aspectRatio,
                blurPreviewBitmap = blurBitmap
            )
        } finally {
            DirectBufferPool.release(srcSlab)
            DirectBufferPool.release(dstSlab)
            DirectBufferPool.release(blurSlab)
        }
    }

    suspend fun extractVideoPosterFrame(
        context: Context,
        videoUri: Uri
    ): ProcessedVideoPosterResult? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context.applicationContext, videoUri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@withContext null

            val aspectRatio = if (EfalNativeBridge.isCppReady()) {
                EfalNativeBridge.clampMediaAspectRatio(frame.width, frame.height)
            } else {
                (frame.width.toFloat() / frame.height.toFloat()).coerceIn(0.8f, 1.91f)
            }

            val targetW = minOf(frame.width, MAX_TARGET_WIDTH)
            val targetH = if (EfalNativeBridge.isCppReady()) {
                EfalNativeBridge.computeOptimalDecodeHeight(targetW, aspectRatio)
            } else {
                (targetW / aspectRatio).roundToInt().coerceAtLeast(1)
            }

            val scaled = if (frame.width != targetW || frame.height != targetH) {
                Bitmap.createScaledBitmap(frame, targetW, targetH, true).also { frame.recycle() }
            } else {
                frame
            }

            val outDir = File(context.applicationContext.cacheDir, "efal_processed_media").apply { mkdirs() }
            val posterFile = File(outDir, "poster_${System.currentTimeMillis()}.jpg")
            FileOutputStream(posterFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            scaled.recycle()

            ProcessedVideoPosterResult(
                posterFile = posterFile,
                widthPx = targetW,
                heightPx = targetH,
                clampedAspectRatio = aspectRatio,
                durationMs = durationMs
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun calculateInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (rawH > reqH || rawW > reqW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return max(1, inSampleSize)
    }
}
