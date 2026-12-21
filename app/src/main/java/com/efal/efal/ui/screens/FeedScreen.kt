package com.efal.efal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.efal.core.bridge.EfalNativeBridge
import com.efal.efal.R
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.StoryItem
import com.efal.efal.ui.theme.EfalColors

@Composable
fun FeedScreen(
    posts: List<FeedPost>,
    stories: List<StoryItem>,
    onSharePost: (FeedPost) -> Unit,
    modifier: Modifier = Modifier
) {
    val rankedPosts = remember(posts) {
        posts.sortedByDescending { post ->
            if (EfalNativeBridge.isEngineReady()) {
                EfalNativeBridge.computeFeedScore(
                    post.initialLikes.toLong(),
                    post.commentsCount.toLong(),
                    post.ageSeconds
                )
            } else {
                post.initialLikes.toDouble()
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(EfalColors.PrimaryBackground),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        item(key = "stories_tray") {
            StoriesTray(stories = stories)
            HorizontalDivider(thickness = 0.6.dp, color = EfalColors.SubtleDivider)
        }

        items(rankedPosts, key = { it.id }) { post ->
            FeedPostCard(post = post, onShareClick = { onSharePost(post) })
            HorizontalDivider(thickness = 0.6.dp, color = EfalColors.SubtleDivider)
        }
    }
}

@Composable
private fun StoriesTray(stories: List<StoryItem>) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(EfalColors.PrimaryBackground)
            .padding(vertical = 12.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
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
                                Modifier.border(1.2.dp, EfalColors.HairlineDivider, CircleShape)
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
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = story.username,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (story.seen) EfalColors.MutedText else EfalColors.PrimaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FeedPostCard(
    post: FeedPost,
    onShareClick: () -> Unit
) {
    var liked by remember { mutableStateOf(false) }
    val likeCount = if (liked) post.initialLikes + 1 else post.initialLikes

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EfalColors.PrimaryBackground)
            .padding(vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = post.avatarUrl,
                contentDescription = post.authorName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(EfalColors.SecondarySurface)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = post.authorName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (post.verified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_verified),
                            contentDescription = "Verified",
                            tint = Color.Unspecified,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = "${post.handle} · ${post.timeAgo}",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }

        if (post.caption.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = post.caption,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(14.dp))
                .background(EfalColors.SecondarySurface)
        ) {
            AsyncImage(
                model = post.mediaUrl,
                contentDescription = post.caption,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (post.isVideo) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    shape = CircleShape,
                    color = Color(0x990C1014)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_video_badge),
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier
                            .padding(6.dp)
                            .size(16.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { liked = !liked }
            ) {
                Icon(
                    painter = painterResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline),
                    contentDescription = stringResource(R.string.action_like),
                    tint = Color.Unspecified,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = pluralStringResource(R.plurals.likes_count, likeCount, likeCount),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        color = EfalColors.PrimaryText
                    )
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_comment),
                    contentDescription = stringResource(R.string.action_comment),
                    tint = EfalColors.PrimaryText,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = post.commentsCount.toString(),
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Icon(
                painter = painterResource(R.drawable.ic_share),
                contentDescription = stringResource(R.string.action_share),
                tint = EfalColors.PrimaryText,
                modifier = Modifier
                    .size(22.dp)
                    .clickable { onShareClick() }
            )
        }
    }
}
