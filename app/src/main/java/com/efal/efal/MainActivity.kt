package com.efal.efal

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.efal.core.bridge.EfalNativeBridge
import com.efal.core.bridge.EngineDiagnostics
import com.efal.efal.data.model.EfalTab
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.StoryItem
import com.efal.efal.data.model.UserProfile
import com.efal.efal.ui.components.EfalBottomSheet
import com.efal.efal.ui.components.EfalConfirmationDialog
import com.efal.efal.ui.components.FloatingNavigationCapsule
import com.efal.efal.ui.screens.FeedScreen
import com.efal.efal.ui.screens.PostDetailViewerSheet
import com.efal.efal.ui.screens.ProfileScreen
import com.efal.efal.ui.theme.EfalColors
import com.efal.efal.ui.theme.EfalTheme

data class AppLocale(val tag: String, val nativeName: String)

val SupportedLocales = listOf(
    AppLocale("en", "English"),
    AppLocale("fil", "Filipino"),
    AppLocale("es", "Español"),
    AppLocale("ar", "العربية"),
    AppLocale("ja", "日本語"),
    AppLocale("ko", "한국어"),
    AppLocale("id", "Bahasa Indonesia"),
    AppLocale("zh-CN", "简体中文")
)

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.WHITE, AndroidColor.WHITE),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.WHITE, AndroidColor.WHITE)
        )
        setContent {
            EfalTheme {
                EfalAppRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EfalAppRoot() {
    var selectedTab by remember { mutableStateOf(EfalTab.HOME) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showEditProfileSheet by remember { mutableStateOf(false) }
    var viewingPost by remember { mutableStateOf<FeedPost?>(null) }
    var postToDelete by remember { mutableStateOf<FeedPost?>(null) }
    var newPostCaption by remember { mutableStateOf("") }

    val vidUrl = remember {
        String(android.util.Base64.decode("aHR0cHM6Ly9jb21tb25kYXRhc3RvcmUuZ29vZ2xlYXBpcy5jb20vZ3R2LXZpZGVvcy1idWNrZXQvc2FtcGxlL0ZvckJpZ2dlckJsYXplcy5tcDQ=", 0))
    }
    val img1 = remember {
        String(android.util.Base64.decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvZWZhbDEvMTA4MC8xMzUw", 0))
    }
    val img2 = remember {
        String(android.util.Base64.decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvZWZhbDIvMTA4MC8xMzUw", 0))
    }
    val img3 = remember {
        String(android.util.Base64.decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvZWZhbDMvMTA4MC8xMzUw", 0))
    }
    val avatar1 = remember {
        String(android.util.Base64.decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvYXZhdGFyMS8yMDAvMjAw", 0))
    }
    val avatar2 = remember {
        String(android.util.Base64.decode("aHR0cHM6Ly9waWNzdW0ucGhvdG9zL3NlZWQvYXZhdGFyMi8yMDAvMjAw", 0))
    }

    // Current user starts with null avatarUrl so the circular profile placeholder shows until updated
    var currentUser by remember {
        mutableStateOf(
            UserProfile(
                id = "u_current",
                displayName = "eFal Creator",
                handle = "@creator",
                bio = "Building on eFal Polyglot Engine (Rust + C++20 + Java JNI)",
                avatarUrl = null,
                verified = true,
                followersCount = 1240L,
                followingCount = 185L
            )
        )
    }

    val stories = remember {
        listOf(
            StoryItem("s1", "Your Story", avatar1, false),
            StoryItem("s2", "gensan.dev", avatar2, false),
            StoryItem("s3", "aria.studio", img1, false),
            StoryItem("s4", "kenji.fx", img2, true)
        )
    }

    var posts by remember {
        mutableStateOf(
            listOf(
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
                    mediaUrls = listOf(vidUrl, img2),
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
        )
    }

    var savedPostIds by remember { mutableStateOf(setOf("p2")) }

    val toggleSavePost: (String) -> Unit = { postId ->
        savedPostIds = if (savedPostIds.contains(postId)) {
            savedPostIds - postId
        } else {
            savedPostIds + postId
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EfalColors.PrimaryBackground)
    ) {
        if (selectedTab == EfalTab.PROFILE) {
            ProfileScreen(
                profile = currentUser,
                userPosts = posts.filter { it.handle == currentUser.handle },
                savedPosts = posts.filter { savedPostIds.contains(it.id) },
                onEditProfileClick = { showEditProfileSheet = true },
                onTileClick = { post -> viewingPost = post },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Scaffold(
                containerColor = EfalColors.PrimaryBackground,
                contentWindowInsets = WindowInsets.statusBars,
                topBar = {
                    Column(modifier = Modifier.background(EfalColors.PrimaryBackground)) {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = EfalColors.PrimaryBackground,
                                titleContentColor = EfalColors.PrimaryText
                            ),
                            title = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleLarge
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        painter = painterResource(R.drawable.ic_verified),
                                        contentDescription = null,
                                        tint = Color.Unspecified,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            actions = {
                                IconButton(onClick = { showLanguageSheet = true }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_language),
                                        contentDescription = stringResource(R.string.language_title),
                                        tint = EfalColors.PrimaryText
                                    )
                                }
                            }
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)
                    }
                }
            ) { innerPadding ->
                FeedScreen(
                    posts = posts,
                    stories = stories,
                    savedPostIds = savedPostIds,
                    onToggleSavePost = toggleSavePost,
                    onSharePost = { post ->
                        if (EfalNativeBridge.isEngineReady()) {
                            EfalNativeBridge.encodePaginationCursor(System.currentTimeMillis(), post.id)
                        }
                    },
                    onMoreOptionsClick = { post -> postToDelete = post },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }

        FloatingNavigationCapsule(
            selectedTab = selectedTab,
            userAvatarUrl = currentUser.avatarUrl,
            hasUnreadInbox = true,
            onTabSelected = { tab ->
                if (tab == EfalTab.CREATE) showCreateSheet = true else selectedTab = tab
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showEditProfileSheet) {
        var editName by remember(currentUser) { mutableStateOf(currentUser.displayName) }
        var editHandle by remember(currentUser) { mutableStateOf(currentUser.handle) }
        var editBio by remember(currentUser) { mutableStateOf(currentUser.bio) }
        var usePhotoAvatar by remember(currentUser) { mutableStateOf(!currentUser.avatarUrl.isNullOrBlank()) }

        EfalBottomSheet(onDismissRequest = { showEditProfileSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Edit Profile", style = MaterialTheme.typography.titleLarge)
                    Button(
                        onClick = {
                            val cleanHandle = EngineDiagnostics.sanitizeHandleSafe(editHandle)
                            val updatedAvatar = if (usePhotoAvatar) avatar1 else null
                            posts = posts.map {
                                if (it.handle == currentUser.handle) it.copy(handle = cleanHandle, authorName = editName.trim().ifEmpty { currentUser.displayName })
                                else it
                            }
                            currentUser = currentUser.copy(
                                displayName = editName.trim().ifEmpty { currentUser.displayName },
                                handle = cleanHandle,
                                bio = editBio.trim(),
                                avatarUrl = updatedAvatar
                            )
                            showEditProfileSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EfalColors.BrandAccent),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Save", color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EfalColors.SecondarySurface, RoundedCornerShape(10.dp))
                        .clickable { usePhotoAvatar = !usePhotoAvatar }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Profile Circle Photo", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (usePhotoAvatar) "Photo Active (Tap to Clear)" else "Placeholder Active (Tap to Set)",
                        style = MaterialTheme.typography.labelMedium,
                        color = EfalColors.BrandAccent
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = editHandle,
                    onValueChange = { editHandle = it },
                    label = { Text("Username") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = editBio,
                    onValueChange = { editBio = it },
                    label = { Text("Bio") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    viewingPost?.let { post ->
        PostDetailViewerSheet(
            post = post,
            isBookmarked = savedPostIds.contains(post.id),
            onToggleBookmark = { toggleSavePost(post.id) },
            onDismiss = { viewingPost = null }
        )
    }

    if (showLanguageSheet) {
        EfalBottomSheet(onDismissRequest = { showLanguageSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text(
                    text = stringResource(R.string.language_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                SupportedLocales.forEach { locale ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showLanguageSheet = false
                                AppCompatDelegate.setApplicationLocales(
                                    LocaleListCompat.forLanguageTags(locale.tag)
                                )
                            }
                            .padding(vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(locale.nativeName, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                        Text(locale.tag.uppercase(), style = MaterialTheme.typography.labelMedium)
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = EfalColors.HairlineDivider)
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showCreateSheet) {
        EfalBottomSheet(onDismissRequest = { showCreateSheet = false }) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.nav_create), style = MaterialTheme.typography.titleLarge)
                    Button(
                        onClick = {
                            if (newPostCaption.isNotBlank()) {
                                posts = listOf(
                                    FeedPost(
                                        id = "p_${System.currentTimeMillis()}",
                                        authorName = currentUser.displayName,
                                        handle = currentUser.handle,
                                        avatarUrl = currentUser.avatarUrl ?: avatar1,
                                        verified = currentUser.verified,
                                        timeAgo = "Just now",
                                        ageSeconds = 1L,
                                        caption = newPostCaption.trim(),
                                        mediaUrls = listOf(img1, img2),
                                        isVideo = false,
                                        aspectRatio = 0.8f,
                                        initialLikes = 1,
                                        commentsCount = 0
                                    )
                                ) + posts
                                newPostCaption = ""
                                showCreateSheet = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EfalColors.BrandAccent),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(stringResource(R.string.action_post), color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                TextField(
                    value = newPostCaption,
                    onValueChange = { newPostCaption = it },
                    placeholder = { Text(stringResource(R.string.post_placeholder)) },
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = EfalColors.SecondarySurface,
                        unfocusedContainerColor = EfalColors.SecondarySurface,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    postToDelete?.let { target ->
        EfalConfirmationDialog(
            title = "Remove Post?",
            message = "This will remove the post from your current feed.",
            confirmText = "Delete",
            cancelText = "Cancel",
            onConfirm = {
                posts = posts.filterNot { it.id == target.id }
                savedPostIds = savedPostIds - target.id
                postToDelete = null
            },
            onDismiss = { postToDelete = null }
        )
    }
}
