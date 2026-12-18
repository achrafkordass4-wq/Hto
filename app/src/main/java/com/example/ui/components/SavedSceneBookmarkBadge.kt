package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.data.util.SavedSceneLookup
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon

val LocalSavedSceneLookup = compositionLocalOf { SavedSceneLookup.EMPTY }

/**
 * Compact top-right circular bookmark badge displayed on scene covers whenever the scene
 * is saved in the user's Vault. Uses physical [AbsoluteAlignment.TopRight] so it remains
 * anchored to the top-right corner regardless of system layout direction.
 */
@Composable
fun BoxScope.SavedSceneBookmarkBadge(
    sceneId: String,
    alphaMultiplier: Float = 1f,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val effectiveAlpha = alphaMultiplier.coerceIn(0f, 1f)
    if (effectiveAlpha <= 0.001f) return

    val badgeSize = if (compact) 20.dp else 24.dp
    val iconSize = if (compact) 11.dp else 13.dp
    val edgePadding = if (compact) 5.dp else 7.dp
    val borderWidth = if (compact) 0.65.dp else 0.75.dp

    Box(
        modifier = modifier
            .align(AbsoluteAlignment.TopRight)
            .zIndex(3f)
            .padding(edgePadding)
            .graphicsLayer { alpha = effectiveAlpha }
            .size(badgeSize)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.64f))
            .border(
                width = borderWidth,
                color = Color.White.copy(alpha = 0.22f),
                shape = CircleShape
            )
            .testTag("scene_cover_bookmark_badge_$sceneId"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = appIcon(AppIconRole.BOOKMARK, isActive = true),
            contentDescription = "Saved Scene",
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}
