package com.example.network

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.PlayerFactory
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(UnstableApi::class)
class KanimePlaybackAndEpisodesTest {

    @Test
    fun buildMediaSource_dashManifestUrl_buildsDashMediaSourceWithoutClassNotFoundException() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = PlayerFactory.buildMediaSource(
            context = context,
            rawUrl = "https://imoto-str.ane-h.xyz/2025/sample-anime/01/720/manifest.mpd",
            headers = mapOf(
                "Referer" to "https://hstream.moe/",
                "Origin" to "https://hstream.moe"
            ),
            formatHint = "DASH",
            subtitles = listOf(
                SubtitleTrack(
                    language = "en",
                    label = "English",
                    url = "https://imoto-str.ane-h.xyz/2025/sample-anime/01/eng.ass"
                )
            )
        )

        assertTrue(
            "Expected DashMediaSource (or MergingMediaSource wrapping DashMediaSource), got ${source::class.java.name}",
            source is DashMediaSource || source.mediaItem.localConfiguration?.uri?.toString()?.endsWith("manifest.mpd") == true
        )
    }

    @Test
    fun buildMediaSource_dashWithoutSubtitles_returnsDashMediaSourceInstance() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = PlayerFactory.buildMediaSource(
            context = context,
            rawUrl = "https://imoto-str.ane-h.xyz/2025/sample-anime/01/1080/manifest.mpd",
            headers = mapOf("Referer" to "https://hstream.moe/"),
            formatHint = "DASH"
        )

        assertTrue(
            "Expected DashMediaSource instance, got ${source::class.java.name}",
            source is DashMediaSource
        )
    }

    @Test
    fun buildMediaSource_hlsAndAzureIsmM3u8_buildsHlsMediaSourceWithoutSmoothStreamingCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ismHls = PlayerFactory.buildMediaSource(
            context = context,
            rawUrl = "https://stream.adultempire.com/1801088/preview.ism/manifest(format=m3u8-aapl)"
        )
        assertTrue("Expected HlsMediaSource, got ${ismHls::class.java.name}", ismHls is HlsMediaSource)

        val mp4Direct = PlayerFactory.buildMediaSource(
            context = context,
            rawUrl = "https://imoto-str.ane-h.xyz/2025/sample-anime/01/x264.720p.mp4",
            formatHint = "MP4"
        )
        assertTrue("Expected ProgressiveMediaSource, got ${mp4Direct::class.java.name}", mp4Direct is ProgressiveMediaSource)
    }

    @Test
    fun extractSeriesEpisodesFromDoc_capturesAllEpisodeVariants() {
        val html = """
            <html>
              <body>
                <a href="https://hstream.moe/hentai/sample-show-1">
                  <img src="/images/hentai/sample/cover-ep-1.webp" />
                </a>
                <a href="/hentai/sample-show-episode-2">
                  <img data-src="/images/hentai/sample/gallery-ep-2-1-thumbnail.webp" />
                </a>
                <a href="/hentai/sample-show-ep-3-uncensored">
                  <img src="/images/hentai/sample/cover-ep-3.webp" />
                </a>
                <a href="/hentai/unrelated-show-1">Unrelated</a>
              </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://hstream.moe/hentai/sample-show")
        val seen = mutableSetOf<String>()
        val episodes = mutableListOf<KanimeEpisodeItem>()

        kstreamScraper.extractSeriesEpisodesFromDoc(doc, "sample-show", seen, episodes)

        assertEquals(3, episodes.size)
        assertEquals(1, episodes[0].episodeNumber)
        assertEquals("https://hstream.moe/hentai/sample-show-1", episodes[0].episodeUrl)
        assertEquals(2, episodes[1].episodeNumber)
        assertEquals("https://hstream.moe/images/hentai/sample/cover-ep-2.webp", episodes[1].posterUrl)
        assertEquals(3, episodes[2].episodeNumber)
    }

    @Test
    fun extractEpNumber_handlesAllKanimeProviderUrlFormats() {
        assertEquals(4, kstreamScraper.extractEpNumber("https://hstream.moe/hentai/some-title-4-uncensored"))
        assertEquals(2, kstreamScraper.extractEpNumber("https://watchhentai.net/videos/some-title-episode-2-id-01/"))
        assertEquals(3, kstreamScraper.extractEpNumber("https://hentaimama.io/episodes/some-title-episode-3/"))
        assertEquals(1, kstreamScraper.extractEpNumber("https://watchhentai.net/series/bible-black-2-id-01/"))
    }

    @Test
    fun formatKanimeEpisodeDisplayTitle_handlesNumbersInSeriesTitleWithoutFalseSuppression() {
        assertEquals(
            "11eyes - 1",
            com.example.ui.screens.formatKanimeEpisodeDisplayTitle("11eyes", "Fallback", 1)
        )
        assertEquals(
            "Part 1 Special - 2",
            com.example.ui.screens.formatKanimeEpisodeDisplayTitle("Part 1 Special", "Fallback", 2)
        )
        assertEquals(
            "Love 100 - 1",
            com.example.ui.screens.formatKanimeEpisodeDisplayTitle("Love 100", "Fallback", 1)
        )
        assertEquals(
            "Sample Show - 2",
            com.example.ui.screens.formatKanimeEpisodeDisplayTitle("Sample Show - Episode 2", "Fallback", 2)
        )
        assertEquals(
            "Sample Show - 2",
            com.example.ui.screens.formatKanimeEpisodeDisplayTitle("Sample Show - 2", "Fallback", 2)
        )
        assertEquals(
            "Fallback Series - 3",
            com.example.ui.screens.formatKanimeEpisodeDisplayTitle("", "Fallback Series", 3)
        )
    }

    @Test
    fun kstreamAndSubtitleCatClearCaches_completeCleanly() {
        kstreamScraper.clearCaches()
        SubtitleCatScraper.clearCaches()
        assertTrue(true)
    }

    @Test
    fun applyPreferred1080pDefault_prefersStandard1080pOver720p4KAnd48fps() {
        val qualities = listOf(
            StreamQuality(quality = "2160p (4K DASH)", url = "https://cdn.example/2160/manifest.mpd", format = "DASH", isDefault = false),
            StreamQuality(quality = "1080p 48fps (DASH)", url = "https://cdn.example/1080i/manifest.mpd", format = "DASH", isDefault = false),
            StreamQuality(quality = "1080p (DASH)", url = "https://cdn.example/1080/manifest.mpd", format = "DASH", isDefault = false),
            StreamQuality(quality = "720p (DASH)", url = "https://cdn.example/720/manifest.mpd", format = "DASH", isDefault = true)
        )

        val result = kstreamScraper.applyPreferred1080pDefault(qualities)

        assertEquals(1, result.count { it.isDefault })
        assertEquals("1080p (DASH)", result.first { it.isDefault }.quality)
    }

    @Test
    fun applyPreferred1080pDefault_prefersExistingDefaultInside1080pTier() {
        val qualities = listOf(
            StreamQuality(quality = "1080p (DASH)", url = "https://mirror.example/1080/manifest.mpd", format = "DASH", isDefault = false),
            StreamQuality(quality = "1080p (DASH)", url = "https://primary.example/1080/manifest.mpd", format = "DASH", isDefault = true),
            StreamQuality(quality = "720p (DASH)", url = "https://primary.example/720/manifest.mpd", format = "DASH", isDefault = false)
        )

        val result = kstreamScraper.applyPreferred1080pDefault(qualities)

        assertEquals(1, result.count { it.isDefault })
        assertEquals("https://primary.example/1080/manifest.mpd", result.first { it.isDefault }.url)
    }

    @Test
    fun applyPreferred1080pDefault_handlesExternalProviderOrderWhere720pIsFirst() {
        val qualities = listOf(
            StreamQuality(quality = "720p", url = "https://watchhentai.net/stream/720.m3u8", format = "HLS", isDefault = true),
            StreamQuality(quality = "2160p", url = "https://watchhentai.net/stream/2160.m3u8", format = "HLS", isDefault = false),
            StreamQuality(quality = "1080p", url = "https://watchhentai.net/stream/1080.m3u8", format = "HLS", isDefault = false)
        )

        val result = kstreamScraper.applyPreferred1080pDefault(qualities)

        assertEquals(1, result.count { it.isDefault })
        assertEquals("1080p", result.first { it.isDefault }.quality)
    }

    @Test
    fun applyPreferred1080pDefault_fallsBackInExpectedTierOrderWhen1080pAbsent() {
        val with48fps = kstreamScraper.applyPreferred1080pDefault(
            listOf(
                StreamQuality(quality = "720p (DASH)", url = "https://cdn.example/720/manifest.mpd", isDefault = true),
                StreamQuality(quality = "1080p 48fps (DASH)", url = "https://cdn.example/1080i/manifest.mpd", isDefault = false),
                StreamQuality(quality = "2160p (4K DASH)", url = "https://cdn.example/2160/manifest.mpd", isDefault = false)
            )
        )
        assertEquals("1080p 48fps (DASH)", with48fps.first { it.isDefault }.quality)

        val with720pAnd4k = kstreamScraper.applyPreferred1080pDefault(
            listOf(
                StreamQuality(quality = "2160p", url = "https://cdn.example/2160.mp4", isDefault = true),
                StreamQuality(quality = "720p", url = "https://cdn.example/720.mp4", isDefault = false)
            )
        )
        assertEquals("720p", with720pAnd4k.first { it.isDefault }.quality)

        val with1440pAnd4k = kstreamScraper.applyPreferred1080pDefault(
            listOf(
                StreamQuality(quality = "2160p", url = "https://cdn.example/2160.mp4", isDefault = true),
                StreamQuality(quality = "1440p", url = "https://cdn.example/1440.mp4", isDefault = false)
            )
        )
        assertEquals("1440p", with1440pAnd4k.first { it.isDefault }.quality)

        val only4k = kstreamScraper.applyPreferred1080pDefault(
            listOf(StreamQuality(quality = "2160p", url = "https://cdn.example/2160.mp4", isDefault = false))
        )
        assertEquals("2160p", only4k.first { it.isDefault }.quality)

        assertTrue(kstreamScraper.applyPreferred1080pDefault(emptyList()).isEmpty())
    }

    @Test
    fun parseHstreamCatalogPage_extractsItemsBadgesPaginationAndTags() {
        val html = """
            <html>
              <body>
                <form>
                  <label><input type="checkbox" name="tags[]" value="fantasy" /> Fantasy</label>
                  <label><input type="checkbox" name="tags[]" value="slice-of-life" /> Slice of Life</label>
                  <label><input type="checkbox" name="tags[]" value="uncensored" /> Uncensored</label>
                </form>
                <div class="grid">
                  <a href="/hentai/otonari-no-nie-1">
                    <img src="/images/hentai/otonari/cover-ep-1.webp" alt="Otonari no Nie - 1" />
                    <span class="rounded">EP 1</span>
                    <span class="rounded">4K</span>
                    <span class="rounded">Uncensored</span>
                    <h3>Otonari no Nie</h3>
                  </a>
                  <a href="/hentai/another-show-2">
                    <img data-src="/images/hentai/another/cover-ep-2.webp" />
                    <span class="rounded">1080p</span>
                    <h3>Another Show</h3>
                  </a>
                  <a href="/hentai/list">All List</a>
                </div>
                <nav>
                  <a href="/search?order=recently-uploaded&page=1">1</a>
                  <a href="/search?order=recently-uploaded&page=2" rel="next">2</a>
                  <a href="/search?order=recently-uploaded&page=9">9</a>
                </nav>
              </body>
            </html>
        """.trimIndent()

        val page = kstreamScraper.parseHstreamCatalogPage(html, page = 1)

        assertEquals(2, page.items.size)
        assertEquals("Otonari no Nie", page.items[0].title)
        assertEquals("EP 1", page.items[0].episodeLabel)
        assertEquals("4K", page.items[0].qualityBadge)
        assertTrue(page.items[0].isUncensored)
        assertEquals("1080p", page.items[1].qualityBadge)
        assertEquals(1, page.page)
        assertEquals(9, page.totalPages)
        assertTrue(page.hasNextPage)
        assertTrue(page.discoveredTags.any { it.slug == "fantasy" && it.name == "Fantasy" })
        assertTrue(page.discoveredTags.any { it.slug == "slice-of-life" })
        assertTrue(page.discoveredTags.none { it.slug == "uncensored" })
    }

    @Test
    fun parseHstreamEpisodeMetadata_extractsStudioDatesViewsTagsAndQualities() {
        val html = """
            <html>
              <body>
                <h1>Otonari no Nie - 1</h1>
                <p class="alt-title">おとなりの贄</p>
                <div class="meta">
                  <p>Studio: <a href="/search?studios%5B0%5D=pink-pineapple">Pink Pineapple</a></p>
                  <span><i class="fa-upload"></i> 2026-01-15</span>
                  <span><i class="fa-eye"></i> 142.5K</span>
                  <span class="badge">4K</span>
                  <span class="badge">1080p</span>
                  <span class="badge">48fps</span>
                </div>
                <div class="tags">
                  <a href="/search?tags%5B0%5D=romance">Romance</a>
                  <a href="/search?tags%5B0%5D=supernatural">Supernatural</a>
                </div>
              </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://hstream.moe/hentai/otonari-no-nie-1")

        val meta = kstreamScraper.parseHstreamEpisodeMetadata(doc, html, "Otonari no Nie - 1")

        assertEquals("Pink Pineapple", meta.studio)
        assertEquals("2026-01-15", meta.uploadDate)
        assertEquals("142.5K", meta.views)
        assertEquals("おとなりの贄", meta.alternativeTitle)
        assertEquals(listOf("4K", "1080p", "48fps"), meta.qualities)
        assertEquals(listOf("romance", "supernatural"), meta.tags.map { it.slug })
    }

    @Test
    fun parseHstreamRelatedFromDoc_excludesSiblingEpisodesAndKeepsDistinctShows() {
        val html = """
            <html>
              <body>
                <a href="/hentai/otonari-no-nie"><img src="/images/hentai/o/cover.webp" alt="Series" /></a>
                <a href="/hentai/otonari-no-nie-1"><img src="/images/hentai/o/cover-ep-1.webp" alt="Ep 1" /></a>
                <a href="/hentai/otonari-no-nie-2-uncensored"><img src="/images/hentai/o/cover-ep-2.webp" alt="Ep 2" /></a>
                <a href="/hentai/distinct-show-1"><img src="/images/hentai/d/cover-ep-1.webp" alt="Distinct Show" /></a>
                <a href="/hentai/second-show-1"><img data-src="/images/hentai/s/cover-ep-1.webp" alt="Second Show" /></a>
                <a href="/hentai/no-image-show">No Image</a>
              </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://hstream.moe/hentai/otonari-no-nie-1")

        val related = kstreamScraper.parseHstreamRelatedFromDoc(doc, "otonari-no-nie")

        assertEquals(2, related.size)
        assertEquals(listOf("distinct-show-1", "second-show-1"), related.map { it.id })
        assertEquals("Distinct Show", related[0].title)
    }

    @Test
    fun extractEpisodeGalleryFromDoc_filtersWrongEpisodeWrongSlugPostersDuplicatesAndContainers() {
        val html = """
            <html>
              <body>
                <div class="gallery">
                  <a data-gallery="episode-gallery" href="https://hstream.moe/images/hentai/target-show/gallery-ep-1-1.webp">
                    <img data-src="https://hstream.moe/images/hentai/target-show/gallery-ep-1-1-thumbnail.webp" />
                  </a>
                  <a data-gallery="episode-gallery" href="https://hstream.moe/images/hentai/target-show/gallery-ep-1-1-thumbnail.webp">
                    <img src="https://hstream.moe/images/hentai/target-show/gallery-ep-1-1-thumbnail.webp" />
                  </a>
                  <a data-gallery="episode-gallery" href="https://hstream.moe/images/hentai/target-show/gallery-ep-1-2.webp?v=123">
                    <img src="https://hstream.moe/images/hentai/target-show/gallery-ep-1-2-thumbnail.webp" />
                  </a>
                  <!-- Wrong episode -->
                  <a data-gallery="episode-gallery" href="https://hstream.moe/images/hentai/target-show/gallery-ep-2-1.webp">
                    <img src="https://hstream.moe/images/hentai/target-show/gallery-ep-2-1-thumbnail.webp" />
                  </a>
                  <!-- Wrong series slug -->
                  <a data-gallery="episode-gallery" href="https://hstream.moe/images/hentai/other-show/gallery-ep-1-1.webp">
                    <img src="https://hstream.moe/images/hentai/other-show/gallery-ep-1-1-thumbnail.webp" />
                  </a>
                  <!-- Cover / poster duplicate -->
                  <a data-gallery="episode-gallery" href="https://hstream.moe/images/hentai/target-show/cover-ep-1.webp">
                    <img src="https://hstream.moe/images/hentai/target-show/cover-ep-1.webp" />
                  </a>
                </div>
                <!-- Inside excluded related/sidebar container -->
                <div class="related-shows">
                  <a data-gallery="episode-gallery" href="https://hstream.moe/images/hentai/target-show/gallery-ep-1-9.webp">
                    <img src="https://hstream.moe/images/hentai/target-show/gallery-ep-1-9-thumbnail.webp" />
                  </a>
                </div>
                <!-- Stray img tag outside official anchors must NOT leak in -->
                <img src="https://hstream.moe/images/hentai/target-show/gallery-ep-1-99.webp" />
                <script>
                  var ad = "https://cdn.example/uploads/2026/01/999.webp";
                  var backdrop = "https://hstream.moe/images/hentai/target-show/gallery-ep-1-88.webp";
                </script>
              </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://hstream.moe/hentai/target-show-1")

        val (gallery, thumbs) = kstreamScraper.extractEpisodeGalleryFromDoc(
            doc = doc,
            html = html,
            baseHost = "https://hstream.moe",
            poster = "https://hstream.moe/images/hentai/target-show/cover-ep-1.webp",
            epNum = 1
        )

        assertEquals(
            listOf(
                "https://hstream.moe/images/hentai/target-show/gallery-ep-1-1.webp",
                "https://hstream.moe/images/hentai/target-show/gallery-ep-1-2.webp?v=123"
            ),
            gallery
        )
        assertEquals(
            listOf(
                "https://hstream.moe/images/hentai/target-show/gallery-ep-1-1-thumbnail.webp",
                "https://hstream.moe/images/hentai/target-show/gallery-ep-1-2-thumbnail.webp"
            ),
            thumbs
        )
    }

    @Test
    fun extractEpisodeGalleryFromDoc_htmlFallbackRequiresMatchingEpisodeAndSlugAndIgnoresUploadsNoise() {
        val html = """
            <html>
              <head>
                <meta property="og:image" content="https://hstream.moe/images/hentai/target-show/cover-ep-3.webp" />
              </head>
              <body>
                <script>
                  var shots = [
                    "https://hstream.moe/images/hentai/target-show/gallery-ep-3-1-thumbnail.webp",
                    "https://hstream.moe/images/hentai/target-show/gallery-ep-3-1.webp",
                    "https://hstream.moe/images/hentai/target-show/gallery-ep-2-1.webp",
                    "https://hstream.moe/images/hentai/other-show/gallery-ep-3-2.webp",
                    "https://example.com/uploads/2026/05/12345.webp"
                  ];
                </script>
              </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://hstream.moe/hentai/target-show-3")

        val (gallery, thumbs) = kstreamScraper.extractEpisodeGalleryFromDoc(
            doc = doc,
            html = html,
            baseHost = "https://hstream.moe",
            poster = "https://hstream.moe/images/hentai/target-show/cover-ep-3.webp",
            epNum = 3
        )

        assertEquals(
            listOf("https://hstream.moe/images/hentai/target-show/gallery-ep-3-1.webp"),
            gallery
        )
        assertEquals(
            listOf("https://hstream.moe/images/hentai/target-show/gallery-ep-3-1-thumbnail.webp"),
            thumbs
        )
    }

    @Test
    fun extractEpisodeGalleryFromDoc_galeriaFallbackSkipsSidebarAndLogoImages() {
        val html = """
            <html>
              <body>
                <div class="galeria">
                  <a href="https://example.org/img/ep1-shot1.jpg">
                    <img src="https://example.org/img/ep1-shot1-thumb.jpg" />
                  </a>
                  <a href="https://example.org/assets/site-logo.png">Logo</a>
                  <a href="https://example.org/img/poster.jpg">Poster</a>
                </div>
                <aside class="sidebar">
                  <div class="galeria">
                    <a href="https://example.org/img/sidebar-promo.jpg">Promo</a>
                  </div>
                </aside>
              </body>
            </html>
        """.trimIndent()
        val doc = Jsoup.parse(html, "https://example.org/episode-1")

        val (gallery, thumbs) = kstreamScraper.extractEpisodeGalleryFromDoc(
            doc = doc,
            html = html,
            baseHost = "https://example.org",
            poster = "https://example.org/img/poster.jpg",
            epNum = 1
        )

        assertEquals(listOf("https://example.org/img/ep1-shot1.jpg"), gallery)
        assertEquals(listOf("https://example.org/img/ep1-shot1-thumb.jpg"), thumbs)
    }
}

