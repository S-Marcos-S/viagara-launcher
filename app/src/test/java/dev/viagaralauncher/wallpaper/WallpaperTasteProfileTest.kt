// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperTasteProfileTest {

    private fun wp(
        id: String,
        category: String = "images",
        tags: List<String> = emptyList(),
    ) = WallpaperItem(
        id = id,
        name = "Wallpaper $id",
        author = "Author",
        thumbnailUrl = "https://example.com/$id-thumb.webp",
        fullUrl = "https://example.com/$id-full.jpg",
        category = category,
        tags = tags,
    )

    @Test
    fun `dislike immediately contrasts category and thematic tags over consecutive similar items`() {
        val catalog = listOf(
            wp("marvel_1", category = "fantasy", tags = listOf("marvel", "thor", "dark", "4k")),
            wp("marvel_2", category = "fantasy", tags = listOf("marvel", "avengers", "dark")),
            wp("thor_cross", category = "anime", tags = listOf("thor", "lightning", "4k")),
            wp("nature_1", category = "nature", tags = listOf("forest", "mountain", "dark", "4k")),
            wp("minimal_1", category = "minimal", tags = listOf("geometry", "clean")),
        )

        val profile = WallpaperTasteProfile.Empty.recordDislike(catalog[0])
        val next = DailyWallpaperManager.selectNextWallpaper(
            allStatic = catalog,
            dislikedIds = setOf("marvel_1"),
            currentId = "marvel_1",
            isUserDislike = true,
            tasteProfile = profile,
        )

        assertNotNull(next)
        assertEquals("nature_1", next?.id)
        assertNotEquals("fantasy", next?.category)
    }

    @Test
    fun `generic stop-tags are attenuated and do not penalize unrelated dark 4k wallpapers`() {
        val dislikedHero = wp("hero_1", category = "games", tags = listOf("cyberpunk", "dark", "4k", "blue"))
        val anotherHero = wp("hero_2", category = "games", tags = listOf("cyberpunk", "neon"))
        val darkNature = wp("nature_dark", category = "nature", tags = listOf("forest", "dark", "4k", "blue"))

        val profile = WallpaperTasteProfile.Empty.recordDislike(dislikedHero)

        assertTrue(profile.scoreCandidate(darkNature) > profile.scoreCandidate(anotherHero))
        // Stop-tags must not clutter the Settings avoided chips list
        val chipKeys = profile.topAvoidedChips().map { it.key }.toSet()
        assertTrue("games" in chipKeys)
        assertTrue("cyberpunk" in chipKeys)
        assertFalse("dark" in chipKeys)
        assertFalse("4k" in chipKeys)
        assertFalse("blue" in chipKeys)
    }

    @Test
    fun `repeated dislikes accumulate with cap and likes soften prior dislike weights`() {
        val animeItem = wp("a1", category = "anime", tags = listOf("samurai", "katana"))
        val natureItem = wp("n1", category = "nature", tags = listOf("ocean", "sunset"))

        var profile = WallpaperTasteProfile.Empty
        repeat(10) {
            profile = profile.recordDislike(animeItem)
        }

        val cappedCatWeight = profile.dislikedCategories["anime"] ?: 0f
        assertTrue(cappedCatWeight <= 6.0f)
        assertTrue(cappedCatWeight > 4.0f)

        val scoreBeforeLike = profile.scoreCandidate(animeItem)
        profile = profile.recordLike(animeItem)
        val scoreAfterLike = profile.scoreCandidate(animeItem)
        assertTrue(scoreAfterLike > scoreBeforeLike)

        profile = profile.recordLike(natureItem)
        assertTrue(profile.scoreCandidate(natureItem) > profile.scoreCandidate(animeItem))
    }

    @Test
    fun `recent shown ring buffer avoids repeating recently displayed wallpapers`() {
        val catalog = listOf(
            wp("c1", category = "minimal", tags = listOf("lines")),
            wp("c2", category = "nature", tags = listOf("forest")),
            wp("c3", category = "space", tags = listOf("nebula")),
        )

        val profile = WallpaperTasteProfile.Empty
            .recordShown("c1")
            .recordShown("c2")

        val next = DailyWallpaperManager.selectNextWallpaper(
            allStatic = catalog,
            dislikedIds = emptySet(),
            currentId = "c1",
            isUserDislike = false,
            tasteProfile = profile,
        )

        assertEquals("c3", next?.id)
    }

    @Test
    fun `selection is deterministic for consistent midnight prefetch`() {
        val catalog = listOf(
            wp("w1", category = "cars", tags = listOf("ferrari", "sport")),
            wp("w2", category = "cars", tags = listOf("porsche", "racing")),
            wp("w3", category = "nature", tags = listOf("lake", "trees")),
            wp("w4", category = "space", tags = listOf("galaxy", "stars")),
        )
        val profile = WallpaperTasteProfile.Empty
            .recordDislike(catalog[0])
            .recordShown("w1")

        val firstPick = DailyWallpaperManager.selectNextWallpaper(
            allStatic = catalog,
            dislikedIds = setOf("w1"),
            currentId = "w1",
            isUserDislike = false,
            tasteProfile = profile,
        )
        val secondPick = DailyWallpaperManager.selectNextWallpaper(
            allStatic = catalog,
            dislikedIds = setOf("w1"),
            currentId = "w1",
            isUserDislike = false,
            tasteProfile = profile,
        )

        assertEquals(firstPick?.id, secondPick?.id)
        assertNotEquals("w2", firstPick?.id)
    }

    @Test
    fun `normalization removes diacritics and removal helpers clean avoided preferences`() {
        val item = wp("pt_1", category = "Espaço", tags = listOf("Galáxia", "Estrelas"))
        val profile = WallpaperTasteProfile.Empty.recordDislike(item)

        assertTrue("espaco" in profile.dislikedCategories)
        assertTrue("galaxia" in profile.dislikedTags)

        val withoutTag = profile.removeDislikedTag("Galáxia")
        assertFalse("galaxia" in withoutTag.dislikedTags)
        assertTrue("espaco" in withoutTag.dislikedCategories)

        val withoutCat = withoutTag.removeDislikedCategory("Espaço")
        assertFalse("espaco" in withoutCat.dislikedCategories)
    }

    @Test
    fun `json serialization round-trips full taste profile accurately`() {
        val original = WallpaperTasteProfile.Empty
            .recordDislike(wp("d1", category = "anime", tags = listOf("mecha", "robot")))
            .recordLike(wp("l1", category = "nature", tags = listOf("alpine", "lake")))
            .recordShown("d1")
            .recordShown("l1")

        val json = original.toJson()
        val restored = WallpaperTasteProfile.fromJson(json)

        assertEquals(original.dislikedCategories.keys, restored.dislikedCategories.keys)
        assertEquals(original.dislikedTags.keys, restored.dislikedTags.keys)
        assertEquals(original.likedCategories.keys, restored.likedCategories.keys)
        assertEquals(original.likedTags.keys, restored.likedTags.keys)
        assertEquals(listOf("d1", "l1"), restored.recentShownIds)
        assertEquals(
            original.scoreCandidate(wp("probe", category = "anime", tags = listOf("mecha"))),
            restored.scoreCandidate(wp("probe", category = "anime", tags = listOf("mecha"))),
            0.001f,
        )
    }
}
