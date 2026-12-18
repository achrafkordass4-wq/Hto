package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.network.KanimeSortOrder
import com.example.network.KstreamMediaItem
import com.example.network.kstreamScraper
import com.example.ui.MainViewModel
import com.example.ui.components.AppMotion
import com.example.ui.components.AppTophead
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.NavIconType
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.ScrollToTopButton
import com.example.ui.components.awaitScreenTransitionSettled
import com.example.ui.components.rememberRestorableLazyGridState
import com.example.ui.components.scrollToTopAndReset
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanimeCatalogScreen(
    viewModel: MainViewModel,
    order: KanimeSortOrder,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    SafeScreenBackHandler(onBack = onBack)

    val catalogStates by viewModel.kanimeCatalogStates.collectAsStateWithLifecycle()
    val state = catalogStates[order] ?: MainViewModel.KanimeCatalogFeedState(isLoading = true)
    val savedKanimeKeys by viewModel.savedKanimeKeys.collectAsStateWithLifecycle()
    var quickActionItem by remember { mutableStateOf<KstreamMediaItem?>(null) }

    val transitionSettledState = LocalScreenTransitionSettledState.current
    val latestState by rememberUpdatedState(state)

    LaunchedEffect(order) {
        if (latestState.items.isEmpty() && !latestState.isLoading) {
            awaitScreenTransitionSettled(transitionSettledState)
            viewModel.loadKanimeCatalog(order = order, forceRefresh = false)
        }
    }

    val scrollKey = remember(order) { "kanime_catalog_grid_${order.name}" }
    val gridState = rememberRestorableLazyGridState(
        scrollKey = scrollKey,
        viewModel = viewModel,
        itemCount = state.items.size,
        isLoading = state.isLoading
    )

    val shouldTriggerLoadMore by remember(
        gridState,
        state.items.size,
        state.canLoadMore,
        state.isLoading,
        state.isLoadingMore,
        state.loadMoreError
    ) {
        derivedStateOf {
            if (!state.canLoadMore || state.isLoading || state.isLoadingMore || state.loadMoreError != null || state.items.isEmpty()) {
                false
            } else {
                val total = gridState.layoutInfo.totalItemsCount
                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                total > 0 && lastVisible >= (total - 6).coerceAtLeast(0)
            }
        }
    }

    LaunchedEffect(shouldTriggerLoadMore) {
        if (shouldTriggerLoadMore) {
            viewModel.loadMoreKanimeCatalog(order)
        }
    }

    val showScrollToTop by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex > 4 }
    }

    val wavePhaseState = rememberHomeSkeletonWavePhase(
        active = (state.isLoading && state.items.isEmpty()) || state.isLoadingMore
    )
    val phaseProvider: () -> Float = remember(wavePhaseState) { { wavePhaseState.value } }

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
    val subtitle = if (state.items.isNotEmpty()) {
        if (state.totalPages != null) {
            stringResource(R.string.kanime_page_summary_total, state.currentPage, state.totalPages, state.items.size)
        } else {
            stringResource(R.string.kanime_page_summary, state.currentPage, state.items.size)
        }
    } else null
    val savedToast = stringResource(R.string.kanime_ep_saved_toast)
    val removedToast = stringResource(R.string.kanime_ep_removed_toast)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            AppTophead(
                title = order.displayName,
                subtitle = subtitle,
                navIconType = NavIconType.BACK,
                onNavClick = onBack,
                showBorder = false
            )
        }
    ) { paddingValues ->
        PullToRefreshBox(
            state = pullRefreshState,
            isRefreshing = state.isLoading && state.items.isNotEmpty(),
            onRefresh = { viewModel.loadKanimeCatalog(order = order, forceRefresh = true) },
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
                val columns = kanimeGridColumns(maxWidth)
                val gridContentPadding = PaddingValues(
                    start = KANIME_GRID_HORIZONTAL_PADDING,
                    end = KANIME_GRID_HORIZONTAL_PADDING,
                    top = 12.dp,
                    bottom = 28.dp + navBottomPadding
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
                    label = "kanime_catalog_visual_state"
                ) { currentVisualState ->
                    when (currentVisualState) {
                        0 -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                userScrollEnabled = false,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                                    .testTag("kanime_catalog_skeleton_grid"),
                                contentPadding = gridContentPadding,
                                horizontalArrangement = Arrangement.spacedBy(KANIME_GRID_HORIZONTAL_SPACING),
                                verticalArrangement = Arrangement.spacedBy(KANIME_GRID_VERTICAL_SPACING)
                            ) {
                                items(columns * 5, key = { "kanime_catalog_initial_skel_$it" }) { cardIdx ->
                                    KanimePosterCardSkeleton(
                                        modifier = Modifier.fillMaxWidth(),
                                        cardIndex = cardIdx,
                                        phaseProvider = phaseProvider,
                                        staggerIndex = cardIdx,
                                        showTopStartBadge = order == KanimeSortOrder.VIEW_COUNT,
                                        showBottomStartBadge = true
                                    )
                                }
                            }
                        }

                        1 -> {
                            val errorGridState = rememberLazyGridState()
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = errorGridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                                    .manhwaElasticOverscroll(
                                        scrollableState = errorGridState,
                                        isHorizontal = false,
                                        allowStartStretch = false,
                                        allowEndStretch = true
                                    )
                                    .testTag("kanime_catalog_failed_grid"),
                                contentPadding = gridContentPadding,
                                horizontalArrangement = Arrangement.spacedBy(KANIME_GRID_HORIZONTAL_SPACING),
                                verticalArrangement = Arrangement.spacedBy(KANIME_GRID_VERTICAL_SPACING)
                            ) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "catalog_error_banner") {
                                    KanimeErrorActionBanner(
                                        errorMessage = state.error.orEmpty(),
                                        onRetry = { viewModel.loadKanimeCatalog(order = order, forceRefresh = true) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                items(columns * 2, key = { "kanime_catalog_failed_$it" }) { cardIdx ->
                                    KanimeFailedPlaceholderCard(
                                        catalogTitle = order.displayName,
                                        onClick = { viewModel.loadKanimeCatalog(order = order, forceRefresh = true) },
                                        cardIndex = cardIdx,
                                        errorMessage = state.error,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("kanime_catalog_failed_card_$cardIdx")
                                    )
                                }
                            }
                        }

                        2 -> {
                            DirectoryEmptyStateCard(
                                icon = appIcon(AppIconRole.MOVIE),
                                title = stringResource(R.string.kanime_empty_catalog_title),
                                subtitle = stringResource(R.string.kanime_catalog_empty, order.displayName),
                                actionLabel = stringResource(R.string.kanime_ep_retry),
                                onActionClick = { viewModel.loadKanimeCatalog(order = order, forceRefresh = true) }
                            )
                        }

                        else -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                                    .manhwaElasticOverscroll(
                                        scrollableState = gridState,
                                        isHorizontal = false,
                                        allowStartStretch = false,
                                        allowEndStretch = true
                                    )
                                    .testTag("kanime_catalog_grid_${order.name.lowercase()}"),
                                contentPadding = gridContentPadding,
                                horizontalArrangement = Arrangement.spacedBy(KANIME_GRID_HORIZONTAL_SPACING),
                                verticalArrangement = Arrangement.spacedBy(KANIME_GRID_VERTICAL_SPACING)
                            ) {
                                itemsIndexed(state.items, key = { _, item -> item.id }) { idx, item ->
                                    val isSaved = remember(item, savedKanimeKeys) {
                                        savedKanimeKeys.contains(kstreamScraper.normalizeSeriesKey(item))
                                    }
                                    KanimeCleanPosterCard(
                                        item = item,
                                        isSaved = isSaved,
                                        cardIndex = idx,
                                        rankBadge = if (order == KanimeSortOrder.VIEW_COUNT && idx < 20) idx + 1 else null,
                                        onClick = { viewModel.openKanimeItem(item) },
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
                                    val remainder = state.items.size % columns
                                    val paginationSkeletonCount = if (remainder == 0) columns else (columns - remainder) + columns
                                    items(
                                        count = paginationSkeletonCount,
                                        key = { "kanime_catalog_more_skel_$it" }
                                    ) { idx ->
                                        KanimePosterCardSkeleton(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .animateItem(
                                                    fadeInSpec = AppMotion.DefaultFloatSpec,
                                                    fadeOutSpec = AppMotion.DefaultFloatSpec,
                                                    placementSpec = AppMotion.DefaultIntOffsetSpec
                                                ),
                                            cardIndex = idx,
                                            phaseProvider = phaseProvider,
                                            staggerIndex = idx,
                                            showBottomStartBadge = true
                                        )
                                    }
                                }

                                if (state.isLoadingMore || state.loadMoreError != null || !state.canLoadMore) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_catalog_footer") {
                                        KanimePaginationFooter(
                                            isLoadingMore = state.isLoadingMore,
                                            loadMoreError = state.loadMoreError,
                                            canLoadMore = state.canLoadMore,
                                            onRetry = { viewModel.loadMoreKanimeCatalog(order) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                ScrollToTopButton(
                    visible = showScrollToTop && visualState == 3,
                    onClick = { scope.launch { gridState.scrollToTopAndReset(scrollKey, viewModel) } },
                    bottomPadding = 20.dp + navBottomPadding,
                    modifier = Modifier.align(Alignment.BottomEnd)
                )
            }
        }
    }

    quickActionItem?.let { targetItem ->
        val isSaved = remember(targetItem, savedKanimeKeys) { viewModel.isKanimeSaved(targetItem) }
        KanimeItemQuickActionsBottomSheet(
            item = targetItem,
            isSaved = isSaved,
            onOpenEpisodes = {
                quickActionItem = null
                viewModel.openKanimeItem(targetItem)
            },
            onToggleSave = {
                val nowSaved = viewModel.toggleSaveKanime(targetItem)
                quickActionItem = null
                Toast.makeText(context, if (nowSaved) savedToast else removedToast, Toast.LENGTH_SHORT).show()
            },
            onDismissRequest = { quickActionItem = null }
        )
    }
}
