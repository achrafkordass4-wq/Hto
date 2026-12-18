package com.example.network

import com.example.downloads.ManhwaChapterDownload
import com.example.downloads.ManhwaChapterDownloadStatus
import com.example.downloads.ManhwaDownloadManager
import com.example.ui.components.ReaderPrefetchHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Pure-JVM regression suite covering the Manhwa audit fixes without requiring
 * Robolectric SDK downloads.
 */
class ManhwaAuditRegressionTest {

    @Test
    fun clampVisionRegion_handlesBottomAndRightEdgeBoxesWithoutCoerceException() {
        val edgeBottom = ManhwaGeminiTranslator.clampVisionRegion(
            normYmin = 998.0,
            normXmin = 997.0,
            normYmax = 1000.0,
            normXmax = 1000.0,
            offsetY = 1420,
            tileWidth = 800,
            tileHeight = 1600,
            fullWidth = 800,
            fullHeight = 3020,
            translation = "Edge!"
        )
        assertNotNull(edgeBottom)
        assertTrue(edgeBottom!!.bottom <= 3020)
        assertTrue(edgeBottom.right <= 800)
        assertTrue(edgeBottom.bottom > edgeBottom.top)
        assertTrue(edgeBottom.right > edgeBottom.left)

        // Small single-tile image where norm coordinates are near 1000
        val nearEdgeSmall = ManhwaGeminiTranslator.clampVisionRegion(
            normYmin = 999.0,
            normXmin = 999.0,
            normYmax = 1050.0,
            normXmax = 1050.0,
            offsetY = 0,
            tileWidth = 400,
            tileHeight = 600,
            fullWidth = 400,
            fullHeight = 600,
            translation = "Corner"
        )
        assertNotNull(nearEdgeSmall)
        assertTrue(nearEdgeSmall!!.bottom <= 600)
        assertTrue(nearEdgeSmall.right <= 400)
        assertTrue(nearEdgeSmall.top < nearEdgeSmall.bottom)
        assertTrue(nearEdgeSmall.left < nearEdgeSmall.right)

        // Invalid dimensions return null gracefully
        assertNull(
            ManhwaGeminiTranslator.clampVisionRegion(
                normYmin = 0.0,
                normXmin = 0.0,
                normYmax = 100.0,
                normXmax = 100.0,
                offsetY = 0,
                tileWidth = 0,
                tileHeight = 100,
                fullWidth = 0,
                fullHeight = 100,
                translation = "Invalid"
            )
        )
    }

    @Test
    fun geminiModels_excludesRetiredModelsAndIncludesActiveFlashModels() {
        assertFalse(ManhwaGeminiTranslator.GEMINI_MODELS.contains("gemini-1.5-flash"))
        assertTrue(ManhwaGeminiTranslator.GEMINI_MODELS.contains("gemini-2.5-flash"))
        assertTrue(ManhwaGeminiTranslator.GEMINI_MODELS.isNotEmpty())
    }

    @Test
    fun bubbleRenderer_normalizesMergesAndDeduplicatesWithoutBitmap() {
        assertEquals(
            "Unbelievable power!",
            ManhwaBubbleRenderer.normalizeOcrTextForTranslation("UNBELIEV-\nABLE POWER!")
        )
        assertEquals(
            "مرحباً بك",
            ManhwaBubbleRenderer.prepareDisplayText("مرحباً\n  بك", "ar")
        )
        assertTrue(ManhwaBubbleRenderer.isRtlLanguage("ar"))
        assertFalse(ManhwaBubbleRenderer.isRtlLanguage("en"))

        val merged = ManhwaBubbleRenderer.mergeAdjacentTextBlocks(
            listOf(
                ManhwaBubbleRenderer.RawTextBlock(100, 80, 240, 110, "What are you", 24f),
                ManhwaBubbleRenderer.RawTextBlock(110, 118, 230, 148, "doing here?!", 24f),
                ManhwaBubbleRenderer.RawTextBlock(20, 500, 220, 525, "Read at manhwaread.com", 18f)
            ),
            bitmap = null
        )
        assertEquals(1, merged.size)
        assertEquals("What are you doing here?!", merged[0].text)

        val deduped = ManhwaBubbleRenderer.deduplicateTileBlocks(
            listOf(
                ManhwaBubbleRenderer.RawTextBlock(100, 1600, 240, 1640, "Wait a", 22f),
                ManhwaBubbleRenderer.RawTextBlock(98, 1598, 260, 1644, "Wait a second!", 22f),
                ManhwaBubbleRenderer.RawTextBlock(100, 1850, 220, 1890, "Run!", 22f)
            )
        )
        assertEquals(2, deduped.size)
        assertTrue(deduped.any { it.text == "Wait a second!" })
    }

    @Test
    fun pageTranslator_priorityOrderingAndIndexedParsingWorkCleanly() {
        assertEquals(listOf(2, 3, 1, 4, 0), ManhwaPageTranslator.buildPriorityPageOrder(5, 2))
        assertEquals(1, ManhwaPageTranslator.computeWebtoonInSampleSize(800, 9000))
        assertEquals(2, ManhwaPageTranslator.computeWebtoonInSampleSize(3200, 2400))

        val parsed = ManhwaPageTranslator.parseIndexedLines(
            "[٠] مرحباً! [١] انتظر لحظة.\n2) حسناً.",
            setOf(0, 1, 2)
        )
        assertEquals(mapOf(0 to "مرحباً!", 1 to "انتظر لحظة.", 2 to "حسناً."), parsed)
    }

    @Test
    fun downloadModel_toSeriesItemUsesLocalOrRemotePosterWithoutBlockingIo() {
        val withLocal = ManhwaChapterDownload(
            id = "s1__c1",
            seriesId = "s1",
            seriesTitle = "Series One",
            seriesUrl = "https://manhwaread.com/manhwa/series-one/",
            coverUrl = "https://cdn.manhwaread.com/cover.jpg",
            localCoverPath = "/nonexistent/offline/cover.jpg",
            chapterTitle = "Chapter 1",
            chapterUrl = "https://manhwaread.com/manhwa/series-one/chapter-1/",
            status = ManhwaChapterDownloadStatus.COMPLETED
        )
        assertEquals("/nonexistent/offline/cover.jpg", withLocal.toSeriesItem().posterUrl)

        val remoteOnly = withLocal.copy(localCoverPath = "")
        assertEquals("https://cdn.manhwaread.com/cover.jpg", remoteOnly.toSeriesItem().posterUrl)

        assertEquals(
            ManhwaDownloadManager.buildDownloadId("s1", "https://manhwaread.com/manhwa/s1/chapter-1/"),
            ManhwaDownloadManager.buildDownloadId("s1", "https://manhwaread.com/manhwa/s1/chapter-1")
        )
        assertEquals("webp", ManhwaDownloadManager.detectImageExtension("https://cdn.site/p.webp?v=1", null))
        assertEquals("png", ManhwaDownloadManager.detectImageExtension("https://cdn.site/p", "image/png"))
    }

    @Test
    fun scraper_parsesCatalogAndChallengeHtmlAndNormalizesSeriesKeys() {
        val challengeHtml = "<html><head><title>Just a moment...</title></head><body>__cf_chl_opt</body></html>"
        assertTrue(ManhwaReadScraper.isCloudflareChallengeHtml(challengeHtml))
        assertTrue(ManhwaReadScraper.parseCatalogHtml(challengeHtml).isEmpty())

        val catalogHtml = """
            <html><body>
              <div class="main-container">
                <div class="manga-item">
                  <div class="manga-item__img">
                    <img data-src="https://cdn.manhwaread.com/covers/hero.webp" alt="Hero" />
                  </div>
                  <a class="manga-item__link" href="https://manhwaread.com/manhwa/hero-return/">Hero Return</a>
                  <div class="manga-item__chapters"><a href="/manhwa/hero-return/chapter-12/">Chapter 12</a></div>
                </div>
              </div>
              <div class="wp-pagenavi">
                <a class="nextpostslink" href="https://manhwaread.com/page/2/">Next</a>
              </div>
            </body></html>
        """.trimIndent()
        val page = ManhwaReadScraper.parseCatalogPageHtml(catalogHtml)
        assertTrue(page.hasNextPage)
        assertEquals(1, page.items.size)
        assertEquals("Hero Return", page.items[0].title)
        assertEquals(
            ManhwaReadScraper.normalizeSeriesKey(page.items[0]),
            ManhwaReadScraper.normalizeSeriesKey(
                page.items[0].copy(seriesUrl = "https://manhwaread.com/manhwa/hero-return")
            )
        )
    }

    @Test
    fun readerPrefetchHelper_alignsDiskCacheKeyWithUrlAndFileFallback() {
        assertEquals(
            "https://cdn.manhwaread.com/page_01.webp",
            ReaderPrefetchHelper.resolveDiskCacheKey(
                data = "https://cdn.manhwaread.com/page_01.webp",
                cacheKey = "manhwa_remote_https://cdn.manhwaread.com/page_01.webp",
                diskCacheKey = null
            )
        )
        assertEquals(
            "manhwa_local_/data/p1.jpg",
            ReaderPrefetchHelper.resolveDiskCacheKey(
                data = File("/data/p1.jpg"),
                cacheKey = "manhwa_local_/data/p1.jpg",
                diskCacheKey = null
            )
        )
        assertEquals(
            "custom_disk_key",
            ReaderPrefetchHelper.resolveDiskCacheKey(
                data = "https://cdn.example/img.jpg",
                cacheKey = "mem_key",
                diskCacheKey = "custom_disk_key"
            )
        )
    }

    @Test
    fun scraper_coalesceInFlightCancelsOrphanWorkOnlyWhenLastWaiterCancels() = runBlocking {
        val map = ConcurrentHashMap<String, ManhwaReadScraper.InFlightEntry<String>>()

        // Case 1: Two waiters -> cancelling first waiter keeps shared fetch alive for second
        val started1 = CompletableDeferred<Unit>()
        val release1 = CompletableDeferred<Unit>()
        val execCount = AtomicInteger(0)
        val w1 = async(Dispatchers.IO) {
            ManhwaReadScraper.coalesceInFlight(map, "shared_key") {
                execCount.incrementAndGet()
                started1.complete(Unit)
                release1.await()
                "shared_ok"
            }
        }
        started1.await()
        val w2 = async(Dispatchers.IO) {
            ManhwaReadScraper.coalesceInFlight(map, "shared_key") {
                execCount.incrementAndGet()
                "duplicate_run"
            }
        }
        delay(35L)
        w1.cancel(CancellationException("Leave screen"))
        runCatching { w1.await() }
        release1.complete(Unit)
        assertEquals("shared_ok", w2.await())
        assertEquals(1, execCount.get())

        // Case 2: Single waiter -> cancelling sole waiter cancels orphaned work and cleans map
        val started2 = CompletableDeferred<Unit>()
        val wasCancelled = AtomicBoolean(false)
        val sole = async(Dispatchers.IO) {
            ManhwaReadScraper.coalesceInFlight(map, "orphan_key") {
                started2.complete(Unit)
                try {
                    delay(10_000L)
                    "never"
                } catch (e: CancellationException) {
                    wasCancelled.set(true)
                    throw e
                }
            }
        }
        started2.await()
        sole.cancel(CancellationException("Aborted"))
        runCatching { sole.await() }
        delay(50L)
        assertTrue(wasCancelled.get())
        assertTrue(map.isEmpty())
    }

    @Test
    fun downloadManager_hasValidImageMagicBytesAcceptsImagesAndRejectsHtml() {
        val tmpDir = kotlin.io.path.createTempDirectory("manhwa_magic_test").toFile()
        try {
            val jpeg = File(tmpDir, "valid.jpg").apply {
                writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 16, 0x4A, 0x46, 0x49, 0x46, 0, 1))
            }
            val png = File(tmpDir, "valid.png").apply {
                writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13))
            }
            val webp = File(tmpDir, "valid.webp").apply {
                writeBytes("RIFF1234WEBP".toByteArray(Charsets.US_ASCII) + byteArrayOf(0, 0, 0, 0))
            }
            val html = File(tmpDir, "cloudflare.jpg").apply {
                writeText("<!DOCTYPE html><html><title>Just a moment...</title></html>")
            }
            assertTrue(ManhwaDownloadManager.hasValidImageMagicBytes(jpeg))
            assertTrue(ManhwaDownloadManager.hasValidImageMagicBytes(png))
            assertTrue(ManhwaDownloadManager.hasValidImageMagicBytes(webp))
            assertFalse(ManhwaDownloadManager.hasValidImageMagicBytes(html))
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
