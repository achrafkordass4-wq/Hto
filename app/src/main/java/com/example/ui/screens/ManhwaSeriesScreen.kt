package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.downloads.ManhwaChapterDownload
import com.example.downloads.ManhwaChapterDownloadStatus
import com.example.downloads.ManhwaDownloadManager
import com.example.network.GoogleTranslateService
import com.example.network.ManhwaChapterItem
import com.example.network.ManhwaMediaItem
import com.example.network.ManhwaReadScraper
import com.example.network.ManhwaSeriesDetails
import com.example.ui.MainViewModel
import com.example.ui.ScreenState
import com.example.ui.components.AppMotion
import com.example.ui.components.AppTophead
import com.example.ui.components.GroupedCard
import com.example.ui.components.HeaderActionIconButton
import com.example.ui.components.LocalCardEdgeEffectEnabled
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.NavIconType
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.SettingsColors
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.SettingsTokens
import com.example.ui.components.awaitScreenTransitionSettled
import com.example.ui.components.cardEdgeEffect
import com.example.ui.components.rememberRestorableLazyListState
import com.example.ui.components.rememberSettingsColors
import com.example.ui.components.sharedShimmerBackground
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManhwaSeriesScreen(
    viewModel: MainViewModel,
    item: ManhwaMediaItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val isBetaTest = LocalBetaTestPrivacy.current

    SafeScreenBackHandler(onBack = onBack)

    val seriesKey = remember(item) { ManhwaReadScraper.normalizeSeriesKey(item) }
    val currentSettings by viewModel.settings.collectAsStateWithLifecycle()
    val savedKeys by viewModel.savedManhwaKeys.collectAsStateWithLifecycle()
    val isSaved = remember(seriesKey, savedKeys) { savedKeys.contains(seriesKey) }
    val seriesDownloadsMap by remember(viewModel, seriesKey) {
        viewModel.manhwaDownloads
            .map { list ->
                list.filter { it.seriesId == seriesKey }
                    .associateBy { dl -> dl.chapterUrl.trim().trimEnd('/').lowercase() }
            }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = emptyMap())
    val activeDownloadCount by viewModel.manhwaActiveDownloadCount.collectAsStateWithLifecycle()
    val manhwaProgressMap by viewModel.manhwaReadingProgress.collectAsStateWithLifecycle()
    val savedProgress = remember(manhwaProgressMap, seriesKey) { manhwaProgressMap[seriesKey] }

    var details by remember(seriesKey) { mutableStateOf<ManhwaSeriesDetails?>(null) }
    var isLoading by remember(seriesKey) { mutableStateOf(true) }
    var errorMessage by remember(seriesKey) { mutableStateOf<String?>(null) }
    var reloadTrigger by rememberSaveable(seriesKey) { mutableIntStateOf(0) }
    var newestFirst by rememberSaveable(seriesKey) { mutableStateOf(true) }
    var hasToggledSort by rememberSaveable(seriesKey) { mutableStateOf(false) }
    var isSynopsisExpanded by rememberSaveable(seriesKey) { mutableStateOf(false) }
    var showVerifySheet by rememberSaveable(seriesKey) { mutableStateOf(false) }

    val chapterSortAlpha = remember { Animatable(1f) }
    val chapterSortSlideY = remember { Animatable(0f) }

    LaunchedEffect(newestFirst) {
        if (hasToggledSort) {
            chapterSortAlpha.snapTo(0.28f)
            chapterSortSlideY.snapTo(if (newestFirst) 12f else -12f)
            coroutineScope {
                launch {
                    chapterSortAlpha.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 260, easing = AppMotion.SmoothEaseOut)
                    )
                }
                launch {
                    chapterSortSlideY.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(
                            dampingRatio = 0.82f,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
                }
            }
        }
    }

    val transitionSettledState = LocalScreenTransitionSettledState.current

    LaunchedEffect(seriesKey, reloadTrigger) {
        isLoading = true
        errorMessage = null
        awaitScreenTransitionSettled(transitionSettledState)
        val result = withContext(Dispatchers.IO) {
            runCatching {
                ManhwaReadScraper.getSeriesDetails(
                    item = item,
                    forceRefresh = reloadTrigger > 0,
                    context = context
                )
            }
        }
        result.onSuccess { loaded ->
            details = loaded
            isLoading = false
        }.onFailure { err ->
            errorMessage = err.message ?: "Failed to load Manhwa series"
            isLoading = false
        }
    }

    val completedOfflineChapters = remember(seriesDownloadsMap) {
        seriesDownloadsMap.values
            .filter { it.status == ManhwaChapterDownloadStatus.COMPLETED }
            .map { it.toChapterItem() }
    }

    // Merge remote chapters with any local downloaded chapters for this series (offline-ready fallback)
    val ascendingChapters = remember(details, completedOfflineChapters) {
        val remote = details?.chapters.orEmpty()
        val combined = if (remote.isNotEmpty()) remote else completedOfflineChapters
        combined
            .distinctBy { it.chapterUrl.trim().trimEnd('/').lowercase() }
            .sortedBy { it.chapterNumber }
    }

    val displayedChapters = remember(ascendingChapters, newestFirst) {
        if (newestFirst) ascendingChapters.asReversed() else ascendingChapters
    }

    val missingChapters = remember(ascendingChapters, seriesDownloadsMap) {
        ascendingChapters.filter { chapter ->
            val dl = seriesDownloadsMap[chapter.chapterUrl.trim().trimEnd('/').lowercase()]
            dl == null || (dl.status != ManhwaChapterDownloadStatus.COMPLETED &&
                !ManhwaChapterDownloadStatus.isPendingOrActive(dl.status))
        }
    }

    val effectiveSeriesItem = remember(item, details) {
        val d = details
        if (d != null) {
            item.copy(
                title = d.title.ifBlank { item.title },
                posterUrl = d.posterUrl.ifBlank { item.posterUrl },
                seriesUrl = d.seriesUrl.ifBlank { item.seriesUrl },
                rating = d.rating.ifBlank { item.rating }
            )
        } else {
            item
        }
    }

    val scrollKey = remember(seriesKey) { "manhwa_series_$seriesKey" }
    val listState = rememberRestorableLazyListState(
        scrollKey = scrollKey,
        viewModel = viewModel,
        itemCount = displayedChapters.size + 2,
        isLoading = isLoading
    )

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("manhwa_series_screen"),
        containerColor = settingsColors.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            AppTophead(
                title = effectiveSeriesItem.title,
                navIconType = NavIconType.BACK,
                onNavClick = onBack,
                showBorder = false,
                actions = {
                    HeaderActionIconButton(
                        onClick = { viewModel.navigateTo(ScreenState.ManhwaDownloads) },
                        openIconSize = 22.dp,
                        modifier = Modifier.testTag("manhwa_series_downloads_button"),
                        overlay = { _ ->
                            if (activeDownloadCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 8.dp, end = 8.dp)
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                        .border(1.5.dp, palette.bg, CircleShape)
                                )
                            }
                        }
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.DOWNLOAD),
                            contentDescription = "Manhwa Downloads",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    HeaderActionIconButton(
                        onClick = {
                            val nowSaved = viewModel.toggleSaveManhwa(effectiveSeriesItem)
                            Toast.makeText(
                                context,
                                if (nowSaved) "Saved to Manhwa" else "Removed from Saved",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        openIconSize = 22.dp,
                        modifier = Modifier.testTag("manhwa_series_bookmark_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.BOOKMARK, isActive = isSaved),
                            contentDescription = if (isSaved) "Remove from Saved" else "Save Manhwa",
                            tint = if (isSaved) accent else palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding())
                .manhwaElasticOverscroll(
                    scrollableState = listState,
                    isHorizontal = false,
                    allowStartStretch = true,
                    allowEndStretch = true
                )
                .testTag("manhwa_series_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 32.dp + navBottomPadding
            )
        ) {
            item(key = "manhwa_series_header") {
                Box(modifier = Modifier.padding(bottom = 14.dp)) {
                    ManhwaSeriesHeroSection(
                        item = effectiveSeriesItem,
                        details = details,
                        isLoading = isLoading,
                        isBetaTest = isBetaTest,
                        isSynopsisExpanded = isSynopsisExpanded,
                        onToggleSynopsis = { isSynopsisExpanded = !isSynopsisExpanded },
                        translateDescriptions = currentSettings.translateDescriptions,
                        descriptionTargetLang = currentSettings.descriptionTargetLang,
                        colors = settingsColors,
                        accent = accent
                    )
                }
            }

            if (ascendingChapters.isNotEmpty()) {
                item(key = "manhwa_series_actions_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val savedChapter = remember(ascendingChapters, savedProgress) {
                            val targetUrl = savedProgress?.chapterUrl?.trimEnd('/') ?: return@remember null
                            ascendingChapters.firstOrNull {
                                it.chapterUrl.trimEnd('/').equals(targetUrl, ignoreCase = true)
                            }
                        }
                        val launchChapter = savedChapter ?: ascendingChapters.first()
                        val launchPageIndex = if (savedChapter != null) {
                            savedProgress?.pageIndex?.coerceAtLeast(0) ?: 0
                        } else {
                            0
                        }
                        val launchLabel = if (savedChapter != null) {
                            val chapTag = savedChapter.numberLabel.ifBlank { savedChapter.title }
                            "Continue $chapTag"
                        } else {
                            "Start Reading"
                        }
                        val readInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .manhwaPressSpring(interactionSource = readInteraction, pressedScale = 0.96f)
                                .clip(CircleShape)
                                .background(settingsColors.primaryButtonBg)
                                .clickable(
                                    interactionSource = readInteraction,
                                    indication = androidx.compose.foundation.LocalIndication.current,
                                    role = Role.Button
                                ) {
                                    viewModel.openManhwaReader(
                                        series = effectiveSeriesItem,
                                        chapter = launchChapter,
                                        chapters = ascendingChapters,
                                        initialPageIndex = launchPageIndex
                                    )
                                }
                                .testTag("manhwa_series_read_first_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 16.dp)
                            ) {
                                Icon(
                                    imageVector = appIcon(AppIconRole.BOOK_OPEN),
                                    contentDescription = null,
                                    tint = settingsColors.primaryButtonText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = launchLabel,
                                    color = settingsColors.primaryButtonText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (missingChapters.isNotEmpty()) {
                            val downloadAllInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .manhwaPressSpring(interactionSource = downloadAllInteraction, pressedScale = 0.96f)
                                    .clip(CircleShape)
                                    .background(settingsColors.buttonContainer)
                                    .clickable(
                                        interactionSource = downloadAllInteraction,
                                        indication = androidx.compose.foundation.LocalIndication.current,
                                        role = Role.Button
                                    ) {
                                        val queued = viewModel.downloadManhwaChapters(
                                            series = effectiveSeriesItem,
                                            chapters = missingChapters
                                        )
                                        Toast.makeText(
                                            context,
                                            if (queued > 0) "Queued $queued chapter${if (queued == 1) "" else "s"}" else "Chapters already queued",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                    .testTag("manhwa_series_download_all_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Icon(
                                        imageVector = appIcon(AppIconRole.DOWNLOAD),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (missingChapters.size == ascendingChapters.size) {
                                            "Download All"
                                        } else {
                                            "Queue (${missingChapters.size})"
                                        },
                                        color = settingsColors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isLoading && ascendingChapters.isEmpty()) {
                item(key = "manhwa_series_chapters_loading") {
                    ManhwaSeriesChaptersSkeletonCard(colors = settingsColors)
                }
            } else if (errorMessage != null && ascendingChapters.isEmpty()) {
                item(key = "manhwa_series_error_card") {
                    GroupedCard(colors = settingsColors) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = appIcon(AppIconRole.NO_SIGNAL),
                                contentDescription = null,
                                tint = settingsColors.textSecondary,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = errorMessage ?: "Unable to load chapters",
                                color = settingsColors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val isCfError = ManhwaReadScraper.isCloudflareErrorMessage(errorMessage)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { reloadTrigger++ },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isCfError) settingsColors.buttonContainer else settingsColors.primaryButtonBg,
                                        contentColor = if (isCfError) settingsColors.textPrimary else settingsColors.primaryButtonText
                                    ),
                                    modifier = Modifier.testTag("manhwa_series_retry_button")
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                                if (isCfError) {
                                    Button(
                                        onClick = { showVerifySheet = true },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accent,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.testTag("manhwa_series_verify_site_button")
                                    ) {
                                        Text("Verify Site", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (displayedChapters.isNotEmpty()) {
                item(key = "manhwa_series_chapters_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SettingsSectionHeader(
                            text = "Chapters (${displayedChapters.size})"
                        )

                        val sortInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .manhwaPressSpring(interactionSource = sortInteraction, pressedScale = 0.94f)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = sortInteraction,
                                    indication = androidx.compose.foundation.LocalIndication.current,
                                    role = Role.Button
                                ) {
                                    hasToggledSort = true
                                    newestFirst = !newestFirst
                                }
                                .testTag("manhwa_series_sort_chapters_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedContent(
                                targetState = newestFirst,
                                transitionSpec = {
                                    val dir = if (targetState) -1 else 1
                                    (fadeIn(animationSpec = tween(220, easing = AppMotion.SmoothEaseOut)) +
                                        slideInVertically(animationSpec = tween(220, easing = AppMotion.SmoothEaseOut)) { dir * it / 2 }) togetherWith
                                        (fadeOut(animationSpec = tween(160, easing = AppMotion.SmoothEaseOut)) +
                                            slideOutVertically(animationSpec = tween(160, easing = AppMotion.SmoothEaseOut)) { -dir * it / 2 })
                                },
                                label = "manhwa_series_sort_button_content"
                            ) { isNewest ->
                                Row(
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(settingsColors.buttonContainer)
                                        .padding(horizontal = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = appIcon(if (isNewest) AppIconRole.SORT_DESC else AppIconRole.SORT_ASC),
                                        contentDescription = null,
                                        tint = settingsColors.textPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (isNewest) "Newest" else "Oldest",
                                        color = settingsColors.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = displayedChapters,
                    key = { _, chap -> chap.chapterUrl.trim().trimEnd('/').lowercase() }
                ) { index, chapter ->
                    val dlState = seriesDownloadsMap[chapter.chapterUrl.trim().trimEnd('/').lowercase()]
                    val isFirst = index == 0
                    val isLast = index == displayedChapters.lastIndex
                    val topCorner = if (isFirst) SettingsTokens.CardRadius else 0.dp
                    val bottomCorner = if (isLast) SettingsTokens.CardRadius else 0.dp
                    val cardShape = RoundedCornerShape(
                        topStart = topCorner,
                        topEnd = topCorner,
                        bottomStart = bottomCorner,
                        bottomEnd = bottomCorner
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = chapterSortAlpha.value
                                translationY = chapterSortSlideY.value * density
                            }
                            .clip(cardShape)
                            .background(settingsColors.cardContainer)
                    ) {
                        val isSavedProgressChapter = savedProgress != null &&
                            chapter.chapterUrl.trimEnd('/').equals(savedProgress.chapterUrl.trimEnd('/'), ignoreCase = true)
                        val resumePageForRow = if (isSavedProgressChapter) savedProgress?.pageIndex ?: 0 else 0
                        ManhwaChapterRow(
                            chapter = chapter,
                            download = dlState,
                            resumePageIndex = if (isSavedProgressChapter) resumePageForRow else null,
                            colors = settingsColors,
                            accent = accent,
                            onRowClick = {
                                viewModel.openManhwaReader(
                                    series = effectiveSeriesItem,
                                    chapter = chapter,
                                    chapters = ascendingChapters,
                                    initialPageIndex = resumePageForRow
                                )
                            },
                            onDownloadActionClick = {
                                when (dlState?.status) {
                                    null -> {
                                        viewModel.downloadManhwaChapter(effectiveSeriesItem, chapter)
                                        Toast.makeText(context, "Queued ${chapter.title}", Toast.LENGTH_SHORT).show()
                                    }
                                    ManhwaChapterDownloadStatus.QUEUED,
                                    ManhwaChapterDownloadStatus.FETCHING_PAGES,
                                    ManhwaChapterDownloadStatus.DOWNLOADING -> {
                                        viewModel.pauseManhwaChapterDownload(dlState.id)
                                    }
                                    ManhwaChapterDownloadStatus.PAUSED,
                                    ManhwaChapterDownloadStatus.FAILED -> {
                                        viewModel.resumeManhwaChapterDownload(dlState.id)
                                    }
                                    ManhwaChapterDownloadStatus.COMPLETED -> {
                                        viewModel.openManhwaReader(
                                            series = effectiveSeriesItem,
                                            chapter = chapter,
                                            chapters = ascendingChapters,
                                            initialPageIndex = resumePageForRow
                                        )
                                    }
                                }
                            }
                        )
                        if (!isLast) {
                            SettingsDivider(colors = settingsColors)
                        }
                    }
                }
            }
        }
    }

    if (showVerifySheet) {
        ManhwaCloudflareVerifySheet(
            targetUrl = effectiveSeriesItem.seriesUrl,
            order = null,
            onVerified = {
                showVerifySheet = false
                reloadTrigger++
            },
            onDismissRequest = { showVerifySheet = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManhwaSeriesHeroSection(
    item: ManhwaMediaItem,
    details: ManhwaSeriesDetails?,
    isLoading: Boolean,
    isBetaTest: Boolean,
    isSynopsisExpanded: Boolean,
    onToggleSynopsis: () -> Unit,
    translateDescriptions: Boolean,
    descriptionTargetLang: String,
    colors: SettingsColors,
    accent: Color
) {
    val context = LocalContext.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    var isHeroImageLoaded by remember(item.posterUrl) { mutableStateOf(false) }
    var isHeroImageError by remember(item.posterUrl) { mutableStateOf(false) }
    val heroAlphaState = animateFloatAsState(
        targetValue = if (isHeroImageLoaded && !isHeroImageError) 1f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "manhwa_series_hero_alpha"
    )
    val heroScaleState = animateFloatAsState(
        targetValue = if (isHeroImageLoaded && !isHeroImageError) 1f else 0.965f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "manhwa_series_hero_scale"
    )
    val showHeroShimmer by remember(heroAlphaState) {
        derivedStateOf { heroAlphaState.value < 0.99f }
    }

    GroupedCard(
        colors = colors,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .width(108.dp)
                        .aspectRatio(MANHWA_POSTER_ASPECT_RATIO)
                        .clip(MANHWA_POSTER_SHAPE)
                        .background(colors.buttonContainer)
                        .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 12f),
                    contentAlignment = Alignment.Center
                ) {
                    if (showHeroShimmer && !isHeroImageError && item.posterUrl.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 1f - heroAlphaState.value }
                                .sharedShimmerBackground(staggerIndex = 0)
                        )
                    }

                    if (!isHeroImageError && item.posterUrl.isNotBlank()) {
                        val req = remember(item.posterUrl, context) {
                            ImageRequest.Builder(context)
                                .data(item.posterUrl)
                                .addHeader("Referer", "${ManhwaReadScraper.BASE_URL}/")
                                .addHeader("User-Agent", ManhwaReadScraper.effectiveUserAgent())
                                .size(480, 720)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            onSuccess = {
                                isHeroImageLoaded = true
                                isHeroImageError = false
                            },
                            onError = {
                                isHeroImageLoaded = true
                                isHeroImageError = true
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = heroAlphaState.value
                                    val s = heroScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .privacyImageBlur(isBetaTest)
                        )
                    } else {
                        Icon(
                            imageVector = appIcon(AppIconRole.BOOK_OPEN),
                            contentDescription = item.title,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.title,
                        color = colors.textPrimary,
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    val alt = details?.alternativeTitles?.trim().orEmpty()
                    if (alt.isNotEmpty()) {
                        Text(
                            text = alt,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val authors = details?.authors.orEmpty().joinToString(", ")
                    if (authors.isNotBlank()) {
                        Text(
                            text = "Author: $authors",
                            color = colors.textSecondary,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (details == null && isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .sharedShimmerBackground(staggerIndex = 1)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val status = details?.status?.trim().orEmpty()
                        if (status.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = status,
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        } else if (details == null && isLoading) {
                            Box(
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(21.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .sharedShimmerBackground(staggerIndex = 2)
                            )
                        }

                        val rating = (details?.rating ?: item.rating).trim()
                        if (rating.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.buttonContainer)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = appIcon(AppIconRole.STAR, isActive = true),
                                        contentDescription = "Rating",
                                        tint = accent,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = rating,
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        } else if (details == null && isLoading) {
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(21.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .sharedShimmerBackground(staggerIndex = 3)
                            )
                        }
                    }
                }
            }

            val genres = details?.genres.orEmpty()
            if (genres.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    genres.take(10).forEach { genre ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.buttonContainer)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = genre,
                                color = colors.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else if (details == null && isLoading) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(64.dp, 78.dp, 58.dp).forEachIndexed { idx, pillW ->
                        Box(
                            modifier = Modifier
                                .width(pillW)
                                .height(24.dp)
                                .clip(CircleShape)
                                .sharedShimmerBackground(staggerIndex = idx + 1)
                        )
                    }
                }
            }

            val synopsis = details?.description?.trim().orEmpty()
            if (synopsis.isNotEmpty()) {
                val translationScope = rememberCoroutineScope()
                var translatedSynopsis by remember(synopsis, descriptionTargetLang) {
                    mutableStateOf<String?>(null)
                }
                var isShowingTranslatedSynopsis by remember(synopsis, descriptionTargetLang) {
                    mutableStateOf(false)
                }
                var isTranslatingSynopsis by remember(synopsis, descriptionTargetLang) {
                    mutableStateOf(false)
                }
                val activeSynopsis = if (isShowingTranslatedSynopsis && !translatedSynopsis.isNullOrBlank()) {
                    translatedSynopsis!!
                } else {
                    synopsis
                }
                val isRtlSynopsis = remember(activeSynopsis, descriptionTargetLang, isShowingTranslatedSynopsis) {
                    val baseLang = descriptionTargetLang.trim().lowercase()
                        .substringBefore('-').substringBefore('_')
                    val rtlLangs = setOf("ar", "he", "iw", "fa", "ur", "ps", "sd", "ug", "yi", "ku", "ckb", "dv")
                    (isShowingTranslatedSynopsis && baseLang in rtlLangs) || activeSynopsis.any { ch ->
                        val dir = Character.getDirectionality(ch)
                        dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC ||
                            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING ||
                            dir == Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE
                    }
                }
                val synopsisLayoutDirection = if (isRtlSynopsis) LayoutDirection.Rtl else LayoutDirection.Ltr

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Description",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        if (translateDescriptions) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = !isTranslatingSynopsis, role = Role.Button) {
                                        if (isShowingTranslatedSynopsis) {
                                            isShowingTranslatedSynopsis = false
                                        } else if (!translatedSynopsis.isNullOrBlank()) {
                                            isShowingTranslatedSynopsis = true
                                        } else {
                                            isTranslatingSynopsis = true
                                            translationScope.launch {
                                                val result = GoogleTranslateService.translateOnline(
                                                    text = synopsis,
                                                    targetLang = descriptionTargetLang
                                                )
                                                isTranslatingSynopsis = false
                                                result.onSuccess { translated ->
                                                    translatedSynopsis = translated
                                                    isShowingTranslatedSynopsis = true
                                                }.onFailure {
                                                    Toast.makeText(
                                                        context,
                                                        "Translation failed",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                    }
                                    .testTag("manhwa_series_translate_description_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isTranslatingSynopsis) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = accent,
                                        strokeWidth = 1.8.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = appIcon(
                                            AppIconRole.TRANSLATE,
                                            isActive = isShowingTranslatedSynopsis
                                        ),
                                        contentDescription = if (isShowingTranslatedSynopsis) {
                                            "Show Original Description"
                                        } else {
                                            "Translate Description"
                                        },
                                        tint = if (isShowingTranslatedSynopsis) accent else colors.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }

                    CompositionLocalProvider(LocalLayoutDirection provides synopsisLayoutDirection) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleSynopsis() }
                                .animateContentSize(
                                    animationSpec = spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                ),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = activeSynopsis,
                                style = TextStyle(
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    textDirection = if (isRtlSynopsis) TextDirection.Rtl else TextDirection.Ltr,
                                    textAlign = TextAlign.Start
                                ),
                                maxLines = if (isSynopsisExpanded) Int.MAX_VALUE else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activeSynopsis.length > 130) {
                                Text(
                                    text = if (isSynopsisExpanded) "Show less" else "Read more",
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else if (isLoading) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .sharedShimmerBackground(staggerIndex = 2)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .sharedShimmerBackground(staggerIndex = 3)
                    )
                }
            }
        }
    }
}

@Composable
private fun ManhwaChapterRow(
    chapter: ManhwaChapterItem,
    download: ManhwaChapterDownload?,
    resumePageIndex: Int? = null,
    colors: SettingsColors,
    accent: Color,
    onRowClick: () -> Unit,
    onDownloadActionClick: () -> Unit
) {
    val isCompletedOffline = download?.status == ManhwaChapterDownloadStatus.COMPLETED &&
        download.localPagePaths.isNotEmpty()

    val subtitleText = remember(chapter.releaseDate, download, resumePageIndex) {
        val base = when (download?.status) {
            ManhwaChapterDownloadStatus.COMPLETED -> {
                val pagesLabel = "${download.localPagePaths.size} pages • Offline"
                if (chapter.releaseDate.isNotBlank()) "${chapter.releaseDate} • $pagesLabel" else pagesLabel
            }
            ManhwaChapterDownloadStatus.DOWNLOADING -> {
                if (download.totalPages > 0) {
                    "Downloading ${download.downloadedPages}/${download.totalPages} pages"
                } else {
                    "Downloading pages..."
                }
            }
            ManhwaChapterDownloadStatus.FETCHING_PAGES -> "Resolving chapter pages..."
            ManhwaChapterDownloadStatus.QUEUED -> "Queued for download"
            ManhwaChapterDownloadStatus.PAUSED -> "Paused (${download.downloadedPages}/${download.totalPages.coerceAtLeast(1)})"
            ManhwaChapterDownloadStatus.FAILED -> download.errorMessage ?: "Download failed • Tap to retry"
            else -> chapter.releaseDate
        }
        val resumeLabel = if (resumePageIndex != null) "Last read P.${resumePageIndex + 1}" else ""
        when {
            resumeLabel.isNotBlank() && base.isNotBlank() -> "$resumeLabel • $base"
            resumeLabel.isNotBlank() -> resumeLabel
            else -> base
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onRowClick)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
            .testTag("manhwa_chapter_row_${chapter.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = chapter.title,
                color = colors.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitleText.isNotBlank()) {
                Text(
                    text = subtitleText,
                    color = when {
                        isCompletedOffline -> accent
                        download?.status == ManhwaChapterDownloadStatus.FAILED -> colors.danger
                        else -> colors.textSecondary
                    },
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        ManhwaChapterStatusActionButton(
            download = download,
            isCompletedOffline = isCompletedOffline,
            colors = colors,
            accent = accent,
            onClick = onDownloadActionClick,
            modifier = Modifier.testTag("manhwa_chapter_dl_btn_${chapter.id}")
        )
    }
}

@Composable
internal fun ManhwaChapterStatusActionButton(
    download: ManhwaChapterDownload?,
    isCompletedOffline: Boolean,
    colors: SettingsColors,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = download?.status
    val progress = download?.progressFraction ?: 0f

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (download != null && status != ManhwaChapterDownloadStatus.COMPLETED) {
            Canvas(modifier = Modifier.size(34.dp)) {
                val strokePx = 2.dp.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(size.minDimension - strokePx, size.minDimension - strokePx)
                drawCircle(
                    color = colors.buttonContainer,
                    radius = (size.minDimension / 2f) - inset,
                    center = Offset(size.width / 2f, size.height / 2f)
                )
                drawArc(
                    color = colors.divider,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                if (progress > 0.01f) {
                    drawArc(
                        color = if (status == ManhwaChapterDownloadStatus.FAILED) colors.danger else accent,
                        startAngle = -90f,
                        sweepAngle = 360f * progress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (isCompletedOffline) accent.copy(alpha = 0.16f) else colors.buttonContainer
                    )
            )
        }

        AnimatedContent(
            targetState = status,
            transitionSpec = {
                AppMotion.defaultScaleFadeIn(0.85f) togetherWith AppMotion.defaultScaleFadeOut(0.85f)
            },
            label = "manhwa_chap_dl_icon"
        ) { targetStatus ->
            when {
                isCompletedOffline || targetStatus == ManhwaChapterDownloadStatus.COMPLETED -> {
                    Icon(
                        imageVector = appIcon(AppIconRole.CHECK_CIRCLE, isActive = true),
                        contentDescription = "Read Offline",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                targetStatus == ManhwaChapterDownloadStatus.DOWNLOADING ||
                    targetStatus == ManhwaChapterDownloadStatus.FETCHING_PAGES ||
                    targetStatus == ManhwaChapterDownloadStatus.QUEUED -> {
                    Icon(
                        imageVector = appIcon(AppIconRole.PAUSE),
                        contentDescription = "Pause Download",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                targetStatus == ManhwaChapterDownloadStatus.PAUSED -> {
                    Icon(
                        imageVector = appIcon(AppIconRole.PLAY, isActive = true),
                        contentDescription = "Resume Download",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(15.dp)
                    )
                }
                targetStatus == ManhwaChapterDownloadStatus.FAILED -> {
                    Icon(
                        imageVector = appIcon(AppIconRole.REFRESH),
                        contentDescription = "Retry Download",
                        tint = colors.danger,
                        modifier = Modifier.size(15.dp)
                    )
                }
                else -> {
                    Icon(
                        imageVector = appIcon(AppIconRole.DOWNLOAD),
                        contentDescription = "Download Chapter",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
