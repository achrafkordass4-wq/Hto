package com.example.ui

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.local.AppDatabase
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
import com.example.network.ManhwaSortOrder
import com.example.ui.components.ReaderPageMetricsCache
import com.example.ui.components.ZoomableImage
import com.example.ui.screens.EKentaiCleanPosterCard
import com.example.ui.screens.EKentaiFailedPlaceholderCard
import com.example.ui.screens.EKentaiPosterCardSkeleton
import com.example.ui.screens.EKentaiReaderScreen
import com.example.ui.screens.EKentaiScreen
import com.example.ui.screens.ManhwaCleanPosterCard
import com.example.ui.screens.ManhwaFailedPlaceholderCard
import com.example.ui.screens.ManhwaPosterCardSkeleton
import com.example.ui.screens.ManhwaReaderScreen
import com.example.ui.screens.ManhwaScreen
import com.example.ui.screens.ManhwaSeriesScreen
import com.example.ui.theme.GVJVaultTheme
import com.example.util.CentralCacheRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReaderOptimizationAuditTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var tempTestDir: File

    @Before
    fun setup() {
        app = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, config)
        app.getSharedPreferences("ekentai_saved_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("manhwa_saved_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("ekentai_downloads_manifest_v1", Context.MODE_PRIVATE).edit().clear().commit()
        app.getSharedPreferences("manhwa_downloads_manifest_v1", Context.MODE_PRIVATE).edit().clear().commit()
        EKentaiDownloadManager.clearAllForTesting(app)
        ManhwaDownloadManager.clearAll(app)
        ManhwaReadScraper.clearCaches()
        EKentaiScraper.clearMemoryCaches()
        ReaderPageMetricsCache.clear()
        val db = AppDatabase.getInstance(app)
        runBlocking(Dispatchers.IO) {
            db.clearAllTables()
        }
        tempTestDir = File(app.cacheDir, "reader_audit_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        EKentaiDownloadManager.clearAllForTesting(app)
        ManhwaDownloadManager.clearAll(app)
        ManhwaReadScraper.clearCaches()
        EKentaiScraper.clearMemoryCaches()
        ReaderPageMetricsCache.clear()
        runCatching { tempTestDir.deleteRecursively() }
    }

    private fun createDummyPngFile(subDir: File, name: String, width: Int = 80, height: Int = 120): File {
        subDir.mkdirs()
        val file = File(subDir, name)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(AndroidColor.DKGRAY)
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 90, out)
        }
        bmp.recycle()
        return file
    }

    @Test
    fun readerPageMetricsCache_clampsRatiosBoundsCapacityAndRespondsToTrimMemory() {
        ReaderPageMetricsCache.recordDimensions("tiny_ratio", 10, 10_000)
        assertEquals(0.05f, ReaderPageMetricsCache.getAspectRatio("tiny_ratio")!!, 0.001f)

        ReaderPageMetricsCache.recordDimensions("huge_ratio", 10_000, 10)
        assertEquals(10f, ReaderPageMetricsCache.getAspectRatio("huge_ratio")!!, 0.001f)

        ReaderPageMetricsCache.recordDimensions("valid_page", 800, 1600)
        assertEquals(0.5f, ReaderPageMetricsCache.getAspectRatio("valid_page")!!, 0.001f)

        for (i in 0 until 1250) {
            ReaderPageMetricsCache.recordDimensions("bulk_page_$i", 800, 1200)
        }
        assertTrue(ReaderPageMetricsCache.size() <= 1000)

        val beforeTrim = ReaderPageMetricsCache.size()
        CentralCacheRegistry.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        assertTrue(ReaderPageMetricsCache.size() < beforeTrim)

        CentralCacheRegistry.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        assertEquals(0, ReaderPageMetricsCache.size())
    }

    @Test
    fun ekentaiScraper_coalesceInFlightSurvivesFirstCallerCancellation() = runBlocking {
        val map = ConcurrentHashMap<String, Deferred<String>>()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val executions = AtomicInteger(0)

        val caller1 = async(Dispatchers.IO) {
            EKentaiScraper.coalesceInFlight(map, "shared_key") {
                executions.incrementAndGet()
                started.complete(Unit)
                release.await()
                "resolved_image_payload"
            }
        }
        started.await()

        val caller2 = async(Dispatchers.IO) {
            EKentaiScraper.coalesceInFlight(map, "shared_key") {
                executions.incrementAndGet()
                "should_not_run_twice"
            }
        }

        // Cancel caller 1 mid-flight while caller 2 is awaiting the shared result
        delay(40L)
        caller1.cancel(CancellationException("Scroll away"))
        runCatching { caller1.await() }

        release.complete(Unit)
        val result2 = caller2.await()
        assertEquals("resolved_image_payload", result2)
        assertEquals(1, executions.get())
    }

    @Test
    fun manhwaDownloadManager_getCompletedLocalPagesRejectsMissingOrEmptyFiles() {
        val seriesKey = "audit_series"
        val chapterUrl = "https://manhwaread.com/manhwa/audit-series/chapter-1/"
        val dir = File(tempTestDir, "manhwa_missing_check").apply { mkdirs() }
        val f1 = createDummyPngFile(dir, "page_001.png")
        val f2 = createDummyPngFile(dir, "page_002.png")

        val entry = ManhwaChapterDownload(
            id = ManhwaDownloadManager.buildDownloadId(seriesKey, chapterUrl),
            seriesId = seriesKey,
            seriesTitle = "Audit Series",
            seriesUrl = "https://manhwaread.com/manhwa/audit-series/",
            chapterNumber = 1.0,
            numberLabel = "Ch. 1",
            chapterTitle = "Chapter 1",
            chapterUrl = chapterUrl,
            chapterDirPath = dir.absolutePath,
            localPagePaths = listOf(f1.absolutePath, f2.absolutePath),
            totalPages = 2,
            downloadedPages = 2,
            status = ManhwaChapterDownloadStatus.COMPLETED
        )
        ManhwaDownloadManager.seedDownloadsForTesting(app, listOf(entry))

        // Complete when all files exist and non-empty
        val complete = ManhwaDownloadManager.getCompletedLocalPages(seriesKey, chapterUrl)
        assertNotNull(complete)
        assertEquals(2, complete?.size)

        // Delete page 1 -> must NOT return truncated list [page 2] shifted to index 0
        assertTrue(f1.delete())
        assertNull(ManhwaDownloadManager.getCompletedLocalPages(seriesKey, chapterUrl))
    }

    @Test
    fun ekentaiReader_longGalleryRestoresPageSwitchesModesAndSavesProgressOnBack() {
        val gallery = EKentaiGalleryItem(
            gid = "990123",
            token = "fedcba9876",
            title = "Long Audit Gallery",
            category = "Manga",
            coverUrl = "",
            galleryUrl = "https://e-hentai.org/g/990123/fedcba9876/",
            pages = 50
        )
        val galleryDir = File(tempTestDir, "ekentai_50pages")
        val pagePaths = (1..50).map { idx ->
            createDummyPngFile(galleryDir, "page_${idx.toString().padStart(3, '0')}.png").absolutePath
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
                    totalPages = 50,
                    downloadedPages = 50,
                    downloadedBytes = 10_000L,
                    localPagePaths = pagePaths
                )
            )
        )

        val vm = MainViewModel(app)
        var backPressed by mutableStateOf(false)
        var showReader by mutableStateOf(true)

        composeTestRule.setContent {
            GVJVaultTheme {
                if (showReader) {
                    EKentaiReaderScreen(
                        viewModel = vm,
                        gallery = gallery,
                        initialPageIndex = 24,
                        initialDetails = null,
                        onBack = {
                            backPressed = true
                            showReader = false
                        }
                    )
                }
            }
        }

        // Verify restored to Page 25 / 50 (index 24) and NOT overwritten to Page 1 / 50
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("Page 25 / 50").assertExists()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("Page 25 / 50").assertIsDisplayed()

        // Navigate rapidly forward across several pages
        repeat(3) {
            composeTestRule.onNodeWithTag("ekentai_reader_next_button").performClick()
        }
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("Page 28 / 50").assertExists()
                true
            }.getOrDefault(false)
        }

        // Cycle reading modes: Vertical -> Paged LTR -> Paged RTL -> Vertical preserving page 28
        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ekentai_reader_pager").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Reader mode: Paged LTR").assertIsDisplayed()
        composeTestRule.onNodeWithText("Page 28 / 50").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Reader mode: Paged RTL").assertIsDisplayed()
        composeTestRule.onNodeWithText("Page 28 / 50").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ekentai_reader_vertical_list").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Reader mode: Vertical").assertIsDisplayed()
        composeTestRule.onNodeWithText("Page 28 / 50").assertIsDisplayed()

        // Exit reader and verify progress flushed immediately to ViewModel state & disk prefs
        composeTestRule.onNodeWithTag("ekentai_reader_back_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(backPressed)

        assertEquals(27, vm.getEKentaiLastReadPage(gallery.gid, gallery.token))
        val deadline = System.currentTimeMillis() + 3000L
        var savedDiskJson: String? = null
        while (System.currentTimeMillis() < deadline) {
            savedDiskJson = app.getSharedPreferences("ekentai_saved_prefs", Context.MODE_PRIVATE)
                .getString("ekentai_progress_json", null)
            if (!savedDiskJson.isNullOrBlank() && savedDiskJson.contains("27")) break
            Thread.sleep(25L)
        }
        assertNotNull(savedDiskJson)
        assertTrue(savedDiskJson!!.contains("27"))
    }

    @Test
    fun manhwaReader_chapterTransitionsSaveAndRestoreProgressAcrossSeriesScreen() {
        val series = ManhwaMediaItem(
            id = "chronicle_blade",
            title = "Chronicle Blade",
            posterUrl = "",
            seriesUrl = "https://manhwaread.com/manhwa/chronicle-blade/"
        )
        val seriesKey = ManhwaReadScraper.normalizeSeriesKey(series)
        val ch1 = ManhwaChapterItem(
            id = "ch1",
            chapterNumber = 1.0,
            numberLabel = "Ch. 1",
            title = "Chapter 1",
            chapterUrl = "https://manhwaread.com/manhwa/chronicle-blade/chapter-1/"
        )
        val ch2 = ManhwaChapterItem(
            id = "ch2",
            chapterNumber = 2.0,
            numberLabel = "Ch. 2",
            title = "Chapter 2",
            chapterUrl = "https://manhwaread.com/manhwa/chronicle-blade/chapter-2/"
        )
        val chapters = listOf(ch1, ch2)

        val ch1Dir = File(tempTestDir, "manhwa_ch1")
        val ch2Dir = File(tempTestDir, "manhwa_ch2")
        val ch1Paths = (1..20).map { idx ->
            createDummyPngFile(ch1Dir, "p_${idx.toString().padStart(3, '0')}.png").absolutePath
        }
        val ch2Paths = (1..15).map { idx ->
            createDummyPngFile(ch2Dir, "p_${idx.toString().padStart(3, '0')}.png").absolutePath
        }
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
                    chapterTitle = ch1.chapterTitleCompat(),
                    chapterUrl = ch1.chapterUrl,
                    chapterDirPath = ch1Dir.absolutePath,
                    localPagePaths = ch1Paths,
                    totalPages = 20,
                    downloadedPages = 20,
                    status = ManhwaChapterDownloadStatus.COMPLETED
                ),
                ManhwaChapterDownload(
                    id = ManhwaDownloadManager.buildDownloadId(seriesKey, ch2.chapterUrl),
                    seriesId = seriesKey,
                    seriesTitle = series.title,
                    seriesUrl = series.seriesUrl,
                    chapterNumber = ch2.chapterNumber,
                    numberLabel = ch2.numberLabel,
                    chapterTitle = ch2.chapterTitleCompat(),
                    chapterUrl = ch2.chapterUrl,
                    chapterDirPath = ch2Dir.absolutePath,
                    localPagePaths = ch2Paths,
                    totalPages = 15,
                    downloadedPages = 15,
                    status = ManhwaChapterDownloadStatus.COMPLETED
                )
            )
        )

        // Seed verified series HTML so ManhwaSeriesScreen loads offline/verified chapters immediately
        val seriesHtml = """
            <html><body>
              <div class="manga-info">
                <h1>Chronicle Blade</h1>
                <div class="chapters-list">
                  <div class="chapter-item"><a href="https://manhwaread.com/manhwa/chronicle-blade/chapter-2/">Chapter 2</a></div>
                  <div class="chapter-item"><a href="https://manhwaread.com/manhwa/chronicle-blade/chapter-1/">Chapter 1</a></div>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        ManhwaReadScraper.ingestVerifiedHtml(series.seriesUrl, seriesHtml)

        val vm = MainViewModel(app)
        var showReader by mutableStateOf(true)
        var openedPageIndex by mutableIntStateOf(6) // resume Ch.1 at page 7 (index 6)
        var useSeriesScreen by mutableStateOf(false)

        composeTestRule.setContent {
            GVJVaultTheme {
                when {
                    useSeriesScreen -> {
                        ManhwaSeriesScreen(
                            viewModel = vm,
                            item = series,
                            onBack = {}
                        )
                    }
                    showReader -> {
                        ManhwaReaderScreen(
                            viewModel = vm,
                            series = series,
                            initialChapter = ch1,
                            chapters = chapters,
                            initialPageIndex = openedPageIndex,
                            onBack = { showReader = false }
                        )
                    }
                }
            }
        }

        // Wait until Chapter 1 restores to page 7 / 20
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("7 / 20").assertExists()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("Chapter 1").assertIsDisplayed()

        // Switch Next -> Chapter 2 and verify reset to 1 / 15
        composeTestRule.onNodeWithTag("manhwa_reader_next_chapter_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("Chapter 2").assertExists()
                composeTestRule.onNodeWithText("1 / 15").assertExists()
                true
            }.getOrDefault(false)
        }

        // Switch Prev -> Chapter 1 and verify clean reset to 1 / 20
        composeTestRule.onNodeWithTag("manhwa_reader_prev_chapter_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("Chapter 1").assertExists()
                composeTestRule.onNodeWithText("1 / 20").assertExists()
                true
            }.getOrDefault(false)
        }

        // Switch back Next -> Chapter 2, exit, and verify reading progress saved on Chapter 2
        composeTestRule.onNodeWithTag("manhwa_reader_next_chapter_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("Chapter 2").assertExists()
                true
            }.getOrDefault(false)
        }

        composeTestRule.onNodeWithTag("manhwa_reader_back_button").performClick()
        composeTestRule.waitForIdle()

        val savedProgress = vm.getManhwaReadingProgress(series)
        assertNotNull(savedProgress)
        assertEquals(ch2.chapterUrl, savedProgress?.chapterUrl)

        // Open ManhwaSeriesScreen and verify primary button shows "Continue Ch. 2"
        useSeriesScreen = true
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("Continue Ch. 2").assertExists()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithTag("manhwa_series_read_first_button").performClick()
        composeTestRule.waitForIdle()
        val dest = vm.screenState.value as? ScreenState.ManhwaReader
        assertNotNull(dest)
        assertEquals(ch2.chapterUrl, dest?.chapter?.chapterUrl)
    }

    @Test
    fun zoomableImage_doubleTapTogglesZoomAndResetKeyResetsState() {
        val sampleFile = createDummyPngFile(tempTestDir, "zoom_sample.png", 200, 300)
        var isZoomedState by mutableStateOf(false)
        var resetKey by mutableIntStateOf(0)

        composeTestRule.setContent {
            GVJVaultTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    ZoomableImage(
                        model = sampleFile,
                        contentDescription = "Zoom test page",
                        resetKey = resetKey,
                        onZoomChanged = { isZoomedState = it },
                        modifier = Modifier.testTag("zoom_test_root")
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        assertFalse(isZoomedState)

        // Double tap zooms in
        composeTestRule.onNodeWithTag("zoom_test_root")
            .assertIsDisplayed()
            .performTouchInput { doubleClick() }
        composeTestRule.waitUntil(timeoutMillis = 3000L) { isZoomedState }
        assertTrue(isZoomedState)

        // Changing resetKey resets zoom back to 1x
        resetKey = 1
        composeTestRule.waitUntil(timeoutMillis = 3000L) { !isZoomedState }
        assertFalse(isZoomedState)
    }

    @Test
    fun manhwaReadScraper_parsesMultiPagePaginationVariantsAndFinalPage() {
        // Variant 1: Tailwind/custom numbered pagination bar without .wp-pagenavi
        val customBarHtml = """
            <html><body>
              <div class="main-container">
                <div class="manga-item">
                  <a class="manga-item__link" href="/manhwa/alpha-one/">Alpha One</a>
                </div>
              </div>
              <nav aria-label="Pagination" class="flex gap-2">
                <span aria-current="page">1</span>
                <a href="/page/2/?sortby=release&order=desc">2</a>
                <a href="/page/3/?sortby=release&order=desc">3</a>
                <a href="/page/2/?sortby=release&order=desc">›</a>
              </nav>
            </body></html>
        """.trimIndent()
        val p1 = ManhwaReadScraper.parseCatalogPageHtml(customBarHtml, requestedPage = 1)
        assertTrue(p1.hasNextPage)
        assertEquals(1, p1.currentPage)
        assertEquals(3, p1.totalPages)
        assertEquals("https://manhwaread.com/page/2/?sortby=release&order=desc", p1.nextPageUrl)

        // Variant 2: Head link rel=next with ?paged=2
        val relNextHtml = """
            <html>
              <head><link rel="next" href="https://manhwaread.com/?paged=2&sortby=daily_top&order=desc" /></head>
              <body>
                <div class="main-container">
                  <div class="manga-item">
                    <a class="manga-item__link" href="/manhwa/beta-two/">Beta Two</a>
                  </div>
                </div>
              </body>
            </html>
        """.trimIndent()
        val relPage = ManhwaReadScraper.parseCatalogPageHtml(relNextHtml, requestedPage = 1)
        assertTrue(relPage.hasNextPage)
        assertEquals("https://manhwaread.com/?paged=2&sortby=daily_top&order=desc", relPage.nextPageUrl)

        // Variant 3: Final page 3 of 3 with disabled Next anchor -> hasNextPage must be false
        val finalPageHtml = """
            <html><body>
              <div class="main-container">
                <div class="manga-item">
                  <a class="manga-item__link" href="/manhwa/gamma-three/">Gamma Three</a>
                </div>
              </div>
              <nav aria-label="Pagination">
                <a href="/page/1/?sortby=release&order=desc">1</a>
                <a href="/page/2/?sortby=release&order=desc">2</a>
                <span aria-current="page">3</span>
                <a class="next disabled" aria-disabled="true" href="#">Next</a>
              </nav>
            </body></html>
        """.trimIndent()
        val finalPage = ManhwaReadScraper.parseCatalogPageHtml(finalPageHtml, requestedPage = 3)
        assertFalse(finalPage.hasNextPage)
        assertNull(finalPage.nextPageUrl)
        assertEquals(3, finalPage.currentPage)
        assertEquals(3, finalPage.totalPages)
    }

    @Test
    fun manhwaInfiniteScroll_fetchesAllPagesOneTwoThreeAndSyncsCatalogState() {
        fun buildCatalogPageHtml(
            page: Int,
            totalPages: Int,
            slugs: List<Pair<String, String>>,
            sortBy: String = "release"
        ): String {
            val cards = slugs.joinToString("\n") { (slug, title) ->
                """
                <div class="manga-item">
                  <div class="manga-item__img"><img src="https://cdn.manhwaread.com/$slug.jpg" alt="$title" /></div>
                  <a class="manga-item__link" href="https://manhwaread.com/manhwa/$slug/">$title</a>
                  <div class="manga-item__latest">Ch. ${page * 10}</div>
                </div>
                """.trimIndent()
            }
            val pageLinks = (1..totalPages).joinToString("\n") { num ->
                if (num == page) {
                    """<span aria-current="page">$num</span>"""
                } else {
                    val href = if (num == 1) {
                        "https://manhwaread.com/?sortby=$sortBy&order=desc"
                    } else {
                        "https://manhwaread.com/page/$num/?sortby=$sortBy&order=desc"
                    }
                    """<a href="$href">$num</a>"""
                }
            }
            return """
                <html><body>
                  <div class="main-container">$cards</div>
                  <nav aria-label="Pagination">$pageLinks</nav>
                </body></html>
            """.trimIndent()
        }

        val page1Html = buildCatalogPageHtml(
            page = 1,
            totalPages = 3,
            slugs = (1..6).map { "series-p1-$it" to "Series P1 $it" }
        )
        val page2Html = buildCatalogPageHtml(
            page = 2,
            totalPages = 3,
            // Include 1 overlapping item from page 1 ("series-p1-6") + 5 unique items
            slugs = listOf("series-p1-6" to "Series P1 6") + (1..5).map { "series-p2-$it" to "Series P2 $it" }
        )
        val page3Html = buildCatalogPageHtml(
            page = 3,
            totalPages = 3,
            slugs = (1..6).map { "series-p3-$it" to "Series P3 $it" }
        )
        val dailyTopPage1Html = buildCatalogPageHtml(
            page = 1,
            totalPages = 2,
            slugs = (1..4).map { "daily-top-$it" to "Daily Top $it" },
            sortBy = "daily_top"
        )

        val p1Url = ManhwaReadScraper.buildPrimaryFeedUrl(page = 1, order = ManhwaSortOrder.LATEST_RELEASE)
        val p2Url = ManhwaReadScraper.buildPrimaryFeedUrl(page = 2, order = ManhwaSortOrder.LATEST_RELEASE)
        val p3Url = ManhwaReadScraper.buildPrimaryFeedUrl(page = 3, order = ManhwaSortOrder.LATEST_RELEASE)
        val dailyP1Url = ManhwaReadScraper.buildPrimaryFeedUrl(page = 1, order = ManhwaSortOrder.DAILY_TOP)

        assertTrue(ManhwaReadScraper.ingestVerifiedHtml(p1Url, page1Html))
        assertTrue(ManhwaReadScraper.ingestVerifiedHtml(p2Url, page2Html))
        assertTrue(ManhwaReadScraper.ingestVerifiedHtml(p3Url, page3Html))
        assertTrue(ManhwaReadScraper.ingestVerifiedHtml(dailyP1Url, dailyTopPage1Html))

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

        // 1. Wait for Page 1 to load and render
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.manhwaFeed.value.isNotEmpty() && !vm.isManhwaLoading.value
        }

        // 2. Scroll to bottom of loaded items -> infinite scroll fetches Page 2 (6 + 5 unique = 11)
        if (vm.manhwaCurrentPage.value < 2) {
            composeTestRule.onNodeWithTag("manhwa_browse_grid")
                .performScrollToIndex(vm.manhwaFeed.value.size)
        }
        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            vm.manhwaCurrentPage.value >= 2 &&
                vm.manhwaFeed.value.size >= 11 &&
                !vm.isManhwaLoadingMore.value
        }

        // 3. Scroll again near bottom -> infinite scroll fetches Page 3 (11 + 6 = 17)
        if (vm.manhwaCurrentPage.value < 3) {
            composeTestRule.onNodeWithTag("manhwa_browse_grid")
                .performScrollToIndex(vm.manhwaFeed.value.size)
        }
        composeTestRule.waitUntil(timeoutMillis = 8_000L) {
            vm.manhwaCurrentPage.value == 3 &&
                vm.manhwaFeed.value.size == 17 &&
                !vm.manhwaCanLoadMore.value &&
                !vm.isManhwaLoadingMore.value
        }

        assertEquals(3, vm.manhwaCurrentPage.value)
        assertEquals(3, vm.manhwaTotalPages.value)
        assertFalse(vm.manhwaCanLoadMore.value)
        assertNull(vm.manhwaLoadMoreError.value)
        assertEquals(17, vm.manhwaFeed.value.size)

        // Verify catalog state stays in sync with browse pagination across pages 1..3
        val syncedCatalog = vm.manhwaCatalogStates.value[ManhwaSortOrder.LATEST_RELEASE]
        assertNotNull(syncedCatalog)
        assertEquals(17, syncedCatalog?.items?.size)
        assertEquals(3, syncedCatalog?.currentPage)
        assertEquals(3, syncedCatalog?.totalPages)
        assertFalse(syncedCatalog?.canLoadMore ?: true)

        // Verify UI header reflects Page 3 / 3 · 17 loaded and bottom footer appears on scroll
        composeTestRule.onNodeWithTag("manhwa_browse_grid").performScrollToIndex(0)
        composeTestRule.onNodeWithTag("manhwa_pagination_status_text").assertIsDisplayed()
        composeTestRule.onNodeWithText("Page 3 / 3 · 17 loaded").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manhwa_browse_grid")
            .performScrollToNode(hasTestTag("manhwa_end_of_catalog_footer"))
        composeTestRule.onNodeWithTag("manhwa_end_of_catalog_footer").assertIsDisplayed()
        composeTestRule.onNodeWithText("All 17 titles loaded").assertIsDisplayed()
    }

    @Test
    fun manhwaPosterCard_matchesSkeletonAndFailedCardGeometryAcrossFontScales() {
        val sampleItem = ManhwaMediaItem(
            id = "locked_blade",
            title = "Very Long Manhwa Series Title That Wraps Or Ellipsizes Cleanly",
            posterUrl = "",
            seriesUrl = "https://manhwaread.com/manhwa/locked-blade/",
            latestChapter = "Ch. 142",
            rating = "4.9"
        )
        var activeFontScale by mutableStateOf(1.0f)

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = activeFontScale)
            ) {
                GVJVaultTheme {
                    Row(modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                        ManhwaCleanPosterCard(
                            item = sampleItem,
                            isSaved = false,
                            onClick = {},
                            modifier = Modifier.width(118.dp)
                        )
                        ManhwaPosterCardSkeleton(
                            cardIndex = 0,
                            modifier = Modifier
                                .width(118.dp)
                                .testTag("manhwa_test_skeleton_card")
                        )
                        ManhwaFailedPlaceholderCard(
                            catalogTitle = "Latest Release",
                            onClick = {},
                            cardIndex = 0,
                            modifier = Modifier
                                .width(118.dp)
                                .testTag("manhwa_test_failed_card")
                        )
                    }
                }
            }
        }

        val seriesKey = ManhwaReadScraper.normalizeSeriesKey(sampleItem)
        fun assertExactBoundsMatch() {
            composeTestRule.waitForIdle()
            val realBounds = composeTestRule.onNodeWithTag("manhwa_poster_card_$seriesKey").getUnclippedBoundsInRoot()
            val skelBounds = composeTestRule.onNodeWithTag("manhwa_test_skeleton_card").getUnclippedBoundsInRoot()
            val failBounds = composeTestRule.onNodeWithTag("manhwa_test_failed_card").getUnclippedBoundsInRoot()

            assertEquals(118f, realBounds.width.value, 0.5f)
            assertEquals(realBounds.width.value, skelBounds.width.value, 0.5f)
            assertEquals(realBounds.width.value, failBounds.width.value, 0.5f)
            assertEquals(realBounds.height.value, skelBounds.height.value, 0.5f)
            assertEquals(realBounds.height.value, failBounds.height.value, 0.5f)
        }

        assertExactBoundsMatch()

        // Verify exact pixel-locked height holds even at 1.4x accessibility font scale
        activeFontScale = 1.4f
        assertExactBoundsMatch()
    }

    @Test
    fun manhwaScreen_displaysInitialSpotlightAndHeaderSkeletonDuringLoading() {
        val vm = MainViewModel(app)
        composeTestRule.setContent {
            GVJVaultTheme {
                ManhwaScreen(
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        composeTestRule.onNodeWithTag("manhwa_browse_skeleton_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manhwa_initial_header_skeleton").assertIsDisplayed()
    }

    @Test
    fun ekentaiPosterCard_matchesSkeletonAndFailedCardGeometryAcrossFontScales() {
        val sampleItem = EKentaiGalleryItem(
            gid = "300421",
            token = "abc123def0",
            title = "Very Long E-Kentai Gallery Title That Wraps Or Ellipsizes Cleanly",
            category = "Doujinshi",
            coverUrl = "",
            galleryUrl = "https://e-hentai.org/g/300421/abc123def0/",
            pages = 48,
            rating = 4.85f
        )
        var activeFontScale by mutableStateOf(1.0f)

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = activeFontScale)
            ) {
                GVJVaultTheme {
                    Row(modifier = Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                        EKentaiCleanPosterCard(
                            item = sampleItem,
                            isSaved = false,
                            onClick = {},
                            modifier = Modifier.width(118.dp)
                        )
                        EKentaiPosterCardSkeleton(
                            cardIndex = 0,
                            modifier = Modifier
                                .width(118.dp)
                                .testTag("ekentai_test_skeleton_card")
                        )
                        EKentaiFailedPlaceholderCard(
                            feedLabel = "Latest",
                            onClick = {},
                            cardIndex = 0,
                            modifier = Modifier
                                .width(118.dp)
                                .testTag("ekentai_test_failed_card")
                        )
                    }
                }
            }
        }

        val galleryKey = EKentaiScraper.normalizeGalleryKey(sampleItem)
        fun assertExactBoundsMatch() {
            composeTestRule.waitForIdle()
            val realBounds = composeTestRule.onNodeWithTag("ekentai_poster_card_$galleryKey").getUnclippedBoundsInRoot()
            val skelBounds = composeTestRule.onNodeWithTag("ekentai_test_skeleton_card").getUnclippedBoundsInRoot()
            val failBounds = composeTestRule.onNodeWithTag("ekentai_test_failed_card").getUnclippedBoundsInRoot()

            assertEquals(118f, realBounds.width.value, 0.5f)
            assertEquals(realBounds.width.value, skelBounds.width.value, 0.5f)
            assertEquals(realBounds.width.value, failBounds.width.value, 0.5f)
            assertEquals(realBounds.height.value, skelBounds.height.value, 0.5f)
            assertEquals(realBounds.height.value, failBounds.height.value, 0.5f)
        }

        assertExactBoundsMatch()

        // Verify exact pixel-locked height holds even at 1.4x accessibility font scale
        activeFontScale = 1.4f
        assertExactBoundsMatch()
    }

    @Test
    fun ekentaiScreen_displaysInitialHeaderSkeletonDuringLoading() {
        val vm = MainViewModel(app)
        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiScreen(
                    viewModel = vm,
                    onBack = {}
                )
            }
        }
        composeTestRule.onNodeWithTag("ekentai_browse_skeleton_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ekentai_initial_header_skeleton").assertIsDisplayed()
    }

    private fun ManhwaChapterItem.chapterTitleCompat(): String = title
}
