package com.efal.efal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val EfalFontFamily = FontFamily.SansSerif

val EfalTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = EfalFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp,
        color = EfalColors.PrimaryText
    ),
    titleMedium = TextStyle(
        fontFamily = EfalFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        color = EfalColors.PrimaryText
    ),
    bodyLarge = TextStyle(
        fontFamily = EfalFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        color = EfalColors.PrimaryText
    ),
    labelMedium = TextStyle(
        fontFamily = EfalFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        color = EfalColors.SecondaryText
    ),
    labelSmall = TextStyle(
        fontFamily = EfalFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        color = EfalColors.SecondaryText
    )
)
