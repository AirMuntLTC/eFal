package com.efal.efal.ui.feed

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Collections

/**
 * Pre-downloads the first 512 KB (moov atom + initial keyframes) of upcoming
 * feed videos into FeedVideoCache on IO threads so playback starts in <50ms.
 */
@OptIn(UnstableApi::class)
object VideoPrefetchService {

    private const val PREFETCH_BYTES = 512L * 1024L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefetchedUrls = Collections.synchronizedSet(HashSet<String>())
    private val activeJobs = Collections.synchronizedMap(HashMap<String, Job>())

    fun prefetchVideoHead(context: Context, videoUrl: String) {
        if (videoUrl.isBlank() || prefetchedUrls.contains(videoUrl)) return
        if (activeJobs.containsKey(videoUrl)) return

        val appContext = context.applicationContext
        val job = scope.launch {
            try {
                val httpFactory = DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(8_000)
                    .setReadTimeoutMs(10_000)

                val cacheDataSource = CacheDataSource.Factory()
                    .setCache(FeedVideoCache.get(appContext))
                    .setUpstreamDataSourceFactory(httpFactory)
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                    .createDataSource()

                val dataSpec = DataSpec.Builder()
                    .setUri(Uri.parse(videoUrl))
                    .setPosition(0L)
                    .setLength(PREFETCH_BYTES)
                    .build()

                val writer = CacheWriter(cacheDataSource, dataSpec, null, null)
                writer.cache()
                prefetchedUrls.add(videoUrl)
            } catch (_: Exception) {
                // Network hiccup during background prefetch is harmless
            } finally {
                activeJobs.remove(videoUrl)
            }
        }
        activeJobs[videoUrl] = job
    }
}
