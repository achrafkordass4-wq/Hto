package com.example.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entity.SettingsEntity
import com.example.network.GoogleTranslateService
import com.example.ui.SettingsSection
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.appIcon

// -----------------------------------------------------------------------------
// CAPTIONS HUB & SUB-PAGES
// -----------------------------------------------------------------------------

@Composable
fun SettingsCaptionsHub(
    currentSettings: SettingsEntity,
    onNavigateTo: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "By Content Area")
            GroupedCard {
                SettingsRow(
                    title = "JAV & Video Subtitles",
                    iconRole = AppIconRole.SUBTITLE_CAT,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.CAPTIONS_SUBTITLES) },
                    modifier = Modifier.testTag("settings_captions_subtitles_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Description Translation",
                    iconRole = AppIconRole.TRANSLATE,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.CAPTIONS_DESCRIPTIONS) },
                    modifier = Modifier.testTag("settings_captions_descriptions_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Manhwa Reader",
                    iconRole = AppIconRole.BOOK_OPEN,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.CAPTIONS_MANHWA) },
                    modifier = Modifier.testTag("settings_captions_manhwa_row")
                )
            }
        }
    }
}

@Composable
fun SettingsCaptionsSubtitlesPage(
    enableSubtitleCat: Boolean,
    onEnableSubtitleCatChange: (Boolean) -> Unit,
    preferredCaptionLang: String,
    onPreferredCaptionLangChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    var showPreferredCaptionLangDialog by remember { mutableStateOf(false) }
    val preferredCaptionDisplay = remember(preferredCaptionLang) {
        GoogleTranslateService.getLanguageDisplayName(preferredCaptionLang)
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Subtitle Source")
            GroupedCard {
                SettingsRow(
                    title = "SubtitleCat",
                    iconRole = AppIconRole.SUBTITLE_CAT,
                    trailing = {
                        AppSwitch(
                            checked = enableSubtitleCat,
                            onCheckedChange = onEnableSubtitleCatChange,
                            modifier = Modifier.testTag("subtitlecat_switch")
                        )
                    },
                    onClick = { onEnableSubtitleCatChange(!enableSubtitleCat) },
                    modifier = Modifier.testTag("subtitlecat_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Preferred Language",
                    iconRole = AppIconRole.LANGUAGE_WEB,
                    trailing = {
                        SettingsValueChevron(
                            value = preferredCaptionDisplay,
                            colors = settingsColors
                        )
                    },
                    onClick = { showPreferredCaptionLangDialog = true },
                    modifier = Modifier.testTag("preferred_caption_language_row")
                )
            }
            SettingsFooterCaption(
                text = "Automatically capture JAV subtitles by code from subtitlecat.com in your preferred language."
            )
        }
    }

    if (showPreferredCaptionLangDialog) {
        SystemLocalesLanguagePickerDialog(
            title = "Preferred Subtitle Language",
            selectedLanguageCode = preferredCaptionLang,
            onSelectLanguage = onPreferredCaptionLangChange,
            onDismiss = { showPreferredCaptionLangDialog = false },
            dialogTestTag = "preferred_caption_lang_dialog"
        )
    }
}

@Composable
fun SettingsCaptionsDescriptionsPage(
    translateDescriptions: Boolean,
    onTranslateDescriptionsChange: (Boolean) -> Unit,
    descriptionTargetLang: String,
    onDescriptionTargetLangChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    var showDescriptionTargetLangDialog by remember { mutableStateOf(false) }
    val descriptionTargetDisplay = remember(descriptionTargetLang) {
        GoogleTranslateService.getLanguageDisplayName(descriptionTargetLang)
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Scene Details & Kanime")
            GroupedCard {
                SettingsRow(
                    title = "Translate Descriptions",
                    iconRole = AppIconRole.TRANSLATE,
                    trailing = {
                        AppSwitch(
                            checked = translateDescriptions,
                            onCheckedChange = onTranslateDescriptionsChange,
                            modifier = Modifier.testTag("translate_descriptions_switch")
                        )
                    },
                    onClick = { onTranslateDescriptionsChange(!translateDescriptions) },
                    modifier = Modifier.testTag("translate_descriptions_row")
                )

                SettingsExpandableVisibility(visible = translateDescriptions) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Target Language",
                            iconRole = AppIconRole.LANGUAGE_WEB,
                            trailing = {
                                SettingsValueChevron(
                                    value = descriptionTargetDisplay,
                                    colors = settingsColors
                                )
                            },
                            onClick = { showDescriptionTargetLangDialog = true },
                            modifier = Modifier.testTag("description_target_language_row")
                        )
                    }
                }
            }
            SettingsFooterCaption(
                text = "Translate scene and episode descriptions online with Google Translate in Scene Details and Kanime."
            )
        }
    }

    if (showDescriptionTargetLangDialog) {
        SystemLocalesLanguagePickerDialog(
            title = "Description Target Language",
            selectedLanguageCode = descriptionTargetLang,
            onSelectLanguage = onDescriptionTargetLangChange,
            onDismiss = { showDescriptionTargetLangDialog = false },
            dialogTestTag = "description_target_lang_dialog"
        )
    }
}

@Composable
fun SettingsCaptionsManhwaPage(
    manhwaTranslationTargetLang: String,
    onManhwaTranslationTargetLangChange: (String) -> Unit,
    manhwaTranslationProvider: String,
    onManhwaTranslationProviderChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    var showManhwaTargetLangDialog by remember { mutableStateOf(false) }
    var showManhwaProviderDialog by remember { mutableStateOf(false) }

    val manhwaTargetDisplay = remember(manhwaTranslationTargetLang) {
        GoogleTranslateService.getLanguageDisplayName(manhwaTranslationTargetLang)
    }
    val manhwaProviderDisplay = remember(manhwaTranslationProvider) {
        if (manhwaTranslationProvider.equals("AI", ignoreCase = true)) {
            "AI (Gemini)"
        } else {
            "Google Translate"
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Manhwa Reader")
            GroupedCard {
                SettingsRow(
                    title = "Target Language",
                    iconRole = AppIconRole.LANGUAGE_WEB,
                    trailing = {
                        SettingsValueChevron(
                            value = manhwaTargetDisplay,
                            colors = settingsColors
                        )
                    },
                    onClick = { showManhwaTargetLangDialog = true },
                    modifier = Modifier.testTag("manhwa_translation_language_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Translation Engine",
                    iconRole = AppIconRole.TRANSLATE,
                    trailing = {
                        SettingsValueChevron(
                            value = manhwaProviderDisplay,
                            colors = settingsColors
                        )
                    },
                    onClick = { showManhwaProviderDialog = true },
                    modifier = Modifier.testTag("manhwa_translation_engine_row")
                )
            }
            SettingsFooterCaption(
                text = "Choose target language and engine (Google Translate or Gemini AI from Integrations) when translating Manhwa chapters in the reader."
            )
        }
    }

    if (showManhwaTargetLangDialog) {
        SystemLocalesLanguagePickerDialog(
            title = "Manhwa Target Language",
            selectedLanguageCode = manhwaTranslationTargetLang,
            onSelectLanguage = onManhwaTranslationTargetLangChange,
            onDismiss = { showManhwaTargetLangDialog = false },
            dialogTestTag = "manhwa_target_lang_dialog"
        )
    }

    if (showManhwaProviderDialog) {
        ManhwaTranslationEnginePickerDialog(
            selectedProvider = manhwaTranslationProvider,
            onSelectProvider = onManhwaTranslationProviderChange,
            onDismiss = { showManhwaProviderDialog = false }
        )
    }
}

// -----------------------------------------------------------------------------
// CATALOGUES MANAGEMENT HUB
// -----------------------------------------------------------------------------

@Composable
fun SettingsCataloguesHub(
    currentSettings: SettingsEntity,
    onNavigateTo: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Catalogues & Feeds")
            GroupedCard {
                SettingsRow(
                    title = "Home Catalogues & Order",
                    iconRole = AppIconRole.SETTINGS_CATALOGUES,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.CATALOGUES_ORDER) },
                    modifier = Modifier.testTag("settings_catalogues_order_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Landscape Card Logos",
                    iconRole = AppIconRole.IMAGE,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.CATALOGUES_LOGOS) },
                    modifier = Modifier.testTag("settings_catalogues_logos_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Content & Feed Filters",
                    iconRole = AppIconRole.SETTINGS_FILTER,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.CATALOGUES_FILTERS) },
                    modifier = Modifier.testTag("settings_catalogues_filters_row")
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// NOTIFICATIONS HUB & SUB-PAGES
// -----------------------------------------------------------------------------

@Composable
fun SettingsNotificationsHub(
    hasPermission: Boolean,
    monitoredActorsCount: Int,
    monitoredStudiosCount: Int,
    isBatteryOptimizationIgnored: Boolean,
    onNavigateTo: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Alerts & Background Sync")
            GroupedCard {
                SettingsRow(
                    title = "Alerts & Permissions",
                    iconRole = AppIconRole.NOTIFICATION,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.NOTIFICATIONS_PERMISSIONS) },
                    modifier = Modifier.testTag("settings_notifications_permissions_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Monitored Sources",
                    iconRole = AppIconRole.LANGUAGE_WEB,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.NOTIFICATIONS_SOURCES) },
                    modifier = Modifier.testTag("settings_notifications_sources_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Background & Battery",
                    iconRole = AppIconRole.TUNE,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.NOTIFICATIONS_BATTERY) },
                    modifier = Modifier.testTag("settings_notifications_battery_row")
                )
            }
        }
    }
}

@Composable
fun SettingsNotificationsPermissionsPage(
    hasPermission: Boolean,
    isSendingTest: Boolean,
    statusMessage: String,
    monitoredActorsTotal: Int,
    monitoredStudiosCount: Int,
    monitoredWebCataloguesCount: Int,
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onSendTestNotification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    val allowSummaryText = remember(monitoredActorsTotal, monitoredStudiosCount, monitoredWebCataloguesCount) {
        if (monitoredWebCataloguesCount > 0) {
            "Be notified when new scenes are released for your $monitoredActorsTotal actors, $monitoredStudiosCount studios, and $monitoredWebCataloguesCount enabled web catalogue${if (monitoredWebCataloguesCount == 1) "" else "s"}."
        } else {
            "Be notified when new scenes are released for your $monitoredActorsTotal actors and $monitoredStudiosCount studios."
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            GroupedCard {
                SettingsRow(
                    title = "Allow notifications",
                    trailing = {
                        AppSwitch(
                            checked = hasPermission,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled && !hasPermission) {
                                    onRequestPermission()
                                } else {
                                    onOpenSystemSettings()
                                }
                            },
                            modifier = Modifier.testTag("settings_allow_notifications_switch")
                        )
                    },
                    onClick = if (hasPermission) onOpenSystemSettings else onRequestPermission,
                    modifier = Modifier.testTag("settings_grant_notification_permission_button")
                )
            }
            SettingsFooterCaption(text = allowSummaryText)
        }

        Column {
            SettingsSectionHeader(text = "Testing")
            GroupedCard {
                SettingsRow(
                    title = if (isSendingTest) "Sending Test Notification..." else "Send Test Notification",
                    subtitle = "Preview a real scene notification on this device",
                    iconRole = AppIconRole.NOTIFICATION,
                    trailing = {
                        if (isSendingTest) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = settingsColors.textPrimary
                            )
                        } else {
                            SettingsNavigationChevron()
                        }
                    },
                    onClick = if (isSendingTest) null else onSendTestNotification,
                    modifier = Modifier.testTag("settings_send_test_notification_button")
                )

                SettingsExpandableVisibility(
                    visible = statusMessage.isNotBlank(),
                    label = "notification_status_feedback"
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsDivider()
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            ),
                            color = settingsColors.textSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                        )
                    }
                }
            }
            SettingsFooterCaption(
                text = "Sends a sample alert immediately so you can confirm sound and notification delivery."
            )
        }
    }
}

@Composable
fun SettingsNotificationsSourcesPage(
    monitoredActorsCount: Int,
    monitoredStudiosCount: Int,
    sexMexNotificationsEnabled: Boolean,
    isSexMexDeleted: Boolean,
    pornhubNotificationsEnabled: Boolean,
    pornhubCatalogues: List<WebNotificationCatalogueItem>,
    enabledPornhubCatalogueIds: Set<String>,
    xhamsterNotificationsEnabled: Boolean,
    xhamsterCatalogues: List<WebNotificationCatalogueItem>,
    enabledXhamsterCatalogueIds: Set<String>,
    onlyhavenNotificationsEnabled: Boolean,
    savedOnlyhavenCreatorsCount: Int,
    onSexMexNotificationsChange: (Boolean) -> Unit,
    onPornhubNotificationsChange: (Boolean) -> Unit,
    onPornhubCatalogueNotificationChange: (String, Boolean) -> Unit,
    onXhamsterNotificationsChange: (Boolean) -> Unit,
    onXhamsterCatalogueNotificationChange: (String, Boolean) -> Unit,
    onOnlyhavenNotificationsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Followed Actors & Studios")
            GroupedCard {
                SettingsRow(
                    title = "Followed Actors",
                    subtitle = "Automatically monitored for new releases",
                    iconRole = AppIconRole.ACTOR,
                    trailing = {
                        Text(
                            text = "$monitoredActorsCount",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = settingsColors.textSecondary
                        )
                    }
                )
                SettingsDivider()
                SettingsRow(
                    title = "Followed Studios",
                    subtitle = "Automatically monitored for new releases",
                    iconRole = AppIconRole.STUDIO,
                    trailing = {
                        Text(
                            text = "$monitoredStudiosCount",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = settingsColors.textSecondary
                        )
                    }
                )
            }
        }

        WebNotificationSourcesSection(
            sexMexEnabled = sexMexNotificationsEnabled,
            isSexMexDeleted = isSexMexDeleted,
            pornhubEnabled = pornhubNotificationsEnabled,
            pornhubCatalogues = pornhubCatalogues,
            enabledPornhubCatalogueIds = enabledPornhubCatalogueIds,
            xhamsterEnabled = xhamsterNotificationsEnabled,
            xhamsterCatalogues = xhamsterCatalogues,
            enabledXhamsterCatalogueIds = enabledXhamsterCatalogueIds,
            onlyhavenEnabled = onlyhavenNotificationsEnabled,
            savedOnlyhavenCreatorsCount = savedOnlyhavenCreatorsCount,
            onSexMexEnabledChange = onSexMexNotificationsChange,
            onPornhubEnabledChange = onPornhubNotificationsChange,
            onPornhubCatalogueToggle = onPornhubCatalogueNotificationChange,
            onXhamsterEnabledChange = onXhamsterNotificationsChange,
            onXhamsterCatalogueToggle = onXhamsterCatalogueNotificationChange,
            onOnlyhavenEnabledChange = onOnlyhavenNotificationsChange,
            settingsColors = settingsColors
        )
    }
}

@Composable
fun SettingsNotificationsBatteryPage(
    smartPowerGuardEnabled: Boolean,
    isBatteryOptimizationIgnored: Boolean,
    onSmartPowerGuardChange: (Boolean) -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Battery protection")
            GroupedCard {
                SettingsRow(
                    title = "Smart Power Guard",
                    trailing = {
                        AppSwitch(
                            checked = smartPowerGuardEnabled,
                            onCheckedChange = onSmartPowerGuardChange,
                            modifier = Modifier.testTag("settings_smart_power_guard_switch")
                        )
                    },
                    onClick = { onSmartPowerGuardChange(!smartPowerGuardEnabled) },
                    modifier = Modifier.testTag("settings_smart_power_guard_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Battery Optimization",
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (isBatteryOptimizationIgnored) "Unrestricted" else "Optimize",
                                color = if (isBatteryOptimizationIgnored) {
                                    settingsColors.textSecondary
                                } else {
                                    settingsColors.danger
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            SettingsNavigationChevron()
                        }
                    },
                    onClick = onOpenBatteryOptimizationSettings,
                    modifier = Modifier.testTag("settings_battery_optimization_button")
                )
            }
            SettingsFooterCaption(
                text = "Smart Power Guard pauses automatic checks on Low Battery, Battery Saver, or Data Saver. Set Battery Optimization to Unrestricted for timely closed-app alerts."
            )
        }
    }
}

// -----------------------------------------------------------------------------
// PRIVACY HUB & SUB-PAGES
// -----------------------------------------------------------------------------

@Composable
fun SettingsPrivacyHub(
    isPasscodeEnabled: Boolean,
    betaTestPrivacy: Boolean,
    onNavigateTo: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Security & Privacy")
            GroupedCard {
                SettingsRow(
                    title = "App Passcode Lock",
                    iconRole = if (isPasscodeEnabled) AppIconRole.LOCK else AppIconRole.LOCK_OPEN,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.PRIVACY_APP_LOCK) },
                    modifier = Modifier.testTag("settings_privacy_app_lock_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Media & Cover Blur",
                    iconRole = AppIconRole.VISIBILITY_OFF,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.PRIVACY_MEDIA_BLUR) },
                    modifier = Modifier.testTag("settings_privacy_media_blur_row")
                )
            }
        }
    }
}

@Composable
fun SettingsPrivacyAppLockPage(
    isPasscodeEnabled: Boolean,
    passcodeHash: String,
    onEnablePasscode: (String) -> Unit,
    onDisablePasscode: () -> Unit,
    onChangePasscode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeDialogMode by remember { mutableStateOf<PasscodeDialogMode?>(null) }

    if (activeDialogMode != null) {
        PasscodeSetupDialog(
            mode = activeDialogMode!!,
            storedHash = passcodeHash,
            onSuccess = { newPin ->
                when (activeDialogMode) {
                    PasscodeDialogMode.SETUP_NEW -> {
                        if (newPin != null) onEnablePasscode(newPin)
                    }
                    PasscodeDialogMode.VERIFY_TO_DISABLE -> {
                        onDisablePasscode()
                    }
                    PasscodeDialogMode.CHANGE_OLD, PasscodeDialogMode.CHANGE_NEW -> {
                        if (newPin != null) onChangePasscode(newPin)
                    }
                    null -> {}
                }
                activeDialogMode = null
            },
            onDismiss = { activeDialogMode = null }
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "App Security")
            GroupedCard {
                SettingsRow(
                    title = "App Passcode Lock",
                    imageVector = appIcon(if (isPasscodeEnabled) AppIconRole.LOCK else AppIconRole.LOCK_OPEN),
                    trailing = {
                        AppSwitch(
                            checked = isPasscodeEnabled,
                            onCheckedChange = { enable ->
                                activeDialogMode = if (enable) {
                                    PasscodeDialogMode.SETUP_NEW
                                } else {
                                    PasscodeDialogMode.VERIFY_TO_DISABLE
                                }
                            },
                            modifier = Modifier.testTag("app_passcode_switch")
                        )
                    },
                    onClick = {
                        activeDialogMode = if (isPasscodeEnabled) {
                            PasscodeDialogMode.VERIFY_TO_DISABLE
                        } else {
                            PasscodeDialogMode.SETUP_NEW
                        }
                    }
                )

                SettingsExpandableVisibility(visible = isPasscodeEnabled) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SettingsDivider()
                        SettingsRow(
                            title = "Change Passcode",
                            imageVector = appIcon(AppIconRole.KEY),
                            trailing = { SettingsNavigationChevron() },
                            onClick = { activeDialogMode = PasscodeDialogMode.CHANGE_OLD }
                        )
                    }
                }
            }
            SettingsFooterCaption(
                text = if (isPasscodeEnabled) {
                    "Application is protected by a 4-digit numeric code required upon launch."
                } else {
                    "Protect access to the app with a 4-digit numeric passcode on launch."
                }
            )
        }
    }
}

@Composable
fun SettingsPrivacyMediaBlurPage(
    betaTestPrivacy: Boolean,
    onBetaTestPrivacyChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Media Privacy")
            GroupedCard {
                SettingsRow(
                    title = "Beta Test Privacy",
                    trailing = {
                        AppSwitch(
                            checked = betaTestPrivacy,
                            onCheckedChange = onBetaTestPrivacyChange,
                            modifier = Modifier.testTag("beta_test_privacy_switch")
                        )
                    },
                    onClick = { onBetaTestPrivacyChange(!betaTestPrivacy) }
                )
            }
            SettingsFooterCaption(
                text = "Applies a privacy blur to obscure image content across all screens while keeping browsing active."
            )
        }
    }
}

// -----------------------------------------------------------------------------
// INTEGRATIONS HUB
// -----------------------------------------------------------------------------

@Composable
fun SettingsIntegrationsHub(
    currentSettings: SettingsEntity,
    onNavigateTo: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Connected Services")
            GroupedCard {
                SettingsRow(
                    title = "Debrid Services",
                    iconRole = AppIconRole.CLOUD_SYNC,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.INTEGRATIONS_DEBRID) },
                    modifier = Modifier.testTag("settings_integrations_debrid_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Metadata Providers",
                    iconRole = AppIconRole.KEY,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.INTEGRATIONS_METADATA) },
                    modifier = Modifier.testTag("settings_integrations_metadata_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "AI Services",
                    iconRole = AppIconRole.TRANSLATE,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.INTEGRATIONS_AI) },
                    modifier = Modifier.testTag("settings_integrations_ai_row")
                )
            }
        }
    }
}
