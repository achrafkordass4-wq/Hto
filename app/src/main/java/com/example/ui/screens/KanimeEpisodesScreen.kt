package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.network.KanimeAnimeDetails
import com.example.network.KanimeEpisodeDetails
import com.example.network.KanimeEpisodeItem
import com.example.network.KstreamMediaItem
import com.example.network.kstreamScraper
import com.example.ui.MainViewModel
import com.example.ui.components.AppMotion
import com.example.ui.components.AppTophead
import com.example.ui.components.GroupedCard
import com.example.ui.components.HeaderActionIconButton
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.NavIconType
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.SettingsColors
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsExpandableVisibility
import com.example.ui.components.SettingsMotion
import com.example.ui.components.SettingsTokens
import com.example.ui.components.awaitScreenTransitionSettled
import com.example.ui.components.rememberSettingsColors
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val KANIME_EP_KEYWORD_REGEX = Regex("""(?:episode|ep\.?)\s*(\d+)""", RegexOption.IGNORE_CASE)
private val KANIME_TRAILING_DASH_NUM_REGEX = Regex("""-\s*(\d+)\s*$""")
private val KANIME_BASE_DASH_EP_REGEX = Regex("""\s*-\s*Episode\s*\d+.*$""", RegexOption.IGNORE_CASE)
private val KANIME_BASE_SPACE_EP_REGEX = Regex("""\s+Episode\s*\d+.*$""", RegexOption.IGNORE_CASE)
private val KANIME_BASE_TRAILING_DASH_REGEX = Regex("""\s*-\s*\d+$""")
private val KANIME_BASE_TRAILING_SPACE_REGEX = Regex("""\s+\d+$""")
private val KANIME_CLEAN_DASH_EP_REGEX = Regex("""\s*-\s*Episode\s*(\d+)""", RegexOption.IGNORE_CASE)
private val KANIME_CLEAN_SPACE_EP_REGEX = Regex("""\s+Episode\s*(\d+)""", RegexOption.IGNORE_CASE)
private const val WATCH_STAGE_LIST_KEY = "kanime_watch_stage"

private enum class KanimeWatchScreenMode { LOADING, ERROR, CONTENT }

internal fun formatKanimeEpisodeDisplayTitle(
    rawEpisodeTitle: String?,
    fallbackSeriesTitle: String,
    episodeNumber: Int
): String {
    val rawTitle = rawEpisodeTitle?.trim().orEmpty()
    if (rawTitle.isEmpty()) {
        return "$fallbackSeriesTitle - $episodeNumber"
    }
    val cleaned = rawTitle
        .replace(KANIME_CLEAN_DASH_EP_REGEX, " - $1")
        .replace(KANIME_CLEAN_SPACE_EP_REGEX, " - $1")
        .trim()
    val hasExplicitEpisodeMarker = Regex(
        """(?:^|[\s\-–—#])$episodeNumber(?:\s*\([^)]*\))?\s*$|\b(?:episode|ep\.?)\s*0*$episodeNumber\b""",
        RegexOption.IGNORE_CASE
    ).containsMatchIn(cleaned)
    return if (hasExplicitEpisodeMarker) cleaned else "$cleaned - $episodeNumber"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KanimeEpisodesScreen(
    viewModel: MainViewModel,
    item: KstreamMediaItem,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val transitionSettledState = LocalScreenTransitionSettledState.current

    val activeInlineVideo by viewModel.activeInlineVideo.collectAsStateWithLifecycle()
    val resolvingCardId by viewModel.resolvingCardId.collectAsStateWithLifecycle()
    val resolvingStatus by viewModel.resolvingVideoStatus.collectAsStateWithLifecycle()
    val videoResolutionError by viewModel.videoResolutionError.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val kanimeHistoryItems by viewModel.kanimeHistoryItems.collectAsStateWithLifecycle()
    val savedKanimeKeys by viewModel.savedKanimeKeys.collectAsStateWithLifecycle()

    var animeDetails by remember(item.id) { mutableStateOf<KanimeAnimeDetails?>(null) }
    var isAnimeLoading by remember(item.id) { mutableStateOf(true) }
    var animeLoadError by remember(item.id) { mutableStateOf(false) }
    var reloadTrigger by rememberSaveable(item.id) { mutableIntStateOf(0) }
    var isNewestFirst by rememberSaveable(item.id) { mutableStateOf(false) }
    var lightboxIndex by remember(item.id) { mutableStateOf<Int?>(null) }
    var quickActionItem by remember { mutableStateOf<KstreamMediaItem?>(null) }

    val episodeDetailsMap = remember(item.id) { mutableStateMapOf<String, KanimeEpisodeDetails>() }
    val episodeDetailsFailedUrls = remember(item.id) { mutableStateMapOf<String, Boolean>() }
    val translatedDescriptionsMap = remember(item.id, settings.descriptionTargetLang) {
        mutableStateMapOf<String, String>()
    }
    val showingTranslatedUrls = remember(item.id, settings.descriptionTargetLang) {
        mutableStateMapOf<String, Boolean>()
    }

    val baseSeriesTitle = remember(item.title, animeDetails?.title) {
        animeDetails?.title?.takeIf { it.isNotBlank() } ?: item.title
            .replace(KANIME_BASE_DASH_EP_REGEX, "")
            .replace(KANIME_BASE_SPACE_EP_REGEX, "")
            .replace(KANIME_BASE_TRAILING_DASH_REGEX, "")
            .replace(KANIME_BASE_TRAILING_SPACE_REGEX, "")
            .trim()
            .ifEmpty { item.title }
    }

    val targetEpNumber = remember(item.episodeUrl, item.title) {
        val fromUrl = kstreamScraper.extractEpNumber(item.episodeUrl)
        if (fromUrl > 1) fromUrl
        else KANIME_EP_KEYWORD_REGEX.find(item.title)?.groupValues?.get(1)?.toIntOrNull()
            ?: KANIME_TRAILING_DASH_NUM_REGEX.find(item.title)?.groupValues?.get(1)?.toIntOrNull()
            ?: fromUrl
    }

    LaunchedEffect(item.id, item.episodeUrl, reloadTrigger) {
        isAnimeLoading = true
        animeLoadError = false
        episodeDetailsFailedUrls.clear()
        awaitScreenTransitionSettled(transitionSettledState)
        try {
            val loaded = kstreamScraper.getAnimeDetails(item)
            animeDetails = loaded
            loaded.defaultEpisodeDetails?.let { ep ->
                episodeDetailsMap[ep.episodeUrl] = ep
            }
            animeLoadError = false
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Log.e("KanimeEpisodesScreen", "Failed to load anime details for ${item.id}: ${e.message}", e)
            animeLoadError = true
        } finally {
            isAnimeLoading = false
        }
    }

    val episodeList = remember(animeDetails, item.episodeUrl, item.posterUrl, targetEpNumber) {
        animeDetails?.episodes.orEmpty().ifEmpty {
            listOf(
                KanimeEpisodeItem(
                    episodeNumber = targetEpNumber.coerceAtLeast(1),
                    title = "Episode ${targetEpNumber.coerceAtLeast(1)}",
                    episodeUrl = item.episodeUrl,
                    posterUrl = item.posterUrl
                )
            )
        }
    }

    var selectedEpisodeUrl by rememberSaveable(item.id) { mutableStateOf("") }
    LaunchedEffect(episodeList, item.episodeUrl, targetEpNumber) {
        if (selectedEpisodeUrl.isBlank() || episodeList.none { it.episodeUrl == selectedEpisodeUrl }) {
            val initial = episodeList.firstOrNull { it.episodeUrl == item.episodeUrl }
                ?: episodeList.firstOrNull { it.episodeNumber == targetEpNumber }
                ?: episodeList.first()
            selectedEpisodeUrl = initial.episodeUrl
        }
    }

    val activeEpisodeIndex = remember(episodeList, selectedEpisodeUrl) {
        episodeList.indexOfFirst { it.episodeUrl == selectedEpisodeUrl }.coerceAtLeast(0)
    }
    val activeEpisode = episodeList[activeEpisodeIndex]
    val activeDetails = episodeDetailsMap[activeEpisode.episodeUrl]

    val isEpisodeDetailsLoading = !isAnimeLoading &&
        activeEpisode.episodeUrl.isNotBlank() &&
        !episodeDetailsMap.containsKey(activeEpisode.episodeUrl) &&
        episodeDetailsFailedUrls[activeEpisode.episodeUrl] != true &&
        animeDetails?.fetchSucceeded != false

    LaunchedEffect(activeEpisode.episodeUrl, isAnimeLoading, reloadTrigger) {
        if (isAnimeLoading) return@LaunchedEffect
        val url = activeEpisode.episodeUrl
        if (url.isNotBlank() && !episodeDetailsMap.containsKey(url) && episodeDetailsFailedUrls[url] != true) {
            try {
                val loaded = kstreamScraper.getEpisodeDetails(
                    episodeUrl = url,
                    fallbackTitle = "$baseSeriesTitle - ${activeEpisode.episodeNumber}",
                    fallbackPoster = activeEpisode.posterUrl.ifBlank { animeDetails?.posterUrl ?: item.posterUrl }
                )
                episodeDetailsMap[url] = loaded
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("KanimeEpisodesScreen", "Episode details unavailable for $url: ${e.message}")
                episodeDetailsFailedUrls[url] = true
            }
        }
    }

    val (watchedUrls, watchedNumbers) = remember(kanimeHistoryItems, item.id, baseSeriesTitle, item.episodeUrl) {
        val seriesKey = kstreamScraper.normalizeSeriesKey(item.copy(title = baseSeriesTitle))
        val urls = HashSet<String>()
        val numbers = HashSet<Int>()
        for (entry in kanimeHistoryItems) {
            val entryKey = kstreamScraper.normalizeSeriesKey(
                id = entry.seriesId,
                title = entry.seriesTitle.ifBlank { entry.title },
                episodeUrl = entry.episodeUrl
            )
            if (entryKey == seriesKey || (entry.seriesId.isNotBlank() && entry.seriesId == item.id)) {
                val norm = entry.episodeUrl.trim().trimEnd('/').lowercase()
                if (norm.isNotEmpty()) urls.add(norm)
                if (entry.episodeNumber > 0) numbers.add(entry.episodeNumber)
            }
        }
        urls to numbers
    }

    val listState = rememberLazyListState()

    fun stopActiveKanimePlayback() {
        val currentInline = viewModel.activeInlineVideo.value
        if (currentInline != null && currentInline.cardId.startsWith("kanime_ep_")) {
            viewModel.closeInlineVideo(currentInline.cardId)
        }
        val currentResolving = viewModel.resolvingCardId.value
        if (currentResolving != null && currentResolving.startsWith("kanime_ep_")) {
            viewModel.cancelVideoResolution()
        }
    }

    fun selectEpisode(episode: KanimeEpisodeItem) {
        if (episode.episodeUrl == activeEpisode.episodeUrl) return
        stopActiveKanimePlayback()
        lightboxIndex = null
        selectedEpisodeUrl = episode.episodeUrl
        scope.launch { listState.animateScrollToItem(0) }
    }

    LaunchedEffect(listState) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.any { it.key == WATCH_STAGE_LIST_KEY }
        }.distinctUntilChanged().collect { stageVisible ->
            if (!stageVisible && listState.layoutInfo.visibleItemsInfo.isNotEmpty()) {
                val currentInline = viewModel.activeInlineVideo.value
                if (currentInline != null && currentInline.cardId.startsWith("kanime_ep_")) {
                    viewModel.closeInlineVideo(currentInline.cardId)
                }
            }
        }
    }

    DisposableEffect(item.id) {
        onDispose { stopActiveKanimePlayback() }
    }

    fun closeAndBack() {
        stopActiveKanimePlayback()
        viewModel.navigateBack()
    }

    SafeScreenBackHandler {
        if (lightboxIndex != null) {
            lightboxIndex = null
        } else {
            closeAndBack()
        }
    }

    val activeCardId = "kanime_ep_${activeEpisode.episodeUrl}"
    val activeInlineForStage = if (activeInlineVideo?.cardId == activeCardId) activeInlineVideo else null
    val isResolvingStage = resolvingCardId == activeCardId && resolvingStatus != null
    val stageError = if (resolvingCardId == activeCardId) videoResolutionError else null

    val bestPosterUrl = activeDetails?.posterUrl?.takeIf { it.isNotBlank() }
        ?: activeEpisode.posterUrl.takeIf { it.isNotBlank() }
        ?: animeDetails?.posterUrl?.takeIf { it.isNotBlank() }
        ?: item.posterUrl
    val galleryShots = activeDetails?.gallery.orEmpty()
    val galleryThumbs = activeDetails?.galleryThumbnails?.takeIf { it.size == galleryShots.size } ?: galleryShots
    val stageBackdropUrl = galleryThumbs.firstOrNull().orEmpty()
    val displayTitle = formatKanimeEpisodeDisplayTitle(
        rawEpisodeTitle = activeDetails?.title,
        fallbackSeriesTitle = baseSeriesTitle,
        episodeNumber = activeEpisode.episodeNumber
    )
    val altTitle = activeDetails?.alternativeTitle?.takeIf { it.isNotBlank() }
        ?: animeDetails?.alternativeTitle.orEmpty()
    val studioName = activeDetails?.studio?.takeIf { it.isNotBlank() }
        ?: animeDetails?.studio.orEmpty()
    val releaseDate = activeDetails?.date.orEmpty()
    val uploadDate = activeDetails?.uploadDate?.takeIf { it.isNotBlank() && it != releaseDate }.orEmpty()
    val viewsCount = activeDetails?.views.orEmpty()
    val isUncensored = activeDetails?.isUncensored
        ?: (item.isUncensored || activeEpisode.episodeUrl.contains("uncensored", ignoreCase = true))
    val isActiveWatched = watchedUrls.contains(activeEpisode.episodeUrl.trim().trimEnd('/').lowercase()) ||
        watchedNumbers.contains(activeEpisode.episodeNumber)
    val qualityBadges = remember(activeDetails?.qualities, item.qualityBadge) {
        val list = activeDetails?.qualities.orEmpty()
        if (list.isNotEmpty()) list
        else if (item.qualityBadge.isNotBlank()) listOf(item.qualityBadge)
        else emptyList()
    }
    val tags = remember(activeDetails?.tags, animeDetails?.tags) {
        val merged = linkedMapOf<String, com.example.network.KanimeTag>()
        animeDetails?.tags?.forEach { merged[it.slug] = it }
        activeDetails?.tags?.forEach { merged[it.slug] = it }
        merged.values.toList()
    }
    val synopsis = remember(activeDetails?.description, animeDetails?.description) {
        cleanKanimeSynopsis(activeDetails?.description, animeDetails?.description)
    }
    val relatedItems = animeDetails?.related.orEmpty()
    val displayedEpisodes by remember(episodeList, isNewestFirst) {
        derivedStateOf { if (isNewestFirst) episodeList.reversed() else episodeList }
    }

    val saveTargetItem = remember(item, baseSeriesTitle, bestPosterUrl) {
        item.copy(title = baseSeriesTitle, posterUrl = bestPosterUrl)
    }
    val isSeriesSaved = remember(saveTargetItem, savedKanimeKeys) {
        viewModel.isKanimeSaved(saveTargetItem)
    }
    val savedToast = stringResource(R.string.kanime_ep_saved_toast)
    val removedToast = stringResource(R.string.kanime_ep_removed_toast)
    val shareChooserTitle = stringResource(R.string.kanime_ep_share_chooser)
    val browserErrorMsg = stringResource(R.string.kanime_ep_browser_error)

    fun toggleSaveSeries() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val nowSaved = viewModel.toggleSaveKanime(saveTargetItem)
        Toast.makeText(context, if (nowSaved) savedToast else removedToast, Toast.LENGTH_SHORT).show()
    }

    fun shareActiveEpisode() {
        val url = activeEpisode.episodeUrl.ifBlank { return }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, displayTitle)
            putExtra(Intent.EXTRA_TEXT, "$displayTitle\n$url")
        }
        try {
            context.startActivity(Intent.createChooser(intent, shareChooserTitle))
        } catch (_: Exception) {
            Toast.makeText(context, browserErrorMsg, Toast.LENGTH_SHORT).show()
        }
    }

    fun openActiveInBrowser() {
        val url = activeEpisode.episodeUrl.ifBlank { return }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(context, browserErrorMsg, Toast.LENGTH_SHORT).show()
        }
    }

    fun triggerPlayActive() {
        viewModel.playKanimeEpisode(
            episode = activeEpisode.copy(title = displayTitle),
            cardId = activeCardId,
            seriesItem = item.copy(title = baseSeriesTitle, posterUrl = bestPosterUrl),
            resolvedPosterUrl = bestPosterUrl
        )
    }

    val wavePhaseState = rememberHomeSkeletonWavePhase(active = isAnimeLoading || isEpisodeDetailsLoading)
    val phaseProvider: () -> Float = remember(wavePhaseState) { { wavePhaseState.value } }
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val screenMode = when {
        isAnimeLoading -> KanimeWatchScreenMode.LOADING
        animeLoadError -> KanimeWatchScreenMode.ERROR
        else -> KanimeWatchScreenMode.CONTENT
    }
    val topbarSubtitle = when {
        isAnimeLoading || animeLoadError -> stringResource(R.string.kanime_episodes_title)
        episodeList.size == 1 -> stringResource(R.string.kanime_episodes_count_single)
        else -> stringResource(R.string.kanime_ep_of_total, activeEpisode.episodeNumber, episodeList.size)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("kanime_episodes_screen"),
        containerColor = settingsColors.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            AppTophead(
                title = baseSeriesTitle,
                subtitle = topbarSubtitle,
                navIconType = NavIconType.BACK,
                onNavClick = ::closeAndBack,
                navContentDescription = stringResource(R.string.kanime_ep_back),
                navTestTag = "kanime_episodes_back_button",
                showBorder = false,
                actions = {
                    HeaderActionIconButton(
                        onClick = ::shareActiveEpisode,
                        openIconSize = 20.5.dp,
                        modifier = Modifier.testTag("kanime_episodes_share_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.URL_LINK),
                            contentDescription = stringResource(R.string.kanime_ep_share),
                            tint = settingsColors.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                    HeaderActionIconButton(
                        onClick = ::toggleSaveSeries,
                        openIconSize = SettingsTokens.TopBarOpenIconSize,
                        modifier = Modifier.testTag("kanime_episodes_save_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.BOOKMARK, isActive = isSeriesSaved),
                            contentDescription = stringResource(
                                if (isSeriesSaved) R.string.kanime_ep_remove_saved else R.string.kanime_ep_save
                            ),
                            tint = if (isSeriesSaved) accent else settingsColors.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter
        ) {
            AnimatedContent(
                targetState = screenMode,
                transitionSpec = {
                    (AppMotion.DefaultFadeIn togetherWith AppMotion.DefaultFadeOut) using SizeTransform(clip = false)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = KANIME_WATCH_MAX_WIDTH),
                label = "kanime_watch_screen_mode"
            ) { mode ->
                when (mode) {
                    KanimeWatchScreenMode.LOADING -> {
                        KanimeWatchSkeleton(
                            settingsColors = settingsColors,
                            phaseProvider = phaseProvider,
                            showTranslateSlot = settings.translateDescriptions
                        )
                    }

                    KanimeWatchScreenMode.ERROR -> {
                        DirectoryEmptyStateCard(
                            icon = appIcon(AppIconRole.NO_SIGNAL),
                            title = stringResource(R.string.kanime_ep_load_failed),
                            subtitle = stringResource(R.string.kanime_ep_load_failed_subtitle),
                            actionLabel = stringResource(R.string.kanime_ep_retry),
                            onActionClick = { reloadTrigger++ },
                            actionTestTag = "kanime_episodes_retry_button"
                        )
                    }

                    KanimeWatchScreenMode.CONTENT -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .clipToBounds()
                                .manhwaElasticOverscroll(
                                    scrollableState = listState,
                                    isHorizontal = false,
                                    allowStartStretch = true,
                                    allowEndStretch = true
                                )
                                .testTag("kanime_watch_content_list"),
                            contentPadding = PaddingValues(
                                start = SettingsTokens.PageGutter,
                                end = SettingsTokens.PageGutter,
                                top = KANIME_WATCH_TOP_PADDING,
                                bottom = 32.dp + navBottomPadding
                            ),
                            verticalArrangement = Arrangement.spacedBy(KANIME_WATCH_SECTION_SPACING)
                        ) {
                            item(key = WATCH_STAGE_LIST_KEY) {
                                KanimeWatchPlayerStage(
                                    episodeNumber = activeEpisode.episodeNumber,
                                    backdropUrl = stageBackdropUrl,
                                    posterUrl = bestPosterUrl,
                                    contentDescription = displayTitle,
                                    qualityBadge = qualityBadges.firstOrNull().orEmpty(),
                                    isResolving = isResolvingStage,
                                    resolvingStatus = resolvingStatus,
                                    resolutionError = stageError,
                                    inlinePlayback = activeInlineForStage,
                                    exoPlayer = if (activeInlineForStage != null) {
                                        viewModel.sharedPlayerManager.getPlayer()
                                    } else null,
                                    enableVideoPlayerGestures = settings.enableVideoPlayerGestures,
                                    lockInlinePlayerPortrait = settings.lockInlinePlayerPortrait,
                                    onPlayEpisode = ::triggerPlayActive,
                                    onCancelResolution = { viewModel.cancelVideoResolution() },
                                    onDismissResolutionError = { viewModel.dismissVideoError() },
                                    onCloseInlineVideo = { viewModel.closeInlineVideo(activeCardId) },
                                    onFullscreenInlineVideo = { pos ->
                                        viewModel.openFullscreenFromInline(activeCardId, pos, startInLandscape = true)
                                    },
                                    onFullscreenInlineVideoWithMode = { pos, landscape ->
                                        viewModel.openFullscreenFromInline(activeCardId, pos, startInLandscape = landscape)
                                    },
                                    onEnterPipInlineVideo = { pos ->
                                        viewModel.enterPipFromInline(activeCardId, pos)
                                    },
                                    settingsColors = settingsColors,
                                    phaseProvider = phaseProvider
                                )
                            }

                            item(key = "kanime_watch_header_info") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = AppMotion.DefaultFloatSpec,
                                            fadeOutSpec = AppMotion.DefaultFloatSpec,
                                            placementSpec = AppMotion.DefaultIntOffsetSpec
                                        )
                                        .animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = displayTitle,
                                        color = settingsColors.textPrimary,
                                        fontSize = 18.sp,
                                        lineHeight = 23.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.testTag("kanime_watch_title")
                                    )
                                    SettingsExpandableVisibility(visible = altTitle.isNotBlank()) {
                                        Text(
                                            text = altTitle,
                                            color = settingsColors.textSecondary,
                                            fontSize = 12.5.sp,
                                            lineHeight = 17.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        KanimeMetaBadge(
                                            text = stringResource(
                                                if (isUncensored) R.string.kanime_ep_uncensored else R.string.kanime_ep_censored
                                            ),
                                            containerColor = if (isUncensored) accent.copy(alpha = 0.16f) else settingsColors.buttonContainer,
                                            contentColor = if (isUncensored) accent else settingsColors.textSecondary
                                        )
                                        if (isActiveWatched) {
                                            KanimeMetaBadge(
                                                text = stringResource(R.string.kanime_ep_watched),
                                                containerColor = accent.copy(alpha = 0.14f),
                                                contentColor = accent
                                            )
                                        }
                                        qualityBadges.forEach { badge ->
                                            KanimeMetaBadge(
                                                text = badge,
                                                containerColor = settingsColors.buttonContainer,
                                                contentColor = settingsColors.textPrimary
                                            )
                                        }
                                        if (releaseDate.isNotBlank()) {
                                            KanimeMetaBadge(
                                                text = releaseDate,
                                                containerColor = settingsColors.buttonContainer,
                                                contentColor = settingsColors.textSecondary
                                            )
                                        }
                                        if (viewsCount.isNotBlank()) {
                                            KanimeMetaBadge(
                                                text = stringResource(R.string.kanime_ep_views_inline, viewsCount),
                                                containerColor = settingsColors.buttonContainer,
                                                contentColor = settingsColors.textSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "kanime_watch_actions") {
                                val actionsRowState = rememberLazyListState()
                                val primaryLabel = when {
                                    activeInlineForStage != null -> stringResource(R.string.kanime_ep_playing_close)
                                    isResolvingStage -> stringResource(R.string.kanime_ep_resolving)
                                    stageError != null -> stringResource(R.string.kanime_ep_retry_playback)
                                    else -> stringResource(R.string.kanime_ep_watch)
                                }
                                val primaryIcon = when {
                                    activeInlineForStage != null -> AppIconRole.STOP
                                    stageError != null -> AppIconRole.REFRESH
                                    else -> AppIconRole.PLAY
                                }
                                LazyRow(
                                    state = actionsRowState,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .manhwaElasticOverscroll(actionsRowState, isHorizontal = true),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    item(key = "act_watch") {
                                        KanimeClientChip(
                                            label = primaryLabel,
                                            iconRole = primaryIcon,
                                            selected = true,
                                            accent = accent,
                                            onClick = {
                                                when {
                                                    activeInlineForStage != null -> viewModel.closeInlineVideo(activeCardId)
                                                    isResolvingStage -> viewModel.cancelVideoResolution()
                                                    else -> triggerPlayActive()
                                                }
                                            },
                                            modifier = Modifier.testTag("kanime_watch_primary_cta")
                                        )
                                    }
                                    if (episodeList.size > 1) {
                                        item(key = "act_prev") {
                                            val canPrev = activeEpisodeIndex > 0
                                            KanimeClientChip(
                                                label = stringResource(R.string.kanime_ep_prev),
                                                iconRole = AppIconRole.BACK,
                                                selected = false,
                                                accent = accent,
                                                onClick = { if (canPrev) selectEpisode(episodeList[activeEpisodeIndex - 1]) },
                                                modifier = Modifier
                                                    .alpha(if (canPrev) 1f else 0.42f)
                                                    .testTag("kanime_ep_prev_button")
                                            )
                                        }
                                        item(key = "act_next") {
                                            val canNext = activeEpisodeIndex < episodeList.lastIndex
                                            KanimeClientChip(
                                                label = stringResource(R.string.kanime_ep_next),
                                                iconRole = AppIconRole.CHEVRON_FORWARD,
                                                selected = false,
                                                accent = accent,
                                                onClick = { if (canNext) selectEpisode(episodeList[activeEpisodeIndex + 1]) },
                                                modifier = Modifier
                                                    .alpha(if (canNext) 1f else 0.42f)
                                                    .testTag("kanime_ep_next_button")
                                            )
                                        }
                                    }
                                    item(key = "act_save") {
                                        KanimeClientChip(
                                            label = stringResource(
                                                if (isSeriesSaved) R.string.kanime_ep_saved_short else R.string.kanime_ep_save_short
                                            ),
                                            iconRole = AppIconRole.BOOKMARK,
                                            selected = isSeriesSaved,
                                            accent = accent,
                                            onClick = ::toggleSaveSeries
                                        )
                                    }
                                    item(key = "act_browser") {
                                        KanimeClientChip(
                                            label = stringResource(R.string.kanime_ep_open_browser),
                                            iconRole = AppIconRole.OPEN_IN_NEW,
                                            selected = false,
                                            accent = accent,
                                            onClick = ::openActiveInBrowser,
                                            modifier = Modifier.testTag("kanime_ep_browser_button")
                                        )
                                    }
                                }
                            }

                            if (animeDetails?.fetchSucceeded == false) {
                                item(key = "kanime_offline_notice") {
                                    KanimeErrorActionBanner(
                                        errorMessage = stringResource(R.string.kanime_ep_offline_banner),
                                        onRetry = { reloadTrigger++ },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = AppMotion.DefaultFloatSpec,
                                                fadeOutSpec = AppMotion.DefaultFloatSpec,
                                                placementSpec = AppMotion.DefaultIntOffsetSpec
                                            )
                                    )
                                }
                            }

                            item(key = "kanime_watch_details_card") {
                                GroupedCard(
                                    colors = settingsColors,
                                    contentPadding = PaddingValues(KANIME_WATCH_CARD_PADDING),
                                    animateSize = true,
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = AppMotion.DefaultFloatSpec,
                                        fadeOutSpec = AppMotion.DefaultFloatSpec,
                                        placementSpec = AppMotion.DefaultIntOffsetSpec
                                    )
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            KanimeShimmerImage(
                                                url = bestPosterUrl,
                                                contentDescription = baseSeriesTitle,
                                                shape = KANIME_THUMB_SHAPE,
                                                containerColor = settingsColors.buttonContainer,
                                                phaseProvider = phaseProvider,
                                                staggerIndex = 4,
                                                requestWidth = 300,
                                                requestHeight = 440,
                                                edgeCornerRadiusDp = KANIME_THUMB_CORNER_RADIUS.value,
                                                fallbackIcon = AppIconRole.IMAGE,
                                                fallbackIconSize = 22.dp,
                                                modifier = Modifier
                                                    .width(KANIME_DETAILS_POSTER_WIDTH)
                                                    .aspectRatio(KANIME_POSTER_ASPECT_RATIO)
                                            )

                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize),
                                                verticalArrangement = Arrangement.spacedBy(KANIME_INFO_ROW_SPACING)
                                            ) {
                                                KanimeInfoKeyValueRow(
                                                    label = stringResource(R.string.kanime_ep_series_label),
                                                    value = baseSeriesTitle,
                                                    settingsColors = settingsColors
                                                )
                                                KanimeInfoKeyValueRow(
                                                    label = stringResource(R.string.kanime_ep_episode_label),
                                                    value = stringResource(R.string.kanime_ep_of_total, activeEpisode.episodeNumber, episodeList.size),
                                                    settingsColors = settingsColors
                                                )
                                                if (releaseDate.isNotBlank() || isEpisodeDetailsLoading) {
                                                    KanimeInfoKeyValueRow(
                                                        label = stringResource(R.string.kanime_ep_released_label),
                                                        value = releaseDate,
                                                        settingsColors = settingsColors,
                                                        isLoading = isEpisodeDetailsLoading && releaseDate.isBlank(),
                                                        phaseProvider = phaseProvider,
                                                        staggerIndex = 6
                                                    )
                                                }
                                                if (uploadDate.isNotBlank() || isEpisodeDetailsLoading) {
                                                    KanimeInfoKeyValueRow(
                                                        label = stringResource(R.string.kanime_ep_uploaded_label),
                                                        value = uploadDate,
                                                        settingsColors = settingsColors,
                                                        isLoading = isEpisodeDetailsLoading && uploadDate.isBlank(),
                                                        phaseProvider = phaseProvider,
                                                        staggerIndex = 7
                                                    )
                                                }
                                            }
                                        }

                                        SettingsExpandableVisibility(visible = studioName.isNotBlank()) {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                SettingsDivider(colors = settingsColors)
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = KANIME_CHIP_TOUCH_HEIGHT),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.kanime_ep_studio_label),
                                                        color = settingsColors.textPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    KanimeActiveFilterTag(
                                                        text = studioName,
                                                        accent = accent,
                                                        showClose = false,
                                                        trailingIcon = AppIconRole.CHEVRON_FORWARD,
                                                        onClick = {
                                                            stopActiveKanimePlayback()
                                                            viewModel.openKanimeFilteredByStudio(studioName)
                                                        },
                                                        modifier = Modifier.testTag("kanime_ep_studio_link")
                                                    )
                                                }
                                            }
                                        }

                                        SettingsExpandableVisibility(visible = tags.isNotEmpty()) {
                                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                                SettingsDivider(colors = settingsColors)
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Text(
                                                        text = stringResource(R.string.kanime_ep_tags_label),
                                                        color = settingsColors.textPrimary,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    FlowRow(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        verticalArrangement = Arrangement.spacedBy(0.dp)
                                                    ) {
                                                        tags.forEach { tag ->
                                                            KanimeClientChip(
                                                                label = tag.name,
                                                                iconRole = null,
                                                                selected = false,
                                                                accent = accent,
                                                                onClick = {
                                                                    stopActiveKanimePlayback()
                                                                    viewModel.openKanimeFilteredByTag(tag.slug, tag.name)
                                                                },
                                                                modifier = Modifier.testTag("kanime_ep_tag_${tag.slug}")
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        SettingsDivider(colors = settingsColors)

                                        KanimeExpandableSynopsis(
                                            episodeNumber = activeEpisode.episodeNumber,
                                            rawDescription = synopsis,
                                            translateEnabled = settings.translateDescriptions,
                                            targetLang = settings.descriptionTargetLang,
                                            translatedDescription = translatedDescriptionsMap[activeEpisode.episodeUrl],
                                            isShowingTranslated = showingTranslatedUrls[activeEpisode.episodeUrl] == true,
                                            onTranslationSuccess = { translated ->
                                                translatedDescriptionsMap[activeEpisode.episodeUrl] = translated
                                                showingTranslatedUrls[activeEpisode.episodeUrl] = true
                                            },
                                            onToggleShowTranslated = { show ->
                                                if (show) showingTranslatedUrls[activeEpisode.episodeUrl] = true
                                                else showingTranslatedUrls.remove(activeEpisode.episodeUrl)
                                            },
                                            settingsColors = settingsColors,
                                            isLoading = isEpisodeDetailsLoading,
                                            phaseProvider = phaseProvider
                                        )
                                    }
                                }
                            }

                            item(key = "kanime_watch_episodes_section") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = AppMotion.DefaultFloatSpec,
                                            fadeOutSpec = AppMotion.DefaultFloatSpec,
                                            placementSpec = AppMotion.DefaultIntOffsetSpec
                                        ),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(KANIME_SECTION_HEADER_HEIGHT),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${stringResource(R.string.kanime_episodes_title)} (${episodeList.size})",
                                            color = settingsColors.textPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (episodeList.size > 1) {
                                            KanimeClientChip(
                                                label = stringResource(
                                                    if (isNewestFirst) R.string.kanime_ep_sort_newest else R.string.kanime_ep_sort_oldest
                                                ),
                                                iconRole = if (isNewestFirst) AppIconRole.SORT_DESC else AppIconRole.SORT_ASC,
                                                selected = false,
                                                accent = accent,
                                                onClick = { isNewestFirst = !isNewestFirst },
                                                modifier = Modifier.testTag("kanime_episodes_sort_toggle")
                                            )
                                        }
                                    }

                                    GroupedCard(colors = settingsColors, animateSize = true) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            displayedEpisodes.forEachIndexed { idx, ep ->
                                                val isSelected = ep.episodeUrl == activeEpisode.episodeUrl
                                                val isPlaying = activeInlineVideo?.cardId == "kanime_ep_${ep.episodeUrl}"
                                                val isWatched = watchedUrls.contains(ep.episodeUrl.trim().trimEnd('/').lowercase()) ||
                                                    watchedNumbers.contains(ep.episodeNumber)
                                                val epPoster = episodeDetailsMap[ep.episodeUrl]?.posterUrl?.takeIf { it.isNotBlank() }
                                                    ?: ep.posterUrl.ifBlank { bestPosterUrl }
                                                val epDate = episodeDetailsMap[ep.episodeUrl]?.date.orEmpty()

                                                KanimeEpisodeSelectorRow(
                                                    episode = ep,
                                                    posterUrl = epPoster,
                                                    subtitle = epDate.ifBlank {
                                                        stringResource(R.string.kanime_ep_short_label, ep.episodeNumber)
                                                    },
                                                    isSelected = isSelected,
                                                    isPlaying = isPlaying,
                                                    isWatched = isWatched,
                                                    accent = accent,
                                                    settingsColors = settingsColors,
                                                    phaseProvider = phaseProvider,
                                                    staggerIndex = idx,
                                                    onClick = { selectEpisode(ep) }
                                                )
                                                if (idx < displayedEpisodes.lastIndex) {
                                                    SettingsDivider(colors = settingsColors)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (galleryShots.isNotEmpty() || isEpisodeDetailsLoading) {
                                item(key = "kanime_watch_gallery_section") {
                                    val galleryRowState = rememberLazyListState()
                                    val isGalleryLoading = galleryShots.isEmpty() && isEpisodeDetailsLoading
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = AppMotion.DefaultFloatSpec,
                                                fadeOutSpec = AppMotion.DefaultFloatSpec,
                                                placementSpec = AppMotion.DefaultIntOffsetSpec
                                            ),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(22.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.kanime_ep_gallery),
                                                color = settingsColors.textPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (galleryShots.isNotEmpty()) {
                                                Text(
                                                    text = if (galleryShots.size == 1) {
                                                        stringResource(R.string.kanime_ep_shots_single)
                                                    } else {
                                                        stringResource(R.string.kanime_ep_shots_plural, galleryShots.size)
                                                    },
                                                    color = settingsColors.textSecondary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            } else {
                                                KanimeSkeletonBlock(
                                                    shape = KANIME_SKELETON_LINE_SHAPE,
                                                    phaseProvider = phaseProvider,
                                                    staggerIndex = 13,
                                                    modifier = Modifier
                                                        .width(48.dp)
                                                        .height(12.dp)
                                                )
                                            }
                                        }
                                        Crossfade(
                                            targetState = isGalleryLoading,
                                            animationSpec = AppMotion.DefaultFloatSpec,
                                            label = "kanime_gallery_loading_fade"
                                        ) { loadingShots ->
                                            if (loadingShots) {
                                                KanimeWatchGallerySkeletonRow(phaseProvider = phaseProvider, count = 3)
                                            } else {
                                                LazyRow(
                                                    state = galleryRowState,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .manhwaElasticOverscroll(galleryRowState, isHorizontal = true)
                                                        .testTag("kanime_watch_gallery_row"),
                                                    horizontalArrangement = Arrangement.spacedBy(KANIME_ROW_ITEM_SPACING)
                                                ) {
                                                    itemsIndexed(galleryThumbs, key = { idx, url -> "shot_${idx}_$url" }) { idx, thumbUrl ->
                                                        val shotInteraction = remember { MutableInteractionSource() }
                                                        KanimeShimmerImage(
                                                            url = thumbUrl,
                                                            contentDescription = stringResource(
                                                                R.string.kanime_ep_shot_content_desc,
                                                                activeEpisode.episodeNumber,
                                                                idx + 1
                                                            ),
                                                            shape = KANIME_POSTER_SHAPE,
                                                            containerColor = settingsColors.cardContainer,
                                                            phaseProvider = phaseProvider,
                                                            staggerIndex = idx,
                                                            edgeCornerRadiusDp = KANIME_POSTER_CORNER_RADIUS.value,
                                                            fallbackIcon = AppIconRole.IMAGE,
                                                            fallbackIconSize = 24.dp,
                                                            modifier = Modifier
                                                                .width(KANIME_GALLERY_THUMB_WIDTH)
                                                                .aspectRatio(KANIME_WIDE_ASPECT_RATIO)
                                                                .manhwaPressSpring(shotInteraction, pressedScale = 0.96f)
                                                                .clip(KANIME_POSTER_SHAPE)
                                                                .clickable(
                                                                    interactionSource = shotInteraction,
                                                                    indication = LocalIndication.current,
                                                                    role = Role.Button
                                                                ) { lightboxIndex = idx }
                                                                .testTag("kanime_gallery_thumb_$idx")
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (relatedItems.isNotEmpty()) {
                                item(key = "kanime_watch_related_section") {
                                    val relatedRowState = rememberLazyListState()
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = AppMotion.DefaultFloatSpec,
                                                fadeOutSpec = AppMotion.DefaultFloatSpec,
                                                placementSpec = AppMotion.DefaultIntOffsetSpec
                                            ),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.kanime_ep_related_section),
                                            color = settingsColors.textPrimary,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        LazyRow(
                                            state = relatedRowState,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .manhwaElasticOverscroll(relatedRowState, isHorizontal = true)
                                                .testTag("kanime_watch_related_row"),
                                            horizontalArrangement = Arrangement.spacedBy(KANIME_ROW_ITEM_SPACING)
                                        ) {
                                            itemsIndexed(relatedItems, key = { _, rel -> "rel_${rel.id}" }) { idx, rel ->
                                                val isSaved = remember(rel, savedKanimeKeys) {
                                                    savedKanimeKeys.contains(kstreamScraper.normalizeSeriesKey(rel))
                                                }
                                                KanimeCleanPosterCard(
                                                    item = rel,
                                                    isSaved = isSaved,
                                                    cardIndex = idx,
                                                    onClick = {
                                                        stopActiveKanimePlayback()
                                                        viewModel.openKanimeItem(rel)
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        quickActionItem = rel
                                                    },
                                                    modifier = Modifier.width(KANIME_SPOTLIGHT_CARD_WIDTH)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    lightboxIndex?.let { startIdx ->
        KanimeGalleryLightboxDialog(
            shots = galleryShots,
            initialIndex = startIdx,
            episodeNumber = activeEpisode.episodeNumber,
            onDismiss = { lightboxIndex = null }
        )
    }

    quickActionItem?.let { target ->
        val isSaved = remember(target, savedKanimeKeys) { viewModel.isKanimeSaved(target) }
        KanimeItemQuickActionsBottomSheet(
            item = target,
            isSaved = isSaved,
            onOpenEpisodes = {
                quickActionItem = null
                stopActiveKanimePlayback()
                viewModel.openKanimeItem(target)
            },
            onToggleSave = {
                val nowSaved = viewModel.toggleSaveKanime(target)
                quickActionItem = null
                Toast.makeText(context, if (nowSaved) savedToast else removedToast, Toast.LENGTH_SHORT).show()
            },
            onDismissRequest = { quickActionItem = null }
        )
    }
}

@Composable
private fun KanimeMetaBadge(
    text: String,
    containerColor: Color,
    contentColor: Color
) {
    Box(
        modifier = Modifier
            .height(KANIME_META_BADGE_HEIGHT)
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun KanimeInfoKeyValueRow(
    label: String,
    value: String,
    settingsColors: SettingsColors,
    isLoading: Boolean = false,
    phaseProvider: (() -> Float)? = null,
    staggerIndex: Int = 0
) {
    val innerBase = settingsColors.buttonContainer
    val innerHighlight = if (settingsColors.isLight) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = KANIME_INFO_ROW_HEIGHT),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label:",
            color = settingsColors.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        if (isLoading) {
            KanimeSkeletonBlock(
                shape = KANIME_SKELETON_LINE_SHAPE,
                phaseProvider = phaseProvider,
                staggerIndex = staggerIndex,
                baseColor = innerBase,
                highlightColor = innerHighlight,
                containerColor = innerBase,
                modifier = Modifier
                    .width(92.dp)
                    .height(12.dp)
            )
        } else {
            Text(
                text = value,
                color = settingsColors.textPrimary,
                fontSize = 12.5.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun KanimeEpisodeSelectorRow(
    episode: KanimeEpisodeItem,
    posterUrl: String,
    subtitle: String,
    isSelected: Boolean,
    isPlaying: Boolean,
    isWatched: Boolean,
    accent: Color,
    settingsColors: SettingsColors,
    phaseProvider: (() -> Float)? = null,
    staggerIndex: Int = 0,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val titleSlotHeight = rememberKanimeLineSlotHeight(lineHeight = 18.sp, minHeight = 18.dp)
    val rowBg by animateColorAsState(
        targetValue = if (isSelected) accent.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = AppMotion.DefaultColorSpec,
        label = "kanime_ep_row_bg"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(
                horizontal = KANIME_EPISODE_ROW_HORIZONTAL_PADDING,
                vertical = KANIME_EPISODE_ROW_VERTICAL_PADDING
            )
            .testTag("kanime_episode_row_${episode.episodeNumber}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(KANIME_EPISODE_ROW_THUMB_WIDTH)
                .aspectRatio(KANIME_POSTER_ASPECT_RATIO)
                .clip(KANIME_THUMB_SHAPE)
                .then(
                    if (isSelected) Modifier.border(1.5.dp, accent, KANIME_THUMB_SHAPE) else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            KanimeShimmerImage(
                url = posterUrl,
                contentDescription = episode.title,
                shape = KANIME_THUMB_SHAPE,
                containerColor = settingsColors.buttonContainer,
                phaseProvider = phaseProvider,
                staggerIndex = staggerIndex,
                requestWidth = 180,
                requestHeight = 260,
                fallbackIcon = AppIconRole.PLAY,
                fallbackIconSize = 16.dp,
                modifier = Modifier.fillMaxSize()
            )
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.PLAY, isActive = true),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier.heightIn(min = titleSlotHeight),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = stringResource(R.string.kanime_ep_number_label, episode.episodeNumber),
                    color = if (isSelected) accent else settingsColors.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier.animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = subtitle,
                    color = settingsColors.textSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1
                )
                AnimatedVisibility(
                    visible = isPlaying || isSelected,
                    enter = expandHorizontally(AppMotion.DefaultIntSizeSpec) + AppMotion.DefaultFadeIn,
                    exit = shrinkHorizontally(AppMotion.DefaultIntSizeSpec) + AppMotion.DefaultFadeOut
                ) {
                    KanimeMetaBadge(
                        text = stringResource(
                            if (isPlaying) R.string.kanime_ep_playing_badge else R.string.kanime_ep_selected_badge
                        ),
                        containerColor = accent.copy(alpha = 0.16f),
                        contentColor = accent
                    )
                }
                if (isWatched) {
                    Icon(
                        imageVector = appIcon(AppIconRole.CHECK_CIRCLE, isActive = true),
                        contentDescription = stringResource(R.string.kanime_ep_watched),
                        tint = if (isSelected) accent else settingsColors.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Icon(
            imageVector = appIcon(if (isSelected) AppIconRole.PLAY else AppIconRole.CHEVRON_FORWARD, isActive = isSelected),
            contentDescription = null,
            tint = if (isSelected) accent else settingsColors.textSecondary.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp)
        )
    }
}
