package com.example.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AppMemoryGuard
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild

internal val TOP_EDGE_GRADIENT_BLUR_HEIGHT: Dp = 32.dp
internal val TOP_EDGE_GRADIENT_BLUR_RADIUS: Dp = 11.dp
internal val TOP_EDGE_GRADIENT_BLUR_RAMP: Dp = 20.dp

private val TopEdgeBlurAlphaMask: Brush = Brush.verticalGradient(
    0.00f to Color.Black,
    0.22f to Color.Black.copy(alpha = 0.88f),
    0.48f to Color.Black.copy(alpha = 0.56f),
    0.74f to Color.Black.copy(alpha = 0.22f),
    0.90f to Color.Black.copy(alpha = 0.06f),
    1.00f to Color.Transparent
)

/**
 * Computes a smoothstep [0f, 1f] visibility factor from a grid's top scroll offset so headers
 * sitting at the very top remain crisp and the edge blur fades in seamlessly as content scrolls.
 */
internal fun computeTopEdgeBlurFraction(
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    rampPx: Float,
    enabled: Boolean = true
): Float {
    if (!enabled) return 0f
    if (firstVisibleItemIndex > 0) return 1f
    val safeRamp = rampPx.coerceAtLeast(1f)
    val raw = (firstVisibleItemScrollOffset.coerceAtLeast(0) / safeRamp).coerceIn(0f, 1f)
    return raw * raw * (3f - 2f * raw)
}

/**
 * Remembers a [HazeState] scoped to a scrollable feed when real-time RenderEffect blur is
 * supported (Android 12+) and the device is not under memory pressure.
 */
@Composable
internal fun rememberTopEdgeBlurHazeState(enabled: Boolean = true): HazeState? {
    val isInspection = LocalInspectionMode.current
    val isMemoryConstrained by AppMemoryGuard.isMemoryConstrained.collectAsStateWithLifecycle()
    val supported = enabled &&
        !isInspection &&
        !isMemoryConstrained &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return remember(supported) {
        if (supported) HazeState() else null
    }
}

/**
 * Marks a feed container as the backdrop capture source for [TopEdgeGradientBlurOverlay].
 * Always clips to bounds so elastic overscroll and blur sampling stay strictly inside the feed.
 */
internal fun Modifier.topEdgeBlurSource(hazeState: HazeState?): Modifier {
    return if (hazeState != null) {
        this
            .clipToBounds()
            .haze(state = hazeState)
    } else {
        this.clipToBounds()
    }
}

/**
 * Returns a draw-phase lambda reading [gridState]'s scroll position without forcing caller
 * recompositions during active scrolling.
 */
@Composable
internal fun rememberLazyGridTopBlurFraction(
    gridState: LazyGridState,
    enabled: Boolean = true,
    rampDistance: Dp = TOP_EDGE_GRADIENT_BLUR_RAMP
): () -> Float {
    val rampPx = with(LocalDensity.current) { rampDistance.toPx().coerceAtLeast(1f) }
    val gridStateRef = rememberUpdatedState(gridState)
    val enabledRef = rememberUpdatedState(enabled)
    return remember(rampPx) {
        {
            val state = gridStateRef.value
            computeTopEdgeBlurFraction(
                firstVisibleItemIndex = state.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = state.firstVisibleItemScrollOffset,
                rampPx = rampPx,
                enabled = enabledRef.value
            )
        }
    }
}

/**
 * Subtle, feathered Gradient Mask blur strip anchored beneath pinned chip/filter rows.
 *
 * Uses the bundled Haze library with a vertical alpha mask on Android 12+ layered beneath a
 * smooth multi-stop surface gradient so scrolling posters melt softly into [backgroundColor]
 * with zero hard clipping edge and full touch pass-through. Gracefully falls back to the
 * smooth gradient scrim on older Android versions or low-memory states.
 */
@Composable
internal fun TopEdgeGradientBlurOverlay(
    backgroundColor: Color,
    scrollFractionProvider: () -> Float,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    height: Dp = TOP_EDGE_GRADIENT_BLUR_HEIGHT,
    blurRadius: Dp = TOP_EDGE_GRADIENT_BLUR_RADIUS
) {
    val isVisible by remember(scrollFractionProvider) {
        derivedStateOf { scrollFractionProvider() > 0.002f }
    }
    if (!isVisible) return

    val useRealtimeBlur = hazeState != null && blurRadius > 0.dp
    val hazeStyle = remember(backgroundColor, blurRadius) {
        HazeStyle(
            backgroundColor = backgroundColor,
            tint = HazeTint(Color.Transparent),
            blurRadius = blurRadius,
            noiseFactor = 0f
        )
    }
    val scrimGradient = remember(backgroundColor, useRealtimeBlur) {
        if (useRealtimeBlur) {
            Brush.verticalGradient(
                0.00f to backgroundColor.copy(alpha = 0.96f),
                0.16f to backgroundColor.copy(alpha = 0.68f),
                0.40f to backgroundColor.copy(alpha = 0.34f),
                0.66f to backgroundColor.copy(alpha = 0.12f),
                0.86f to backgroundColor.copy(alpha = 0.03f),
                1.00f to backgroundColor.copy(alpha = 0.00f)
            )
        } else {
            Brush.verticalGradient(
                0.00f to backgroundColor.copy(alpha = 0.98f),
                0.20f to backgroundColor.copy(alpha = 0.80f),
                0.46f to backgroundColor.copy(alpha = 0.46f),
                0.72f to backgroundColor.copy(alpha = 0.16f),
                0.90f to backgroundColor.copy(alpha = 0.04f),
                1.00f to backgroundColor.copy(alpha = 0.00f)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clipToBounds()
            .graphicsLayer {
                alpha = scrollFractionProvider().coerceIn(0f, 1f)
            }
            .then(
                if (useRealtimeBlur) {
                    Modifier.hazeChild(
                        state = hazeState!!,
                        style = hazeStyle
                    ) {
                        mask = TopEdgeBlurAlphaMask
                    }
                } else {
                    Modifier
                }
            )
            .drawBehind {
                drawRect(brush = scrimGradient)
            }
    )
}
