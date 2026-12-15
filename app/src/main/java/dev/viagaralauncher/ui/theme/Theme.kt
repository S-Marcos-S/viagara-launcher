// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import dev.viagaralauncher.data.AppFont
import dev.viagaralauncher.wallpaper.WallpaperRepository
import kotlinx.coroutines.delay

fun AppFont.toFontFamily(): FontFamily = when (this) {
    AppFont.SYSTEM -> FontFamily.Default
    AppFont.SANS_SERIF -> FontFamily.SansSerif
    AppFont.SERIF -> FontFamily.Serif
    AppFont.MONOSPACE -> FontFamily.Monospace
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD1E0),
    onPrimary = Color(0xFF00363F),
    primaryContainer = Color(0xFF004F5B),
    onPrimaryContainer = Color(0xFF9EEFFE),
    background = Color.Transparent,
    surface = Color(0xFF1B2733),
    onSurface = Color(0xFFE3E8EC),
    surfaceVariant = Color(0xFF22303E),
    onSurfaceVariant = Color(0xFFB0BCC7),
    surfaceContainer = Color(0xFF1F2C39),
    surfaceContainerHigh = Color(0xFF263544),
    surfaceContainerHighest = Color(0xFF2C3E4F),
    surfaceContainerLow = Color(0xFF18232F),
    surfaceContainerLowest = Color(0xFF121B24),
    outline = Color(0xFF6F8191),
    outlineVariant = Color(0xFF384755),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF10707F),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFB8EAFF),
    onPrimaryContainer = Color(0xFF001F25),
    background = Color.Transparent,
    surface = Color(0xFFF3F6F8),
    onSurface = Color(0xFF1B2733),
    surfaceVariant = Color(0xFFDBE4E8),
    onSurfaceVariant = Color(0xFF404A50),
    surfaceContainer = Color(0xFFE8EEF1),
    surfaceContainerHigh = Color(0xFFE1E8EC),
    surfaceContainerHighest = Color(0xFFDBE2E6),
    surfaceContainerLow = Color(0xFFEFF4F7),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    outline = Color(0xFF707B82),
    outlineVariant = Color(0xFFC0CCD2),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

val LocalGlassThemeActive = compositionLocalOf { false }
val LocalOledThemeActive = compositionLocalOf { false }
val LocalActiveThemeId = compositionLocalOf { "system_dynamic" }
val LocalObjectThemeOverrides = compositionLocalOf<Map<String, String>> { emptyMap() }
private val LocalThemeWallpaperPrimary = compositionLocalOf<Color?> { null }

private fun adjustWallpaperPrimaryForContrast(raw: Color?, darkTheme: Boolean): Color? =
    raw?.let { color ->
        val lum = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
        when {
            darkTheme && lum < 0.35f -> lerp(color, Color.White, 0.45f)
            !darkTheme && lum > 0.70f -> lerp(color, Color.Black, 0.45f)
            else -> color
        }
    }

private fun buildColorSchemeForThemeId(
    context: Context,
    themeId: String,
    darkTheme: Boolean,
    wallpaperPrimary: Color?,
): ColorScheme = when (themeId) {
    "oled_black" -> {
        val baseDark = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            dynamicDarkColorScheme(context)
        } else {
            DarkColors
        }
        val tinted = if (wallpaperPrimary != null) {
            baseDark.copy(
                primary = wallpaperPrimary,
                primaryContainer = wallpaperPrimary.copy(alpha = 0.35f),
            )
        } else baseDark
        tinted.copy(
            surface = Color.Black,
            surfaceContainer = Color(0xFF0D0D0D),
            surfaceContainerHigh = Color(0xFF141414),
            surfaceContainerHighest = Color(0xFF1F1F1F),
            surfaceContainerLow = Color(0xFF070707),
            surfaceContainerLowest = Color.Black,
            surfaceVariant = Color(0xFF181818),
            outline = Color(0xFF404040),
            outlineVariant = Color(0xFF262626),
        )
    }
    "dark_modern" -> {
        if (wallpaperPrimary != null) {
            DarkColors.copy(
                primary = wallpaperPrimary,
                primaryContainer = wallpaperPrimary.copy(alpha = 0.35f),
            )
        } else DarkColors
    }
    "light_clean" -> {
        if (wallpaperPrimary != null) {
            LightColors.copy(
                primary = wallpaperPrimary,
                primaryContainer = wallpaperPrimary.copy(alpha = 0.35f),
            )
        } else LightColors
    }
    "glass" -> {
        val base = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            if (darkTheme) DarkColors else LightColors
        }
        val tinted = if (wallpaperPrimary != null) {
            base.copy(
                primary = wallpaperPrimary,
                primaryContainer = wallpaperPrimary.copy(alpha = 0.35f),
                onPrimaryContainer = if (darkTheme) Color.White else Color.Black,
            )
        } else base
        tinted.copy(
            surface = if (darkTheme) Color(0x33101520) else Color(0x33F0F4F8),
            surfaceContainer = if (darkTheme) Color(0x33141B26) else Color(0x33E5EDF4),
            surfaceContainerHigh = if (darkTheme) Color(0x441F2937) else Color(0x44D9E2EC),
            surfaceContainerHighest = if (darkTheme) Color(0x552D3748) else Color(0x55CBD5E1),
            surfaceContainerLow = if (darkTheme) Color(0x220B0F17) else Color(0x22F1F5F9),
            outline = if (darkTheme) Color(0x4DFFFFFF) else Color(0x4D000000),
            outlineVariant = if (darkTheme) Color(0x33FFFFFF) else Color(0x33000000),
        )
    }
    else -> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val systemColors = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (wallpaperPrimary != null) {
                systemColors.copy(
                    primary = wallpaperPrimary,
                    primaryContainer = wallpaperPrimary.copy(alpha = 0.35f),
                    onPrimaryContainer = if (darkTheme) Color.White else Color.Black,
                )
            } else {
                systemColors
            }
        } else {
            val fallback = if (darkTheme) DarkColors else LightColors
            if (wallpaperPrimary != null) {
                fallback.copy(
                    primary = wallpaperPrimary,
                    primaryContainer = wallpaperPrimary.copy(alpha = 0.35f),
                )
            } else fallback
        }
    }
}

@Composable
fun ViagaraTheme(
    font: AppFont = AppFont.SYSTEM,
    activeThemeId: String = "system_dynamic",
    objectThemes: Map<String, String> = emptyMap(),
    content: @Composable () -> Unit,
) {
    val isGlassThemeActive = activeThemeId == "glass"
    val isOledThemeActive = activeThemeId == "oled_black"
    val darkTheme = when (activeThemeId) {
        "oled_black", "dark_modern" -> true
        "light_clean" -> false
        "glass" -> isSystemInDarkTheme()
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current

    val repoTick by WallpaperRepository.wallpaperUpdateTick.collectAsState()
    var colorTick by remember { mutableIntStateOf(0) }

    // When wallpaper is applied inside the app, trigger immediate update and staggered updates
    // for Android Monet palette generation in SystemUI
    LaunchedEffect(repoTick) {
        if (repoTick > 0L) {
            colorTick++
            delay(300)
            colorTick++
            delay(400)
            colorTick++
        }
    }

    // Listen to system wallpaper color changes
    DisposableEffect(context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            return@DisposableEffect onDispose { }
        }
        val wm = WallpaperManager.getInstance(context)
        val listener = WallpaperManager.OnColorsChangedListener { _, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) {
                colorTick++
            }
        }
        runCatching { wm.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { wm.removeOnColorsChangedListener(listener) } }
    }

    val appliedPrimaryArgb by WallpaperRepository.currentPrimaryColor.collectAsState()

    val rawWallpaperPrimary = remember(context, colorTick, appliedPrimaryArgb) {
        if (appliedPrimaryArgb != null) {
            Color(appliedPrimaryArgb!!)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            runCatching {
                val wm = WallpaperManager.getInstance(context)
                wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb()?.let { Color(it) }
            }.getOrNull()
        } else null
    }

    val wallpaperPrimary = remember(rawWallpaperPrimary, darkTheme) {
        adjustWallpaperPrimaryForContrast(rawWallpaperPrimary, darkTheme)
    }

    val baseColors = remember(activeThemeId, darkTheme, wallpaperPrimary, colorTick) {
        buildColorSchemeForThemeId(context, activeThemeId, darkTheme, wallpaperPrimary)
    }
    val colors = baseColors.copy(background = Color.Transparent)
    val baseTypography = MaterialTheme.typography
    val fontFamily = font.toFontFamily()
    val typography = baseTypography.copy(
        bodyLarge = baseTypography.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = baseTypography.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = baseTypography.bodySmall.copy(fontFamily = fontFamily),
        titleLarge = baseTypography.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = baseTypography.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = baseTypography.titleSmall.copy(fontFamily = fontFamily),
        labelLarge = baseTypography.labelLarge.copy(fontFamily = fontFamily),
    )
    CompositionLocalProvider(
        LocalGlassThemeActive provides isGlassThemeActive,
        LocalOledThemeActive provides isOledThemeActive,
        LocalActiveThemeId provides activeThemeId,
        LocalObjectThemeOverrides provides objectThemes,
        LocalThemeWallpaperPrimary provides rawWallpaperPrimary,
    ) {
        MaterialTheme(colorScheme = colors, typography = typography, content = content)
    }
}

@Composable
fun resolveObjectThemeId(objectKey: String): String =
    LocalObjectThemeOverrides.current[objectKey] ?: LocalActiveThemeId.current

@Composable
fun ScopedThemeOverride(
    objectKey: String,
    content: @Composable () -> Unit,
) {
    val overrideId = LocalObjectThemeOverrides.current[objectKey]
    ScopedThemeIdOverride(themeId = overrideId, content = content)
}

@Composable
fun ScopedThemeIdOverride(
    themeId: String?,
    content: @Composable () -> Unit,
) {
    val currentGlobalId = LocalActiveThemeId.current
    if (themeId.isNullOrBlank() || themeId == currentGlobalId) {
        content()
        return
    }
    val context = LocalContext.current
    val isDark = when (themeId) {
        "oled_black", "dark_modern" -> true
        "light_clean" -> false
        else -> isSystemInDarkTheme()
    }
    val rawWallpaperPrimary = LocalThemeWallpaperPrimary.current
    val wallpaperPrimary = remember(rawWallpaperPrimary, isDark) {
        adjustWallpaperPrimaryForContrast(rawWallpaperPrimary, isDark)
    }
    val scopedColors = remember(themeId, isDark, wallpaperPrimary) {
        buildColorSchemeForThemeId(context, themeId, isDark, wallpaperPrimary)
            .copy(background = Color.Transparent)
    }
    CompositionLocalProvider(
        LocalGlassThemeActive provides (themeId == "glass"),
        LocalOledThemeActive provides (themeId == "oled_black"),
        LocalActiveThemeId provides themeId,
    ) {
        MaterialTheme(
            colorScheme = scopedColors,
            typography = MaterialTheme.typography,
            content = content,
        )
    }
}

/**
 * Calculates a rich frosted-glass surface color tinted with the active
 * dynamic Monet color (Material You theme), ensuring dialogs and floating surfaces
 * feel deeply integrated with the user's wallpaper rather than appearing as flat neutral grey.
 * In OLED Black theme, returns pure opaque [Color.Black] with zero transparency.
 */
@Composable
fun dynamicSurfaceColor(
    alpha: Float = 0.90f,
    tintFraction: Float = 0.12f,
): Color {
    if (LocalOledThemeActive.current) return Color.Black
    val colorScheme = MaterialTheme.colorScheme
    return lerp(colorScheme.surfaceContainerHigh, colorScheme.primary, tintFraction).copy(alpha = alpha)
}

/**
 * Calculates an elegant dynamic glowing border color harmonized with the Monet palette.
 */
@Composable
fun dynamicBorderColor(
    alpha: Float = 0.35f,
    tintFraction: Float = 0.40f,
): Color {
    if (LocalOledThemeActive.current) return Color(0xFF262626)
    val colorScheme = MaterialTheme.colorScheme
    return lerp(colorScheme.outlineVariant, colorScheme.primary, tintFraction).copy(alpha = alpha)
}