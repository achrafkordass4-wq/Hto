package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAccentColor

/**
 * Shared 16:9 inline resolution & extraction overlay.
 * Uses the single unified centered [AppCircularLoadingIndicator] matching the video player.
 */
@Composable
fun InlineResolutionOverlay(
    statusText: String?,
    onStopClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color.Black,
    statusTextColor: Color = Color.White,
    stopButtonContainerColor: Color = Color.Transparent,
    stopButtonContentColor: Color = Color.White,
    stopButtonBorderColor: Color = Color.Transparent,
    stopButtonTestTag: String = "inline_resolution_stop_button"
) {
    val isDarkBg = backgroundColor.luminance() < 0.5f
    val indicatorColor = if (isDarkBg) Color.White else LocalAccentColor.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        AppCircularLoadingIndicator(
            color = indicatorColor,
            trackColor = indicatorColor.copy(alpha = 0.22f),
            strokeWidth = 3.dp,
            modifier = Modifier
                .size(38.dp)
                .align(Alignment.Center)
        )
    }
}
