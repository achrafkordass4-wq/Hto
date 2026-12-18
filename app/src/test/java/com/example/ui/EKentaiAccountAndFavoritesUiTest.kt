package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.network.EKentaiAccountSession
import com.example.network.EKentaiFavoritePopupState
import com.example.network.EKentaiGalleryItem
import com.example.network.EKentaiScraper
import com.example.ui.components.EKentaiAccountSectionCard
import com.example.ui.components.EKentaiFavoritePickerBottomSheet
import com.example.ui.theme.GVJVaultTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EKentaiAccountAndFavoritesUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun accountCard_hidesWebsiteFallbackUntilErrorOccurs() {
        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiAccountSectionCard(
                    session = EKentaiAccountSession(),
                    uiState = EKentaiAccountUiState(),
                    isSupabaseAuthenticated = false,
                    onSignIn = { _, _ -> },
                    onSignOut = {},
                    onClearStatus = {},
                    onOpenWebsiteFallback = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_account_username_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ekentai_account_password_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ekentai_account_signin_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ekentai_account_open_website_button").assertDoesNotExist()
    }

    @Test
    fun accountCard_showsWebsiteFallbackWhenErrorOccurs() {
        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiAccountSectionCard(
                    session = EKentaiAccountSession(),
                    uiState = EKentaiAccountUiState(
                        errorMessage = "Security check required",
                        requiresBrowserFallback = true
                    ),
                    isSupabaseAuthenticated = true,
                    onSignIn = { _, _ -> },
                    onSignOut = {},
                    onClearStatus = {},
                    onOpenWebsiteFallback = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_account_error_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ekentai_account_open_website_button").assertIsDisplayed()
    }

    @Test
    fun favoritePickerSheet_displaysCategoriesAndSubmitsSelection() {
        var savedCat = -1
        var savedNote = ""
        val sampleGallery = EKentaiGalleryItem(
            gid = "3100001",
            token = "abc123def0",
            title = "Sample Gallery",
            category = "Manga",
            coverUrl = "",
            galleryUrl = "https://e-hentai.org/g/3100001/abc123def0/",
            favCat = 1,
            favNote = "Saved note"
        )
        val categories = EKentaiScraper.defaultFavoriteCategories()

        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiFavoritePickerBottomSheet(
                    item = sampleGallery,
                    categories = categories,
                    isCurrentlyFavorited = true,
                    onFetchPopupState = { gid, token ->
                        Result.success(
                            EKentaiFavoritePopupState(
                                gid = gid,
                                token = token,
                                isFavorited = true,
                                selectedFavCat = 2,
                                note = "Server note",
                                categories = categories
                            )
                        )
                    },
                    onSaveFavorite = { cat, note ->
                        savedCat = cat
                        savedNote = note
                        Result.success(Unit)
                    },
                    onRemoveFavorite = { Result.success(Unit) },
                    onOpenWebsiteFallback = {},
                    onDismissRequest = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_favorite_picker_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ekentai_fav_cat_slot_0").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ekentai_fav_cat_slot_4").performClick()
        composeTestRule.onNodeWithTag("ekentai_favorite_save_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(4, savedCat)
        assertEquals("Server note", savedNote)
        composeTestRule.onNodeWithText("Favorite Category").assertIsDisplayed()
    }

    @Test
    fun accountCard_switchesToCookiesTabAndSubmitsCookieInput() {
        var submittedCookies = ""
        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiAccountSectionCard(
                    session = EKentaiAccountSession(),
                    uiState = EKentaiAccountUiState(),
                    isSupabaseAuthenticated = false,
                    onSignIn = { _, _ -> },
                    onSignInWithCookies = { raw -> submittedCookies = raw },
                    onSignOut = {},
                    onClearStatus = {},
                    onOpenWebsiteFallback = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_account_mode_cookies").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_account_cookie_raw_input")
            .assertIsDisplayed()
            .performTextInput("ipb_member_id=123456; ipb_pass_hash=abcdef987654")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_account_cookie_signin_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals("ipb_member_id=123456; ipb_pass_hash=abcdef987654", submittedCookies)
    }

    @Test
    fun accountCard_switchesToWebTabAndTriggersBrowserSignIn() {
        var openedWeb = false
        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiAccountSectionCard(
                    session = EKentaiAccountSession(),
                    uiState = EKentaiAccountUiState(),
                    isSupabaseAuthenticated = false,
                    onSignIn = { _, _ -> },
                    onSignOut = {},
                    onClearStatus = {},
                    onOpenWebsiteFallback = { openedWeb = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_account_mode_web").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_account_web_signin_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(true, openedWeb)
    }
}

