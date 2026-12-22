package com.efal.efal

import android.app.Application
import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.bitmapConfig
import android.os.Build
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.video.VideoFrameDecoder
import com.efal.core.bridge.DirectBufferPool
import com.efal.core.bridge.EfalNativeBridge
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.util.concurrent.TimeUnit

class EfalApplication : Application(), SingletonImageLoader.Factory {

    private val sharedHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(MAX_IDLE_CONNECTIONS, 5, TimeUnit.MINUTES))
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        warmNativeEnginesOnBackground()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, MEMORY_CACHE_PERCENT)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve(IMAGE_CACHE_DIR).toOkioPath())
                    .maxSizeBytes(DISK_CACHE_BYTES)
                    .build()
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { sharedHttpClient }))
                add(VideoFrameDecoder.Factory())
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .build()
    }

    private fun warmNativeEnginesOnBackground() {
        Thread({
            EfalNativeBridge.isEngineReady()
            val warm = DirectBufferPool.acquire(DirectBufferPool.TIER_4MB)
            DirectBufferPool.release(warm)
        }, "efal-warmup").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY
            start()
        }
    }

    private companion object {
        const val MEMORY_CACHE_PERCENT = 0.15
        const val DISK_CACHE_BYTES = 150L * 1024L * 1024L
        const val IMAGE_CACHE_DIR = "efal_image_cache"
        const val MAX_IDLE_CONNECTIONS = 8
    }
}
