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
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.efal.efal.data.model.EfalTab
import com.efal.efal.data.model.FeedPost
import com.efal.efal.ui.components.EfalBottomSheet
import com.efal.efal.ui.components.EfalConfirmationDialog
import com.efal.efal.ui.components.FloatingNavigationCapsule
import com.efal.efal.ui.feed.rememberFeedVideoPlayerPool
import com.efal.efal.ui.screens.FeedScreen
import com.efal.efal.ui.screens.PostDetailViewerSheet
import com.efal.efal.ui.screens.ProfileScreen
import com.efal.efal.ui.state.FeedViewModel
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
        val feedViewModel = ViewModelProvider(this)[FeedViewModel::class.java]
        setContent {
            EfalTheme {
                EfalAppRoot(viewModel = feedViewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EfalAppRoot(viewModel: FeedViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val allPosts by viewModel.allPosts.collectAsStateWithLifecycle()

    // Hoisted above the tab switch so the players and scroll position survive navigation.
    val feedListState = rememberLazyListState()
    val playerPool = rememberFeedVideoPlayerPool()

    var selectedTab by remember { mutableStateOf(EfalTab.HOME) }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showEditProfileSheet by remember { mutableStateOf(false) }
    var viewingPost by remember { mutableStateOf<FeedPost?>(null) }
    var postToDelete by remember { mutableStateOf<FeedPost?>(null) }
    var newPostCaption by remember { mutableStateOf("") }

    val currentUser = uiState.currentUser
    val savedPostIds = uiState.savedPostIds

    val onToggleSave: (String) -> Unit = remember(viewModel) { viewModel::toggleSavePost }
    val onPostVisible: (String) -> Unit = remember(viewModel) { viewModel::markPostSeen }
    val onSharePost: (FeedPost) -> Unit = remember { { _: FeedPost -> } }
    val onMoreOptions: (FeedPost) -> Unit = remember { { post: FeedPost -> postToDelete = post } }

    val userPosts = remember(allPosts, currentUser.handle) {
        allPosts.filter { it.handle == currentUser.handle }
    }
    val savedPosts = remember(allPosts, savedPostIds) {
        allPosts.filter { savedPostIds.contains(it.id) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(EfalColors.PrimaryBackground)
    ) {
        if (selectedTab == EfalTab.PROFILE) {
            ProfileScreen(
                profile = currentUser,
                userPosts = userPosts,
                savedPosts = savedPosts,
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
                    rankedPosts = uiState.rankedPosts,
                    stories = uiState.stories,
                    savedPostIds = savedPostIds,
                    onToggleSavePost = onToggleSave,
                    onSharePost = onSharePost,
                    onMoreOptionsClick = onMoreOptions,
                    onPostVisible = onPostVisible,
                    listState = feedListState,
                    playerPool = playerPool,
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
                            viewModel.updateProfile(
                                name = editName,
                                rawHandle = editHandle,
                                bio = editBio,
                                avatarUrl = if (usePhotoAvatar) viewModel.defaultAvatarUrl else null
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
            onToggleBookmark = { viewModel.toggleSavePost(post.id) },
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
                                viewModel.createPost(newPostCaption, emptyList())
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
                viewModel.deletePost(target.id)
                postToDelete = null
            },
            onDismiss = { postToDelete = null }
        )
    }
}
