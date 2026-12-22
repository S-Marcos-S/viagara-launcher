// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtAGlanceStyleRepositoryTest {

    @Test
    fun `catalog validation detects valid and invalid JSON payloads`() {
        assertTrue(AtAGlanceStyleRepository.isValidCatalogJson("""{"version": 2, "styles": []}"""))
        assertEquals(2, AtAGlanceStyleRepository.catalogVersion("""{"version": 2, "styles": []}"""))
        assertFalse(AtAGlanceStyleRepository.isValidCatalogJson("""{"version": 1}"""))
        assertFalse(AtAGlanceStyleRepository.isValidCatalogJson("not json"))
    }

    @Test
    fun `parseStyleJson parses fields accurately and clamps extreme dimensions`() {
        val raw = """
            {
              "id": "editorial_serif",
              "name": "Editorial Serif",
              "author": "Viagara Team",
              "description": "Minimalist italic serif",
              "layout": "classic",
              "alignment": "center",
              "datePattern": "EEEE, MMMM d",
              "dateUppercase": true,
              "dateFontSizeSp": 120,
              "dateFontWeight": "semibold",
              "dateFontFamily": "serif",
              "dateFontStyle": "italic",
              "showDivider": true,
              "containerSurface": "outline_card",
              "containerCornerDp": 99,
              "indicatorStyle": "line",
              "tags": ["editorial", "serif"]
            }
        """.trimIndent()

        val parsed = AtAGlanceStyleRepository.parseStyleJson(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals("editorial_serif", parsed.id)
        assertEquals("Editorial Serif", parsed.name)
        assertEquals("center", parsed.alignment)
        assertTrue(parsed.dateUppercase)
        assertEquals(44f, parsed.dateFontSizeSp, 0.01f)
        assertEquals("serif", parsed.dateFontFamily)
        assertEquals("italic", parsed.dateFontStyle)
        assertTrue(parsed.showDivider)
        assertEquals("outline_card", parsed.containerSurface)
        assertEquals(32f, parsed.containerCornerDp, 0.01f)
        assertEquals("line", parsed.indicatorStyle)
        assertEquals(listOf("editorial", "serif"), parsed.tags)
        assertNull(parsed.dateColorHex)
    }

    @Test
    fun `resolveStyle selects matching style and falls back safely for removed IDs`() {
        val classic = AtAGlanceStyleDefinition.Default
        val mono = AtAGlanceStyleDefinition(id = "mono_studio", name = "Mono Studio", dateFontFamily = "monospace")
        val catalog = listOf(classic, mono)

        assertEquals(mono, AtAGlanceStyleRepository.resolveStyle("mono_studio", catalog))
        assertEquals(classic, AtAGlanceStyleRepository.resolveStyle(null, catalog))
        assertEquals(classic, AtAGlanceStyleRepository.resolveStyle("removed_remote_style", catalog))
    }
}
