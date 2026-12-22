package com.efal.efal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.efal.efal.R
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.StoryItem
import com.efal.efal.engine.EfalEngine
import com.efal.efal.ui.feed.CarouselPaginationDots
import com.efal.efal.ui.feed.FeedImagePrefetcher
import com.efal.efal.ui.feed.FeedVideoPlayerPool
import com.efal.efal.ui.feed.InstagramMediaCarousel
import com.efal.efal.ui.feed.InstagramVideoMedia
import com.efal.efal.ui.theme.EfalColors
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun FeedScreen(
    rankedPosts: List<FeedPost>,
    stories: List<StoryItem>,
    savedPostIds: Set<String>,
    onToggleSavePost: (String) -> Unit,
    onCommentClick: (FeedPost) -> Unit,
    onSharePost: (FeedPost) -> Unit,
    onMoreOptionsClick: (FeedPost) -> Unit,
    onPostVisible: (String) -> Unit,
    listState: LazyListState,
    playerPool: FeedVideoPlayerPool,
    modifier: Modifier = Modifier
) {
    val postsById = remember(rankedPosts) { rankedPosts.associateBy { it.id } }
    val currentOnPostVisible by rememberUpdatedState(onPostVisible)

    FeedImagePrefetcher(listState = listState, posts = rankedPosts)

    val activeVideoPostId by remember(postsById) {
        derivedStateOf { findActiveVideoPostId(listState, postsById) }
    }

    LaunchedEffect(postsById) {
        snapshotFlow { visiblePostIds(listState, postsById) }
            .distinctUntilChanged()
            .collect { ids -> ids.forEach { currentOnPostVisible(it) } }
    }

    LaunchedEffect(activeVideoPostId, rankedPosts) {
        val next = nextVideoAfter(rankedPosts, activeVideoPostId)
        if (next != null) {
            playerPool.prebufferNext(next.id, next.mediaUrls.first())
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(EfalColors.PrimaryBackground),
        contentPadding = PaddingValues(bottom = 92.dp)
    ) {
        item(key = "stories_tray", contentType = "stories_tray") {
            StoriesTray(stories = stories)
            HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)
        }

        items(
            items = rankedPosts,
            key = { it.id },
            contentType = { if (it.isVideo) "video_post" else "photo_post" }
        ) { post ->
            InstagramFeedPostItem(
                post = post,
                isBookmarked = savedPostIds.contains(post.id),
                isVideoVisible = post.isVideo && post.id == activeVideoPostId,
                playerPool = playerPool,
                onToggleBookmark = { onToggleSavePost(post.id) },
                onCommentClick = { onCommentClick(post) },
                onShareClick = { onSharePost(post) },
                onMoreClick = { onMoreOptionsClick(post) }
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

private fun visibleFractions(state: LazyListState): List<Pair<String, Float>> {
    val info = state.layoutInfo
    val viewportStart = info.viewportStartOffset
    val viewportEnd = info.viewportEndOffset
    val result = ArrayList<Pair<String, Float>>(info.visibleItemsInfo.size)
    for (item in info.visibleItemsInfo) {
        val key = item.key as? String ?: continue
        if (item.size <= 0) continue
        val visible = (minOf(item.offset + item.size, viewportEnd) - maxOf(item.offset, viewportStart))
            .coerceAtLeast(0)
        result += key to visible.toFloat() / item.size.toFloat()
    }
    return result
}

private fun visiblePostIds(state: LazyListState, postsById: Map<String, FeedPost>): List<String> =
    visibleFractions(state)
        .filter { (id, fraction) -> fraction >= 0.5f && postsById.containsKey(id) }
        .map { it.first }

private fun findActiveVideoPostId(state: LazyListState, postsById: Map<String, FeedPost>): String? {
    var bestId: String? = null
    var bestFraction = 0f
    for ((id, fraction) in visibleFractions(state)) {
        val post = postsById[id] ?: continue
        if (post.isVideo && fraction >= 0.55f && fraction > bestFraction) {
            bestFraction = fraction
            bestId = id
        }
    }
    return bestId
}

private fun nextVideoAfter(posts: List<FeedPost>, activeId: String?): FeedPost? {
    val start = if (activeId == null) 0 else posts.indexOfFirst { it.id == activeId } + 1
    for (i in start.coerceAtLeast(0) until posts.size) {
        val post = posts[i]
        if (post.isVideo && post.id != activeId && post.mediaUrls.isNotEmpty()) return post
    }
    return null
}

@Composable
private fun StoriesTray(stories: List<StoryItem>) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(EfalColors.PrimaryBackground)
            .padding(vertical = 10.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(stories, key = { it.id }, contentType = { "story_bubble" }) { story ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(68.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .then(
                            if (!story.seen) {
                                Modifier.border(2.2.dp, EfalColors.StoryRingGradient, CircleShape)
                            } else {
                                Modifier.border(1.0.dp, EfalColors.HairlineDivider, CircleShape)
                            }
                        )
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = story.avatarUrl,
                        contentDescription = story.username,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(EfalColors.SecondarySurface)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = story.username,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (story.seen) EfalColors.SecondaryText else EfalColors.PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun InstagramFeedPostItem(
    post: FeedPost,
    isBookmarked: Boolean,
    isVideoVisible: Boolean,
    playerPool: FeedVideoPlayerPool,
    onToggleBookmark: () -> Unit,
    onCommentClick: () -> Unit,
    onShareClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    var liked by remember(post.id) { mutableStateOf(false) }
    var lastLikeMs by remember(post.id) { mutableLongStateOf(0L) }
    val likeCount = if (liked) post.initialLikes + 1 else post.initialLikes
    val pagerState = rememberPagerState(pageCount = { maxOf(1, post.resolvedMedia.size) })

    val toggleLikeSafe: (Boolean?) -> Unit = { forcedState ->
        val now = System.currentTimeMillis()
        if (EfalEngine.canLike(lastLikeMs, now)) {
            lastLikeMs = now
            liked = forcedState ?: !liked
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EfalColors.PrimaryBackground)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = post.avatarUrl,
                contentDescription = post.authorName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(EfalColors.SecondarySurface)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = post.handle.removePrefix("@"),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (post.verified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_verified),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = post.timeAgo,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_more_horiz),
                contentDescription = null,
                tint = EfalColors.PrimaryText,
                modifier = Modifier
                    .size(22.dp)
                    .clickable(onClick = onMoreClick)
            )
        }

        if (post.isVideo && post.mediaUrls.isNotEmpty()) {
            InstagramVideoMedia(
                postId = post.id,
                videoUrl = post.mediaUrls.first(),
                thumbnailUrl = post.mediaUrls.getOrNull(1) ?: post.avatarUrl,
                aspectRatio = post.aspectRatio,
                isCurrentlyVisible = isVideoVisible,
                playerPool = playerPool,
                onDoubleTapLike = { toggleLikeSafe(true) }
            )
        } else if (post.resolvedMedia.isNotEmpty()) {
            InstagramMediaCarousel(
                postId = post.id,
                mediaItems = post.resolvedMedia,
                aspectRatio = post.aspectRatio,
                pagerState = pagerState,
                isPostVisible = isVideoVisible,
                playerPool = playerPool,
                onDoubleTapLike = { toggleLikeSafe(true) }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { toggleLikeSafe(null) }
                    )
                ) {
                    Icon(
                        painter = painterResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline),
                        contentDescription = stringResource(R.string.action_like),
                        tint = Color.Unspecified,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = likeCount.toString(),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onCommentClick
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_comment),
                        contentDescription = stringResource(R.string.action_comment),
                        tint = EfalColors.PrimaryText,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = post.commentsCount.toString(),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = stringResource(R.string.action_share),
                    tint = EfalColors.PrimaryText,
                    modifier = Modifier
                        .size(24.dp)
                        .clickable(onClick = onShareClick)
                )
            }

            if (!post.isVideo && post.resolvedMedia.size > 1) {
                CarouselPaginationDots(
                    totalPages = post.resolvedMedia.size,
                    currentPage = pagerState.currentPage,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Icon(
                painter = painterResource(
                    if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline
                ),
                contentDescription = null,
                tint = EfalColors.PrimaryText,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(24.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleBookmark
                    )
            )
        }

        if (post.caption.isNotBlank()) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = EfalColors.PrimaryText)) {
                        append(post.handle.removePrefix("@"))
                        append(" ")
                    }
                    append(post.caption)
                },
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}
