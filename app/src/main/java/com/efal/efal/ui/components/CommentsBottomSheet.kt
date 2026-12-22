package com.efal.efal.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.efal.efal.R
import com.efal.efal.data.model.CommentReply
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.PostComment
import com.efal.efal.data.model.UserProfile
import com.efal.efal.engine.EfalEngine
import com.efal.efal.ui.theme.EfalColors

private data class ReplyingTarget(
    val commentId: String,
    val targetHandle: String
)

private val QuickGifPresets = listOf(
    "Reaction GIF",
    "Applause GIF",
    "Fire 120FPS GIF",
    "Mind Blown GIF",
    "Heart Eyes GIF"
)

@Composable
fun CommentsBottomSheet(
    post: FeedPost,
    comments: List<PostComment>,
    currentUser: UserProfile,
    onAddComment: (postId: String, text: String, gifLabel: String?) -> Unit,
    onAddReply: (postId: String, commentId: String, text: String, gifLabel: String?) -> Unit,
    onToggleCommentLike: (postId: String, commentId: String, replyId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var draftText by remember(post.id) { mutableStateOf("") }
    var replyingTo by remember(post.id) { mutableStateOf<ReplyingTarget?>(null) }
    var showGifTray by remember(post.id) { mutableStateOf(false) }

    EfalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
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

            AnimatedVisibility(visible = showGifTray) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EfalColors.PrimaryBackground)
                ) {
                    HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(QuickGifPresets, key = { it }) { preset ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(EfalColors.SecondarySurface)
                                    .border(0.5.dp, EfalColors.HairlineDivider, RoundedCornerShape(14.dp))
                                    .clickable {
                                        val activeTarget = replyingTo
                                        if (activeTarget != null) {
                                            onAddReply(post.id, activeTarget.commentId, "", preset)
                                            replyingTo = null
                                        } else {
                                            onAddComment(post.id, "", preset)
                                        }
                                        showGifTray = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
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
                                    text = preset,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 12.sp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)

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
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (showGifTray) EfalColors.PrimaryBackground else Color.Transparent)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { showGifTray = !showGifTray }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_gif),
                            contentDescription = "GIF",
                            tint = if (showGifTray) EfalColors.BrandAccent else EfalColors.PrimaryText,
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
                                                onAddReply(post.id, activeTarget.commentId, clean, null)
                                                replyingTo = null
                                            } else {
                                                onAddComment(post.id, clean, null)
                                            }
                                            draftText = ""
                                            showGifTray = false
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

                if (!comment.gifLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    GifAttachmentPill(label = comment.gifLabel)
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

            if (!reply.gifLabel.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                GifAttachmentPill(label = reply.gifLabel)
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
private fun GifAttachmentPill(label: String) {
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
