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
            if (!isVideo || durationMs <= 0L) return ""
            val totalSec = durationMs / 1000L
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
        val items = ArrayList<GalleryMediaItem>(minOf(limit, 128))

        val collection: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Video.VideoColumns.DURATION,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DATE_ADDED
        )

        val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE}=? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE}=?"
        val selectionArgs = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()
        )
        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        try {
            resolver.query(collection, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val typeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
                val durCol = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                val wCol = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val hCol = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val dateCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)

                while (cursor.moveToNext() && items.size < limit) {
                    val id = cursor.getLong(idCol)
                    val mediaType = cursor.getInt(typeCol)
                    val isVideo = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO

                    val baseUri = if (isVideo) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    val contentUri = ContentUris.withAppendedId(baseUri, id)
                    val duration = if (durCol >= 0) cursor.getLong(durCol) else 0L
                    val width = if (wCol >= 0) cursor.getInt(wCol) else 1080
                    val height = if (hCol >= 0) cursor.getInt(hCol) else 1350
                    val dateAdded = if (dateCol >= 0) cursor.getLong(dateCol) else 0L

                    items.add(
                        GalleryMediaItem(
                            id = id,
                            uri = contentUri,
                            isVideo = isVideo,
                            durationMs = duration,
                            width = width,
                            height = height,
                            dateAddedSec = dateAdded
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        }
        items
    }
}
