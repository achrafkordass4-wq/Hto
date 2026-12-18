package com.example.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.TestDefaults
import com.example.network.StashDbApiService
import com.example.network.StashScene
import com.example.network.StashSceneSortMode
import com.example.ui.MainViewModel
import com.example.ui.ScreenState
import com.example.ui.components.AppMotion
import com.example.ui.components.AppTophead
import com.example.ui.components.GroupedCard
import com.example.ui.components.NavIconType
import com.example.ui.components.SettingsBottomSheetOptionRow
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsModalBottomSheet
import com.example.ui.components.rememberSettingsColors
import com.example.ui.components.rememberSharedShimmerPhaseProvider
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalVaultPalette
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Displays scenes matching a selected StashDB or JAVStash tag in a 2-column grid
 * with sorting, release/studio filtering, local filter search, and infinite scroll pagination.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagScenesScreen(
    viewModel: MainViewModel,
    tagName: String,
    initialTagId: String? = null,
    isJavStash: Boolean = false,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val accent = LocalAccentColor.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()

    val cleanTagName = remember(tagName) { tagName.trim().ifBlank { "Tag" } }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hideJavCompilations by viewModel.hideJavCompilations.collectAsStateWithLifecycle()
    val hideJavVr by viewModel.hideJavVr.collectAsStateWithLifecycle()

    val effectiveHideCompilations = isJavStash && hideJavCompilations
    val effectiveHideStashCompilations = !isJavStash && settings.hideStashCompilations
    val effectiveHideVr = isJavStash && hideJavVr
    val effectiveHideUpcoming = settings.hideUpcomingJavScenes
    val currentStudioFilterSignature = remember(
        settings.enableStudioFilter,
        settings.blockedStudioNames,
        settings.blockedStudioIds
    ) {
        viewModel.buildStudioFilterSignature(settings)
    }

    val screenKey = remember(cleanTagName, isJavStash) {
        "tag_${if (isJavStash) "jav" else "stash"}_${cleanTagName.lowercase()}"
    }
    val scrollKey = remember(screenKey) { "tag_scenes_grid_$screenKey" }

    val initialCache = remember(screenKey) { viewModel.getTagScreenCache(screenKey) }

    var resolvedTagId by remember(screenKey) {
        mutableStateOf(
            initialCache?.resolvedTagId?.takeIf { it.isNotBlank() }
                ?: initialTagId?.trim()?.takeIf { it.isNotBlank() }
                ?: StashDbApiService.getCachedTagId(cleanTagName, isJavStash).orEmpty()
        )
    }
    var currentSort by rememberSaveable(screenKey) {
        mutableStateOf(initialCache?.sortMode ?: viewModel.getTagPreferredSortMode(screenKey))
    }
    var showSortMenu by remember(screenKey) { mutableStateOf(false) }

    var localFilterQuery by rememberSaveable(screenKey) { mutableStateOf("") }
    var isFilterExpanded by rememberSaveable(screenKey) { mutableStateOf(localFilterQuery.isNotEmpty()) }

    var rawScenes by remember(screenKey) {
        mutableStateOf(initialCache?.let { it.rawScenes.ifEmpty { it.scenes } } ?: emptyList())
    }
    var scenes by remember(screenKey) {
        mutableStateOf(
            (initialCache?.scenes ?: emptyList()).filterNot { scene ->
                viewModel.isStudioBlocked(scene.studioId, scene.studioName, settings) ||
                    viewModel.isStudioBlocked(scene.parentStudioId, scene.parentStudioName, settings) ||
                    (effectiveHideStashCompilations && StashDbApiService.isStashDbCompilationTitleScene(scene))
            }
        )
    }
    var totalCount by remember(screenKey) { mutableIntStateOf(initialCache?.totalCount ?: 0) }
    var isLoading by remember(screenKey) {
        mutableStateOf(initialCache == null || (!initialCache.hasLoadedSuccessfully && scenes.isEmpty()))
    }
    var isLoadingMore by remember(screenKey) { mutableStateOf(false) }
    var isFetchingPage by remember(screenKey) { mutableStateOf(false) }
    var activeLoadJob by remember(screenKey) { mutableStateOf<Job?>(null) }
    var activeRequestToken by remember(screenKey) { mutableIntStateOf(0) }
    var currentPage by remember(screenKey) { mutableIntStateOf(initialCache?.currentPage ?: 1) }
    var canLoadMore by remember(screenKey) { mutableStateOf(initialCache?.canLoadMore ?: false) }
    var errorMessage by remember(screenKey) { mutableStateOf<String?>(null) }

    DisposableEffect(screenKey) {
        onDispose {
            activeLoadJob?.cancel()
            activeLoadJob = null
        }
    }

    com.example.ui.components.SafeScreenBackHandler {
        com.example.ui.components.handleScreenBack(
            hasActiveOverlay = false,
            onDismissOverlay = {},
            isSearchExpanded = isFilterExpanded,
            searchQuery = localFilterQuery,
            onClearSearch = { localFilterQuery = "" },
            onCollapseSearch = { isFilterExpanded = false },
            clearSearchOnHeaderBack = false,
            onExitScreen = onBack
        )
    }

    var lastRequestedNextPage by remember(
        screenKey,
        currentSort,
        settings.blockMalePerformers,
        effectiveHideCompilations,
        effectiveHideStashCompilations,
        effectiveHideVr,
        effectiveHideUpcoming,
        currentStudioFilterSignature
    ) {
        mutableIntStateOf(viewModel.getTagScreenCache(screenKey)?.currentPage ?: 1)
    }

    suspend fun loadPage(startPage: Int, append: Boolean, requestToken: Int) {
        val apiKey = if (isJavStash) {
            settings.javstashApiKey.ifBlank { TestDefaults.JAVSTASH_KEY }
        } else {
            settings.stashDbApiKey.ifBlank { TestDefaults.STASHDB_KEY }
        }
        var appendFailed = false
        isFetchingPage = true
        if (append) {
            isLoadingMore = true
        } else {
            isLoading = true
            errorMessage = null
            lastRequestedNextPage = 1
        }

        try {
            var targetTagId = resolvedTagId
            if (targetTagId.isBlank()) {
                val idRes = StashDbApiService.resolveTagIdByName(
                    tagName = cleanTagName,
                    apiKey = apiKey,
                    isJavStash = isJavStash
                )
                currentCoroutineContext().ensureActive()
                if (requestToken != activeRequestToken) return
                if (idRes.isFailure) {
                    if (!append) {
                        scenes = emptyList()
                        canLoadMore = false
                        errorMessage = idRes.exceptionOrNull()?.message ?: "Failed to resolve tag \"$cleanTagName\""
                    } else {
                        appendFailed = true
                    }
                    return
                }
                targetTagId = idRes.getOrNull().orEmpty()
                if (targetTagId.isNotBlank()) {
                    resolvedTagId = targetTagId
                }
            }

            if (targetTagId.isNotBlank()) {
                var pageToFetch = startPage
                var accumulatedRawScenes = if (append) rawScenes else emptyList()
                var accumulatedScenes = if (append) scenes else emptyList()
                var extraPagesFetched = 0
                val hasStudioFilter = settings.enableStudioFilter &&
                    (settings.blockedStudioNames.isNotEmpty() || settings.blockedStudioIds.isNotEmpty())
                val maxExtraAutoPages = if (
                    effectiveHideCompilations ||
                    effectiveHideStashCompilations ||
                    effectiveHideVr ||
                    effectiveHideUpcoming ||
                    hasStudioFilter
                ) 1 else 0

                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (requestToken != activeRequestToken) return

                    val res = StashDbApiService.queryTagScenes(
                        tagName = cleanTagName,
                        tagId = targetTagId,
                        apiKey = apiKey,
                        page = pageToFetch,
                        perPage = 24,
                        blockMalePerformers = settings.blockMalePerformers,
                        sortMode = currentSort,
                        isJavStash = isJavStash,
                        hideCompilations = effectiveHideCompilations,
                        hideVr = effectiveHideVr
                    )
                    currentCoroutineContext().ensureActive()
                    if (requestToken != activeRequestToken) return

                    val queryResult = res.getOrNull()
                    if (queryResult != null) {
                        val rawFetched = queryResult.scenes
                        val fetched = rawFetched.filterNot { scene ->
                            viewModel.isStudioBlocked(scene.studioId, scene.studioName, settings) ||
                                viewModel.isStudioBlocked(scene.parentStudioId, scene.parentStudioName, settings) ||
                                (effectiveHideStashCompilations && StashDbApiService.isStashDbCompilationTitleScene(scene))
                        }
                        val beforeIds = if (append || extraPagesFetched > 0) {
                            accumulatedScenes.mapTo(HashSet(accumulatedScenes.size)) { it.id }
                        } else {
                            emptySet()
                        }
                        val newlyAddedScenes = if (beforeIds.isEmpty()) fetched else fetched.filter { it.id !in beforeIds }
                        accumulatedRawScenes = if (append || extraPagesFetched > 0) {
                            (accumulatedRawScenes + rawFetched).distinctBy { it.id }
                        } else {
                            rawFetched
                        }
                        accumulatedScenes = if (append || extraPagesFetched > 0) {
                            (accumulatedScenes + fetched).distinctBy { it.id }
                        } else {
                            fetched
                        }
                        val rawSize = queryResult.rawFetchedCount
                        val updatedCanLoadMore = rawSize > 0 &&
                            (pageToFetch * 24 < queryResult.count || rawSize >= 24)
                        rawScenes = accumulatedRawScenes
                        scenes = accumulatedScenes
                        totalCount = queryResult.count
                        currentPage = pageToFetch
                        lastRequestedNextPage = pageToFetch
                        canLoadMore = updatedCanLoadMore
                        val storedRawScenes = if (accumulatedScenes.size == accumulatedRawScenes.size) {
                            emptyList()
                        } else {
                            accumulatedRawScenes
                        }
                        viewModel.putTagScreenCache(
                            screenKey,
                            MainViewModel.TagScreenCacheEntry(
                                resolvedTagId = targetTagId,
                                scenes = accumulatedScenes,
                                rawScenes = storedRawScenes,
                                totalCount = queryResult.count,
                                currentPage = pageToFetch,
                                canLoadMore = updatedCanLoadMore,
                                sortMode = currentSort,
                                blockMalePerformers = settings.blockMalePerformers,
                                hideCompilations = effectiveHideCompilations,
                                hideStashCompilations = effectiveHideStashCompilations,
                                hideVr = effectiveHideVr,
                                hideUpcoming = effectiveHideUpcoming,
                                studioFilterSignature = currentStudioFilterSignature,
                                isJavStash = isJavStash,
                                hasLoadedSuccessfully = true
                            )
                        )

                        val visibleAccumulatedCount = accumulatedScenes.count { scene ->
                            val matchesComp = !effectiveHideCompilations || !StashDbApiService.isCompilationScene(scene)
                            val matchesStashComp = !effectiveHideStashCompilations || !StashDbApiService.isStashDbCompilationTitleScene(scene)
                            val matchesVr = !effectiveHideVr || !StashDbApiService.isVrScene(scene)
                            val matchesUpcoming = !effectiveHideUpcoming || !com.example.data.util.SceneReleasePolicy.isUpcomingScene(scene)
                            matchesComp && matchesStashComp && matchesVr && matchesUpcoming
                        }

                        val shouldAutoFetchMore = (
                            effectiveHideCompilations ||
                                effectiveHideStashCompilations ||
                                effectiveHideVr ||
                                effectiveHideUpcoming ||
                                hasStudioFilter
                            ) &&
                            updatedCanLoadMore &&
                            extraPagesFetched < maxExtraAutoPages &&
                            ((!append && visibleAccumulatedCount < 10) || (append && newlyAddedScenes.isEmpty()))

                        if (shouldAutoFetchMore) {
                            extraPagesFetched++
                            pageToFetch++
                        } else {
                            break
                        }
                    } else {
                        if (append) {
                            appendFailed = true
                        } else if (extraPagesFetched == 0) {
                            errorMessage = res.exceptionOrNull()?.message ?: "Failed to load tag scenes"
                            scenes = emptyList()
                            canLoadMore = false
                        }
                        break
                    }
                }
            } else {
                if (!append) {
                    scenes = emptyList()
                    totalCount = 0
                    canLoadMore = false
                    errorMessage = if (isJavStash) {
                        "Tag \"$cleanTagName\" not found on JAVStash"
                    } else {
                        "Tag \"$cleanTagName\" not found on StashDB"
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (append) {
                appendFailed = true
            } else if (requestToken == activeRequestToken) {
                errorMessage = e.message ?: "Failed to load tag scenes"
            }
        } finally {
            if (requestToken == activeRequestToken) {
                if (!appendFailed && lastRequestedNextPage > currentPage) {
                    lastRequestedNextPage = currentPage
                }
                isLoading = false
                isLoadingMore = false
                isFetchingPage = false
            }
        }
    }

    fun triggerReload() {
        activeLoadJob?.cancel()
        val token = activeRequestToken + 1
        activeRequestToken = token
        activeLoadJob = coroutineScope.launch {
            loadPage(startPage = 1, append = false, requestToken = token)
        }
    }

    val transitionSettledState = com.example.ui.components.LocalScreenTransitionSettledState.current

    LaunchedEffect(
        screenKey,
        currentSort,
        settings.blockMalePerformers,
        effectiveHideCompilations,
        effectiveHideStashCompilations,
        effectiveHideVr,
        effectiveHideUpcoming,
        currentStudioFilterSignature
    ) {
        val latestCache = viewModel.getTagScreenCache(screenKey)
        val isCacheValid = latestCache != null &&
            (latestCache.hasLoadedSuccessfully || latestCache.scenes.isNotEmpty()) &&
            latestCache.sortMode == currentSort &&
            latestCache.blockMalePerformers == settings.blockMalePerformers &&
            latestCache.hideCompilations == effectiveHideCompilations &&
            latestCache.hideStashCompilations == effectiveHideStashCompilations &&
            latestCache.hideVr == effectiveHideVr &&
            latestCache.hideUpcoming == effectiveHideUpcoming &&
            latestCache.studioFilterSignature == currentStudioFilterSignature

        if (isCacheValid && latestCache != null) {
            activeLoadJob?.cancel()
            activeLoadJob = null
            activeRequestToken++
            isFetchingPage = false
            isLoadingMore = false
            isLoading = false
            errorMessage = null
            rawScenes = latestCache.rawScenes.ifEmpty { latestCache.scenes }
            scenes = latestCache.scenes
            totalCount = latestCache.totalCount
            currentPage = latestCache.currentPage
            lastRequestedNextPage = latestCache.currentPage
            canLoadMore = latestCache.canLoadMore
            if (resolvedTagId.isBlank() && latestCache.resolvedTagId.isNotBlank()) {
                resolvedTagId = latestCache.resolvedTagId
            }
        } else {
            com.example.ui.components.awaitScreenTransitionSettled(transitionSettledState)
            triggerReload()
        }
    }

    val displayedScenes = remember(
        scenes,
        localFilterQuery,
        currentSort,
        settings.blockMalePerformers,
        effectiveHideCompilations,
        effectiveHideStashCompilations,
        effectiveHideVr,
        effectiveHideUpcoming,
        settings.enableStudioFilter,
        settings.blockedStudioNames,
        settings.blockedStudioIds
    ) {
        val q = localFilterQuery.trim()
        val filtered = scenes.filter { scene ->
            val isAllowedStudio = !viewModel.isStudioBlocked(scene.studioId, scene.studioName, settings) &&
                !viewModel.isStudioBlocked(scene.parentStudioId, scene.parentStudioName, settings)
            val matchesComp = !effectiveHideCompilations || !StashDbApiService.isCompilationScene(scene)
            val matchesStashComp = !effectiveHideStashCompilations || !StashDbApiService.isStashDbCompilationTitleScene(scene)
            val matchesVr = !effectiveHideVr || !StashDbApiService.isVrScene(scene)
            val matchesUpcoming = !effectiveHideUpcoming || !com.example.data.util.SceneReleasePolicy.isUpcomingScene(scene)
            val matchesFilter = q.isEmpty() || run {
                val searchablePerformers = if (settings.blockMalePerformers) {
                    scene.femalePerformers
                } else {
                    scene.allPerformers.ifEmpty { scene.femalePerformers }
                }
                scene.title.contains(q, ignoreCase = true) ||
                    (scene.code?.contains(q, ignoreCase = true) == true) ||
                    (scene.studioName?.contains(q, ignoreCase = true) == true) ||
                    searchablePerformers.any { it.name.contains(q, ignoreCase = true) }
            }
            isAllowedStudio && matchesComp && matchesStashComp && matchesVr && matchesUpcoming && matchesFilter
        }
        when (currentSort) {
            StashSceneSortMode.RELEASE_DATE -> com.example.data.util.SceneReleasePolicy.sortWithReleasedFirst(filtered)
            StashSceneSortMode.RELEASE_DATE_ASC -> com.example.data.util.SceneReleasePolicy.sortWithOldestFirst(filtered)
            StashSceneSortMode.TRENDING,
            StashSceneSortMode.POPULARITY -> com.example.data.util.SceneReleasePolicy.demoteUpcomingAfterReleased(filtered)
            else -> filtered
        }
    }

    val currentDisplayedScenes by rememberUpdatedState(displayedScenes)

    val gridState = com.example.ui.components.rememberRestorableLazyGridState(
        scrollKey = scrollKey,
        viewModel = viewModel,
        itemCount = displayedScenes.size,
        isLoading = isLoading,
        isSearchActive = localFilterQuery.isNotBlank(),
        resetKey = listOf(
            currentSort,
            settings.blockMalePerformers,
            effectiveHideCompilations,
            effectiveHideStashCompilations,
            effectiveHideVr,
            effectiveHideUpcoming,
            currentStudioFilterSignature
        )
    )

    LaunchedEffect(gridState.isScrollInProgress) {
        if (gridState.isScrollInProgress) {
            focusManager.clearFocus()
            if (!isFetchingPage && lastRequestedNextPage > currentPage) {
                lastRequestedNextPage = currentPage
            }
        }
    }

    LaunchedEffect(
        gridState,
        screenKey,
        currentSort,
        settings.blockMalePerformers,
        effectiveHideCompilations,
        effectiveHideStashCompilations,
        effectiveHideVr,
        effectiveHideUpcoming,
        currentStudioFilterSignature
    ) {
        snapshotFlow {
            val visibleSceneItems = gridState.layoutInfo.visibleItemsInfo.filter { info ->
                val k = info.key.toString()
                !k.startsWith("tag_more_skel_") &&
                    !k.startsWith("tag_init_skel_") &&
                    !k.startsWith("tag_loading_more_footer_")
            }
            val lastVisibleSceneIdx = visibleSceneItems.maxOfOrNull { it.index } ?: -1
            val count = currentDisplayedScenes.size
            val nextPage = currentPage + 1
            val isNearBottom = !gridState.canScrollForward || lastVisibleSceneIdx >= (count - 8).coerceAtLeast(0)
            val shouldFetchNext = canLoadMore &&
                !isLoading &&
                !isLoadingMore &&
                !isFetchingPage &&
                (count > 0 || scenes.isNotEmpty()) &&
                isNearBottom &&
                lastRequestedNextPage < nextPage
            if (shouldFetchNext) nextPage else null
        }.distinctUntilChanged().collect { nextPageToLoad ->
            if (nextPageToLoad != null && !isFetchingPage && lastRequestedNextPage < nextPageToLoad && activeLoadJob?.isActive != true) {
                lastRequestedNextPage = nextPageToLoad
                val token = activeRequestToken + 1
                activeRequestToken = token
                activeLoadJob = coroutineScope.launch {
                    loadPage(startPage = nextPageToLoad, append = true, requestToken = token)
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            AppTophead(
                title = "#$cleanTagName",
                navIconType = NavIconType.BACK,
                onNavClick = {
                    com.example.ui.components.handleScreenBack(
                        hasActiveOverlay = false,
                        onDismissOverlay = {},
                        isSearchExpanded = isFilterExpanded,
                        searchQuery = localFilterQuery,
                        onClearSearch = { localFilterQuery = "" },
                        onCollapseSearch = { isFilterExpanded = false },
                        clearSearchOnHeaderBack = true,
                        onExitScreen = onBack
                    )
                },
                searchQuery = localFilterQuery,
                onSearchQueryChange = { localFilterQuery = it },
                isSearchExpanded = isFilterExpanded,
                onSearchExpandedChange = { isFilterExpanded = it },
                searchPlaceholder = stringResource(R.string.tag_screen_filter_placeholder),
                searchTestTag = "tag_screen_filter_input",
                onSearchSubmit = { focusManager.clearFocus() },
                enableBackHandler = false,
                showBorder = false,
                actions = {
                    val hasFilterDot = currentSort != StashSceneSortMode.RELEASE_DATE ||
                        effectiveHideCompilations ||
                        effectiveHideVr ||
                        effectiveHideUpcoming
                    com.example.ui.components.HeaderActionIconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier.testTag("tag_screen_sort_button"),
                        overlay = if (hasFilterDot) {
                            { circles ->
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(
                                            x = if (circles) (-8).dp else (-10).dp,
                                            y = if (circles) 8.dp else 10.dp
                                        )
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(palette.textPrimary)
                                )
                            }
                        } else null
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.SORT),
                            contentDescription = "Sort Scenes",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(iconSize)
                        )
                    }

                    com.example.ui.components.TopheadSearchActionButton(
                        isExpanded = isFilterExpanded,
                        onToggle = {
                            if (isFilterExpanded) {
                                isFilterExpanded = false
                                localFilterQuery = ""
                            } else {
                                isFilterExpanded = true
                            }
                        },
                        contentDescription = "Filter Scenes",
                        testTag = "tag_screen_filter_button"
                    )
                }
            )
        }
    ) { paddingValues ->
        val isSkeletonVisible = (isLoading && displayedScenes.isEmpty()) || isLoadingMore
        val sharedShimmerProvider = rememberSharedShimmerPhaseProvider(active = isSkeletonVisible)
        val visualState = when {
            isLoading && displayedScenes.isEmpty() -> 0
            displayedScenes.isEmpty() -> 1
            else -> 2
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Crossfade(
                targetState = visualState,
                animationSpec = AppMotion.DefaultFloatSpec,
                label = "tag_scenes_body_fade",
                modifier = Modifier.fillMaxSize()
            ) { stateCode ->
                when (stateCode) {
                    0 -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            userScrollEnabled = false,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("tag_scenes_skeleton_grid"),
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 120.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            items(10, key = { "tag_init_skel_$it" }) { idx ->
                                CompactCatalogLinkCardSkeleton(
                                    isJavStash = isJavStash,
                                    phaseProvider = sharedShimmerProvider,
                                    cardIndex = idx,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tag_init_skel_card_$idx")
                                )
                            }
                        }
                    }

                    1 -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (localFilterQuery.isNotBlank()) {
                                        stringResource(R.string.tag_screen_empty_filtered, localFilterQuery)
                                    } else {
                                        errorMessage ?: stringResource(R.string.tag_screen_empty, cleanTagName)
                                    },
                                    color = palette.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                                if (localFilterQuery.isNotBlank()) {
                                    TextButton(onClick = { localFilterQuery = "" }) {
                                        Text(
                                            text = stringResource(R.string.tag_screen_clear_filter),
                                            color = accent,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                } else {
                                    TextButton(onClick = { triggerReload() }) {
                                        Text(
                                            text = stringResource(R.string.tag_screen_retry),
                                            color = accent,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        val gridAlpha by animateFloatAsState(
                            targetValue = if (isLoading && displayedScenes.isNotEmpty()) 0.65f else 1f,
                            animationSpec = AppMotion.DefaultFloatSpec,
                            label = "tag_scenes_grid_alpha"
                        )
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Fixed(2),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = gridAlpha }
                                    .testTag("tag_scenes_grid"),
                                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 120.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(displayedScenes, key = { it.id }) { scene ->
                                    CompactCatalogLinkCard(
                                        scene = scene,
                                        onActorClick = { perf ->
                                            viewModel.openHomeCatalogActor(scene, perf)
                                        },
                                        onStudioClick = {
                                            viewModel.openHomeCatalogStudio(scene)
                                        },
                                        onCardClick = {
                                            viewModel.navigateTo(ScreenState.StashSceneDetails(scene))
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                if (isLoadingMore) {
                                    item(
                                        key = "tag_loading_more_footer_$currentPage",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        PaginationLoadingMoreBanner(
                                            modifier = Modifier.testTag("tag_loading_more_indicator")
                                        )
                                    }

                                    items(2, key = { "tag_more_skel_${currentPage}_$it" }) { idx ->
                                        CompactCatalogLinkCardSkeleton(
                                            isJavStash = isJavStash,
                                            phaseProvider = sharedShimmerProvider,
                                            cardIndex = idx,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }

                            if (isLoading && displayedScenes.isNotEmpty()) {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .align(Alignment.TopCenter),
                                    color = accent,
                                    trackColor = accent.copy(alpha = 0.16f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSortMenu) {
        val sortSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val settingsColors = rememberSettingsColors()
        val hasActiveCustomization = currentSort != StashSceneSortMode.RELEASE_DATE ||
            (isJavStash && (effectiveHideCompilations || effectiveHideVr)) ||
            effectiveHideUpcoming
        SettingsModalBottomSheet(
            title = "Sort & Filter",
            onDismissRequest = { showSortMenu = false },
            sheetState = sortSheetState,
            colors = settingsColors,
            trailingAction = if (hasActiveCustomization) {
                {
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(settingsColors.buttonContainer)
                            .clickable {
                                if (currentSort != StashSceneSortMode.RELEASE_DATE) {
                                    currentSort = StashSceneSortMode.RELEASE_DATE
                                    viewModel.setTagSceneSortMode(screenKey, StashSceneSortMode.RELEASE_DATE)
                                }
                                viewModel.setJavHideCompilations(false)
                                viewModel.setJavHideVr(false)
                                viewModel.setHideUpcomingJavScenes(false)
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("tag_reset_filters_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Reset",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                    }
                }
            } else {
                null
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                GroupedCard(colors = settingsColors) {
                    StashSceneSortMode.entries.forEachIndexed { index, mode ->
                        if (index > 0) {
                            SettingsDivider(colors = settingsColors)
                        }
                        val isSelected = currentSort == mode
                        SettingsBottomSheetOptionRow(
                            title = mode.displayName,
                            selected = isSelected,
                            colors = settingsColors,
                            modifier = Modifier.testTag("tag_sort_option_${mode.name.lowercase()}"),
                            onClick = {
                                showSortMenu = false
                                if (currentSort != mode) {
                                    currentSort = mode
                                    viewModel.setTagSceneSortMode(screenKey, mode)
                                }
                            }
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isJavStash) "JAVSTASH FILTERS" else "RELEASE FILTERS",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = settingsColors.textSecondary,
                        letterSpacing = 0.7.sp,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(settingsColors.cardContainer)
                    ) {
                        if (isJavStash) {
                            CompactSortFilterSwitchRow(
                                title = "Hide Compilations",
                                checked = hideJavCompilations,
                                onCheckedChange = { viewModel.setJavHideCompilations(it) },
                                switchTestTag = "tag_javstash_toggle_hide_compilations",
                                textColor = settingsColors.textPrimary
                            )
                            SettingsDivider(colors = settingsColors)
                            CompactSortFilterSwitchRow(
                                title = "Hide VR",
                                checked = hideJavVr,
                                onCheckedChange = { viewModel.setJavHideVr(it) },
                                switchTestTag = "tag_javstash_toggle_hide_vr",
                                textColor = settingsColors.textPrimary
                            )
                            SettingsDivider(colors = settingsColors)
                        }

                        CompactSortFilterSwitchRow(
                            title = "Hide Upcoming",
                            checked = effectiveHideUpcoming,
                            onCheckedChange = { viewModel.setHideUpcomingJavScenes(it) },
                            switchTestTag = "tag_toggle_hide_upcoming",
                            textColor = settingsColors.textPrimary
                        )
                    }
                }
            }
        }
    }
}
