package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.network.EKentaiCategory
import com.example.network.EKentaiGalleryItem
import com.example.network.EKentaiScraper
import com.example.ui.components.AppMotion
import com.example.ui.components.GroupedCard
import com.example.ui.components.LocalCardEdgeEffectEnabled
import com.example.ui.components.SettingsColors
import com.example.ui.components.cardEdgeEffect
import com.example.ui.components.sharedShimmerBackground
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur
import java.util.Locale

internal const val EKENTAI_POSTER_ASPECT_RATIO = 268f / 394f
internal val EKENTAI_POSTER_CORNER_RADIUS = 12.dp
internal val EKENTAI_POSTER_SHAPE = RoundedCornerShape(EKENTAI_POSTER_CORNER_RADIUS)
internal val EKENTAI_POSTER_TITLE_GAP = 6.dp
internal val EKENTAI_POSTER_TITLE_SLOT_HEIGHT = 20.dp

/**
 * Density- and font-scale-aware title slot height shared identically across
 * [EKentaiCleanPosterCard], [EKentaiPosterCardSkeleton], and [EKentaiFailedPlaceholderCard]
 * so card heights stay pixel-locked across skeleton-to-content transitions and font scales.
 */
@Composable
internal fun rememberEKentaiPosterTitleSlotHeight(): Dp {
    val density = LocalDensity.current
    return remember(density) {
        maxOf(EKENTAI_POSTER_TITLE_SLOT_HEIGHT, with(density) { 18.sp.toDp() })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun EKentaiCleanPosterCard(
    item: EKentaiGalleryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSaved: Boolean = false,
    favCat: Int? = null,
    favNote: String? = null,
    lastReadPage: Int? = null,
    onLongClick: (() -> Unit)? = null,
    cardIndex: Int = 0
) {
    val palette = LocalVaultPalette.current
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val isBetaTest = LocalBetaTestPrivacy.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val isLight = palette.name.equals("light", ignoreCase = true)
    val titleSlotHeight = rememberEKentaiPosterTitleSlotHeight()
    val interactionSource = remember { MutableInteractionSource() }

    var isImageLoaded by remember(item.coverUrl) { mutableStateOf(false) }
    var isImageError by remember(item.coverUrl) { mutableStateOf(false) }

    val imageAlphaState = animateFloatAsState(
        targetValue = if (isImageLoaded && !isImageError) 1f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "ekentai_poster_alpha"
    )
    val imageRevealScaleState = animateFloatAsState(
        targetValue = if (isImageLoaded && !isImageError) 1f else 0.965f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "ekentai_poster_reveal_scale"
    )
    val showShimmerOverlay by remember(imageAlphaState) {
        derivedStateOf { imageAlphaState.value < 0.99f }
    }

    val key = remember(item) { EKentaiScraper.normalizeGalleryKey(item) }
    val categoryEnum = remember(item.category) { EKentaiCategory.fromLabel(item.category) }
    val categoryColor = remember(categoryEnum) { Color(categoryEnum.colorHex) }
    val badgeSkeletonTint = remember(palette.cardBg, isLight) {
        palette.cardBg.copy(alpha = if (isLight) 0.52f else 0.36f)
    }
    val bottomBadgeText = remember(item.pages, lastReadPage) {
        when {
            lastReadPage != null && lastReadPage > 0 && item.pages > 0 -> "P.${lastReadPage + 1}/${item.pages}"
            item.pages > 0 -> "${item.pages}p"
            else -> ""
        }
    }

    Column(
        modifier = modifier
            .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.965f)
            .clip(EKENTAI_POSTER_SHAPE)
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
            .testTag("ekentai_poster_card_$key")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(EKENTAI_POSTER_ASPECT_RATIO)
                .clip(EKENTAI_POSTER_SHAPE)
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
                    // Skeleton badge silhouettes mirror real corner badge positions 1:1
                    if (item.category.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                                .width(50.dp)
                                .height(15.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeSkeletonTint)
                        )
                    }
                    if (bottomBadgeText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .width(38.dp)
                                .height(17.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeSkeletonTint)
                        )
                    }
                    if (isSaved || item.rating > 0f) {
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

            if (!isImageError && item.coverUrl.isNotBlank()) {
                val posterRequest = remember(item.coverUrl, context) {
                    ImageRequest.Builder(context)
                        .data(item.coverUrl)
                        .addHeader("Referer", "${EKentaiScraper.BASE_URL}/")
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
                    imageVector = appIcon(AppIconRole.EKENTAI),
                    contentDescription = item.title,
                    tint = palette.textSecondary.copy(alpha = 0.38f),
                    modifier = Modifier.size(34.dp)
                )
            }

            if (item.category.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(categoryColor.copy(alpha = 0.90f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = categoryEnum.displayName,
                        color = Color.White,
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (bottomBadgeText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.70f))
                        .padding(horizontal = 6.dp, vertical = 2.5.dp)
                ) {
                    Text(
                        text = bottomBadgeText,
                        color = Color.White,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            if (isSaved) {
                val favBadgeColor = favCat?.let { idx ->
                    Color(EKentaiScraper.DEFAULT_FAVORITE_CATEGORY_COLORS.getOrElse(idx.coerceIn(0, 9)) { 0xFF42A5F5 })
                } ?: accent
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.BOOKMARK, isActive = true),
                        contentDescription = favNote?.takeIf { it.isNotBlank() } ?: "Saved",
                        tint = favBadgeColor,
                        modifier = Modifier.size(12.dp)
                    )
                }
            } else if (item.rating > 0f) {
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
                            text = String.format(Locale.US, "%.1f", item.rating),
                            color = Color.White,
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(EKENTAI_POSTER_TITLE_GAP))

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
internal fun EKentaiPosterCardSkeleton(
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
    val titleSlotHeight = rememberEKentaiPosterTitleSlotHeight()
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
        modifier = modifier.clip(EKENTAI_POSTER_SHAPE)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(EKENTAI_POSTER_ASPECT_RATIO)
                .clip(EKENTAI_POSTER_SHAPE)
                .background(palette.cardBg)
                .then(shimmerFillModifier)
                .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 12f)
        ) {
            if (showBadgePlaceholders) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .width(50.dp)
                        .height(15.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgePlaceholderTint)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .width(38.dp)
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
        Spacer(modifier = Modifier.height(EKENTAI_POSTER_TITLE_GAP))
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
internal fun EKentaiFailedPlaceholderCard(
    feedLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardIndex: Int = 0,
    errorMessage: String? = null
) {
    val palette = LocalVaultPalette.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val isLight = palette.name.equals("light", ignoreCase = true)
    val titleSlotHeight = rememberEKentaiPosterTitleSlotHeight()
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
            .clip(EKENTAI_POSTER_SHAPE)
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
                .aspectRatio(EKENTAI_POSTER_ASPECT_RATIO)
                .clip(EKENTAI_POSTER_SHAPE)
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
                    contentDescription = "Unavailable - tap to reload $feedLabel",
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

        Spacer(modifier = Modifier.height(EKENTAI_POSTER_TITLE_GAP))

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
 * Full-width initial loading header skeleton matching the exact geometry of the
 * `ekentai_feed_header` section title row so Frame 0 transitions smoothly into live
 * E-Kentai browse content with zero vertical jump.
 */
@Composable
internal fun EKentaiInitialBrowseHeaderSkeleton(
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val (baseColor, highlightColor) = rememberHomeShimmerColors()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("ekentai_initial_header_skeleton"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(156.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.cardBg)
                .homeShimmerBackground(
                    phaseProvider = phaseProvider,
                    staggerIndex = 0,
                    baseColor = baseColor,
                    highlightColor = highlightColor
                )
        )
    }
}

/**
 * Gallery detail loading skeleton mirroring tag groups and the 4-column thumbnail grid
 * in [EKentaiGalleryScreen] instead of a generic spinner box.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EKentaiGalleryDetailsSkeleton(
    colors: SettingsColors,
    modifier: Modifier = Modifier
) {
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ekentai_gallery_loading"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .width(180.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .sharedShimmerBackground(staggerIndex = 0)
        )

        GroupedCard(
            colors = colors,
            contentPadding = PaddingValues(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val chipWidths = remember {
                    listOf(
                        listOf(64.dp, 88.dp, 54.dp, 72.dp),
                        listOf(78.dp, 58.dp, 96.dp, 68.dp, 52.dp),
                        listOf(70.dp, 84.dp, 62.dp)
                    )
                }
                chipWidths.forEachIndexed { groupIdx, rowChips ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .width(68.dp)
                                .height(11.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .sharedShimmerBackground(staggerIndex = groupIdx)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowChips.forEachIndexed { chipIdx, width ->
                                Box(
                                    modifier = Modifier
                                        .width(width)
                                        .height(26.dp)
                                        .clip(CircleShape)
                                        .sharedShimmerBackground(staggerIndex = groupIdx + chipIdx + 1)
                                )
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .width(96.dp)
                .height(14.dp)
                .clip(RoundedCornerShape(4.dp))
                .sharedShimmerBackground(staggerIndex = 2)
        )

        repeat(2) { rowIdx ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repeat(4) { colIdx ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(EKENTAI_POSTER_ASPECT_RATIO)
                            .clip(RoundedCornerShape(8.dp))
                            .sharedShimmerBackground(staggerIndex = rowIdx * 4 + colIdx)
                            .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 8f)
                    )
                }
            }
        }
    }
}
