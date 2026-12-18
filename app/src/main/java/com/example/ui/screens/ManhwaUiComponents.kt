package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.network.ManhwaMediaItem
import com.example.network.ManhwaReadScraper
import com.example.ui.components.AppMotion
import com.example.ui.components.GroupedCard
import com.example.ui.components.LocalCardEdgeEffectEnabled
import com.example.ui.components.SettingsColors
import com.example.ui.components.SettingsDivider
import com.example.ui.components.cardEdgeEffect
import com.example.ui.components.sharedShimmerBackground
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

internal const val MANHWA_POSTER_ASPECT_RATIO = 268f / 394f
internal val MANHWA_POSTER_CORNER_RADIUS = 12.dp
internal val MANHWA_POSTER_SHAPE = RoundedCornerShape(MANHWA_POSTER_CORNER_RADIUS)
internal val MANHWA_POSTER_TITLE_GAP = 6.dp
internal val MANHWA_POSTER_TITLE_SLOT_HEIGHT = 20.dp
internal val MANHWA_SPOTLIGHT_CARD_WIDTH = 118.dp

/**
 * Density- and font-scale-aware title slot height shared identically across
 * [ManhwaCleanPosterCard], [ManhwaPosterCardSkeleton], and [ManhwaFailedPlaceholderCard]
 * so card heights never drift or jump during skeleton-to-content transitions.
 */
@Composable
internal fun rememberManhwaPosterTitleSlotHeight(): Dp {
    val density = LocalDensity.current
    return remember(density) {
        maxOf(MANHWA_POSTER_TITLE_SLOT_HEIGHT, with(density) { 18.sp.toDp() })
    }
}

/**
 * Tactile spring press scale applied cleanly in GPU [graphicsLayer] with 0 recompositions
 * on child trees.
 */
@Composable
internal fun Modifier.manhwaPressSpring(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f,
    restingScale: Float = 1f
): Modifier {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (isPressed) pressedScale else restingScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "manhwa_press_spring"
    )
    return this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Smooth GPU-only elastic boundary overscroll stretch for Manhwa scrollable containers.
 *
 * - Reads stretch state exclusively inside [graphicsLayer] (0 recompositions during scroll/drag).
 * - Leaves [allowTopStretch] disabled inside [PullToRefreshBox] so pull-to-refresh gestures
 *   receive unconsumed top overscroll deltas cleanly.
 * - Springs back smoothly when the user releases or the fling finishes.
 */
internal fun Modifier.manhwaElasticOverscroll(
    scrollableState: ScrollableState,
    isHorizontal: Boolean = false,
    allowStartStretch: Boolean = true,
    allowEndStretch: Boolean = true,
    maxStretchScaleDelta: Float = if (isHorizontal) 0.042f else 0.032f
): Modifier = composed {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxDragPx = remember(density) { with(density) { 140.dp.toPx() } }
    val stretchPxState = remember { mutableFloatStateOf(0f) }
    var releaseJob by remember { mutableStateOf<Job?>(null) }

    fun launchSpringBack() {
        val start = stretchPxState.floatValue
        if (abs(start) <= 0.4f) {
            stretchPxState.floatValue = 0f
            return
        }
        releaseJob?.cancel()
        releaseJob = coroutineScope.launch {
            animate(
                initialValue = start,
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) { value, _ ->
                stretchPxState.floatValue = value
            }
            stretchPxState.floatValue = 0f
        }
    }

    LaunchedEffect(scrollableState.isScrollInProgress) {
        if (!scrollableState.isScrollInProgress && abs(stretchPxState.floatValue) > 0.4f) {
            launchSpringBack()
        }
    }

    val nestedScrollConnection = remember(allowStartStretch, allowEndStretch, isHorizontal, maxDragPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val current = stretchPxState.floatValue
                if (abs(current) <= 0.4f) return Offset.Zero
                val delta = if (isHorizontal) available.x else available.y
                if (delta == 0f) return Offset.Zero

                // Pulling back toward neutral relieves overscroll smoothly before scrolling content
                if ((current > 0f && delta < 0f) || (current < 0f && delta > 0f)) {
                    releaseJob?.cancel()
                    val next = if (current > 0f) {
                        (current + delta * 0.7f).coerceAtLeast(0f)
                    } else {
                        (current + delta * 0.7f).coerceAtMost(0f)
                    }
                    val consumedDelta = (next - current) / 0.7f
                    stretchPxState.floatValue = next
                    return if (isHorizontal) Offset(consumedDelta, 0f) else Offset(0f, consumedDelta)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val delta = if (isHorizontal) available.x else available.y
                if (abs(delta) <= 0.1f) return Offset.Zero

                val canAccept = (delta > 0f && allowStartStretch) || (delta < 0f && allowEndStretch)
                if (!canAccept) return Offset.Zero

                releaseJob?.cancel()
                val current = stretchPxState.floatValue
                val currentRatio = (abs(current) / maxDragPx).coerceIn(0f, 1f)
                val resistance = 0.36f * (1f - currentRatio * 0.72f).coerceAtLeast(0.08f)
                val next = (current + delta * resistance).coerceIn(-maxDragPx, maxDragPx)
                stretchPxState.floatValue = next
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                launchSpringBack()
                return Velocity.Zero
            }
        }
    }

    this
        .nestedScroll(nestedScrollConnection)
        .graphicsLayer {
            val raw = stretchPxState.floatValue
            if (abs(raw) <= 0.4f) {
                scaleX = 1f
                scaleY = 1f
                return@graphicsLayer
            }
            val normalized = (abs(raw) / maxDragPx).coerceIn(0f, 1f)
            // Soft quadratic ease-out curve for organic rubber-band feel
            val eased = 1f - (1f - normalized) * (1f - normalized)
            val deltaScale = eased * maxStretchScaleDelta
            if (isHorizontal) {
                scaleX = 1f + deltaScale
                scaleY = 1f - (deltaScale * 0.14f)
                transformOrigin = TransformOrigin(if (raw > 0f) 0f else 1f, 0.5f)
            } else {
                scaleY = 1f + deltaScale
                scaleX = 1f - (deltaScale * 0.10f)
                transformOrigin = TransformOrigin(0.5f, if (raw > 0f) 0f else 1f)
            }
        }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ManhwaCleanPosterCard(
    item: ManhwaMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSaved: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    cardIndex: Int = 0,
    seriesKey: String? = null
) {
    val palette = LocalVaultPalette.current
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val isBetaTest = LocalBetaTestPrivacy.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val isLight = palette.name.equals("light", ignoreCase = true)
    val titleSlotHeight = rememberManhwaPosterTitleSlotHeight()
    val interactionSource = remember { MutableInteractionSource() }

    var isImageLoaded by remember(item.posterUrl) { mutableStateOf(false) }
    var isImageError by remember(item.posterUrl) { mutableStateOf(false) }

    val imageAlphaState = animateFloatAsState(
        targetValue = if (isImageLoaded && !isImageError) 1f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "manhwa_poster_alpha"
    )
    val imageRevealScaleState = animateFloatAsState(
        targetValue = if (isImageLoaded && !isImageError) 1f else 0.965f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "manhwa_poster_reveal_scale"
    )
    val showShimmerOverlay by remember(imageAlphaState) {
        derivedStateOf { imageAlphaState.value < 0.99f }
    }

    val resolvedSeriesKey = remember(item, seriesKey) { seriesKey ?: ManhwaReadScraper.normalizeSeriesKey(item) }
    val badgeSkeletonTint = remember(palette.cardBg, isLight) {
        palette.cardBg.copy(alpha = if (isLight) 0.52f else 0.36f)
    }

    Column(
        modifier = modifier
            .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.965f)
            .clip(MANHWA_POSTER_SHAPE)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = onClick
                    )
                }
            )
            .testTag("manhwa_poster_card_$resolvedSeriesKey")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(MANHWA_POSTER_ASPECT_RATIO)
                .clip(MANHWA_POSTER_SHAPE)
                .background(palette.cardBg)
                .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 12f),
            contentAlignment = Alignment.Center
        ) {
            if (showShimmerOverlay && !isImageError) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - imageAlphaState.value }
                        .background(palette.cardBg)
                        .sharedShimmerBackground(staggerIndex = cardIndex)
                ) {
                    // Skeleton badge silhouettes match real overlay badge positions 1:1
                    if (item.latestChapter.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .width(44.dp)
                                .height(17.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeSkeletonTint)
                        )
                    }
                    if (isSaved || item.rating.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .then(
                                    if (isSaved) Modifier.size(22.dp) else Modifier.width(34.dp).height(15.dp)
                                )
                                .clip(if (isSaved) CircleShape else RoundedCornerShape(6.dp))
                                .background(badgeSkeletonTint)
                        )
                    }
                }
            }

            if (!isImageError && item.posterUrl.isNotBlank()) {
                val posterRequest = remember(item.posterUrl, context) {
                    ImageRequest.Builder(context)
                        .data(item.posterUrl)
                        .addHeader("Referer", "${ManhwaReadScraper.BASE_URL}/")
                        .addHeader("User-Agent", ManhwaReadScraper.effectiveUserAgent())
                        .size(540, 800)
                        .precision(coil.size.Precision.INEXACT)
                        .allowHardware(true)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = posterRequest,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onSuccess = {
                        isImageLoaded = true
                        isImageError = false
                    },
                    onError = {
                        isImageLoaded = true
                        isImageError = true
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = imageAlphaState.value
                            val s = imageRevealScaleState.value
                            scaleX = s
                            scaleY = s
                        }
                        .privacyImageBlur(isBetaTest)
                )
            } else {
                Icon(
                    imageVector = appIcon(AppIconRole.BOOK_OPEN),
                    contentDescription = item.title,
                    tint = palette.textSecondary.copy(alpha = 0.38f),
                    modifier = Modifier.size(34.dp)
                )
            }

            if (item.latestChapter.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 6.dp, vertical = 2.5.dp)
                ) {
                    Text(
                        text = item.latestChapter,
                        color = Color.White,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (item.rating.isNotBlank() && !isSaved) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = appIcon(AppIconRole.STAR, isActive = true),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(9.dp)
                        )
                        Text(
                            text = item.rating,
                            color = Color.White,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            if (isSaved) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.BOOKMARK, isActive = true),
                        contentDescription = "Saved",
                        tint = accent,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(MANHWA_POSTER_TITLE_GAP))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(titleSlotHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = item.title,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                color = palette.textPrimary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
internal fun ManhwaPosterCardSkeleton(
    modifier: Modifier = Modifier,
    cardIndex: Int = 0,
    phaseProvider: (() -> Float)? = null,
    staggerIndex: Int = cardIndex,
    showBadgePlaceholders: Boolean = true
) {
    val palette = LocalVaultPalette.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val isLight = palette.name.equals("light", ignoreCase = true)
    val (baseColor, highlightColor) = rememberHomeShimmerColors()
    val titleSlotHeight = rememberManhwaPosterTitleSlotHeight()
    val titleWidthFraction = remember(cardIndex) {
        when (cardIndex % 4) {
            0 -> 0.78f
            1 -> 0.62f
            2 -> 0.84f
            else -> 0.68f
        }
    }
    val badgePlaceholderTint = remember(palette.cardBg, isLight) {
        palette.cardBg.copy(alpha = if (isLight) 0.52f else 0.36f)
    }
    val shimmerFillModifier: Modifier = if (phaseProvider != null) {
        Modifier.homeShimmerBackground(
            phaseProvider = phaseProvider,
            staggerIndex = staggerIndex,
            baseColor = baseColor,
            highlightColor = highlightColor
        )
    } else {
        Modifier.sharedShimmerBackground(staggerIndex = staggerIndex)
    }

    Column(
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(MANHWA_POSTER_ASPECT_RATIO)
                .clip(MANHWA_POSTER_SHAPE)
                .background(palette.cardBg)
                .then(shimmerFillModifier)
                .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 12f)
        ) {
            if (showBadgePlaceholders) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .width(44.dp)
                        .height(17.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgePlaceholderTint)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .width(34.dp)
                        .height(15.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgePlaceholderTint)
                )
            }
        }
        Spacer(modifier = Modifier.height(MANHWA_POSTER_TITLE_GAP))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(titleSlotHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(titleWidthFraction)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.cardBg)
                    .then(shimmerFillModifier)
            )
        }
    }
}

@Composable
internal fun ManhwaFailedPlaceholderCard(
    catalogTitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardIndex: Int = 0,
    errorMessage: String? = null
) {
    val palette = LocalVaultPalette.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val isLight = palette.name.equals("light", ignoreCase = true)
    val titleSlotHeight = rememberManhwaPosterTitleSlotHeight()
    val interactionSource = remember { MutableInteractionSource() }
    val titleWidthFraction = remember(cardIndex) {
        when (cardIndex % 4) {
            0 -> 0.78f
            1 -> 0.62f
            2 -> 0.84f
            else -> 0.68f
        }
    }
    val staticFillColor = remember(palette.skeletonBg, isLight) {
        palette.skeletonBg.copy(alpha = if (isLight) 0.50f else 0.36f)
    }
    val iconTint = remember(palette.textSecondary, isLight) {
        palette.textSecondary.copy(alpha = if (isLight) 0.72f else 0.66f)
    }
    val hintLabel = remember(errorMessage) {
        val msg = errorMessage.orEmpty()
        when {
            msg.contains("no internet", ignoreCase = true) ||
                msg.contains("offline", ignoreCase = true) ||
                msg.contains("network", ignoreCase = true) ->
                "No internet · Tap to retry"
            msg.isNotBlank() -> "Unavailable · Tap to retry"
            else -> "Tap to reload"
        }
    }

    Column(
        modifier = modifier
            .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.965f)
            .clip(MANHWA_POSTER_SHAPE)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(MANHWA_POSTER_ASPECT_RATIO)
                .clip(MANHWA_POSTER_SHAPE)
                .background(palette.cardBg)
                .background(staticFillColor)
                .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 12f)
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = appIcon(AppIconRole.NO_SIGNAL),
                    contentDescription = "Unavailable - tap to reload $catalogTitle",
                    tint = iconTint,
                    modifier = Modifier.size(26.dp)
                )
                if (cardIndex == 0) {
                    Text(
                        text = hintLabel,
                        color = iconTint,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(MANHWA_POSTER_TITLE_GAP))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(titleSlotHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(titleWidthFraction)
                    .height(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(palette.cardBg)
                    .background(staticFillColor)
            )
        }
    }
}

/**
 * Full-width initial loading header/spotlight skeleton matching the exact geometry of
 * [ManhwaDailyTopSpotlightSection] + active catalog header so Frame 0 transitions smoothly
 * into live Manhwa content with zero vertical jump.
 */
@Composable
internal fun ManhwaInitialBrowseHeaderSkeleton(
    showSpotlight: Boolean,
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val (baseColor, highlightColor) = rememberHomeShimmerColors()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("manhwa_initial_header_skeleton"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showSpotlight) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(174.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.cardBg)
                            .homeShimmerBackground(
                                phaseProvider = phaseProvider,
                                staggerIndex = 0,
                                baseColor = baseColor,
                                highlightColor = highlightColor
                            )
                    )
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(16.dp)
                            .clip(CircleShape)
                            .background(palette.cardBg)
                            .homeShimmerBackground(
                                phaseProvider = phaseProvider,
                                staggerIndex = 1,
                                baseColor = baseColor,
                                highlightColor = highlightColor
                            )
                    )
                }

                LazyRow(
                    userScrollEnabled = false,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(5, key = { "manhwa_init_spot_skel_$it" }) { idx ->
                        ManhwaPosterCardSkeleton(
                            modifier = Modifier.width(MANHWA_SPOTLIGHT_CARD_WIDTH),
                            cardIndex = idx,
                            phaseProvider = phaseProvider,
                            staggerIndex = idx
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .width(136.dp)
                        .height(19.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.cardBg)
                        .homeShimmerBackground(
                            phaseProvider = phaseProvider,
                            staggerIndex = 2,
                            baseColor = baseColor,
                            highlightColor = highlightColor
                        )
                )
                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.cardBg)
                        .homeShimmerBackground(
                            phaseProvider = phaseProvider,
                            staggerIndex = 3,
                            baseColor = baseColor,
                            highlightColor = highlightColor
                        )
                )
            }
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(palette.cardBg)
                    .homeShimmerBackground(
                        phaseProvider = phaseProvider,
                        staggerIndex = 4,
                        baseColor = baseColor,
                        highlightColor = highlightColor
                    )
            )
        }
    }
}

/**
 * Chapter list skeleton matching [ManhwaChapterRow] padding, typography spacing, and 48.dp action slot.
 */
@Composable
internal fun ManhwaSeriesChaptersSkeletonCard(
    colors: SettingsColors,
    modifier: Modifier = Modifier,
    rowCount: Int = 5
) {
    GroupedCard(
        colors = colors,
        modifier = modifier.testTag("manhwa_series_chapters_skeleton")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            repeat(rowCount) { idx ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val titleFrac = when (idx % 3) {
                            0 -> 0.56f
                            1 -> 0.44f
                            else -> 0.64f
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(titleFrac)
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .sharedShimmerBackground(staggerIndex = idx)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.32f)
                                .height(11.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .sharedShimmerBackground(staggerIndex = idx + 1)
                        )
                    }
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .sharedShimmerBackground(staggerIndex = idx + 2)
                        )
                    }
                }
                if (idx < rowCount - 1) {
                    SettingsDivider(colors = colors)
                }
            }
        }
    }
}
