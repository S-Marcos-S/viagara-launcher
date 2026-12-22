// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.common

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import dev.viagaralauncher.data.RemoteIconThemeDefinition
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val appColorCache = ConcurrentHashMap<String, Int>()

internal fun RemoteIconThemeDefinition.glyphCacheTag(): String? = when (glyphSource) {
    "monochrome", "" -> null
    "color" -> "color|${glyphOutlineWidthDp}|${glyphOutlineColor}|${glyphShadowRadiusDp}|${glyphShadowAlpha}"
    "dots" -> "dots|${dotGridSize}"
    else -> glyphSource
}

internal fun RemoteIconThemeDefinition.needsAppAccentColor(): Boolean =
    backgroundColorSource == "app_vibrant" ||
        backgroundColorSource == "app_pastel" ||
        backgroundEffect == "watercolor"

internal fun RemoteIconThemeDefinition.hasProceduralBackground(): Boolean =
    backgroundEffect in setOf("watercolor", "marble", "stellar", "dot_grid")

internal fun getCachedAppAccentColor(
    cacheKey: String,
    pastel: Boolean,
): Int? = appColorCache["$cacheKey|pastel=$pastel"]

internal fun getOrExtractAppAccentColor(
    cacheKey: String,
    drawableProvider: () -> Drawable,
    seedKey: String,
    pastel: Boolean,
): Int {
    val key = "$cacheKey|pastel=$pastel"
    appColorCache[key]?.let { return it }
    val color = runCatching {
        extractAppAccentColor(drawableProvider(), seedKey, pastel)
    }.getOrElse {
        fallbackHueColor(seedKey, pastel)
    }
    if (appColorCache.size > 1024) {
        appColorCache.clear()
    }
    appColorCache[key] = color
    return color
}

internal fun generateThemedGlyphForRemoteTheme(
    drawable: Drawable,
    px: Int,
    label: String,
    theme: RemoteIconThemeDefinition,
    density: Float,
    seedKey: String,
): Bitmap = when (theme.glyphSource) {
    "original" -> drawable.toBitmap(px, px)
    "color" -> generateStickerBitmap(drawable, px, label, theme, density)
    "edge_mono" -> generateOutlineBitmap(drawable, px, label, chroma = false, seedKey = seedKey)
    "edge_chroma" -> generateOutlineBitmap(drawable, px, label, chroma = true, seedKey = seedKey)
    "dots" -> generateDotsBitmap(drawable, px, label, theme.dotGridSize)
    else -> generateMonochromeBitmap(drawable, px, label)
}

/**
 * Extracts a vibrant or pastel dominant hue from [drawable], with a deterministic fallback hue
 * when the icon is purely monochrome/grayscale.
 */
private fun extractAppAccentColor(drawable: Drawable, seedKey: String, pastel: Boolean): Int {
    val samplePx = 24
    val bmp = Bitmap.createBitmap(samplePx, samplePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val target = if (drawable is AdaptiveIconDrawable) {
        drawable.foreground.mutate()
    } else {
        drawable.mutate()
    }
    target.setBounds(0, 0, samplePx, samplePx)
    target.draw(canvas)

    val pixels = IntArray(samplePx * samplePx)
    bmp.getPixels(pixels, 0, samplePx, 0, 0, samplePx, samplePx)
    bmp.recycle()

    val bucketWeights = FloatArray(24)
    val bucketHueSum = FloatArray(24)
    val hsl = FloatArray(3)
    var totalWeight = 0f

    for (p in pixels) {
        val a = AndroidColor.alpha(p)
        if (a < 128) continue
        ColorUtils.colorToHSL(p, hsl)
        val sat = hsl[1]
        val lum = hsl[2]
        if (sat < 0.22f || lum < 0.12f || lum > 0.90f) continue
        val w = sat * (a / 255f)
        val bucket = ((hsl[0] / 15f).toInt()).coerceIn(0, 23)
        bucketWeights[bucket] += w
        bucketHueSum[bucket] += hsl[0] * w
        totalWeight += w
    }

    if (totalWeight <= 0.1f && drawable is AdaptiveIconDrawable) {
        // Retry with full drawable (background + foreground) if foreground was monochrome
        val fullBmp = Bitmap.createBitmap(samplePx, samplePx, Bitmap.Config.ARGB_8888)
        val fullCanvas = Canvas(fullBmp)
        val fullTarget = drawable.mutate()
        fullTarget.setBounds(0, 0, samplePx, samplePx)
        fullTarget.draw(fullCanvas)
        fullBmp.getPixels(pixels, 0, samplePx, 0, 0, samplePx, samplePx)
        fullBmp.recycle()
        for (p in pixels) {
            val a = AndroidColor.alpha(p)
            if (a < 128) continue
            ColorUtils.colorToHSL(p, hsl)
            if (hsl[1] < 0.22f || hsl[2] < 0.12f || hsl[2] > 0.90f) continue
            val w = hsl[1] * (a / 255f)
            val bucket = ((hsl[0] / 15f).toInt()).coerceIn(0, 23)
            bucketWeights[bucket] += w
            bucketHueSum[bucket] += hsl[0] * w
            totalWeight += w
        }
    }

    if (totalWeight <= 0.1f) {
        return fallbackHueColor(seedKey, pastel)
    }

    var bestBucket = 0
    for (i in 1 until 24) {
        if (bucketWeights[i] > bucketWeights[bestBucket]) bestBucket = i
    }
    val hue = (bucketHueSum[bestBucket] / bucketWeights[bestBucket].coerceAtLeast(0.001f)).coerceIn(0f, 360f)
    return if (pastel) {
        ColorUtils.HSLToColor(floatArrayOf(hue, 0.56f, 0.80f))
    } else {
        ColorUtils.HSLToColor(floatArrayOf(hue, 0.80f, 0.55f))
    }
}

private fun fallbackHueColor(seedKey: String, pastel: Boolean): Int {
    val hue = ((seedKey.hashCode() and 0x7FFFFFFF) % 12) * 30f
    return if (pastel) {
        ColorUtils.HSLToColor(floatArrayOf(hue, 0.54f, 0.80f))
    } else {
        ColorUtils.HSLToColor(floatArrayOf(hue, 0.78f, 0.55f))
    }
}

/**
 * Generates a die-cut sticker icon: preserves the vibrant app foreground silhouette,
 * wraps it in a thick crisp contour border (like Niagara Sticker Anycons), and adds a soft drop shadow.
 */
private fun generateStickerBitmap(
    drawable: Drawable,
    px: Int,
    label: String,
    theme: RemoteIconThemeDefinition,
    density: Float,
): Bitmap {
    val outlinePx = if (theme.glyphOutlineWidthDp > 0f) {
        (theme.glyphOutlineWidthDp * density).coerceIn(2f, px * 0.13f)
    } else {
        0f
    }
    val shadowPx = if (theme.glyphShadowRadiusDp > 0f) {
        (theme.glyphShadowRadiusDp * density).coerceIn(0f, px * 0.09f)
    } else {
        0f
    }

    val insetFrac = (0.76f - (outlinePx / px.toFloat()) * 0.8f).coerceIn(0.60f, 0.78f)
    val fgSize = (px * insetFrac).roundToInt().coerceAtLeast(8)
    val rawFg = extractColoredForeground(drawable, fgSize, label)
    val framedFg = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val fgCanvas = Canvas(framedFg)
    val left = (px - rawFg.width) / 2f
    val top = (px - rawFg.height) / 2f - shadowPx * 0.15f
    fgCanvas.drawBitmap(rawFg, left, top, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    rawFg.recycle()

    val output = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val outCanvas = Canvas(output)

    if (outlinePx > 0f) {
        val outlineColorInt = parseSimpleHexColor(theme.glyphOutlineColor, AndroidColor.WHITE)
        val stickerBase = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val baseCanvas = Canvas(stickerBase)
        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(outlineColorInt, PorterDuff.Mode.SRC_IN)
        }

        // Two-ring radial stamp produces a smooth die-cut silhouette without staircase artifacts
        val innerSteps = 12
        val innerR = outlinePx * 0.52f
        for (i in 0 until innerSteps) {
            val angle = (2.0 * PI * i) / innerSteps
            baseCanvas.drawBitmap(
                framedFg,
                (cos(angle) * innerR).toFloat(),
                (sin(angle) * innerR).toFloat(),
                tintPaint,
            )
        }
        val outerSteps = 24
        for (i in 0 until outerSteps) {
            val angle = (2.0 * PI * i) / outerSteps
            baseCanvas.drawBitmap(
                framedFg,
                (cos(angle) * outlinePx).toFloat(),
                (sin(angle) * outlinePx).toFloat(),
                tintPaint,
            )
        }
        baseCanvas.drawBitmap(framedFg, 0f, 0f, tintPaint)

        if (shadowPx > 0f) {
            val shadowAlpha = (theme.glyphShadowAlpha * 255f).roundToInt().coerceIn(0, 255)
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(
                    AndroidColor.argb(shadowAlpha, 0, 0, 0),
                    PorterDuff.Mode.SRC_IN,
                )
                maskFilter = BlurMaskFilter(shadowPx.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
            }
            outCanvas.drawBitmap(stickerBase, 0f, shadowPx * 0.42f, shadowPaint)
        }

        outCanvas.drawBitmap(stickerBase, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        stickerBase.recycle()
    }

    outCanvas.drawBitmap(framedFg, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    framedFg.recycle()
    return output
}

private fun extractColoredForeground(drawable: Drawable, targetPx: Int, label: String): Bitmap {
    val bmp = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    if (drawable is AdaptiveIconDrawable) {
        val fg = drawable.foreground.mutate()
        fg.setBounds(0, 0, targetPx, targetPx)
        fg.draw(canvas)
        stripUniformCornerBackground(bmp)
        if (!hasVisibleContent(bmp)) {
            bmp.eraseColor(AndroidColor.TRANSPARENT)
            val full = drawable.mutate()
            full.setBounds(0, 0, targetPx, targetPx)
            full.draw(canvas)
        }
    } else {
        val target = drawable.mutate()
        target.setBounds(0, 0, targetPx, targetPx)
        target.draw(canvas)
        stripUniformCornerBackground(bmp)
    }

    if (!hasVisibleContent(bmp)) {
        // Fallback colorful rounded monogram badge if drawable was empty
        bmp.eraseColor(AndroidColor.TRANSPARENT)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fallbackHueColor(label, pastel = false)
        }
        val rect = RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat())
        canvas.drawRoundRect(rect, targetPx * 0.26f, targetPx * 0.26f, badgePaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            textSize = targetPx * 0.58f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val y = (targetPx / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
        val ch = label.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "A"
        canvas.drawText(ch, targetPx / 2f, y, textPaint)
        return bmp
    }

    // If the foreground artwork still occupies the full square edge-to-edge, clip it to a squircle
    // so the resulting sticker looks like a clean rounded die-cut badge rather than a sharp box.
    if (isFullBleedSquare(bmp)) {
        val clipped = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
        val clipCanvas = Canvas(clipped)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = targetPx * 0.24f
        clipCanvas.drawRoundRect(RectF(0f, 0f, targetPx.toFloat(), targetPx.toFloat()), r, r, maskPaint)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        clipCanvas.drawBitmap(bmp, 0f, 0f, maskPaint)
        bmp.recycle()
        return clipped
    }

    return trimAndCenterBitmap(bmp, targetPx)
}

/**
 * Generates crisp wireframe line-art icons (`Outline` monochrome or `Outline Chroma` multi-color)
 * using 2x supersampled Sobel edge detection across alpha + color channels.
 */
private fun generateOutlineBitmap(
    drawable: Drawable,
    px: Int,
    label: String,
    chroma: Boolean,
    seedKey: String,
): Bitmap {
    val workPx = (px * 2).coerceIn(96, 224)
    val src = Bitmap.createBitmap(workPx, workPx, Bitmap.Config.ARGB_8888)
    val srcCanvas = Canvas(src)

    var usedMonochromeLayer = false
    if (!chroma && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && drawable is AdaptiveIconDrawable) {
        val mono = drawable.monochrome
        if (mono != null) {
            val layer = mono.mutate()
            layer.setBounds(0, 0, workPx, workPx)
            layer.draw(srcCanvas)
            if (hasVisibleContent(src)) {
                usedMonochromeLayer = true
            } else {
                src.eraseColor(AndroidColor.TRANSPARENT)
            }
        }
    }

    if (!usedMonochromeLayer) {
        if (drawable is AdaptiveIconDrawable) {
            val fg = drawable.foreground.mutate()
            fg.setBounds(0, 0, workPx, workPx)
            fg.draw(srcCanvas)
            stripUniformCornerBackground(src)
            if (!hasVisibleContent(src)) {
                src.eraseColor(AndroidColor.TRANSPARENT)
                val full = drawable.mutate()
                full.setBounds(0, 0, workPx, workPx)
                full.draw(srcCanvas)
            }
        } else {
            val target = drawable.mutate()
            target.setBounds(0, 0, workPx, workPx)
            target.draw(srcCanvas)
            stripUniformCornerBackground(src)
        }
    }

    val framed = trimAndCenterBitmap(src, workPx, fillFraction = 0.86f)
    val pixels = IntArray(workPx * workPx)
    framed.getPixels(pixels, 0, workPx, 0, 0, workPx, workPx)
    framed.recycle()

    val aArr = FloatArray(workPx * workPx)
    val rArr = FloatArray(workPx * workPx)
    val gArr = FloatArray(workPx * workPx)
    val bArr = FloatArray(workPx * workPx)
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = AndroidColor.alpha(p) / 255f
        aArr[i] = a * 255f
        rArr[i] = AndroidColor.red(p) * a
        gArr[i] = AndroidColor.green(p) * a
        bArr[i] = AndroidColor.blue(p) * a
    }

    val edgeAlpha = IntArray(workPx * workPx)
    for (y in 1 until workPx - 1) {
        val row = y * workPx
        val prevRow = (y - 1) * workPx
        val nextRow = (y + 1) * workPx
        for (x in 1 until workPx - 1) {
            val gxA = sobelX(aArr, prevRow, row, nextRow, x)
            val gyA = sobelY(aArr, prevRow, row, nextRow, x)
            val alphaGrad = hypot(gxA, gyA) * 0.28f

            val colorGrad = if (usedMonochromeLayer) {
                0f
            } else {
                val gxR = sobelX(rArr, prevRow, row, nextRow, x)
                val gyR = sobelY(rArr, prevRow, row, nextRow, x)
                val gxG = sobelX(gArr, prevRow, row, nextRow, x)
                val gyG = sobelY(gArr, prevRow, row, nextRow, x)
                val gxB = sobelX(bArr, prevRow, row, nextRow, x)
                val gyB = sobelY(bArr, prevRow, row, nextRow, x)
                maxOf(
                    hypot(gxR, gyR),
                    hypot(gxG, gyG),
                    hypot(gxB, gyB),
                ) * 0.24f
            }

            val strength = maxOf(alphaGrad, colorGrad)
            if (strength > 24f) {
                val norm = ((strength - 24f) / 60f).coerceIn(0f, 1f)
                edgeAlpha[row + x] = (norm * 255f).roundToInt().coerceIn(0, 255)
            }
        }
    }

    // Gentle 3x3 thickening at 2x supersample so strokes remain crisp when downscaled
    val thickened = IntArray(workPx * workPx)
    for (y in 1 until workPx - 1) {
        val row = y * workPx
        for (x in 1 until workPx - 1) {
            var maxN = edgeAlpha[row + x]
            for (dy in -1..1) {
                val nRow = (y + dy) * workPx
                for (dx in -1..1) {
                    val v = (edgeAlpha[nRow + x + dx] * 0.72f).roundToInt()
                    if (v > maxN) maxN = v
                }
            }
            thickened[row + x] = maxN
        }
    }

    val outWork = IntArray(workPx * workPx)
    val hsl = FloatArray(3)
    val seedOffset = ((seedKey.hashCode() and 0x7FFFFFFF) % 1000) / 1000f
    var visibleCount = 0

    for (y in 0 until workPx) {
        val row = y * workPx
        for (x in 0 until workPx) {
            val idx = row + x
            val ea = thickened[idx]
            if (ea <= 20) continue
            visibleCount++
            if (!chroma) {
                outWork[idx] = AndroidColor.argb(ea, 255, 255, 255)
            } else {
                val vividColor = sampleVibrantColorNear(pixels, workPx, x, y, hsl)
                    ?: spectrumChromaColor((x + y) / (2f * workPx) + seedOffset)
                outWork[idx] = AndroidColor.argb(
                    ea,
                    AndroidColor.red(vividColor),
                    AndroidColor.green(vividColor),
                    AndroidColor.blue(vividColor),
                )
            }
        }
    }

    if (visibleCount < (workPx * workPx * 0.008f)) {
        return generateStrokedMonogram(label, px, chroma, seedKey)
    }

    val workBmp = Bitmap.createBitmap(workPx, workPx, Bitmap.Config.ARGB_8888)
    workBmp.setPixels(outWork, 0, workPx, 0, 0, workPx, workPx)

    val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val outCanvas = Canvas(out)
    outCanvas.drawBitmap(
        workBmp,
        Rect(0, 0, workPx, workPx),
        RectF(0f, 0f, px.toFloat(), px.toFloat()),
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
    )
    workBmp.recycle()
    return out
}

private fun sobelX(arr: FloatArray, prevRow: Int, row: Int, nextRow: Int, x: Int): Float =
    -arr[prevRow + x - 1] + arr[prevRow + x + 1] -
        2f * arr[row + x - 1] + 2f * arr[row + x + 1] -
        arr[nextRow + x - 1] + arr[nextRow + x + 1]

private fun sobelY(arr: FloatArray, prevRow: Int, row: Int, nextRow: Int, x: Int): Float =
    -arr[prevRow + x - 1] - 2f * arr[prevRow + x] - arr[prevRow + x + 1] +
        arr[nextRow + x - 1] + 2f * arr[nextRow + x] + arr[nextRow + x + 1]

private fun sampleVibrantColorNear(
    pixels: IntArray,
    size: Int,
    cx: Int,
    cy: Int,
    hslScratch: FloatArray,
): Int? {
    var bestSat = 0f
    var bestColor = 0
    val minY = (cy - 2).coerceAtLeast(0)
    val maxY = (cy + 2).coerceAtMost(size - 1)
    val minX = (cx - 2).coerceAtLeast(0)
    val maxX = (cx + 2).coerceAtMost(size - 1)

    for (y in minY..maxY) {
        val row = y * size
        for (x in minX..maxX) {
            val p = pixels[row + x]
            if (AndroidColor.alpha(p) < 90) continue
            ColorUtils.colorToHSL(p, hslScratch)
            val sat = hslScratch[1]
            val lum = hslScratch[2]
            if (sat > bestSat && lum > 0.08f && lum < 0.94f) {
                bestSat = sat
                bestColor = p
            }
        }
    }

    if (bestSat < 0.18f || bestColor == 0) return null
    ColorUtils.colorToHSL(bestColor, hslScratch)
    hslScratch[1] = hslScratch[1].coerceIn(0.84f, 1.0f)
    hslScratch[2] = hslScratch[2].coerceIn(0.58f, 0.72f)
    return ColorUtils.HSLToColor(hslScratch)
}

private val chromaStops = intArrayOf(
    0xFF00F5D4.toInt(),
    0xFF4CC9F0.toInt(),
    0xFFA855F7.toInt(),
    0xFFFB7185.toInt(),
    0xFFFBBF24.toInt(),
)

private fun spectrumChromaColor(tRaw: Float): Int {
    val t = ((tRaw % 1f) + 1f) % 1f
    val scaled = t * chromaStops.size
    val idx0 = floor(scaled).toInt() % chromaStops.size
    val idx1 = (idx0 + 1) % chromaStops.size
    val frac = scaled - floor(scaled)
    return ColorUtils.blendARGB(chromaStops[idx0], chromaStops[idx1], frac)
}

private fun generateStrokedMonogram(label: String, px: Int, chroma: Boolean, seedKey: String): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val text = label.firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "A"
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (px * 0.055f).coerceAtLeast(1.6f)
        strokeJoin = Paint.Join.ROUND
        textSize = px * 0.65f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
        if (chroma) {
            val c0 = spectrumChromaColor(((seedKey.hashCode() and 0xFF) / 255f))
            val c1 = spectrumChromaColor(((seedKey.hashCode() and 0xFF) / 255f) + 0.35f)
            shader = LinearGradient(0f, 0f, px.toFloat(), px.toFloat(), c0, c1, Shader.TileMode.CLAMP)
        } else {
            color = AndroidColor.WHITE
        }
    }
    val y = (px / 2f) - ((paint.descent() + paint.ascent()) / 2f)
    canvas.drawText(text, px / 2f, y, paint)
    return bmp
}

/**
 * Generates a Nothing / Niagara Dots dot-matrix halftone mask from the app's monochrome glyph.
 */
private fun generateDotsBitmap(
    drawable: Drawable,
    px: Int,
    label: String,
    requestedGrid: Int,
): Bitmap {
    val workPx = max(px, 128)
    val mono = generateMonochromeBitmap(drawable, workPx, label)
    val pixels = IntArray(workPx * workPx)
    mono.getPixels(pixels, 0, workPx, 0, 0, workPx, workPx)
    mono.recycle()

    val grid = if (px < 54) min(requestedGrid, 10) else requestedGrid.coerceIn(9, 20)
    val cellSrc = workPx / grid.toFloat()
    val cellDst = px / grid.toFloat()

    val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }

    for (gy in 0 until grid) {
        val y0 = (gy * cellSrc).toInt().coerceIn(0, workPx - 1)
        val y1 = ((gy + 1) * cellSrc).toInt().coerceIn(y0 + 1, workPx)
        for (gx in 0 until grid) {
            val x0 = (gx * cellSrc).toInt().coerceIn(0, workPx - 1)
            val x1 = ((gx + 1) * cellSrc).toInt().coerceIn(x0 + 1, workPx)

            var alphaSum = 0L
            var samples = 0
            for (y in y0 until y1) {
                val row = y * workPx
                for (x in x0 until x1) {
                    alphaSum += AndroidColor.alpha(pixels[row + x])
                    samples++
                }
            }
            val meanAlpha = if (samples > 0) (alphaSum / (samples * 255f)) else 0f
            if (meanAlpha > 0.14f) {
                val norm = ((meanAlpha - 0.14f) / 0.86f).coerceIn(0f, 1f)
                val radius = cellDst * (0.21f + 0.22f * norm)
                canvas.drawCircle((gx + 0.5f) * cellDst, (gy + 0.5f) * cellDst, radius, paint)
            }
        }
    }
    return out
}

/**
 * Generates cached procedural backgrounds for `watercolor`, `marble`, `stellar`, and `dot_grid`.
 */
internal fun generateProceduralBackgroundBitmap(
    effect: String,
    px: Int,
    seedKey: String,
    accentColor: Int,
): Bitmap? {
    if (px <= 0) return null
    return when (effect) {
        "watercolor" -> generateWatercolorBackground(px, seedKey, accentColor)
        "marble" -> generateMarbleBackground(px, seedKey)
        "stellar" -> generateStellarBackground(px, seedKey)
        "dot_grid" -> generateDotGridOverlay(px)
        else -> null
    }
}

private fun generateWatercolorBackground(px: Int, seedKey: String, accentColor: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    // Soft warm watercolor paper base
    canvas.drawColor(0xFFFAF6F0.toInt())

    val rng = Random(seedKey.hashCode().toLong() * 31L + 7L)
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(accentColor, hsl)
    val baseHue = hsl[0]

    val blooms = listOf(
        ColorUtils.HSLToColor(floatArrayOf((baseHue + 0f) % 360f, 0.58f, 0.80f)),
        ColorUtils.HSLToColor(floatArrayOf((baseHue + 38f) % 360f, 0.56f, 0.82f)),
        ColorUtils.HSLToColor(floatArrayOf((baseHue + 322f) % 360f, 0.52f, 0.84f)),
        ColorUtils.HSLToColor(floatArrayOf((baseHue + 185f) % 360f, 0.42f, 0.86f)),
    )

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    for (i in blooms.indices) {
        val cx = px * (0.15f + rng.nextFloat() * 0.70f)
        val cy = px * (0.15f + rng.nextFloat() * 0.70f)
        val r = px * (0.48f + rng.nextFloat() * 0.34f)
        val col = blooms[i]
        val cCenter = ColorUtils.setAlphaComponent(col, 170)
        val cMid = ColorUtils.setAlphaComponent(col, 95)
        val cEdge = ColorUtils.setAlphaComponent(col, 0)
        paint.shader = RadialGradient(
            cx,
            cy,
            r,
            intArrayOf(cCenter, cMid, cEdge),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, r, paint)
    }

    // Subtle organic watercolor paper tooth
    paint.shader = null
    val dotCount = (px / 2).coerceIn(18, 60)
    for (i in 0 until dotCount) {
        paint.color = if (i % 2 == 0) 0x0CFFFFFF else 0x0B6D5D4F
        val dx = rng.nextFloat() * px
        val dy = rng.nextFloat() * px
        canvas.drawCircle(dx, dy, (px * 0.012f).coerceAtLeast(0.8f), paint)
    }
    return bmp
}

private fun generateMarbleBackground(px: Int, seedKey: String): Bitmap {
    val workPx = px.coerceIn(32, 112)
    val pixels = IntArray(workPx * workPx)
    val seed = (seedKey.hashCode() and 0xFFFF) / 256f
    val ox = (seed * 7.3f) % 100f
    val oy = (seed * 13.7f) % 100f

    for (y in 0 until workPx) {
        val ny = y / workPx.toFloat()
        val row = y * workPx
        for (x in 0 until workPx) {
            val nx = x / workPx.toFloat()
            val turb = fbmNoise(nx * 3.4f + ox, ny * 3.4f + oy)
            val angleVal = (nx * 2.8f + ny * 2.1f + 4.2f * turb) * PI.toFloat()
            val veinWave = abs(sin(angleVal))
            val stoneMix = veinWave.pow(0.32f)

            // Base alabaster -> warm dove stone
            var col = ColorUtils.blendARGB(0xFFD8D2C8.toInt(), 0xFFF7F4EE.toInt(), stoneMix)

            // Soft mineral slate veins along deep troughs
            val slateStrength = (1f - veinWave).pow(6f)
            if (slateStrength > 0.03f) {
                col = ColorUtils.blendARGB(col, 0xFF777C85.toInt(), (slateStrength * 0.72f).coerceIn(0f, 1f))
            }

            // Delicate warm gold capillary veins
            val goldWave = abs(sin((nx * 5.2f - ny * 3.7f + 5.1f * turb + 1.2f) * PI.toFloat()))
            val goldStrength = (1f - goldWave).pow(16f)
            if (goldStrength > 0.05f) {
                col = ColorUtils.blendARGB(col, 0xFFC7A46B.toInt(), (goldStrength * 0.75f).coerceIn(0f, 1f))
            }

            pixels[row + x] = col
        }
    }

    val workBmp = Bitmap.createBitmap(workPx, workPx, Bitmap.Config.ARGB_8888)
    workBmp.setPixels(pixels, 0, workPx, 0, 0, workPx, workPx)
    if (workPx == px) return workBmp

    val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(
        workBmp,
        Rect(0, 0, workPx, workPx),
        RectF(0f, 0f, px.toFloat(), px.toFloat()),
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
    )
    workBmp.recycle()
    return out
}

private fun fbmNoise(x: Float, y: Float): Float {
    var value = 0f
    var amp = 0.55f
    var freq = 1f
    for (i in 0 until 3) {
        value += amp * valueNoise2D(x * freq, y * freq)
        freq *= 2.05f
        amp *= 0.5f
    }
    return value
}

private fun valueNoise2D(x: Float, y: Float): Float {
    val ix = floor(x).toInt()
    val iy = floor(y).toInt()
    val fx = x - ix
    val fy = y - iy
    val ux = fx * fx * (3f - 2f * fx)
    val uy = fy * fy * (3f - 2f * fy)

    val a = hash2D(ix, iy)
    val b = hash2D(ix + 1, iy)
    val c = hash2D(ix, iy + 1)
    val d = hash2D(ix + 1, iy + 1)

    val top = a + (b - a) * ux
    val bottom = c + (d - c) * ux
    return top + (bottom - top) * uy
}

private fun hash2D(x: Int, y: Int): Float {
    var n = x * 374761393 + y * 668265263
    n = (n xor (n ushr 13)) * 1274126177
    return ((n xor (n ushr 16)) and 0x7FFFFFFF) / 2147483647f
}

private fun generateStellarBackground(px: Int, seedKey: String): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val rng = Random(seedKey.hashCode().toLong() * 17L + 31L)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.shader = LinearGradient(
        0f,
        0f,
        px.toFloat(),
        px.toFloat(),
        intArrayOf(0xFF060818.toInt(), 0xFF131038.toInt(), 0xFF23134A.toInt()),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, px.toFloat(), px.toFloat(), paint)

    // Subtle cosmic nebula clouds
    val nebulaColors = intArrayOf(0x444F46E5, 0x38EC4899, 0x3806B6D4)
    for (i in 0 until 2) {
        val nx = px * (0.2f + rng.nextFloat() * 0.6f)
        val ny = px * (0.2f + rng.nextFloat() * 0.6f)
        val nr = px * (0.55f + rng.nextFloat() * 0.25f)
        val col = nebulaColors[(rng.nextInt(nebulaColors.size))]
        paint.shader = RadialGradient(
            nx,
            ny,
            nr,
            intArrayOf(col, 0x00000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(nx, ny, nr, paint)
    }

    // Starfield
    paint.shader = null
    val starCount = (px / 4).coerceIn(12, 26)
    for (i in 0 until starCount) {
        val sx = px * (0.08f + rng.nextFloat() * 0.84f)
        val sy = px * (0.08f + rng.nextFloat() * 0.84f)
        val alpha = (95 + rng.nextInt(155)).coerceIn(0, 255)
        paint.color = when (i % 5) {
            0 -> AndroidColor.argb(alpha, 170, 210, 255)
            1 -> AndroidColor.argb(alpha, 255, 235, 195)
            else -> AndroidColor.argb(alpha, 255, 255, 255)
        }
        val radius = (px * (0.008f + rng.nextFloat() * 0.012f)).coerceAtLeast(0.6f)
        canvas.drawCircle(sx, sy, radius, paint)
    }

    // Two 4-point twinkling star sparkles
    for (i in 0 until 2) {
        val cx = px * (if (i == 0) 0.16f + rng.nextFloat() * 0.22f else 0.64f + rng.nextFloat() * 0.20f)
        val cy = px * (if (i == 0) 0.16f + rng.nextFloat() * 0.22f else 0.64f + rng.nextFloat() * 0.20f)
        val arm = (px * 0.055f).coerceAtLeast(2.2f)
        paint.color = 0xE6FFFFFF.toInt()
        val path = Path().apply {
            moveTo(cx, cy - arm)
            quadTo(cx, cy, cx + arm, cy)
            quadTo(cx, cy, cx, cy + arm)
            quadTo(cx, cy, cx - arm, cy)
            quadTo(cx, cy, cx, cy - arm)
            close()
        }
        canvas.drawPath(path, paint)
    }

    return bmp
}

private fun generateDotGridOverlay(px: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x16FFFFFF
    }
    val step = (px / 10f).coerceAtLeast(4f)
    val r = (step * 0.14f).coerceAtLeast(0.6f)
    var y = step * 0.5f
    while (y < px) {
        var x = step * 0.5f
        while (x < px) {
            canvas.drawCircle(x, y, r, paint)
            x += step
        }
        y += step
    }
    return bmp
}

private fun parseSimpleHexColor(spec: String?, fallback: Int): Int {
    val clean = spec?.trim().orEmpty()
    if (!clean.startsWith("#")) return fallback
    return runCatching { AndroidColor.parseColor(clean) }.getOrDefault(fallback)
}

private fun stripUniformCornerBackground(bitmap: Bitmap) {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 8) return
    val margin = 2
    val corners = intArrayOf(
        bitmap.getPixel(margin, margin),
        bitmap.getPixel(w - margin - 1, margin),
        bitmap.getPixel(margin, h - margin - 1),
        bitmap.getPixel(w - margin - 1, h - margin - 1),
    )
    var opaqueCount = 0
    var sumR = 0
    var sumG = 0
    var sumB = 0
    for (c in corners) {
        if (AndroidColor.alpha(c) > 190) {
            opaqueCount++
            sumR += AndroidColor.red(c)
            sumG += AndroidColor.green(c)
            sumB += AndroidColor.blue(c)
        }
    }
    if (opaqueCount < 3) return
    val bgR = sumR / opaqueCount
    val bgG = sumG / opaqueCount
    val bgB = sumB / opaqueCount

    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val tolSq = 38 * 38
    var stripped = 0
    for (i in pixels.indices) {
        val p = pixels[i]
        if (AndroidColor.alpha(p) > 180) {
            val dr = AndroidColor.red(p) - bgR
            val dg = AndroidColor.green(p) - bgG
            val db = AndroidColor.blue(p) - bgB
            if (dr * dr + dg * dg + db * db <= tolSq) {
                pixels[i] = 0
                stripped++
            }
        }
    }
    if (stripped < pixels.size * 0.94f) {
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }
}

private fun hasVisibleContent(bitmap: Bitmap): Boolean {
    val count = bitmap.width * bitmap.height
    val pixels = IntArray(count)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    var visible = 0
    for (p in pixels) {
        if (AndroidColor.alpha(p) > 30) visible++
    }
    return visible >= (count * 0.015f)
}

private fun isFullBleedSquare(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w < 8 || h < 8) return false
    val inset = 2
    var total = 0
    var opaque = 0
    for (x in inset until (w - inset) step 2) {
        total += 2
        if (AndroidColor.alpha(bitmap.getPixel(x, inset)) > 200) opaque++
        if (AndroidColor.alpha(bitmap.getPixel(x, h - inset - 1)) > 200) opaque++
    }
    for (y in inset until (h - inset) step 2) {
        total += 2
        if (AndroidColor.alpha(bitmap.getPixel(inset, y)) > 200) opaque++
        if (AndroidColor.alpha(bitmap.getPixel(w - inset - 1, y)) > 200) opaque++
    }
    return total > 0 && (opaque.toFloat() / total.toFloat()) >= 0.62f
}

private fun trimAndCenterBitmap(src: Bitmap, targetPx: Int, fillFraction: Float = 0.94f): Bitmap {
    val w = src.width
    val h = src.height
    val pixels = IntArray(w * h)
    src.getPixels(pixels, 0, w, 0, 0, w, h)

    var minX = w
    var minY = h
    var maxX = -1
    var maxY = -1
    for (y in 0 until h) {
        val row = y * w
        for (x in 0 until w) {
            if (AndroidColor.alpha(pixels[row + x]) > 20) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }
    if (maxX < minX || maxY < minY) return src
    val cropW = maxX - minX + 1
    val cropH = maxY - minY + 1
    if (cropW < 4 || cropH < 4) return src

    val out = Bitmap.createBitmap(targetPx, targetPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val targetContent = targetPx * fillFraction
    val scale = minOf(targetContent / cropW.toFloat(), targetContent / cropH.toFloat())
    val destW = cropW * scale
    val destH = cropH * scale
    val destLeft = (targetPx - destW) / 2f
    val destTop = (targetPx - destH) / 2f
    canvas.drawBitmap(
        src,
        Rect(minX, minY, maxX + 1, maxY + 1),
        RectF(destLeft, destTop, destLeft + destW, destTop + destH),
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
    )
    src.recycle()
    return out
}
