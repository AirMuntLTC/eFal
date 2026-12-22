package com.efal.efal.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Immutable
data class GalleryMediaItem(
    val id: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long
) {
    val formattedDuration: String
        get() {
            if (!isVideo) return ""
            val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
            val mins = totalSec / 60L
            val secs = totalSec % 60L
            return String.format(Locale.US, "%d:%02d", mins, secs)
        }
}

object DeviceMediaRepository {

    suspend fun loadRecentMedia(
        context: Context,
        limit: Int = 300
    ): List<GalleryMediaItem> = withContext(Dispatchers.IO) {
        val resolver = context.applicationContext.contentResolver
        val combined = ArrayList<GalleryMediaItem>(minOf(limit, 160))

        val imageUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val videoUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val imageProjection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATE_ADDED
        )
        val videoProjection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT,
            MediaStore.Video.Media.DATE_ADDED
        )
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        try {
            resolver.query(imageUri, imageProjection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val wCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val dCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val id = cursor.getLong(idCol)
                    combined.add(
                        GalleryMediaItem(
                            id = id,
                            uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                            isVideo = false,
                            durationMs = 0L,
                            width = if (wCol >= 0) cursor.getInt(wCol) else 1080,
                            height = if (hCol >= 0) cursor.getInt(hCol) else 1350,
                            dateAddedSec = if (dCol >= 0) cursor.getLong(dCol) else 0L
                        )
                    )
                    count++
                }
            }
        } catch (_: SecurityException) {}

        try {
            resolver.query(videoUri, videoProjection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val wCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val dCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val id = cursor.getLong(idCol)
                    combined.add(
                        GalleryMediaItem(
                            id = -id - 1L,
                            uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id),
                            isVideo = true,
                            durationMs = if (durCol >= 0) cursor.getLong(durCol) else 0L,
                            width = if (wCol >= 0) cursor.getInt(wCol) else 1080,
                            height = if (hCol >= 0) cursor.getInt(hCol) else 1920,
                            dateAddedSec = if (dCol >= 0) cursor.getLong(dCol) else 0L
                        )
                    )
                    count++
                }
            }
        } catch (_: SecurityException) {}

        combined.sortByDescending { it.dateAddedSec }
        if (combined.size > limit) combined.subList(0, limit) else combined
    }
}
