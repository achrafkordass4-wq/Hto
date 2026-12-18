package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.network.EKentaiCategory
import com.example.network.EKentaiFeedMode
import com.example.network.EKentaiFilterState
import com.example.network.EKentaiGalleryItem
import com.example.network.EKentaiScraper
import com.example.network.EKentaiToplistRange
import com.example.ui.MainViewModel
import com.example.ui.ScreenState
import com.example.ui.components.AppMotion
import com.example.ui.components.AppTophead
import com.example.ui.components.EKentaiAccountBottomSheet
import com.example.ui.components.EKentaiFavoritePickerBottomSheet
import com.example.ui.components.GroupedCard
import com.example.ui.components.HeaderActionIconButton
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.NavIconType
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.SettingsBottomSheetActionRow
import com.example.ui.components.SettingsBottomSheetOptionRow
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsModalBottomSheet
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.TopEdgeGradientBlurOverlay
import com.example.ui.components.TopheadSearchActionButton
import com.example.ui.components.awaitScreenTransitionSettled
import com.example.ui.components.rememberLazyGridTopBlurFraction
import com.example.ui.components.rememberRestorableLazyGridState
import com.example.ui.components.rememberSettingsColors
import com.example.ui.components.rememberTopEdgeBlurHazeState
import com.example.ui.components.topEdgeBlurSource
import com.example.ui.components.rememberSharedShimmerPhaseProvider
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur
import kotlinx.coroutines.delay

internal fun EKentaiFeedMode.iconRole(): AppIconRole = when (this) {
    EKentaiFeedMode.LATEST -> AppIconRole.UPLOAD
    EKentaiFeedMode.POPULAR -> AppIconRole.STAR
    EKentaiFeedMode.TOPLIST -> AppIconRole.DIRECTORY
    EKentaiFeedMode.WATCHED -> AppIconRole.HEART
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EKentaiScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val accent = LocalAccentColor.current
    val settingsColors = rememberSettingsColors()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val currentScreen by viewModel.screenState.collectAsStateWithLifecycle()
    val isEKentaiActive = currentScreen is ScreenState.EKentai

    val feed by viewModel.ekentaiFeed.collectAsStateWithLifecycle()
    val isLoading by viewModel.isEKentaiLoading.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isEKentaiLoadingMore.collectAsStateWithLifecycle()
    val errorMsg by viewModel.ekentaiError.collectAsStateWithLifecycle()
    val canLoadMore by viewModel.ekentaiCanLoadMore.collectAsStateWithLifecycle()

    val currentSearchQuery by viewModel.ekentaiSearchQuery.collectAsStateWithLifecycle()
    val selectedMode by viewModel.ekentaiSelectedFeedMode.collectAsStateWithLifecycle()
    val selectedToplistRange by viewModel.ekentaiToplistRange.collectAsStateWithLifecycle()
    val filterState by viewModel.ekentaiFilterState.collectAsStateWithLifecycle()

    val savedKeys by viewModel.savedEKentaiKeys.collectAsStateWithLifecycle()
    val favoritesMap by viewModel.ekentaiFavoritesMap.collectAsStateWithLifecycle()
    val favoriteCategories by viewModel.ekentaiFavoriteCategories.collectAsStateWithLifecycle()
    val accountSession by viewModel.ekentaiAccountSession.collectAsStateWithLifecycle()
    val accountUiState by viewModel.ekentaiAccountUiState.collectAsStateWithLifecycle()
    val supabaseSyncState by viewModel.supabaseSyncState.collectAsStateWithLifecycle()
    val readingProgress by viewModel.ekentaiReadingProgress.collectAsStateWithLifecycle()
    val activeDownloadCount by viewModel.ekentaiActiveDownloadCount.collectAsStateWithLifecycle()

    var isSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var searchInput by rememberSaveable { mutableStateOf(currentSearchQuery) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    var showVerifySheet by rememberSaveable { mutableStateOf(false) }
    var showWebLoginSheet by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    var hasRequestedInitialLoad by rememberSaveable { mutableStateOf(false) }
    var quickActionItem by remember { mutableStateOf<EKentaiGalleryItem?>(null) }
    var favoritePickerItem by remember { mutableStateOf<EKentaiGalleryItem?>(null) }

    LaunchedEffect(currentSearchQuery) {
        searchInput = currentSearchQuery
    }

    val transitionSettledState = LocalScreenTransitionSettledState.current
    val latestFeed by rememberUpdatedState(feed)

    LaunchedEffect(isEKentaiActive) {
        if (isEKentaiActive && (!hasRequestedInitialLoad || (latestFeed.isEmpty() && !isLoading))) {
            awaitScreenTransitionSettled(transitionSettledState)
            hasRequestedInitialLoad = true
            viewModel.loadEKentaiClientHome(forceRefresh = false)
        }
    }

    LaunchedEffect(isManualRefreshing, isLoading) {
        if (isManualRefreshing && !isLoading) {
            isManualRefreshing = false
        }
    }

    val isSearchMode = currentSearchQuery.isNotBlank()
    val activeFilterCount = filterState.activeFilterCount
    val hasActiveFilters = activeFilterCount > 0

    SafeScreenBackHandler(enabled = isEKentaiActive) {
        when {
            showWebLoginSheet -> showWebLoginSheet = false
            showVerifySheet -> showVerifySheet = false
            showAccountSheet -> showAccountSheet = false
            favoritePickerItem != null -> favoritePickerItem = null
            quickActionItem != null -> quickActionItem = null
            showFilterSheet -> showFilterSheet = false
            isSearchExpanded -> {
                isSearchExpanded = false
                searchInput = currentSearchQuery
            }
            isSearchMode -> {
                searchInput = ""
                viewModel.setEKentaiSearchQuery("")
            }
            else -> onBack()
        }
    }

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomPadding = 24.dp + navBottomPadding

    val filterResetKey = remember(
        currentSearchQuery,
        selectedMode,
        selectedToplistRange,
        filterState
    ) {
        "${selectedMode.name}_${selectedToplistRange.name}_${filterState.hashCode()}_${currentSearchQuery.trim().lowercase()}"
    }

    val browseGridState = rememberRestorableLazyGridState(
        scrollKey = "ekentai_client_browse_grid",
        viewModel = viewModel,
        itemCount = feed.size + 1,
        isLoading = isLoading,
        resetKey = filterResetKey
    )

    val shouldLoadMore by remember(
        browseGridState,
        feed.size,
        canLoadMore,
        isLoading,
        isLoadingMore
    ) {
        derivedStateOf {
            if (!canLoadMore || isLoading || isLoadingMore || feed.isEmpty()) {
                false
            } else {
                val totalItems = browseGridState.layoutInfo.totalItemsCount
                val lastVisibleIndex = browseGridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                totalItems > 0 && lastVisibleIndex >= totalItems - 6
            }
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            viewModel.loadMoreEKentaiBrowse()
        }
    }

    val isSkeletonVisible = (isLoading && feed.isEmpty()) || isLoadingMore
    val sharedShimmerProvider = rememberSharedShimmerPhaseProvider(active = isSkeletonVisible)
    val phaseProvider: () -> Float = remember(sharedShimmerProvider) {
        { sharedShimmerProvider?.invoke() ?: 0f }
    }

    var hasCompletedInitialCheck by remember(filterResetKey) {
        mutableStateOf(feed.isNotEmpty() || errorMsg != null)
    }
    LaunchedEffect(isLoading, feed.size, errorMsg, filterResetKey) {
        if (isLoading || feed.isNotEmpty() || errorMsg != null) {
            if (!isLoading) hasCompletedInitialCheck = true
        } else {
            delay(260L)
            hasCompletedInitialCheck = true
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("ekentai_screen"),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            AppTophead(
                title = "E-Kentai",
                navIconType = NavIconType.BACK,
                onNavClick = {
                    when {
                        isSearchExpanded -> {
                            isSearchExpanded = false
                            searchInput = currentSearchQuery
                        }
                        isSearchMode -> {
                            searchInput = ""
                            viewModel.setEKentaiSearchQuery("")
                        }
                        else -> onBack()
                    }
                },
                searchQuery = searchInput,
                onSearchQueryChange = { newText ->
                    searchInput = newText
                    if (!isSearchExpanded && newText.isEmpty() && currentSearchQuery.isNotEmpty()) {
                        viewModel.setEKentaiSearchQuery("")
                    }
                },
                isSearchExpanded = isSearchExpanded,
                onSearchExpandedChange = { expanded ->
                    isSearchExpanded = expanded
                    if (!expanded && searchInput.isEmpty() && currentSearchQuery.isNotEmpty()) {
                        viewModel.setEKentaiSearchQuery("")
                    }
                },
                searchPlaceholder = "Search E-Hentai tags, title...",
                searchTestTag = "ekentai_header_search_input",
                onSearchSubmit = {
                    isSearchExpanded = false
                    viewModel.setEKentaiSearchQuery(searchInput)
                },
                enableBackHandler = false,
                showBorder = false,
                actions = {
                    if (isSearchMode) {
                        HeaderActionIconButton(
                            onClick = {
                                searchInput = ""
                                viewModel.setEKentaiSearchQuery("")
                            },
                            modifier = Modifier.testTag("ekentai_clear_active_search_button")
                        ) { iconSize, _ ->
                            Icon(
                                imageVector = appIcon(AppIconRole.CANCEL_CLOSE),
                                contentDescription = "Clear active search",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(iconSize)
                            )
                        }
                    }

                    HeaderActionIconButton(
                        onClick = { showFilterSheet = true },
                        openIconSize = 21.5.dp,
                        modifier = Modifier.testTag("ekentai_filter_button"),
                        overlay = { _ ->
                            if (hasActiveFilters) {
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
                            imageVector = appIcon(AppIconRole.SETTINGS_FILTER, isActive = hasActiveFilters),
                            contentDescription = "Filter E-Kentai",
                            tint = if (hasActiveFilters) accent else palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    HeaderActionIconButton(
                        onClick = { viewModel.navigateTo(ScreenState.EKentaiDownloads) },
                        openIconSize = 22.dp,
                        modifier = Modifier.testTag("ekentai_downloads_button"),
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
                            contentDescription = "E-Kentai Downloads",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    HeaderActionIconButton(
                        onClick = { viewModel.navigateTo(ScreenState.EKentaiSaved) },
                        openIconSize = 21.5.dp,
                        modifier = Modifier.testTag("ekentai_saved_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.BOOKMARK),
                            contentDescription = "Saved E-Kentai",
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
                        contentDescription = "Search E-Kentai",
                        testTag = "ekentai_search_action_button"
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
            val modeRowState = rememberLazyListState()
            LazyRow(
                state = modeRowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .manhwaElasticOverscroll(
                        scrollableState = modeRowState,
                        isHorizontal = true
                    )
                    .testTag("ekentai_mode_pills_row"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = EKentaiFeedMode.entries,
                    key = { it.name }
                ) { mode ->
                    val selected = mode == selectedMode
                    EKentaiClientChip(
                        label = mode.displayName,
                        iconRole = mode.iconRole(),
                        selected = selected,
                        accent = accent,
                        onClick = { viewModel.selectEKentaiFeedMode(mode) },
                        modifier = Modifier.testTag("ekentai_mode_pill_${mode.name.lowercase()}")
                    )
                }

                item(key = "ekentai_verify_account_chip") {
                    EKentaiClientChip(
                        label = if (accountSession.isLoggedIn) {
                            accountSession.username.ifBlank { "Account" }
                        } else {
                            "Sign In"
                        },
                        iconRole = if (accountSession.isLoggedIn) AppIconRole.VERIFIED else AppIconRole.ACTOR,
                        selected = accountSession.isLoggedIn,
                        accent = accent,
                        onClick = { showAccountSheet = true },
                        modifier = Modifier.testTag("ekentai_verify_chip")
                    )
                }
            }

            AnimatedVisibility(
                visible = selectedMode == EKentaiFeedMode.TOPLIST,
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    expandFrom = Alignment.Top,
                    clip = true
                ) + AppMotion.DefaultFadeIn,
                exit = shrinkVertically(
                    animationSpec = AppMotion.DefaultIntSizeSpec,
                    shrinkTowards = Alignment.Top,
                    clip = true
                ) + AppMotion.DefaultFadeOut
            ) {
                val toplistRowState = rememberLazyListState()
                LazyRow(
                    state = toplistRowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .manhwaElasticOverscroll(
                            scrollableState = toplistRowState,
                            isHorizontal = true
                        )
                        .testTag("ekentai_toplist_range_row"),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = EKentaiToplistRange.entries,
                        key = { it.name }
                    ) { range ->
                        val selected = range == selectedToplistRange
                        EKentaiClientChip(
                            label = range.displayName,
                            iconRole = AppIconRole.CALENDAR,
                            selected = selected,
                            accent = accent,
                            onClick = { viewModel.selectEKentaiToplistRange(range) },
                            modifier = Modifier.testTag("ekentai_toplist_${range.name.lowercase()}")
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = hasActiveFilters,
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    expandFrom = Alignment.Top,
                    clip = true
                ) + AppMotion.DefaultFadeIn,
                exit = shrinkVertically(
                    animationSpec = AppMotion.DefaultIntSizeSpec,
                    shrinkTowards = Alignment.Top,
                    clip = true
                ) + AppMotion.DefaultFadeOut
            ) {
                val activeFilterRowState = rememberLazyListState()
                LazyRow(
                    state = activeFilterRowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .manhwaElasticOverscroll(
                            scrollableState = activeFilterRowState,
                            isHorizontal = true
                        )
                        .testTag("ekentai_active_filters_row"),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (filterState.selectedCategories.size < EKentaiCategory.entries.size) {
                        item(key = "active_cats") {
                            EKentaiActiveFilterTag(
                                text = "${filterState.selectedCategories.size} Categories",
                                accent = accent,
                                onClick = { showFilterSheet = true }
                            )
                        }
                    }
                    if (filterState.minRating > 0) {
                        item(key = "active_rating") {
                            EKentaiActiveFilterTag(
                                text = "${filterState.minRating}★+",
                                accent = accent,
                                onClick = { showFilterSheet = true }
                            )
                        }
                    }
                    if (filterState.minPages != null || filterState.maxPages != null) {
                        val minStr = filterState.minPages?.toString() ?: "0"
                        val maxStr = filterState.maxPages?.toString() ?: "∞"
                        item(key = "active_pages") {
                            EKentaiActiveFilterTag(
                                text = "Pages: $minStr–$maxStr",
                                accent = accent,
                                onClick = { showFilterSheet = true }
                            )
                        }
                    }
                    if (filterState.onlyTorrents) {
                        item(key = "active_torrents") {
                            EKentaiActiveFilterTag(
                                text = "Torrents Only",
                                accent = accent,
                                onClick = { showFilterSheet = true }
                            )
                        }
                    }
                    if (filterState.includeExpunged) {
                        item(key = "active_expunged") {
                            EKentaiActiveFilterTag(
                                text = "Expunged",
                                accent = accent,
                                onClick = { showFilterSheet = true }
                            )
                        }
                    }
                    item(key = "reset_filters") {
                        val resetInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .height(30.dp)
                                .manhwaPressSpring(interactionSource = resetInteraction, pressedScale = 0.94f)
                                .clip(CircleShape)
                                .background(settingsColors.buttonContainer)
                                .clickable(
                                    interactionSource = resetInteraction,
                                    indication = androidx.compose.foundation.LocalIndication.current,
                                    role = Role.Button
                                ) { viewModel.resetEKentaiFilters() }
                                .padding(horizontal = 12.dp)
                                .testTag("ekentai_reset_filters_pill"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Reset",
                                color = palette.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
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
                    viewModel.loadEKentaiClientHome(forceRefresh = true)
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
                modifier = Modifier.weight(1f).fillMaxWidth()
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
                        top = 6.dp,
                        bottom = listBottomPadding
                    )

                    val visualState = when {
                        (isLoading || !hasCompletedInitialCheck) && feed.isEmpty() -> 0
                        errorMsg != null && feed.isEmpty() -> 1
                        feed.isEmpty() -> 2
                        else -> 3
                    }

                    val feedHazeState = rememberTopEdgeBlurHazeState()
                    val topBlurFraction = rememberLazyGridTopBlurFraction(
                        gridState = browseGridState,
                        enabled = visualState == 3
                    )

                    Crossfade(
                        targetState = visualState,
                        animationSpec = AppMotion.DefaultFloatSpec,
                        label = "ekentai_client_body_fade",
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
                                        .testTag("ekentai_browse_skeleton_grid"),
                                    contentPadding = gridContentPadding,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    item(
                                        key = "ekentai_initial_header_skeleton",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        EKentaiInitialBrowseHeaderSkeleton(
                                            phaseProvider = phaseProvider
                                        )
                                    }
                                    items(15, key = { "ekentai_skel_$it" }) { idx ->
                                        EKentaiPosterCardSkeleton(
                                            modifier = Modifier.fillMaxWidth(),
                                            cardIndex = idx,
                                            phaseProvider = phaseProvider,
                                            staggerIndex = idx
                                        )
                                    }
                                }
                            }

                            1 -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    EKentaiErrorActionBanner(
                                        errorMessage = errorMsg.orEmpty(),
                                        onRetry = { viewModel.loadEKentaiClientHome(forceRefresh = true) },
                                        onAccountClick = { showAccountSheet = true },
                                        onVerifySite = {
                                            val errText = errorMsg.orEmpty()
                                            val isAuthPrompt = errText.contains("Sign in", ignoreCase = true) ||
                                                errText.contains("logged in", ignoreCase = true)
                                            if (isAuthPrompt) {
                                                showWebLoginSheet = true
                                            } else {
                                                showVerifySheet = true
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                            .testTag("ekentai_browse_error_banner")
                                    )

                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(columns),
                                        userScrollEnabled = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .testTag("ekentai_browse_failed_grid"),
                                        contentPadding = gridContentPadding,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        items(9, key = { "ekentai_browse_failed_$it" }) { cardIdx ->
                                            EKentaiFailedPlaceholderCard(
                                                feedLabel = selectedMode.displayName,
                                                onClick = { viewModel.loadEKentaiClientHome(forceRefresh = true) },
                                                cardIndex = cardIdx,
                                                errorMessage = errorMsg,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("ekentai_browse_failed_card_$cardIdx")
                                            )
                                        }
                                    }
                                }
                            }

                            2 -> {
                                DirectoryEmptyStateCard(
                                    icon = appIcon(AppIconRole.EKENTAI),
                                    title = "No Galleries Found",
                                    subtitle = if (isSearchMode) {
                                        "No galleries matched \"$currentSearchQuery\"."
                                    } else {
                                        "Try adjusting your categories or filters."
                                    },
                                    actionLabel = if (hasActiveFilters || isSearchMode) "Reset" else "Reload",
                                    onActionClick = {
                                        if (hasActiveFilters || isSearchMode) {
                                            searchInput = ""
                                            viewModel.resetEKentaiSearchAndFilters()
                                        } else {
                                            viewModel.loadEKentaiClientHome(forceRefresh = true)
                                        }
                                    },
                                    actionTestTag = "ekentai_empty_reset_button",
                                    colors = settingsColors,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            else -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(columns),
                                    state = browseGridState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .manhwaElasticOverscroll(
                                            scrollableState = browseGridState,
                                            isHorizontal = false,
                                            allowStartStretch = false,
                                            allowEndStretch = true
                                        )
                                        .testTag("ekentai_browse_grid"),
                                    contentPadding = gridContentPadding,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    item(
                                        key = "ekentai_feed_header",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = when {
                                                    isSearchMode -> "Search · ${feed.size} loaded"
                                                    selectedMode == EKentaiFeedMode.TOPLIST -> "Top Lists · ${selectedToplistRange.displayName}"
                                                    selectedMode == EKentaiFeedMode.LATEST -> "Front Page (?q=1369)"
                                                    else -> selectedMode.displayName
                                                },
                                                color = palette.textPrimary,
                                                fontSize = 16.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }

                                    itemsIndexed(
                                        items = feed,
                                        key = { _, it -> EKentaiScraper.normalizeGalleryKey(it) }
                                    ) { idx, item ->
                                        val key = remember(item) { EKentaiScraper.normalizeGalleryKey(item) }
                                        val isSaved = savedKeys.contains(key)
                                        val lastPage = readingProgress[key]
                                        EKentaiCleanPosterCard(
                                            item = item,
                                            isSaved = isSaved,
                                            lastReadPage = lastPage,
                                            cardIndex = idx,
                                            onClick = { viewModel.openEKentaiGallery(item) },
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
                                        item(
                                            key = "ekentai_browse_loading_more_banner",
                                            span = { GridItemSpan(maxLineSpan) }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 6.dp)
                                                    .testTag("ekentai_loading_more_indicator"),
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
                                                    text = "Loading more galleries...",
                                                    color = palette.textSecondary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                        items(
                                            count = columns * 2,
                                            key = { "ekentai_more_skel_$it" }
                                        ) { idx ->
                                            EKentaiPosterCardSkeleton(
                                                modifier = Modifier.fillMaxWidth(),
                                                cardIndex = idx,
                                                phaseProvider = phaseProvider,
                                                staggerIndex = idx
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
                            .testTag("ekentai_top_gradient_blur")
                    )
                }
            }
        }
    }

    if (showFilterSheet) {
        EKentaiFilterBottomSheet(
            initialFilter = filterState,
            onApply = { updated ->
                showFilterSheet = false
                viewModel.setEKentaiFilters(updated)
            },
            onReset = {
                showFilterSheet = false
                viewModel.resetEKentaiFilters()
            },
            onDismissRequest = { showFilterSheet = false }
        )
    }

    if (showWebLoginSheet) {
        EKentaiVerifySheet(
            targetUrl = EKentaiScraper.LOGIN_PAGE_URL,
            isLoginFlow = true,
            onVerified = {
                showWebLoginSheet = false
                viewModel.onEKentaiBrowserFallbackVerified(reloadBrowseFeed = true)
            },
            onDismissRequest = { showWebLoginSheet = false }
        )
    }

    if (showVerifySheet) {
        val targetUrl = remember(selectedMode, currentSearchQuery, filterState, selectedToplistRange) {
            if (selectedMode == EKentaiFeedMode.WATCHED) {
                EKentaiScraper.LOGIN_PAGE_URL
            } else {
                EKentaiScraper.buildFeedUrl(
                    mode = selectedMode,
                    query = currentSearchQuery,
                    filter = filterState,
                    toplistRange = selectedToplistRange
                )
            }
        }
        EKentaiVerifySheet(
            targetUrl = targetUrl,
            isLoginFlow = selectedMode == EKentaiFeedMode.WATCHED,
            onVerified = {
                showVerifySheet = false
                viewModel.onEKentaiBrowserFallbackVerified(reloadBrowseFeed = true)
            },
            onDismissRequest = { showVerifySheet = false }
        )
    }

    quickActionItem?.let { targetItem ->
        val isSaved = remember(targetItem, savedKeys) {
            viewModel.isEKentaiSaved(targetItem)
        }
        EKentaiQuickActionsBottomSheet(
            item = targetItem,
            isSaved = isSaved,
            onOpenGallery = {
                quickActionItem = null
                viewModel.openEKentaiGallery(targetItem)
            },
            onStartReading = {
                quickActionItem = null
                val resumePage = viewModel.getEKentaiLastReadPage(targetItem.gid, targetItem.token)
                viewModel.openEKentaiReader(gallery = targetItem, initialPageIndex = resumePage)
            },
            onDownload = {
                quickActionItem = null
                viewModel.downloadEKentaiGallery(targetItem)
                Toast.makeText(context, "Queued ${targetItem.title}", Toast.LENGTH_SHORT).show()
            },
            onToggleSave = {
                quickActionItem = null
                if (accountSession.isLoggedIn) {
                    favoritePickerItem = targetItem
                } else {
                    showAccountSheet = true
                }
            },
            onDismissRequest = { quickActionItem = null }
        )
    }

    favoritePickerItem?.let { target ->
        val favEntry = favoritesMap[EKentaiScraper.normalizeGalleryKey(target)]
        val effectiveTarget = if (favEntry != null) {
            target.copy(
                favCat = target.favCat ?: favEntry.favCat,
                favNote = target.favNote.ifBlank { favEntry.favNote }
            )
        } else {
            target
        }
        val isTargetSaved = viewModel.isEKentaiSaved(effectiveTarget)
        EKentaiFavoritePickerBottomSheet(
            item = effectiveTarget,
            categories = favoriteCategories,
            isCurrentlyFavorited = isTargetSaved,
            onFetchPopupState = { gid, token -> viewModel.fetchEKentaiFavoritePopupState(gid, token) },
            onSaveFavorite = { favCat, note ->
                viewModel.saveEKentaiFavorite(effectiveTarget, favCat, note).also { res ->
                    if (res.isSuccess) {
                        Toast.makeText(context, "Saved to E-Hentai Favorites", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onRemoveFavorite = {
                viewModel.removeEKentaiFavorite(effectiveTarget).also { res ->
                    if (res.isSuccess) {
                        Toast.makeText(context, "Removed from Favorites", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onOpenWebsiteFallback = {
                favoritePickerItem = null
                showWebLoginSheet = true
            },
            onDismissRequest = { favoritePickerItem = null },
            colors = settingsColors
        )
    }

    if (showAccountSheet) {
        EKentaiAccountBottomSheet(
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
}

@Composable
private fun EKentaiClientChip(
    label: String,
    iconRole: AppIconRole,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val settingsColors = rememberSettingsColors()
    val interactionSource = remember { MutableInteractionSource() }
    val containerColor by animateColorAsState(
        targetValue = if (selected) accent else settingsColors.buttonContainer,
        animationSpec = AppMotion.DefaultColorSpec,
        label = "ekentai_chip_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else palette.textPrimary,
        animationSpec = AppMotion.DefaultColorSpec,
        label = "ekentai_chip_fg"
    )

    Row(
        modifier = modifier
            .height(36.dp)
            .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.94f)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMedium
                )
            )
            .clip(CircleShape)
            .background(containerColor)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = appIcon(iconRole, isActive = selected),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun EKentaiActiveFilterTag(
    text: String,
    accent: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .height(30.dp)
            .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.94f)
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMedium
                )
            )
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            color = accent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
internal fun EKentaiErrorActionBanner(
    errorMessage: String,
    onRetry: () -> Unit,
    onVerifySite: () -> Unit,
    modifier: Modifier = Modifier,
    onAccountClick: (() -> Unit)? = null
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val isVerify = EKentaiScraper.isVerificationRequiredError(errorMessage)
    val isOffline = errorMessage.contains("no internet", ignoreCase = true) ||
        errorMessage.contains("offline", ignoreCase = true)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(settingsColors.cardContainer)
            .border(1.dp, settingsColors.divider, RoundedCornerShape(16.dp))
            .padding(14.dp),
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
                    text = when {
                        isOffline -> "No Internet Connection"
                        isVerify -> "Verification / Sign-In Required"
                        else -> "Unable to Load E-Hentai"
                    },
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
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val retryInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .manhwaPressSpring(interactionSource = retryInteraction, pressedScale = 0.96f)
                    .clip(CircleShape)
                    .background(settingsColors.buttonContainer)
                    .clickable(
                        interactionSource = retryInteraction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        role = Role.Button,
                        onClick = onRetry
                    )
                    .testTag("ekentai_retry_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Retry",
                    color = settingsColors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (onAccountClick != null) {
                val accountInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .manhwaPressSpring(interactionSource = accountInteraction, pressedScale = 0.96f)
                        .clip(CircleShape)
                        .background(settingsColors.buttonContainer)
                        .clickable(
                            interactionSource = accountInteraction,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            role = Role.Button,
                            onClick = onAccountClick
                        )
                        .testTag("ekentai_error_account_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Account",
                        color = settingsColors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            val verifyInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .manhwaPressSpring(interactionSource = verifyInteraction, pressedScale = 0.96f)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable(
                        interactionSource = verifyInteraction,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        role = Role.Button,
                        onClick = onVerifySite
                    )
                    .testTag("ekentai_verify_site_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Verify / Sign In",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EKentaiFilterBottomSheet(
    initialFilter: EKentaiFilterState,
    onApply: (EKentaiFilterState) -> Unit,
    onReset: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedCats by remember(initialFilter) { mutableStateOf(initialFilter.selectedCategories) }
    var minRating by remember(initialFilter) { mutableStateOf(initialFilter.minRating) }
    var minPagesText by remember(initialFilter) { mutableStateOf(initialFilter.minPages?.toString().orEmpty()) }
    var maxPagesText by remember(initialFilter) { mutableStateOf(initialFilter.maxPages?.toString().orEmpty()) }
    var includeExpunged by remember(initialFilter) { mutableStateOf(initialFilter.includeExpunged) }
    var onlyTorrents by remember(initialFilter) { mutableStateOf(initialFilter.onlyTorrents) }
    var disableLang by remember(initialFilter) { mutableStateOf(initialFilter.disableLangFilter) }
    var disableUploader by remember(initialFilter) { mutableStateOf(initialFilter.disableUploaderFilter) }
    var disableTag by remember(initialFilter) { mutableStateOf(initialFilter.disableTagFilter) }

    SettingsModalBottomSheet(
        title = "E-Hentai Filters",
        subtitle = "Categories, minimum rating, page count & advanced options",
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        colors = settingsColors,
        modifier = Modifier.testTag("ekentai_filter_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsSectionHeader(text = "Categories (${selectedCats.size}/10)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "All",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                selectedCats = EKentaiCategory.entries.toSet()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "Clear",
                        color = settingsColors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button) {
                                selectedCats = emptySet()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EKentaiCategory.entries.forEach { cat ->
                    val selected = selectedCats.contains(cat)
                    val catColor = Color(cat.colorHex)
                    val bg = if (selected) catColor else settingsColors.buttonContainer
                    val fg = if (selected) Color.White else settingsColors.textSecondary
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .clickable(role = Role.Button) {
                                selectedCats = if (selected) selectedCats - cat else selectedCats + cat
                            }
                            .padding(horizontal = 12.dp)
                            .testTag("ekentai_filter_cat_${cat.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cat.displayName,
                            color = fg,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            SettingsSectionHeader(text = "Minimum Rating")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0, 2, 3, 4, 5).forEach { stars ->
                    val selected = minRating == stars
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(if (selected) accent else settingsColors.buttonContainer)
                            .clickable(role = Role.Button) { minRating = stars }
                            .padding(horizontal = 14.dp)
                            .testTag("ekentai_filter_rating_$stars"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (stars == 0) "Any" else "$stars★+",
                            color = if (selected) Color.White else settingsColors.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            SettingsSectionHeader(text = "Page Range")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = minPagesText,
                    onValueChange = { s -> minPagesText = s.filter { it.isDigit() } },
                    label = { Text("Min Pages") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = settingsColors.divider,
                        focusedTextColor = settingsColors.textPrimary,
                        unfocusedTextColor = settingsColors.textPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maxPagesText,
                    onValueChange = { s -> maxPagesText = s.filter { it.isDigit() } },
                    label = { Text("Max Pages") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = settingsColors.divider,
                        focusedTextColor = settingsColors.textPrimary,
                        unfocusedTextColor = settingsColors.textPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            SettingsSectionHeader(text = "Search Options")
            GroupedCard(colors = settingsColors) {
                EKentaiFilterToggleRow(
                    title = "Only Galleries with Torrents",
                    checked = onlyTorrents,
                    onCheckedChange = { onlyTorrents = it },
                    accent = accent,
                    colors = settingsColors
                )
                SettingsDivider(colors = settingsColors)
                EKentaiFilterToggleRow(
                    title = "Show Expunged Galleries",
                    checked = includeExpunged,
                    onCheckedChange = { includeExpunged = it },
                    accent = accent,
                    colors = settingsColors
                )
                SettingsDivider(colors = settingsColors)
                EKentaiFilterToggleRow(
                    title = "Disable Language Filter",
                    checked = disableLang,
                    onCheckedChange = { disableLang = it },
                    accent = accent,
                    colors = settingsColors
                )
                SettingsDivider(colors = settingsColors)
                EKentaiFilterToggleRow(
                    title = "Disable Uploader Filter",
                    checked = disableUploader,
                    onCheckedChange = { disableUploader = it },
                    accent = accent,
                    colors = settingsColors
                )
                SettingsDivider(colors = settingsColors)
                EKentaiFilterToggleRow(
                    title = "Disable Default Tag Filter",
                    checked = disableTag,
                    onCheckedChange = { disableTag = it },
                    accent = accent,
                    colors = settingsColors
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsBottomSheetActionRow(
            secondaryLabel = "Reset",
            onSecondaryClick = onReset,
            primaryLabel = "Apply Filters",
            onPrimaryClick = {
                onApply(
                    EKentaiFilterState(
                        selectedCategories = if (selectedCats.isEmpty()) EKentaiCategory.entries.toSet() else selectedCats,
                        minRating = minRating,
                        minPages = minPagesText.toIntOrNull(),
                        maxPages = maxPagesText.toIntOrNull(),
                        includeExpunged = includeExpunged,
                        onlyTorrents = onlyTorrents,
                        disableLangFilter = disableLang,
                        disableUploaderFilter = disableUploader,
                        disableTagFilter = disableTag
                    )
                )
            },
            useAccentPrimary = true,
            secondaryTestTag = "ekentai_filter_reset_button",
            primaryTestTag = "ekentai_filter_apply_button",
            colors = settingsColors
        )
    }
}

@Composable
private fun EKentaiFilterToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color,
    colors: com.example.ui.components.SettingsColors
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EKentaiQuickActionsBottomSheet(
    item: EKentaiGalleryItem,
    isSaved: Boolean,
    onOpenGallery: () -> Unit,
    onStartReading: () -> Unit,
    onDownload: () -> Unit,
    onToggleSave: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val settingsColors = rememberSettingsColors()
    val context = LocalContext.current
    val isBetaTest = LocalBetaTestPrivacy.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    SettingsModalBottomSheet(
        title = item.title,
        subtitle = buildString {
            if (item.category.isNotBlank()) append(item.category)
            if (item.pages > 0) {
                if (isNotEmpty()) append(" • ")
                append("${item.pages} pages")
            }
        }.ifBlank { "E-Hentai Gallery" },
        leadingAction = if (item.coverUrl.isNotBlank()) {
            {
                val req = remember(item.coverUrl, context) {
                    ImageRequest.Builder(context)
                        .data(item.coverUrl)
                        .addHeader("Referer", "${EKentaiScraper.BASE_URL}/")
                        .size(200, 300)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = req,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(34.dp)
                        .aspectRatio(EKENTAI_POSTER_ASPECT_RATIO)
                        .clip(RoundedCornerShape(8.dp))
                        .background(settingsColors.buttonContainer)
                        .privacyImageBlur(isBetaTest)
                )
            }
        } else null,
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        colors = settingsColors,
        modifier = Modifier.testTag("ekentai_quick_actions_sheet")
    ) {
        GroupedCard(colors = settingsColors) {
            SettingsBottomSheetOptionRow(
                title = "Open Gallery Details",
                subtitle = "Tags, thumbnails, comments & info",
                iconRole = AppIconRole.GALLERY,
                showChevron = true,
                colors = settingsColors,
                onClick = onOpenGallery,
                modifier = Modifier.testTag("ekentai_quick_open_gallery")
            )
            SettingsDivider(colors = settingsColors)
            SettingsBottomSheetOptionRow(
                title = "Read Now",
                subtitle = "Open full-screen gallery reader",
                iconRole = AppIconRole.BOOK_OPEN,
                colors = settingsColors,
                onClick = onStartReading,
                modifier = Modifier.testTag("ekentai_quick_read_now")
            )
            SettingsDivider(colors = settingsColors)
            SettingsBottomSheetOptionRow(
                title = "Download Offline",
                subtitle = "Save all gallery pages to device",
                iconRole = AppIconRole.DOWNLOAD,
                colors = settingsColors,
                onClick = onDownload,
                modifier = Modifier.testTag("ekentai_quick_download")
            )
            SettingsDivider(colors = settingsColors)
            SettingsBottomSheetOptionRow(
                title = if (isSaved) "Remove from Saved" else "Save to E-Kentai",
                subtitle = if (isSaved) "Remove from your E-Kentai bookmarks" else "Bookmark this gallery locally",
                iconRole = AppIconRole.BOOKMARK,
                selected = isSaved,
                danger = isSaved,
                colors = settingsColors,
                onClick = onToggleSave,
                modifier = Modifier.testTag("ekentai_quick_toggle_save")
            )
        }
    }
}

@android.annotation.SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EKentaiVerifySheet(
    targetUrl: String,
    onVerified: () -> Unit,
    onDismissRequest: () -> Unit,
    isLoginFlow: Boolean = false
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var webViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var hasFirstPageLoaded by remember { mutableStateOf(false) }
    var pageLoadError by remember { mutableStateOf<String?>(null) }
    var currentPageUrl by remember { mutableStateOf(targetUrl) }
    var autoCompleted by remember { mutableStateOf(false) }
    var isDisposed by remember { mutableStateOf(false) }
    val latestOnVerified by rememberUpdatedState(onVerified)

    val hostLabel = remember(currentPageUrl) {
        runCatching { android.net.Uri.parse(currentPageUrl).host }
            .getOrNull()
            .orEmpty()
            .ifBlank { "e-hentai.org" }
    }
    val isCurrentlyOnLoginPage = remember(currentPageUrl) {
        currentPageUrl.contains("act=Login", ignoreCase = true)
    }

    SettingsModalBottomSheet(
        title = if (isLoginFlow) "E-Hentai Web Sign-In" else "E-Hentai Session & Verify",
        subtitle = if (isLoginFlow) {
            "Sign in on forums.e-hentai.org. Your session is captured automatically once logged in."
        } else {
            "Accept content warnings, verify browser, or sign in to continue."
        },
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        colors = settingsColors,
        modifier = Modifier.testTag("ekentai_verify_sheet")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(CircleShape)
                    .background(settingsColors.buttonContainer)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = appIcon(AppIconRole.VERIFIED),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = hostLabel,
                    color = settingsColors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!isCurrentlyOnLoginPage) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            pageLoadError = null
                            webViewRef?.loadUrl(EKentaiScraper.LOGIN_PAGE_URL)
                        }
                        .testTag("ekentai_verify_login_page_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .background(settingsColors.primaryButtonBg)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Login Page",
                            color = settingsColors.primaryButtonText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        pageLoadError = null
                        webViewRef?.reload()
                    }
                    .testTag("ekentai_verify_reload_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(settingsColors.buttonContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.REFRESH),
                        contentDescription = "Reload page",
                        tint = settingsColors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(settingsColors.buttonContainer)
        ) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    android.webkit.WebView(ctx).apply {
                        val cm = android.webkit.CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)
                        cm.setCookie(EKentaiScraper.BASE_URL, "nw=1; Path=/; Domain=.e-hentai.org; Secure")
                        cm.setCookie(EKentaiScraper.FORUMS_URL, "nw=1; Path=/; Domain=.e-hentai.org; Secure")
                        cm.flush()

                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        EKentaiScraper.sanitizeWebViewUserAgent(settings.userAgentString)?.let { clean ->
                            settings.userAgentString = clean
                        }
                        setOnTouchListener { v, _ ->
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            false
                        }
                        webChromeClient = android.webkit.WebChromeClient()
                        webViewClient = object : android.webkit.WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: android.webkit.WebView?,
                                request: android.webkit.WebResourceRequest?
                            ): Boolean {
                                if (isDisposed) return true
                                val nextUrl = request?.url?.toString().orEmpty()
                                if (nextUrl.startsWith("http://") || nextUrl.startsWith("https://")) {
                                    if (request?.isForMainFrame != false) {
                                        currentPageUrl = nextUrl
                                        pageLoadError = null
                                    }
                                    return false
                                }
                                return true
                            }

                            override fun doUpdateVisitedHistory(
                                view: android.webkit.WebView?,
                                url: String?,
                                isReload: Boolean
                            ) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                if (isDisposed || view == null || url.isNullOrBlank() || url == "about:blank") return
                                currentPageUrl = url
                                val loggedInNow = EKentaiScraper.saveWebViewSession(url, view.settings.userAgentString)
                                if (isLoginFlow && loggedInNow && !autoCompleted && !url.contains("CODE=00", ignoreCase = true)) {
                                    autoCompleted = true
                                    latestOnVerified()
                                }
                            }

                            override fun onPageFinished(view: android.webkit.WebView?, url: String?) {
                                if (isDisposed || view == null || url.isNullOrBlank() || url == "about:blank") return
                                hasFirstPageLoaded = true
                                currentPageUrl = url
                                runCatching { android.webkit.CookieManager.getInstance().flush() }
                                val loggedInNow = EKentaiScraper.saveWebViewSession(url, view.settings.userAgentString)
                                if (isLoginFlow && loggedInNow && !autoCompleted) {
                                    autoCompleted = true
                                    latestOnVerified()
                                }
                            }

                            override fun onReceivedError(
                                view: android.webkit.WebView?,
                                request: android.webkit.WebResourceRequest?,
                                error: android.webkit.WebResourceError?
                            ) {
                                super.onReceivedError(view, request, error)
                                if (isDisposed || request?.isForMainFrame != true) return
                                hasFirstPageLoaded = true
                                pageLoadError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                    ?: "Failed to load verification page"
                            }
                        }
                        val headers = mapOf(
                            "Referer" to if (isLoginFlow) {
                                "${EKentaiScraper.FORUMS_URL}/index.php"
                            } else {
                                "${EKentaiScraper.BASE_URL}/"
                            }
                        )
                        loadUrl(targetUrl, headers)
                        webViewRef = this
                    }
                },
                onRelease = { wv ->
                    isDisposed = true
                    runCatching {
                        wv.stopLoading()
                        wv.webChromeClient = null
                        wv.webViewClient = android.webkit.WebViewClient()
                        wv.setOnTouchListener(null)
                        wv.clearHistory()
                        wv.removeAllViews()
                        wv.destroy()
                    }
                    webViewRef = null
                },
                modifier = Modifier.fillMaxSize()
            )

            if (!hasFirstPageLoaded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(settingsColors.buttonContainer.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = accent,
                        strokeWidth = 2.5.dp
                    )
                }
            } else if (pageLoadError != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(settingsColors.cardContainer.copy(alpha = 0.94f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = pageLoadError.orEmpty(),
                        color = settingsColors.textPrimary,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        SettingsBottomSheetActionRow(
            secondaryLabel = "Cancel",
            onSecondaryClick = onDismissRequest,
            primaryLabel = if (isLoginFlow) "Done · Save Session" else "Done · Reload",
            onPrimaryClick = {
                val wv = webViewRef
                EKentaiScraper.saveWebViewSession(
                    url = runCatching { wv?.url }.getOrNull() ?: currentPageUrl,
                    userAgent = runCatching { wv?.settings?.userAgentString }.getOrNull()
                )
                onVerified()
            },
            useAccentPrimary = true,
            secondaryTestTag = "ekentai_verify_cancel_button",
            primaryTestTag = "ekentai_verify_done_button",
            colors = settingsColors
        )
    }
}
