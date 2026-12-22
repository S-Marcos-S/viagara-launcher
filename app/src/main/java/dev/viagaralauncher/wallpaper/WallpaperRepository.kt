// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.wallpaper

import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Build
import android.util.Log
import android.content.Intent
import android.net.Uri
import dev.viagaralauncher.BuildConfig
import dev.viagaralauncher.security.SecurityValidators
import dev.viagaralauncher.telemetry.TelemetryManager
import dev.viagaralauncher.ui.theme.glass.WallpaperGlassProvider
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

data class WallpaperCategory(
    val id: String,
    val label: String,
)

data class WallpaperNotificationInfo(
    val id: String,
    val title: String? = null,
    val message: String? = null,
    val count: Int = 0,
    val wallpaperIds: List<String> = emptyList(),
    val timestamp: Long = 0L,
    val generatedBy: String = "fallback",
)

data class WallpaperCatalog(
    val categories: List<WallpaperCategory>,
    val wallpapers: List<WallpaperItem>,
    val latestNotification: WallpaperNotificationInfo? = null,
)

data class WallpaperItem(
    val id: String,
    val name: String,
    val author: String,
    val authorUrl: String? = null,
    val thumbnailUrl: String,
    val fullUrl: String,
    val primaryColorHex: String = "#1E1E1E",
    val category: String = "images",
    val type: String = "image",
    val isLive: Boolean = false,
    val tags: List<String> = emptyList(),
    val searchTerms: List<String> = emptyList(),
)

data class RemoteWallpaperSource(
    val id: String,
    val rawBaseUrl: String,
    val catalogUrl: String,
    val notificationUrl: String,
    val useLegacyFallback: Boolean = false,
)

object WallpaperRepository {

    /**
     * Ordered remote wallpaper repositories merged seamlessly into a single unified catalog.
     * Newer overflow repository is listed first so newly published wallpapers appear at the top.
     */
    val REMOTE_SOURCES: List<RemoteWallpaperSource> = listOf(
        RemoteWallpaperSource(
            id = "wallpapers_overflow",
            rawBaseUrl = "https://raw.githubusercontent.com/S-Marcos-S/Wallpapers-/main/",
            catalogUrl = "https://raw.githubusercontent.com/S-Marcos-S/Wallpapers-/main/wallpapers/catalog.json",
            notificationUrl = "https://raw.githubusercontent.com/S-Marcos-S/Wallpapers-/main/wallpapers/notification.json",
            useLegacyFallback = false,
        ),
        RemoteWallpaperSource(
            id = "wallpapers_foss",
            rawBaseUrl = "https://raw.githubusercontent.com/S-Marcos-S/wallpapers-foss/main/",
            catalogUrl = "https://raw.githubusercontent.com/S-Marcos-S/wallpapers-foss/main/wallpapers/catalog.json",
            notificationUrl = "https://raw.githubusercontent.com/S-Marcos-S/wallpapers-foss/main/wallpapers/notification.json",
            useLegacyFallback = true,
        ),
    )

    private val _wallpaperUpdateTick = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val wallpaperUpdateTick: kotlinx.coroutines.flow.StateFlow<Long> = _wallpaperUpdateTick

    private val _currentPrimaryColor = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
    val currentPrimaryColor: kotlinx.coroutines.flow.StateFlow<Int?> = _currentPrimaryColor

    fun notifyWallpaperChanged() {
        _wallpaperUpdateTick.value = System.currentTimeMillis()
    }

    private const val PREFS_WALLPAPERS = "wallpaper_prefs"
    private const val KEY_FAVORITE_WALLPAPER_IDS = "favorite_wallpaper_ids"
    private const val KEY_DISLIKED_WALLPAPER_IDS = "disliked_wallpaper_ids"

    private val _favoriteIds = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: kotlinx.coroutines.flow.StateFlow<Set<String>> = _favoriteIds

    private val _dislikedIds = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val dislikedIds: kotlinx.coroutines.flow.StateFlow<Set<String>> = _dislikedIds

    fun initFavorites(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_FAVORITE_WALLPAPER_IDS, emptySet()) ?: emptySet()
        val merged = HashSet<String>(_favoriteIds.value).apply {
            addAll(saved)
        }
        _favoriteIds.value = merged.toSet()
    }

    fun initDisliked(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_DISLIKED_WALLPAPER_IDS, emptySet()) ?: emptySet()
        val merged = HashSet<String>(_dislikedIds.value).apply {
            addAll(saved)
        }
        _dislikedIds.value = merged.toSet()
    }

    fun isFavorite(id: String): Boolean = _favoriteIds.value.contains(id.trim())

    fun isDisliked(id: String): Boolean = _dislikedIds.value.contains(id.trim())

    fun toggleFavorite(context: Context, id: String): Boolean {
        val targetId = id.trim()
        if (targetId.isBlank()) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_FAVORITE_WALLPAPER_IDS, emptySet()) ?: emptySet()
        val newSet = HashSet<String>(_favoriteIds.value).apply {
            addAll(saved)
        }
        val nowFavorite = if (newSet.contains(targetId)) {
            newSet.remove(targetId)
            false
        } else {
            newSet.add(targetId)
            removeDisliked(context, targetId)
            true
        }
        prefs.edit().putStringSet(KEY_FAVORITE_WALLPAPER_IDS, HashSet(newSet)).commit()
        _favoriteIds.value = newSet.toSet()
        return nowFavorite
    }

    fun addFavorite(context: Context, id: String): Boolean {
        val targetId = id.trim()
        if (targetId.isBlank()) return false
        removeDisliked(context, targetId)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_FAVORITE_WALLPAPER_IDS, emptySet()) ?: emptySet()
        val newSet = HashSet<String>(_favoriteIds.value).apply {
            addAll(saved)
            add(targetId)
        }
        val success = prefs.edit().putStringSet(KEY_FAVORITE_WALLPAPER_IDS, HashSet(newSet)).commit()
        _favoriteIds.value = newSet.toSet()
        return success
    }

    fun removeFavorite(context: Context, id: String): Boolean {
        val targetId = id.trim()
        if (targetId.isBlank()) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_FAVORITE_WALLPAPER_IDS, emptySet()) ?: emptySet()
        val newSet = HashSet<String>(_favoriteIds.value).apply {
            addAll(saved)
            remove(targetId)
        }
        val success = prefs.edit().putStringSet(KEY_FAVORITE_WALLPAPER_IDS, HashSet(newSet)).commit()
        _favoriteIds.value = newSet.toSet()
        return success
    }

    fun addDisliked(context: Context, id: String): Boolean {
        val targetId = id.trim()
        if (targetId.isBlank()) return false
        removeFavorite(context, targetId)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_DISLIKED_WALLPAPER_IDS, emptySet()) ?: emptySet()
        val newSet = HashSet<String>(_dislikedIds.value).apply {
            addAll(saved)
            add(targetId)
        }
        val success = prefs.edit().putStringSet(KEY_DISLIKED_WALLPAPER_IDS, HashSet(newSet)).commit()
        _dislikedIds.value = newSet.toSet()
        return success
    }

    fun removeDisliked(context: Context, id: String): Boolean {
        val targetId = id.trim()
        if (targetId.isBlank()) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_DISLIKED_WALLPAPER_IDS, emptySet()) ?: emptySet()
        val newSet = HashSet<String>(_dislikedIds.value).apply {
            addAll(saved)
            remove(targetId)
        }
        val success = prefs.edit().putStringSet(KEY_DISLIKED_WALLPAPER_IDS, HashSet(newSet)).commit()
        _dislikedIds.value = newSet.toSet()
        return success
    }

    fun getDislikedIds(context: Context): Set<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        val saved = prefs.getStringSet(KEY_DISLIKED_WALLPAPER_IDS, emptySet()) ?: emptySet()
        val merged = HashSet<String>(_dislikedIds.value).apply {
            addAll(saved)
        }
        _dislikedIds.value = merged.toSet()
        return _dislikedIds.value
    }

    fun clearDisliked(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_WALLPAPERS, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_DISLIKED_WALLPAPER_IDS).commit()
        _dislikedIds.value = emptySet()
    }

    val DEFAULT_CATEGORIES = listOf(
        WallpaperCategory("all", "Todos"),
        WallpaperCategory("favorites", "Favoritos"),
        WallpaperCategory("oled", "OLED"),
        WallpaperCategory("anime", "Anime"),
        WallpaperCategory("games", "Jogos"),
        WallpaperCategory("minimal", "Minimalista"),
        WallpaperCategory("abstract", "Abstrato"),
        WallpaperCategory("nature", "Natureza"),
        WallpaperCategory("space", "Espaço"),
        WallpaperCategory("cyberpunk", "Cyberpunk"),
        WallpaperCategory("city", "Cidades"),
        WallpaperCategory("cars", "Carros"),
        WallpaperCategory("animals", "Animais"),
        WallpaperCategory("fantasy", "Fantasia"),
    )

    private fun cacheDir(context: Context): File {
        val dir = File(context.cacheDir, "wallpaper_cache")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun urlHash(url: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(url.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun getCachedFile(context: Context, url: String): File? {
        val file = File(cacheDir(context), urlHash(url))
        return if (file.exists() && file.length() > 0) file else null
    }

    suspend fun loadCatalog(context: Context): WallpaperCatalog = withContext(Dispatchers.IO) {
        val loadedCatalogs = coroutineScope {
            REMOTE_SOURCES.map { source ->
                async { loadSourceCatalog(context, source) }
            }.awaitAll().filterNotNull()
        }

        val merged = if (loadedCatalogs.isEmpty()) {
            val assetJson = runCatching {
                context.assets.open("wallpapers/catalog.json").bufferedReader().use { it.readText() }
            }.getOrNull()
            if (!assetJson.isNullOrBlank()) {
                parseCatalogJson(assetJson)
            } else {
                WallpaperCatalog(DEFAULT_CATEGORIES, emptyList())
            }
        } else {
            mergeCatalogs(loadedCatalogs)
        }

        WallpaperNotificationManager.checkAndNotifyNewWallpapers(context, merged)
        merged
    }

    private fun loadSourceCatalog(context: Context, source: RemoteWallpaperSource): WallpaperCatalog? {
        val cacheFile = File(cacheDir(context), "catalog_${source.id}.json")
        val legacyCacheFile = File(cacheDir(context), "catalog.json")

        val remoteJson = runCatching {
            val urlWithBuster = "${source.catalogUrl}?t=${System.currentTimeMillis()}"
            val conn = SecurityValidators.openHttpsWithRedirects(
                urlString = urlWithBuster,
                connectTimeoutMs = 6000,
                readTimeoutMs = 6000,
                headers = mapOf(
                    "Cache-Control" to "no-cache",
                    "Pragma" to "no-cache",
                    "User-Agent" to "ViagaraLauncher",
                ),
            )
            try {
                if (conn.responseCode == 200) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()?.takeIf { isValidCatalogJson(it) }

        if (remoteJson != null) {
            runCatching { cacheFile.writeText(remoteJson) }
        }

        val jsonText = when {
            remoteJson != null -> remoteJson
            cacheFile.exists() -> runCatching { cacheFile.readText() }.getOrNull()?.takeIf { isValidCatalogJson(it) }
            source.useLegacyFallback && legacyCacheFile.exists() ->
                runCatching { legacyCacheFile.readText() }.getOrNull()?.takeIf { isValidCatalogJson(it) }
            source.useLegacyFallback -> runCatching {
                context.assets.open("wallpapers/catalog.json").bufferedReader().use { it.readText() }
            }.getOrNull()?.takeIf { isValidCatalogJson(it) }
            else -> null
        } ?: return null

        return parseCatalogJson(jsonText, rawBaseUrl = source.rawBaseUrl)
    }

    internal fun isValidCatalogJson(jsonText: String): Boolean {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return false
        return root.optJSONArray("wallpapers") != null
    }

    internal fun selectLatestNotification(notifications: List<WallpaperNotificationInfo>): WallpaperNotificationInfo? {
        return notifications
            .filter { it.id.isNotBlank() }
            .maxByOrNull { it.timestamp }
    }

    internal fun mergeCatalogs(catalogs: List<WallpaperCatalog>): WallpaperCatalog {
        if (catalogs.isEmpty()) return WallpaperCatalog(DEFAULT_CATEGORIES, emptyList())

        val categories = mutableListOf<WallpaperCategory>()
        val seenCategoryIds = mutableSetOf<String>()
        catalogs.forEach { cat ->
            cat.categories.forEach { category ->
                val normalized = category.id.trim().lowercase()
                if (normalized.isNotEmpty() && seenCategoryIds.add(normalized)) {
                    categories.add(category)
                }
            }
        }
        if (categories.isEmpty() || categories.none { it.id.equals("all", ignoreCase = true) }) {
            categories.add(0, WallpaperCategory("all", "Todos"))
        }
        if (categories.none { it.id.equals("favorites", ignoreCase = true) }) {
            val allIdx = categories.indexOfFirst { it.id.equals("all", ignoreCase = true) }
            categories.add(if (allIdx != -1) allIdx + 1 else 0, WallpaperCategory("favorites", "Favoritos"))
        }

        val wallpapers = mutableListOf<WallpaperItem>()
        val seenIds = mutableSetOf<String>()
        val seenLiveTitles = mutableSetOf<String>()
        catalogs.forEach { cat ->
            cat.wallpapers.forEach { item ->
                if (!seenIds.add(item.id)) return@forEach
                if (item.isLive || item.type == "video") {
                    val normalizedTitle = item.name.trim().lowercase()
                    if (normalizedTitle.isNotBlank() && !seenLiveTitles.add(normalizedTitle)) {
                        return@forEach
                    }
                }
                wallpapers.add(item)
            }
        }

        val latestNotification = selectLatestNotification(catalogs.mapNotNull { it.latestNotification })
        return WallpaperCatalog(
            categories = categories,
            wallpapers = wallpapers,
            latestNotification = latestNotification,
        )
    }

    private fun resolveAssetUrl(rawUrl: String, rawBaseUrl: String?): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        if (rawBaseUrl.isNullOrBlank()) return trimmed
        return rawBaseUrl.trimEnd('/') + "/" + trimmed.trimStart('/')
    }

    private var lastWallpaperCheckTimeMs = 0L
    private const val WALLPAPER_CHECK_INTERVAL_MS = 2 * 60 * 60 * 1000L // 2 hours

    fun checkForNewWallpapers(context: Context, coroutineScope: kotlinx.coroutines.CoroutineScope, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastWallpaperCheckTimeMs < WALLPAPER_CHECK_INTERVAL_MS) {
            return
        }
        lastWallpaperCheckTimeMs = now
        coroutineScope.launch(Dispatchers.IO) {
            loadCatalog(context)
        }
    }

    internal fun parseCatalogJson(jsonText: String, rawBaseUrl: String? = null): WallpaperCatalog {
        return runCatching {
            val root = JSONObject(jsonText)

            val categories = mutableListOf<WallpaperCategory>()
            val catArray = root.optJSONArray("categories")
            if (catArray != null && catArray.length() > 0) {
                for (i in 0 until catArray.length()) {
                    val obj = catArray.getJSONObject(i)
                    categories.add(
                        WallpaperCategory(
                            id = obj.getString("id"),
                            label = obj.optString("label", obj.getString("id")),
                        )
                    )
                }
            }
            if (categories.isEmpty() || categories.none { it.id.equals("all", ignoreCase = true) }) {
                categories.add(0, WallpaperCategory("all", "Todos"))
            }
            if (categories.none { it.id.equals("favorites", ignoreCase = true) }) {
                val allIdx = categories.indexOfFirst { it.id.equals("all", ignoreCase = true) }
                categories.add(if (allIdx != -1) allIdx + 1 else 0, WallpaperCategory("favorites", "Favoritos"))
            }

            val array = root.optJSONArray("wallpapers") ?: return WallpaperCatalog(categories, emptyList())
            val list = mutableListOf<WallpaperItem>()
            val seenIds = mutableSetOf<String>()
            val seenLiveTitles = mutableSetOf<String>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getString("id")
                if (!seenIds.add(id)) continue

                val tagsArray = obj.optJSONArray("tags")
                val tags = mutableListOf<String>()
                if (tagsArray != null) {
                    for (t in 0 until tagsArray.length()) {
                        tags.add(tagsArray.getString(t))
                    }
                }

                val searchTermsArray = obj.optJSONArray("search_terms")
                val searchTerms = mutableListOf<String>()
                if (searchTermsArray != null) {
                    for (t in 0 until searchTermsArray.length()) {
                        searchTerms.add(searchTermsArray.getString(t))
                    }
                }

                val itemType = obj.optString("type", if (obj.optBoolean("is_live", false)) "video" else "image")
                val isLive = obj.optBoolean("is_live", itemType == "video")
                val name = obj.getString("name")

                // Prevent duplicate live wallpapers:
                // Skip if another live wallpaper with the same normalized title was already added
                if (isLive || itemType == "video") {
                    val normalizedTitle = name.trim().lowercase()
                    if (normalizedTitle.isNotBlank() && !seenLiveTitles.add(normalizedTitle)) {
                        continue
                    }
                }

                list.add(
                    WallpaperItem(
                        id = id,
                        name = name,
                        author = obj.optString("author", "Wallpaper HD/4K (Amanda)"),
                        authorUrl = obj.optString("author_url", "https://t.me/amandinhawallpaper").takeIf { it.isNotBlank() },
                        thumbnailUrl = resolveAssetUrl(obj.getString("thumbnail_url"), rawBaseUrl),
                        fullUrl = resolveAssetUrl(obj.getString("full_url"), rawBaseUrl),
                        primaryColorHex = obj.optString("primary_color", "#1E1E1E"),
                        category = obj.optString("category", if (isLive) "live" else "images"),
                        type = itemType,
                        isLive = isLive,
                        tags = tags,
                        searchTerms = searchTerms,
                    )
                )
            }

            val notifObj = root.optJSONObject("latest_notification")
            val latestNotification = notifObj?.let { notif ->
                val idsArray = notif.optJSONArray("wallpaper_ids")
                val notifIds = mutableListOf<String>()
                if (idsArray != null) {
                    for (i in 0 until idsArray.length()) {
                        notifIds.add(idsArray.getString(i))
                    }
                }
                val rawTitle = notif.optString("title", "").trim()
                val rawMessage = notif.optString("message", "").trim()
                WallpaperNotificationInfo(
                    id = notif.optString("id", ""),
                    title = rawTitle.takeIf { it.isNotBlank() },
                    message = rawMessage.takeIf { it.isNotBlank() },
                    count = notif.optInt("count", notifIds.size),
                    wallpaperIds = notifIds,
                    timestamp = notif.optLong("timestamp", 0L),
                    generatedBy = notif.optString("generated_by", "fallback"),
                )
            }

            WallpaperCatalog(categories, list, latestNotification)
        }.getOrDefault(WallpaperCatalog(DEFAULT_CATEGORIES, emptyList()))
    }

    suspend fun getCachedOrDownloadFile(context: Context, url: String): File? = withContext(Dispatchers.IO) {
        val hash = urlHash(url)
        val file = File(cacheDir(context), hash)

        if (file.exists() && file.length() > 0) {
            return@withContext file
        }

        runCatching {
            val conn = SecurityValidators.openHttpsWithRedirects(
                urlString = url,
                connectTimeoutMs = 12000,
                readTimeoutMs = 25000,
                headers = mapOf(
                    "User-Agent" to "Mozilla/5.0 ViagaraLauncher/${BuildConfig.VERSION_NAME}",
                    "Accept" to "*/*",
                ),
            )
            if (conn.responseCode == 200) {
                val tempFile = File(cacheDir(context), "${hash}.tmp")
                conn.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }
                conn.disconnect()
                if (tempFile.exists() && tempFile.length() > 0) {
                    tempFile.renameTo(file)
                    file
                } else {
                    null
                }
            } else {
                Log.w("WallpaperRepository", "Failed to download $url, response code: ${conn.responseCode}")
                conn.disconnect()
                null
            }
        }.getOrElse { e ->
            Log.e("WallpaperRepository", "Exception downloading $url: ${e.message}")
            null
        }
    }

    const val MAX_CANVAS_BITMAP_BYTES: Long = 80 * 1024 * 1024L // 80 MB (safe headroom under Canvas.MAX_BITMAP_SIZE = 100MB)

    fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        reqWidth: Int,
        reqHeight: Int,
        maxByteLimit: Long = MAX_CANVAS_BITMAP_BYTES,
    ): Int {
        if (rawWidth <= 0 || rawHeight <= 0) return 1
        var inSampleSize = 1

        if (rawHeight > reqHeight || rawWidth > reqWidth) {
            val halfH = rawHeight / 2
            val halfW = rawWidth / 2
            while ((halfH / inSampleSize) >= reqHeight && (halfW / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }

        // Guarantee that decoded memory does not exceed maxByteLimit
        while (inSampleSize <= 64 &&
            ((rawWidth.toLong() / inSampleSize) * (rawHeight.toLong() / inSampleSize) * 4L) > maxByteLimit
        ) {
            inSampleSize *= 2
        }

        return inSampleSize.coerceAtLeast(1)
    }

    fun decodeSampledBitmapFromFile(
        filePath: String,
        reqWidth: Int,
        reqHeight: Int,
        maxByteLimit: Long = MAX_CANVAS_BITMAP_BYTES,
    ): Bitmap? {
        val file = File(filePath)
        if (!file.exists() || !file.canRead() || file.length() == 0L) return null

        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(filePath, options)

        val rawW = options.outWidth
        val rawH = options.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        val inSampleSize = calculateInSampleSize(rawW, rawH, reqWidth, reqHeight, maxByteLimit)

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = runCatching { BitmapFactory.decodeFile(filePath, decodeOptions) }.getOrNull()
            ?: return null

        // Defense-in-depth clamp: if unexpected byte count still exceeds maxByteLimit, scale safely
        if (decoded.allocationByteCount > maxByteLimit) {
            val ratio = sqrt(maxByteLimit.toDouble() / decoded.allocationByteCount.toDouble())
            val safeW = (decoded.width * ratio).toInt().coerceAtLeast(1)
            val safeH = (decoded.height * ratio).toInt().coerceAtLeast(1)
            val clamped = runCatching {
                Bitmap.createScaledBitmap(decoded, safeW, safeH, true)
            }.getOrNull()
            if (clamped != null && clamped !== decoded) {
                decoded.recycle()
                return clamped
            }
        }

        return decoded
    }

    suspend fun getCachedOrDownloadBitmap(
        context: Context,
        url: String,
        fallbackUrl: String? = null,
        reqWidth: Int = 0,
        reqHeight: Int = 0,
    ): Bitmap? = withContext(Dispatchers.IO) {
        var file = getCachedOrDownloadFile(context, url)
        if (file == null && !fallbackUrl.isNullOrBlank() && fallbackUrl != url) {
            Log.w("WallpaperRepository", "Primary URL failed ($url), attempting fallback ($fallbackUrl)")
            file = getCachedOrDownloadFile(context, fallbackUrl)
        }
        if (file == null) return@withContext null

        val (screenW, screenH) = WallpaperGlassProvider.getRealWindowSize(context)
        val baseW = if (screenW > 0f) screenW.toInt() else 1080
        val baseH = if (screenH > 0f) screenH.toInt() else 2400
        val targetW = if (reqWidth > 0) reqWidth else maxOf(baseW * 2, 2160)
        val targetH = if (reqHeight > 0) reqHeight else maxOf(baseH * 2, 3840)

        decodeSampledBitmapFromFile(file.absolutePath, targetW, targetH)
    }

    fun isBitmapFramedToDisplay(
        context: Context,
        bitmap: Bitmap,
        viewportWidth: Float = 0f,
        viewportHeight: Float = 0f,
    ): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return false
        val (screenW, screenH) = if (viewportWidth > 0f && viewportHeight > 0f) {
            Pair(viewportWidth, viewportHeight)
        } else {
            WallpaperGlassProvider.getRealWindowSize(context)
        }
        if (screenW <= 0f || screenH <= 0f) return true

        val screenAspect = screenW / screenH
        val bmpAspect = bitmap.width.toFloat() / bitmap.height.toFloat()
        return kotlin.math.abs(screenAspect - bmpAspect) < 0.015f
    }

    fun frameBitmapToDisplay(
        context: Context,
        src: Bitmap,
        scale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        viewportWidth: Float = 0f,
        viewportHeight: Float = 0f,
    ): Bitmap {
        if (src.isRecycled) return src
        val (screenW, screenH) = if (viewportWidth > 0f && viewportHeight > 0f) {
            Pair(viewportWidth, viewportHeight)
        } else {
            WallpaperGlassProvider.getRealWindowSize(context)
        }
        if (screenW <= 0f || screenH <= 0f) return src

        val viewW = screenW
        val viewH = screenH
        val bmpW = src.width.toFloat()
        val bmpH = src.height.toFloat()
        if (bmpW <= 0f || bmpH <= 0f) return src

        // If the bitmap is already framed to screen aspect ratio and no user transform is applied, return src directly
        // ONLY if it does not exceed safe canvas limits or 4K height
        if (scale == 1f && offsetX == 0f && offsetY == 0f) {
            val screenAspect = viewW / viewH
            val bmpAspect = bmpW / bmpH
            if (kotlin.math.abs(screenAspect - bmpAspect) < 0.015f &&
                bmpH >= 1920f &&
                bmpH <= 3840f &&
                src.allocationByteCount <= MAX_CANVAS_BITMAP_BYTES
            ) {
                return src
            }
        }

        return runCatching {
            val baseScale = maxOf(viewW / bmpW, viewH / bmpH)
            val totalScale = baseScale * scale

            val cx = viewW / 2f + offsetX
            val cy = viewH / 2f + offsetY

            val targetH = maxOf(screenH.toInt(), src.height).coerceAtMost(3840)
            val targetW = ((targetH.toFloat() / viewH) * viewW).toInt().coerceAtLeast(1)

            val resultBmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(resultBmp)
            val matrix = Matrix()

            val normFactor = targetH.toFloat() / viewH
            matrix.postTranslate(-bmpW / 2f, -bmpH / 2f)
            matrix.postScale(totalScale * normFactor, totalScale * normFactor)
            matrix.postTranslate(cx * normFactor, cy * normFactor)

            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            canvas.drawBitmap(src, matrix, paint)
            resultBmp
        }.getOrDefault(src)
    }

    @SuppressLint("MissingPermission")
    suspend fun applyWallpaper(
        context: Context,
        item: WallpaperItem,
        flags: Int,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val bitmap = getCachedOrDownloadBitmap(context, item.fullUrl, item.thumbnailUrl)
            ?: return@withContext Result.failure(IllegalStateException("Could not download wallpaper bitmap"))
        val framedBitmap = frameBitmapToDisplay(context, bitmap)
        val result = applyWallpaper(context, item, framedBitmap, flags)
        if (framedBitmap !== bitmap && !bitmap.isRecycled) {
            bitmap.recycle()
        }
        result
    }

    @SuppressLint("MissingPermission")
    suspend fun applyWallpaper(
        context: Context,
        item: WallpaperItem,
        bitmap: Bitmap,
        flags: Int,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        DailyWallpaperManager.markInternalChangeStart()
        try {
            runCatching {
                val effectiveBitmap = bitmap
                val wm = WallpaperManager.getInstance(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    try {
                        wm.setBitmap(effectiveBitmap, null, true, flags)
                    } catch (e: Exception) {
                        if (flags != WallpaperManager.FLAG_SYSTEM) {
                            wm.setBitmap(effectiveBitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                        } else {
                            throw e
                        }
                    }
                } else {
                    wm.setBitmap(effectiveBitmap)
                }

                // Immediately extract primary color from the applied wallpaper
                val extractedColor: Int? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    runCatching {
                        android.app.WallpaperColors.fromBitmap(effectiveBitmap)?.primaryColor?.toArgb()
                    }.getOrNull()
                } else null ?: runCatching {
                    android.graphics.Color.parseColor(item.primaryColorHex)
                }.getOrNull()

                if (extractedColor != null) {
                    _currentPrimaryColor.value = extractedColor
                }

                DailyWallpaperManager.onWallpaperApplied(context, item.id)
                TelemetryManager.trackEvent("wallpaper_applied", mapOf("is_live" to item.isLive))
                notifyWallpaperChanged()
                Unit
            }
        } finally {
            DailyWallpaperManager.markInternalChangeEnd()
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun applyWallpaper(context: Context, fullUrl: String, flags: Int): Result<Unit> = withContext(Dispatchers.IO) {
        DailyWallpaperManager.markInternalChangeStart()
        try {
            runCatching {
                val rawBitmap = getCachedOrDownloadBitmap(context, fullUrl)
                    ?: throw IllegalStateException("Could not download wallpaper bitmap")
                val bitmap = frameBitmapToDisplay(context, rawBitmap)

                val wm = WallpaperManager.getInstance(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    try {
                        wm.setBitmap(bitmap, null, true, flags)
                    } catch (e: Exception) {
                        if (flags != WallpaperManager.FLAG_SYSTEM) {
                            wm.setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                        } else {
                            throw e
                        }
                    }
                } else {
                    wm.setBitmap(bitmap)
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    runCatching {
                        android.app.WallpaperColors.fromBitmap(bitmap)?.primaryColor?.toArgb()?.let {
                            _currentPrimaryColor.value = it
                        }
                    }
                }

                if (bitmap !== rawBitmap && !rawBitmap.isRecycled) {
                    rawBitmap.recycle()
                }

                DailyWallpaperManager.recordCurrentWallpaperIds(context)
                notifyWallpaperChanged()
                Unit
            }
        } finally {
            DailyWallpaperManager.markInternalChangeEnd()
        }
    }

    suspend fun updateLocalCatalogItem(
        context: Context,
        itemId: String,
        newTitle: String,
        newTags: List<String>,
    ) = withContext(Dispatchers.IO) {
        val file = File(cacheDir(context), "wallpaper_catalog.json")
        if (!file.exists()) return@withContext

        runCatching {
            val jsonText = file.readText()
            val root = JSONObject(jsonText)
            val wallpapers = root.optJSONArray("wallpapers") ?: return@withContext

            for (i in 0 until wallpapers.length()) {
                val itemObj = wallpapers.getJSONObject(i)
                if (itemObj.optString("id") == itemId) {
                    if (newTitle.isNotBlank()) {
                        itemObj.put("name", newTitle.trim())
                    }
                    val existingTags = mutableListOf<String>()
                    val tagsArr = itemObj.optJSONArray("tags")
                    if (tagsArr != null) {
                        for (t in 0 until tagsArr.length()) {
                            existingTags.add(tagsArr.getString(t))
                        }
                    }
                    val existingSearch = mutableListOf<String>()
                    val searchArr = itemObj.optJSONArray("search_terms")
                    if (searchArr != null) {
                        for (s in 0 until searchArr.length()) {
                            existingSearch.add(searchArr.getString(s))
                        }
                    }

                    for (tag in newTags) {
                        val cleaned = tag.trim()
                        if (cleaned.isNotBlank()) {
                            if (existingTags.none { it.equals(cleaned, ignoreCase = true) }) {
                                existingTags.add(cleaned)
                            }
                            if (existingSearch.none { it.equals(cleaned, ignoreCase = true) }) {
                                existingSearch.add(cleaned)
                            }
                        }
                    }

                    itemObj.put("tags", JSONArray(existingTags))
                    itemObj.put("search_terms", JSONArray(existingSearch))
                    itemObj.put("classified_by", "manual")
                    itemObj.put("custom_classified", true)
                    break
                }
            }

            file.writeText(root.toString(2))
            notifyWallpaperChanged()
        }
    }

    suspend fun submitClassification(
        context: Context,
        item: WallpaperItem,
        newTitle: String,
        newTags: List<String>,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            // 1. Atualizar o item localmente no cache do app
            updateLocalCatalogItem(context, item.id, newTitle, newTags)

            // 2. Montar Issue estruturada para moderação no GitHub
            val title = "[Sugestão] ${item.id}: $newTitle"
            val body = buildString {
                appendLine("### 🏷️ Sugestão de Classificação Manual de Wallpaper")
                appendLine()
                appendLine("- **ID:** `${item.id}`")
                appendLine("- **Novo Título:** `$newTitle`")
                appendLine("- **Tags Propostas:** ${newTags.joinToString(", ") { "`$it`" }}")
                appendLine()
                appendLine("![Preview](${item.thumbnailUrl})")
                appendLine()
                appendLine("---")
                appendLine("```json")
                appendLine(JSONObject().apply {
                    put("id", item.id)
                    put("name", newTitle)
                    put("tags", JSONArray(newTags))
                    put("classified_by", "manual")
                    put("custom_classified", true)
                }.toString(2))
                appendLine("```")
                appendLine()
                appendLine("> *Para aprovar esta sugestão e atualizar automaticamente o catálogo oficial do repositório, responda com o comentário `/approve` ou adicione a label `approved`.*")
            }

            // 3. Abrir página de nova Issue pré-preenchida no GitHub para confirmação do usuário
            withContext(Dispatchers.Main) {
                val encodedTitle = URLEncoder.encode(title, "UTF-8")
                val encodedBody = URLEncoder.encode(body, "UTF-8")
                val issueUrl = "https://github.com/S-Marcos-S/wallpapers-foss/issues/new?title=$encodedTitle&body=$encodedBody&labels=wallpaper-suggestion"
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(issueUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
            true
        }
    }
}
