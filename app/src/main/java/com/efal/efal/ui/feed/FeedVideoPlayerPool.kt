package com.efal.efal.ui.feed

import android.content.Context
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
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
                LeastRecentlyUsedCacheEvictor(100L * 1024L * 1024L),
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
    private var activePlayerIndex = 0
    private var attachedTextureView: TextureView? = null

    var isFeedMuted by mutableStateOf(true)
        private set

    init {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
        val cacheFactory = CacheDataSource.Factory()
            .setCache(FeedVideoCache.get(appContext))
            .setUpstreamDataSourceFactory(httpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        mediaSourceFactory = DefaultMediaSourceFactory(cacheFactory)

        players = List(2) {
            ExoPlayer.Builder(appContext)
                .setMediaSourceFactory(mediaSourceFactory)
                .build()
                .apply {
                    repeatMode = Player.REPEAT_MODE_ONE
                    volume = 0f
                }
        }
    }

    val currentPlayer: ExoPlayer
        get() = players[activePlayerIndex]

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

        // Detach previous surface safely
        currentPlayer.pause()
        currentPlayer.clearVideoTextureView(attachedTextureView)

        activePostId = postId
        attachedTextureView = textureView
        val player = currentPlayer
        player.volume = if (isFeedMuted) 0f else 1f
        player.setVideoTextureView(textureView)
        player.setMediaItem(MediaItem.fromUri(videoUrl))
        player.prepare()
        player.playWhenReady = true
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
