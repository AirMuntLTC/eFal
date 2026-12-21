package com.efal.efal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.efal.core.bridge.EfalNativeBridge
import com.efal.core.bridge.EngineDiagnostics
import com.efal.efal.R
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.StoryItem
import com.efal.efal.ui.feed.CarouselPaginationDots
import com.efal.efal.ui.feed.InstagramPhotoCarousel
import com.efal.efal.ui.feed.InstagramVideoMedia
import com.efal.efal.ui.feed.rememberFeedVideoPlayerPool
import com.efal.efal.ui.theme.EfalColors

@Composable
fun FeedScreen(
    posts: List<FeedPost>,
    stories: List<StoryItem>,
    savedPostIds: Set<String>,
    onToggleSavePost: (String) -> Unit,
    onSharePost: (FeedPost) -> Unit,
    onMoreOptionsClick: (FeedPost) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val playerPool = rememberFeedVideoPlayerPool()

    val rankedPosts = remember(posts) {
        posts.sortedByDescending { post ->
            val seenPenalty = if (EfalNativeBridge.isCppReady() && EfalNativeBridge.hasSeenPost(post.id)) 0.65 else 1.0
            val score = EngineDiagnostics.rankPostSafe(
                post.initialLikes.toLong(),
                post.commentsCount.toLong(),
                (post.commentsCount / 2).toLong(),
                if (post.isVideo) 0.85 else 0.50,
                post.verified,
                post.ageSeconds
            )
            score * seenPenalty
        }
    }

    val activeVideoPostId by remember(rankedPosts) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportStart = layoutInfo.viewportStartOffset
            val viewportEnd = layoutInfo.viewportEndOffset
            var bestId: String? = null
            var bestFraction = 0f

            for (item in layoutInfo.visibleItemsInfo) {
                val keyStr = item.key as? String ?: continue
                val post = rankedPosts.find { it.id == keyStr } ?: continue
                if (item.size <= 0) continue
                val visibleTop = maxOf(item.offset, viewportStart)
                val visibleBottom = minOf(item.offset + item.size, viewportEnd)
                val visibleHeight = (visibleBottom - visibleTop).coerceAtLeast(0)
                val fraction = visibleHeight.toFloat() / item.size.toFloat()

                if (fraction >= 0.50f && EfalNativeBridge.isCppReady()) {
                    EfalNativeBridge.markPostSeen(post.id)
                }
                if (post.isVideo && fraction >= 0.55f && fraction > bestFraction) {
                    bestFraction = fraction
                    bestId = post.id
                }
            }
            bestId
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .background(EfalColors.PrimaryBackground),
        contentPadding = PaddingValues(bottom = 92.dp)
    ) {
        item(key = "stories_tray") {
            StoriesTray(stories = stories)
            HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)
        }

        items(rankedPosts, key = { it.id }) { post ->
            InstagramFeedPostItem(
                post = post,
                isBookmarked = savedPostIds.contains(post.id),
                isVideoVisible = post.isVideo && post.id == activeVideoPostId,
                playerPool = playerPool,
                onToggleBookmark = { onToggleSavePost(post.id) },
                onShareClick = {
                    EngineDiagnostics.createVerifiedCursor(post.id)
                    onSharePost(post)
                },
                onMoreClick = { onMoreOptionsClick(post) }
            )
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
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
        items(stories, key = { it.id }) { story ->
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
    playerPool: com.efal.efal.ui.feed.FeedVideoPlayerPool,
    onToggleBookmark: () -> Unit,
    onShareClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    var liked by remember(post.id) { mutableStateOf(false) }
    var lastLikeMs by remember(post.id) { mutableLongStateOf(0L) }
    val likeCount = if (liked) post.initialLikes + 1 else post.initialLikes
    val pagerState = rememberPagerState(pageCount = { maxOf(1, post.mediaUrls.size) })

    val toggleLikeSafe: (Boolean?) -> Unit = { forcedState ->
        val now = System.currentTimeMillis()
        val allowed = !EfalNativeBridge.isRustReady() ||
                EfalNativeBridge.validateActionBurst(lastLikeMs, now, 180L)
        if (allowed) {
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
        } else if (post.mediaUrls.isNotEmpty()) {
            InstagramPhotoCarousel(
                mediaUrls = post.mediaUrls,
                aspectRatio = post.aspectRatio,
                pagerState = pagerState,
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

                Row(verticalAlignment = Alignment.CenterVertically) {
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

            if (!post.isVideo && post.mediaUrls.size > 1) {
                CarouselPaginationDots(
                    totalPages = post.mediaUrls.size,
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
