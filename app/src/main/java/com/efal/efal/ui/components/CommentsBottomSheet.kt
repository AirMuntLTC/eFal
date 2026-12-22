package com.efal.efal.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.efal.efal.R
import com.efal.efal.data.model.CommentReply
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.PostComment
import com.efal.efal.data.model.UserProfile
import com.efal.efal.engine.EfalEngine
import com.efal.efal.media.GiphyGifItem
import com.efal.efal.media.GiphyRepository
import com.efal.efal.ui.theme.EfalColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class ReplyingTarget(
    val commentId: String,
    val targetHandle: String
)

@Composable
fun CommentsBottomSheet(
    post: FeedPost,
    comments: List<PostComment>,
    currentUser: UserProfile,
    onAddComment: (postId: String, text: String, gifLabel: String?, gifUrl: String?) -> Unit,
    onAddReply: (postId: String, commentId: String, text: String, gifLabel: String?, gifUrl: String?) -> Unit,
    onToggleCommentLike: (postId: String, commentId: String, replyId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var draftText by remember(post.id) { mutableStateOf("") }
    var replyingTo by remember(post.id) { mutableStateOf<ReplyingTarget?>(null) }
    var showGifPicker by remember(post.id) { mutableStateOf(false) }
    var gifSearchQuery by remember(post.id) { mutableStateOf("") }
    var gifResults by remember(post.id) { mutableStateOf<List<GiphyGifItem>>(emptyList()) }
    var isLoadingGifs by remember(post.id) { mutableStateOf(false) }
    var cachingGifId by remember(post.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(showGifPicker, gifSearchQuery) {
        if (!showGifPicker) return@LaunchedEffect
        isLoadingGifs = true
        if (gifSearchQuery.isNotBlank()) {
            delay(250L)
        }
        gifResults = if (gifSearchQuery.isBlank()) {
            GiphyRepository.fetchTrending(context, limit = 24)
        } else {
            GiphyRepository.search(context, gifSearchQuery, limit = 24)
        }
        isLoadingGifs = false
    }

    EfalBottomSheet(
        onDismissRequest = onDismiss,
        skipPartiallyExpanded = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding()
                .imePadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.action_comment),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 16.sp)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)

            if (comments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.comment_empty_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.comment_empty_subtitle),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(
                        items = comments,
                        key = { it.id }
                    ) { comment ->
                        CommentThreadItem(
                            comment = comment,
                            onReplyClick = { targetHandle ->
                                replyingTo = ReplyingTarget(
                                    commentId = comment.id,
                                    targetHandle = targetHandle
                                )
                            },
                            onToggleLike = { replyId ->
                                onToggleCommentLike(post.id, comment.id, replyId)
                            }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = replyingTo != null) {
                replyingTo?.let { target ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(EfalColors.SecondarySurface)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.comment_replying_to, target.targetHandle.removePrefix("@")),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = null,
                            tint = EfalColors.SecondaryText,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { replyingTo = null }
                                )
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)

            // Rounded Comment Composer Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EfalColors.PrimaryBackground)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarCircle(
                    avatarUrl = currentUser.avatarUrl,
                    size = 34.dp,
                    isSelected = false
                )

                Spacer(modifier = Modifier.width(10.dp))

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(EfalColors.SecondarySurface)
                        .border(0.5.dp, EfalColors.HairlineDivider, RoundedCornerShape(22.dp))
                        .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (draftText.isEmpty()) {
                            val hintText = replyingTo?.let {
                                stringResource(R.string.comment_reply_placeholder, it.targetHandle.removePrefix("@"))
                            } ?: stringResource(R.string.comment_add_placeholder, post.handle.removePrefix("@"))
                            Text(
                                text = hintText,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = EfalColors.SecondaryText
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            textStyle = MaterialTheme.typography.bodyLarge,
                            cursorBrush = SolidColor(EfalColors.BrandAccent),
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { state ->
                                    if (state.isFocused && showGifPicker) {
                                        showGifPicker = false
                                    }
                                }
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Custom XML GIF Icon Button: hides keyboard and opens Giphy Picker in its place
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (showGifPicker) EfalColors.PrimaryBackground else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    val nextState = !showGifPicker
                                    if (nextState) {
                                        keyboardController?.hide()
                                        focusManager.clearFocus()
                                    }
                                    showGifPicker = nextState
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_gif),
                            contentDescription = "GIF",
                            tint = if (showGifPicker) EfalColors.BrandAccent else EfalColors.PrimaryText,
                            modifier = Modifier.size(21.dp)
                        )
                    }

                    if (draftText.isNotBlank()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(EfalColors.BrandAccent)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        val clean = draftText.trim()
                                        if (clean.isNotEmpty()) {
                                            val activeTarget = replyingTo
                                            if (activeTarget != null) {
                                                onAddReply(post.id, activeTarget.commentId, clean, null, null)
                                                replyingTo = null
                                            } else {
                                                onAddComment(post.id, clean, null, null)
                                            }
                                            draftText = ""
                                            showGifPicker = false
                                        }
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_send),
                                contentDescription = stringResource(R.string.action_post),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Inline Giphy Picker Panel (replaces keyboard when GIF button is tapped)
            AnimatedVisibility(visible = showGifPicker) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(268.dp)
                        .background(EfalColors.PrimaryBackground)
                ) {
                    HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)

                    // Giphy Search Input Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(EfalColors.SecondarySurface)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            tint = EfalColors.SecondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (gifSearchQuery.isEmpty()) {
                                Text(
                                    text = "Search GIPHY...",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = EfalColors.SecondaryText
                                    ),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = gifSearchQuery,
                                onValueChange = { gifSearchQuery = it },
                                textStyle = MaterialTheme.typography.bodyLarge,
                                cursorBrush = SolidColor(EfalColors.BrandAccent),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (gifSearchQuery.isNotEmpty()) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = null,
                                tint = EfalColors.SecondaryText,
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { gifSearchQuery = "" }
                            )
                        }
                    }

                    if (isLoadingGifs && gifResults.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = EfalColors.BrandAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(gifResults, key = { it.id }) { gif ->
                                val isCachingThis = cachingGifId == gif.id
                                val displayModel = remember(gif.id, gif.previewUrl) {
                                    GiphyRepository.resolveLocalCachedUri(context, gif.id) ?: gif.previewUrl
                                }
                                val gifReq = remember(displayModel) {
                                    ImageRequest.Builder(context)
                                        .data(displayModel)
                                        .size(280)
                                        .build()
                                }
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(1.15f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(EfalColors.SecondarySurface)
                                        .clickable(enabled = cachingGifId == null) {
                                            cachingGifId = gif.id
                                            scope.launch {
                                                val cachedUri = GiphyRepository.cacheGifBeforeSend(context, gif)
                                                val activeTarget = replyingTo
                                                if (activeTarget != null) {
                                                    onAddReply(post.id, activeTarget.commentId, "", gif.title, cachedUri)
                                                    replyingTo = null
                                                } else {
                                                    onAddComment(post.id, "", gif.title, cachedUri)
                                                }
                                                cachingGifId = null
                                                showGifPicker = false
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = gifReq,
                                        contentDescription = gif.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (isCachingThis) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0x88000000)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentThreadItem(
    comment: PostComment,
    onReplyClick: (targetHandle: String) -> Unit,
    onToggleLike: (replyId: String?) -> Unit
) {
    var repliesExpanded by remember(comment.id) { mutableStateOf(comment.replies.size <= 2) }

    LaunchedEffect(comment.replies.size) {
        if (comment.replies.isNotEmpty()) {
            repliesExpanded = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            UserAvatarCircle(
                avatarUrl = comment.avatarUrl,
                size = 32.dp,
                isSelected = false
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = comment.handle.removePrefix("@"),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (comment.verified) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(R.drawable.ic_verified),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = comment.timeAgo,
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                if (comment.text.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = comment.text,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                if (!comment.gifUrl.isNullOrBlank() || !comment.gifLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    GifAttachmentBubble(gifUrl = comment.gifUrl, label = comment.gifLabel)
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.comment_reply),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onReplyClick(comment.handle) }
                        )
                    )
                    if (comment.likesCount > 0) {
                        Text(
                            text = stringResource(R.string.comment_likes, EfalEngine.compactCount(comment.likesCount.toLong())),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onToggleLike(null) }
                    )
            ) {
                Icon(
                    painter = painterResource(
                        if (comment.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
                    ),
                    contentDescription = stringResource(R.string.action_like),
                    tint = Color.Unspecified,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        if (comment.replies.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))

            if (!repliesExpanded) {
                Row(
                    modifier = Modifier
                        .padding(start = 42.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { repliesExpanded = true }
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(22.dp)
                            .height(1.dp)
                            .background(EfalColors.HairlineDivider)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (comment.replies.size == 1) stringResource(R.string.comment_view_reply_one) else stringResource(R.string.comment_view_replies, comment.replies.size),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 42.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    comment.replies.forEach { reply ->
                        ReplyItemRow(
                            reply = reply,
                            onReplyClick = { onReplyClick(reply.handle) },
                            onToggleLike = { onToggleLike(reply.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplyItemRow(
    reply: CommentReply,
    onReplyClick: () -> Unit,
    onToggleLike: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        UserAvatarCircle(
            avatarUrl = reply.avatarUrl,
            size = 24.dp,
            isSelected = false
        )

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = reply.handle.removePrefix("@"),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (reply.verified) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_verified),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = reply.timeAgo,
                    style = MaterialTheme.typography.labelMedium
                )
            }

            if (reply.text.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                val formatted = buildAnnotatedString {
                    if (reply.text.startsWith("@")) {
                        val spaceIdx = reply.text.indexOf(' ')
                        if (spaceIdx > 1) {
                            withStyle(SpanStyle(color = EfalColors.BrandAccent, fontWeight = FontWeight.Medium)) {
                                append(reply.text.substring(0, spaceIdx))
                            }
                            append(reply.text.substring(spaceIdx))
                        } else {
                            append(reply.text)
                        }
                    } else {
                        append(reply.text)
                    }
                }
                Text(
                    text = formatted,
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            if (!reply.gifUrl.isNullOrBlank() || !reply.gifLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                GifAttachmentBubble(gifUrl = reply.gifUrl, label = reply.gifLabel)
            }

            Spacer(modifier = Modifier.height(5.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.comment_reply),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onReplyClick
                    )
                )
                if (reply.likesCount > 0) {
                    Text(
                        text = stringResource(R.string.comment_likes, EfalEngine.compactCount(reply.likesCount.toLong())),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Icon(
            painter = painterResource(
                if (reply.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            ),
            contentDescription = stringResource(R.string.action_like),
            tint = Color.Unspecified,
            modifier = Modifier
                .padding(top = 4.dp)
                .size(14.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggleLike
                )
        )
    }
}

@Composable
private fun GifAttachmentBubble(gifUrl: String?, label: String?) {
    val context = LocalContext.current
    if (!gifUrl.isNullOrBlank()) {
        val model = remember(gifUrl) {
            ImageRequest.Builder(context)
                .data(gifUrl)
                .size(420)
                .build()
        }
        Box(
            modifier = Modifier
                .width(164.dp)
                .height(126.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(EfalColors.SecondarySurface)
                .border(0.5.dp, EfalColors.HairlineDivider, RoundedCornerShape(12.dp))
        ) {
            AsyncImage(
                model = model,
                contentDescription = label ?: "GIF",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else if (!label.isNullOrBlank()) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(EfalColors.SecondarySurface)
                .border(0.5.dp, EfalColors.HairlineDivider, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_gif),
                contentDescription = null,
                tint = EfalColors.PrimaryText,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = EfalColors.PrimaryText,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}
