package com.efal.efal.ui.state

import android.util.Base64
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import com.efal.core.bridge.EfalNativeBridge
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.StoryItem
import com.efal.efal.data.model.UserProfile
import com.efal.efal.engine.EfalEngine
import com.efal.efal.engine.RankInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
    val currentUser: UserProfile
)

private const val FEED_INDEX_CHUNK = 128
private const val SEEN_DEBOUNCE_MS = 300L

/**
 * Owns all feed state. Ranking and native calls run on Dispatchers.Default;
 * composables only read immutable snapshots.
 */
class FeedViewModel : ViewModel() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val posts = MutableStateFlow(SeedData.posts)
    private val rankedPosts = MutableStateFlow(SeedData.posts)
    private val savedIds = MutableStateFlow(setOf("p2"))
    private val currentUser = MutableStateFlow(SeedData.currentUser)
    private val seenVersion = MutableStateFlow(0)
    private val seenChannel = Channel<String>(Channel.UNLIMITED)

    /** Raw post list, used by the profile screen. */
    val allPosts: StateFlow<List<FeedPost>> = posts.asStateFlow()

    /** The default avatar URL used when the user chooses a photo avatar. */
    val defaultAvatarUrl: String = SeedData.avatar1

    val uiState: StateFlow<FeedUiState> = combine(rankedPosts, savedIds, currentUser) { ranked, saved, user ->
        FeedUiState(
            rankedPosts = ranked,
            stories = SeedData.stories,
            savedPostIds = saved,
            currentUser = user
        )
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        FeedUiState(
            rankedPosts = SeedData.posts,
            stories = SeedData.stories,
            savedPostIds = setOf("p2"),
            currentUser = SeedData.currentUser
        )
    )

    init {
        scope.launch {
            combine(posts, seenVersion) { list, _ -> list }.collectLatest { list ->
                syncFeedIndex(list)
                rankedPosts.value = rank(list)
            }
        }
        scope.launch {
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

    fun createPost(caption: String, mediaUrls: List<String>) {
        val text = caption.trim()
        if (text.isEmpty()) return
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
            isVideo = false,
            aspectRatio = 0.8f,
            initialLikes = 1,
            commentsCount = 0
        )
        posts.update { listOf(post) + it }
    }

    fun deletePost(postId: String) {
        posts.update { list -> list.filterNot { it.id == postId } }
        savedIds.update { it - postId }
    }

    fun updateProfile(name: String, rawHandle: String, bio: String, avatarUrl: String?) {
        scope.launch {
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
            currentUser.value = current.copy(
                displayName = cleanName,
                handle = cleanHandle,
                bio = bio.trim(),
                avatarUrl = avatarUrl
            )
        }
    }

    override fun onCleared() {
        scope.cancel()
        super.onCleared()
    }

    private fun rank(list: List<FeedPost>): List<FeedPost> {
        if (list.isEmpty()) return list
        val inputs = list.map { post ->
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
        val byId = list.associateBy { it.id }
        return order.mapNotNull { byId[it] }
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

/**
 * Sample content the app shipped with. These are placeholders and should be
 * replaced with Supabase queries.
 */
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
}
