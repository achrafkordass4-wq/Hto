package com.example.network

import android.util.Base64
import com.example.ui.components.decodeSiteIconDataUri
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PerformerLinksTest {

    @Test
    fun parsePerformerLinksJson_ordersFlagshipSocialsFirstPreservesAllAndDeduplicatesMirrors() {
        val json = JSONObject(
            """
            {
              "id": "perf-1",
              "name": "Example Performer",
              "urls": [
                {
                  "url": "https://www.iafd.com/person.rme/perfid=example",
                  "type": "IAFD",
                  "site": {
                    "id": "site-iafd",
                    "name": "IAFD",
                    "url": "https://www.iafd.com",
                    "icon": "https://stashdb.org/images/site/iafd-icon?v=1"
                  }
                },
                {
                  "url": "https://onlyfans.com/example",
                  "type": "OnlyFans",
                  "site": {
                    "id": "site-of",
                    "name": "OnlyFans",
                    "icon": ""
                  }
                },
                {
                  "url": "https://twitter.com/example_handle/",
                  "type": "Twitter",
                  "site": {
                    "id": "site-x",
                    "name": "Twitter",
                    "icon": null
                  }
                },
                {
                  "url": "https://x.com/example_handle?s=20&t=abc",
                  "type": "X",
                  "site": {
                    "id": "site-x",
                    "name": "X",
                    "icon": "https://stashdb.org/images/site/cabc08d1-077d-48e2-a0e5-8a5fb4987dfd?v=999999"
                  }
                },
                {
                  "url": "https://www.instagram.com/example_ig/?igshid=xyz",
                  "type": "Instagram",
                  "site": {
                    "id": "site-ig",
                    "name": "Instagram",
                    "icon": "/images/site/81521bc1-4f71-436b-9e8a-064d3a7171b4?v=1785340164"
                  }
                },
                {
                  "url": "https://www.instagram.com/example_ig_backup/",
                  "type": "Instagram",
                  "site": {
                    "id": "site-ig",
                    "name": "Instagram",
                    "icon": "/images/site/81521bc1-4f71-436b-9e8a-064d3a7171b4?v=1785340164"
                  }
                },
                {
                  "url": "https://fansly.com/example",
                  "type": "Fansly",
                  "site": {
                    "id": "site-fansly",
                    "name": "Fansly",
                    "icon": null
                  }
                },
                {
                  "url": "javascript:alert(1)",
                  "type": "Bad",
                  "site": {
                    "id": "site-bad",
                    "name": "Bad",
                    "icon": "https://evil.example/icon.png"
                  }
                }
              ]
            }
            """.trimIndent()
        )

        val links = StashDbApiService.parsePerformerLinksJson(json, isJavStash = false)
        assertEquals(6, links.size)
        assertEquals(
            listOf("Instagram", "Instagram", "X", "OnlyFans", "IAFD", "Fansly"),
            links.map { it.siteName }
        )

        // Relative StashDB site icon resolved to absolute origin and deduplicated with curated URL
        assertEquals(
            StashDbApiService.INSTAGRAM_SITE_LOGO_URL,
            links[0].primaryIconUrl
        )
        assertEquals(1, links[0].iconCandidates.count { it == StashDbApiService.INSTAGRAM_SITE_LOGO_URL })

        // Distinct second Instagram account preserved
        assertEquals("https://www.instagram.com/example_ig_backup/", links[1].url)

        // twitter.com + x.com duplicate merged, preserving X curated logo & merged API icon candidate
        assertEquals(StashDbApiService.X_SITE_LOGO_URL, links[2].primaryIconUrl)
        assertTrue(
            links[2].iconCandidates.contains("https://stashdb.org/images/site/cabc08d1-077d-48e2-a0e5-8a5fb4987dfd?v=999999")
        )

        // OnlyFans with blank icon falls back to curated StashDB logo
        assertEquals(StashDbApiService.ONLYFANS_SITE_LOGO_URL, links[3].primaryIconUrl)

        // Non-flagship site keeps official icon first and favicon second
        assertEquals(
            listOf(
                "https://stashdb.org/images/site/iafd-icon?v=1",
                "https://www.google.com/s2/favicons?domain=iafd.com&sz=128"
            ),
            links[4].iconCandidates
        )

        // Non-flagship site with JSON null icon falls back to Google S2 favicon (no literal "null")
        assertEquals(
            listOf("https://www.google.com/s2/favicons?domain=fansly.com&sz=128"),
            links[5].iconCandidates
        )
    }

    @Test
    fun parsePerformerLinksJson_javStashPrefersCuratedFlagshipLogosAndResolvesRelativeJavIcons() {
        val json = JSONObject(
            """
            {
              "id": "jav-perf-1",
              "name": "Example JAV",
              "urls": [
                {
                  "url": "https://x.com/jav_star",
                  "type": "Twitter",
                  "site": {
                    "id": "jav-tw",
                    "name": "Twitter",
                    "icon": "/images/site/jav-old-bird?v=1"
                  }
                },
                {
                  "url": "https://fantia.jp/fanclubs/123",
                  "type": "Fantia",
                  "site": {
                    "id": "jav-fantia",
                    "name": "Fantia",
                    "icon": "/images/site/fantia-id?v=7"
                  }
                },
                {
                  "url": "https://ameblo.jp/jav-star",
                  "type": "Ameblo"
                }
              ]
            }
            """.trimIndent()
        )

        val links = StashDbApiService.parsePerformerLinksJson(json, isJavStash = true)
        assertEquals(3, links.size)
        assertEquals(StashDbApiService.X_SITE_LOGO_URL, links[0].iconCandidates[0])
        assertEquals("https://javstash.org/images/site/jav-old-bird?v=1", links[0].iconCandidates[1])
        assertEquals("https://javstash.org/images/site/fantia-id?v=7", links[1].iconCandidates[0])
        assertEquals("https://www.google.com/s2/favicons?domain=ameblo.jp&sz=128", links[2].primaryIconUrl)
    }

    @Test
    fun schemaErrorDetectionAndDataUriDecoding_workSafely() {
        assertTrue(StashDbApiService.isGraphQlFieldSchemaError("Cannot query field \"icon\" on type \"Site\"."))
        assertTrue(StashDbApiService.isGraphQlFieldSchemaError("Unknown field 'site' on type 'URL'"))
        assertFalse(StashDbApiService.isGraphQlFieldSchemaError("HTTP 503 Service Unavailable"))
        assertFalse(StashDbApiService.isGraphQlFieldSchemaError(null))

        val sample = byteArrayOf(1, 2, 3, 4)
        val b64 = Base64.encodeToString(sample, Base64.NO_WRAP)
        val decoded = decodeSiteIconDataUri("data:image/png;base64,$b64")
        assertNotNull(decoded)
        assertArrayEquals(sample, decoded)

        val svgDecoded = decodeSiteIconDataUri("data:image/svg+xml;utf8,%3Csvg%3E%3C%2Fsvg%3E")
        assertEquals("<svg></svg>", svgDecoded?.toString(Charsets.UTF_8))

        assertNull(decodeSiteIconDataUri("https://example.com/icon.png"))
        assertNull(decodeSiteIconDataUri("data:image/png;base64,"))
    }
}
