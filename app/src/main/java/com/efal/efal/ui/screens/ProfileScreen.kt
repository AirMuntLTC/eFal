package com.efal.efal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import com.efal.core.bridge.EngineDiagnostics
import com.efal.efal.R
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.UserProfile
import com.efal.efal.ui.components.EfalBottomSheet
import com.efal.efal.ui.components.UserAvatarCircle
import com.efal.efal.ui.theme.EfalColors

@Composable
fun ProfileScreen(
    profile: UserProfile,
    userPosts: List<FeedPost>,
    savedPosts: List<FeedPost>,
    onEditProfileClick: () -> Unit,
    onTileClick: (FeedPost) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Posts, 1 = Saved
    val context = LocalContext.current
    val density = LocalDensity.current
    val screenWidthPx = with(density) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
    val gapPx = with(density) { 1.5.dp.roundToPx() }
    val tileDecodePx = remember(screenWidthPx, gapPx) {
        EngineDiagnostics.computeGridTilePxSafe(screenWidthPx, 3, gapPx)
    }

    val activeItems = if (selectedSection == 0) userPosts else savedPosts

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EfalColors.PrimaryBackground)
    ) {
        // Profile Top Bar with Top-Left Edit Profile Pencil Icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onEditProfileClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit_pencil),
                    contentDescription = "Edit Profile",
                    tint = EfalColors.PrimaryText,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = profile.handle.removePrefix("@"),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (profile.verified) {
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_verified),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(1.5.dp),
            verticalArrangement = Arrangement.spacedBy(1.5.dp),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            item(span = { GridItemSpan(3) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatarCircle(
                            avatarUrl = profile.avatarUrl,
                            size = 82.dp,
                            isSelected = false,
                            modifier = Modifier.clickable(onClick = onEditProfileClick)
                        )
                        Spacer(modifier = Modifier.width(20.dp))
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ProfileStatColumn(
                                count = EngineDiagnostics.formatCountSafe(userPosts.size.toLong()),
                                label = "Posts"
                            )
                            ProfileStatColumn(
                                count = EngineDiagnostics.formatCountSafe(profile.followersCount),
                                label = "Followers"
                            )
                            ProfileStatColumn(
                                count = EngineDiagnostics.formatCountSafe(profile.followingCount),
                                label = "Following"
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (profile.bio.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = profile.bio,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .background(EfalColors.SecondarySurface, RoundedCornerShape(8.dp))
                            .clickable(onClick = onEditProfileClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Edit profile",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }

            // Posts & Saved Section Switcher Tabs
            item(span = { GridItemSpan(3) }) {
                Column {
                    HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)
                    Row(modifier = Modifier.fillMaxWidth().height(44.dp)) {
                        ProfileSectionTab(
                            selected = selectedSection == 0,
                            iconRes = R.drawable.ic_grid,
                            onClick = { selectedSection = 0 },
                            modifier = Modifier.weight(1f)
                        )
                        ProfileSectionTab(
                            selected = selectedSection == 1,
                            iconRes = if (selectedSection == 1) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline,
                            onClick = { selectedSection = 1 },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)
                }
            }

            if (activeItems.isEmpty()) {
                item(span = { GridItemSpan(3) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (selectedSection == 0) "No posts yet" else "No saved posts yet",
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(activeItems, key = { "${selectedSection}_${it.id}" }) { post ->
                    val thumbUrl = if (post.isVideo) {
                        post.mediaUrls.getOrNull(1) ?: post.avatarUrl
                    } else {
                        post.mediaUrls.firstOrNull() ?: post.avatarUrl
                    }
                    val req = remember(thumbUrl, tileDecodePx) {
                        ImageRequest.Builder(context)
                            .data(thumbUrl)
                            .size(tileDecodePx)
                            .crossfade(true)
                            .build()
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .background(EfalColors.SecondarySurface)
                            .clickable { onTileClick(post) }
                    ) {
                        AsyncImage(
                            model = req,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (post.isVideo) {
                            Icon(
                                painter = painterResource(R.drawable.ic_video_badge),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(18.dp)
                            )
                        } else if (post.mediaUrls.size > 1) {
                            Icon(
                                painter = painterResource(R.drawable.ic_layers),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStatColumn(count: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
private fun ProfileSectionTab(
    selected: Boolean,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = if (selected) EfalColors.PrimaryText else EfalColors.SecondaryText,
            modifier = Modifier.size(22.dp)
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(1.5.dp)
                    .background(EfalColors.PrimaryText)
            )
        }
    }
}

@Composable
fun PostDetailViewerSheet(
    post: FeedPost,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onDismiss: () -> Unit
) {
    EfalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarCircle(avatarUrl = post.avatarUrl, size = 32.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(post.handle.removePrefix("@"), style = MaterialTheme.typography.titleMedium)
                    Text(post.timeAgo, style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        painter = painterResource(
                            if (isBookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline
                        ),
                        contentDescription = null,
                        tint = EfalColors.PrimaryText
                    )
                }
            }
            val displayImage = if (post.isVideo) {
                post.mediaUrls.getOrNull(1) ?: post.avatarUrl
            } else {
                post.mediaUrls.firstOrNull() ?: post.avatarUrl
            }
            AsyncImage(
                model = displayImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(post.aspectRatio.coerceIn(0.8f, 1.5f))
                    .background(EfalColors.SecondarySurface)
            )
            if (post.caption.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = post.caption,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
        }
    }
}
