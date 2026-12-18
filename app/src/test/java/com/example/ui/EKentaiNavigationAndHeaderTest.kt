package com.example.ui

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.network.EKentaiGalleryItem
import com.example.ui.screens.KanimeScreen
import com.example.ui.theme.GVJVaultTheme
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
@Config(sdk = [36])
class EKentaiNavigationAndHeaderTest {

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
    fun kanimeHeaderEKentaiButtonNavigatesToEKentaiScreenAndBack() {
        viewModel.navigateTo(ScreenState.Kanime)
        composeTestRule.setContent {
            GVJVaultTheme {
                KanimeScreen(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("kanime_ekentai_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(ScreenState.EKentai, viewModel.screenState.value)
        assertEquals("kanime", viewModel.screenState.value.routePolicy.ownerTabId)
        assertFalse(viewModel.screenState.value.routePolicy.showBottomBar)

        assertTrue(viewModel.navigateBack())
        assertEquals(ScreenState.Kanime, viewModel.screenState.value)
    }

    @Test
    fun eKentaiDeepStackPreservesBackOrderToKanime() {
        val sampleGallery = EKentaiGalleryItem(
            gid = "3100001",
            token = "abc123def0",
            title = "Sample Gallery",
            category = "Doujinshi",
            coverUrl = "https://ehgt.org/sample.jpg",
            galleryUrl = "https://e-hentai.org/g/3100001/abc123def0/"
        )

        viewModel.navigateTo(ScreenState.Kanime)
        viewModel.navigateTo(ScreenState.EKentai)
        viewModel.openEKentaiGallery(sampleGallery)
        viewModel.openEKentaiReader(sampleGallery, initialPageIndex = 3)

        assertTrue(viewModel.screenState.value is ScreenState.EKentaiReader)
        assertEquals("kanime", viewModel.screenState.value.routePolicy.ownerTabId)
        assertFalse(viewModel.screenState.value.routePolicy.showBottomBar)

        assertTrue(viewModel.navigateBack())
        assertTrue(viewModel.screenState.value is ScreenState.EKentaiGallery)

        assertTrue(viewModel.navigateBack())
        assertEquals(ScreenState.EKentai, viewModel.screenState.value)

        assertTrue(viewModel.navigateBack())
        assertEquals(ScreenState.Kanime, viewModel.screenState.value)
    }
}
