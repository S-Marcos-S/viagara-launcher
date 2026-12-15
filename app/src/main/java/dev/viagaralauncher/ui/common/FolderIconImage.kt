// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.viagaralauncher.ViagaraApp
import dev.viagaralauncher.data.IconShape
import dev.viagaralauncher.data.ThemedIconStyle

/**
 * Renders a folder's custom icon, using the same override encoding apps use so a folder can
 * take an icon-pack drawable or a picture from the gallery just like any app.
 *
 * Automatically adapts to the user's Monet themed icon settings if enabled.
 * Returns false when the override can't be decoded, so the caller can fall back to drawing
 * the folder's app previews instead.
 */
@Composable
fun FolderIconImage(override: String, sizeDp: Int, modifier: Modifier = Modifier): Boolean {
    val context = LocalContext.current
    val viagaraApp = context.applicationContext as ViagaraApp
    val config = LocalIconConfig.current
    val density = LocalDensity.current.density
    val px = with(LocalDensity.current) { sizeDp.dp.roundToPx() }.coerceAtLeast(1)
    val remoteTheme = config.remoteIconTheme

    val rendered: Triple<ImageBitmap?, ImageBitmap?, Int?> = remember(
        override,
        px,
        config.themedIcons,
        remoteTheme?.id,
        remoteTheme?.glyphSource,
        remoteTheme?.backgroundEffect,
        remoteTheme?.backgroundColorSource,
    ) {
        runCatching {
            val drawable = decodeIconOverride(context, viagaraApp, override) ?: return@runCatching Triple(null, null, null)
            if (!config.themedIcons) {
                Triple(drawable.toBitmap(px, px).asImageBitmap(), null, null)
            } else if (remoteTheme != null) {
                val glyphBmp = generateThemedGlyphForRemoteTheme(
                    drawable = drawable,
                    px = px,
                    label = "",
                    theme = remoteTheme,
                    density = density,
                    seedKey = override,
                ).asImageBitmap()
                val accent = if (remoteTheme.needsAppAccentColor()) {
                    val isPastel = remoteTheme.backgroundColorSource == "app_pastel" ||
                        remoteTheme.backgroundEffect == "watercolor"
                    getOrExtractAppAccentColor(
                        cacheKey = "folder|$override",
                        drawableProvider = { drawable },
                        seedKey = override,
                        pastel = isPastel,
                    )
                } else {
                    null
                }
                val procBg = if (remoteTheme.hasProceduralBackground()) {
                    generateProceduralBackgroundBitmap(
                        effect = remoteTheme.backgroundEffect,
                        px = px,
                        seedKey = override,
                        accentColor = accent ?: 0,
                    )?.asImageBitmap()
                } else {
                    null
                }
                Triple(glyphBmp, procBg, accent)
            } else {
                Triple(generateMonochromeBitmap(drawable, px).asImageBitmap(), null, null)
            }
        }.getOrDefault(Triple(null, null, null))
    }
    val bitmap = rendered.first
    val proceduralBg = rendered.second
    val accentInt = rendered.third

    if (bitmap != null) {
        val composeShape = remember(config.iconShape) { config.iconShape.toComposeShape() }
        if (config.themedIcons) {
            if (remoteTheme != null) {
                RemoteThemedIconContainer(
                    theme = remoteTheme,
                    sizeDp = sizeDp,
                    bitmap = bitmap,
                    contentDescription = null,
                    shape = config.iconShape,
                    proceduralBgBitmap = proceduralBg,
                    appAccentColor = accentInt?.let { Color(it) },
                    modifier = modifier,
                )
            } else when (config.themedIconStyle) {
                ThemedIconStyle.MATERIAL_YOU -> {
                    val glyphScale = if (config.iconShape == IconShape.CIRCLE) 0.68f else 0.74f
                    Box(
                        modifier = modifier
                            .size(sizeDp.dp)
                            .clip(composeShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer, composeShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary, BlendMode.SrcIn),
                            modifier = Modifier.size((sizeDp * glyphScale).dp),
                        )
                    }
                }
                ThemedIconStyle.MINIMALIST -> {
                    Box(
                        modifier = modifier.size(sizeDp.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary, BlendMode.SrcIn),
                            modifier = Modifier.size(sizeDp.dp),
                        )
                    }
                }
                ThemedIconStyle.OLED_DARK -> {
                    val glyphScale = if (config.iconShape == IconShape.CIRCLE) 0.66f else 0.72f
                    Box(
                        modifier = modifier
                            .size(sizeDp.dp)
                            .clip(composeShape)
                            .background(androidx.compose.ui.graphics.Color.Black, composeShape)
                            .border(1.dp, androidx.compose.ui.graphics.Color(0xFF262626), composeShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(androidx.compose.ui.graphics.Color(0xFFEDEDED), BlendMode.SrcIn),
                            modifier = Modifier.size((sizeDp * glyphScale).dp),
                        )
                    }
                }
                ThemedIconStyle.GLASS -> {
                    GlassIconContainer(
                        sizeDp = sizeDp,
                        bitmap = bitmap,
                        contentDescription = null,
                        modifier = modifier,
                        shape = config.iconShape,
                    )
                }
            }
        } else {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = modifier
                    .size(sizeDp.dp)
                    .clip(composeShape),
            )
        }
        return true
    }
    return false
}