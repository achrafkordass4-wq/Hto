package com.example.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.util.SavedSceneLookup
import com.example.network.StashDbApiService
import com.example.network.StashPerformerLink
import com.example.network.StashScene
import com.example.ui.components.LocalSavedSceneLookup
import com.example.ui.components.SettingsConfirmBottomSheet
import com.example.ui.screens.ActorProfileHeader
import com.example.ui.screens.ActorStudioScreen
import com.example.ui.screens.CompactCatalogLinkCard
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SavedCreatorsScreen
import com.example.ui.screens.StudioProfileHeader
import com.example.ui.theme.GVJVaultTheme
import com.example.ui.theme.icons.AppIconRole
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
class ProfileGesturesAndHeaderSearchTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var viewModel: MainViewModel
    private lateinit var clipboardManager: ClipboardManager

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        viewModel = MainViewModel(app)
        clipboardManager = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }

    @Test
    fun actorProfileHeader_longPressName_copiesNameToClipboard() {
        composeTestRule.setContent {
            GVJVaultTheme {
                ActorProfileHeader(
                    displayName = "Eva Elfie",
                    avatarUrl = "",
                    isResolvingAvatar = false,
                    posX = 0.5f,
                    posY = 0.5f,
                    zoom = 1f,
                    isFavorited = false,
                    onAvatarClick = {},
                    onHeartClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("actor_profile_name").performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        val copied = clipboardManager.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals("Eva Elfie", copied)
        composeTestRule.onNodeWithTag("actor_profile_links_row").assertDoesNotExist()
    }

    @Test
    fun actorProfileHeader_rendersCircularLinksRowAndHandlesTapAndLongPress() {
        var clickedLink: StashPerformerLink? = null
        val links = listOf(
            StashPerformerLink(
                url = "https://www.iafd.com/person.rme/evaelfie",
                siteName = "IAFD"
            ),
            StashPerformerLink(
                url = "https://www.instagram.com/evaelfie/",
                siteName = "Instagram",
                iconCandidates = listOf(StashDbApiService.INSTAGRAM_SITE_LOGO_URL)
            ),
            StashPerformerLink(
                url = "https://fansly.com/evaelfie",
                siteName = "Fansly"
            ),
            StashPerformerLink(
                url = "https://x.com/theevaelfie",
                siteName = "X",
                iconCandidates = listOf(StashDbApiService.X_SITE_LOGO_URL)
            ),
            StashPerformerLink(
                url = "https://onlyfans.com/evaelfie",
                siteName = "OnlyFans",
                iconCandidates = listOf(StashDbApiService.ONLYFANS_SITE_LOGO_URL)
            )
        )

        composeTestRule.setContent {
            GVJVaultTheme {
                ActorProfileHeader(
                    displayName = "Eva Elfie",
                    avatarUrl = "",
                    isResolvingAvatar = false,
                    posX = 0.5f,
                    posY = 0.5f,
                    zoom = 1f,
                    isFavorited = false,
                    onAvatarClick = {},
                    onHeartClick = {},
                    performerLinks = links,
                    onLinkClick = { clickedLink = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("actor_profile_links_row").assertIsDisplayed()
        composeTestRule.onNodeWithTag("actor_profile_links_label").assertIsDisplayed().assertTextContains("Links")
        composeTestRule.onNodeWithTag("actor_profile_link_0").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("https://www.instagram.com/evaelfie/", clickedLink?.url)

        composeTestRule.onNodeWithTag("actor_profile_link_1").assertIsDisplayed().performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertEquals("https://x.com/theevaelfie", clipboardManager.primaryClip?.getItemAt(0)?.text?.toString())
        composeTestRule.onNodeWithTag("actor_profile_link_2").assertIsDisplayed()
        // Unsupported sites (IAFD, Fansly) are filtered out cleanly
        composeTestRule.onNodeWithTag("actor_profile_link_3").assertDoesNotExist()

        // Actor name remains long-clickable above the links row
        composeTestRule.onNodeWithTag("actor_profile_name").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertEquals("Eva Elfie", clipboardManager.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun compactCatalogLinkCard_showsBookmarkBadgeOnlyForSavedScenesWhenNotInMultiSelect() {
        val savedScene = StashScene(
            id = "saved-scene-1",
            title = "Saved Scene",
            coverUrl = ""
        )
        val unsavedScene = StashScene(
            id = "unsaved-scene-2",
            title = "Unsaved Scene",
            coverUrl = ""
        )
        val lookup = SavedSceneLookup.from(
            links = emptyList(),
            savedCatalogScenes = listOf(savedScene)
        )

        var multiSelect by mutableStateOf(false)
        composeTestRule.setContent {
            GVJVaultTheme {
                CompositionLocalProvider(LocalSavedSceneLookup provides lookup) {
                    androidx.compose.foundation.layout.Column {
                        CompactCatalogLinkCard(
                            scene = savedScene,
                            onActorClick = {},
                            onStudioClick = {},
                            onCardClick = {},
                            isMultiSelectMode = multiSelect
                        )
                        CompactCatalogLinkCard(
                            scene = unsavedScene,
                            onActorClick = {},
                            onStudioClick = {},
                            onCardClick = {},
                            isMultiSelectMode = false
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("scene_cover_bookmark_badge_saved-scene-1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("scene_cover_bookmark_badge_unsaved-scene-2", useUnmergedTree = true).assertDoesNotExist()

        // Multi-select hides bookmark badge so selection circle owns TopEnd cleanly
        multiSelect = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_card_select_badge_saved-scene-1", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("scene_cover_bookmark_badge_saved-scene-1", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun studioProfileHeader_longPressNameCopiesAndLogoTapOpensBlockSheet() {
        var blockSheetOpened = false
        var bgDialogOpened = false

        composeTestRule.setContent {
            GVJVaultTheme {
                var showBlockSheet by remember { mutableStateOf(false) }
                StudioProfileHeader(
                    displayName = "Vixen",
                    logoUrl = "",
                    logoBgColor = Color.Black,
                    isResolvingLogo = false,
                    isFavorited = false,
                    parentStudioName = null,
                    subStudiosCount = 0,
                    onParentStudioClick = {},
                    onSubStudiosClick = {},
                    onLogoClick = {
                        blockSheetOpened = true
                        showBlockSheet = true
                    },
                    onLogoLongClick = { bgDialogOpened = true },
                    onNameLongClick = {},
                    onHeartClick = {}
                )
                if (showBlockSheet) {
                    SettingsConfirmBottomSheet(
                        title = "Block Vixen?",
                        subtitle = "Hidden from all feeds",
                        message = "Confirm blocking Vixen.",
                        confirmLabel = "Block Studio",
                        cancelLabel = "Cancel",
                        isDanger = true,
                        iconRole = AppIconRole.STUDIO,
                        cancelTestTag = "studio_cancel_block_button",
                        confirmTestTag = "studio_confirm_block_button",
                        onConfirm = { showBlockSheet = false },
                        onDismissRequest = { showBlockSheet = false }
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Long-pressing studio name copies name cleanly and does NOT open Block Studio sheet
        composeTestRule.onNodeWithTag("studio_profile_name").performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertEquals("Vixen", clipboardManager.primaryClip?.getItemAt(0)?.text?.toString())
        assertFalse(blockSheetOpened)

        // Tapping studio circular logo opens Block Studio bottom sheet
        composeTestRule.onNodeWithTag("studio_profile_logo").performClick()
        composeTestRule.waitForIdle()
        assertTrue(blockSheetOpened)
        assertFalse(bgDialogOpened)
        composeTestRule.onNodeWithTag("studio_confirm_block_button").assertIsDisplayed()
    }

    @Test
    fun historyScreen_topBarUsesHomeStyleInlineSingleRowSearch() {
        composeTestRule.setContent {
            GVJVaultTheme {
                HistoryScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_screen_sort_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("history_screen_search_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_screen_sort_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("history_screen_search_input")
            .assertIsDisplayed()
            .performTextInput("Kaho")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("history_screen_search_input_clear")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        // Close inline search via leading back button
        composeTestRule.onNodeWithTag("history_screen_search_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("history_screen_sort_button").assertIsDisplayed()
    }

    @Test
    fun downloadsScreen_topBarUsesHomeStyleInlineSingleRowSearch() {
        composeTestRule.setContent {
            GVJVaultTheme {
                DownloadsScreen(viewModel = viewModel, onBack = {})
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("downloads_sort_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("downloads_search_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("downloads_sort_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("downloads_search_input")
            .assertIsDisplayed()
            .performTextInput("Scene")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("downloads_search_input_clear")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("downloads_search_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("downloads_sort_button").assertIsDisplayed()
    }

    @Test
    fun directoryScreen_topBarUsesHomeStyleInlineSingleRowSearch() {
        viewModel.setActorStudioActiveTab(ActorStudioTab.ACTORS)
        composeTestRule.setContent {
            GVJVaultTheme {
                ActorStudioScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sort_actors_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("search_actors_action_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sort_actors_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("search_actors_input")
            .assertIsDisplayed()
            .performTextInput("Mia")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("search_actors_input_clear")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("search_actors_action_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("sort_actors_button").assertIsDisplayed()
    }

    @Test
    fun savedCreatorsScreen_topBarUsesHomeStyleInlineSingleRowSearch() {
        composeTestRule.setContent {
            GVJVaultTheme {
                SavedCreatorsScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onlyhaven_sort_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("saved_onlyhaven_search_toggle_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("onlyhaven_sort_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("saved_onlyhaven_search_input")
            .assertIsDisplayed()
            .performTextInput("Cosplay")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("saved_onlyhaven_search_input")
            .assertTextContains("Cosplay")

        composeTestRule.onNodeWithTag("saved_onlyhaven_search_input_clear")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("saved_onlyhaven_search_toggle_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("onlyhaven_sort_button").assertIsDisplayed()
    }
}
