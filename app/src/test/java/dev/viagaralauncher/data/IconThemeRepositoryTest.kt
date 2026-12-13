// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IconThemeRepositoryTest {

    @Test
    fun parsesCatalogThemesAndFiltersBuiltInDuplicates() {
        val sampleJson = """
            {
              "version": 1,
              "themes": [
                {
                  "id": "material_you",
                  "name": "Duplicate Built-in"
                },
                {
                  "id": "neon_cyber",
                  "name": "Neon Cyber",
                  "namePt": "Neon Cibernético",
                  "renderMode": "container",
                  "background": {
                    "type": "gradient",
                    "color": "#090B14",
                    "gradientEndColor": "#1A103C",
                    "gradientAngle": 135,
                    "alpha": 1.0
                  },
                  "border": {
                    "widthDp": 1.2,
                    "color": "#00F5D4",
                    "alpha": 0.8
                  },
                  "glyph": {
                    "color": "#00F5D4",
                    "gradientEndColor": "#FF2E93",
                    "glowRadiusDp": 6.0,
                    "glowColor": "#00F5D4",
                    "glowAlpha": 0.5
                  }
                },
                {
                  "id": "neon_cyber",
                  "name": "Duplicate Remote"
                },
                {
                  "id": "crystal_glass",
                  "name": "Crystal Glass",
                  "renderMode": "glass",
                  "glyph": {
                    "color": "white"
                  },
                  "glass": {
                    "tintOpacity": 30,
                    "refraction": 1.1
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = IconThemeRepository.parseCatalogJsonForTest(sampleJson)
        assertEquals(2, parsed.size)

        val neon = parsed[0]
        assertEquals("neon_cyber", neon.id)
        assertEquals("Neon Cyber", neon.localizedName(isPortuguese = false))
        assertEquals("Neon Cibernético", neon.localizedName(isPortuguese = true))
        assertEquals("gradient", neon.backgroundType)
        assertEquals("#090B14", neon.backgroundColor)
        assertEquals("#1A103C", neon.backgroundGradientEndColor)
        assertEquals("#FF2E93", neon.glyphGradientEndColor)
        assertEquals(6.0f, neon.glyphGlowRadiusDp, 0.01f)

        val crystal = parsed[1]
        assertEquals("crystal_glass", crystal.id)
        assertEquals("glass", crystal.renderMode)
        assertEquals(30, crystal.glassTintOpacity)
        assertEquals(1.1f, crystal.glassRefraction, 0.01f)
        assertNull(crystal.namePt)
    }

    @Test
    fun validatesCatalogJsonAndAcceptsEmptyThemesList() {
        assertTrue(IconThemeRepository.isValidCatalogJson("""{"version":1,"themes":[]}"""))
        assertTrue(IconThemeRepository.parseCatalogJsonForTest("""{"version":1,"themes":[]}""").isEmpty())
        assertFalse(IconThemeRepository.isValidCatalogJson("<html><body>Captive Portal</body></html>"))
        assertFalse(IconThemeRepository.isValidCatalogJson("""{"version":1}"""))
        assertFalse(IconThemeRepository.isValidCatalogJson(""))
    }
}
