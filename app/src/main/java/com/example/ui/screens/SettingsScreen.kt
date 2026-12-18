package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.entity.SettingsEntity
import com.example.ui.MainViewModel
import com.example.ui.ScreenState
import com.example.ui.SettingsSection
import com.example.ui.components.*
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.AppIconStyle
import com.example.ui.theme.icons.LocalAppIconStyle
import com.example.ui.theme.icons.appIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

private val hasVerifiedNotificationInfraThisSession = AtomicBoolean(false)
private val cachedNotificationPermission = AtomicReference<Boolean?>(null)
private val cachedBatteryOptimizationIgnored = AtomicReference<Boolean?>(null)

private fun resolveSettingsSection(raw: String?): SettingsSection? = when (raw?.trim()?.uppercase(java.util.Locale.US)) {
    "DISPLAY" -> SettingsSection.DISPLAY
    "CAPTIONS" -> SettingsSection.CAPTIONS
    "CATALOGUES_MANAGEMENT" -> SettingsSection.CATALOGUES_MANAGEMENT
    "PRIVACY" -> SettingsSection.PRIVACY
    "NOTIFICATIONS" -> SettingsSection.NOTIFICATIONS
    "INTEGRATIONS" -> SettingsSection.INTEGRATIONS
    "FILTER" -> SettingsSection.CATALOGUES_FILTERS
    "PROFILE", "DATA_BACKUP" -> SettingsSection.PROFILE
    "SAMPLE_DATA" -> SettingsSection.SAMPLE_DATA
    else -> null
}

private fun SettingsSection.isNotificationSection(): Boolean = this == SettingsSection.NOTIFICATIONS ||
    this == SettingsSection.NOTIFICATIONS_PERMISSIONS ||
    this == SettingsSection.NOTIFICATIONS_SOURCES ||
    this == SettingsSection.NOTIFICATIONS_BATTERY

private fun SettingsSection.isInputSection(): Boolean = this == SettingsSection.PROFILE ||
    this == SettingsSection.INTEGRATIONS_DEBRID ||
    this == SettingsSection.INTEGRATIONS_METADATA ||
    this == SettingsSection.INTEGRATIONS_AI

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val accent = LocalAccentColor.current
    val settingsColors = rememberSettingsColors()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val currentSettingsRaw by viewModel.settings.collectAsStateWithLifecycle()
    val currentSettings = currentSettingsRaw ?: SettingsEntity()
    val latestSettings by rememberUpdatedState(currentSettings)
    val supabaseSyncState by viewModel.supabaseSyncState.collectAsStateWithLifecycle()

    // Flush callback registered only while an Integrations input sub-page is composed,
    // isolating API key draft state from SettingsScreen root recompositions.
    val flushIntegrationsRef = remember { mutableStateOf<(() -> Unit)?>(null) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val currentScreen by viewModel.screenState.collectAsStateWithLifecycle()
    val isSettingsScreenActive = currentScreen is ScreenState.Settings

    var sampleDataStatus by remember { mutableStateOf("") }
    val pendingLandscapeTarget by viewModel.pendingLandscapeLogoEditTarget.collectAsStateWithLifecycle()
    val pendingSettingsSectionRequest by viewModel.initialSettingsSectionRequest.collectAsStateWithLifecycle()
    var openedDirectlyToSubSection by remember {
        mutableStateOf(
            pendingSettingsSectionRequest != null || viewModel.pendingLandscapeLogoEditTarget.value != null
        )
    }
    val initialSection = remember {
        val raw = viewModel.consumeInitialSettingsSection()
        resolveSettingsSection(raw)
            ?: if (viewModel.pendingLandscapeLogoEditTarget.value != null) {
                SettingsSection.CATALOGUES_LOGOS
            } else {
                SettingsSection.MAIN_MENU
            }
    }
    var currentSection by remember { mutableStateOf(initialSection) }
    var navDirection by remember { mutableStateOf(SettingsNavigationDirection.FORWARD) }
    val latestNavDirection by rememberUpdatedState(navDirection)
    var lastForwardNavMs by remember { mutableLongStateOf(-1L) }
    var lastForwardFromSection by remember { mutableStateOf<SettingsSection?>(null) }
    var lastBackToRootExitMs by remember { mutableLongStateOf(-1L) }
    var showAddCatalogueSheet by remember { mutableStateOf(false) }
    var openRestoreHistoryRequest by remember { mutableStateOf(false) }
    val sectionBackStack = remember { mutableStateListOf<SettingsSection>() }

    fun dismissInputsAndFlush() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        flushIntegrationsRef.value?.invoke()
    }

    LaunchedEffect(isSettingsScreenActive, pendingSettingsSectionRequest) {
        if (isSettingsScreenActive) {
            val rawTarget = viewModel.consumeInitialSettingsSection()
            if (rawTarget != null) {
                val targetSec = resolveSettingsSection(rawTarget)
                if (targetSec != null) {
                    if (currentSection.isInputSection()) {
                        dismissInputsAndFlush()
                    }
                    openedDirectlyToSubSection = targetSec != SettingsSection.MAIN_MENU
                    sectionBackStack.clear()
                    navDirection = SettingsNavigationDirection.FORWARD
                    currentSection = targetSec
                }
            }
        } else {
            dismissInputsAndFlush()
        }
    }

    LaunchedEffect(pendingLandscapeTarget) {
        if (pendingLandscapeTarget != null && currentSection != SettingsSection.CATALOGUES_LOGOS) {
            if (currentSection.isInputSection()) {
                dismissInputsAndFlush()
            }
            navDirection = SettingsNavigationDirection.FORWARD
            if (!isSettingsScreenActive || (currentSection == SettingsSection.MAIN_MENU && sectionBackStack.isEmpty())) {
                openedDirectlyToSubSection = true
                sectionBackStack.clear()
            } else {
                sectionBackStack.add(currentSection)
            }
            currentSection = SettingsSection.CATALOGUES_LOGOS
        }
    }

    LaunchedEffect(currentSection) {
        if (currentSection != SettingsSection.CATALOGUES_ORDER) {
            showAddCatalogueSheet = false
        }
        if (currentSection != SettingsSection.PROFILE) {
            openRestoreHistoryRequest = false
        }
        if (currentSection != SettingsSection.SAMPLE_DATA) {
            sampleDataStatus = ""
        }
        if (currentSection == SettingsSection.MAIN_MENU) {
            openedDirectlyToSubSection = false
        }
        viewModel.setActiveSettingsSection(currentSection)
    }
    DisposableEffect(Unit) {
        onDispose {
            flushIntegrationsRef.value?.invoke()
            viewModel.setActiveSettingsSection(SettingsSection.MAIN_MENU)
        }
    }

    fun navigateToSection(target: SettingsSection) {
        if (target == currentSection) return
        val now = android.os.SystemClock.uptimeMillis()
        if (lastForwardFromSection == currentSection &&
            lastForwardNavMs >= 0L &&
            now - lastForwardNavMs < 140L
        ) return
        lastForwardFromSection = currentSection
        lastForwardNavMs = now
        if (currentSection.isInputSection()) {
            dismissInputsAndFlush()
        }
        navDirection = SettingsNavigationDirection.FORWARD
        sectionBackStack.add(currentSection)
        currentSection = target
    }

    fun handleBack() {
        lastForwardNavMs = -1L
        lastForwardFromSection = null
        if (currentSection.isInputSection()) {
            dismissInputsAndFlush()
        }
        navDirection = SettingsNavigationDirection.BACK
        if (sectionBackStack.isNotEmpty()) {
            val prev = sectionBackStack.removeAt(sectionBackStack.size - 1)
            if (prev == SettingsSection.MAIN_MENU) {
                openedDirectlyToSubSection = false
            }
            currentSection = prev
        } else if (!openedDirectlyToSubSection && currentSection != SettingsSection.MAIN_MENU) {
            currentSection = SettingsSection.MAIN_MENU
        } else {
            val now = android.os.SystemClock.uptimeMillis()
            if (lastBackToRootExitMs >= 0L && now - lastBackToRootExitMs < 140L) return
            lastBackToRootExitMs = now
            openedDirectlyToSubSection = false
            val handled = viewModel.navigateBack()
            if (!handled) {
                viewModel.navigateTo(ScreenState.Home)
            }
        }
    }

    SafeScreenBackHandler(enabled = isSettingsScreenActive) {
        handleBack()
    }

    // Shared notification infrastructure state across Notifications Hub and its sub-pages
    var hasNotificationPermission by remember {
        mutableStateOf(cachedNotificationPermission.get() ?: false)
    }
    var isBatteryOptimizationIgnored by remember {
        mutableStateOf(cachedBatteryOptimizationIgnored.get() ?: false)
    }
    var notificationStatusMessage by remember { mutableStateOf("") }
    var pendingTestNotificationAfterGrant by remember { mutableStateOf(false) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, currentSection.isNotificationSection()) {
        if (!currentSection.isNotificationSection()) {
            onDispose {}
        } else {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    val perm = com.example.data.util.SceneNotificationHelper.hasNotificationPermission(context)
                    val battery = viewModel.isBatteryOptimizationIgnored()
                    cachedNotificationPermission.set(perm)
                    cachedBatteryOptimizationIgnored.set(battery)
                    hasNotificationPermission = perm
                    isBatteryOptimizationIgnored = battery
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        val effectiveGranted = granted && com.example.data.util.SceneNotificationHelper.hasNotificationPermission(context)
        cachedNotificationPermission.set(effectiveGranted)
        hasNotificationPermission = effectiveGranted
        if (pendingTestNotificationAfterGrant) {
            pendingTestNotificationAfterGrant = false
            if (effectiveGranted) {
                viewModel.sendRandomTestNotification { entity ->
                    notificationStatusMessage = if (entity != null) {
                        "Sent test notification: \"${entity.sceneTitle}\" (${entity.sourceName})"
                    } else {
                        "Could not fetch a random scene for test notification."
                    }
                }
            } else {
                notificationStatusMessage = "Permission denied. Enable notifications in System Settings to receive alerts."
            }
        } else {
            notificationStatusMessage = if (effectiveGranted) {
                "Notifications enabled."
            } else {
                "Permission denied. Enable notifications in System Settings."
            }
        }
    }

    LaunchedEffect(currentSection.isNotificationSection()) {
        if (!currentSection.isNotificationSection()) return@LaunchedEffect
        delay(AppMotion.DefaultDurationMs.toLong())
        val (perm, batteryIgnored) = withContext(Dispatchers.IO) {
            if (hasVerifiedNotificationInfraThisSession.compareAndSet(false, true)) {
                com.example.data.util.SceneNotificationHelper.ensureChannelCreated(context)
                com.example.notifications.NotificationSyncScheduler.ensurePeriodicSyncScheduled(context)
            }
            com.example.data.util.SceneNotificationHelper.hasNotificationPermission(context) to
                viewModel.isBatteryOptimizationIgnored()
        }
        cachedNotificationPermission.set(perm)
        cachedBatteryOptimizationIgnored.set(batteryIgnored)
        hasNotificationPermission = perm
        isBatteryOptimizationIgnored = batteryIgnored
    }

    val currentIconStyle = LocalAppIconStyle.current
    val settingsSafeIconStyle = remember(currentIconStyle) {
        if (currentIconStyle == AppIconStyle.SOLID) AppIconStyle.OUTLINE else currentIconStyle
    }

    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val contentTopPadding = statusBarTopPadding + SettingsTokens.TopBarHeight + 12.dp
    val mainMenuBottomPadding = navBarBottomPadding + 108.dp
    val subSectionBottomPadding = navBarBottomPadding + 32.dp

    // Hoisted outside AnimatedContent so returning to MAIN_MENU renders at its exact offset on Frame 0 (zero jump)
    val mainMenuScrollState = rememberRestorableScrollState(
        scrollKey = "settings_scroll_MAIN_MENU",
        viewModel = viewModel
    )

    CompositionLocalProvider(LocalAppIconStyle provides settingsSafeIconStyle) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(settingsColors.background)
        ) {
            AnimatedContent(
                targetState = currentSection,
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                transitionSpec = settingsTransitionSpec(
                    directionProvider = { latestNavDirection }
                ),
                label = "settings_navigation"
            ) { section ->
                val isActivePage = section == currentSection
                val isPageSettled = isActivePage && !transition.isRunning

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(settingsColors.background)
                        .graphicsLayer {
                            compositingStrategy = CompositingStrategy.Auto
                        }
                        .then(
                            if (!isActivePage) {
                                Modifier.pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(PointerEventPass.Initial)
                                                .changes
                                                .forEach { it.consume() }
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    when (section) {
                        SettingsSection.MAIN_MENU -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(mainMenuScrollState)
                                    .padding(top = contentTopPadding, bottom = mainMenuBottomPadding)
                            ) {
                                SettingsMainMenu(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 600.dp)
                                        .padding(horizontal = SettingsTokens.PageGutter),
                                    currentSettings = currentSettings,
                                    supabaseSyncState = supabaseSyncState,
                                    onNavigateTo = { navigateToSection(it) }
                                )
                            }
                        }

                        // ---------------------------------------------------------
                        // DISPLAY HUB & SUB-PAGES
                        // ---------------------------------------------------------
                        SettingsSection.DISPLAY -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsDisplayHub(
                                    currentSettings = currentSettings,
                                    onNavigateTo = { navigateToSection(it) },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.DISPLAY_THEME_COLORS -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsDisplayThemeColorsPage(
                                    themeName = currentSettings.currentTheme,
                                    onThemeChange = { next ->
                                        viewModel.updateSettings { it.copy(currentTheme = next) }
                                    },
                                    accentHex = currentSettings.accentColorHex,
                                    onAccentChange = { next ->
                                        viewModel.updateSettings { it.copy(accentColorHex = next) }
                                    },
                                    iconStyle = currentSettings.iconStyle,
                                    onIconStyleChange = { next ->
                                        viewModel.updateSettings { it.copy(iconStyle = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.DISPLAY_NAVIGATION_MOTION -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsDisplayNavigationMotionPage(
                                    navBarTransparency = currentSettings.navBarTransparency,
                                    onNavBarTransparencyChange = { next ->
                                        viewModel.updateSettings { it.copy(navBarTransparency = next) }
                                    },
                                    navBarBlurDp = currentSettings.navBarBlurDp,
                                    onNavBarBlurDpChange = { next ->
                                        viewModel.updateSettings { it.copy(navBarBlurDp = next) }
                                    },
                                    navBarActiveTabBlurDp = currentSettings.navBarActiveTabBlurDp,
                                    onNavBarActiveTabBlurDpChange = { next ->
                                        viewModel.updateSettings { it.copy(navBarActiveTabBlurDp = next) }
                                    },
                                    navBarActiveTabIntensity = currentSettings.navBarActiveTabIntensity,
                                    onNavBarActiveTabIntensityChange = { next ->
                                        viewModel.updateSettings { it.copy(navBarActiveTabIntensity = next) }
                                    },
                                    showHeaderIconCircles = currentSettings.showHeaderIconCircles,
                                    onShowHeaderIconCirclesChange = { next ->
                                        viewModel.updateSettings { it.copy(showHeaderIconCircles = next) }
                                    },
                                    animationDurationMs = currentSettings.animationDurationMs,
                                    onAnimationDurationMsChange = { next ->
                                        val clamped = AppMotion.clampDurationMs(next)
                                        AppMotion.updateDurationMs(clamped)
                                        viewModel.updateSettings { it.copy(animationDurationMs = clamped) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.DISPLAY_HOME -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsDisplayHomePage(
                                    hideHomeCatalogSortLabels = currentSettings.hideHomeCatalogSortLabels,
                                    onHideHomeCatalogSortLabelsChange = { next ->
                                        viewModel.setHideHomeCatalogSortLabels(next)
                                    },
                                    adaptiveCoverAspectRatio = currentSettings.adaptiveCoverAspectRatio,
                                    onAdaptiveCoverAspectRatioChange = { next ->
                                        viewModel.updateSettings { it.copy(adaptiveCoverAspectRatio = next) }
                                    },
                                    edgeEffectEnabled = currentSettings.edgeEffectEnabled,
                                    onEdgeEffectEnabledChange = { next ->
                                        viewModel.updateSettings { it.copy(edgeEffectEnabled = next) }
                                    },
                                    showSceneDurationBadge = currentSettings.showSceneDurationBadge,
                                    onShowSceneDurationBadgeChange = { next ->
                                        viewModel.updateSettings { it.copy(showSceneDurationBadge = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.DISPLAY_SCENE_DETAILS -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsDisplaySceneDetailsPage(
                                    logoOnDetails = currentSettings.logoOnDetails,
                                    onLogoOnDetailsChange = { next ->
                                        viewModel.updateSettings { it.copy(logoOnDetails = next) }
                                    },
                                    showSavedPerformerHeartBadge = currentSettings.showSavedPerformerHeartBadge,
                                    onShowSavedPerformerHeartBadgeChange = { next ->
                                        viewModel.updateSettings { it.copy(showSavedPerformerHeartBadge = next) }
                                    },
                                    highQualityJavPhotoset = currentSettings.highQualityJavPhotoset,
                                    onHighQualityJavPhotosetChange = { next ->
                                        viewModel.updateSettings { it.copy(highQualityJavPhotoset = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.DISPLAY_VIDEO_PLAYER -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsDisplayVideoPlayerPage(
                                    enableVideoPlayerGestures = currentSettings.enableVideoPlayerGestures,
                                    onEnableVideoPlayerGesturesChange = { next ->
                                        viewModel.updateSettings { it.copy(enableVideoPlayerGestures = next) }
                                    },
                                    lockInlinePlayerPortrait = currentSettings.lockInlinePlayerPortrait,
                                    onLockInlinePlayerPortraitChange = { next ->
                                        viewModel.updateSettings { it.copy(lockInlinePlayerPortrait = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.DISPLAY_DIRECTORY -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsDisplayDirectoryPage(
                                    showManagementCards = currentSettings.showManagementCards,
                                    onShowManagementCardsChange = { next ->
                                        viewModel.updateSettings { it.copy(showManagementCards = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.DISPLAY_KANIME -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsDisplayKanimePage(
                                    showKanimeCatalogIcons = currentSettings.showKanimeCatalogIcons,
                                    onShowKanimeCatalogIconsChange = { next ->
                                        viewModel.updateSettings { it.copy(showKanimeCatalogIcons = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }

                        // ---------------------------------------------------------
                        // CAPTIONS HUB & SUB-PAGES
                        // ---------------------------------------------------------
                        SettingsSection.CAPTIONS -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsCaptionsHub(
                                    currentSettings = currentSettings,
                                    onNavigateTo = { navigateToSection(it) },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.CAPTIONS_SUBTITLES -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsCaptionsSubtitlesPage(
                                    enableSubtitleCat = currentSettings.enableSubtitleCat,
                                    onEnableSubtitleCatChange = { next ->
                                        viewModel.updateSettings { it.copy(enableSubtitleCat = next) }
                                    },
                                    preferredCaptionLang = currentSettings.preferredCaptionLang,
                                    onPreferredCaptionLangChange = { next ->
                                        viewModel.updateSettings { it.copy(preferredCaptionLang = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.CAPTIONS_DESCRIPTIONS -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsCaptionsDescriptionsPage(
                                    translateDescriptions = currentSettings.translateDescriptions,
                                    onTranslateDescriptionsChange = { next ->
                                        viewModel.updateSettings { it.copy(translateDescriptions = next) }
                                    },
                                    descriptionTargetLang = currentSettings.descriptionTargetLang,
                                    onDescriptionTargetLangChange = { next ->
                                        viewModel.updateSettings { it.copy(descriptionTargetLang = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.CAPTIONS_MANHWA -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsCaptionsManhwaPage(
                                    manhwaTranslationTargetLang = currentSettings.manhwaTranslationTargetLang,
                                    onManhwaTranslationTargetLangChange = { next ->
                                        viewModel.updateSettings { it.copy(manhwaTranslationTargetLang = next) }
                                    },
                                    manhwaTranslationProvider = currentSettings.manhwaTranslationProvider,
                                    onManhwaTranslationProviderChange = { next ->
                                        viewModel.updateSettings { it.copy(manhwaTranslationProvider = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }

                        // ---------------------------------------------------------
                        // CATALOGUES MANAGEMENT HUB & SUB-PAGES
                        // ---------------------------------------------------------
                        SettingsSection.CATALOGUES_MANAGEMENT -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsCataloguesHub(
                                    currentSettings = currentSettings,
                                    onNavigateTo = { navigateToSection(it) },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.CATALOGUES_ORDER -> {
                            CataloguesManagementSection(
                                viewModel = viewModel,
                                currentSettings = currentSettings,
                                mode = CataloguesManagementMode.ORDER_ONLY,
                                showAddCatalogueSheet = showAddCatalogueSheet,
                                onDismissAddCatalogueSheet = { showAddCatalogueSheet = false },
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        SettingsSection.CATALOGUES_LOGOS -> {
                            CataloguesManagementSection(
                                viewModel = viewModel,
                                currentSettings = currentSettings,
                                mode = CataloguesManagementMode.LOGOS_ONLY,
                                showAddCatalogueSheet = false,
                                onDismissAddCatalogueSheet = {},
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        SettingsSection.CATALOGUES_FILTERS -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsFilterSection(
                                    modifier = contentModifier,
                                    enableStudioFilter = currentSettings.enableStudioFilter,
                                    onEnableStudioFilterChange = { next ->
                                        viewModel.updateSettings { it.copy(enableStudioFilter = next) }
                                    },
                                    blockMalePerformers = currentSettings.blockMalePerformers,
                                    onBlockMalePerformersChange = { next ->
                                        viewModel.updateSettings { it.copy(blockMalePerformers = next) }
                                    },
                                    hideStashCompilations = currentSettings.hideStashCompilations,
                                    onHideStashCompilationsChange = { next ->
                                        viewModel.updateSettings { it.copy(hideStashCompilations = next) }
                                    },
                                    showUpcomingReleasesToggle = true,
                                    hideUpcomingJavScenes = currentSettings.hideUpcomingJavScenes,
                                    onHideUpcomingJavScenesChange = { next ->
                                        viewModel.setHideUpcomingJavScenes(next)
                                    },
                                    blockedStudioNames = currentSettings.blockedStudioNames,
                                    onBlockStudio = { name -> viewModel.blockStudio(null, name) },
                                    onUnblockStudio = { name -> viewModel.unblockStudio(name) },
                                    onClearAll = { viewModel.clearAllBlockedStudios() }
                                )
                            }
                        }

                        // ---------------------------------------------------------
                        // PRIVACY HUB & SUB-PAGES
                        // ---------------------------------------------------------
                        SettingsSection.PRIVACY -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsPrivacyHub(
                                    isPasscodeEnabled = currentSettings.isPasscodeEnabled,
                                    betaTestPrivacy = currentSettings.betaTestPrivacy,
                                    onNavigateTo = { navigateToSection(it) },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.PRIVACY_APP_LOCK -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsPrivacyAppLockPage(
                                    isPasscodeEnabled = currentSettings.isPasscodeEnabled,
                                    passcodeHash = currentSettings.passcodeHash,
                                    onEnablePasscode = { pin -> viewModel.enablePasscode(pin) },
                                    onDisablePasscode = { viewModel.disablePasscode() },
                                    onChangePasscode = { pin -> viewModel.changePasscode(pin) },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.PRIVACY_MEDIA_BLUR -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsPrivacyMediaBlurPage(
                                    betaTestPrivacy = currentSettings.betaTestPrivacy,
                                    onBetaTestPrivacyChange = { next ->
                                        viewModel.updateSettings { it.copy(betaTestPrivacy = next) }
                                    },
                                    modifier = contentModifier
                                )
                            }
                        }

                        // ---------------------------------------------------------
                        // NOTIFICATIONS HUB & SUB-PAGES
                        // ---------------------------------------------------------
                        SettingsSection.NOTIFICATIONS,
                        SettingsSection.NOTIFICATIONS_PERMISSIONS,
                        SettingsSection.NOTIFICATIONS_SOURCES,
                        SettingsSection.NOTIFICATIONS_BATTERY -> {
                            val monitoredActorsCount by remember(viewModel) {
                                viewModel.allActors.map { it.size }.distinctUntilChanged()
                            }.collectAsStateWithLifecycle(initialValue = viewModel.allActors.value.size)
                            val monitoredStudiosCount by remember(viewModel) {
                                viewModel.allStudios.map { it.size }.distinctUntilChanged()
                            }.collectAsStateWithLifecycle(initialValue = viewModel.allStudios.value.size)
                            val customPornhubCatalogues by viewModel.customPornhubCatalogues.collectAsStateWithLifecycle()
                            val customXhamsterCatalogues by viewModel.customXhamsterCatalogues.collectAsStateWithLifecycle()
                            val deletedCatalogIds by viewModel.deletedCatalogIds.collectAsStateWithLifecycle()
                            val savedOnlyhavenCreatorsCount by remember(viewModel) {
                                viewModel.savedOnlyhavenCreators.map { it.size }.distinctUntilChanged()
                            }.collectAsStateWithLifecycle(initialValue = viewModel.savedOnlyhavenCreators.value.size)
                            val isSendingTestNotification by viewModel.isSendingTestNotification.collectAsStateWithLifecycle()
                            val backgroundSyncState by viewModel.backgroundSyncState.collectAsStateWithLifecycle()

                            val deletedLower = remember(deletedCatalogIds) {
                                deletedCatalogIds.mapTo(HashSet(deletedCatalogIds.size)) {
                                    it.trim().lowercase(java.util.Locale.US)
                                }
                            }
                            val isSexMexDeleted = remember(deletedLower) {
                                com.example.notifications.NotificationSyncEngine.SEXMEX_CATALOG_ID.lowercase(java.util.Locale.US) in deletedLower
                            }
                            val pornhubNotificationItems = remember(customPornhubCatalogues, deletedLower) {
                                customPornhubCatalogues
                                    .filter { it.id.trim().lowercase(java.util.Locale.US) !in deletedLower }
                                    .map { cat ->
                                        WebNotificationCatalogueItem(
                                            id = cat.id,
                                            name = cat.modelName.trim().ifBlank { "Pornhub Catalogue" },
                                            avatarUrl = cat.avatarUrl.trim(),
                                            badgeType = cat.badgeType.trim()
                                        )
                                    }
                            }
                            val xhamsterNotificationItems = remember(customXhamsterCatalogues, deletedLower) {
                                customXhamsterCatalogues
                                    .filter { it.id.trim().lowercase(java.util.Locale.US) !in deletedLower }
                                    .map { cat ->
                                        WebNotificationCatalogueItem(
                                            id = cat.id,
                                            name = cat.modelName.trim().ifBlank { "xHamster Catalogue" },
                                            avatarUrl = cat.avatarUrl.trim(),
                                            badgeType = cat.badgeType.trim()
                                        )
                                    }
                            }

                            val monitoredActorsTotal = monitoredActorsCount +
                                if (backgroundSyncState.onlyhavenNotificationsEnabled) savedOnlyhavenCreatorsCount else 0
                            val monitoredWebCataloguesCount = remember(
                                backgroundSyncState,
                                isSexMexDeleted,
                                pornhubNotificationItems,
                                xhamsterNotificationItems
                            ) {
                                val sexMex = if (backgroundSyncState.sexMexNotificationsEnabled && !isSexMexDeleted) 1 else 0
                                val ph = if (backgroundSyncState.pornhubNotificationsEnabled) {
                                    pornhubNotificationItems.count {
                                        it.id.trim().lowercase(java.util.Locale.US) in backgroundSyncState.enabledPornhubCatalogueIds
                                    }
                                } else 0
                                val xh = if (backgroundSyncState.xhamsterNotificationsEnabled) {
                                    xhamsterNotificationItems.count {
                                        it.id.trim().lowercase(java.util.Locale.US) in backgroundSyncState.enabledXhamsterCatalogueIds
                                    }
                                } else 0
                                sexMex + ph + xh
                            }

                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                when (section) {
                                    SettingsSection.NOTIFICATIONS -> {
                                        SettingsNotificationsHub(
                                            hasPermission = hasNotificationPermission,
                                            monitoredActorsCount = monitoredActorsCount,
                                            monitoredStudiosCount = monitoredStudiosCount,
                                            isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
                                            onNavigateTo = { navigateToSection(it) },
                                            modifier = contentModifier
                                        )
                                    }
                                    SettingsSection.NOTIFICATIONS_PERMISSIONS -> {
                                        SettingsNotificationsPermissionsPage(
                                            hasPermission = hasNotificationPermission,
                                            isSendingTest = isSendingTestNotification,
                                            statusMessage = notificationStatusMessage,
                                            monitoredActorsTotal = monitoredActorsTotal,
                                            monitoredStudiosCount = monitoredStudiosCount,
                                            monitoredWebCataloguesCount = monitoredWebCataloguesCount,
                                            onRequestPermission = {
                                                viewModel.suppressNextBackgroundLock()
                                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                                                    !com.example.data.util.SceneNotificationHelper.shouldOpenSettingsForPermission(context)
                                                ) {
                                                    com.example.data.util.SceneNotificationHelper.markRuntimePermissionRequested(context)
                                                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                                } else {
                                                    com.example.data.util.SceneNotificationHelper.openAppNotificationSettings(context)
                                                }
                                            },
                                            onOpenSystemSettings = {
                                                viewModel.suppressNextBackgroundLock()
                                                com.example.data.util.SceneNotificationHelper.openAppNotificationSettings(context)
                                            },
                                            onSendTestNotification = {
                                                hasNotificationPermission = com.example.data.util.SceneNotificationHelper.hasNotificationPermission(context)
                                                if (!hasNotificationPermission &&
                                                    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                                                    !com.example.data.util.SceneNotificationHelper.shouldOpenSettingsForPermission(context)
                                                ) {
                                                    pendingTestNotificationAfterGrant = true
                                                    viewModel.suppressNextBackgroundLock()
                                                    com.example.data.util.SceneNotificationHelper.markRuntimePermissionRequested(context)
                                                    notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                                } else {
                                                    viewModel.sendRandomTestNotification { entity ->
                                                        notificationStatusMessage = when {
                                                            entity == null -> "Could not fetch a random scene for test notification."
                                                            !hasNotificationPermission -> "Saved to in-app history only (phone notifications disabled): \"${entity.sceneTitle}\""
                                                            else -> "Sent test notification: \"${entity.sceneTitle}\" (${entity.sourceName})"
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = contentModifier
                                        )
                                    }
                                    SettingsSection.NOTIFICATIONS_SOURCES -> {
                                        SettingsNotificationsSourcesPage(
                                            monitoredActorsCount = monitoredActorsCount,
                                            monitoredStudiosCount = monitoredStudiosCount,
                                            sexMexNotificationsEnabled = backgroundSyncState.sexMexNotificationsEnabled,
                                            isSexMexDeleted = isSexMexDeleted,
                                            pornhubNotificationsEnabled = backgroundSyncState.pornhubNotificationsEnabled,
                                            pornhubCatalogues = pornhubNotificationItems,
                                            enabledPornhubCatalogueIds = backgroundSyncState.enabledPornhubCatalogueIds,
                                            xhamsterNotificationsEnabled = backgroundSyncState.xhamsterNotificationsEnabled,
                                            xhamsterCatalogues = xhamsterNotificationItems,
                                            enabledXhamsterCatalogueIds = backgroundSyncState.enabledXhamsterCatalogueIds,
                                            onlyhavenNotificationsEnabled = backgroundSyncState.onlyhavenNotificationsEnabled,
                                            savedOnlyhavenCreatorsCount = savedOnlyhavenCreatorsCount,
                                            onSexMexNotificationsChange = { enabled ->
                                                viewModel.setSexMexNotificationsEnabled(enabled)
                                            },
                                            onPornhubNotificationsChange = { enabled ->
                                                viewModel.setPornhubNotificationsEnabled(enabled)
                                            },
                                            onPornhubCatalogueNotificationChange = { catalogueId, enabled ->
                                                viewModel.setPornhubCatalogueNotificationEnabled(catalogueId, enabled)
                                            },
                                            onXhamsterNotificationsChange = { enabled ->
                                                viewModel.setXhamsterNotificationsEnabled(enabled)
                                            },
                                            onXhamsterCatalogueNotificationChange = { catalogueId, enabled ->
                                                viewModel.setXhamsterCatalogueNotificationEnabled(catalogueId, enabled)
                                            },
                                            onOnlyhavenNotificationsChange = { enabled ->
                                                viewModel.setOnlyhavenNotificationsEnabled(enabled)
                                            },
                                            modifier = contentModifier
                                        )
                                    }
                                    SettingsSection.NOTIFICATIONS_BATTERY -> {
                                        SettingsNotificationsBatteryPage(
                                            smartPowerGuardEnabled = backgroundSyncState.smartPowerGuardEnabled,
                                            isBatteryOptimizationIgnored = isBatteryOptimizationIgnored,
                                            onSmartPowerGuardChange = { enabled ->
                                                viewModel.setSmartPowerGuardEnabled(enabled)
                                            },
                                            onOpenBatteryOptimizationSettings = {
                                                viewModel.suppressNextBackgroundLock()
                                                viewModel.openBatteryOptimizationSettings()
                                            },
                                            modifier = contentModifier
                                        )
                                    }
                                    else -> {}
                                }
                            }
                        }

                        // ---------------------------------------------------------
                        // INTEGRATIONS HUB & SUB-PAGES
                        // ---------------------------------------------------------
                        SettingsSection.INTEGRATIONS -> {
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsIntegrationsHub(
                                    currentSettings = currentSettings,
                                    onNavigateTo = { navigateToSection(it) },
                                    modifier = contentModifier
                                )
                            }
                        }
                        SettingsSection.INTEGRATIONS_DEBRID -> {
                            val scrollState = rememberRestorableScrollState(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled
                            )
                            SettingsIntegrationsDebridContent(
                                currentSettings = currentSettings,
                                latestSettings = latestSettings,
                                scrollState = scrollState,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding,
                                onRegisterFlush = { flushFn -> flushIntegrationsRef.value = flushFn },
                                onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                            )
                        }
                        SettingsSection.INTEGRATIONS_METADATA -> {
                            val scrollState = rememberRestorableScrollState(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled
                            )
                            SettingsIntegrationsMetadataContent(
                                currentSettings = currentSettings,
                                latestSettings = latestSettings,
                                scrollState = scrollState,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding,
                                settingsColors = settingsColors,
                                onRegisterFlush = { flushFn -> flushIntegrationsRef.value = flushFn },
                                onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                            )
                        }
                        SettingsSection.INTEGRATIONS_AI -> {
                            val scrollState = rememberRestorableScrollState(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled
                            )
                            SettingsIntegrationsAiContent(
                                currentSettings = currentSettings,
                                latestSettings = latestSettings,
                                scrollState = scrollState,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding,
                                settingsColors = settingsColors,
                                onRegisterFlush = { flushFn -> flushIntegrationsRef.value = flushFn },
                                onUpdateSettings = { transform -> viewModel.updateSettings(transform) }
                            )
                        }

                        // ---------------------------------------------------------
                        // ACCOUNT & SAMPLE DATASET
                        // ---------------------------------------------------------
                        SettingsSection.PROFILE -> {
                            val scrollState = rememberRestorableScrollState(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .imePadding()
                                    .verticalScroll(scrollState)
                                    .padding(top = contentTopPadding, bottom = subSectionBottomPadding)
                            ) {
                                DataBackupSection(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 600.dp)
                                        .padding(horizontal = SettingsTokens.PageGutter),
                                    onExportJson = { viewModel.exportDataJson() },
                                    onImportJson = { jsonStr -> viewModel.importJsonData(jsonStr) },
                                    onExportBytes = { viewModel.exportDataBytes() },
                                    onImportBytes = { bytes -> viewModel.importBackupBytes(bytes) },
                                    supabaseSyncState = supabaseSyncState,
                                    onSupabaseSignIn = { identifier, pwd -> viewModel.supabaseSignIn(identifier, pwd) },
                                    onSupabaseSignUp = { username, email, pwd -> viewModel.supabaseSignUp(username, email, pwd) },
                                    onSupabaseVerifyOtp = { email, otp -> viewModel.supabaseVerifyEmailOtp(email, otp) },
                                    onSupabaseResendConfirmation = { email -> viewModel.supabaseResendConfirmation(email) },
                                    onSupabaseDismissConfirmation = { viewModel.supabaseDismissConfirmationBanner() },
                                    onClearSupabaseStatus = { viewModel.clearSupabaseStatus() },
                                    onSupabaseSignOut = { viewModel.supabaseSignOut() },
                                    onUpdateSupabaseAvatarProfile = { url, x, y, z -> viewModel.updateSupabaseAvatarProfile(url, x, y, z) },
                                    onUpdateSupabaseProfileMedia = { avatarUrl, ax, ay, az, bgUrl, bx, by, bz ->
                                        viewModel.updateSupabaseProfileMedia(
                                            rawAvatarUrl = avatarUrl,
                                            avatarPosX = ax,
                                            avatarPosY = ay,
                                            avatarZoom = az,
                                            rawBackgroundUrl = bgUrl,
                                            backgroundPosX = bx,
                                            backgroundPosY = by,
                                            backgroundZoom = bz
                                        )
                                    },
                                    onVerifySupabasePassword = { pwd -> viewModel.verifySupabaseAccountPassword(pwd) },
                                    onDeleteSupabaseAccount = { verifiedPwd -> viewModel.deleteSupabaseAccount(verifiedPwd) },
                                    onSupabaseSyncNow = { viewModel.requestManualSupabaseUpload() },
                                    onSupabaseRestoreNow = { viewModel.restoreFromSupabaseNow() },
                                    onToggleSupabaseAutoSync = { enabled -> viewModel.setSupabaseAutoSync(enabled) },
                                    onRefreshBackupEstimate = { viewModel.refreshBackupSizeEstimate() },
                                    onRetryCloudVerification = { viewModel.retryCloudVerificationAndSync() },
                                    onResolveConflictSmartMerge = { viewModel.resolveSupabaseConflictSmartMerge() },
                                    onResolveConflictRestore = { viewModel.resolveSupabaseConflictRestore() },
                                    onResolveConflictOverwrite = { viewModel.resolveSupabaseConflictOverwrite() },
                                    onDismissConflictPrompt = { viewModel.dismissSupabaseConflictPrompt() },
                                    onCreateManualSnapshot = { viewModel.createManualSnapshotNow() },
                                    onRestoreSnapshot = { snapshotId, smartMerge -> viewModel.restoreSnapshotById(snapshotId, smartMerge) },
                                    onDeleteSnapshot = { snapshotId -> viewModel.deleteSnapshotById(snapshotId) },
                                    openRestoreHistoryRequest = openRestoreHistoryRequest,
                                    onOpenRestoreHistoryHandled = { openRestoreHistoryRequest = false },
                                    onBeforeExternalActivityLaunch = { viewModel.suppressNextBackgroundLock() }
                                )
                            }
                        }
                        SettingsSection.SAMPLE_DATA -> {
                            val isProcessingSampleData by viewModel.isProcessingSampleData.collectAsStateWithLifecycle()
                            SettingsScrollableContainer(
                                scrollKey = "settings_scroll_${section.name}",
                                viewModel = viewModel,
                                isReady = isPageSettled,
                                contentTopPadding = contentTopPadding,
                                contentBottomPadding = subSectionBottomPadding
                            ) { contentModifier ->
                                SettingsSampleDataSection(
                                    modifier = contentModifier,
                                    sampleDataStatus = sampleDataStatus,
                                    accentColor = accent,
                                    isProcessing = isProcessingSampleData,
                                    onLoadSample = {
                                        viewModel.importSampleDataset { count ->
                                            sampleDataStatus = "Loaded $count sample scenes successfully!"
                                        }
                                    },
                                    onClearSample = {
                                        viewModel.clearSampleDataset { count ->
                                            sampleDataStatus = "Cleared $count sample scenes!"
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            SettingsTopBar(
                currentSection = currentSection,
                statusBarTopPadding = statusBarTopPadding,
                onBack = { handleBack() },
                onAddCatalogue = if (currentSection == SettingsSection.CATALOGUES_ORDER) {
                    { showAddCatalogueSheet = true }
                } else {
                    null
                },
                onRestoreHistory = if (currentSection == SettingsSection.PROFILE && supabaseSyncState.isAuthenticated) {
                    { openRestoreHistoryRequest = true }
                } else {
                    null
                },
                restoreHistoryEnabled = !(supabaseSyncState.isSyncing ||
                    supabaseSyncState.isRestoring ||
                    supabaseSyncState.isDeletingAccount),
                colors = settingsColors,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

@Composable
private fun SettingsScrollableContainer(
    scrollKey: String,
    viewModel: MainViewModel,
    isReady: Boolean,
    contentTopPadding: Dp,
    contentBottomPadding: Dp,
    content: @Composable (Modifier) -> Unit
) {
    val scrollState = rememberRestorableScrollState(
        scrollKey = scrollKey,
        viewModel = viewModel,
        isReady = isReady
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = contentTopPadding, bottom = contentBottomPadding)
    ) {
        content(
            Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = SettingsTokens.PageGutter)
        )
    }
}

@Composable
private fun SettingsIntegrationsDebridContent(
    currentSettings: SettingsEntity,
    latestSettings: SettingsEntity,
    scrollState: androidx.compose.foundation.ScrollState,
    contentTopPadding: Dp,
    contentBottomPadding: Dp,
    onRegisterFlush: ((() -> Unit)?) -> Unit,
    onUpdateSettings: ((SettingsEntity) -> SettingsEntity) -> Unit
) {
    var torboxKey by remember { mutableStateOf(currentSettings.torboxApiKey) }
    var lastPersistedTorboxKey by remember { mutableStateOf(currentSettings.torboxApiKey) }
    var rdKey by remember { mutableStateOf(currentSettings.realDebridApiKey) }
    var lastPersistedRdKey by remember { mutableStateOf(currentSettings.realDebridApiKey) }

    LaunchedEffect(currentSettings.torboxApiKey) {
        if (currentSettings.torboxApiKey != lastPersistedTorboxKey) {
            torboxKey = currentSettings.torboxApiKey
            lastPersistedTorboxKey = currentSettings.torboxApiKey
        }
    }
    LaunchedEffect(currentSettings.realDebridApiKey) {
        if (currentSettings.realDebridApiKey != lastPersistedRdKey) {
            rdKey = currentSettings.realDebridApiKey
            lastPersistedRdKey = currentSettings.realDebridApiKey
        }
    }

    val flushPendingEdits by rememberUpdatedState(newValue = {
        val sanitizedRd = com.example.network.debrid.RealDebridProvider.sanitizeApiKey(rdKey)
        val sanitizedTorbox = com.example.network.debrid.RealDebridProvider.sanitizeApiKey(torboxKey)
        val base = latestSettings
        if (sanitizedRd != base.realDebridApiKey || sanitizedTorbox != base.torboxApiKey) {
            lastPersistedRdKey = sanitizedRd
            lastPersistedTorboxKey = sanitizedTorbox
            onUpdateSettings { latest ->
                latest.copy(
                    realDebridApiKey = sanitizedRd,
                    torboxApiKey = sanitizedTorbox
                )
            }
        }
    })

    DisposableEffect(Unit) {
        onRegisterFlush { flushPendingEdits() }
        onDispose {
            flushPendingEdits()
            onRegisterFlush(null)
        }
    }

    val hasPendingEdits = rdKey != lastPersistedRdKey || torboxKey != lastPersistedTorboxKey
    LaunchedEffect(hasPendingEdits, rdKey, torboxKey) {
        if (!hasPendingEdits) return@LaunchedEffect
        delay(250L)
        flushPendingEdits()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(scrollState)
            .padding(top = contentTopPadding, bottom = contentBottomPadding)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = SettingsTokens.PageGutter),
            verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
        ) {
            IntegrationsDropdownDebridSection(
                modifier = Modifier.fillMaxWidth(),
                realDebridKey = rdKey,
                onRealDebridKeyChange = { rdKey = it },
                torboxKey = torboxKey,
                onTorboxKeyChange = { torboxKey = it },
                debridOrder = currentSettings.debridOrder,
                onDebridOrderChange = { nextOrder ->
                    flushPendingEdits()
                    onUpdateSettings { it.copy(debridOrder = nextOrder) }
                }
            )
        }
    }
}

@Composable
private fun SettingsIntegrationsMetadataContent(
    currentSettings: SettingsEntity,
    latestSettings: SettingsEntity,
    scrollState: androidx.compose.foundation.ScrollState,
    contentTopPadding: Dp,
    contentBottomPadding: Dp,
    settingsColors: SettingsColors,
    onRegisterFlush: ((() -> Unit)?) -> Unit,
    onUpdateSettings: ((SettingsEntity) -> SettingsEntity) -> Unit
) {
    var stashDbKey by remember { mutableStateOf(currentSettings.stashDbApiKey) }
    var lastPersistedStashDbKey by remember { mutableStateOf(currentSettings.stashDbApiKey) }
    var showStashDbKey by remember { mutableStateOf(false) }
    var javstashKey by remember { mutableStateOf(currentSettings.javstashApiKey) }
    var lastPersistedJavstashKey by remember { mutableStateOf(currentSettings.javstashApiKey) }
    var showJavstashKey by remember { mutableStateOf(false) }

    LaunchedEffect(currentSettings.stashDbApiKey) {
        if (currentSettings.stashDbApiKey != lastPersistedStashDbKey) {
            stashDbKey = currentSettings.stashDbApiKey
            lastPersistedStashDbKey = currentSettings.stashDbApiKey
        }
    }
    LaunchedEffect(currentSettings.javstashApiKey) {
        if (currentSettings.javstashApiKey != lastPersistedJavstashKey) {
            javstashKey = currentSettings.javstashApiKey
            lastPersistedJavstashKey = currentSettings.javstashApiKey
        }
    }

    val flushPendingEdits by rememberUpdatedState(newValue = {
        val trimmedStash = stashDbKey.trim()
        val trimmedJav = javstashKey.trim()
        val base = latestSettings
        if (trimmedStash != base.stashDbApiKey || trimmedJav != base.javstashApiKey) {
            lastPersistedStashDbKey = trimmedStash
            lastPersistedJavstashKey = trimmedJav
            onUpdateSettings { latest ->
                latest.copy(
                    stashDbApiKey = trimmedStash,
                    javstashApiKey = trimmedJav
                )
            }
        }
    })

    DisposableEffect(Unit) {
        onRegisterFlush { flushPendingEdits() }
        onDispose {
            flushPendingEdits()
            onRegisterFlush(null)
        }
    }

    val hasPendingEdits = stashDbKey != lastPersistedStashDbKey || javstashKey != lastPersistedJavstashKey
    LaunchedEffect(hasPendingEdits, stashDbKey, javstashKey) {
        if (!hasPendingEdits) return@LaunchedEffect
        delay(250L)
        flushPendingEdits()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(scrollState)
            .padding(top = contentTopPadding, bottom = contentBottomPadding)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = SettingsTokens.PageGutter),
            verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
        ) {
            Column {
                SettingsSectionHeader(text = "Metadata")
                GroupedCard {
                    SettingsApiKeyField(
                        label = "StashDB API Key",
                        value = stashDbKey,
                        onValueChange = { stashDbKey = it },
                        placeholder = "Paste StashDB API token here...",
                        helperText = "Get API key from stashdb.org profile",
                        isVisible = showStashDbKey,
                        onToggleVisibility = { showStashDbKey = !showStashDbKey },
                        testTag = "stashdb_api_key_input",
                        colors = settingsColors
                    )
                    SettingsDivider()
                    SettingsApiKeyField(
                        label = "JAVStash.org API Key",
                        value = javstashKey,
                        onValueChange = { javstashKey = it },
                        placeholder = "Paste JAVStash.org API token here...",
                        helperText = "Get API key from javstash.org profile",
                        isVisible = showJavstashKey,
                        onToggleVisibility = { showJavstashKey = !showJavstashKey },
                        testTag = "javstash_api_key_input",
                        colors = settingsColors
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsIntegrationsAiContent(
    currentSettings: SettingsEntity,
    latestSettings: SettingsEntity,
    scrollState: androidx.compose.foundation.ScrollState,
    contentTopPadding: Dp,
    contentBottomPadding: Dp,
    settingsColors: SettingsColors,
    onRegisterFlush: ((() -> Unit)?) -> Unit,
    onUpdateSettings: ((SettingsEntity) -> SettingsEntity) -> Unit
) {
    var geminiKey by remember { mutableStateOf(currentSettings.geminiApiKey) }
    var lastPersistedGeminiKey by remember { mutableStateOf(currentSettings.geminiApiKey) }
    var showGeminiKey by remember { mutableStateOf(false) }

    LaunchedEffect(currentSettings.geminiApiKey) {
        if (currentSettings.geminiApiKey != lastPersistedGeminiKey) {
            geminiKey = currentSettings.geminiApiKey
            lastPersistedGeminiKey = currentSettings.geminiApiKey
        }
    }

    val flushPendingEdits by rememberUpdatedState(newValue = {
        val trimmedGemini = geminiKey.trim()
        val base = latestSettings
        if (trimmedGemini != base.geminiApiKey) {
            lastPersistedGeminiKey = trimmedGemini
            onUpdateSettings { latest ->
                latest.copy(geminiApiKey = trimmedGemini)
            }
        }
    })

    DisposableEffect(Unit) {
        onRegisterFlush { flushPendingEdits() }
        onDispose {
            flushPendingEdits()
            onRegisterFlush(null)
        }
    }

    val hasPendingEdits = geminiKey != lastPersistedGeminiKey
    LaunchedEffect(hasPendingEdits, geminiKey) {
        if (!hasPendingEdits) return@LaunchedEffect
        delay(250L)
        flushPendingEdits()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(scrollState)
            .padding(top = contentTopPadding, bottom = contentBottomPadding)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = SettingsTokens.PageGutter),
            verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
        ) {
            Column {
                SettingsSectionHeader(text = "AI Subtitle & Manhwa Translation")
                GroupedCard {
                    SettingsApiKeyField(
                        label = "Gemini API Key",
                        value = geminiKey,
                        onValueChange = { geminiKey = it },
                        placeholder = "Paste Gemini API key here...",
                        helperText = "Used for Kanime English-to-Arabic subtitles and AI Manhwa translation (Google AI Studio)",
                        isVisible = showGeminiKey,
                        onToggleVisibility = { showGeminiKey = !showGeminiKey },
                        testTag = "gemini_api_key_input",
                        colors = settingsColors
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsApiKeyField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    helperText: String,
    isVisible: Boolean,
    onToggleVisibility: () -> Unit,
    testTag: String,
    colors: SettingsColors
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp, horizontal = 20.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = colors.textPrimary
        )

        Spacer(modifier = Modifier.height(10.dp))

        SettingsCapsuleTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            colors = colors,
            leadingIcon = {
                Icon(
                    imageVector = appIcon(AppIconRole.KEY),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(19.dp)
                )
            },
            trailingIcon = {
                IconButton(
                    onClick = onToggleVisibility,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = appIcon(if (isVisible) AppIconRole.VISIBILITY_OFF else AppIconRole.VISIBILITY),
                        contentDescription = if (isVisible) "Hide API Key" else "Show API Key",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            visualTransformation = if (isVisible) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )

        Text(
            text = helperText,
            fontSize = 12.sp,
            color = colors.textSecondary,
            modifier = Modifier.padding(start = 6.dp, top = 7.dp)
        )
    }
}
