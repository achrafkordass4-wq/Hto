package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import com.example.network.NetworkClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared bounded on-device JPEG thumbnail cache for remote CDNs with short-lived tokens.
 * Handles async warm indexing, SHA-1 key memoization, in-flight deduplication,
 * RGB_565 downsampling, atomic writes, and LRU disk eviction.
 */
internal class DiskCoverCache(
    private val tag: String,
    private val cacheDirName: String,
    private val referer: String,
    private val maxWidthPx: Int = 720,
    private val jpegQuality: Int = 82,
    private val maxCachedFiles: Int = 240,
    private val maxTotalBytes: Long = 12L * 1024L * 1024L,
    private val minValidBytes: Int = 1024,
    private val canonicalizer: (String) -> String
) {
    private val inFlightTasks = ConcurrentHashMap<String, CompletableDeferred<File?>>()
    private val cacheSemaphore = Semaphore(4)
    private val cachedFileIndex = ConcurrentHashMap<String, File>()
    private val hashMemo = LruCache<String, String>(512)

    @Volatile
    private var isIndexWarmed = false

    fun warmIndexAsync(context: Context) {
        if (isIndexWarmed) return
        val appCtx = context.applicationContext
        try {
            val dir = File(appCtx.filesDir, cacheDirName)
            if (dir.exists()) {
                dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") && f.length() >= minValidBytes }
                    ?.forEach { file ->
                        val key = file.name.removeSuffix(".jpg")
                        if (key.isNotEmpty()) cachedFileIndex[key] = file
                    }
            }
            isIndexWarmed = true
        } catch (_: Exception) {}
    }

    private fun cacheDir(context: Context): File {
        val dir = File(context.applicationContext.filesDir, cacheDirName)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun hashKey(sceneKey: String): String {
        hashMemo.get(sceneKey)?.let { return it }
        val canonical = canonicalizer(sceneKey)
        val digest = MessageDigest.getInstance("SHA-1").digest(canonical.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString().also { hashMemo.put(sceneKey, it) }
    }

    fun getCachedCoverFileInMemory(context: Context, sceneId: String): File? {
        val trimmed = sceneId.trim()
        if (trimmed.isEmpty()) return null
        val key = hashKey(trimmed)
        cachedFileIndex[key]?.let { return it }
        if (!isIndexWarmed) {
            val appCtx = context.applicationContext
            com.example.GoonyApplication.appScope.launch(Dispatchers.IO) {
                warmIndexAsync(appCtx)
            }
        }
        return null
    }

    suspend fun resolveCachedCoverFile(context: Context, sceneId: String): File? {
        getCachedCoverFileInMemory(context, sceneId)?.let { return it }
        return withContext(Dispatchers.IO) {
            getCachedCoverFile(context, sceneId)
        }
    }

    fun getCachedCoverFile(context: Context, sceneId: String): File? {
        val trimmed = sceneId.trim()
        if (trimmed.isEmpty()) return null
        val key = hashKey(trimmed)
        cachedFileIndex[key]?.let {
            if (it.exists() && it.length() >= minValidBytes) return it
            cachedFileIndex.remove(key, it)
        }
        val diskFile = File(cacheDir(context), "$key.jpg")
        if (diskFile.exists() && diskFile.length() >= minValidBytes) {
            cachedFileIndex[key] = diskFile
            return diskFile
        }
        if (!isIndexWarmed) {
            val appCtx = context.applicationContext
            com.example.GoonyApplication.appScope.launch(Dispatchers.IO) {
                warmIndexAsync(appCtx)
            }
        }
        return null
    }

    fun evictCover(context: Context, sceneId: String) {
        val trimmed = sceneId.trim()
        if (trimmed.isEmpty()) return
        val key = hashKey(trimmed)
        cachedFileIndex.remove(key)
        try {
            val file = File(cacheDir(context), "$key.jpg")
            if (file.exists()) file.delete()
        } catch (_: Exception) {}
    }

    suspend fun cacheCoverFromUrl(
        context: Context,
        sceneId: String,
        coverUrl: String,
        forceOverwrite: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        val cleanId = sceneId.trim()
        val cleanUrl = coverUrl.trim()
        if (cleanId.isEmpty() || !cleanUrl.startsWith("http", ignoreCase = true)) return@withContext null

        val key = hashKey(cleanId)
        val dir = cacheDir(context)
        val targetFile = File(dir, "$key.jpg")
        if (!forceOverwrite && targetFile.isFile && targetFile.length() >= minValidBytes) {
            cachedFileIndex[key] = targetFile
            return@withContext targetFile
        }

        if (!forceOverwrite) {
            inFlightTasks[key]?.let { return@withContext it.await() }
        }

        val deferred = CompletableDeferred<File?>()
        val prev = inFlightTasks.putIfAbsent(key, deferred)
        if (prev != null && !forceOverwrite) {
            return@withContext prev.await()
        }

        try {
            val resultFile = cacheSemaphore.withPermit {
                if (!forceOverwrite && targetFile.isFile && targetFile.length() >= minValidBytes) {
                    cachedFileIndex[key] = targetFile
                    return@withPermit targetFile
                }

                val request = Request.Builder()
                    .url(cleanUrl)
                    .header("Referer", referer)
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    .build()

                val bytes = NetworkClient.okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withPermit null
                    val bodyBytes = response.body?.bytes() ?: return@withPermit null
                    if (bodyBytes.size < minValidBytes) return@withPermit null
                    bodyBytes
                } ?: return@withPermit null

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                val srcW = bounds.outWidth
                val srcH = bounds.outHeight
                if (srcW <= 0 || srcH <= 0) return@withPermit null

                var sampleSize = 1
                while ((srcW / sampleSize) > maxWidthPx * 2) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    ?: return@withPermit null

                val finalBitmap = if (decoded.width > maxWidthPx) {
                    val targetH = ((decoded.height.toFloat() / decoded.width.toFloat()) * maxWidthPx)
                        .toInt()
                        .coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(decoded, maxWidthPx, targetH, true)
                    if (scaled !== decoded) decoded.recycle()
                    scaled
                } else {
                    decoded
                }

                val tmpFile = File(dir, "$key.tmp")
                try {
                    FileOutputStream(tmpFile).use { fos ->
                        finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, fos)
                        fos.flush()
                    }
                } finally {
                    finalBitmap.recycle()
                }

                if (tmpFile.length() >= minValidBytes) {
                    if (targetFile.exists()) targetFile.delete()
                    if (!tmpFile.renameTo(targetFile)) {
                        tmpFile.copyTo(targetFile, overwrite = true)
                        tmpFile.delete()
                    }
                    cachedFileIndex[key] = targetFile
                    trimCacheIfNeeded(dir)
                    targetFile
                } else {
                    tmpFile.delete()
                    null
                }
            }
            deferred.complete(resultFile)
            resultFile
        } catch (e: Exception) {
            deferred.complete(null)
            Log.d(tag, "Failed to cache cover for $cleanId: ${e.message}")
            null
        } finally {
            inFlightTasks.remove(key, deferred)
        }
    }

    private fun trimCacheIfNeeded(dir: File) {
        try {
            val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".jpg") } ?: return
            var totalBytes = files.sumOf { it.length() }
            if (files.size <= maxCachedFiles && totalBytes <= maxTotalBytes) return

            var remainingCount = files.size
            for (file in files.sortedBy { it.lastModified() }) {
                if (remainingCount <= maxCachedFiles && totalBytes <= maxTotalBytes) break
                val len = file.length()
                if (file.delete()) {
                    cachedFileIndex.remove(file.name.removeSuffix(".jpg"))
                    remainingCount--
                    totalBytes -= len
                }
            }
        } catch (_: Exception) {}
    }
}
