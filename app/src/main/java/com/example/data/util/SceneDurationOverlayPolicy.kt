package com.example.data.util

import com.example.data.local.entity.StudioLogoConfig
import com.example.network.StashDbApiService
import com.example.network.StashScene
import com.example.util.PornhubCoverCache
import com.example.util.SexMexCoverCache
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class SceneDurationSource {
    STASHDB,
    JAVSTASH,
    PORNHUB,
    XHAMSTER,
    EXCLUDED
}

data class IntRectBounds(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
) {
    val right: Int get() = left + width
    val bottom: Int get() = top + height

    fun intersects(other: IntRectBounds, padding: Int = 0): Boolean {
        if (width <= 0 || height <= 0 || other.width <= 0 || other.height <= 0) return false
        return left < (other.right + padding) &&
            right > (other.left - padding) &&
            top < (other.bottom + padding) &&
            bottom > (other.top - padding)
    }

    fun overlapArea(other: IntRectBounds): Int {
        val xOverlap = max(0, min(right, other.right) - max(left, other.left))
        val yOverlap = max(0, min(bottom, other.bottom) - max(top, other.top))
        return xOverlap * yOverlap
    }
}

data class IntOffsetPx(
    val x: Int,
    val y: Int
)

/**
 * Policy & geometry resolver for scene duration capture/display:
 * - Strictly scoped to StashDB, JAVStash, PornHub, and xHamster only.
 * - Explicitly excludes SexMex, Sample scenes, and unlinked manual Add Scene items.
 * - Resolves bottom-right placement while avoiding collisions with Studio Logos positioned in or
 *   resized/dragged near the bottom-right region (in both LTR and RTL layouts).
 */
object SceneDurationOverlayPolicy {

    private val PURE_DURATION_STRING_REGEX = Regex("""^\d{1,2}:\d{2}(:\d{2})?$""")

    fun resolveEligibleSource(
        scene: StashScene,
        manualUnlinkedSceneIds: Set<String> = emptySet()
    ): SceneDurationSource {
        val cleanId = scene.id.trim()
        if (cleanId.isEmpty()) return SceneDurationSource.EXCLUDED

        if (isExcludedSexMexScene(scene, cleanId)) {
            return SceneDurationSource.EXCLUDED
        }

        val lowerId = cleanId.lowercase(Locale.US)
        if (lowerId in manualUnlinkedSceneIds ||
            lowerId.startsWith("manual_") ||
            cleanId in SampleTestDataset.sampleSceneIds
        ) {
            return SceneDurationSource.EXCLUDED
        }

        if (isPornhubScene(scene, lowerId)) {
            return SceneDurationSource.PORNHUB
        }
        if (isXhamsterScene(scene, lowerId)) {
            return SceneDurationSource.XHAMSTER
        }
        if (scene.isJavStash) {
            return SceneDurationSource.JAVSTASH
        }
        return SceneDurationSource.STASHDB
    }

    fun isEligibleForDurationOverlay(
        scene: StashScene,
        manualUnlinkedSceneIds: Set<String> = emptySet()
    ): Boolean = resolveEligibleSource(scene, manualUnlinkedSceneIds) != SceneDurationSource.EXCLUDED

    fun isPureDurationString(rawText: String?): Boolean {
        val trimmed = rawText?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        if (!PURE_DURATION_STRING_REGEX.matches(trimmed)) return false
        val parts = trimmed.split(":").mapNotNull { it.toIntOrNull() }
        if (parts.size == 2) {
            val (minutes, secs) = parts
            return secs in 0..59 && (minutes > 0 || secs > 0)
        }
        if (parts.size == 3) {
            val (hours, minutes, secs) = parts
            return minutes in 0..59 && secs in 0..59 && (hours > 0 || minutes > 0 || secs > 0)
        }
        return false
    }

    fun resolveDurationSeconds(
        scene: StashScene,
        enabled: Boolean,
        manualUnlinkedSceneIds: Set<String> = emptySet()
    ): Int? {
        if (!enabled) return null
        val source = resolveEligibleSource(scene, manualUnlinkedSceneIds)
        if (source == SceneDurationSource.EXCLUDED) return null

        scene.durationSeconds?.takeIf { it > 0 }?.let { return it }

        if ((source == SceneDurationSource.PORNHUB || source == SceneDurationSource.XHAMSTER) &&
            isPureDurationString(scene.date)
        ) {
            return StashDbApiService.parseDurationToSeconds(scene.date)
        }
        return null
    }

    fun formatBadgeDuration(seconds: Int?): String? {
        if (seconds == null || seconds <= 0) return null
        val hours = seconds / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, secs)
        }
    }

    fun resolveBadgeText(
        scene: StashScene,
        enabled: Boolean,
        manualUnlinkedSceneIds: Set<String> = emptySet()
    ): String? {
        val seconds = resolveDurationSeconds(
            scene = scene,
            enabled = enabled,
            manualUnlinkedSceneIds = manualUnlinkedSceneIds
        )
        return formatBadgeDuration(seconds)
    }

    /**
     * Computes the physical visual bounding rectangle (in pixels inside the cover box) of
     * `LandscapeCardStudioLogoBadge`, matching its layout formulas and accounting for RTL mirroring.
     */
    fun computeVisualLogoBounds(
        cardWidthPx: Int,
        cardHeightPx: Int,
        config: StudioLogoConfig,
        aspectRatio: Float,
        isRtl: Boolean,
        minInnerPx: Float,
        minTargetPx: Float,
        minFittedPx: Float
    ): IntRectBounds {
        if (cardWidthPx <= 0 || cardHeightPx <= 0 || !config.enabled) {
            return IntRectBounds(0, 0, 0, 0)
        }
        val safeRatio = aspectRatio.coerceIn(0.4f, 10.0f)
        val clampedX = config.xPos.coerceIn(0f, 1f)
        val clampedY = config.yPos.coerceIn(0f, 1f)
        val clampedScale = config.scale.coerceIn(0.01f, 1.6f)

        val cardW = cardWidthPx.toFloat()
        val cardH = cardHeightPx.toFloat()
        val padH = cardW * 0.032f
        val padV = cardH * 0.038f
        val innerW = (cardW - padH * 2f).coerceAtLeast(minInnerPx)
        val innerH = (cardH - padV * 2f).coerceAtLeast(minInnerPx)

        val maxAllowedW = innerW * 0.70f
        val maxAllowedH = innerH * 0.55f
        val targetMaxW = (innerW * 0.32f * clampedScale).coerceIn(minTargetPx, maxAllowedW)
        val targetMaxH = (innerH * 0.25f * clampedScale).coerceIn(minTargetPx, maxAllowedH)

        val fittedW: Float
        val fittedH: Float
        if (targetMaxW / safeRatio <= targetMaxH) {
            fittedW = targetMaxW
            fittedH = (targetMaxW / safeRatio).coerceAtLeast(minFittedPx)
        } else {
            fittedH = targetMaxH
            fittedW = (targetMaxH * safeRatio).coerceAtLeast(minFittedPx)
        }

        val wInt = fittedW.toInt().coerceAtLeast(1)
        val hInt = fittedH.toInt().coerceAtLeast(1)
        val logicalX = (padH + (innerW - wInt) * clampedX).roundToInt()
        val topY = (padV + (innerH - hInt) * clampedY).roundToInt()
        val physicalLeft = if (isRtl) (cardWidthPx - (logicalX + wInt)) else logicalX

        return IntRectBounds(
            left = physicalLeft,
            top = topY,
            width = wInt,
            height = hInt
        )
    }

    /**
     * Places the duration badge at the physical bottom-right of the cover by default.
     * Whenever a visible studio logo occupies or intrudes into the bottom-right region,
     * dodges cleanly without overlap:
     * 1. Right-aligned directly above the logo (`aboveY = logoBounds.top - gapPx - badgeH`).
     * 2. Bottom-aligned directly to the left of the logo (`leftX = logoBounds.left - gapPx - badgeW`).
     * 3. Clamped minimum-overlap fallback if an oversized logo spans both edges.
     */
    fun resolveDurationBadgePlacement(
        cardWidthPx: Int,
        cardHeightPx: Int,
        badgeWidthPx: Int,
        badgeHeightPx: Int,
        marginPx: Int,
        gapPx: Int,
        logoBounds: IntRectBounds?
    ): IntOffsetPx {
        val safeMargin = marginPx.coerceAtLeast(0)
        val safeGap = gapPx.coerceAtLeast(0)
        val maxX = (cardWidthPx - safeMargin - badgeWidthPx).coerceAtLeast(0)
        val maxY = (cardHeightPx - safeMargin - badgeHeightPx).coerceAtLeast(0)
        val nominalX = maxX
        val nominalY = maxY

        if (logoBounds == null || logoBounds.width <= 0 || logoBounds.height <= 0) {
            return IntOffsetPx(nominalX, nominalY)
        }

        val nominalRect = IntRectBounds(nominalX, nominalY, badgeWidthPx, badgeHeightPx)
        if (!nominalRect.intersects(logoBounds, padding = safeGap)) {
            return IntOffsetPx(nominalX, nominalY)
        }

        val aboveY = logoBounds.top - safeGap - badgeHeightPx
        if (aboveY >= safeMargin && aboveY <= maxY) {
            return IntOffsetPx(nominalX, aboveY)
        }

        val leftX = logoBounds.left - safeGap - badgeWidthPx
        if (leftX >= safeMargin && leftX <= maxX) {
            return IntOffsetPx(leftX, nominalY)
        }

        // Fallback if studio logo fills nearly the whole right and bottom border (e.g., max scale in bottom-right):
        // pick whichever edge dodge yields strictly minimal overlap while staying inside safe cover margins.
        val clampedLeftX = leftX.coerceIn(safeMargin.coerceAtMost(maxX), maxX)
        val clampedAboveY = aboveY.coerceIn(safeMargin.coerceAtMost(maxY), maxY)
        val candidates = listOf(
            IntRectBounds(nominalX, clampedAboveY, badgeWidthPx, badgeHeightPx),
            IntRectBounds(clampedLeftX, nominalY, badgeWidthPx, badgeHeightPx),
            IntRectBounds(safeMargin.coerceAtMost(maxX), nominalY, badgeWidthPx, badgeHeightPx),
            nominalRect
        )
        val best = candidates.minByOrNull { it.overlapArea(logoBounds) } ?: nominalRect
        return IntOffsetPx(best.left, best.top)
    }

    private fun isExcludedSexMexScene(scene: StashScene, cleanId: String): Boolean {
        if (SexMexCoverCache.isSexMexScene(scene)) return true
        if (scene.studioId.equals("sexmex", ignoreCase = true)) return true
        if (scene.studioName.equals("SexMex", ignoreCase = true)) return true
        if (cleanId.contains("sexmex", ignoreCase = true)) return true
        if (scene.studioUrl?.contains("sexmex", ignoreCase = true) == true) return true
        return false
    }

    private fun isPornhubScene(scene: StashScene, lowerId: String): Boolean {
        if (PornhubCoverCache.isPornhubScene(scene)) return true
        if (lowerId.startsWith("ph_")) return true
        if (scene.studioId.equals("pornhub", ignoreCase = true)) return true
        if (scene.studioName.equals("PornHub", ignoreCase = true)) return true
        return scene.sceneUrls.any { it.url.contains("pornhub.com", ignoreCase = true) }
    }

    private fun isXhamsterScene(scene: StashScene, lowerId: String): Boolean {
        if (lowerId.startsWith("xh_")) return true
        if (scene.studioId.equals("xhamster", ignoreCase = true)) return true
        if (scene.studioName.equals("xHamster", ignoreCase = true)) return true
        return scene.sceneUrls.any { it.url.contains("xhamster.", ignoreCase = true) }
    }
}
