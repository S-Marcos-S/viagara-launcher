// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.wallpaper

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import kotlin.math.min

enum class AvoidedPreferenceKind {
    CATEGORY,
    TAG,
}

data class AvoidedPreferenceChip(
    val key: String,
    val label: String,
    val kind: AvoidedPreferenceKind,
    val weight: Float,
)

/**
 * Local-only weighted preference profile for Daily Wallpaper selection.
 *
 * Tracks disliked and liked categories/tags with stop-tag attenuation, gentle decay,
 * bounded storage, and a recent-history ring buffer so disliking a wallpaper immediately
 * pivots to a genuinely different theme and gradually adapts future daily rotations.
 */
data class WallpaperTasteProfile(
    val dislikedTags: Map<String, Float> = emptyMap(),
    val dislikedCategories: Map<String, Float> = emptyMap(),
    val likedTags: Map<String, Float> = emptyMap(),
    val likedCategories: Map<String, Float> = emptyMap(),
    val recentShownIds: List<String> = emptyList(),
) {
    val hasAvoidedPreferences: Boolean
        get() = dislikedCategories.isNotEmpty() || dislikedTags.isNotEmpty()

    val isEmpty: Boolean
        get() = dislikedTags.isEmpty() &&
            dislikedCategories.isEmpty() &&
            likedTags.isEmpty() &&
            likedCategories.isEmpty() &&
            recentShownIds.isEmpty()

    fun recordDislike(item: WallpaperItem): WallpaperTasteProfile {
        val nextDislikedTags = decayAndPrune(dislikedTags, DECAY_FACTOR)
        val nextDislikedCats = decayAndPrune(dislikedCategories, DECAY_FACTOR)
        val nextLikedTags = likedTags.toMutableMap()
        val nextLikedCats = likedCategories.toMutableMap()

        val cat = normalizeTerm(item.category)
        if (isMeaningfulCategory(cat)) {
            nextDislikedCats[cat] = min(MAX_WEIGHT, (nextDislikedCats[cat] ?: 0f) + DISLIKE_CATEGORY_STEP)
            nextLikedCats[cat]?.let { existing ->
                val reduced = existing * 0.5f
                if (reduced < PRUNE_THRESHOLD) nextLikedCats.remove(cat) else nextLikedCats[cat] = reduced
            }
        }

        val itemTags = extractNormalizedTags(item)
        itemTags.forEach { tag ->
            val step = if (tag in GENERIC_STOP_TAGS) DISLIKE_GENERIC_TAG_STEP else DISLIKE_TAG_STEP
            nextDislikedTags[tag] = min(MAX_WEIGHT, (nextDislikedTags[tag] ?: 0f) + step)
            nextLikedTags[tag]?.let { existing ->
                val reduced = existing * 0.5f
                if (reduced < PRUNE_THRESHOLD) nextLikedTags.remove(tag) else nextLikedTags[tag] = reduced
            }
        }

        return copy(
            dislikedTags = trimToMaxEntries(nextDislikedTags, MAX_TRACKED_TAGS),
            dislikedCategories = trimToMaxEntries(nextDislikedCats, MAX_TRACKED_CATEGORIES),
            likedTags = nextLikedTags,
            likedCategories = nextLikedCats,
        )
    }

    fun recordLike(item: WallpaperItem): WallpaperTasteProfile {
        val nextDislikedTags = dislikedTags.toMutableMap()
        val nextDislikedCats = dislikedCategories.toMutableMap()
        val nextLikedTags = decayAndPrune(likedTags, DECAY_FACTOR)
        val nextLikedCats = decayAndPrune(likedCategories, DECAY_FACTOR)

        val cat = normalizeTerm(item.category)
        if (isMeaningfulCategory(cat)) {
            nextLikedCats[cat] = min(MAX_LIKE_WEIGHT, (nextLikedCats[cat] ?: 0f) + LIKE_CATEGORY_STEP)
            nextDislikedCats[cat]?.let { existing ->
                val reduced = existing * 0.35f
                if (reduced < PRUNE_THRESHOLD) nextDislikedCats.remove(cat) else nextDislikedCats[cat] = reduced
            }
        }

        val thematicTags = extractThematicTags(item)
        thematicTags.forEach { tag ->
            nextLikedTags[tag] = min(MAX_LIKE_WEIGHT, (nextLikedTags[tag] ?: 0f) + LIKE_TAG_STEP)
            nextDislikedTags[tag]?.let { existing ->
                val reduced = existing * 0.45f
                if (reduced < PRUNE_THRESHOLD) nextDislikedTags.remove(tag) else nextDislikedTags[tag] = reduced
            }
        }

        return copy(
            dislikedTags = nextDislikedTags,
            dislikedCategories = nextDislikedCats,
            likedTags = trimToMaxEntries(nextLikedTags, MAX_TRACKED_TAGS),
            likedCategories = trimToMaxEntries(nextLikedCats, MAX_TRACKED_CATEGORIES),
        )
    }

    fun recordShown(wallpaperId: String): WallpaperTasteProfile {
        val clean = wallpaperId.trim()
        if (clean.isEmpty()) return this
        val updated = (recentShownIds.filterNot { it == clean } + clean).takeLast(MAX_RECENT_SHOWN)
        return copy(recentShownIds = updated)
    }

    fun removeDislikedTag(tag: String): WallpaperTasteProfile {
        val normalized = normalizeTerm(tag)
        if (normalized !in dislikedTags) return this
        return copy(dislikedTags = dislikedTags - normalized)
    }

    fun removeDislikedCategory(category: String): WallpaperTasteProfile {
        val normalized = normalizeTerm(category)
        if (normalized !in dislikedCategories) return this
        return copy(dislikedCategories = dislikedCategories - normalized)
    }

    /**
     * Scores a candidate wallpaper deterministically (higher is better).
     * Rewards category variety from [currentItem] and liked signals while penalizing
     * disliked categories, top matching disliked tags, and recently shown wallpapers.
     */
    fun scoreCandidate(candidate: WallpaperItem, currentItem: WallpaperItem? = null): Float {
        var score = 0f

        val candCat = normalizeTerm(candidate.category)
        if (isMeaningfulCategory(candCat)) {
            score -= (dislikedCategories[candCat] ?: 0f) * CATEGORY_DISLIKE_MULTIPLIER
            score += (likedCategories[candCat] ?: 0f) * CATEGORY_LIKE_MULTIPLIER
        }

        val candTags = extractNormalizedTags(candidate)
        if (candTags.isNotEmpty()) {
            val topDislikeSum = candTags
                .mapNotNull { dislikedTags[it] }
                .sortedDescending()
                .take(TOP_TAG_MATCH_CAP)
                .sum()
            score -= topDislikeSum * TAG_DISLIKE_MULTIPLIER

            val topLikeSum = candTags
                .mapNotNull { likedTags[it] }
                .sortedDescending()
                .take(TOP_TAG_MATCH_CAP)
                .sum()
            score += topLikeSum * TAG_LIKE_MULTIPLIER
        }

        if (currentItem != null) {
            val curCat = normalizeTerm(currentItem.category)
            if (isMeaningfulCategory(candCat) && isMeaningfulCategory(curCat) && candCat != curCat) {
                score += VARIETY_CATEGORY_BONUS
            }
        }

        if (candidate.id in recentShownIds) {
            score -= RECENT_SHOWN_PENALTY
        }

        return score
    }

    /** Returns the highest-weighted avoided categories and thematic tags for Settings display. */
    fun topAvoidedChips(limit: Int = 12): List<AvoidedPreferenceChip> {
        val catChips = dislikedCategories
            .filter { (cat, weight) -> isMeaningfulCategory(cat) && weight >= CHIP_MIN_WEIGHT }
            .map { (cat, weight) ->
                AvoidedPreferenceChip(
                    key = cat,
                    label = formatChipLabel(cat),
                    kind = AvoidedPreferenceKind.CATEGORY,
                    weight = weight + 0.5f,
                )
            }

        val tagChips = dislikedTags
            .filter { (tag, weight) ->
                tag !in GENERIC_STOP_TAGS &&
                    tag !in dislikedCategories &&
                    weight >= CHIP_MIN_WEIGHT
            }
            .map { (tag, weight) ->
                AvoidedPreferenceChip(
                    key = tag,
                    label = "#$tag",
                    kind = AvoidedPreferenceKind.TAG,
                    weight = weight,
                )
            }

        return (catChips + tagChips)
            .sortedWith(compareByDescending<AvoidedPreferenceChip> { it.weight }.thenBy { it.label })
            .take(limit)
    }

    fun toJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("dislikedTags", mapToJsonObject(dislikedTags))
        root.put("dislikedCategories", mapToJsonObject(dislikedCategories))
        root.put("likedTags", mapToJsonObject(likedTags))
        root.put("likedCategories", mapToJsonObject(likedCategories))
        root.put("recentShownIds", JSONArray(recentShownIds))
        return root.toString()
    }

    companion object {
        val Empty = WallpaperTasteProfile()

        private const val DECAY_FACTOR = 0.96f
        private const val PRUNE_THRESHOLD = 0.15f
        private const val MAX_WEIGHT = 6.0f
        private const val MAX_LIKE_WEIGHT = 5.0f
        private const val MAX_TRACKED_TAGS = 120
        private const val MAX_TRACKED_CATEGORIES = 32
        private const val MAX_RECENT_SHOWN = 30
        private const val TOP_TAG_MATCH_CAP = 3
        private const val CHIP_MIN_WEIGHT = 0.4f

        private const val DISLIKE_CATEGORY_STEP = 1.5f
        private const val DISLIKE_TAG_STEP = 1.0f
        private const val DISLIKE_GENERIC_TAG_STEP = 0.2f
        private const val LIKE_CATEGORY_STEP = 1.0f
        private const val LIKE_TAG_STEP = 0.7f

        private const val CATEGORY_DISLIKE_MULTIPLIER = 3.0f
        private const val TAG_DISLIKE_MULTIPLIER = 1.5f
        private const val CATEGORY_LIKE_MULTIPLIER = 1.2f
        private const val TAG_LIKE_MULTIPLIER = 0.6f
        private const val VARIETY_CATEGORY_BONUS = 2.0f
        private const val RECENT_SHOWN_PENALTY = 4.0f

        private val GENERIC_CATEGORIES = setOf("", "all", "favorites", "images", "image", "live", "video", "outros", "other")

        // Broad technical or pure-color tags are attenuated so disliking one wallpaper never bans half the catalog.
        private val GENERIC_STOP_TAGS = setOf(
            "4k", "8k", "hd", "uhd", "fhd", "wallpaper", "wallpapers", "background", "fundo",
            "mobile", "phone", "celular", "vertical", "portrait", "amoled", "oled",
            "dark", "light", "bright", "night", "day", "escuro", "claro", "noite", "dia",
            "black", "white", "blue", "red", "green", "yellow", "purple", "pink", "orange", "gray", "grey",
            "preto", "branco", "azul", "vermelho", "verde", "amarelo", "roxo", "rosa", "laranja", "cinza",
            "color", "colorful", "colorido", "vibrant", "vibrante", "aesthetic", "estetico",
            "art", "arte", "digital", "illustration", "ilustracao", "epic", "epico", "cool",
        )

        private val DIACRITICS_REGEX = Regex("\\p{Mn}+")

        fun normalizeTerm(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val decomposed = Normalizer.normalize(raw.trim().lowercase(), Normalizer.Form.NFD)
            return DIACRITICS_REGEX.replace(decomposed, "").trim()
        }

        fun isMeaningfulCategory(normalizedCategory: String): Boolean =
            normalizedCategory.isNotEmpty() && normalizedCategory !in GENERIC_CATEGORIES

        fun extractNormalizedTags(item: WallpaperItem): Set<String> {
            return item.tags
                .asSequence()
                .map(::normalizeTerm)
                .filter { it.length >= 2 }
                .toSet()
        }

        fun extractThematicTags(item: WallpaperItem): Set<String> {
            return extractNormalizedTags(item)
                .filterNot { it in GENERIC_STOP_TAGS }
                .toSet()
        }

        fun fromJson(raw: String?): WallpaperTasteProfile {
            if (raw.isNullOrBlank()) return Empty
            return runCatching {
                val root = JSONObject(raw)
                val recentArr = root.optJSONArray("recentShownIds")
                val recent = buildList {
                    if (recentArr != null) {
                        for (i in 0 until recentArr.length()) {
                            val id = recentArr.optString(i).trim()
                            if (id.isNotEmpty()) add(id)
                        }
                    }
                }.takeLast(MAX_RECENT_SHOWN)

                WallpaperTasteProfile(
                    dislikedTags = jsonObjectToMap(root.optJSONObject("dislikedTags")),
                    dislikedCategories = jsonObjectToMap(root.optJSONObject("dislikedCategories")),
                    likedTags = jsonObjectToMap(root.optJSONObject("likedTags")),
                    likedCategories = jsonObjectToMap(root.optJSONObject("likedCategories")),
                    recentShownIds = recent,
                )
            }.getOrDefault(Empty)
        }

        private fun formatChipLabel(category: String): String = when (category) {
            "oled" -> "OLED"
            "games" -> "Games"
            else -> category.replace('_', ' ').replaceFirstChar { it.uppercase() }
        }

        private fun decayAndPrune(source: Map<String, Float>, factor: Float): MutableMap<String, Float> {
            val out = LinkedHashMap<String, Float>(source.size)
            source.forEach { (k, v) ->
                val decayed = v * factor
                if (decayed >= PRUNE_THRESHOLD) {
                    out[k] = decayed
                }
            }
            return out
        }

        private fun trimToMaxEntries(map: Map<String, Float>, maxEntries: Int): Map<String, Float> {
            if (map.size <= maxEntries) return map
            return map.entries
                .sortedByDescending { it.value }
                .take(maxEntries)
                .associate { it.key to it.value }
        }

        private fun mapToJsonObject(map: Map<String, Float>): JSONObject {
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v.toDouble()) }
            return obj
        }

        private fun jsonObjectToMap(obj: JSONObject?): Map<String, Float> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, Float>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val rawKey = keys.next()
                val k = normalizeTerm(rawKey)
                val v = obj.optDouble(rawKey, 0.0).toFloat()
                if (k.isNotEmpty() && v >= PRUNE_THRESHOLD) {
                    out[k] = v.coerceAtMost(MAX_WEIGHT)
                }
            }
            return out
        }
    }
}

/**
 * Local persistence wrapper for [WallpaperTasteProfile] using SharedPreferences + StateFlow.
 */
object WallpaperTasteStore {
    private const val PREFS_NAME = "wallpaper_taste_prefs"
    private const val KEY_PROFILE_JSON = "taste_profile_json"

    private val _profile = MutableStateFlow(WallpaperTasteProfile.Empty)
    val profile: StateFlow<WallpaperTasteProfile> = _profile.asStateFlow()

    @Volatile
    private var loaded = false

    fun getProfile(context: Context): WallpaperTasteProfile {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _profile.value = WallpaperTasteProfile.fromJson(prefs.getString(KEY_PROFILE_JSON, null))
                    loaded = true
                }
            }
        }
        return _profile.value
    }

    private fun update(context: Context, transform: (WallpaperTasteProfile) -> WallpaperTasteProfile): WallpaperTasteProfile {
        synchronized(this) {
            val current = getProfile(context)
            val next = transform(current)
            _profile.value = next
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(KEY_PROFILE_JSON, next.toJson()).commit()
            return next
        }
    }

    fun recordDislike(context: Context, item: WallpaperItem): WallpaperTasteProfile =
        update(context) { it.recordDislike(item) }

    fun recordLike(context: Context, item: WallpaperItem): WallpaperTasteProfile =
        update(context) { it.recordLike(item) }

    fun recordShown(context: Context, wallpaperId: String): WallpaperTasteProfile =
        update(context) { it.recordShown(wallpaperId) }

    fun removeAvoidedTag(context: Context, tag: String): WallpaperTasteProfile =
        update(context) { it.removeDislikedTag(tag) }

    fun removeAvoidedCategory(context: Context, category: String): WallpaperTasteProfile =
        update(context) { it.removeDislikedCategory(category) }

    fun clearAll(context: Context): WallpaperTasteProfile =
        update(context) { WallpaperTasteProfile.Empty }
}
