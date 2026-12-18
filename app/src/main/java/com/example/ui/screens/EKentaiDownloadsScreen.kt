package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.downloads.EKentaiDownloadStatus
import com.example.downloads.EKentaiGalleryDownload
import com.example.network.EKentaiScraper
import com.example.ui.MainViewModel
import com.example.ui.components.GroupedCard
import com.example.ui.components.LocalCardEdgeEffectEnabled
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.cardEdgeEffect
import com.example.ui.components.SettingsBottomSheetOptionRow
import com.example.ui.components.SettingsColors
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsExpandableVisibility
import com.example.ui.components.SettingsModalBottomSheet
import com.example.ui.components.SettingsSectionHeader
import com.example.ui.components.SettingsTokens
import com.example.ui.components.handleScreenBack
import com.example.ui.components.rememberRestorableLazyListState
import com.example.ui.components.rememberSettingsColors
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.LocalBetaTestPrivacy
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon
import com.example.ui.theme.privacyImageBlur
import com.example.util.CloudBackupCodec
import java.io.File

enum class EKentaiDownloadSortOption(
    val displayName: String,
    val iconRole: AppIconRole
) {
    QUEUE_ACTIVE_FIRST("Active & Queue First", AppIconRole.DOWNLOAD),
    COMPLETED_ONLY("Completed Only", AppIconRole.CHECK_CIRCLE),
    ACTIVE_ONLY("Active & Queued", AppIconRole.REFRESH),
    TITLE_AZ("Title (A - Z)", AppIconRole.SORT),
    RECENTLY_ADDED("Recently Added", AppIconRole.HISTORY)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EKentaiDownloadsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val isBetaTest = LocalBetaTestPrivacy.current

    val allDownloads by viewModel.ekentaiDownloads.collectAsStateWithLifecycle()

    var currentSort by rememberSaveable { mutableStateOf(EKentaiDownloadSortOption.QUEUE_ACTIVE_FIRST) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearchExpanded by rememberSaveable { mutableStateOf(searchQuery.isNotEmpty()) }
    var showSortSheet by remember { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<EKentaiGalleryDownload?>(null) }

    val totalOfflineBytes = remember(allDownloads) {
        allDownloads.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
    }
    val completedCount = remember(allDownloads) {
        allDownloads.count { it.status == EKentaiDownloadStatus.COMPLETED }
    }

    val headerSubtitle = remember(allDownloads.size, totalOfflineBytes) {
        val countLabel = "${allDownloads.size} ${if (allDownloads.size == 1) "gallery" else "galleries"}"
        if (totalOfflineBytes > 0L) {
            "$countLabel • ${CloudBackupCodec.formatByteSize(totalOfflineBytes)}"
        } else {
            countLabel
        }
    }

    val visibleDownloads = remember(allDownloads, searchQuery, currentSort) {
        val q = searchQuery.trim().lowercase()
        val searched = if (q.isEmpty()) {
            allDownloads
        } else {
            allDownloads.filter {
                it.title.lowercase().contains(q) ||
                    it.category.lowercase().contains(q) ||
                    it.uploader.lowercase().contains(q)
            }
        }
        when (currentSort) {
            EKentaiDownloadSortOption.QUEUE_ACTIVE_FIRST -> {
                searched.sortedWith(
                    compareBy<EKentaiGalleryDownload> { dl ->
                        when (dl.status) {
                            EKentaiDownloadStatus.DOWNLOADING,
                            EKentaiDownloadStatus.FETCHING_PAGES -> 0
                            EKentaiDownloadStatus.QUEUED -> 1
                            EKentaiDownloadStatus.PAUSED -> 2
                            EKentaiDownloadStatus.FAILED -> 3
                            EKentaiDownloadStatus.COMPLETED -> 4
                            else -> 5
                        }
                    }.thenByDescending { it.updatedAt }
                )
            }
            EKentaiDownloadSortOption.COMPLETED_ONLY ->
                searched.filter { it.status == EKentaiDownloadStatus.COMPLETED }
                    .sortedByDescending { it.completedAt }
            EKentaiDownloadSortOption.ACTIVE_ONLY ->
                searched.filter { it.status != EKentaiDownloadStatus.COMPLETED }
                    .sortedByDescending { it.updatedAt }
            EKentaiDownloadSortOption.TITLE_AZ ->
                searched.sortedBy { it.title.lowercase() }
            EKentaiDownloadSortOption.RECENTLY_ADDED ->
                searched.sortedByDescending { it.createdAt }
        }
    }

    val activeItems = remember(visibleDownloads) {
        visibleDownloads.filter { it.status != EKentaiDownloadStatus.COMPLETED }
    }
    val completedItems = remember(visibleDownloads) {
        visibleDownloads.filter { it.status == EKentaiDownloadStatus.COMPLETED }
    }

    val scrollKey = remember(currentSort) { "ekentai_downloads_${currentSort.name}" }
    val listState = rememberRestorableLazyListState(
        scrollKey = scrollKey,
        viewModel = viewModel,
        itemCount = visibleDownloads.size,
        isSearchActive = searchQuery.isNotBlank(),
        resetKey = currentSort
    )

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) focusManager.clearFocus()
    }

    SafeScreenBackHandler {
        handleScreenBack(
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

    val openOfflineReader = { dl: EKentaiGalleryDownload ->
        val resumePage = viewModel.getEKentaiLastReadPage(dl.gid, dl.token)
        viewModel.openEKentaiReader(gallery = dl.toGalleryItem(), initialPageIndex = resumePage)
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("ekentai_downloads_screen"),
        containerColor = settingsColors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            KanimeSettingsTopBar(
                title = "E-Kentai Downloads",
                subtitle = headerSubtitle,
                statusBarTopPadding = statusBarTopPadding,
                isSortActive = currentSort != EKentaiDownloadSortOption.QUEUE_ACTIVE_FIRST,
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
                searchPlaceholder = "Search downloaded galleries...",
                sortButtonTestTag = "ekentai_downloads_sort_button",
                searchButtonTestTag = "ekentai_downloads_search_button",
                searchInputTestTag = "ekentai_downloads_search_input",
                clearSearchTestTag = "ekentai_downloads_search_clear",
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
            SettingsExpandableVisibility(
                visible = completedCount > 0,
                label = "ekentai_downloads_clear_bar"
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = SettingsTokens.PageGutter,
                            end = SettingsTokens.PageGutter,
                            top = 2.dp,
                            bottom = 10.dp
                        ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val clearInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .manhwaPressSpring(interactionSource = clearInteraction, pressedScale = 0.96f)
                            .clip(CircleShape)
                            .background(settingsColors.danger.copy(alpha = if (settingsColors.isLight) 0.11f else 0.15f))
                            .clickable(
                                interactionSource = clearInteraction,
                                indication = androidx.compose.foundation.LocalIndication.current,
                                role = Role.Button
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.clearCompletedEKentaiDownloads()
                                Toast.makeText(context, "Cleared completed galleries", Toast.LENGTH_SHORT).show()
                            }
                            .testTag("ekentai_downloads_clear_done_chip"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            Icon(
                                imageVector = appIcon(AppIconRole.DELETE),
                                contentDescription = "Clear Done",
                                tint = settingsColors.danger,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Clear Done ($completedCount)",
                                color = settingsColors.danger,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (visibleDownloads.isEmpty()) {
                DirectoryEmptyStateCard(
                    icon = appIcon(AppIconRole.DOWNLOAD),
                    title = if (allDownloads.isEmpty()) "No Gallery Downloads Yet" else "No Matching Galleries",
                    subtitle = if (allDownloads.isEmpty()) {
                        "Open any E-Kentai gallery and tap Download to read all pages offline."
                    } else if (searchQuery.isNotBlank()) {
                        "No galleries matched \"$searchQuery\"."
                    } else {
                        "No galleries found under ${currentSort.displayName}."
                    },
                    actionLabel = if (allDownloads.isNotEmpty()) "Reset Filter" else null,
                    onActionClick = if (allDownloads.isNotEmpty()) {
                        {
                            searchQuery = ""
                            currentSort = EKentaiDownloadSortOption.QUEUE_ACTIVE_FIRST
                        }
                    } else null,
                    colors = settingsColors,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .manhwaElasticOverscroll(
                            scrollableState = listState,
                            isHorizontal = false,
                            allowStartStretch = true,
                            allowEndStretch = true
                        )
                        .testTag("ekentai_downloads_list"),
                    contentPadding = PaddingValues(
                        start = SettingsTokens.PageGutter,
                        end = SettingsTokens.PageGutter,
                        top = 6.dp,
                        bottom = 32.dp + navBottomPadding
                    ),
                    verticalArrangement = Arrangement.Top
                ) {
                    if (currentSort == EKentaiDownloadSortOption.QUEUE_ACTIVE_FIRST) {
                        if (activeItems.isNotEmpty()) {
                            item(key = "ekentai_dl_active_header") {
                                SettingsSectionHeader(text = "Active & Queue (${activeItems.size})")
                            }
                            itemsIndexed(activeItems, key = { _, dl -> dl.id }) { idx, dl ->
                                EKentaiDownloadRow(
                                    download = dl,
                                    isLast = idx == activeItems.lastIndex,
                                    isFirst = idx == 0,
                                    isBetaTest = isBetaTest,
                                    colors = settingsColors,
                                    accent = accent,
                                    onCardClick = { actionTarget = dl },
                                    onCardLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        actionTarget = dl
                                    },
                                    onCircleClick = {
                                        when (dl.status) {
                                            EKentaiDownloadStatus.QUEUED,
                                            EKentaiDownloadStatus.FETCHING_PAGES,
                                            EKentaiDownloadStatus.DOWNLOADING -> viewModel.pauseEKentaiDownload(dl.id)
                                            EKentaiDownloadStatus.PAUSED,
                                            EKentaiDownloadStatus.FAILED -> viewModel.resumeEKentaiDownload(dl.id)
                                            EKentaiDownloadStatus.COMPLETED -> openOfflineReader(dl)
                                        }
                                    }
                                )
                            }
                        }

                        if (completedItems.isNotEmpty()) {
                            if (activeItems.isNotEmpty()) {
                                item(key = "ekentai_dl_spacer") {
                                    Spacer(modifier = Modifier.height(SettingsTokens.GroupSpacing))
                                }
                            }
                            item(key = "ekentai_dl_completed_header") {
                                SettingsSectionHeader(text = "Offline Ready (${completedItems.size})")
                            }
                            itemsIndexed(completedItems, key = { _, dl -> dl.id }) { idx, dl ->
                                EKentaiDownloadRow(
                                    download = dl,
                                    isFirst = idx == 0,
                                    isLast = idx == completedItems.lastIndex,
                                    isBetaTest = isBetaTest,
                                    colors = settingsColors,
                                    accent = accent,
                                    onCardClick = { openOfflineReader(dl) },
                                    onCardLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        actionTarget = dl
                                    },
                                    onCircleClick = { openOfflineReader(dl) }
                                )
                            }
                        }
                    } else {
                        item(key = "ekentai_dl_sorted_header") {
                            SettingsSectionHeader(text = "${currentSort.displayName} (${visibleDownloads.size})")
                        }
                        itemsIndexed(visibleDownloads, key = { _, dl -> dl.id }) { idx, dl ->
                            EKentaiDownloadRow(
                                download = dl,
                                isFirst = idx == 0,
                                isLast = idx == visibleDownloads.lastIndex,
                                isBetaTest = isBetaTest,
                                colors = settingsColors,
                                accent = accent,
                                onCardClick = {
                                    if (dl.status == EKentaiDownloadStatus.COMPLETED) openOfflineReader(dl)
                                    else actionTarget = dl
                                },
                                onCardLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    actionTarget = dl
                                },
                                onCircleClick = {
                                    when (dl.status) {
                                        EKentaiDownloadStatus.QUEUED,
                                        EKentaiDownloadStatus.FETCHING_PAGES,
                                        EKentaiDownloadStatus.DOWNLOADING -> viewModel.pauseEKentaiDownload(dl.id)
                                        EKentaiDownloadStatus.PAUSED,
                                        EKentaiDownloadStatus.FAILED -> viewModel.resumeEKentaiDownload(dl.id)
                                        EKentaiDownloadStatus.COMPLETED -> openOfflineReader(dl)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSortSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        SettingsModalBottomSheet(
            title = "Filter & Sort Downloads",
            onDismissRequest = { showSortSheet = false },
            sheetState = sheetState,
            colors = settingsColors,
            modifier = Modifier.testTag("ekentai_downloads_sort_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                GroupedCard(colors = settingsColors) {
                    EKentaiDownloadSortOption.entries.forEachIndexed { idx, option ->
                        if (idx > 0) SettingsDivider(colors = settingsColors)
                        SettingsBottomSheetOptionRow(
                            title = option.displayName,
                            iconRole = option.iconRole,
                            selected = currentSort == option,
                            colors = settingsColors,
                            onClick = {
                                showSortSheet = false
                                currentSort = option
                            }
                        )
                    }
                }
            }
        }
    }

    actionTarget?.let { target ->
        val latest = allDownloads.firstOrNull { it.id == target.id }
        if (latest == null) {
            LaunchedEffect(target.id) { actionTarget = null }
        } else {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            SettingsModalBottomSheet(
                title = latest.title,
                subtitle = latest.category.ifBlank { "E-Hentai Gallery" },
                onDismissRequest = { actionTarget = null },
                sheetState = sheetState,
                colors = settingsColors,
                modifier = Modifier.testTag("ekentai_download_actions_sheet")
            ) {
                if (latest.status == EKentaiDownloadStatus.FAILED && !latest.errorMessage.isNullOrBlank()) {
                    GroupedCard(colors = settingsColors) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Failure Reason",
                                color = settingsColors.danger,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = latest.errorMessage,
                                color = settingsColors.textPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                GroupedCard(colors = settingsColors) {
                    var hasPrev = false
                    if (latest.status == EKentaiDownloadStatus.COMPLETED) {
                        SettingsBottomSheetOptionRow(
                            title = "Read Offline",
                            iconRole = AppIconRole.BOOK_OPEN,
                            selected = true,
                            colors = settingsColors,
                            onClick = {
                                actionTarget = null
                                openOfflineReader(latest)
                            }
                        )
                        hasPrev = true
                    }
                    if (EKentaiDownloadStatus.isPendingOrActive(latest.status)) {
                        if (hasPrev) SettingsDivider(colors = settingsColors)
                        SettingsBottomSheetOptionRow(
                            title = "Pause Download",
                            iconRole = AppIconRole.PAUSE,
                            colors = settingsColors,
                            onClick = {
                                actionTarget = null
                                viewModel.pauseEKentaiDownload(latest.id)
                            }
                        )
                        hasPrev = true
                    }
                    if (latest.status == EKentaiDownloadStatus.PAUSED || latest.status == EKentaiDownloadStatus.FAILED) {
                        if (hasPrev) SettingsDivider(colors = settingsColors)
                        SettingsBottomSheetOptionRow(
                            title = if (latest.status == EKentaiDownloadStatus.FAILED) "Retry Download" else "Resume Download",
                            iconRole = if (latest.status == EKentaiDownloadStatus.FAILED) AppIconRole.REFRESH else AppIconRole.PLAY,
                            selected = true,
                            colors = settingsColors,
                            onClick = {
                                actionTarget = null
                                viewModel.resumeEKentaiDownload(latest.id)
                            }
                        )
                        hasPrev = true
                    }
                    if (hasPrev) SettingsDivider(colors = settingsColors)
                    SettingsBottomSheetOptionRow(
                        title = "Open Gallery Details",
                        iconRole = AppIconRole.CHEVRON_FORWARD,
                        showChevron = true,
                        colors = settingsColors,
                        onClick = {
                            actionTarget = null
                            viewModel.openEKentaiGallery(latest.toGalleryItem())
                        }
                    )
                    SettingsDivider(colors = settingsColors)
                    SettingsBottomSheetOptionRow(
                        title = "Delete Download",
                        iconRole = AppIconRole.DELETE,
                        danger = true,
                        colors = settingsColors,
                        onClick = {
                            actionTarget = null
                            viewModel.deleteEKentaiDownload(latest.id)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EKentaiDownloadRow(
    download: EKentaiGalleryDownload,
    isFirst: Boolean,
    isLast: Boolean,
    isBetaTest: Boolean,
    colors: SettingsColors,
    accent: Color,
    onCardClick: () -> Unit,
    onCardLongClick: () -> Unit,
    onCircleClick: () -> Unit
) {
    val context = LocalContext.current
    val topCorner = if (isFirst) 18.dp else 0.dp
    val bottomCorner = if (isLast) 18.dp else 0.dp
    val shape = RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner
    )

    var localCoverFailed by remember(download.localCoverPath, download.coverUrl) { mutableStateOf(false) }
    val coverModel: Any? = remember(download.localCoverPath, download.coverUrl, localCoverFailed) {
        when {
            !localCoverFailed && download.localCoverPath.isNotBlank() -> File(download.localCoverPath)
            download.coverUrl.isNotBlank() -> download.coverUrl
            else -> null
        }
    }

    val statusLine = remember(download) {
        when (download.status) {
            EKentaiDownloadStatus.COMPLETED -> {
                val pages = "${download.localPagePaths.size} pages"
                val sizeStr = CloudBackupCodec.formatByteSize(download.downloadedBytes)
                "$pages • $sizeStr"
            }
            EKentaiDownloadStatus.DOWNLOADING -> {
                val progress = if (download.totalPages > 0) {
                    "${download.downloadedPages}/${download.totalPages} pages"
                } else {
                    "Downloading pages..."
                }
                if (download.downloadedBytes > 0L) "$progress • ${CloudBackupCodec.formatByteSize(download.downloadedBytes)}" else progress
            }
            EKentaiDownloadStatus.FETCHING_PAGES -> "Resolving gallery pages..."
            EKentaiDownloadStatus.QUEUED -> "Queued • Waiting"
            EKentaiDownloadStatus.PAUSED -> "Paused • ${download.downloadedPages}/${download.totalPages.coerceAtLeast(1)} pages"
            EKentaiDownloadStatus.FAILED -> download.errorMessage?.takeIf { it.isNotBlank() } ?: "Failed • Tap to retry"
            else -> download.status
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onCardClick, onLongClick = onCardLongClick)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("ekentai_download_row_${download.id}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
            Box(
                modifier = Modifier
                    .width(50.dp)
                    .aspectRatio(EKENTAI_POSTER_ASPECT_RATIO)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.buttonContainer)
                    .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 8f),
                contentAlignment = Alignment.Center
            ) {
                if (coverModel != null) {
                    val req = remember(coverModel, context) {
                        ImageRequest.Builder(context)
                            .data(coverModel)
                            .apply {
                                if (coverModel is String) {
                                    addHeader("Referer", "${EKentaiScraper.BASE_URL}/")
                                }
                            }
                            .size(180, 270)
                            .allowHardware(true)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = req,
                        contentDescription = download.title,
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (!localCoverFailed && download.localCoverPath.isNotBlank()) {
                                localCoverFailed = true
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .privacyImageBlur(isBetaTest)
                    )
                } else {
                    Icon(
                        imageVector = appIcon(AppIconRole.EKENTAI),
                        contentDescription = download.title,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = download.title,
                    color = colors.textPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (download.category.isNotBlank()) {
                    Text(
                        text = download.category,
                        color = colors.textSecondary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = statusLine,
                    color = when (download.status) {
                        EKentaiDownloadStatus.FAILED -> colors.danger
                        EKentaiDownloadStatus.COMPLETED -> accent
                        else -> colors.textSecondary.copy(alpha = 0.85f)
                    },
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            EKentaiDownloadStatusButton(
                download = download,
                colors = colors,
                accent = accent,
                onClick = onCircleClick
            )
        }

        if (!isLast) SettingsDivider(colors = colors)
    }
}

@Composable
private fun EKentaiDownloadStatusButton(
    download: EKentaiGalleryDownload,
    colors: SettingsColors,
    accent: Color,
    onClick: () -> Unit
) {
    val isDone = download.status == EKentaiDownloadStatus.COMPLETED
    val isFailed = download.status == EKentaiDownloadStatus.FAILED
    val isActive = EKentaiDownloadStatus.isPendingOrActive(download.status)
    val trackColor = colors.textSecondary.copy(alpha = 0.22f)

    val buttonInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .manhwaPressSpring(interactionSource = buttonInteraction, pressedScale = 0.90f)
            .clip(CircleShape)
            .clickable(
                interactionSource = buttonInteraction,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isActive) {
            Canvas(modifier = Modifier.size(30.dp)) {
                val stroke = 2.6.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = (download.progressFraction * 360f).coerceAtLeast(18f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Icon(
            imageVector = appIcon(
                when {
                    isDone -> AppIconRole.CHECK_CIRCLE
                    isFailed -> AppIconRole.REFRESH
                    isActive -> AppIconRole.PAUSE
                    else -> AppIconRole.PLAY
                },
                isActive = isDone
            ),
            contentDescription = download.status,
            tint = when {
                isDone -> accent
                isFailed -> colors.danger
                else -> colors.textPrimary
            },
            modifier = Modifier.size(if (isActive) 14.dp else 20.dp)
        )
    }
}
