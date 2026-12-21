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
    var newPostCaption by remember { mutableStateOf("") }

    val stories = remember {
        listOf(
            StoryItem("s1", "Your Story", "https://unsplash.com", false),
            StoryItem("s2", "gensan.dev", "https://unsplash.com", false),
            StoryItem("s3", "aria.studio", "https://unsplash.com", false),
            StoryItem("s4", "kenji.fx", "https://unsplash.com", true),
            StoryItem("s5", "sofia.ui", "https://unsplash.com", true)
        )
    }

    var posts by remember {
        mutableStateOf(
            listOf(
                FeedPost(
                    id = "p1",
                    authorName = "eFal Official",
                    handle = "@efal",
                    avatarUrl = "https://unsplash.com",
                    verified = true,
                    timeAgo = "1h",
                    ageSeconds = 3600L,
                    caption = "Welcome to eFal — powered by Kotlin, C++20, Rust JNI, and instant multi-language support.",
                    mediaUrl = "https://unsplash.com",
                    isVideo = false,
                    initialLikes = 248,
                    commentsCount = 34
                ),
                FeedPost(
                    id = "p2",
                    authorName = "Sarangani Bay Clips",
                    handle = "@sarangani",
                    avatarUrl = "https://unsplash.com",
                    verified = true,
                    timeAgo = "3h",
                    ageSeconds = 10800L,
                    caption = "Golden hour waves along the coast. Tap the globe icon above to switch languages anytime.",
                    mediaUrl = "https://unsplash.com",
                    isVideo = true,
                    initialLikes = 512,
                    commentsCount = 61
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
                HorizontalDivider(thickness = 0.6.dp, color = EfalColors.SubtleDivider)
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
                }
            )

            FloatingNavigationCapsule(
                selectedTab = selectedTab,
                hasUnreadInbox = true,
                onTabSelected = { tab ->
                    if (tab == EfalTab.CREATE) {
                        showCreateSheet = true
                    } else {
                        selectedTab = tab
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    if (showLanguageSheet) {
        ModalBottomSheet(
            onDismissRequest = { showLanguageSheet = false },
            containerColor = EfalColors.ElevatedSheet,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = locale.nativeName,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = locale.tag.uppercase(),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = EfalColors.SubtleDivider)
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showCreateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            containerColor = EfalColors.ElevatedSheet,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.nav_create),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Button(
                        onClick = {
                            if (newPostCaption.isNotBlank()) {
                                posts = listOf(
                                    FeedPost(
                                        id = "p_${System.currentTimeMillis()}",
                                        authorName = "You",
                                        handle = "@creator",
                                        avatarUrl = "https://unsplash.com",
                                        verified = true,
                                        timeAgo = "Just now",
                                        ageSeconds = 1L,
                                        caption = newPostCaption.trim(),
                                        mediaUrl = "https://unsplash.com",
                                        isVideo = false,
                                        initialLikes = 1,
                                        commentsCount = 0
                                    )
                                ) + posts
                                newPostCaption = ""
                                showCreateSheet = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EfalColors.BrandAccent),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(stringResource(R.string.action_post), color = Color.White)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                TextField(
                    value = newPostCaption,
                    onValueChange = { newPostCaption = it },
                    placeholder = { Text(stringResource(R.string.post_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    shape = RoundedCornerShape(14.dp),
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
}
