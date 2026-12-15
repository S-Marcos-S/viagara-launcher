// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.data

import androidx.compose.runtime.Immutable

/**
 * Declarative definition for a remotely hosted themed icon style loaded from GitHub
 * (`icon_themes/catalog.json` or `icon_themes/styles/<id>.json`).
 *
 * Color fields accept either hex strings (`"#RRGGBB"`, `"#AARRGGBB"`) or dynamic Material You
 * tokens (`"primary"`, `"onPrimary"`, `"primaryContainer"`, `"secondary"`, `"secondaryContainer"`,
 * `"tertiary"`, `"tertiaryContainer"`, `"surface"`, `"onSurface"`, `"surfaceVariant"`,
 * `"surfaceContainer"`, `"surfaceContainerHigh"`, `"outline"`, `"outlineVariant"`,
 * `"black"`, `"white"`, `"transparent"`, `"auto_glyph"`).
 */
@Immutable
data class RemoteIconThemeDefinition(
    val id: String,
    val name: String,
    val namePt: String? = null,
    val author: String = "Viagara Team",
    val description: String = "",
    /** `"container"` (filled badge + glyph), `"flat"` (floating glyph), or `"glass"` (refractive glass). */
    val renderMode: String = "container",
    val backgroundType: String = "solid", // "solid", "gradient", "none"
    val backgroundColor: String = "secondaryContainer",
    val backgroundGradientEndColor: String? = null,
    val backgroundGradientAngle: Float = 135f,
    val backgroundAlpha: Float = 1f,
    val borderWidthDp: Float = 0f,
    val borderColor: String? = null,
    val borderAlpha: Float = 1f,
    val glyphColor: String = "primary",
    val glyphGradientEndColor: String? = null,
    val glyphAlpha: Float = 1f,
    val glyphScaleCircle: Float = 0.68f,
    val glyphScaleDefault: Float = 0.74f,
    val glyphGlowRadiusDp: Float = 0f,
    val glyphGlowColor: String? = null,
    val glyphGlowAlpha: Float = 0.45f,
    // Optional glass parameters when renderMode == "glass"
    val glassRefraction: Float = 0.85f,
    val glassDepth: Float = 0.85f,
    val glassDispersion: Float = 0.7f,
    val glassVibrancy: Float = 0f,
    val glassRim: Float = 0.85f,
    val glassTintOpacity: Int = 20,
    val glassOutlineWidth: Float = 0.75f,
    val glassOutlineOpacity: Float = 0.18f,
    // Optional folder overrides
    val folderBackgroundColor: String? = null,
    val folderBackgroundAlpha: Float = 0.88f,
    val folderBorderColor: String? = null,
    val folderBorderAlpha: Float = 0.32f,
    // Procedural Niagara-inspired glyph & background effects
    val glyphSource: String = "monochrome", // "monochrome", "original", "color", "edge_mono", "edge_chroma", "dots"
    val glyphOutlineWidthDp: Float = 0f,
    val glyphOutlineColor: String? = null,
    val glyphShadowRadiusDp: Float = 0f,
    val glyphShadowAlpha: Float = 0.32f,
    val dotGridSize: Int = 13,
    val backgroundEffect: String = "none", // "none", "watercolor", "marble", "stellar", "dot_grid"
    val backgroundColorSource: String = "theme", // "theme", "app_vibrant", "app_pastel"
) {
    fun localizedName(isPortuguese: Boolean): String =
        if (isPortuguese && !namePt.isNullOrBlank()) namePt else name
}
