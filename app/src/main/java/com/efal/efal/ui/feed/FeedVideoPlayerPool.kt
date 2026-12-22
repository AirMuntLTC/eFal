package com.efal.efal.ui.feed

import android.content.Context
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File

@OptIn(UnstableApi::class)
object FeedVideoCache {
    @Volatile
    private var cache: SimpleCache? = null

    fun get(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: SimpleCache(
                File(context.applicationContext.cacheDir, "efal_video_cache"),
                LeastRecentlyUsedCacheEvictor(120L * 1024L * 1024L),
                StandaloneDatabaseProvider(context.applicationContext)
            ).also { cache = it }
        }
    }
}

@OptIn(UnstableApi::class)
class FeedVideoPlayerPool(context: Context) {
    private val appContext = context.applicationContext
    private val mediaSourceFactory: DefaultMediaSourceFactory
    private val players: List<ExoPlayer>

    private var activePostId: String? = null
    private var attachedTextureView: TextureView? = null
    private var standbyPostId: String? = null
    private var standbyUrl: String? = null

    private var activeIndex by mutableIntStateOf(0)

    var isFeedMuted by mutableStateOf(true)
        private set

    init {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
        val upstreamFactory = DefaultDataSource.Factory(appContext, httpFactory)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(FeedVideoCache.get(appContext))
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        mediaSourceFactory = DefaultMediaSourceFactory(cacheFactory)

        // Tuned for instant 400ms startup and low RAM footprint on 4GB devices
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                1_500, // minBufferMs
                6_000, // maxBufferMs
                400,   // bufferForPlaybackMs
                800    // bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(12 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        players = List(2) {
            ExoPlayer.Builder(appContext)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                    volume = 0f
                }
        }
    }

    val currentPlayer: ExoPlayer
        get() = players[activeIndex]

    private val standbyPlayer: ExoPlayer
        get() = players[1 - activeIndex]

    fun toggleGlobalMute() {
        isFeedMuted = !isFeedMuted
        val targetVolume = if (isFeedMuted) 0f else 1f
        players.forEach { it.volume = targetVolume }
    }

    fun attachAndPlay(postId: String, videoUrl: String, textureView: TextureView) {
        if (activePostId == postId && attachedTextureView === textureView) {
            if (!currentPlayer.isPlaying) currentPlayer.play()
            return
        }

        val outgoing = currentPlayer
        outgoing.pause()
        outgoing.clearVideoTextureView(attachedTextureView)

        val target: ExoPlayer
        if (standbyPostId == postId && standbyUrl == videoUrl) {
            activeIndex = 1 - activeIndex
            target = currentPlayer
            outgoing.stop()
            outgoing.clearMediaItems()
            standbyPostId = null
            standbyUrl = null
        } else {
            target = outgoing
            target.setMediaItem(MediaItem.fromUri(videoUrl))
            target.prepare()
        }

        activePostId = postId
        attachedTextureView = textureView
        target.volume = if (isFeedMuted) 0f else 1f
        target.setVideoTextureView(textureView)
        target.playWhenReady = true
    }

    fun prebufferNext(postId: String, videoUrl: String) {
        if (postId == activePostId) return
        if (standbyPostId == postId && standbyUrl == videoUrl) return

        VideoPrefetchService.prefetchVideoHead(appContext, videoUrl)

        val standby = standbyPlayer
        standby.playWhenReady = false
        standby.setMediaItem(MediaItem.fromUri(videoUrl))
        standby.prepare()
        standbyPostId = postId
        standbyUrl = videoUrl
    }

    fun detach(postId: String, textureView: TextureView) {
        if (activePostId == postId) {
            currentPlayer.pause()
            currentPlayer.clearVideoTextureView(textureView)
            if (attachedTextureView === textureView) {
                attachedTextureView = null
            }
            activePostId = null
        }
    }

    fun pauseAll() {
        players.forEach { it.pause() }
    }

    fun resumeActive() {
        if (activePostId != null && attachedTextureView != null) {
            currentPlayer.play()
        }
    }

    fun release() {
        players.forEach { player ->
            player.clearVideoTextureView(attachedTextureView)
            player.release()
        }
        attachedTextureView = null
        activePostId = null
        standbyPostId = null
        standbyUrl = null
    }
}

@Composable
fun rememberFeedVideoPlayerPool(): FeedVideoPlayerPool {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pool = remember(context) { FeedVideoPlayerPool(context) }

    DisposableEffect(lifecycleOwner, pool) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> pool.pauseAll()
                Lifecycle.Event.ON_RESUME -> pool.resumeActive()
                Lifecycle.Event.ON_DESTROY -> pool.release()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            pool.release()
        }
    }
    return pool
}
