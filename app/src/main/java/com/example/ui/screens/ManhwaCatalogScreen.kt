package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.network.ManhwaMediaItem
import com.example.network.ManhwaReadScraper
import com.example.network.ManhwaSortOrder
import com.example.ui.MainViewModel
import com.example.ui.components.AppMotion
import com.example.ui.components.AppTophead
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.NavIconType
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.ScrollToTopButton
import com.example.ui.components.awaitScreenTransitionSettled
import com.example.ui.components.rememberRestorableLazyGridState
import com.example.ui.components.rememberSharedShimmerPhaseProvider
import com.example.ui.components.scrollToTopAndReset
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalVaultPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManhwaCatalogScreen(
    viewModel: MainViewModel,
    order: ManhwaSortOrder,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    SafeScreenBackHandler(onBack = onBack)

    val catalogStates by viewModel.manhwaCatalogStates.collectAsStateWithLifecycle()
    val state = catalogStates[order] ?: MainViewModel.ManhwaCatalogFeedState(isLoading = true)
    val savedManhwaKeys by viewModel.savedManhwaKeys.collectAsStateWithLifecycle()
    var quickActionItem by remember { mutableStateOf<ManhwaMediaItem?>(null) }
    var showVerifySheet by rememberSaveable { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val transitionSettledState = LocalScreenTransitionSettledState.current
    val latestState by rememberUpdatedState(state)

    LaunchedEffect(order) {
        if (latestState.items.isEmpty() && !latestState.isLoading) {
            awaitScreenTransitionSettled(transitionSettledState)
            viewModel.loadManhwaCatalog(order = order, forceRefresh = false)
        }
    }

    val scrollKey = remember(order) { "manhwa_catalog_grid_${order.name}" }
    val gridState = rememberRestorableLazyGridState(
        scrollKey = scrollKey,
        viewModel = viewModel,
        itemCount = state.items.size,
        isLoading = state.isLoading
    )

    val canAutoLoadMore = state.canLoadMore &&
        !state.isLoading &&
        !state.isLoadingMore &&
        state.loadMoreError == null &&
        state.items.isNotEmpty()

    LaunchedEffect(gridState, order, canAutoLoadMore, state.items.size, state.currentPage) {
        if (!canAutoLoadMore) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = gridState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val visibleItems = layoutInfo.visibleItemsInfo
            val lastVisible = visibleItems.lastOrNull()?.index ?: -1
            if (totalItems <= 0 || visibleItems.isEmpty()) {
                false
            } else {
                lastVisible >= (totalItems - 9).coerceAtLeast(0) ||
                    visibleItems.size >= totalItems
            }
        }.distinctUntilChanged().collect { nearBottom ->
            if (nearBottom) {
                viewModel.loadMoreManhwaCatalog(order)
            }
        }
    }

    val sharedShimmerProvider = rememberSharedShimmerPhaseProvider(
        active = (state.isLoading && state.items.isEmpty()) || state.isLoadingMore
    )
    val phaseProvider: () -> Float = remember(sharedShimmerProvider) {
        { sharedShimmerProvider?.invoke() ?: 0f }
    }

    var hasCompletedInitialCheck by remember(order) {
        mutableStateOf(state.items.isNotEmpty() || state.error != null)
    }
    LaunchedEffect(state.isLoading, state.items.size, state.error) {
        if (state.isLoading || state.items.isNotEmpty() || state.error != null) {
            if (!state.isLoading) hasCompletedInitialCheck = true
        } else {
            delay(280L)
            hasCompletedInitialCheck = true
        }
    }

    val pullRefreshState = rememberPullToRefreshState()
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageSubtitle = remember(state.currentPage, state.totalPages, state.items.size) {
        if (state.items.isEmpty()) {
            null
        } else {
            val pagePart = if (state.totalPages != null && state.totalPages >= state.currentPage) {
                "Page ${state.currentPage} / ${state.totalPages}"
            } else {
                "Page ${state.currentPage}"
            }
            "$pagePart · ${state.items.size} loaded"
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("manhwa_catalog_screen"),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            AppTophead(
                title = order.displayName,
                subtitle = pageSubtitle,
                navIconType = NavIconType.BACK,
                onNavClick = onBack,
                showBorder = false
            )
        }
    ) { paddingValues ->
        PullToRefreshBox(
            state = pullRefreshState,
            isRefreshing = state.isLoading && state.items.isNotEmpty(),
            onRefresh = { viewModel.loadManhwaCatalog(order = order, forceRefresh = true) },
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullRefreshState,
                    isRefreshing = state.isLoading && state.items.isNotEmpty(),
                    containerColor = palette.dialogBg,
                    color = accent,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding())
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val columns = when {
                    maxWidth >= 760.dp -> 5
                    maxWidth >= 520.dp -> 4
                    else -> 3
                }
                val gridContentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 12.dp,
                    bottom = 24.dp + navBottomPadding
                )
                val visualState = when {
                    (state.isLoading || !hasCompletedInitialCheck) && state.items.isEmpty() -> 0
                    state.items.isEmpty() && state.error != null -> 1
                    state.items.isEmpty() -> 2
                    else -> 3
                }

                Crossfade(
                    targetState = visualState,
                    animationSpec = AppMotion.DefaultFloatSpec,
                    label = "manhwa_catalog_visual_state"
                ) { currentVisualState ->
                    when (currentVisualState) {
                        0 -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                userScrollEnabled = false,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("manhwa_catalog_skeleton_grid"),
                                contentPadding = gridContentPadding,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(15, key = { "manhwa_catalog_initial_skel_$it" }) { cardIdx ->
                                    ManhwaPosterCardSkeleton(
                                        modifier = Modifier.fillMaxWidth(),
                                        cardIndex = cardIdx,
                                        phaseProvider = phaseProvider,
                                        staggerIndex = cardIdx
                                    )
                                }
                            }
                        }

                        1 -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                ManhwaErrorActionBanner(
                                    errorMessage = state.error.orEmpty(),
                                    onRetry = { viewModel.loadManhwaCatalog(order = order, forceRefresh = true) },
                                    onVerifySite = { showVerifySheet = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                        .testTag("manhwa_catalog_error_banner")
                                )

                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(columns),
                                    userScrollEnabled = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .testTag("manhwa_catalog_failed_grid"),
                                    contentPadding = gridContentPadding,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(9, key = { "manhwa_catalog_failed_$it" }) { cardIdx ->
                                        ManhwaFailedPlaceholderCard(
                                            catalogTitle = order.displayName,
                                            onClick = { viewModel.loadManhwaCatalog(order = order, forceRefresh = true) },
                                            cardIndex = cardIdx,
                                            errorMessage = state.error,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("manhwa_catalog_failed_card_$cardIdx")
                                        )
                                    }
                                }
                            }
                        }

                        2 -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No titles available in ${order.displayName}",
                                    color = palette.textSecondary,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .manhwaElasticOverscroll(
                                        scrollableState = gridState,
                                        isHorizontal = false,
                                        allowStartStretch = false,
                                        allowEndStretch = true
                                    )
                                    .testTag("manhwa_catalog_grid_${order.name.lowercase()}"),
                                contentPadding = gridContentPadding,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                itemsIndexed(
                                    items = state.items,
                                    key = { _, item -> ManhwaReadScraper.normalizeSeriesKey(item) }
                                ) { idx, item ->
                                    val seriesKey = remember(item) { ManhwaReadScraper.normalizeSeriesKey(item) }
                                    val isSaved = savedManhwaKeys.contains(seriesKey)
                                    ManhwaCleanPosterCard(
                                        item = item,
                                        isSaved = isSaved,
                                        cardIndex = idx,
                                        seriesKey = seriesKey,
                                        onClick = { viewModel.openManhwaSeries(item) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            quickActionItem = item
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateItem(
                                                fadeInSpec = AppMotion.DefaultFloatSpec,
                                                fadeOutSpec = AppMotion.DefaultFloatSpec,
                                                placementSpec = AppMotion.DefaultIntOffsetSpec
                                            )
                                    )
                                }

                                if (state.isLoadingMore) {
                                    item(
                                        key = "manhwa_catalog_loading_more_banner",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp)
                                                .testTag("manhwa_catalog_loading_more_indicator"),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            CircularProgressIndicator(
                                                color = accent,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Loading page ${state.currentPage + 1}...",
                                                color = palette.textSecondary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                    val paginationSkeletonCount = columns * 2
                                    items(
                                        count = paginationSkeletonCount,
                                        key = { "manhwa_catalog_more_skel_$it" }
                                    ) { idx ->
                                        ManhwaPosterCardSkeleton(
                                            modifier = Modifier.fillMaxWidth(),
                                            cardIndex = idx,
                                            phaseProvider = phaseProvider,
                                            staggerIndex = idx
                                        )
                                    }
                                } else if (state.loadMoreError != null) {
                                    item(
                                        key = "manhwa_catalog_load_more_error",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        ManhwaPaginationRetryFooter(
                                            nextPage = state.currentPage + 1,
                                            errorMessage = state.loadMoreError.orEmpty(),
                                            onRetry = { viewModel.retryLoadMoreManhwaCatalog(order) },
                                            onVerifySite = { showVerifySheet = true },
                                            retryButtonTestTag = "manhwa_catalog_load_more_retry_button",
                                            verifyButtonTestTag = "manhwa_catalog_load_more_verify_button"
                                        )
                                    }
                                } else if (!state.canLoadMore && state.items.isNotEmpty()) {
                                    item(
                                        key = "manhwa_catalog_end_footer",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        Text(
                                            text = "All ${state.items.size} titles loaded",
                                            color = palette.textSecondary.copy(alpha = 0.72f),
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp)
                                                .testTag("manhwa_catalog_end_of_catalog_footer")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val showScrollToTop by remember(gridState) {
                    derivedStateOf {
                        gridState.firstVisibleItemIndex > 3 ||
                            (gridState.firstVisibleItemIndex > 0 && gridState.firstVisibleItemScrollOffset > 80)
                    }
                }
                ScrollToTopButton(
                    visible = visualState == 3 && showScrollToTop,
                    onClick = {
                        coroutineScope.launch {
                            gridState.scrollToTopAndReset(scrollKey, viewModel)
                        }
                    },
                    bottomPadding = 20.dp + navBottomPadding,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .testTag("manhwa_catalog_scroll_to_top_button")
                )
            }
        }
    }

    quickActionItem?.let { targetItem ->
        val isSaved = remember(targetItem, savedManhwaKeys) {
            viewModel.isManhwaSaved(targetItem)
        }
        ManhwaItemQuickActionsBottomSheet(
            item = targetItem,
            isSaved = isSaved,
            onOpenSeries = {
                quickActionItem = null
                viewModel.openManhwaSeries(targetItem)
            },
            onToggleSave = {
                val nowSaved = viewModel.toggleSaveManhwa(targetItem)
                quickActionItem = null
                Toast.makeText(
                    context,
                    if (nowSaved) "Saved to Manhwa" else "Removed from Saved",
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismissRequest = { quickActionItem = null }
        )
    }

    if (showVerifySheet) {
        val targetUrl = remember(order) {
            ManhwaReadScraper.buildPrimaryFeedUrl(page = 1, order = order)
        }
        ManhwaCloudflareVerifySheet(
            targetUrl = targetUrl,
            order = order,
            onVerified = {
                showVerifySheet = false
                viewModel.loadManhwaCatalog(order = order, forceRefresh = true)
            },
            onDismissRequest = { showVerifySheet = false }
        )
    }
}
