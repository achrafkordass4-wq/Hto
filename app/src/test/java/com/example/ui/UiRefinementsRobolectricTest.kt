package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.downloads.EKentaiDownloadManager
import com.example.downloads.EKentaiDownloadStatus
import com.example.downloads.EKentaiGalleryDownload
import com.example.downloads.ManhwaChapterDownload
import com.example.downloads.ManhwaChapterDownloadStatus
import com.example.downloads.ManhwaDownloadManager
import com.example.network.EKentaiGalleryItem
import com.example.network.EKentaiScraper
import com.example.network.ManhwaChapterItem
import com.example.network.ManhwaMediaItem
import com.example.network.ManhwaReadScraper
import com.example.ui.screens.EKentaiReaderScreen
import com.example.ui.screens.EKentaiScreen
import com.example.ui.screens.ManhwaReaderScreen
import com.example.ui.screens.ManhwaScreen
import com.example.ui.screens.ManhwaSeriesScreen
import com.example.ui.theme.GVJVaultTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UiRefinementsRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var tempDir: File

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, config)
        ManhwaReadScraper.clearCaches()
        app.getSharedPreferences("ekentai_account_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        tempDir = File(app.cacheDir, "ui_refine_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        EKentaiDownloadManager.seedDownloadsForTesting(app, emptyList())
        ManhwaDownloadManager.seedDownloadsForTesting(app, emptyList())
        ManhwaReadScraper.clearCaches()
        tempDir.deleteRecursively()
    }

    private fun createDummyPng(dir: File, name: String): File {
        dir.mkdirs()
        return File(dir, name).apply {
            val bmp = Bitmap.createBitmap(120, 180, Bitmap.Config.ARGB_8888).apply {
                eraseColor(AndroidColor.DKGRAY)
            }
            outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
            bmp.recycle()
        }
    }

    @Test
    fun ekentaiHeader_showsTitleOnlyAndFilterButtonOpensFilters() {
        val vm = MainViewModel(app)
        vm.navigateTo(ScreenState.EKentai)

        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiScreen(
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("E-Kentai").assertIsDisplayed()
        composeTestRule.onNodeWithText("e-hentai.org", substring = true, ignoreCase = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("exhentai.org", substring = true, ignoreCase = true).assertDoesNotExist()

        composeTestRule.onNodeWithTag("ekentai_filter_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("E-Hentai Filters").assertIsDisplayed()
    }

    @Test
    fun manhwaHeader_showsTitleOnlyWithoutSiteUrlSubtitle() {
        val vm = MainViewModel(app)
        vm.navigateTo(ScreenState.Manhwa)

        composeTestRule.setContent {
            GVJVaultTheme {
                ManhwaScreen(
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Manhwa").assertIsDisplayed()
        composeTestRule.onNodeWithText("manhwaread.com", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun ekentaiReaderHeader_modeButtonIsIconOnlyWithoutTextLabels() {
        val gallery = EKentaiGalleryItem(
            gid = "770123",
            token = "abc1234567",
            title = "Icon Reader Gallery",
            category = "Manga",
            coverUrl = "",
            galleryUrl = "https://e-hentai.org/g/770123/abc1234567/",
            pages = 4
        )
        val galleryDir = File(tempDir, "ekentai_pages")
        val pagePaths = (1..4).map { idx ->
            createDummyPng(galleryDir, "page_$idx.png").absolutePath
        }
        val galleryKey = EKentaiScraper.normalizeGalleryKey(gallery)
        EKentaiDownloadManager.seedDownloadsForTesting(
            app,
            listOf(
                EKentaiGalleryDownload(
                    id = galleryKey,
                    gid = gallery.gid,
                    token = gallery.token,
                    title = gallery.title,
                    category = gallery.category,
                    uploader = "tester",
                    coverUrl = "",
                    galleryUrl = gallery.galleryUrl,
                    status = EKentaiDownloadStatus.COMPLETED,
                    totalPages = 4,
                    downloadedPages = 4,
                    downloadedBytes = 4_000L,
                    localPagePaths = pagePaths
                )
            )
        )

        val vm = MainViewModel(app)
        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiReaderScreen(
                    viewModel = vm,
                    gallery = gallery,
                    initialPageIndex = 0,
                    initialDetails = null,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Reader mode: Vertical").assertIsDisplayed()
        composeTestRule.onNodeWithText("Vertical").assertDoesNotExist()
        composeTestRule.onNodeWithText("Paged LTR").assertDoesNotExist()
        composeTestRule.onNodeWithText("Paged RTL").assertDoesNotExist()

        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Reader mode: Paged LTR").assertIsDisplayed()
        composeTestRule.onNodeWithText("Paged LTR").assertDoesNotExist()

        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Reader mode: Paged RTL").assertIsDisplayed()
        composeTestRule.onNodeWithText("Paged RTL").assertDoesNotExist()
    }

    @Test
    fun manhwaReaderHeader_translateButtonIsIconOnlyWithoutTextLabel() {
        val series = ManhwaMediaItem(
            id = "iron_blade_test",
            title = "Iron Blade",
            posterUrl = "",
            seriesUrl = "https://manhwaread.com/manhwa/iron-blade/"
        )
        val seriesKey = ManhwaReadScraper.normalizeSeriesKey(series)
        val ch1 = ManhwaChapterItem(
            id = "ch1",
            title = "Chapter 1",
            numberLabel = "Ch. 1",
            chapterNumber = 1.0,
            chapterUrl = "https://manhwaread.com/manhwa/iron-blade/chapter-1/"
        )
        val ch1Dir = File(tempDir, "manhwa_ch1")
        val ch1Paths = listOf(createDummyPng(ch1Dir, "0001.png").absolutePath)
        ManhwaDownloadManager.seedDownloadsForTesting(
            app,
            listOf(
                ManhwaChapterDownload(
                    id = ManhwaDownloadManager.buildDownloadId(seriesKey, ch1.chapterUrl),
                    seriesId = seriesKey,
                    seriesTitle = series.title,
                    seriesUrl = series.seriesUrl,
                    chapterNumber = ch1.chapterNumber,
                    numberLabel = ch1.numberLabel,
                    chapterTitle = ch1.title,
                    chapterUrl = ch1.chapterUrl,
                    chapterDirPath = ch1Dir.absolutePath,
                    localPagePaths = ch1Paths,
                    totalPages = 1,
                    downloadedPages = 1,
                    status = ManhwaChapterDownloadStatus.COMPLETED
                )
            )
        )

        val vm = MainViewModel(app)
        composeTestRule.setContent {
            GVJVaultTheme {
                ManhwaReaderScreen(
                    viewModel = vm,
                    series = series,
                    initialChapter = ch1,
                    chapters = listOf(ch1),
                    initialPageIndex = 0,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("manhwa_reader_translate_button").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Translate Chapter").assertIsDisplayed()
        composeTestRule.onNodeWithText("Translate").assertDoesNotExist()
        composeTestRule.onNodeWithText("Translated").assertDoesNotExist()
    }

    @Test
    fun manhwaSeriesScreen_connectsChaptersAnimatesSortAndShowsDescriptionTranslate() {
        val series = ManhwaMediaItem(
            id = "dawn_chronicle",
            title = "Dawn Chronicle",
            posterUrl = "",
            seriesUrl = "https://manhwaread.com/manhwa/dawn-chronicle/"
        )
        val seriesHtml = """
            <html><body>
              <div class="manga-info">
                <h1>Dawn Chronicle</h1>
                <div id="mangaDesc">
                  <div class="manga-desc__content">A young swordsman climbs the crimson tower to restore his shattered clan.</div>
                </div>
                <div class="chapters-list">
                  <div class="chapter-item"><a href="https://manhwaread.com/manhwa/dawn-chronicle/chapter-2/">Chapter 2</a></div>
                  <div class="chapter-item"><a href="https://manhwaread.com/manhwa/dawn-chronicle/chapter-1/">Chapter 1</a></div>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        assertTrue(ManhwaReadScraper.ingestVerifiedHtml(series.seriesUrl, seriesHtml))

        val vm = MainViewModel(app)
        composeTestRule.setContent {
            GVJVaultTheme {
                ManhwaSeriesScreen(
                    viewModel = vm,
                    item = series,
                    onBack = {}
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithTag("manhwa_series_translate_description_button").assertExists()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("Description").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manhwa_series_translate_description_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("manhwa_series_list")
            .performScrollToNode(androidx.compose.ui.test.hasText("Chapter 1"))
        composeTestRule.waitForIdle()

        val ch2BoundsNewest = composeTestRule.onNodeWithText("Chapter 2").getUnclippedBoundsInRoot()
        val ch1BoundsNewest = composeTestRule.onNodeWithText("Chapter 1").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Chapter 2 above Chapter 1 in Newest sort, got ch2.top=${ch2BoundsNewest.top}, ch1.top=${ch1BoundsNewest.top}",
            ch2BoundsNewest.top < ch1BoundsNewest.top
        )
        // Chapter 2 row wraps title + bottom padding + divider + Chapter 1 top padding (~20-26dp between titles),
        // which would be ~34-40dp if separated by 14.dp Arrangement.spacedBy
        val titleDistance = ch1BoundsNewest.top - ch2BoundsNewest.bottom
        assertTrue(
            "Expected connected chapters without card gap (title distance <= 28.dp), got $titleDistance",
            titleDistance <= 28.dp
        )

        composeTestRule.onNodeWithTag("manhwa_series_sort_chapters_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Oldest").assertIsDisplayed()

        composeTestRule.onNodeWithTag("manhwa_series_list")
            .performScrollToNode(androidx.compose.ui.test.hasText("Chapter 2"))
        composeTestRule.waitForIdle()

        val ch1BoundsOldest = composeTestRule.onNodeWithText("Chapter 1").getUnclippedBoundsInRoot()
        val ch2BoundsOldest = composeTestRule.onNodeWithText("Chapter 2").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Chapter 1 above Chapter 2 in Oldest sort, got ch1.top=${ch1BoundsOldest.top}, ch2.top=${ch2BoundsOldest.top}",
            ch1BoundsOldest.top < ch2BoundsOldest.top
        )
    }
}
