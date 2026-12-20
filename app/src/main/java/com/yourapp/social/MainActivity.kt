package com.yourapp.social

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.yourapp.social.ui.theme.SocialTypography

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
        setContent {
            MaterialTheme(typography = SocialTypography) {
                MainScaffold()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold() {
    var showLanguageMenu by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.feed_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    Box {
                        IconButton(onClick = { showLanguageMenu = true }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_language),
                                contentDescription = stringResource(R.string.language_title)
                            )
                        }
                        DropdownMenu(
                            expanded = showLanguageMenu,
                            onDismissRequest = { showLanguageMenu = false }
                        ) {
                            SupportedLocales.forEach { locale ->
                                DropdownMenuItem(
                                    text = { Text(locale.nativeName) },
                                    onClick = {
                                        showLanguageMenu = false
                                        val locales = LocaleListCompat.forLanguageTags(locale.tag)
                                        AppCompatDelegate.setApplicationLocales(locales)
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(painterResource(R.drawable.ic_home), contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_home)) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(painterResource(R.drawable.ic_create), contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_create)) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(painterResource(R.drawable.ic_inbox), contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_inbox)) }
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(R.string.post_placeholder),
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}
