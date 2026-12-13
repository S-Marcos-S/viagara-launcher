// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.viagaralauncher.R
import dev.viagaralauncher.data.PixelGridItem
import dev.viagaralauncher.data.PixelGridSize
import dev.viagaralauncher.data.PixelItemType
import dev.viagaralauncher.data.PixelLayoutEngine
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.tanh

private fun rubberBandClamp(value: Float, minVal: Float, maxVal: Float, maxOverPx: Float): Float {
    return when {
        value < minVal -> minVal - maxOverPx * tanh((minVal - value) / maxOverPx)
        value > maxVal -> maxVal + maxOverPx * tanh((value - maxVal) / maxOverPx)
        else -> value
    }
}

private enum class ResizeHandleKind {
    NONE,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
    BOTTOM_RIGHT_CORNER,
}

/**
 * Subtle translucent workspace cell grid guides displayed behind the resizing item
 * (HyperOS / ColorOS Flux Home edit mode aesthetic).
 */
@Composable
fun PixelResizeGridGuides(
    visible: Boolean,
    pageIndex: Int,
    gridSize: PixelGridSize,
    showAtAGlance: Boolean,
    cellW: Float,
    cellH: Float,
    layoutItems: List<PixelGridItem>,
    resizingItemId: String?,
) {
    val density = LocalDensity.current
    AnimatedVisibility(
        visible = visible && cellW > 0f && cellH > 0f,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(160)),
        modifier = Modifier
            .fillMaxSize()
            .zIndex(2f),
    ) {
        val minRow = PixelLayoutEngine.reservedTopRows(pageIndex, showAtAGlance)
        Box(modifier = Modifier.fillMaxSize()) {
            for (r in minRow until gridSize.rows) {
                for (c in 0 until gridSize.cols) {
                    val occupied = PixelLayoutEngine.isCellOccupied(
                        items = layoutItems,
                        page = pageIndex,
                        row = r,
                        col = c,
                        cols = gridSize.cols,
                        rows = gridSize.rows,
                        atAGlanceEnabled = showAtAGlance,
                        ignoreItemId = resizingItemId,
                    )
                    if (!occupied) {
                        Box(
                            modifier = Modifier
                                .offset { IntOffset((c * cellW).roundToInt(), (r * cellH).roundToInt()) }
                                .size(with(density) { cellW.toDp() }, with(density) { cellH.toDp() })
                                .padding(6.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(16.dp),
                                ),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-page HyperOS 4 / ColorOS Flux Home live morphing resize overlay for both widgets and
 * flexible-size folders.
 *
 * Features:
 * - Continuous pixel-tracked morphing frame with rubber-band overscroll past grid limits
 * - Signature bottom-right curved corner arc handle for simultaneous diagonal resizing
 * - 4 sleek frosted edge pill handles with spring grab expansion
 * - Live snapped cell preview + real-time item morphing + haptic detents on every cell step
 * - Floating frosted glass control bar with animated dimension pill (`4x2`, `2x2`),
 *   one-tap folder size presets, and Done button.
 */
@Composable
fun PixelFluxResizeOverlay(
    item: PixelGridItem,
    pageIndex: Int,
    pageWidthPx: Float,
    pageHeightPx: Float,
    cellW: Float,
    cellH: Float,
    gridSize: PixelGridSize,
    showAtAGlance: Boolean,
    layoutItems: List<PixelGridItem>,
    hapticsEnabled: Boolean,
    onCommitResize: (newRow: Int, newCol: Int, newSpanX: Int, newSpanY: Int, autoAnchor: Boolean) -> Boolean,
    onInteraction: () -> Unit,
    onFinish: () -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current
    val isDark = isSystemInDarkTheme()

    val minRow = PixelLayoutEngine.reservedTopRows(pageIndex, showAtAGlance)
    val minYBound = minRow * cellH
    val maxXBound = gridSize.cols * cellW
    val maxYBound = gridSize.rows * cellH
    val overPullMaxPx = with(density) { 26.dp.toPx() }

    val committedLeft = item.col * cellW
    val committedTop = item.row * cellH
    val committedRight = (item.col + item.spanX) * cellW
    val committedBottom = (item.row + item.spanY) * cellH

    val animLeft = remember(item.id) { Animatable(committedLeft) }
    val animTop = remember(item.id) { Animatable(committedTop) }
    val animRight = remember(item.id) { Animatable(committedRight) }
    val animBottom = remember(item.id) { Animatable(committedBottom) }

    var activeHandle by remember(item.id) { mutableStateOf(ResizeHandleKind.NONE) }
    var blockedPreview by remember(item.id) { mutableStateOf(false) }

    val currentItem by rememberUpdatedState(item)
    val currentLayoutItems by rememberUpdatedState(layoutItems)
    val currentOnCommitResize by rememberUpdatedState(onCommitResize)
    val currentOnInteraction by rememberUpdatedState(onInteraction)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)

    // Smoothly spring-settle visual bounds whenever committed cell bounds change while idle
    LaunchedEffect(committedLeft, committedTop, committedRight, committedBottom, activeHandle) {
        if (activeHandle == ResizeHandleKind.NONE) {
            val settleSpec = spring<Float>(
                dampingRatio = 0.74f,
                stiffness = Spring.StiffnessMediumLow,
            )
            launch { animLeft.animateTo(committedLeft, settleSpec) }
            launch { animTop.animateTo(committedTop, settleSpec) }
            launch { animRight.animateTo(committedRight, settleSpec) }
            launch { animBottom.animateTo(committedBottom, settleSpec) }
            blockedPreview = false
        }
    }

    // Subtle idle breathing pulse along the glowing resize frame
    val infiniteTransition = rememberInfiniteTransition(label = "fluxResizePulse")
    val pulseGlow by infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "fluxResizeGlowAlpha",
    )

    val frameAccentColor by animateColorAsState(
        targetValue = if (blockedPreview) colorScheme.error else colorScheme.primary,
        animationSpec = tween(durationMillis = 140),
        label = "fluxResizeAccentColor",
    )

    fun evaluateLiveBounds(rawLeft: Float, rawTop: Float, rawRight: Float, rawBottom: Float) {
        val snapCol = (rawLeft / cellW).roundToInt().coerceIn(0, gridSize.cols - 1)
        val snapRow = (rawTop / cellH).roundToInt().coerceIn(minRow, gridSize.rows - 1)
        val snapEndCol = (rawRight / cellW).roundToInt().coerceIn(snapCol + 1, gridSize.cols)
        val snapEndRow = (rawBottom / cellH).roundToInt().coerceIn(snapRow + 1, gridSize.rows)
        val snapSpanX = (snapEndCol - snapCol).coerceAtLeast(1)
        val snapSpanY = (snapEndRow - snapRow).coerceAtLeast(1)

        val cur = currentItem
        if (snapCol == cur.col && snapRow == cur.row && snapSpanX == cur.spanX && snapSpanY == cur.spanY) {
            blockedPreview = false
            return
        }

        val valid = PixelLayoutEngine.canPlaceItem(
            items = currentLayoutItems,
            page = pageIndex,
            row = snapRow,
            col = snapCol,
            spanX = snapSpanX,
            spanY = snapSpanY,
            cols = gridSize.cols,
            rows = gridSize.rows,
            atAGlanceEnabled = showAtAGlance,
            ignoreItemId = cur.id,
        )
        blockedPreview = !valid
        if (valid) {
            currentOnCommitResize(snapRow, snapCol, snapSpanX, snapSpanY, false)
        }
    }

    fun settleFrameToCommitted() {
        val cur = currentItem
        val targetL = cur.col * cellW
        val targetT = cur.row * cellH
        val targetR = (cur.col + cur.spanX) * cellW
        val targetB = (cur.row + cur.spanY) * cellH
        val spec = spring<Float>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        blockedPreview = false
        scope.launch {
            launch { animLeft.animateTo(targetL, spec) }
            launch { animTop.animateTo(targetT, spec) }
            launch { animRight.animateTo(targetR, spec) }
            launch { animBottom.animateTo(targetB, spec) }
        }
    }

    val liveLeft = animLeft.value
    val liveTop = animTop.value
    val liveWidth = (animRight.value - animLeft.value).coerceAtLeast(cellW * 0.7f)
    val liveHeight = (animBottom.value - animTop.value).coerceAtLeast(cellH * 0.7f)
    val frameShape = RoundedCornerShape(22.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(25f),
    ) {
        // Snapped cell target ghost underneath the rubber-band morphing frame while actively pulling
        if (activeHandle != ResizeHandleKind.NONE) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(committedLeft.roundToInt(), committedTop.roundToInt()) }
                    .size(
                        with(density) { (committedRight - committedLeft).toDp() },
                        with(density) { (committedBottom - committedTop).toDp() },
                    )
                    .padding(4.dp)
                    .clip(frameShape)
                    .background(frameAccentColor.copy(alpha = 0.14f))
                    .border(1.5.dp, frameAccentColor.copy(alpha = 0.55f), frameShape),
            )
        }

        // Continuously morphing HyperOS / ColorOS Flux luminous frame
        Box(
            modifier = Modifier
                .offset { IntOffset(liveLeft.roundToInt(), liveTop.roundToInt()) }
                .size(
                    with(density) { liveWidth.toDp() },
                    with(density) { liveHeight.toDp() },
                )
                .padding(3.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(frameShape)
                    .background(frameAccentColor.copy(alpha = if (activeHandle != ResizeHandleKind.NONE) 0.14f else 0.08f))
                    .border(2.5.dp, frameAccentColor.copy(alpha = pulseGlow), frameShape)
                    .border(1.dp, Color.White.copy(alpha = 0.78f), frameShape),
            ) {
                // Right Edge Pill Handle
                FluxEdgePillHandle(
                    alignment = Alignment.CenterEnd,
                    horizontal = true,
                    active = activeHandle == ResizeHandleKind.RIGHT,
                    accentColor = frameAccentColor,
                    onDragStart = {
                        activeHandle = ResizeHandleKind.RIGHT
                        currentOnInteraction()
                        HapticUtil.tick(view, currentHaptics)
                    },
                    onDrag = { dx, _ ->
                        currentOnInteraction()
                        val minR = animLeft.value + cellW * 0.75f
                        val nextR = rubberBandClamp(animRight.value + dx, minR, maxXBound, overPullMaxPx)
                        scope.launch { animRight.snapTo(nextR) }
                        evaluateLiveBounds(animLeft.value, animTop.value, nextR, animBottom.value)
                    },
                    onDragEnd = {
                        activeHandle = ResizeHandleKind.NONE
                        settleFrameToCommitted()
                    },
                )

                // Left Edge Pill Handle
                FluxEdgePillHandle(
                    alignment = Alignment.CenterStart,
                    horizontal = true,
                    active = activeHandle == ResizeHandleKind.LEFT,
                    accentColor = frameAccentColor,
                    onDragStart = {
                        activeHandle = ResizeHandleKind.LEFT
                        currentOnInteraction()
                        HapticUtil.tick(view, currentHaptics)
                    },
                    onDrag = { dx, _ ->
                        currentOnInteraction()
                        val maxL = animRight.value - cellW * 0.75f
                        val nextL = rubberBandClamp(animLeft.value + dx, 0f, maxL, overPullMaxPx)
                        scope.launch { animLeft.snapTo(nextL) }
                        evaluateLiveBounds(nextL, animTop.value, animRight.value, animBottom.value)
                    },
                    onDragEnd = {
                        activeHandle = ResizeHandleKind.NONE
                        settleFrameToCommitted()
                    },
                )

                // Bottom Edge Pill Handle
                FluxEdgePillHandle(
                    alignment = Alignment.BottomCenter,
                    horizontal = false,
                    active = activeHandle == ResizeHandleKind.BOTTOM,
                    accentColor = frameAccentColor,
                    onDragStart = {
                        activeHandle = ResizeHandleKind.BOTTOM
                        currentOnInteraction()
                        HapticUtil.tick(view, currentHaptics)
                    },
                    onDrag = { _, dy ->
                        currentOnInteraction()
                        val minB = animTop.value + cellH * 0.75f
                        val nextB = rubberBandClamp(animBottom.value + dy, minB, maxYBound, overPullMaxPx)
                        scope.launch { animBottom.snapTo(nextB) }
                        evaluateLiveBounds(animLeft.value, animTop.value, animRight.value, nextB)
                    },
                    onDragEnd = {
                        activeHandle = ResizeHandleKind.NONE
                        settleFrameToCommitted()
                    },
                )

                // Top Edge Pill Handle
                FluxEdgePillHandle(
                    alignment = Alignment.TopCenter,
                    horizontal = false,
                    active = activeHandle == ResizeHandleKind.TOP,
                    accentColor = frameAccentColor,
                    onDragStart = {
                        activeHandle = ResizeHandleKind.TOP
                        currentOnInteraction()
                        HapticUtil.tick(view, currentHaptics)
                    },
                    onDrag = { _, dy ->
                        currentOnInteraction()
                        val maxT = animBottom.value - cellH * 0.75f
                        val nextT = rubberBandClamp(animTop.value + dy, minYBound, maxT, overPullMaxPx)
                        scope.launch { animTop.snapTo(nextT) }
                        evaluateLiveBounds(animLeft.value, nextT, animRight.value, animBottom.value)
                    },
                    onDragEnd = {
                        activeHandle = ResizeHandleKind.NONE
                        settleFrameToCommitted()
                    },
                )

                // Signature ColorOS 15/16 Flux & HyperOS Bottom-Right Curved Corner Arc Handle
                FluxCornerArcHandle(
                    active = activeHandle == ResizeHandleKind.BOTTOM_RIGHT_CORNER,
                    accentColor = frameAccentColor,
                    onDragStart = {
                        activeHandle = ResizeHandleKind.BOTTOM_RIGHT_CORNER
                        currentOnInteraction()
                        HapticUtil.tick(view, currentHaptics)
                    },
                    onDrag = { dx, dy ->
                        currentOnInteraction()
                        val minR = animLeft.value + cellW * 0.75f
                        val minB = animTop.value + cellH * 0.75f
                        val nextR = rubberBandClamp(animRight.value + dx, minR, maxXBound, overPullMaxPx)
                        val nextB = rubberBandClamp(animBottom.value + dy, minB, maxYBound, overPullMaxPx)
                        scope.launch {
                            animRight.snapTo(nextR)
                            animBottom.snapTo(nextB)
                        }
                        evaluateLiveBounds(animLeft.value, animTop.value, nextR, nextB)
                    },
                    onDragEnd = {
                        activeHandle = ResizeHandleKind.NONE
                        settleFrameToCommitted()
                    },
                )
            }
        }

        // Floating Frosted Glass Control Pill (Live Dimension Badge + Folder Size Presets + Done)
        val controlBarHeightPx = with(density) { 46.dp.toPx() }
        val controlBarGapPx = with(density) { 8.dp.toPx() }
        val placeAbove = liveTop - controlBarHeightPx - controlBarGapPx >= minYBound
        val controlBarY = if (placeAbove) {
            (liveTop - controlBarHeightPx - controlBarGapPx).coerceAtLeast(4f)
        } else {
            (liveTop + liveHeight + controlBarGapPx).coerceAtMost((pageHeightPx - controlBarHeightPx - 4f).coerceAtLeast(4f))
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(0, controlBarY.roundToInt()) }
                .size(width = with(density) { pageWidthPx.toDp() }, height = 46.dp)
                .padding(horizontal = 8.dp),
        ) {
            val pillShape = RoundedCornerShape(24.dp)
            val barContent: @Composable () -> Unit = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                ) {
                    // Animated Dimension Counter Pill (e.g. 2x2 / 4x2)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = frameAccentColor.copy(alpha = 0.18f),
                    ) {
                        AnimatedContent(
                            targetState = "${item.spanX}×${item.spanY}",
                            transitionSpec = {
                                (fadeIn(tween(120)) + slideInVertically { it / 2 } + scaleIn(initialScale = 0.85f))
                                    .togetherWith(fadeOut(tween(90)) + slideOutVertically { -it / 2 } + scaleOut(targetScale = 0.85f))
                            },
                            label = "resizeDimensionPill",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        ) { dimLabel ->
                            Text(
                                text = dimLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = frameAccentColor,
                            )
                        }
                    }

                    // Quick HyperOS / ColorOS Flexible Folder Size Presets
                    if (item.type == PixelItemType.FOLDER) {
                        val maxY = (gridSize.rows - minRow).coerceAtLeast(1)
                        val presets = remember(gridSize, maxY) {
                            listOf(
                                1 to 1,
                                2 to 1,
                                1 to 2,
                                2 to 2,
                                3 to 2,
                                3 to 3,
                            ).filter { (sx, sy) -> sx <= gridSize.cols && sy <= maxY }
                        }
                        presets.forEach { (sx, sy) ->
                            val isSelected = item.spanX == sx && item.spanY == sy
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) colorScheme.primary else colorScheme.onSurface.copy(alpha = 0.09f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        currentOnInteraction()
                                        if (!isSelected) {
                                            val ok = currentOnCommitResize(item.row, item.col, sx, sy, true)
                                            if (ok) {
                                                HapticUtil.tick(view, currentHaptics)
                                            }
                                        }
                                    },
                            ) {
                                Text(
                                    text = stringResource(R.string.pixel_folder_size_preset, sx, sy),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) colorScheme.onPrimary else colorScheme.onSurface,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(2.dp))

                    // Done Button
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.primary,
                        modifier = Modifier
                            .size(32.dp)
                            .shadow(4.dp, CircleShape)
                            .clip(CircleShape)
                            .clickable(onClick = onFinish),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = stringResource(R.string.action_done),
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (isGlassActive) {
                val barCornerPx = with(density) { 24.dp.toPx() }
                GlassSurface(
                    cornerPx = barCornerPx,
                    style = GlassStyle.DIALOG,
                    tintOpacity = if (isDark) 52 else 60,
                    surfaceColor = dynamicSurfaceColor(alpha = 1f).toArgb(),
                    modifier = Modifier.clip(pillShape),
                ) {
                    barContent()
                }
            } else {
                Surface(
                    shape = pillShape,
                    color = dynamicSurfaceColor(alpha = 0.94f),
                    border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.25f)),
                    tonalElevation = 8.dp,
                    shadowElevation = 6.dp,
                ) {
                    barContent()
                }
            }
        }
    }
}

@Composable
private fun BoxScope.FluxEdgePillHandle(
    alignment: Alignment,
    horizontal: Boolean,
    active: Boolean,
    accentColor: Color,
    onDragStart: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val handleScale by animateFloatAsState(
        targetValue = if (active) 1.32f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
        label = "fluxEdgePillScale",
    )
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .align(alignment)
            .size(
                width = if (horizontal) 34.dp else 64.dp,
                height = if (horizontal) 64.dp else 34.dp,
            )
            .pointerInput(horizontal) {
                detectDragGestures(
                    onDragStart = { currentOnDragStart() },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDrag(dragAmount.x, dragAmount.y)
                    },
                )
            },
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = handleScale
                    scaleY = handleScale
                }
                .size(
                    width = if (horizontal) 7.dp else 34.dp,
                    height = if (horizontal) 34.dp else 7.dp,
                )
                .shadow(if (active) 8.dp else 4.dp, CircleShape)
                .clip(CircleShape)
                .background(accentColor)
                .border(1.8.dp, Color.White, CircleShape),
        )
    }
}

/**
 * Iconic ColorOS 15/16 Flux & HyperOS curved bottom-right corner arc resize handle.
 * Dragging diagonally scales both width and height simultaneously with spring elasticity.
 */
@Composable
private fun BoxScope.FluxCornerArcHandle(
    active: Boolean,
    accentColor: Color,
    onDragStart: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val arcScale by animateFloatAsState(
        targetValue = if (active) 1.24f else 1f,
        animationSpec = spring(dampingRatio = 0.60f, stiffness = Spring.StiffnessMedium),
        label = "fluxCornerArcScale",
    )
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    Box(
        contentAlignment = Alignment.BottomEnd,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .size(44.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { currentOnDragStart() },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragEnd() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDrag(dragAmount.x, dragAmount.y)
                    },
                )
            }
            .padding(4.dp),
    ) {
        Canvas(
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer {
                    scaleX = arcScale
                    scaleY = arcScale
                },
        ) {
            val strokePx = 4.5.dp.toPx()
            val glowStrokePx = 9.dp.toPx()
            val arcDiameter = size.minDimension * 1.45f
            val topLeft = Offset(
                x = size.width - arcDiameter - strokePx * 0.5f,
                y = size.height - arcDiameter - strokePx * 0.5f,
            )
            val arcSize = Size(arcDiameter, arcDiameter)

            // Soft luminous glow underneath the arc
            drawArc(
                color = accentColor.copy(alpha = if (active) 0.45f else 0.25f),
                startAngle = 4f,
                sweepAngle = 82f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = glowStrokePx, cap = StrokeCap.Round),
            )
            // Outer white specular rim
            drawArc(
                color = Color.White,
                startAngle = 6f,
                sweepAngle = 78f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx + 2.2.dp.toPx(), cap = StrokeCap.Round),
            )
            // Primary core arc
            drawArc(
                color = accentColor,
                startAngle = 6f,
                sweepAngle = 78f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
    }
}
