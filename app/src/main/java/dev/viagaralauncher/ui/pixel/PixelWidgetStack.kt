// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import dev.viagaralauncher.R
import dev.viagaralauncher.ViagaraApp
import dev.viagaralauncher.data.PixelGridItem
import dev.viagaralauncher.media.NowPlayingWidget
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassDialogContainer
import dev.viagaralauncher.widget.AgendaListWidgetProvider
import dev.viagaralauncher.widget.LongPressFrameLayout
import dev.viagaralauncher.widget.NowPlayingAppWidgetProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private fun captureWidgetHostBitmap(view: android.view.View): ImageBitmap? {
    if (view.width <= 0 || view.height <= 0) return null
    return runCatching {
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)
        bmp.asImageBitmap()
    }.getOrNull()
}

private const val STACK_FLING_VELOCITY_PX_S = 450f
private const val STACK_SNAP_FRACTION_THRESHOLD = 0.22f

/**
 * Computes the destination stacked-widget page after a vertical swipe ends.
 * Limits each swipe to at most one adjacent page and respects mid-drag direction reversals.
 */
internal fun computeWidgetStackTargetPage(
    startPage: Int,
    pageCount: Int,
    currentOffset: Float,
    velocityY: Float,
): Int {
    if (pageCount <= 1) return 0
    val lastIndex = pageCount - 1
    val safeStart = startPage.coerceIn(0, lastIndex)
    return when {
        velocityY < -STACK_FLING_VELOCITY_PX_S -> {
            if (currentOffset < -0.15f) safeStart else (safeStart + 1).coerceAtMost(lastIndex)
        }
        velocityY > STACK_FLING_VELOCITY_PX_S -> {
            if (currentOffset > 0.15f) safeStart else (safeStart - 1).coerceAtLeast(0)
        }
        currentOffset >= STACK_SNAP_FRACTION_THRESHOLD -> (safeStart + 1).coerceAtMost(lastIndex)
        currentOffset <= -STACK_SNAP_FRACTION_THRESHOLD -> (safeStart - 1).coerceAtLeast(0)
        else -> safeStart
    }
}

/**
 * Filters asynchronous DataStore echoes of our own stack-index writes so rapid consecutive
 * swipes are never yanked backwards, while genuine external updates (stack editor, dropping
 * a new widget onto the stack, or reordering) still animate smoothly to the new index.
 */
internal fun resolveExternalStackSync(
    externalIndex: Int,
    currentPage: Int,
    pageCount: Int,
    pendingLocalUpdates: List<Int>,
    widgetIdsChanged: Boolean,
): Pair<Int?, List<Int>> {
    if (pageCount <= 1) return null to emptyList()
    val safeExternal = externalIndex.coerceIn(0, pageCount - 1)
    if (widgetIdsChanged) {
        val target = if (currentPage != safeExternal) safeExternal else null
        return target to emptyList()
    }
    val echoIdx = pendingLocalUpdates.indexOf(safeExternal)
    if (echoIdx >= 0) {
        return null to pendingLocalUpdates.drop(echoIdx + 1)
    }
    val target = if (currentPage != safeExternal) safeExternal else null
    return target to emptyList()
}

/**
 * Hosts either a standalone Android/Compose widget or a ColorOS / HyperOS-style
 * vertical 3D card-deck Widget Stack with auto-fading side pill indicators,
 * tactile flip detents, and stack-fusion hover animation when dragging another widget over it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PixelWidgetStackCell(
    item: PixelGridItem,
    app: ViagaraApp,
    appWidgetManager: AppWidgetManager,
    hapticsEnabled: Boolean,
    isResizing: Boolean,
    isStackDropTarget: Boolean,
    iconSizeDp: Int,
    contentColor: Color,
    targetWidthDp: Int,
    targetHeightDp: Int,
    onHoldingChanged: (Boolean) -> Unit,
    onLongPressMenu: () -> Unit,
    onStackIndexChanged: (Int) -> Unit,
    onDragStarted: (Offset, isNativeWidget: Boolean, previewBitmap: ImageBitmap?, widthPx: Float, heightPx: Float, grabOffsetFromCenterPx: Offset) -> Unit,
    onDragMoved: (Offset) -> Unit,
    onDragEnded: () -> Unit,
    onWidgetDragCancelHandOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme

    val widgetIds = remember(item.widgetId, item.stackedWidgetIds) {
        item.allWidgetIds.ifEmpty { listOf(item.widgetId) }
    }
    val isStack = widgetIds.size > 1
    var containerBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var isHoldingWidget by remember { mutableStateOf(false) }

    val cardScale by animateFloatAsState(
        targetValue = when {
            isStackDropTarget -> 0.94f
            isHoldingWidget -> 1.03f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "widgetStackCardScale",
    )
    val peekDepthAlpha by animateFloatAsState(
        targetValue = if (isStackDropTarget) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "widgetStackPeekAlpha",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(4.dp)
            .onGloballyPositioned { containerBounds = it.boundsInWindow() },
    ) {
        // Layered card deck peek behind the widget when hovering another widget to stack
        if (peekDepthAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(y = (6 * peekDepthAlpha).dp)
                    .graphicsLayer {
                        val s = 0.92f + 0.02f * peekDepthAlpha
                        scaleX = s
                        scaleY = s
                        alpha = peekDepthAlpha * 0.78f
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(colorScheme.primaryContainer.copy(alpha = 0.55f))
                    .border(1.5.dp, colorScheme.primary.copy(alpha = 0.7f), RoundedCornerShape(20.dp)),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                },
        ) {
            if (!isStack) {
                PixelSingleWidgetHost(
                    itemId = item.id,
                    widgetId = widgetIds.first(),
                    app = app,
                    appWidgetManager = appWidgetManager,
                    hapticsEnabled = hapticsEnabled,
                    isResizing = isResizing,
                    isInStack = false,
                    iconSizeDp = iconSizeDp,
                    contentColor = contentColor,
                    targetWidthDp = targetWidthDp,
                    targetHeightDp = targetHeightDp,
                    containerBoundsProvider = { containerBounds },
                    onHoldingWidgetChanged = {
                        isHoldingWidget = it
                        onHoldingChanged(it)
                    },
                    onLongPressMenu = onLongPressMenu,
                    onDragStarted = onDragStarted,
                    onDragMoved = onDragMoved,
                    onDragEnded = onDragEnded,
                    onWidgetDragCancelHandOff = onWidgetDragCancelHandOff,
                )
            } else {
                val safeInitial = item.activeStackIndex.coerceIn(0, widgetIds.lastIndex)
                val pagerState = rememberPagerState(
                    initialPage = safeInitial,
                    pageCount = { widgetIds.size },
                )
                var indicatorActiveTick by remember { mutableIntStateOf(0) }
                var indicatorBright by remember { mutableStateOf(true) }
                var isUserDraggingStack by remember { mutableStateOf(false) }
                var snapAnimJob by remember(item.id) { mutableStateOf<Job?>(null) }
                var lastSettled by remember(item.id) { mutableIntStateOf(safeInitial) }
                var pendingLocalUpdates by remember(item.id) { mutableStateOf(emptyList<Int>()) }
                var lastObservedWidgetIds by remember(item.id) { mutableStateOf(widgetIds) }

                val currentIsHolding by rememberUpdatedState(isHoldingWidget)
                val currentOnStackIndexChanged by rememberUpdatedState(onStackIndexChanged)
                val currentHaptics by rememberUpdatedState(hapticsEnabled)
                val hostContainers = remember(item.id) { mutableMapOf<Int, LongPressFrameLayout>() }

                val stackSnapSpec = remember {
                    spring<Float>(
                        dampingRatio = 0.84f,
                        stiffness = Spring.StiffnessMediumLow,
                    )
                }

                // Sync external active index updates (e.g., stack editor or new widget dropped onto stack)
                // while ignoring async DataStore echoes from our own swipes.
                LaunchedEffect(item.activeStackIndex, widgetIds) {
                    val idsChanged = widgetIds != lastObservedWidgetIds
                    lastObservedWidgetIds = widgetIds
                    val (targetPage, nextPending) = resolveExternalStackSync(
                        externalIndex = item.activeStackIndex,
                        currentPage = pagerState.currentPage,
                        pageCount = widgetIds.size,
                        pendingLocalUpdates = pendingLocalUpdates,
                        widgetIdsChanged = idsChanged,
                    )
                    pendingLocalUpdates = nextPending
                    if (targetPage != null && !isUserDraggingStack && !pagerState.isScrollInProgress) {
                        lastSettled = targetPage
                        indicatorActiveTick++
                        snapAnimJob?.cancel()
                        snapAnimJob = scope.launch {
                            pagerState.animateScrollToPage(
                                page = targetPage,
                                animationSpec = stackSnapSpec,
                            )
                        }
                    }
                }

                // Persist active page + trigger crisp haptic tick when user flips to another stacked widget
                LaunchedEffect(pagerState.settledPage, widgetIds.size) {
                    val settled = pagerState.settledPage.coerceIn(0, widgetIds.lastIndex)
                    if (settled != lastSettled) {
                        lastSettled = settled
                        pendingLocalUpdates = (pendingLocalUpdates + settled).takeLast(6)
                        indicatorActiveTick++
                        HapticUtil.tick(view, currentHaptics)
                        currentOnStackIndexChanged(settled)
                    }
                }

                // Auto-fade side indicator pill after inactivity (ColorOS / HyperOS / iOS style)
                LaunchedEffect(pagerState.isScrollInProgress, isUserDraggingStack, indicatorActiveTick) {
                    indicatorBright = true
                    if (!pagerState.isScrollInProgress && !isUserDraggingStack) {
                        delay(1800L)
                        indicatorBright = false
                    }
                }
                val indicatorAlpha by animateFloatAsState(
                    targetValue = if (indicatorBright || isResizing || isHoldingWidget || isUserDraggingStack) 0.96f else 0.24f,
                    animationSpec = tween(durationMillis = if (indicatorBright) 140 else 360),
                    label = "stackIndicatorAlpha",
                )

                // Intercept vertical swipes in Initial pass above AndroidView so native widgets
                // never block stack scrolling and boundary swipes never leak to App Drawer / Shade.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(item.id, widgetIds, isResizing) {
                            if (isResizing || widgetIds.size <= 1) return@pointerInput
                            val touchSlop = viewConfig.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    pass = PointerEventPass.Initial,
                                    requireUnconsumed = false,
                                )
                                if (currentIsHolding) return@awaitEachGesture

                                val startPage = pagerState.currentPage
                                var isVerticalDrag = false
                                var releasedCleanly = false
                                var totalDx = 0f
                                var totalDy = 0f
                                val velocityTracker = VelocityTracker().apply {
                                    addPointerInputChange(down)
                                }

                                try {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        velocityTracker.addPointerInputChange(change)

                                        if (currentIsHolding) {
                                            isVerticalDrag = false
                                            isUserDraggingStack = false
                                            break
                                        }

                                        if (!change.pressed) {
                                            releasedCleanly = true
                                            if (isVerticalDrag) {
                                                change.consume()
                                                isUserDraggingStack = false
                                                val velocityY = velocityTracker.calculateVelocity().y
                                                val currentOffset =
                                                    (pagerState.currentPage - startPage) + pagerState.currentPageOffsetFraction
                                                val targetPage = computeWidgetStackTargetPage(
                                                    startPage = startPage,
                                                    pageCount = widgetIds.size,
                                                    currentOffset = currentOffset,
                                                    velocityY = velocityY,
                                                )
                                                indicatorActiveTick++
                                                snapAnimJob?.cancel()
                                                snapAnimJob = scope.launch {
                                                    pagerState.animateScrollToPage(
                                                        page = targetPage,
                                                        animationSpec = stackSnapSpec,
                                                    )
                                                }
                                            }
                                            break
                                        }

                                        val dx = change.position.x - change.previousPosition.x
                                        val dy = change.position.y - change.previousPosition.y
                                        totalDx += dx
                                        totalDy += dy

                                        if (!isVerticalDrag) {
                                            val absDx = abs(totalDx)
                                            val absDy = abs(totalDy)
                                            if (absDy > touchSlop && absDy > absDx * 1.15f) {
                                                val activeWid = widgetIds.getOrNull(startPage)
                                                val hostContainer = activeWid?.let { hostContainers[it] }
                                                if (hostContainer != null &&
                                                    hostContainer.canChildScrollVerticallyAt(
                                                        down.position.x,
                                                        down.position.y,
                                                        totalDy,
                                                    )
                                                ) {
                                                    // Let the inner scrollable widget (e.g. agenda list) scroll its content
                                                    break
                                                }
                                                isVerticalDrag = true
                                                isUserDraggingStack = true
                                                indicatorActiveTick++
                                                snapAnimJob?.cancel()
                                                snapAnimJob = null
                                            } else if (absDx > touchSlop && absDx > absDy * 1.15f) {
                                                // Yield cleanly to workspace HorizontalPager
                                                break
                                            }
                                        }

                                        if (isVerticalDrag) {
                                            change.consume()
                                            pagerState.dispatchRawDelta(-dy)
                                        }
                                    }
                                } finally {
                                    isUserDraggingStack = false
                                    if (isVerticalDrag && !releasedCleanly) {
                                        val frac = pagerState.currentPageOffsetFraction
                                        val snapTarget = (
                                            pagerState.currentPage + when {
                                                frac >= 0.5f -> 1
                                                frac <= -0.5f -> -1
                                                else -> 0
                                            }
                                        ).coerceIn(0, widgetIds.lastIndex)
                                        snapAnimJob?.cancel()
                                        snapAnimJob = scope.launch {
                                            pagerState.animateScrollToPage(
                                                page = snapTarget,
                                                animationSpec = stackSnapSpec,
                                            )
                                        }
                                    }
                                }
                            }
                        },
                ) {
                    VerticalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = false,
                        key = { idx -> widgetIds.getOrNull(idx) ?: idx },
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp)),
                    ) { pageIdx ->
                        val wid = widgetIds.getOrNull(pageIdx) ?: return@VerticalPager

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val pageOffset =
                                        (pagerState.currentPage - pageIdx) + pagerState.currentPageOffsetFraction
                                    val absOffset = abs(pageOffset).coerceIn(0f, 1f)
                                    val cardDepthScale = 1f - 0.11f * absOffset
                                    scaleX = cardDepthScale
                                    scaleY = cardDepthScale
                                    alpha = (1f - 0.42f * absOffset).coerceIn(0.30f, 1f)
                                    rotationX = (-pageOffset * 13f).coerceIn(-16f, 16f)
                                    cameraDistance = 16f * density.density
                                    clip = true
                                    shape = RoundedCornerShape(20.dp)
                                },
                        ) {
                            key(wid) {
                                PixelSingleWidgetHost(
                                    itemId = "${item.id}_$wid",
                                    widgetId = wid,
                                    app = app,
                                    appWidgetManager = appWidgetManager,
                                    hapticsEnabled = hapticsEnabled,
                                    isResizing = isResizing,
                                    isInStack = true,
                                    iconSizeDp = iconSizeDp,
                                    contentColor = contentColor,
                                    targetWidthDp = targetWidthDp,
                                    targetHeightDp = targetHeightDp,
                                    containerBoundsProvider = { containerBounds },
                                    onHoldingWidgetChanged = {
                                        isHoldingWidget = it
                                        onHoldingChanged(it)
                                    },
                                    onLongPressMenu = onLongPressMenu,
                                    onDragStarted = onDragStarted,
                                    onDragMoved = onDragMoved,
                                    onDragEnded = onDragEnded,
                                    onWidgetDragCancelHandOff = onWidgetDragCancelHandOff,
                                    onContainerReady = { container -> hostContainers[wid] = container },
                                )
                            }
                        }
                    }
                }

                // Side vertical pill stack indicator (tap to advance next widget cleanly)
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.28f),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .graphicsLayer { alpha = indicatorAlpha }
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            val next = (pagerState.currentPage + 1) % widgetIds.size
                            indicatorActiveTick++
                            snapAnimJob?.cancel()
                            snapAnimJob = scope.launch {
                                pagerState.animateScrollToPage(
                                    page = next,
                                    animationSpec = stackSnapSpec,
                                )
                            }
                        },
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 3.5.dp, vertical = 6.dp),
                    ) {
                        repeat(widgetIds.size) { idx ->
                            val selected = pagerState.currentPage == idx
                            val dotH by animateDpAsState(
                                targetValue = if (selected) 13.dp else 4.5.dp,
                                animationSpec = spring(
                                    dampingRatio = 0.72f,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                                label = "stackDotHeight",
                            )
                            Box(
                                modifier = Modifier
                                    .width(4.5.dp)
                                    .height(dotH)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) Color.White else Color.White.copy(alpha = 0.48f),
                                    ),
                            )
                        }
                    }
                }
            }

            // Subtle lift glow when long-pressing widget before drag begins
            if (isHoldingWidget && !isResizing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(2.dp, colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(20.dp))
                        .background(colorScheme.primary.copy(alpha = 0.08f), RoundedCornerShape(20.dp)),
                )
            }

            // Stack Fusion Hover Overlay (glowing frame + Stack badge)
            AnimatedVisibility(
                visible = isStackDropTarget,
                enter = fadeIn(tween(130)) + scaleIn(initialScale = 0.94f),
                exit = fadeOut(tween(110)) + scaleOut(targetScale = 0.94f),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colorScheme.primary.copy(alpha = 0.16f))
                        .border(2.5.dp, colorScheme.primary, RoundedCornerShape(20.dp)),
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colorScheme.primary,
                        tonalElevation = 6.dp,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Layers,
                                contentDescription = null,
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.pixel_widget_stack_drop_hint),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelSingleWidgetHost(
    itemId: String,
    widgetId: Int,
    app: ViagaraApp,
    appWidgetManager: AppWidgetManager,
    hapticsEnabled: Boolean,
    isResizing: Boolean,
    isInStack: Boolean = false,
    iconSizeDp: Int,
    contentColor: Color,
    targetWidthDp: Int,
    targetHeightDp: Int,
    containerBoundsProvider: () -> androidx.compose.ui.geometry.Rect,
    onHoldingWidgetChanged: (Boolean) -> Unit,
    onLongPressMenu: () -> Unit,
    onDragStarted: (Offset, isNativeWidget: Boolean, previewBitmap: ImageBitmap?, widthPx: Float, heightPx: Float, grabOffsetFromCenterPx: Offset) -> Unit,
    onDragMoved: (Offset) -> Unit,
    onDragEnded: () -> Unit,
    onWidgetDragCancelHandOff: () -> Unit,
    onContainerReady: (LongPressFrameLayout) -> Unit = {},
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val providerInfo = remember(widgetId) {
        runCatching { appWidgetManager.getAppWidgetInfo(widgetId) }.getOrNull()
    }
    val isViagaraNowPlaying = remember(providerInfo) {
        providerInfo?.provider?.className == NowPlayingAppWidgetProvider::class.java.name
    }
    var lastReportedSizeDp by remember(widgetId) { mutableStateOf(0 to 0) }
    var isHoldingLocal by remember { mutableStateOf(false) }
    val dragThresholdPx = with(density) { 10.dp.toPx() }

    val currentTargetW by rememberUpdatedState(targetWidthDp)
    val currentTargetH by rememberUpdatedState(targetHeightDp)
    val currentOnHoldingChanged by rememberUpdatedState(onHoldingWidgetChanged)
    val currentOnLongPressMenu by rememberUpdatedState(onLongPressMenu)
    val currentOnDragStarted by rememberUpdatedState(onDragStarted)
    val currentOnDragMoved by rememberUpdatedState(onDragMoved)
    val currentOnDragEnded by rememberUpdatedState(onDragEnded)
    val currentOnWidgetDragCancelHandOff by rememberUpdatedState(onWidgetDragCancelHandOff)
    val currentBoundsProvider by rememberUpdatedState(containerBoundsProvider)

    if (isViagaraNowPlaying) {
        val viewConfig = LocalViewConfiguration.current
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(itemId, widgetId) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        val outcome = awaitLongPressOutcome(
                            down = down,
                            longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                            touchSlop = viewConfig.touchSlop,
                            pass = PointerEventPass.Initial,
                        )
                        if (outcome == TileGestureOutcome.LONG_PRESS) {
                            HapticUtil.tick(view, hapticsEnabled)
                            isHoldingLocal = true
                            currentOnHoldingChanged(true)
                            var maxDragDist = 0f
                            var handedOffToRoot = false
                            var endedCleanly = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    event.changes.forEach { it.consume() }
                                    if (!change.pressed) {
                                        endedCleanly = true
                                        isHoldingLocal = false
                                        currentOnHoldingChanged(false)
                                        if (handedOffToRoot) currentOnDragEnded() else currentOnLongPressMenu()
                                        break
                                    }
                                    val dist = (change.position - down.position).getDistance()
                                    if (dist > maxDragDist) maxDragDist = dist
                                    if (maxDragDist >= dragThresholdPx) {
                                        handedOffToRoot = true
                                        endedCleanly = true
                                        isHoldingLocal = false
                                        currentOnHoldingChanged(false)
                                        val bounds = currentBoundsProvider()
                                        val rootPt = Offset(
                                            bounds.left + change.position.x,
                                            bounds.top + change.position.y,
                                        )
                                        val grabOffset = Offset(
                                            change.position.x - bounds.width * 0.5f,
                                            change.position.y - bounds.height * 0.5f,
                                        )
                                        currentOnDragStarted(
                                            rootPt,
                                            false,
                                            null,
                                            bounds.width,
                                            bounds.height,
                                            grabOffset,
                                        )
                                        break
                                    }
                                }
                            } finally {
                                isHoldingLocal = false
                                currentOnHoldingChanged(false)
                                if (!endedCleanly && handedOffToRoot) {
                                    currentOnDragEnded()
                                }
                            }
                        }
                    }
                },
        ) {
            NowPlayingWidget(
                heightDp = targetHeightDp,
                iconSizeDp = iconSizeDp.coerceIn(40, 56),
                labelSizeSp = 14,
                contentColor = contentColor,
                alignRight = false,
                editMode = isResizing || isHoldingLocal,
                audioVisualizerEnabled = true,
                enableSwipeToDismiss = false,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
            )
        }
    } else if (providerInfo != null) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val hostView = runCatching {
                    app.widgetHost.createView(ctx, widgetId, providerInfo).apply {
                        setPadding(0, 0, 0, 0)
                        setAppWidget(widgetId, providerInfo)
                        val options = runCatching {
                            AppWidgetManager.getInstance(ctx).getAppWidgetOptions(widgetId)
                        }.getOrNull() ?: Bundle()
                        updateAppWidgetSize(
                            options,
                            currentTargetW,
                            currentTargetH,
                            currentTargetW,
                            currentTargetH,
                        )
                        lastReportedSizeDp = currentTargetW to currentTargetH
                        if (providerInfo.provider.className == AgendaListWidgetProvider::class.java.name) {
                            post { AgendaListWidgetProvider.refreshWidget(ctx.applicationContext, widgetId) }
                        }
                    }
                }.getOrNull()

                var pressStart = Offset.Zero
                var maxDist = 0f
                var dragging = false
                val winLoc = IntArray(2)

                LongPressFrameLayout(ctx).apply {
                    clipChildren = isInStack
                    clipToPadding = isInStack
                    insideVerticalStack = isInStack
                    if (hostView != null) {
                        addView(
                            hostView,
                            android.widget.FrameLayout.LayoutParams(
                                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                    onLongPressDragStart = { lx, ly ->
                        HapticUtil.tick(this, hapticsEnabled)
                        pressStart = Offset(lx, ly)
                        maxDist = 0f
                        dragging = false
                        isHoldingLocal = true
                        currentOnHoldingChanged(true)
                    }
                    onLongPressDragMove = { lx, ly ->
                        val dist = (Offset(lx, ly) - pressStart).getDistance()
                        if (dist > maxDist) maxDist = dist
                        getLocationInWindow(winLoc)
                        val rootPt = Offset(winLoc[0].toFloat() + lx, winLoc[1].toFloat() + ly)
                        if (!dragging && maxDist >= dragThresholdPx) {
                            dragging = true
                            isHoldingLocal = false
                            currentOnHoldingChanged(false)
                            val snapshot = hostView?.let { captureWidgetHostBitmap(it) }
                            val bounds = currentBoundsProvider()
                            val w = width.toFloat().coerceAtLeast(bounds.width)
                            val h = height.toFloat().coerceAtLeast(bounds.height)
                            val grabOffset = Offset(lx - w * 0.5f, ly - h * 0.5f)
                            currentOnDragStarted(
                                rootPt,
                                true,
                                snapshot,
                                w,
                                h,
                                grabOffset,
                            )
                        }
                        if (dragging) {
                            currentOnDragMoved(rootPt)
                        }
                    }
                    onLongPressDragEnd = {
                        isHoldingLocal = false
                        currentOnHoldingChanged(false)
                        if (dragging) {
                            dragging = false
                            currentOnDragEnded()
                        } else {
                            currentOnLongPressMenu()
                        }
                    }
                    onLongPressDragCancel = {
                        isHoldingLocal = false
                        currentOnHoldingChanged(false)
                        if (dragging) {
                            dragging = false
                            currentOnWidgetDragCancelHandOff()
                        }
                    }
                }.also { onContainerReady(it) }
            },
            update = { container ->
                onContainerReady(container)
                container.insideVerticalStack = isInStack
                container.clipChildren = isInStack
                container.clipToPadding = isInStack
                val hostView = container.getChildAt(0) as? AppWidgetHostView
                val desiredSize = targetWidthDp to targetHeightDp
                if (hostView != null && targetWidthDp > 0 && targetHeightDp > 0 && lastReportedSizeDp != desiredSize) {
                    lastReportedSizeDp = desiredSize
                    val options = runCatching {
                        AppWidgetManager.getInstance(container.context).getAppWidgetOptions(widgetId)
                    }.getOrNull() ?: Bundle()
                    runCatching {
                        hostView.setPadding(0, 0, 0, 0)
                        hostView.updateAppWidgetSize(
                            options,
                            targetWidthDp,
                            targetHeightDp,
                            targetWidthDp,
                            targetHeightDp,
                        )
                        hostView.requestLayout()
                    }
                }
            },
        )
    } else {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White.copy(alpha = 0.09f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
            modifier = Modifier
                .fillMaxSize()
                .clickable(onClick = onLongPressMenu),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.widget_unavailable),
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Frosted glass modal editor for a ColorOS / HyperOS Widget Stack allowing the user to
 * reorder stacked widgets, select the active top widget, extract any widget back to the
 * workspace, remove individual widgets, or add a new widget directly into the stack.
 */
@Composable
fun PixelWidgetStackEditorDialog(
    stackItem: PixelGridItem,
    appWidgetManager: AppWidgetManager,
    hapticsEnabled: Boolean,
    onSelectActiveIndex: (Int) -> Unit,
    onReorder: (List<Int>, Int) -> Unit,
    onUnstackWidget: (Int) -> Unit,
    onRemoveWidgetFromStack: (Int) -> Unit,
    onAddWidgetToStack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current
    val widgetIds = remember(stackItem.widgetId, stackItem.stackedWidgetIds) {
        stackItem.allWidgetIds
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        ) {
            GlassDialogContainer(
                cornerRadiusDp = 28.dp,
                isGlassActive = isGlassActive,
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.pixel_widget_stack_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.pixel_widget_stack_count, widgetIds.size),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                    ) {
                        itemsIndexed(widgetIds, key = { _, wid -> wid }) { idx, wid ->
                            val meta = remember(wid) {
                                val info = runCatching { appWidgetManager.getAppWidgetInfo(wid) }.getOrNull()
                                val pm = context.packageManager
                                val label = runCatching { info?.loadLabel(pm) }.getOrNull()
                                    ?.takeIf { it.isNotBlank() }
                                    ?: context.getString(R.string.widget_unavailable)
                                val appLabel = runCatching {
                                    info?.provider?.packageName?.let { pkg ->
                                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                                    }
                                }.getOrNull()
                                val iconBmp = runCatching {
                                    info?.provider?.packageName?.let { pkg ->
                                        pm.getApplicationIcon(pkg).toBitmap(72, 72).asImageBitmap()
                                    }
                                }.getOrNull()
                                Triple(label, appLabel, iconBmp)
                            }
                            val isActive = idx == stackItem.activeStackIndex.coerceIn(0, (widgetIds.size - 1).coerceAtLeast(0))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isActive) {
                                    colorScheme.primaryContainer.copy(alpha = 0.55f)
                                } else {
                                    dynamicSurfaceColor(alpha = 0.45f)
                                },
                                border = BorderStroke(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) colorScheme.primary else dynamicBorderColor(alpha = 0.16f),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        HapticUtil.tick(view, hapticsEnabled)
                                        onSelectActiveIndex(idx)
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                ) {
                                    if (meta.third != null) {
                                        Image(
                                            bitmap = meta.third!!,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Filled.Widgets,
                                            contentDescription = null,
                                            tint = colorScheme.primary,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = meta.first,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        meta.second?.let { pkgLabel ->
                                            Text(
                                                text = pkgLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx > 0) {
                                                HapticUtil.tick(view, hapticsEnabled)
                                                val list = widgetIds.toMutableList()
                                                val moved = list.removeAt(idx)
                                                list.add(idx - 1, moved)
                                                onReorder(list, stackItem.activeWidgetId)
                                            }
                                        },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowUp,
                                            contentDescription = stringResource(R.string.pixel_widget_stack_move_up),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (idx < widgetIds.lastIndex) {
                                                HapticUtil.tick(view, hapticsEnabled)
                                                val list = widgetIds.toMutableList()
                                                val moved = list.removeAt(idx)
                                                list.add(idx + 1, moved)
                                                onReorder(list, stackItem.activeWidgetId)
                                            }
                                        },
                                        enabled = idx < widgetIds.lastIndex,
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = stringResource(R.string.pixel_widget_stack_move_down),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    if (widgetIds.size > 1) {
                                        IconButton(
                                            onClick = {
                                                HapticUtil.tick(view, hapticsEnabled)
                                                onUnstackWidget(wid)
                                            },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.OpenInNew,
                                                contentDescription = stringResource(R.string.pixel_widget_stack_unstack),
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            HapticUtil.tick(view, hapticsEnabled)
                                            onRemoveWidgetFromStack(wid)
                                        },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = stringResource(R.string.pixel_drop_remove),
                                            tint = colorScheme.error,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Button(
                        onClick = {
                            onDismiss()
                            onAddWidgetToStack()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.pixel_widget_stack_add))
                    }
                }
            }
        }
    }
}
