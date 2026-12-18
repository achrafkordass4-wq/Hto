package com.example.ui.components

import android.content.Context
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import com.example.AppMemoryGuard
import com.example.util.BoundedTtlCache

/**
 * Shared bounded LRU cache storing verified intrinsic aspect ratios (width / height) for reader pages.
 * Eliminates layout jumps and 0dp collapse when LazyColumn items scroll in/out or finish decoding.
 */
object ReaderPageMetricsCache {
    const val DEFAULT_MANGA_ASPECT_RATIO = 0.707f
    const val DEFAULT_MANHWA_ASPECT_RATIO = 0.58f
    const val MIN_ASPECT_RATIO = 0.05f
    const val MAX_ASPECT_RATIO = 10f
    const val MAX_READER_TEXTURE_DIMENSION = 4096

    private val aspectRatioCache = BoundedTtlCache<String, Float>(
        maxEntries = 1000,
        ttlMs = 30L * 60L * 1000L,
        registerGlobally = true
    )

    fun clampAspectRatio(ratio: Float, fallback: Float = DEFAULT_MANGA_ASPECT_RATIO): Float {
        if (!ratio.isFinite() || ratio <= 0f) return fallback
        return ratio.coerceIn(MIN_ASPECT_RATIO, MAX_ASPECT_RATIO)
    }

    fun getAspectRatio(key: String?): Float? {
        if (key.isNullOrBlank()) return null
        return aspectRatioCache.get(key)
    }

    fun recordAspectRatio(key: String?, ratio: Float) {
        if (key.isNullOrBlank() || !ratio.isFinite() || ratio <= 0f) return
        aspectRatioCache.put(key, clampAspectRatio(ratio))
    }

    fun recordDimensions(key: String?, width: Int, height: Int) {
        if (key.isNullOrBlank() || width <= 0 || height <= 0) return
        val ratio = width.toFloat() / height.toFloat()
        recordAspectRatio(key, ratio)
    }

    fun size(): Int = aspectRatioCache.size()

    fun clear() {
        aspectRatioCache.clear()
    }
}

/**
 * Bounded lookahead Coil prefetcher for E-Kentai & Manhwa readers.
 * Respects process memory pressure and records decoded dimensions into [ReaderPageMetricsCache].
 */
object ReaderPrefetchHelper {

    fun isInMemoryCache(context: Context, key: String?): Boolean {
        if (key.isNullOrBlank()) return false
        return runCatching {
            context.imageLoader.memoryCache?.get(MemoryCache.Key(key)) != null
        }.getOrDefault(false)
    }

    internal fun resolveDiskCacheKey(
        data: Any?,
        cacheKey: String?,
        diskCacheKey: String?
    ): String? {
        return diskCacheKey?.takeIf { it.isNotBlank() }
            ?: (data as? String)?.takeIf { it.isNotBlank() }
            ?: cacheKey
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun prefetchReaderImage(
        context: Context,
        data: Any?,
        cacheKey: String?,
        referer: String?,
        userAgent: String,
        maxWidth: Int,
        maxHeight: Int,
        allowRgb565: Boolean = true,
        diskCacheKey: String? = null
    ) {
        if (data == null || AppMemoryGuard.isMemoryConstrained.value) return
        val clampedW = maxWidth.coerceIn(1, ReaderPageMetricsCache.MAX_READER_TEXTURE_DIMENSION)
        val clampedH = maxHeight.coerceIn(1, ReaderPageMetricsCache.MAX_READER_TEXTURE_DIMENSION)

        val builder = ImageRequest.Builder(context)
            .data(data)
            .size(clampedW, clampedH)
            .precision(Precision.INEXACT)
            .allowHardware(true)
            .allowRgb565(allowRgb565)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)

        val resolvedDiskKey = resolveDiskCacheKey(data, cacheKey, diskCacheKey)
        if (!cacheKey.isNullOrBlank()) {
            builder.memoryCacheKey(cacheKey)
        }
        if (!resolvedDiskKey.isNullOrBlank()) {
            builder.diskCacheKey(resolvedDiskKey)
        }
        if (data is String) {
            if (!referer.isNullOrBlank()) {
                builder.addHeader("Referer", referer)
            }
            if (userAgent.isNotBlank()) {
                builder.addHeader("User-Agent", userAgent)
            }
        }

        val result = runCatching { context.imageLoader.execute(builder.build()) }.getOrNull()
        if (result is SuccessResult && !cacheKey.isNullOrBlank()) {
            val w = result.drawable.intrinsicWidth
            val h = result.drawable.intrinsicHeight
            if (w > 0 && h > 0) {
                ReaderPageMetricsCache.recordDimensions(cacheKey, w, h)
            }
        }
    }
}
