package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.Coil
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.downloads.EKentaiDownloadStatus
import com.example.downloads.EKentaiGalleryDownload
import com.example.network.EKentaiCategory
import com.example.network.EKentaiComment
import com.example.network.EKentaiGalleryDetails
import com.example.network.EKentaiGalleryItem
import com.example.network.EKentaiPageThumb
import com.example.network.EKentaiScraper
import com.example.ui.MainViewModel
import com.example.ui.ScreenState
import com.example.ui.components.AppMotion
import com.example.ui.components.AppTophead
import com.example.ui.components.EKentaiAccountBottomSheet
import com.example.ui.components.EKentaiFavoritePickerBottomSheet
import com.example.ui.components.GroupedCard
import com.example.ui.components.HeaderActionIconButton
import com.example.ui.components.LocalCardEdgeEffectEnabled
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.NavIconType
import com.example.ui.components.SafeScreenBackHandler
import com.example.ui.components.SettingsColors
import com.example.ui.components.SettingsDivider
import com.example.ui.components.SettingsSectionHeader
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
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun EKentaiGalleryScreen(
    viewModel: MainViewModel,
    item: EKentaiGalleryItem,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalVaultPalette.current
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val isBetaTest = LocalBetaTestPrivacy.current


    val galleryKey = remember(item) { EKentaiScraper.normalizeGalleryKey(item) }
    val savedKeys by viewModel.savedEKentaiKeys.collectAsStateWithLifecycle()
    val favoritesMap by viewModel.ekentaiFavoritesMap.collectAsStateWithLifecycle()
    val favoriteCategories by viewModel.ekentaiFavoriteCategories.collectAsStateWithLifecycle()
    val accountSession by viewModel.ekentaiAccountSession.collectAsStateWithLifecycle()
    val accountUiState by viewModel.ekentaiAccountUiState.collectAsStateWithLifecycle()
    val supabaseSyncState by viewModel.supabaseSyncState.collectAsStateWithLifecycle()

    val favEntry = favoritesMap[galleryKey]
    val currentDownloadState by remember(viewModel, galleryKey) {
        viewModel.ekentaiDownloads
            .map { list -> list.firstOrNull { it.id == galleryKey } }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = viewModel.ekentaiDownloads.value.firstOrNull { it.id == galleryKey }
    )
    val currentDownload = currentDownloadState
    val activeDownloadCount by viewModel.ekentaiActiveDownloadCount.collectAsStateWithLifecycle()
    val lastReadPage by remember(viewModel, galleryKey) {
        viewModel.ekentaiReadingProgress
            .map { it[galleryKey] ?: 0 }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(
        initialValue = viewModel.ekentaiReadingProgress.value[galleryKey] ?: 0
    )

    var thumbPageIndex by rememberSaveable(galleryKey) { mutableIntStateOf(0) }
    var details by remember(galleryKey) { mutableStateOf<EKentaiGalleryDetails?>(null) }
    var isLoading by remember(galleryKey) { mutableStateOf(true) }
    var errorMessage by remember(galleryKey) { mutableStateOf<String?>(null) }
    var reloadTrigger by rememberSaveable(galleryKey) { mutableIntStateOf(0) }
    var handledReloadTrigger by remember(galleryKey) { mutableIntStateOf(0) }
    var showVerifySheet by rememberSaveable(galleryKey) { mutableStateOf(false) }
    var showWebLoginSheet by rememberSaveable(galleryKey) { mutableStateOf(false) }
    var showAccountSheet by rememberSaveable(galleryKey) { mutableStateOf(false) }
    var showFavoritePickerSheet by rememberSaveable(galleryKey) { mutableStateOf(false) }
    var commentsExpanded by rememberSaveable(galleryKey) { mutableStateOf(false) }

    SafeScreenBackHandler {
        when {
            showWebLoginSheet -> showWebLoginSheet = false
            showVerifySheet -> showVerifySheet = false
            showAccountSheet -> showAccountSheet = false
            showFavoritePickerSheet -> showFavoritePickerSheet = false
            else -> onBack()
        }
    }

    val isSaved = remember(galleryKey, savedKeys, favEntry, details?.isFavorited) {
        savedKeys.contains(galleryKey) || favEntry != null || details?.isFavorited == true || item.favCat != null
    }
    val resolvedFavCat = details?.favoriteCategoryIndex ?: favEntry?.favCat ?: item.favCat
    val resolvedFavNote = favEntry?.favNote?.ifBlank { item.favNote }.orEmpty().ifBlank { item.favNote }

    val transitionSettledState = LocalScreenTransitionSettledState.current

    LaunchedEffect(galleryKey, thumbPageIndex, reloadTrigger) {
        isLoading = true
        errorMessage = null
        val shouldForceRefresh = reloadTrigger > handledReloadTrigger
        handledReloadTrigger = reloadTrigger
        awaitScreenTransitionSettled(transitionSettledState)
        try {
            val loaded = withContext(Dispatchers.IO) {
                EKentaiScraper.getGalleryDetails(
                    item = item,
                    thumbPage = thumbPageIndex,
                    forceRefresh = shouldForceRefresh,
                    context = context
                )
            }
            details = loaded
            isLoading = false
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Exception) {
            errorMessage = err.message ?: "Failed to load gallery"
            isLoading = false
        }
    }

    val effectiveItem = remember(item, details, resolvedFavCat, resolvedFavNote) {
        val d = details
        if (d != null) {
            item.copy(
                title = d.title.ifBlank { item.title },
                category = d.category.ifBlank { item.category },
                coverUrl = d.coverUrl.ifBlank { item.coverUrl },
                uploader = d.uploader.ifBlank { item.uploader },
                pages = if (d.totalPages > 0) d.totalPages else item.pages,
                rating = if (d.rating > 0f) d.rating else item.rating,
                favCat = resolvedFavCat,
                favNote = resolvedFavNote
            )
        } else {
            item.copy(favCat = resolvedFavCat, favNote = resolvedFavNote)
        }
    }

    val loadedDetails = details
    val thumbRows = remember(loadedDetails?.thumbnails) {
        loadedDetails?.thumbnails?.chunked(4).orEmpty()
    }

    val scrollKey = remember(galleryKey) { "ekentai_gallery_$galleryKey" }
    val listState = rememberRestorableLazyListState(
        scrollKey = scrollKey,
        viewModel = viewModel,
        itemCount = 6 + thumbRows.size,
        isLoading = isLoading
    )

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("ekentai_gallery_screen"),
        containerColor = settingsColors.background,
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            AppTophead(
                title = effectiveItem.title,
                navIconType = NavIconType.BACK,
                onNavClick = onBack,
                showBorder = false,
                actions = {
                    HeaderActionIconButton(
                        onClick = { viewModel.navigateTo(ScreenState.EKentaiDownloads) },
                        openIconSize = 22.dp,
                        modifier = Modifier.testTag("ekentai_gallery_downloads_button"),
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

                    val favTint = remember(isSaved, resolvedFavCat, accent, palette.textPrimary) {
                        if (!isSaved) palette.textPrimary
                        else {
                            val hex = resolvedFavCat?.let {
                                EKentaiScraper.DEFAULT_FAVORITE_CATEGORY_COLORS.getOrNull(it)
                            }
                            if (hex != null) Color(hex) else accent
                        }
                    }
                    HeaderActionIconButton(
                        onClick = {
                            if (accountSession.isLoggedIn) {
                                showFavoritePickerSheet = true
                            } else {
                                showAccountSheet = true
                                Toast.makeText(context, "Sign in to manage Favorites", Toast.LENGTH_SHORT).show()
                            }
                        },
                        openIconSize = 22.dp,
                        modifier = Modifier.testTag("ekentai_gallery_bookmark_button")
                    ) { iconSize, _ ->
                        Icon(
                            imageVector = appIcon(AppIconRole.HEART, isActive = isSaved),
                            contentDescription = if (isSaved) "Edit Favorite" else "Add to Favorites",
                            tint = favTint,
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
                .testTag("ekentai_gallery_list"),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = 32.dp + navBottomPadding
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "ekentai_gallery_hero") {
                EKentaiGalleryHeroCard(
                    item = effectiveItem,
                    details = details,
                    isFavorited = isSaved,
                    favCat = resolvedFavCat,
                    favNote = resolvedFavNote,
                    favoriteCategories = favoriteCategories,
                    isBetaTest = isBetaTest,
                    colors = settingsColors,
                    accent = accent,
                    onUploaderClick = { uploaderName ->
                        viewModel.openEKentaiTagSearch("uploader:\"$uploaderName\"")
                    }
                )
            }

            item(key = "ekentai_gallery_actions") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val readButtonInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .manhwaPressSpring(interactionSource = readButtonInteraction, pressedScale = 0.96f)
                            .clip(CircleShape)
                            .background(settingsColors.primaryButtonBg)
                            .clickable(
                                interactionSource = readButtonInteraction,
                                indication = androidx.compose.foundation.LocalIndication.current,
                                role = Role.Button
                            ) {
                                viewModel.openEKentaiReader(
                                    gallery = effectiveItem,
                                    initialPageIndex = lastReadPage,
                                    initialDetails = details
                                )
                            }
                            .testTag("ekentai_gallery_read_button"),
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
                                text = if (lastReadPage > 0) "Continue (P.${lastReadPage + 1})" else "Start Reading",
                                color = settingsColors.primaryButtonText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    val dlStatus = currentDownload?.status
                    val downloadButtonInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .manhwaPressSpring(interactionSource = downloadButtonInteraction, pressedScale = 0.96f)
                            .clip(CircleShape)
                            .background(settingsColors.buttonContainer)
                            .clickable(
                                interactionSource = downloadButtonInteraction,
                                indication = androidx.compose.foundation.LocalIndication.current,
                                role = Role.Button
                            ) {
                                when (dlStatus) {
                                    null -> {
                                        viewModel.downloadEKentaiGallery(effectiveItem, details)
                                        Toast.makeText(context, "Queued offline download", Toast.LENGTH_SHORT).show()
                                    }
                                    EKentaiDownloadStatus.QUEUED,
                                    EKentaiDownloadStatus.FETCHING_PAGES,
                                    EKentaiDownloadStatus.DOWNLOADING -> {
                                        viewModel.pauseEKentaiDownload(currentDownload.id)
                                    }
                                    EKentaiDownloadStatus.PAUSED,
                                    EKentaiDownloadStatus.FAILED -> {
                                        viewModel.resumeEKentaiDownload(currentDownload.id)
                                    }
                                    EKentaiDownloadStatus.COMPLETED -> {
                                        viewModel.openEKentaiReader(
                                            gallery = effectiveItem,
                                            initialPageIndex = lastReadPage,
                                            initialDetails = details
                                        )
                                    }
                                }
                            }
                            .testTag("ekentai_gallery_download_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp)
                        ) {
                            val label = when (dlStatus) {
                                null -> "Download"
                                EKentaiDownloadStatus.QUEUED -> "Queued..."
                                EKentaiDownloadStatus.FETCHING_PAGES -> "Resolving..."
                                EKentaiDownloadStatus.DOWNLOADING -> "${currentDownload.downloadedPages}/${currentDownload.totalPages.coerceAtLeast(1)}"
                                EKentaiDownloadStatus.PAUSED -> "Resume"
                                EKentaiDownloadStatus.FAILED -> "Retry"
                                EKentaiDownloadStatus.COMPLETED -> "Offline Ready"
                                else -> "Download"
                            }
                            Icon(
                                imageVector = appIcon(
                                    if (dlStatus == EKentaiDownloadStatus.COMPLETED) AppIconRole.CHECK_CIRCLE
                                    else AppIconRole.DOWNLOAD,
                                    isActive = dlStatus == EKentaiDownloadStatus.COMPLETED
                                ),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = label,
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

            if (isLoading && details == null) {
                item(key = "ekentai_gallery_loading") {
                    EKentaiGalleryDetailsSkeleton(colors = settingsColors)
                }
            } else if (errorMessage != null && details == null) {
                item(key = "ekentai_gallery_error") {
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
                                text = errorMessage ?: "Unable to load gallery",
                                color = settingsColors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { reloadTrigger++ },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = settingsColors.buttonContainer,
                                        contentColor = settingsColors.textPrimary
                                    ),
                                    modifier = Modifier.testTag("ekentai_gallery_retry_button")
                                ) {
                                    Text("Retry", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { showAccountSheet = true },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = settingsColors.primaryButtonBg,
                                        contentColor = settingsColors.primaryButtonText
                                    ),
                                    modifier = Modifier.testTag("ekentai_gallery_account_button")
                                ) {
                                    Text("Account", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = { showVerifySheet = true },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = settingsColors.buttonContainer,
                                        contentColor = settingsColors.textPrimary
                                    ),
                                    modifier = Modifier.testTag("ekentai_gallery_verify_button")
                                ) {
                                    Text("Open Website", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            if (loadedDetails != null) {
                if (errorMessage != null && !isLoading) {
                    item(key = "ekentai_gallery_inline_error") {
                        GroupedCard(colors = settingsColors) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = errorMessage ?: "Failed to refresh page set",
                                    color = settingsColors.textPrimary,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Button(
                                    onClick = { reloadTrigger++ },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accent,
                                        contentColor = Color.White
                                    )
                                ) {
                                    Text("Retry", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (loadedDetails.tagGroups.isNotEmpty()) {
                    item(key = "ekentai_gallery_tags_header") {
                        SettingsSectionHeader(text = "Tags (Tap to search, Hold to copy)")
                    }
                    item(key = "ekentai_gallery_tags_card") {
                        GroupedCard(
                            colors = settingsColors,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                loadedDetails.tagGroups.forEach { group ->
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = group.namespace.replaceFirstChar { it.uppercase() },
                                            color = settingsColors.textSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            group.tags.forEach { tag ->
                                                val searchQuery = if (group.namespace.equals("misc", ignoreCase = true)) {
                                                    "\"$tag\""
                                                } else {
                                                    "${group.namespace}:\"$tag\""
                                                }
                                                val tagInteraction = remember { MutableInteractionSource() }
                                                Box(
                                                    modifier = Modifier
                                                        .manhwaPressSpring(interactionSource = tagInteraction, pressedScale = 0.94f)
                                                        .clip(CircleShape)
                                                        .background(settingsColors.buttonContainer)
                                                        .combinedClickable(
                                                            interactionSource = tagInteraction,
                                                            indication = androidx.compose.foundation.LocalIndication.current,
                                                            onClick = { viewModel.openEKentaiTagSearch(searchQuery) },
                                                            onLongClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                clipboard.setText(AnnotatedString(searchQuery))
                                                                Toast.makeText(context, "Copied $searchQuery", Toast.LENGTH_SHORT).show()
                                                            }
                                                        )
                                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                                ) {
                                                    Text(
                                                        text = tag,
                                                        color = settingsColors.textPrimary,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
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

                if (loadedDetails.thumbnails.isNotEmpty()) {
                    item(key = "ekentai_gallery_thumbs_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingsSectionHeader(
                                text = "Pages (${loadedDetails.totalPages.coerceAtLeast(loadedDetails.thumbnails.size)})"
                            )
                            if (loadedDetails.totalThumbPages > 1) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    val prevInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .manhwaPressSpring(interactionSource = prevInteraction, pressedScale = 0.92f)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = prevInteraction,
                                                indication = androidx.compose.foundation.LocalIndication.current,
                                                enabled = thumbPageIndex > 0 && !isLoading,
                                                role = Role.Button
                                            ) {
                                                thumbPageIndex = (thumbPageIndex - 1).coerceAtLeast(0)
                                            },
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
                                                imageVector = appIcon(AppIconRole.BACK),
                                                contentDescription = "Previous page set",
                                                tint = if (thumbPageIndex > 0) settingsColors.textPrimary else settingsColors.textSecondary.copy(alpha = 0.4f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${thumbPageIndex + 1}/${loadedDetails.totalThumbPages}",
                                        color = settingsColors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val nextInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .manhwaPressSpring(interactionSource = nextInteraction, pressedScale = 0.92f)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = nextInteraction,
                                                indication = androidx.compose.foundation.LocalIndication.current,
                                                enabled = thumbPageIndex + 1 < loadedDetails.totalThumbPages && !isLoading,
                                                role = Role.Button
                                            ) {
                                                thumbPageIndex += 1
                                            },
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
                                                imageVector = appIcon(AppIconRole.CHEVRON_FORWARD),
                                                contentDescription = "Next page set",
                                                tint = if (thumbPageIndex + 1 < loadedDetails.totalThumbPages) settingsColors.textPrimary else settingsColors.textSecondary.copy(alpha = 0.4f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(
                        count = thumbRows.size,
                        key = { idx -> "thumb_row_${thumbPageIndex}_$idx" }
                    ) { rowIdx ->
                        val rowThumbs = thumbRows[rowIdx]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (colIdx in 0 until 4) {
                                val thumb = rowThumbs.getOrNull(colIdx)
                                if (thumb != null) {
                                    EKentaiThumbnailTile(
                                        thumb = thumb,
                                        cardIndex = rowIdx * 4 + colIdx,
                                        isBetaTest = isBetaTest,
                                        colors = settingsColors,
                                        onClick = {
                                            viewModel.openEKentaiReader(
                                                gallery = effectiveItem,
                                                initialPageIndex = (thumb.pageNumber - 1).coerceAtLeast(0),
                                                initialDetails = loadedDetails
                                            )
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(EKENTAI_POSTER_ASPECT_RATIO)
                                            .testTag("ekentai_thumb_${thumb.pageNumber}")
                                    )
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (loadedDetails.comments.isNotEmpty()) {
                    item(key = "ekentai_gallery_comments_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { commentsExpanded = !commentsExpanded }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingsSectionHeader(text = "Comments (${loadedDetails.comments.size})")
                            Text(
                                text = if (commentsExpanded) "Hide" else "Show",
                                color = accent,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    item(key = "ekentai_gallery_comments_card") {
                        AnimatedVisibility(
                            visible = commentsExpanded,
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
                            GroupedCard(colors = settingsColors) {
                                loadedDetails.comments.forEachIndexed { idx, comment ->
                                    if (idx > 0) SettingsDivider(colors = settingsColors)
                                    EKentaiCommentRow(comment = comment, colors = settingsColors)
                                }
                            }
                        }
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

    if (showFavoritePickerSheet) {
        EKentaiFavoritePickerBottomSheet(
            item = effectiveItem,
            categories = favoriteCategories,
            isCurrentlyFavorited = isSaved,
            onFetchPopupState = { gid, token -> viewModel.fetchEKentaiFavoritePopupState(gid, token) },
            onSaveFavorite = { favCat, note ->
                viewModel.saveEKentaiFavorite(effectiveItem, favCat, note).also { res ->
                    if (res.isSuccess) {
                        Toast.makeText(context, "Saved to E-Hentai Favorites", Toast.LENGTH_SHORT).show()
                        reloadTrigger++
                    }
                }
            },
            onRemoveFavorite = {
                viewModel.removeEKentaiFavorite(effectiveItem).also { res ->
                    if (res.isSuccess) {
                        Toast.makeText(context, "Removed from Favorites", Toast.LENGTH_SHORT).show()
                        reloadTrigger++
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
                reloadTrigger++
            },
            onDismissRequest = { showWebLoginSheet = false }
        )
    }

    if (showVerifySheet) {
        EKentaiVerifySheet(
            targetUrl = effectiveItem.galleryUrl.ifBlank {
                EKentaiScraper.buildGalleryUrl(effectiveItem.gid, effectiveItem.token)
            },
            onVerified = {
                showVerifySheet = false
                viewModel.onEKentaiBrowserFallbackVerified()
                reloadTrigger++
            },
            onDismissRequest = { showVerifySheet = false }
        )
    }
}

@Composable
private fun EKentaiGalleryHeroCard(
    item: EKentaiGalleryItem,
    details: EKentaiGalleryDetails?,
    isFavorited: Boolean,
    favCat: Int?,
    favNote: String,
    favoriteCategories: List<com.example.network.EKentaiFavoriteCategory>,
    isBetaTest: Boolean,
    colors: SettingsColors,
    accent: Color,
    onUploaderClick: (String) -> Unit
) {
    val context = LocalContext.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val catEnum = remember(item.category) { EKentaiCategory.fromLabel(item.category) }
    val catColor = remember(catEnum) { Color(catEnum.colorHex) }

    var isCoverLoaded by remember(item.coverUrl) { mutableStateOf(false) }
    var isCoverError by remember(item.coverUrl) { mutableStateOf(false) }
    val coverAlpha by animateFloatAsState(
        targetValue = if (isCoverLoaded && !isCoverError) 1f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "ekentai_hero_cover_alpha"
    )
    val coverRevealScale by animateFloatAsState(
        targetValue = if (isCoverLoaded && !isCoverError) 1f else 0.965f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "ekentai_hero_cover_scale"
    )
    val showCoverShimmer by remember { derivedStateOf { coverAlpha < 0.99f } }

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(114.dp)
                        .aspectRatio(EKENTAI_POSTER_ASPECT_RATIO)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.buttonContainer)
                        .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 12f),
                    contentAlignment = Alignment.Center
                ) {
                    if (showCoverShimmer && !isCoverError && item.coverUrl.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 1f - coverAlpha }
                                .sharedShimmerBackground()
                        )
                    }
                    if (!isCoverError && item.coverUrl.isNotBlank()) {
                        val req = remember(item.coverUrl, context) {
                            ImageRequest.Builder(context)
                                .data(item.coverUrl)
                                .addHeader("Referer", "${EKentaiScraper.BASE_URL}/")
                                .size(480, 720)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            onSuccess = {
                                isCoverLoaded = true
                                isCoverError = false
                            },
                            onError = {
                                isCoverLoaded = true
                                isCoverError = true
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = coverAlpha
                                    scaleX = coverRevealScale
                                    scaleY = coverRevealScale
                                }
                                .privacyImageBlur(isBetaTest)
                        )
                    } else {
                        Icon(
                            imageVector = appIcon(AppIconRole.EKENTAI),
                            contentDescription = item.title,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = 0.8f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (item.category.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(catColor)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = catEnum.displayName,
                                color = Color.White,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = item.title,
                        color = colors.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )

                    val jpTitle = details?.japaneseTitle.orEmpty()
                    if (jpTitle.isNotBlank() && jpTitle != item.title) {
                        Text(
                            text = jpTitle,
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (item.uploader.isNotBlank()) {
                        Text(
                            text = "Uploader: ${item.uploader}",
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onUploaderClick(item.uploader) }
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (item.rating > 0f) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = appIcon(AppIconRole.STAR, isActive = true),
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = buildString {
                                        append(String.format(Locale.US, "%.2f", item.rating))
                                        val count = details?.ratingCount ?: 0
                                        if (count > 0) append(" ($count)")
                                    },
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (item.pages > 0) {
                            Text(
                                text = "• ${item.pages} pages",
                                color = colors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (isFavorited) {
                val favCatInfo = favCat?.let { idx -> favoriteCategories.firstOrNull { it.index == idx } }
                val badgeColor = favCatInfo?.let { Color(it.colorHex) }
                    ?: favCat?.let { idx -> Color(EKentaiScraper.DEFAULT_FAVORITE_CATEGORY_COLORS.getOrElse(idx) { 0xFF42A5F5 }) }
                    ?: accent
                val badgeLabel = details?.favoriteCategoryName?.ifBlank { null }
                    ?: favCatInfo?.name
                    ?: "Favorited"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.fieldContainer)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = appIcon(AppIconRole.HEART, isActive = true),
                        contentDescription = null,
                        tint = badgeColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = buildString {
                            append(badgeLabel)
                            if (favNote.isNotBlank()) {
                                append("  •  ")
                                append(favNote)
                            }
                        },
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (details != null) {
                val metaParts = buildList {
                    if (details.language.isNotBlank()) add("Lang: ${details.language}")
                    if (details.fileSize.isNotBlank()) add("Size: ${details.fileSize}")
                    if (details.posted.isNotBlank()) add("Posted: ${details.posted}")
                    if (details.favoritedCount.isNotBlank()) add("Favs: ${details.favoritedCount}")
                    if (details.torrentCount > 0) add("Torrents: ${details.torrentCount}")
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString("  •  "),
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .sharedShimmerBackground()
                )
            }
        }
    }
}

@Composable
private fun EKentaiThumbnailTile(
    thumb: EKentaiPageThumb,
    isBetaTest: Boolean,
    colors: SettingsColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardIndex: Int = 0
) {
    val context = LocalContext.current
    val edgeEffectEnabled = LocalCardEdgeEffectEnabled.current
    val interactionSource = remember { MutableInteractionSource() }
    var croppedTile by remember(
        thumb.thumbUrl,
        thumb.spriteOffsetX,
        thumb.spriteOffsetY,
        thumb.spriteWidth,
        thumb.spriteHeight
    ) { mutableStateOf<ImageBitmap?>(null) }
    var isSpriteError by remember(
        thumb.thumbUrl,
        thumb.isSpriteSheet,
        thumb.spriteOffsetX,
        thumb.spriteOffsetY
    ) { mutableStateOf(false) }

    var isDirectLoaded by remember(thumb.thumbUrl, thumb.isSpriteSheet) { mutableStateOf(false) }
    var isDirectError by remember(thumb.thumbUrl, thumb.isSpriteSheet) { mutableStateOf(false) }

    val hasTileError = if (thumb.isSpriteSheet) isSpriteError else isDirectError
    val tileReady = if (thumb.isSpriteSheet) croppedTile != null && !isSpriteError else (isDirectLoaded && !isDirectError)
    val tileAlpha by animateFloatAsState(
        targetValue = if (tileReady) 1f else 0f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "ekentai_thumb_alpha"
    )
    val tileRevealScale by animateFloatAsState(
        targetValue = if (tileReady) 1f else 0.965f,
        animationSpec = AppMotion.DefaultFloatSpec,
        label = "ekentai_thumb_scale"
    )
    val showShimmer by remember { derivedStateOf { tileAlpha < 0.99f } }

    if (thumb.isSpriteSheet && thumb.thumbUrl.isNotBlank()) {
        LaunchedEffect(
            thumb.thumbUrl,
            thumb.spriteOffsetX,
            thumb.spriteOffsetY,
            thumb.spriteWidth,
            thumb.spriteHeight
        ) {
            isSpriteError = false
            try {
                val req = ImageRequest.Builder(context)
                    .data(thumb.thumbUrl)
                    .addHeader("Referer", "${EKentaiScraper.BASE_URL}/")
                    .memoryCacheKey("ekentai_sprite_${thumb.thumbUrl}")
                    .size(Size.ORIGINAL)
                    .precision(Precision.EXACT)
                    .allowHardware(false)
                    .build()
                val res = withContext(Dispatchers.IO) {
                    Coil.imageLoader(context).execute(req)
                }
                val bmp = if (res is SuccessResult) (res.drawable as? BitmapDrawable)?.bitmap else null
                if (bmp != null && bmp.width > 0 && bmp.height > 0) {
                    val crop = withContext(Dispatchers.Default) {
                        val srcX = thumb.spriteOffsetX.coerceIn(0, bmp.width - 1)
                        val srcY = thumb.spriteOffsetY.coerceIn(0, bmp.height - 1)
                        val srcW = thumb.spriteWidth.coerceIn(1, bmp.width - srcX)
                        val srcH = thumb.spriteHeight.coerceIn(1, bmp.height - srcY)
                        Bitmap.createBitmap(bmp, srcX, srcY, srcW, srcH).asImageBitmap()
                    }
                    croppedTile = crop
                } else {
                    isSpriteError = true
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                isSpriteError = true
            }
        }
    }

    Box(
        modifier = modifier
            .manhwaPressSpring(interactionSource = interactionSource, pressedScale = 0.95f)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.buttonContainer)
            .cardEdgeEffect(enabled = edgeEffectEnabled, cornerRadiusDp = 8f)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (showShimmer && !hasTileError && thumb.thumbUrl.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - tileAlpha }
                    .sharedShimmerBackground(staggerIndex = cardIndex)
            )
        }

        val tileBitmap = croppedTile
        if (thumb.isSpriteSheet && tileBitmap != null && !isSpriteError) {
            Image(
                bitmap = tileBitmap,
                contentDescription = "Page ${thumb.pageNumber}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = tileAlpha
                        scaleX = tileRevealScale
                        scaleY = tileRevealScale
                    }
                    .privacyImageBlur(isBetaTest)
            )
        } else if (!thumb.isSpriteSheet && thumb.thumbUrl.isNotBlank() && !isDirectError) {
            val req = remember(thumb.thumbUrl, context) {
                ImageRequest.Builder(context)
                    .data(thumb.thumbUrl)
                    .addHeader("Referer", "${EKentaiScraper.BASE_URL}/")
                    .size(280, 420)
                    .allowHardware(true)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = req,
                contentDescription = "Page ${thumb.pageNumber}",
                contentScale = ContentScale.Crop,
                onSuccess = {
                    isDirectLoaded = true
                    isDirectError = false
                },
                onError = {
                    isDirectLoaded = true
                    isDirectError = true
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = tileAlpha
                        scaleX = tileRevealScale
                        scaleY = tileRevealScale
                    }
                    .privacyImageBlur(isBetaTest)
            )
        } else if (thumb.thumbUrl.isBlank() || hasTileError) {
            Text(
                text = "${thumb.pageNumber}",
                color = colors.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.68f))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        ) {
            Text(
                text = "${thumb.pageNumber}",
                color = Color.White,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun EKentaiCommentRow(
    comment: EKentaiComment,
    colors: SettingsColors
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = comment.author,
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (comment.score.isNotBlank()) {
                Text(
                    text = comment.score,
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (comment.postedAt.isNotBlank()) {
            Text(
                text = comment.postedAt,
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
        Text(
            text = comment.text,
            color = colors.textPrimary,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
    }
}
