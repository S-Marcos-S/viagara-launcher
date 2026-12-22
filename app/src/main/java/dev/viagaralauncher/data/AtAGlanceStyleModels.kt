// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.data

import androidx.compose.runtime.Immutable

/**
 * Declarative minimalist style definition for Pixel At a Glance, hosted in GitHub
 * (`at_a_glance/catalog.json` + `at_a_glance/styles/<id>.json`) and mirrored offline.
 */
@Immutable
data class AtAGlanceStyleDefinition(
    val id: String,
    val name: String,
    val author: String = "Viagara Team",
    val description: String = "",
    val layout: String = "classic", // "classic", "centered", "split_date"
    val alignment: String = "start", // "start", "center", "end"
    val datePattern: String = "EEEMMMd",
    val dateUppercase: Boolean = false,
    val dateFontSizeSp: Float = 21f,
    val dateFontWeight: String = "medium", // "thin", "light", "normal", "medium", "semibold", "bold"
    val dateFontFamily: String = "default", // "default", "sans_serif", "serif", "monospace"
    val dateFontStyle: String = "normal", // "normal", "italic"
    val dateLetterSpacingSp: Float = -0.3f,
    val subtitleFontSizeSp: Float = 14f,
    val subtitleFontWeight: String = "normal",
    val subtitleFontFamily: String = "default",
    val subtitleLetterSpacingSp: Float = 0f,
    val subtitleOpacity: Float = 0.90f,
    val showSubtitleIcon: Boolean = true,
    val showAccentBar: Boolean = false,
    val accentBarWidthDp: Float = 2.5f,
    val showDivider: Boolean = false,
    val containerSurface: String = "none", // "none", "frosted_pill", "outline_card", "minimal_tint"
    val containerCornerDp: Float = 18f,
    val containerAlpha: Float = 0.16f,
    val containerBorderAlpha: Float = 0.24f,
    val indicatorStyle: String = "pills", // "pills", "dots", "line"
    val dateColorHex: String? = null,
    val accentColorHex: String? = null,
    val spacingDp: Float = 4f,
    val tags: List<String> = emptyList(),
) {
    companion object {
        const val DEFAULT_ID = "pixel_classic"

        val Default = AtAGlanceStyleDefinition(
            id = DEFAULT_ID,
            name = "Pixel Classic",
            author = "Viagara Team",
            description = "Clean sans-serif date with contextual agenda and music below",
        )
    }
}

@Immutable
data class AtAGlanceCatalog(
    val version: Int,
    val styles: List<AtAGlanceStyleDefinition>,
)
