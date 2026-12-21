package com.efal.efal.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.efal.efal.R
import com.efal.efal.data.model.EfalTab
import com.efal.efal.ui.theme.EfalColors

@Composable
fun FloatingNavigationCapsule(
    selectedTab: EfalTab,
    userAvatarUrl: String?,
    hasUnreadInbox: Boolean,
    onTabSelected: (EfalTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 6.dp)
            .height(56.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = EfalColors.ElevatedSheet,
        shadowElevation = 8.dp,
        border = BorderStroke(0.5.dp, EfalColors.HairlineDivider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavCapsuleButton(
                selected = selectedTab == EfalTab.HOME,
                iconRes = if (selectedTab == EfalTab.HOME) R.drawable.ic_home_filled else R.drawable.ic_home_outline,
                contentDesc = stringResource(R.string.nav_home),
                onClick = { onTabSelected(EfalTab.HOME) }
            )
            NavCapsuleButton(
                selected = selectedTab == EfalTab.SEARCH,
                iconRes = R.drawable.ic_search,
                contentDesc = "Search",
                onClick = { onTabSelected(EfalTab.SEARCH) }
            )
            NavCapsuleButton(
                selected = selectedTab == EfalTab.CREATE,
                iconRes = R.drawable.ic_create_outline,
                contentDesc = stringResource(R.string.nav_create),
                onClick = { onTabSelected(EfalTab.CREATE) }
            )
            NavCapsuleButton(
                selected = selectedTab == EfalTab.INBOX,
                iconRes = if (selectedTab == EfalTab.INBOX) R.drawable.ic_inbox_filled else R.drawable.ic_inbox_outline,
                contentDesc = stringResource(R.string.nav_inbox),
                showDot = hasUnreadInbox,
                onClick = { onTabSelected(EfalTab.INBOX) }
            )

            // User Profile Circle Avatar (renders circular placeholder if no photo uploaded yet)
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onTabSelected(EfalTab.PROFILE) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                UserAvatarCircle(
                    avatarUrl = userAvatarUrl,
                    size = 26.dp,
                    isSelected = selectedTab == EfalTab.PROFILE
                )
            }
        }
    }
}

@Composable
private fun NavCapsuleButton(
    selected: Boolean,
    iconRes: Int,
    contentDesc: String,
    showDot: Boolean = false,
    onClick: () -> Unit
) {
    val pillBg by animateColorAsState(
        targetValue = if (selected) EfalColors.SecondarySurface else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "navPillBg"
    )

    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(pillBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDesc,
            tint = EfalColors.PrimaryText,
            modifier = Modifier.size(22.dp)
        )
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 9.dp, end = 9.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(EfalColors.LikeRed)
            )
        }
    }
}
