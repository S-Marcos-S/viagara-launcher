// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import dev.viagaralauncher.R
import dev.viagaralauncher.ViagaraApp
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.Folder
import dev.viagaralauncher.data.PixelGridItem
import dev.viagaralauncher.data.PixelGridSize
import dev.viagaralauncher.data.PixelItemType
import dev.viagaralauncher.data.PixelLayoutEngine
import dev.viagaralauncher.media.NowPlayingWidget
import dev.viagaralauncher.notification.AppNotificationItem
import dev.viagaralauncher.root.AppRootInspector
import dev.viagaralauncher.root.ShizukuBridge
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.service.SystemUi
import dev.viagaralauncher.ui.applist.AppInspectionTarget
import dev.viagaralauncher.ui.applist.AppRootInspectorOverlay
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.common.AppMenuDialog
import dev.viagaralauncher.ui.common.AppMenuItem
import dev.viagaralauncher.ui.common.EditAppDialog
import dev.viagaralauncher.ui.common.LocalIconConfig
import dev.viagaralauncher.ui.common.toComposeShape
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface
import dev.viagaralauncher.util.AppUninstallManager
import dev.viagaralauncher.widget.LongPressFrameLayout
import dev.viagaralauncher.widget.NowPlayingAppWidgetProvider
import dev.viagaralauncher.widget.WidgetSlotActions
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

private sealed interface DragDropTarget {
    data object None : DragDropTarget
    data object RemoveZone : DragDropTarget
    data object UninstallZone : DragDropTarget
    data class Cell(
        val page: Int,
        val row: Int,
        val col: Int,
        val folderMergeTarget: PixelGridItem? = null,
        val canPlace: Boolean = true,
    ) : DragDropTarget
}

private data class PixelDragState(
    val item: PixelGridItem,
    val pointerInRoot: Offset,
    val startPointerInRoot: Offset,
    val isDraggingActive: Boolean,
    val isFromDrawer: Boolean = false,
    val isNativeWidget: Boolean = false,
    val widgetPreviewBitmap: ImageBitmap? = null,
    val widgetWidthPx: Float = 0f,
    val widgetHeightPx: Float = 0f,
    val grabOffsetFromCenterPx: Offset = Offset.Zero,
)

private fun captureViewBitmap(view: android.view.View): ImageBitmap? {
    if (view.width <= 0 || view.height <= 0) return null
    return runCatching {
        val bmp = android.graphics.Bitmap.createBitmap(
            view.width,
            view.height,
            android.graphics.Bitmap.Config.ARGB_8888,
        )
        val canvas = android.graphics.Canvas(bmp)
        view.draw(canvas)
        bmp.asImageBitmap()
    }.getOrNull()
}

internal enum class TileGestureOutcome {
    TAP,
    MOVED,
    LONG_PRESS,
}

internal suspend fun AwaitPointerEventScope.awaitLongPressOutcome(
    down: PointerInputChange,
    longPressTimeoutMillis: Long,
    touchSlop: Float,
    pass: PointerEventPass = PointerEventPass.Main,
    shouldCancel: () -> Boolean = { false },
): TileGestureOutcome {
    if (down.isConsumed || shouldCancel()) return TileGestureOutcome.MOVED
    var outcome = TileGestureOutcome.LONG_PRESS
    withTimeoutOrNull(longPressTimeoutMillis) {
        while (true) {
            val event = awaitPointerEvent(pass)
            if (shouldCancel() || event.changes.count { it.pressed } > 1) {
                outcome = TileGestureOutcome.MOVED
                return@withTimeoutOrNull
            }
            val change = event.changes.firstOrNull { it.id == down.id } ?: run {
                outcome = TileGestureOutcome.MOVED
                return@withTimeoutOrNull
            }
            if (change.isConsumed || (change.position - down.position).getDistance() > touchSlop) {
                outcome = TileGestureOutcome.MOVED
                return@withTimeoutOrNull
            }
            if (!change.pressed) {
                outcome = if (shouldCancel()) TileGestureOutcome.MOVED else TileGestureOutcome.TAP
                return@withTimeoutOrNull
            }
        }
    }
    return outcome
}

/**
 * Full Pixel Launcher workspace with multi-page horizontal grid, Pixel At a Glance header,
 * Android widgets placed directly on grid cells with 4-handle resizing and repositioning,
 * drag-and-drop across workspace/dock/pages, drag-to-merge folders, top Remove/Uninstall
 * zones, page indicator dots, Hotseat dock, bottom Pixel search bar, and swipe-up app drawer.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PixelHomeScreen(
    app: ViagaraApp,
    homeIntentTick: Int,
    gridSize: PixelGridSize,
    layoutItems: List<PixelGridItem>,
    appsByKey: Map<String, AppInfo>,
    folders: List<Folder>,
    favoriteKeys: Set<String>,
    hiddenApps: Set<String>,
    nameOverrides: Map<String, String>,
    notificationsByPackage: Map<String, List<AppNotificationItem>>,
    showAtAGlance: Boolean,
    showSearchBar: Boolean,
    showHomeLabels: Boolean,
    showDockLabels: Boolean,
    showSuggestedApps: Boolean,
    swipeDownShade: Boolean,
    nowPlayingEnabled: Boolean,
    showAppNotifications: Boolean,
    doubleTapToLock: Boolean,
    hapticsEnabled: Boolean,
    iconSizeDp: Int,
    dimWallpaperAlpha: Float,
    dimHomeAlpha: Float,
    contentColor: Color,
    appInspectorEnabled: Boolean,
    widgetActions: WidgetSlotActions,
    onUpdateLayout: (List<PixelGridItem>) -> Unit,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onDoubleTapLock: (Offset) -> Unit,
    onUpsertFolder: (Folder) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onUpsertFolderAndLayout: (Folder, List<PixelGridItem>) -> Unit = { folder, updated ->
        onUpsertFolder(folder)
        onUpdateLayout(updated)
    },
    onDeleteFolderAndLayout: (String, List<PixelGridItem>) -> Unit = { folderId, updated ->
        onDeleteFolder(folderId)
        onUpdateLayout(updated)
    },
    onRemoveWidget: (Int) -> Unit,
    onOpenAgenda: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHomeOptions: ((() -> Unit)?) -> Unit,
    onOpenNetworkMonitor: () -> Unit,
    onOpenWallpapers: () -> Unit,
    onToggleFavorite: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    onRenameApp: (AppInfo, String?) -> Unit,
    onChangeAppIcon: (AppInfo) -> Unit,
    extraEmptyPageRequested: Boolean = false,
    onConsumeExtraEmptyPage: () -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current
    val appWidgetManager = remember { AppWidgetManager.getInstance(context) }

    val shizukuStatus by ShizukuBridge.status.collectAsState()
    val processesAvailable = remember(shizukuStatus, appInspectorEnabled) {
        appInspectorEnabled && AppRootInspector.isPrivilegePossible(context)
    }

    val foldersById = remember(folders) { folders.associateBy { it.id } }

    var drawerVisible by remember { mutableStateOf(false) }
    val drawerClosedFraction = remember { Animatable(1f) }
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }

    fun snapDrawerByPx(deltaPx: Float) {
        val vh = viewportSize.height.toFloat().coerceAtLeast(1f)
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            drawerClosedFraction.snapTo((drawerClosedFraction.value + deltaPx / vh).coerceIn(0f, 1f))
        }
    }

    fun settleDrawer(open: Boolean, initialVelFraction: Float = 0f) {
        drawerVisible = open
        scope.launch {
            drawerClosedFraction.animateTo(
                targetValue = if (open) 0f else 1f,
                animationSpec = spring(
                    dampingRatio = if (open) 0.90f else 0.94f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                initialVelocity = initialVelFraction,
            )
        }
    }

    var activeFolderId by remember { mutableStateOf<String?>(null) }
    var menuForItem by remember { mutableStateOf<PixelGridItem?>(null) }
    var widgetMenuForItem by remember { mutableStateOf<PixelGridItem?>(null) }
    var editAppTarget by remember { mutableStateOf<AppInfo?>(null) }
    var inspectorTarget by remember { mutableStateOf<AppInspectionTarget?>(null) }

    var resizingWidgetId by remember { mutableStateOf<String?>(null) }
    var resizeActivityTick by remember { mutableIntStateOf(0) }
    var movingWidgetId by remember { mutableStateOf<String?>(null) }
    var isHoldingAnyTile by remember { mutableStateOf(false) }
    var dragState by remember { mutableStateOf<PixelDragState?>(null) }
    var showTrailingBlankPage by remember { mutableStateOf(false) }

    // Automatically hide widget resize borders after a short grace period of inactivity
    LaunchedEffect(resizingWidgetId, resizeActivityTick) {
        if (resizingWidgetId != null) {
            delay(4500L)
            resizingWidgetId = null
        }
    }

    // Bounds recorded in window coordinates for precise hit-testing during drag & drop
    var rootOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
    var workspaceBoundsInRoot by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var dockBoundsInRoot by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var removeZoneBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var uninstallZoneBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }

    val basePageCount = remember(layoutItems) {
        maxOf(1, PixelLayoutEngine.pageCount(layoutItems))
    }
    // Preserve newly populated trailing page while DataStore persists layoutItems asynchronously
    // so effectivePageCount never drops momentarily and snaps the pager back to the previous screen.
    var pendingMinPageCount by remember { mutableIntStateOf(1) }
    LaunchedEffect(basePageCount, pendingMinPageCount) {
        if (basePageCount >= pendingMinPageCount) {
            pendingMinPageCount = 1
        } else if (pendingMinPageCount > 1) {
            delay(600L)
            pendingMinPageCount = 1
        }
    }
    val effectivePageCount = remember(basePageCount, pendingMinPageCount, dragState, movingWidgetId, showTrailingBlankPage) {
        val committed = maxOf(basePageCount, pendingMinPageCount)
        if (dragState?.isDraggingActive == true || movingWidgetId != null || showTrailingBlankPage) {
            committed + 1
        } else {
            committed
        }
    }

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { effectivePageCount },
    )
    var autoFlipScrollJob by remember { mutableStateOf<Job?>(null) }
    var autoFlipTargetPage by remember { mutableStateOf<Int?>(null) }

    // Scroll to newly added blank page when requested via Home Options
    LaunchedEffect(extraEmptyPageRequested) {
        if (extraEmptyPageRequested) {
            showTrailingBlankPage = true
            val targetPage = maxOf(basePageCount, pendingMinPageCount)
            onConsumeExtraEmptyPage()
            scope.launch {
                delay(60L)
                pagerState.animateScrollToPage(targetPage)
            }
        }
    }

    // Clamp pager index if trailing page disappears
    LaunchedEffect(effectivePageCount) {
        val maxPage = (effectivePageCount - 1).coerceAtLeast(0)
        val activeTarget = autoFlipTargetPage ?: pagerState.currentPage
        if (activeTarget > maxPage || pagerState.currentPage > maxPage) {
            autoFlipScrollJob?.cancel()
            autoFlipTargetPage = null
            pagerState.animateScrollToPage(maxPage)
        }
    }

    // Pressing Home key closes drawer/popups/edit overlays and snaps smoothly to Page 0
    LaunchedEffect(homeIntentTick) {
        if (homeIntentTick > 0) {
            settleDrawer(false)
            activeFolderId = null
            menuForItem = null
            widgetMenuForItem = null
            resizingWidgetId = null
            movingWidgetId = null
            dragState = null
            showTrailingBlankPage = false
            pendingMinPageCount = 1
            autoFlipScrollJob?.cancel()
            autoFlipTargetPage = null
            if (pagerState.currentPage != 0) {
                pagerState.animateScrollToPage(0)
            }
        }
    }

    BackHandler(
        enabled = resizingWidgetId != null ||
            movingWidgetId != null ||
            activeFolderId != null ||
            pagerState.currentPage != 0,
    ) {
        when {
            resizingWidgetId != null -> resizingWidgetId = null
            movingWidgetId != null -> movingWidgetId = null
            activeFolderId != null -> activeFolderId = null
            pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
        }
    }

    // Auto-flip pager when dragging near left/right edge of screen.
    // Launching the scroll animation in the composition coroutine scope (rather than a LaunchedEffect
    // keyed on pagerState.currentPage or edgeFlipDir) prevents mid-scroll cancellation when
    // currentPage crosses the 50% threshold or when reaching the last page.
    val isDraggingActive = dragState?.isDraggingActive == true
    val edgeMarginPx = with(density) { 48.dp.toPx() }
    val localDragX = dragState?.let { it.pointerInRoot.x - rootOffsetInWindow.x } ?: -1f
    val activeWorkspacePage = (autoFlipTargetPage ?: pagerState.currentPage)
        .coerceIn(0, (effectivePageCount - 1).coerceAtLeast(0))
    val edgeFlipDir = when {
        !isDraggingActive || viewportSize.width <= 0 || localDragX < 0f -> 0
        localDragX <= edgeMarginPx && activeWorkspacePage > 0 -> -1
        localDragX >= viewportSize.width - edgeMarginPx && activeWorkspacePage < effectivePageCount - 1 -> 1
        else -> 0
    }
    val latestEdgeFlipDir by rememberUpdatedState(edgeFlipDir)
    val latestEffectivePageCount by rememberUpdatedState(effectivePageCount)
    val latestEdgeHaptics by rememberUpdatedState(hapticsEnabled)

    LaunchedEffect(isDraggingActive) {
        if (!isDraggingActive) {
            autoFlipScrollJob?.join()
            val maxPage = (latestEffectivePageCount - 1).coerceAtLeast(0)
            val settledTarget = pagerState.currentPage.coerceIn(0, maxPage)
            if (!pagerState.isScrollInProgress && abs(pagerState.currentPageOffsetFraction) > 0.001f) {
                pagerState.animateScrollToPage(
                    page = settledTarget,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            return@LaunchedEffect
        }
        var heldDir = 0
        var holdElapsedMs = 0L
        val tickMs = 30L
        while (true) {
            delay(tickMs)
            val dir = latestEdgeFlipDir
            if (dir == 0 || autoFlipScrollJob?.isActive == true) {
                heldDir = 0
                holdElapsedMs = 0L
                continue
            }
            if (dir != heldDir) {
                heldDir = dir
                holdElapsedMs = 0L
                continue
            }
            holdElapsedMs += tickMs
            if (holdElapsedMs >= 380L) {
                holdElapsedMs = 0L
                val maxPage = (latestEffectivePageCount - 1).coerceAtLeast(0)
                val basePage = pagerState.currentPage.coerceIn(0, maxPage)
                val targetPage = (basePage + dir).coerceIn(0, maxPage)
                if (targetPage != basePage) {
                    HapticUtil.tick(view, latestEdgeHaptics)
                    autoFlipTargetPage = targetPage
                    val job = scope.launch {
                        try {
                            pagerState.animateScrollToPage(
                                page = targetPage,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        } finally {
                            if (autoFlipTargetPage == targetPage) {
                                autoFlipTargetPage = null
                            }
                        }
                    }
                    autoFlipScrollJob = job
                    job.join()
                    delay(140L)
                }
            }
        }
    }

    // Evaluate current drop target from pointer position
    val currentDropTarget: DragDropTarget = remember(
        dragState,
        workspaceBoundsInRoot,
        dockBoundsInRoot,
        removeZoneBounds,
        uninstallZoneBounds,
        activeWorkspacePage,
        layoutItems,
        gridSize,
        showAtAGlance,
    ) {
        val state = dragState
        if (state == null || !state.isDraggingActive) {
            DragDropTarget.None
        } else {
            val pt = state.pointerInRoot
            when {
                removeZoneBounds != androidx.compose.ui.geometry.Rect.Zero && removeZoneBounds.contains(pt) ->
                    DragDropTarget.RemoveZone

                state.item.type == PixelItemType.APP &&
                    uninstallZoneBounds != androidx.compose.ui.geometry.Rect.Zero &&
                    uninstallZoneBounds.contains(pt) ->
                    DragDropTarget.UninstallZone

                state.item.type != PixelItemType.WIDGET &&
                    dockBoundsInRoot != androidx.compose.ui.geometry.Rect.Zero &&
                    dockBoundsInRoot.contains(pt) -> {
                    val colWidth = (dockBoundsInRoot.width / gridSize.cols).coerceAtLeast(1f)
                    val targetCol = ((pt.x - dockBoundsInRoot.left) / colWidth).toInt().coerceIn(0, gridSize.cols - 1)
                    val existing = PixelLayoutEngine.findItemAt(
                        items = layoutItems,
                        page = PixelLayoutEngine.DOCK_PAGE,
                        row = 0,
                        col = targetCol,
                        ignoreItemId = state.item.id,
                    )
                    val mergeTarget = existing?.takeIf {
                        state.item.type == PixelItemType.APP &&
                            (it.type == PixelItemType.FOLDER ||
                                (it.type == PixelItemType.APP && it.appKey != state.item.appKey))
                    }
                    DragDropTarget.Cell(
                        page = PixelLayoutEngine.DOCK_PAGE,
                        row = 0,
                        col = targetCol,
                        folderMergeTarget = mergeTarget,
                        canPlace = mergeTarget != null || existing == null,
                    )
                }

                workspaceBoundsInRoot != androidx.compose.ui.geometry.Rect.Zero &&
                    (pt.y in workspaceBoundsInRoot.top..workspaceBoundsInRoot.bottom ||
                        (state.item.type == PixelItemType.WIDGET && pt.y >= workspaceBoundsInRoot.top)) -> {
                    val page = activeWorkspacePage
                    val cellW = (workspaceBoundsInRoot.width / gridSize.cols).coerceAtLeast(1f)
                    val cellH = (workspaceBoundsInRoot.height / gridSize.rows).coerceAtLeast(1f)
                    val minRow = PixelLayoutEngine.reservedTopRows(page, showAtAGlance)
                    val maxSpanY = (gridSize.rows - minRow).coerceAtLeast(1)
                    val effSpanX = state.item.spanX.coerceIn(1, gridSize.cols)
                    val effSpanY = state.item.spanY.coerceIn(1, maxSpanY)
                    val maxCol = (gridSize.cols - effSpanX).coerceAtLeast(0)
                    val maxRow = (gridSize.rows - effSpanY).coerceAtLeast(minRow)

                    val centerInRoot = pt - state.grabOffsetFromCenterPx
                    val maxRight = (workspaceBoundsInRoot.right - 1f).coerceAtLeast(workspaceBoundsInRoot.left)
                    val maxBottom = (workspaceBoundsInRoot.bottom - 1f).coerceAtLeast(workspaceBoundsInRoot.top)
                    val clampedX = centerInRoot.x.coerceIn(workspaceBoundsInRoot.left, maxRight)
                    val clampedY = centerInRoot.y.coerceIn(workspaceBoundsInRoot.top, maxBottom)

                    val col = if (effSpanX > 1) {
                        (((clampedX - workspaceBoundsInRoot.left) / cellW) - (effSpanX * 0.5f))
                            .roundToInt()
                            .coerceIn(0, maxCol)
                    } else {
                        ((clampedX - workspaceBoundsInRoot.left) / cellW).toInt().coerceIn(0, maxCol)
                    }
                    val row = if (effSpanY > 1) {
                        (((clampedY - workspaceBoundsInRoot.top) / cellH) - (effSpanY * 0.5f))
                            .roundToInt()
                            .coerceIn(minRow, maxRow)
                    } else {
                        ((clampedY - workspaceBoundsInRoot.top) / cellH).toInt().coerceIn(minRow, maxRow)
                    }

                    val hoveredCol = ((clampedX - workspaceBoundsInRoot.left) / cellW).toInt().coerceIn(0, gridSize.cols - 1)
                    val hoveredRow = ((clampedY - workspaceBoundsInRoot.top) / cellH).toInt().coerceIn(minRow, gridSize.rows - 1)
                    val existing = PixelLayoutEngine.findItemAt(
                        items = layoutItems,
                        page = page,
                        row = hoveredRow,
                        col = hoveredCol,
                        ignoreItemId = state.item.id,
                    )
                    val mergeTarget = existing?.takeIf {
                        state.item.type == PixelItemType.APP &&
                            (it.type == PixelItemType.FOLDER ||
                                (it.type == PixelItemType.APP && it.appKey != state.item.appKey))
                    }
                    val canPlace = if (mergeTarget != null) {
                        true
                    } else {
                        PixelLayoutEngine.canPlaceItem(
                            items = layoutItems,
                            page = page,
                            row = row,
                            col = col,
                            spanX = effSpanX,
                            spanY = effSpanY,
                            cols = gridSize.cols,
                            rows = gridSize.rows,
                            atAGlanceEnabled = showAtAGlance,
                            ignoreItemId = state.item.id,
                        )
                    }
                    DragDropTarget.Cell(
                        page = page,
                        row = if (mergeTarget != null) mergeTarget.row else row,
                        col = if (mergeTarget != null) mergeTarget.col else col,
                        folderMergeTarget = mergeTarget,
                        canPlace = canPlace,
                    )
                }

                else -> DragDropTarget.None
            }
        }
    }

    val currentLayout by rememberUpdatedState(layoutItems)
    val currentFolders by rememberUpdatedState(foldersById)
    val currentGridSize by rememberUpdatedState(gridSize)
    val currentShowAtAGlance by rememberUpdatedState(showAtAGlance)
    val currentAppsByKey by rememberUpdatedState(appsByKey)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestDragState by rememberUpdatedState(dragState)
    val latestDropTarget by rememberUpdatedState(currentDropTarget)
    val latestRootOffsetInWindow by rememberUpdatedState(rootOffsetInWindow)

    fun commitDrop(dragged: PixelGridItem, fromDrawer: Boolean, target: DragDropTarget) {
        when (target) {
            is DragDropTarget.RemoveZone -> {
                if (!fromDrawer) {
                    val updated = currentLayout.filterNot {
                        it.id == dragged.id ||
                            (dragged.type == PixelItemType.WIDGET && dragged.widgetId > 0 && it.widgetId == dragged.widgetId)
                    }
                    onUpdateLayout(updated)
                    if (dragged.type == PixelItemType.WIDGET && dragged.widgetId > 0) {
                        onRemoveWidget(dragged.widgetId)
                    }
                }
            }

            is DragDropTarget.UninstallZone -> {
                dragged.appKey?.let { key ->
                    currentAppsByKey[key]?.let { AppUninstallManager.uninstallStandard(context, it.packageName) }
                }
            }

            is DragDropTarget.Cell -> {
                val mergeTarget = target.folderMergeTarget
                if (mergeTarget != null && dragged.type == PixelItemType.APP && dragged.appKey != null) {
                    val sourceId = if (fromDrawer) null else dragged.id
                    when (mergeTarget.type) {
                        PixelItemType.APP -> {
                            val newFolderId = "px_${UUID.randomUUID().toString().take(8)}"
                            val merged = PixelLayoutEngine.mergeAppsIntoFolder(
                                items = currentLayout,
                                draggedItemId = sourceId,
                                draggedAppKey = dragged.appKey,
                                targetItemId = mergeTarget.id,
                                newFolderId = newFolderId,
                            ) ?: return
                            val newFolder = Folder(
                                id = newFolderId,
                                name = context.getString(R.string.pixel_folder_default_name),
                                apps = merged.first,
                            )
                            HapticUtil.tick(view, currentHapticsEnabled)
                            onUpsertFolderAndLayout(newFolder, merged.second)
                        }

                        PixelItemType.FOLDER -> {
                            val folder = mergeTarget.folderId?.let { currentFolders[it] } ?: return
                            val (updatedFolder, updatedLayout) = PixelLayoutEngine.addAppToFolderLayout(
                                items = currentLayout,
                                draggedItemId = sourceId,
                                draggedAppKey = dragged.appKey,
                                folder = folder,
                            )
                            HapticUtil.tick(view, currentHapticsEnabled)
                            onUpsertFolderAndLayout(updatedFolder, updatedLayout)
                        }

                        PixelItemType.WIDGET -> Unit
                    }
                } else if (target.canPlace) {
                    if (fromDrawer && dragged.appKey != null) {
                        val placed = PixelLayoutEngine.placeAppAt(
                            items = currentLayout,
                            appKey = dragged.appKey,
                            targetPage = target.page,
                            targetRow = target.row,
                            targetCol = target.col,
                            cols = currentGridSize.cols,
                            rows = currentGridSize.rows,
                            atAGlanceEnabled = currentShowAtAGlance,
                        )
                        if (placed != null) {
                            if (target.page >= 0) {
                                pendingMinPageCount = maxOf(pendingMinPageCount, target.page + 1)
                            }
                            HapticUtil.tick(view, currentHapticsEnabled)
                            onUpdateLayout(placed)
                        }
                    } else {
                        val moved = PixelLayoutEngine.moveItem(
                            items = currentLayout,
                            itemId = dragged.id,
                            targetPage = target.page,
                            targetRow = target.row,
                            targetCol = target.col,
                            cols = currentGridSize.cols,
                            rows = currentGridSize.rows,
                            atAGlanceEnabled = currentShowAtAGlance,
                        )
                        if (moved != null) {
                            if (target.page >= 0) {
                                pendingMinPageCount = maxOf(pendingMinPageCount, target.page + 1)
                            }
                            onUpdateLayout(moved)
                            if (dragged.type == PixelItemType.WIDGET) {
                                resizingWidgetId = dragged.id
                                resizeActivityTick++
                            }
                        }
                    }
                } else if (dragged.type == PixelItemType.WIDGET) {
                    resizingWidgetId = dragged.id
                    resizeActivityTick++
                }
            }

            DragDropTarget.None -> Unit
        }
        showTrailingBlankPage = false
    }

    fun finishActiveDrag() {
        val active = latestDragState
        val dropTarget = latestDropTarget
        if (active != null) {
            commitDrop(active.item, active.isFromDrawer, dropTarget)
        } else {
            showTrailingBlankPage = false
        }
        dragState = null
    }

    fun dissolveFolderOnHome(folder: Folder) {
        val snapshot = currentLayout
        val folderItem = snapshot.find { it.folderId == folder.id }
        var updated = snapshot.filterNot { it.folderId == folder.id }
        if (folderItem != null && folder.apps.isNotEmpty()) {
            updated = updated + folderItem.copy(
                type = PixelItemType.APP,
                appKey = folder.apps.first(),
                folderId = null,
            )
            folder.apps.drop(1).forEach { extraKey ->
                updated = PixelLayoutEngine.addAppToWorkspace(
                    items = updated,
                    appKey = extraKey,
                    cols = currentGridSize.cols,
                    rows = currentGridSize.rows,
                    atAGlanceEnabled = currentShowAtAGlance,
                    preferredPage = maxOf(0, folderItem.page),
                )
            }
        }
        onDeleteFolderAndLayout(folder.id, updated)
        if (activeFolderId == folder.id) activeFolderId = null
    }

    val swipeTriggerPx = with(density) { 80.dp.toPx() }
    val statusTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
            .onGloballyPositioned { rootOffsetInWindow = it.positionInWindow() }
            // Track Compose-originated drags at root level so closing the drawer or flipping across pages never drops the gesture
            .pointerInput(Unit) {
                awaitEachGesture {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val active = latestDragState
                        if (active == null || !active.isDraggingActive || active.isNativeWidget) {
                            if (event.changes.none { it.pressed }) break
                            continue
                        }
                        val pressedChange = event.changes.firstOrNull { it.pressed }
                        if (pressedChange != null) {
                            event.changes.forEach { it.consume() }
                            dragState = active.copy(
                                pointerInRoot = latestRootOffsetInWindow + pressedChange.position,
                            )
                        } else {
                            event.changes.lastOrNull()?.let { last ->
                                dragState = active.copy(
                                    pointerInRoot = latestRootOffsetInWindow + last.position,
                                )
                            }
                            event.changes.forEach { it.consume() }
                            finishActiveDrag()
                            break
                        }
                    }
                }
            }
            // Unconsumed vertical swipe gestures on home background (open Drawer / expand Notification Shade)
            .pointerInput(drawerVisible, swipeDownShade, resizingWidgetId, dragState?.isDraggingActive) {
                if (drawerVisible || resizingWidgetId != null || dragState?.isDraggingActive == true) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker().apply {
                        addPointerInputChange(down)
                    }
                    var totalDx = 0f
                    var totalDy = 0f
                    var trackingUp = false
                    var shadeTriggered = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (trackingUp) {
                                val vh = viewportSize.height.toFloat().coerceAtLeast(1f)
                                val vy = velocityTracker.calculateVelocity().y
                                val velFrac = vy / vh
                                val shouldOpen = when {
                                    vy > 550f -> false
                                    vy < -550f -> true
                                    else -> drawerClosedFraction.value < 0.78f
                                }
                                settleDrawer(shouldOpen, velFrac)
                            }
                            break
                        }
                        if (change.isConsumed) {
                            if (trackingUp) {
                                settleDrawer(false)
                                trackingUp = false
                            }
                            continue
                        }
                        val delta = change.position - change.previousPosition
                        totalDx += delta.x
                        totalDy += delta.y

                        if (!trackingUp && abs(totalDy) > viewConfig.touchSlop && abs(totalDy) > abs(totalDx) * 1.25f) {
                            if (totalDy < 0f) {
                                trackingUp = true
                            } else if (totalDy > swipeTriggerPx && swipeDownShade && !shadeTriggered) {
                                shadeTriggered = true
                                change.consume()
                                HapticUtil.tick(view, hapticsEnabled)
                                SystemUi.expandNotificationShade(context)
                            }
                        }

                        if (trackingUp) {
                            velocityTracker.addPointerInputChange(change)
                            change.consume()
                            snapDrawerByPx(delta.y)
                        }
                    }
                }
            },
    ) {
        // Keep workspace composed underneath drawer so AppWidgetHostViews never lose layout
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = drawerClosedFraction.value.coerceIn(0f, 1f) }
                .then(
                    if (drawerVisible) {
                        Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                    if (event.changes.none { it.pressed }) break
                                }
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (dimHomeAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dimHomeAlpha)),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = statusTopPadding + 8.dp, bottom = navBottomPadding + 6.dp),
            ) {
                // Multi-page Workspace Pager
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .onGloballyPositioned { workspaceBoundsInRoot = it.boundsInWindow() },
                ) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        userScrollEnabled = dragState?.isDraggingActive != true,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        val pageItems = remember(layoutItems, pageIndex) {
                            layoutItems.filter { it.page == pageIndex }
                        }

                        BoxWithConstraints(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            // Empty-space background layer (sibling beneath pageItems so child long-presses never fire Home Options)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .combinedClickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {
                                            if (resizingWidgetId != null) resizingWidgetId = null
                                            else if (movingWidgetId != null) movingWidgetId = null
                                        },
                                        onDoubleClick = {
                                            if (doubleTapToLock) {
                                                onDoubleTapLock(
                                                    Offset(
                                                        viewportSize.width * 0.5f,
                                                        viewportSize.height * 0.5f,
                                                    ),
                                                )
                                            }
                                        },
                                        onLongClick = {
                                            if (!isHoldingAnyTile &&
                                                dragState?.isDraggingActive != true &&
                                                resizingWidgetId == null &&
                                                movingWidgetId == null
                                            ) {
                                                HapticUtil.tick(view, hapticsEnabled)
                                                val removeAction: (() -> Unit)? = if (effectivePageCount > 1) {
                                                    {
                                                        if (pageIndex >= basePageCount) {
                                                            showTrailingBlankPage = false
                                                        } else {
                                                            layoutItems
                                                                .filter { it.page == pageIndex && it.type == PixelItemType.WIDGET && it.widgetId > 0 }
                                                                .forEach { onRemoveWidget(it.widgetId) }
                                                            onUpdateLayout(PixelLayoutEngine.removePage(layoutItems, pageIndex))
                                                            showTrailingBlankPage = false
                                                        }
                                                    }
                                                } else {
                                                    null
                                                }
                                                onOpenHomeOptions(removeAction)
                                            }
                                        },
                                    ),
                            )
                            val pageWidthPx = constraints.maxWidth.toFloat()
                            val pageHeightPx = constraints.maxHeight.toFloat()
                            val cellW = (pageWidthPx / gridSize.cols).coerceAtLeast(1f)
                            val cellH = (pageHeightPx / gridSize.rows).coerceAtLeast(1f)
                            // Drag target cell highlight OR Widget Move placement grid
                            if (dragState?.isDraggingActive == true) {
                                val target = currentDropTarget
                                if (target is DragDropTarget.Cell && target.page == pageIndex) {
                                    val dragged = dragState!!.item
                                    val highlightX = (target.col * cellW).roundToInt()
                                    val highlightY = (target.row * cellH).roundToInt()
                                    val highlightW = with(density) {
                                        ((if (target.folderMergeTarget != null) 1 else dragged.spanX) * cellW).toDp()
                                    }
                                    val highlightH = with(density) {
                                        ((if (target.folderMergeTarget != null) 1 else dragged.spanY) * cellH).toDp()
                                    }
                                    val boxColor = when {
                                        target.folderMergeTarget != null -> colorScheme.primary.copy(alpha = 0.28f)
                                        target.canPlace -> Color.White.copy(alpha = 0.22f)
                                        else -> colorScheme.error.copy(alpha = 0.28f)
                                    }
                                    val borderColor = when {
                                        target.folderMergeTarget != null -> colorScheme.primary
                                        target.canPlace -> Color.White.copy(alpha = 0.7f)
                                        else -> colorScheme.error
                                    }
                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(highlightX, highlightY) }
                                            .size(highlightW, highlightH)
                                            .padding(4.dp)
                                            .clip(
                                                if (target.folderMergeTarget != null) CircleShape
                                                else RoundedCornerShape(18.dp),
                                            )
                                            .background(boxColor)
                                            .border(
                                                width = 1.5.dp,
                                                color = borderColor,
                                                shape = if (target.folderMergeTarget != null) CircleShape
                                                else RoundedCornerShape(18.dp),
                                            ),
                                    )
                                }
                            }

                            // Pixel At a Glance Header anchored on Page 0, Row 0
                            if (pageIndex == 0 && showAtAGlance && pageWidthPx > 0f && pageHeightPx > 0f) {
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(0, 0) }
                                        .size(
                                            width = with(density) { pageWidthPx.toDp() },
                                            height = with(density) { cellH.toDp() },
                                        )
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    PixelAtAGlance(
                                        contentColor = contentColor,
                                        nowPlayingEnabled = nowPlayingEnabled,
                                        onOpenAgenda = onOpenAgenda,
                                    )
                                }
                            }

                            // Grid Items on this workspace page (defer until real page bounds exist)
                            if (pageWidthPx > 0f && pageHeightPx > 0f) {
                            pageItems.forEach { item ->
                                key(item.id) {
                                    val xPx = (item.col * cellW).roundToInt()
                                    val yPx = (item.row * cellH).roundToInt()
                                    val wDp = with(density) { (item.spanX * cellW).toDp() }
                                    val hDp = with(density) { (item.spanY * cellH).toDp() }
                                    val isBeingDragged = dragState?.isDraggingActive == true && dragState?.item?.id == item.id
                                    val isBeingMovedByTap = movingWidgetId == item.id
                                    val isDropMergeTarget = (currentDropTarget as? DragDropTarget.Cell)
                                        ?.folderMergeTarget?.id == item.id

                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(xPx, yPx) }
                                            .size(wDp, hDp)
                                            .graphicsLayer {
                                                alpha = when {
                                                    isBeingDragged -> 0f
                                                    isBeingMovedByTap -> 0.25f
                                                    else -> 1f
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when (item.type) {
                                            PixelItemType.APP -> {
                                                val appInfo = item.appKey?.let { appsByKey[it] }
                                                if (appInfo != null) {
                                                    PixelGridAppTile(
                                                        item = item,
                                                        appInfo = appInfo,
                                                        displayName = nameOverrides[appInfo.key] ?: appInfo.label,
                                                        iconSizeDp = iconSizeDp,
                                                        showLabel = showHomeLabels,
                                                        labelColor = contentColor,
                                                        hasNotification = showAppNotifications &&
                                                            !notificationsByPackage[appInfo.packageName].isNullOrEmpty(),
                                                        isDropTarget = isDropMergeTarget,
                                                        hapticsEnabled = hapticsEnabled,
                                                        onHoldingAnyChanged = { isHoldingAnyTile = it },
                                                        onLaunch = { bounds -> onLaunch(appInfo, bounds) },
                                                        onDragStarted = { rootPt ->
                                                            isHoldingAnyTile = false
                                                            dragState = PixelDragState(item, rootPt, rootPt, true)
                                                        },
                                                        onDragEnded = { finishActiveDrag() },
                                                        onLongPressMenu = {
                                                            isHoldingAnyTile = false
                                                            dragState = null
                                                            menuForItem = item
                                                        },
                                                    )
                                                }
                                            }

                                            PixelItemType.FOLDER -> {
                                                val folder = item.folderId?.let { foldersById[it] }
                                                if (folder != null) {
                                                    val hasNotif = showAppNotifications && folder.apps.any { key ->
                                                        val pkg = appsByKey[key]?.packageName ?: return@any false
                                                        !notificationsByPackage[pkg].isNullOrEmpty()
                                                    }
                                                    PixelGridFolderTile(
                                                        item = item,
                                                        folder = folder,
                                                        appsByKey = appsByKey,
                                                        iconSizeDp = iconSizeDp,
                                                        showLabel = showHomeLabels,
                                                        labelColor = contentColor,
                                                        hasNotification = hasNotif,
                                                        isDropTarget = isDropMergeTarget,
                                                        hapticsEnabled = hapticsEnabled,
                                                        onHoldingAnyChanged = { isHoldingAnyTile = it },
                                                        onOpenFolder = { activeFolderId = folder.id },
                                                        onDragStarted = { rootPt ->
                                                            isHoldingAnyTile = false
                                                            dragState = PixelDragState(item, rootPt, rootPt, true)
                                                        },
                                                        onDragEnded = { finishActiveDrag() },
                                                        onLongPressMenu = {
                                                            isHoldingAnyTile = false
                                                            dragState = null
                                                            menuForItem = item
                                                        },
                                                    )
                                                }
                                            }

                                            PixelItemType.WIDGET -> {
                                                PixelGridWidgetCell(
                                                    item = item,
                                                    app = app,
                                                    appWidgetManager = appWidgetManager,
                                                    hapticsEnabled = hapticsEnabled,
                                                    isResizing = resizingWidgetId == item.id,
                                                    iconSizeDp = iconSizeDp,
                                                    contentColor = contentColor,
                                                    targetWidthDp = ((wDp.value - 8f).toInt()).coerceAtLeast(1),
                                                    targetHeightDp = ((hDp.value - 8f).toInt()).coerceAtLeast(1),
                                                    cellW = cellW,
                                                    cellH = cellH,
                                                    onHoldingChanged = { isHoldingAnyTile = it },
                                                    onLongPressMenu = {
                                                        isHoldingAnyTile = false
                                                        widgetMenuForItem = item
                                                    },
                                                    onDragStarted = { rootPt, isNativeWidget, previewBitmap, widthPx, heightPx, grabOffsetFromCenter ->
                                                        isHoldingAnyTile = false
                                                        resizingWidgetId = null
                                                        dragState = PixelDragState(
                                                            item = item,
                                                            pointerInRoot = rootPt,
                                                            startPointerInRoot = rootPt,
                                                            isDraggingActive = true,
                                                            isNativeWidget = isNativeWidget,
                                                            widgetPreviewBitmap = previewBitmap,
                                                            widgetWidthPx = widthPx,
                                                            widgetHeightPx = heightPx,
                                                            grabOffsetFromCenterPx = grabOffsetFromCenter,
                                                        )
                                                    },
                                                    onDragMoved = { rootPt ->
                                                        dragState = dragState?.copy(pointerInRoot = rootPt)
                                                    },
                                                    onDragEnded = { finishActiveDrag() },
                                                    onWidgetDragCancelHandOff = {
                                                        dragState = dragState?.copy(isNativeWidget = false)
                                                    },
                                                    onResizeStep = { dCol, dRow, dSpanX, dSpanY ->
                                                        resizeActivityTick++
                                                        val resized = PixelLayoutEngine.resizeWidget(
                                                            items = layoutItems,
                                                            itemId = item.id,
                                                            newCol = item.col + dCol,
                                                            newRow = item.row + dRow,
                                                            newSpanX = item.spanX + dSpanX,
                                                            newSpanY = item.spanY + dSpanY,
                                                            cols = gridSize.cols,
                                                            rows = gridSize.rows,
                                                            atAGlanceEnabled = showAtAGlance,
                                                        )
                                                        if (resized != null) {
                                                            HapticUtil.tick(view, hapticsEnabled)
                                                            onUpdateLayout(resized)
                                                        }
                                                    },
                                                    onResizeInteraction = { resizeActivityTick++ },
                                                    onFinishResize = { resizingWidgetId = null },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            }

                            // Widget Move placement grid rendered ON TOP of items so large widgets never block target cells
                            if (movingWidgetId != null && pageWidthPx > 0f && pageHeightPx > 0f) {
                                val movingItem = layoutItems.find { it.id == movingWidgetId }
                                if (movingItem != null) {
                                    val minRow = PixelLayoutEngine.reservedTopRows(pageIndex, showAtAGlance)
                                    val maxSpanY = (gridSize.rows - minRow).coerceAtLeast(1)
                                    val effSpanX = movingItem.spanX.coerceIn(1, gridSize.cols)
                                    val effSpanY = movingItem.spanY.coerceIn(1, maxSpanY)
                                    val maxCol = (gridSize.cols - effSpanX).coerceAtLeast(0)
                                    val maxRow = (gridSize.rows - effSpanY).coerceAtLeast(minRow)
                                    for (r in minRow until gridSize.rows) {
                                        for (c in 0 until gridSize.cols) {
                                            val directValid = PixelLayoutEngine.canPlaceItem(
                                                items = layoutItems,
                                                page = pageIndex,
                                                row = r,
                                                col = c,
                                                spanX = effSpanX,
                                                spanY = effSpanY,
                                                cols = gridSize.cols,
                                                rows = gridSize.rows,
                                                atAGlanceEnabled = showAtAGlance,
                                                ignoreItemId = movingItem.id,
                                            )
                                            val fallbackRow = (r - effSpanY / 2).coerceIn(minRow, maxRow)
                                            val fallbackCol = (c - effSpanX / 2).coerceIn(0, maxCol)
                                            val resolvedAnchor = when {
                                                directValid -> r to c
                                                (effSpanX > 1 || effSpanY > 1) && PixelLayoutEngine.canPlaceItem(
                                                    items = layoutItems,
                                                    page = pageIndex,
                                                    row = fallbackRow,
                                                    col = fallbackCol,
                                                    spanX = effSpanX,
                                                    spanY = effSpanY,
                                                    cols = gridSize.cols,
                                                    rows = gridSize.rows,
                                                    atAGlanceEnabled = showAtAGlance,
                                                    ignoreItemId = movingItem.id,
                                                ) -> fallbackRow to fallbackCol
                                                else -> null
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .zIndex(12f)
                                                    .offset {
                                                        IntOffset((c * cellW).roundToInt(), (r * cellH).roundToInt())
                                                    }
                                                    .size(
                                                        with(density) { cellW.toDp() },
                                                        with(density) { cellH.toDp() },
                                                    )
                                                    .padding(4.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        when {
                                                            directValid -> colorScheme.primary.copy(alpha = 0.24f)
                                                            resolvedAnchor != null -> colorScheme.primary.copy(alpha = 0.12f)
                                                            else -> Color.White.copy(alpha = 0.04f)
                                                        },
                                                    )
                                                    .border(
                                                        width = if (directValid) 1.5.dp else 1.dp,
                                                        color = when {
                                                            directValid -> colorScheme.primary.copy(alpha = 0.8f)
                                                            resolvedAnchor != null -> colorScheme.primary.copy(alpha = 0.4f)
                                                            else -> Color.White.copy(alpha = 0.1f)
                                                        },
                                                        shape = RoundedCornerShape(12.dp),
                                                    )
                                                    .then(
                                                        if (resolvedAnchor != null) {
                                                            Modifier.clickable {
                                                                val moved = PixelLayoutEngine.moveItem(
                                                                    items = layoutItems,
                                                                    itemId = movingItem.id,
                                                                    targetPage = pageIndex,
                                                                    targetRow = resolvedAnchor.first,
                                                                    targetCol = resolvedAnchor.second,
                                                                    cols = gridSize.cols,
                                                                    rows = gridSize.rows,
                                                                    atAGlanceEnabled = showAtAGlance,
                                                                )
                                                                if (moved != null) {
                                                                    pendingMinPageCount = maxOf(pendingMinPageCount, pageIndex + 1)
                                                                    onUpdateLayout(moved)
                                                                }
                                                                movingWidgetId = null
                                                                showTrailingBlankPage = false
                                                            }
                                                        } else {
                                                            Modifier
                                                        },
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Page Indicator Dots
                if (effectivePageCount > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(effectivePageCount) { idx ->
                            val isSelected = pagerState.currentPage == idx
                            val isTrailingEmpty = idx >= basePageCount
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(if (isSelected) 8.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isSelected -> contentColor
                                            isTrailingEmpty -> contentColor.copy(alpha = 0.22f)
                                            else -> contentColor.copy(alpha = 0.42f)
                                        },
                                    )
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    },
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Hotseat Dock (Page == -1)
                val dockItems = remember(layoutItems) {
                    layoutItems.filter { it.page == PixelLayoutEngine.DOCK_PAGE }
                }
                val dockHeightDp = maxOf(
                    if (showDockLabels) 88 else 72,
                    iconSizeDp.coerceIn(36, 96) + if (showDockLabels) 28 else 16,
                ).dp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dockHeightDp)
                        .padding(horizontal = 12.dp)
                        .onGloballyPositioned { dockBoundsInRoot = it.boundsInWindow() },
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (colIndex in 0 until gridSize.cols) {
                            val item = dockItems.firstOrNull { it.col == colIndex }
                            val isDropTargetCell = (currentDropTarget as? DragDropTarget.Cell)
                                ?.let { it.page == PixelLayoutEngine.DOCK_PAGE && it.col == colIndex } == true
                            val isMerge = (currentDropTarget as? DragDropTarget.Cell)?.folderMergeTarget != null && isDropTargetCell

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .then(
                                        if (isDropTargetCell) {
                                            Modifier
                                                .padding(4.dp)
                                                .clip(if (isMerge) CircleShape else RoundedCornerShape(18.dp))
                                                .background(
                                                    if (isMerge) colorScheme.primary.copy(alpha = 0.28f)
                                                    else Color.White.copy(alpha = 0.22f),
                                                )
                                                .border(
                                                    1.5.dp,
                                                    if (isMerge) colorScheme.primary else Color.White.copy(alpha = 0.7f),
                                                    if (isMerge) CircleShape else RoundedCornerShape(18.dp),
                                                )
                                        } else {
                                            Modifier
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item != null) {
                                    key(item.id) {
                                        val isBeingDragged = dragState?.isDraggingActive == true && dragState?.item?.id == item.id
                                        Box(
                                            modifier = Modifier.graphicsLayer { alpha = if (isBeingDragged) 0f else 1f },
                                        ) {
                                            when (item.type) {
                                                PixelItemType.APP -> {
                                                    val appInfo = item.appKey?.let { appsByKey[it] }
                                                    if (appInfo != null) {
                                                        PixelGridAppTile(
                                                            item = item,
                                                            appInfo = appInfo,
                                                            displayName = nameOverrides[appInfo.key] ?: appInfo.label,
                                                            iconSizeDp = iconSizeDp,
                                                            showLabel = showDockLabels,
                                                            labelColor = contentColor,
                                                            hasNotification = showAppNotifications &&
                                                                !notificationsByPackage[appInfo.packageName].isNullOrEmpty(),
                                                            isDropTarget = isMerge,
                                                            hapticsEnabled = hapticsEnabled,
                                                            onHoldingAnyChanged = { isHoldingAnyTile = it },
                                                            onLaunch = { bounds -> onLaunch(appInfo, bounds) },
                                                            onDragStarted = { rootPt ->
                                                                isHoldingAnyTile = false
                                                                dragState = PixelDragState(item, rootPt, rootPt, true)
                                                            },
                                                            onDragEnded = { finishActiveDrag() },
                                                            onLongPressMenu = {
                                                                isHoldingAnyTile = false
                                                                dragState = null
                                                                menuForItem = item
                                                            },
                                                        )
                                                    }
                                                }

                                                PixelItemType.FOLDER -> {
                                                    val folder = item.folderId?.let { foldersById[it] }
                                                    if (folder != null) {
                                                        val hasNotif = showAppNotifications && folder.apps.any { key ->
                                                            val pkg = appsByKey[key]?.packageName ?: return@any false
                                                            !notificationsByPackage[pkg].isNullOrEmpty()
                                                        }
                                                        PixelGridFolderTile(
                                                            item = item,
                                                            folder = folder,
                                                            appsByKey = appsByKey,
                                                            iconSizeDp = iconSizeDp,
                                                            showLabel = showDockLabels,
                                                            labelColor = contentColor,
                                                            hasNotification = hasNotif,
                                                            isDropTarget = isMerge,
                                                            hapticsEnabled = hapticsEnabled,
                                                            onHoldingAnyChanged = { isHoldingAnyTile = it },
                                                            onOpenFolder = { activeFolderId = folder.id },
                                                            onDragStarted = { rootPt ->
                                                                isHoldingAnyTile = false
                                                                dragState = PixelDragState(item, rootPt, rootPt, true)
                                                            },
                                                            onDragEnded = { finishActiveDrag() },
                                                            onLongPressMenu = {
                                                                isHoldingAnyTile = false
                                                                dragState = null
                                                                menuForItem = item
                                                            },
                                                        )
                                                    }
                                                }

                                                PixelItemType.WIDGET -> Unit
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Pixel Search Pill
                if (showSearchBar) {
                    Spacer(modifier = Modifier.height(6.dp))
                    val searchPillShape = RoundedCornerShape(28.dp)
                    val searchPillContent: @Composable () -> Unit = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(onClick = onOpenSearch)
                                .padding(start = 18.dp, end = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.pixel_search_bar_hint),
                                tint = colorScheme.primary,
                                modifier = Modifier.size(21.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.pixel_search_bar_hint),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onOpenAgenda) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarToday,
                                    contentDescription = stringResource(R.string.pixel_agenda_shortcut),
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(onClick = { settleDrawer(true) }) {
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.pixel_open_drawer),
                                    tint = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (isGlassActive) {
                        val isDark = isSystemInDarkTheme()
                        val pillCornerPx = with(density) { 25.dp.toPx() }
                        GlassSurface(
                            cornerPx = pillCornerPx,
                            style = GlassStyle.DEFAULT,
                            tintOpacity = if (isDark) 26 else 34,
                            surfaceColor = dynamicSurfaceColor(alpha = 1f).toArgb(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .height(50.dp)
                                .clip(searchPillShape),
                        ) {
                            searchPillContent()
                        }
                    } else {
                        Surface(
                            shape = searchPillShape,
                            color = colorScheme.surfaceVariant.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.18f)),
                            tonalElevation = 3.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .height(50.dp),
                        ) {
                            searchPillContent()
                        }
                    }
                }
            }

            // Active Drag Top Drop Bar: Remove & Uninstall
            AnimatedVisibility(
                visible = dragState?.isDraggingActive == true,
                enter = fadeIn(tween(150)) + slideInVertically { -it },
                exit = fadeOut(tween(140)) + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusTopPadding + 8.dp, start = 16.dp, end = 16.dp)
                    .zIndex(15f),
            ) {
                val activeDrag = dragState
                val removeHover = currentDropTarget is DragDropTarget.RemoveZone
                val uninstallHover = currentDropTarget is DragDropTarget.UninstallZone
                val canUninstall = activeDrag?.item?.type == PixelItemType.APP

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (removeHover) colorScheme.secondaryContainer else colorScheme.surface.copy(alpha = 0.9f),
                        border = BorderStroke(
                            width = if (removeHover) 2.dp else 1.dp,
                            color = if (removeHover) colorScheme.primary else dynamicBorderColor(alpha = 0.25f),
                        ),
                        tonalElevation = 6.dp,
                        modifier = Modifier
                            .onGloballyPositioned { removeZoneBounds = it.boundsInWindow() }
                            .height(42.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = null,
                                tint = if (removeHover) colorScheme.primary else colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.pixel_drop_remove),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (removeHover) colorScheme.primary else colorScheme.onSurface,
                            )
                        }
                    }

                    if (canUninstall) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (uninstallHover) colorScheme.errorContainer else colorScheme.surface.copy(alpha = 0.9f),
                            border = BorderStroke(
                                width = if (uninstallHover) 2.dp else 1.dp,
                                color = if (uninstallHover) colorScheme.error else dynamicBorderColor(alpha = 0.25f),
                            ),
                            tonalElevation = 6.dp,
                            modifier = Modifier
                                .onGloballyPositioned { uninstallZoneBounds = it.boundsInWindow() }
                                .height(42.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = if (uninstallHover) colorScheme.onErrorContainer else colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_uninstall),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (uninstallHover) colorScheme.onErrorContainer else colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            // Moving Widget Banner
            AnimatedVisibility(
                visible = movingWidgetId != null,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = statusTopPadding + 10.dp)
                    .zIndex(16f),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.primaryContainer,
                    tonalElevation = 6.dp,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.pixel_move_widget_hint),
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onPrimaryContainer,
                        )
                        IconButton(
                            onClick = {
                                movingWidgetId = null
                                showTrailingBlankPage = false
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

        }

        // Fullscreen Pixel Swipe-Up App Drawer
        PixelAppDrawer(
            visible = drawerVisible,
            allApps = appsByKey.values.toList(),
            hiddenApps = hiddenApps,
            favoriteKeys = favoriteKeys,
            nameOverrides = nameOverrides,
            notificationsByPackage = notificationsByPackage,
            cols = gridSize.cols,
            iconSizeDp = iconSizeDp,
            showSuggestedApps = showSuggestedApps,
            showAppNotifications = showAppNotifications,
            hapticsEnabled = hapticsEnabled,
            appInspectorEnabled = appInspectorEnabled,
            dimWallpaperAlpha = dimWallpaperAlpha,
            closedFractionProvider = { drawerClosedFraction.value },
            onDragFractionDeltaPx = ::snapDrawerByPx,
            onSettleDrawer = ::settleDrawer,
            onDismiss = { settleDrawer(false) },
            onLaunch = { appInfo, bounds -> onLaunch(appInfo, bounds) },
            onAddToHome = { appInfo ->
                val updated = PixelLayoutEngine.addAppToWorkspace(
                    items = layoutItems,
                    appKey = appInfo.key,
                    cols = gridSize.cols,
                    rows = gridSize.rows,
                    atAGlanceEnabled = showAtAGlance,
                    preferredPage = pagerState.currentPage,
                )
                onUpdateLayout(updated)
                settleDrawer(false)
            },
            onDragStartToHome = { appInfo, rootPt ->
                dragState = PixelDragState(
                    item = PixelGridItem(
                        id = "drawer_drag_${appInfo.key}_${UUID.randomUUID().toString().take(6)}",
                        type = PixelItemType.APP,
                        page = pagerState.currentPage,
                        row = 0,
                        col = 0,
                        appKey = appInfo.key,
                    ),
                    pointerInRoot = rootPt,
                    startPointerInRoot = rootPt,
                    isDraggingActive = true,
                    isFromDrawer = true,
                )
                settleDrawer(false)
            },
            onToggleFavorite = onToggleFavorite,
            onHideApp = onHideApp,
            onRenameApp = onRenameApp,
            onChangeAppIcon = onChangeAppIcon,
            onOpenSettings = {
                settleDrawer(false)
                onOpenSettings()
            },
            onOpenSearch = {
                settleDrawer(false)
                onOpenSearch()
            },
            onOpenNetworkMonitor = {
                settleDrawer(false)
                onOpenNetworkMonitor()
            },
            onOpenWallpapers = {
                settleDrawer(false)
                onOpenWallpapers()
            },
            modifier = Modifier.zIndex(30f),
        )

        // Floating Ghost Under Finger While Dragging (above drawer and workspace)
        val ghostDrag = dragState
        val isActivelyDragging = ghostDrag?.isDraggingActive == true
        val dragLiftScale by animateFloatAsState(
            targetValue = if (isActivelyDragging) 1.08f else 0.92f,
            animationSpec = spring(
                dampingRatio = 0.68f,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "dragLiftScale",
        )
        if (ghostDrag != null && ghostDrag.isDraggingActive) {
            val isWidget = ghostDrag.item.type == PixelItemType.WIDGET
            val widgetW = if (ghostDrag.widgetWidthPx > 0f) ghostDrag.widgetWidthPx else with(density) { 180.dp.toPx() }
            val widgetH = if (ghostDrag.widgetHeightPx > 0f) ghostDrag.widgetHeightPx else with(density) { 96.dp.toPx() }
            val halfW = if (isWidget) widgetW * 0.5f else with(density) { (iconSizeDp.dp * 0.65f).toPx() }
            val halfH = if (isWidget) widgetH * 0.5f else with(density) { (iconSizeDp.dp * 0.65f).toPx() }
            val anchorOffset = if (isWidget) ghostDrag.grabOffsetFromCenterPx else Offset.Zero
            Box(
                modifier = Modifier
                    .zIndex(40f)
                    .offset {
                        IntOffset(
                            (ghostDrag.pointerInRoot.x - rootOffsetInWindow.x - anchorOffset.x - halfW).roundToInt(),
                            (ghostDrag.pointerInRoot.y - rootOffsetInWindow.y - anchorOffset.y - halfH).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        scaleX = if (isWidget) 1.03f else dragLiftScale
                        scaleY = if (isWidget) 1.03f else dragLiftScale
                        alpha = 0.94f
                    },
            ) {
                when (ghostDrag.item.type) {
                    PixelItemType.APP -> {
                        ghostDrag.item.appKey?.let { appsByKey[it] }?.let { appInfo ->
                            AppIcon(app = appInfo, sizeDp = iconSizeDp)
                        }
                    }

                    PixelItemType.FOLDER -> {
                        ghostDrag.item.folderId?.let { foldersById[it] }?.let { folder ->
                            PixelFolderIcon(
                                folder = folder,
                                appsByKey = appsByKey,
                                sizeDp = iconSizeDp,
                            )
                        }
                    }

                    PixelItemType.WIDGET -> {
                        val wDp = with(density) { widgetW.toDp() }
                        val hDp = with(density) { widgetH.toDp() }
                        val isNowPlayingGhost = remember(ghostDrag.item.widgetId) {
                            runCatching {
                                appWidgetManager.getAppWidgetInfo(ghostDrag.item.widgetId)?.provider?.className ==
                                    NowPlayingAppWidgetProvider::class.java.name
                            }.getOrDefault(false)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(wDp, hDp)
                                .clip(RoundedCornerShape(18.dp))
                                .border(2.dp, colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(18.dp)),
                        ) {
                            when {
                                ghostDrag.widgetPreviewBitmap != null -> {
                                    Image(
                                        bitmap = ghostDrag.widgetPreviewBitmap,
                                        contentDescription = null,
                                        contentScale = ContentScale.FillBounds,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }

                                isNowPlayingGhost -> {
                                    NowPlayingWidget(
                                        heightDp = hDp.value.toInt().coerceAtLeast(48),
                                        iconSizeDp = iconSizeDp.coerceIn(40, 56),
                                        labelSizeSp = 14,
                                        contentColor = contentColor,
                                        alignRight = false,
                                        editMode = true,
                                        audioVisualizerEnabled = false,
                                        enableSwipeToDismiss = false,
                                        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                                    )
                                }

                                else -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.35f)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Open Folder Popup
        val activeFolder = activeFolderId?.let { foldersById[it] }
        if (activeFolder != null) {
            PixelFolderDialog(
                folder = activeFolder,
                appsByKey = appsByKey,
                nameOverrides = nameOverrides,
                notificationsByPackage = notificationsByPackage,
                showAppNotifications = showAppNotifications,
                hapticsEnabled = hapticsEnabled,
                onDismiss = { activeFolderId = null },
                onLaunchApp = onLaunch,
                onRenameFolder = { folder, newName ->
                    onUpsertFolder(folder.copy(name = newName))
                },
                onRemoveAppFromFolder = { folder, targetApp ->
                    val (updatedFolder, updatedLayout) = PixelLayoutEngine.removeAppFromFolderLayout(
                        items = layoutItems,
                        folder = folder,
                        appKeyToRemove = targetApp.key,
                    )
                    if (updatedFolder == null) {
                        onDeleteFolderAndLayout(folder.id, updatedLayout)
                        activeFolderId = null
                    } else {
                        onUpsertFolder(updatedFolder)
                    }
                },
                onMoveAppOutToHome = { folder, targetApp ->
                    val (updatedFolder, baseLayout) = PixelLayoutEngine.removeAppFromFolderLayout(
                        items = layoutItems,
                        folder = folder,
                        appKeyToRemove = targetApp.key,
                    )
                    val finalLayout = PixelLayoutEngine.addAppToWorkspace(
                        items = baseLayout,
                        appKey = targetApp.key,
                        cols = gridSize.cols,
                        rows = gridSize.rows,
                        atAGlanceEnabled = showAtAGlance,
                        preferredPage = pagerState.currentPage,
                    )
                    if (updatedFolder == null) {
                        onDeleteFolderAndLayout(folder.id, finalLayout)
                        activeFolderId = null
                    } else {
                        onUpsertFolderAndLayout(updatedFolder, finalLayout)
                    }
                },
                onDissolveFolder = { folder -> dissolveFolderOnHome(folder) },
            )
        }

        // Context Menu for Home/Dock App or Folder
        menuForItem?.let { item ->
            when (item.type) {
                PixelItemType.APP -> {
                    val target = item.appKey?.let { appsByKey[it] }
                    if (target != null) {
                        val displayName = nameOverrides[target.key] ?: target.label
                        val isFav = target.key in favoriteKeys
                        AppMenuDialog(
                            app = target,
                            displayName = displayName,
                            onDismissRequest = { menuForItem = null },
                            items = buildList {
                                add(
                                    AppMenuItem(
                                        title = stringResource(R.string.pixel_drop_remove),
                                        icon = Icons.Filled.Close,
                                        onClick = {
                                            menuForItem = null
                                            onUpdateLayout(layoutItems.filterNot { it.id == item.id })
                                        },
                                    ),
                                )
                                add(
                                    AppMenuItem(
                                        title = stringResource(if (isFav) R.string.applist_remove_favorite else R.string.applist_add_favorite),
                                        icon = Icons.Filled.Star,
                                        onClick = {
                                            menuForItem = null
                                            onToggleFavorite(target)
                                        },
                                    ),
                                )
                                if (processesAvailable) {
                                    add(
                                        AppMenuItem(
                                            title = stringResource(R.string.action_root_inspect_app),
                                            icon = Icons.Filled.BugReport,
                                            onClick = {
                                                menuForItem = null
                                                inspectorTarget = AppInspectionTarget(target, displayName)
                                            },
                                        ),
                                    )
                                }
                                add(
                                    AppMenuItem(
                                        title = stringResource(R.string.action_edit_icon_and_name),
                                        icon = Icons.Filled.Edit,
                                        onClick = {
                                            menuForItem = null
                                            editAppTarget = target
                                        },
                                    ),
                                )
                                add(
                                    AppMenuItem(
                                        title = stringResource(R.string.applist_hide),
                                        icon = Icons.Filled.VisibilityOff,
                                        onClick = {
                                            menuForItem = null
                                            onHideApp(target)
                                        },
                                        isDestructive = true,
                                    ),
                                )
                                add(
                                    AppMenuItem(
                                        title = stringResource(R.string.action_app_info),
                                        icon = Icons.Filled.Info,
                                        onClick = {
                                            menuForItem = null
                                            runCatching {
                                                context.startActivity(
                                                    Intent(
                                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                        Uri.fromParts("package", target.packageName, null),
                                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                )
                                            }
                                        },
                                    ),
                                )
                                add(
                                    AppMenuItem(
                                        title = stringResource(R.string.action_uninstall),
                                        icon = Icons.Filled.Delete,
                                        onClick = {
                                            menuForItem = null
                                            AppUninstallManager.uninstallStandard(context, target.packageName)
                                        },
                                        isDestructive = true,
                                    ),
                                )
                            },
                        )
                    } else {
                        menuForItem = null
                    }
                }

                PixelItemType.FOLDER -> {
                    val folder = item.folderId?.let { foldersById[it] }
                    if (folder != null) {
                        PixelFolderContextDialog(
                            folder = folder,
                            onOpen = {
                                menuForItem = null
                                activeFolderId = folder.id
                            },
                            onDissolve = {
                                menuForItem = null
                                dissolveFolderOnHome(folder)
                            },
                            onRemove = {
                                menuForItem = null
                                onUpdateLayout(layoutItems.filterNot { it.id == item.id })
                            },
                            onDismiss = { menuForItem = null },
                        )
                    } else {
                        menuForItem = null
                    }
                }

                PixelItemType.WIDGET -> {
                    menuForItem = null
                }
            }
        }

        // Widget Long-Press Action Dialog
        widgetMenuForItem?.let { wItem ->
            val provider = remember(wItem.widgetId) {
                runCatching { appWidgetManager.getAppWidgetInfo(wItem.widgetId) }.getOrNull()
            }
            PixelWidgetMenuDialog(
                hasConfigure = provider?.configure != null,
                onResize = {
                    widgetMenuForItem = null
                    resizingWidgetId = wItem.id
                },
                onMove = {
                    widgetMenuForItem = null
                    movingWidgetId = wItem.id
                },
                onConfigure = {
                    widgetMenuForItem = null
                    widgetActions.onWidgetSettings(wItem.widgetId)
                },
                onAppInfo = {
                    widgetMenuForItem = null
                    widgetActions.onAppInfo(wItem.widgetId)
                },
                onRemove = {
                    widgetMenuForItem = null
                    onUpdateLayout(
                        layoutItems.filterNot {
                            it.id == wItem.id || (wItem.widgetId > 0 && it.widgetId == wItem.widgetId)
                        },
                    )
                    if (wItem.widgetId > 0) onRemoveWidget(wItem.widgetId)
                },
                onDismiss = { widgetMenuForItem = null },
            )
        }

        editAppTarget?.let { target ->
            val currentName = nameOverrides[target.key] ?: target.label
            EditAppDialog(
                currentName = currentName,
                onConfirmName = { newName ->
                    editAppTarget = null
                    onRenameApp(target, newName)
                },
                onChangeIcon = {
                    editAppTarget = null
                    onChangeAppIcon(target)
                },
                onDismiss = { editAppTarget = null },
            )
        }

        AppRootInspectorOverlay(
            target = inspectorTarget,
            onDismiss = { inspectorTarget = null },
            onOpenNetworkMonitor = onOpenNetworkMonitor,
        )
    }
}

@Composable
private fun Modifier.pixelTileDragGestures(
    key1: Any,
    key2: Any,
    hapticsEnabled: Boolean,
    dragThresholdPx: Float,
    rootBoundsProvider: () -> androidx.compose.ui.geometry.Rect,
    onHoldingChanged: (Boolean) -> Unit,
    onHoldingAnyChanged: (Boolean) -> Unit,
    onTap: () -> Unit,
    onDragStarted: (Offset) -> Unit,
    onDragEnded: () -> Unit,
    onLongPressMenu: () -> Unit,
): Modifier {
    val view = LocalView.current
    val viewConfig = LocalViewConfiguration.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDragStarted by rememberUpdatedState(onDragStarted)
    val currentOnDragEnded by rememberUpdatedState(onDragEnded)
    val currentOnLongPressMenu by rememberUpdatedState(onLongPressMenu)
    val currentOnHoldingChanged by rememberUpdatedState(onHoldingChanged)
    val currentOnHoldingAnyChanged by rememberUpdatedState(onHoldingAnyChanged)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)

    return this.pointerInput(key1, key2) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val outcome = awaitLongPressOutcome(
                down = down,
                longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                touchSlop = viewConfig.touchSlop,
                pass = PointerEventPass.Main,
            )

            when (outcome) {
                TileGestureOutcome.TAP -> {
                    currentOnTap()
                    return@awaitEachGesture
                }
                TileGestureOutcome.MOVED -> return@awaitEachGesture
                TileGestureOutcome.LONG_PRESS -> Unit
            }

            HapticUtil.tick(view, currentHaptics)
            currentOnHoldingChanged(true)
            currentOnHoldingAnyChanged(true)
            var maxDragDist = 0f
            var handedOffToRoot = false
            var endedCleanly = false

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        endedCleanly = true
                        currentOnHoldingChanged(false)
                        currentOnHoldingAnyChanged(false)
                        if (handedOffToRoot) currentOnDragEnded() else currentOnLongPressMenu()
                        break
                    }
                    val dist = (change.position - down.position).getDistance()
                    if (dist > maxDragDist) maxDragDist = dist
                    change.consume()

                    if (maxDragDist >= dragThresholdPx) {
                        handedOffToRoot = true
                        endedCleanly = true
                        currentOnHoldingChanged(false)
                        currentOnHoldingAnyChanged(false)
                        val bounds = rootBoundsProvider()
                        val currentRoot = Offset(
                            bounds.left + change.position.x,
                            bounds.top + change.position.y,
                        )
                        currentOnDragStarted(currentRoot)
                        break
                    }
                }
            } finally {
                currentOnHoldingChanged(false)
                currentOnHoldingAnyChanged(false)
                if (!endedCleanly && handedOffToRoot) {
                    currentOnDragEnded()
                }
            }
        }
    }
}

@Composable
private fun PixelGridAppTile(
    item: PixelGridItem,
    appInfo: AppInfo,
    displayName: String,
    iconSizeDp: Int,
    showLabel: Boolean,
    labelColor: Color,
    hasNotification: Boolean,
    isDropTarget: Boolean = false,
    hapticsEnabled: Boolean,
    onHoldingAnyChanged: (Boolean) -> Unit = {},
    onLaunch: (Rect?) -> Unit,
    onDragStarted: (Offset) -> Unit,
    onDragEnded: () -> Unit,
    onLongPressMenu: () -> Unit,
) {
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    val clampedIconSize = iconSizeDp.coerceIn(36, 96)

    var itemBounds by remember { mutableStateOf<Rect?>(null) }
    var rootBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var isHolding by remember { mutableStateOf(false) }
    val dragThresholdPx = with(density) { 10.dp.toPx() }

    val tileScale by animateFloatAsState(
        targetValue = when {
            isDropTarget -> 1.12f
            isHolding -> 1.08f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "appTileScale",
    )

    val textShadow = remember(labelColor) {
        val darkText = (labelColor.red * 0.299f + labelColor.green * 0.587f + labelColor.blue * 0.114f) < 0.5f
        Shadow(
            color = if (darkText) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.5f),
            offset = Offset(0f, 1.5f),
            blurRadius = 3.5f,
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val win = coords.boundsInWindow()
                rootBounds = win
                itemBounds = Rect(win.left.toInt(), win.top.toInt(), win.right.toInt(), win.bottom.toInt())
            }
            .pixelTileDragGestures(
                key1 = item.id,
                key2 = appInfo.key,
                hapticsEnabled = hapticsEnabled,
                dragThresholdPx = dragThresholdPx,
                rootBoundsProvider = { rootBounds },
                onHoldingChanged = { isHolding = it },
                onHoldingAnyChanged = onHoldingAnyChanged,
                onTap = { onLaunch(itemBounds) },
                onDragStarted = onDragStarted,
                onDragEnded = onDragEnded,
                onLongPressMenu = onLongPressMenu,
            )
            .padding(horizontal = 2.dp, vertical = 2.dp),
    ) {
        val iconShape = LocalIconConfig.current.iconShape
        val previewShape = remember(iconShape) { iconShape.toComposeShape() }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            },
        ) {
            if (isDropTarget) {
                Surface(
                    shape = previewShape,
                    color = colorScheme.surfaceVariant.copy(alpha = 0.78f),
                    border = BorderStroke(2.dp, colorScheme.primary),
                    modifier = Modifier.size((clampedIconSize + 8).dp),
                ) {}
            }
            AppIcon(app = appInfo, sizeDp = clampedIconSize)
            if (hasNotification) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(colorScheme.primary)
                        .border(1.5.dp, Color.White, CircleShape),
                )
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = displayName,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 13.sp,
                    shadow = textShadow,
                ),
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PixelGridFolderTile(
    item: PixelGridItem,
    folder: Folder,
    appsByKey: Map<String, AppInfo>,
    iconSizeDp: Int,
    showLabel: Boolean,
    labelColor: Color,
    hasNotification: Boolean,
    isDropTarget: Boolean,
    hapticsEnabled: Boolean,
    onHoldingAnyChanged: (Boolean) -> Unit = {},
    onOpenFolder: () -> Unit,
    onDragStarted: (Offset) -> Unit,
    onDragEnded: () -> Unit,
    onLongPressMenu: () -> Unit,
) {
    val density = LocalDensity.current
    val clampedIconSize = iconSizeDp.coerceIn(36, 96)

    var rootBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var isHolding by remember { mutableStateOf(false) }
    val dragThresholdPx = with(density) { 10.dp.toPx() }

    val holdScale by animateFloatAsState(
        targetValue = if (isHolding) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "folderHoldScale",
    )

    val textShadow = remember(labelColor) {
        val darkText = (labelColor.red * 0.299f + labelColor.green * 0.587f + labelColor.blue * 0.114f) < 0.5f
        Shadow(
            color = if (darkText) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.5f),
            offset = Offset(0f, 1.5f),
            blurRadius = 3.5f,
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInWindow() }
            .pixelTileDragGestures(
                key1 = item.id,
                key2 = folder.id,
                hapticsEnabled = hapticsEnabled,
                dragThresholdPx = dragThresholdPx,
                rootBoundsProvider = { rootBounds },
                onHoldingChanged = { isHolding = it },
                onHoldingAnyChanged = onHoldingAnyChanged,
                onTap = onOpenFolder,
                onDragStarted = onDragStarted,
                onDragEnded = onDragEnded,
                onLongPressMenu = onLongPressMenu,
            )
            .padding(horizontal = 2.dp, vertical = 2.dp),
    ) {
        PixelFolderIcon(
            folder = folder,
            appsByKey = appsByKey,
            sizeDp = clampedIconSize,
            hasNotification = hasNotification,
            isDropTarget = isDropTarget,
            modifier = Modifier.graphicsLayer {
                scaleX = holdScale
                scaleY = holdScale
            },
        )
        if (showLabel) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = folder.name,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 13.sp,
                    shadow = textShadow,
                ),
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun PixelGridWidgetCell(
    item: PixelGridItem,
    app: ViagaraApp,
    appWidgetManager: AppWidgetManager,
    hapticsEnabled: Boolean,
    isResizing: Boolean,
    iconSizeDp: Int,
    contentColor: Color,
    targetWidthDp: Int,
    targetHeightDp: Int,
    cellW: Float,
    cellH: Float,
    onHoldingChanged: (Boolean) -> Unit = {},
    onLongPressMenu: () -> Unit,
    onDragStarted: (Offset, isNativeWidget: Boolean, previewBitmap: ImageBitmap?, widthPx: Float, heightPx: Float, grabOffsetFromCenterPx: Offset) -> Unit,
    onDragMoved: (Offset) -> Unit,
    onDragEnded: () -> Unit,
    onWidgetDragCancelHandOff: () -> Unit = {},
    onResizeStep: (dCol: Int, dRow: Int, dSpanX: Int, dSpanY: Int) -> Unit,
    onResizeInteraction: () -> Unit = {},
    onFinishResize: () -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme
    val providerInfo = remember(item.widgetId) {
        runCatching { appWidgetManager.getAppWidgetInfo(item.widgetId) }.getOrNull()
    }
    val isViagaraNowPlaying = remember(providerInfo) {
        providerInfo?.provider?.className == NowPlayingAppWidgetProvider::class.java.name
    }
    var lastReportedSizeDp by remember(item.widgetId) { mutableStateOf(0 to 0) }
    var containerBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var isHoldingWidget by remember { mutableStateOf(false) }

    val dragThresholdPx = with(density) { 10.dp.toPx() }

    val holdScale by animateFloatAsState(
        targetValue = if (isHoldingWidget) 1.03f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "widgetHoldScale",
    )

    // Live border expansion feedback while user pulls one of the 4 resize edges
    var activePullLeftPx by remember { mutableFloatStateOf(0f) }
    var activePullRightPx by remember { mutableFloatStateOf(0f) }
    var activePullTopPx by remember { mutableFloatStateOf(0f) }
    var activePullBottomPx by remember { mutableFloatStateOf(0f) }

    val currentTargetW by rememberUpdatedState(targetWidthDp)
    val currentTargetH by rememberUpdatedState(targetHeightDp)
    val currentOnHoldingChanged by rememberUpdatedState(onHoldingChanged)
    val currentOnLongPressMenu by rememberUpdatedState(onLongPressMenu)
    val currentOnDragStarted by rememberUpdatedState(onDragStarted)
    val currentOnDragMoved by rememberUpdatedState(onDragMoved)
    val currentOnDragEnded by rememberUpdatedState(onDragEnded)
    val currentOnWidgetDragCancelHandOff by rememberUpdatedState(onWidgetDragCancelHandOff)
    val currentOnResizeInteraction by rememberUpdatedState(onResizeInteraction)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp)
            .onGloballyPositioned { containerBounds = it.boundsInWindow() }
            .graphicsLayer {
                scaleX = holdScale
                scaleY = holdScale
            },
    ) {
        if (isViagaraNowPlaying) {
            val viewConfig = LocalViewConfiguration.current
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.id, item.widgetId) {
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
                                isHoldingWidget = true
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
                                            isHoldingWidget = false
                                            currentOnHoldingChanged(false)
                                            if (handedOffToRoot) currentOnDragEnded() else currentOnLongPressMenu()
                                            break
                                        }
                                        val dist = (change.position - down.position).getDistance()
                                        if (dist > maxDragDist) maxDragDist = dist
                                        if (maxDragDist >= dragThresholdPx) {
                                            handedOffToRoot = true
                                            endedCleanly = true
                                            isHoldingWidget = false
                                            currentOnHoldingChanged(false)
                                            val rootPt = Offset(
                                                containerBounds.left + change.position.x,
                                                containerBounds.top + change.position.y,
                                            )
                                            val grabOffset = Offset(
                                                change.position.x - containerBounds.width * 0.5f,
                                                change.position.y - containerBounds.height * 0.5f,
                                            )
                                            currentOnDragStarted(
                                                rootPt,
                                                false,
                                                null,
                                                containerBounds.width,
                                                containerBounds.height,
                                                grabOffset,
                                            )
                                            break
                                        }
                                    }
                                } finally {
                                    isHoldingWidget = false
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
                    editMode = isResizing || isHoldingWidget,
                    audioVisualizerEnabled = true,
                    enableSwipeToDismiss = false,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                )
            }
        } else if (providerInfo != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val hostView = runCatching {
                        app.widgetHost.createView(ctx, item.widgetId, providerInfo).apply {
                            setPadding(0, 0, 0, 0)
                            setAppWidget(item.widgetId, providerInfo)
                            val options = runCatching {
                                AppWidgetManager.getInstance(ctx).getAppWidgetOptions(item.widgetId)
                            }.getOrNull() ?: Bundle()
                            updateAppWidgetSize(
                                options,
                                currentTargetW,
                                currentTargetH,
                                currentTargetW,
                                currentTargetH,
                            )
                            lastReportedSizeDp = currentTargetW to currentTargetH
                        }
                    }.getOrNull()

                    var pressStart = Offset.Zero
                    var maxDist = 0f
                    var dragging = false
                    val winLoc = IntArray(2)

                    LongPressFrameLayout(ctx).apply {
                        clipChildren = false
                        clipToPadding = false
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
                            isHoldingWidget = true
                            currentOnHoldingChanged(true)
                        }
                        onLongPressDragMove = { lx, ly ->
                            val dist = (Offset(lx, ly) - pressStart).getDistance()
                            if (dist > maxDist) maxDist = dist
                            getLocationInWindow(winLoc)
                            val rootPt = Offset(winLoc[0].toFloat() + lx, winLoc[1].toFloat() + ly)
                            if (!dragging && maxDist >= dragThresholdPx) {
                                dragging = true
                                isHoldingWidget = false
                                currentOnHoldingChanged(false)
                                val snapshot = hostView?.let { captureViewBitmap(it) }
                                val w = width.toFloat().coerceAtLeast(containerBounds.width)
                                val h = height.toFloat().coerceAtLeast(containerBounds.height)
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
                            isHoldingWidget = false
                            currentOnHoldingChanged(false)
                            if (dragging) {
                                dragging = false
                                currentOnDragEnded()
                            } else {
                                currentOnLongPressMenu()
                            }
                        }
                        onLongPressDragCancel = {
                            isHoldingWidget = false
                            currentOnHoldingChanged(false)
                            if (dragging) {
                                dragging = false
                                currentOnWidgetDragCancelHandOff()
                            }
                        }
                    }
                },
                update = { container ->
                    val hostView = container.getChildAt(0) as? AppWidgetHostView
                    val desiredSize = targetWidthDp to targetHeightDp
                    if (hostView != null && targetWidthDp > 0 && targetHeightDp > 0 && lastReportedSizeDp != desiredSize) {
                        lastReportedSizeDp = desiredSize
                        val options = runCatching {
                            AppWidgetManager.getInstance(container.context).getAppWidgetOptions(item.widgetId)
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
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(onClick = onLongPressMenu),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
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

        // Subtle lift glow when long-pressing widget before drag begins
        if (isHoldingWidget && !isResizing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(2.dp, colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                    .background(colorScheme.primary.copy(alpha = 0.08f), RoundedCornerShape(18.dp)),
            )
        }

        // Interactive Pixel Resize Border Frame with 4 Clear Edge Pull Handles
        if (isResizing) {
            val extraLeftDp = with(density) { (-activePullLeftPx).coerceAtLeast(0f).toDp() }
            val extraRightDp = with(density) { activePullRightPx.coerceAtLeast(0f).toDp() }
            val extraTopDp = with(density) { (-activePullTopPx).coerceAtLeast(0f).toDp() }
            val extraBottomDp = with(density) { activePullBottomPx.coerceAtLeast(0f).toDp() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset(x = -extraLeftDp, y = -extraTopDp)
                    .padding(0.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(2.5.dp, colorScheme.primary, RoundedCornerShape(18.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                        .background(colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
                ) {
                    // Done Checkmark Pill in Top Right
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .shadow(4.dp, CircleShape)
                            .clickable(onClick = onFinishResize),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(R.string.action_done),
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.padding(7.dp).size(16.dp),
                        )
                    }

                    // Right Border Pill Handle
                    ResizeEdgeHandle(
                        alignment = Alignment.CenterEnd,
                        cellStepPx = cellW,
                        horizontal = true,
                        onPullDelta = {
                            activePullRightPx = it
                            currentOnResizeInteraction()
                        },
                        onStep = { step -> onResizeStep(0, 0, step, 0) },
                    )
                    // Left Border Pill Handle
                    ResizeEdgeHandle(
                        alignment = Alignment.CenterStart,
                        cellStepPx = cellW,
                        horizontal = true,
                        onPullDelta = {
                            activePullLeftPx = it
                            currentOnResizeInteraction()
                        },
                        onStep = { step -> onResizeStep(step, 0, -step, 0) },
                    )
                    // Bottom Border Pill Handle
                    ResizeEdgeHandle(
                        alignment = Alignment.BottomCenter,
                        cellStepPx = cellH,
                        horizontal = false,
                        onPullDelta = {
                            activePullBottomPx = it
                            currentOnResizeInteraction()
                        },
                        onStep = { step -> onResizeStep(0, 0, 0, step) },
                    )
                    // Top Border Pill Handle
                    ResizeEdgeHandle(
                        alignment = Alignment.TopCenter,
                        cellStepPx = cellH,
                        horizontal = false,
                        onPullDelta = {
                            activePullTopPx = it
                            currentOnResizeInteraction()
                        },
                        onStep = { step -> onResizeStep(0, step, 0, -step) },
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ResizeEdgeHandle(
    alignment: Alignment,
    cellStepPx: Float,
    horizontal: Boolean,
    onPullDelta: (Float) -> Unit,
    onStep: (Int) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var accum by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .align(alignment)
            .size(width = if (horizontal) 34.dp else 64.dp, height = if (horizontal) 64.dp else 34.dp)
            .pointerInput(cellStepPx, horizontal) {
                detectDragGestures(
                    onDragStart = {
                        accum = 0f
                        onPullDelta(0f)
                    },
                    onDragEnd = {
                        accum = 0f
                        onPullDelta(0f)
                    },
                    onDragCancel = {
                        accum = 0f
                        onPullDelta(0f)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        accum += if (horizontal) dragAmount.x else dragAmount.y
                        onPullDelta(accum)
                        val threshold = (cellStepPx * 0.60f).coerceAtLeast(32f)
                        while (accum >= threshold) {
                            accum -= threshold
                            onStep(1)
                        }
                        while (accum <= -threshold) {
                            accum += threshold
                            onStep(-1)
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = if (horizontal) 8.dp else 36.dp, height = if (horizontal) 36.dp else 8.dp)
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(colorScheme.primary)
                .border(2.dp, Color.White, CircleShape),
        )
    }
}

@Composable
private fun PixelFolderContextDialog(
    folder: Folder,
    onOpen: () -> Unit,
    onDissolve: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.FolderOpen, contentDescription = null) },
        title = { Text(folder.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButtonRow(
                    icon = Icons.Filled.FolderOpen,
                    label = stringResource(R.string.pixel_folder_open),
                    onClick = onOpen,
                )
                TextButtonRow(
                    icon = Icons.Filled.OpenInFull,
                    label = stringResource(R.string.pixel_folder_dissolve),
                    onClick = onDissolve,
                )
                TextButtonRow(
                    icon = Icons.Filled.Close,
                    label = stringResource(R.string.pixel_drop_remove),
                    onClick = onRemove,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun PixelWidgetMenuDialog(
    hasConfigure: Boolean,
    onResize: () -> Unit,
    onMove: () -> Unit,
    onConfigure: () -> Unit,
    onAppInfo: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Tune, contentDescription = null) },
        title = { Text(stringResource(R.string.pixel_widget_options)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButtonRow(
                    icon = Icons.Filled.OpenInFull,
                    label = stringResource(R.string.pixel_widget_resize),
                    onClick = onResize,
                )
                TextButtonRow(
                    icon = Icons.Filled.OpenWith,
                    label = stringResource(R.string.pixel_widget_move),
                    onClick = onMove,
                )
                if (hasConfigure) {
                    TextButtonRow(
                        icon = Icons.Filled.Tune,
                        label = stringResource(R.string.pixel_widget_configure),
                        onClick = onConfigure,
                    )
                }
                TextButtonRow(
                    icon = Icons.Filled.Info,
                    label = stringResource(R.string.action_app_info),
                    onClick = onAppInfo,
                )
                TextButtonRow(
                    icon = Icons.Filled.Delete,
                    label = stringResource(R.string.pixel_drop_remove),
                    onClick = onRemove,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun TextButtonRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
