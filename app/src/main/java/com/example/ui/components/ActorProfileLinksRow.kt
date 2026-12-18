package com.example.ui.components

import android.net.Uri
import android.util.Base64
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.decode.DataSource
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.network.StashDbApiService
import com.example.network.StashPerformerLink
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon

private val ACTOR_LINK_CIRCLE_SIZE = 18.dp
private val ACTOR_LINK_TOUCH_SIZE = 48.dp
private val ACTOR_LINK_TOUCH_INSET = 15.dp
private val ACTOR_LINK_VISUAL_START_PAD = 4.dp
private val ACTOR_LINK_LABEL_GAP = 8.dp
private val ACTOR_LINK_VISUAL_GAP = 12.dp
private val ACTOR_LINK_FADE_WIDTH = 18.dp
private const val ACTOR_LINK_DECODE_PX = 96
private const val MAX_DECODED_ICON_BYTES = 256 * 1024

/**
 * Horizontally scrollable strip of compact fixed-size circular platform logos
 * (strictly Instagram, X, and OnlyFans) for a StashDB / Javstash performer,
 * with a scroll-aware gradient fade mask and 48.dp interactive touch targets.
 */
@Composable
internal fun ActorProfileLinksRow(
    links: List<StashPerformerLink>,
    edgeColor: Color,
    onLinkClick: (StashPerformerLink) -> Unit,
    modifier: Modifier = Modifier,
    scrollResetKey: String = ""
) {
    val supportedLinks = remember(links) {
        StashDbApiService.filterSupportedSocialLinks(links)
    }
    if (supportedLinks.isEmpty()) return

    val listState = remember(scrollResetKey) { LazyListState() }
    val canScrollStart by remember(listState) {
        derivedStateOf { listState.canScrollBackward }
    }
    val canScrollEnd by remember(listState) {
        derivedStateOf { listState.canScrollForward }
    }
    val startFadeAlpha by animateFloatAsState(
        targetValue = if (canScrollStart) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = AppMotion.SmoothEaseOut),
        label = "actor_links_start_fade"
    )
    val endFadeAlpha by animateFloatAsState(
        targetValue = if (canScrollEnd) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = AppMotion.SmoothEaseOut),
        label = "actor_links_end_fade"
    )

    val palette = LocalVaultPalette.current
    val horizBleed = ACTOR_LINK_TOUCH_INSET
    val vertBleed = ACTOR_LINK_TOUCH_INSET
    val itemSpacing = ACTOR_LINK_VISUAL_GAP - (ACTOR_LINK_TOUCH_INSET * 2)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ACTOR_LINK_CIRCLE_SIZE)
            .testTag("actor_profile_links_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.actor_profile_links_label),
            color = palette.textMuted,
            fontSize = 12.5.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = ACTOR_LINK_VISUAL_START_PAD)
                .testTag("actor_profile_links_label")
        )
        Spacer(modifier = Modifier.width(ACTOR_LINK_LABEL_GAP))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(ACTOR_LINK_CIRCLE_SIZE)
                .drawWithContent {
                    drawContent()
                    val fadePx = ACTOR_LINK_FADE_WIDTH.toPx().coerceAtMost(size.width * 0.42f)
                    if (fadePx <= 0f) return@drawWithContent
                    val isRtl = layoutDirection == LayoutDirection.Rtl
                    val leftAlpha = if (isRtl) endFadeAlpha else startFadeAlpha
                    val rightAlpha = if (isRtl) startFadeAlpha else endFadeAlpha
                    if (leftAlpha > 0.01f) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.00f to edgeColor.copy(alpha = 1.00f * leftAlpha),
                                0.28f to edgeColor.copy(alpha = 0.72f * leftAlpha),
                                0.58f to edgeColor.copy(alpha = 0.34f * leftAlpha),
                                0.84f to edgeColor.copy(alpha = 0.10f * leftAlpha),
                                1.00f to Color.Transparent,
                                startX = 0f,
                                endX = fadePx
                            ),
                            topLeft = Offset(0f, -1f),
                            size = Size(fadePx, size.height + 2f)
                        )
                    }
                    if (rightAlpha > 0.01f) {
                        val startX = size.width - fadePx
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0.00f to Color.Transparent,
                                0.16f to edgeColor.copy(alpha = 0.10f * rightAlpha),
                                0.42f to edgeColor.copy(alpha = 0.34f * rightAlpha),
                                0.72f to edgeColor.copy(alpha = 0.72f * rightAlpha),
                                1.00f to edgeColor.copy(alpha = 1.00f * rightAlpha),
                                startX = startX,
                                endX = size.width
                            ),
                            topLeft = Offset(startX, -1f),
                            size = Size(fadePx, size.height + 2f)
                        )
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(0.dp),
                horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val hBleedPx = horizBleed.roundToPx()
                        val vBleedPx = vertBleed.roundToPx()
                        val touchPx = ACTOR_LINK_TOUCH_SIZE.roundToPx()
                        val visualHeightPx = ACTOR_LINK_CIRCLE_SIZE.roundToPx()
                        val expandedMaxWidth = if (constraints.hasBoundedWidth) {
                            (constraints.maxWidth + hBleedPx * 2).coerceAtLeast(touchPx)
                        } else {
                            constraints.maxWidth
                        }
                        val placeable = measurable.measure(
                            constraints.copy(
                                minWidth = expandedMaxWidth.takeIf { constraints.hasFixedWidth } ?: 0,
                                maxWidth = expandedMaxWidth,
                                minHeight = touchPx,
                                maxHeight = touchPx
                            )
                        )
                        val reportedWidth = if (constraints.hasBoundedWidth) {
                            constraints.maxWidth
                        } else {
                            (placeable.width - hBleedPx * 2).coerceAtLeast(0)
                        }
                        layout(reportedWidth, visualHeightPx) {
                            placeable.placeRelative(x = -hBleedPx, y = -vBleedPx)
                        }
                    }
            ) {
                itemsIndexed(
                    items = supportedLinks,
                    key = { index, item -> "${item.url}_$index" }
                ) { index, link ->
                    ActorLinkLogoCircle(
                        link = link,
                        onClick = { onLinkClick(link) },
                        modifier = Modifier.testTag("actor_profile_link_$index")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActorLinkLogoCircle(
    link: StashPerformerLink,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val palette = LocalVaultPalette.current

    val candidates = link.iconCandidates
    var candidateIndex by remember(link.url, candidates) { mutableIntStateOf(0) }
    val activeCandidate = candidates.getOrNull(candidateIndex)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(ACTOR_LINK_TOUCH_SIZE)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Open ${link.siteName}",
                onClick = onClick,
                onLongClickLabel = "Copy ${link.siteName} link",
                onLongClick = {
                    copyProfileNameToClipboard(
                        context = context,
                        haptic = haptic,
                        label = "${link.siteName} Link",
                        rawName = link.url
                    )
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .requiredSize(ACTOR_LINK_CIRCLE_SIZE)
                .clip(CircleShape)
                .border(0.5.dp, Color.White.copy(alpha = 0.14f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (activeCandidate != null) {
            val decodedBytes = remember(activeCandidate) {
                if (activeCandidate.startsWith("data:image/", ignoreCase = true)) {
                    decodeSiteIconDataUri(activeCandidate)
                } else {
                    null
                }
            }
            val isInvalidDataUri = activeCandidate.startsWith("data:image/", ignoreCase = true) && decodedBytes == null

            if (isInvalidDataUri) {
                LaunchedEffect(link.url, candidateIndex) {
                    candidateIndex += 1
                }
                ActorLinkFallbackGlyph(
                    siteName = link.siteName,
                    containerColor = palette.surface,
                    iconTint = palette.textSecondary
                )
            } else {
                val imageRequest = remember(activeCandidate, decodedBytes, context) {
                    val builder = ImageRequest.Builder(context)
                        .size(ACTOR_LINK_DECODE_PX, ACTOR_LINK_DECODE_PX)
                        .precision(Precision.INEXACT)
                        .allowHardware(true)
                        .crossfade(false)
                    if (decodedBytes != null) {
                        builder
                            .data(decodedBytes)
                            .memoryCacheKey("actor_link_data_${activeCandidate.hashCode()}_${activeCandidate.length}_$ACTOR_LINK_DECODE_PX")
                    } else {
                        builder
                            .data(activeCandidate)
                            .memoryCacheKey("${activeCandidate}_$ACTOR_LINK_DECODE_PX")
                            .diskCacheKey(activeCandidate)
                    }
                    builder.build()
                }
                val painter = rememberAsyncImagePainter(model = imageRequest)
                val painterState = painter.state
                val isError = painterState is AsyncImagePainter.State.Error
                val isSuccess = painterState is AsyncImagePainter.State.Success
                val wasCacheHit = (painterState as? AsyncImagePainter.State.Success)
                    ?.result?.dataSource == DataSource.MEMORY_CACHE

                LaunchedEffect(link.url, candidateIndex, isError) {
                    if (isError) {
                        candidateIndex += 1
                    }
                }

                val reveal = rememberSceneCoverRevealState(
                    isImageLoaded = isSuccess,
                    isImageError = isError,
                    wasMemoryCacheHit = wasCacheHit,
                    label = "actor_link_logo_reveal"
                )

                if (reveal.alpha < 0.99f && !isError && !isSuccess) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = (1f - reveal.alpha).coerceIn(0f, 1f) }
                            .background(palette.cardBg)
                            .sharedShimmerBackground()
                    )
                }

                if (!isError) {
                    Image(
                        painter = painter,
                        contentDescription = link.siteName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = reveal.alpha))
                            .graphicsLayer {
                                alpha = reveal.alpha
                                scaleX = reveal.scale
                                scaleY = reveal.scale
                                transformOrigin = TransformOrigin.Center
                            }
                    )
                } else {
                    ActorLinkFallbackGlyph(
                        siteName = link.siteName,
                        containerColor = palette.surface,
                        iconTint = palette.textSecondary
                    )
                }
            }
        } else {
            ActorLinkFallbackGlyph(
                siteName = link.siteName,
                containerColor = palette.surface,
                iconTint = palette.textSecondary
            )
        }
        }
    }
}

@Composable
private fun ActorLinkFallbackGlyph(
    siteName: String,
    containerColor: Color,
    iconTint: Color
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = appIcon(AppIconRole.URL_LINK),
            contentDescription = siteName,
            tint = iconTint,
            modifier = Modifier.size(10.dp)
        )
    }
}

internal fun decodeSiteIconDataUri(dataUri: String): ByteArray? {
    val commaIdx = dataUri.indexOf(',')
    if (commaIdx <= 0 || commaIdx >= dataUri.lastIndex) return null
    val header = dataUri.substring(0, commaIdx)
    val payload = dataUri.substring(commaIdx + 1)
    if (!header.startsWith("data:image/", ignoreCase = true)) return null
    val bytes = runCatching {
        when {
            header.contains(";base64", ignoreCase = true) -> Base64.decode(payload, Base64.DEFAULT)
            header.contains("svg", ignoreCase = true) -> Uri.decode(payload).toByteArray(Charsets.UTF_8)
            else -> null
        }
    }.getOrNull() ?: return null
    if (bytes.isEmpty() || bytes.size > MAX_DECODED_ICON_BYTES) return null
    return bytes
}
