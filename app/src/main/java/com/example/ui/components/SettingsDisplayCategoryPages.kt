package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.entity.SettingsEntity
import com.example.ui.SettingsSection
import com.example.ui.theme.LocalAccentColor
import com.example.ui.theme.icons.AppIconRole
import com.example.ui.theme.icons.AppIconStyle
import com.example.ui.theme.icons.appIcon
import kotlin.math.roundToInt

@Composable
fun SettingsDisplayHub(
    currentSettings: SettingsEntity,
    onNavigateTo: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "App-Wide")
            GroupedCard {
                SettingsRow(
                    title = "Theme & Colors",
                    iconRole = AppIconRole.BRUSH_ADJUST,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.DISPLAY_THEME_COLORS) },
                    modifier = Modifier.testTag("settings_display_theme_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Navigation & Motion",
                    iconRole = AppIconRole.TUNE,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.DISPLAY_NAVIGATION_MOTION) },
                    modifier = Modifier.testTag("settings_display_navigation_row")
                )
            }
        }

        Column {
            SettingsSectionHeader(text = "Screens & Interfaces")
            GroupedCard {
                SettingsRow(
                    title = "Home Screen",
                    iconRole = AppIconRole.HOME,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.DISPLAY_HOME) },
                    modifier = Modifier.testTag("settings_display_home_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Scene Details",
                    iconRole = AppIconRole.MOVIE,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.DISPLAY_SCENE_DETAILS) },
                    modifier = Modifier.testTag("settings_display_scene_details_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Video Player",
                    iconRole = AppIconRole.VIDEOCAM,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.DISPLAY_VIDEO_PLAYER) },
                    modifier = Modifier.testTag("settings_display_video_player_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Directory",
                    iconRole = AppIconRole.DIRECTORY,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.DISPLAY_DIRECTORY) },
                    modifier = Modifier.testTag("settings_display_directory_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Kanime",
                    iconRole = AppIconRole.PLAY,
                    trailing = { SettingsNavigationChevron() },
                    onClick = { onNavigateTo(SettingsSection.DISPLAY_KANIME) },
                    modifier = Modifier.testTag("settings_display_kanime_row")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDisplayThemeColorsPage(
    themeName: String,
    onThemeChange: (String) -> Unit,
    accentHex: String,
    onAccentChange: (String) -> Unit,
    iconStyle: String,
    onIconStyleChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    var showIconStyleDialog by remember { mutableStateOf(false) }
    val parsedIconStyleEnum = AppIconStyle.fromName(iconStyle)
    val activeIconStyleEnum = if (parsedIconStyleEnum == AppIconStyle.SOLID) {
        AppIconStyle.OUTLINE
    } else {
        parsedIconStyleEnum
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        NativeThemeSelector(
            selectedTheme = themeName,
            onSelectTheme = onThemeChange
        )

        ColorPalettePicker(
            selectedId = accentHex,
            onSelectPalette = onAccentChange
        )

        Column {
            SettingsSectionHeader(text = "Iconography")
            GroupedCard {
                SettingsRow(
                    title = stringResource(id = R.string.settings_icon_style_title),
                    subtitle = "Choose outline or broken icon stroke style across the app",
                    trailing = {
                        SettingsValueChevron(
                            value = activeIconStyleEnum.label,
                            colors = settingsColors
                        )
                    },
                    onClick = { showIconStyleDialog = true },
                    modifier = Modifier.testTag("settings_icon_style_row")
                )
            }
        }
    }

    if (showIconStyleDialog) {
        SettingsModalBottomSheet(
            title = stringResource(id = R.string.settings_icon_style_title),
            subtitle = "Choose the icon library style across the app",
            onDismissRequest = { showIconStyleDialog = false },
            colors = settingsColors,
            modifier = Modifier.testTag("icon_style_picker_dialog")
        ) {
            val animatedDismiss = LocalBottomSheetDismiss.current ?: { showIconStyleDialog = false }
            IconStyleSelector(
                selectedStyle = iconStyle,
                onSelectStyle = { selected ->
                    onIconStyleChange(selected)
                    animatedDismiss()
                }
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = animatedDismiss,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = settingsColors.buttonContainer,
                    contentColor = settingsColors.textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Text(
                    text = "Done",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                )
            }
        }
    }
}

@Composable
fun SettingsDisplayNavigationMotionPage(
    navBarTransparency: Float,
    onNavBarTransparencyChange: (Float) -> Unit,
    navBarBlurDp: Int,
    onNavBarBlurDpChange: (Int) -> Unit,
    navBarActiveTabBlurDp: Int,
    onNavBarActiveTabBlurDpChange: (Int) -> Unit,
    navBarActiveTabIntensity: Float,
    onNavBarActiveTabIntensityChange: (Float) -> Unit,
    showHeaderIconCircles: Boolean,
    onShowHeaderIconCirclesChange: (Boolean) -> Unit,
    animationDurationMs: Int,
    onAnimationDurationMsChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val settingsColors = rememberSettingsColors()
    val accent = LocalAccentColor.current
    val clampedAnimationMs = animationDurationMs.coerceIn(AppMotion.MinDurationMs, AppMotion.MaxDurationMs)
    var draftAnimationMs by remember(clampedAnimationMs) { mutableStateOf(clampedAnimationMs) }
    val isDefaultAnimationMs = draftAnimationMs == AppMotion.DefaultNormalDurationMs

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        // 1. Floating Navigation Bar Controls
        Column {
            SettingsSectionHeader(text = "Navigation Bar")
            GroupedCard {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    NavBarSliderItem(
                        title = "Transparency",
                        formatDisplay = { "${(it * 100).roundToInt()}%" },
                        icon = appIcon(AppIconRole.OPACITY),
                        value = navBarTransparency,
                        valueRange = 0f..1f,
                        onValueChangeFinished = { onNavBarTransparencyChange(it.coerceIn(0f, 1f)) },
                        testTag = "navbar_transparency_slider",
                        accent = accent,
                        settingsColors = settingsColors
                    )

                    NavBarSliderItem(
                        title = "Background Blur",
                        formatDisplay = { "${it.roundToInt()} dp" },
                        icon = appIcon(AppIconRole.BLUR),
                        value = navBarBlurDp.toFloat(),
                        valueRange = 0f..40f,
                        onValueChangeFinished = { onNavBarBlurDpChange(it.roundToInt().coerceIn(0, 40)) },
                        testTag = "navbar_blur_slider",
                        accent = accent,
                        settingsColors = settingsColors
                    )

                    NavBarSliderItem(
                        title = "Active Tab Blur",
                        formatDisplay = { "${it.roundToInt()} dp" },
                        icon = appIcon(AppIconRole.BLUR),
                        value = navBarActiveTabBlurDp.toFloat(),
                        valueRange = 0f..40f,
                        onValueChangeFinished = { onNavBarActiveTabBlurDpChange(it.roundToInt().coerceIn(0, 40)) },
                        testTag = "navbar_active_tab_blur_slider",
                        accent = accent,
                        settingsColors = settingsColors
                    )

                    NavBarSliderItem(
                        title = "Active Tab Intensity",
                        formatDisplay = { "${(it * 100).roundToInt()}%" },
                        icon = appIcon(AppIconRole.TUNE),
                        value = navBarActiveTabIntensity,
                        valueRange = 0f..1f,
                        onValueChangeFinished = { onNavBarActiveTabIntensityChange(it.coerceIn(0f, 1f)) },
                        testTag = "navbar_active_tab_intensity_slider",
                        accent = accent,
                        settingsColors = settingsColors
                    )
                }
            }
            SettingsFooterCaption(
                text = "Adjust floating navigation bar transparency, blur radius, and active tab highlight."
            )
        }

        // 2. Top Bar
        Column {
            SettingsSectionHeader(text = "Top Bar")
            GroupedCard {
                SettingsRow(
                    title = "Header Icon Circles",
                    subtitle = "Show circular backgrounds behind top bar icons across all screens",
                    trailing = {
                        AppSwitch(
                            checked = showHeaderIconCircles,
                            onCheckedChange = onShowHeaderIconCirclesChange,
                            modifier = Modifier.testTag("header_icon_circles_switch")
                        )
                    },
                    onClick = { onShowHeaderIconCirclesChange(!showHeaderIconCircles) },
                    modifier = Modifier.testTag("settings_header_icon_circles_row")
                )
            }
        }

        // 3. Animation & Transition Speed
        Column {
            SettingsSectionHeader(text = "Animation & Transitions")
            GroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Animation & Transition Speed",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    lineHeight = 21.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = settingsColors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isDefaultAnimationMs) {
                                    "Default normal speed (${AppMotion.DefaultNormalDurationMs} ms)"
                                } else {
                                    "Custom transition duration"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                ),
                                color = settingsColors.textSecondary
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isDefaultAnimationMs) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .background(settingsColors.buttonContainer)
                                        .clickable {
                                            draftAnimationMs = AppMotion.DefaultNormalDurationMs
                                            AppMotion.updateDurationMs(AppMotion.DefaultNormalDurationMs)
                                            onAnimationDurationMsChange(AppMotion.DefaultNormalDurationMs)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                        .testTag("animation_speed_reset_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp
                                        ),
                                        color = settingsColors.textPrimary
                                    )
                                }
                            }

                            Text(
                                text = "$draftAnimationMs ms",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp
                                ),
                                color = accent,
                                modifier = Modifier.testTag("animation_speed_ms_value")
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp)
                    ) {
                        SmoothFluidSlider(
                            value = draftAnimationMs.toFloat(),
                            onValueChange = { rawValue ->
                                val roundedMs = ((rawValue.roundToInt() + 5) / 10 * 10)
                                    .coerceIn(AppMotion.MinDurationMs, AppMotion.MaxDurationMs)
                                draftAnimationMs = roundedMs
                                AppMotion.updateDurationMs(roundedMs)
                            },
                            onValueChangeFinished = {
                                if (draftAnimationMs != clampedAnimationMs) {
                                    onAnimationDurationMsChange(draftAnimationMs)
                                }
                            },
                            valueRange = AppMotion.MinDurationMs.toFloat()..AppMotion.MaxDurationMs.toFloat(),
                            activeColor = accent,
                            inactiveTrackColor = settingsColors.divider.copy(alpha = 0.25f),
                            trackHeight = 7.dp,
                            thumbDiameter = 18.dp,
                            expandedThumbDiameter = 22.dp,
                            testTag = "animation_speed_ms_slider",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${AppMotion.MinDurationMs} ms",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = settingsColors.textSecondary
                        )
                        Text(
                            text = "${AppMotion.DefaultNormalDurationMs} ms (Default)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                fontWeight = if (isDefaultAnimationMs) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (isDefaultAnimationMs) settingsColors.textPrimary else settingsColors.textSecondary
                        )
                        Text(
                            text = "${AppMotion.MaxDurationMs} ms",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = settingsColors.textSecondary
                        )
                    }
                }
            }
            SettingsFooterCaption(
                text = "Controls the global animation and screen transition duration in milliseconds across the entire app."
            )
        }
    }
}

@Composable
fun SettingsDisplayHomePage(
    hideHomeCatalogSortLabels: Boolean,
    onHideHomeCatalogSortLabelsChange: (Boolean) -> Unit,
    adaptiveCoverAspectRatio: Boolean,
    onAdaptiveCoverAspectRatioChange: (Boolean) -> Unit,
    edgeEffectEnabled: Boolean,
    onEdgeEffectEnabledChange: (Boolean) -> Unit,
    showSceneDurationBadge: Boolean,
    onShowSceneDurationBadgeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Catalogue Headers")
            GroupedCard {
                SettingsRow(
                    title = "Hide Sort Labels on Home",
                    subtitle = "Hide \"Latest\", \"Trending\", and sort labels from catalogue titles on Home",
                    trailing = {
                        AppSwitch(
                            checked = hideHomeCatalogSortLabels,
                            onCheckedChange = onHideHomeCatalogSortLabelsChange,
                            modifier = Modifier.testTag("hide_home_sort_labels_switch")
                        )
                    },
                    onClick = { onHideHomeCatalogSortLabelsChange(!hideHomeCatalogSortLabels) },
                    modifier = Modifier.testTag("hide_home_sort_labels_row")
                )
            }
        }

        Column {
            SettingsSectionHeader(text = "Scene Cards")
            GroupedCard {
                SettingsRow(
                    title = "Adaptive Cover Aspect Ratio",
                    subtitle = "Match cover images' natural dimensions and smoothly transition to 16:9 during video playback",
                    trailing = {
                        AppSwitch(
                            checked = adaptiveCoverAspectRatio,
                            onCheckedChange = onAdaptiveCoverAspectRatioChange,
                            modifier = Modifier.testTag("adaptive_cover_aspect_ratio_switch")
                        )
                    },
                    onClick = { onAdaptiveCoverAspectRatioChange(!adaptiveCoverAspectRatio) }
                )

                SettingsDivider()

                SettingsRow(
                    title = "Edge Effect",
                    subtitle = "Add a soft, thin edge frame around cards",
                    trailing = {
                        AppSwitch(
                            checked = edgeEffectEnabled,
                            onCheckedChange = onEdgeEffectEnabledChange,
                            modifier = Modifier.testTag("edge_effect_switch")
                        )
                    },
                    onClick = { onEdgeEffectEnabledChange(!edgeEffectEnabled) }
                )

                SettingsDivider()

                SettingsRow(
                    title = stringResource(id = R.string.settings_scene_duration_badge_title),
                    subtitle = stringResource(id = R.string.settings_scene_duration_badge_subtitle),
                    trailing = {
                        AppSwitch(
                            checked = showSceneDurationBadge,
                            onCheckedChange = onShowSceneDurationBadgeChange,
                            modifier = Modifier.testTag("scene_duration_badge_switch")
                        )
                    },
                    onClick = { onShowSceneDurationBadgeChange(!showSceneDurationBadge) },
                    modifier = Modifier.testTag("settings_scene_duration_badge_row")
                )
            }
        }
    }
}

@Composable
fun SettingsDisplaySceneDetailsPage(
    logoOnDetails: Boolean,
    onLogoOnDetailsChange: (Boolean) -> Unit,
    showSavedPerformerHeartBadge: Boolean,
    onShowSavedPerformerHeartBadgeChange: (Boolean) -> Unit,
    highQualityJavPhotoset: Boolean,
    onHighQualityJavPhotosetChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Cover & Badges")
            GroupedCard {
                SettingsRow(
                    title = stringResource(id = R.string.settings_logo_on_details_title),
                    subtitle = stringResource(id = R.string.settings_logo_on_details_subtitle),
                    trailing = {
                        AppSwitch(
                            checked = logoOnDetails,
                            onCheckedChange = onLogoOnDetailsChange,
                            modifier = Modifier.testTag("logo_on_details_switch")
                        )
                    },
                    onClick = { onLogoOnDetailsChange(!logoOnDetails) },
                    modifier = Modifier.testTag("settings_logo_on_details_row")
                )

                SettingsDivider()

                SettingsRow(
                    title = "Saved Performer Heart Badge",
                    subtitle = "Show a heart badge on performer circles in Scene Details when saved in favorites",
                    trailing = {
                        AppSwitch(
                            checked = showSavedPerformerHeartBadge,
                            onCheckedChange = onShowSavedPerformerHeartBadgeChange,
                            modifier = Modifier.testTag("saved_performer_heart_badge_switch")
                        )
                    },
                    onClick = { onShowSavedPerformerHeartBadgeChange(!showSavedPerformerHeartBadge) },
                    modifier = Modifier.testTag("settings_saved_performer_heart_badge_row")
                )
            }
        }

        Column {
            SettingsSectionHeader(text = "Photoset & Gallery")
            GroupedCard {
                SettingsRow(
                    title = "High Quality JAV Photoset",
                    subtitle = "Load original full-resolution DMM photos directly in Scene Details and Photoset",
                    trailing = {
                        AppSwitch(
                            checked = highQualityJavPhotoset,
                            onCheckedChange = onHighQualityJavPhotosetChange,
                            modifier = Modifier.testTag("high_quality_jav_photoset_switch")
                        )
                    },
                    onClick = { onHighQualityJavPhotosetChange(!highQualityJavPhotoset) }
                )
            }
        }
    }
}

@Composable
fun SettingsDisplayVideoPlayerPage(
    enableVideoPlayerGestures: Boolean,
    onEnableVideoPlayerGesturesChange: (Boolean) -> Unit,
    lockInlinePlayerPortrait: Boolean,
    onLockInlinePlayerPortraitChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Controls & Orientation")
            GroupedCard {
                SettingsRow(
                    title = "Player Gestures",
                    subtitle = "Control volume and brightness via vertical swipes in the video overlay player",
                    trailing = {
                        AppSwitch(
                            checked = enableVideoPlayerGestures,
                            onCheckedChange = onEnableVideoPlayerGesturesChange,
                            modifier = Modifier.testTag("player_gestures_switch")
                        )
                    },
                    onClick = { onEnableVideoPlayerGesturesChange(!enableVideoPlayerGestures) }
                )

                SettingsDivider()

                SettingsRow(
                    title = "Lock Card Player Orientation",
                    subtitle = "Keep portrait lock during inline card playback while allowing fullscreen landscape",
                    trailing = {
                        AppSwitch(
                            checked = lockInlinePlayerPortrait,
                            onCheckedChange = onLockInlinePlayerPortraitChange,
                            modifier = Modifier.testTag("lock_inline_player_portrait_switch")
                        )
                    },
                    onClick = { onLockInlinePlayerPortraitChange(!lockInlinePlayerPortrait) }
                )
            }
        }
    }
}

@Composable
fun SettingsDisplayDirectoryPage(
    showManagementCards: Boolean,
    onShowManagementCardsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Actors & Studios")
            GroupedCard {
                SettingsRow(
                    title = "Cards Layout",
                    subtitle = "Display cards for Actors and Studios management",
                    trailing = {
                        AppSwitch(
                            checked = showManagementCards,
                            onCheckedChange = onShowManagementCardsChange,
                            modifier = Modifier.testTag("cards_management_switch")
                        )
                    },
                    onClick = { onShowManagementCardsChange(!showManagementCards) }
                )
            }
        }
    }
}

@Composable
fun SettingsDisplayKanimePage(
    showKanimeCatalogIcons: Boolean,
    onShowKanimeCatalogIconsChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(SettingsTokens.GroupSpacing)
    ) {
        Column {
            SettingsSectionHeader(text = "Catalogues")
            GroupedCard {
                SettingsRow(
                    title = stringResource(id = R.string.settings_kanime_catalog_icons_title),
                    subtitle = stringResource(id = R.string.settings_kanime_catalog_icons_subtitle),
                    trailing = {
                        AppSwitch(
                            checked = showKanimeCatalogIcons,
                            onCheckedChange = onShowKanimeCatalogIconsChange,
                            modifier = Modifier.testTag("kanime_catalog_icons_switch")
                        )
                    },
                    onClick = { onShowKanimeCatalogIconsChange(!showKanimeCatalogIcons) },
                    modifier = Modifier.testTag("settings_kanime_catalog_icons_row")
                )
            }
        }
    }
}
