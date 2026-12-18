package com.example.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.downloads.EKentaiDownloadManager
import com.example.downloads.EKentaiDownloadStatus
import com.example.downloads.EKentaiGalleryDownload
import com.example.network.EKentaiCategory
import com.example.network.EKentaiFilterState
import com.example.network.EKentaiGalleryItem
import com.example.network.EKentaiScraper
import com.example.ui.components.ReaderPageMetricsCache
import com.example.ui.screens.EKentaiReaderScreen
import com.example.ui.screens.EKentaiSavedSortOption
import com.example.ui.theme.GVJVaultTheme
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
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EKentaiAuditTest {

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
        app.getSharedPreferences("ekentai_downloads_manifest_v1", Context.MODE_PRIVATE).edit().clear().commit()
        EKentaiDownloadManager.clearAllForTesting(app)
        EKentaiScraper.clearMemoryCaches()
        ReaderPageMetricsCache.clear()
        tempTestDir = File(app.cacheDir, "ekentai_audit_test_${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        EKentaiDownloadManager.clearAllForTesting(app)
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
    fun coalesceInFlight_cancelsSoleCallerUpstream_andSurvivesActiveSecondWaiter() = runBlocking {
        // 1. Sole caller cancels -> upstream block MUST cancel cleanly and remove key
        val map1 = ConcurrentHashMap<String, Deferred<String>>()
        val started1 = CompletableDeferred<Unit>()
        val aborted1 = CompletableDeferred<Unit>()
        val upstreamCancelled = AtomicBoolean(false)

        val soleCaller = async(Dispatchers.IO) {
            EKentaiScraper.coalesceInFlight(map1, "sole_key") {
                try {
                    started1.complete(Unit)
                    delay(10_000L)
                    "never_reached"
                } catch (ce: CancellationException) {
                    upstreamCancelled.set(true)
                    aborted1.complete(Unit)
                    throw ce
                }
            }
        }
        started1.await()
        soleCaller.cancel(CancellationException("Left screen"))
        runCatching { soleCaller.await() }
        aborted1.await()

        assertTrue(upstreamCancelled.get())
        assertTrue(map1.isEmpty())

        // 2. Caller 1 + Caller 2 share key; Caller 1 cancels -> Caller 2 still completes with 1 execution
        val map2 = ConcurrentHashMap<String, Deferred<String>>()
        val started2 = CompletableDeferred<Unit>()
        val release2 = CompletableDeferred<Unit>()
        val executions = AtomicInteger(0)

        val caller1 = async(Dispatchers.IO) {
            EKentaiScraper.coalesceInFlight(map2, "shared_key") {
                executions.incrementAndGet()
                started2.complete(Unit)
                release2.await()
                "shared_result"
            }
        }
        started2.await()

        val caller2 = async(Dispatchers.IO) {
            EKentaiScraper.coalesceInFlight(map2, "shared_key") {
                executions.incrementAndGet()
                "duplicate_should_not_run"
            }
        }

        delay(40L)
        caller1.cancel(CancellationException("Scroll away"))
        runCatching { caller1.await() }

        release2.complete(Unit)
        assertEquals("shared_result", caller2.await())
        assertEquals(1, executions.get())
    }

    @Test
    fun downloadManager_rejectsHtmlCorruptImagesAndEnforcesMagicByteValidation() {
        val validPng = createDummyPngFile(tempTestDir, "valid_page.png")
        assertTrue(EKentaiDownloadManager.isValidImageFile(validPng))

        val htmlErrorFile = File(tempTestDir, "corrupt_509.jpg").apply {
            writeText("<!DOCTYPE html><html><body>509 Bandwidth Limit Exceeded</body></html>")
        }
        assertFalse(EKentaiDownloadManager.isValidImageFile(htmlErrorFile))

        val gallery = EKentaiGalleryItem(
            gid = "880011",
            token = "aaa111bbb2",
            title = "Validation Gallery",
            category = "Manga",
            coverUrl = "",
            galleryUrl = "https://e-hentai.org/g/880011/aaa111bbb2/",
            pages = 2
        )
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
                    coverUrl = gallery.coverUrl,
                    galleryUrl = gallery.galleryUrl,
                    status = EKentaiDownloadStatus.COMPLETED,
                    totalPages = 2,
                    downloadedPages = 2,
                    localPagePaths = listOf(validPng.absolutePath, htmlErrorFile.absolutePath)
                )
            )
        )

        // Corrupt HTML page saved as .jpg MUST cause getCompletedLocalPages to reject offline set
        assertNull(EKentaiDownloadManager.getCompletedLocalPages(gallery.gid, gallery.token))
    }

    @Test
    fun downloadManager_deleteFollowedByImmediateReenqueuePreservesNewQueueEntry() {
        val item = EKentaiGalleryItem(
            gid = "770022",
            token = "ccc333ddd4",
            title = "Race Test Gallery",
            category = "Manga",
            coverUrl = "",
            galleryUrl = "https://e-hentai.org/g/770022/ccc333ddd4/",
            pages = 12
        )
        val key = EKentaiScraper.normalizeGalleryKey(item)
        val offlineRoot = File(app.filesDir, "vault_offline_ekentai")
        val galleryDir = File(offlineRoot, key.replace(Regex("[^a-zA-Z0-9_-]"), "_")).apply { mkdirs() }
        createDummyPngFile(galleryDir, "page_0001.png")

        EKentaiDownloadManager.seedDownloadsForTesting(
            app,
            listOf(
                EKentaiGalleryDownload(
                    id = key,
                    gid = item.gid,
                    token = item.token,
                    title = item.title,
                    category = item.category,
                    uploader = "tester",
                    coverUrl = item.coverUrl,
                    galleryUrl = item.galleryUrl,
                    status = EKentaiDownloadStatus.PAUSED,
                    totalPages = 12,
                    downloadedPages = 1
                )
            )
        )

        // Delete & immediately re-enqueue synchronously on caller thread
        EKentaiDownloadManager.deleteGallery(app, key)
        val reEnqueued = EKentaiDownloadManager.enqueueGallery(app, item)

        assertEquals(key, reEnqueued.id)
        assertEquals(12, reEnqueued.totalPages)
        assertTrue(EKentaiDownloadManager.downloads.value.any { it.id == key })
    }

    @Test
    fun viewModel_savedSortAlphabeticalDoesNotTriggerNetwork_andResetClearsSearchAndFilters() {
        val vm = MainViewModel(app)

        // Switching between local sort variants (FAVORITED_TIME -> TITLE_AZ -> TITLE_ZA) must NOT trigger network load
        vm.setEKentaiSavedSortOption(EKentaiSavedSortOption.TITLE_AZ)
        assertEquals(EKentaiSavedSortOption.TITLE_AZ, vm.ekentaiSavedSortOption.value)
        assertFalse(vm.isEKentaiFavoritesLoading.value)

        vm.setEKentaiSavedSortOption(EKentaiSavedSortOption.TITLE_ZA)
        assertEquals(EKentaiSavedSortOption.TITLE_ZA, vm.ekentaiSavedSortOption.value)
        assertFalse(vm.isEKentaiFavoritesLoading.value)

        // Apply non-default filters and search, then reset together
        vm.setEKentaiFilters(
            EKentaiFilterState(
                selectedCategories = setOf(EKentaiCategory.DOUJINSHI),
                minRating = 4,
                onlyTorrents = true
            )
        )
        vm.setEKentaiSearchQuery("sample_tag")
        assertEquals("sample_tag", vm.ekentaiSearchQuery.value)
        assertTrue(vm.ekentaiFilterState.value.activeFilterCount > 0)

        vm.resetEKentaiSearchAndFilters()
        assertEquals("", vm.ekentaiSearchQuery.value)
        assertEquals(0, vm.ekentaiFilterState.value.activeFilterCount)
    }

    @Test
    fun ekentaiReader_longGalleryRestoresPageSwitchesModesAndResetsAcrossGalleries() {
        val galleryA = EKentaiGalleryItem(
            gid = "991100",
            token = "1122334455",
            title = "Long Gallery A",
            category = "Manga",
            coverUrl = "",
            galleryUrl = "https://e-hentai.org/g/991100/1122334455/",
            pages = 40
        )
        val galleryB = EKentaiGalleryItem(
            gid = "992200",
            token = "6677889900",
            title = "Gallery B",
            category = "Doujinshi",
            coverUrl = "",
            galleryUrl = "https://e-hentai.org/g/992200/6677889900/",
            pages = 10
        )

        val dirA = File(tempTestDir, "gallery_a")
        val pathsA = (1..40).map { idx ->
            createDummyPngFile(dirA, "page_${idx.toString().padStart(4, '0')}.png").absolutePath
        }
        val dirB = File(tempTestDir, "gallery_b")
        val pathsB = (1..10).map { idx ->
            createDummyPngFile(dirB, "page_${idx.toString().padStart(4, '0')}.png").absolutePath
        }

        val keyA = EKentaiScraper.normalizeGalleryKey(galleryA)
        val keyB = EKentaiScraper.normalizeGalleryKey(galleryB)

        EKentaiDownloadManager.seedDownloadsForTesting(
            app,
            listOf(
                EKentaiGalleryDownload(
                    id = keyA,
                    gid = galleryA.gid,
                    token = galleryA.token,
                    title = galleryA.title,
                    category = galleryA.category,
                    uploader = "tester",
                    coverUrl = galleryA.coverUrl,
                    galleryUrl = galleryA.galleryUrl,
                    status = EKentaiDownloadStatus.COMPLETED,
                    totalPages = 40,
                    downloadedPages = 40,
                    localPagePaths = pathsA
                ),
                EKentaiGalleryDownload(
                    id = keyB,
                    gid = galleryB.gid,
                    token = galleryB.token,
                    title = galleryB.title,
                    category = galleryB.category,
                    uploader = "tester",
                    coverUrl = galleryB.coverUrl,
                    galleryUrl = galleryB.galleryUrl,
                    status = EKentaiDownloadStatus.COMPLETED,
                    totalPages = 10,
                    downloadedPages = 10,
                    localPagePaths = pathsB
                )
            )
        )

        val vm = MainViewModel(app)
        var activeGallery by mutableStateOf(galleryA)
        var initialPage by mutableIntStateOf(19)
        var backCalled by mutableStateOf(false)

        composeTestRule.setContent {
            GVJVaultTheme {
                EKentaiReaderScreen(
                    viewModel = vm,
                    gallery = activeGallery,
                    initialPageIndex = initialPage,
                    initialDetails = null,
                    onBack = { backCalled = true }
                )
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("Page 20 / 40").assertExists()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("Page 20 / 40").assertIsDisplayed()

        // Cycle reading mode Vertical -> Paged LTR -> Paged RTL -> Vertical cleanly preserving page
        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ekentai_reader_pager").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Reader mode: Paged LTR").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("Reader mode: Paged RTL").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ekentai_reader_mode_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ekentai_reader_vertical_list").assertIsDisplayed()
        composeTestRule.onNodeWithText("Page 20 / 40").assertIsDisplayed()

        // Switch directly to Gallery B -> chrome & page index must cleanly reset to Page 1 / 10
        initialPage = 0
        activeGallery = galleryB
        composeTestRule.waitUntil(timeoutMillis = 5000L) {
            runCatching {
                composeTestRule.onNodeWithText("Page 1 / 10").assertExists()
                true
            }.getOrDefault(false)
        }
        composeTestRule.onNodeWithText("Page 1 / 10").assertIsDisplayed()

        // Exit reader
        composeTestRule.onNodeWithTag("ekentai_reader_back_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(backCalled)
        assertNotNull(vm.getEKentaiLastReadPage(galleryA.gid, galleryA.token))
        assertEquals(0, vm.getEKentaiLastReadPage(galleryB.gid, galleryB.token))
    }
}
