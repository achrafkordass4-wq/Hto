package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.network.EKentaiGalleryItem
import com.example.network.EKentaiScraper
import com.example.ui.MainViewModel
import com.example.ui.components.AppMotion
import com.example.ui.components.EKentaiAccountBottomSheet
import com.example.ui.components.EKentaiAccountSectionCard
import com.example.ui.components.EKentaiFavoritePickerBottomSheet
import com.example.ui.components.GroupedCard
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.ScrollToTopButton
import com.example.ui.components.SettingsBottomSheetOptionRow
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsModalBottomSheet
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.TopEdgeGradientBlurOverlay
import com.example.ui.components.handleScreenBack
import com.example.ui.components.rememberLazyGridTopBlurFraction
import com.example.ui.components.rememberRestorableLazyGridState
import com.example.ui.components.rememberSettingsColors
import com.example.ui.components.rememberSharedShimmerPhaseProvider
import com.example.ui.components.rememberTopEdgeBlurHazeState
import com.example.ui.components.scrollToTopAndReset
import com.example.ui.components.topEdgeBlurSource
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class EKentaiSavedSortOption(
    val label: String,
    val iconRole: AppIconRole
) {
    FAVORITED_TIME("Favorited Time", AppIconRole.HEART),
    POSTED_TIME("Posted Time", AppIconRole.CALENDAR),
    TITLE_AZ("Title (A - Z)", AppIconRole.SORT),
    TITLE_ZA("Title (Z - A)", AppIconRole.SORT)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EKentaiSavedScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    val accountSession by viewModel.ekentaiAccountSession.collectAsStateWithLifecycle()
    val accountUiState by viewModel.ekentaiAccountUiState.collectAsStateWithLifecycle()
    val supabaseSyncState by viewModel.supabaseSyncState.collectAsStateWithLifecycle()

    val favorites by viewModel.ekentaiFavorites.collectAsStateWithLifecycle()
    val categories by viewModel.ekentaiFavoriteCategories.collectAsStateWithLifecycle()
    val selectedFavCat by viewModel.ekentaiSelectedFavCat.collectAsStateWithLifecycle()
    val serverSearchQuery by viewModel.ekentaiFavoritesSearchQuery.collectAsStateWithLifecycle()
    val isLoading by viewModel.isEKentaiFavoritesLoading.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isEKentaiFavoritesLoadingMore.collectAsStateWithLifecycle()
    val errorMsg by viewModel.ekentaiFavoritesError.collectAsStateWithLifecycle()
    val canLoadMore by viewModel.ekentaiFavoritesCanLoadMore.collectAsStateWithLifecycle()

    val currentSort by viewModel.ekentaiSavedSortOption.collectAsStateWithLifecycle()
    val readingProgress by viewModel.ekentaiReadingProgress.collectAsStateWithLifecycle()

    var searchQuery by rememberSaveable { mutableStateOf(serverSearchQuery) }
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showVerifySheet by remember { mutableStateOf(false) }
    var showWebLoginSheet by remember { mutableStateOf(false) }
    var isManualRefreshing by remember { mutableStateOf(false) }
    var quickActionItem by remember { mutableStateOf<EKentaiGalleryItem?>(null) }
    var favoritePickerItem by remember { mutableStateOf<EKentaiGalleryItem?>(null) }

    LaunchedEffect(accountSession.isLoggedIn) {
        if (!accountSession.isLoggedIn) {
            if (searchQuery.isNotEmpty()) {
                searchQuery = ""
                isSearchExpanded = false
            }
        } else if (favorites.isEmpty() && !isLoading) {
            viewModel.loadEKentaiFavorites(forceRefresh = false)
        }
    }

    LaunchedEffect(serverSearchQuery) {
        if (searchQuery.trim() != serverSearchQuery) {
            searchQuery = serverSearchQuery
            if (serverSearchQuery.isEmpty()) {
                isSearchExpanded = false
            }
        }
    }

    LaunchedEffect(isManualRefreshing, isLoading) {
        if (isManualRefreshing && !isLoading) {
            isManualRefreshing = false
        }
    }

    LaunchedEffect(searchQuery, accountSession.isLoggedIn) {
        if (!accountSession.isLoggedIn) return@LaunchedEffect
        val trimmed = searchQuery.trim()
        if (trimmed == serverSearchQuery) return@LaunchedEffect
        delay(450L)
        viewModel.setEKentaiFavoritesSearchQuery(trimmed)
    }

    val filteredItems = remember(favorites, searchQuery, currentSort) {
        val q = searchQuery.trim().lowercase()
        val searched = if (q.isEmpty()) {
            favorites
        } else {
            favorites.filter {
                it.title.lowercase().contains(q) ||
                    it.category.lowercase().contains(q) ||
                    it.uploader.lowercase().contains(q) ||
                    it.favNote.lowercase().contains(q)
            }
        }
        when (currentSort) {
            EKentaiSavedSortOption.TITLE_AZ -> searched.sortedBy { it.title.lowercase() }
            EKentaiSavedSortOption.TITLE_ZA -> searched.sortedByDescending { it.title.lowercase() }
            EKentaiSavedSortOption.FAVORITED_TIME,
            EKentaiSavedSortOption.POSTED_TIME -> searched
        }
    }

    val headerSubtitle = remember(accountSession, filteredItems.size, selectedFavCat, categories, currentSort) {
        if (!accountSession.isLoggedIn) {
            "Sign in with E-Hentai account"
        } else {
            val activeCatName = selectedFavCat?.let { idx ->
                categories.firstOrNull { it.index == idx }?.name ?: "Favorites $idx"
            }
            val countLabel = "${filteredItems.size} ${if (filteredItems.size == 1) "favorite" else "favorites"}"
            buildString {
                if (activeCatName != null) {
                    append(activeCatName)
                    append(" • ")
                }
                append(countLabel)
                if (currentSort != EKentaiSavedSortOption.FAVORITED_TIME) {
                    append(" • ${currentSort.label}")
                }
            }
        }
    }

    val scrollKey = remember(currentSort, selectedFavCat) {
        "ekentai_favorites_grid_${selectedFavCat ?: "all"}_${currentSort.name}"
    }
    val gridState = rememberRestorableLazyGridState(
        scrollKey = scrollKey,
        viewModel = viewModel,
        itemCount = filteredItems.size,
        isLoading = isLoading,
        resetKey = scrollKey
    )

    val shouldLoadMore by remember(
        gridState,
        filteredItems.size,
        canLoadMore,
        isLoading,
        isLoadingMore
    ) {
        derivedStateOf {
            if (!canLoadMore || isLoading || isLoadingMore || filteredItems.isEmpty()) {
                false
            } else {
                val totalItems = gridState.layoutInfo.totalItemsCount
                val lastVisibleIndex = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                totalItems > 0 && lastVisibleIndex >= totalItems - 6
            }
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            viewModel.loadMoreEKentaiFavorites()
        }
    }

    val showScrollToTop by remember(gridState) {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 2 ||
                (gridState.firstVisibleItemIndex > 0 && gridState.firstVisibleItemScrollOffset > 80)
        }
    }

    LaunchedEffect(gridState.isScrollInProgress) {
        if (gridState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }

    SafeScreenBackHandler {
        when {
            showWebLoginSheet -> showWebLoginSheet = false
            showVerifySheet -> showVerifySheet = false
            showAccountSheet -> showAccountSheet = false
            favoritePickerItem != null -> favoritePickerItem = null
            else -> handleScreenBack(
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                onClearSearch = { searchQuery = "" },
                onCollapseSearch = {
                    isSearchExpanded = false
                    focusManager.clearFocus()
                },
                clearSearchOnHeaderBack = false,
                onExitScreen = onBack
            )
        }
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("ekentai_saved_screen"),
        containerColor = settingsColors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KanimeSettingsTopBar(
                title = "Favorites",
                subtitle = headerSubtitle,
                statusBarTopPadding = statusBarTopPadding,
                isSortActive = currentSort != EKentaiSavedSortOption.FAVORITED_TIME,
                isSearchExpanded = isSearchExpanded,
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                onBack = {
                    handleScreenBack(
                        isSearchExpanded = isSearchExpanded,
                        searchQuery = searchQuery,
                        onClearSearch = { searchQuery = "" },
                        onCollapseSearch = {
                            isSearchExpanded = false
                            focusManager.clearFocus()
                        },
                        clearSearchOnHeaderBack = true,
                        onExitScreen = onBack
                    )
                },
                onOpenSort = { showSortSheet = true },
                onToggleSearch = {
                    if (isSearchExpanded) {
                        isSearchExpanded = false
                        searchQuery = ""
                        focusManager.clearFocus()
                    } else {
                        isSearchExpanded = true
                    }
                },
                searchPlaceholder = "Search favorites & notes...",
                sortButtonTestTag = "ekentai_saved_sort_button",
                searchButtonTestTag = "ekentai_saved_search_button",
                searchInputTestTag = "ekentai_saved_search_input",
                clearSearchTestTag = "ekentai_saved_search_clear",
                colors = settingsColors,
                accent = accent
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = paddingValues.calculateTopPadding())
        ) {
            if (!accountSession.isLoggedIn) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .padding(bottom = navBottomPadding + 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    EKentaiAccountSectionCard(
                        session = accountSession,
                        uiState = accountUiState,
                        isSupabaseAuthenticated = supabaseSyncState.isAuthenticated,
                        onSignIn = { u, p -> viewModel.signInEKentai(u, p) },
                        onSignInWithCookies = { raw -> viewModel.signInEKentaiWithCookies(raw) },
                        onSignOut = { viewModel.signOutEKentai() },
                        onClearStatus = { viewModel.clearEKentaiAccountStatus() },
                        onOpenWebsiteFallback = { showWebLoginSheet = true },
                        colors = settingsColors
                    )
                }
            } else {
                val favCatRowState = rememberLazyListState()
                LazyRow(
                    state = favCatRowState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .manhwaElasticOverscroll(
                            scrollableState = favCatRowState,
                            isHorizontal = true
                        )
                        .testTag("ekentai_fav_categories_row"),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "fav_account_pill") {
                        val accountInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .manhwaPressSpring(interactionSource = accountInteraction, pressedScale = 0.94f)
                                .clip(CircleShape)
                                .background(settingsColors.buttonContainer)
                                .clickable(
                                    interactionSource = accountInteraction,
                                    indication = androidx.compose.foundation.LocalIndication.current,
                                    role = Role.Button
                                ) { showAccountSheet = true }
                                .padding(horizontal = 12.dp)
                                .testTag("ekentai_favorites_account_chip"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = appIcon(AppIconRole.ACTOR),
                                contentDescription = "E-Hentai Account",
                                tint = settingsColors.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = accountSession.username.ifBlank { "Account" },
                                color = settingsColors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    item(key = "fav_cat_all") {
                        val isSelected = selectedFavCat == null
                        val allInteraction = remember { MutableInteractionSource() }
                        val allBg by animateColorAsState(
                            targetValue = if (isSelected) accent else settingsColors.buttonContainer,
                            animationSpec = AppMotion.DefaultColorSpec,
                            label = "ekentai_fav_all_bg"
                        )
                        val allFg by animateColorAsState(
                            targetValue = if (isSelected) Color.White else settingsColors.textPrimary,
                            animationSpec = AppMotion.DefaultColorSpec,
                            label = "ekentai_fav_all_fg"
                        )
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .manhwaPressSpring(interactionSource = allInteraction, pressedScale = 0.94f)
                                .clip(CircleShape)
                                .background(allBg)
                                .clickable(
                                    interactionSource = allInteraction,
                                    indication = androidx.compose.foundation.LocalIndication.current,
                                    role = Role.Button
                                ) { viewModel.selectEKentaiFavCat(null) }
                                .padding(horizontal = 13.dp)
                                .testTag("ekentai_fav_filter_all"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "All",
                                color = allFg,
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }

                    items(
                        items = categories,
                        key = { "fav_cat_${it.index}" }
                    ) { category ->
                        val isSelected = selectedFavCat == category.index
                        val catColor = Color(category.colorHex)
                        val catInteraction = remember { MutableInteractionSource() }
                        val pillBg by animateColorAsState(
                            targetValue = if (isSelected) catColor else settingsColors.buttonContainer,
                            animationSpec = AppMotion.DefaultColorSpec,
                            label = "ekentai_fav_cat_bg"
                        )
                        val pillFg by animateColorAsState(
                            targetValue = if (isSelected) Color.White else settingsColors.textPrimary,
                            animationSpec = AppMotion.DefaultColorSpec,
                            label = "ekentai_fav_cat_fg"
                        )
                        Row(
                            modifier = Modifier
                                .height(36.dp)
                                .manhwaPressSpring(interactionSource = catInteraction, pressedScale = 0.94f)
                                .animateContentSize(
                                    animationSpec = spring(
                                        dampingRatio = 0.78f,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                                .clip(CircleShape)
                                .background(pillBg)
                                .clickable(
                                    interactionSource = catInteraction,
                                    indication = androidx.compose.foundation.LocalIndication.current,
                                    role = Role.Button
                                ) {
                                    viewModel.selectEKentaiFavCat(category.index)
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("ekentai_fav_filter_cat_${category.index}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color.White else catColor)
                                    .border(
                                        width = 0.5.dp,
                                        color = Color.Black.copy(alpha = 0.18f),
                                        shape = CircleShape
                                    )
                            )
                            val labelText = buildString {
                                append(category.name)
                                category.count?.let { append(" ($it)") }
                            }
                            Text(
                                text = labelText,
                                color = pillFg,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val pullRefreshState = rememberPullToRefreshState()
                PullToRefreshBox(
                    state = pullRefreshState,
                    isRefreshing = isManualRefreshing,
                    onRefresh = {
                        isManualRefreshing = true
                        viewModel.loadEKentaiFavorites(forceRefresh = true)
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
                        val columns = when {
                            maxWidth >= 760.dp -> 5
                            maxWidth >= 520.dp -> 4
                            else -> 3
                        }
                        val sharedShimmerProvider = rememberSharedShimmerPhaseProvider(
                            active = (isLoading && filteredItems.isEmpty()) || isLoadingMore
                        )
                        val phaseProvider: () -> Float = remember(sharedShimmerProvider) {
                            { sharedShimmerProvider?.invoke() ?: 0f }
                        }

                        val feedHazeState = rememberTopEdgeBlurHazeState()
                        val topBlurFraction = rememberLazyGridTopBlurFraction(
                            gridState = gridState,
                            enabled = filteredItems.isNotEmpty()
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .topEdgeBlurSource(feedHazeState)
                        ) {
                        when {
                            isLoading && filteredItems.isEmpty() -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(columns),
                                    userScrollEnabled = false,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("ekentai_favorites_skeleton_grid"),
                                    contentPadding = PaddingValues(
                                        start = 12.dp,
                                        end = 12.dp,
                                        top = 6.dp,
                                        bottom = 28.dp + navBottomPadding
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(12, key = { "fav_skel_$it" }) { idx ->
                                        EKentaiPosterCardSkeleton(
                                            modifier = Modifier.fillMaxWidth(),
                                            cardIndex = idx,
                                            phaseProvider = phaseProvider,
                                            staggerIndex = idx
                                        )
                                    }
                                }
                            }

                            errorMsg != null && filteredItems.isEmpty() -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    EKentaiErrorActionBanner(
                                        errorMessage = errorMsg.orEmpty(),
                                        onRetry = { viewModel.loadEKentaiFavorites(forceRefresh = true) },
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
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("ekentai_favorites_error_banner")
                                    )

                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(columns),
                                        userScrollEnabled = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .testTag("ekentai_favorites_failed_grid"),
                                        contentPadding = PaddingValues(
                                            start = 12.dp,
                                            end = 12.dp,
                                            top = 6.dp,
                                            bottom = 28.dp + navBottomPadding
                                        ),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        items(6, key = { "fav_failed_$it" }) { idx ->
                                            EKentaiFailedPlaceholderCard(
                                                feedLabel = "Favorites",
                                                onClick = { viewModel.loadEKentaiFavorites(forceRefresh = true) },
                                                cardIndex = idx,
                                                errorMessage = errorMsg,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }

                            filteredItems.isEmpty() -> {
                                DirectoryEmptyStateCard(
                                    icon = appIcon(AppIconRole.HEART),
                                    title = if (searchQuery.isNotBlank()) "No Matching Favorites" else "No Favorites in This Category",
                                    subtitle = if (searchQuery.isNotBlank()) {
                                        "No favorites matched \"$searchQuery\"."
                                    } else {
                                        "Tap the heart icon on any gallery to add it to your E-Hentai Favorites."
                                    },
                                    actionLabel = when {
                                        searchQuery.isNotBlank() -> "Clear Search"
                                        selectedFavCat != null -> "Show All Categories"
                                        else -> "Refresh"
                                    },
                                    onActionClick = {
                                        when {
                                            searchQuery.isNotBlank() -> {
                                                searchQuery = ""
                                                viewModel.setEKentaiFavoritesSearchQuery("")
                                            }
                                            selectedFavCat != null -> viewModel.selectEKentaiFavCat(null)
                                            else -> viewModel.loadEKentaiFavorites(forceRefresh = true)
                                        }
                                    },
                                    colors = settingsColors,
                                    modifier = Modifier.fillMaxSize()
                                )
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
                                        .testTag("ekentai_saved_grid"),
                                    contentPadding = PaddingValues(
                                        start = 12.dp,
                                        end = 12.dp,
                                        top = 6.dp,
                                        bottom = 28.dp + navBottomPadding
                                    ),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "saved_header") {
                                        val activeCatName = selectedFavCat?.let { idx ->
                                            categories.firstOrNull { it.index == idx }?.name ?: "Favorites $idx"
                                        } ?: "All Categories"
                                        SettingsSectionHeader(text = "$activeCatName (${filteredItems.size})")
                                    }

                                    itemsIndexed(
                                        items = filteredItems,
                                        key = { _, it -> EKentaiScraper.normalizeGalleryKey(it) }
                                    ) { idx, item ->
                                        val key = remember(item) { EKentaiScraper.normalizeGalleryKey(item) }
                                        EKentaiCleanPosterCard(
                                            item = item,
                                            isSaved = true,
                                            favCat = item.favCat,
                                            favNote = item.favNote,
                                            lastReadPage = readingProgress[key],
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
                                            key = "fav_loading_more_banner",
                                            span = { GridItemSpan(maxLineSpan) }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 6.dp),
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
                                                    text = "Loading more favorites...",
                                                    color = palette.textSecondary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                        items(columns * 2, key = { "fav_more_skel_$it" }) { idx ->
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
                            backgroundColor = settingsColors.background,
                            scrollFractionProvider = topBlurFraction,
                            hazeState = feedHazeState,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .testTag("ekentai_saved_top_gradient_blur")
                        )

                        ScrollToTopButton(
                            visible = showScrollToTop,
                            onClick = {
                                coroutineScope.launch {
                                    gridState.scrollToTopAndReset(scrollKey, viewModel)
                                }
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 18.dp + navBottomPadding)
                        )
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        SettingsModalBottomSheet(
            title = "Sort Favorites",
            onDismissRequest = { showSortSheet = false },
            sheetState = sheetState,
            colors = settingsColors,
            modifier = Modifier.testTag("ekentai_saved_sort_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                GroupedCard(colors = settingsColors) {
                    EKentaiSavedSortOption.entries.forEachIndexed { idx, option ->
                        if (idx > 0) SettingsDivider(colors = settingsColors)
                        SettingsBottomSheetOptionRow(
                            title = option.label,
                            iconRole = option.iconRole,
                            selected = currentSort == option,
                            colors = settingsColors,
                            onClick = {
                                showSortSheet = false
                                viewModel.setEKentaiSavedSortOption(option)
                            }
                        )
                    }
                }
            }
        }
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

    quickActionItem?.let { target ->
        EKentaiQuickActionsBottomSheet(
            item = target,
            isSaved = true,
            onOpenGallery = {
                quickActionItem = null
                viewModel.openEKentaiGallery(target)
            },
            onStartReading = {
                quickActionItem = null
                val resumePage = viewModel.getEKentaiLastReadPage(target.gid, target.token)
                viewModel.openEKentaiReader(target, initialPageIndex = resumePage)
            },
            onDownload = {
                quickActionItem = null
                viewModel.downloadEKentaiGallery(target)
                Toast.makeText(context, "Queued ${target.title}", Toast.LENGTH_SHORT).show()
            },
            onToggleSave = {
                quickActionItem = null
                favoritePickerItem = target
            },
            onDismissRequest = { quickActionItem = null }
        )
    }

    favoritePickerItem?.let { target ->
        EKentaiFavoritePickerBottomSheet(
            item = target,
            categories = categories,
            isCurrentlyFavorited = true,
            onFetchPopupState = { gid, token -> viewModel.fetchEKentaiFavoritePopupState(gid, token) },
            onSaveFavorite = { favCat, note ->
                viewModel.saveEKentaiFavorite(target, favCat, note).also { res ->
                    if (res.isSuccess) {
                        Toast.makeText(context, "Favorite updated", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onRemoveFavorite = {
                viewModel.removeEKentaiFavorite(target).also { res ->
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

    if (showWebLoginSheet) {
        EKentaiVerifySheet(
            targetUrl = EKentaiScraper.LOGIN_PAGE_URL,
            isLoginFlow = true,
            onVerified = {
                showWebLoginSheet = false
                viewModel.onEKentaiBrowserFallbackVerified()
            },
            onDismissRequest = { showWebLoginSheet = false }
        )
    }

    if (showVerifySheet) {
        val targetUrl = if (!accountSession.isLoggedIn) {
            EKentaiScraper.LOGIN_PAGE_URL
        } else {
            EKentaiScraper.buildFavoritesUrl(
                favCat = selectedFavCat,
                query = serverSearchQuery
            )
        }
        EKentaiVerifySheet(
            targetUrl = targetUrl,
            isLoginFlow = !accountSession.isLoggedIn,
            onVerified = {
                showVerifySheet = false
                viewModel.onEKentaiBrowserFallbackVerified()
            },
            onDismissRequest = { showVerifySheet = false }
        )
    }
}
