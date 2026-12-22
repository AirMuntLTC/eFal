package com.efal.efal.media

import android.content.Context
import androidx.compose.runtime.Immutable
import com.efal.core.bridge.EfalCommentBridge
import com.efal.core.bridge.LocalOfflineCacheStore
import com.efal.core.bridge.NativeTaskDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

@Immutable
data class GiphyGifItem(
    val id: String,
    val title: String,
    val previewUrl: String,
    val sendUrl: String,
    val aspectRatio: Float
)

object GiphyRepository {
    private const val API_KEY = "RTUwFs8WOiFqRq0K9UBkWS0OlUy3tVza"
    private const val BASE_URL = "https://giphy.com"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun jsonCacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, "efal_giphy_json")

    private fun binaryCacheDir(context: Context): File =
        File(context.applicationContext.cacheDir, "efal_giphy_cache").apply { mkdirs() }

    /**
     * Cache-first trending GIFs: returns local disk/memory cached JSON immediately if available,
     * and refreshes from GIPHY API in the background or when cache is empty.
     */
    suspend fun fetchTrending(context: Context, limit: Int = 24): List<GiphyGifItem> = withContext(Dispatchers.IO) {
        val dir = jsonCacheDir(context)
        val cacheKey = "trending_$limit"
        val cachedJson = LocalOfflineCacheStore.readCacheFirst(dir, "giphy", cacheKey)
        if (!cachedJson.isNullOrBlank()) {
            val cachedItems = parseGiphyResponse(cachedJson)
            if (cachedItems.isNotEmpty()) {
                warmGifBinaries(context, cachedItems.take(9))
                NativeTaskDispatcher.execute {
                    val fresh = fetchRaw("$BASE_URL/trending?api_key=$API_KEY&limit=$limit&rating=pg-13")
                    if (!fresh.isNullOrBlank() && parseGiphyResponse(fresh).isNotEmpty()) {
                        LocalOfflineCacheStore.writeCacheAsync(dir, "giphy", cacheKey, fresh)
                    }
                }
                return@withContext cachedItems
            }
        }

        val raw = fetchRaw("$BASE_URL/trending?api_key=$API_KEY&limit=$limit&rating=pg-13") ?: return@withContext emptyList()
        val parsed = parseGiphyResponse(raw)
        if (parsed.isNotEmpty()) {
            LocalOfflineCacheStore.writeCacheAsync(dir, "giphy", cacheKey, raw)
            warmGifBinaries(context, parsed.take(9))
        }
        parsed
    }

    suspend fun search(context: Context, query: String, limit: Int = 24): List<GiphyGifItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext fetchTrending(context, limit)

        val dir = jsonCacheDir(context)
        val cacheKey = "q:${clean.lowercase()}:$limit"
        val cachedJson = LocalOfflineCacheStore.readCacheFirst(dir, "giphy", cacheKey)
        if (!cachedJson.isNullOrBlank()) {
            val cachedItems = parseGiphyResponse(cachedJson)
            if (cachedItems.isNotEmpty()) {
                warmGifBinaries(context, cachedItems.take(6))
                return@withContext cachedItems
            }
        }

        val encoded = URLEncoder.encode(clean, "UTF-8")
        val raw = fetchRaw("$BASE_URL/search?api_key=$API_KEY&q=$encoded&limit=$limit&rating=pg-13") ?: return@withContext emptyList()
        val parsed = parseGiphyResponse(raw)
        if (parsed.isNotEmpty()) {
            LocalOfflineCacheStore.writeCacheAsync(dir, "giphy", cacheKey, raw)
            warmGifBinaries(context, parsed.take(6))
        }
        parsed
    }

    fun resolveLocalCachedUri(context: Context, gifId: String): String? {
        val file = gifFileFor(context, gifId)
        return if (file.exists() && file.length() > 128L) {
            EfalCommentBridge.registerCachedGif(gifId)
            file.toURI().toString()
        } else {
            null
        }
    }

    suspend fun cacheGifBeforeSend(context: Context, item: GiphyGifItem): String = withContext(Dispatchers.IO) {
        resolveLocalCachedUri(context, item.id)?.let { return@withContext it }

        val targetFile = gifFileFor(context, item.id)
        val candidates = listOf(item.sendUrl, item.previewUrl).filter { it.isNotBlank() }
        for (sourceUrl in candidates) {
            if (downloadToFile(sourceUrl, targetFile)) {
                EfalCommentBridge.registerCachedGif(item.id)
                return@withContext targetFile.toURI().toString()
            }
        }
        item.sendUrl.ifBlank { item.previewUrl }
    }

    private fun warmGifBinaries(context: Context, items: List<GiphyGifItem>) {
        val appCtx = context.applicationContext
        for (item in items) {
            if (EfalCommentBridge.isGifCachedNative(item.id)) continue
            val target = gifFileFor(appCtx, item.id)
            if (target.exists() && target.length() > 128L) {
                EfalCommentBridge.registerCachedGif(item.id)
                continue
            }
            NativeTaskDispatcher.execute {
                val url = item.sendUrl.ifBlank { item.previewUrl }
                if (url.isNotBlank() && downloadToFile(url, target)) {
                    EfalCommentBridge.registerCachedGif(item.id)
                }
            }
        }
    }

    private fun gifFileFor(context: Context, gifId: String): File {
        val safeHex = EfalCommentBridge.fastCacheKeyHex(gifId)
        return File(binaryCacheDir(context), "gif_$safeHex.gif")
    }

    private fun downloadToFile(url: String, targetFile: File): Boolean {
        return try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return false
                val bytes = resp.body?.bytes() ?: return false
                if (bytes.size <= 128) return false
                val tmp = File(targetFile.parentFile, "tmp_${System.nanoTime()}.gif")
                tmp.writeBytes(bytes)
                if (targetFile.exists()) targetFile.delete()
                tmp.renameTo(targetFile)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchRaw(url: String): String? {
        return try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseGiphyResponse(jsonText: String): List<GiphyGifItem> {
        return try {
            val root = JSONObject(jsonText)
            val data = root.optJSONArray("data") ?: return emptyList()
            val out = ArrayList<GiphyGifItem>(data.length())

            for (i in 0 until data.length()) {
                val obj = data.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = obj.optString("title").ifBlank { "GIF" }
                val images = obj.optJSONObject("images") ?: continue

                val fixedWidthSmall = images.optJSONObject("fixed_width_small")
                val fixedWidth = images.optJSONObject("fixed_width")
                val downsized = images.optJSONObject("downsized")
                val original = images.optJSONObject("original")

                val previewUrl = fixedWidthSmall?.optString("url").takeUnless { it.isNullOrBlank() }
                    ?: fixedWidth?.optString("url").takeUnless { it.isNullOrBlank() }
                    ?: downsized?.optString("url").takeUnless { it.isNullOrBlank() }
                    ?: continue

                val sendUrl = fixedWidth?.optString("url").takeUnless { it.isNullOrBlank() }
                    ?: downsized?.optString("url").takeUnless { it.isNullOrBlank() }
                    ?: original?.optString("url").takeUnless { it.isNullOrBlank() }
                    ?: previewUrl

                val w = (fixedWidth?.optString("width")?.toFloatOrNull() ?: 200f).coerceAtLeast(1f)
                val h = (fixedWidth?.optString("height")?.toFloatOrNull() ?: 200f).coerceAtLeast(1f)
                val ratio = (w / h).coerceIn(0.65f, 1.8f)

                out.add(GiphyGifItem(id, title, previewUrl, sendUrl, ratio))
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }
}
