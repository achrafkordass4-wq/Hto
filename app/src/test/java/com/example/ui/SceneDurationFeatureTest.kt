package com.example.ui

import com.example.data.local.entity.StudioLogoConfig
import com.example.data.local.entity.StudioLogoCorner
import com.example.data.util.IntRectBounds
import com.example.data.util.SceneDurationOverlayPolicy
import com.example.data.util.SceneDurationSource
import com.example.network.StashDbApiService
import com.example.network.StashScene
import com.example.network.StashSceneLink
import com.example.network.XhamsterCatalogScraper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneDurationFeatureTest {

    @Test
    fun sourcePolicy_allowsOnlyStashDbJavStashPornhubXhamster_andExcludesSexMexAndManual() {
        val stashScene = StashScene(
            id = "b9e56a41-7f4d-4d68-a76f-112233445566",
            title = "StashDB Release",
            studioId = "studio_brazzers",
            studioName = "Brazzers",
            durationSeconds = 1820,
            isJavStash = false
        )
        val javScene = StashScene(
            id = "jav-uuid-001",
            title = "SSIS-900",
            studioId = "studio_s1",
            studioName = "S1",
            durationSeconds = 7200,
            isJavStash = true
        )
        val phScene = StashScene(
            id = "ph_65a1b2c3d4e5f",
            title = "PornHub Video",
            studioId = "pornhub",
            studioName = "PornHub",
            durationSeconds = 754
        )
        val xhScene = StashScene(
            id = "xh_99887766",
            title = "xHamster Video",
            studioId = "xhamster",
            studioName = "xHamster",
            durationSeconds = 605
        )
        val sexMexScene = StashScene(
            id = "sexmex_5544",
            title = "SexMex Scene",
            studioId = "sexmex",
            studioName = "SexMex",
            durationSeconds = 1500
        )
        val manualUnlinkedScene = StashScene(
            id = "local-manual-uuid-123",
            title = "My Manual Video",
            studioName = "Custom Studio",
            durationSeconds = 950
        )
        val manualPrefixScene = StashScene(
            id = "manual_987",
            title = "Manual Clip",
            durationSeconds = 420
        )
        val manualIds = setOf("local-manual-uuid-123")

        assertEquals(SceneDurationSource.STASHDB, SceneDurationOverlayPolicy.resolveEligibleSource(stashScene, manualIds))
        assertEquals(SceneDurationSource.JAVSTASH, SceneDurationOverlayPolicy.resolveEligibleSource(javScene, manualIds))
        assertEquals(SceneDurationSource.PORNHUB, SceneDurationOverlayPolicy.resolveEligibleSource(phScene, manualIds))
        assertEquals(SceneDurationSource.XHAMSTER, SceneDurationOverlayPolicy.resolveEligibleSource(xhScene, manualIds))
        assertEquals(SceneDurationSource.EXCLUDED, SceneDurationOverlayPolicy.resolveEligibleSource(sexMexScene, manualIds))
        assertEquals(SceneDurationSource.EXCLUDED, SceneDurationOverlayPolicy.resolveEligibleSource(manualUnlinkedScene, manualIds))
        assertEquals(SceneDurationSource.EXCLUDED, SceneDurationOverlayPolicy.resolveEligibleSource(manualPrefixScene, manualIds))

        assertEquals("30:20", SceneDurationOverlayPolicy.resolveBadgeText(stashScene, enabled = true, manualIds))
        assertEquals("2:00:00", SceneDurationOverlayPolicy.resolveBadgeText(javScene, enabled = true, manualIds))
        assertEquals("12:34", SceneDurationOverlayPolicy.resolveBadgeText(phScene, enabled = true, manualIds))
        assertEquals("10:05", SceneDurationOverlayPolicy.resolveBadgeText(xhScene, enabled = true, manualIds))
        assertNull(SceneDurationOverlayPolicy.resolveBadgeText(sexMexScene, enabled = true, manualIds))
        assertNull(SceneDurationOverlayPolicy.resolveBadgeText(manualUnlinkedScene, enabled = true, manualIds))
        assertNull(SceneDurationOverlayPolicy.resolveBadgeText(manualPrefixScene, enabled = true, manualIds))
    }

    @Test
    fun sourcePolicy_respectsSettingDisabledAndDateDurationFallbackForCataloguesOnly() {
        val phWithDurationInDate = StashScene(
            id = "ph_abc123",
            title = "Legacy PornHub Card",
            date = "8:45",
            studioId = "pornhub",
            studioName = "PornHub",
            durationSeconds = null
        )
        val xhByLink = StashScene(
            id = "custom_xh",
            title = "xHamster Via Url",
            date = "1:02:15",
            durationSeconds = null,
            sceneUrls = listOf(StashSceneLink(url = "https://xhamster.com/videos/demo-1234", type = "xHamster"))
        )
        val stashWithDate = StashScene(
            id = "stash-1",
            title = "Stash Scene",
            date = "2026-03-01",
            durationSeconds = 540
        )

        assertEquals("8:45", SceneDurationOverlayPolicy.resolveBadgeText(phWithDurationInDate, enabled = true))
        assertEquals("1:02:15", SceneDurationOverlayPolicy.resolveBadgeText(xhByLink, enabled = true))
        assertEquals("9:00", SceneDurationOverlayPolicy.resolveBadgeText(stashWithDate, enabled = true))

        assertNull(SceneDurationOverlayPolicy.resolveBadgeText(phWithDurationInDate, enabled = false))
        assertNull(SceneDurationOverlayPolicy.resolveBadgeText(xhByLink, enabled = false))
        assertNull(SceneDurationOverlayPolicy.resolveBadgeText(stashWithDate, enabled = false))

        assertTrue(SceneDurationOverlayPolicy.isPureDurationString("8:45"))
        assertTrue(SceneDurationOverlayPolicy.isPureDurationString("1:02:15"))
        assertFalse(SceneDurationOverlayPolicy.isPureDurationString("2026-03-01"))
        assertFalse(SceneDurationOverlayPolicy.isPureDurationString("Mar 01, 2026"))
    }

    @Test
    fun parseDurationToSeconds_handlesIntDoubleColonIsoAndTextFormats() {
        assertEquals(900, StashDbApiService.parseDurationToSeconds("900"))
        assertEquals(900, StashDbApiService.parseDurationToSeconds("900.0"))
        assertEquals(754, StashDbApiService.parseDurationToSeconds("12:34"))
        assertEquals(3909, StashDbApiService.parseDurationToSeconds("1:05:09"))
        assertEquals(920, StashDbApiService.parseDurationToSeconds("PT15M20S"))
        assertEquals(3725, StashDbApiService.parseDurationToSeconds("PT1H2M5S"))
        assertEquals(45, StashDbApiService.parseDurationToSeconds("PT45S"))
        assertEquals(750, StashDbApiService.parseDurationToSeconds("12m 30s"))
        assertEquals(3900, StashDbApiService.parseDurationToSeconds("1h 5m"))
        assertEquals(754, XhamsterCatalogScraper.parseDurationToSeconds("PT12M34S"))
        assertNull(StashDbApiService.parseDurationToSeconds("0"))
        assertNull(StashDbApiService.parseDurationToSeconds("invalid"))
        assertNull(StashDbApiService.parseDurationToSeconds(null))
    }

    @Test
    fun badgePlacement_anchorsBottomRightWhenClear_andDodgesStudioLogoWithoutOverlap() {
        val cardW = 540
        val cardH = 304
        val badgeW = 92
        val badgeH = 34
        val marginPx = 16
        val gapPx = 10

        val nominalX = cardW - marginPx - badgeW
        val nominalY = cardH - marginPx - badgeH

        // 1. No logo -> stays in nominal bottom-right
        val noLogoPos = SceneDurationOverlayPolicy.resolveDurationBadgePlacement(
            cardWidthPx = cardW,
            cardHeightPx = cardH,
            badgeWidthPx = badgeW,
            badgeHeightPx = badgeH,
            marginPx = marginPx,
            gapPx = gapPx,
            logoBounds = null
        )
        assertEquals(nominalX, noLogoPos.x)
        assertEquals(nominalY, noLogoPos.y)

        // 2. Top-Left / Bottom-Left logo -> zero collision -> stays in nominal bottom-right
        val topLeftLogo = SceneDurationOverlayPolicy.computeVisualLogoBounds(
            cardWidthPx = cardW,
            cardHeightPx = cardH,
            config = StudioLogoConfig(
                corner = StudioLogoCorner.TOP_LEFT,
                scale = 1f,
                xPos = StudioLogoCorner.TOP_LEFT.defaultX,
                yPos = StudioLogoCorner.TOP_LEFT.defaultY,
                enabled = true
            ),
            aspectRatio = 2.5f,
            isRtl = false,
            minInnerPx = 20f,
            minTargetPx = 4f,
            minFittedPx = 2f
        )
        val withTopLeftPos = SceneDurationOverlayPolicy.resolveDurationBadgePlacement(
            cardWidthPx = cardW,
            cardHeightPx = cardH,
            badgeWidthPx = badgeW,
            badgeHeightPx = badgeH,
            marginPx = marginPx,
            gapPx = gapPx,
            logoBounds = topLeftLogo
        )
        assertEquals(nominalX, withTopLeftPos.x)
        assertEquals(nominalY, withTopLeftPos.y)

        // 3. Bottom-Right logo -> badge stacks cleanly above logo along right edge with zero overlap
        val bottomRightLogo = SceneDurationOverlayPolicy.computeVisualLogoBounds(
            cardWidthPx = cardW,
            cardHeightPx = cardH,
            config = StudioLogoConfig(
                corner = StudioLogoCorner.BOTTOM_RIGHT,
                scale = 1.0f,
                xPos = StudioLogoCorner.BOTTOM_RIGHT.defaultX,
                yPos = StudioLogoCorner.BOTTOM_RIGHT.defaultY,
                enabled = true
            ),
            aspectRatio = 2.5f,
            isRtl = false,
            minInnerPx = 20f,
            minTargetPx = 4f,
            minFittedPx = 2f
        )
        val dodgedAbovePos = SceneDurationOverlayPolicy.resolveDurationBadgePlacement(
            cardWidthPx = cardW,
            cardHeightPx = cardH,
            badgeWidthPx = badgeW,
            badgeHeightPx = badgeH,
            marginPx = marginPx,
            gapPx = gapPx,
            logoBounds = bottomRightLogo
        )
        val dodgedAboveRect = IntRectBounds(dodgedAbovePos.x, dodgedAbovePos.y, badgeW, badgeH)
        assertEquals(nominalX, dodgedAbovePos.x)
        assertTrue(dodgedAbovePos.y < bottomRightLogo.top)
        assertFalse(dodgedAboveRect.intersects(bottomRightLogo, padding = gapPx - 1))

        // 4. Tall logo reaching close to top-right -> badge slides left along bottom edge with zero overlap
        val tallRightLogo = IntRectBounds(
            left = cardW - marginPx - 160,
            top = 8,
            width = 160,
            height = cardH - 20
        )
        val dodgedLeftPos = SceneDurationOverlayPolicy.resolveDurationBadgePlacement(
            cardWidthPx = cardW,
            cardHeightPx = cardH,
            badgeWidthPx = badgeW,
            badgeHeightPx = badgeH,
            marginPx = marginPx,
            gapPx = gapPx,
            logoBounds = tallRightLogo
        )
        val dodgedLeftRect = IntRectBounds(dodgedLeftPos.x, dodgedLeftPos.y, badgeW, badgeH)
        assertTrue(dodgedLeftRect.right <= tallRightLogo.left - gapPx)
        assertEquals(nominalY, dodgedLeftPos.y)
        assertFalse(dodgedLeftRect.intersects(tallRightLogo))

        // 5. RTL mode with logical Bottom-Left logo (mirrors physically to Bottom-Right)
        val rtlBottomLeftConfig = StudioLogoConfig(
            corner = StudioLogoCorner.BOTTOM_LEFT,
            scale = 1.0f,
            xPos = StudioLogoCorner.BOTTOM_LEFT.defaultX,
            yPos = StudioLogoCorner.BOTTOM_LEFT.defaultY,
            enabled = true
        )
        val rtlPhysicalRightLogo = SceneDurationOverlayPolicy.computeVisualLogoBounds(
            cardWidthPx = cardW,
            cardHeightPx = cardH,
            config = rtlBottomLeftConfig,
            aspectRatio = 2.5f,
            isRtl = true,
            minInnerPx = 20f,
            minTargetPx = 4f,
            minFittedPx = 2f
        )
        val rtlDodgedPos = SceneDurationOverlayPolicy.resolveDurationBadgePlacement(
            cardWidthPx = cardW,
            cardHeightPx = cardH,
            badgeWidthPx = badgeW,
            badgeHeightPx = badgeH,
            marginPx = marginPx,
            gapPx = gapPx,
            logoBounds = rtlPhysicalRightLogo
        )
        val rtlDodgedRect = IntRectBounds(rtlDodgedPos.x, rtlDodgedPos.y, badgeW, badgeH)
        assertFalse(rtlDodgedRect.intersects(rtlPhysicalRightLogo))
    }
}
