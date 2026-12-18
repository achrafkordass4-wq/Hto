package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.network.KanimeSortOrder
import com.example.network.KanimeTag
import com.example.network.KstreamMediaItem
import com.example.ui.components.AppMotion
import com.example.ui.components.LocalCardEdgeEffectEnabled
import com.example.ui.components.SettingsBottomSheetActionRow
import com.example.ui.components.SettingsExpandableVisibility
import com.example.ui.components.SettingsModalBottomSheet
import com.example.ui.components.SettingsMotion
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.SettingsTokens
import com.example.ui.components.cardEdgeEffect
import com.example.ui.components.rememberSettingsColors
import com.example.ui.components.sharedShimmerBackground
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur

internal const val KANIME_POSTER_ASPECT_RATIO = 268f / 394f
internal const val KANIME_WIDE_ASPECT_RATIO = 16f / 9f

internal val KANIME_POSTER_CORNER_RADIUS = 12.dp
internal val KANIME_POSTER_SHAPE = RoundedCornerShape(KANIME_POSTER_CORNER_RADIUS)
internal val KANIME_THUMB_CORNER_RADIUS = 10.dp
internal val KANIME_THUMB_SHAPE = RoundedCornerShape(KANIME_THUMB_CORNER_RADIUS)
internal val KANIME_COMPACT_CARD_CORNER_RADIUS = 16.dp
internal val KANIME_COMPACT_CARD_SHAPE = RoundedCornerShape(KANIME_COMPACT_CARD_CORNER_RADIUS)
internal val KANIME_STAGE_CORNER_RADIUS = 20.dp
internal val KANIME_STAGE_SHAPE = RoundedCornerShape(KANIME_STAGE_CORNER_RADIUS)
internal val KANIME_SURFACE_CARD_SHAPE = RoundedCornerShape(SettingsTokens.CardRadius)
internal val KANIME_BADGE_CORNER_RADIUS = 6.dp
internal val KANIME_BADGE_SHAPE = RoundedCornerShape(KANIME_BADGE_CORNER_RADIUS)
internal val KANIME_SKELETON_LINE_SHAPE = RoundedCornerShape(5.dp)

internal val KANIME_POSTER_TITLE_GAP = 6.dp
internal val KANIME_POSTER_TITLE_SLOT_HEIGHT = 20.dp
internal val KANIME_SPOTLIGHT_CARD_WIDTH = 120.dp
internal val KANIME_POSTER_BADGE_HEIGHT = 18.dp
internal val KANIME_POSTER_BADGE_INSET = 6.dp
internal val KANIME_META_BADGE_HEIGHT = 22.dp

internal val KANIME_GRID_HORIZONTAL_PADDING = 12.dp
internal val KANIME_GRID_HORIZONTAL_SPACING = 10.dp
internal val KANIME_GRID_VERTICAL_SPACING = 14.dp
internal val KANIME_ROW_ITEM_SPACING = 10.dp
internal val KANIME_SECTION_HEADER_HEIGHT = 48.dp
internal val KANIME_SECTION_BOTTOM_PADDING = 4.dp

internal val KANIME_CHIP_VISUAL_HEIGHT = 36.dp
internal val KANIME_CHIP_TOUCH_HEIGHT = 48.dp
internal val KANIME_FILTER_TAG_VISUAL_HEIGHT = 32.dp

internal val KANIME_CONTINUE_CARD_WIDTH = 216.dp
internal val KANIME_CONTINUE_THUMB_WIDTH = 46.dp
internal val KANIME_DETAILS_POSTER_WIDTH = 68.dp
internal val KANIME_EPISODE_ROW_THUMB_WIDTH = 44.dp
internal val KANIME_HISTORY_THUMB_WIDTH = 56.dp
internal val KANIME_GALLERY_THUMB_WIDTH = 204.dp

internal val KANIME_WATCH_TOP_PADDING = 8.dp
internal val KANIME_WATCH_SECTION_SPACING = 14.dp
internal val KANIME_WATCH_CARD_PADDING = 14.dp
internal val KANIME_WATCH_MAX_WIDTH = 840.dp
internal val KANIME_EPISODE_ROW_HORIZONTAL_PADDING = 12.dp
internal val KANIME_EPISODE_ROW_VERTICAL_PADDING = 10.dp
internal val KANIME_INFO_ROW_HEIGHT = 20.dp
internal val KANIME_INFO_ROW_SPACING = 6.dp

internal fun kanimeGridColumns(maxWidth: Dp): Int = when {
    maxWidth >= 760.dp -> 5
    maxWidth >= 520.dp -> 4
    else -> 3
}

internal fun KanimeSortOrder.iconRole(): AppIconRole = when (this) {
    KanimeSortOrder.RECENTLY_UPLOADED -> AppIconRole.UPLOAD
    KanimeSortOrder.RECENTLY_RELEASED -> AppIconRole.CALENDAR
    KanimeSortOrder.OLDEST_UPLOADS -> AppIconRole.HISTORY
    KanimeSortOrder.OLDEST_RELEASES -> AppIconRole.COMPRESS
    KanimeSortOrder.VIEW_COUNT -> AppIconRole.VISIBILITY
    KanimeSortOrder.AZ -> AppIconRole.SORT_ASC
    KanimeSortOrder.ZA -> AppIconRole.SORT_DESC
}

internal fun kanimeImageReferer(url: String): String? = when {
    url.contains("hstream.moe", ignoreCase = true) -> "https://hstream.moe/"
    url.contains("watchhentai.net", ignoreCase = true) -> "https://watchhentai.net/"
    url.contains("hentaimama.io", ignoreCase = true) -> "https://hentaimama.io/"
    else -> null
}

@Composable
internal fun rememberKanimeLineSlotHeight(lineHeight: TextUnit, minHeight: Dp): Dp {
    val density = LocalDensity.current
    return remember(density, lineHeight, minHeight) {
        maxOf(minHeight, with(density) { lineHeight.toDp() })
    }
}

@Composable
internal fun rememberKanimePosterTitleSlotHeight(): Dp =
    rememberKanimeLineSlotHeight(lineHeight = 18.sp, minHeight = KANIME_POSTER_TITLE_SLOT_HEIGHT)

@Composable
internal fun rememberKanimeContinueCardHeight(): Dp {
    val density = LocalDensity.current
    return remember(density) {
        val thumbHeight = KANIME_CONTINUE_THUMB_WIDTH / KANIME_POSTER_ASPECT_RATIO
        val textHeight = with(density) { (16.sp * 2).toDp() + 15.sp.toDp() } + 4.dp
        maxOf(thumbHeight, textHeight) + 16.dp
    }
}

@Composable
internal fun KanimeSkeletonBlock(
    modifier: Modifier = Modifier,
    shape: Shape = KANIME_SKELETON_LINE_SHAPE,
    phaseProvider: (() -> Float)? = null,
    staggerIndex: Int = 0,
    baseColor: Color? = null,
    highlightColor: Color? = null,
    containerColor: Color? = null
) {
    val palette = LocalVaultPalette.current
    val (defaultBase, defaultHighlight) = rememberHomeShimmerColors()
    val resolvedBase = baseColor ?: defaultBase
    val resolvedHighlight = highlightColor ?: defaultHighlight
    val shimmerMod = if (phaseProvider != null) {
        Modifier.homeShimmerBackground(
            phaseProvider = phaseProvider,
            staggerIndex = staggerIndex,
            baseColor = resolvedBase,
            highlightColor = resolvedHighlight
        )
    } else {
        Modifier.sharedShimmerBackground(staggerIndex = staggerIndex)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .then(if (containerColor != null) Modifier.background(containerColor) else Modifier.background(palette.cardBg))
            .then(shimmerMod)
    )
}

@Composable
internal fun KanimeShimmerImage(
    url: String,
    contentDescription: String?,
    shape: Shape,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    containerColor: Color? = null,
    staggerIndex: Int = 0,
    phaseProvider: (() -> Float)? = null,
    requestWidth: Int? = null,
    requestHeight: Int? = null,
    edgeCornerRadiusDp: Float? = null,
    fallbackIcon: AppIconRole = AppIconRole.IMAGE,
    fallbackIconSize: Dp = 20.dp,
    fallbackTint: Color? = null,
    isBetaTest: Boolean = LocalBetaTestPrivacy.current
) {
    val palette = LocalVaultPalette.current
    val context = LocalContext.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val bgColor = containerColor ?: palette.cardBg
    val iconTint = fallbackTint ?: palette.textSecondary.copy(alpha = 0.38f)

    var isLoaded by remember(url) { mutableStateOf(false) }
    var isError by remember(url) { mutableStateOf(false) }
    val alphaState = animateFloatAsState(
        targetValue = if (isLoaded && !isError && url.isNotBlank()) 1f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "kanime_shimmer_img_alpha"
    )
    val scaleState = animateFloatAsState(
        targetValue = if (isLoaded && !isError && url.isNotBlank()) 1f else 0.97f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "kanime_shimmer_img_scale"
    )
    val showShimmer by remember(alphaState, isError, url) {
        derivedStateOf { url.isNotBlank() && !isError && alphaState.value < 0.99f }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor)
            .then(
                if (edgeCornerRadiusDp != null) {
                    Modifier.cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = edgeCornerRadiusDp)
                } else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        if (showShimmer) {
            KanimeSkeletonBlock(
                shape = shape,
                phaseProvider = phaseProvider,
                staggerIndex = staggerIndex,
                containerColor = bgColor,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - alphaState.value }
            )
        }
        if (url.isNotBlank() && !isError) {
            val request = remember(url, context, requestWidth, requestHeight) {
                ImageRequest.Builder(context)
                    .data(url)
                    .apply {
                        kanimeImageReferer(url)?.let { addHeader("Referer", it) }
                        if (requestWidth != null && requestHeight != null) {
                            size(requestWidth, requestHeight)
                            precision(coil.size.Precision.INEXACT)
                        }
                    }
                    .allowHardware(true)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onSuccess = {
                    isLoaded = true
                    isError = false
                },
                onError = {
                    isLoaded = true
                    isError = true
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = alphaState.value
                        val s = scaleState.value
                        scaleX = s
                        scaleY = s
                    }
                    .privacyImageBlur(isBetaTest)
            )
        } else {
            Icon(
                imageVector = appIcon(fallbackIcon),
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(fallbackIconSize)
            )
        }
    }
}

@Composable
internal fun KanimeClientChip(
    label: String,
    iconRole: AppIconRole?,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0
) {
    val settingsColors = rememberSettingsColors()
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (selected) accent else settingsColors.buttonContainer,
        animationSpec = AppMotion.DefaultColorSpec,
        label = "kanime_chip_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else settingsColors.textPrimary,
        animationSpec = AppMotion.DefaultColorSpec,
        label = "kanime_chip_fg"
    )

    Box(
        modifier = modifier
            .heightIn(min = KANIME_CHIP_TOUCH_HEIGHT)
            .widthIn(min = KANIME_CHIP_TOUCH_HEIGHT)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.94f)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .height(KANIME_CHIP_VISUAL_HEIGHT)
                .clip(CircleShape)
                .background(bgColor)
                .indication(interactionSource, LocalIndication.current)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (iconRole != null) {
                Icon(
                    imageVector = appIcon(iconRole, isActive = selected),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                color = contentColor,
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            if (badgeCount > 0 && !selected) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
        }
    }
}

@Composable
internal fun KanimeActiveFilterTag(
    text: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showClose: Boolean = true,
    trailingIcon: AppIconRole? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedTrailing = trailingIcon ?: if (showClose) AppIconRole.CANCEL_CLOSE else null
    Box(
        modifier = modifier
            .heightIn(min = KANIME_CHIP_TOUCH_HEIGHT)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.94f)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )
                .height(KANIME_FILTER_TAG_VISUAL_HEIGHT)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f))
                .border(1.dp, accent.copy(alpha = 0.35f), CircleShape)
                .indication(interactionSource, LocalIndication.current)
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = text,
                color = accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (resolvedTrailing != null) {
                Icon(
                    imageVector = appIcon(resolvedTrailing),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun KanimePosterCornerBadge(
    text: String,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 9.5.sp,
    fontWeight: FontWeight = FontWeight.Bold
) {
    Box(
        modifier = modifier
            .padding(KANIME_POSTER_BADGE_INSET)
            .height(KANIME_POSTER_BADGE_HEIGHT)
            .clip(KANIME_BADGE_SHAPE)
            .background(backgroundColor)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = fontSize,
            lineHeight = 11.sp,
            fontWeight = fontWeight,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun KanimeCleanPosterCard(
    item: KstreamMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isSaved: Boolean = false,
    cardIndex: Int = 0,
    rankBadge: Int? = null
) {
    val palette = LocalVaultPalette.current
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val isBetaTest = LocalBetaTestPrivacy.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val isLight = palette.name.equals("light", ignoreCase = true)
    val titleSlotHeight = rememberKanimePosterTitleSlotHeight()
    val interactionSource = remember { MutableInteractionSource() }

    var isImageLoaded by remember(item.posterUrl) { mutableStateOf(false) }
    var isImageError by remember(item.posterUrl) { mutableStateOf(false) }

    val imageAlphaState = animateFloatAsState(
        targetValue = if (isImageLoaded && !isImageError) 1f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "kanime_poster_alpha"
    )
    val imageRevealScaleState = animateFloatAsState(
        targetValue = if (isImageLoaded && !isImageError) 1f else 0.965f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "kanime_poster_reveal_scale"
    )
    val showShimmerOverlay by remember(imageAlphaState) {
        derivedStateOf { imageAlphaState.value < 0.99f }
    }

    val badgeSkeletonTint = remember(palette.cardBg, isLight) {
        palette.cardBg.copy(alpha = if (isLight) 0.52f else 0.36f)
    }
    val bottomBadge = item.episodeLabel.ifBlank { item.qualityBadge }
    val showTopEndQuality = !isSaved && item.qualityBadge.isNotBlank() && bottomBadge != item.qualityBadge
    val showUncensoredPill = item.isUncensored && rankBadge == null

    Column(
        modifier = modifier
            .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.965f)
            .clip(KANIME_POSTER_SHAPE)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick,
                        onLongClick = onLongClick
                    )
                } else {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
                }
            )
            .testTag("kanime_poster_card_${item.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(KANIME_POSTER_ASPECT_RATIO)
                .clip(KANIME_POSTER_SHAPE)
                .background(palette.cardBg)
                .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = KANIME_POSTER_CORNER_RADIUS.value),
            contentAlignment = Alignment.Center
        ) {
            if (showShimmerOverlay && !isImageError && item.posterUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = 1f - imageAlphaState.value }
                        .background(palette.cardBg)
                        .sharedShimmerBackground(staggerIndex = cardIndex)
                ) {
                    if (rankBadge != null || showUncensoredPill) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(KANIME_POSTER_BADGE_INSET)
                                .width(if (rankBadge != null) 28.dp else 34.dp)
                                .height(KANIME_POSTER_BADGE_HEIGHT)
                                .clip(KANIME_BADGE_SHAPE)
                                .background(badgeSkeletonTint)
                        )
                    }
                    if (bottomBadge.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(KANIME_POSTER_BADGE_INSET)
                                .width(38.dp)
                                .height(KANIME_POSTER_BADGE_HEIGHT)
                                .clip(KANIME_BADGE_SHAPE)
                                .background(badgeSkeletonTint)
                        )
                    }
                    if (isSaved) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(KANIME_POSTER_BADGE_INSET)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(badgeSkeletonTint)
                        )
                    } else if (showTopEndQuality) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(KANIME_POSTER_BADGE_INSET)
                                .width(32.dp)
                                .height(KANIME_POSTER_BADGE_HEIGHT)
                                .clip(KANIME_BADGE_SHAPE)
                                .background(badgeSkeletonTint)
                        )
                    }
                }
            }

            if (!isImageError && item.posterUrl.isNotBlank()) {
                val posterRequest = remember(item.posterUrl, context) {
                    ImageRequest.Builder(context)
                        .data(item.posterUrl)
                        .apply { kanimeImageReferer(item.posterUrl)?.let { addHeader("Referer", it) } }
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
                    imageVector = appIcon(AppIconRole.IMAGE),
                    contentDescription = stringResource(R.string.kanime_ep_image_error),
                    tint = palette.textSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(34.dp)
                )
            }

            val badgeAlpha = if (isImageError || item.posterUrl.isBlank()) 1f else imageAlphaState.value
            if (rankBadge != null) {
                KanimePosterCornerBadge(
                    text = "#$rankBadge",
                    backgroundColor = if (rankBadge <= 3) accent else Color.Black.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer { alpha = badgeAlpha }
                )
            } else if (showUncensoredPill) {
                KanimePosterCornerBadge(
                    text = stringResource(R.string.kanime_uncensored_short),
                    backgroundColor = accent.copy(alpha = 0.88f),
                    fontSize = 9.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer { alpha = badgeAlpha }
                )
            }

            if (bottomBadge.isNotBlank()) {
                KanimePosterCornerBadge(
                    text = bottomBadge,
                    backgroundColor = Color.Black.copy(alpha = 0.68f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .graphicsLayer { alpha = badgeAlpha }
                )
            }

            if (isSaved) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(KANIME_POSTER_BADGE_INSET)
                        .size(22.dp)
                        .graphicsLayer { alpha = badgeAlpha }
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.BOOKMARK, isActive = true),
                        contentDescription = stringResource(R.string.kanime_saved_badge_cd),
                        tint = accent,
                        modifier = Modifier.size(12.dp)
                    )
                }
            } else if (showTopEndQuality) {
                KanimePosterCornerBadge(
                    text = item.qualityBadge,
                    backgroundColor = Color.Black.copy(alpha = 0.68f),
                    fontSize = 9.sp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .graphicsLayer { alpha = badgeAlpha }
                )
            }
        }

        Spacer(modifier = Modifier.height(KANIME_POSTER_TITLE_GAP))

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
internal fun KanimePosterCardSkeleton(
    modifier: Modifier = Modifier,
    cardIndex: Int = 0,
    phaseProvider: (() -> Float)? = null,
    staggerIndex: Int = cardIndex,
    showTopStartBadge: Boolean = false,
    showBottomStartBadge: Boolean = false
) {
    val palette = LocalVaultPalette.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val isLight = palette.name.equals("light", ignoreCase = true)
    val (baseColor, highlightColor) = rememberHomeShimmerColors()
    val titleSlotHeight = rememberKanimePosterTitleSlotHeight()
    val titleWidthFraction = remember(cardIndex) {
        when (cardIndex % 4) {
            0 -> 0.78f
            1 -> 0.62f
            2 -> 0.84f
            else -> 0.68f
        }
    }
    val badgeSkeletonTint = remember(palette.cardBg, isLight) {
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

    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(KANIME_POSTER_ASPECT_RATIO)
                .clip(KANIME_POSTER_SHAPE)
                .background(palette.cardBg)
                .then(shimmerFillModifier)
                .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = KANIME_POSTER_CORNER_RADIUS.value)
        ) {
            if (showTopStartBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(KANIME_POSTER_BADGE_INSET)
                        .width(28.dp)
                        .height(KANIME_POSTER_BADGE_HEIGHT)
                        .clip(KANIME_BADGE_SHAPE)
                        .background(badgeSkeletonTint)
                )
            }
            if (showBottomStartBadge) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(KANIME_POSTER_BADGE_INSET)
                        .width(38.dp)
                        .height(KANIME_POSTER_BADGE_HEIGHT)
                        .clip(KANIME_BADGE_SHAPE)
                        .background(badgeSkeletonTint)
                )
            }
        }
        Spacer(modifier = Modifier.height(KANIME_POSTER_TITLE_GAP))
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
                    .clip(KANIME_SKELETON_LINE_SHAPE)
                    .background(palette.cardBg)
                    .then(shimmerFillModifier)
            )
        }
    }
}

@Composable
internal fun KanimeCatalogSectionHeaderSkeleton(
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier,
    hasLeadingIcon: Boolean = false,
    hasSubtitle: Boolean = false,
    hasAction: Boolean = false,
    titleWidth: Dp = 142.dp,
    subtitleWidth: Dp = 104.dp,
    actionWidth: Dp = 56.dp,
    staggerOffset: Int = 0
) {
    val palette = LocalVaultPalette.current
    val (baseColor, highlightColor) = rememberHomeShimmerColors()
    val titleSlotHeight = rememberKanimeLineSlotHeight(lineHeight = 20.sp, minHeight = 20.dp)
    val subtitleSlotHeight = rememberKanimeLineSlotHeight(lineHeight = 15.sp, minHeight = 15.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(KANIME_SECTION_HEADER_HEIGHT)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (hasLeadingIcon) {
                KanimeSkeletonBlock(
                    shape = CircleShape,
                    phaseProvider = phaseProvider,
                    staggerIndex = staggerOffset,
                    baseColor = baseColor,
                    highlightColor = highlightColor,
                    containerColor = palette.cardBg,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Box(
                    modifier = Modifier.height(titleSlotHeight),
                    contentAlignment = Alignment.CenterStart
                ) {
                    KanimeSkeletonBlock(
                        shape = KANIME_SKELETON_LINE_SHAPE,
                        phaseProvider = phaseProvider,
                        staggerIndex = staggerOffset + 1,
                        baseColor = baseColor,
                        highlightColor = highlightColor,
                        containerColor = palette.cardBg,
                        modifier = Modifier
                            .width(titleWidth)
                            .height(15.dp)
                    )
                }
                if (hasSubtitle) {
                    Box(
                        modifier = Modifier.height(subtitleSlotHeight),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        KanimeSkeletonBlock(
                            shape = KANIME_SKELETON_LINE_SHAPE,
                            phaseProvider = phaseProvider,
                            staggerIndex = staggerOffset + 2,
                            baseColor = baseColor,
                            highlightColor = highlightColor,
                            containerColor = palette.cardBg,
                            modifier = Modifier
                                .width(subtitleWidth)
                                .height(11.dp)
                        )
                    }
                }
            }
        }
        if (hasAction) {
            Box(
                modifier = Modifier
                    .height(KANIME_SECTION_HEADER_HEIGHT)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                KanimeSkeletonBlock(
                    shape = CircleShape,
                    phaseProvider = phaseProvider,
                    staggerIndex = staggerOffset + 3,
                    baseColor = baseColor,
                    highlightColor = highlightColor,
                    containerColor = palette.cardBg,
                    modifier = Modifier
                        .width(actionWidth)
                        .height(14.dp)
                )
            }
        }
    }
}

@Composable
internal fun KanimeFailedPlaceholderCard(
    catalogTitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardIndex: Int = 0,
    errorMessage: String? = null
) {
    val palette = LocalVaultPalette.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val isLight = palette.name.equals("light", ignoreCase = true)
    val titleSlotHeight = rememberKanimePosterTitleSlotHeight()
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
            .clip(KANIME_POSTER_SHAPE)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(KANIME_POSTER_ASPECT_RATIO)
                .clip(KANIME_POSTER_SHAPE)
                .background(palette.cardBg)
                .background(staticFillColor)
                .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = KANIME_POSTER_CORNER_RADIUS.value)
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

        Spacer(modifier = Modifier.height(KANIME_POSTER_TITLE_GAP))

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
                    .clip(KANIME_SKELETON_LINE_SHAPE)
                    .background(palette.cardBg)
                    .background(staticFillColor)
            )
        }
    }
}

@Composable
internal fun KanimeErrorActionBanner(
    errorMessage: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val retryInteraction = remember { MutableInteractionSource() }
    val isOffline = errorMessage.contains("no internet", ignoreCase = true) ||
        errorMessage.contains("offline", ignoreCase = true)

    Column(
        modifier = modifier
            .animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize)
            .clip(KANIME_SURFACE_CARD_SHAPE)
            .background(settingsColors.cardContainer)
            .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = SettingsTokens.CardRadius.value)
            .padding(KANIME_WATCH_CARD_PADDING),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = appIcon(AppIconRole.NO_SIGNAL),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        if (isOffline) R.string.kanime_error_offline_title else R.string.kanime_error_generic_title
                    ),
                    color = settingsColors.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (errorMessage.isNotBlank()) {
                    Text(
                        text = errorMessage,
                        color = settingsColors.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .manhwaPressSpring(retryInteraction, pressedScale = 0.97f)
                .clip(CircleShape)
                .background(accent)
                .clickable(
                    interactionSource = retryInteraction,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onRetry
                )
                .testTag("kanime_retry_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.kanime_ep_retry),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun KanimePaginationFooter(
    isLoadingMore: Boolean,
    loadMoreError: String?,
    canLoadMore: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val footerMode = when {
        isLoadingMore -> 0
        loadMoreError != null -> 1
        !canLoadMore -> 2
        else -> 3
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = footerMode,
            transitionSpec = {
                (AppMotion.DefaultFadeIn togetherWith AppMotion.DefaultFadeOut) using
                    SizeTransform(clip = false) { _, _ -> SettingsMotion.ExpandSpringIntSize }
            },
            label = "kanime_pagination_footer_mode"
        ) { mode ->
            when (mode) {
                0 -> {
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = accent,
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = stringResource(R.string.kanime_loading_more),
                            color = settingsColors.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                1 -> {
                    val retryInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KANIME_SURFACE_CARD_SHAPE)
                            .background(settingsColors.cardContainer)
                            .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = SettingsTokens.CardRadius.value)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = loadMoreError.orEmpty().ifBlank { stringResource(R.string.kanime_load_more_failed) },
                            color = settingsColors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 10.dp)
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(
                                    interactionSource = retryInteraction,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onRetry
                                )
                                .testTag("kanime_load_more_retry_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .manhwaPressSpring(retryInteraction, pressedScale = 0.94f)
                                    .height(34.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                                    .indication(retryInteraction, LocalIndication.current)
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.kanime_ep_retry),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                2 -> {
                    Text(
                        text = stringResource(R.string.kanime_end_of_catalog),
                        color = settingsColors.textSecondary.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                else -> Spacer(modifier = Modifier.height(0.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun KanimeFilterBottomSheet(
    initialOrder: KanimeSortOrder,
    initialUncensoredOnly: Boolean,
    initialTags: Set<String>,
    initialStudio: String,
    availableTags: List<KanimeTag>,
    onApply: (KanimeSortOrder, Boolean, Set<String>, String) -> Unit,
    onReset: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    var draftOrder by remember(initialOrder) { mutableStateOf(initialOrder) }
    var draftUncensored by remember(initialUncensoredOnly) { mutableStateOf(initialUncensoredOnly) }
    var draftTags by remember(initialTags) { mutableStateOf(initialTags) }
    var draftStudio by remember(initialStudio) { mutableStateOf(initialStudio) }

    SettingsModalBottomSheet(
        title = stringResource(R.string.kanime_filter_title),
        subtitle = stringResource(R.string.kanime_filter_subtitle),
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        colors = settingsColors,
        modifier = Modifier.testTag("kanime_filter_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .clipToBounds()
                .manhwaElasticOverscroll(
                    scrollableState = scrollState,
                    isHorizontal = false,
                    allowStartStretch = true,
                    allowEndStretch = true
                )
                .verticalScroll(scrollState)
                .animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingsExpandableVisibility(visible = draftStudio.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SettingsSectionHeader(text = stringResource(R.string.kanime_filter_studio))
                    KanimeActiveFilterTag(
                        text = draftStudio,
                        accent = accent,
                        onClick = { draftStudio = "" },
                        modifier = Modifier.testTag("kanime_filter_clear_studio")
                    )
                }
            }

            SettingsSectionHeader(text = stringResource(R.string.kanime_filter_edition))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                KanimeClientChip(
                    label = stringResource(R.string.kanime_filter_all),
                    iconRole = null,
                    selected = !draftUncensored,
                    accent = accent,
                    onClick = { draftUncensored = false },
                    modifier = Modifier.testTag("kanime_filter_edition_all")
                )
                KanimeClientChip(
                    label = stringResource(R.string.kanime_ep_uncensored),
                    iconRole = AppIconRole.VERIFIED,
                    selected = draftUncensored,
                    accent = accent,
                    onClick = { draftUncensored = true },
                    modifier = Modifier.testTag("kanime_filter_edition_uncensored")
                )
            }

            SettingsSectionHeader(text = stringResource(R.string.kanime_filter_sort))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                KanimeSortOrder.entries.forEach { order ->
                    KanimeClientChip(
                        label = order.displayName,
                        iconRole = order.iconRole(),
                        selected = draftOrder == order,
                        accent = accent,
                        onClick = { draftOrder = order },
                        modifier = Modifier.testTag("kanime_filter_sort_${order.name.lowercase()}")
                    )
                }
            }

            SettingsSectionHeader(
                text = if (draftTags.isEmpty()) {
                    stringResource(R.string.kanime_filter_tags)
                } else {
                    stringResource(R.string.kanime_filter_tags_selected, draftTags.size)
                }
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                availableTags.forEach { tag ->
                    val selected = tag.slug in draftTags
                    KanimeClientChip(
                        label = tag.name,
                        iconRole = null,
                        selected = selected,
                        accent = accent,
                        onClick = {
                            draftTags = if (selected) draftTags - tag.slug else draftTags + tag.slug
                        },
                        modifier = Modifier.testTag("kanime_filter_tag_${tag.slug}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        SettingsBottomSheetActionRow(
            secondaryLabel = stringResource(R.string.kanime_filter_reset),
            onSecondaryClick = onReset,
            primaryLabel = stringResource(R.string.kanime_filter_apply),
            onPrimaryClick = { onApply(draftOrder, draftUncensored, draftTags, draftStudio) },
            useAccentPrimary = true,
            secondaryTestTag = "kanime_filter_reset_button",
            primaryTestTag = "kanime_filter_apply_button",
            colors = settingsColors
        )
    }
}
