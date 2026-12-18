package com.example.util

import android.content.Context
import com.example.network.PornhubScraper
import com.example.network.StashScene
import java.io.File
import java.util.Locale

/**
 * On-device bounded thumbnail cache for Pornhub scenes whose remote cover URLs
 * carry expiring or session-limited CDN tokens (`phncdn.com`).
 */
object PornhubCoverCache {

    private val delegate = DiskCoverCache(
        tag = "PornhubCoverCache",
        cacheDirName = "pornhub_cover_cache",
        referer = "https://www.pornhub.com/",
        canonicalizer = { key ->
            val vk = PornhubScraper.extractViewKey(key)
                ?: key.trim().removePrefix("ph_").removePrefix("PH_").lowercase(Locale.US)
            "ph:$vk"
        }
    )

    fun warmIndexAsync(context: Context) = delegate.warmIndexAsync(context)

    fun isPornhubScene(scene: StashScene): Boolean {
        val studioIdLower = scene.studioId?.trim()?.lowercase(Locale.US).orEmpty()
        if (studioIdLower == "pornhub") return true
        val studioNameLower = scene.studioName?.trim()?.lowercase(Locale.US).orEmpty()
        if (studioNameLower == "pornhub") return true
        val idLower = scene.id.trim().lowercase(Locale.US)
        if (idLower.startsWith("ph_") || idLower.contains("pornhub.com")) return true
        if (idLower.startsWith("ph") && idLower.length >= 8 && idLower.matches(Regex("""^ph[a-z0-9_]+$"""))) return true
        val suLower = scene.studioUrl?.trim()?.lowercase(Locale.US).orEmpty()
        if (suLower.contains("pornhub.com")) return true
        if (scene.coverUrl?.contains("phncdn.com", ignoreCase = true) == true) return true
        if (scene.fallbackCoverUrl?.contains("phncdn.com", ignoreCase = true) == true) return true
        return scene.sceneUrls.any { it.url.contains("pornhub.com", ignoreCase = true) }
    }

    fun extractViewKey(scene: StashScene): String? {
        val idTrim = scene.id.trim()
        val fromId = PornhubScraper.extractViewKey(idTrim)
            ?: if (idTrim.startsWith("ph_", ignoreCase = true)) {
                PornhubScraper.extractViewKey(idTrim.substring(3))
            } else null
        if (!fromId.isNullOrBlank()) return fromId

        val su = scene.studioUrl?.trim().orEmpty()
        val fromStudio = PornhubScraper.extractViewKey(su)
        if (!fromStudio.isNullOrBlank()) return fromStudio

        for (link in scene.sceneUrls) {
            val fromLink = PornhubScraper.extractViewKey(link.url)
            if (!fromLink.isNullOrBlank()) return fromLink
        }
        return null
    }

    fun resolveVideoPageUrl(scene: StashScene): String? {
        val vk = extractViewKey(scene)
        if (!vk.isNullOrBlank()) {
            return "https://www.pornhub.com/view_video.php?viewkey=$vk"
        }
        val su = scene.studioUrl?.trim().orEmpty()
        if (su.contains("pornhub.com/view_video", ignoreCase = true)) {
            return su
        }
        return scene.sceneUrls.firstOrNull { it.url.contains("pornhub.com/view_video", ignoreCase = true) }?.url
    }

    fun getCacheKey(sceneKey: String): String = delegate.hashKey(sceneKey)

    fun getCachedCoverFileInMemory(context: Context, sceneId: String): File? =
        delegate.getCachedCoverFileInMemory(context, sceneId)

    suspend fun resolveCachedCoverFile(context: Context, sceneId: String): File? =
        delegate.resolveCachedCoverFile(context, sceneId)

    fun getCachedCoverFile(context: Context, sceneId: String): File? =
        delegate.getCachedCoverFile(context, sceneId)

    fun evictCover(context: Context, sceneId: String) =
        delegate.evictCover(context, sceneId)

    suspend fun cacheCoverFromUrl(
        context: Context,
        sceneId: String,
        coverUrl: String,
        forceOverwrite: Boolean = false
    ): File? = delegate.cacheCoverFromUrl(context, sceneId, coverUrl, forceOverwrite)
}
