package com.efal.efal.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class StoryItem(
    val id: String,
    val username: String,
    val avatarUrl: String,
    val seen: Boolean
)

@Immutable
data class PostMediaItem(
    val url: String,
    val isVideo: Boolean = false,
    val thumbnailUrl: String? = null
)

@Immutable
data class CommentReply(
    val id: String,
    val authorName: String,
    val handle: String,
    val avatarUrl: String?,
    val verified: Boolean = false,
    val timeAgo: String,
    val text: String,
    val gifLabel: String? = null,
    val gifUrl: String? = null,
    val likesCount: Int = 0,
    val isLiked: Boolean = false
)

@Immutable
data class PostComment(
    val id: String,
    val postId: String,
    val authorName: String,
    val handle: String,
    val avatarUrl: String?,
    val verified: Boolean = false,
    val timeAgo: String,
    val text: String,
    val gifLabel: String? = null,
    val gifUrl: String? = null,
    val likesCount: Int = 0,
    val isLiked: Boolean = false,
    val replies: List<CommentReply> = emptyList()
)

@Immutable
data class FeedPost(
    val id: String,
    val authorName: String,
    val handle: String,
    val avatarUrl: String,
    val verified: Boolean,
    val timeAgo: String,
    val ageSeconds: Long,
    val caption: String,
    val mediaUrls: List<String>,
    val isVideo: Boolean,
    val aspectRatio: Float = 0.8f,
    val initialLikes: Int,
    val commentsCount: Int,
    val mediaItems: List<PostMediaItem> = emptyList()
) {
    val resolvedMedia: List<PostMediaItem>
        get() = if (mediaItems.isNotEmpty()) {
            mediaItems
        } else if (isVideo && mediaUrls.isNotEmpty()) {
            listOf(
                PostMediaItem(
                    url = mediaUrls.first(),
                    isVideo = true,
                    thumbnailUrl = mediaUrls.getOrNull(1) ?: mediaUrls.first()
                )
            )
        } else {
            mediaUrls.map { PostMediaItem(url = it, isVideo = false, thumbnailUrl = it) }
        }

    val coverThumbnailUrl: String?
        get() {
            val first = resolvedMedia.firstOrNull() ?: return avatarUrl
            return first.thumbnailUrl ?: first.url
        }
}

@Immutable
data class UserProfile(
    val id: String,
    val displayName: String,
    val handle: String,
    val bio: String,
    val avatarUrl: String?,
    val verified: Boolean,
    val followersCount: Long,
    val followingCount: Long
)

enum class EfalTab { HOME, SEARCH, CREATE, INBOX, PROFILE }
