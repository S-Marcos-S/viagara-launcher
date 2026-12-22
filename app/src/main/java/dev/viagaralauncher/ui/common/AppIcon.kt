// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import dev.viagaralauncher.ViagaraApp
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.IconShape
import dev.viagaralauncher.data.RemoteIconThemeDefinition
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface
import dev.viagaralauncher.ui.theme.glass.WallpaperGlassProvider
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Per-app icon overrides are stored either as a gallery `content://` URI or as `pack:<pkg>:<drawable>`. */
const val ICON_PACK_OVERRIDE_PREFIX = "pack:"

fun encodePackOverride(packPackage: String, drawableName: String) =
    "$ICON_PACK_OVERRIDE_PREFIX$packPackage:$drawableName"

/**
 * Icons are rasterised once and cached. They used to be drawn by handing a Drawable to an
 * ImageView through AndroidView, which meant inflating a real Android View per row — far too
 * expensive for a list that rebuilds while scrubbing.
 *
 * The cache is bounded by *bytes*, not entry count. A fixed count is the wrong unit here: the
 * cache key includes the rasterised pixel size, so moving the icon-size slider adds a whole
 * new generation of bitmaps rather than replacing the old one, and at 96dp on a dense screen
 * a single icon is ~450 KB. Sizing by bytes against the heap keeps that bounded no matter how
 * many apps are installed or how large the icons are set.
 */
private object IconCache {
    private val cache = object : LruCache<String, ImageBitmap>(maxSizeKb()) {
        // Reported in KB so the running total cannot overflow an Int.
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
    }

    private fun maxSizeKb(): Int {
        val heapKb = Runtime.getRuntime().maxMemory() / 1024L
        return (heapKb / 8L).toInt().coerceIn(4 * 1024, 96 * 1024)
    }

    fun get(key: String): ImageBitmap? = cache.get(key)
    fun put(key: String, value: ImageBitmap) = cache.put(key, value)
    fun snapshot(): Map<String, ImageBitmap> = cache.snapshot()

    /**
     * Dropped wholesale when a package is added, removed or changed: an app that ships a new
     * icon in an update keeps none of the key's components, so nothing else would invalidate
     * the stale bitmap.
     */
    fun clear() = cache.evictAll()
}

fun clearIconCache() = IconCache.clear()

/**
 * Fast, non-blocking icon bitmap lookup used by [dev.viagaralauncher.ui.transition.AppLaunchTransitionManager]
 * to render the exact user-configured icon inside the GestureNavContract floating SurfaceControl.
 */
fun findCachedIconBitmapForPackage(context: Context, packageName: String, px: Int): Bitmap? {
    val safePx = px.coerceIn(48, 256)
    val snapshot = IconCache.snapshot()
    val match = snapshot.entries.firstOrNull { (key, _) ->
        key.startsWith("$packageName/") || key.contains("|$packageName/")
    }?.value
    if (match != null) {
        return runCatching { match.asAndroidBitmap() }.getOrNull()
    }
    return runCatching {
        context.packageManager.getApplicationIcon(packageName).toBitmap(safePx, safePx, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}

private fun iconCacheKey(
    app: AppInfo,
    iconPack: String?,
    override: String?,
    px: Int,
    shape: IconShape = IconShape.MATERIAL_YOU,
) = "${app.key}|$iconPack|$override|$px|${shape.name}"

/**
 * Pre-clips an unthemed app icon into the configured [IconShape] off the main thread so
 * scrolling lists draw a plain axis-aligned bitmap quad with zero per-frame GPU clip paths.
 */
private fun rasterizeShapedBitmap(drawable: Drawable, px: Int, shape: IconShape): Bitmap {
    val raw = drawable.toBitmap(px, px, Bitmap.Config.ARGB_8888)
    val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    val sizeF = px.toFloat()
    when (shape) {
        IconShape.CIRCLE -> {
            val r = sizeF * 0.5f
            canvas.drawCircle(r, r, r, paint)
        }
        IconShape.SQUIRCLE_IOS -> {
            val r = sizeF * 0.22f
            canvas.drawRoundRect(0f, 0f, sizeF, sizeF, r, r, paint)
        }
        IconShape.MATERIAL_YOU -> {
            val r = sizeF * 0.28f
            canvas.drawRoundRect(0f, 0f, sizeF, sizeF, r, r, paint)
        }
        IconShape.SQUARE -> {
            val r = sizeF * 0.04f
            canvas.drawRoundRect(0f, 0f, sizeF, sizeF, r, r, paint)
        }
    }
    if (raw !== out) {
        raw.recycle()
    }
    return out
}

private fun themedIconCacheKey(
    app: AppInfo,
    iconPack: String?,
    override: String?,
    px: Int,
    variantTag: String? = null,
) = if (variantTag == null) {
    "themed_v3|${app.key}|$iconPack|$override|$px"
} else {
    "themed_v4|$variantTag|${app.key}|$iconPack|$override|$px"
}

private fun proceduralBgCacheKey(
    effect: String,
    seedKey: String,
    px: Int,
    accentColor: Int,
) = "bg_v1|$effect|$seedKey|$px|$accentColor"

/**
 * Decode every app's icon ahead of time, off the main thread. Without this the first open of
 * the A-Z list rasterises a screenful of icons synchronously during composition, which is
 * what made it take a beat to appear.
 *
 * Work is fanned out across the dispatcher rather than run one icon at a time, and
 * [priorityKeys] (favorites and folder members) go first so the home screen is covered before
 * the long tail of everything else installed.
 */
suspend fun warmIconCache(
    context: Context,
    apps: List<AppInfo>,
    iconPack: String?,
    overrides: Map<String, String>,
    px: Int,
    priorityKeys: Set<String> = emptySet(),
    themedIcons: Boolean = false,
    remoteIconTheme: RemoteIconThemeDefinition? = null,
    density: Float = 3f,
    iconShape: IconShape = IconShape.MATERIAL_YOU,
) {
    if (px <= 0 || apps.isEmpty()) return
    val viagaraApp = context.applicationContext as ViagaraApp
    val variantTag = if (themedIcons) remoteIconTheme?.glyphCacheTag() else null
    val needsAccent = themedIcons && remoteIconTheme?.needsAppAccentColor() == true
    val hasProcBg = themedIcons && remoteIconTheme?.hasProceduralBackground() == true

    fun warm(app: AppInfo) {
        val overrideVal = overrides[app.key]
        val key = if (themedIcons) {
            themedIconCacheKey(app, iconPack, overrideVal, px, variantTag)
        } else {
            iconCacheKey(app, iconPack, overrideVal, px, iconShape)
        }
        var cachedDrawable: Drawable? = null
        fun ensureDrawable(): Drawable =
            cachedDrawable ?: resolveDrawable(context, viagaraApp, app, iconPack, overrideVal).also {
                cachedDrawable = it
            }

        if (IconCache.get(key) == null) {
            runCatching {
                val drawable = ensureDrawable()
                val imageBitmap = if (themedIcons) {
                    if (remoteIconTheme != null && variantTag != null) {
                        generateThemedGlyphForRemoteTheme(
                            drawable = drawable,
                            px = px,
                            label = app.label,
                            theme = remoteIconTheme,
                            density = density,
                            seedKey = app.key,
                        ).asImageBitmap()
                    } else {
                        generateMonochromeBitmap(drawable, px, app.label).asImageBitmap()
                    }
                } else {
                    rasterizeShapedBitmap(drawable, px, iconShape).asImageBitmap()
                }
                IconCache.put(key, imageBitmap)
            }
        }

        if (remoteIconTheme != null && (needsAccent || hasProcBg)) {
            runCatching {
                val accent = if (needsAccent) {
                    val isPastel = remoteIconTheme.backgroundColorSource == "app_pastel" ||
                        remoteIconTheme.backgroundEffect == "watercolor"
                    getOrExtractAppAccentColor(
                        cacheKey = "${app.key}|$iconPack|$overrideVal",
                        drawableProvider = ::ensureDrawable,
                        seedKey = app.key,
                        pastel = isPastel,
                    )
                } else {
                    0
                }
                if (hasProcBg) {
                    val bgKey = proceduralBgCacheKey(remoteIconTheme.backgroundEffect, app.key, px, accent)
                    if (IconCache.get(bgKey) == null) {
                        generateProceduralBackgroundBitmap(
                            effect = remoteIconTheme.backgroundEffect,
                            px = px,
                            seedKey = app.key,
                            accentColor = accent,
                        )?.asImageBitmap()?.let { IconCache.put(bgKey, it) }
                    }
                }
            }
        }
    }

    val (first, rest) = apps.partition { it.key in priorityKeys }
    // Explicitly off the caller's dispatcher: this is invoked from a LaunchedEffect, which
    // runs on Main, and coroutineScope/async would inherit it.
    withContext(Dispatchers.Default) {
        for (group in listOf(first, rest)) {
            if (group.isEmpty()) continue
            group.chunked(CHUNK_SIZE)
                .map { chunk -> async { chunk.forEach(::warm) } }
                .awaitAll()
        }
    }
}

/** Big enough that per-task overhead stays negligible against a drawable decode. */
private const val CHUNK_SIZE = 16

/**
 * Icon pack, per-app overrides, and themed icon settings, provided once for the whole tree.
 */
@Immutable
data class IconConfig(
    val pack: String?,
    val overrides: Map<String, String>,
    val themedIcons: Boolean = false,
    val themedIconStyle: ThemedIconStyle = ThemedIconStyle.MATERIAL_YOU,
    val iconShape: IconShape = IconShape.MATERIAL_YOU,
    val remoteIconTheme: RemoteIconThemeDefinition? = null,
)

fun IconShape.toComposeShape(): Shape = when (this) {
    IconShape.CIRCLE -> CircleShape
    IconShape.SQUIRCLE_IOS -> RoundedCornerShape(percent = 22)
    IconShape.MATERIAL_YOU -> RoundedCornerShape(percent = 28)
    IconShape.SQUARE -> RoundedCornerShape(percent = 4)
}

val LocalIconConfig = staticCompositionLocalOf {
    IconConfig(null, emptyMap(), false, ThemedIconStyle.MATERIAL_YOU, IconShape.MATERIAL_YOU, null)
}

@Composable
fun AppIcon(app: AppInfo, sizeDp: Int, modifier: Modifier = Modifier) {
    val config = LocalIconConfig.current
    if (config.themedIcons) {
        ThemedAppIcon(
            app = app,
            sizeDp = sizeDp,
            modifier = modifier,
            style = config.themedIconStyle,
            remoteTheme = config.remoteIconTheme,
        )
    } else {
        val context = LocalContext.current
        val viagaraApp = context.applicationContext as ViagaraApp
        val iconPackPackage = config.pack
        val overrideValue = config.overrides[app.key]
        val px = with(LocalDensity.current) { sizeDp.dp.roundToPx() }.coerceAtLeast(1)

        val iconShape = config.iconShape
        val cacheKey = iconCacheKey(app, iconPackPackage, overrideValue, px, iconShape)
        // Fast synchronous path: pre-warmed icons skip mutableStateOf & LaunchedEffect completely during fling.
        val cachedBitmap = IconCache.get(cacheKey)
        val currentBitmap = if (cachedBitmap != null) {
            cachedBitmap
        } else {
            var asyncBitmap by remember(cacheKey) { mutableStateOf<ImageBitmap?>(null) }
            if (asyncBitmap == null) {
                LaunchedEffect(cacheKey) {
                    val loaded = withContext(Dispatchers.Default) {
                        IconCache.get(cacheKey) ?: runCatching {
                            val drawable = resolveDrawable(context, viagaraApp, app, iconPackPackage, overrideValue)
                            rasterizeShapedBitmap(drawable, px, iconShape).asImageBitmap().also { IconCache.put(cacheKey, it) }
                        }.getOrNull()
                    }
                    if (loaded != null) {
                        asyncBitmap = loaded
                    }
                }
            }
            asyncBitmap
        }

        if (currentBitmap != null) {
            Image(
                bitmap = currentBitmap,
                contentDescription = app.label,
                modifier = modifier.size(sizeDp.dp),
            )
        } else {
            Box(modifier = modifier.size(sizeDp.dp))
        }
    }
}

/**
 * Renders an app icon using the system dynamic color (Material You / Monet theme).
 * Supports both [ThemedIconStyle.MATERIAL_YOU] (adaptive container + glyph) and
 * [ThemedIconStyle.MINIMALIST] (flat glyph tinted with wallpaper Monet accent color).
 */
@Composable
fun ThemedAppIcon(
    app: AppInfo,
    sizeDp: Int,
    modifier: Modifier = Modifier,
    style: ThemedIconStyle = LocalIconConfig.current.themedIconStyle,
    shape: IconShape = LocalIconConfig.current.iconShape,
    tintColor: Color? = null,
    containerColor: Color? = null,
    remoteTheme: RemoteIconThemeDefinition? = null,
) {
    val context = LocalContext.current
    val viagaraApp = context.applicationContext as ViagaraApp
    val config = LocalIconConfig.current
    val iconPackPackage = config.pack
    val overrideValue = config.overrides[app.key]
    val density = LocalDensity.current.density
    val px = with(LocalDensity.current) { sizeDp.dp.roundToPx() }.coerceAtLeast(1)
    val variantTag = remoteTheme?.glyphCacheTag()
    val needsAccent = remoteTheme?.needsAppAccentColor() == true
    val hasProcBg = remoteTheme?.hasProceduralBackground() == true

    val cacheKey = themedIconCacheKey(app, iconPackPackage, overrideValue, px, variantTag)
    val accentCacheKey = "${app.key}|$iconPackPackage|$overrideValue"
    val isPastelAccent = remoteTheme != null && (
        remoteTheme.backgroundColorSource == "app_pastel" ||
            remoteTheme.backgroundEffect == "watercolor"
        )
    // Fast synchronous path: skip state/coroutine allocations when all bitmaps/accent are already cached.
    val cachedGlyph = IconCache.get(cacheKey)
    val cachedAccent = if (needsAccent) getCachedAppAccentColor(accentCacheKey, pastel = isPastelAccent) else null
    val cachedProcBg = if (hasProcBg && remoteTheme != null && (!needsAccent || cachedAccent != null)) {
        IconCache.get(proceduralBgCacheKey(remoteTheme.backgroundEffect, app.key, px, cachedAccent ?: 0))
    } else {
        null
    }
    val allCached = cachedGlyph != null && (!needsAccent || cachedAccent != null) && (!hasProcBg || cachedProcBg != null)

    val currentBitmap: ImageBitmap?
    val resolvedAccentInt: Int?
    val resolvedProcBg: ImageBitmap?

    if (allCached) {
        currentBitmap = cachedGlyph
        resolvedAccentInt = cachedAccent
        resolvedProcBg = cachedProcBg
    } else {
        var bitmap by remember(cacheKey) { mutableStateOf(cachedGlyph) }
        var appAccentColorInt by remember(accentCacheKey, needsAccent, isPastelAccent) {
            mutableStateOf(cachedAccent)
        }
        var proceduralBgBitmap by remember(remoteTheme?.backgroundEffect, app.key, px, appAccentColorInt) {
            val initialBg = if (hasProcBg && remoteTheme != null && (!needsAccent || appAccentColorInt != null)) {
                IconCache.get(proceduralBgCacheKey(remoteTheme.backgroundEffect, app.key, px, appAccentColorInt ?: 0))
            } else {
                null
            }
            mutableStateOf(initialBg)
        }

        if (bitmap == null || (needsAccent && appAccentColorInt == null) || (hasProcBg && proceduralBgBitmap == null)) {
            LaunchedEffect(cacheKey, remoteTheme?.id, remoteTheme?.backgroundEffect, remoteTheme?.backgroundColorSource) {
                withContext(Dispatchers.Default) {
                    var resolvedDrawable: Drawable? = null
                    fun getDrawable(): Drawable =
                        resolvedDrawable ?: resolveDrawable(context, viagaraApp, app, iconPackPackage, overrideValue).also {
                            resolvedDrawable = it
                        }

                    if (bitmap == null) {
                        val loaded = IconCache.get(cacheKey) ?: runCatching {
                            val drawable = getDrawable()
                            val bmp = if (remoteTheme != null && variantTag != null) {
                                generateThemedGlyphForRemoteTheme(
                                    drawable = drawable,
                                    px = px,
                                    label = app.label,
                                    theme = remoteTheme,
                                    density = density,
                                    seedKey = app.key,
                                )
                            } else {
                                generateMonochromeBitmap(drawable, px, app.label)
                            }
                            bmp.asImageBitmap().also { IconCache.put(cacheKey, it) }
                        }.getOrNull()
                        if (loaded != null) bitmap = loaded
                    }

                    var accent = appAccentColorInt
                    if (needsAccent && accent == null && remoteTheme != null) {
                        accent = getOrExtractAppAccentColor(
                            cacheKey = accentCacheKey,
                            drawableProvider = ::getDrawable,
                            seedKey = app.key,
                            pastel = isPastelAccent,
                        )
                        appAccentColorInt = accent
                    }

                    if (hasProcBg && proceduralBgBitmap == null && remoteTheme != null) {
                        val bgKey = proceduralBgCacheKey(remoteTheme.backgroundEffect, app.key, px, accent ?: 0)
                        val loadedBg = IconCache.get(bgKey) ?: runCatching {
                            generateProceduralBackgroundBitmap(
                                effect = remoteTheme.backgroundEffect,
                                px = px,
                                seedKey = app.key,
                                accentColor = accent ?: 0,
                            )?.asImageBitmap()?.also { IconCache.put(bgKey, it) }
                        }.getOrNull()
                        if (loadedBg != null) proceduralBgBitmap = loadedBg
                    }
                }
            }
        }
        currentBitmap = bitmap
        resolvedAccentInt = appAccentColorInt
        resolvedProcBg = proceduralBgBitmap
    }

    val effectiveTintColor = tintColor ?: MaterialTheme.colorScheme.primary
    val effectiveContainerColor = containerColor ?: MaterialTheme.colorScheme.secondaryContainer

    if (remoteTheme != null) {
        RemoteThemedIconContainer(
            theme = remoteTheme,
            sizeDp = sizeDp,
            bitmap = currentBitmap,
            contentDescription = app.label,
            shape = shape,
            tintColorOverride = tintColor,
            proceduralBgBitmap = resolvedProcBg,
            appAccentColor = resolvedAccentInt?.let { Color(it) },
            modifier = modifier,
        )
        return
    }

    when (style) {
        ThemedIconStyle.MATERIAL_YOU -> {
            val composeShape = remember(shape) { shape.toComposeShape() }
            val glyphScale = if (shape == IconShape.CIRCLE) 0.68f else 0.74f
            Box(
                modifier = modifier
                    .size(sizeDp.dp)
                    .clip(composeShape)
                    .background(effectiveContainerColor, composeShape),
                contentAlignment = Alignment.Center,
            ) {
                if (currentBitmap != null) {
                    Image(
                        bitmap = currentBitmap,
                        contentDescription = app.label,
                        colorFilter = ColorFilter.tint(effectiveTintColor, BlendMode.SrcIn),
                        modifier = Modifier.size((sizeDp * glyphScale).dp),
                    )
                }
            }
        }
        ThemedIconStyle.MINIMALIST -> {
            Box(
                modifier = modifier.size(sizeDp.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (currentBitmap != null) {
                    Image(
                        bitmap = currentBitmap,
                        contentDescription = app.label,
                        colorFilter = ColorFilter.tint(effectiveTintColor, BlendMode.SrcIn),
                        modifier = Modifier.size(sizeDp.dp),
                    )
                }
            }
        }
        ThemedIconStyle.OLED_DARK -> {
            val composeShape = remember(shape) { shape.toComposeShape() }
            val glyphScale = if (shape == IconShape.CIRCLE) 0.66f else 0.72f
            Box(
                modifier = modifier
                    .size(sizeDp.dp)
                    .clip(composeShape)
                    .background(Color.Black, composeShape)
                    .border(1.dp, Color(0xFF262626), composeShape),
                contentAlignment = Alignment.Center,
            ) {
                if (currentBitmap != null) {
                    Image(
                        bitmap = currentBitmap,
                        contentDescription = app.label,
                        colorFilter = ColorFilter.tint(Color(0xFFEDEDED), BlendMode.SrcIn),
                        modifier = Modifier.size((sizeDp * glyphScale).dp),
                    )
                }
            }
        }
        ThemedIconStyle.GLASS -> {
            GlassIconContainer(
                sizeDp = sizeDp,
                bitmap = currentBitmap,
                contentDescription = app.label,
                modifier = modifier,
                tintColor = tintColor,
                shape = shape,
            )
        }
    }
}

@Composable
fun GlassIconContainer(
    sizeDp: Int,
    bitmap: ImageBitmap?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tintColor: Color? = null,
    style: GlassStyle = GlassStyle.ICON,
    shape: IconShape = LocalIconConfig.current.iconShape,
    tintOpacity: Int = 20,
    preserveColors: Boolean = false,
    glyphAlpha: Float = 1f,
    glyphScaleOverride: Float? = null,
) {
    val isDark = isSystemInDarkTheme()
    val defaultGlyphColor = if (isDark) Color(0xFFF2F2F2) else MaterialTheme.colorScheme.primary
    val effectiveGlyphTint = tintColor ?: defaultGlyphColor
    val composeShape = remember(shape) { shape.toComposeShape() }

    GlassSurface(
        modifier = modifier.size(sizeDp.dp),
        cornerFraction = shape.cornerFraction,
        style = style,
        tintOpacity = tintOpacity,
    ) {
        if (bitmap != null) {
            val glyphScale = glyphScaleOverride ?: if (shape == IconShape.CIRCLE) 0.66f else 0.72f
            if (preserveColors) {
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    alpha = glyphAlpha,
                    modifier = Modifier
                        .size((sizeDp * glyphScale).dp)
                        .clip(composeShape),
                )
            } else {
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    colorFilter = ColorFilter.tint(effectiveGlyphTint, BlendMode.SrcIn),
                    modifier = Modifier.size((sizeDp * glyphScale).dp),
                )
            }
        }
    }
}

/**
 * Resolves a remote icon theme color token or `#RRGGBB` / `#AARRGGBB` hex string against the
 * active Material You [ColorScheme].
 */
fun resolveIconThemeColor(
    spec: String?,
    colorScheme: ColorScheme,
    isDark: Boolean,
    fallback: Color,
): Color {
    val clean = spec?.trim().orEmpty()
    if (clean.isEmpty()) return fallback
    if (clean.startsWith("#")) {
        return runCatching { Color(AndroidColor.parseColor(clean)) }.getOrDefault(fallback)
    }
    return when (clean.lowercase()) {
        "primary" -> colorScheme.primary
        "onprimary" -> colorScheme.onPrimary
        "primarycontainer" -> colorScheme.primaryContainer
        "onprimarycontainer" -> colorScheme.onPrimaryContainer
        "secondary" -> colorScheme.secondary
        "onsecondary" -> colorScheme.onSecondary
        "secondarycontainer" -> colorScheme.secondaryContainer
        "onsecondarycontainer" -> colorScheme.onSecondaryContainer
        "tertiary" -> colorScheme.tertiary
        "ontertiary" -> colorScheme.onTertiary
        "tertiarycontainer" -> colorScheme.tertiaryContainer
        "ontertiarycontainer" -> colorScheme.onTertiaryContainer
        "surface" -> colorScheme.surface
        "onsurface" -> colorScheme.onSurface
        "surfacevariant" -> colorScheme.surfaceVariant
        "onsurfacevariant" -> colorScheme.onSurfaceVariant
        "surfacecontainer" -> colorScheme.surfaceContainer
        "surfacecontainerhigh" -> colorScheme.surfaceContainerHigh
        "outline" -> colorScheme.outline
        "outlinevariant" -> colorScheme.outlineVariant
        "error" -> colorScheme.error
        "black" -> Color.Black
        "white" -> Color.White
        "transparent" -> Color.Transparent
        "auto_glyph" -> if (isDark) Color(0xFFF2F2F2) else colorScheme.primary
        else -> fallback
    }
}

/**
 * Renders a monochrome app or folder glyph using a remotely hosted [RemoteIconThemeDefinition].
 * Supports `"container"` (solid or angled gradient + border + glow + solid/gradient glyph),
 * `"flat"` (minimalist floating glyph with optional glow/gradient), and `"glass"`.
 */
@Composable
fun RemoteThemedIconContainer(
    theme: RemoteIconThemeDefinition,
    sizeDp: Int,
    bitmap: ImageBitmap?,
    contentDescription: String?,
    shape: IconShape = LocalIconConfig.current.iconShape,
    tintColorOverride: Color? = null,
    proceduralBgBitmap: ImageBitmap? = null,
    appAccentColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    val composeShape = remember(shape) { shape.toComposeShape() }

    val resolvedGlyphColor = (tintColorOverride ?: resolveIconThemeColor(
        spec = theme.glyphColor,
        colorScheme = colorScheme,
        isDark = isDark,
        fallback = colorScheme.primary,
    )).copy(alpha = theme.glyphAlpha)

    val resolvedGlyphGradientEnd = if (tintColorOverride == null && theme.glyphGradientEndColor != null) {
        resolveIconThemeColor(
            spec = theme.glyphGradientEndColor,
            colorScheme = colorScheme,
            isDark = isDark,
            fallback = resolvedGlyphColor,
        ).copy(alpha = theme.glyphAlpha)
    } else {
        null
    }

    val preserveColors = theme.glyphSource == "color" ||
        theme.glyphSource == "original" ||
        theme.glyphSource == "edge_chroma"

    if (theme.renderMode == "glass") {
        val customGlassStyle = remember(theme) {
            GlassStyle.ICON.copy(
                refraction = theme.glassRefraction,
                depth = theme.glassDepth,
                dispersion = theme.glassDispersion,
                vibrancy = theme.glassVibrancy,
                rim = theme.glassRim,
                outlineWidth = theme.glassOutlineWidth,
                outlineOpacity = theme.glassOutlineOpacity,
            )
        }
        val glassGlyphScale = if (shape == IconShape.CIRCLE) theme.glyphScaleCircle else theme.glyphScaleDefault
        GlassIconContainer(
            sizeDp = sizeDp,
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            tintColor = resolvedGlyphColor,
            style = customGlassStyle,
            shape = shape,
            tintOpacity = theme.glassTintOpacity,
            preserveColors = preserveColors,
            glyphAlpha = theme.glyphAlpha,
            glyphScaleOverride = glassGlyphScale,
        )
        return
    }

    val glyphScale = if (theme.renderMode == "flat" || theme.backgroundType == "none") {
        if (theme.glyphSource in setOf("color", "edge_mono", "edge_chroma")) 1f
        else if (shape == IconShape.CIRCLE) theme.glyphScaleCircle else theme.glyphScaleDefault
    } else if (shape == IconShape.CIRCLE) {
        theme.glyphScaleCircle
    } else {
        theme.glyphScaleDefault
    }

    val useDynamicAppColor = (theme.backgroundColorSource == "app_vibrant" ||
        theme.backgroundColorSource == "app_pastel") && appAccentColor != null

    val bgStartColor = if (useDynamicAppColor && appAccentColor != null) {
        appAccentColor.copy(alpha = theme.backgroundAlpha)
    } else {
        resolveIconThemeColor(
            spec = theme.backgroundColor,
            colorScheme = colorScheme,
            isDark = isDark,
            fallback = colorScheme.secondaryContainer,
        ).copy(alpha = theme.backgroundAlpha)
    }

    val bgEndColor = if (useDynamicAppColor && appAccentColor != null && theme.backgroundType == "gradient") {
        lerp(appAccentColor, Color.White, 0.24f).copy(alpha = theme.backgroundAlpha)
    } else {
        theme.backgroundGradientEndColor?.let {
            resolveIconThemeColor(
                spec = it,
                colorScheme = colorScheme,
                isDark = isDark,
                fallback = bgStartColor,
            ).copy(alpha = theme.backgroundAlpha)
        }
    }

    val borderCol = theme.borderColor?.let {
        resolveIconThemeColor(
            spec = it,
            colorScheme = colorScheme,
            isDark = isDark,
            fallback = colorScheme.outline,
        ).copy(alpha = theme.borderAlpha)
    }

    val glowColor = if (theme.glyphGlowRadiusDp > 0f) {
        resolveIconThemeColor(
            spec = theme.glyphGlowColor ?: theme.glyphColor,
            colorScheme = colorScheme,
            isDark = isDark,
            fallback = resolvedGlyphColor,
        ).copy(alpha = theme.glyphGlowAlpha)
    } else {
        null
    }

    val isFloating = theme.renderMode == "flat" || theme.backgroundType == "none"
    val replaceBackgroundWithProcedural = proceduralBgBitmap != null && theme.backgroundEffect != "dot_grid"

    val containerModifier = if (isFloating) {
        modifier.size(sizeDp.dp)
    } else {
        val bgMod = if (replaceBackgroundWithProcedural) {
            Modifier
        } else if (theme.backgroundType == "gradient" && bgEndColor != null) {
            val angleRad = theme.backgroundGradientAngle.toDouble() * PI / 180.0
            val cosA = cos(angleRad).toFloat()
            val sinA = sin(angleRad).toFloat()
            Modifier.drawBehind {
                val halfW = size.width * 0.5f
                val halfH = size.height * 0.5f
                val start = Offset(halfW - cosA * halfW, halfH - sinA * halfH)
                val end = Offset(halfW + cosA * halfW, halfH + sinA * halfH)
                drawRect(brush = Brush.linearGradient(colors = listOf(bgStartColor, bgEndColor), start = start, end = end))
            }
        } else {
            Modifier.background(bgStartColor, composeShape)
        }
        modifier
            .size(sizeDp.dp)
            .clip(composeShape)
            .then(bgMod)
    }

    Box(
        modifier = containerModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (!isFloating && proceduralBgBitmap != null) {
            Image(
                bitmap = proceduralBgBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (glowColor != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = (size.minDimension * 0.42f + theme.glyphGlowRadiusDp.dp.toPx())
                    .coerceAtMost(size.minDimension * 0.65f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowColor, Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
        }
        if (bitmap != null) {
            val glyphSize = (sizeDp * glyphScale).dp
            if (preserveColors) {
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    alpha = theme.glyphAlpha,
                    modifier = Modifier.size(glyphSize),
                )
            } else if (resolvedGlyphGradientEnd != null) {
                val glyphBrush = remember(resolvedGlyphColor, resolvedGlyphGradientEnd) {
                    Brush.linearGradient(colors = listOf(resolvedGlyphColor, resolvedGlyphGradientEnd))
                }
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    modifier = Modifier
                        .size(glyphSize)
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        .drawWithContent {
                            drawContent()
                            drawRect(brush = glyphBrush, blendMode = BlendMode.SrcIn)
                        },
                )
            } else {
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    colorFilter = ColorFilter.tint(resolvedGlyphColor, BlendMode.SrcIn),
                    modifier = Modifier.size(glyphSize),
                )
            }
        }
        if (!isFloating && theme.borderWidthDp > 0f && borderCol != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(theme.borderWidthDp.dp, borderCol, composeShape),
            )
        }
    }
}

internal fun generateMonochromeBitmap(drawable: Drawable, px: Int, label: String = ""): Bitmap {
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    // 1. Android 13+ official monochrome adaptive icon layer
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && drawable is AdaptiveIconDrawable) {
        val mono = drawable.monochrome
        if (mono != null) {
            val layer = mono.mutate()
            layer.setBounds(0, 0, px, px)
            layer.draw(canvas)
            convertToWhiteMask(bitmap)
            if (hasSufficientVisiblePixels(bitmap)) {
                return autoFrameGlyphBitmap(bitmap, px)
            }
        }
    }

    // 2. Adaptive icon foreground layer fallback
    if (drawable is AdaptiveIconDrawable) {
        bitmap.eraseColor(AndroidColor.TRANSPARENT)
        val fg = drawable.foreground.mutate()
        fg.setBounds(0, 0, px, px)
        fg.draw(canvas)
        stripCornerBackground(bitmap)
        convertToWhiteMask(bitmap)
        if (hasSufficientVisiblePixels(bitmap)) {
            return autoFrameGlyphBitmap(bitmap, px)
        }
    }

    // 3. Fallback for non-adaptive drawables (legacy or custom icons)
    bitmap.eraseColor(AndroidColor.TRANSPARENT)
    val target = drawable.mutate()
    target.setBounds(0, 0, px, px)
    target.draw(canvas)
    stripCornerBackground(bitmap)
    convertToWhiteMask(bitmap)
    if (hasSufficientVisiblePixels(bitmap)) {
        return autoFrameGlyphBitmap(bitmap, px)
    }

    // 4. Absolute fallback: Monogram with first letter of the app label
    return generateMonogramBitmap(label, px)
}

private fun stripCornerBackground(bitmap: Bitmap) {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 8) return

    val margin = 2
    val c1 = bitmap.getPixel(margin, margin)
    val c2 = bitmap.getPixel(w - margin - 1, margin)
    val c3 = bitmap.getPixel(margin, h - margin - 1)
    val c4 = bitmap.getPixel(w - margin - 1, h - margin - 1)

    val a1 = AndroidColor.alpha(c1)
    val a2 = AndroidColor.alpha(c2)
    val a3 = AndroidColor.alpha(c3)
    val a4 = AndroidColor.alpha(c4)

    val corners = intArrayOf(c1, c2, c3, c4)
    val alphas = intArrayOf(a1, a2, a3, a4)
    var opaqueCorners = 0
    for (a in alphas) {
        if (a > 180) opaqueCorners++
    }

    if (opaqueCorners < 3) return

    var totalR = 0
    var totalG = 0
    var totalB = 0
    var count = 0
    for (i in 0 until 4) {
        if (alphas[i] > 180) {
            totalR += AndroidColor.red(corners[i])
            totalG += AndroidColor.green(corners[i])
            totalB += AndroidColor.blue(corners[i])
            count++
        }
    }
    if (count == 0) return
    val bgR = totalR / count
    val bgG = totalG / count
    val bgB = totalB / count

    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    val toleranceSq = 42 * 42
    var strippedCount = 0

    for (i in pixels.indices) {
        val p = pixels[i]
        val a = AndroidColor.alpha(p)
        if (a > 180) {
            val dr = AndroidColor.red(p) - bgR
            val dg = AndroidColor.green(p) - bgG
            val db = AndroidColor.blue(p) - bgB
            val distSq = dr * dr + dg * dg + db * db
            if (distSq <= toleranceSq) {
                pixels[i] = 0
                strippedCount++
            }
        }
    }

    if (strippedCount < (pixels.size * 0.95)) {
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }
}

private fun convertToWhiteMask(bitmap: Bitmap) {
    val width = bitmap.width
    val height = bitmap.height
    val count = width * height
    val pixels = IntArray(count)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    var minLum = 1.0f
    var maxLum = 0.0f
    var hasVisiblePixels = false

    val lums = FloatArray(count)
    for (i in 0 until count) {
        val pixel = pixels[i]
        val a = AndroidColor.alpha(pixel)
        if (a > 25) {
            val r = AndroidColor.red(pixel)
            val g = AndroidColor.green(pixel)
            val b = AndroidColor.blue(pixel)
            val lum = (299 * r + 587 * g + 114 * b) / 255000f
            lums[i] = lum
            if (lum < minLum) minLum = lum
            if (lum > maxLum) maxLum = lum
            hasVisiblePixels = true
        }
    }

    if (!hasVisiblePixels) return

    val contrast = maxLum - minLum
    val hasContrast = contrast > 0.25f

    for (i in 0 until count) {
        val pixel = pixels[i]
        val a = AndroidColor.alpha(pixel)
        if (a <= 25) {
            pixels[i] = 0
            continue
        }

        val lum = lums[i]
        val finalAlpha = if (hasContrast) {
            val normLum = ((lum - minLum) / contrast).coerceIn(0f, 1f)
            val factor = 0.35f + 0.65f * normLum
            (a * factor).toInt().coerceIn(0, 255)
        } else {
            a
        }

        pixels[i] = AndroidColor.argb(finalAlpha, 255, 255, 255)
    }

    bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
}

private fun hasSufficientVisiblePixels(bitmap: Bitmap): Boolean {
    val count = bitmap.width * bitmap.height
    val pixels = IntArray(count)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    var visible = 0
    for (p in pixels) {
        if (AndroidColor.alpha(p) > 30) visible++
    }
    return visible >= (count * 0.02)
}

private fun autoFrameGlyphBitmap(src: Bitmap, targetPx: Int): Bitmap {
    val w = src.width
    val h = src.height
    if (w <= 0 || h <= 0) return src

    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)

    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1

    for (y in 0 until h) {
        val rowOffset = y * w
        for (x in 0 until w) {
            val alpha = AndroidColor.alpha(pixels[rowOffset + x])
            if (alpha > 20) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }

    if (maxX < minX || maxY < minY) {
        return src
    }

    val cropW = maxX - minX + 1
    val cropH = maxY - minY + 1

    if (cropW < 4 || cropH < 4) {
        return src
    }

    val output = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)

    val targetContentSize = targetPx * 0.86f
    val scale = minOf(targetContentSize / cropW.toFloat(), targetContentSize / cropH.toFloat())

    val destW = cropW * scale
    val destH = cropH * scale
    val destLeft = (targetPx - destW) / 2f
    val destTop = (targetPx - destH) / 2f

    val srcRect = Rect(minX, minY, maxX + 1, maxY + 1)
    val destRect = RectF(destLeft, destTop, destLeft + destW, destTop + destH)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(src, srcRect, destRect, paint)

    return output
}

private fun generateMonogramBitmap(label: String, px: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val text = label.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "A"

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        textSize = px * 0.65f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val yPos = (px / 2f) - ((paint.descent() + paint.ascent()) / 2f)
    canvas.drawText(text, px / 2f, yPos, paint)
    return bitmap
}

/**
 * Resolves an icon override — an icon-pack drawable or a picture from the gallery — for
 * either an app or a folder. Both use the same encoding on purpose, so a folder can take any
 * icon an app can.
 */
internal fun decodeIconOverride(
    context: Context,
    viagaraApp: ViagaraApp,
    override: String?,
): Drawable? = when {
    override == null -> null

    override.startsWith(ICON_PACK_OVERRIDE_PREFIX) -> {
        val body = override.removePrefix(ICON_PACK_OVERRIDE_PREFIX)
        val split = body.lastIndexOf(':')
        if (split <= 0) {
            null
        } else {
            viagaraApp.iconPackRepository.loadPackDrawable(
                body.substring(0, split),
                body.substring(split + 1),
            )
        }
    }

    else -> runCatching {
        val uri = Uri.parse(override)
        context.contentResolver.openInputStream(uri)?.use { stream ->
            Drawable.createFromStream(stream, uri.toString())
        }
    }.getOrNull()
}

private fun resolveDrawable(
    context: Context,
    viagaraApp: ViagaraApp,
    app: AppInfo,
    iconPackPackage: String?,
    overrideValue: String?,
): Drawable =
    decodeIconOverride(context, viagaraApp, overrideValue)
        ?: viagaraApp.iconPackRepository.getIcon(iconPackPackage, app.componentName) {
            viagaraApp.appRepository.loadIcon(app.componentName)
        }