// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.data

import android.content.Context
import dev.viagaralauncher.security.SecurityValidators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Fetches, caches, and parses remote icon theme styles hosted in the GitHub repository
 * (`icon_themes/catalog.json` and optional `icon_themes/styles/<id>.json`), following the
 * same zero-app-update architecture as [dev.viagaralauncher.clock.ClockRepository].
 */
object IconThemeRepository {

    private const val GITHUB_RAW_BASE =
        "https://raw.githubusercontent.com/S-Marcos-S/viagara-launcher/main/icon_themes"
    private const val REMOTE_CATALOG_URL =
        "$GITHUB_RAW_BASE/catalog.json"

    private val builtInIds = ThemedIconStyle.entries.map { it.name.lowercase() }.toSet()

    private val _themes = MutableStateFlow<List<RemoteIconThemeDefinition>>(emptyList())
    val themes: StateFlow<List<RemoteIconThemeDefinition>> = _themes.asStateFlow()

    private val localLoaded = AtomicBoolean(false)
    @Volatile
    private var lastRemoteFetchMs = 0L
    private const val MIN_AUTO_REFRESH_INTERVAL_MS = 30 * 60 * 1000L // 30 minutes for background sync

    private fun iconThemesDir(context: Context): File {
        val dir = File(context.filesDir, "icon_themes")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun stylesDir(context: Context): File {
        val dir = File(iconThemesDir(context), "styles")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Synchronously loads cached (or bundled asset) icon themes once so the selected remote
     * icon theme renders on the very first frame without waiting for the network.
     */
    fun ensureLocalLoaded(context: Context) {
        if (!localLoaded.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        val catalogFile = File(iconThemesDir(appCtx), "catalog.json")
        val assetJson = runCatching {
            appCtx.assets.open("icon_themes/catalog.json").bufferedReader().use { it.readText() }
        }.getOrNull()?.takeIf { isValidCatalogJson(it) }
        val assetVersion = assetJson?.let(::catalogVersion) ?: 0
        val cachedJson = catalogFile.takeIf { it.exists() }?.let { file ->
            runCatching { file.readText() }.getOrNull()?.takeIf { isValidCatalogJson(it) }
        }
        val cachedVersion = cachedJson?.let(::catalogVersion) ?: 0
        val jsonText = when {
            cachedJson != null && cachedVersion >= assetVersion -> cachedJson
            assetJson != null -> assetJson
            else -> cachedJson
        }
        if (!jsonText.isNullOrBlank()) {
            val parsed = parseCatalogSync(appCtx, jsonText, allowNetworkForStyles = false)
            _themes.value = parsed
        }
    }

    /**
     * Fetches the latest `icon_themes/catalog.json` (and any external `styles/<id>.json` files)
     * from GitHub over HTTPS, caches them locally, and publishes the updated list to [themes].
     */
    suspend fun refreshCatalog(context: Context, force: Boolean = false): List<RemoteIconThemeDefinition> =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            ensureLocalLoaded(appCtx)

            val now = System.currentTimeMillis()
            if (!force && lastRemoteFetchMs > 0L && now - lastRemoteFetchMs < MIN_AUTO_REFRESH_INTERVAL_MS) {
                return@withContext _themes.value
            }

            val catalogFile = File(iconThemesDir(appCtx), "catalog.json")
            val assetJson = runCatching {
                appCtx.assets.open("icon_themes/catalog.json").bufferedReader().use { it.readText() }
            }.getOrNull()?.takeIf { isValidCatalogJson(it) }
            val assetVersion = assetJson?.let(::catalogVersion) ?: 0

            val remoteJson = fetchHttpsText("$REMOTE_CATALOG_URL?t=$now")
            val validRemoteJson = remoteJson?.takeIf { isValidCatalogJson(it) }
            val remoteVersion = validRemoteJson?.let(::catalogVersion) ?: 0
            // Prefer the bundled catalog when an app build (e.g. test/beta) carries a newer
            // schema/catalog version than the currently live `main` branch.
            val useRemote = validRemoteJson != null && remoteVersion >= assetVersion
            if (useRemote && validRemoteJson != null) {
                runCatching { catalogFile.writeText(validRemoteJson) }
                lastRemoteFetchMs = now
            }

            val cachedJson = catalogFile.takeIf { it.exists() }?.let { file ->
                runCatching { file.readText() }.getOrNull()?.takeIf { isValidCatalogJson(it) }
            }
            val cachedVersion = cachedJson?.let(::catalogVersion) ?: 0

            val effectiveJson = when {
                useRemote && validRemoteJson != null -> validRemoteJson
                cachedJson != null && cachedVersion >= assetVersion -> cachedJson
                assetJson != null -> assetJson
                cachedJson != null -> cachedJson
                else -> return@withContext _themes.value
            }

            val parsed = parseCatalogSync(
                context = appCtx,
                jsonText = effectiveJson,
                allowNetworkForStyles = useRemote,
            )
            if (useRemote) {
                pruneOrphanedStyleFiles(appCtx, parsed)
            }
            _themes.value = parsed
            parsed
        }

    internal fun catalogVersion(jsonText: String): Int =
        runCatching { JSONObject(jsonText).optInt("version", 1) }.getOrDefault(1)

    internal fun isValidCatalogJson(jsonText: String): Boolean {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return false
        return root.optJSONArray("themes") != null || root.optJSONArray("icon_themes") != null
    }

    private fun pruneOrphanedStyleFiles(context: Context, activeThemes: List<RemoteIconThemeDefinition>) {
        val activeFileNames = activeThemes.mapNotNull { theme ->
            SecurityValidators.sanitizePathSegment(theme.id)?.let { "$it.json" }
        }.toSet()
        runCatching {
            stylesDir(context).listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".json") && file.name !in activeFileNames) {
                    file.delete()
                }
            }
        }
    }

    private fun parseCatalogSync(
        context: Context,
        jsonText: String,
        allowNetworkForStyles: Boolean,
    ): List<RemoteIconThemeDefinition> {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("themes") ?: root.optJSONArray("icon_themes") ?: JSONArray()
        val results = mutableListOf<RemoteIconThemeDefinition>()
        val seenIds = mutableSetOf<String>()

        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            val rawId = entry.optString("id").trim()
            if (rawId.isBlank()) continue
            if (rawId.lowercase() in builtInIds) continue
            if (!seenIds.add(rawId)) continue

            val styleObj = resolveStyleObject(context, rawId, entry, allowNetworkForStyles)
            val definition = parseThemeObject(entry, styleObj) ?: continue
            results.add(definition)
        }
        return results
    }

    private fun resolveStyleObject(
        context: Context,
        themeId: String,
        catalogEntry: JSONObject,
        allowNetwork: Boolean,
    ): JSONObject {
        // Inline style fields directly inside catalog.json require zero extra network round-trips
        val hasInlineStyle = catalogEntry.has("background") ||
            catalogEntry.has("glyph") ||
            catalogEntry.has("renderMode") ||
            catalogEntry.has("glass")
        val explicitStyleUrl = catalogEntry.optString("styleJsonUrl").takeIf { it.isNotBlank() }
        if (hasInlineStyle && explicitStyleUrl == null) {
            return catalogEntry
        }

        val safeId = SecurityValidators.sanitizePathSegment(themeId) ?: return catalogEntry
        val localFile = File(stylesDir(context), "$safeId.json")

        if (allowNetwork) {
            val timestamp = System.currentTimeMillis()
            val remoteUrl = if (explicitStyleUrl != null) {
                val sep = if (explicitStyleUrl.contains('?')) '&' else '?'
                "$explicitStyleUrl${sep}t=$timestamp"
            } else {
                "$GITHUB_RAW_BASE/styles/$safeId.json?t=$timestamp"
            }
            val fetched = fetchHttpsText(remoteUrl)
            if (!fetched.isNullOrBlank()) {
                val parsed = runCatching { JSONObject(fetched) }.getOrNull()
                if (parsed != null) {
                    runCatching { localFile.writeText(fetched) }
                    return parsed
                }
            }
        }

        if (localFile.exists()) {
            val cached = runCatching { JSONObject(localFile.readText()) }.getOrNull()
            if (cached != null) return cached
        }

        val assetJson = runCatching {
            context.assets.open("icon_themes/styles/$safeId.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        if (!assetJson.isNullOrBlank()) {
            val parsed = runCatching { JSONObject(assetJson) }.getOrNull()
            if (parsed != null) return parsed
        }

        return catalogEntry
    }

    internal fun parseCatalogJsonForTest(jsonText: String): List<RemoteIconThemeDefinition> {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("themes") ?: root.optJSONArray("icon_themes") ?: return emptyList()
        val list = mutableListOf<RemoteIconThemeDefinition>()
        val seen = mutableSetOf<String>()
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            val id = entry.optString("id").trim()
            if (id.isBlank() || id.lowercase() in builtInIds || !seen.add(id)) continue
            parseThemeObject(entry, entry)?.let(list::add)
        }
        return list
    }

    internal fun parseThemeObject(
        meta: JSONObject,
        style: JSONObject,
    ): RemoteIconThemeDefinition? {
        val id = meta.optString("id").ifBlank { style.optString("id") }.trim()
        val name = meta.optString("name").ifBlank { style.optString("name") }.trim()
        if (id.isBlank() || name.isBlank()) return null

        val bg = style.optJSONObject("background")
        val border = style.optJSONObject("border")
        val glyph = style.optJSONObject("glyph")
        val glass = style.optJSONObject("glass")
        val folder = style.optJSONObject("folder")

        return RemoteIconThemeDefinition(
            id = id,
            name = name,
            namePt = meta.optString("namePt").ifBlank { style.optString("namePt") }.takeIf { it.isNotBlank() },
            author = meta.optString("author").ifBlank { style.optString("author", "Viagara Team") },
            description = meta.optString("description").ifBlank { style.optString("description", "") },
            renderMode = style.optString("renderMode", "container").lowercase(),
            backgroundType = bg?.optString("type", "solid")?.lowercase() ?: "solid",
            backgroundColor = bg?.optString("color", "secondaryContainer") ?: "secondaryContainer",
            backgroundGradientEndColor = bg?.optString("gradientEndColor")?.takeIf { it.isNotBlank() },
            backgroundGradientAngle = bg?.optDouble("gradientAngle", 135.0)?.toFloat() ?: 135f,
            backgroundAlpha = bg?.optDouble("alpha", 1.0)?.toFloat()?.coerceIn(0f, 1f) ?: 1f,
            borderWidthDp = border?.optDouble("widthDp", 0.0)?.toFloat()?.coerceIn(0f, 6f) ?: 0f,
            borderColor = border?.optString("color")?.takeIf { it.isNotBlank() },
            borderAlpha = border?.optDouble("alpha", 1.0)?.toFloat()?.coerceIn(0f, 1f) ?: 1f,
            glyphColor = glyph?.optString("color", "primary") ?: "primary",
            glyphGradientEndColor = glyph?.optString("gradientEndColor")?.takeIf { it.isNotBlank() },
            glyphAlpha = glyph?.optDouble("alpha", 1.0)?.toFloat()?.coerceIn(0f, 1f) ?: 1f,
            glyphScaleCircle = glyph?.optDouble("scaleCircle", 0.68)?.toFloat()?.coerceIn(0.4f, 1f) ?: 0.68f,
            glyphScaleDefault = glyph?.optDouble("scaleDefault", 0.74)?.toFloat()?.coerceIn(0.4f, 1f) ?: 0.74f,
            glyphGlowRadiusDp = glyph?.optDouble("glowRadiusDp", 0.0)?.toFloat()?.coerceIn(0f, 16f) ?: 0f,
            glyphGlowColor = glyph?.optString("glowColor")?.takeIf { it.isNotBlank() },
            glyphGlowAlpha = glyph?.optDouble("glowAlpha", 0.45)?.toFloat()?.coerceIn(0f, 1f) ?: 0.45f,
            glassRefraction = glass?.optDouble("refraction", 0.85)?.toFloat()?.coerceIn(0f, 2f) ?: 0.85f,
            glassDepth = glass?.optDouble("depth", 0.85)?.toFloat()?.coerceIn(0f, 2f) ?: 0.85f,
            glassDispersion = glass?.optDouble("dispersion", 0.7)?.toFloat()?.coerceIn(0f, 2f) ?: 0.7f,
            glassVibrancy = glass?.optDouble("vibrancy", 0.0)?.toFloat()?.coerceIn(-1f, 1f) ?: 0f,
            glassRim = glass?.optDouble("rim", 0.85)?.toFloat()?.coerceIn(0f, 2f) ?: 0.85f,
            glassTintOpacity = glass?.optInt("tintOpacity", 20)?.coerceIn(0, 100) ?: 20,
            glassOutlineWidth = glass?.optDouble("outlineWidth", 0.75)?.toFloat()?.coerceIn(0f, 4f) ?: 0.75f,
            glassOutlineOpacity = glass?.optDouble("outlineOpacity", 0.18)?.toFloat()?.coerceIn(0f, 1f) ?: 0.18f,
            folderBackgroundColor = folder?.optString("backgroundColor")?.takeIf { it.isNotBlank() },
            folderBackgroundAlpha = folder?.optDouble("backgroundAlpha", 0.88)?.toFloat()?.coerceIn(0f, 1f) ?: 0.88f,
            folderBorderColor = folder?.optString("borderColor")?.takeIf { it.isNotBlank() },
            folderBorderAlpha = folder?.optDouble("borderAlpha", 0.32)?.toFloat()?.coerceIn(0f, 1f) ?: 0.32f,
            glyphSource = glyph?.optString("source", "monochrome")?.lowercase() ?: "monochrome",
            glyphOutlineWidthDp = glyph?.optDouble("outlineWidthDp", 0.0)?.toFloat()?.coerceIn(0f, 8f) ?: 0f,
            glyphOutlineColor = glyph?.optString("outlineColor")?.takeIf { it.isNotBlank() },
            glyphShadowRadiusDp = glyph?.optDouble("shadowRadiusDp", 0.0)?.toFloat()?.coerceIn(0f, 12f) ?: 0f,
            glyphShadowAlpha = glyph?.optDouble("shadowAlpha", 0.32)?.toFloat()?.coerceIn(0f, 1f) ?: 0.32f,
            dotGridSize = glyph?.optInt("dotGridSize", 13)?.coerceIn(8, 24) ?: 13,
            backgroundEffect = bg?.optString("effect", "none")?.lowercase() ?: "none",
            backgroundColorSource = bg?.optString("colorSource", "theme")?.lowercase() ?: "theme",
        )
    }

    private fun fetchHttpsText(urlString: String): String? = runCatching {
        val conn = SecurityValidators.openHttpsWithRedirects(
            urlString = urlString,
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
    }.getOrNull()
}
