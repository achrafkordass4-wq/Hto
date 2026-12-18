package com.example.ui

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.entity.ActorEntity
import com.example.data.local.entity.LinkEntity
import com.example.data.local.entity.SettingsEntity
import com.example.data.util.CloudSyncSafetyEngine
import com.example.network.SexMexScraper
import com.example.network.StashPerformer
import com.example.network.StashScene
import com.example.ui.components.LocalScreenTransitionSettledState
import com.example.ui.components.glass.LiquidGlassNavItem
import com.example.ui.components.glass.LiquidGlassNavigationBar
import com.example.ui.screens.CompactCatalogLinkCard
import com.example.ui.screens.CompactCatalogLinkCardSkeleton
import com.example.ui.screens.LandscapeLogoOverlayState
import com.example.ui.screens.LocalLandscapeLogoState
import com.example.ui.screens.SavedSceneSortEngine
import com.example.ui.screens.SavedSceneSortOption
import com.example.ui.screens.SceneDetailsTagsSection
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TagScenesScreen
import com.example.ui.screens.resolveDirectoryActorDisplayName
import com.example.ui.theme.GVJVaultTheme
import com.example.util.CloudBackupCodec
import com.example.util.DecodedBackupData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppEnhancementsVerificationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModel: MainViewModel

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        viewModel = MainViewModel(app)
    }

    @Test
    fun logoOnLandscape_defaultEnabledAndSupabaseRoundTripAndSmartMerge() {
        val defaults = SettingsEntity()
        assertTrue(defaults.logoOnLandscape)

        // Explicit true round-trips
        val encodedTrue = CloudBackupCodec.encode(
            links = emptyList(),
            actors = emptyList(),
            studios = emptyList(),
            bookmarkedIds = emptySet(),
            savedCatalogScenes = emptyList(),
            settings = defaults,
            compress = false
        )
        val decodedTrue = CloudBackupCodec.decode(encodedTrue.payload).getOrThrow()
        assertTrue(decodedTrue.settings!!.logoOnLandscape)

        // Explicit false must NEVER revert to default true during decode or smart merge
        val encodedFalse = CloudBackupCodec.encode(
            links = emptyList(),
            actors = emptyList(),
            studios = emptyList(),
            bookmarkedIds = emptySet(),
            savedCatalogScenes = emptyList(),
            settings = defaults.copy(logoOnLandscape = false),
            compress = false
        )
        val decodedFalse = CloudBackupCodec.decode(encodedFalse.payload, SettingsEntity()).getOrThrow()
        assertFalse(decodedFalse.settings!!.logoOnLandscape)

        val mergedRemoteFalse = CloudSyncSafetyEngine.smartMergeBackup(
            local = DecodedBackupData(
                links = emptyList(),
                actors = emptyList(),
                studios = emptyList(),
                bookmarkedIds = emptySet(),
                savedCatalogScenes = emptyList(),
                settings = SettingsEntity(logoOnLandscape = true)
            ),
            remote = decodedFalse,
            preferCloudSettingsWhenLocalUnchanged = true,
            maxHistoryCount = 30
        )
        assertFalse(mergedRemoteFalse.mergedData.settings!!.logoOnLandscape)
    }

    @Test
    fun directory_hidesSexMexSuffixFromPerformers() {
        val sexMexActor = ActorEntity(
            id = "a-sm-1",
            stashDbId = SexMexScraper.buildSexMexActorId("https://sexmex.xxx/tour/models/MiaMarin.html", "Mia Marin"),
            name = SexMexScraper.formatSexMexActorCatalogName("Mia Marin")
        )
        val stashActor = ActorEntity(
            id = "a-st-1",
            stashDbId = "stash-1",
            name = "Alice March"
        )
        assertEquals("Mia Marin (SexMex)", sexMexActor.name)
        assertEquals("Mia Marin", resolveDirectoryActorDisplayName(sexMexActor))
        assertEquals("Alice March", resolveDirectoryActorDisplayName(stashActor))
    }

    @Test
    fun savedSceneSortEngine_filtersSexMexPornhubAndXhamsterAccurately() {
        val smByScene = StashScene(id = "sexmex:1", title = "SM Scene", studioId = "sexmex", studioName = "SexMex")
        val smByLink = StashScene(id = "manual-sm", title = "Manual SM")
        val phByScene = StashScene(id = "ph_123", title = "PH Scene", studioId = "pornhub", studioName = "PornHub")
        val xhByScene = StashScene(id = "xh_456", title = "XH Scene", studioId = "xhamster", studioName = "xHamster")
        val otherScene = StashScene(id = "stash-999", title = "Stash Scene")

        val links = listOf(
            LinkEntity(
                id = "manual-sm",
                title = "Manual SM",
                coverImage = "",
                urlHD = "https://sexmex.xxx/tour/updates/Test.html"
            )
        )
        val all = listOf(smByScene, smByLink, phByScene, xhByScene, otherScene)

        assertEquals(
            listOf("sexmex:1", "manual-sm"),
            SavedSceneSortEngine.sortAndFilterSavedScenes(all, links, SavedSceneSortOption.SEXMEX).map { it.id }
        )
        assertEquals(
            listOf("ph_123"),
            SavedSceneSortEngine.sortAndFilterSavedScenes(all, links, SavedSceneSortOption.PORNHUB).map { it.id }
        )
        assertEquals(
            listOf("xh_456"),
            SavedSceneSortEngine.sortAndFilterSavedScenes(all, links, SavedSceneSortOption.XHAMSTER).map { it.id }
        )
    }

    @Test
    fun liquidGlassNavigationBar_selectsAndReselectsSmoothly() {
        var selectedId by mutableStateOf("home")
        var selectedItem: LiquidGlassNavItem? = null
        var reselectedItem: LiquidGlassNavItem? = null

        composeTestRule.setContent {
            GVJVaultTheme {
                LiquidGlassNavigationBar(
                    selectedId = selectedId,
                    onItemSelected = { item ->
                        selectedItem = item
                        selectedId = item.id
                    },
                    onItemReselected = { item ->
                        reselectedItem = item
                    }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_item_home").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("home", reselectedItem?.id)

        composeTestRule.onNodeWithTag("nav_item_settings").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("settings", selectedItem?.id)
        assertEquals("settings", selectedId)
    }

    @Test
    fun settingsScreen_transitionsAcrossSubSectionsAndBackCleanly() {
        viewModel.navigateTo(ScreenState.Settings)
        composeTestRule.setContent {
            GVJVaultTheme {
                SettingsScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        val rowTagToTitle = listOf(
            "settings_display_row" to "Display",
            "settings_captions_row" to "Captions",
            "settings_catalogues_row" to "Catalogues Management",
            "settings_notifications_row" to "Notifications",
            "settings_privacy_row" to "Privacy",
            "settings_integrations_row" to "Integrations",
            "settings_sample_data_row" to "Sample Dataset",
            "settings_profile_row" to "Account"
        )

        for ((rowTag, expectedTitle) in rowTagToTitle) {
            try {
                composeTestRule.onNodeWithTag(rowTag).performScrollTo().assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNode(
                    androidx.compose.ui.test.hasTestTag("settings_topbar_title") and
                        androidx.compose.ui.test.hasText(expectedTitle)
                ).assertIsDisplayed()
                composeTestRule.onNodeWithTag("back_button").assertIsDisplayed().performClick()
                composeTestRule.waitForIdle()
                composeTestRule.onNode(
                    androidx.compose.ui.test.hasTestTag("settings_topbar_title") and
                        androidx.compose.ui.test.hasText("Settings")
                ).assertIsDisplayed()
            } catch (t: Throwable) {
                throw AssertionError("Failed on Settings section '$expectedTitle' (rowTag=$rowTag): ${t.message}", t)
            }
        }

        // Verify nested Level-2 navigation: Display -> Scene Details -> Display -> Settings
        composeTestRule.onNodeWithTag("settings_display_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_display_scene_details_row").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(
            androidx.compose.ui.test.hasTestTag("settings_topbar_title") and
                androidx.compose.ui.test.hasText("Scene Details")
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_logo_on_details_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(
            androidx.compose.ui.test.hasTestTag("settings_topbar_title") and
                androidx.compose.ui.test.hasText("Display")
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(
            androidx.compose.ui.test.hasTestTag("settings_topbar_title") and
                androidx.compose.ui.test.hasText("Settings")
        ).assertIsDisplayed()

        // Verify nested Level-2 navigation: Catalogues Management -> Content & Feed Filters
        composeTestRule.onNodeWithTag("settings_catalogues_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_catalogues_filters_row").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(
            androidx.compose.ui.test.hasTestTag("settings_topbar_title") and
                androidx.compose.ui.test.hasText("Content & Feed Filters")
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("hide_compilation_switch").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("back_button").performClick()
        composeTestRule.waitForIdle()

        // Verify nested Level-2 navigation: Integrations -> Debrid Services
        composeTestRule.onNodeWithTag("settings_integrations_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_integrations_debrid_row").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(
            androidx.compose.ui.test.hasTestTag("settings_topbar_title") and
                androidx.compose.ui.test.hasText("Debrid Services")
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag("back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("back_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(
            androidx.compose.ui.test.hasTestTag("settings_topbar_title") and
                androidx.compose.ui.test.hasText("Settings")
        ).assertIsDisplayed()
    }

    @Test
    fun settingsHubs_areTitleOnly_andCataloguesDragCardReordersCleanly() {
        viewModel.navigateTo(ScreenState.Settings)
        composeTestRule.setContent {
            GVJVaultTheme {
                SettingsScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        // 1. Display hub should show clean title-only rows without subtitle clutter
        composeTestRule.onNodeWithTag("settings_display_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Theme & Colors").assertIsDisplayed()
        composeTestRule.onNodeWithText("Mode, colour accent, and icon style").assertDoesNotExist()
        composeTestRule.onNodeWithTag("back_button").performClick()
        composeTestRule.waitForIdle()

        // 2. Navigate to Catalogues Management -> Home Catalogues & Order and test drag handle
        composeTestRule.onNodeWithTag("settings_catalogues_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_catalogues_order_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("catalogues_management_list").assertIsDisplayed()
        val firstBounds = composeTestRule.onNodeWithTag("catalog_manage_row_STASHDB_TRENDING")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val secondBounds = composeTestRule.onNodeWithTag("catalog_manage_row_JAVSTASH_TRENDING")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val thirdBounds = composeTestRule.onNodeWithTag("catalog_manage_row_SEXMEX_LATEST")
            .assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot

        assertTrue(firstBounds.top < secondBounds.top)
        assertTrue(secondBounds.top < thirdBounds.top)

        // Drag STASHDB_TRENDING down past SEXMEX_LATEST via its drag handle
        val dragDeltaY = (thirdBounds.bottom - firstBounds.center.y)
        composeTestRule.onNodeWithTag("drag_handle_STASHDB_TRENDING").performTouchInput {
            down(center)
            moveBy(androidx.compose.ui.geometry.Offset(0f, dragDeltaY * 0.4f))
            moveBy(androidx.compose.ui.geometry.Offset(0f, dragDeltaY * 0.6f))
            up()
        }
        composeTestRule.waitForIdle()

        val afterFirstBounds = composeTestRule.onNodeWithTag("catalog_manage_row_STASHDB_TRENDING")
            .fetchSemanticsNode().boundsInRoot
        val afterSecondBounds = composeTestRule.onNodeWithTag("catalog_manage_row_JAVSTASH_TRENDING")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Expected STASHDB_TRENDING to move below JAVSTASH_TRENDING after drag, got first.top=${afterFirstBounds.top}, second.top=${afterSecondBounds.top}",
            afterFirstBounds.top > afterSecondBounds.top
        )
    }

    @Test
    fun sceneDetailsTagsSection_displaysPurePillCardsWithAccessibleTargetsAndHandlesClicks() {
        var clickedTag: String? = null

        composeTestRule.setContent {
            GVJVaultTheme {
                SceneDetailsTagsSection(
                    tags = listOf("Outdoor", "outdoor", "POV", " "),
                    onTagClick = { clickedTag = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("scene_details_tags_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("Outdoor").assertIsDisplayed()
        composeTestRule.onNodeWithText("POV").assertIsDisplayed()
        composeTestRule.onNodeWithText("#Outdoor").assertDoesNotExist()
        composeTestRule.onNodeWithTag("scene_details_tag_chip_2").assertDoesNotExist()

        composeTestRule.onNodeWithTag("scene_details_tag_chip_0")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeTestRule.onNodeWithTag("scene_details_tag_chip_1")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals("POV", clickedTag)
    }

    @Test
    fun tagScenesScreen_hidesHeaderSummaryCardAndShowsElementMatchedSkeletonDuringLoading() {
        val pausedTransitionState = mutableStateOf(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalScreenTransitionSettledState provides pausedTransitionState) {
                GVJVaultTheme {
                    TagScenesScreen(
                        viewModel = viewModel,
                        tagName = "Cinematic",
                        initialTagId = "tag-cinematic-1",
                        isJavStash = false,
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("#Cinematic").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tag_summary_header_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tag_scenes_skeleton_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tag_init_skel_card_0").assertIsDisplayed()
    }

    @Test
    fun tagScenesScreen_loadedStateRendersScenesDirectlyBelowTopBarWithoutHeaderCard() {
        val currentSettings = viewModel.settings.value
        val screenKey = "tag_stash_portrait"
        val sampleScene = StashScene(
            id = "stash-tag-scene-1",
            title = "Portrait Session",
            date = "2026-01-15",
            studioName = "Studio Alpha",
            femalePerformers = listOf(StashPerformer(id = "perf-1", name = "Jane Doe"))
        )
        viewModel.putTagScreenCache(
            key = screenKey,
            entry = MainViewModel.TagScreenCacheEntry(
                resolvedTagId = "tag-portrait-1",
                scenes = listOf(sampleScene),
                rawScenes = listOf(sampleScene),
                totalCount = 1,
                currentPage = 1,
                canLoadMore = false,
                sortMode = viewModel.getTagPreferredSortMode(screenKey),
                blockMalePerformers = currentSettings.blockMalePerformers,
                hideCompilations = false,
                hideStashCompilations = currentSettings.hideStashCompilations,
                hideVr = false,
                hideUpcoming = currentSettings.hideUpcomingJavScenes,
                studioFilterSignature = viewModel.buildStudioFilterSignature(currentSettings),
                isJavStash = false,
                hasLoadedSuccessfully = true
            )
        )

        composeTestRule.setContent {
            GVJVaultTheme {
                TagScenesScreen(
                    viewModel = viewModel,
                    tagName = "Portrait",
                    initialTagId = "tag-portrait-1",
                    isJavStash = false,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("#Portrait").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tag_summary_header_card").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tag_scenes_grid").assertIsDisplayed()
        composeTestRule.onNodeWithText("Portrait Session").assertIsDisplayed()
    }

    @Test
    fun compactCatalogLinkCard_matchesSkeletonGeometryForStandardAndJavAspects() {
        val standardScene = StashScene(
            id = "std-1",
            title = "Standard Scene Title",
            date = "2026-01-10",
            studioName = "Studio One",
            femalePerformers = listOf(StashPerformer(id = "p-1", name = "Actor One")),
            isJavStash = false
        )
        val javScene = StashScene(
            id = "jav-1",
            code = "ABC-123",
            title = "ABC-123 JAV Scene Title",
            date = "2026-01-10",
            studioName = "Studio Two",
            femalePerformers = listOf(StashPerformer(id = "p-2", name = "Actor Two")),
            isJavStash = true
        )

        composeTestRule.setContent {
            GVJVaultTheme {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row {
                        CompactCatalogLinkCard(
                            scene = standardScene,
                            onActorClick = {},
                            onStudioClick = {},
                            onCardClick = {},
                            modifier = Modifier.width(140.dp).testTag("std_real_card")
                        )
                        CompactCatalogLinkCardSkeleton(
                            isJavStash = false,
                            cardIndex = 0,
                            modifier = Modifier.width(140.dp).testTag("std_skel_card")
                        )
                    }
                    Row {
                        CompactCatalogLinkCard(
                            scene = javScene,
                            onActorClick = {},
                            onStudioClick = {},
                            onCardClick = {},
                            modifier = Modifier.width(140.dp).testTag("jav_real_card")
                        )
                        CompactCatalogLinkCardSkeleton(
                            isJavStash = true,
                            cardIndex = 0,
                            modifier = Modifier.width(140.dp).testTag("jav_skel_card")
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val stdReal = composeTestRule.onNodeWithTag("std_real_card").getUnclippedBoundsInRoot()
        val stdSkel = composeTestRule.onNodeWithTag("std_skel_card").getUnclippedBoundsInRoot()
        val stdCover = composeTestRule.onNodeWithTag("std_real_card").fetchSemanticsNode().children.first().boundsInRoot
        assertEquals((stdReal.right - stdReal.left).value, (stdSkel.right - stdSkel.left).value, 0.5f)
        val stdCoverHeightDp = stdCover.height / composeTestRule.density.density
        assertTrue(stdCoverHeightDp > 60f)
        assertEquals(stdCoverHeightDp + 7f + 19f + 3f + 16f, (stdSkel.bottom - stdSkel.top).value, 1.0f)

        val javReal = composeTestRule.onNodeWithTag("jav_real_card").getUnclippedBoundsInRoot()
        val javSkel = composeTestRule.onNodeWithTag("jav_skel_card").getUnclippedBoundsInRoot()
        val javCover = composeTestRule.onNodeWithTag("jav_real_card").fetchSemanticsNode().children.first().boundsInRoot
        assertEquals((javReal.right - javReal.left).value, (javSkel.right - javSkel.left).value, 0.5f)
        val javCoverHeightDp = javCover.height / composeTestRule.density.density
        assertTrue(javCoverHeightDp > stdCoverHeightDp)
        assertEquals(javCoverHeightDp + 7f + 19f + 3f + 16f, (javSkel.bottom - javSkel.top).value, 1.0f)
        assertTrue((javSkel.bottom - javSkel.top) > (stdSkel.bottom - stdSkel.top))
    }

    @Test
    fun compactCatalogLinkCard_rendersDurationBesideTitleOnRightAndNotOnCover() {
        var showDuration by mutableStateOf(true)
        var cardClicks = 0
        val scene = StashScene(
            id = "dur-card-1",
            title = "Short Title",
            date = "2026-01-15",
            studioName = "Studio One",
            durationSeconds = 754,
            femalePerformers = listOf(StashPerformer(id = "p-1", name = "Jane Doe"))
        )

        composeTestRule.setContent {
            CompositionLocalProvider(
                LocalLandscapeLogoState provides LandscapeLogoOverlayState(
                    showSceneDurationBadge = showDuration
                )
            ) {
                GVJVaultTheme {
                    CompactCatalogLinkCard(
                        scene = scene,
                        onActorClick = {},
                        onStudioClick = {},
                        onCardClick = { cardClicks++ },
                        modifier = Modifier.width(200.dp)
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("catalog_card_duration_badge_${scene.id}").assertDoesNotExist()
        composeTestRule.onNodeWithTag("catalog_card_duration_text_${scene.id}").assertIsDisplayed()
        composeTestRule.onNodeWithText("12:34").assertIsDisplayed()

        val titleBounds = composeTestRule.onNodeWithText("Short Title").getUnclippedBoundsInRoot()
        val durationBounds = composeTestRule.onNodeWithTag("catalog_card_duration_text_${scene.id}").getUnclippedBoundsInRoot()
        val performerBounds = composeTestRule.onNodeWithText("Jane Doe").getUnclippedBoundsInRoot()

        assertTrue(
            "Expected duration to sit to the right of title: duration.left=${durationBounds.left}, title.right=${titleBounds.right}",
            durationBounds.left >= titleBounds.right
        )
        assertTrue(
            "Expected duration on title row above performer/date row: duration.bottom=${durationBounds.bottom}, performer.top=${performerBounds.top}",
            durationBounds.bottom <= performerBounds.top
        )

        composeTestRule.onNodeWithTag("catalog_card_duration_text_${scene.id}").performClick()
        assertEquals(1, cardClicks)

        showDuration = false
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("catalog_card_duration_text_${scene.id}").assertDoesNotExist()
    }
}
