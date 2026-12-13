// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.theme

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.viagaralauncher.data.TextColorMode

private val LightText = Color(0xFFFFFFFF)
private val DarkText = Color(0xFF10161C)

private fun isWallpaperLight(colors: WallpaperColors?): Boolean {
    if (colors == null) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val hints = colors.colorHints
        val supportsDarkText = (hints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        val supportsDarkTheme = (hints and WallpaperColors.HINT_SUPPORTS_DARK_THEME) != 0
        // Trust Android's full-image luminance histogram hints rather than primaryColor alone,
        // because pure-black or dark-with-accent wallpapers often expose a bright primaryColor.
        return supportsDarkText && !supportsDarkTheme
    }
    val primaryLum = colors.primaryColor.luminance()
    val secondaryLum = colors.secondaryColor?.luminance()
    return primaryLum > 0.65f && (secondaryLum == null || secondaryLum > 0.55f)
}

/**
 * Text colour for anything drawn over the wallpaper. AUTO asks the system for the
 * wallpaper's own colours/hints and picks whichever reads against it, re-checking when the
 * wallpaper changes or when the launcher resumes.
 */
@Composable
fun rememberContentColor(
    mode: TextColorMode,
    dimOverlayAlpha: Float = 0f,
): Color {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var wallpaperIsLight by remember { mutableStateOf(false) }

    DisposableEffect(mode, lifecycleOwner) {
        if (mode != TextColorMode.AUTO || Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) {
            wallpaperIsLight = false
            return@DisposableEffect onDispose { }
        }
        val manager = WallpaperManager.getInstance(context)

        fun refresh(incoming: WallpaperColors? = null) {
            val colors = incoming ?: runCatching {
                manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            }.getOrNull()
            wallpaperIsLight = isWallpaperLight(colors)
        }
        refresh()

        val listener = WallpaperManager.OnColorsChangedListener { changedColors, which ->
            if (which and WallpaperManager.FLAG_SYSTEM != 0) refresh(changedColors)
        }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh()
        }
        runCatching { manager.addOnColorsChangedListener(listener, Handler(Looper.getMainLooper())) }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            runCatching { manager.removeOnColorsChangedListener(listener) }
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    return when (mode) {
        TextColorMode.LIGHT -> LightText
        TextColorMode.DARK -> DarkText
        TextColorMode.AUTO -> if (wallpaperIsLight && dimOverlayAlpha < 0.35f) DarkText else LightText
    }
}