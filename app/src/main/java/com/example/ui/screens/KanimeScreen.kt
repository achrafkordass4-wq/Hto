package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import com.example.network.KanimeHistoryItem
import com.example.network.KanimeSortOrder
import com.example.network.KstreamMediaItem
import com.example.network.kstreamScraper
import com.example.ui.MainViewModel
import com.example.ui.ScreenState
import com.example.ui.components.AppMotion
import com.example.ui.components.AppTophead
import com.example.ui.components.HeaderActionIconButton
import com.example.ui.components.LocalCardEdgeEffectEnabled
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.NavIconType
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.ScrollToTopButton
import com.example.ui.components.SettingsMotion
import com.example.ui.components.TopEdgeGradientBlurOverlay
import com.example.ui.components.TopheadSearchActionButton
import com.example.ui.components.awaitScreenTransitionSettled
import com.example.ui.components.cardEdgeEffect
import com.example.ui.components.rememberLazyGridTopBlurFraction
import com.example.ui.components.rememberRestorableLazyGridState
import com.example.ui.components.rememberSettingsColors
import com.example.ui.components.rememberTopEdgeBlurHazeState
import com.example.ui.components.scrollToTopAndReset
import com.example.ui.components.topEdgeBlurSource
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KanimeScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val currentScreen by viewModel.screenState.collectAsStateWithLifecycle()
    val isKanimeActive = currentScreen is ScreenState.Kanime

    val catalogStates by viewModel.kanimeCatalogStates.collectAsStateWithLifecycle()
    val browseFeed by viewModel.kanimeFeed.collectAsStateWithLifecycle()
    val isBrowseLoading by viewModel.isKanimeLoading.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isKanimeLoadingMore.collectAsStateWithLifecycle()
    val browseError by viewModel.kanimeError.collectAsStateWithLifecycle()
    val loadMoreError by viewModel.kanimeLoadMoreError.collectAsStateWithLifecycle()
    val currentPage by viewModel.kanimeCurrentPage.collectAsStateWithLifecycle()
    val totalPages by viewModel.kanimeTotalPages.collectAsStateWithLifecycle()
    val canLoadMore by viewModel.kanimeCanLoadMore.collectAsStateWithLifecycle()
    val currentSearchQuery by viewModel.kanimeSearchQuery.collectAsStateWithLifecycle()
    val selectedSortOrder by viewModel.kanimeSelectedSortOrder.collectAsStateWithLifecycle()
    val selectedTags by viewModel.kanimeSelectedTags.collectAsStateWithLifecycle()
    val selectedStudio by viewModel.kanimeSelectedStudio.collectAsStateWithLifecycle()
    val uncensoredOnly by viewModel.kanimeUncensoredOnly.collectAsStateWithLifecycle()
    val availableTags by viewModel.kanimeAvailableTags.collectAsStateWithLifecycle()
    val savedKanimeKeys by viewModel.savedKanimeKeys.collectAsStateWithLifecycle()
    val historyItems by viewModel.kanimeHistoryItems.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchInput by rememberSaveable { mutableStateOf(currentSearchQuery) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    var hasRequestedInitialLoad by rememberSaveable { mutableStateOf(false) }
    var quickActionItem by remember { mutableStateOf<KstreamMediaItem?>(null) }

    LaunchedEffect(currentSearchQuery) {
        searchInput = currentSearchQuery
    }

    val isSearchMode = currentSearchQuery.isNotBlank()
    val activeFilterCount = selectedTags.size +
        (if (uncensoredOnly) 1 else 0) +
        (if (selectedStudio.isNotBlank()) 1 else 0)
    val hasActiveFilters = activeFilterCount > 0
    val isDefaultHome = !isSearchMode && !hasActiveFilters && selectedSortOrder == KanimeSortOrder.RECENTLY_UPLOADED
    val popularState = catalogStates[KanimeSortOrder.VIEW_COUNT]
        ?: MainViewModel.KanimeCatalogFeedState(isLoading = !hasRequestedInitialLoad)

    val transitionSettledState = LocalScreenTransitionSettledState.current
    val latestFeedSize by rememberUpdatedState(browseFeed.size)
    val latestLoading by rememberUpdatedState(isBrowseLoading)

    LaunchedEffect(isKanimeActive) {
        if (isKanimeActive && (!hasRequestedInitialLoad || (latestFeedSize == 0 && !latestLoading))) {
            awaitScreenTransitionSettled(transitionSettledState)
            hasRequestedInitialLoad = true
            viewModel.loadKanimeClientHome(forceRefresh = false)
        }
    }

    LaunchedEffect(isManualRefreshing, isBrowseLoading, popularState.isLoading) {
        if (isManualRefreshing && !isBrowseLoading && !popularState.isLoading) {
            isManualRefreshing = false
        }
    }

    SafeScreenBackHandler(
        enabled = isKanimeActive && (isSearchExpanded || isSearchMode || hasActiveFilters)
    ) {
        when {
            isSearchExpanded -> {
                isSearchExpanded = false
                searchInput = currentSearchQuery
            }
            isSearchMode -> {
                searchInput = ""
                viewModel.setKanimeSearchQuery("")
            }
            hasActiveFilters -> viewModel.resetKanimeFilters()
        }
    }

    val filterResetKey = remember(selectedSortOrder, currentSearchQuery, selectedTags, selectedStudio, uncensoredOnly) {
        "${selectedSortOrder.name}|${currentSearchQuery.trim().lowercase()}|${selectedTags.sorted().joinToString(",")}|$selectedStudio|$uncensoredOnly"
    }
    var hasCompletedInitialCheck by remember(filterResetKey) {
        mutableStateOf(browseFeed.isNotEmpty() || browseError != null)
    }
    LaunchedEffect(isBrowseLoading, browseFeed.size, browseError, filterResetKey) {
        if (isBrowseLoading || browseFeed.isNotEmpty() || browseError != null) {
            if (!isBrowseLoading) hasCompletedInitialCheck = true
        } else {
            delay(260L)
            hasCompletedInitialCheck = true
        }
    }

    val gridScrollKey = "kanime_client_browse_grid"
    val gridState = rememberRestorableLazyGridState(
        scrollKey = gridScrollKey,
        viewModel = viewModel,
        itemCount = browseFeed.size,
        isLoading = isBrowseLoading,
        resetKey = filterResetKey
    )

    val shouldTriggerLoadMore by remember(gridState, browseFeed.size, canLoadMore, isBrowseLoading, isLoadingMore, loadMoreError) {
        derivedStateOf {
            if (!canLoadMore || isBrowseLoading || isLoadingMore || loadMoreError != null || browseFeed.isEmpty()) {
                false
            } else {
                val total = gridState.layoutInfo.totalItemsCount
                val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                total > 0 && lastVisible >= (total - 6).coerceAtLeast(0)
            }
        }
    }
    LaunchedEffect(shouldTriggerLoadMore) {
        if (shouldTriggerLoadMore) viewModel.loadMoreKanime()
    }

    val showScrollToTop by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex > 4 }
    }

    val latestSearchQuery by rememberUpdatedState(currentSearchQuery)
    LaunchedEffect(Unit) {
        viewModel.scrollToTopEvents.collect { targetTab ->
            if (targetTab == "kanime") {
                if (isSearchExpanded) {
                    isSearchExpanded = false
                    searchInput = latestSearchQuery
                } else {
                    gridState.scrollToTopAndReset(gridScrollKey, viewModel)
                }
            }
        }
    }

    val recentHistory = remember(historyItems) { historyItems.take(8) }
    val showContinueWatching = isDefaultHome && recentHistory.isNotEmpty()
    val showPopularSpotlight = isDefaultHome

    val isAnySkeletonVisible = ((isBrowseLoading || !hasCompletedInitialCheck) && browseFeed.isEmpty()) ||
        isLoadingMore ||
        (showPopularSpotlight && popularState.isLoading && popularState.items.isEmpty())
    val wavePhaseState = rememberHomeSkeletonWavePhase(active = isAnySkeletonVisible)
    val phaseProvider: () -> Float = remember(wavePhaseState) { { wavePhaseState.value } }

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomBarClearancePadding = 108.dp + navBottomPadding
    val savedToast = stringResource(R.string.kanime_ep_saved_toast)
    val removedToast = stringResource(R.string.kanime_ep_removed_toast)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("kanime_screen"),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            AppTophead(
                title = if (isSearchMode) "Kanime: \"$currentSearchQuery\"" else stringResource(R.string.nav_kanime),
                navIconType = NavIconType.NONE,
                searchQuery = searchInput,
                onSearchQueryChange = { newText ->
                    searchInput = newText
                    if (!isSearchExpanded && newText.isEmpty() && currentSearchQuery.isNotEmpty()) {
                        viewModel.setKanimeSearchQuery("")
                    }
                },
                isSearchExpanded = isSearchExpanded,
                onSearchExpandedChange = { expanded ->
                    isSearchExpanded = expanded
                    if (!expanded && searchInput.isEmpty() && currentSearchQuery.isNotEmpty()) {
                        viewModel.setKanimeSearchQuery("")
                    }
                },
                searchPlaceholder = stringResource(R.string.kanime_search_placeholder),
                searchTestTag = "kanime_header_search_input",
                onSearchSubmit = {
                    isSearchExpanded = false
                    viewModel.setKanimeSearchQuery(searchInput)
                },
                enableBackHandler = false,
                showBorder = false,
                actions = {
                    if (isSearchMode) {
                        HeaderActionIconButton(
                            onClick = {
                                searchInput = ""
                                viewModel.setKanimeSearchQuery("")
                            },
                            modifier = Modifier.testTag("kanime_clear_active_search_button")
                        ) { iconSize, _ ->
                            Icon(
                                imageVector = appIcon(AppIconRole.CANCEL_CLOSE),
                                contentDescription = stringResource(R.string.kanime_clear_active_search),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(iconSize)
                            )
                        }
                    }

                    HeaderActionIconButton(
                        onClick = { viewModel.navigateTo(ScreenState.EKentai) },
                        openIconSize = 21.5.dp,
                        modifier = Modifier.testTag("kanime_ekentai_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.EKENTAI),
                            contentDescription = stringResource(R.string.kanime_ekentai_cd),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    HeaderActionIconButton(
                        onClick = { viewModel.navigateTo(ScreenState.Manhwa) },
                        openIconSize = 22.dp,
                        modifier = Modifier.testTag("kanime_manhwa_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.BOOK_OPEN),
                            contentDescription = stringResource(R.string.kanime_manhwa_cd),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    HeaderActionIconButton(
                        onClick = { viewModel.navigateTo(ScreenState.KanimeHistory) },
                        openIconSize = 23.dp,
                        modifier = Modifier.testTag("kanime_history_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.HISTORY),
                            contentDescription = stringResource(R.string.kanime_history_cd),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    HeaderActionIconButton(
                        onClick = { viewModel.navigateTo(ScreenState.KanimeSaved) },
                        openIconSize = 21.5.dp,
                        modifier = Modifier.testTag("kanime_saved_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.BOOKMARK),
                            contentDescription = stringResource(R.string.kanime_saved_cd),
                            tint = palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    TopheadSearchActionButton(
                        isExpanded = isSearchExpanded || isSearchMode,
                        onToggle = {
                            if (isSearchExpanded) {
                                isSearchExpanded = false
                                searchInput = currentSearchQuery
                            } else {
                                isSearchExpanded = true
                            }
                        },
                        contentDescription = stringResource(R.string.kanime_search_cd),
                        testTag = "kanime_search_action_button"
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            val sortRowState = rememberLazyListState()
            LazyRow(
                state = sortRowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .manhwaElasticOverscroll(scrollableState = sortRowState, isHorizontal = true)
                    .testTag("kanime_sort_pills_row"),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "kanime_filter_pill") {
                    KanimeClientChip(
                        label = if (activeFilterCount > 0) {
                            stringResource(R.string.kanime_filter_button_count, activeFilterCount)
                        } else {
                            stringResource(R.string.kanime_filter_button_label)
                        },
                        iconRole = AppIconRole.TUNE,
                        selected = hasActiveFilters,
                        accent = accent,
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("kanime_filter_button")
                    )
                }
                items(KanimeSortOrder.entries, key = { it.name }) { order ->
                    KanimeClientChip(
                        label = order.displayName,
                        iconRole = if (settings.showKanimeCatalogIcons) order.iconRole() else null,
                        selected = order == selectedSortOrder,
                        accent = accent,
                        onClick = { viewModel.selectKanimeSortOrder(order) },
                        modifier = Modifier.testTag("kanime_sort_pill_${order.name.lowercase()}")
                    )
                }
            }

            AnimatedVisibility(
                visible = hasActiveFilters,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                    expandFrom = Alignment.Top,
                    clip = true
                ) + AppMotion.DefaultFadeIn,
                exit = shrinkVertically(
                    animationSpec = AppMotion.DefaultIntSizeSpec,
                    shrinkTowards = Alignment.Top,
                    clip = true
                ) + AppMotion.DefaultFadeOut
            ) {
                val activeRowState = rememberLazyListState()
                val tagNameMap = remember(availableTags) { availableTags.associate { it.slug to it.name } }
                LazyRow(
                    state = activeRowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .manhwaElasticOverscroll(scrollableState = activeRowState, isHorizontal = true)
                        .testTag("kanime_active_filters_row"),
                    contentPadding = PaddingValues(horizontal = KANIME_GRID_HORIZONTAL_PADDING),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (uncensoredOnly) {
                        item(key = "active_uncensored") {
                            KanimeActiveFilterTag(
                                text = stringResource(R.string.kanime_ep_uncensored),
                                accent = accent,
                                onClick = { viewModel.setKanimeBrowseFilters(uncensoredOnly = false) },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = AppMotion.DefaultFloatSpec,
                                    fadeOutSpec = AppMotion.DefaultFloatSpec,
                                    placementSpec = AppMotion.DefaultIntOffsetSpec
                                )
                            )
                        }
                    }
                    if (selectedStudio.isNotBlank()) {
                        item(key = "active_studio") {
                            KanimeActiveFilterTag(
                                text = stringResource(R.string.kanime_filter_studio_chip, selectedStudio),
                                accent = accent,
                                onClick = { viewModel.setKanimeBrowseFilters(studio = "") },
                                modifier = Modifier.animateItem(
                                    fadeInSpec = AppMotion.DefaultFloatSpec,
                                    fadeOutSpec = AppMotion.DefaultFloatSpec,
                                    placementSpec = AppMotion.DefaultIntOffsetSpec
                                )
                            )
                        }
                    }
                    items(selectedTags.sorted(), key = { "active_tag_$it" }) { slug ->
                        KanimeActiveFilterTag(
                            text = tagNameMap[slug] ?: kstreamScraper.formatTagDisplayName(slug),
                            accent = accent,
                            onClick = { viewModel.setKanimeBrowseFilters(tags = selectedTags - slug) },
                            modifier = Modifier.animateItem(
                                fadeInSpec = AppMotion.DefaultFloatSpec,
                                fadeOutSpec = AppMotion.DefaultFloatSpec,
                                placementSpec = AppMotion.DefaultIntOffsetSpec
                            )
                        )
                    }
                    item(key = "active_reset") {
                        val resetInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .heightIn(min = KANIME_CHIP_TOUCH_HEIGHT)
                                .animateItem(
                                    fadeInSpec = AppMotion.DefaultFloatSpec,
                                    fadeOutSpec = AppMotion.DefaultFloatSpec,
                                    placementSpec = AppMotion.DefaultIntOffsetSpec
                                )
                                .clickable(
                                    interactionSource = resetInteraction,
                                    indication = null,
                                    role = Role.Button
                                ) { viewModel.resetKanimeFilters() }
                                .testTag("kanime_reset_filters_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .manhwaPressSpring(resetInteraction, pressedScale = 0.94f)
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(settingsColors.buttonContainer)
                                    .indication(resetInteraction, LocalIndication.current)
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.kanime_filter_reset),
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            val pullRefreshState = rememberPullToRefreshState()
            PullToRefreshBox(
                state = pullRefreshState,
                isRefreshing = isManualRefreshing,
                onRefresh = {
                    isManualRefreshing = true
                    viewModel.loadKanimeClientHome(forceRefresh = true)
                },
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullRefreshState,
                        isRefreshing = isManualRefreshing,
                        containerColor = palette.dialogBg,
                        color = accent,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = kanimeGridColumns(maxWidth)
                    val gridContentPadding = PaddingValues(
                        start = KANIME_GRID_HORIZONTAL_PADDING,
                        end = KANIME_GRID_HORIZONTAL_PADDING,
                        top = 4.dp,
                        bottom = bottomBarClearancePadding
                    )
                    val visualState = when {
                        (isBrowseLoading || !hasCompletedInitialCheck) && browseFeed.isEmpty() -> 0
                        browseError != null && browseFeed.isEmpty() -> 1
                        browseFeed.isEmpty() -> 2
                        else -> 3
                    }

                    val feedHazeState = rememberTopEdgeBlurHazeState()
                    val topBlurFraction = rememberLazyGridTopBlurFraction(
                        gridState = gridState,
                        enabled = visualState == 3
                    )

                    Crossfade(
                        targetState = visualState,
                        animationSpec = AppMotion.DefaultFloatSpec,
                        label = "kanime_browse_visual_state",
                        modifier = Modifier
                            .fillMaxSize()
                            .topEdgeBlurSource(feedHazeState)
                    ) { stateCode ->
                        when (stateCode) {
                            0 -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(columns),
                                    userScrollEnabled = false,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clipToBounds()
                                        .testTag("kanime_browse_skeleton_grid"),
                                    contentPadding = gridContentPadding,
                                    horizontalArrangement = Arrangement.spacedBy(KANIME_GRID_HORIZONTAL_SPACING),
                                    verticalArrangement = Arrangement.spacedBy(KANIME_GRID_VERTICAL_SPACING)
                                ) {
                                    if (showContinueWatching) {
                                        item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_init_continue_watching") {
                                            KanimeContinueWatchingSection(
                                                items = recentHistory,
                                                onSeeAllClick = { viewModel.navigateTo(ScreenState.KanimeHistory) },
                                                onItemClick = { entry -> viewModel.openKanimeItem(entry.toMediaItem()) },
                                                phaseProvider = phaseProvider
                                            )
                                        }
                                    }
                                    if (showPopularSpotlight) {
                                        item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_init_popular_spotlight") {
                                            if (popularState.items.isNotEmpty()) {
                                                KanimePopularSpotlightSection(
                                                    state = popularState,
                                                    phaseProvider = phaseProvider,
                                                    savedKeys = savedKanimeKeys,
                                                    onSeeAllClick = { viewModel.openKanimeCatalog(KanimeSortOrder.VIEW_COUNT) },
                                                    onItemClick = { viewModel.openKanimeItem(it) },
                                                    onItemLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        quickActionItem = it
                                                    },
                                                    onRetry = {
                                                        viewModel.loadKanimeCatalog(KanimeSortOrder.VIEW_COUNT, forceRefresh = true)
                                                    }
                                                )
                                            } else {
                                                KanimePopularSpotlightSkeletonSection(phaseProvider = phaseProvider)
                                            }
                                        }
                                    }
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_init_header_skel") {
                                        KanimeCatalogSectionHeaderSkeleton(
                                            phaseProvider = phaseProvider,
                                            hasLeadingIcon = false,
                                            hasSubtitle = true,
                                            hasAction = !isSearchMode && !hasActiveFilters,
                                            titleWidth = 148.dp,
                                            subtitleWidth = 104.dp,
                                            actionWidth = 56.dp,
                                            staggerOffset = 2,
                                            modifier = Modifier.testTag("kanime_initial_header_skeleton")
                                        )
                                    }
                                    items(columns * 4, key = { "kanime_init_skel_$it" }) { idx ->
                                        KanimePosterCardSkeleton(
                                            modifier = Modifier.fillMaxWidth(),
                                            cardIndex = idx,
                                            phaseProvider = phaseProvider,
                                            staggerIndex = idx,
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
                                        .testTag("kanime_browse_error_grid"),
                                    contentPadding = gridContentPadding,
                                    horizontalArrangement = Arrangement.spacedBy(KANIME_GRID_HORIZONTAL_SPACING),
                                    verticalArrangement = Arrangement.spacedBy(KANIME_GRID_VERTICAL_SPACING)
                                ) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_error_banner") {
                                        KanimeErrorActionBanner(
                                            errorMessage = browseError.orEmpty(),
                                            onRetry = { viewModel.loadKanimeClientHome(forceRefresh = true) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    items(columns * 2, key = { "kanime_fail_card_$it" }) { idx ->
                                        KanimeFailedPlaceholderCard(
                                            catalogTitle = selectedSortOrder.displayName,
                                            onClick = { viewModel.loadKanimeClientHome(forceRefresh = true) },
                                            cardIndex = idx,
                                            errorMessage = browseError,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            2 -> {
                                DirectoryEmptyStateCard(
                                    icon = appIcon(if (isSearchMode || hasActiveFilters) AppIconRole.SEARCH_OFF else AppIconRole.MOVIE),
                                    title = stringResource(
                                        if (isSearchMode || hasActiveFilters) {
                                            R.string.kanime_empty_search_title
                                        } else {
                                            R.string.kanime_empty_catalog_title
                                        }
                                    ),
                                    subtitle = stringResource(
                                        if (isSearchMode || hasActiveFilters) {
                                            R.string.kanime_empty_search_subtitle
                                        } else {
                                            R.string.kanime_empty_catalog_subtitle
                                        }
                                    ),
                                    actionLabel = stringResource(
                                        if (isSearchMode || hasActiveFilters) {
                                            R.string.kanime_clear_filters
                                        } else {
                                            R.string.kanime_ep_retry
                                        }
                                    ),
                                    onActionClick = {
                                        if (isSearchMode || hasActiveFilters) {
                                            searchInput = ""
                                            viewModel.setKanimeSearchQuery("")
                                            viewModel.resetKanimeFilters()
                                        } else {
                                            viewModel.loadKanimeClientHome(forceRefresh = true)
                                        }
                                    },
                                    actionTestTag = "kanime_empty_action_button"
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
                                        .testTag("kanime_browse_grid"),
                                    contentPadding = gridContentPadding,
                                    horizontalArrangement = Arrangement.spacedBy(KANIME_GRID_HORIZONTAL_SPACING),
                                    verticalArrangement = Arrangement.spacedBy(KANIME_GRID_VERTICAL_SPACING)
                                ) {
                                    if (showContinueWatching) {
                                        item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_continue_watching") {
                                            KanimeContinueWatchingSection(
                                                items = recentHistory,
                                                onSeeAllClick = { viewModel.navigateTo(ScreenState.KanimeHistory) },
                                                onItemClick = { entry -> viewModel.openKanimeItem(entry.toMediaItem()) },
                                                phaseProvider = phaseProvider,
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = AppMotion.DefaultFloatSpec,
                                                    fadeOutSpec = AppMotion.DefaultFloatSpec,
                                                    placementSpec = AppMotion.DefaultIntOffsetSpec
                                                )
                                            )
                                        }
                                    }

                                    if (showPopularSpotlight) {
                                        item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_popular_spotlight") {
                                            KanimePopularSpotlightSection(
                                                state = popularState,
                                                phaseProvider = phaseProvider,
                                                savedKeys = savedKanimeKeys,
                                                onSeeAllClick = { viewModel.openKanimeCatalog(KanimeSortOrder.VIEW_COUNT) },
                                                onItemClick = { viewModel.openKanimeItem(it) },
                                                onItemLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    quickActionItem = it
                                                },
                                                onRetry = {
                                                    viewModel.loadKanimeCatalog(KanimeSortOrder.VIEW_COUNT, forceRefresh = true)
                                                },
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = AppMotion.DefaultFloatSpec,
                                                    fadeOutSpec = AppMotion.DefaultFloatSpec,
                                                    placementSpec = AppMotion.DefaultIntOffsetSpec
                                                )
                                            )
                                        }
                                    }

                                    item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_active_catalog_header") {
                                        KanimeCatalogSectionHeader(
                                            title = when {
                                                selectedStudio.isNotBlank() && !isSearchMode -> selectedStudio
                                                isSearchMode -> "Results for \"$currentSearchQuery\""
                                                else -> selectedSortOrder.displayName
                                            },
                                            subtitle = if (totalPages != null) {
                                                stringResource(R.string.kanime_page_summary_total, currentPage, totalPages!!, browseFeed.size)
                                            } else {
                                                stringResource(R.string.kanime_page_summary, currentPage, browseFeed.size)
                                            },
                                            actionLabel = if (!isSearchMode && !hasActiveFilters) {
                                                stringResource(R.string.kanime_full_view)
                                            } else null,
                                            onActionClick = { viewModel.openKanimeCatalog(selectedSortOrder) },
                                            modifier = Modifier.animateItem(
                                                fadeInSpec = AppMotion.DefaultFloatSpec,
                                                fadeOutSpec = AppMotion.DefaultFloatSpec,
                                                placementSpec = AppMotion.DefaultIntOffsetSpec
                                            )
                                        )
                                    }

                                    itemsIndexed(
                                        items = browseFeed,
                                        key = { _, item -> "kanime_${item.id}" }
                                    ) { idx, item ->
                                        val isSaved = remember(item, savedKanimeKeys) {
                                            savedKanimeKeys.contains(kstreamScraper.normalizeSeriesKey(item))
                                        }
                                        KanimeCleanPosterCard(
                                            item = item,
                                            isSaved = isSaved,
                                            cardIndex = idx,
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

                                    if (isLoadingMore) {
                                        val remainder = browseFeed.size % columns
                                        val skeletonCount = if (remainder == 0) columns else (columns - remainder) + columns
                                        items(skeletonCount, key = { "kanime_more_skel_$it" }) { idx ->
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

                                    if (isLoadingMore || loadMoreError != null || !canLoadMore) {
                                        item(span = { GridItemSpan(maxLineSpan) }, key = "kanime_pagination_footer") {
                                            KanimePaginationFooter(
                                                isLoadingMore = isLoadingMore,
                                                loadMoreError = loadMoreError,
                                                canLoadMore = canLoadMore,
                                                onRetry = { viewModel.retryLoadMoreKanime() }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    TopEdgeGradientBlurOverlay(
                        backgroundColor = palette.bg,
                        scrollFractionProvider = topBlurFraction,
                        hazeState = feedHazeState,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .testTag("kanime_top_gradient_blur")
                    )

                    ScrollToTopButton(
                        visible = showScrollToTop && visualState == 3,
                        onClick = {
                            scope.launch { gridState.scrollToTopAndReset(gridScrollKey, viewModel) }
                        },
                        bottomPadding = bottomBarClearancePadding,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }
        }
    }

    if (showFilterSheet) {
        KanimeFilterBottomSheet(
            initialOrder = selectedSortOrder,
            initialUncensoredOnly = uncensoredOnly,
            initialTags = selectedTags,
            initialStudio = selectedStudio,
            availableTags = availableTags,
            onApply = { order, uncensored, tags, studio ->
                showFilterSheet = false
                viewModel.setKanimeBrowseFilters(
                    order = order,
                    tags = tags,
                    studio = studio,
                    uncensoredOnly = uncensored
                )
            },
            onReset = {
                showFilterSheet = false
                viewModel.resetKanimeFilters()
            },
            onDismissRequest = { showFilterSheet = false }
        )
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

@Composable
private fun KanimeCatalogSectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    leadingIcon: AppIconRole? = null,
    actionTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val accent = LocalAccentColor.current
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
            if (leadingIcon != null) {
                Icon(
                    imageVector = appIcon(leadingIcon, isActive = true),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(
                modifier = Modifier.animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Box(
                    modifier = Modifier.height(titleSlotHeight),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = title,
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Box(
                        modifier = Modifier.height(subtitleSlotHeight),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = subtitle,
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (actionLabel != null && onActionClick != null) {
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .height(KANIME_SECTION_HEADER_HEIGHT)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Button,
                        onClick = onActionClick
                    )
                    .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .manhwaPressSpring(interaction, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .indication(interaction, LocalIndication.current)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        color = accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun KanimeContinueWatchingSection(
    items: List<KanimeHistoryItem>,
    onSeeAllClick: () -> Unit,
    onItemClick: (KanimeHistoryItem) -> Unit,
    phaseProvider: (() -> Float)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val rowState = rememberLazyListState()
    val cardHeight = rememberKanimeContinueCardHeight()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = KANIME_SECTION_BOTTOM_PADDING)
            .animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize)
            .testTag("kanime_continue_watching_section")
    ) {
        KanimeCatalogSectionHeader(
            title = stringResource(R.string.kanime_continue_watching),
            leadingIcon = AppIconRole.HISTORY,
            actionLabel = stringResource(R.string.kanime_see_all),
            onActionClick = onSeeAllClick,
            actionTestTag = "kanime_continue_see_all_button"
        )
        LazyRow(
            state = rowState,
            modifier = Modifier
                .fillMaxWidth()
                .manhwaElasticOverscroll(scrollableState = rowState, isHorizontal = true),
            horizontalArrangement = Arrangement.spacedBy(KANIME_ROW_ITEM_SPACING)
        ) {
            itemsIndexed(items, key = { _, it -> "cw_${it.id}" }) { idx, entry ->
                val interaction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .width(KANIME_CONTINUE_CARD_WIDTH)
                        .height(cardHeight)
                        .animateItem(
                            fadeInSpec = AppMotion.DefaultFloatSpec,
                            fadeOutSpec = AppMotion.DefaultFloatSpec,
                            placementSpec = AppMotion.DefaultIntOffsetSpec
                        )
                        .manhwaPressSpring(interaction, pressedScale = 0.97f)
                        .clip(KANIME_COMPACT_CARD_SHAPE)
                        .background(settingsColors.cardContainer)
                        .cardEdgeEffect(
                            enabled = edgeEffectEnabled,
                            cornerRadiusDp = KANIME_COMPACT_CARD_CORNER_RADIUS.value
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            role = Role.Button
                        ) { onItemClick(entry) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KanimeShimmerImage(
                        url = entry.posterUrl,
                        contentDescription = entry.seriesTitle.ifBlank { entry.title },
                        shape = KANIME_THUMB_SHAPE,
                        containerColor = palette.cardBg,
                        phaseProvider = phaseProvider,
                        staggerIndex = idx,
                        requestWidth = 200,
                        requestHeight = 300,
                        fallbackIcon = AppIconRole.PLAY,
                        fallbackIconSize = 18.dp,
                        fallbackTint = palette.textSecondary.copy(alpha = 0.5f),
                        modifier = Modifier
                            .width(KANIME_CONTINUE_THUMB_WIDTH)
                            .aspectRatio(KANIME_POSTER_ASPECT_RATIO)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                    ) {
                        Text(
                            text = entry.seriesTitle.ifBlank { entry.title },
                            color = palette.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = appIcon(AppIconRole.PLAY, isActive = true),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = stringResource(R.string.kanime_ep_short_label, entry.episodeNumber.coerceAtLeast(1)),
                                color = accent,
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KanimePopularSpotlightSection(
    state: MainViewModel.KanimeCatalogFeedState,
    phaseProvider: () -> Float,
    savedKeys: Set<String>,
    onSeeAllClick: () -> Unit,
    onItemClick: (KstreamMediaItem) -> Unit,
    onItemLongClick: (KstreamMediaItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spotlightStateCode = when {
        state.isLoading && state.items.isEmpty() -> 0
        state.items.isEmpty() -> 1
        else -> 2
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = KANIME_SECTION_BOTTOM_PADDING)
            .animateContentSize(animationSpec = SettingsMotion.ExpandSpringIntSize)
            .testTag("kanime_popular_spotlight")
    ) {
        KanimeCatalogSectionHeader(
            title = stringResource(R.string.kanime_popular_spotlight),
            leadingIcon = AppIconRole.STAR,
            actionLabel = stringResource(R.string.kanime_see_all),
            onActionClick = onSeeAllClick,
            actionTestTag = "kanime_popular_see_all_button"
        )

        Crossfade(
            targetState = spotlightStateCode,
            animationSpec = AppMotion.DefaultFloatSpec,
            label = "kanime_popular_spotlight_fade"
        ) { code ->
            when (code) {
                0 -> {
                    LazyRow(
                        userScrollEnabled = false,
                        horizontalArrangement = Arrangement.spacedBy(KANIME_ROW_ITEM_SPACING)
                    ) {
                        items(5, key = { "pop_skel_$it" }) { idx ->
                            KanimePosterCardSkeleton(
                                modifier = Modifier.width(KANIME_SPOTLIGHT_CARD_WIDTH),
                                cardIndex = idx,
                                phaseProvider = phaseProvider,
                                staggerIndex = idx,
                                showTopStartBadge = true,
                                showBottomStartBadge = true
                            )
                        }
                    }
                }
                1 -> {
                    LazyRow(
                        userScrollEnabled = false,
                        horizontalArrangement = Arrangement.spacedBy(KANIME_ROW_ITEM_SPACING)
                    ) {
                        items(3, key = { "pop_fail_$it" }) { idx ->
                            KanimeFailedPlaceholderCard(
                                catalogTitle = stringResource(R.string.kanime_popular_spotlight),
                                onClick = onRetry,
                                cardIndex = idx,
                                errorMessage = state.error,
                                modifier = Modifier.width(KANIME_SPOTLIGHT_CARD_WIDTH)
                            )
                        }
                    }
                }
                else -> {
                    val rowState = rememberLazyListState()
                    LazyRow(
                        state = rowState,
                        modifier = Modifier.manhwaElasticOverscroll(scrollableState = rowState, isHorizontal = true),
                        horizontalArrangement = Arrangement.spacedBy(KANIME_ROW_ITEM_SPACING)
                    ) {
                        itemsIndexed(
                            items = state.items.take(12),
                            key = { _, item -> "pop_${item.id}" }
                        ) { idx, item ->
                            val isSaved = remember(item, savedKeys) {
                                savedKeys.contains(kstreamScraper.normalizeSeriesKey(item))
                            }
                            KanimeCleanPosterCard(
                                item = item,
                                isSaved = isSaved,
                                cardIndex = idx,
                                rankBadge = idx + 1,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) },
                                modifier = Modifier.width(KANIME_SPOTLIGHT_CARD_WIDTH)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KanimePopularSpotlightSkeletonSection(
    phaseProvider: () -> Float
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = KANIME_SECTION_BOTTOM_PADDING)
    ) {
        KanimeCatalogSectionHeaderSkeleton(
            phaseProvider = phaseProvider,
            hasLeadingIcon = true,
            hasSubtitle = false,
            hasAction = true,
            titleWidth = 112.dp,
            actionWidth = 46.dp,
            staggerOffset = 0
        )
        LazyRow(
            userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(KANIME_ROW_ITEM_SPACING)
        ) {
            items(5, key = { "init_spot_skel_$it" }) { idx ->
                KanimePosterCardSkeleton(
                    modifier = Modifier.width(KANIME_SPOTLIGHT_CARD_WIDTH),
                    cardIndex = idx,
                    phaseProvider = phaseProvider,
                    staggerIndex = idx,
                    showTopStartBadge = true,
                    showBottomStartBadge = true
                )
            }
        }
    }
}
