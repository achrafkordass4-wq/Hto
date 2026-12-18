package com.example.util

import android.content.Context
import com.example.network.SexMexScraper
import com.example.network.StashScene
import java.io.File
import java.util.Locale

/**
 * On-device bounded thumbnail cache for SexMex scenes whose remote cover URLs carry
 * short-lived signed tokens (`contentthumbs` / CDN expiry).
 */
object SexMexCoverCache {

    private val delegate = DiskCoverCache(
        tag = "SexMexCoverCache",
        cacheDirName = "sexmex_cover_cache",
        referer = "https://sexmex.xxx/",
        canonicalizer = { key ->
            (SexMexScraper.canonicalizeSceneUrl(key.trim()) ?: key.trim()).lowercase(Locale.US)
        }
    )

    fun warmIndexAsync(context: Context) = delegate.warmIndexAsync(context)

    fun isSexMexScene(scene: StashScene): Boolean {
        val studioIdLower = scene.studioId?.trim()?.lowercase(Locale.US).orEmpty()
        if (studioIdLower == "sexmex") return true
        val studioNameLower = scene.studioName?.trim()?.lowercase(Locale.US).orEmpty()
        if (studioNameLower == "sexmex") return true
        val idLower = scene.id.trim().lowercase(Locale.US)
        if (idLower.contains("sexmex") || idLower.startsWith("sexmex:")) return true
        val suLower = scene.studioUrl?.trim()?.lowercase(Locale.US).orEmpty()
        if (suLower.contains("sexmex.xxx")) return true
        if (scene.coverUrl?.contains("sexmex", ignoreCase = true) == true) return true
        if (scene.coverUrl?.contains("contentthumbs", ignoreCase = true) == true) return true
        if (scene.fallbackCoverUrl?.contains("sexmex", ignoreCase = true) == true) return true
        return scene.sceneUrls.any { it.url.contains("sexmex.xxx", ignoreCase = true) }
    }

    fun isTemporarySexMexCoverUrl(url: String?): Boolean {
        val lower = url?.trim()?.lowercase(Locale.US).orEmpty()
        if (lower.isEmpty()) return false
        return lower.contains("sexmex.xxx") ||
            lower.contains("contentthumbs") ||
            lower.contains("sexmex")
    }

    fun resolveScenePageUrl(scene: StashScene): String? {
        val idTrim = scene.id.trim()
        if (idTrim.startsWith("http://", ignoreCase = true) || idTrim.startsWith("https://", ignoreCase = true)) {
            if (idTrim.contains("sexmex.xxx", ignoreCase = true)) {
                return SexMexScraper.canonicalizeSceneUrl(idTrim)
            }
        }
        val studioUrl = scene.studioUrl?.trim().orEmpty()
        if (studioUrl.contains("sexmex.xxx", ignoreCase = true)) {
            return SexMexScraper.canonicalizeSceneUrl(studioUrl)
        }
        val linkUrl = scene.sceneUrls.firstOrNull {
            it.url.contains("sexmex.xxx", ignoreCase = true)
        }?.url
        if (!linkUrl.isNullOrBlank()) {
            return SexMexScraper.canonicalizeSceneUrl(linkUrl)
        }
        if (idTrim.startsWith("sexmex:", ignoreCase = true)) {
            val slug = idTrim.substringAfter(":").trim().trimStart('/')
            if (slug.isNotEmpty()) {
                val path = if (slug.endsWith(".html", ignoreCase = true)) slug else "$slug.html"
                return "https://sexmex.xxx/tour/updates/$path"
            }
        }
        return null
    }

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
