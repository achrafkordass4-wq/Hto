package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.network.GoogleTranslateService
import com.example.ui.ActiveInlineVideoPlayback
import com.example.ui.components.AppMotion
import com.example.ui.components.GroupedCard
import com.example.ui.components.InlineCardPlayer
import com.example.ui.components.InlineResolutionOverlay
import com.example.ui.components.LocalCardEdgeEffectEnabled
import com.example.ui.components.SettingsColors
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsMotion
import com.example.ui.components.SettingsTokens
import com.example.ui.components.cardEdgeEffect
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur
import kotlinx.coroutines.launch

private val KANIME_RTL_CHAR_REGEX = Regex("""[\u0590-\u08FF]""")
internal val KANIME_STAGE_PLAY_BUTTON_SIZE = 66.dp
internal val KANIME_STAGE_PILL_HEIGHT = 24.dp
internal val KANIME_SYNOPSIS_HEADER_HEIGHT = 40.dp

internal fun isRtlText(text: String): Boolean = KANIME_RTL_CHAR_REGEX.containsMatchIn(text)

internal fun cleanKanimeSynopsis(episodeDesc: String?, fallbackDesc: String?): String {
    fun sanitize(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val lower = trimmed.lowercase()
        if (lower == "no description available." || lower == "no description available" ||
            lower == "null" || lower == "undefined" || lower == "none" || lower == "n/a"
        ) return null
        return trimmed
    }
    return sanitize(episodeDesc) ?: sanitize(fallbackDesc).orEmpty()
}

@Composable
internal fun KanimeWatchPlayerStage(
    episodeNumber: Int,
    backdropUrl: String,
    posterUrl: String,
    contentDescription: String,
    qualityBadge: String,
    isResolving: Boolean,
    resolvingStatus: String?,
    resolutionError: String?,
    inlinePlayback: ActiveInlineVideoPlayback?,
    exoPlayer: ExoPlayer?,
    enableVideoPlayerGestures: Boolean,
    lockInlinePlayerPortrait: Boolean,
    onPlayEpisode: () -> Unit,
    onCancelResolution: () -> Unit,
    onDismissResolutionError: () -> Unit,
    onCloseInlineVideo: () -> Unit,
    onFullscreenInlineVideo: (Long) -> Unit,
    onFullscreenInlineVideoWithMode: (Long, Boolean) -> Unit,
    onEnterPipInlineVideo: (Long) -> Unit,
    settingsColors: SettingsColors,
    modifier: Modifier = Modifier,
    phaseProvider: (() -> Float)? = null
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val isBetaTest = LocalBetaTestPrivacy.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val playInteraction = remember { MutableInteractionSource() }

    val isIdle = inlinePlayback == null && !isResolving && resolutionError == null
    val playerAlpha by animateFloatAsState(
        targetValue = if (inlinePlayback != null) 1f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "kanime_stage_player_alpha"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(KANIME_WIDE_ASPECT_RATIO)
            .clip(KANIME_STAGE_SHAPE)
            .clipToBounds()
            .background(if (inlinePlayback != null) Color.Black else settingsColors.cardContainer)
            .cardEdgeEffect(
                enabled = edgeEffectEnabled && inlinePlayback == null,
                cornerRadiusDp = KANIME_STAGE_CORNER_RADIUS.value
            )
            .then(
                if (isIdle) {
                    Modifier.clickable(
                        interactionSource = playInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onPlayEpisode
                    )
                } else Modifier
            )
            .testTag("kanime_watch_stage")
    ) {
        if (inlinePlayback == null) {
            if (backdropUrl.isNotBlank()) {
                KanimeShimmerImage(
                    url = backdropUrl,
                    contentDescription = contentDescription,
                    shape = KANIME_STAGE_SHAPE,
                    contentScale = ContentScale.Crop,
                    containerColor = settingsColors.cardContainer,
                    phaseProvider = phaseProvider,
                    staggerIndex = 0,
                    fallbackIcon = AppIconRole.MOVIE,
                    fallbackIconSize = 44.dp,
                    isBetaTest = isBetaTest,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (posterUrl.isNotBlank()) {
                var isPosterLoaded by remember(posterUrl) { mutableStateOf(false) }
                var isPosterError by remember(posterUrl) { mutableStateOf(false) }
                val posterAlphaState = animateFloatAsState(
                    targetValue = if (isPosterLoaded && !isPosterError) 1f else 0f,
                    animationSpec = AppMotion.DefaultFloatSpec,
                    label = "kanime_stage_poster_alpha"
                )
                val showPosterShimmer by remember(posterAlphaState, isPosterError) {
                    derivedStateOf { !isPosterError && posterAlphaState.value < 0.99f }
                }
                if (showPosterShimmer) {
                    KanimeSkeletonBlock(
                        shape = KANIME_STAGE_SHAPE,
                        phaseProvider = phaseProvider,
                        staggerIndex = 0,
                        containerColor = settingsColors.cardContainer,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 1f - posterAlphaState.value }
                    )
                }
                if (!isPosterError) {
                    val posterReq = remember(posterUrl, context) {
                        ImageRequest.Builder(context)
                            .data(posterUrl)
                            .apply { kanimeImageReferer(posterUrl)?.let { addHeader("Referer", it) } }
                            .allowHardware(true)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = posterReq,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.25f
                                scaleY = 1.25f
                                alpha = 0.42f * posterAlphaState.value
                            }
                            .blur(18.dp)
                            .privacyImageBlur(isBetaTest)
                    )
                    AsyncImage(
                        model = posterReq,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Fit,
                        onSuccess = {
                            isPosterLoaded = true
                            isPosterError = false
                        },
                        onError = {
                            isPosterLoaded = true
                            isPosterError = true
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(vertical = 8.dp)
                            .graphicsLayer { alpha = posterAlphaState.value }
                            .clip(KANIME_THUMB_SHAPE)
                            .align(Alignment.Center)
                            .privacyImageBlur(isBetaTest)
                    )
                } else {
                    Icon(
                        imageVector = appIcon(AppIconRole.MOVIE),
                        contentDescription = null,
                        tint = settingsColors.textSecondary.copy(alpha = 0.35f),
                        modifier = Modifier.size(44.dp).align(Alignment.Center)
                    )
                }
            } else {
                Icon(
                    imageVector = appIcon(AppIconRole.MOVIE),
                    contentDescription = null,
                    tint = settingsColors.textSecondary.copy(alpha = 0.35f),
                    modifier = Modifier.size(44.dp).align(Alignment.Center)
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.18f),
                                Color.Black.copy(alpha = 0.36f),
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
        }

        if (isIdle) {
            if (qualityBadge.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .height(KANIME_STAGE_PILL_HEIGHT)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = qualityBadge,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(KANIME_STAGE_PLAY_BUTTON_SIZE)
                    .manhwaPressSpring(playInteraction, pressedScale = 0.90f)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.94f))
                    .border(2.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                    .testTag("kanime_watch_episode_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = appIcon(AppIconRole.PLAY, isActive = true),
                    contentDescription = stringResource(R.string.kanime_ep_play),
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .height(KANIME_STAGE_PILL_HEIGHT)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.kanime_ep_short_label, episodeNumber),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                Text(
                    text = stringResource(R.string.kanime_ep_tap_to_play),
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (inlinePlayback != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = playerAlpha }
            ) {
                InlineCardPlayer(
                    title = inlinePlayback.title,
                    qualities = inlinePlayback.qualities,
                    subtitles = inlinePlayback.subtitles,
                    defaultHeaders = inlinePlayback.headers,
                    initialPositionMs = inlinePlayback.initialPositionMs,
                    exoPlayer = exoPlayer,
                    enableGestures = enableVideoPlayerGestures,
                    lockInlinePortrait = lockInlinePlayerPortrait,
                    onClose = onCloseInlineVideo,
                    onFullscreen = onFullscreenInlineVideo,
                    onFullscreenWithMode = onFullscreenInlineVideoWithMode,
                    onEnterPip = onEnterPipInlineVideo,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (isResolving && resolvingStatus != null) {
            InlineResolutionOverlay(
                statusText = resolvingStatus,
                onStopClick = onCancelResolution,
                backgroundColor = Color.Black
            )
        } else if (resolutionError != null) {
            val dismissInteraction = remember { MutableInteractionSource() }
            val retryInteraction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
            ) {
                Icon(
                    imageVector = appIcon(AppIconRole.ERROR),
                    contentDescription = stringResource(R.string.kanime_ep_resolution_error),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = resolutionError,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(
                                interactionSource = dismissInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onDismissResolutionError
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .manhwaPressSpring(dismissInteraction, pressedScale = 0.94f)
                                .height(KANIME_CHIP_VISUAL_HEIGHT)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.16f))
                                .indication(dismissInteraction, LocalIndication.current)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.kanime_ep_dismiss),
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(
                                interactionSource = retryInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = onPlayEpisode
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .manhwaPressSpring(retryInteraction, pressedScale = 0.94f)
                                .height(KANIME_CHIP_VISUAL_HEIGHT)
                                .clip(CircleShape)
                                .background(accent)
                                .indication(retryInteraction, LocalIndication.current)
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.kanime_ep_retry),
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun KanimeExpandableSynopsis(
    episodeNumber: Int,
    rawDescription: String,
    translateEnabled: Boolean,
    targetLang: String,
    translatedDescription: String?,
    isShowingTranslated: Boolean,
    onTranslationSuccess: (String) -> Unit,
    onToggleShowTranslated: (Boolean) -> Unit,
    settingsColors: SettingsColors,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    phaseProvider: (() -> Float)? = null
) {
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val translateFailedMsg = stringResource(R.string.kanime_ep_translation_failed)
    val lineSlotHeight = rememberKanimeLineSlotHeight(lineHeight = 20.sp, minHeight = 20.dp)
    val innerBase = settingsColors.buttonContainer
    val innerHighlight = if (settingsColors.isLight) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f)

    var isTranslating by remember(rawDescription, targetLang) { mutableStateOf(false) }
    var isExpanded by remember(rawDescription, isShowingTranslated) { mutableStateOf(false) }
    var hasOverflow by remember(rawDescription, isShowingTranslated) { mutableStateOf(false) }

    val displayText = if (isShowingTranslated && !translatedDescription.isNullOrBlank()) {
        translatedDescription
    } else {
        rawDescription
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "kanime_desc_chevron"
    )

    val contentMode = when {
        isLoading && displayText.isBlank() -> 0
        displayText.isBlank() -> 1
        else -> 2
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("kanime_desc_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (translateEnabled) KANIME_CHIP_TOUCH_HEIGHT else KANIME_SYNOPSIS_HEADER_HEIGHT),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.kanime_ep_description),
                color = settingsColors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (translateEnabled && (rawDescription.isNotBlank() || isLoading)) {
                if (isLoading && rawDescription.isBlank()) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        KanimeSkeletonBlock(
                            shape = CircleShape,
                            phaseProvider = phaseProvider,
                            staggerIndex = 7,
                            baseColor = innerBase,
                            highlightColor = innerHighlight,
                            containerColor = innerBase,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                } else {
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .manhwaPressSpring(interaction, pressedScale = 0.90f)
                            .clickable(
                                enabled = !isTranslating,
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Button
                            ) {
                                when {
                                    isShowingTranslated -> onToggleShowTranslated(false)
                                    !translatedDescription.isNullOrBlank() -> onToggleShowTranslated(true)
                                    else -> {
                                        isTranslating = true
                                        scope.launch {
                                            val result = GoogleTranslateService.translateOnline(
                                                text = rawDescription,
                                                targetLang = targetLang
                                            )
                                            isTranslating = false
                                            result.onSuccess(onTranslationSuccess).onFailure {
                                                Toast.makeText(context, translateFailedMsg, Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            }
                            .testTag("kanime_translate_desc_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isShowingTranslated) accent.copy(alpha = 0.18f) else settingsColors.buttonContainer
                                )
                                .indication(interaction, LocalIndication.current),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isTranslating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    color = settingsColors.textPrimary,
                                    strokeWidth = 1.8.dp
                                )
                            } else {
                                Icon(
                                    imageVector = appIcon(AppIconRole.TRANSLATE, isActive = isShowingTranslated),
                                    contentDescription = stringResource(
                                        if (isShowingTranslated) R.string.kanime_ep_show_original else R.string.kanime_ep_translate
                                    ),
                                    tint = if (isShowingTranslated) accent else settingsColors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = contentMode,
            transitionSpec = {
                (AppMotion.DefaultFadeIn togetherWith AppMotion.DefaultFadeOut) using
                    SizeTransform(clip = false) { _, _ -> SettingsMotion.ExpandSpringIntSize }
            },
            label = "kanime_synopsis_mode"
        ) { mode ->
            when (mode) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .testTag("kanime_desc_skeleton_$episodeNumber")
                    ) {
                        repeat(3) { r ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(lineSlotHeight),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                KanimeSkeletonBlock(
                                    shape = KANIME_SKELETON_LINE_SHAPE,
                                    phaseProvider = phaseProvider,
                                    staggerIndex = r + 8,
                                    baseColor = innerBase,
                                    highlightColor = innerHighlight,
                                    containerColor = innerBase,
                                    modifier = Modifier
                                        .fillMaxWidth(
                                            when (r) {
                                                0 -> 0.96f
                                                1 -> 0.90f
                                                else -> 0.62f
                                            }
                                        )
                                        .height(12.dp)
                                )
                            }
                        }
                    }
                }
                1 -> {
                    Text(
                        text = stringResource(R.string.kanime_ep_description_unavailable),
                        color = settingsColors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .testTag("kanime_desc_unavailable_$episodeNumber")
                    )
                }
                else -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val direction = if (isRtlText(displayText)) LayoutDirection.Rtl else LayoutDirection.Ltr
                        Spacer(modifier = Modifier.height(4.dp))
                        CompositionLocalProvider(LocalLayoutDirection provides direction) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize)
                                    .clipToBounds()
                            ) {
                                Text(
                                    text = displayText,
                                    color = settingsColors.textSecondary,
                                    fontSize = 13.5.sp,
                                    lineHeight = 20.sp,
                                    maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { layout ->
                                        if (!isExpanded && layout.hasVisualOverflow) {
                                            hasOverflow = true
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("kanime_desc_text_$episodeNumber")
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = hasOverflow,
                            enter = SettingsMotion.ExpandEnter,
                            exit = SettingsMotion.CollapseExit
                        ) {
                            val toggleInteraction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clickable(
                                        interactionSource = toggleInteraction,
                                        indication = null,
                                        role = Role.Button
                                    ) { isExpanded = !isExpanded }
                                    .testTag("kanime_desc_toggle_$episodeNumber"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (isExpanded) R.string.kanime_ep_show_less else R.string.kanime_ep_show_more
                                    ),
                                    color = accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = appIcon(AppIconRole.CHEVRON_DOWN),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .graphicsLayer { rotationZ = chevronRotation }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun KanimeGalleryLightboxDialog(
    shots: List<String>,
    initialIndex: Int,
    episodeNumber: Int,
    onDismiss: () -> Unit
) {
    if (shots.isEmpty()) return
    val context = LocalContext.current
    val isBetaTest = LocalBetaTestPrivacy.current
    val safeInitial = initialIndex.coerceIn(0, shots.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { shots.size })
    var currentPageScale by remember { mutableFloatStateOf(1f) }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LaunchedEffect(pagerState.currentPage) {
        currentPageScale = 1f
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("kanime_gallery_lightbox")
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = currentPageScale <= 1.05f,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = navBottom)
            ) { pageIndex ->
                var scale by remember(pageIndex) { mutableFloatStateOf(1f) }
                var offset by remember(pageIndex) { mutableStateOf(Offset.Zero) }

                LaunchedEffect(pagerState.currentPage) {
                    if (pagerState.currentPage != pageIndex) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                }

                val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                    val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                    scale = nextScale
                    if (pagerState.currentPage == pageIndex) currentPageScale = nextScale
                    offset = if (nextScale > 1.02f) {
                        Offset(
                            x = (offset.x + panChange.x).coerceIn(-600f * nextScale, 600f * nextScale),
                            y = (offset.y + panChange.y).coerceIn(-600f * nextScale, 600f * nextScale)
                        )
                    } else {
                        Offset.Zero
                    }
                }

                val imgUrl = shots[pageIndex]
                val req = remember(imgUrl, context) {
                    ImageRequest.Builder(context)
                        .data(imgUrl)
                        .apply { kanimeImageReferer(imgUrl)?.let { addHeader("Referer", it) } }
                        .crossfade(true)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(pageIndex) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (scale > 1.1f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.4f
                                    }
                                    if (pagerState.currentPage == pageIndex) currentPageScale = scale
                                }
                            )
                        }
                        .transformable(
                            state = transformState,
                            canPan = { scale > 1.05f }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = req,
                        contentDescription = stringResource(R.string.kanime_ep_shot_content_desc, episodeNumber, pageIndex + 1),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }
                            .privacyImageBlur(isBetaTest)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .padding(top = statusTop + 8.dp, start = 16.dp, end = 8.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.kanime_ep_shot_counter, pagerState.currentPage + 1, shots.size),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                val closeInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onDismiss
                        )
                        .testTag("kanime_gallery_lightbox_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .manhwaPressSpring(closeInteraction, pressedScale = 0.90f)
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .indication(closeInteraction, LocalIndication.current),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = appIcon(AppIconRole.CANCEL_CLOSE),
                            contentDescription = stringResource(R.string.kanime_ep_close_gallery),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun KanimeWatchGallerySkeletonRow(
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier,
    count: Int = 3
) {
    val palette = LocalVaultPalette.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val (outerBase, outerHighlight) = rememberHomeShimmerColors()
    LazyRow(
        userScrollEnabled = false,
        horizontalArrangement = Arrangement.spacedBy(KANIME_ROW_ITEM_SPACING),
        modifier = modifier
            .fillMaxWidth()
            .testTag("kanime_watch_gallery_skeleton")
    ) {
        items(count, key = { "kanime_gal_skel_$it" }) { idx ->
            KanimeSkeletonBlock(
                shape = KANIME_POSTER_SHAPE,
                phaseProvider = phaseProvider,
                staggerIndex = idx + 12,
                baseColor = outerBase,
                highlightColor = outerHighlight,
                containerColor = palette.cardBg,
                modifier = Modifier
                    .width(KANIME_GALLERY_THUMB_WIDTH)
                    .aspectRatio(KANIME_WIDE_ASPECT_RATIO)
                    .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = KANIME_POSTER_CORNER_RADIUS.value)
            )
        }
    }
}

@Composable
internal fun KanimeWatchSkeleton(
    settingsColors: SettingsColors,
    phaseProvider: () -> Float,
    modifier: Modifier = Modifier,
    showTranslateSlot: Boolean = true
) {
    val palette = LocalVaultPalette.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val (outerBase, outerHighlight) = rememberHomeShimmerColors()
    val innerBase = settingsColors.buttonContainer
    val innerHighlight = if (settingsColors.isLight) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f)
    val stageOverlayTint = palette.cardBg.copy(alpha = if (settingsColors.isLight) 0.56f else 0.36f)
    val titleSlotHeight = rememberKanimeLineSlotHeight(lineHeight = 23.sp, minHeight = 23.dp)
    val descLineSlotHeight = rememberKanimeLineSlotHeight(lineHeight = 20.sp, minHeight = 20.dp)
    val epTitleSlotHeight = rememberKanimeLineSlotHeight(lineHeight = 18.sp, minHeight = 18.dp)
    val epSubSlotHeight = rememberKanimeLineSlotHeight(lineHeight = 16.sp, minHeight = 16.dp)
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(
                start = SettingsTokens.PageGutter,
                end = SettingsTokens.PageGutter,
                top = KANIME_WATCH_TOP_PADDING,
                bottom = 32.dp + navBottomPadding
            )
            .testTag("kanime_episodes_skeleton_list"),
        verticalArrangement = Arrangement.spacedBy(KANIME_WATCH_SECTION_SPACING)
    ) {
        // 1. 16:9 Watch player stage skeleton matching KanimeWatchPlayerStage idle geometry
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(KANIME_WIDE_ASPECT_RATIO)
                .clip(KANIME_STAGE_SHAPE)
                .background(palette.cardBg)
                .homeShimmerBackground(phaseProvider, 0, outerBase, outerHighlight)
                .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = KANIME_STAGE_CORNER_RADIUS.value)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .width(46.dp)
                    .height(KANIME_STAGE_PILL_HEIGHT)
                    .clip(CircleShape)
                    .background(stageOverlayTint)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(KANIME_STAGE_PLAY_BUTTON_SIZE)
                    .clip(CircleShape)
                    .background(stageOverlayTint)
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(KANIME_STAGE_PILL_HEIGHT)
                        .clip(CircleShape)
                        .background(stageOverlayTint)
                )
                Box(
                    modifier = Modifier
                        .width(92.dp)
                        .height(12.dp)
                        .clip(KANIME_SKELETON_LINE_SHAPE)
                        .background(stageOverlayTint)
                )
            }
        }

        // 2. Title + meta badges matching kanime_watch_header_info (spacedBy 6.dp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(titleSlotHeight),
                contentAlignment = Alignment.CenterStart
            ) {
                KanimeSkeletonBlock(
                    shape = KANIME_SKELETON_LINE_SHAPE,
                    phaseProvider = phaseProvider,
                    staggerIndex = 1,
                    baseColor = outerBase,
                    highlightColor = outerHighlight,
                    containerColor = palette.cardBg,
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(17.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val badgeWidths = listOf(78.dp, 46.dp, 74.dp, 60.dp)
                badgeWidths.forEachIndexed { idx, w ->
                    KanimeSkeletonBlock(
                        shape = CircleShape,
                        phaseProvider = phaseProvider,
                        staggerIndex = idx + 2,
                        baseColor = outerBase,
                        highlightColor = outerHighlight,
                        containerColor = palette.cardBg,
                        modifier = Modifier
                            .width(w)
                            .height(KANIME_META_BADGE_HEIGHT)
                    )
                }
            }
        }

        // 3. Action pills row matching KanimeClientChip (36.dp pill centered in 48.dp slot)
        LazyRow(
            userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val pillWidths = listOf(102.dp, 86.dp, 86.dp, 82.dp, 96.dp)
            items(pillWidths.size, key = { "watch_act_skel_$it" }) { idx ->
                Box(
                    modifier = Modifier.height(KANIME_CHIP_TOUCH_HEIGHT),
                    contentAlignment = Alignment.Center
                ) {
                    KanimeSkeletonBlock(
                        shape = CircleShape,
                        phaseProvider = phaseProvider,
                        staggerIndex = idx + 3,
                        baseColor = outerBase,
                        highlightColor = outerHighlight,
                        containerColor = palette.cardBg,
                        modifier = Modifier
                            .width(pillWidths[idx])
                            .height(KANIME_CHIP_VISUAL_HEIGHT)
                    )
                }
            }
        }

        // 4. Details GroupedCard matching kanime_watch_details_card
        GroupedCard(
            colors = settingsColors,
            contentPadding = PaddingValues(KANIME_WATCH_CARD_PADDING),
            animateSize = false
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    KanimeSkeletonBlock(
                        shape = KANIME_THUMB_SHAPE,
                        phaseProvider = phaseProvider,
                        staggerIndex = 4,
                        baseColor = innerBase,
                        highlightColor = innerHighlight,
                        containerColor = innerBase,
                        modifier = Modifier
                            .width(KANIME_DETAILS_POSTER_WIDTH)
                            .aspectRatio(KANIME_POSTER_ASPECT_RATIO)
                            .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = KANIME_THUMB_CORNER_RADIUS.value)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(KANIME_INFO_ROW_SPACING)
                    ) {
                        val rowFracs = listOf(0.82f, 0.56f, 0.68f, 0.60f)
                        rowFracs.forEachIndexed { r, frac ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(KANIME_INFO_ROW_HEIGHT),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                KanimeSkeletonBlock(
                                    shape = KANIME_SKELETON_LINE_SHAPE,
                                    phaseProvider = phaseProvider,
                                    staggerIndex = r + 5,
                                    baseColor = innerBase,
                                    highlightColor = innerHighlight,
                                    containerColor = innerBase,
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .height(12.dp)
                                )
                            }
                        }
                    }
                }
                SettingsDivider(colors = settingsColors)
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (showTranslateSlot) KANIME_CHIP_TOUCH_HEIGHT else KANIME_SYNOPSIS_HEADER_HEIGHT),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        KanimeSkeletonBlock(
                            shape = KANIME_SKELETON_LINE_SHAPE,
                            phaseProvider = phaseProvider,
                            staggerIndex = 7,
                            baseColor = innerBase,
                            highlightColor = innerHighlight,
                            containerColor = innerBase,
                            modifier = Modifier
                                .width(86.dp)
                                .height(14.dp)
                        )
                        if (showTranslateSlot) {
                            Box(
                                modifier = Modifier.size(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                KanimeSkeletonBlock(
                                    shape = CircleShape,
                                    phaseProvider = phaseProvider,
                                    staggerIndex = 8,
                                    baseColor = innerBase,
                                    highlightColor = innerHighlight,
                                    containerColor = innerBase,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    repeat(3) { r ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(descLineSlotHeight),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            KanimeSkeletonBlock(
                                shape = KANIME_SKELETON_LINE_SHAPE,
                                phaseProvider = phaseProvider,
                                staggerIndex = r + 8,
                                baseColor = innerBase,
                                highlightColor = innerHighlight,
                                containerColor = innerBase,
                                modifier = Modifier
                                    .fillMaxWidth(if (r == 2) 0.64f else 0.94f)
                                    .height(12.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Episodes section header + GroupedCard matching kanime_watch_episodes_section
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(KANIME_SECTION_HEADER_HEIGHT),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                KanimeSkeletonBlock(
                    shape = KANIME_SKELETON_LINE_SHAPE,
                    phaseProvider = phaseProvider,
                    staggerIndex = 9,
                    baseColor = outerBase,
                    highlightColor = outerHighlight,
                    containerColor = palette.cardBg,
                    modifier = Modifier
                        .width(116.dp)
                        .height(16.dp)
                )
                Box(
                    modifier = Modifier.height(KANIME_CHIP_TOUCH_HEIGHT),
                    contentAlignment = Alignment.Center
                ) {
                    KanimeSkeletonBlock(
                        shape = CircleShape,
                        phaseProvider = phaseProvider,
                        staggerIndex = 10,
                        baseColor = outerBase,
                        highlightColor = outerHighlight,
                        containerColor = palette.cardBg,
                        modifier = Modifier
                            .width(88.dp)
                            .height(KANIME_CHIP_VISUAL_HEIGHT)
                    )
                }
            }

            GroupedCard(colors = settingsColors, animateSize = false) {
                Column {
                    repeat(3) { idx ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = KANIME_EPISODE_ROW_HORIZONTAL_PADDING,
                                    vertical = KANIME_EPISODE_ROW_VERTICAL_PADDING
                                ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KanimeSkeletonBlock(
                                shape = KANIME_THUMB_SHAPE,
                                phaseProvider = phaseProvider,
                                staggerIndex = idx + 10,
                                baseColor = innerBase,
                                highlightColor = innerHighlight,
                                containerColor = innerBase,
                                modifier = Modifier
                                    .width(KANIME_EPISODE_ROW_THUMB_WIDTH)
                                    .aspectRatio(KANIME_POSTER_ASPECT_RATIO)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier.height(epTitleSlotHeight),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    KanimeSkeletonBlock(
                                        shape = KANIME_SKELETON_LINE_SHAPE,
                                        phaseProvider = phaseProvider,
                                        staggerIndex = idx + 11,
                                        baseColor = innerBase,
                                        highlightColor = innerHighlight,
                                        containerColor = innerBase,
                                        modifier = Modifier
                                            .fillMaxWidth(0.46f)
                                            .height(13.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier.height(epSubSlotHeight),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    KanimeSkeletonBlock(
                                        shape = KANIME_SKELETON_LINE_SHAPE,
                                        phaseProvider = phaseProvider,
                                        staggerIndex = idx + 12,
                                        baseColor = innerBase,
                                        highlightColor = innerHighlight,
                                        containerColor = innerBase,
                                        modifier = Modifier
                                            .fillMaxWidth(0.30f)
                                            .height(11.dp)
                                    )
                                }
                            }
                            KanimeSkeletonBlock(
                                shape = CircleShape,
                                phaseProvider = phaseProvider,
                                staggerIndex = idx + 13,
                                baseColor = innerBase,
                                highlightColor = innerHighlight,
                                containerColor = innerBase,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (idx < 2) SettingsDivider(colors = settingsColors)
                    }
                }
            }
        }

        // 6. Gallery section skeleton matching kanime_watch_gallery_section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                KanimeSkeletonBlock(
                    shape = KANIME_SKELETON_LINE_SHAPE,
                    phaseProvider = phaseProvider,
                    staggerIndex = 12,
                    baseColor = outerBase,
                    highlightColor = outerHighlight,
                    containerColor = palette.cardBg,
                    modifier = Modifier
                        .width(76.dp)
                        .height(16.dp)
                )
                KanimeSkeletonBlock(
                    shape = KANIME_SKELETON_LINE_SHAPE,
                    phaseProvider = phaseProvider,
                    staggerIndex = 13,
                    baseColor = outerBase,
                    highlightColor = outerHighlight,
                    containerColor = palette.cardBg,
                    modifier = Modifier
                        .width(48.dp)
                        .height(12.dp)
                )
            }
            KanimeWatchGallerySkeletonRow(phaseProvider = phaseProvider, count = 2)
        }
    }
}
