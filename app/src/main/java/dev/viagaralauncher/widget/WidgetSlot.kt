// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.window.DialogWindowProvider
import dev.viagaralauncher.ui.theme.glass.GlassDialogContainer
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.viagaralauncher.R
import dev.viagaralauncher.ViagaraApp
import dev.viagaralauncher.service.HapticUtil
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val WIDGET_SLOT_FLING_VELOCITY_PX_S = 450f
private const val WIDGET_SLOT_SNAP_FRACTION_THRESHOLD = 0.22f

/**
 * Computes the destination stacked-widget page in Minimalist mode after a horizontal swipe ends.
 * Limits each swipe to at most one adjacent page and respects mid-drag direction reversals.
 */
internal fun computeHorizontalWidgetStackTargetPage(
    startPage: Int,
    pageCount: Int,
    currentOffset: Float,
    velocityX: Float,
): Int {
    if (pageCount <= 1) return 0
    val lastIndex = pageCount - 1
    val safeStart = startPage.coerceIn(0, lastIndex)
    return when {
        velocityX < -WIDGET_SLOT_FLING_VELOCITY_PX_S -> {
            if (currentOffset < -0.15f) safeStart else (safeStart + 1).coerceAtMost(lastIndex)
        }
        velocityX > WIDGET_SLOT_FLING_VELOCITY_PX_S -> {
            if (currentOffset > 0.15f) safeStart else (safeStart - 1).coerceAtLeast(0)
        }
        currentOffset >= WIDGET_SLOT_SNAP_FRACTION_THRESHOLD -> (safeStart + 1).coerceAtMost(lastIndex)
        currentOffset <= -WIDGET_SLOT_SNAP_FRACTION_THRESHOLD -> (safeStart - 1).coerceAtLeast(0)
        else -> safeStart
    }
}

data class WidgetSlotActions(
    val onAddWidget: () -> Unit,
    val onAddWidgetToStack: (String) -> Unit = {},
    val onRemoveWidget: (Int) -> Unit = {},
    val onWidgetSettings: (Int) -> Unit = {},
    val onAppInfo: (Int) -> Unit = {},
    val onResize: (Int) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

@Composable
fun WidgetSlot(
    widgetIds: List<Int>,
    heightDp: Int,
    hapticsEnabled: Boolean,
    onEditLayout: () -> Unit,
    actions: WidgetSlotActions,
    modifier: Modifier = Modifier,
    editMode: Boolean = false,
    contentColor: Color = Color.White,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val app = context.applicationContext as ViagaraApp
    val appWidgetManager = remember { AppWidgetManager.getInstance(context) }
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current

    val validWidgetIds = remember(widgetIds) {
        widgetIds.filter { id ->
            id > 0 && runCatching { appWidgetManager.getAppWidgetInfo(id) != null }.getOrDefault(false)
        }
    }
    if (validWidgetIds.isEmpty()) return

    var menuExpanded by remember { mutableStateOf(false) }
    var menuOffset by remember { mutableStateOf(DpOffset.Zero) }
    var selectedMenuWidgetId by remember { mutableIntStateOf(-1) }

    var slotSizeDp by remember { mutableStateOf(0 to 0) }
    val reportedSizesDp = remember { mutableStateMapOf<Int, Pair<Int, Int>>() }

    var isResizing by remember { mutableStateOf(false) }
    var liveHeightDp by remember(heightDp) { mutableFloatStateOf(heightDp.toFloat()) }
    val effectiveHeightDp = if (isResizing) liveHeightDp.roundToInt() else heightDp

    // Page index tracking across widget list changes
    var currentPageIndex by remember { mutableIntStateOf(0) }
    var previousIds by remember { mutableStateOf(validWidgetIds) }

    if (validWidgetIds != previousIds) {
        currentPageIndex = if (validWidgetIds.size > previousIds.size) {
            (validWidgetIds.size - 1).coerceAtLeast(0)
        } else {
            currentPageIndex.coerceIn(0, (validWidgetIds.size - 1).coerceAtLeast(0))
        }
        previousIds = validWidgetIds
    }

    // Active widget ID targeted by the contextual dropdown menu
    val activeWidgetId = remember(selectedMenuWidgetId, currentPageIndex, validWidgetIds) {
        if (selectedMenuWidgetId > 0 && selectedMenuWidgetId in validWidgetIds) {
            selectedMenuWidgetId
        } else {
            validWidgetIds.getOrNull(currentPageIndex) ?: validWidgetIds.firstOrNull() ?: -1
        }
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when {
            validWidgetIds.size == 1 -> {
                val singleId = validWidgetIds.first()
                val providerInfo = remember(singleId) { appWidgetManager.getAppWidgetInfo(singleId) }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(effectiveHeightDp.dp),
                ) {
                    SingleWidgetView(
                        widgetId = singleId,
                        providerInfo = providerInfo,
                        slotSizeDp = slotSizeDp,
                        onSlotSizeChanged = { slotSizeDp = it },
                        reportedSizesDp = reportedSizesDp,
                        hapticsEnabled = hapticsEnabled,
                        onOpenMenu = { id, offset ->
                            selectedMenuWidgetId = id
                            menuOffset = offset
                            menuExpanded = true
                        },
                        onAddWidget = actions.onAddWidget,
                        app = app,
                        density = density,
                    )

                    if (isResizing) {
                        ResizeOverlay(
                            liveHeightDp = liveHeightDp,
                            onLiveHeightChange = { liveHeightDp = it },
                            onFinishResize = {
                                actions.onResize(liveHeightDp.roundToInt())
                                isResizing = false
                            },
                            hapticsEnabled = hapticsEnabled,
                            view = view,
                            density = density,
                        )
                    }

                    WidgetContextMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        offset = menuOffset,
                        activeWidgetId = singleId,
                        heightDp = heightDp,
                        onStartResize = {
                            liveHeightDp = heightDp.toFloat()
                            isResizing = true
                        },
                        onEditLayout = onEditLayout,
                        actions = actions,
                    )
                }
            }
            else -> {
                key(validWidgetIds) {
                    MultiWidgetContainer(
                        validWidgetIds = validWidgetIds,
                        initialPage = currentPageIndex,
                        effectiveHeightDp = effectiveHeightDp,
                        onPageChanged = { page -> currentPageIndex = page },
                        slotSizeDp = slotSizeDp,
                        onSlotSizeChanged = { slotSizeDp = it },
                        reportedSizesDp = reportedSizesDp,
                        hapticsEnabled = hapticsEnabled,
                        onOpenMenu = { id, offset ->
                            selectedMenuWidgetId = id
                            menuOffset = offset
                            menuExpanded = true
                        },
                        onAddWidget = actions.onAddWidget,
                        app = app,
                        appWidgetManager = appWidgetManager,
                        density = density,
                        viewConfig = viewConfig,
                        contentColor = contentColor,
                        editMode = editMode,
                        isResizing = isResizing,
                        liveHeightDp = liveHeightDp,
                        onLiveHeightChange = { liveHeightDp = it },
                        onFinishResize = {
                            actions.onResize(liveHeightDp.roundToInt())
                            isResizing = false
                        },
                        menuExpanded = menuExpanded,
                        onDismissMenu = { menuExpanded = false },
                        menuOffset = menuOffset,
                        activeWidgetId = activeWidgetId,
                        heightDp = heightDp,
                        onStartResize = {
                            liveHeightDp = heightDp.toFloat()
                            isResizing = true
                        },
                        onEditLayout = onEditLayout,
                        actions = actions,
                        view = view,
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiWidgetContainer(
    validWidgetIds: List<Int>,
    initialPage: Int,
    effectiveHeightDp: Int,
    onPageChanged: (Int) -> Unit,
    slotSizeDp: Pair<Int, Int>,
    onSlotSizeChanged: (Pair<Int, Int>) -> Unit,
    reportedSizesDp: MutableMap<Int, Pair<Int, Int>>,
    hapticsEnabled: Boolean,
    onOpenMenu: (Int, DpOffset) -> Unit,
    onAddWidget: () -> Unit,
    app: ViagaraApp,
    appWidgetManager: AppWidgetManager,
    density: Density,
    viewConfig: ViewConfiguration,
    contentColor: Color,
    editMode: Boolean,
    isResizing: Boolean,
    liveHeightDp: Float,
    onLiveHeightChange: (Float) -> Unit,
    onFinishResize: () -> Unit,
    menuExpanded: Boolean,
    onDismissMenu: () -> Unit,
    menuOffset: DpOffset,
    activeWidgetId: Int,
    heightDp: Int,
    onStartResize: () -> Unit,
    onEditLayout: () -> Unit,
    actions: WidgetSlotActions,
    view: View,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val actualPageCount = validWidgetIds.size
    val safeInitialPage = initialPage.coerceIn(0, (actualPageCount - 1).coerceAtLeast(0))

    val pagerState = rememberPagerState(
        initialPage = safeInitialPage,
        pageCount = { actualPageCount },
    )

    val stackSnapSpec = remember {
        spring<Float>(
            dampingRatio = 0.84f,
            stiffness = Spring.StiffnessMediumLow,
        )
    }
    var snapAnimJob by remember(validWidgetIds) { mutableStateOf<Job?>(null) }
    var lastSettledPage by remember(validWidgetIds) { mutableIntStateOf(safeInitialPage) }
    var isSwiping by remember { mutableStateOf(false) }
    var showDots by remember { mutableStateOf(false) }

    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val currentMenuExpanded by rememberUpdatedState(menuExpanded)

    LaunchedEffect(pagerState.settledPage, actualPageCount) {
        val settled = pagerState.settledPage.coerceIn(0, (actualPageCount - 1).coerceAtLeast(0))
        onPageChanged(settled)
        if (settled != lastSettledPage) {
            lastSettledPage = settled
            HapticUtil.tick(view, currentHaptics)
        }
    }

    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress, isSwiping, editMode) {
        if (isSwiping || pagerState.isScrollInProgress || editMode) {
            showDots = true
        } else {
            showDots = true
            delay(1200L)
            showDots = false
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(effectiveHeightDp.dp)
                .pointerInput(validWidgetIds, pagerState, isResizing) {
                    if (isResizing || actualPageCount <= 1) return@pointerInput
                    val touchSlop = viewConfig.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            pass = PointerEventPass.Initial,
                            requireUnconsumed = false,
                        )
                        if (currentMenuExpanded) return@awaitEachGesture

                        val startPage = pagerState.currentPage
                        var isHorizontalDrag = false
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

                                if (currentMenuExpanded) {
                                    isHorizontalDrag = false
                                    isSwiping = false
                                    break
                                }

                                if (!change.pressed) {
                                    releasedCleanly = true
                                    if (isHorizontalDrag) {
                                        change.consume()
                                        isSwiping = false
                                        val velocityX = velocityTracker.calculateVelocity().x
                                        val currentOffset =
                                            (pagerState.currentPage - startPage) + pagerState.currentPageOffsetFraction
                                        val targetPage = computeHorizontalWidgetStackTargetPage(
                                            startPage = startPage,
                                            pageCount = actualPageCount,
                                            currentOffset = currentOffset,
                                            velocityX = velocityX,
                                        )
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

                                if (!isHorizontalDrag) {
                                    val absDx = abs(totalDx)
                                    val absDy = abs(totalDy)
                                    if (absDx > touchSlop && absDx > absDy * 1.15f) {
                                        isHorizontalDrag = true
                                        isSwiping = true
                                        snapAnimJob?.cancel()
                                        snapAnimJob = null
                                    } else if (absDy > touchSlop && absDy > absDx * 1.15f) {
                                        // Yield cleanly to vertically scrollable widgets or home pull-down
                                        break
                                    }
                                }

                                if (isHorizontalDrag) {
                                    change.consume()
                                    pagerState.dispatchRawDelta(-dx)
                                }
                            }
                        } finally {
                            if (isHorizontalDrag && !releasedCleanly) {
                                isSwiping = false
                                val nearestPage = (
                                    pagerState.currentPage + pagerState.currentPageOffsetFraction
                                ).roundToInt().coerceIn(0, (actualPageCount - 1).coerceAtLeast(0))
                                snapAnimJob?.cancel()
                                snapAnimJob = scope.launch {
                                    pagerState.animateScrollToPage(
                                        page = nearestPage,
                                        animationSpec = stackSnapSpec,
                                    )
                                }
                            }
                        }
                    }
                },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = false,
                beyondViewportPageCount = 1,
                pageSpacing = 12.dp,
                key = { pageIndex -> validWidgetIds.getOrNull(pageIndex) ?: pageIndex },
            ) { pageIndex ->
                val currentId = validWidgetIds.getOrNull(pageIndex) ?: return@HorizontalPager
                val providerInfo: AppWidgetProviderInfo? = remember(currentId) {
                    appWidgetManager.getAppWidgetInfo(currentId)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = abs(
                                (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                            ).coerceIn(0f, 1f)
                            val scale = 1f - 0.05f * pageOffset
                            scaleX = scale
                            scaleY = scale
                            alpha = 1f - 0.35f * pageOffset
                        },
                ) {
                    SingleWidgetView(
                        widgetId = currentId,
                        providerInfo = providerInfo,
                        slotSizeDp = slotSizeDp,
                        onSlotSizeChanged = onSlotSizeChanged,
                        reportedSizesDp = reportedSizesDp,
                        hapticsEnabled = hapticsEnabled,
                        onOpenMenu = onOpenMenu,
                        onAddWidget = onAddWidget,
                        app = app,
                        density = density,
                        isInStack = true,
                    )
                }
            }

            if (!isResizing) {
                WidgetDotsIndicator(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp),
                    pageCount = actualPageCount,
                    pagerState = pagerState,
                    contentColor = contentColor,
                    visible = showDots || editMode,
                    onSelectPage = { page ->
                        val target = page.coerceIn(0, (actualPageCount - 1).coerceAtLeast(0))
                        snapAnimJob?.cancel()
                        snapAnimJob = scope.launch {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = stackSnapSpec,
                            )
                        }
                    },
                )
            }

            if (isResizing) {
                ResizeOverlay(
                    liveHeightDp = liveHeightDp,
                    onLiveHeightChange = onLiveHeightChange,
                    onFinishResize = onFinishResize,
                    hapticsEnabled = hapticsEnabled,
                    view = view,
                    density = density,
                )
            }

            WidgetContextMenu(
                expanded = menuExpanded,
                onDismissRequest = onDismissMenu,
                offset = menuOffset,
                activeWidgetId = activeWidgetId,
                heightDp = heightDp,
                onStartResize = onStartResize,
                onEditLayout = onEditLayout,
                actions = actions,
            )
        }
    }
}

@Composable
private fun SingleWidgetView(
    widgetId: Int,
    providerInfo: AppWidgetProviderInfo?,
    slotSizeDp: Pair<Int, Int>,
    onSlotSizeChanged: (Pair<Int, Int>) -> Unit,
    reportedSizesDp: MutableMap<Int, Pair<Int, Int>>,
    hapticsEnabled: Boolean,
    onOpenMenu: (Int, DpOffset) -> Unit,
    onAddWidget: () -> Unit,
    app: ViagaraApp,
    density: Density,
    modifier: Modifier = Modifier,
    isInStack: Boolean = false,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (providerInfo != null) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { size ->
                        onSlotSizeChanged(with(density) { size.width.toDp().value.toInt() to size.height.toDp().value.toInt() })
                    },
                factory = { ctx ->
                    val hostView = runCatching {
                        app.widgetHost.createView(ctx, widgetId, providerInfo).apply {
                            setAppWidget(widgetId, providerInfo)
                            setPadding(0, 0, 0, 0)
                            if (providerInfo.provider.className == AgendaListWidgetProvider::class.java.name) {
                                post { AgendaListWidgetProvider.refreshWidget(ctx.applicationContext, widgetId) }
                            }
                        }
                    }.getOrNull()
                    LongPressFrameLayout(ctx).apply {
                        clipChildren = false
                        clipToPadding = false
                        insideHorizontalStack = isInStack
                        if (hostView != null) {
                            addView(
                                hostView,
                                android.widget.FrameLayout.LayoutParams(
                                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                        onLongPress = { x, y ->
                            HapticUtil.tick(this, hapticsEnabled)
                            onOpenMenu(widgetId, with(density) { DpOffset(x.toDp(), y.toDp()) })
                        }
                    }
                },
                update = { container ->
                    container.insideHorizontalStack = isInStack
                    val hostView = container.getChildAt(0) as? AppWidgetHostView
                    if (hostView != null && hostView.appWidgetId != widgetId) {
                        runCatching {
                            hostView.setPadding(0, 0, 0, 0)
                            hostView.setAppWidget(widgetId, providerInfo)
                        }
                    }
                    val (wDp, hDp) = slotSizeDp
                    if (hostView != null && wDp > 0 && hDp > 0 && reportedSizesDp[widgetId] != slotSizeDp) {
                        reportedSizesDp[widgetId] = slotSizeDp
                        val options = runCatching {
                            AppWidgetManager.getInstance(container.context).getAppWidgetOptions(widgetId)
                        }.getOrNull() ?: Bundle()
                        runCatching {
                            hostView.updateAppWidgetSize(options, wDp, hDp, wDp, hDp)
                        }
                    }
                    container.onLongPress = { x, y ->
                        HapticUtil.tick(container, hapticsEnabled)
                        onOpenMenu(widgetId, with(density) { DpOffset(x.toDp(), y.toDp()) })
                    }
                },
            )
        } else {
            val localView = LocalView.current
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            HapticUtil.tick(localView, hapticsEnabled)
                            onOpenMenu(widgetId, DpOffset.Zero)
                        },
                        onLongClick = {
                            HapticUtil.tick(localView, hapticsEnabled)
                            onOpenMenu(widgetId, DpOffset.Zero)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.widget_unavailable),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.widget_tap_to_remove),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ResizeOverlay(
    liveHeightDp: Float,
    onLiveHeightChange: (Float) -> Unit,
    onFinishResize: () -> Unit,
    hapticsEnabled: Boolean,
    view: View,
    density: Density,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.20f), RoundedCornerShape(16.dp)),
    ) {
        // Top drag handle
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
                .size(width = 44.dp, height = 12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.8f))
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        val deltaDp = with(density) { delta.toDp().value }
                        val newH = (liveHeightDp - deltaDp).coerceIn(70f, 800f)
                        if (newH.roundToInt() != liveHeightDp.roundToInt()) {
                            HapticUtil.tick(view, hapticsEnabled)
                        }
                        onLiveHeightChange(newH)
                    },
                    onDragStopped = { onFinishResize() },
                ),
        )

        // Center indicator badge with current height and done button
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black.copy(alpha = 0.75f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${liveHeightDp.roundToInt()} dp",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(8.dp))
            IconButton(
                onClick = onFinishResize,
                modifier = Modifier.size(24.dp),
                colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
            ) {
                Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.action_done), modifier = Modifier.size(18.dp))
            }
        }

        // Bottom drag handle
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 4.dp)
                .size(width = 44.dp, height = 12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.White.copy(alpha = 0.8f))
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta ->
                        val deltaDp = with(density) { delta.toDp().value }
                        val newH = (liveHeightDp + deltaDp).coerceIn(70f, 800f)
                        if (newH.roundToInt() != liveHeightDp.roundToInt()) {
                            HapticUtil.tick(view, hapticsEnabled)
                        }
                        onLiveHeightChange(newH)
                    },
                    onDragStopped = { onFinishResize() },
                ),
        )
    }
}

private data class WidgetMenuItem(
    val title: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val onClick: () -> Unit,
    val isDestructive: Boolean = false,
)

@Composable
private fun WidgetContextMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    offset: DpOffset,
    activeWidgetId: Int,
    heightDp: Int,
    onStartResize: () -> Unit,
    onEditLayout: () -> Unit,
    actions: WidgetSlotActions,
) {
    if (!expanded) return

    val view = LocalView.current
    DisposableEffect(view) {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dialogWindow != null) {
            dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val params = dialogWindow.attributes
            params.blurBehindRadius = 32
            dialogWindow.attributes = params
        }
        onDispose {}
    }

    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val appWidgetManager = remember { AppWidgetManager.getInstance(context) }
    val info = remember(activeWidgetId) {
        if (activeWidgetId > 0) runCatching { appWidgetManager.getAppWidgetInfo(activeWidgetId) }.getOrNull() else null
    }

    val widgetLabel = remember(info) {
        info?.loadLabel(context.packageManager) ?: context.getString(R.string.widget_title)
    }

    val items = remember(activeWidgetId, info) {
        val list = mutableListOf<WidgetMenuItem>()
        if (activeWidgetId > 0 && info != null) {
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.action_resize),
                    icon = Icons.Filled.OpenInFull,
                    onClick = onStartResize,
                )
            )
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.action_app_info),
                    icon = Icons.Filled.Info,
                    onClick = { actions.onAppInfo(activeWidgetId) },
                )
            )
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.action_edit_layout),
                    icon = Icons.Filled.Edit,
                    onClick = onEditLayout,
                )
            )
            if (info.configure != null) {
                list.add(
                    WidgetMenuItem(
                        title = context.getString(R.string.widget_change_settings),
                        icon = Icons.Filled.Tune,
                        onClick = { actions.onWidgetSettings(activeWidgetId) },
                    )
                )
            }
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.widget_add_custom),
                    icon = Icons.Filled.Add,
                    onClick = actions.onAddWidget,
                )
            )
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.action_remove),
                    icon = Icons.Filled.Delete,
                    onClick = { actions.onRemoveWidget(activeWidgetId) },
                    isDestructive = true,
                )
            )
        } else if (activeWidgetId > 0) {
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.action_remove),
                    icon = Icons.Filled.Delete,
                    onClick = { actions.onRemoveWidget(activeWidgetId) },
                    isDestructive = true,
                )
            )
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.widget_add_custom),
                    icon = Icons.Filled.Add,
                    onClick = actions.onAddWidget,
                )
            )
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.action_edit_layout),
                    icon = Icons.Filled.Edit,
                    onClick = onEditLayout,
                )
            )
        } else {
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.widget_add_custom),
                    icon = Icons.Filled.Add,
                    onClick = actions.onAddWidget,
                )
            )
            list.add(
                WidgetMenuItem(
                    title = context.getString(R.string.action_edit_layout),
                    icon = Icons.Filled.Edit,
                    onClick = onEditLayout,
                )
            )
        }
        list.add(
            WidgetMenuItem(
                title = context.getString(R.string.action_open_settings),
                icon = Icons.Filled.Settings,
                onClick = actions.onOpenSettings,
            )
        )
        list
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismissRequest,
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colorScheme.scrim.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismissRequest,
                ),
            contentAlignment = Alignment.Center,
        ) {
            GlassDialogContainer(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                cornerRadiusDp = 28.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Widgets,
                                contentDescription = null,
                                tint = colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = widgetLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Text(
                                text = stringResource(R.string.widget_title),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                maxLines = 1,
                                fontSize = 11.sp,
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = colorScheme.primary.copy(alpha = 0.20f))
                    Spacer(Modifier.height(10.dp))

                    // Menu items
                    items.forEach { item ->
                        val itemColor = if (item.isDestructive) colorScheme.error else colorScheme.onSurface
                        val iconColor = if (item.isDestructive) colorScheme.error else colorScheme.primary
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onDismissRequest()
                                    item.onClick()
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (item.isDestructive) colorScheme.errorContainer.copy(alpha = 0.35f)
                                        else colorScheme.primary.copy(alpha = 0.14f)
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = iconColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = item.title,
                                color = itemColor,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Legacy overload maintaining compatibility with single widgetId callers. */
@Composable
fun WidgetSlot(
    widgetId: Int,
    heightDp: Int,
    hapticsEnabled: Boolean,
    onEditLayout: () -> Unit,
    actions: WidgetSlotActions,
    modifier: Modifier = Modifier,
    editMode: Boolean = false,
    contentColor: Color = Color.White,
) {
    val ids = if (widgetId > 0) listOf(widgetId) else emptyList()
    WidgetSlot(
        widgetIds = ids,
        heightDp = heightDp,
        hapticsEnabled = hapticsEnabled,
        onEditLayout = onEditLayout,
        actions = actions,
        modifier = modifier,
        editMode = editMode,
        contentColor = contentColor,
    )
}

@Composable
private fun WidgetDotsIndicator(
    pageCount: Int,
    pagerState: PagerState,
    contentColor: Color,
    visible: Boolean,
    modifier: Modifier = Modifier,
    onSelectPage: (Int) -> Unit,
) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(250),
        label = "widgetDotsAlpha",
    )

    if (pageCount > 1 && alpha > 0.01f) {
        Surface(
            modifier = modifier
                .graphicsLayer { this.alpha = alpha },
            color = Color.Black.copy(alpha = 0.35f),
            shape = RoundedCornerShape(10.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val maxIndex = (pageCount - 1).coerceAtLeast(0).toFloat()
                val currentProgress = (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                    .coerceIn(0f, maxIndex)
                val activeColor = contentColor.copy(alpha = 0.95f)
                val inactiveColor = contentColor.copy(alpha = 0.35f)

                for (i in 0 until pageCount) {
                    val distance = abs(currentProgress - i).coerceIn(0f, 1f)
                    val activeFraction = 1f - distance

                    val dotWidth = androidx.compose.ui.unit.lerp(6.dp, 16.dp, activeFraction)
                    val dotHeight = 6.dp
                    val dotColor = androidx.compose.ui.graphics.lerp(inactiveColor, activeColor, activeFraction)

                    Box(
                        modifier = Modifier
                            .size(width = dotWidth, height = dotHeight)
                            .clip(RoundedCornerShape(3.dp))
                            .background(dotColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectPage(i) },
                            ),
                    )
                }
            }
        }
    }
}