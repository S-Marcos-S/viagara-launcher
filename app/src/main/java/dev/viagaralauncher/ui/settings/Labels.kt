// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.settings

import androidx.annotation.StringRes
import dev.viagaralauncher.R
import dev.viagaralauncher.data.AppFont
import dev.viagaralauncher.data.ClockStyle
import dev.viagaralauncher.data.EdgeSide
import dev.viagaralauncher.data.TextColorMode

/**
 * Display labels for the settings chips.
 *
 * These used to be rendered straight off the enum constant names, which made the whole
 * settings screen partly untranslatable — and tied user-visible text to identifiers that
 * exist for the code's benefit.
 */
@StringRes
fun AppFont.labelRes(): Int = when (this) {
    AppFont.SYSTEM -> R.string.font_system
    AppFont.SANS_SERIF -> R.string.font_sans_serif
    AppFont.SERIF -> R.string.font_serif
    AppFont.MONOSPACE -> R.string.font_monospace
}

@StringRes
fun TextColorMode.labelRes(): Int = when (this) {
    TextColorMode.AUTO -> R.string.text_colour_auto
    TextColorMode.LIGHT -> R.string.text_colour_light
    TextColorMode.DARK -> R.string.text_colour_dark
}

@StringRes
fun EdgeSide.labelRes(): Int = when (this) {
    EdgeSide.LEFT -> R.string.edge_left
    EdgeSide.RIGHT -> R.string.edge_right
    EdgeSide.BOTH -> R.string.edge_both
}

@StringRes
fun ClockStyle.labelRes(): Int = when (this) {
    ClockStyle.CLASSIC -> R.string.clock_style_classic
    ClockStyle.STACKED -> R.string.clock_style_stacked
    ClockStyle.MINIMAL -> R.string.clock_style_minimal
    ClockStyle.ANALOG -> R.string.clock_style_analog
    ClockStyle.DIGITAL_CARD -> R.string.clock_style_digital_card
    ClockStyle.DAY_FOCUS -> R.string.clock_style_day_focus
    ClockStyle.TECH_HUD -> R.string.clock_style_tech_hud
    ClockStyle.TECH_HUD_PRO -> R.string.clock_style_tech_hud_pro
    ClockStyle.SYSTEM_MONITOR -> R.string.clock_style_system_monitor
    ClockStyle.MINIMAL_SPECS -> R.string.clock_style_minimal_specs
    ClockStyle.RETRO_TERMINAL -> R.string.clock_style_retro_terminal
    ClockStyle.DAILY_REFLECTION -> R.string.clock_style_daily_reflection
    ClockStyle.DAILY_REFLECTION_STATS -> R.string.clock_style_daily_reflection_stats
    ClockStyle.NOTHING_DOTS -> R.string.clock_style_nothing_dots
    ClockStyle.CENTERED_PILL -> R.string.clock_style_centered_pill
    ClockStyle.DUAL_TONE_STACK -> R.string.clock_style_dual_tone_stack
    ClockStyle.CALLIGRAPHY_LARGE -> R.string.clock_style_calligraphy_large
    ClockStyle.CALLIGRAPHY_STACKED -> R.string.clock_style_calligraphy_stacked
    ClockStyle.CALLIGRAPHY_MINIMAL -> R.string.clock_style_calligraphy_minimal
    ClockStyle.HANDWRITTEN_CANVAS -> R.string.clock_style_handwritten_canvas
    ClockStyle.HANDWRITTEN_CANVAS_STATS -> R.string.clock_style_handwritten_canvas_stats
    ClockStyle.CANVAS_SHIMMER -> R.string.clock_style_canvas_shimmer
    ClockStyle.FLIP_CLOCK -> R.string.clock_style_flip_clock
    ClockStyle.BINARY_MATRIX -> R.string.clock_style_binary_matrix
    ClockStyle.RADIAL_ARC -> R.string.clock_style_radial_arc
    ClockStyle.SWISS_RAILWAY -> R.string.clock_style_swiss_railway
    ClockStyle.CUSTOM -> R.string.clock_style_custom
}

@StringRes
fun dev.viagaralauncher.data.ThemedIconStyle.labelRes(): Int = when (this) {
    dev.viagaralauncher.data.ThemedIconStyle.MATERIAL_YOU -> R.string.settings_themed_icons_style_material_you
    dev.viagaralauncher.data.ThemedIconStyle.MINIMALIST -> R.string.settings_themed_icons_style_minimalist
    dev.viagaralauncher.data.ThemedIconStyle.OLED_DARK -> R.string.settings_themed_icons_style_oled_dark
    dev.viagaralauncher.data.ThemedIconStyle.GLASS -> R.string.settings_themed_icons_style_glass
}

@StringRes
fun dev.viagaralauncher.data.IconShape.labelRes(): Int = when (this) {
    dev.viagaralauncher.data.IconShape.CIRCLE -> R.string.settings_icon_shape_circle
    dev.viagaralauncher.data.IconShape.SQUIRCLE_IOS -> R.string.settings_icon_shape_ios
    dev.viagaralauncher.data.IconShape.MATERIAL_YOU -> R.string.settings_icon_shape_material_you
    dev.viagaralauncher.data.IconShape.SQUARE -> R.string.settings_icon_shape_square
}