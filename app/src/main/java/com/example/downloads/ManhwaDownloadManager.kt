package com.example.downloads

import android.content.Context
import android.util.Log
import com.example.network.ManhwaChapterItem
import com.example.network.ManhwaMediaItem
import com.example.network.ManhwaReadScraper
import com.example.network.NetworkClient
import com.example.network.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

object ManhwaChapterDownloadStatus {
    const val QUEUED = "QUEUED"
    const val FETCHING_PAGES = "FETCHING_PAGES"
    const val DOWNLOADING = "DOWNLOADING"
    const val PAUSED = "PAUSED"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"

    fun isInFlight(status: String): Boolean =
        status == FETCHING_PAGES || status == DOWNLOADING

    fun isPendingOrActive(status: String): Boolean =
        status == QUEUED || isInFlight(status)
}

data class ManhwaChapterDownload(
    val id: String,
    val seriesId: String,
    val seriesTitle: String,
    val seriesUrl: String,
    val coverUrl: String = "",
    val localCoverPath: String = "",
    val chapterNumber: Double = 0.0,
    val numberLabel: String = "",
    val chapterTitle: String,
    val chapterUrl: String,
    val chapterDirPath: String = "",
    val localPagePaths: List<String> = emptyList(),
    val totalPages: Int = 0,
    val downloadedPages: Int = 0,
    val downloadedBytes: Long = 0L,
    val status: String = ManhwaChapterDownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L
) {
    val progressFraction: Float
        get() = when {
            status == ManhwaChapterDownloadStatus.COMPLETED -> 1f
            totalPages > 0 -> (downloadedPages.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    fun toSeriesItem(): ManhwaMediaItem = ManhwaMediaItem(
        id = seriesId,
        title = seriesTitle,
        posterUrl = localCoverPath.takeIf { it.isNotBlank() } ?: coverUrl,
        seriesUrl = seriesUrl,
        latestChapter = numberLabel.ifBlank { chapterTitle }
    )

    fun toChapterItem(): ManhwaChapterItem = ManhwaChapterItem(
        id = id,
        chapterNumber = chapterNumber,
        numberLabel = numberLabel,
        title = chapterTitle,
        chapterUrl = chapterUrl
    )
}

/**
 * Dedicated offline storage and sequential chapter-image download queue for Manhwa chapters.
 * Stores all page images inside app-private hidden storage (`vault_offline_manhwa/.nomedia`)
 * so Android system galleries never index chapter pages, and keeps chapters ready for instant offline reading.
 */
object ManhwaDownloadManager {
    private const val TAG = "ManhwaDownloadMgr"
    private const val FOLDER_NAME = "vault_offline_manhwa"
    private const val PREFS_NAME = "manhwa_downloads_manifest_v1"
    private const val KEY_ITEMS_JSON = "downloads_json"
    private const val PAGE_CONCURRENCY = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateLock = Any()
    private val diskLock = Any()
    private val queueMutex = Mutex()
    private val activeChapterJobs = ConcurrentHashMap<String, Job>()
    private val activeChapterCalls = ConcurrentHashMap<String, MutableSet<Call>>()
    private val pendingManifestSnapshot = AtomicReference<List<ManhwaChapterDownload>?>(null)
    private val persistWorkerActive = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var isInitialized = false
    @Volatile
    private var queueLoopJob: Job? = null

    private val _downloads = MutableStateFlow<List<ManhwaChapterDownload>>(emptyList())
    val downloads: StateFlow<List<ManhwaChapterDownload>> = _downloads.asStateFlow()

    private val _activeCount = MutableStateFlow(0)
    val activeCount: StateFlow<Int> = _activeCount.asStateFlow()

    fun buildDownloadId(seriesKey: String, chapterUrl: String): String {
        val cleanSeries = sanitizeToken(seriesKey, 48)
        val cleanChap = sanitizeToken(
            chapterUrl.trim().trimEnd('/').lowercase(Locale.US).substringAfter("://", chapterUrl),
            72
        )
        return "${cleanSeries}__${cleanChap}"
    }

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (isInitialized) return
        var hadInFlightReset = false
        synchronized(stateLock) {
            if (isInitialized) return
            val loaded = loadManifestSync(ctx).map { entry ->
                if (ManhwaChapterDownloadStatus.isInFlight(entry.status)) {
                    hadInFlightReset = true
                    entry.copy(status = ManhwaChapterDownloadStatus.QUEUED)
                } else {
                    entry
                }
            }
            _downloads.value = loaded
            recomputeActiveCountLocked(loaded)
            isInitialized = true
            if (hadInFlightReset) {
                schedulePersistManifest(ctx, loaded)
            }
        }
        scope.launch {
            validateOfflineFilesOnDisk(ctx)
        }
        if (_downloads.value.any { it.status == ManhwaChapterDownloadStatus.QUEUED }) {
            ensureQueueRunning(ctx)
        }
    }

    private fun validateOfflineFilesOnDisk(context: Context) {
        val snapshot = synchronized(stateLock) { _downloads.value }
        if (snapshot.isEmpty()) return

        val brokenIds = HashSet<String>()
        val staleCoverIds = HashSet<String>()
        for (entry in snapshot) {
            if (entry.localCoverPath.isNotBlank() && !File(entry.localCoverPath).exists()) {
                staleCoverIds.add(entry.id)
            }
            if (entry.status == ManhwaChapterDownloadStatus.COMPLETED) {
                val allPagesValid = entry.localPagePaths.isNotEmpty() &&
                    entry.localPagePaths.all { path ->
                        val f = File(path)
                        f.exists() && f.length() > 0L
                    }
                if (!allPagesValid) {
                    brokenIds.add(entry.id)
                }
            }
        }
        if (brokenIds.isEmpty() && staleCoverIds.isEmpty()) return

        synchronized(stateLock) {
            var changed = false
            val updated = _downloads.value.map { entry ->
                var next = entry
                if (entry.id in staleCoverIds && entry.localCoverPath.isNotBlank()) {
                    next = next.copy(localCoverPath = "")
                    changed = true
                }
                if (entry.id in brokenIds && entry.status == ManhwaChapterDownloadStatus.COMPLETED) {
                    next = next.copy(
                        status = ManhwaChapterDownloadStatus.FAILED,
                        errorMessage = "Offline chapter files missing"
                    )
                    changed = true
                }
                next
            }
            if (changed) {
                _downloads.value = updated
                recomputeActiveCountLocked(updated)
                schedulePersistManifest(context, updated)
            }
        }
    }

    fun getRootDir(context: Context): File {
        val external = context.getExternalFilesDir(FOLDER_NAME)
        val base = if (external != null && (external.exists() || external.mkdirs())) {
            external
        } else {
            File(context.filesDir, FOLDER_NAME).apply {
                if (!exists()) mkdirs()
            }
        }
        val noMedia = File(base, ".nomedia")
        if (!noMedia.exists()) {
            runCatching { noMedia.createNewFile() }
        }
        return base
    }

    fun getSeriesDir(context: Context, seriesKey: String): File {
        val dir = buildSeriesDirFile(context, seriesKey)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getChapterDir(context: Context, seriesKey: String, chapterUrl: String): File {
        val dir = buildChapterDirFile(context, seriesKey, chapterUrl)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun buildRootDirFile(context: Context): File {
        val external = context.getExternalFilesDir(FOLDER_NAME)
        return external ?: File(context.filesDir, FOLDER_NAME)
    }

    private fun buildSeriesDirFile(context: Context, seriesKey: String): File =
        File(buildRootDirFile(context), "series_${sanitizeToken(seriesKey, 48)}")

    private fun buildChapterDirFile(context: Context, seriesKey: String, chapterUrl: String): File {
        val chapToken = sanitizeToken(
            chapterUrl.trim().trimEnd('/').lowercase(Locale.US).substringAfterLast('/', chapterUrl),
            48
        )
        val hashSuffix = Integer.toHexString(chapterUrl.trimEnd('/').lowercase(Locale.US).hashCode())
        return File(buildSeriesDirFile(context, seriesKey), "chap_${chapToken}_$hashSuffix")
    }

    fun getCompletedLocalPages(seriesKey: String, chapterUrl: String): List<File>? {
        val targetId = buildDownloadId(seriesKey, chapterUrl)
        val entry = _downloads.value.firstOrNull {
            it.id == targetId || it.chapterUrl.trimEnd('/').equals(chapterUrl.trimEnd('/'), ignoreCase = true)
        } ?: return null
        if (entry.status != ManhwaChapterDownloadStatus.COMPLETED) return null
        if (entry.localPagePaths.isEmpty()) return null
        val files = entry.localPagePaths.map { File(it) }
        if (!files.all { it.exists() && it.length() > 0L }) return null
        return files
    }

    fun getDownloadByChapterUrl(seriesKey: String, chapterUrl: String): ManhwaChapterDownload? {
        val targetId = buildDownloadId(seriesKey, chapterUrl)
        return _downloads.value.firstOrNull {
            it.id == targetId || it.chapterUrl.trimEnd('/').equals(chapterUrl.trimEnd('/'), ignoreCase = true)
        }
    }

    fun computeTotalOfflineBytes(): Long {
        return _downloads.value.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
    }

    fun enqueueChapter(
        context: Context,
        series: ManhwaMediaItem,
        chapter: ManhwaChapterItem
    ): ManhwaChapterDownload {
        initialize(context)
        val ctx = context.applicationContext
        val seriesKey = ManhwaReadScraper.normalizeSeriesKey(series)
        val id = buildDownloadId(seriesKey, chapter.chapterUrl)
        val chapDir = buildChapterDirFile(ctx, seriesKey, chapter.chapterUrl)
        val now = System.currentTimeMillis()

        val resultItem: ManhwaChapterDownload = synchronized(stateLock) {
            val current = _downloads.value.toMutableList()
            val existingIdx = current.indexOfFirst { it.id == id }
            if (existingIdx >= 0) {
                val existing = current[existingIdx]
                if (existing.status == ManhwaChapterDownloadStatus.COMPLETED &&
                    existing.localPagePaths.isNotEmpty()
                ) {
                    return existing
                }
                val refreshed = existing.copy(
                    seriesTitle = series.title.ifBlank { existing.seriesTitle },
                    coverUrl = series.posterUrl.ifBlank { existing.coverUrl },
                    status = ManhwaChapterDownloadStatus.QUEUED,
                    errorMessage = null,
                    updatedAt = now
                )
                current[existingIdx] = refreshed
                _downloads.value = current
                recomputeActiveCountLocked(current)
                schedulePersistManifest(ctx, current)
                refreshed
            } else {
                val created = ManhwaChapterDownload(
                    id = id,
                    seriesId = seriesKey,
                    seriesTitle = series.title,
                    seriesUrl = series.seriesUrl,
                    coverUrl = series.posterUrl,
                    chapterNumber = chapter.chapterNumber,
                    numberLabel = chapter.numberLabel,
                    chapterTitle = chapter.title,
                    chapterUrl = chapter.chapterUrl,
                    chapterDirPath = chapDir.absolutePath,
                    status = ManhwaChapterDownloadStatus.QUEUED,
                    createdAt = now,
                    updatedAt = now
                )
                val updated = listOf(created) + current
                _downloads.value = updated
                recomputeActiveCountLocked(updated)
                schedulePersistManifest(ctx, updated)
                created
            }
        }
        ensureQueueRunning(ctx)
        return resultItem
    }

    fun enqueueChapters(
        context: Context,
        series: ManhwaMediaItem,
        chapters: List<ManhwaChapterItem>
    ): Int {
        initialize(context)
        if (chapters.isEmpty()) return 0
        val ctx = context.applicationContext
        val seriesKey = ManhwaReadScraper.normalizeSeriesKey(series)
        val now = System.currentTimeMillis()
        var queuedCount = 0

        synchronized(stateLock) {
            val current = _downloads.value.toMutableList()
            // Preserve natural reading order when queueing multiple chapters
            val sorted = chapters.sortedBy { it.chapterNumber }
            for ((offset, chap) in sorted.withIndex()) {
                val id = buildDownloadId(seriesKey, chap.chapterUrl)
                val existingIdx = current.indexOfFirst { it.id == id }
                if (existingIdx >= 0) {
                    val existing = current[existingIdx]
                    val filesReady = existing.status == ManhwaChapterDownloadStatus.COMPLETED &&
                        existing.localPagePaths.isNotEmpty()
                    if (!filesReady && !ManhwaChapterDownloadStatus.isPendingOrActive(existing.status)) {
                        current[existingIdx] = existing.copy(
                            status = ManhwaChapterDownloadStatus.QUEUED,
                            errorMessage = null,
                            updatedAt = now + offset
                        )
                        queuedCount++
                    }
                } else {
                    val chapDir = buildChapterDirFile(ctx, seriesKey, chap.chapterUrl)
                    current.add(
                        0,
                        ManhwaChapterDownload(
                            id = id,
                            seriesId = seriesKey,
                            seriesTitle = series.title,
                            seriesUrl = series.seriesUrl,
                            coverUrl = series.posterUrl,
                            chapterNumber = chap.chapterNumber,
                            numberLabel = chap.numberLabel,
                            chapterTitle = chap.title,
                            chapterUrl = chap.chapterUrl,
                            chapterDirPath = chapDir.absolutePath,
                            status = ManhwaChapterDownloadStatus.QUEUED,
                            createdAt = now + offset,
                            updatedAt = now + offset
                        )
                    )
                    queuedCount++
                }
            }
            _downloads.value = current
            recomputeActiveCountLocked(current)
            schedulePersistManifest(ctx, current)
        }
        if (queuedCount > 0) {
            ensureQueueRunning(ctx)
        }
        return queuedCount
    }

    fun pauseChapter(context: Context, downloadId: String) {
        initialize(context)
        cancelChapterNetworkCalls(downloadId)
        synchronized(stateLock) {
            activeChapterJobs.remove(downloadId)?.cancel()
            val ctx = context.applicationContext
            val current = _downloads.value.toMutableList()
            val idx = current.indexOfFirst { it.id == downloadId }
            if (idx >= 0 && ManhwaChapterDownloadStatus.isPendingOrActive(current[idx].status)) {
                current[idx] = current[idx].copy(
                    status = ManhwaChapterDownloadStatus.PAUSED,
                    updatedAt = System.currentTimeMillis()
                )
                _downloads.value = current
                recomputeActiveCountLocked(current)
                schedulePersistManifest(ctx, current)
            }
        }
    }

    fun resumeOrRetryChapter(context: Context, downloadId: String) {
        initialize(context)
        val ctx = context.applicationContext
        updateEntry(ctx, downloadId) { entry ->
            entry.copy(
                status = ManhwaChapterDownloadStatus.QUEUED,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
        }
        ensureQueueRunning(ctx)
    }

    private fun tombstoneDirectorySync(dir: File): File? {
        if (!dir.exists()) return null
        val parent = dir.parentFile ?: return dir
        val tomb = File(parent, ".deleting_${dir.name}_${System.nanoTime()}")
        return if (dir.renameTo(tomb)) tomb else dir
    }

    fun deleteChapter(context: Context, downloadId: String) {
        initialize(context)
        val ctx = context.applicationContext
        cancelChapterNetworkCalls(downloadId)
        activeChapterJobs.remove(downloadId)?.cancel()
        var dirToDelete: File? = null
        synchronized(stateLock) {
            val current = _downloads.value
            val target = current.firstOrNull { it.id == downloadId }
            val removedDir = target?.chapterDirPath
            if (!removedDir.isNullOrBlank()) {
                dirToDelete = tombstoneDirectorySync(File(removedDir))
            }
            val updated = current.filterNot { it.id == downloadId }
            _downloads.value = updated
            recomputeActiveCountLocked(updated)
            schedulePersistManifest(ctx, updated)
        }
        dirToDelete?.let { targetDir ->
            scope.launch {
                runCatching { targetDir.deleteRecursively() }
            }
        }
    }

    fun clearCompleted(context: Context) {
        initialize(context)
        val ctx = context.applicationContext
        val dirsToDelete = mutableListOf<File>()
        synchronized(stateLock) {
            val current = _downloads.value
            current.filter { it.status == ManhwaChapterDownloadStatus.COMPLETED }.forEach {
                if (it.chapterDirPath.isNotBlank()) {
                    tombstoneDirectorySync(File(it.chapterDirPath))?.let { tomb ->
                        dirsToDelete.add(tomb)
                    }
                }
            }
            val updated = current.filterNot { it.status == ManhwaChapterDownloadStatus.COMPLETED }
            _downloads.value = updated
            recomputeActiveCountLocked(updated)
            schedulePersistManifest(ctx, updated)
        }
        if (dirsToDelete.isNotEmpty()) {
            scope.launch {
                dirsToDelete.forEach { runCatching { it.deleteRecursively() } }
            }
        }
    }

    fun clearAll(context: Context) {
        initialize(context)
        val ctx = context.applicationContext
        var rootToDelete: File? = null
        synchronized(stateLock) {
            _downloads.value.forEach {
                cancelChapterNetworkCalls(it.id)
                activeChapterJobs.remove(it.id)?.cancel()
            }
            rootToDelete = tombstoneDirectorySync(buildRootDirFile(ctx))
            _downloads.value = emptyList()
            _activeCount.value = 0
            schedulePersistManifest(ctx, emptyList())
        }
        rootToDelete?.let { tomb ->
            scope.launch {
                runCatching { tomb.deleteRecursively() }
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun seedDownloadsForTesting(context: Context, entries: List<ManhwaChapterDownload>) {
        initialize(context)
        synchronized(stateLock) {
            _downloads.value = entries
            recomputeActiveCountLocked(entries)
            persistManifestSync(context.applicationContext, entries)
        }
    }

    private fun ensureQueueRunning(context: Context) {
        scope.launch {
            queueMutex.withLock {
                if (queueLoopJob?.isActive == true) return@withLock
                queueLoopJob = scope.launch {
                    try {
                        while (true) {
                            val candidate = synchronized(stateLock) {
                                val next = _downloads.value
                                    .filter { it.status == ManhwaChapterDownloadStatus.QUEUED }
                                    .minByOrNull { it.createdAt }
                                if (next != null) {
                                    val job = scope.launch(start = CoroutineStart.LAZY) {
                                        downloadSingleChapter(context.applicationContext, next)
                                    }
                                    activeChapterJobs[next.id] = job
                                    val currentList = _downloads.value.toMutableList()
                                    val idx = currentList.indexOfFirst { it.id == next.id }
                                    if (idx >= 0) {
                                        currentList[idx] = currentList[idx].copy(
                                            status = ManhwaChapterDownloadStatus.FETCHING_PAGES,
                                            errorMessage = null,
                                            updatedAt = System.currentTimeMillis()
                                        )
                                        _downloads.value = currentList
                                        recomputeActiveCountLocked(currentList)
                                        schedulePersistManifest(context.applicationContext, currentList)
                                    }
                                    next.id to job
                                } else {
                                    null
                                }
                            } ?: break

                            val (pickedId, job) = candidate
                            try {
                                job.start()
                                job.join()
                            } finally {
                                activeChapterJobs.remove(pickedId, job)
                            }
                        }
                    } finally {
                        queueLoopJob = null
                    }
                }
            }
        }
    }

    private suspend fun downloadSingleChapter(
        context: Context,
        initial: ManhwaChapterDownload
    ) {
        val currentStatus = synchronized(stateLock) {
            _downloads.value.firstOrNull { it.id == initial.id }?.status
        }
        if (currentStatus != ManhwaChapterDownloadStatus.FETCHING_PAGES &&
            currentStatus != ManhwaChapterDownloadStatus.QUEUED
        ) {
            return
        }

        try {
            // 1. Ensure hidden root directory (.nomedia) exists on IO, then cache series cover
            getRootDir(context)
            val localCoverPath = cacheSeriesCoverIfPossible(
                context = context,
                seriesId = initial.seriesId,
                coverUrl = initial.coverUrl,
                downloadId = initial.id
            ).orEmpty()

            // 2. Scrape ordered chapter page image URLs
            val pagesResult = ManhwaReadScraper.getChapterPages(
                chapterUrl = initial.chapterUrl,
                seriesUrl = initial.seriesUrl,
                context = context
            )
            val imageUrls = pagesResult.imageUrls
            if (imageUrls.isEmpty()) {
                throw Exception("No chapter images found on page")
            }

            val chapDir = initial.chapterDirPath
                .takeIf { it.isNotBlank() }
                ?.let { File(it).apply { mkdirs() } }
                ?: getChapterDir(context, initial.seriesId, initial.chapterUrl)

            updateEntry(context, initial.id) {
                if (it.status == ManhwaChapterDownloadStatus.PAUSED) {
                    it
                } else {
                    it.copy(
                        status = ManhwaChapterDownloadStatus.DOWNLOADING,
                        chapterDirPath = chapDir.absolutePath,
                        localCoverPath = localCoverPath.ifBlank { it.localCoverPath },
                        totalPages = imageUrls.size,
                        downloadedPages = 0,
                        downloadedBytes = 0L,
                        updatedAt = System.currentTimeMillis()
                    )
                }
            }

            val completedPagesCounter = AtomicInteger(0)
            val totalBytesCounter = AtomicLong(0L)
            val pageSemaphore = Semaphore(PAGE_CONCURRENCY)

            val savedPagePaths: List<String> = coroutineScope {
                imageUrls.mapIndexed { idx, imgUrl ->
                    async(Dispatchers.IO) {
                        pageSemaphore.withPermit {
                            val pageFile = downloadImageToDir(
                                targetDir = chapDir,
                                baseName = String.format(Locale.US, "page_%03d", idx + 1),
                                imageUrl = imgUrl,
                                referer = initial.chapterUrl,
                                downloadId = initial.id
                            )
                            val pageCount = completedPagesCounter.incrementAndGet()
                            val bytesSoFar = totalBytesCounter.addAndGet(pageFile.length())
                            val totalCount = imageUrls.size
                            val shouldEmit = pageCount == 1 ||
                                pageCount == totalCount ||
                                totalCount <= 12 ||
                                pageCount % 2 == 0
                            if (shouldEmit) {
                                updateEntry(context, initial.id, persist = (pageCount % 4 == 0 || pageCount == totalCount)) {
                                    it.copy(
                                        downloadedPages = pageCount,
                                        downloadedBytes = bytesSoFar,
                                        updatedAt = System.currentTimeMillis()
                                    )
                                }
                            }
                            pageFile.absolutePath
                        }
                    }
                }.awaitAll()
            }

            val finalNow = System.currentTimeMillis()
            updateEntry(context, initial.id) {
                if (it.status == ManhwaChapterDownloadStatus.PAUSED) {
                    it
                } else {
                    it.copy(
                        status = ManhwaChapterDownloadStatus.COMPLETED,
                        localCoverPath = localCoverPath.ifBlank { it.localCoverPath },
                        localPagePaths = savedPagePaths,
                        totalPages = savedPagePaths.size,
                        downloadedPages = savedPagePaths.size,
                        downloadedBytes = totalBytesCounter.get(),
                        errorMessage = null,
                        updatedAt = finalNow,
                        completedAt = finalNow
                    )
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) {
                // Pause/cancel handled by caller; do not mark FAILED unless still marked active
                return
            }
            Log.w(TAG, "Chapter download failed for ${initial.chapterTitle}: ${e.message}")
            updateEntry(context, initial.id) {
                if (it.status == ManhwaChapterDownloadStatus.PAUSED) {
                    it
                } else {
                    it.copy(
                        status = ManhwaChapterDownloadStatus.FAILED,
                        errorMessage = e.message ?: "Download failed",
                        updatedAt = System.currentTimeMillis()
                    )
                }
            }
        } finally {
            cancelChapterNetworkCalls(initial.id)
        }
    }

    private suspend fun cacheSeriesCoverIfPossible(
        context: Context,
        seriesId: String,
        coverUrl: String,
        downloadId: String? = null
    ): String? {
        if (coverUrl.isBlank()) return null
        val seriesDir = getSeriesDir(context, seriesId)
        val existingCover = seriesDir.listFiles()?.firstOrNull {
            it.isFile &&
                it.name.startsWith("cover.") &&
                !it.extension.equals("tmp", ignoreCase = true) &&
                it.length() > 128L &&
                hasValidImageMagicBytes(it)
        }
        if (existingCover != null) return existingCover.absolutePath
        return runCatching {
            downloadImageToDir(
                targetDir = seriesDir,
                baseName = "cover",
                imageUrl = coverUrl,
                referer = "${ManhwaReadScraper.BASE_URL}/",
                downloadId = downloadId
            ).absolutePath
        }.getOrNull()
    }

    internal fun hasValidImageMagicBytes(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 12L) return false
        val header = ByteArray(16)
        val bytesRead = runCatching {
            file.inputStream().use { it.read(header) }
        }.getOrDefault(0)
        if (bytesRead < 12) return false

        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF

        // JPEG: FF D8 FF
        if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true
        // PNG: 89 50 4E 47
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return true
        // GIF: GIF8
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) return true
        // WebP: RIFF....WEBP
        if (b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
            header[8].toInt() == 0x57 && header[9].toInt() == 0x45 &&
            header[10].toInt() == 0x42 && header[11].toInt() == 0x50
        ) return true
        // BMP: BM
        if (b0 == 0x42 && b1 == 0x4D) return true
        // AVIF / HEIC / HEIF ISO BMFF container: ....ftyp
        if (header[4].toInt() == 0x66 && header[5].toInt() == 0x74 &&
            header[6].toInt() == 0x79 && header[7].toInt() == 0x70
        ) return true

        return false
    }

    private suspend fun downloadImageToDir(
        targetDir: File,
        baseName: String,
        imageUrl: String,
        referer: String,
        downloadId: String? = null
    ): File = withContext(Dispatchers.IO) {
        if (!targetDir.exists()) targetDir.mkdirs()

        // Reuse already committed valid image file when retrying a partially downloaded chapter
        val existing = targetDir.listFiles()?.firstOrNull {
            it.isFile &&
                it.nameWithoutExtension == baseName &&
                !it.extension.equals("tmp", ignoreCase = true) &&
                it.length() > 128L &&
                hasValidImageMagicBytes(it)
        }
        if (existing != null) return@withContext existing

        val request = Request.Builder()
            .url(imageUrl)
            .header("Referer", referer)
            .header("User-Agent", ManhwaReadScraper.effectiveUserAgent())
            .build()

        val tmpFile = File(targetDir, "$baseName.tmp")
        val call = NetworkClient.downloadClient.newCall(request)
        val callSet = downloadId?.let { id ->
            activeChapterCalls.computeIfAbsent(id) {
                Collections.synchronizedSet(HashSet())
            }
        }
        callSet?.add(call)
        var moved = false
        try {
            call.await().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("Image HTTP ${response.code}")
                }
                val contentType = response.header("Content-Type")?.lowercase(Locale.US).orEmpty()
                if (contentType.isNotBlank() &&
                    !contentType.startsWith("image/") &&
                    !contentType.contains("octet-stream")
                ) {
                    throw Exception("Invalid image content type: ${contentType.substringBefore(';').trim()}")
                }
                val body = response.body ?: throw Exception("Empty image response")
                val ext = detectImageExtension(imageUrl, contentType)
                val finalFile = File(targetDir, "$baseName.$ext")

                body.byteStream().use { input ->
                    tmpFile.outputStream().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read > 0) output.write(buffer, 0, read)
                        }
                    }
                }
                currentCoroutineContext().ensureActive()
                if (!tmpFile.exists() || tmpFile.length() <= 12L || !hasValidImageMagicBytes(tmpFile)) {
                    throw Exception("Downloaded invalid or corrupted image")
                }
                if (finalFile.exists()) finalFile.delete()
                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.copyTo(finalFile, overwrite = true)
                    tmpFile.delete()
                }
                moved = true
                finalFile
            }
        } finally {
            callSet?.remove(call)
            if (!moved && tmpFile.exists()) {
                runCatching { tmpFile.delete() }
            }
        }
    }

    private fun cancelChapterNetworkCalls(downloadId: String) {
        val calls = activeChapterCalls.remove(downloadId) ?: return
        val snapshot = synchronized(calls) { calls.toList() }
        snapshot.forEach { call -> runCatching { call.cancel() } }
    }

    internal fun detectImageExtension(url: String, mimeType: String?): String {
        val cleanPath = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        when {
            cleanPath.endsWith(".webp") -> return "webp"
            cleanPath.endsWith(".png") -> return "png"
            cleanPath.endsWith(".gif") -> return "gif"
            cleanPath.endsWith(".jpeg") -> return "jpeg"
            cleanPath.endsWith(".jpg") -> return "jpg"
        }
        val mime = mimeType?.lowercase(Locale.US).orEmpty()
        return when {
            mime.contains("webp") -> "webp"
            mime.contains("png") -> "png"
            mime.contains("gif") -> "gif"
            else -> "jpg"
        }
    }

    private fun updateEntry(
        context: Context,
        id: String,
        persist: Boolean = true,
        transform: (ManhwaChapterDownload) -> ManhwaChapterDownload
    ) {
        synchronized(stateLock) {
            val current = _downloads.value
            val idx = current.indexOfFirst { it.id == id }
            if (idx < 0) return
            val updatedList = current.toMutableList()
            updatedList[idx] = transform(updatedList[idx])
            _downloads.value = updatedList
            recomputeActiveCountLocked(updatedList)
            if (persist) {
                schedulePersistManifest(context, updatedList)
            }
        }
    }

    private fun recomputeActiveCountLocked(list: List<ManhwaChapterDownload>) {
        _activeCount.value = list.count { ManhwaChapterDownloadStatus.isPendingOrActive(it.status) }
    }

    private fun loadManifestSync(context: Context): List<ManhwaChapterDownload> {
        synchronized(diskLock) {
            return runCatching {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val raw = prefs.getString(KEY_ITEMS_JSON, null) ?: return@runCatching emptyList()
                parseManifestJson(raw)
            }.getOrDefault(emptyList())
        }
    }

    private fun schedulePersistManifest(context: Context, list: List<ManhwaChapterDownload>) {
        val ctx = context.applicationContext
        pendingManifestSnapshot.set(list)
        if (persistWorkerActive.compareAndSet(false, true)) {
            scope.launch {
                while (true) {
                    val snapshot = pendingManifestSnapshot.getAndSet(null)
                    if (snapshot != null) {
                        persistManifestSync(ctx, snapshot)
                    }
                    if (pendingManifestSnapshot.get() == null) {
                        persistWorkerActive.set(false)
                        if (pendingManifestSnapshot.get() == null ||
                            !persistWorkerActive.compareAndSet(false, true)
                        ) {
                            break
                        }
                    }
                }
            }
        }
    }

    private fun persistManifestSync(context: Context, list: List<ManhwaChapterDownload>) {
        synchronized(diskLock) {
            runCatching {
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().putString(KEY_ITEMS_JSON, serializeManifestJson(list)).apply()
            }
        }
    }

    internal fun parseManifestJson(rawJson: String): List<ManhwaChapterDownload> {
        if (rawJson.isBlank()) return emptyList()
        val arr = JSONArray(rawJson)
        val out = ArrayList<ManhwaChapterDownload>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").trim()
            val chapterUrl = obj.optString("chapterUrl", "").trim()
            if (id.isEmpty() || chapterUrl.isEmpty()) continue
            val pagesArr = obj.optJSONArray("localPagePaths")
            val pagePaths = buildList {
                if (pagesArr != null) {
                    for (j in 0 until pagesArr.length()) {
                        val p = pagesArr.optString(j, "").trim()
                        if (p.isNotEmpty()) add(p)
                    }
                }
            }
            out.add(
                ManhwaChapterDownload(
                    id = id,
                    seriesId = obj.optString("seriesId", "").trim(),
                    seriesTitle = obj.optString("seriesTitle", "").trim(),
                    seriesUrl = obj.optString("seriesUrl", "").trim(),
                    coverUrl = obj.optString("coverUrl", "").trim(),
                    localCoverPath = obj.optString("localCoverPath", "").trim(),
                    chapterNumber = obj.optDouble("chapterNumber", 0.0),
                    numberLabel = obj.optString("numberLabel", "").trim(),
                    chapterTitle = obj.optString("chapterTitle", "").trim(),
                    chapterUrl = chapterUrl,
                    chapterDirPath = obj.optString("chapterDirPath", "").trim(),
                    localPagePaths = pagePaths,
                    totalPages = obj.optInt("totalPages", 0),
                    downloadedPages = obj.optInt("downloadedPages", 0),
                    downloadedBytes = obj.optLong("downloadedBytes", 0L),
                    status = obj.optString("status", ManhwaChapterDownloadStatus.QUEUED),
                    errorMessage = obj.optString("errorMessage", "").takeIf { it.isNotBlank() },
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                    completedAt = obj.optLong("completedAt", 0L)
                )
            )
        }
        return out
    }

    internal fun serializeManifestJson(list: List<ManhwaChapterDownload>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("seriesId", item.seriesId)
                    put("seriesTitle", item.seriesTitle)
                    put("seriesUrl", item.seriesUrl)
                    put("coverUrl", item.coverUrl)
                    put("localCoverPath", item.localCoverPath)
                    put("chapterNumber", item.chapterNumber)
                    put("numberLabel", item.numberLabel)
                    put("chapterTitle", item.chapterTitle)
                    put("chapterUrl", item.chapterUrl)
                    put("chapterDirPath", item.chapterDirPath)
                    put("localPagePaths", JSONArray(item.localPagePaths))
                    put("totalPages", item.totalPages)
                    put("downloadedPages", item.downloadedPages)
                    put("downloadedBytes", item.downloadedBytes)
                    put("status", item.status)
                    item.errorMessage?.let { put("errorMessage", it) }
                    put("createdAt", item.createdAt)
                    put("updatedAt", item.updatedAt)
                    put("completedAt", item.completedAt)
                }
            )
        }
        return arr.toString()
    }

    private fun sanitizeToken(raw: String, maxLen: Int): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return cleaned.take(maxLen).ifBlank { "item" }
    }
}
