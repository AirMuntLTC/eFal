package com.efal.efal.ui.feed

import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.video.videoFrameMicros
import com.efal.efal.R
import kotlinx.coroutines.delay

@Composable
fun InstagramVideoMedia(
    postId: String,
    videoUrl: String,
    thumbnailUrl: String?,
    aspectRatio: Float,
    isCurrentlyVisible: Boolean,
    playerPool: FeedVideoPlayerPool,
    onDoubleTapLike: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val textureView = remember(postId) { TextureView(context) }
    var isUserPaused by remember(postId) { mutableStateOf(false) }
    var showPlayFlash by remember { mutableStateOf(false) }
    var showHeartBurst by remember { mutableStateOf(false) }
    var firstFrameRendered by remember(postId) { mutableStateOf(false) }

    val heartScale by animateFloatAsState(
        targetValue = if (showHeartBurst) 1.15f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "videoHeartBurst"
    )

    val posterModel = remember(videoUrl, thumbnailUrl) {
        val source = if (!thumbnailUrl.isNullOrBlank()) thumbnailUrl else videoUrl
        ImageRequest.Builder(context)
            .data(source)
            .videoFrameMicros(0L)
            .size(1080)
            .build()
    }

    DisposableEffect(playerPool.currentPlayer, postId) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }
        }
        playerPool.currentPlayer.addListener(listener)
        onDispose {
            playerPool.currentPlayer.removeListener(listener)
        }
    }

    LaunchedEffect(isCurrentlyVisible, isUserPaused, videoUrl) {
        if (isCurrentlyVisible && !isUserPaused) {
            playerPool.attachAndPlay(postId, videoUrl, textureView)
        } else if (!isCurrentlyVisible) {
            isUserPaused = false
            firstFrameRendered = false
            playerPool.detach(postId, textureView)
        } else {
            playerPool.currentPlayer.pause()
        }
    }

    LaunchedEffect(showPlayFlash) {
        if (showPlayFlash) {
            delay(650L)
            showPlayFlash = false
        }
    }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(750L)
            showHeartBurst = false
        }
    }

    DisposableEffect(postId) {
        onDispose {
            playerPool.detach(postId, textureView)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio.coerceAtLeast(1.33f))
            .background(Color(0xFF111111))
            .pointerInput(postId) {
                detectTapGestures(
                    onTap = {
                        if (isUserPaused) {
                            isUserPaused = false
                            showPlayFlash = true
                            playerPool.attachAndPlay(postId, videoUrl, textureView)
                        } else {
                            isUserPaused = true
                            showPlayFlash = false
                            playerPool.currentPlayer.pause()
                        }
                    },
                    onDoubleTap = {
                        showHeartBurst = true
                        onDoubleTapLike()
                    }
                )
            }
    ) {
        AndroidView(
            factory = { textureView },
            modifier = Modifier.fillMaxSize()
        )

        if (!firstFrameRendered) {
            AsyncImage(
                model = posterModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        AnimatedVisibility(
            visible = isUserPaused || showPlayFlash,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color(0x88000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        if (heartScale > 0.01f) {
            Icon(
                painter = painterResource(R.drawable.ic_heart_filled),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(80.dp)
                    .scale(heartScale)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp)
                .size(28.dp)
                .clip(CircleShape)
                .background(Color(0x99000000))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { playerPool.toggleGlobalMute() }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(
                    if (playerPool.isFeedMuted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
                ),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
