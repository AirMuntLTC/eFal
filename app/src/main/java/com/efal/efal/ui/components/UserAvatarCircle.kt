package com.efal.efal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.efal.efal.R
import com.efal.efal.ui.theme.EfalColors

@Composable
fun UserAvatarCircle(
    avatarUrl: String?,
    size: Dp,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isSelected) EfalColors.PrimaryText else EfalColors.HairlineDivider
    val borderWidth = if (isSelected) 1.8.dp else 0.8.dp

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(borderWidth, borderColor, CircleShape)
            .padding(if (isSelected) 2.dp else 0.dp)
            .clip(CircleShape)
            .background(EfalColors.SecondarySurface),
        contentAlignment = Alignment.Center
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_profile_outline),
                contentDescription = null,
                tint = EfalColors.SecondaryText,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    }
}
