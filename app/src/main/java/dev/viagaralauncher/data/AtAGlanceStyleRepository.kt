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
 * Fetches, caches, and parses remote At a Glance styles hosted in the GitHub repository
 * (`at_a_glance/catalog.json` and `at_a_glance/styles/<id>.json`), following the same
 * zero-app-update offline-safe architecture as [IconThemeRepository] and
 * [dev.viagaralauncher.clock.ClockRepository].
 */
object AtAGlanceStyleRepository {

    private const val GITHUB_RAW_BASE =
        "https://raw.githubusercontent.com/S-Marcos-S/viagara-launcher/main/at_a_glance"
    private const val REMOTE_CATALOG_URL =
        "$GITHUB_RAW_BASE/catalog.json"

    private val _styles = MutableStateFlow<List<AtAGlanceStyleDefinition>>(listOf(AtAGlanceStyleDefinition.Default))
    val styles: StateFlow<List<AtAGlanceStyleDefinition>> = _styles.asStateFlow()

    private val localLoaded = AtomicBoolean(false)

    @Volatile
    private var lastRemoteFetchMs = 0L
    private const val MIN_AUTO_REFRESH_INTERVAL_MS = 30 * 60 * 1000L

    private fun rootDir(context: Context): File {
        val dir = File(context.filesDir, "at_a_glance")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun stylesDir(context: Context): File {
        val dir = File(rootDir(context), "styles")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Synchronously loads cached (or bundled asset) At a Glance styles once so the active style
     * renders cleanly on the very first frame without waiting for network I/O.
     */
    fun ensureLocalLoaded(context: Context) {
        if (!localLoaded.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        val catalogFile = File(rootDir(appCtx), "catalog.json")
        val assetJson = runCatching {
            appCtx.assets.open("at_a_glance/catalog.json").bufferedReader().use { it.readText() }
        }.getOrNull()?.takeIf { isValidCatalogJson(it) }
        val assetVersion = assetJson?.let(::catalogVersion) ?: 0
        val cachedJson = catalogFile.takeIf { it.exists() }?.let { file ->
            runCatching { file.readText() }.getOrNull()?.takeIf { isValidCatalogJson(it) }
        }
        val cachedVersion = cachedJson?.let(::catalogVersion) ?: 0
        val effectiveJson = when {
            cachedJson != null && cachedVersion >= assetVersion -> cachedJson
            assetJson != null -> assetJson
            else -> cachedJson
        }
        if (!effectiveJson.isNullOrBlank()) {
            val parsed = parseCatalogSync(appCtx, effectiveJson, allowNetworkForStyles = false)
            if (parsed.isNotEmpty()) {
                _styles.value = parsed
            }
        }
    }

    /**
     * Fetches the latest `at_a_glance/catalog.json` and any external `styles/<id>.json` files
     * from GitHub over HTTPS, caches them locally, and publishes the updated list to [styles].
     */
    suspend fun refreshCatalog(context: Context, force: Boolean = false): List<AtAGlanceStyleDefinition> =
        withContext(Dispatchers.IO) {
            val appCtx = context.applicationContext
            ensureLocalLoaded(appCtx)

            val now = System.currentTimeMillis()
            if (!force && lastRemoteFetchMs > 0L && now - lastRemoteFetchMs < MIN_AUTO_REFRESH_INTERVAL_MS) {
                return@withContext _styles.value
            }

            val catalogFile = File(rootDir(appCtx), "catalog.json")
            val assetJson = runCatching {
                appCtx.assets.open("at_a_glance/catalog.json").bufferedReader().use { it.readText() }
            }.getOrNull()?.takeIf { isValidCatalogJson(it) }
            val assetVersion = assetJson?.let(::catalogVersion) ?: 0

            val remoteJson = fetchHttpsText("$REMOTE_CATALOG_URL?t=$now")
            val validRemoteJson = remoteJson?.takeIf { isValidCatalogJson(it) }
            val remoteVersion = validRemoteJson?.let(::catalogVersion) ?: 0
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
                else -> return@withContext _styles.value
            }

            val parsed = parseCatalogSync(
                context = appCtx,
                jsonText = effectiveJson,
                allowNetworkForStyles = useRemote,
            )
            if (useRemote) {
                pruneOrphanedStyleFiles(appCtx, parsed)
            }
            if (parsed.isNotEmpty()) {
                _styles.value = parsed
            }
            _styles.value
        }

    fun resolveStyle(
        styleId: String?,
        available: List<AtAGlanceStyleDefinition>,
    ): AtAGlanceStyleDefinition {
        if (styleId.isNullOrBlank()) {
            return available.firstOrNull { it.id == AtAGlanceStyleDefinition.DEFAULT_ID }
                ?: AtAGlanceStyleDefinition.Default
        }
        return available.firstOrNull { it.id == styleId }
            ?: available.firstOrNull { it.id == AtAGlanceStyleDefinition.DEFAULT_ID }
            ?: AtAGlanceStyleDefinition.Default
    }

    internal fun catalogVersion(jsonText: String): Int =
        runCatching { JSONObject(jsonText).optInt("version", 1) }.getOrDefault(1)

    internal fun isValidCatalogJson(jsonText: String): Boolean {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return false
        return root.optJSONArray("styles") != null
    }

    private fun pruneOrphanedStyleFiles(context: Context, activeStyles: List<AtAGlanceStyleDefinition>) {
        val activeFileNames = activeStyles.mapNotNull { style ->
            SecurityValidators.sanitizePathSegment(style.id)?.let { "$it.json" }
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
    ): List<AtAGlanceStyleDefinition> {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return emptyList()
        val array = root.optJSONArray("styles") ?: JSONArray()
        val results = mutableListOf<AtAGlanceStyleDefinition>()
        val seenIds = mutableSetOf<String>()

        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            val rawId = entry.optString("id").trim()
            if (rawId.isBlank() || !seenIds.add(rawId)) continue

            val styleObj = resolveStyleObject(context, rawId, entry, allowNetworkForStyles)
            val parsed = parseStyleJsonObject(entry, styleObj) ?: continue
            results.add(parsed)
        }
        return results
    }

    private fun resolveStyleObject(
        context: Context,
        styleId: String,
        catalogEntry: JSONObject,
        allowNetwork: Boolean,
    ): JSONObject {
        val safeId = SecurityValidators.sanitizePathSegment(styleId) ?: return catalogEntry
        val cacheFile = File(stylesDir(context), "$safeId.json")

        val styleUrl = catalogEntry.optString("styleJsonUrl").trim()
        val effectiveUrl = styleUrl.ifBlank { "$GITHUB_RAW_BASE/styles/$safeId.json" }

        if (allowNetwork) {
            val downloaded = fetchHttpsText("$effectiveUrl?t=${System.currentTimeMillis()}")
            if (!downloaded.isNullOrBlank()) {
                val parsed = runCatching { JSONObject(downloaded) }.getOrNull()
                if (parsed != null) {
                    runCatching { cacheFile.writeText(downloaded) }
                    return parsed
                }
            }
        }

        if (cacheFile.exists()) {
            val cached = runCatching { JSONObject(cacheFile.readText()) }.getOrNull()
            if (cached != null) return cached
        }

        val assetObj = runCatching {
            val text = context.assets.open("at_a_glance/styles/$safeId.json").bufferedReader().use { it.readText() }
            JSONObject(text)
        }.getOrNull()
        if (assetObj != null) return assetObj

        return catalogEntry
    }

    internal fun parseStyleJson(jsonText: String): AtAGlanceStyleDefinition? {
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        return parseStyleJsonObject(obj, obj)
    }

    internal fun parseStyleJsonObject(
        catalogEntry: JSONObject,
        styleObj: JSONObject,
    ): AtAGlanceStyleDefinition? {
        val id = styleObj.optString("id").ifBlank { catalogEntry.optString("id") }.trim()
        if (id.isBlank()) return null
        val name = styleObj.optString("name").ifBlank { catalogEntry.optString("name", id) }.trim()
        val author = styleObj.optString("author").ifBlank { catalogEntry.optString("author", "Viagara Team") }.trim()
        val description = styleObj.optString("description").ifBlank { catalogEntry.optString("description", "") }.trim()

        val tagsArr = styleObj.optJSONArray("tags") ?: catalogEntry.optJSONArray("tags")
        val tags = buildList {
            if (tagsArr != null) {
                for (i in 0 until tagsArr.length()) {
                    val tag = tagsArr.optString(i).trim()
                    if (tag.isNotEmpty()) add(tag)
                }
            }
        }

        fun optCleanHex(key: String): String? =
            styleObj.optString(key, "").trim().takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }

        return AtAGlanceStyleDefinition(
            id = id,
            name = name,
            author = author,
            description = description,
            layout = styleObj.optString("layout", "classic").trim().lowercase(),
            alignment = styleObj.optString("alignment", "start").trim().lowercase(),
            datePattern = styleObj.optString("datePattern", "EEEMMMd").trim().ifBlank { "EEEMMMd" },
            dateUppercase = styleObj.optBoolean("dateUppercase", false),
            dateFontSizeSp = styleObj.optDouble("dateFontSizeSp", 21.0).toFloat().coerceIn(12f, 44f),
            dateFontWeight = styleObj.optString("dateFontWeight", "medium").trim().lowercase(),
            dateFontFamily = styleObj.optString("dateFontFamily", "default").trim().lowercase(),
            dateFontStyle = styleObj.optString("dateFontStyle", "normal").trim().lowercase(),
            dateLetterSpacingSp = styleObj.optDouble("dateLetterSpacingSp", -0.3).toFloat().coerceIn(-2f, 6f),
            subtitleFontSizeSp = styleObj.optDouble("subtitleFontSizeSp", 14.0).toFloat().coerceIn(11f, 20f),
            subtitleFontWeight = styleObj.optString("subtitleFontWeight", "normal").trim().lowercase(),
            subtitleFontFamily = styleObj.optString("subtitleFontFamily", "default").trim().lowercase(),
            subtitleLetterSpacingSp = styleObj.optDouble("subtitleLetterSpacingSp", 0.0).toFloat().coerceIn(-1f, 4f),
            subtitleOpacity = styleObj.optDouble("subtitleOpacity", 0.90).toFloat().coerceIn(0.45f, 1.0f),
            showSubtitleIcon = styleObj.optBoolean("showSubtitleIcon", true),
            showAccentBar = styleObj.optBoolean("showAccentBar", false),
            accentBarWidthDp = styleObj.optDouble("accentBarWidthDp", 2.5).toFloat().coerceIn(1f, 5f),
            showDivider = styleObj.optBoolean("showDivider", false),
            containerSurface = styleObj.optString("containerSurface", "none").trim().lowercase(),
            containerCornerDp = styleObj.optDouble("containerCornerDp", 18.0).toFloat().coerceIn(0f, 32f),
            containerAlpha = styleObj.optDouble("containerAlpha", 0.16).toFloat().coerceIn(0f, 0.7f),
            containerBorderAlpha = styleObj.optDouble("containerBorderAlpha", 0.24).toFloat().coerceIn(0f, 0.8f),
            indicatorStyle = styleObj.optString("indicatorStyle", "pills").trim().lowercase(),
            dateColorHex = optCleanHex("dateColorHex"),
            accentColorHex = optCleanHex("accentColorHex"),
            spacingDp = styleObj.optDouble("spacingDp", 4.0).toFloat().coerceIn(1f, 12f),
            tags = tags,
        )
    }

    private fun fetchHttpsText(urlString: String): String? {
        return runCatching {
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
}
