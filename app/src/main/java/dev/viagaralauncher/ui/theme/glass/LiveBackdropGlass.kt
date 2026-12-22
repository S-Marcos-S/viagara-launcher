// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.theme.glass

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import kotlin.math.roundToInt

private const val BACKDROP_BLUR_DOWNSCALE = 0.25f

/**
 * AGSL shader inspired by WaThemer's physical liquid-glass pipeline:
 * - Smooth rounded-rect SDF (`smaxp`) to prevent 45-degree corner bevel seams
 * - Quarter-circle lens bevel profile with Snell refraction and soft displacement ceiling
 * - Edge chromatic dispersion, subtle central magnification, saturation/bloom grade
 * - Fresnel + dual-lobe specular rim lighting and inner edge depth shadow
 */
private const val LIVE_LIQUID_GLASS_AGSL = """
    uniform shader content;
    uniform float2 size;
    uniform float corner;
    uniform float bevel;
    uniform float depth;
    uniform float ior;
    uniform float dispersion;
    uniform float magnify;
    uniform float maxDisplace;
    uniform float saturation;
    uniform float bloom;
    uniform float4 tint;
    uniform float rimStrength;
    uniform float innerShadow;

    float smaxp(float a, float b, float k) {
        float h = clamp(0.5 + 0.5 * (a - b) / k, 0.0, 1.0);
        return mix(b, a, h) + k * h * (1.0 - h);
    }

    float sdRoundRect(float2 p, float2 halfSize, float r, float k) {
        float2 q = abs(p) - halfSize + r;
        return length(max(q, 0.0)) + min(smaxp(q.x, q.y, k), 0.0) - r;
    }

    float2 lensProfile(float t) {
        if (t <= 0.0) return float2(0.0, 8.0);
        if (t >= 1.0) return float2(1.0, 0.0);
        float u = 1.0 - t;
        float h = sqrt(max(1.0 - u * u, 1e-5));
        return float2(h, min(u / max(h, 1e-3), 8.0));
    }

    float4 surfaceAt(float2 fragCoord) {
        float2 halfSize = max(size * 0.5, float2(1.0));
        float2 p = fragCoord - halfSize;
        float r = min(corner, min(halfSize.x, halfSize.y));
        float k = max(r * 0.28, 1.0);
        float d = sdRoundRect(p, halfSize, r, k);
        float t = clamp(-d / max(bevel, 1.0), 0.0, 1.0);
        if (t >= 1.0) return float4(0.0, 0.0, 1.0, d);

        float2 gx = float2(1.0, 0.0);
        float2 gy = float2(0.0, 1.0);
        float2 g = float2(
            sdRoundRect(p + gx, halfSize, r, k) - sdRoundRect(p - gx, halfSize, r, k),
            sdRoundRect(p + gy, halfSize, r, k) - sdRoundRect(p - gy, halfSize, r, k)
        );
        float gl = length(g);
        float2 n2 = gl > 0.0001 ? g / gl : float2(0.0, -1.0);
        float2 hp = lensProfile(t);
        float slope = (depth / max(bevel, 1.0)) * hp.y;
        float3 n = normalize(float3(n2 * slope, 1.0));
        return float4(n.xy, t, d);
    }

    half4 main(float2 fragCoord) {
        float4 surf = surfaceAt(fragCoord);
        float2 nxy = surf.xy;
        float nz = sqrt(max(1.0 - dot(nxy, nxy), 0.0));
        float t = surf.z;
        float d = surf.w;

        float eta = 1.0 / max(ior, 1.0001);
        float kk = 1.0 - eta * eta * (1.0 - nz * nz);
        float2 off = float2(0.0);
        if (kk > 0.0) {
            float f = eta * nz - sqrt(kk);
            float2 txy = f * nxy;
            float tz = -eta + f * nz;
            off = txy * (depth / max(-tz, 1e-4));
        }
        float len = length(off);
        if (len > 0.0) {
            off *= maxDisplace / (maxDisplace + len);
        }

        if (magnify > 0.0) {
            float2 halfSize = max(size * 0.5, float2(1.0));
            float2 nd = (fragCoord - halfSize) / halfSize;
            off -= nd * halfSize * magnify * (1.0 - clamp(dot(nd, nd), 0.0, 1.0));
        }

        float w = 1.0 - t;
        float2 lo = float2(0.5, 0.5);
        float2 hi = max(size - float2(0.5, 0.5), lo);
        float4 cg = float4(content.eval(clamp(fragCoord + off, lo, hi)));
        float cr = float4(content.eval(clamp(fragCoord + off * (1.0 - dispersion * w), lo, hi))).r;
        float cb = float4(content.eval(clamp(fragCoord + off * (1.0 + dispersion * w), lo, hi))).b;
        float3 col = float3(cr, cg.g, cb);

        float3 lin = col * col;
        float luma = dot(lin, float3(0.2126, 0.7152, 0.0722));
        lin = mix(float3(luma), lin, saturation);
        if (bloom > 0.0) {
            lin += bloom * max(lin - float3(0.32), float3(0.0));
        }
        col = sqrt(clamp(lin, float3(0.0), float3(1.0)));

        col = mix(col, tint.rgb, tint.a);

        float3 n3 = float3(nxy, nz);
        float3 viewDir = float3(0.0, 0.0, 1.0);
        float3 light1 = normalize(float3(-0.42, -0.82, 0.38));
        float3 light2 = normalize(float3(0.48, 0.76, 0.43));
        float3 h1 = normalize(light1 + viewDir);
        float3 h2 = normalize(light2 + viewDir);
        float spec1 = pow(max(dot(n3, h1), 0.0), 18.0);
        float spec2 = pow(max(dot(n3, h2), 0.0), 12.0) * 0.45;
        float fresnel = pow(clamp(1.0 - nz, 0.0, 1.0), 2.1);
        float rimBand = smoothstep(-2.4, 0.0, d);
        float topEdgeShade = clamp(dot(nxy, normalize(float2(0.45, 0.89))), 0.0, 1.0);

        col -= float3(innerShadow * w * topEdgeShade * 0.35);
        col += float3(rimStrength * (spec1 * 0.55 + spec2 * 0.35 + fresnel * 0.28 + rimBand * 0.14));
        return half4(half3(clamp(col, 0.0, 1.0)), half(1.0));
    }
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun configureLiveLiquidGlassEffect(
    shader: RuntimeShader,
    widthPx: Float,
    heightPx: Float,
    cornerPx: Float,
    tintArgb: Int,
    isDark: Boolean,
): AndroidRenderEffect {
    val minSide = minOf(widthPx, heightPx).coerceAtLeast(1f)
    shader.setFloatUniform("size", widthPx, heightPx)
    shader.setFloatUniform("corner", cornerPx)
    shader.setFloatUniform("bevel", (minSide * 0.40f).coerceAtLeast(2f))
    shader.setFloatUniform("depth", (minSide * 0.48f).coerceAtLeast(2f))
    shader.setFloatUniform("ior", 1.54f)
    shader.setFloatUniform("dispersion", 0.18f)
    shader.setFloatUniform("magnify", 0.065f)
    shader.setFloatUniform("maxDisplace", (minSide * 0.54f).coerceAtLeast(4f))
    shader.setFloatUniform("saturation", if (isDark) 1.25f else 1.18f)
    shader.setFloatUniform("bloom", if (isDark) 0.11f else 0.07f)
    shader.setFloatUniform(
        "tint",
        android.graphics.Color.red(tintArgb) / 255f,
        android.graphics.Color.green(tintArgb) / 255f,
        android.graphics.Color.blue(tintArgb) / 255f,
        android.graphics.Color.alpha(tintArgb) / 255f,
    )
    shader.setFloatUniform("rimStrength", if (isDark) 0.45f else 0.36f)
    shader.setFloatUniform("innerShadow", if (isDark) 0.28f else 0.16f)

    return AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
}

/**
 * Floating pill container that renders a real-time refractive liquid-glass lens over live scrolling
 * Compose content recorded into [backdropLayer]:
 * - Android 13+ (API 33+): 1/4-resolution offscreen blur stage upscaled into a native-res AGSL lens
 * - Android 12 (API 31-32): 1/4-resolution GPU `GraphicsLayer` + `RenderEffect` live blur fallback
 * - Android 8-11 (API 26-30): Static [GlassSurface] or frosted translucent surface fallback
 */
@Composable
fun LiveBackdropGlassPill(
    backdropLayer: GraphicsLayer,
    backdropSizePx: IntSize,
    pillPositionInBackdrop: () -> Offset,
    scrollInvalidationProvider: () -> Int,
    cornerDp: Dp = 25.dp,
    isGlassThemeActive: Boolean = LocalGlassThemeActive.current,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = isSystemInDarkTheme()
    val density = LocalDensity.current
    val cornerPx = with(density) { cornerDp.toPx() }
    val blurPx = with(density) { 6.2.dp.toPx() }.coerceIn(3.5f, 24f)
    val pillShape = remember(cornerDp) { RoundedCornerShape(cornerDp) }
    val colorScheme = MaterialTheme.colorScheme

    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        if (isGlassThemeActive) {
            GlassSurface(
                cornerPx = cornerPx,
                style = GlassStyle.DEFAULT,
                tintOpacity = if (isDark) 24 else 32,
                surfaceColor = colorScheme.secondaryContainer.toArgb(),
                modifier = modifier
                    .shadow(elevation = 6.dp, shape = pillShape, clip = false)
                    .clip(pillShape),
                content = content,
            )
        } else {
            Surface(
                shape = pillShape,
                color = colorScheme.surfaceVariant.copy(alpha = if (isDark) 0.80f else 0.86f),
                border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.24f)),
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = modifier,
            ) {
                Box(contentAlignment = Alignment.Center, content = content)
            }
        }
        return
    }

    val downscaledBlurLayer = rememberGraphicsLayer()
    val pillBackdropLayer = rememberGraphicsLayer()
    var pillSizePx by remember { mutableStateOf(IntSize.Zero) }
    val liquidShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            RuntimeShader(LIVE_LIQUID_GLASS_AGSL)
        } else {
            null
        }
    }

    val tintColor = remember(isDark, colorScheme.surface) {
        if (isDark) {
            Color(0xFF131721).copy(alpha = 0.20f)
        } else {
            Color.White.copy(alpha = 0.26f)
        }
    }
    val tintArgb = remember(tintColor) { tintColor.toArgb() }

    val refractEffect = remember(pillSizePx, cornerPx, tintArgb, isDark, liquidShader) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            liquidShader != null &&
            pillSizePx.width > 0 &&
            pillSizePx.height > 0
        ) {
            configureLiveLiquidGlassEffect(
                shader = liquidShader,
                widthPx = pillSizePx.width.toFloat(),
                heightPx = pillSizePx.height.toFloat(),
                cornerPx = cornerPx,
                tintArgb = tintArgb,
                isDark = isDark,
            ).asComposeRenderEffect()
        } else {
            null
        }
    }
    val blurEffectCache = remember {
        object {
            var rx: Float = -1f
            var ry: Float = -1f
            var effect: ComposeRenderEffect? = null
        }
    }
    val rimBrush = remember(isDark) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.White.copy(alpha = 0.40f),
                    Color.White.copy(alpha = 0.12f),
                    Color.White.copy(alpha = 0.24f),
                )
            } else {
                listOf(
                    Color.White.copy(alpha = 0.75f),
                    Color.White.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.45f),
                )
            },
        )
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = 8.dp,
                shape = pillShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.26f),
                spotColor = Color.Black.copy(alpha = 0.30f),
            )
            .clip(pillShape)
            .onSizeChanged { pillSizePx = it }
            .drawBehind {
                // Read scroll tick strictly in the draw phase to invalidate on every scroll frame
                @Suppress("UNUSED_VARIABLE")
                val scrollTick = scrollInvalidationProvider()
                val pw = pillSizePx.width
                val ph = pillSizePx.height
                if (pw > 0 && ph > 0 && backdropSizePx.width > 0 && backdropSizePx.height > 0) {
                    val pos = pillPositionInBackdrop()
                    val padLeft = pos.x.coerceIn(0f, blurPx)
                    val padTop = pos.y.coerceIn(0f, blurPx)
                    val padRight = (backdropSizePx.width - (pos.x + pw)).coerceIn(0f, blurPx)
                    val padBottom = (backdropSizePx.height - (pos.y + ph)).coerceIn(0f, blurPx)
                    val srcX = pos.x - padLeft
                    val srcY = pos.y - padTop
                    val srcW = (pw + padLeft + padRight).coerceAtLeast(1f)
                    val srcH = (ph + padTop + padBottom).coerceAtLeast(1f)
                    val dw = (srcW * BACKDROP_BLUR_DOWNSCALE).roundToInt().coerceAtLeast(1)
                    val dh = (srcH * BACKDROP_BLUR_DOWNSCALE).roundToInt().coerceAtLeast(1)
                    val downScaleX = dw.toFloat() / srcW
                    val downScaleY = dh.toFloat() / srcH
                    val blurRx = (blurPx * downScaleX).coerceAtLeast(1.25f)
                    val blurRy = (blurPx * downScaleY).coerceAtLeast(1.25f)

                    // Blur on a 1/3-scale offscreen layer so GPU bandwidth stays low while keeping detail to bend.
                    val blurEffect = if (blurEffectCache.rx == blurRx && blurEffectCache.ry == blurRy && blurEffectCache.effect != null) {
                        blurEffectCache.effect!!
                    } else {
                        AndroidRenderEffect.createBlurEffect(
                            blurRx,
                            blurRy,
                            Shader.TileMode.CLAMP,
                        ).asComposeRenderEffect().also {
                            blurEffectCache.rx = blurRx
                            blurEffectCache.ry = blurRy
                            blurEffectCache.effect = it
                        }
                    }
                    downscaledBlurLayer.clip = true
                    downscaledBlurLayer.renderEffect = blurEffect
                    downscaledBlurLayer.record(size = IntSize(dw, dh)) {
                        scale(scaleX = downScaleX, scaleY = downScaleY, pivot = Offset.Zero) {
                            translate(left = -srcX, top = -srcY) {
                                drawLayer(backdropLayer)
                            }
                        }
                    }

                    if (refractEffect != null) {
                        // Upscale the blurred backdrop into a native-res lens for crisp SDF edges & rim lighting.
                        pillBackdropLayer.clip = true
                        pillBackdropLayer.renderEffect = refractEffect
                        pillBackdropLayer.record(size = IntSize(pw, ph)) {
                            translate(left = -padLeft, top = -padTop) {
                                scale(scaleX = 1f / downScaleX, scaleY = 1f / downScaleY, pivot = Offset.Zero) {
                                    drawLayer(downscaledBlurLayer)
                                }
                            }
                        }
                        drawLayer(pillBackdropLayer)
                    } else {
                        translate(left = -padLeft, top = -padTop) {
                            scale(scaleX = 1f / downScaleX, scaleY = 1f / downScaleY, pivot = Offset.Zero) {
                                drawLayer(downscaledBlurLayer)
                            }
                        }
                        drawRect(color = tintColor)
                    }
                } else {
                    drawRect(color = tintColor)
                }
            }
            .border(width = 0.85.dp, brush = rimBrush, shape = pillShape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
