package com.efal.efal.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.view.TextureView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.core.content.ContextCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.video.videoFrameMicros
import com.efal.efal.R
import com.efal.efal.media.DeviceMediaRepository
import com.efal.efal.media.GalleryMediaItem
import com.efal.efal.media.MediaUploadProcessor
import com.efal.efal.ui.theme.EfalColors
import kotlinx.coroutines.launch

private const val MAX_SELECTED_MEDIA = 10

@Composable
fun CreatePostScreen(
    onClose: () -> Unit,
    onPublishPost: (caption: String, mediaUrls: List<String>, isVideo: Boolean, aspectRatio: Float) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember { mutableStateOf(checkMediaPermission(context)) }
    var galleryItems by remember { mutableStateOf<List<GalleryMediaItem>>(emptyList()) }
    var selectedItems by remember { mutableStateOf<List<GalleryMediaItem>>(emptyList()) }
    var caption by remember { mutableStateOf("") }
    var isPublishing by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPermission = checkMediaPermission(context)
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(requiredMediaPermissions())
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            val loaded = DeviceMediaRepository.loadRecentMedia(context, limit = 300)
            galleryItems = loaded
            if (selectedItems.isEmpty() && loaded.isNotEmpty()) {
                selectedItems = listOf(loaded.first())
            }
        }
    }

    BackHandler(enabled = !isPublishing, onBack = onClose)

    val focusedPreview = selectedItems.lastOrNull() ?: galleryItems.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EfalColors.PrimaryBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { if (!isPublishing) onClose() },
                enabled = !isPublishing
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = null,
                    tint = EfalColors.PrimaryText
                )
            }

            Text(
                text = stringResource(R.string.nav_create),
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp)
            )

            Button(
                onClick = {
                    if (isPublishing || (caption.isBlank() && selectedItems.isEmpty())) return@Button
                    isPublishing = true
                    scope.launch {
                        val processedUrls = ArrayList<String>(selectedItems.size)
                        var postIsVideo = false
                        var postAspectRatio = 0.8f

                        if (selectedItems.size == 1 && selectedItems.first().isVideo) {
                            val videoItem = selectedItems.first()
                            postIsVideo = true
                            val poster = MediaUploadProcessor.extractVideoPosterFrame(context, videoItem.uri)
                            processedUrls.add(videoItem.uri.toString())
                            if (poster != null) {
                                processedUrls.add(poster.posterFile.toURI().toString())
                                postAspectRatio = poster.clampedAspectRatio
                            } else {
                                postAspectRatio = 1.45f
                            }
                        } else {
                            for ((idx, item) in selectedItems.withIndex()) {
                                if (item.isVideo) {
                                    val poster = MediaUploadProcessor.extractVideoPosterFrame(context, item.uri)
                                    if (poster != null) {
                                        processedUrls.add(poster.posterFile.toURI().toString())
                                        if (idx == 0) postAspectRatio = poster.clampedAspectRatio
                                    } else {
                                        processedUrls.add(item.uri.toString())
                                    }
                                } else {
                                    val photo = MediaUploadProcessor.processPhotoForUpload(context, item.uri)
                                    if (photo != null) {
                                        processedUrls.add(photo.outputFile.toURI().toString())
                                        if (idx == 0) postAspectRatio = photo.clampedAspectRatio
                                    } else {
                                        processedUrls.add(item.uri.toString())
                                    }
                                }
                            }
                        }

                        isPublishing = false
                        onPublishPost(caption, processedUrls, postIsVideo, postAspectRatio)
                    }
                },
                enabled = !isPublishing && (caption.isNotBlank() || selectedItems.isNotEmpty()),
                colors = ButtonDefaults.buttonColors(containerColor = EfalColors.BrandAccent),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.action_post),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)

        // Live Media Preview + Caption Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(EfalColors.SecondarySurface),
                contentAlignment = Alignment.Center
            ) {
                if (focusedPreview != null) {
                    if (focusedPreview.isVideo) {
                        val previewPlayer = remember(focusedPreview.uri) {
                            ExoPlayer.Builder(context).build().apply {
                                setMediaItem(MediaItem.fromUri(focusedPreview.uri))
                                repeatMode = Player.REPEAT_MODE_ONE
                                volume = 0f
                                playWhenReady = true
                                prepare()
                            }
                        }
                        DisposableEffect(previewPlayer) {
                            onDispose { previewPlayer.release() }
                        }
                        AndroidView(
                            factory = { ctx ->
                                TextureView(ctx).also { previewPlayer.setVideoTextureView(it) }
                            },
                            update = { previewPlayer.setVideoTextureView(it) },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val previewReq = remember(focusedPreview.uri) {
                            ImageRequest.Builder(context)
                                .data(focusedPreview.uri)
                                .videoFrameMicros(0L)
                                .size(320)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = previewReq,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (selectedItems.size > 1) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xAA000000))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${selectedItems.size}/$MAX_SELECTED_MEDIA",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_layers),
                        contentDescription = null,
                        tint = EfalColors.SecondaryText,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            TextField(
                value = caption,
                onValueChange = { caption = it },
                placeholder = { Text(stringResource(R.string.post_placeholder)) },
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp),
                shape = RoundedCornerShape(10.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = EfalColors.SecondarySurface,
                    unfocusedContainerColor = EfalColors.SecondarySurface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                )
            )
        }

        // Gallery Subheader Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(EfalColors.SecondarySurface)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recents",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = "${selectedItems.size}/$MAX_SELECTED_MEDIA selected",
                style = MaterialTheme.typography.labelMedium,
                color = EfalColors.BrandAccent
            )
        }

        // Custom MediaStore Grid
        if (!hasPermission) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Allow access to photos and videos to create a post.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { permissionLauncher.launch(requiredMediaPermissions()) },
                        colors = ButtonDefaults.buttonColors(containerColor = EfalColors.BrandAccent),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Allow Gallery Access", color = Color.White)
                    }
                }
            }
        } else if (galleryItems.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No photos or videos found on device",
                    style = MaterialTheme.typography.labelMedium
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                verticalArrangement = Arrangement.spacedBy(1.5.dp)
            ) {
                items(
                    items = galleryItems,
                    key = { it.id },
                    contentType = { "gallery_tile" }
                ) { item ->
                    val selectedIndex = selectedItems.indexOfFirst { it.id == item.id }
                    val isSelected = selectedIndex >= 0

                    val thumbReq = remember(item.uri) {
                        ImageRequest.Builder(context)
                            .data(item.uri)
                            .videoFrameMicros(0L)
                            .size(360)
                            .crossfade(false)
                            .build()
                    }

                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .background(EfalColors.SecondarySurface)
                            .clickable {
                                selectedItems = if (isSelected) {
                                    selectedItems.filterNot { it.id == item.id }
                                } else if (selectedItems.size < MAX_SELECTED_MEDIA) {
                                    selectedItems + item
                                } else {
                                    selectedItems
                                }
                            }
                    ) {
                        AsyncImage(
                            model = thumbReq,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0x33FFFFFF))
                            )
                        }

                        // Top-left video badge icon for video items
                        if (item.isVideo) {
                            Icon(
                                painter = painterResource(R.drawable.ic_video_badge),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .size(16.dp)
                            )
                        }

                        // Top-right selection circle with order number
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) EfalColors.BrandAccent else Color(0x66000000))
                                .border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Text(
                                    text = "${selectedIndex + 1}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Bottom-right video duration badge
                        if (item.isVideo && item.formattedDuration.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0x99000000))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = item.formattedDuration,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun requiredMediaPermissions(): Array<String> {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO
        )
        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun checkMediaPermission(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }
}
