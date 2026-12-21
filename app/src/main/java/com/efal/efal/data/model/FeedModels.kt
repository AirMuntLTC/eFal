package com.efal.efal.data.model

data class StoryItem(
    val id: String,
    val username: String,
    val avatarUrl: String,
    val seen: Boolean
)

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
    val commentsCount: Int
)

data class UserProfile(
    val id: String,
    val displayName: String,
    val handle: String,
    val bio: String,
    val avatarUrl: String?, // Null or blank renders the circular profile placeholder
    val verified: Boolean,
    val followersCount: Long,
    val followingCount: Long
)

enum class EfalTab { HOME, SEARCH, CREATE, INBOX, PROFILE }
