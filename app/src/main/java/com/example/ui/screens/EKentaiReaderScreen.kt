package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.AppMemoryGuard
import com.example.downloads.EKentaiDownloadStatus
import com.example.network.EKentaiGalleryDetails
import com.example.network.EKentaiGalleryItem
import com.example.network.EKentaiPageThumb
import com.example.network.EKentaiResolvedImage
import com.example.network.EKentaiScraper
import com.example.ui.MainViewModel
import com.example.ui.components.AppMotion
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.ReaderPageMetricsCache
import com.example.ui.components.ReaderPrefetchHelper
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.ZoomableImage
import com.example.ui.components.awaitScreenTransitionSettled
import com.example.ui.components.rememberSettingsColors
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.roundToInt

private sealed interface EKentaiReaderPageSource {
    data class LocalFile(val pageNumber: Int, val file: File) : EKentaiReaderPageSource
    data class RemotePageRef(val thumb: EKentaiPageThumb) : EKentaiReaderPageSource
}

private enum class EKentaiReaderLayoutMode(val label: String) {
    VERTICAL("Vertical"),
    PAGED_LTR("Paged LTR"),
    PAGED_RTL("Paged RTL")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EKentaiReaderScreen(
    viewModel: MainViewModel,
    gallery: EKentaiGalleryItem,
    initialPageIndex: Int,
    initialDetails: EKentaiGalleryDetails?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalAccentColor.current
    val settingsColors = rememberSettingsColors()
    val context = LocalContext.current
    val isBetaTest = LocalBetaTestPrivacy.current
    val coroutineScope = rememberCoroutineScope()

    val galleryKey = remember(gallery) { EKentaiScraper.normalizeGalleryKey(gallery) }
    val savedKeys by viewModel.savedEKentaiKeys.collectAsStateWithLifecycle()
    val favoritesMap by viewModel.ekentaiFavoritesMap.collectAsStateWithLifecycle()
    val favoriteCategories by viewModel.ekentaiFavoriteCategories.collectAsStateWithLifecycle()
    val accountSession by viewModel.ekentaiAccountSession.collectAsStateWithLifecycle()
    val accountUiState by viewModel.ekentaiAccountUiState.collectAsStateWithLifecycle()
    val supabaseSyncState by viewModel.supabaseSyncState.collectAsStateWithLifecycle()

    val favEntry = favoritesMap[galleryKey]
    val resolvedFavCat = favEntry?.favCat ?: initialDetails?.favoriteCategoryIndex ?: gallery.favCat
    val isSaved = remember(galleryKey, savedKeys, favEntry, initialDetails?.isFavorited) {
        savedKeys.contains(galleryKey) || favEntry != null || initialDetails?.isFavorited == true || gallery.favCat != null
    }
    val activeDownloadState by remember(viewModel, galleryKey) {
        viewModel.ekentaiDownloads
            .map { list -> list.firstOrNull { it.id == galleryKey } }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = viewModel.ekentaiDownloads.value.firstOrNull { it.id == galleryKey }
    )
    val activeDownload = activeDownloadState
    val isGalleryDownloadCompleted = activeDownload?.status == EKentaiDownloadStatus.COMPLETED

    var pageSources by remember(galleryKey) { mutableStateOf<List<EKentaiReaderPageSource>>(emptyList()) }
    var isOfflineMode by remember(galleryKey) { mutableStateOf(false) }
    var isLoadingList by remember(galleryKey) { mutableStateOf(true) }
    var listErrorMessage by remember(galleryKey) { mutableStateOf<String?>(null) }
    var reloadNonce by rememberSaveable(galleryKey) { mutableIntStateOf(0) }
    var showVerifySheet by rememberSaveable(galleryKey) { mutableStateOf(false) }
    var showWebLoginSheet by rememberSaveable(galleryKey) { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable(galleryKey) { mutableStateOf(false) }
    var showFavoritePickerSheet by rememberSaveable(galleryKey) { mutableStateOf(false) }
    var hasAppliedInitialScroll by remember(galleryKey) { mutableStateOf(false) }
    var hasInitializedPageIndex by remember(galleryKey) { mutableStateOf(false) }

    SafeScreenBackHandler {
        when {
            showWebLoginSheet -> showWebLoginSheet = false
            showVerifySheet -> showVerifySheet = false
            showAccountSheet -> showAccountSheet = false
            showFavoritePickerSheet -> showFavoritePickerSheet = false
            else -> onBack()
        }
    }

    var showChrome by remember(galleryKey) { mutableStateOf(true) }
    var layoutMode by rememberSaveable(galleryKey) { mutableStateOf(EKentaiReaderLayoutMode.VERTICAL) }
    var pendingScrollSyncMode by remember(galleryKey) { mutableStateOf<EKentaiReaderLayoutMode?>(null) }
    var isVerticalZoomed by remember(galleryKey) { mutableStateOf(false) }
    var verticalHorizontalOffsetPx by remember(galleryKey) { mutableFloatStateOf(0f) }
    var verticalContainerSize by remember(galleryKey) { mutableStateOf(IntSize.Zero) }
    val zoomedPages = remember(galleryKey, layoutMode) { mutableStateMapOf<Int, Boolean>() }

    val resolvedImages = remember(galleryKey, reloadNonce) {
        mutableStateMapOf<Int, EKentaiResolvedImage>()
    }
    val pageErrors = remember(galleryKey, reloadNonce) {
        mutableStateMapOf<Int, String>()
    }
    val loadingPages = remember(galleryKey, reloadNonce) {
        mutableStateMapOf<Int, Boolean>()
    }
    val nlRetriedPages = remember(galleryKey, reloadNonce) {
        mutableStateMapOf<Int, Boolean>()
    }
    val resolveSemaphore = remember(galleryKey) { Semaphore(3) }
    val activeResolveJobs = remember(galleryKey, reloadNonce) { mutableMapOf<Int, Job>() }

    val verticalZoomScale by animateFloatAsState(
        targetValue = if (isVerticalZoomed) 1.75f else 1f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "ekentai_reader_zoom"
    )
    LaunchedEffect(isVerticalZoomed) {
        if (!isVerticalZoomed) {
            verticalHorizontalOffsetPx = 0f
        }
    }

    val transitionSettledState = LocalScreenTransitionSettledState.current
    val listState = rememberLazyListState()

    var currentPageIndex by rememberSaveable(galleryKey) {
        mutableIntStateOf(initialPageIndex.coerceAtLeast(0))
    }

    fun requestResolvePage(index: Int, nlToken: String? = null, forceRefresh: Boolean = false) {
        val src = pageSources.getOrNull(index) as? EKentaiReaderPageSource.RemotePageRef ?: return
        if (!forceRefresh && resolvedImages.containsKey(index)) return
        if (!forceRefresh && loadingPages[index] == true) return
        if (forceRefresh) {
            activeResolveJobs.remove(index)?.cancel()
            EKentaiScraper.evictResolvedPageImage(src.thumb.pageUrl)
            runCatching {
                context.imageLoader.memoryCache?.remove(MemoryCache.Key("ekentai_remote_${src.thumb.pageUrl}"))
            }
        } else if (activeResolveJobs[index]?.isActive == true) {
            return
        }

        val generationNonce = reloadNonce
        loadingPages[index] = true
        pageErrors.remove(index)
        activeResolveJobs[index] = coroutineScope.launch {
            try {
                val resolved = resolveSemaphore.withPermit {
                    EKentaiScraper.resolvePageImage(
                        pageUrl = src.thumb.pageUrl,
                        nlParam = nlToken,
                        forceRefresh = forceRefresh,
                        context = context
                    )
                }
                if (reloadNonce != generationNonce) return@launch
                if (resolved.imageUrl.isNotBlank()) {
                    resolvedImages[index] = resolved
                    pageErrors.remove(index)
                } else {
                    pageErrors[index] = "Could not extract image URL for page ${index + 1}"
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                if (reloadNonce == generationNonce) {
                    pageErrors[index] = e.message ?: "Failed to load page ${index + 1}"
                }
            } finally {
                if (reloadNonce == generationNonce) {
                    loadingPages.remove(index)
                    activeResolveJobs.remove(index)
                }
            }
        }
    }

    // Load page sources (Offline local pages first, else full remote page ref list)
    LaunchedEffect(galleryKey, reloadNonce, isGalleryDownloadCompleted) {
        val localFiles = withContext(Dispatchers.IO) {
            com.example.downloads.EKentaiDownloadManager.getCompletedLocalPages(
                gid = gallery.gid,
                token = gallery.token
            )
        }
        if (!localFiles.isNullOrEmpty()) {
            val sources = localFiles.mapIndexed { idx, file ->
                EKentaiReaderPageSource.LocalFile(pageNumber = idx + 1, file = file)
            }
            pageSources = sources
            if (!hasInitializedPageIndex) {
                currentPageIndex = initialPageIndex.coerceIn(0, (sources.size - 1).coerceAtLeast(0))
                hasInitializedPageIndex = true
            } else {
                currentPageIndex = currentPageIndex.coerceIn(0, (sources.size - 1).coerceAtLeast(0))
            }
            isOfflineMode = true
            isLoadingList = false
            listErrorMessage = null
            if (!hasAppliedInitialScroll) {
                pendingScrollSyncMode = layoutMode
            }
            return@LaunchedEffect
        }

        if (pageSources.isNotEmpty() && reloadNonce == 0) {
            if (!hasAppliedInitialScroll) {
                pendingScrollSyncMode = layoutMode
            }
            return@LaunchedEffect
        }

        isLoadingList = true
        isOfflineMode = false
        listErrorMessage = null
        awaitScreenTransitionSettled(transitionSettledState)

        try {
            val refs = EKentaiScraper.getAllGalleryPageRefs(
                item = gallery,
                initialDetails = initialDetails,
                context = context
            )
            if (refs.isEmpty()) {
                listErrorMessage = "No readable pages found in this gallery."
            } else {
                pageSources = refs.map { EKentaiReaderPageSource.RemotePageRef(it) }
                if (!hasInitializedPageIndex) {
                    currentPageIndex = initialPageIndex.coerceIn(0, (refs.size - 1).coerceAtLeast(0))
                    hasInitializedPageIndex = true
                } else {
                    currentPageIndex = currentPageIndex.coerceIn(0, (refs.size - 1).coerceAtLeast(0))
                }
                pendingScrollSyncMode = layoutMode
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            listErrorMessage = e.message ?: "Failed to load gallery pages"
        } finally {
            isLoadingList = false
        }
    }

    val totalCount = pageSources.size
    val displayPageNumber = if (totalCount > 0) (currentPageIndex + 1).coerceIn(1, totalCount) else 0
    val pagerState = rememberPagerState(
        initialPage = currentPageIndex.coerceAtLeast(0),
        pageCount = { totalCount.coerceAtLeast(1) }
    )
    val isCurrentPageZoomed by remember(pagerState, zoomedPages) {
        derivedStateOf { zoomedPages[pagerState.currentPage] == true }
    }

    // Synchronize initial scroll and mode transitions strictly AFTER LazyColumn/Pager attaches items
    LaunchedEffect(galleryKey, pendingScrollSyncMode, totalCount) {
        val syncMode = pendingScrollSyncMode ?: return@LaunchedEffect
        if (totalCount <= 0) return@LaunchedEffect
        val target = currentPageIndex.coerceIn(0, totalCount - 1)
        if (syncMode == EKentaiReaderLayoutMode.VERTICAL) {
            withTimeoutOrNull(2_000L) {
                snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it >= totalCount }
            }
            runCatching { listState.scrollToItem(target) }
        } else {
            if (pagerState.currentPage != target) {
                runCatching { pagerState.scrollToPage(target) }
            }
        }
        hasAppliedInitialScroll = true
        pendingScrollSyncMode = null
    }

    // Track visible page in vertical scroll mode only after initial/mode-switch scroll settles
    val verticalVisibleIndex by remember(listState, pageSources.size) {
        derivedStateOf {
            if (pageSources.isEmpty()) 0
            else listState.firstVisibleItemIndex.coerceIn(0, (pageSources.size - 1).coerceAtLeast(0))
        }
    }
    LaunchedEffect(layoutMode, verticalVisibleIndex, pageSources.size, hasAppliedInitialScroll, pendingScrollSyncMode) {
        if (hasAppliedInitialScroll &&
            pendingScrollSyncMode == null &&
            layoutMode == EKentaiReaderLayoutMode.VERTICAL &&
            pageSources.isNotEmpty()
        ) {
            currentPageIndex = verticalVisibleIndex
        }
    }

    LaunchedEffect(layoutMode, pagerState.currentPage, totalCount, hasAppliedInitialScroll, pendingScrollSyncMode) {
        if (hasAppliedInitialScroll &&
            pendingScrollSyncMode == null &&
            layoutMode != EKentaiReaderLayoutMode.VERTICAL &&
            totalCount > 0
        ) {
            currentPageIndex = pagerState.currentPage.coerceIn(0, totalCount - 1)
        }
    }

    // Persist reading progress whenever currentPageIndex updates after initial restore
    LaunchedEffect(currentPageIndex, pageSources.size, hasAppliedInitialScroll) {
        if (hasAppliedInitialScroll && pageSources.isNotEmpty()) {
            viewModel.updateEKentaiReadingProgress(gallery.gid, gallery.token, currentPageIndex, immediate = false)
        }
    }

    // Flush reading progress immediately & cancel pending resolve jobs on dispose
    val latestPageIndex by rememberUpdatedState(currentPageIndex)
    val latestHasAppliedInitialScroll by rememberUpdatedState(hasAppliedInitialScroll)
    val latestPageCount by rememberUpdatedState(pageSources.size)
    DisposableEffect(galleryKey) {
        onDispose {
            activeResolveJobs.values.forEach { it.cancel() }
            activeResolveJobs.clear()
            if (latestHasAppliedInitialScroll && latestPageCount > 0) {
                viewModel.updateEKentaiReadingProgress(
                    gid = gallery.gid,
                    token = gallery.token,
                    pageIndex = latestPageIndex,
                    immediate = true
                )
            }
        }
    }

    // Fling-safe bounded page URL resolution & stale-job cancellation
    LaunchedEffect(currentPageIndex, pageSources, isOfflineMode, reloadNonce) {
        if (isOfflineMode || pageSources.isEmpty()) return@LaunchedEffect
        delay(60L)
        val maxIdx = pageSources.lastIndex
        val keepWindow = (currentPageIndex - 2)..(currentPageIndex + 5)
        val staleKeys = activeResolveJobs.keys.filter { it !in keepWindow }
        staleKeys.forEach { idx ->
            activeResolveJobs.remove(idx)?.cancel()
            loadingPages.remove(idx)
        }
        val indicesToResolve = listOf(
            currentPageIndex,
            (currentPageIndex + 1).coerceAtMost(maxIdx),
            (currentPageIndex + 2).coerceAtMost(maxIdx),
            (currentPageIndex + 3).coerceAtMost(maxIdx),
            (currentPageIndex + 4).coerceAtMost(maxIdx),
            (currentPageIndex - 1).coerceAtLeast(0)
        ).distinct()
        indicesToResolve.forEach { idx ->
            requestResolvePage(idx)
        }
    }

    // Lookahead Coil image prefetching + dimension capture into ReaderPageMetricsCache without cancelling active prefetches on unrelated page resolutions
    val prefetchedUrls = remember(galleryKey, reloadNonce) { mutableMapOf<Int, String>() }
    LaunchedEffect(currentPageIndex, pageSources, isOfflineMode, reloadNonce) {
        if (pageSources.isEmpty() || AppMemoryGuard.isMemoryConstrained.value) return@LaunchedEffect
        delay(90L)
        val maxIdx = pageSources.lastIndex
        val prefetchWindow = listOf(
            currentPageIndex,
            (currentPageIndex + 1).coerceAtMost(maxIdx),
            (currentPageIndex + 2).coerceAtMost(maxIdx),
            (currentPageIndex + 3).coerceAtMost(maxIdx)
        ).distinct()

        snapshotFlow {
            prefetchWindow.map { idx ->
                val url = when (val src = pageSources.getOrNull(idx)) {
                    is EKentaiReaderPageSource.LocalFile -> src.file.absolutePath
                    is EKentaiReaderPageSource.RemotePageRef -> resolvedImages[idx]?.imageUrl.orEmpty()
                    null -> ""
                }
                idx to url
            }
        }.distinctUntilChanged().collect { entries ->
            if (AppMemoryGuard.isMemoryConstrained.value) return@collect
            withContext(Dispatchers.IO) {
                for ((idx, resolvedPathOrUrl) in entries) {
                    if (AppMemoryGuard.isMemoryConstrained.value) break
                    if (resolvedPathOrUrl.isBlank()) continue
                    if (prefetchedUrls[idx] == resolvedPathOrUrl) continue
                    when (val src = pageSources.getOrNull(idx)) {
                        is EKentaiReaderPageSource.LocalFile -> {
                            val metricKey = "ekentai_local_${src.file.absolutePath}"
                            ReaderPrefetchHelper.prefetchReaderImage(
                                context = context,
                                data = src.file,
                                cacheKey = metricKey,
                                referer = null,
                                userAgent = EKentaiScraper.effectiveUserAgent(),
                                maxWidth = 1600,
                                maxHeight = 3200
                            )
                            prefetchedUrls[idx] = resolvedPathOrUrl
                        }
                        is EKentaiReaderPageSource.RemotePageRef -> {
                            val metricKey = "ekentai_remote_${src.thumb.pageUrl}"
                            ReaderPrefetchHelper.prefetchReaderImage(
                                context = context,
                                data = resolvedPathOrUrl,
                                cacheKey = metricKey,
                                referer = src.thumb.pageUrl,
                                userAgent = EKentaiScraper.effectiveUserAgent(),
                                maxWidth = 1600,
                                maxHeight = 3200
                            )
                            prefetchedUrls[idx] = resolvedPathOrUrl
                        }
                        null -> Unit
                    }
                }
            }
        }
    }

    fun jumpToPage(targetIndex: Int) {
        if (totalCount <= 0) return
        val clamped = targetIndex.coerceIn(0, totalCount - 1)
        currentPageIndex = clamped
        coroutineScope.launch {
            if (layoutMode == EKentaiReaderLayoutMode.VERTICAL) {
                runCatching { listState.scrollToItem(clamped) }
            } else {
                runCatching { pagerState.animateScrollToPage(clamped) }
            }
        }
    }

    var sliderDragPage by remember(galleryKey) { mutableFloatStateOf(0f) }
    var isDraggingSlider by remember(galleryKey) { mutableStateOf(false) }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("ekentai_reader_screen")
    ) {
        when {
            isLoadingList && pageSources.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.8.dp)
                    Text(
                        text = "Preparing pages...",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp
                    )
                }
            }

            listErrorMessage != null && pageSources.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.NO_SIGNAL),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = listErrorMessage ?: "Failed to load gallery pages",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    val needsVerify = EKentaiScraper.isVerificationRequiredError(listErrorMessage)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                hasAppliedInitialScroll = false
                                reloadNonce++
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (needsVerify) settingsColors.buttonContainer else accent,
                                contentColor = if (needsVerify) settingsColors.textPrimary else settingsColors.primaryButtonText
                            ),
                            modifier = Modifier.testTag("ekentai_reader_retry_button")
                        ) {
                            Text("Retry", fontWeight = FontWeight.Bold)
                        }
                        if (needsVerify) {
                            Button(
                                onClick = { showVerifySheet = true },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("ekentai_reader_verify_button")
                            ) {
                                Text("Verify Site", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            layoutMode == EKentaiReaderLayoutMode.VERTICAL -> {
                val currentContainerWidthPx by rememberUpdatedState(verticalContainerSize.width.toFloat())
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { verticalContainerSize = it }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { showChrome = !showChrome },
                                onDoubleTap = { isVerticalZoomed = !isVerticalZoomed }
                            )
                        }
                        .pointerInput(isVerticalZoomed) {
                            if (isVerticalZoomed) {
                                detectHorizontalDragGestures { change, dragAmount ->
                                    change.consume()
                                    val maxOffsetX = (currentContainerWidthPx * (1.75f - 1f) / 2f).coerceAtLeast(0f)
                                    verticalHorizontalOffsetPx = (verticalHorizontalOffsetPx + dragAmount)
                                        .coerceIn(-maxOffsetX, maxOffsetX)
                                }
                            }
                        }
                        .graphicsLayer {
                            scaleX = verticalZoomScale
                            scaleY = verticalZoomScale
                            translationX = verticalHorizontalOffsetPx
                        }
                        .testTag("ekentai_reader_vertical_list"),
                    contentPadding = PaddingValues(top = 0.dp, bottom = 96.dp + navBottom)
                ) {
                    itemsIndexed(
                        items = pageSources,
                        key = { idx, src ->
                            when (src) {
                                is EKentaiReaderPageSource.LocalFile -> "local_${idx}_${src.file.absolutePath}"
                                is EKentaiReaderPageSource.RemotePageRef -> "remote_${idx}_${src.thumb.pageUrl}"
                            }
                        }
                    ) { idx, src ->
                        EKentaiVerticalPageItem(
                            pageIndex = idx,
                            source = src,
                            resolved = resolvedImages[idx],
                            isResolving = loadingPages[idx] == true,
                            errorMessage = pageErrors[idx],
                            isBetaTest = isBetaTest,
                            accent = accent,
                            onRequestResolve = { nlToken, force ->
                                requestResolvePage(idx, nlToken = nlToken, forceRefresh = force)
                            },
                            onImageLoadFailed = { resolved ->
                                val token = resolved?.nlToken
                                if (!token.isNullOrBlank() && nlRetriedPages[idx] != true) {
                                    nlRetriedPages[idx] = true
                                    requestResolvePage(idx, nlToken = token, forceRefresh = true)
                                    true
                                } else {
                                    false
                                }
                            },
                            onVerifyClick = { showVerifySheet = true }
                        )
                    }
                }
            }

            else -> {
                val layoutDir = if (layoutMode == EKentaiReaderLayoutMode.PAGED_RTL) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                }
                CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = !isCurrentPageZoomed,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("ekentai_reader_pager")
                    ) { pageIdx ->
                        val src = pageSources.getOrNull(pageIdx)
                        val resolved = resolvedImages[pageIdx]
                        val isResolving = loadingPages[pageIdx] == true
                        val err = pageErrors[pageIdx]

                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            EKentaiPagedPageItem(
                                pageIndex = pageIdx,
                                source = src,
                                resolved = resolved,
                                isResolving = isResolving,
                                errorMessage = err,
                                accent = accent,
                                onZoomChanged = { zoomed -> zoomedPages[pageIdx] = zoomed },
                                onTap = { showChrome = !showChrome },
                                onNavigateNext = {
                                    if (pageIdx < totalCount - 1) jumpToPage(pageIdx + 1)
                                },
                                onNavigatePrevious = {
                                    if (pageIdx > 0) jumpToPage(pageIdx - 1)
                                },
                                onRequestResolve = { nlToken, force ->
                                    requestResolvePage(pageIdx, nlToken = nlToken, forceRefresh = force)
                                },
                                onImageLoadFailed = { resolvedImg ->
                                    val token = resolvedImg?.nlToken
                                    if (!token.isNullOrBlank() && nlRetriedPages[pageIdx] != true) {
                                        nlRetriedPages[pageIdx] = true
                                        requestResolvePage(pageIdx, nlToken = token, forceRefresh = true)
                                        true
                                    } else {
                                        false
                                    }
                                },
                                onVerifyClick = { showVerifySheet = true }
                            )
                        }
                    }
                }
            }
        }

        // Translucent Top Overlay Bar
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.80f))
                    .padding(top = statusBarTop + 6.dp, bottom = 10.dp, start = 8.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onBack)
                        .testTag("ekentai_reader_back_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.BACK),
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = gallery.title,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val currentFileInfo = resolvedImages[currentPageIndex]?.fileInfo.orEmpty()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (totalCount > 0) "Page $displayPageNumber / $totalCount" else "Loading...",
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                        if (isOfflineMode) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = 0.25f))
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "Offline",
                                    color = accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (currentFileInfo.isNotBlank()) {
                            Text(
                                text = currentFileInfo,
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 10.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Cycle Reading Layout Mode (Vertical / Paged LTR / Paged RTL)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            val next = when (layoutMode) {
                                EKentaiReaderLayoutMode.VERTICAL -> EKentaiReaderLayoutMode.PAGED_LTR
                                EKentaiReaderLayoutMode.PAGED_LTR -> EKentaiReaderLayoutMode.PAGED_RTL
                                EKentaiReaderLayoutMode.PAGED_RTL -> EKentaiReaderLayoutMode.VERTICAL
                            }
                            isVerticalZoomed = false
                            zoomedPages.clear()
                            if (pageSources.isNotEmpty()) {
                                hasAppliedInitialScroll = false
                                pendingScrollSyncMode = next
                            }
                            layoutMode = next
                            Toast.makeText(context, "Reader mode: ${next.label}", Toast.LENGTH_SHORT).show()
                        }
                        .testTag("ekentai_reader_mode_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = appIcon(
                            if (layoutMode == EKentaiReaderLayoutMode.VERTICAL) {
                                AppIconRole.CAROUSEL
                            } else {
                                AppIconRole.BOOK_OPEN
                            }
                        ),
                        contentDescription = "Reader mode: ${layoutMode.label}",
                        tint = Color.White,
                        modifier = Modifier
                            .size(21.dp)
                            .graphicsLayer {
                                scaleX = if (layoutMode == EKentaiReaderLayoutMode.PAGED_RTL) -1f else 1f
                            }
                    )
                }

                // Favorite toggle
                val readerFavTint = remember(isSaved, resolvedFavCat, accent) {
                    if (!isSaved) Color.White
                    else {
                        val hex = resolvedFavCat?.let {
                            EKentaiScraper.DEFAULT_FAVORITE_CATEGORY_COLORS.getOrNull(it)
                        }
                        if (hex != null) Color(hex) else accent
                    }
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            if (accountSession.isLoggedIn) {
                                showFavoritePickerSheet = true
                            } else {
                                showAccountSheet = true
                                Toast.makeText(context, "Sign in to manage Favorites", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .testTag("ekentai_reader_save_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.HEART, isActive = isSaved),
                        contentDescription = if (isSaved) "Edit Favorite" else "Add to Favorites",
                        tint = readerFavTint,
                        modifier = Modifier.size(21.dp)
                    )
                }

                // Download button
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            when (activeDownload?.status) {
                                null -> {
                                    viewModel.downloadEKentaiGallery(gallery, initialDetails)
                                    Toast.makeText(context, "Downloading ${gallery.title}", Toast.LENGTH_SHORT).show()
                                }
                                EKentaiDownloadStatus.QUEUED,
                                EKentaiDownloadStatus.FETCHING_PAGES,
                                EKentaiDownloadStatus.DOWNLOADING -> {
                                    viewModel.pauseEKentaiDownload(activeDownload.id)
                                }
                                EKentaiDownloadStatus.PAUSED,
                                EKentaiDownloadStatus.FAILED -> {
                                    viewModel.resumeEKentaiDownload(activeDownload.id)
                                }
                                EKentaiDownloadStatus.COMPLETED -> {
                                    Toast.makeText(context, "Gallery saved offline", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        .testTag("ekentai_reader_download_button"),
                    contentAlignment = Alignment.Center
                ) {
                    val isDone = isOfflineMode || activeDownload?.status == EKentaiDownloadStatus.COMPLETED
                    Icon(
                        imageVector = appIcon(
                            if (isDone) AppIconRole.CHECK_CIRCLE else AppIconRole.DOWNLOAD,
                            isActive = isDone
                        ),
                        contentDescription = if (isDone) "Saved Offline" else "Download Gallery",
                        tint = if (isDone) accent else Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        // Translucent Bottom Scrubber & Navigation Bar
        AnimatedVisibility(
            visible = showChrome && totalCount > 0,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.80f))
                    .padding(top = 8.dp, bottom = navBottom + 10.dp, start = 14.dp, end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Previous Page button
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = currentPageIndex > 0,
                                role = Role.Button
                            ) {
                                jumpToPage(currentPageIndex - 1)
                            }
                            .testTag("ekentai_reader_prev_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = appIcon(AppIconRole.BACK),
                            contentDescription = "Previous page",
                            tint = if (currentPageIndex > 0) Color.White else Color.White.copy(alpha = 0.30f),
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    val shownPageNum = if (isDraggingSlider) {
                        sliderDragPage.roundToInt().coerceIn(1, totalCount.coerceAtLeast(1))
                    } else {
                        displayPageNumber
                    }

                    if (totalCount > 1) {
                        Slider(
                            value = shownPageNum.toFloat(),
                            onValueChange = {
                                isDraggingSlider = true
                                sliderDragPage = it
                            },
                            onValueChangeFinished = {
                                val targetIdx = (sliderDragPage.roundToInt() - 1).coerceIn(0, totalCount - 1)
                                isDraggingSlider = false
                                jumpToPage(targetIdx)
                            },
                            valueRange = 1f..totalCount.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ekentai_reader_slider")
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    Text(
                        text = "$shownPageNum / $totalCount",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )

                    // Next Page button
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                enabled = currentPageIndex < totalCount - 1,
                                role = Role.Button
                            ) {
                                jumpToPage(currentPageIndex + 1)
                            }
                            .testTag("ekentai_reader_next_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = appIcon(AppIconRole.CHEVRON_FORWARD),
                            contentDescription = "Next page",
                            tint = if (currentPageIndex < totalCount - 1) Color.White else Color.White.copy(alpha = 0.30f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }

    if (showAccountSheet) {
        com.example.ui.components.EKentaiAccountBottomSheet(
            session = accountSession,
            uiState = accountUiState,
            isSupabaseAuthenticated = supabaseSyncState.isAuthenticated,
            onSignIn = { u, p -> viewModel.signInEKentai(u, p) },
            onSignInWithCookies = { raw -> viewModel.signInEKentaiWithCookies(raw) },
            onSignOut = {
                viewModel.signOutEKentai()
                showAccountSheet = false
            },
            onClearStatus = { viewModel.clearEKentaiAccountStatus() },
            onOpenWebsiteFallback = {
                showAccountSheet = false
                showWebLoginSheet = true
            },
            onRefreshFavorites = {
                showAccountSheet = false
                viewModel.loadEKentaiFavorites(forceRefresh = true)
            },
            onDismissRequest = { showAccountSheet = false },
            colors = settingsColors
        )
    }

    if (showFavoritePickerSheet) {
        val effectiveGallery = remember(gallery, favEntry, resolvedFavCat) {
            gallery.copy(
                favCat = resolvedFavCat,
                favNote = favEntry?.favNote?.ifBlank { gallery.favNote } ?: gallery.favNote
            )
        }
        com.example.ui.components.EKentaiFavoritePickerBottomSheet(
            item = effectiveGallery,
            categories = favoriteCategories,
            isCurrentlyFavorited = isSaved,
            onFetchPopupState = { gid, token -> viewModel.fetchEKentaiFavoritePopupState(gid, token) },
            onSaveFavorite = { favCat, note ->
                viewModel.saveEKentaiFavorite(effectiveGallery, favCat, note).also { res ->
                    if (res.isSuccess) {
                        Toast.makeText(context, "Saved to E-Hentai Favorites", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onRemoveFavorite = {
                viewModel.removeEKentaiFavorite(effectiveGallery).also { res ->
                    if (res.isSuccess) {
                        Toast.makeText(context, "Removed from Favorites", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onOpenWebsiteFallback = {
                showFavoritePickerSheet = false
                showWebLoginSheet = true
            },
            onDismissRequest = { showFavoritePickerSheet = false },
            colors = settingsColors
        )
    }

    if (showWebLoginSheet) {
        EKentaiVerifySheet(
            targetUrl = EKentaiScraper.LOGIN_PAGE_URL,
            isLoginFlow = true,
            onVerified = {
                showWebLoginSheet = false
                viewModel.onEKentaiBrowserFallbackVerified()
                hasAppliedInitialScroll = false
                reloadNonce++
            },
            onDismissRequest = { showWebLoginSheet = false }
        )
    }

    if (showVerifySheet) {
        val currentPageUrl = (pageSources.getOrNull(currentPageIndex) as? EKentaiReaderPageSource.RemotePageRef)
            ?.thumb?.pageUrl
            ?: gallery.galleryUrl.ifBlank { EKentaiScraper.buildGalleryUrl(gallery.gid, gallery.token) }
        EKentaiVerifySheet(
            targetUrl = currentPageUrl,
            onVerified = {
                showVerifySheet = false
                viewModel.onEKentaiBrowserFallbackVerified()
                hasAppliedInitialScroll = false
                reloadNonce++
            },
            onDismissRequest = { showVerifySheet = false }
        )
    }
}

@Composable
private fun EKentaiVerticalPageItem(
    pageIndex: Int,
    source: EKentaiReaderPageSource,
    resolved: EKentaiResolvedImage?,
    isResolving: Boolean,
    errorMessage: String?,
    isBetaTest: Boolean,
    accent: Color,
    onRequestResolve: (nlToken: String?, forceRefresh: Boolean) -> Unit,
    onImageLoadFailed: (EKentaiResolvedImage?) -> Boolean,
    onVerifyClick: () -> Unit
) {
    val context = LocalContext.current
    val metricKey = remember(source) {
        when (source) {
            is EKentaiReaderPageSource.LocalFile -> "ekentai_local_${source.file.absolutePath}"
            is EKentaiReaderPageSource.RemotePageRef -> "ekentai_remote_${source.thumb.pageUrl}"
        }
    }
    var pageAspectRatio by remember(metricKey) {
        mutableFloatStateOf(
            ReaderPageMetricsCache.getAspectRatio(metricKey)
                ?: ReaderPageMetricsCache.DEFAULT_MANGA_ASPECT_RATIO
        )
    }
    var hasImageError by remember(source, resolved?.imageUrl) { mutableStateOf(false) }
    var imageRetryNonce by remember(source, resolved?.imageUrl) { mutableIntStateOf(0) }
    var isImageLoaded by remember(metricKey, resolved?.imageUrl, imageRetryNonce) {
        mutableStateOf(
            imageRetryNonce == 0 && ReaderPrefetchHelper.isInMemoryCache(context, metricKey)
        )
    }

    when (source) {
        is EKentaiReaderPageSource.LocalFile -> {
            if (!hasImageError) {
                val request = remember(source.file, imageRetryNonce, context) {
                    ImageRequest.Builder(context)
                        .data(source.file)
                        .size(1600, 3200)
                        .precision(Precision.INEXACT)
                        .memoryCacheKey(metricKey)
                        .allowRgb565(true)
                        .allowHardware(true)
                        .crossfade(false)
                        .build()
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(pageAspectRatio)
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = request,
                        contentDescription = "Page ${pageIndex + 1}",
                        contentScale = ContentScale.FillWidth,
                        onSuccess = { state ->
                            isImageLoaded = true
                            hasImageError = false
                            val w = state.result.drawable.intrinsicWidth
                            val h = state.result.drawable.intrinsicHeight
                            if (w > 0 && h > 0) {
                                ReaderPageMetricsCache.recordDimensions(metricKey, w, h)
                                pageAspectRatio = ReaderPageMetricsCache.clampAspectRatio(w.toFloat() / h.toFloat())
                            }
                        },
                        onError = {
                            isImageLoaded = true
                            hasImageError = true
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .privacyImageBlur(isBetaTest)
                    )
                    if (!isImageLoaded) {
                        CircularProgressIndicator(
                            color = accent.copy(alpha = 0.75f),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            } else {
                EKentaiPageFallbackTile(
                    pageIndex = pageIndex,
                    message = "Failed to decode local page ${pageIndex + 1}",
                    isResolving = false,
                    needsVerify = false,
                    accent = accent,
                    onRetry = {
                        hasImageError = false
                        isImageLoaded = false
                        imageRetryNonce++
                    },
                    onVerify = onVerifyClick
                )
            }
        }

        is EKentaiReaderPageSource.RemotePageRef -> {
            LaunchedEffect(source.thumb.pageUrl, resolved == null, errorMessage == null, isResolving) {
                if (resolved == null && errorMessage == null && !isResolving) {
                    onRequestResolve(null, false)
                }
            }

            val showErrorFallback = errorMessage != null || hasImageError
            if (!showErrorFallback) {
                val thumbRequest = remember(source.thumb, context) {
                    if (!source.thumb.isSpriteSheet && source.thumb.thumbUrl.isNotBlank()) {
                        ImageRequest.Builder(context)
                            .data(source.thumb.thumbUrl)
                            .addHeader("Referer", source.thumb.pageUrl)
                            .size(360, 520)
                            .precision(Precision.INEXACT)
                            .memoryCacheKey("ekentai_thumb_${source.thumb.thumbUrl}")
                            .diskCacheKey(source.thumb.thumbUrl)
                            .allowHardware(true)
                            .crossfade(false)
                            .build()
                    } else {
                        null
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(pageAspectRatio)
                        .background(Color(0xFF101012)),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumbRequest != null && !isImageLoaded) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = null,
                            contentScale = ContentScale.FillWidth,
                            onSuccess = { state ->
                                if (ReaderPageMetricsCache.getAspectRatio(metricKey) == null) {
                                    val w = state.result.drawable.intrinsicWidth
                                    val h = state.result.drawable.intrinsicHeight
                                    if (w > 0 && h > 0) {
                                        pageAspectRatio = ReaderPageMetricsCache.clampAspectRatio(w.toFloat() / h.toFloat())
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .privacyImageBlur(isBetaTest)
                        )
                    }

                    if (resolved != null && resolved.imageUrl.isNotBlank()) {
                        val request = remember(resolved.imageUrl, source.thumb.pageUrl, imageRetryNonce, context) {
                            ImageRequest.Builder(context)
                                .data(resolved.imageUrl)
                                .addHeader("Referer", source.thumb.pageUrl)
                                .size(1600, 3200)
                                .precision(Precision.INEXACT)
                                .memoryCacheKey(metricKey)
                                .diskCacheKey(resolved.imageUrl)
                                .memoryCachePolicy(if (imageRetryNonce > 0) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED)
                                .diskCachePolicy(if (imageRetryNonce > 0) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED)
                                .allowRgb565(true)
                                .allowHardware(true)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = request,
                            contentDescription = "Page ${pageIndex + 1}",
                            contentScale = ContentScale.FillWidth,
                            onSuccess = { state ->
                                isImageLoaded = true
                                hasImageError = false
                                val w = state.result.drawable.intrinsicWidth
                                val h = state.result.drawable.intrinsicHeight
                                if (w > 0 && h > 0) {
                                    ReaderPageMetricsCache.recordDimensions(metricKey, w, h)
                                    pageAspectRatio = ReaderPageMetricsCache.clampAspectRatio(w.toFloat() / h.toFloat())
                                }
                            },
                            onError = {
                                val autoRetried = onImageLoadFailed(resolved)
                                if (!autoRetried) {
                                    isImageLoaded = true
                                    hasImageError = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .privacyImageBlur(isBetaTest)
                        )
                    }

                    if (!isImageLoaded) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = "Loading page ${pageIndex + 1}...",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                val msg = when {
                    errorMessage != null -> errorMessage
                    else -> "Failed to load image for page ${pageIndex + 1}"
                }
                EKentaiPageFallbackTile(
                    pageIndex = pageIndex,
                    message = msg,
                    isResolving = false,
                    needsVerify = EKentaiScraper.isVerificationRequiredError(msg),
                    accent = accent,
                    onRetry = {
                        hasImageError = false
                        isImageLoaded = false
                        imageRetryNonce++
                        EKentaiScraper.evictResolvedPageImage(source.thumb.pageUrl)
                        onRequestResolve(resolved?.nlToken, true)
                    },
                    onVerify = onVerifyClick
                )
            }
        }
    }
}

@Composable
private fun EKentaiPagedPageItem(
    pageIndex: Int,
    source: EKentaiReaderPageSource?,
    resolved: EKentaiResolvedImage?,
    isResolving: Boolean,
    errorMessage: String?,
    accent: Color,
    onZoomChanged: (Boolean) -> Unit,
    onTap: () -> Unit,
    onNavigateNext: () -> Unit,
    onNavigatePrevious: () -> Unit,
    onRequestResolve: (nlToken: String?, forceRefresh: Boolean) -> Unit,
    onImageLoadFailed: (EKentaiResolvedImage?) -> Boolean,
    onVerifyClick: () -> Unit
) {
    val context = LocalContext.current
    var hasImageError by remember(source, resolved?.imageUrl) { mutableStateOf(false) }
    var imageRetryNonce by remember(source, resolved?.imageUrl) { mutableIntStateOf(0) }

    when (source) {
        null -> {
            Box(modifier = Modifier.fillMaxSize())
        }
        is EKentaiReaderPageSource.LocalFile -> {
            if (!hasImageError) {
                val metricKey = "ekentai_local_${source.file.absolutePath}"
                val localRequest = remember(source.file, imageRetryNonce, context) {
                    ImageRequest.Builder(context)
                        .data(source.file)
                        .size(1600, 3200)
                        .precision(Precision.INEXACT)
                        .memoryCacheKey(metricKey)
                        .allowRgb565(true)
                        .crossfade(false)
                        .allowHardware(true)
                        .build()
                }
                ZoomableImage(
                    model = localRequest,
                    contentDescription = "Page ${pageIndex + 1}",
                    resetKey = "${source.file.absolutePath}_$pageIndex",
                    onZoomChanged = onZoomChanged,
                    onTap = onTap,
                    onNavigateNext = onNavigateNext,
                    onNavigatePrevious = onNavigatePrevious,
                    onImageError = { hasImageError = true },
                    onImageLoadedDimensions = { w, h ->
                        ReaderPageMetricsCache.recordDimensions(metricKey, w, h)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onTap),
                    contentAlignment = Alignment.Center
                ) {
                    EKentaiPageFallbackTile(
                        pageIndex = pageIndex,
                        message = "Failed to decode local page ${pageIndex + 1}",
                        isResolving = false,
                        needsVerify = false,
                        accent = accent,
                        onRetry = {
                            hasImageError = false
                            imageRetryNonce++
                        },
                        onVerify = onVerifyClick
                    )
                }
            }
        }
        is EKentaiReaderPageSource.RemotePageRef -> {
            LaunchedEffect(source.thumb.pageUrl, resolved == null, errorMessage == null, isResolving) {
                if (resolved == null && errorMessage == null && !isResolving) {
                    onRequestResolve(null, false)
                }
            }

            if (resolved != null && resolved.imageUrl.isNotBlank() && !hasImageError) {
                val metricKey = "ekentai_remote_${source.thumb.pageUrl}"
                val pagedRequest = remember(resolved.imageUrl, source.thumb.pageUrl, imageRetryNonce, context) {
                    ImageRequest.Builder(context)
                        .data(resolved.imageUrl)
                        .addHeader("Referer", source.thumb.pageUrl)
                        .size(1600, 3200)
                        .precision(Precision.INEXACT)
                        .memoryCacheKey(metricKey)
                        .diskCacheKey(resolved.imageUrl)
                        .memoryCachePolicy(if (imageRetryNonce > 0) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED)
                        .diskCachePolicy(if (imageRetryNonce > 0) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED)
                        .allowRgb565(true)
                        .crossfade(false)
                        .allowHardware(true)
                        .build()
                }
                ZoomableImage(
                    model = pagedRequest,
                    thumbnailModel = if (!source.thumb.isSpriteSheet) source.thumb.thumbUrl else null,
                    thumbnailReferer = source.thumb.pageUrl,
                    thumbnailCacheKeyPrefix = "ekentai_thumb_",
                    contentDescription = "Page ${pageIndex + 1}",
                    resetKey = "${source.thumb.pageUrl}_${pageIndex}_${resolved.imageUrl}",
                    onZoomChanged = onZoomChanged,
                    onTap = onTap,
                    onNavigateNext = onNavigateNext,
                    onNavigatePrevious = onNavigatePrevious,
                    onImageError = {
                        val autoRetried = onImageLoadFailed(resolved)
                        if (!autoRetried) {
                            hasImageError = true
                        }
                    },
                    onImageLoadedDimensions = { w, h ->
                        ReaderPageMetricsCache.recordDimensions(metricKey, w, h)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val msg = when {
                    errorMessage != null -> errorMessage
                    hasImageError -> "Failed to load image for page ${pageIndex + 1}"
                    else -> null
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onTap),
                    contentAlignment = Alignment.Center
                ) {
                    EKentaiPageFallbackTile(
                        pageIndex = pageIndex,
                        message = msg,
                        isResolving = isResolving || msg == null,
                        needsVerify = EKentaiScraper.isVerificationRequiredError(msg),
                        accent = accent,
                        onRetry = {
                            hasImageError = false
                            imageRetryNonce++
                            EKentaiScraper.evictResolvedPageImage(source.thumb.pageUrl)
                            onRequestResolve(resolved?.nlToken, true)
                        },
                        onVerify = onVerifyClick
                    )
                }
            }
        }
    }
}

@Composable
private fun EKentaiPageFallbackTile(
    pageIndex: Int,
    message: String?,
    isResolving: Boolean,
    needsVerify: Boolean,
    accent: Color,
    onRetry: () -> Unit,
    onVerify: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 280.dp)
            .background(Color(0xFF101012))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (isResolving && message == null) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(30.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Loading page ${pageIndex + 1}...",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.5.sp
            )
        } else {
            Text(
                text = message ?: "Page ${pageIndex + 1} unavailable",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRetry,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = Color.White
                    )
                ) {
                    Text("Retry", fontWeight = FontWeight.Bold)
                }
                if (needsVerify) {
                    Button(
                        onClick = onVerify,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.16f),
                            contentColor = Color.White
                        )
                    ) {
                        Text("Verify", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
