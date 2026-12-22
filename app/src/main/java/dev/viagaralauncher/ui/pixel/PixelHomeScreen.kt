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
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.input.pointer.PointerEventType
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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import dev.viagaralauncher.data.AtAGlanceStyleDefinition
import dev.viagaralauncher.data.Folder
import dev.viagaralauncher.data.LauncherThemeObject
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
import dev.viagaralauncher.ui.theme.LocalOledThemeActive
import dev.viagaralauncher.ui.theme.ScopedThemeOverride
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface
import dev.viagaralauncher.ui.transition.AppLaunchTransitionManager
import dev.viagaralauncher.ui.transition.HomeReturnBottomExitOverlay
import dev.viagaralauncher.ui.transition.TargetSurface
import dev.viagaralauncher.ui.transition.rememberHomeReturnScale
import dev.viagaralauncher.ui.transition.rememberIconReturnVisuals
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
import kotlin.math.hypot
import kotlin.math.roundToInt

private sealed interface DragDropTarget {
    data object None : DragDropTarget
    data object RemoveZone : DragDropTarget
    data object UninstallZone : DragDropTarget
    data class OpenFolderSlot(
        val folderId: String,
        val insertIndex: Int,
    ) : DragDropTarget
    data class Cell(
        val page: Int,
        val row: Int,
        val col: Int,
        val folderMergeTarget: PixelGridItem? = null,
        val widgetStackTarget: PixelGridItem? = null,
        val canPlace: Boolean = true,
    ) : DragDropTarget
}

private data class PendingDropVisual(
    val itemId: String,
    val page: Int,
    val row: Int,
    val col: Int,
)

private data class PixelDragState(
    val item: PixelGridItem,
    val pointerInRoot: Offset,
    val startPointerInRoot: Offset,
    val isDraggingActive: Boolean,
    val isFromDrawer: Boolean = false,
    val sourceFolderId: String? = null,
    val isNativeWidget: Boolean = false,
    val widgetPreviewBitmap: ImageBitmap? = null,
    val widgetWidthPx: Float = 0f,
    val widgetHeightPx: Float = 0f,
    val grabOffsetFromCenterPx: Offset = Offset.Zero,
)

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
    atAGlanceStyle: AtAGlanceStyleDefinition = AtAGlanceStyleDefinition.Default,
    showSearchBar: Boolean,
    showHomeLabels: Boolean,
    showDockLabels: Boolean,
    showSuggestedApps: Boolean,
    swipeDownShade: Boolean,
    drawerLiquidGlass: Boolean = false,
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
    onUpdateFoldersAndLayout: (List<Folder>, List<String>, List<PixelGridItem>) -> Unit = { upserts, deleteIds, updated ->
        upserts.forEach(onUpsertFolder)
        deleteIds.forEach(onDeleteFolder)
        onUpdateLayout(updated)
    },
    onRemoveWidget: (Int) -> Unit,
    onDisableAtAGlance: () -> Unit = {},
    onOpenAtAGlanceStyle: () -> Unit = {},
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
    val isOledActive = LocalOledThemeActive.current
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

    fun snapDrawerClosed() {
        drawerVisible = false
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            drawerClosedFraction.snapTo(1f)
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

    // Immediately cancel any uncommitted partial drawer pull if SystemUI steals focus
    // or pauses the launcher (e.g., entering Recents/Overview via gesture navigation).
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(windowInfo.isWindowFocused) {
        if (!windowInfo.isWindowFocused && !drawerVisible && drawerClosedFraction.value < 0.999f) {
            snapDrawerClosed()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && !drawerVisible && drawerClosedFraction.value < 0.999f) {
                snapDrawerClosed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var activeFolderId by remember { mutableStateOf<String?>(null) }
    var activeFolderSourceBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val folderBoundsById = remember { mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
    var openFolderCardBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var openFolderHoverIndex by remember { mutableStateOf<Int?>(null) }
    var isSpringLoadEntryGrace by remember { mutableStateOf(false) }
    val springLoadProgress = remember { Animatable(0f) }
    var stackEditorItemId by remember { mutableStateOf<String?>(null) }
    var menuForItem by remember { mutableStateOf<PixelGridItem?>(null) }
    var widgetMenuForItem by remember { mutableStateOf<PixelGridItem?>(null) }
    var editAppTarget by remember { mutableStateOf<AppInfo?>(null) }
    var inspectorTarget by remember { mutableStateOf<AppInspectionTarget?>(null) }

    var resizingWidgetId by remember { mutableStateOf<String?>(null) }
    var resizeActivityTick by remember { mutableIntStateOf(0) }
    var directResizeItemId by remember { mutableStateOf<String?>(null) }
    var directResizePage by remember { mutableIntStateOf(-1) }
    var directResizeBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var directResizeBlocked by remember { mutableStateOf(false) }
    var pendingDropVisual by remember { mutableStateOf<PendingDropVisual?>(null) }
    var justDroppedItemId by remember { mutableStateOf<String?>(null) }
    var justDroppedTick by remember { mutableIntStateOf(0) }
    var movingWidgetId by remember { mutableStateOf<String?>(null) }
    var isHoldingAnyTile by remember { mutableStateOf(false) }
    var dragState by remember { mutableStateOf<PixelDragState?>(null) }
    var showTrailingBlankPage by remember { mutableStateOf(false) }

    LaunchedEffect(justDroppedItemId, justDroppedTick) {
        if (justDroppedItemId != null) {
            delay(380L)
            justDroppedItemId = null
            pendingDropVisual = null
        }
    }

    // Automatically hide resize frame after an extended grace period of inactivity
    LaunchedEffect(resizingWidgetId, resizeActivityTick) {
        if (resizingWidgetId != null) {
            delay(6500L)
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
    LaunchedEffect(pagerState.currentPage) {
        AppLaunchTransitionManager.setActiveHomePage(pagerState.currentPage)
    }
    val homeReturnScale = rememberHomeReturnScale()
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
            activeFolderSourceBounds = null
            isSpringLoadEntryGrace = false
            openFolderHoverIndex = null
            stackEditorItemId = null
            menuForItem = null
            widgetMenuForItem = null
            resizingWidgetId = null
            directResizeItemId = null
            directResizePage = -1
            directResizeBounds = null
            directResizeBlocked = false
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
            stackEditorItemId != null ||
            activeFolderId != null ||
            pagerState.currentPage != 0,
    ) {
        when {
            resizingWidgetId != null -> resizingWidgetId = null
            movingWidgetId != null -> movingWidgetId = null
            stackEditorItemId != null -> stackEditorItemId = null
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
        !isDraggingActive || activeFolderId != null || viewportSize.width <= 0 || localDragX < 0f -> 0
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
        activeFolderId,
        openFolderHoverIndex,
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
            val currentOpenFolderId = activeFolderId
            when {
                currentOpenFolderId != null && state.item.type == PixelItemType.APP ->
                    if (openFolderHoverIndex != null) {
                        DragDropTarget.OpenFolderSlot(currentOpenFolderId, openFolderHoverIndex!!)
                    } else {
                        DragDropTarget.None
                    }

                removeZoneBounds != androidx.compose.ui.geometry.Rect.Zero && removeZoneBounds.contains(pt) ->
                    DragDropTarget.RemoveZone

                state.item.type == PixelItemType.APP &&
                    uninstallZoneBounds != androidx.compose.ui.geometry.Rect.Zero &&
                    uninstallZoneBounds.contains(pt) ->
                    DragDropTarget.UninstallZone

                state.item.type != PixelItemType.WIDGET &&
                    state.item.type != PixelItemType.AT_A_GLANCE &&
                    state.item.spanX == 1 &&
                    state.item.spanY == 1 &&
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
                        ((state.item.type == PixelItemType.WIDGET ||
                            state.item.type == PixelItemType.AT_A_GLANCE ||
                            state.item.spanX > 1 ||
                            state.item.spanY > 1) &&
                            pt.y >= workspaceBoundsInRoot.top)) -> {
                    val page = activeWorkspacePage
                    val cellW = (workspaceBoundsInRoot.width / gridSize.cols).coerceAtLeast(1f)
                    val cellH = (workspaceBoundsInRoot.height / gridSize.rows).coerceAtLeast(1f)
                    val minRow = PixelLayoutEngine.effectiveReservedTopRows(layoutItems, page, showAtAGlance)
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
                    val stackTarget = existing?.takeIf {
                        state.item.type == PixelItemType.WIDGET &&
                            it.type == PixelItemType.WIDGET &&
                            it.id != state.item.id
                    }
                    val canPlace = if (mergeTarget != null || stackTarget != null) {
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
                        row = when {
                            mergeTarget != null -> mergeTarget.row
                            stackTarget != null -> stackTarget.row
                            else -> row
                        },
                        col = when {
                            mergeTarget != null -> mergeTarget.col
                            stackTarget != null -> stackTarget.col
                            else -> col
                        },
                        folderMergeTarget = mergeTarget,
                        widgetStackTarget = stackTarget,
                        canPlace = canPlace,
                    )
                }

                else -> DragDropTarget.None
            }
        }
    }

    // Tactile confirmation when dragging a widget into another widget's stack-fusion zone
    val hoveredStackTargetId = (currentDropTarget as? DragDropTarget.Cell)?.widgetStackTarget?.id
    LaunchedEffect(hoveredStackTargetId) {
        if (hoveredStackTargetId != null) {
            HapticUtil.tick(view, latestEdgeHaptics)
        }
    }

    // 500ms Spring-Loaded Folder Trigger (HyperOS / ColorOS / Launcher3):
    // Hovering a dragged app over any folder for 500ms sweeps the progress ring and opens the folder
    // right under the floating drag ghost so the user can drop at an exact slot.
    val hoveredFolderIdForSpringLoad: String? = remember(
        activeFolderId,
        dragState?.isDraggingActive,
        dragState?.item?.type,
        currentDropTarget,
    ) {
        if (activeFolderId != null ||
            dragState?.isDraggingActive != true ||
            dragState?.item?.type != PixelItemType.APP
        ) {
            null
        } else {
            (currentDropTarget as? DragDropTarget.Cell)
                ?.folderMergeTarget
                ?.takeIf { it.type == PixelItemType.FOLDER }
                ?.folderId
        }
    }
    LaunchedEffect(hoveredFolderIdForSpringLoad) {
        springLoadProgress.snapTo(0f)
        val targetId = hoveredFolderIdForSpringLoad ?: return@LaunchedEffect
        springLoadProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 500, easing = LinearEasing),
        )
        HapticUtil.tick(view, latestEdgeHaptics)
        activeFolderSourceBounds = folderBoundsById[targetId]
        isSpringLoadEntryGrace = true
        activeFolderId = targetId
        springLoadProgress.snapTo(0f)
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

    // Drag-Out Auto-Close (Launcher3 / HyperOS exit hysteresis):
    // Dragging an app outside the open folder card closes the folder smoothly while continuing
    // the exact same drag gesture onto the workspace, dock, or another folder.
    val isDraggingAppInsideOpenFolder = activeFolderId != null &&
        dragState?.isDraggingActive == true &&
        dragState?.item?.type == PixelItemType.APP
    val latestOpenCardBounds by rememberUpdatedState(openFolderCardBounds)
    val latestActiveSourceBounds by rememberUpdatedState(activeFolderSourceBounds)
    val immediateExitThresholdPx = with(density) { 28.dp.toPx() }
    val springSourceGraceMarginPx = with(density) { 36.dp.toPx() }

    LaunchedEffect(isDraggingAppInsideOpenFolder, activeFolderId) {
        if (!isDraggingAppInsideOpenFolder) {
            isSpringLoadEntryGrace = false
            return@LaunchedEffect
        }
        var hasEnteredCard = !isSpringLoadEntryGrace
        var outsideElapsedMs = 0L
        var graceElapsedMs = 0L
        val tickMs = 30L
        while (true) {
            delay(tickMs)
            val state = latestDragState
            if (state == null || !state.isDraggingActive) break
            val card = latestOpenCardBounds
            if (card == androidx.compose.ui.geometry.Rect.Zero) continue
            val pt = state.pointerInRoot
            if (card.contains(pt)) {
                hasEnteredCard = true
                if (isSpringLoadEntryGrace) isSpringLoadEntryGrace = false
                outsideElapsedMs = 0L
                continue
            }
            if (!hasEnteredCard) {
                graceElapsedMs += tickMs
                if (graceElapsedMs < 350L) continue
                val src = latestActiveSourceBounds
                val nearSource = src != null &&
                    src != androidx.compose.ui.geometry.Rect.Zero &&
                    pt.x in (src.left - springSourceGraceMarginPx)..(src.right + springSourceGraceMarginPx) &&
                    pt.y in (src.top - springSourceGraceMarginPx)..(src.bottom + springSourceGraceMarginPx)
                if (nearSource) {
                    outsideElapsedMs = 0L
                    continue
                }
                outsideElapsedMs += tickMs
                if (outsideElapsedMs >= 260L) {
                    HapticUtil.tick(view, latestEdgeHaptics)
                    isSpringLoadEntryGrace = false
                    activeFolderId = null
                    break
                }
            } else {
                val dx = when {
                    pt.x < card.left -> card.left - pt.x
                    pt.x > card.right -> pt.x - card.right
                    else -> 0f
                }
                val dy = when {
                    pt.y < card.top -> card.top - pt.y
                    pt.y > card.bottom -> pt.y - card.bottom
                    else -> 0f
                }
                val outsideDist = hypot(dx, dy)
                outsideElapsedMs += tickMs
                if (outsideDist >= immediateExitThresholdPx || outsideElapsedMs >= 180L) {
                    HapticUtil.tick(view, latestEdgeHaptics)
                    isSpringLoadEntryGrace = false
                    activeFolderId = null
                    break
                }
            }
        }
    }

    fun commitDrop(
        dragged: PixelGridItem,
        fromDrawer: Boolean,
        sourceFolderId: String?,
        target: DragDropTarget,
    ) {
        when (target) {
            is DragDropTarget.OpenFolderSlot -> {
                val appKey = dragged.appKey ?: return
                val targetFolder = currentFolders[target.folderId] ?: return
                if (sourceFolderId != null) {
                    val sourceFolder = currentFolders[sourceFolderId] ?: return
                    val (updatedSource, updatedTarget, finalLayout) = PixelLayoutEngine.moveAppBetweenFolders(
                        items = currentLayout,
                        sourceFolder = sourceFolder,
                        appKey = appKey,
                        targetFolder = targetFolder,
                        insertIndex = target.insertIndex,
                    )
                    val upserts = listOfNotNull(updatedSource, updatedTarget).distinctBy { it.id }
                    val deleteIds = if (updatedSource == null && sourceFolder.id != targetFolder.id) {
                        listOf(sourceFolder.id)
                    } else {
                        emptyList()
                    }
                    HapticUtil.tick(view, currentHapticsEnabled)
                    onUpdateFoldersAndLayout(upserts, deleteIds, finalLayout)
                } else {
                    val sourceId = if (fromDrawer) null else dragged.id
                    val (updatedFolder, updatedLayout) = PixelLayoutEngine.addAppToFolderLayout(
                        items = currentLayout,
                        draggedItemId = sourceId,
                        draggedAppKey = appKey,
                        folder = targetFolder,
                        insertIndex = target.insertIndex,
                    )
                    HapticUtil.tick(view, currentHapticsEnabled)
                    onUpsertFolderAndLayout(updatedFolder, updatedLayout)
                }
            }

            is DragDropTarget.RemoveZone -> {
                if (sourceFolderId != null && dragged.appKey != null) {
                    val sourceFolder = currentFolders[sourceFolderId] ?: return
                    val (updatedSource, updatedLayout) = PixelLayoutEngine.removeAppFromFolderLayout(
                        items = currentLayout,
                        folder = sourceFolder,
                        appKeyToRemove = dragged.appKey,
                    )
                    HapticUtil.tick(view, currentHapticsEnabled)
                    if (updatedSource == null) {
                        onDeleteFolderAndLayout(sourceFolder.id, updatedLayout)
                    } else {
                        onUpsertFolderAndLayout(updatedSource, updatedLayout)
                    }
                } else if (!fromDrawer) {
                    if (dragged.type == PixelItemType.AT_A_GLANCE) {
                        HapticUtil.tick(view, currentHapticsEnabled)
                        onDisableAtAGlance()
                    } else {
                        val removedWidgetIds = if (dragged.type == PixelItemType.WIDGET) dragged.allWidgetIds else emptyList()
                        val updated = currentLayout.filterNot {
                            it.id == dragged.id ||
                                (dragged.type == PixelItemType.WIDGET && removedWidgetIds.isNotEmpty() &&
                                    it.allWidgetIds.any { wid -> wid in removedWidgetIds })
                        }
                        onUpdateLayout(updated)
                        removedWidgetIds.forEach { wid -> onRemoveWidget(wid) }
                    }
                }
            }

            is DragDropTarget.UninstallZone -> {
                dragged.appKey?.let { key ->
                    currentAppsByKey[key]?.let { AppUninstallManager.uninstallStandard(context, it.packageName) }
                }
            }

            is DragDropTarget.Cell -> {
                val stackTarget = target.widgetStackTarget
                val mergeTarget = target.folderMergeTarget
                if (sourceFolderId != null && dragged.type == PixelItemType.APP && dragged.appKey != null) {
                    val sourceFolder = currentFolders[sourceFolderId] ?: return
                    when {
                        mergeTarget != null && mergeTarget.type == PixelItemType.FOLDER -> {
                            val targetFolder = mergeTarget.folderId?.let { currentFolders[it] } ?: return
                            val (updatedSource, updatedTarget, finalLayout) = PixelLayoutEngine.moveAppBetweenFolders(
                                items = currentLayout,
                                sourceFolder = sourceFolder,
                                appKey = dragged.appKey,
                                targetFolder = targetFolder,
                                insertIndex = null,
                            )
                            val upserts = listOfNotNull(updatedSource, updatedTarget).distinctBy { it.id }
                            val deleteIds = if (updatedSource == null && sourceFolder.id != targetFolder.id) {
                                listOf(sourceFolder.id)
                            } else {
                                emptyList()
                            }
                            HapticUtil.tick(view, currentHapticsEnabled)
                            onUpdateFoldersAndLayout(upserts, deleteIds, finalLayout)
                        }

                        mergeTarget != null && mergeTarget.type == PixelItemType.APP -> {
                            val (updatedSource, afterRemoval) = PixelLayoutEngine.removeAppFromFolderLayout(
                                items = currentLayout,
                                folder = sourceFolder,
                                appKeyToRemove = dragged.appKey,
                            )
                            val newFolderId = "px_${UUID.randomUUID().toString().take(8)}"
                            val merged = PixelLayoutEngine.mergeAppsIntoFolder(
                                items = afterRemoval,
                                draggedItemId = null,
                                draggedAppKey = dragged.appKey,
                                targetItemId = mergeTarget.id,
                                newFolderId = newFolderId,
                            ) ?: return
                            val newFolder = Folder(
                                id = newFolderId,
                                name = "",
                                apps = merged.first,
                            )
                            val upserts = listOfNotNull(updatedSource, newFolder)
                            val deleteIds = if (updatedSource == null) listOf(sourceFolder.id) else emptyList()
                            HapticUtil.tick(view, currentHapticsEnabled)
                            onUpdateFoldersAndLayout(upserts, deleteIds, merged.second)
                        }

                        target.canPlace -> {
                            val moved = PixelLayoutEngine.moveAppFromFolderToCell(
                                items = currentLayout,
                                sourceFolder = sourceFolder,
                                appKey = dragged.appKey,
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
                                HapticUtil.tick(view, currentHapticsEnabled)
                                val (updatedSource, updatedLayout) = moved
                                if (updatedSource == null) {
                                    onDeleteFolderAndLayout(sourceFolder.id, updatedLayout)
                                } else {
                                    onUpsertFolderAndLayout(updatedSource, updatedLayout)
                                }
                            }
                        }
                    }
                } else if (stackTarget != null && dragged.type == PixelItemType.WIDGET) {
                    val stacked = PixelLayoutEngine.stackWidgets(
                        items = currentLayout,
                        draggedItemId = dragged.id,
                        targetItemId = stackTarget.id,
                    )
                    if (stacked != null) {
                        HapticUtil.tick(view, currentHapticsEnabled)
                        onUpdateLayout(stacked)
                    }
                } else if (mergeTarget != null && dragged.type == PixelItemType.APP && dragged.appKey != null) {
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
                                name = "",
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

                        PixelItemType.WIDGET,
                        PixelItemType.AT_A_GLANCE,
                        -> Unit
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
                            pendingDropVisual = PendingDropVisual(
                                itemId = dragged.id,
                                page = target.page,
                                row = target.row,
                                col = target.col,
                            )
                            justDroppedItemId = dragged.id
                            justDroppedTick++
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
            commitDrop(active.item, active.isFromDrawer, active.sourceFolderId, dropTarget)
        } else {
            showTrailingBlankPage = false
        }
        isSpringLoadEntryGrace = false
        openFolderHoverIndex = null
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
    // Exclude the bottom system navigation gesture area so swiping up from the bottom edge
    // to enter Recents/Overview never accidentally starts opening the App Drawer.
    val bottomGestureExclusionPx = with(density) {
        val mandatoryBottom = WindowInsets.mandatorySystemGestures.getBottom(density).toFloat()
        val systemGestureBottom = WindowInsets.systemGestures.getBottom(density).toFloat()
        val navBottom = WindowInsets.navigationBars.getBottom(density).toFloat()
        maxOf(
            maxOf(mandatoryBottom, systemGestureBottom) + 16.dp.toPx(),
            navBottom + 12.dp.toPx(),
            48.dp.toPx(),
        )
    }
    val latestBottomGestureExclusionPx by rememberUpdatedState(bottomGestureExclusionPx)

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
            .pointerInput(drawerVisible, swipeDownShade, resizingWidgetId, directResizeItemId, activeFolderId, dragState?.isDraggingActive) {
                if (drawerVisible || resizingWidgetId != null || directResizeItemId != null || activeFolderId != null || dragState?.isDraggingActive == true) {
                    return@pointerInput
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startedInBottomSystemGestureZone =
                        size.height > 0 && down.position.y >= size.height - latestBottomGestureExclusionPx
                    val velocityTracker = VelocityTracker().apply {
                        addPointerInputChange(down)
                    }
                    var totalDx = 0f
                    var totalDy = 0f
                    var trackingUp = false
                    var shadeTriggered = false
                    var settledCleanly = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                settledCleanly = true
                                if (trackingUp) {
                                    // SystemUI pilfers Recents gestures via ACTION_CANCEL, which Compose
                                    // surfaces as a release event with change.isConsumed == true. Never
                                    // open the drawer on a cancelled gesture — snap it closed immediately.
                                    if (change.isConsumed || event.type != PointerEventType.Release) {
                                        snapDrawerClosed()
                                    } else {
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
                                    trackingUp = false
                                }
                                break
                            }
                            if (change.isConsumed) {
                                if (trackingUp) {
                                    snapDrawerClosed()
                                    trackingUp = false
                                }
                                continue
                            }
                            val delta = change.position - change.previousPosition
                            totalDx += delta.x
                            totalDy += delta.y

                            if (!trackingUp && abs(totalDy) > viewConfig.touchSlop && abs(totalDy) > abs(totalDx) * 1.25f) {
                                if (totalDy < 0f && !startedInBottomSystemGestureZone) {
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
                    } finally {
                        if (trackingUp && !settledCleanly) {
                            snapDrawerClosed()
                        }
                    }
                }
            },
    ) {
        // Keep workspace composed underneath drawer so AppWidgetHostViews never lose layout
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = drawerClosedFraction.value.coerceIn(0f, 1f)
                    scaleX = homeReturnScale
                    scaleY = homeReturnScale
                }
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
                        userScrollEnabled = dragState?.isDraggingActive != true && directResizeItemId == null,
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
                                                                .filter { it.page == pageIndex && it.type == PixelItemType.WIDGET }
                                                                .flatMap { it.allWidgetIds }
                                                                .forEach { onRemoveWidget(it) }
                                                            val afterRemoval = PixelLayoutEngine.removePage(layoutItems, pageIndex)
                                                            val finalLayout = if (showAtAGlance) {
                                                                PixelLayoutEngine.ensureAtAGlanceItem(
                                                                    items = afterRemoval,
                                                                    cols = gridSize.cols,
                                                                    rows = gridSize.rows,
                                                                    enabled = true,
                                                                )
                                                            } else {
                                                                afterRemoval
                                                            }
                                                            onUpdateLayout(finalLayout)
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

                            // Live rubber-band morphing frame while directly dragging a folder's permanent corner handle
                            val activeDirectBounds = directResizeBounds
                            if (directResizeItemId != null && directResizePage == pageIndex && activeDirectBounds != null) {
                                val frameAccent = if (directResizeBlocked) colorScheme.error else colorScheme.primary
                                val frameShape = RoundedCornerShape(22.dp)
                                Box(
                                    modifier = Modifier
                                        .zIndex(24f)
                                        .offset {
                                            IntOffset(
                                                activeDirectBounds.left.roundToInt(),
                                                activeDirectBounds.top.roundToInt(),
                                            )
                                        }
                                        .size(
                                            with(density) { activeDirectBounds.width.coerceAtLeast(cellW * 0.7f).toDp() },
                                            with(density) { activeDirectBounds.height.coerceAtLeast(cellH * 0.7f).toDp() },
                                        )
                                        .padding(3.dp)
                                        .clip(frameShape)
                                        .background(frameAccent.copy(alpha = 0.12f))
                                        .border(2.2.dp, frameAccent.copy(alpha = 0.9f), frameShape)
                                        .border(1.dp, Color.White.copy(alpha = 0.75f), frameShape),
                                )
                            }

                            // Drag target cell highlight OR Widget Move placement grid
                            if (dragState?.isDraggingActive == true) {
                                val target = currentDropTarget
                                if (target is DragDropTarget.Cell && target.page == pageIndex && target.widgetStackTarget == null) {
                                    val dragged = dragState!!.item
                                    val highlightX = (target.col * cellW).roundToInt()
                                    val highlightY = (target.row * cellH).roundToInt()
                                    val highlightW = with(density) {
                                        val spanX = if (target.folderMergeTarget != null) target.folderMergeTarget.spanX else dragged.spanX
                                        (spanX * cellW).toDp()
                                    }
                                    val highlightH = with(density) {
                                        val spanY = if (target.folderMergeTarget != null) target.folderMergeTarget.spanY else dragged.spanY
                                        (spanY * cellH).toDp()
                                    }
                                    val isCompactMerge = target.folderMergeTarget != null &&
                                        target.folderMergeTarget.spanX == 1 && target.folderMergeTarget.spanY == 1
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
                                                if (isCompactMerge) CircleShape
                                                else RoundedCornerShape(22.dp),
                                            )
                                            .background(boxColor)
                                            .border(
                                                width = 1.5.dp,
                                                color = borderColor,
                                                shape = if (isCompactMerge) CircleShape
                                                else RoundedCornerShape(22.dp),
                                            ),
                                    )
                                }
                            }

                            // Fallback header only during the single-frame migration before AT_A_GLANCE item is persisted
                            if (pageIndex == 0 &&
                                showAtAGlance &&
                                !PixelLayoutEngine.hasExplicitAtAGlance(layoutItems) &&
                                pageWidthPx > 0f &&
                                pageHeightPx > 0f
                            ) {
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
                                        style = atAGlanceStyle,
                                        hapticsEnabled = hapticsEnabled,
                                    )
                                }
                            }

                            // Grid Items on this workspace page (defer until real page bounds exist)
                            if (pageWidthPx > 0f && pageHeightPx > 0f) {
                            pageItems.forEach { item ->
                                key(item.id) {
                                    val morphSpec = remember {
                                        spring<Float>(
                                            dampingRatio = 0.76f,
                                            stiffness = Spring.StiffnessMediumLow,
                                        )
                                    }
                                    val pendingForThis = pendingDropVisual?.takeIf {
                                        it.itemId == item.id && it.page == pageIndex
                                    }
                                    val effCol = pendingForThis?.col ?: item.col
                                    val effRow = pendingForThis?.row ?: item.row
                                    val targetXPx = effCol * cellW
                                    val targetYPx = effRow * cellH
                                    val animX = remember { Animatable(targetXPx) }
                                    val animY = remember { Animatable(targetYPx) }
                                    val isBeingDragged = dragState?.isDraggingActive == true && dragState?.item?.id == item.id
                                    val isInstantPosition = isBeingDragged || justDroppedItemId == item.id
                                    LaunchedEffect(targetXPx, targetYPx, isInstantPosition) {
                                        if (isInstantPosition) {
                                            animX.snapTo(targetXPx)
                                            animY.snapTo(targetYPx)
                                        } else {
                                            launch { animX.animateTo(targetXPx, morphSpec) }
                                            launch { animY.animateTo(targetYPx, morphSpec) }
                                        }
                                    }
                                    val displayXPx = if (isInstantPosition) targetXPx else animX.value
                                    val displayYPx = if (isInstantPosition) targetYPx else animY.value
                                    val animWPx by animateFloatAsState(
                                        targetValue = item.spanX * cellW,
                                        animationSpec = morphSpec,
                                        label = "itemW",
                                    )
                                    val animHPx by animateFloatAsState(
                                        targetValue = item.spanY * cellH,
                                        animationSpec = morphSpec,
                                        label = "itemH",
                                    )
                                    val wDp = with(density) { animWPx.coerceAtLeast(cellW * 0.5f).toDp() }
                                    val hDp = with(density) { animHPx.coerceAtLeast(cellH * 0.5f).toDp() }
                                    val targetCellWDp = with(density) { (item.spanX * cellW).toDp() }
                                    val targetCellHDp = with(density) { (item.spanY * cellH).toDp() }
                                    val isBeingMovedByTap = movingWidgetId == item.id
                                    val isBeingResized = resizingWidgetId == item.id
                                    val isDropMergeTarget = (currentDropTarget as? DragDropTarget.Cell)
                                        ?.folderMergeTarget?.id == item.id
                                    val isStackDropTarget = (currentDropTarget as? DragDropTarget.Cell)
                                        ?.widgetStackTarget?.id == item.id

                                    Box(
                                        modifier = Modifier
                                            .zIndex(if (isBeingResized || directResizeItemId == item.id) 15f else 5f)
                                            .offset { IntOffset(displayXPx.roundToInt(), displayYPx.roundToInt()) }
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
                                                        transitionTargetId = "pixel_home_${item.id}",
                                                        transitionSurface = TargetSurface.HOME_ICON,
                                                        transitionPage = pageIndex,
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
                                                    val hiddenDraggedKey = dragState
                                                        ?.takeIf { it.isDraggingActive && it.sourceFolderId == folder.id }
                                                        ?.item
                                                        ?.appKey
                                                    val displayFolder = remember(folder, hiddenDraggedKey) {
                                                        if (hiddenDraggedKey == null) {
                                                            folder
                                                        } else {
                                                            folder.copy(apps = folder.apps.filterNot { it == hiddenDraggedKey })
                                                        }
                                                    }
                                                    val folderSpringProgress = if (hoveredFolderIdForSpringLoad == folder.id) {
                                                        springLoadProgress.value
                                                    } else {
                                                        0f
                                                    }
                                                    val folderTargetPrefix = "pixel_folder_${item.id}_"
                                                    DisposableEffect(folderTargetPrefix, displayFolder.apps, pageIndex) {
                                                        onDispose {
                                                            AppLaunchTransitionManager.unregisterTargetsByPrefix(folderTargetPrefix)
                                                        }
                                                    }
                                                    PixelFlexibleFolderTile(
                                                        item = item,
                                                        folder = displayFolder,
                                                        appsByKey = appsByKey,
                                                        notificationsByPackage = notificationsByPackage,
                                                        showAppNotifications = showAppNotifications,
                                                        iconSizeDp = iconSizeDp,
                                                        showLabel = showHomeLabels,
                                                        labelColor = contentColor,
                                                        isDropTarget = isDropMergeTarget,
                                                        springLoadProgress = folderSpringProgress,
                                                        hapticsEnabled = hapticsEnabled,
                                                        showPermanentResizeHandle = !isBeingResized && !isBeingDragged && movingWidgetId == null,
                                                        isDirectResizing = directResizeItemId == item.id,
                                                        onDirectResizeStart = {
                                                            resizingWidgetId = null
                                                            directResizeItemId = item.id
                                                            directResizePage = pageIndex
                                                            directResizeBlocked = false
                                                            directResizeBounds = androidx.compose.ui.geometry.Rect(
                                                                left = item.col * cellW,
                                                                top = item.row * cellH,
                                                                right = (item.col + item.spanX) * cellW,
                                                                bottom = (item.row + item.spanY) * cellH,
                                                            )
                                                            HapticUtil.tick(view, currentHapticsEnabled)
                                                        },
                                                        onDirectResizeDrag = { dx, dy ->
                                                            val curBounds = directResizeBounds ?: return@PixelFlexibleFolderTile
                                                            val latestFolderItem = currentLayout.firstOrNull { it.id == item.id }
                                                                ?: return@PixelFlexibleFolderTile
                                                            val maxX = currentGridSize.cols * cellW
                                                            val maxY = currentGridSize.rows * cellH
                                                            val overPull = with(density) { 26.dp.toPx() }
                                                            val minR = curBounds.left + cellW * 0.75f
                                                            val minB = curBounds.top + cellH * 0.75f
                                                            val nextR = rubberBandClamp(curBounds.right + dx, minR, maxX, overPull)
                                                            val nextB = rubberBandClamp(curBounds.bottom + dy, minB, maxY, overPull)
                                                            directResizeBounds = curBounds.copy(right = nextR, bottom = nextB)

                                                            val snapEndCol = (nextR / cellW).roundToInt()
                                                                .coerceIn(latestFolderItem.col + 1, currentGridSize.cols)
                                                            val snapEndRow = (nextB / cellH).roundToInt()
                                                                .coerceIn(latestFolderItem.row + 1, currentGridSize.rows)
                                                            val snapSpanX = (snapEndCol - latestFolderItem.col).coerceAtLeast(1)
                                                            val snapSpanY = (snapEndRow - latestFolderItem.row).coerceAtLeast(1)
                                                            if (snapSpanX != latestFolderItem.spanX || snapSpanY != latestFolderItem.spanY) {
                                                                val valid = PixelLayoutEngine.canPlaceItem(
                                                                    items = currentLayout,
                                                                    page = pageIndex,
                                                                    row = latestFolderItem.row,
                                                                    col = latestFolderItem.col,
                                                                    spanX = snapSpanX,
                                                                    spanY = snapSpanY,
                                                                    cols = currentGridSize.cols,
                                                                    rows = currentGridSize.rows,
                                                                    atAGlanceEnabled = currentShowAtAGlance,
                                                                    ignoreItemId = latestFolderItem.id,
                                                                )
                                                                directResizeBlocked = !valid
                                                                if (valid) {
                                                                    val resized = PixelLayoutEngine.resizeItem(
                                                                        items = currentLayout,
                                                                        itemId = latestFolderItem.id,
                                                                        newRow = latestFolderItem.row,
                                                                        newCol = latestFolderItem.col,
                                                                        newSpanX = snapSpanX,
                                                                        newSpanY = snapSpanY,
                                                                        cols = currentGridSize.cols,
                                                                        rows = currentGridSize.rows,
                                                                        atAGlanceEnabled = currentShowAtAGlance,
                                                                        autoAnchorInward = false,
                                                                    )
                                                                    if (resized != null) {
                                                                        HapticUtil.tick(view, currentHapticsEnabled)
                                                                        onUpdateLayout(resized)
                                                                    }
                                                                }
                                                            } else {
                                                                directResizeBlocked = false
                                                            }
                                                        },
                                                        onDirectResizeEnd = {
                                                            directResizeItemId = null
                                                            directResizePage = -1
                                                            directResizeBounds = null
                                                            directResizeBlocked = false
                                                        },
                                                        onBoundsChanged = { bounds ->
                                                            folderBoundsById[folder.id] = bounds
                                                            val androidRect = Rect(
                                                                bounds.left.toInt(),
                                                                bounds.top.toInt(),
                                                                bounds.right.toInt(),
                                                                bounds.bottom.toInt(),
                                                            )
                                                            displayFolder.apps.forEach { memberKey ->
                                                                val memberApp = appsByKey[memberKey] ?: return@forEach
                                                                AppLaunchTransitionManager.registerTarget(
                                                                    targetId = "${folderTargetPrefix}${memberApp.key}",
                                                                    packageName = memberApp.packageName,
                                                                    componentKey = memberApp.key,
                                                                    surface = TargetSurface.HOME_FOLDER,
                                                                    page = pageIndex,
                                                                    bounds = androidRect,
                                                                    alwaysVisible = false,
                                                                )
                                                            }
                                                        },
                                                        onHoldingAnyChanged = { isHoldingAnyTile = it },
                                                        onOpenFolder = { bounds ->
                                                            activeFolderSourceBounds = bounds
                                                            isSpringLoadEntryGrace = false
                                                            activeFolderId = folder.id
                                                        },
                                                        onLaunchApp = onLaunch,
                                                        onDragStarted = { rootPt, widthPx, heightPx, grabOffset ->
                                                            isHoldingAnyTile = false
                                                            resizingWidgetId = null
                                                            directResizeItemId = null
                                                            directResizeBounds = null
                                                            dragState = PixelDragState(
                                                                item = item,
                                                                pointerInRoot = rootPt,
                                                                startPointerInRoot = rootPt,
                                                                isDraggingActive = true,
                                                                widgetWidthPx = widthPx,
                                                                widgetHeightPx = heightPx,
                                                                grabOffsetFromCenterPx = grabOffset,
                                                            )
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
                                                PixelWidgetStackCell(
                                                    item = item,
                                                    app = app,
                                                    appWidgetManager = appWidgetManager,
                                                    hapticsEnabled = hapticsEnabled,
                                                    isResizing = isBeingResized,
                                                    isStackDropTarget = isStackDropTarget,
                                                    iconSizeDp = iconSizeDp,
                                                    contentColor = contentColor,
                                                    targetWidthDp = ((targetCellWDp.value - 8f).toInt()).coerceAtLeast(1),
                                                    targetHeightDp = ((targetCellHDp.value - 8f).toInt()).coerceAtLeast(1),
                                                    onHoldingChanged = { isHoldingAnyTile = it },
                                                    onLongPressMenu = {
                                                        isHoldingAnyTile = false
                                                        widgetMenuForItem = item
                                                    },
                                                    onStackIndexChanged = { newIdx ->
                                                        onUpdateLayout(
                                                            PixelLayoutEngine.setActiveStackIndex(
                                                                items = currentLayout,
                                                                itemId = item.id,
                                                                newIndex = newIdx,
                                                            ),
                                                        )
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
                                                )
                                            }

                                            PixelItemType.AT_A_GLANCE -> {
                                                if (showAtAGlance) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .padding(horizontal = 6.dp),
                                                        contentAlignment = Alignment.CenterStart,
                                                    ) {
                                                        PixelAtAGlance(
                                                            contentColor = contentColor,
                                                            nowPlayingEnabled = nowPlayingEnabled,
                                                            onOpenAgenda = onOpenAgenda,
                                                            style = atAGlanceStyle,
                                                            hapticsEnabled = hapticsEnabled,
                                                            isResizing = isBeingResized,
                                                            onHoldingChanged = { isHoldingAnyTile = it },
                                                            onLongPressMenu = {
                                                                isHoldingAnyTile = false
                                                                dragState = null
                                                                menuForItem = item
                                                            },
                                                            onDragStarted = { rootPt, widthPx, heightPx, grabOffset ->
                                                                isHoldingAnyTile = false
                                                                resizingWidgetId = null
                                                                directResizeItemId = null
                                                                directResizeBounds = null
                                                                dragState = PixelDragState(
                                                                    item = item,
                                                                    pointerInRoot = rootPt,
                                                                    startPointerInRoot = rootPt,
                                                                    isDraggingActive = true,
                                                                    widgetWidthPx = widthPx,
                                                                    widgetHeightPx = heightPx,
                                                                    grabOffsetFromCenterPx = grabOffset,
                                                                )
                                                            },
                                                            onDragEnded = { finishActiveDrag() },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            }

                            // HyperOS 4 / ColorOS Flux Live Morphing Resize Overlay (Widgets & Flexible Folders)
                            if (resizingWidgetId != null && pageWidthPx > 0f && pageHeightPx > 0f) {
                                val resizingItem = pageItems.firstOrNull { it.id == resizingWidgetId }
                                if (resizingItem != null) {
                                    PixelFluxResizeOverlay(
                                        item = resizingItem,
                                        pageIndex = pageIndex,
                                        pageWidthPx = pageWidthPx,
                                        pageHeightPx = pageHeightPx,
                                        cellW = cellW,
                                        cellH = cellH,
                                        gridSize = gridSize,
                                        showAtAGlance = showAtAGlance,
                                        layoutItems = layoutItems,
                                        hapticsEnabled = hapticsEnabled,
                                        onCommitResize = { newRow, newCol, newSpanX, newSpanY, autoAnchor ->
                                            resizeActivityTick++
                                            val resized = PixelLayoutEngine.resizeItem(
                                                items = currentLayout,
                                                itemId = resizingItem.id,
                                                newRow = newRow,
                                                newCol = newCol,
                                                newSpanX = newSpanX,
                                                newSpanY = newSpanY,
                                                cols = gridSize.cols,
                                                rows = gridSize.rows,
                                                atAGlanceEnabled = showAtAGlance,
                                                autoAnchorInward = autoAnchor,
                                            )
                                            if (resized != null) {
                                                HapticUtil.tick(view, hapticsEnabled)
                                                onUpdateLayout(resized)
                                                true
                                            } else {
                                                false
                                            }
                                        },
                                        onInteraction = { resizeActivityTick++ },
                                        onFinish = { resizingWidgetId = null },
                                    )
                                }
                            }

                            // Widget Move placement grid rendered ON TOP of items so large widgets never block target cells
                            if (movingWidgetId != null && pageWidthPx > 0f && pageHeightPx > 0f) {
                                val movingItem = layoutItems.find { it.id == movingWidgetId }
                                if (movingItem != null) {
                                    val minRow = PixelLayoutEngine.effectiveReservedTopRows(layoutItems, pageIndex, showAtAGlance)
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
                                                            transitionTargetId = "pixel_dock_${item.id}",
                                                            transitionSurface = TargetSurface.DOCK,
                                                            transitionPage = 0,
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
                                                        val hiddenDraggedKey = dragState
                                                            ?.takeIf { it.isDraggingActive && it.sourceFolderId == folder.id }
                                                            ?.item
                                                            ?.appKey
                                                        val displayFolder = remember(folder, hiddenDraggedKey) {
                                                            if (hiddenDraggedKey == null) {
                                                                folder
                                                            } else {
                                                                folder.copy(apps = folder.apps.filterNot { it == hiddenDraggedKey })
                                                            }
                                                        }
                                                        val hasNotif = showAppNotifications && displayFolder.apps.any { key ->
                                                            val pkg = appsByKey[key]?.packageName ?: return@any false
                                                            !notificationsByPackage[pkg].isNullOrEmpty()
                                                        }
                                                        val dockFolderSpringProgress = if (hoveredFolderIdForSpringLoad == folder.id) {
                                                            springLoadProgress.value
                                                        } else {
                                                            0f
                                                        }
                                                        val dockFolderPrefix = "pixel_dock_folder_${item.id}_"
                                                        DisposableEffect(dockFolderPrefix, displayFolder.apps) {
                                                            onDispose {
                                                                AppLaunchTransitionManager.unregisterTargetsByPrefix(dockFolderPrefix)
                                                            }
                                                        }
                                                        PixelGridFolderTile(
                                                            item = item,
                                                            folder = displayFolder,
                                                            appsByKey = appsByKey,
                                                            iconSizeDp = iconSizeDp,
                                                            showLabel = showDockLabels,
                                                            labelColor = contentColor,
                                                            hasNotification = hasNotif,
                                                            isDropTarget = isMerge,
                                                            springLoadProgress = dockFolderSpringProgress,
                                                            hapticsEnabled = hapticsEnabled,
                                                            onBoundsChanged = { bounds ->
                                                                folderBoundsById[folder.id] = bounds
                                                                val androidRect = Rect(
                                                                    bounds.left.toInt(),
                                                                    bounds.top.toInt(),
                                                                    bounds.right.toInt(),
                                                                    bounds.bottom.toInt(),
                                                                )
                                                                displayFolder.apps.forEach { memberKey ->
                                                                    val memberApp = appsByKey[memberKey] ?: return@forEach
                                                                    AppLaunchTransitionManager.registerTarget(
                                                                        targetId = "${dockFolderPrefix}${memberApp.key}",
                                                                        packageName = memberApp.packageName,
                                                                        componentKey = memberApp.key,
                                                                        surface = TargetSurface.HOME_FOLDER,
                                                                        page = 0,
                                                                        bounds = androidRect,
                                                                        alwaysVisible = true,
                                                                    )
                                                                }
                                                            },
                                                            onHoldingAnyChanged = { isHoldingAnyTile = it },
                                                            onOpenFolder = { bounds ->
                                                                activeFolderSourceBounds = bounds
                                                                isSpringLoadEntryGrace = false
                                                                activeFolderId = folder.id
                                                            },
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

                                                PixelItemType.WIDGET,
                                                PixelItemType.AT_A_GLANCE,
                                                -> Unit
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
                    ScopedThemeOverride(LauncherThemeObject.HOME_SEARCH.key) {
                        val searchColorScheme = MaterialTheme.colorScheme
                        val searchGlassActive = LocalGlassThemeActive.current
                        val searchOledActive = LocalOledThemeActive.current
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
                                    tint = searchColorScheme.primary,
                                    modifier = Modifier.size(21.dp),
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.pixel_search_bar_hint),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = searchColorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = onOpenAgenda) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarToday,
                                        contentDescription = stringResource(R.string.pixel_agenda_shortcut),
                                        tint = searchColorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                IconButton(onClick = { settleDrawer(true) }) {
                                    Icon(
                                        imageVector = Icons.Filled.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.pixel_open_drawer),
                                        tint = searchColorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (searchGlassActive) {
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
                                color = if (searchOledActive) Color.Black else searchColorScheme.surfaceVariant.copy(alpha = 0.85f),
                                border = BorderStroke(
                                    1.dp,
                                    if (searchOledActive) Color(0xFF262626) else dynamicBorderColor(alpha = 0.18f),
                                ),
                                tonalElevation = if (searchOledActive) 0.dp else 3.dp,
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
            }

            // Active Drag Top Drop Bar: Remove & Uninstall (hidden while folder overlay is open)
            AnimatedVisibility(
                visible = dragState?.isDraggingActive == true && activeFolderId == null,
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
                        color = when {
                            removeHover -> colorScheme.secondaryContainer
                            isOledActive -> Color.Black
                            else -> colorScheme.surface.copy(alpha = 0.9f)
                        },
                        border = BorderStroke(
                            width = if (removeHover) 2.dp else 1.dp,
                            color = if (removeHover) colorScheme.primary else dynamicBorderColor(alpha = 0.25f),
                        ),
                        tonalElevation = if (isOledActive) 0.dp else 6.dp,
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
                            color = when {
                                uninstallHover -> colorScheme.errorContainer
                                isOledActive -> Color.Black
                                else -> colorScheme.surface.copy(alpha = 0.9f)
                            },
                            border = BorderStroke(
                                width = if (uninstallHover) 2.dp else 1.dp,
                                color = if (uninstallHover) colorScheme.error else dynamicBorderColor(alpha = 0.25f),
                            ),
                            tonalElevation = if (isOledActive) 0.dp else 6.dp,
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
        val drawerAppsList = remember(appsByKey) { appsByKey.values.toList() }
        PixelAppDrawer(
            visible = drawerVisible,
            allApps = drawerAppsList,
            hiddenApps = hiddenApps,
            favoriteKeys = favoriteKeys,
            nameOverrides = nameOverrides,
            notificationsByPackage = notificationsByPackage,
            cols = gridSize.cols,
            iconSizeDp = iconSizeDp,
            showSuggestedApps = showSuggestedApps,
            showAppNotifications = showAppNotifications,
            drawerLiquidGlass = drawerLiquidGlass,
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

        HomeReturnBottomExitOverlay(modifier = Modifier.zIndex(45f))

        // Single-Window In-Root Folder Overlay (below floating drag ghost for continuous drag-in/drag-out)
        val activeFolder = activeFolderId?.let { foldersById[it] }
        PixelFolderOverlay(
            activeFolder = activeFolder,
            appsByKey = appsByKey,
            nameOverrides = nameOverrides,
            notificationsByPackage = notificationsByPackage,
            showAppNotifications = showAppNotifications,
            hapticsEnabled = hapticsEnabled,
            sourceBoundsInWindow = activeFolderSourceBounds,
            draggedAppKey = dragState
                ?.takeIf { it.isDraggingActive && it.item.type == PixelItemType.APP }
                ?.item
                ?.appKey,
            dragPointerInWindow = dragState
                ?.takeIf { it.isDraggingActive && it.item.type == PixelItemType.APP }
                ?.pointerInRoot,
            isSpringLoadGrace = isSpringLoadEntryGrace,
            onStartDragAppFromFolder = { folder, targetApp, ptrWin ->
                isHoldingAnyTile = false
                isSpringLoadEntryGrace = false
                dragState = PixelDragState(
                    item = PixelGridItem(
                        id = "folder_drag_${folder.id}_${targetApp.key}",
                        type = PixelItemType.APP,
                        page = pagerState.currentPage,
                        row = 0,
                        col = 0,
                        appKey = targetApp.key,
                    ),
                    pointerInRoot = ptrWin,
                    startPointerInRoot = ptrWin,
                    isDraggingActive = true,
                    sourceFolderId = folder.id,
                )
            },
            onFolderCardBoundsChanged = { bounds -> openFolderCardBounds = bounds },
            onHoverSlotChanged = { slotIdx -> openFolderHoverIndex = slotIdx },
            onDismiss = {
                activeFolderId = null
                activeFolderSourceBounds = null
                isSpringLoadEntryGrace = false
                openFolderHoverIndex = null
            },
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
            modifier = Modifier.zIndex(35f),
        )

        // Floating Ghost Under Finger While Dragging (above drawer, folder overlay, and workspace)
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
        val widgetGhostScale by animateFloatAsState(
            targetValue = if (hoveredStackTargetId != null) 0.94f else 1.03f,
            animationSpec = spring(
                dampingRatio = 0.72f,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "widgetGhostScale",
        )
        if (ghostDrag != null && ghostDrag.isDraggingActive) {
            val isWidget = ghostDrag.item.type == PixelItemType.WIDGET
            val isAtAGlance = ghostDrag.item.type == PixelItemType.AT_A_GLANCE
            val isExpandedFolder = ghostDrag.item.type == PixelItemType.FOLDER &&
                (ghostDrag.item.spanX > 1 || ghostDrag.item.spanY > 1)
            val usesFullBounds = isWidget || isExpandedFolder || isAtAGlance
            val fullW = if (ghostDrag.widgetWidthPx > 0f) ghostDrag.widgetWidthPx else with(density) { 180.dp.toPx() }
            val fullH = if (ghostDrag.widgetHeightPx > 0f) ghostDrag.widgetHeightPx else with(density) { 96.dp.toPx() }
            val halfW = if (usesFullBounds) fullW * 0.5f else with(density) { (iconSizeDp.dp * 0.65f).toPx() }
            val halfH = if (usesFullBounds) fullH * 0.5f else with(density) { (iconSizeDp.dp * 0.65f).toPx() }
            val anchorOffset = if (usesFullBounds) ghostDrag.grabOffsetFromCenterPx else Offset.Zero
            Box(
                modifier = Modifier
                    .zIndex(45f)
                    .offset {
                        IntOffset(
                            (ghostDrag.pointerInRoot.x - rootOffsetInWindow.x - anchorOffset.x - halfW).roundToInt(),
                            (ghostDrag.pointerInRoot.y - rootOffsetInWindow.y - anchorOffset.y - halfH).roundToInt(),
                        )
                    }
                    .graphicsLayer {
                        scaleX = if (usesFullBounds) widgetGhostScale else dragLiftScale
                        scaleY = if (usesFullBounds) widgetGhostScale else dragLiftScale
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
                            if (isExpandedFolder) {
                                val wDp = with(density) { fullW.toDp() }
                                val hDp = with(density) { fullH.toDp() }
                                Box(modifier = Modifier.size(wDp, hDp)) {
                                    PixelFlexibleFolderTile(
                                        item = ghostDrag.item,
                                        folder = folder,
                                        appsByKey = appsByKey,
                                        notificationsByPackage = notificationsByPackage,
                                        showAppNotifications = showAppNotifications,
                                        iconSizeDp = iconSizeDp,
                                        showLabel = showHomeLabels,
                                        labelColor = contentColor,
                                        isDropTarget = false,
                                        hapticsEnabled = false,
                                        showPermanentResizeHandle = false,
                                        onHoldingAnyChanged = {},
                                        onOpenFolder = {},
                                        onLaunchApp = { _, _ -> },
                                        onDragStarted = { _, _, _, _ -> },
                                        onDragEnded = {},
                                        onLongPressMenu = {},
                                    )
                                }
                            } else {
                                PixelFolderIcon(
                                    folder = folder,
                                    appsByKey = appsByKey,
                                    sizeDp = iconSizeDp,
                                )
                            }
                        }
                    }

                    PixelItemType.WIDGET -> {
                        val wDp = with(density) { fullW.toDp() }
                        val hDp = with(density) { fullH.toDp() }
                        val activeWid = ghostDrag.item.activeWidgetId
                        val isNowPlayingGhost = remember(activeWid) {
                            runCatching {
                                appWidgetManager.getAppWidgetInfo(activeWid)?.provider?.className ==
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

                    PixelItemType.AT_A_GLANCE -> {
                        val wDp = with(density) { fullW.toDp() }
                        val hDp = with(density) { fullH.toDp() }
                        val ghostShape = RoundedCornerShape(18.dp)
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .size(wDp, hDp)
                                .clip(ghostShape)
                                .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.28f))
                                .border(1.5.dp, colorScheme.primary.copy(alpha = 0.8f), ghostShape)
                                .padding(horizontal = 6.dp),
                        ) {
                            PixelAtAGlance(
                                contentColor = contentColor,
                                nowPlayingEnabled = nowPlayingEnabled,
                                onOpenAgenda = {},
                                style = atAGlanceStyle,
                                hapticsEnabled = false,
                                isPreviewGhost = true,
                            )
                        }
                    }
                }
            }
        }

        // Context Menu for Home/Dock App or Folder
        menuForItem?.let { item ->
            when (item.type) {
                PixelItemType.APP -> {
                    val target = item.appKey?.let { appsByKey[it] }
                    if (target != null) {
                        val displayName = nameOverrides[target.key] ?: target.label
                        val isFav = target.key in favoriteKeys
                        ScopedThemeOverride(LauncherThemeObject.MENUS_DIALOGS.key) {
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
                        }
                    } else {
                        menuForItem = null
                    }
                }

                PixelItemType.FOLDER -> {
                    val folder = item.folderId?.let { foldersById[it] }
                    if (folder != null) {
                        PixelFolderContextDialog(
                            folder = folder,
                            canResize = item.page >= 0,
                            onResize = {
                                menuForItem = null
                                resizingWidgetId = item.id
                                resizeActivityTick++
                            },
                            onOpen = {
                                menuForItem = null
                                activeFolderSourceBounds = folderBoundsById[folder.id]
                                isSpringLoadEntryGrace = false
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

                PixelItemType.AT_A_GLANCE -> {
                    ScopedThemeOverride(LauncherThemeObject.MENUS_DIALOGS.key) {
                        PixelAtAGlanceMenuDialog(
                            onOpenStyle = {
                                menuForItem = null
                                onOpenAtAGlanceStyle()
                            },
                            onResize = {
                                menuForItem = null
                                resizingWidgetId = item.id
                                resizeActivityTick++
                            },
                            onMove = {
                                menuForItem = null
                                movingWidgetId = item.id
                            },
                            onOpenAgenda = {
                                menuForItem = null
                                onOpenAgenda()
                            },
                            onRemove = {
                                menuForItem = null
                                onDisableAtAGlance()
                            },
                            onDismiss = { menuForItem = null },
                        )
                    }
                }
            }
        }

        // Widget / Widget Stack Long-Press Action Dialog
        widgetMenuForItem?.let { wItem ->
            val activeWid = wItem.activeWidgetId
            val provider = remember(activeWid) {
                runCatching { appWidgetManager.getAppWidgetInfo(activeWid) }.getOrNull()
            }
            PixelWidgetMenuDialog(
                isStack = wItem.isWidgetStack,
                stackCount = wItem.allWidgetIds.size,
                hasConfigure = provider?.configure != null,
                onEditStack = {
                    widgetMenuForItem = null
                    stackEditorItemId = wItem.id
                },
                onAddWidgetToStack = {
                    widgetMenuForItem = null
                    widgetActions.onAddWidgetToStack(wItem.id)
                },
                onResize = {
                    widgetMenuForItem = null
                    resizingWidgetId = wItem.id
                    resizeActivityTick++
                },
                onMove = {
                    widgetMenuForItem = null
                    movingWidgetId = wItem.id
                },
                onConfigure = {
                    widgetMenuForItem = null
                    widgetActions.onWidgetSettings(activeWid)
                },
                onAppInfo = {
                    widgetMenuForItem = null
                    widgetActions.onAppInfo(activeWid)
                },
                onRemove = {
                    widgetMenuForItem = null
                    val idsToDelete = wItem.allWidgetIds
                    onUpdateLayout(layoutItems.filterNot { it.id == wItem.id })
                    idsToDelete.forEach { wid -> if (wid > 0) onRemoveWidget(wid) }
                },
                onDismiss = { widgetMenuForItem = null },
            )
        }

        // Widget Stack Editor Dialog (reorder, extract, remove, or add widgets to stack)
        val activeStackEditorItem = stackEditorItemId?.let { id -> layoutItems.firstOrNull { it.id == id } }
        if (activeStackEditorItem != null && activeStackEditorItem.type == PixelItemType.WIDGET) {
            PixelWidgetStackEditorDialog(
                stackItem = activeStackEditorItem,
                appWidgetManager = appWidgetManager,
                hapticsEnabled = hapticsEnabled,
                onSelectActiveIndex = { idx ->
                    onUpdateLayout(
                        PixelLayoutEngine.setActiveStackIndex(
                            items = layoutItems,
                            itemId = activeStackEditorItem.id,
                            newIndex = idx,
                        ),
                    )
                },
                onReorder = { newOrder, activeWid ->
                    onUpdateLayout(
                        PixelLayoutEngine.reorderWidgetStack(
                            items = layoutItems,
                            itemId = activeStackEditorItem.id,
                            newOrder = newOrder,
                            activeWidgetId = activeWid,
                        ),
                    )
                },
                onUnstackWidget = { wid ->
                    val updated = PixelLayoutEngine.unstackWidget(
                        items = layoutItems,
                        stackItemId = activeStackEditorItem.id,
                        widgetIdToExtract = wid,
                        cols = gridSize.cols,
                        rows = gridSize.rows,
                        atAGlanceEnabled = showAtAGlance,
                    )
                    onUpdateLayout(updated)
                    val remaining = updated.firstOrNull { it.id == activeStackEditorItem.id }
                    if (remaining == null || !remaining.isWidgetStack) {
                        stackEditorItemId = null
                    }
                },
                onRemoveWidgetFromStack = { wid ->
                    val updated = PixelLayoutEngine.removeWidgetById(layoutItems, wid)
                    onUpdateLayout(updated)
                    onRemoveWidget(wid)
                    val remaining = updated.firstOrNull { it.id == activeStackEditorItem.id }
                    if (remaining == null || !remaining.isWidgetStack) {
                        stackEditorItemId = null
                    }
                },
                onAddWidgetToStack = {
                    widgetActions.onAddWidgetToStack(activeStackEditorItem.id)
                },
                onDismiss = { stackEditorItemId = null },
            )
        }

        editAppTarget?.let { target ->
            val currentName = nameOverrides[target.key] ?: target.label
            ScopedThemeOverride(LauncherThemeObject.MENUS_DIALOGS.key) {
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
    transitionTargetId: String = "pixel_app_${item.id}",
    transitionSurface: TargetSurface = TargetSurface.HOME_ICON,
    transitionPage: Int = 0,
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
    var iconWindowBounds by remember { mutableStateOf<Rect?>(null) }
    var rootBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var isHolding by remember { mutableStateOf(false) }
    val dragThresholdPx = with(density) { 10.dp.toPx() }
    val (returnAlpha, returnScale) = rememberIconReturnVisuals(transitionTargetId)

    DisposableEffect(transitionTargetId) {
        onDispose { AppLaunchTransitionManager.unregisterTarget(transitionTargetId) }
    }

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
                onTap = { onLaunch(iconWindowBounds ?: itemBounds) },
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
            modifier = Modifier
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val b = coords.boundsInWindow()
                        val r = Rect(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                        iconWindowBounds = r
                        AppLaunchTransitionManager.registerTarget(
                            targetId = transitionTargetId,
                            packageName = appInfo.packageName,
                            componentKey = appInfo.key,
                            surface = transitionSurface,
                            page = transitionPage,
                            bounds = r,
                        )
                    }
                }
                .graphicsLayer {
                    val combinedScale = tileScale * returnScale
                    scaleX = combinedScale
                    scaleY = combinedScale
                    alpha = returnAlpha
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
    springLoadProgress: Float = 0f,
    hapticsEnabled: Boolean,
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onHoldingAnyChanged: (Boolean) -> Unit = {},
    onOpenFolder: (androidx.compose.ui.geometry.Rect) -> Unit,
    onDragStarted: (Offset) -> Unit,
    onDragEnded: () -> Unit,
    onLongPressMenu: () -> Unit,
) {
    val density = LocalDensity.current
    val clampedIconSize = iconSizeDp.coerceIn(36, 96)

    var rootBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var isHolding by remember { mutableStateOf(false) }
    val dragThresholdPx = with(density) { 10.dp.toPx() }
    val currentOnBoundsChanged by rememberUpdatedState(onBoundsChanged)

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
            .onGloballyPositioned { coords ->
                val win = coords.boundsInWindow()
                rootBounds = win
                currentOnBoundsChanged(win)
            }
            .pixelTileDragGestures(
                key1 = item.id,
                key2 = folder.id,
                hapticsEnabled = hapticsEnabled,
                dragThresholdPx = dragThresholdPx,
                rootBoundsProvider = { rootBounds },
                onHoldingChanged = { isHolding = it },
                onHoldingAnyChanged = onHoldingAnyChanged,
                onTap = { onOpenFolder(rootBounds) },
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
            springLoadProgress = springLoadProgress,
            modifier = Modifier.graphicsLayer {
                scaleX = holdScale
                scaleY = holdScale
            },
        )
        if (showLabel) {
            if (folder.name.isNotBlank()) {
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
            } else {
                Spacer(modifier = Modifier.height(17.dp))
            }
        }
    }
}

@Composable
private fun PixelFolderContextDialog(
    folder: Folder,
    canResize: Boolean,
    onResize: () -> Unit,
    onOpen: () -> Unit,
    onDissolve: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.FolderOpen, contentDescription = null) },
        title = { Text(folder.name.ifBlank { stringResource(R.string.pixel_folder_default_name) }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (canResize) {
                    TextButtonRow(
                        icon = Icons.Filled.OpenInFull,
                        label = stringResource(R.string.pixel_folder_resize),
                        onClick = onResize,
                    )
                }
                TextButtonRow(
                    icon = Icons.Filled.FolderOpen,
                    label = stringResource(R.string.pixel_folder_open),
                    onClick = onOpen,
                )
                TextButtonRow(
                    icon = Icons.Filled.Layers,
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
    isStack: Boolean,
    stackCount: Int,
    hasConfigure: Boolean,
    onEditStack: () -> Unit,
    onAddWidgetToStack: () -> Unit,
    onResize: () -> Unit,
    onMove: () -> Unit,
    onConfigure: () -> Unit,
    onAppInfo: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(if (isStack) Icons.Filled.Layers else Icons.Filled.Tune, contentDescription = null) },
        title = {
            Text(
                text = if (isStack) {
                    "${stringResource(R.string.pixel_widget_stack_title)} ($stackCount)"
                } else {
                    stringResource(R.string.pixel_widget_options)
                },
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isStack) {
                    TextButtonRow(
                        icon = Icons.Filled.Layers,
                        label = stringResource(R.string.pixel_widget_stack_edit),
                        onClick = onEditStack,
                    )
                }
                TextButtonRow(
                    icon = Icons.Filled.Add,
                    label = stringResource(R.string.pixel_widget_stack_add),
                    onClick = onAddWidgetToStack,
                )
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
                    label = stringResource(if (isStack) R.string.pixel_widget_stack_remove_all else R.string.pixel_drop_remove),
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
private fun PixelAtAGlanceMenuDialog(
    onOpenStyle: () -> Unit,
    onResize: () -> Unit,
    onMove: () -> Unit,
    onOpenAgenda: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.CalendarToday, contentDescription = null) },
        title = { Text(stringResource(R.string.pixel_at_a_glance_options)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButtonRow(
                    icon = Icons.Filled.Tune,
                    label = stringResource(R.string.pixel_at_a_glance_style),
                    onClick = onOpenStyle,
                )
                TextButtonRow(
                    icon = Icons.Filled.OpenInFull,
                    label = stringResource(R.string.pixel_at_a_glance_resize),
                    onClick = onResize,
                )
                TextButtonRow(
                    icon = Icons.Filled.OpenWith,
                    label = stringResource(R.string.pixel_at_a_glance_move),
                    onClick = onMove,
                )
                TextButtonRow(
                    icon = Icons.Filled.CalendarToday,
                    label = stringResource(R.string.pixel_at_a_glance_open_agenda),
                    onClick = onOpenAgenda,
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
