package com.efal.efal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object EfalColors {
    val PrimaryBackground = Color(0xFFFFFFFF)
    val SecondarySurface = Color(0xFFEFEFEF)
    val ElevatedSheet = Color(0xFFFFFFFF)
    val PrimaryText = Color(0xFF000000)
    val SecondaryText = Color(0xFF737373)
    val MutedText = Color(0xFF8E8E8E)
    val HairlineDivider = Color(0xFFDBDBDB)
    val SubtleDivider = Color(0xFFEFEFEF)
    val BrandAccent = Color(0xFF0095F6)
    val LikeRed = Color(0xFFFF3040)

    val StoryRingGradient = Brush.linearGradient(
        colors = listOf(
            Color(0xFFFEDA75),
            Color(0xFFFA7E1E),
            Color(0xFFD62976),
            Color(0xFF962FBF)
        )
    )
}

private val EfalLightColorScheme = lightColorScheme(
    primary = EfalColors.BrandAccent,
    onPrimary = Color.White,
    background = EfalColors.PrimaryBackground,
    onBackground = EfalColors.PrimaryText,
    surface = EfalColors.PrimaryBackground,
    onSurface = EfalColors.PrimaryText,
    surfaceVariant = EfalColors.SecondarySurface,
    onSurfaceVariant = EfalColors.SecondaryText,
    outline = EfalColors.HairlineDivider,
    error = EfalColors.LikeRed
)

@Composable
fun EfalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = EfalLightColorScheme,
        typography = EfalTypography,
        content = content
    )
}
