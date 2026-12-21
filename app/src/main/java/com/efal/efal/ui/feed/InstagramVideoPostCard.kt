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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.efal.efal.R
import com.efal.efal.ui.theme.EfalColors
import kotlinx.coroutines.delay

@Composable
fun InstagramVideoMedia(
    postId: String,
    videoUrl: String,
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

    val heartScale by animateFloatAsState(
        targetValue = if (showHeartBurst) 1.15f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "videoHeartBurst"
    )

    LaunchedEffect(isCurrentlyVisible, isUserPaused, videoUrl) {
        if (isCurrentlyVisible && !isUserPaused) {
            playerPool.attachAndPlay(postId, videoUrl, textureView)
        } else if (!isCurrentlyVisible) {
            isUserPaused = false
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
            .aspectRatio(aspectRatio)
            .background(EfalColors.SecondarySurface)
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

        // Center 56dp Play Badge (persists when paused, flashes 650ms on resume)
        AnimatedVisibility(
            visible = isUserPaused || showPlayFlash,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color(0x88000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_play),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Double-Tap Spring Heart Burst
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

        // Bottom-Right 28dp x 28dp Global Feed Mute Toggle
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
