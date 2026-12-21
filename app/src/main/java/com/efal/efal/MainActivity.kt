package com.efal.efal

import android.os.Bundle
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
import com.efal.efal.data.model.EfalTab
import com.efal.efal.data.model.FeedPost
import com.efal.efal.data.model.StoryItem
import com.efal.efal.ui.components.EfalBottomSheet
import com.efal.efal.ui.components.EfalConfirmationDialog
import com.efal.efal.ui.components.FloatingNavigationCapsule
import com.efal.efal.ui.screens.FeedScreen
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
        enableEdgeToEdge()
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
    var postToDelete by remember { mutableStateOf<FeedPost?>(null) }
    var newPostCaption by remember { mutableStateOf("") }

    // Base64-decoded sample media URLs so browser never alters them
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
                )
            )
        )
    }

    Scaffold(
        containerColor = EfalColors.PrimaryBackground,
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(EfalColors.PrimaryBackground)
        ) {
            FeedScreen(
                posts = posts,
                stories = stories,
                onSharePost = { post ->
                    if (EfalNativeBridge.isEngineReady()) {
                        EfalNativeBridge.encodePaginationCursor(System.currentTimeMillis(), post.id)
                    }
                },
                onMoreOptionsClick = { post -> postToDelete = post }
            )

            FloatingNavigationCapsule(
                selectedTab = selectedTab,
                hasUnreadInbox = true,
                onTabSelected = { tab ->
                    if (tab == EfalTab.CREATE) showCreateSheet = true else selectedTab = tab
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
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
                                        authorName = "You",
                                        handle = "@creator",
                                        avatarUrl = avatar1,
                                        verified = true,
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
                postToDelete = null
            },
            onDismiss = { postToDelete = null }
        )
    }
}
