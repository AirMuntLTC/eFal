package com.efal.efal.ui.state

import android.app.Application
import android.util.Base64
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.efal.core.bridge.EfalNativeBridge
import com.efal.efal.data.CommentOfflineStore
import com.efal.efal.data.model.CommentReply
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.PostComment
import com.efal.efal.data.model.StoryItem
import com.efal.efal.data.model.UserProfile
import com.efal.efal.engine.EfalEngine
import com.efal.efal.engine.RankInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class FeedUiState(
    val rankedPosts: List<FeedPost>,
    val stories: List<StoryItem>,
    val savedPostIds: Set<String>,
    val currentUser: UserProfile,
    val commentsByPost: Map<String, List<PostComment>>
)

private const val FEED_INDEX_CHUNK = 128
private const val SEEN_DEBOUNCE_MS = 300L

@OptIn(FlowPreview::class)
class FeedViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext

    private val posts = MutableStateFlow(SeedData.posts)
    private val rankedPosts = MutableStateFlow(SeedData.posts)
    private val savedIds = MutableStateFlow(setOf("p2"))
    private val currentUser = MutableStateFlow(SeedData.currentUser)
    private val commentsByPost = MutableStateFlow(SeedData.commentsByPost)
    private val seenVersion = MutableStateFlow(0)
    private var lastCommentSubmitMs = 0L
    private val seenChannel = Channel<String>(Channel.UNLIMITED)

    val allPosts: StateFlow<List<FeedPost>> = posts.asStateFlow()
    val defaultAvatarUrl: String = SeedData.avatar1

    val uiState: StateFlow<FeedUiState> = combine(
        rankedPosts,
        savedIds,
        currentUser,
        commentsByPost
    ) { ranked, saved, user, comments ->
        FeedUiState(
            rankedPosts = ranked,
            stories = SeedData.stories,
            savedPostIds = saved,
            currentUser = user,
            commentsByPost = comments
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        FeedUiState(
            rankedPosts = SeedData.posts,
            stories = SeedData.stories,
            savedPostIds = setOf("p2"),
            currentUser = SeedData.currentUser,
            commentsByPost = SeedData.commentsByPost
        )
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val restored = CommentOfflineStore.load(appContext)
            val activeMap = if (!restored.isNullOrEmpty()) {
                commentsByPost.value = restored
                posts.update { list ->
                    list.map { post ->
                        val thread = restored[post.id] ?: return@map post
                        val total = thread.sumOf { 1 + it.replies.size }
                        post.copy(commentsCount = maxOf(post.commentsCount, total))
                    }
                }
                restored
            } else {
                CommentOfflineStore.saveAsync(appContext, commentsByPost.value)
                commentsByPost.value
            }

            val now = System.currentTimeMillis()
            activeMap.forEach { (pid, list) ->
                list.forEach { c ->
                    val hasGif = !c.gifUrl.isNullOrBlank() || !c.gifLabel.isNullOrBlank()
                    EfalEngine.syncCommentNative(pid, c.id, c.likesCount.toLong(), c.replies.size.toLong(), c.verified, hasGif, now)
                }
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            combine(posts, seenVersion) { list, _ -> list }.collectLatest { list ->
                syncFeedIndex(list)
                rankedPosts.value = rank(list)
            }
        }
        viewModelScope.launch(Dispatchers.Default) {
            seenChannel.receiveAsFlow()
                .onEach { id ->
                    EfalEngine.markSeen(id)
                    if (EfalNativeBridge.isRustReady()) EfalNativeBridge.nativeMarkFeedSeen(id)
                }
                .debounce(SEEN_DEBOUNCE_MS)
                .collect { seenVersion.update { it + 1 } }
        }
    }

    fun markPostSeen(postId: String) {
        seenChannel.trySend(postId)
    }

    fun toggleSavePost(postId: String) {
        savedIds.update { saved -> if (postId in saved) saved - postId else saved + postId }
    }

    fun addComment(postId: String, rawText: String, gifLabel: String? = null, gifUrl: String? = null) {
        val cleanText = rawText.trim()
        val hasGif = !gifLabel.isNullOrBlank() || !gifUrl.isNullOrBlank()
        if (!EfalEngine.isValidComment(cleanText, hasGif)) return
        val now = System.currentTimeMillis()
        if (!EfalEngine.canSubmitComment(lastCommentSubmitMs, now)) return
        lastCommentSubmitMs = now
        val profile = currentUser.value
        val newComment = PostComment(
            id = "c_${System.currentTimeMillis()}",
            postId = postId,
            authorName = profile.displayName,
            handle = profile.handle,
            avatarUrl = profile.avatarUrl,
            verified = profile.verified,
            timeAgo = "Just now",
            text = cleanText,
            gifLabel = gifLabel,
            gifUrl = gifUrl,
            likesCount = 0,
            isLiked = false,
            replies = emptyList()
        )
        commentsByPost.update { map ->
            val currentList = map[postId].orEmpty()
            EfalEngine.syncCommentNative(postId, newComment.id, 0L, 0L, profile.verified, hasGif, now)
            val nextMap = map + (postId to (listOf(newComment) + currentList))
            CommentOfflineStore.saveAsync(appContext, nextMap)
            nextMap
        }
        posts.update { list ->
            list.map { if (it.id == postId) it.copy(commentsCount = it.commentsCount + 1) else it }
        }
    }

    fun addReply(postId: String, commentId: String, rawText: String, gifLabel: String? = null, gifUrl: String? = null) {
        val cleanText = rawText.trim()
        val hasGif = !gifLabel.isNullOrBlank() || !gifUrl.isNullOrBlank()
        if (!EfalEngine.isValidComment(cleanText, hasGif)) return
        val now = System.currentTimeMillis()
        if (!EfalEngine.canSubmitComment(lastCommentSubmitMs, now)) return
        lastCommentSubmitMs = now
        val profile = currentUser.value
        val newReply = CommentReply(
            id = "r_${System.currentTimeMillis()}",
            authorName = profile.displayName,
            handle = profile.handle,
            avatarUrl = profile.avatarUrl,
            verified = profile.verified,
            timeAgo = "Just now",
            text = cleanText,
            gifLabel = gifLabel,
            gifUrl = gifUrl,
            likesCount = 0,
            isLiked = false
        )
        commentsByPost.update { map ->
            val currentList = map[postId].orEmpty()
            val updated = currentList.map { comment ->
                if (comment.id == commentId) {
                    val nextReplies = comment.replies + newReply
                    val parentHasGif = !comment.gifUrl.isNullOrBlank() || !comment.gifLabel.isNullOrBlank()
                    EfalEngine.syncCommentNative(postId, comment.id, comment.likesCount.toLong(), nextReplies.size.toLong(), comment.verified, parentHasGif, now)
                    comment.copy(replies = nextReplies)
                } else {
                    comment
                }
            }
            val nextMap = map + (postId to updated)
            CommentOfflineStore.saveAsync(appContext, nextMap)
            nextMap
        }
        posts.update { list ->
            list.map { if (it.id == postId) it.copy(commentsCount = it.commentsCount + 1) else it }
        }
    }

    fun toggleCommentLike(postId: String, commentId: String, replyId: String? = null) {
        commentsByPost.update { map ->
            val currentList = map[postId] ?: return@update map
            val updated = currentList.map { comment ->
                if (comment.id != commentId) {
                    comment
                } else if (replyId == null) {
                    val (nextLiked, nextCount) = EfalEngine.toggleCommentLikeNative(comment.id, comment.isLiked, comment.likesCount)
                    val hasGif = !comment.gifUrl.isNullOrBlank() || !comment.gifLabel.isNullOrBlank()
                    EfalEngine.syncCommentNative(postId, comment.id, nextCount.toLong(), comment.replies.size.toLong(), comment.verified, hasGif)
                    comment.copy(isLiked = nextLiked, likesCount = nextCount)
                } else {
                    comment.copy(
                        replies = comment.replies.map { reply ->
                            if (reply.id != replyId) {
                                reply
                            } else {
                                val (nextLiked, nextCount) = EfalEngine.toggleCommentLikeNative(reply.id, reply.isLiked, reply.likesCount)
                                reply.copy(isLiked = nextLiked, likesCount = nextCount)
                            }
                        }
                    )
                }
            }
            val nextMap = map + (postId to updated)
            CommentOfflineStore.saveAsync(appContext, nextMap)
            nextMap
        }
    }

    fun createPost(
        caption: String,
        mediaUrls: List<String>,
        isVideo: Boolean = false,
        aspectRatio: Float = 0.8f
    ) {
        val text = caption.trim()
        if (text.isEmpty() && mediaUrls.isEmpty()) return
        val profile = currentUser.value
        val post = FeedPost(
            id = "p_${System.currentTimeMillis()}",
            authorName = profile.displayName,
            handle = profile.handle,
            avatarUrl = profile.avatarUrl ?: defaultAvatarUrl,
            verified = profile.verified,
            timeAgo = "Just now",
            ageSeconds = 1L,
            caption = text,
            mediaUrls = mediaUrls,
            isVideo = isVideo,
            aspectRatio = aspectRatio,
            initialLikes = 1,
            commentsCount = 0
        )
        posts.update { listOf(post) + it }
    }

    fun deletePost(postId: String) {
        posts.update { list -> list.filterNot { it.id == postId } }
        savedIds.update { it - postId }
        commentsByPost.update { map ->
            val nextMap = map - postId
            CommentOfflineStore.saveAsync(appContext, nextMap)
            nextMap
        }
    }

    fun updateProfile(name: String, rawHandle: String, bio: String, avatarUrl: String?) {
        viewModelScope.launch(Dispatchers.Default) {
            val current = currentUser.value
            val cleanHandle = EfalEngine.sanitizeHandle(rawHandle)
            val cleanName = name.trim().ifEmpty { current.displayName }
            posts.update { list ->
                list.map {
                    if (it.handle == current.handle) {
                        it.copy(handle = cleanHandle, authorName = cleanName)
                    } else {
                        it
                    }
                }
            }
            commentsByPost.update { map ->
                val nextMap = map.mapValues { (_, list) ->
                    list.map { c ->
                        val updatedComment = if (c.handle == current.handle) {
                            c.copy(handle = cleanHandle, authorName = cleanName, avatarUrl = avatarUrl)
                        } else c
                        updatedComment.copy(
                            replies = updatedComment.replies.map { r ->
                                if (r.handle == current.handle) {
                                    r.copy(handle = cleanHandle, authorName = cleanName, avatarUrl = avatarUrl)
                                } else r
                            }
                        )
                    }
                }
                CommentOfflineStore.saveAsync(appContext, nextMap)
                nextMap
            }
            currentUser.value = current.copy(
                displayName = cleanName,
                handle = cleanHandle,
                bio = bio.trim(),
                avatarUrl = avatarUrl
            )
        }
    }

    private fun rank(list: List<FeedPost>): List<FeedPost> {
        if (list.isEmpty()) return list
        val (created, existing) = list.partition { it.id.startsWith("p_") }
        if (existing.isEmpty()) return created
        val inputs = existing.map { post ->
            RankInput(
                id = post.id,
                likes = post.initialLikes.toLong(),
                comments = post.commentsCount.toLong(),
                shares = (post.commentsCount / 2).toLong(),
                watchRatio = if (post.isVideo) 0.85 else 0.50,
                verified = post.verified,
                ageSeconds = post.ageSeconds
            )
        }
        val order = EfalEngine.rankedIds(inputs)
        val byId = existing.associateBy { it.id }
        return created + order.mapNotNull { byId[it] }
    }

    private fun syncFeedIndex(list: List<FeedPost>) {
        if (!EfalNativeBridge.isRustReady() || list.isEmpty()) return
        val now = System.currentTimeMillis()
        list.chunked(FEED_INDEX_CHUNK).forEach { chunk ->
            val n = chunk.size
            EfalNativeBridge.nativeUpsertFeedMetadata(
                Array(n) { chunk[it].id },
                Array(n) { chunk[it].handle },
                LongArray(n) { now - chunk[it].ageSeconds * 1000L },
                LongArray(n) { chunk[it].initialLikes.toLong() },
                LongArray(n) { chunk[it].commentsCount.toLong() },
                LongArray(n) { (chunk[it].commentsCount / 2).toLong() }
            )
        }
    }
}

internal object SeedData {
    private fun decode(encoded: String): String = String(Base64.decode(encoded, 0))

    val videoUrl = decode("aHR0cHM6Ly9jb21tb25kYXRhc3RvcmUuZ29vZ2xlYXBpcy5jb20vZ3R2LXZpZGVvcy1idWNrZXQvc2FtcGxlL0ZvckJpZ2dlckJsYXplcy5tcDQ=")
    val img1 = decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvZWZhbDEvMTA4MC8xMzUw")
    val img2 = decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvZWZhbDIvMTA4MC8xMzUw")
    val img3 = decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvZWZhbDMvMTA4MC8xMzUw")
    val avatar1 = decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvYXZhdGFyMS8yMDAvMjAw")
    val avatar2 = decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvYXZhdGFyMi8yMDAvMjAw")

    val currentUser = UserProfile(
        id = "u_current",
        displayName = "eFal Creator",
        handle = "@creator",
        bio = "Building on eFal Polyglot Engine (Rust + C++20 + Java JNI)",
        avatarUrl = null,
        verified = true,
        followersCount = 1240L,
        followingCount = 185L
    )

    val stories: List<StoryItem> = listOf(
        StoryItem("s1", "Your Story", avatar1, false),
        StoryItem("s2", "gensan.dev", avatar2, false),
        StoryItem("s3", "aria.studio", img1, false),
        StoryItem("s4", "kenji.fx", img2, true)
    )

    val posts: List<FeedPost> = listOf(
        FeedPost(
            id = "p1",
            authorName = "eFal Official",
            handle = "@efal",
            avatarUrl = avatar1,
            verified = true,
            timeAgo = "1h",
            ageSeconds = 3600L,
            caption = "Swipe left and right through multi-photo carousels with smooth 120fps paging.",
            mediaUrls = listOf(img1, img2, img3),
            isVideo = false,
            aspectRatio = 0.8f,
            initialLikes = 342,
            commentsCount = 28
        ),
        FeedPost(
            id = "p2",
            authorName = "Sarangani Motion",
            handle = "@sarangani",
            avatarUrl = avatar2,
            verified = true,
            timeAgo = "2h",
            ageSeconds = 7200L,
            caption = "Zero-lag Media3 TextureView autoplay with global mute toggle and tap play/pause.",
            mediaUrls = listOf(videoUrl, img2),
            isVideo = true,
            aspectRatio = 1.45f,
            initialLikes = 619,
            commentsCount = 54
        ),
        FeedPost(
            id = "p3",
            authorName = currentUser.displayName,
            handle = currentUser.handle,
            avatarUrl = avatar1,
            verified = true,
            timeAgo = "4h",
            ageSeconds = 14400L,
            caption = "First post on my eFal profile grid!",
            mediaUrls = listOf(img3, img1),
            isVideo = false,
            aspectRatio = 0.8f,
            initialLikes = 94,
            commentsCount = 12
        )
    )

    val commentsByPost: Map<String, List<PostComment>> = mapOf(
        "p1" to listOf(
            PostComment(
                id = "c1",
                postId = "p1",
                authorName = "GenSan Dev",
                handle = "@gensan.dev",
                avatarUrl = avatar2,
                verified = true,
                timeAgo = "42m",
                text = "Carousel transitions feel super crisp on 120Hz.",
                likesCount = 19,
                isLiked = false,
                replies = listOf(
                    CommentReply(
                        id = "r1",
                        authorName = "eFal Official",
                        handle = "@efal",
                        avatarUrl = avatar1,
                        verified = true,
                        timeAgo = "31m",
                        text = "@gensan.dev Powered by C++20 NEON prefetching and DirectBufferPool.",
                        likesCount = 8,
                        isLiked = true
                    )
                )
            ),
            PostComment(
                id = "c2",
                postId = "p1",
                authorName = "New Member",
                handle = "@mindanao.ui",
                avatarUrl = null,
                verified = false,
                timeAgo = "15m",
                text = "Clean white mode typography!",
                likesCount = 4,
                isLiked = false
            )
        ),
        "p2" to listOf(
            PostComment(
                id = "c3",
                postId = "p2",
                authorName = "Aria Studio",
                handle = "@aria.studio",
                avatarUrl = img1,
                verified = false,
                timeAgo = "1h",
                text = "Instant video startup without frame drops.",
                likesCount = 24,
                isLiked = false
            )
        )
    )
}
