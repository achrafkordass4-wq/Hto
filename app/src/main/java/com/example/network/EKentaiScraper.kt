package com.example.network

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import com.example.util.BoundedTtlCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

enum class EKentaiFeedMode(val displayName: String) {
    LATEST("Latest"),
    POPULAR("Popular"),
    TOPLIST("Top Lists"),
    WATCHED("Watched")
}

enum class EKentaiToplistRange(val tlParam: Int, val displayName: String) {
    YESTERDAY(15, "Yesterday"),
    PAST_MONTH(13, "Past Month"),
    PAST_YEAR(12, "Past Year"),
    ALL_TIME(11, "All Time")
}

enum class EKentaiCategory(
    val bitMask: Int,
    val displayName: String,
    val colorHex: Long
) {
    DOUJINSHI(1, "Doujinshi", 0xFF9E2720),
    MANGA(2, "Manga", 0xFFDB6C24),
    ARTIST_CG(4, "Artist CG", 0xFFD38F1D),
    GAME_CG(8, "Game CG", 0xFF6A936D),
    WESTERN(16, "Western", 0xFFAB9F60),
    NON_H(32, "Non-H", 0xFF5FA9CF),
    IMAGE_SET(64, "Image Set", 0xFF325CA2),
    COSPLAY(128, "Cosplay", 0xFF6A32A2),
    ASIAN_PORN(256, "Asian Porn", 0xFFA23282),
    MISC(512, "Misc", 0xFF777777);

    companion object {
        fun fromLabel(raw: String?): EKentaiCategory {
            val norm = raw?.trim().orEmpty()
            return entries.firstOrNull {
                it.displayName.equals(norm, ignoreCase = true) ||
                    it.name.equals(norm.replace(" ", "_").replace("-", "_"), ignoreCase = true)
            } ?: MISC
        }
    }
}

data class EKentaiFilterState(
    val selectedCategories: Set<EKentaiCategory> = EKentaiCategory.entries.toSet(),
    val minRating: Int = 0,
    val minPages: Int? = null,
    val maxPages: Int? = null,
    val includeExpunged: Boolean = false,
    val onlyTorrents: Boolean = false,
    val disableLangFilter: Boolean = false,
    val disableUploaderFilter: Boolean = false,
    val disableTagFilter: Boolean = false
) {
    val isDefault: Boolean
        get() = (selectedCategories.isEmpty() || selectedCategories.size == EKentaiCategory.entries.size) &&
            minRating <= 0 &&
            minPages == null &&
            maxPages == null &&
            !includeExpunged &&
            !onlyTorrents &&
            !disableLangFilter &&
            !disableUploaderFilter &&
            !disableTagFilter

    val activeFilterCount: Int
        get() {
            var count = 0
            if (selectedCategories.isNotEmpty() && selectedCategories.size < EKentaiCategory.entries.size) {
                count += 1
            }
            if (minRating > 0) count += 1
            if (minPages != null || maxPages != null) count += 1
            if (includeExpunged) count += 1
            if (onlyTorrents) count += 1
            if (disableLangFilter) count += 1
            if (disableUploaderFilter) count += 1
            if (disableTagFilter) count += 1
            return count
        }

    fun computeExcludedFCatsMask(): Int {
        if (selectedCategories.isEmpty() || selectedCategories.size == EKentaiCategory.entries.size) {
            return 0
        }
        return EKentaiCategory.entries
            .filterNot { selectedCategories.contains(it) }
            .sumOf { it.bitMask }
    }
}

data class EKentaiGalleryItem(
    val gid: String,
    val token: String,
    val title: String,
    val category: String,
    val coverUrl: String,
    val galleryUrl: String,
    val uploader: String = "",
    val posted: String = "",
    val pages: Int = 0,
    val rating: Float = 0f,
    val tags: List<String> = emptyList(),
    val hasTorrent: Boolean = false,
    val favCat: Int? = null,
    val favNote: String = ""
)

data class EKentaiFeedPage(
    val items: List<EKentaiGalleryItem>,
    val nextPageUrl: String? = null,
    val nextCursor: String? = null,
    val hasNextPage: Boolean = false,
    val currentPageNumber: Int = 0
)

data class EKentaiTagGroup(
    val namespace: String,
    val tags: List<String>
)

data class EKentaiComment(
    val author: String,
    val postedAt: String,
    val score: String = "",
    val text: String
)

data class EKentaiPageThumb(
    val pageNumber: Int,
    val pageUrl: String,
    val thumbUrl: String,
    val spriteOffsetX: Int = 0,
    val spriteOffsetY: Int = 0,
    val spriteWidth: Int = 0,
    val spriteHeight: Int = 0
) {
    val isSpriteSheet: Boolean
        get() = spriteWidth > 0 && spriteHeight > 0
}

data class EKentaiGalleryDetails(
    val gid: String,
    val token: String,
    val title: String,
    val japaneseTitle: String = "",
    val category: String = "",
    val coverUrl: String = "",
    val galleryUrl: String = "",
    val uploader: String = "",
    val posted: String = "",
    val parentUrl: String = "",
    val visible: String = "",
    val language: String = "",
    val fileSize: String = "",
    val totalPages: Int = 0,
    val favoritedCount: String = "",
    val rating: Float = 0f,
    val ratingCount: Int = 0,
    val tagGroups: List<EKentaiTagGroup> = emptyList(),
    val comments: List<EKentaiComment> = emptyList(),
    val thumbnails: List<EKentaiPageThumb> = emptyList(),
    val currentThumbPage: Int = 0,
    val totalThumbPages: Int = 1,
    val torrentCount: Int = 0,
    val isFavorited: Boolean = false,
    val favoriteCategoryIndex: Int? = null,
    val favoriteCategoryName: String = ""
)

data class EKentaiResolvedImage(
    val pageUrl: String,
    val imageUrl: String,
    val nlToken: String? = null,
    val fileInfo: String = "",
    val originalUrl: String? = null,
    val nextPageUrl: String? = null,
    val prevPageUrl: String? = null
)

data class EKentaiFavoriteCategory(
    val index: Int,
    val name: String,
    val colorHex: Long,
    val count: Int? = null
)

enum class EKentaiFavoritesSortMode(
    val displayName: String,
    val inlineSetParam: String
) {
    FAVORITED_TIME("Favorited Time", "fs_f"),
    POSTED_TIME("Posted Time", "fs_p")
}

data class EKentaiFavoritesPage(
    val items: List<EKentaiGalleryItem>,
    val categories: List<EKentaiFavoriteCategory>,
    val nextPageUrl: String? = null,
    val nextCursor: String? = null,
    val hasNextPage: Boolean = false,
    val currentPageNumber: Int = 0,
    val sortByFavoritedTime: Boolean = true
)

data class EKentaiFavoritePopupState(
    val gid: String,
    val token: String,
    val isFavorited: Boolean,
    val selectedFavCat: Int,
    val note: String,
    val categories: List<EKentaiFavoriteCategory>
)

class EKentaiAuthException(
    message: String,
    val requiresBrowserFallback: Boolean = false
) : IllegalStateException(message)

data class EKentaiAccountSession(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val memberId: String = "",
    val cookieHeader: String = "",
    val userAgent: String = "",
    val updatedAtMs: Long = 0L
) {
    fun toCompactJson(): String {
        if (!isLoggedIn || memberId.isBlank() || cookieHeader.isBlank()) return ""
        return JSONObject().apply {
            put("u", username)
            put("id", memberId)
            put("c", cookieHeader)
            if (userAgent.isNotBlank()) put("ua", userAgent)
            put("ts", updatedAtMs)
        }.toString()
    }

    companion object {
        fun fromJson(raw: String?): EKentaiAccountSession? {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty() || !clean.startsWith("{")) return null
            return runCatching {
                val obj = JSONObject(clean)
                val cookieHeader = obj.optString("c").trim()
                val memberId = obj.optString("id").trim()
                val username = obj.optString("u").trim()
                if (cookieHeader.isBlank() || memberId.isBlank() || memberId == "0") {
                    null
                } else {
                    EKentaiAccountSession(
                        isLoggedIn = true,
                        username = username.ifBlank { "Member #$memberId" },
                        memberId = memberId,
                        cookieHeader = cookieHeader,
                        userAgent = obj.optString("ua").trim(),
                        updatedAtMs = obj.optLong("ts", 0L)
                    )
                }
            }.getOrNull()
        }
    }
}

object EKentaiScraper {
    private const val TAG = "EKentaiScraper"

    const val BASE_URL = "https://e-hentai.org"
    const val FORUMS_URL = "https://forums.e-hentai.org"
    const val LOGIN_PAGE_URL = "https://forums.e-hentai.org/index.php?act=Login&CODE=00"
    const val LOGIN_SUBMIT_URL = "https://forums.e-hentai.org/index.php?act=Login&CODE=01"
    const val DEFAULT_FRONT_URL = "https://e-hentai.org/?q=1369"
    const val FAVORITES_URL = "https://e-hentai.org/favorites.php"
    const val API_URL = "https://api.e-hentai.org/api.php"
    private const val PREFS_NAME = "ekentai_session_prefs_v1"
    private const val KEY_COOKIE_HEADER = "cookie_header"
    private const val KEY_USER_AGENT = "user_agent"
    private const val KEY_ACCOUNT_SESSION = "account_session_json"

    val DEFAULT_FAVORITE_CATEGORY_COLORS: List<Long> = listOf(
        0xFF8C8C8CL, // 0
        0xFFE5484DL, // 1
        0xFFF76B15L, // 2
        0xFFE5B800L, // 3
        0xFF30A46CL, // 4
        0xFF7AC943L, // 5
        0xFF00A2C7L, // 6
        0xFF3E63DDL, // 7
        0xFF8E4EC6L, // 8
        0xFFD6409FL  // 9
    )

    fun defaultFavoriteCategories(): List<EKentaiFavoriteCategory> =
        (0..9).map { idx ->
            EKentaiFavoriteCategory(
                index = idx,
                name = "Favorites $idx",
                colorHex = DEFAULT_FAVORITE_CATEGORY_COLORS[idx]
            )
        }

    private val ESS_COOKIE_NAMES = setOf(
        "ipb_member_id",
        "ipb_pass_hash",
        "ipb_session_id",
        "sk",
        "igneous",
        "cf_clearance",
        "uconfig",
        "nw"
    )

    private val initialized = AtomicBoolean(false)
    private val appContextRef = AtomicReference<Context?>(null)
    private val cachedUserAgent = AtomicReference<String?>(null)

    private val _accountSession = MutableStateFlow(EKentaiAccountSession())
    val accountSession: StateFlow<EKentaiAccountSession> = _accountSession.asStateFlow()

    private val feedCache = BoundedTtlCache<String, EKentaiFeedPage>(
        maxEntries = 36,
        ttlMs = 6L * 60L * 1000L
    )
    private val favoritesCache = BoundedTtlCache<String, EKentaiFavoritesPage>(
        maxEntries = 24,
        ttlMs = 4L * 60L * 1000L
    )
    private val detailsCache = BoundedTtlCache<String, EKentaiGalleryDetails>(
        maxEntries = 48,
        ttlMs = 12L * 60L * 1000L
    )
    private val resolvedImageCache = BoundedTtlCache<String, EKentaiResolvedImage>(
        maxEntries = 180,
        ttlMs = 15L * 60L * 1000L
    )

    private val scraperScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightFeeds = ConcurrentHashMap<String, Deferred<EKentaiFeedPage>>()
    private val inFlightFavorites = ConcurrentHashMap<String, Deferred<EKentaiFavoritesPage>>()
    private val inFlightDetails = ConcurrentHashMap<String, Deferred<EKentaiGalleryDetails>>()
    private val inFlightImages = ConcurrentHashMap<String, Deferred<EKentaiResolvedImage>>()
    private val inFlightWaiters = ConcurrentHashMap<Deferred<*>, AtomicInteger>()

    fun initialize(context: Context) {
        val appCtx = context.applicationContext
        appContextRef.set(appCtx)
        if (initialized.compareAndSet(false, true)) {
            seedDefaultCookies()
            restoreSavedCookies(appCtx)
        }
    }

    fun clearMemoryCaches() {
        feedCache.clear()
        favoritesCache.clear()
        detailsCache.clear()
        resolvedImageCache.clear()
    }

    fun evictResolvedPageImage(pageUrl: String) {
        resolvedImageCache.remove(pageUrl)
    }

    fun seedDefaultCookies() {
        NetworkClient.seedCookie(BASE_URL, "nw", "1", "e-hentai.org")
        NetworkClient.seedCookie(FORUMS_URL, "nw", "1", "e-hentai.org")
        NetworkClient.seedCookie("https://exhentai.org", "nw", "1", "exhentai.org")
    }

    fun getCurrentSession(): EKentaiAccountSession = _accountSession.value

    private fun isValidAuthCookieValue(name: String, value: String?): Boolean {
        val v = value?.trim().orEmpty()
        if (v.isEmpty()) return false
        val lower = v.lowercase()
        if (lower == "deleted" || lower == "null" || lower == "undefined") return false
        if (name.equals("ipb_member_id", ignoreCase = true) && (v == "0" || !v.all { it.isDigit() })) {
            return false
        }
        return true
    }

    private fun mergeAuthCookieSnapshots(): Map<String, String> {
        val eh = NetworkClient.getCookiesSnapshot(BASE_URL)
        val forums = NetworkClient.getCookiesSnapshot(FORUMS_URL)
        val merged = LinkedHashMap<String, String>()
        for ((k, v) in forums) {
            if (isValidAuthCookieValue(k, v)) merged[k] = v.trim()
        }
        for ((k, v) in eh) {
            if (isValidAuthCookieValue(k, v)) merged[k] = v.trim()
        }
        return merged
    }

    fun hasValidAuthCookies(): Boolean {
        val merged = mergeAuthCookieSnapshots()
        val memberId = merged["ipb_member_id"].orEmpty().trim()
        val passHash = merged["ipb_pass_hash"].orEmpty().trim()
        return isValidAuthCookieValue("ipb_member_id", memberId) &&
            isValidAuthCookieValue("ipb_pass_hash", passHash)
    }

    private fun buildEssentialCookieHeader(): String {
        val merged = mergeAuthCookieSnapshots()
        val filtered = merged.filter { (k, v) ->
            v.isNotBlank() && ESS_COOKIE_NAMES.contains(k.lowercase())
        }.ifEmpty {
            merged.filter { it.value.isNotBlank() }
        }
        return filtered.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun mirrorAuthCookiesAcrossDomains(cookieMap: Map<String, String>) {
        cookieMap.forEach { (name, value) ->
            val cleanName = name.trim()
            val cleanVal = value.trim()
            if (cleanName.isNotEmpty() && isValidAuthCookieValue(cleanName, cleanVal)) {
                NetworkClient.seedCookie(BASE_URL, cleanName, cleanVal, "e-hentai.org")
                NetworkClient.seedCookie(FORUMS_URL, cleanName, cleanVal, "e-hentai.org")
                NetworkClient.seedCookie("https://exhentai.org", cleanName, cleanVal, "exhentai.org")
            }
        }
        seedDefaultCookies()
    }

    private fun syncCookiesToAndroidCookieManager(cookieMap: Map<String, String>) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            val targets = listOf(
                BASE_URL to ".e-hentai.org",
                FORUMS_URL to ".e-hentai.org",
                "https://exhentai.org" to ".exhentai.org"
            )
            cookieMap.forEach { (name, value) ->
                val cleanName = name.trim()
                val cleanVal = value.trim()
                if (cleanName.isNotEmpty() && isValidAuthCookieValue(cleanName, cleanVal)) {
                    targets.forEach { (url, domain) ->
                        cm.setCookie(url, "$cleanName=$cleanVal; Path=/; Domain=$domain; Secure")
                    }
                }
            }
            cm.flush()
        }
    }

    private fun persistAccountSession(session: EKentaiAccountSession, context: Context? = appContextRef.get()) {
        _accountSession.value = session
        context?.let { ctx ->
            runCatching {
                val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().apply {
                    if (session.userAgent.isNotBlank()) putString(KEY_USER_AGENT, session.userAgent)
                    if (session.cookieHeader.isNotBlank()) putString(KEY_COOKIE_HEADER, session.cookieHeader)
                    val compact = session.toCompactJson()
                    if (compact.isNotBlank()) {
                        putString(KEY_ACCOUNT_SESSION, compact)
                    } else {
                        remove(KEY_ACCOUNT_SESSION)
                    }
                }.apply()
            }
        }
    }

    private fun restoreSavedCookies(context: Context) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedUa = prefs.getString(KEY_USER_AGENT, null)?.trim()
            if (!savedUa.isNullOrBlank()) {
                cachedUserAgent.set(savedUa)
            }
            val sessionJson = prefs.getString(KEY_ACCOUNT_SESSION, null)
            val parsedSession = EKentaiAccountSession.fromJson(sessionJson)
            if (parsedSession != null) {
                if (parsedSession.userAgent.isNotBlank()) {
                    cachedUserAgent.set(parsedSession.userAgent)
                }
                applyRawCookieStringToAllDomains(parsedSession.cookieHeader)
                seedDefaultCookies()
                _accountSession.value = parsedSession
                return
            }

            val savedCookies = prefs.getString(KEY_COOKIE_HEADER, null).orEmpty()
            if (savedCookies.isNotBlank()) {
                applyRawCookieStringToAllDomains(savedCookies)
                seedDefaultCookies()
                val snapshot = mergeAuthCookieSnapshots()
                val memberId = snapshot["ipb_member_id"].orEmpty().trim()
                val passHash = snapshot["ipb_pass_hash"].orEmpty().trim()
                if (isValidAuthCookieValue("ipb_member_id", memberId) &&
                    isValidAuthCookieValue("ipb_pass_hash", passHash)
                ) {
                    _accountSession.value = EKentaiAccountSession(
                        isLoggedIn = true,
                        username = _accountSession.value.username.ifBlank { "Member #$memberId" },
                        memberId = memberId,
                        cookieHeader = buildEssentialCookieHeader(),
                        userAgent = effectiveUserAgent(),
                        updatedAtMs = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    fun restoreAccountSession(
        session: EKentaiAccountSession,
        context: Context? = appContextRef.get()
    ): Boolean {
        if (!session.isLoggedIn || session.cookieHeader.isBlank() || session.memberId.isBlank()) {
            return false
        }
        if (session.userAgent.isNotBlank()) {
            cachedUserAgent.set(session.userAgent)
        }
        applyRawCookieStringToAllDomains(session.cookieHeader)
        seedDefaultCookies()
        val parsed = parseCookieInput(session.cookieHeader)
        if (parsed.isNotEmpty()) {
            syncCookiesToAndroidCookieManager(parsed)
        }
        val normalizedSession = session.copy(
            cookieHeader = buildEssentialCookieHeader().ifBlank { session.cookieHeader },
            userAgent = session.userAgent.ifBlank { effectiveUserAgent() }
        )
        persistAccountSession(normalizedSession, context)
        clearMemoryCaches()
        return hasValidAuthCookies()
    }

    fun exportAccountSessionJson(context: Context? = appContextRef.get()): String {
        context?.let { appContextRef.compareAndSet(null, it.applicationContext) }
        val current = _accountSession.value
        if (current.isLoggedIn) {
            val compact = current.toCompactJson()
            if (compact.isNotBlank()) return compact
        }
        if (hasValidAuthCookies()) {
            val snapshot = mergeAuthCookieSnapshots()
            val memberId = snapshot["ipb_member_id"].orEmpty().trim()
            val built = EKentaiAccountSession(
                isLoggedIn = true,
                username = current.username.ifBlank { "Member #$memberId" },
                memberId = memberId,
                cookieHeader = buildEssentialCookieHeader(),
                userAgent = effectiveUserAgent(),
                updatedAtMs = System.currentTimeMillis()
            )
            persistAccountSession(built, context)
            return built.toCompactJson()
        }
        return ""
    }

    fun logoutAccount(context: Context? = appContextRef.get()) {
        NetworkClient.clearCookiesForDomains("e-hentai.org", "forums.e-hentai.org", "exhentai.org")
        runCatching {
            val cm = CookieManager.getInstance()
            val domains = listOf("https://e-hentai.org", "https://forums.e-hentai.org", "https://exhentai.org")
            domains.forEach { d ->
                val raw = cm.getCookie(d).orEmpty()
                raw.split(";").forEach { pair ->
                    val name = pair.substringBefore("=").trim()
                    if (name.isNotEmpty()) {
                        cm.setCookie(d, "$name=; Max-Age=0; Path=/")
                    }
                }
            }
            cm.flush()
        }
        (context ?: appContextRef.get())?.let { ctx ->
            runCatching {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_COOKIE_HEADER)
                    .remove(KEY_ACCOUNT_SESSION)
                    .apply()
            }
        }
        _accountSession.value = EKentaiAccountSession()
        clearMemoryCaches()
        seedDefaultCookies()
    }

    fun saveWebViewSession(
        url: String?,
        userAgent: String?,
        context: Context? = appContextRef.get()
    ): Boolean {
        val cleanUa = sanitizeWebViewUserAgent(userAgent)
        if (!cleanUa.isNullOrBlank()) {
            cachedUserAgent.set(cleanUa)
        }
        val collectedCookies = LinkedHashMap<String, String>()
        val rawCookiesBuilder = StringBuilder()
        runCatching {
            val cm = CookieManager.getInstance()
            cm.flush()
            val urlsToCheck = listOfNotNull(
                url?.takeIf { it.startsWith("http") },
                FORUMS_URL,
                "$FORUMS_URL/",
                BASE_URL,
                "$BASE_URL/",
                "https://exhentai.org",
                "https://exhentai.org/"
            ).distinct()
            urlsToCheck.forEach { target ->
                val raw = cm.getCookie(target).orEmpty()
                if (raw.isNotBlank()) {
                    if (rawCookiesBuilder.isNotEmpty()) rawCookiesBuilder.append("; ")
                    rawCookiesBuilder.append(raw)
                    val parsedFromTarget = parseCookieInput(raw)
                    parsedFromTarget.forEach { (name, value) ->
                        if (isValidAuthCookieValue(name, value)) {
                            collectedCookies[name] = value
                        }
                    }
                }
            }
        }
        val rawCookies = rawCookiesBuilder.toString()
        if (collectedCookies.isNotEmpty()) {
            // Clear stale subdomain/guest auth cookies (e.g. ipb_member_id=0) before mirroring valid cookies
            if (isValidAuthCookieValue("ipb_member_id", collectedCookies["ipb_member_id"]) &&
                isValidAuthCookieValue("ipb_pass_hash", collectedCookies["ipb_pass_hash"])
            ) {
                NetworkClient.clearCookiesForDomains("e-hentai.org", "forums.e-hentai.org", "exhentai.org")
            }
            mirrorAuthCookiesAcrossDomains(collectedCookies)
        } else {
            seedDefaultCookies()
        }

        val merged = mergeAuthCookieSnapshots()
        val memberId = (collectedCookies["ipb_member_id"] ?: merged["ipb_member_id"]).orEmpty().trim()
        val passHash = (collectedCookies["ipb_pass_hash"] ?: merged["ipb_pass_hash"]).orEmpty().trim()
        val effectiveCtx = context ?: appContextRef.get()

        if (isValidAuthCookieValue("ipb_member_id", memberId) &&
            isValidAuthCookieValue("ipb_pass_hash", passHash)
        ) {
            val existingSession = _accountSession.value
            val existingName = existingSession.username
                .takeIf { existingSession.memberId == memberId && it.isNotBlank() && !it.startsWith("Member #") }
                .orEmpty()
            val session = EKentaiAccountSession(
                isLoggedIn = true,
                username = existingName.ifBlank { "Member #$memberId" },
                memberId = memberId,
                cookieHeader = buildEssentialCookieHeader(),
                userAgent = cleanUa ?: effectiveUserAgent(),
                updatedAtMs = System.currentTimeMillis()
            )
            persistAccountSession(session, effectiveCtx)
            clearMemoryCaches()
            return true
        } else {
            effectiveCtx?.let { ctx ->
                runCatching {
                    val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    prefs.edit().apply {
                        if (!cleanUa.isNullOrBlank()) putString(KEY_USER_AGENT, cleanUa)
                        if (rawCookies.isNotBlank()) putString(KEY_COOKIE_HEADER, rawCookies)
                    }.apply()
                }
            }
            clearMemoryCaches()
            return false
        }
    }

    internal fun parseCookieInput(rawCookies: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val cleaned = rawCookies
            .trim()
            .removePrefix("Cookie:")
            .removePrefix("cookie:")
            .trim()
        if (cleaned.isEmpty()) return result

        val tokens = cleaned.split(';', '\n', '\r')
        for (token in tokens) {
            val trimmed = token.trim()
            if (trimmed.isEmpty()) continue
            val sepIdx = when {
                trimmed.contains('=') -> trimmed.indexOf('=')
                trimmed.contains(':') -> trimmed.indexOf(':')
                else -> -1
            }
            if (sepIdx <= 0) continue
            val name = trimmed.substring(0, sepIdx).trim()
            val value = trimmed.substring(sepIdx + 1)
                .trim()
                .removeSurrounding("\"")
                .removeSurrounding("'")
            if (name.isNotEmpty() && value.isNotEmpty()) {
                result[name] = value
            }
        }
        return result
    }

    private fun applyRawCookieStringToAllDomains(rawCookies: String) {
        val parsed = parseCookieInput(rawCookies)
        if (parsed.isNotEmpty()) {
            mirrorAuthCookiesAcrossDomains(parsed)
        }
    }

    suspend fun loginWithCookies(
        rawCookieInput: String,
        context: Context? = appContextRef.get()
    ): EKentaiAccountSession = withContext(Dispatchers.IO) {
        context?.let { initialize(it) } ?: seedDefaultCookies()
        val parsed = parseCookieInput(rawCookieInput)
        val memberId = parsed["ipb_member_id"].orEmpty().trim()
        val passHash = parsed["ipb_pass_hash"].orEmpty().trim()

        if (!isValidAuthCookieValue("ipb_member_id", memberId)) {
            throw EKentaiAuthException(
                "Missing or invalid ipb_member_id cookie. Paste cookies from e-hentai.org or enter ipb_member_id and ipb_pass_hash."
            )
        }
        if (!isValidAuthCookieValue("ipb_pass_hash", passHash) || passHash.length < 6) {
            throw EKentaiAuthException(
                "Missing or invalid ipb_pass_hash cookie."
            )
        }

        val normalizedCookies = LinkedHashMap<String, String>()
        parsed.forEach { (k, v) ->
            if (isValidAuthCookieValue(k, v)) {
                normalizedCookies[k] = v
            }
        }
        normalizedCookies["ipb_member_id"] = memberId
        normalizedCookies["ipb_pass_hash"] = passHash

        NetworkClient.clearCookiesForDomains("e-hentai.org", "forums.e-hentai.org", "exhentai.org")
        mirrorAuthCookiesAcrossDomains(normalizedCookies)
        syncCookiesToAndroidCookieManager(normalizedCookies)

        val resolvedUsername = verifyAndResolveUsername(memberId = memberId, rejectIfLoggedOut = true)
            .ifBlank { "Member #$memberId" }

        val session = EKentaiAccountSession(
            isLoggedIn = true,
            username = resolvedUsername,
            memberId = memberId,
            cookieHeader = buildEssentialCookieHeader(),
            userAgent = effectiveUserAgent(),
            updatedAtMs = System.currentTimeMillis()
        )
        persistAccountSession(session, context ?: appContextRef.get())
        clearMemoryCaches()
        session
    }

    suspend fun loginWithCookieFields(
        memberId: String,
        passHash: String,
        igneous: String = "",
        sk: String = "",
        context: Context? = appContextRef.get()
    ): EKentaiAccountSession {
        val parts = mutableListOf(
            "ipb_member_id=${memberId.trim()}",
            "ipb_pass_hash=${passHash.trim()}"
        )
        if (igneous.isNotBlank()) parts += "igneous=${igneous.trim()}"
        if (sk.isNotBlank()) parts += "sk=${sk.trim()}"
        return loginWithCookies(parts.joinToString("; "), context)
    }

    suspend fun refreshSessionUsernameIfNeeded(
        context: Context? = appContextRef.get()
    ): EKentaiAccountSession = withContext(Dispatchers.IO) {
        val current = _accountSession.value
        if (!current.isLoggedIn || current.memberId.isBlank()) return@withContext current
        if (current.username.isNotBlank() && !current.username.startsWith("Member #")) {
            return@withContext current
        }
        val resolved = runCatching {
            verifyAndResolveUsername(memberId = current.memberId, rejectIfLoggedOut = false)
        }.getOrDefault("")
        if (resolved.isNotBlank() && resolved != current.username) {
            val updated = current.copy(
                username = resolved,
                cookieHeader = buildEssentialCookieHeader().ifBlank { current.cookieHeader },
                updatedAtMs = System.currentTimeMillis()
            )
            persistAccountSession(updated, context ?: appContextRef.get())
            updated
        } else {
            current
        }
    }

    private suspend fun verifyAndResolveUsername(
        memberId: String,
        rejectIfLoggedOut: Boolean
    ): String {
        val homeResult = runCatching { executeGet("$BASE_URL/home.php", forceRefresh = true) }
        val homeHtml = homeResult.getOrNull().orEmpty()
        if (homeHtml.isNotBlank()) {
            if (rejectIfLoggedOut && isExplicitlyLoggedOutHtml(homeHtml)) {
                NetworkClient.clearCookiesForDomains("e-hentai.org", "forums.e-hentai.org", "exhentai.org")
                seedDefaultCookies()
                throw EKentaiAuthException("These E-Hentai cookies are invalid or expired.")
            }
            extractLoggedInUsername(homeHtml)?.let { return it }
        }

        val forumResult = runCatching {
            executeGet("$FORUMS_URL/index.php?showuser=$memberId", forceRefresh = true)
        }
        val forumHtml = forumResult.getOrNull().orEmpty()
        if (forumHtml.isNotBlank()) {
            if (rejectIfLoggedOut && isExplicitlyLoggedOutHtml(forumHtml) && homeHtml.isBlank()) {
                NetworkClient.clearCookiesForDomains("e-hentai.org", "forums.e-hentai.org", "exhentai.org")
                seedDefaultCookies()
                throw EKentaiAuthException("These E-Hentai cookies are invalid or expired.")
            }
            extractLoggedInUsername(forumHtml)?.let { return it }
        }

        return ""
    }

    private fun isExplicitlyLoggedOutHtml(html: String): Boolean {
        if (html.isBlank()) return false
        return html.contains("You must be logged in", ignoreCase = true) ||
            html.contains("This page requires you to log on", ignoreCase = true) ||
            html.contains("You are not logged in", ignoreCase = true) ||
            (html.contains("name=\"UserName\"", ignoreCase = true) && html.contains("name=\"PassWord\"", ignoreCase = true))
    }

    suspend fun loginWithCredentials(
        username: String,
        password: String,
        context: Context? = appContextRef.get()
    ): EKentaiAccountSession = withContext(Dispatchers.IO) {
        val cleanUsername = username.trim()
        if (cleanUsername.isEmpty()) {
            throw EKentaiAuthException("Please enter your E-Hentai username.")
        }
        if (password.isEmpty()) {
            throw EKentaiAuthException("Please enter your E-Hentai password.")
        }
        context?.let { initialize(it) } ?: seedDefaultCookies()
        // Clear any stale guest/expired cookies before starting a fresh login attempt
        NetworkClient.clearCookiesForDomains("e-hentai.org", "forums.e-hentai.org", "exhentai.org")
        seedDefaultCookies()

        var parsedFormFields = emptyMap<String, String>()
        var parsedActionUrl = LOGIN_SUBMIT_URL

        // Step 1: Try loading the login page to pick up dynamic form tokens (like `s` or `action`)
        // and detect Cloudflare interstitials early. If the page only contains passive script references
        // while still rendering the UserName/PassWord form, proceed with JHenTai-style POST submission.
        val loginPageFetch = runCatching {
            val req = Request.Builder()
                .url(LOGIN_PAGE_URL)
                .header("User-Agent", effectiveUserAgent())
                .header("Referer", "$FORUMS_URL/index.php")
                .get()
                .build()
            NetworkClient.okHttpClient.newCall(req).await().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        loginPageFetch.onFailure { ce ->
            if (ce is CancellationException) throw ce
            throw EKentaiAuthException(ce.message ?: "Unable to reach E-Hentai login page.")
        }

        val (pageCode, loginPageHtml) = loginPageFetch.getOrThrow()
        if (pageCode == 403 || pageCode == 503 || isCloudflareInterstitialHtml(loginPageHtml)) {
            throw EKentaiAuthException(
                "E-Hentai requires browser verification (HTTP $pageCode). Use Web Browser or Cookie sign-in.",
                requiresBrowserFallback = true
            )
        }

        val hasLoginForm = loginPageHtml.contains("name=\"UserName\"", ignoreCase = true) ||
            loginPageHtml.contains("name='UserName'", ignoreCase = true)
        if (!hasLoginForm && isChallengeOrLoginCaptchaHtml(loginPageHtml)) {
            throw EKentaiAuthException(
                "E-Hentai requested a CAPTCHA or browser check. Tap Open Website to continue.",
                requiresBrowserFallback = true
            )
        }
        if (hasLoginForm && hasActiveFormCaptchaWidget(loginPageHtml)) {
            throw EKentaiAuthException(
                "E-Hentai login requires solving a CAPTCHA. Use Web Browser or Cookie sign-in.",
                requiresBrowserFallback = true
            )
        }

        parsedFormFields = parseLoginFormFields(loginPageHtml)
        parsedActionUrl = parseLoginFormAction(loginPageHtml) ?: LOGIN_SUBMIT_URL

        // Build IP.Board login payload matching JHenTai's requestLogin
        val formFields = LinkedHashMap<String, String>()
        formFields.putAll(parsedFormFields)
        formFields["referer"] = parsedFormFields["referer"]?.takeIf { it.isNotBlank() }
            ?: "$FORUMS_URL/index.php"
        formFields["b"] = parsedFormFields["b"] ?: ""
        formFields["bt"] = parsedFormFields["bt"] ?: ""
        formFields["UserName"] = cleanUsername
        formFields["PassWord"] = password
        formFields["CookieDate"] = "1"
        formFields["Privacy"] = parsedFormFields["Privacy"]?.takeIf { it.isNotBlank() } ?: "1"

        val formBuilder = FormBody.Builder()
        formFields.forEach { (k, v) -> formBuilder.add(k, v) }

        val responseCookies = LinkedHashMap<String, String>()
        val submitHtml = try {
            val req = Request.Builder()
                .url(parsedActionUrl)
                .header("User-Agent", effectiveUserAgent())
                .header("Origin", FORUMS_URL)
                .header("Referer", LOGIN_PAGE_URL)
                .post(formBuilder.build())
                .build()
            NetworkClient.okHttpClient.newCall(req).await().use { resp ->
                collectSetCookiesFromChain(resp, responseCookies)
                val body = resp.body?.string().orEmpty()
                if ((resp.code == 403 || resp.code == 503) &&
                    !isValidAuthCookieValue("ipb_member_id", responseCookies["ipb_member_id"])
                ) {
                    throw EKentaiAuthException(
                        "E-Hentai requires browser verification (HTTP ${resp.code}). Use Web Browser or Cookie sign-in.",
                        requiresBrowserFallback = true
                    )
                }
                body
            }
        } catch (e: EKentaiAuthException) {
            throw e
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            throw EKentaiAuthException(e.message ?: "Login request failed.")
        }

        val snapshot = LinkedHashMap<String, String>().apply {
            putAll(mergeAuthCookieSnapshots())
            responseCookies.forEach { (k, v) ->
                if (isValidAuthCookieValue(k, v)) put(k, v)
            }
        }
        val memberId = snapshot["ipb_member_id"].orEmpty().trim()
        val passHash = snapshot["ipb_pass_hash"].orEmpty().trim()

        if (!isValidAuthCookieValue("ipb_member_id", memberId) ||
            !isValidAuthCookieValue("ipb_pass_hash", passHash)
        ) {
            val extractedErr = extractLoginError(submitHtml)
            val isCaptchaOrCf = isCloudflareInterstitialHtml(submitHtml) ||
                hasActiveFormCaptchaWidget(submitHtml) ||
                isChallengeOrLoginCaptchaHtml(submitHtml)
            if (isCaptchaOrCf && extractedErr == null) {
                throw EKentaiAuthException(
                    "E-Hentai requested CAPTCHA or browser verification. Tap Open Website or sign in with Cookies.",
                    requiresBrowserFallback = true
                )
            }
            throw EKentaiAuthException(
                extractedErr ?: "Sign in failed. Check your username/password, or use Web Browser / Cookie sign-in.",
                requiresBrowserFallback = extractedErr == null || isCaptchaOrCf
            )
        }

        mirrorAuthCookiesAcrossDomains(snapshot)
        syncCookiesToAndroidCookieManager(snapshot)

        var resolvedUsername = extractLoggedInUsername(submitHtml).orEmpty()
        if (resolvedUsername.isBlank()) {
            resolvedUsername = runCatching {
                verifyAndResolveUsername(memberId = memberId, rejectIfLoggedOut = false)
            }.getOrDefault("")
        }
        if (resolvedUsername.isBlank()) {
            resolvedUsername = cleanUsername
        }

        val session = EKentaiAccountSession(
            isLoggedIn = true,
            username = resolvedUsername,
            memberId = memberId,
            cookieHeader = buildEssentialCookieHeader(),
            userAgent = effectiveUserAgent(),
            updatedAtMs = System.currentTimeMillis()
        )
        persistAccountSession(session, context ?: appContextRef.get())
        clearMemoryCaches()
        session
    }

    private fun collectSetCookiesFromChain(
        response: okhttp3.Response,
        out: MutableMap<String, String>
    ) {
        var curr: okhttp3.Response? = response
        val chain = mutableListOf<okhttp3.Response>()
        while (curr != null) {
            chain.add(curr)
            curr = curr.priorResponse
        }
        // Apply from oldest hop to newest hop
        for (hop in chain.asReversed()) {
            val url = hop.request.url
            val parsed = okhttp3.Cookie.parseAll(url, hop.headers)
            for (c in parsed) {
                if (isValidAuthCookieValue(c.name, c.value)) {
                    out[c.name] = c.value
                } else if (c.name.equals("ipb_member_id", true) && c.value == "0") {
                    out.remove("ipb_member_id")
                }
            }
        }
    }

    private fun isCloudflareInterstitialHtml(html: String): Boolean {
        if (html.isBlank()) return false
        return html.contains("Just a moment...", ignoreCase = true) ||
            html.contains("Checking your browser", ignoreCase = true) ||
            html.contains("challenge-platform", ignoreCase = true) ||
            html.contains("cf-browser-verification", ignoreCase = true)
    }

    private fun hasActiveFormCaptchaWidget(html: String): Boolean {
        if (html.isBlank()) return false
        val doc = Jsoup.parse(html, FORUMS_URL)
        val loginForm = doc.select("form").firstOrNull { form ->
            form.attr("action").contains("Login", ignoreCase = true) ||
                form.selectFirst("input[name=UserName]") != null
        } ?: return false
        return loginForm.selectFirst(
            ".g-recaptcha, .h-captcha, .cf-turnstile, iframe[src*=turnstile], iframe[src*=recaptcha], iframe[src*=hcaptcha]"
        ) != null
    }

    internal fun isChallengeOrLoginCaptchaHtml(html: String): Boolean {
        if (html.isBlank()) return false
        return html.contains("cf-turnstile", ignoreCase = true) ||
            html.contains("Just a moment...", ignoreCase = true) ||
            html.contains("Checking your browser", ignoreCase = true) ||
            html.contains("challenge-platform", ignoreCase = true) ||
            html.contains("g-recaptcha", ignoreCase = true) ||
            html.contains("h-captcha", ignoreCase = true) ||
            html.contains("hcaptcha", ignoreCase = true) ||
            html.contains("solve the captcha", ignoreCase = true) ||
            html.contains("security check", ignoreCase = true)
    }

    internal fun parseLoginFormAction(html: String): String? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, FORUMS_URL)
        val loginForm = doc.select("form").firstOrNull { form ->
            form.attr("action").contains("Login", ignoreCase = true) ||
                form.selectFirst("input[name=UserName]") != null
        } ?: return null
        val rawAction = loginForm.absUrl("action").ifBlank { loginForm.attr("action").trim() }
        return rawAction.takeIf { it.startsWith("https://forums.e-hentai.org") && it.contains("Login", ignoreCase = true) }
    }

    internal fun parseLoginFormFields(html: String): Map<String, String> {
        if (html.isBlank()) return emptyMap()
        val doc = Jsoup.parse(html, FORUMS_URL)
        val result = LinkedHashMap<String, String>()
        val loginForm = doc.select("form").firstOrNull { form ->
            form.attr("action").contains("Login", ignoreCase = true) ||
                form.selectFirst("input[name=UserName]") != null
        } ?: doc.selectFirst("form")
        loginForm?.select("input[type=hidden]")?.forEach { input ->
            val name = input.attr("name").trim()
            if (name.isNotEmpty()) {
                result[name] = input.attr("value")
            }
        }
        loginForm?.selectFirst("input[type=submit][name]")?.let { submitBtn ->
            val name = submitBtn.attr("name").trim()
            val value = submitBtn.attr("value").trim()
            if (name.isNotEmpty() && value.isNotEmpty()) {
                result.putIfAbsent(name, value)
            }
        }
        return result
    }

    internal fun extractLoginError(html: String): String? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, FORUMS_URL)
        val selectors = listOf(
            "div.errorwrap p",
            "div.errorwrap",
            ".borderwrap .postcolor",
            ".error",
            "td.row1 span[style*=red]"
        )
        for (sel in selectors) {
            val text = doc.selectFirst(sel)?.text()?.trim().orEmpty()
            if (text.isNotBlank() &&
                !text.equals("Error", ignoreCase = true) &&
                !text.contains("You are now logged in", ignoreCase = true)
            ) {
                return text
            }
        }
        val bodyText = doc.body()?.text().orEmpty()
        val knownPhrases = listOf(
            "Username or password incorrect",
            "Could not find a member with that name",
            "You did not enter a password",
            "Too many failed login attempts",
            "Your account has been temporarily locked",
            "The security code you entered was incorrect"
        )
        return knownPhrases.firstOrNull { bodyText.contains(it, ignoreCase = true) }
    }

    internal fun extractLoggedInUsername(html: String): String? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, BASE_URL)
        val userLinksText = doc.selectFirst(
            "#userlinks a[href*='showuser='], .homeuser a, #profilename"
        )?.text()?.trim()
        if (!userLinksText.isNullOrBlank()) return userLinksText
        val fullText = doc.text()
        val match = Regex("""Logged in as:\s*([^\(\n\r\[]+)""", RegexOption.IGNORE_CASE).find(fullText)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun sanitizeWebViewUserAgent(ua: String?): String? {
        val raw = ua?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return raw
            .replace("; wv)", ")")
            .replace("; wv;", ";")
            .replace("Version/4.0 ", "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    fun effectiveUserAgent(): String {
        return cachedUserAgent.get()?.takeIf { it.isNotBlank() } ?: NetworkClient.DEFAULT_BROWSER_UA
    }

    fun normalizeGalleryKey(gid: String, token: String): String {
        return "${gid.trim()}_${token.trim()}"
    }

    fun normalizeGalleryKey(item: EKentaiGalleryItem): String {
        return normalizeGalleryKey(item.gid, item.token)
    }

    fun extractGidAndToken(galleryUrl: String): Pair<String, String>? {
        val match = Regex("""/g/(\d+)/([0-9a-fA-F]+)""").find(galleryUrl) ?: return null
        return match.groupValues[1] to match.groupValues[2]
    }

    fun buildGalleryUrl(gid: String, token: String, thumbPage: Int = 0): String {
        val cleanGid = gid.trim()
        val cleanToken = token.trim()
        return if (thumbPage <= 0) {
            "$BASE_URL/g/$cleanGid/$cleanToken/"
        } else {
            "$BASE_URL/g/$cleanGid/$cleanToken/?p=$thumbPage"
        }
    }

    fun buildFeedUrl(
        mode: EKentaiFeedMode = EKentaiFeedMode.LATEST,
        query: String = "",
        filter: EKentaiFilterState = EKentaiFilterState(),
        toplistRange: EKentaiToplistRange = EKentaiToplistRange.YESTERDAY,
        pageIndex: Int = 0,
        nextCursor: String? = null
    ): String {
        val cleanQuery = query.trim()
        val fCats = filter.computeExcludedFCatsMask()

        return when (mode) {
            EKentaiFeedMode.LATEST -> {
                if (cleanQuery.isEmpty() && filter.isDefault) {
                    if (!nextCursor.isNullOrBlank()) {
                        "$BASE_URL/?q=1369&next=${encodeParam(nextCursor)}"
                    } else {
                        DEFAULT_FRONT_URL
                    }
                } else {
                    val params = mutableListOf<String>()
                    if (cleanQuery.isNotEmpty()) {
                        params += "f_search=${encodeParam(cleanQuery)}"
                    } else {
                        params += "q=1369"
                    }
                    appendFilterQueryParams(params, filter, fCats)
                    if (!nextCursor.isNullOrBlank()) {
                        params += "next=${encodeParam(nextCursor)}"
                    }
                    "$BASE_URL/?${params.joinToString("&")}"
                }
            }

            EKentaiFeedMode.POPULAR -> {
                val params = mutableListOf<String>()
                if (fCats > 0) params += "f_cats=$fCats"
                if (cleanQuery.isNotEmpty()) params += "f_search=${encodeParam(cleanQuery)}"
                if (pageIndex > 0) params += "p=$pageIndex"
                if (params.isEmpty()) "$BASE_URL/popular" else "$BASE_URL/popular?${params.joinToString("&")}"
            }

            EKentaiFeedMode.TOPLIST -> {
                val params = mutableListOf("tl=${toplistRange.tlParam}")
                if (pageIndex > 0) params += "p=$pageIndex"
                "$BASE_URL/toplist.php?${params.joinToString("&")}"
            }

            EKentaiFeedMode.WATCHED -> {
                val params = mutableListOf<String>()
                if (cleanQuery.isNotEmpty()) params += "f_search=${encodeParam(cleanQuery)}"
                appendFilterQueryParams(params, filter, fCats)
                if (!nextCursor.isNullOrBlank()) params += "next=${encodeParam(nextCursor)}"
                if (params.isEmpty()) "$BASE_URL/watched" else "$BASE_URL/watched?${params.joinToString("&")}"
            }
        }
    }

    private fun appendFilterQueryParams(
        params: MutableList<String>,
        filter: EKentaiFilterState,
        fCats: Int
    ) {
        if (fCats > 0) {
            params += "f_cats=$fCats"
        }
        if (filter.minRating in 2..5) {
            params += "f_sr=on"
            params += "f_srdd=${filter.minRating}"
        }
        if (filter.minPages != null || filter.maxPages != null) {
            params += "f_sp=on"
            filter.minPages?.let { params += "f_spf=$it" }
            filter.maxPages?.let { params += "f_spt=$it" }
        }
        if (filter.includeExpunged) params += "f_sh=on"
        if (filter.onlyTorrents) params += "f_sto=on"
        if (filter.disableLangFilter) params += "f_sfl=on"
        if (filter.disableUploaderFilter) params += "f_sfu=on"
        if (filter.disableTagFilter) params += "f_sft=on"
    }

    private fun encodeParam(value: String): String {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    }

    fun isVerificationRequiredError(message: String?): Boolean {
        val msg = message.orEmpty()
        return msg.contains("cloudflare", ignoreCase = true) ||
            msg.contains("challenge", ignoreCase = true) ||
            msg.contains("login", ignoreCase = true) ||
            msg.contains("logged in", ignoreCase = true) ||
            msg.contains("sign in", ignoreCase = true) ||
            msg.contains("403", ignoreCase = true) ||
            msg.contains("503", ignoreCase = true) ||
            msg.contains("verify", ignoreCase = true) ||
            msg.contains("captcha", ignoreCase = true) ||
            msg.contains("browser", ignoreCase = true) ||
            msg.contains("warning", ignoreCase = true)
    }

    fun isBrowserFallbackRequired(throwable: Throwable?): Boolean {
        if (throwable is EKentaiAuthException) return throwable.requiresBrowserFallback
        val msg = throwable?.message.orEmpty()
        return msg.contains("cloudflare", ignoreCase = true) ||
            msg.contains("challenge", ignoreCase = true) ||
            msg.contains("captcha", ignoreCase = true) ||
            msg.contains("403", ignoreCase = true) ||
            msg.contains("503", ignoreCase = true) ||
            msg.contains("browser", ignoreCase = true) ||
            msg.contains("warning", ignoreCase = true)
    }

    fun isChallengeOrWarningHtml(html: String): Boolean {
        if (html.isBlank()) return true
        val hasChallengeMarker = html.contains("cf-turnstile", ignoreCase = true) ||
            html.contains("Just a moment...", ignoreCase = true) ||
            html.contains("Checking your browser", ignoreCase = true) ||
            html.contains("challenge-platform", ignoreCase = true)
        if (hasChallengeMarker) return true
        val hasContentWarning = html.contains("Content Warning", ignoreCase = true) &&
            html.contains("Never Warn", ignoreCase = true) &&
            !html.contains("id=\"gd1\"", ignoreCase = true) &&
            !html.contains("class=\"itg", ignoreCase = true)
        return hasContentWarning
    }

    suspend fun getFeedPage(
        mode: EKentaiFeedMode = EKentaiFeedMode.LATEST,
        query: String = "",
        filter: EKentaiFilterState = EKentaiFilterState(),
        toplistRange: EKentaiToplistRange = EKentaiToplistRange.YESTERDAY,
        pageIndex: Int = 0,
        nextPageUrlOverride: String? = null,
        nextCursor: String? = null,
        forceRefresh: Boolean = false,
        context: Context? = null
    ): EKentaiFeedPage {
        context?.let { initialize(it) } ?: seedDefaultCookies()

        val targetUrl = nextPageUrlOverride?.takeIf { it.startsWith("http") } ?: buildFeedUrl(
            mode = mode,
            query = query,
            filter = filter,
            toplistRange = toplistRange,
            pageIndex = pageIndex,
            nextCursor = nextCursor
        )
        val cacheKey = "${mode.name}|$targetUrl"

        if (!forceRefresh) {
            feedCache.get(cacheKey)?.let { return it }
        }

        return coalesceInFlight(inFlightFeeds, cacheKey) {
            val html = fetchHtmlWithWarningBypass(targetUrl, forceRefresh = forceRefresh)
            val parsed = parseFeedHtml(html, currentPageNumber = pageIndex, requestedUrl = targetUrl)
            if (parsed.items.isNotEmpty() || mode != EKentaiFeedMode.WATCHED) {
                feedCache.put(cacheKey, parsed)
            }
            parsed
        }
    }

    fun buildFavoritesUrl(
        favCat: Int? = null,
        query: String = "",
        sortMode: EKentaiFavoritesSortMode = EKentaiFavoritesSortMode.FAVORITED_TIME,
        nextCursor: String? = null
    ): String {
        val params = mutableListOf<String>()
        if (favCat != null && favCat in 0..9) {
            params += "favcat=$favCat"
        } else {
            params += "favcat=all"
        }
        val cleanQuery = query.trim()
        if (cleanQuery.isNotEmpty()) {
            params += "f_search=${encodeParam(cleanQuery)}"
        }
        params += "inline_set=${sortMode.inlineSetParam}"
        if (!nextCursor.isNullOrBlank()) {
            params += "next=${encodeParam(nextCursor)}"
        }
        return if (params.isEmpty()) FAVORITES_URL else "$FAVORITES_URL?${params.joinToString("&")}"
    }

    suspend fun getFavoritesPage(
        favCat: Int? = null,
        query: String = "",
        sortMode: EKentaiFavoritesSortMode = EKentaiFavoritesSortMode.FAVORITED_TIME,
        nextPageUrlOverride: String? = null,
        pageNumber: Int = 0,
        forceRefresh: Boolean = false,
        context: Context? = null
    ): EKentaiFavoritesPage {
        context?.let { initialize(it) } ?: seedDefaultCookies()
        if (!hasValidAuthCookies()) {
            throw EKentaiAuthException(
                "Sign in to your E-Hentai account to view and manage Favorites.",
                requiresBrowserFallback = false
            )
        }

        val targetUrl = nextPageUrlOverride?.takeIf { it.startsWith("http") } ?: buildFavoritesUrl(
            favCat = favCat,
            query = query,
            sortMode = sortMode
        )
        val cacheKey = "fav|$targetUrl"

        if (!forceRefresh) {
            favoritesCache.get(cacheKey)?.let { return it }
        }

        return coalesceInFlight(inFlightFavorites, cacheKey) {
            val html = fetchHtmlWithWarningBypass(targetUrl, forceRefresh = forceRefresh)
            if (html.contains("This page requires you to log on", ignoreCase = true) ||
                html.contains("You must be logged in", ignoreCase = true) ||
                (html.contains("act=Login", ignoreCase = true) && !html.contains("favorites.php", ignoreCase = true))
            ) {
                throw EKentaiAuthException(
                    "Your E-Hentai session expired. Please sign in again.",
                    requiresBrowserFallback = false
                )
            }
            val parsed = parseFavoritesHtml(html, currentPageNumber = pageNumber)
            favoritesCache.put(cacheKey, parsed)
            parsed
        }
    }

    suspend fun getFavoritePopupState(
        gid: String,
        token: String,
        context: Context? = null
    ): EKentaiFavoritePopupState = withContext(Dispatchers.IO) {
        context?.let { initialize(it) } ?: seedDefaultCookies()
        if (!hasValidAuthCookies()) {
            throw EKentaiAuthException(
                "Sign in to your E-Hentai account to manage Favorites.",
                requiresBrowserFallback = false
            )
        }
        val cleanGid = gid.trim()
        val cleanToken = token.trim()
        val popupUrl = "$BASE_URL/gallerypopups.php?gid=$cleanGid&t=$cleanToken&act=addfav"
        val html = fetchHtmlWithWarningBypass(popupUrl, forceRefresh = true)
        if (html.contains("You must be logged in", ignoreCase = true) ||
            html.contains("This page requires you to log on", ignoreCase = true)
        ) {
            throw EKentaiAuthException(
                "Your E-Hentai session expired. Please sign in again.",
                requiresBrowserFallback = false
            )
        }
        parseFavoritePopupHtml(html, cleanGid, cleanToken)
    }

    suspend fun saveGalleryFavorite(
        gid: String,
        token: String,
        favCat: Int,
        note: String = "",
        isUpdate: Boolean = false,
        context: Context? = null
    ): Unit = withContext(Dispatchers.IO) {
        context?.let { initialize(it) } ?: seedDefaultCookies()
        if (!hasValidAuthCookies()) {
            throw EKentaiAuthException(
                "Sign in to your E-Hentai account to save Favorites.",
                requiresBrowserFallback = false
            )
        }
        val cleanGid = gid.trim()
        val cleanToken = token.trim()
        val safeCat = favCat.coerceIn(0, 9)
        val safeNote = note.trim().take(200)
        val popupUrl = "$BASE_URL/gallerypopups.php?gid=$cleanGid&t=$cleanToken&act=addfav"
        val body = FormBody.Builder()
            .add("favcat", safeCat.toString())
            .add("favnote", safeNote)
            .add("update", "1")
            .add("apply", if (isUpdate) "Apply Changes" else "Add to Favorites")
            .build()

        val req = Request.Builder()
            .url(popupUrl)
            .header("User-Agent", effectiveUserAgent())
            .header("Origin", BASE_URL)
            .header("Referer", popupUrl)
            .post(body)
            .build()

        NetworkClient.okHttpClient.newCall(req).await().use { resp ->
            val respBody = resp.body?.string().orEmpty()
            if (resp.code == 403 || resp.code == 503 || isChallengeOrWarningHtml(respBody)) {
                throw EKentaiAuthException(
                    "E-Hentai verification required while saving favorite.",
                    requiresBrowserFallback = true
                )
            }
            if (respBody.contains("You must be logged in", ignoreCase = true) ||
                respBody.contains("This page requires you to log on", ignoreCase = true)
            ) {
                throw EKentaiAuthException(
                    "Your E-Hentai session expired. Please sign in again.",
                    requiresBrowserFallback = false
                )
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("Failed to save favorite (HTTP ${resp.code})")
            }
        }
        favoritesCache.clear()
        detailsCache.clear()
    }

    suspend fun removeGalleryFavorite(
        gid: String,
        token: String,
        context: Context? = null
    ): Unit = withContext(Dispatchers.IO) {
        context?.let { initialize(it) } ?: seedDefaultCookies()
        if (!hasValidAuthCookies()) {
            throw EKentaiAuthException(
                "Sign in to your E-Hentai account to modify Favorites.",
                requiresBrowserFallback = false
            )
        }
        val cleanGid = gid.trim()
        val cleanToken = token.trim()
        val popupUrl = "$BASE_URL/gallerypopups.php?gid=$cleanGid&t=$cleanToken&act=addfav"
        val body = FormBody.Builder()
            .add("favcat", "favdel")
            .add("favnote", "")
            .add("update", "1")
            .add("apply", "Apply Changes")
            .build()

        val req = Request.Builder()
            .url(popupUrl)
            .header("User-Agent", effectiveUserAgent())
            .header("Origin", BASE_URL)
            .header("Referer", popupUrl)
            .post(body)
            .build()

        NetworkClient.okHttpClient.newCall(req).await().use { resp ->
            val respBody = resp.body?.string().orEmpty()
            if (resp.code == 403 || resp.code == 503 || isChallengeOrWarningHtml(respBody)) {
                throw EKentaiAuthException(
                    "E-Hentai verification required while removing favorite.",
                    requiresBrowserFallback = true
                )
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("Failed to remove favorite (HTTP ${resp.code})")
            }
        }
        favoritesCache.clear()
        detailsCache.clear()
    }

    suspend fun getGalleryDetails(
        item: EKentaiGalleryItem,
        thumbPage: Int = 0,
        forceRefresh: Boolean = false,
        context: Context? = null
    ): EKentaiGalleryDetails {
        context?.let { initialize(it) } ?: seedDefaultCookies()
        val url = buildGalleryUrl(item.gid, item.token, thumbPage)
        val cacheKey = "${normalizeGalleryKey(item)}|p=$thumbPage"

        if (!forceRefresh) {
            detailsCache.get(cacheKey)?.let { return it }
        }

        return coalesceInFlight(inFlightDetails, cacheKey) {
            val html = fetchHtmlWithWarningBypass(url, forceRefresh = forceRefresh)
            var parsed = parseGalleryDetailsHtml(
                html = html,
                fallbackItem = item,
                requestedThumbPage = thumbPage
            )
            if (parsed.title.isBlank() || (parsed.totalPages == 0 && item.gid.isNotBlank() && item.token.isNotBlank())) {
                val apiMeta = fetchGDataFallback(item.gid, item.token)
                if (apiMeta != null) {
                    parsed = parsed.copy(
                        title = parsed.title.ifBlank { apiMeta.title },
                        japaneseTitle = parsed.japaneseTitle.ifBlank { apiMeta.japaneseTitle },
                        category = parsed.category.ifBlank { apiMeta.category },
                        coverUrl = parsed.coverUrl.ifBlank { apiMeta.coverUrl },
                        uploader = parsed.uploader.ifBlank { apiMeta.uploader },
                        totalPages = if (parsed.totalPages > 0) parsed.totalPages else apiMeta.totalPages,
                        rating = if (parsed.rating > 0f) parsed.rating else apiMeta.rating,
                        tagGroups = parsed.tagGroups.ifEmpty { apiMeta.tagGroups }
                    )
                }
            }
            detailsCache.put(cacheKey, parsed)
            parsed
        }
    }

    suspend fun getAllGalleryPageRefs(
        item: EKentaiGalleryItem,
        initialDetails: EKentaiGalleryDetails? = null,
        context: Context? = null
    ): List<EKentaiPageThumb> {
        val first = initialDetails ?: getGalleryDetails(item, thumbPage = 0, context = context)
        if (first.totalThumbPages <= 1) return first.thumbnails

        val allThumbs = LinkedHashMap<Int, EKentaiPageThumb>()
        first.thumbnails.forEach { allThumbs[it.pageNumber] = it }

        val remainingPages = (1 until first.totalThumbPages).toList()
        coroutineScope {
            remainingPages.chunked(3).forEach { batch ->
                val batchResults = batch.map { pageIdx ->
                    async {
                        var lastError: Throwable? = null
                        repeat(2) { attempt ->
                            try {
                                val thumbs = getGalleryDetails(
                                    item = item,
                                    thumbPage = pageIdx,
                                    forceRefresh = attempt > 0,
                                    context = context
                                ).thumbnails
                                if (thumbs.isNotEmpty()) {
                                    return@async thumbs
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                lastError = t
                            }
                            if (attempt == 0) delay(300L)
                        }
                        throw lastError ?: IllegalStateException("Failed to load gallery thumb page ${pageIdx + 1}")
                    }
                }
                batchResults.forEach { deferred ->
                    deferred.await().forEach { thumb ->
                        allThumbs[thumb.pageNumber] = thumb
                    }
                }
            }
        }
        return allThumbs.values.sortedBy { it.pageNumber }
    }

    suspend fun resolvePageImage(
        pageUrl: String,
        nlParam: String? = null,
        forceRefresh: Boolean = false,
        context: Context? = null
    ): EKentaiResolvedImage {
        context?.let { initialize(it) } ?: seedDefaultCookies()
        val effectiveUrl = if (!nlParam.isNullOrBlank()) {
            val sep = if (pageUrl.contains('?')) "&" else "?"
            "$pageUrl${sep}nl=${encodeParam(nlParam)}"
        } else {
            pageUrl
        }

        if (!forceRefresh && nlParam.isNullOrBlank()) {
            resolvedImageCache.get(effectiveUrl)?.let { return it }
        }

        return coalesceInFlight(inFlightImages, effectiveUrl) {
            val html = fetchHtmlWithWarningBypass(effectiveUrl, forceRefresh = forceRefresh || !nlParam.isNullOrBlank())
            val resolved = parseImageViewerHtml(html, pageUrl = effectiveUrl)
            if (resolved.imageUrl.isNotBlank()) {
                resolvedImageCache.put(effectiveUrl, resolved)
                if (effectiveUrl != pageUrl) {
                    resolvedImageCache.put(pageUrl, resolved)
                }
            }
            resolved
        }
    }

    fun ingestVerifiedHtml(url: String, html: String): Boolean {
        if (html.isBlank() || isChallengeOrWarningHtml(html)) return false
        return runCatching {
            when {
                url.contains("/g/") -> {
                    val pair = extractGidAndToken(url) ?: return false
                    val stub = EKentaiGalleryItem(
                        gid = pair.first,
                        token = pair.second,
                        title = "",
                        category = "",
                        coverUrl = "",
                        galleryUrl = url
                    )
                    val parsed = parseGalleryDetailsHtml(html, stub, 0)
                    if (parsed.thumbnails.isNotEmpty() || parsed.title.isNotBlank()) {
                        detailsCache.put("${normalizeGalleryKey(stub)}|p=0", parsed)
                        true
                    } else {
                        false
                    }
                }
                url.contains("/s/") -> {
                    val parsed = parseImageViewerHtml(html, url)
                    if (parsed.imageUrl.isNotBlank()) {
                        resolvedImageCache.put(url, parsed)
                        true
                    } else {
                        false
                    }
                }
                else -> {
                    val parsed = parseFeedHtml(html, 0, url)
                    parsed.items.isNotEmpty()
                }
            }
        }.getOrDefault(false)
    }

    private suspend fun fetchHtmlWithWarningBypass(
        url: String,
        forceRefresh: Boolean
    ): String = withContext(Dispatchers.IO) {
        seedDefaultCookies()
        var html = executeGet(url, forceRefresh = forceRefresh)
        if (html.contains("Content Warning", ignoreCase = true) &&
            html.contains("Never Warn", ignoreCase = true) &&
            !html.contains("class=\"itg", ignoreCase = true) &&
            !html.contains("id=\"gd1\"", ignoreCase = true)
        ) {
            val sep = if (url.contains('?')) "&" else "?"
            val bypassUrl = if (url.contains("nw=")) url else "$url${sep}nw=always"
            html = executeGet(bypassUrl, forceRefresh = true)
        }
        if (html.contains("Your IP address has been", ignoreCase = true)) {
            throw EKentaiAuthException(
                "E-Hentai temporarily rate-limited this IP. Try again later or open the website.",
                requiresBrowserFallback = true
            )
        }
        if (html.contains("You must be logged in", ignoreCase = true) ||
            html.contains("This page requires you to log on", ignoreCase = true) ||
            (url.contains("/watched") && html.contains("forums.e-hentai.org", ignoreCase = true) && !html.contains("class=\"itg", ignoreCase = true))
        ) {
            throw EKentaiAuthException(
                "Sign in to your E-Hentai account to view this page.",
                requiresBrowserFallback = false
            )
        }
        if (isChallengeOrWarningHtml(html)) {
            throw EKentaiAuthException(
                "Browser verification required by E-Hentai. Tap Open Website to continue.",
                requiresBrowserFallback = true
            )
        }
        html
    }

    private suspend fun executeGet(url: String, forceRefresh: Boolean): String {
        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", effectiveUserAgent())
            .header("Referer", "$BASE_URL/")
        if (forceRefresh) {
            reqBuilder.header("Cache-Control", "no-cache")
        }
        NetworkClient.okHttpClient.newCall(reqBuilder.build()).await().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (resp.code == 403 || resp.code == 503) {
                throw EKentaiAuthException(
                    "HTTP ${resp.code}: Browser verification required by E-Hentai",
                    requiresBrowserFallback = true
                )
            }
            if (!resp.isSuccessful && body.isBlank()) {
                throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
            }
            return body
        }
    }

    private suspend fun fetchGDataFallback(gid: String, token: String): EKentaiGalleryDetails? =
        withContext(Dispatchers.IO) {
            runCatching {
                val gidLong = gid.toLongOrNull() ?: return@withContext null
                val payload = JSONObject().apply {
                    put("method", "gdata")
                    put("gidlist", JSONArray().apply {
                        put(JSONArray().apply {
                            put(gidLong)
                            put(token)
                        })
                    })
                    put("namespace", 1)
                }
                val req = Request.Builder()
                    .url(API_URL)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("User-Agent", effectiveUserAgent())
                    .build()
                NetworkClient.apiClient.newCall(req).await().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    val gmeta = json.optJSONArray("gmetadata")?.optJSONObject(0) ?: return@withContext null
                    val tagsArr = gmeta.optJSONArray("tags") ?: JSONArray()
                    val grouped = LinkedHashMap<String, MutableList<String>>()
                    for (i in 0 until tagsArr.length()) {
                        val rawTag = tagsArr.optString(i).trim()
                        if (rawTag.isEmpty()) continue
                        val colon = rawTag.indexOf(':')
                        val ns = if (colon > 0) rawTag.substring(0, colon) else "misc"
                        val tag = if (colon > 0) rawTag.substring(colon + 1) else rawTag
                        grouped.getOrPut(ns) { mutableListOf() }.add(tag)
                    }
                    EKentaiGalleryDetails(
                        gid = gid,
                        token = token,
                        title = gmeta.optString("title", ""),
                        japaneseTitle = gmeta.optString("title_jpn", ""),
                        category = gmeta.optString("category", ""),
                        coverUrl = gmeta.optString("thumb", ""),
                        galleryUrl = buildGalleryUrl(gid, token),
                        uploader = gmeta.optString("uploader", ""),
                        totalPages = gmeta.optInt("filecount", 0),
                        rating = gmeta.optDouble("rating", 0.0).toFloat(),
                        tagGroups = grouped.map { (ns, tags) -> EKentaiTagGroup(ns, tags) }
                    )
                }
            }.getOrNull()
        }

    internal fun parseFeedHtml(
        html: String,
        currentPageNumber: Int = 0,
        requestedUrl: String = DEFAULT_FRONT_URL
    ): EKentaiFeedPage {
        if (html.isBlank()) return EKentaiFeedPage(emptyList())
        val doc = Jsoup.parse(html, BASE_URL)
        val items = mutableListOf<EKentaiGalleryItem>()
        val seenKeys = HashSet<String>()

        // Layout 1: Thumbnail grid (div.itg.gld > div.gl1t)
        doc.select("div.itg.gld > div.gl1t").forEach { card ->
            parseThumbnailCard(card)?.let { item ->
                if (seenKeys.add(normalizeGalleryKey(item))) items.add(item)
            }
        }

        // Layout 2 / 3 / 4: Table layouts (glte Extended, gltc Compact, gltm Minimal)
        if (items.isEmpty()) {
            doc.select("table.itg tr").forEach { row ->
                if (row.selectFirst("th") != null) return@forEach
                parseTableRow(row)?.let { item ->
                    if (seenKeys.add(normalizeGalleryKey(item))) items.add(item)
                }
            }
        }

        // Pagination extraction: #unext (range/next cursor), #dnext, or table.ptb next page
        val nextLinkEl = doc.selectFirst("a#unext[href], a#dnext[href]")
            ?: doc.select("table.ptb td a[href], div.searchnav a[href]").firstOrNull { el ->
                val text = el.text().trim()
                text.contains("Next", ignoreCase = true) || text == ">" || el.id().contains("next", ignoreCase = true)
            }

        val rawNextHref = nextLinkEl?.absUrl("href")?.takeIf { it.isNotBlank() }
            ?: nextLinkEl?.attr("href")?.takeIf { it.isNotBlank() }?.let { resolveAbsoluteUrl(it) }

        val nextCursor = rawNextHref?.let { extractQueryParam(it, "next") }
        val hasNext = !rawNextHref.isNullOrBlank() && items.isNotEmpty()

        return EKentaiFeedPage(
            items = items,
            nextPageUrl = rawNextHref,
            nextCursor = nextCursor,
            hasNextPage = hasNext,
            currentPageNumber = currentPageNumber
        )
    }

    internal fun parseFavoritesHtml(
        html: String,
        currentPageNumber: Int = 0
    ): EKentaiFavoritesPage {
        if (html.isBlank()) {
            return EKentaiFavoritesPage(
                items = emptyList(),
                categories = defaultFavoriteCategories(),
                currentPageNumber = currentPageNumber
            )
        }
        val doc = Jsoup.parse(html, BASE_URL)
        val categories = parseFavoriteCategoriesFromFavoritesDoc(doc)
        val feedPage = parseFeedHtml(
            html = html,
            currentPageNumber = currentPageNumber,
            requestedUrl = FAVORITES_URL
        )
        val sortText = doc.select("select[onchange*=inline_set] option[selected], div.ido span[style*=bold], a[href*=inline_set=]")
            .joinToString(" ") { it.text() }
        val sortByFavoritedTime = !html.contains("option value=\"fs_p\" selected", ignoreCase = true) &&
            !sortText.contains("Posted Time", ignoreCase = true)

        return EKentaiFavoritesPage(
            items = feedPage.items,
            categories = categories,
            nextPageUrl = feedPage.nextPageUrl,
            nextCursor = feedPage.nextCursor,
            hasNextPage = feedPage.hasNextPage,
            currentPageNumber = currentPageNumber,
            sortByFavoritedTime = sortByFavoritedTime
        )
    }

    private fun parseFavoriteCategoriesFromFavoritesDoc(doc: Document): List<EKentaiFavoriteCategory> {
        val defaults = defaultFavoriteCategories().associateBy { it.index }.toMutableMap()
        val fpElements = doc.select("div.fp")
        fpElements.forEach { fp ->
            val onclick = fp.attr("onclick")
            val match = Regex("""favcat=(\d)""").find(onclick) ?: return@forEach
            val idx = match.groupValues[1].toIntOrNull()?.takeIf { it in 0..9 } ?: return@forEach
            val divs = fp.select("> div")
            var count: Int? = null
            var name = defaults[idx]?.name ?: "Favorites $idx"
            for (d in divs) {
                val t = d.text().trim()
                val asInt = t.toIntOrNull()
                if (asInt != null && count == null) {
                    count = asInt
                } else if (t.isNotBlank() && d.selectFirst("div.i") == null && !d.hasClass("i")) {
                    name = t
                }
            }
            if (name.isBlank()) {
                val plainParts = fp.text().trim().split(Regex("\\s+"), limit = 2)
                if (plainParts.size == 2 && plainParts[0].toIntOrNull() != null) {
                    count = count ?: plainParts[0].toIntOrNull()
                    name = plainParts[1].trim()
                }
            }
            defaults[idx] = EKentaiFavoriteCategory(
                index = idx,
                name = name.ifBlank { "Favorites $idx" },
                colorHex = DEFAULT_FAVORITE_CATEGORY_COLORS[idx],
                count = count
            )
        }
        return (0..9).map { idx -> defaults[idx]!! }
    }

    internal fun parseFavoritePopupHtml(
        html: String,
        gid: String,
        token: String
    ): EKentaiFavoritePopupState {
        val defaults = defaultFavoriteCategories().associateBy { it.index }.toMutableMap()
        if (html.isBlank()) {
            return EKentaiFavoritePopupState(
                gid = gid,
                token = token,
                isFavorited = false,
                selectedFavCat = 0,
                note = "",
                categories = (0..9).map { defaults[it]!! }
            )
        }
        val doc = Jsoup.parse(html, BASE_URL)
        var selectedCat = 0
        var hasCheckedNumericCat = false
        var hasFavDelOption = false

        doc.select("input[name=favcat]").forEach { radio ->
            val value = radio.attr("value").trim()
            if (value.equals("favdel", ignoreCase = true)) {
                hasFavDelOption = true
                return@forEach
            }
            val idx = value.toIntOrNull()?.takeIf { it in 0..9 } ?: return@forEach
            if (radio.hasAttr("checked")) {
                selectedCat = idx
                hasCheckedNumericCat = true
            }
            val labelText = radio.parent()?.parent()?.text()?.trim()
                ?.ifBlank { radio.nextElementSibling()?.text()?.trim() }
                ?.ifBlank { radio.parent()?.text()?.trim() }
                .orEmpty()
                .trim()
            if (labelText.isNotBlank()) {
                defaults[idx] = EKentaiFavoriteCategory(
                    index = idx,
                    name = labelText,
                    colorHex = DEFAULT_FAVORITE_CATEGORY_COLORS[idx]
                )
            }
        }

        val submitText = doc.select("input[type=submit], button[type=submit]").attr("value") +
            " " + doc.select("input[type=submit], button[type=submit]").text()
        val isFavorited = hasFavDelOption ||
            (hasCheckedNumericCat && submitText.contains("Apply Changes", ignoreCase = true))
        val note = doc.selectFirst("textarea[name=favnote]")?.text()?.trim().orEmpty()

        return EKentaiFavoritePopupState(
            gid = gid,
            token = token,
            isFavorited = isFavorited,
            selectedFavCat = selectedCat,
            note = note,
            categories = (0..9).map { defaults[it]!! }
        )
    }

    internal fun parseFavoriteCategoryIndexFromElement(el: Element?): Int? {
        if (el == null) return null
        val iconEl = if (el.hasClass("i")) el else el.selectFirst("div.i, span.i, .i[style]")
            ?: return null
        val style = iconEl.attr("style")
        val yMatch = Regex("""background-position\s*:\s*-?\d+(?:px)?\s+(-?\d+)(?:px)?""", RegexOption.IGNORE_CASE)
            .find(style)
        if (yMatch != null) {
            val y = abs(yMatch.groupValues[1].toIntOrNull() ?: return null)
            val idx = ((y - 2).coerceAtLeast(0)) / 19
            if (idx in 0..9) return idx
        }
        val cls = iconEl.className()
        val clsMatch = Regex("""fp_?(\d)""").find(cls)
        if (clsMatch != null) {
            val idx = clsMatch.groupValues[1].toIntOrNull()
            if (idx != null && idx in 0..9) return idx
        }
        val title = iconEl.attr("title").trim()
        if (title.isNotBlank() && (style.contains("background", ignoreCase = true) || iconEl.hasClass("i"))) {
            return 0
        }
        return null
    }

    private fun extractFavoriteNote(container: Element): String {
        val raw = container.selectFirst("div[id^=favnote_], .glfnote")?.text()?.trim().orEmpty()
        if (raw.isBlank()) return ""
        return raw.removePrefix("Note:").trim()
    }

    private fun parseThumbnailCard(card: Element): EKentaiGalleryItem? {
        val linkEl = card.selectFirst(".gl4t a[href*='/g/'], .gl3t a[href*='/g/'], a[href*='/g/']")
            ?: return null
        val galleryUrl = linkEl.absUrl("href").ifBlank { resolveAbsoluteUrl(linkEl.attr("href")) }
        val (gid, token) = extractGidAndToken(galleryUrl) ?: return null

        val title = card.selectFirst(".glink")?.text()?.trim()
            ?.ifBlank { linkEl.attr("title").trim() }
            ?.ifBlank { linkEl.text().trim() }
            .orEmpty()
        if (title.isBlank()) return null

        val imgEl = card.selectFirst(".gl3t img, img")
        val coverUrl = extractImageUrl(imgEl)
        val category = card.selectFirst(".cs, .cn")?.text()?.trim().orEmpty()
        val postedEl = card.selectFirst("div[id^=posted_]")
        val posted = postedEl?.text()?.trim().orEmpty()
        val rating = parseStarRatingFromIr(card.selectFirst(".ir"))
        val pagesText = card.selectFirst(".gl5t")?.text().orEmpty() + " " + card.text()
        val pages = extractPageCount(pagesText)
        val hasTorrent = card.selectFirst(".gldown a") != null
        val favCat = parseFavoriteCategoryIndexFromElement(postedEl)
            ?: parseFavoriteCategoryIndexFromElement(card.selectFirst(".gl5t, .gl6t"))
        val favNote = extractFavoriteNote(card)

        return EKentaiGalleryItem(
            gid = gid,
            token = token,
            title = title,
            category = category,
            coverUrl = coverUrl,
            galleryUrl = galleryUrl,
            posted = posted,
            pages = pages,
            rating = rating,
            hasTorrent = hasTorrent,
            favCat = favCat,
            favNote = favNote
        )
    }

    private fun parseTableRow(row: Element): EKentaiGalleryItem? {
        val linkEl = row.selectFirst("td.gl3c a[href*='/g/'], td.gl2e a[href*='/g/'], td.gl3m a[href*='/g/'], a[href*='/g/']")
            ?: return null
        val galleryUrl = linkEl.absUrl("href").ifBlank { resolveAbsoluteUrl(linkEl.attr("href")) }
        val (gid, token) = extractGidAndToken(galleryUrl) ?: return null

        val title = row.selectFirst(".glink")?.text()?.trim()
            ?.ifBlank { linkEl.text().trim() }
            .orEmpty()
        if (title.isBlank()) return null

        val imgEl = row.selectFirst(".glthumb img, td.gl1e img, td.gl2c img, img")
        val coverUrl = extractImageUrl(imgEl)
        val category = row.selectFirst(".cn, .cs")?.text()?.trim().orEmpty()
        val uploader = row.selectFirst("td.gl4c a, td.gl5m a, div.gl3e a[href*='/uploader/']")?.text()?.trim().orEmpty()
        val postedEl = row.selectFirst("div[id^=posted_]")
        val posted = postedEl?.text()?.trim().orEmpty()
        val rating = parseStarRatingFromIr(row.selectFirst(".ir"))

        val pagesCellText = row.select("td.gl4c, div.gl3e, td.gl2e, td.gl4m, td.gl5m").text()
            .ifBlank { row.text() }
        val pages = extractPageCount(pagesCellText)
        val tags = row.select(".gt, .gtl")
            .mapNotNull { el ->
                el.attr("title").trim().ifBlank { el.text().trim() }.takeIf { it.isNotEmpty() }
            }
            .distinct()
        val hasTorrent = row.selectFirst(".gldown a") != null
        val favCat = parseFavoriteCategoryIndexFromElement(postedEl)
            ?: parseFavoriteCategoryIndexFromElement(row.selectFirst("td.gl2c, td.gl2m, div.gl3e, td.gl1e"))
        val favNote = extractFavoriteNote(row)

        return EKentaiGalleryItem(
            gid = gid,
            token = token,
            title = title,
            category = category,
            coverUrl = coverUrl,
            galleryUrl = galleryUrl,
            uploader = uploader,
            posted = posted,
            pages = pages,
            rating = rating,
            tags = tags,
            hasTorrent = hasTorrent,
            favCat = favCat,
            favNote = favNote
        )
    }

    internal fun parseGalleryDetailsHtml(
        html: String,
        fallbackItem: EKentaiGalleryItem,
        requestedThumbPage: Int = 0
    ): EKentaiGalleryDetails {
        if (html.isBlank()) {
            return EKentaiGalleryDetails(
                gid = fallbackItem.gid,
                token = fallbackItem.token,
                title = fallbackItem.title,
                category = fallbackItem.category,
                coverUrl = fallbackItem.coverUrl,
                galleryUrl = fallbackItem.galleryUrl,
                uploader = fallbackItem.uploader,
                posted = fallbackItem.posted,
                totalPages = fallbackItem.pages,
                rating = fallbackItem.rating
            )
        }
        val doc = Jsoup.parse(html, BASE_URL)

        val title = doc.selectFirst("#gn")?.text()?.trim().orEmpty().ifBlank { fallbackItem.title }
        val japaneseTitle = doc.selectFirst("#gj")?.text()?.trim().orEmpty()
        val category = doc.selectFirst("#gdc .cs, #gdc .cn")?.text()?.trim().orEmpty()
            .ifBlank { fallbackItem.category }

        val gd1Style = doc.selectFirst("#gd1 > div")?.attr("style").orEmpty()
        val coverFromStyle = extractCssBackgroundUrl(gd1Style)
        val coverFromImg = extractImageUrl(doc.selectFirst("#gd1 img"))
        val coverUrl = coverFromStyle.ifBlank { coverFromImg }.ifBlank { fallbackItem.coverUrl }

        val uploader = doc.selectFirst("#gdn a")?.text()?.trim().orEmpty().ifBlank { fallbackItem.uploader }

        var posted = fallbackItem.posted
        var parentUrl = ""
        var visible = ""
        var language = ""
        var fileSize = ""
        var totalPages = fallbackItem.pages
        var favoritedCount = ""

        doc.select("#gdd table tr").forEach { tr ->
            val key = tr.selectFirst("td.gdt1")?.text()?.trim()?.lowercase().orEmpty()
            val valueEl = tr.selectFirst("td.gdt2")
            val value = valueEl?.text()?.trim().orEmpty()
            when {
                key.startsWith("posted") -> posted = value
                key.startsWith("parent") -> parentUrl = valueEl?.selectFirst("a")?.absUrl("href").orEmpty().ifBlank { value }
                key.startsWith("visible") -> visible = value
                key.startsWith("language") -> language = value.replace("TR", "").trim()
                key.startsWith("file size") -> fileSize = value
                key.startsWith("length") -> {
                    val parsedPages = extractPageCount(value)
                    if (parsedPages > 0) totalPages = parsedPages
                }
                key.startsWith("favorited") -> favoritedCount = value
            }
        }

        val ratingLabel = doc.selectFirst("#rating_label")?.text().orEmpty()
        val parsedRating = Regex("""([0-5](?:\.\d+)?)""").find(ratingLabel)?.groupValues?.getOrNull(1)?.toFloatOrNull()
            ?: fallbackItem.rating
        val ratingCount = doc.selectFirst("#rating_count")?.text()?.trim()?.toIntOrNull() ?: 0

        val tagGroups = mutableListOf<EKentaiTagGroup>()
        doc.select("#taglist table tr").forEach { tr ->
            val ns = tr.selectFirst("td.tc")?.text()?.trim()?.trimEnd(':').orEmpty().ifBlank { "misc" }
            val tags = tr.select("td div a").mapNotNull { it.text().trim().takeIf { t -> t.isNotEmpty() } }
            if (tags.isNotEmpty()) {
                tagGroups.add(EKentaiTagGroup(namespace = ns, tags = tags))
            }
        }

        val torrentCount = Regex("""Torrent Download\s*\(\s*(\d+)\s*\)""", RegexOption.IGNORE_CASE)
            .find(doc.selectFirst("#gd5")?.text().orEmpty())
            ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        val comments = mutableListOf<EKentaiComment>()
        doc.select("#cdiv .c1").forEach { c1 ->
            val header = c1.selectFirst(".c2")
            val author = header?.selectFirst(".c3 a")?.text()?.trim().orEmpty()
            val postedText = header?.selectFirst(".c3")?.text()?.trim().orEmpty()
            val score = header?.selectFirst(".c5 span, span[id^=comment_score_]")?.text()?.trim().orEmpty()
            val body = c1.selectFirst(".c6")?.wholeText()?.trim().orEmpty()
            if (body.isNotBlank()) {
                comments.add(
                    EKentaiComment(
                        author = author.ifBlank { "Anonymous" },
                        postedAt = postedText,
                        score = score,
                        text = body
                    )
                )
            }
        }

        val thumbnails = parseThumbnailsFromDocument(doc)
        val totalThumbPages = doc.select("table.ptt td").mapNotNull { cell ->
            cell.text().trim().toIntOrNull()
        }.maxOrNull() ?: 1

        val favLinkText = doc.selectFirst("#favoritelink")?.text()?.trim().orEmpty()
        val favIconIdx = parseFavoriteCategoryIndexFromElement(doc.selectFirst("#gd5 .i, #fav .i"))
        val isFavorited = (favLinkText.isNotBlank() && !favLinkText.equals("Add to Favorites", ignoreCase = true)) ||
            favIconIdx != null

        return EKentaiGalleryDetails(
            gid = fallbackItem.gid,
            token = fallbackItem.token,
            title = title,
            japaneseTitle = japaneseTitle,
            category = category,
            coverUrl = coverUrl,
            galleryUrl = buildGalleryUrl(fallbackItem.gid, fallbackItem.token),
            uploader = uploader,
            posted = posted,
            parentUrl = parentUrl,
            visible = visible,
            language = language,
            fileSize = fileSize,
            totalPages = if (totalPages > 0) totalPages else thumbnails.size,
            favoritedCount = favoritedCount,
            rating = parsedRating,
            ratingCount = ratingCount,
            tagGroups = tagGroups,
            comments = comments,
            thumbnails = thumbnails,
            currentThumbPage = requestedThumbPage,
            totalThumbPages = totalThumbPages.coerceAtLeast(1),
            torrentCount = torrentCount,
            isFavorited = isFavorited,
            favoriteCategoryIndex = if (isFavorited) (favIconIdx ?: fallbackItem.favCat ?: 0) else null,
            favoriteCategoryName = if (isFavorited && !favLinkText.equals("Add to Favorites", ignoreCase = true)) favLinkText else ""
        )
    }

    private fun parseThumbnailsFromDocument(doc: Document): List<EKentaiPageThumb> {
        val result = mutableListOf<EKentaiPageThumb>()
        val seenPages = HashSet<Int>()
        val gdt = doc.selectFirst("#gdt") ?: return emptyList()

        // Both modern div#gdt > a / .gdtl and classic .gdtm sprite tiles contain <a href=".../s/...">
        gdt.select("a[href*='/s/']").forEach { anchor ->
            val pageUrl = anchor.absUrl("href").ifBlank { resolveAbsoluteUrl(anchor.attr("href")) }
            val pageNum = Regex("""-(\d+)(?:[/?#]|$)""").find(pageUrl)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: (result.size + 1)
            if (!seenPages.add(pageNum)) return@forEach

            // Check sprite div inside anchor OR wrapping anchor
            val spriteDiv = anchor.selectFirst("div[style*=background]")
                ?: anchor.parent()?.takeIf { it.tagName().equals("div", ignoreCase = true) && it.attr("style").contains("background", ignoreCase = true) }
                ?: anchor.selectFirst("div")

            val style = spriteDiv?.attr("style").orEmpty().ifBlank { anchor.attr("style") }
            val cssBgUrl = extractCssBackgroundUrl(style)
            val imgEl = anchor.selectFirst("img")
            val imgSrc = extractImageUrl(imgEl)
            val effectiveThumbUrl = cssBgUrl.ifBlank { imgSrc }

            var width = 0
            var height = 0
            var offsetX = 0
            var offsetY = 0
            if (cssBgUrl.isNotBlank() && style.isNotBlank()) {
                width = Regex("""width\s*:\s*(\d+)px""", RegexOption.IGNORE_CASE).find(style)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                height = Regex("""height\s*:\s*(\d+)px""", RegexOption.IGNORE_CASE).find(style)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val posMatch = Regex("""url\([^)]+\)\s*(-?\d+)(?:px)?\s+(-?\d+)(?:px)?""", RegexOption.IGNORE_CASE).find(style)
                    ?: Regex("""background-position\s*:\s*(-?\d+)(?:px)?\s+(-?\d+)(?:px)?""", RegexOption.IGNORE_CASE).find(style)
                if (posMatch != null) {
                    offsetX = kotlin.math.abs(posMatch.groupValues[1].toIntOrNull() ?: 0)
                    offsetY = kotlin.math.abs(posMatch.groupValues[2].toIntOrNull() ?: 0)
                }
            }

            result.add(
                EKentaiPageThumb(
                    pageNumber = pageNum,
                    pageUrl = pageUrl,
                    thumbUrl = effectiveThumbUrl,
                    spriteOffsetX = offsetX,
                    spriteOffsetY = offsetY,
                    spriteWidth = width,
                    spriteHeight = height
                )
            )
        }
        return result.sortedBy { it.pageNumber }
    }

    internal fun parseImageViewerHtml(html: String, pageUrl: String): EKentaiResolvedImage {
        if (html.isBlank()) {
            return EKentaiResolvedImage(pageUrl = pageUrl, imageUrl = "")
        }
        val doc = Jsoup.parse(html, BASE_URL)
        val imgUrl = extractImageUrl(doc.selectFirst("img#img"))
        val nlOnClick = doc.selectFirst("#loadfail[onclick], a[onclick*='nl(']")?.attr("onclick").orEmpty()
        val nlToken = Regex("""nl\(\s*['"]([^'"]+)['"]\s*\)""").find(nlOnClick)?.groupValues?.getOrNull(1)
        val fileInfo = doc.select("#i2 > div, #i4 > div")
            .map { it.text().trim() }
            .firstOrNull { it.contains(" x ") || it.contains("KB", ignoreCase = true) || it.contains("MB", ignoreCase = true) }
            .orEmpty()
        val originalUrl = doc.selectFirst("#i6 a[href*='fullimg'], #i7 a[href*='fullimg']")
            ?.let { it.absUrl("href").ifBlank { resolveAbsoluteUrl(it.attr("href")) } }
        val nextUrl = doc.selectFirst("a#next[href]")
            ?.let { it.absUrl("href").ifBlank { resolveAbsoluteUrl(it.attr("href")) } }
        val prevUrl = doc.selectFirst("a#prev[href]")
            ?.let { it.absUrl("href").ifBlank { resolveAbsoluteUrl(it.attr("href")) } }

        return EKentaiResolvedImage(
            pageUrl = pageUrl,
            imageUrl = imgUrl,
            nlToken = nlToken,
            fileInfo = fileInfo,
            originalUrl = originalUrl,
            nextPageUrl = nextUrl,
            prevPageUrl = prevUrl
        )
    }

    internal fun parseStarRatingFromIr(irElement: Element?): Float {
        if (irElement == null) return 0f
        val style = irElement.attr("style")
        val match = Regex("""background-position\s*:\s*(-?\d+)(?:px)?\s+(-?\d+)(?:px)?""", RegexOption.IGNORE_CASE)
            .find(style) ?: return 0f
        val x = match.groupValues[1].toFloatOrNull() ?: 0f
        val y = match.groupValues[2].toFloatOrNull() ?: -1f
        val halfPenalty = if (y <= -18f) -0.5f else 0f
        val score = 5f + (x / 16f) + halfPenalty
        return score.coerceIn(0f, 5f)
    }

    private fun extractPageCount(text: String): Int {
        return Regex("""(\d+)\s+pages?""", RegexOption.IGNORE_CASE)
            .find(text)
            ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun extractImageUrl(el: Element?): String {
        if (el == null) return ""
        val candidates = listOf(
            el.absUrl("data-src"),
            el.attr("data-src"),
            el.absUrl("src"),
            el.attr("src")
        )
        return candidates
            .map { it.trim() }
            .firstOrNull { it.startsWith("http://") || it.startsWith("https://") }
            .orEmpty()
    }

    private fun extractCssBackgroundUrl(style: String): String {
        if (style.isBlank()) return ""
        val match = Regex("""url\(\s*['"]?(https?://[^'")\s]+)['"]?\s*\)""", RegexOption.IGNORE_CASE).find(style)
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun resolveAbsoluteUrl(href: String): String {
        val clean = href.trim()
        return when {
            clean.isEmpty() -> ""
            clean.startsWith("http://") || clean.startsWith("https://") -> clean
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("/") -> "$BASE_URL$clean"
            else -> "$BASE_URL/$clean"
        }
    }

    private fun extractQueryParam(url: String, paramName: String): String? {
        return url.toHttpUrlOrNull()?.queryParameter(paramName)?.takeIf { it.isNotBlank() }
    }

    internal suspend fun <T> coalesceInFlight(
        map: ConcurrentHashMap<String, Deferred<T>>,
        key: String,
        block: suspend () -> T
    ): T {
        while (true) {
            val existing = map[key]
            if (existing != null && !existing.isCancelled) {
                val waiters = inFlightWaiters.computeIfAbsent(existing) { AtomicInteger(0) }
                waiters.incrementAndGet()
                if (existing.isCancelled || map[key] !== existing) {
                    if (waiters.decrementAndGet() <= 0) {
                        inFlightWaiters.remove(existing, waiters)
                    }
                    continue
                }
                var accounted = false
                try {
                    return existing.await()
                } catch (e: CancellationException) {
                    accounted = true
                    val remaining = waiters.decrementAndGet()
                    if (remaining <= 0) {
                        inFlightWaiters.remove(existing, waiters)
                        map.remove(key, existing)
                        if (existing.isActive) {
                            existing.cancel(e)
                        }
                    }
                    if (coroutineContext.isActive && (existing.isCancelled || map[key] !== existing)) {
                        continue
                    }
                    throw e
                } finally {
                    if (!accounted && waiters.decrementAndGet() <= 0) {
                        inFlightWaiters.remove(existing, waiters)
                    }
                }
            }

            var createdRef: Deferred<T>? = null
            val created = scraperScope.async(start = CoroutineStart.LAZY) {
                try {
                    block()
                } finally {
                    val ref = createdRef
                    if (ref != null) {
                        map.remove(key, ref)
                        inFlightWaiters.remove(ref)
                    } else {
                        map.remove(key)
                    }
                }
            }
            createdRef = created
            val waiters = AtomicInteger(1)
            inFlightWaiters[created] = waiters
            val prev = map.putIfAbsent(key, created)
            if (prev == null) {
                var accounted = false
                try {
                    return created.await()
                } catch (e: CancellationException) {
                    accounted = true
                    if (waiters.decrementAndGet() <= 0) {
                        inFlightWaiters.remove(created, waiters)
                        map.remove(key, created)
                        created.cancel(e)
                    }
                    throw e
                } catch (t: Throwable) {
                    accounted = true
                    if (waiters.decrementAndGet() <= 0) {
                        inFlightWaiters.remove(created, waiters)
                    }
                    map.remove(key, created)
                    throw t
                } finally {
                    if (!accounted && waiters.decrementAndGet() <= 0) {
                        inFlightWaiters.remove(created, waiters)
                    }
                }
            } else {
                inFlightWaiters.remove(created, waiters)
                created.cancel()
            }
        }
    }
}
