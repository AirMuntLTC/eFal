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
    val mediaUrl: String,
    val isVideo: Boolean,
    val initialLikes: Int,
    val commentsCount: Int
)

enum class EfalTab { HOME, SEARCH, CREATE, INBOX, PROFILE }
