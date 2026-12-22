package com.efal.efal.media

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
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

    private val queryCache = ConcurrentHashMap<String, List<GiphyGifItem>>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun fetchTrending(limit: Int = 24): List<GiphyGifItem> = withContext(Dispatchers.IO) {
        val cacheKey = "__trending__$limit"
        queryCache[cacheKey]?.let { if (it.isNotEmpty()) return@withContext it }

        val url = "$BASE_URL/trending?api_key=$API_KEY&limit=$limit&rating=pg-13"
        val items = executeQuery(url)
        if (items.isNotEmpty()) {
            queryCache[cacheKey] = items
        }
        items
    }

    suspend fun search(query: String, limit: Int = 24): List<GiphyGifItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext fetchTrending(limit)

        val cacheKey = "q:${clean.lowercase()}:$limit"
        queryCache[cacheKey]?.let { if (it.isNotEmpty()) return@withContext it }

        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "$BASE_URL/search?api_key=$API_KEY&q=$encoded&limit=$limit&rating=pg-13"
        val items = executeQuery(url)
        if (items.isNotEmpty()) {
            queryCache[cacheKey] = items
        }
        items
    }

    /**
     * Cache-first GIF preparation: returns the local cached .gif file URI immediately if present,
     * otherwise downloads the GIF bytes into cacheDir/efal_giphy_cache before sending.
     */
    suspend fun cacheGifBeforeSend(context: Context, item: GiphyGifItem): String = withContext(Dispatchers.IO) {
        val dir = File(context.applicationContext.cacheDir, "efal_giphy_cache").apply { mkdirs() }
        val safeId = item.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val targetFile = File(dir, "gif_$safeId.gif")

        if (targetFile.exists() && targetFile.length() > 128L) {
            return@withContext targetFile.toURI().toString()
        }

        val candidates = listOf(item.sendUrl, item.previewUrl).filter { it.isNotBlank() }
        for (sourceUrl in candidates) {
            try {
                val req = Request.Builder().url(sourceUrl).build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && bytes.size > 128) {
                            val tmp = File(dir, "tmp_${System.nanoTime()}.gif")
                            tmp.writeBytes(bytes)
                            if (targetFile.exists()) targetFile.delete()
                            tmp.renameTo(targetFile)
                            return@withContext targetFile.toURI().toString()
                        }
                    }
                }
            } catch (_: Exception) {
                // Fall back to next rendition or remote URL if offline
            }
        }
        item.sendUrl.ifBlank { item.previewUrl }
    }

    private fun executeQuery(url: String): List<GiphyGifItem> {
        return try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val raw = resp.body?.string() ?: return emptyList()
                parseGiphyResponse(raw)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseGiphyResponse(jsonText: String): List<GiphyGifItem> {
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

            out.add(
                GiphyGifItem(
                    id = id,
                    title = title,
                    previewUrl = previewUrl,
                    sendUrl = sendUrl,
                    aspectRatio = ratio
                )
            )
        }
        return out
    }
}
