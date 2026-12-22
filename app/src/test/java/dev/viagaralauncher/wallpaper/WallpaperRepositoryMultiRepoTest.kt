// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperRepositoryMultiRepoTest {

    @Test
    fun `remote sources include both Wallpapers- overflow and wallpapers-foss repositories`() {
        val urls = WallpaperRepository.REMOTE_SOURCES.map { it.catalogUrl }
        assertTrue(urls.any { it.contains("S-Marcos-S/Wallpapers-/main/wallpapers/catalog.json") })
        assertTrue(urls.any { it.contains("S-Marcos-S/wallpapers-foss/main/wallpapers/catalog.json") })
        assertTrue(WallpaperRepository.REMOTE_SOURCES.first().catalogUrl.contains("S-Marcos-S/Wallpapers-"))
    }

    @Test
    fun `mergeCatalogs preserves order, deduplicates IDs and live titles, and picks newest notification`() {
        val overflowCatalog = WallpaperCatalog(
            categories = listOf(WallpaperCategory("all", "Todos"), WallpaperCategory("minimal", "Minimalista")),
            wallpapers = listOf(
                WallpaperItem(
                    id = "new_1",
                    name = "Aurora Minimal",
                    author = "Author",
                    thumbnailUrl = "https://raw.githubusercontent.com/S-Marcos-S/Wallpapers-/main/wallpapers/thumbnails/new_1.webp",
                    fullUrl = "https://raw.githubusercontent.com/S-Marcos-S/Wallpapers-/main/wallpapers/full/new_1.jpg",
                ),
                WallpaperItem(
                    id = "shared_id",
                    name = "Shared From Overflow",
                    author = "Author",
                    thumbnailUrl = "https://example.com/t1.webp",
                    fullUrl = "https://example.com/f1.jpg",
                ),
            ),
            latestNotification = WallpaperNotificationInfo(
                id = "notif_200",
                title = "New Pack",
                message = "Added to overflow repo",
                timestamp = 2000L,
            ),
        )

        val primaryCatalog = WallpaperCatalog(
            categories = listOf(WallpaperCategory("all", "Todos"), WallpaperCategory("anime", "Anime")),
            wallpapers = listOf(
                WallpaperItem(
                    id = "shared_id",
                    name = "Shared From Foss",
                    author = "Author",
                    thumbnailUrl = "https://example.com/t2.webp",
                    fullUrl = "https://example.com/f2.jpg",
                ),
                WallpaperItem(
                    id = "old_1",
                    name = "Classic Foss",
                    author = "Author",
                    thumbnailUrl = "https://raw.githubusercontent.com/S-Marcos-S/wallpapers-foss/main/wallpapers/thumbnails/old_1.webp",
                    fullUrl = "https://raw.githubusercontent.com/S-Marcos-S/wallpapers-foss/main/wallpapers/full/old_1.jpg",
                ),
            ),
            latestNotification = WallpaperNotificationInfo(
                id = "notif_100",
                title = "Old Pack",
                message = "Older notification",
                timestamp = 1000L,
            ),
        )

        val merged = WallpaperRepository.mergeCatalogs(listOf(overflowCatalog, primaryCatalog))

        assertEquals(listOf("new_1", "shared_id", "old_1"), merged.wallpapers.map { it.id })
        assertEquals("Shared From Overflow", merged.wallpapers[1].name)
        assertEquals(listOf("all", "favorites", "minimal", "anime"), merged.categories.map { it.id })
        assertNotNull(merged.latestNotification)
        assertEquals("notif_200", merged.latestNotification?.id)
    }

    @Test
    fun `parseCatalogJson resolves relative paths against repository raw base URL`() {
        val json = """
            {
              "version": 1,
              "categories": [{"id": "all", "label": "Todos"}],
              "wallpapers": [
                {
                  "id": "rel_1",
                  "name": "Relative Sample",
                  "thumbnail_url": "wallpapers/thumbnails/rel_1.webp",
                  "full_url": "wallpapers/full/rel_1.jpg"
                }
              ]
            }
        """.trimIndent()

        val parsed = WallpaperRepository.parseCatalogJson(
            jsonText = json,
            rawBaseUrl = "https://raw.githubusercontent.com/S-Marcos-S/Wallpapers-/main/",
        )

        assertEquals(1, parsed.wallpapers.size)
        assertEquals(
            "https://raw.githubusercontent.com/S-Marcos-S/Wallpapers-/main/wallpapers/thumbnails/rel_1.webp",
            parsed.wallpapers.single().thumbnailUrl,
        )
        assertEquals(
            "https://raw.githubusercontent.com/S-Marcos-S/Wallpapers-/main/wallpapers/full/rel_1.jpg",
            parsed.wallpapers.single().fullUrl,
        )
    }

    @Test
    fun `isValidCatalogJson rejects non-catalog payloads`() {
        assertTrue(WallpaperRepository.isValidCatalogJson("""{"version":1,"wallpapers":[]}"""))
        assertFalse(WallpaperRepository.isValidCatalogJson("""{"error":"not found"}"""))
        assertFalse(WallpaperRepository.isValidCatalogJson("<html>404</html>"))
    }
}
