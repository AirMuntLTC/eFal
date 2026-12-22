package com.efal.efal.ui.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.efal.efal.R
import com.efal.efal.data.model.PostMediaItem
import com.efal.efal.ui.theme.EfalColors
import kotlinx.coroutines.delay

@Composable
fun InstagramMediaCarousel(
    postId: String,
    mediaItems: List<PostMediaItem>,
    aspectRatio: Float,
    pagerState: PagerState,
    isPostVisible: Boolean,
    playerPool: FeedVideoPlayerPool,
    onDoubleTapLike: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showBadge by remember { mutableStateOf(true) }
    var showHeartBurst by remember { mutableStateOf(false) }

    val heartScale by animateFloatAsState(
        targetValue = if (showHeartBurst) 1.15f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "carouselHeartBurst"
    )

    LaunchedEffect(pagerState.currentPage) {
        if (mediaItems.size > 1) {
            showBadge = true
            delay(3000L)
            showBadge = false
        }
    }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(750L)
            showHeartBurst = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio.coerceIn(0.8f, 1.91f))
            .background(EfalColors.SecondarySurface)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        showHeartBurst = true
                        onDoubleTapLike()
                    }
                )
            }
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = mediaItems[page]
            if (item.isVideo) {
                InstagramVideoMedia(
                    postId = "${postId}_page_$page",
                    videoUrl = item.url,
                    thumbnailUrl = item.thumbnailUrl ?: item.url,
                    aspectRatio = aspectRatio,
                    isCurrentlyVisible = isPostVisible && pagerState.currentPage == page,
                    playerPool = playerPool,
                    onDoubleTapLike = {
                        showHeartBurst = true
                        onDoubleTapLike()
                    }
                )
            } else {
                val model = remember(item.url) {
                    ImageRequest.Builder(context)
                        .data(item.url)
                        .size(1080)
                        .crossfade(true)
                        .build()
                }
                AsyncImage(
                    model = model,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (mediaItems.size > 1) {
            AnimatedVisibility(
                visible = showBadge,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1}/${mediaItems.size}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (heartScale > 0.01f) {
            Icon(
                painter = painterResource(R.drawable.ic_heart_filled),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(84.dp)
                    .scale(heartScale)
            )
        }
    }
}

@Composable
fun CarouselPaginationDots(
    totalPages: Int,
    currentPage: Int,
    modifier: Modifier = Modifier
) {
    if (totalPages <= 1) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(totalPages) { index ->
            val isActive = index == currentPage
            Box(
                modifier = Modifier
                    .size(if (isActive) 6.dp else 5.dp)
                    .clip(CircleShape)
                    .background(if (isActive) EfalColors.BrandAccent else EfalColors.HairlineDivider)
            )
        }
    }
}
