package com.efal.efal.ui.feed

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.request.Disposable
import coil3.request.ImageRequest
import coil3.size.Size
import com.efal.core.bridge.EfalNativeBridge
import com.efal.efal.data.model.FeedPost
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

/** The stories tray is item 0 in the feed's LazyColumn, so post indices are shifted by one. */
private const val POST_INDEX_OFFSET = 1
private const val PREFETCH_FROM = 3
private const val PREFETCH_TO = 5
private const val KEEP_BEHIND = 2

private class InFlight(val index: Int, val disposable: Disposable)

/**
 * Pre-decodes images 3 to 5 posts below the last visible post into Coil's memory cache,
 * at the exact pixel size the feed will draw. Requests that scroll too far away are cancelled.
 */
@Composable
fun FeedImagePrefetcher(listState: LazyListState, posts: List<FeedPost>) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val widthPx = with(density) { screenWidthDp.dp.roundToPx() }
    val loader = SingletonImageLoader.get(context)

    LaunchedEffect(posts, widthPx) {
        if (widthPx <= 0 || posts.isEmpty()) return@LaunchedEffect
        val inFlight = HashMap<String, InFlight>()
        try {
            snapshotFlow { visibleWindow(listState) }
                .distinctUntilChanged()
                .collect { window ->
                    if (window == null) return@collect
                    val (firstPost, lastPost) = window

                    val last = minOf(lastPost + PREFETCH_TO, posts.lastIndex)
                    for (i in (lastPost + PREFETCH_FROM)..last) {
                        val post = posts[i]
                        val url = prefetchUrl(post) ?: continue
                        if (inFlight.containsKey(url)) continue
                        val request = ImageRequest.Builder(context)
                            .data(url)
                            .size(Size(widthPx, targetHeightPx(post, widthPx)))
                            .build()
                        inFlight[url] = InFlight(i, loader.enqueue(request))
                    }

                    val iterator = inFlight.entries.iterator()
                    while (iterator.hasNext()) {
                        val entry = iterator.next()
                        val index = entry.value.index
                        if (index < firstPost - KEEP_BEHIND || index > lastPost + PREFETCH_TO) {
                            entry.value.disposable.dispose()
                            iterator.remove()
                        }
                    }
                }
        } finally {
            inFlight.values.forEach { it.disposable.dispose() }
        }
    }
}

/** Returns the first and last visible post indices, or null if no post is visible. */
private fun visibleWindow(state: LazyListState): Pair<Int, Int>? {
    val visible = state.layoutInfo.visibleItemsInfo
    if (visible.isEmpty()) return null
    val first = (visible.first().index - POST_INDEX_OFFSET).coerceAtLeast(0)
    val last = (visible.last().index - POST_INDEX_OFFSET).coerceAtLeast(0)
    return first to last
}

/** Videos prefetch their thumbnail, matching what InstagramVideoMedia shows before the first frame. */
private fun prefetchUrl(post: FeedPost): String? =
    if (post.isVideo) {
        post.mediaUrls.getOrNull(1) ?: post.avatarUrl.takeIf { it.isNotBlank() }
    } else {
        post.mediaUrls.firstOrNull()
    }

private fun targetHeightPx(post: FeedPost, widthPx: Int): Int {
    val ratio = post.aspectRatio.coerceIn(0.8f, 1.91f)
    return if (EfalNativeBridge.isCppReady()) {
        EfalNativeBridge.computeOptimalDecodeHeight(widthPx, ratio)
    } else {
        (widthPx / ratio).roundToInt().coerceAtLeast(1)
    }
}
