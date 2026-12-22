// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.app.WallpaperManager
import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.provider.Settings
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toRect
import dev.viagaralauncher.BuildConfig
import dev.viagaralauncher.R
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.LauncherThemeObject
import dev.viagaralauncher.notification.AppNotificationItem
import dev.viagaralauncher.root.AppRootInspector
import dev.viagaralauncher.root.ShizukuBridge
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.applist.AppInspectionTarget
import dev.viagaralauncher.ui.applist.AppRootInspectorOverlay
import dev.viagaralauncher.ui.applist.ProcessesPageContent
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.common.AppMenuDialog
import dev.viagaralauncher.ui.common.AppMenuItem
import dev.viagaralauncher.ui.common.EditAppDialog
import dev.viagaralauncher.ui.theme.LocalActiveThemeId
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.LocalObjectThemeOverrides
import dev.viagaralauncher.ui.theme.LocalOledThemeActive
import dev.viagaralauncher.ui.theme.ScopedThemeIdOverride
import dev.viagaralauncher.ui.theme.ScopedThemeOverride
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface
import dev.viagaralauncher.ui.theme.glass.LiveBackdropGlassPill
import dev.viagaralauncher.ui.theme.glass.WallpaperGlassProvider
import dev.viagaralauncher.util.AppUninstallManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Pixel-style full-screen vertical app drawer with Material You search bar pill,
 * optional Suggested Apps row, multi-column A-Z icon grid, right-edge fast letter
 * scrubber with floating preview bubble, pull-down-to-close physics, and optional
 * Root/Shizuku Processes page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PixelAppDrawer(
    visible: Boolean,
    allApps: List<AppInfo>,
    hiddenApps: Set<String>,
    favoriteKeys: Set<String>,
    nameOverrides: Map<String, String>,
    notificationsByPackage: Map<String, List<AppNotificationItem>>,
    cols: Int,
    iconSizeDp: Int,
    showSuggestedApps: Boolean,
    showAppNotifications: Boolean,
    hapticsEnabled: Boolean,
    appInspectorEnabled: Boolean,
    drawerLiquidGlass: Boolean = false,
    dimWallpaperAlpha: Float,
    closedFractionProvider: () -> Float,
    onDragFractionDeltaPx: (Float) -> Unit,
    onSettleDrawer: (open: Boolean, initialVelFraction: Float) -> Unit,
    onDismiss: () -> Unit,
    onLaunch: (AppInfo, Rect?) -> Unit,
    onAddToHome: (AppInfo) -> Unit,
    onDragStartToHome: (AppInfo, Offset) -> Unit = { _, _ -> },
    onToggleFavorite: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    onRenameApp: (AppInfo, String?) -> Unit,
    onChangeAppIcon: (AppInfo) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNetworkMonitor: () -> Unit,
    onOpenWallpapers: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current
    val isOledActive = LocalOledThemeActive.current

    val shizukuStatus by ShizukuBridge.status.collectAsState()
    val processesAvailable = remember(shizukuStatus, visible, appInspectorEnabled) {
        appInspectorEnabled && AppRootInspector.isPrivilegePossible(context)
    }

    var searchQuery by remember { mutableStateOf("") }
    var menuForApp by remember { mutableStateOf<AppInfo?>(null) }
    var editAppTarget by remember { mutableStateOf<AppInfo?>(null) }
    var inspectorTarget by remember { mutableStateOf<AppInspectionTarget?>(null) }
    var overflowMenuOpen by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    var viewportHeightPx by remember { mutableIntStateOf(1) }
    var pullingDrawerDown by remember { mutableStateOf(false) }
    var gestureStartedAtTop by remember { mutableStateOf(false) }
    var isScrubbingAlphabet by remember { mutableStateOf(false) }
    var activeScrubLetter by remember { mutableStateOf<Char?>(null) }
    val currentClosedFractionProvider by rememberUpdatedState(closedFractionProvider)
    val isDrawerClosed by remember {
        derivedStateOf { currentClosedFractionProvider() >= 0.999f }
    }
    // Warm-mount the drawer off-screen shortly after launcher startup and keep it alive
    // between open/close cycles (zero cold recomposition lag, zero draw/touch cost while hidden).
    var hasMountedDrawer by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(350L)
        hasMountedDrawer = true
    }
    if (visible || !isDrawerClosed) {
        hasMountedDrawer = true
    }

    val pagerState = rememberPagerState(pageCount = { if (processesAvailable) 2 else 1 })

    LaunchedEffect(visible) {
        if (!visible) {
            searchQuery = ""
            focusManager.clearFocus()
            overflowMenuOpen = false
            menuForApp = null
            editAppTarget = null
            inspectorTarget = null
            pullingDrawerDown = false
            isScrubbingAlphabet = false
            activeScrubLetter = null
        }
    }

    LaunchedEffect(isDrawerClosed, visible) {
        if (isDrawerClosed && !visible && listState.firstVisibleItemIndex != 0 ||
            (isDrawerClosed && !visible && listState.firstVisibleItemScrollOffset != 0)
        ) {
            listState.scrollToItem(0)
        }
    }

    val nestedScrollConnection = remember(viewportHeightPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) {
                    // Intercept downward pull at the top BEFORE Android 12+ stretch OverscrollEffect
                    // absorbs it, so closing the drawer from the top always works on the very first pull.
                    if (!pullingDrawerDown &&
                        gestureStartedAtTop &&
                        available.y > 0f &&
                        !listState.canScrollBackward
                    ) {
                        pullingDrawerDown = true
                    }
                    if (pullingDrawerDown) {
                        if (available.y < 0f) {
                            val vh = viewportHeightPx.toFloat().coerceAtLeast(1f)
                            val maxUpPx = currentClosedFractionProvider() * vh
                            if (maxUpPx <= 0.5f) {
                                pullingDrawerDown = false
                                return Offset.Zero
                            }
                            if (-available.y >= maxUpPx) {
                                onDragFractionDeltaPx(-maxUpPx)
                                pullingDrawerDown = false
                                return Offset(0f, -maxUpPx)
                            }
                        }
                        onDragFractionDeltaPx(available.y)
                        return Offset(0f, available.y)
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // Only disable top-close for this gesture when user intentionally scrolled down
                // into the app list (ignore minor 1-2px thumb wobble).
                if (consumed.y < -8f) {
                    gestureStartedAtTop = false
                }
                if (gestureStartedAtTop &&
                    available.y > 0f &&
                    source == NestedScrollSource.UserInput &&
                    !listState.canScrollBackward
                ) {
                    pullingDrawerDown = true
                    onDragFractionDeltaPx(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                gestureStartedAtTop = false
                val cf = currentClosedFractionProvider()
                // Only hijack fling when actively pulling the drawer closed; never swallow a
                // normal list scroll fling right after opening while the open spring settles.
                if (pullingDrawerDown || (cf > 0.04f && available.y > 0f)) {
                    pullingDrawerDown = false
                    val vh = viewportHeightPx.toFloat().coerceAtLeast(1f)
                    val velFrac = available.y / vh
                    val shouldClose = when {
                        available.y > 350f -> true
                        available.y < -350f -> false
                        else -> cf > 0.14f
                    }
                    onSettleDrawer(!shouldClose, velFrac)
                    return available
                }
                pullingDrawerDown = false
                return Velocity.Zero
            }
        }
    }

    if (!hasMountedDrawer && !visible && isDrawerClosed) return

    BackHandler(enabled = visible) {
        when {
            inspectorTarget != null -> inspectorTarget = null
            pagerState.currentPage != 0 -> scope.launch { pagerState.animateScrollToPage(0) }
            searchQuery.isNotEmpty() -> searchQuery = ""
            else -> onDismiss()
        }
    }

    val visibleApps = remember(allApps, hiddenApps, nameOverrides) {
        allApps
            .filter { it.key !in hiddenApps }
            .sortedBy { (nameOverrides[it.key] ?: it.label).lowercase() }
    }

    val filteredApps = remember(visibleApps, searchQuery, nameOverrides) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) visibleApps
        else visibleApps.filter { app ->
            val label = (nameOverrides[app.key] ?: app.label).lowercase()
            label.contains(q) || app.packageName.lowercase().contains(q)
        }
    }

    val suggestedApps = remember(visibleApps, favoriteKeys, notificationsByPackage, cols, showSuggestedApps, searchQuery) {
        if (!showSuggestedApps || searchQuery.isNotBlank()) emptyList()
        else {
            val activeNotif = visibleApps.filter { !notificationsByPackage[it.packageName].isNullOrEmpty() }
            val favs = visibleApps.filter { it.key in favoriteKeys }
            val combined = (activeNotif + favs + visibleApps).distinctBy { it.key }
            combined.take(cols)
        }
    }

    val clampedCols = cols.coerceIn(4, 6)
    val drawerAppEntries = remember(filteredApps, nameOverrides) {
        filteredApps.map { app ->
            val displayLabel = nameOverrides[app.key] ?: app.label
            val firstChar = displayLabel.firstOrNull()?.uppercaseChar() ?: '#'
            val letter = if (firstChar.isLetter()) firstChar else '#'
            DrawerAppEntry(
                app = app,
                displayName = displayLabel,
                letter = letter,
            )
        }
    }
    val suggestedEntries = remember(suggestedApps, nameOverrides) {
        suggestedApps.map { app ->
            DrawerAppEntry(
                app = app,
                displayName = nameOverrides[app.key] ?: app.label,
                letter = '#',
            )
        }
    }
    // Group apps into fixed column rows (Kvaesitso pattern): 1 LazyColumn subcomposition per row
    // instead of 4-6 separate LazyVerticalGrid subcompositions, multiplying prefetch throughput.
    val drawerAppRows = remember(drawerAppEntries, clampedCols) {
        drawerAppEntries.chunked(clampedCols).mapIndexed { rowIdx, rowEntries ->
            DrawerAppRow(
                key = "row_${rowIdx}_${rowEntries.first().app.key}",
                entries = rowEntries,
            )
        }
    }

    // Build letter-to-row index for the fast right-edge A-Z scrubber inside LazyColumn.
    val letterIndexMap = remember(drawerAppRows, suggestedEntries) {
        val map = LinkedHashMap<Char, Int>()
        val baseOffset = if (suggestedEntries.isNotEmpty()) 3 else 0
        drawerAppRows.forEachIndexed { rowIdx, row ->
            row.entries.forEach { entry ->
                if (!map.containsKey(entry.letter)) {
                    map[entry.letter] = baseOffset + rowIdx
                }
            }
        }
        map
    }
    val scrubberLetters = remember(letterIndexMap) { letterIndexMap.keys.toList() }
    val scrubOthersAlphaState = animateFloatAsState(
        targetValue = if (activeScrubLetter == null) 1f else 0f,
        animationSpec = if (activeScrubLetter != null) {
            snap()
        } else {
            tween(durationMillis = 280, easing = FastOutSlowInEasing)
        },
        label = "drawerScrubOthersAlpha",
    )
    val isScrubFading by remember {
        derivedStateOf { activeScrubLetter != null || scrubOthersAlphaState.value < 0.999f }
    }

    val globalThemeId = LocalActiveThemeId.current
    val objectThemes = LocalObjectThemeOverrides.current
    val drawerBgThemeId = objectThemes[LauncherThemeObject.DRAWER_BACKGROUND.key] ?: globalThemeId
    val drawerSearchOverrideId = objectThemes[LauncherThemeObject.DRAWER_SEARCH.key]
    val drawerSearchThemeId = drawerSearchOverrideId ?: globalThemeId
    val isSearchGlassActive = drawerSearchThemeId == "glass"

    val isDark = isSystemInDarkTheme()
    val wallpaperTick by WallpaperGlassProvider.wallpaperTick.collectAsState()
    val isLiveWallpaper = remember(context, visible, wallpaperTick) {
        runCatching { WallpaperManager.getInstance(context).wallpaperInfo != null }.getOrDefault(false)
    }
    val useLiveLiquidGlass = !isLiveWallpaper && when (drawerSearchOverrideId) {
        null -> drawerLiquidGlass || isSearchGlassActive
        "glass" -> true
        "system_dynamic" -> drawerLiquidGlass
        else -> false
    }

    ScopedThemeIdOverride(drawerBgThemeId) {
        val drawerColorScheme = MaterialTheme.colorScheme
        val isDrawerGlassActive = LocalGlassThemeActive.current
        val isDrawerOledActive = LocalOledThemeActive.current
        val surfaceBg = if (isDrawerOledActive) {
            Color.Black
        } else {
            drawerColorScheme.surface.copy(alpha = 0.94f - (dimWallpaperAlpha * 0.1f).coerceIn(0f, 0.1f))
        }
        val drawerGlassStyle = remember { GlassStyle.DIALOG.copy(shadow = 0f) }
        val baseBodySmall = MaterialTheme.typography.bodySmall
        val tileLabelStyle = remember(baseBodySmall) {
            baseBodySmall.copy(fontSize = 12.sp, lineHeight = 14.sp)
        }

    val isDrawerRendered = visible || !isDrawerClosed
    Box(
        modifier = modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (isDrawerRendered) {
                        placeable.place(0, 0)
                    }
                }
            }
            .onSizeChanged { viewportHeightPx = it.height.coerceAtLeast(1) }
            .graphicsLayer {
                val cf = currentClosedFractionProvider()
                val openFraction = (1f - cf).coerceIn(0f, 1f)
                alpha = if (openFraction <= 0f) 0f else (0.35f + 0.65f * openFraction).coerceIn(0f, 1f)
                translationY = cf * viewportHeightPx
            }
            .then(if (isDrawerGlassActive || useLiveLiquidGlass) Modifier else Modifier.background(surfaceBg)),
    ) {
        if (isDrawerGlassActive && !useLiveLiquidGlass) {
            GlassSurface(
                modifier = Modifier.matchParentSize(),
                topCornerPx = 0f,
                bottomCornerPx = 0f,
                style = drawerGlassStyle,
                tintOpacity = if (isDark) 50 else 60,
                surfaceColor = dynamicSurfaceColor(alpha = 1f).toArgb(),
                positionInWindowOverride = {
                    Offset(0f, currentClosedFractionProvider() * viewportHeightPx)
                },
            ) {}
        }
        val appsPageContent: @Composable () -> Unit = {
            val statusBarTopDp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val handleTopDp = statusBarTopDp + 8.dp
            val pillTopDp = statusBarTopDp + 24.dp
            val pillHeightDp = 50.dp
            val gridTopPaddingDp = statusBarTopDp + 82.dp
            val pillTopPx = with(density) { pillTopDp.toPx() }
            val drawerBackdropLayer = rememberGraphicsLayer()
            var backdropSizePx by remember { mutableStateOf(IntSize.Zero) }
            var searchPillPosInBackdrop by remember { mutableStateOf(Offset.Zero) }
            var gridBoxHeightPx by remember { mutableIntStateOf(1) }

            Box(
                modifier = Modifier.fillMaxSize(),
            ) {
                // Only record into drawerBackdropLayer when live liquid-glass sampling is enabled;
                // avoids full-screen GPU layer overhead during normal scrolling.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { backdropSizePx = it }
                        .then(
                            if (useLiveLiquidGlass) {
                                Modifier.drawWithContent {
                                    drawerBackdropLayer.record {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawLayer(drawerBackdropLayer)
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (useLiveLiquidGlass) {
                        if (isDrawerGlassActive) {
                            GlassSurface(
                                modifier = Modifier.matchParentSize(),
                                topCornerPx = 0f,
                                bottomCornerPx = 0f,
                                style = drawerGlassStyle,
                                tintOpacity = if (isDark) 50 else 60,
                                surfaceColor = dynamicSurfaceColor(alpha = 1f).toArgb(),
                                positionInWindowOverride = {
                                    Offset(0f, currentClosedFractionProvider() * viewportHeightPx)
                                },
                            ) {}
                        } else {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(surfaceBg),
                            )
                        }
                    }

                    // Apps are hardware-clipped at pillTopPx (zero offscreen FBO allocation) so
                    // nothing renders above the floating search bar while keeping 60/120fps scroll.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                clipRect(top = pillTopPx) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    ) {
                        if (filteredApps.isEmpty() && searchQuery.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = gridTopPaddingDp, start = 32.dp, end = 32.dp, bottom = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Apps,
                                    contentDescription = null,
                                    tint = drawerColorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(44.dp),
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.pixel_no_apps_found, searchQuery.trim()),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = drawerColorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val url = "https://www.google.com/search?q=${Uri.encode(searchQuery.trim())}"
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }
                                        },
                                    ) {
                                        Text(stringResource(R.string.pixel_search_web))
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val encoded = Uri.encode(searchQuery.trim())
                                            val url = if (BuildConfig.IS_FDROID_BUILD) {
                                                "https://search.f-droid.org/?q=$encoded"
                                            } else {
                                                "https://play.google.com/store/search?q=$encoded&c=apps"
                                            }
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            }
                                        },
                                    ) {
                                        Text(stringResource(R.string.pixel_search_store))
                                    }
                                }
                            }
                        } else {
                            val navPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                            val gridContentPadding = remember(navPadding, gridTopPaddingDp) {
                                PaddingValues(
                                    start = 12.dp,
                                    end = 28.dp,
                                    top = gridTopPaddingDp,
                                    bottom = navPadding + 24.dp,
                                )
                            }
                            val currentOnLaunch by rememberUpdatedState(onLaunch)
                            val currentOnDragStartToHome by rememberUpdatedState(onDragStartToHome)
                            val handleTileClick = remember {
                                { targetApp: AppInfo, bounds: Rect? -> currentOnLaunch(targetApp, bounds) }
                            }
                            val handleTileLongClick = remember(view, hapticsEnabled) {
                                { targetApp: AppInfo ->
                                    HapticUtil.tick(view, hapticsEnabled)
                                    menuForApp = targetApp
                                }
                            }
                            val handleTileDragToHome = remember {
                                { targetApp: AppInfo, rootPt: Offset -> currentOnDragStartToHome(targetApp, rootPt) }
                            }
                            val viewConfig = LocalViewConfiguration.current
                            val clampedIconSize = iconSizeDp.coerceIn(36, 96)
                            val tileDragThresholdPx = with(density) { 14.dp.toPx() }
                            val tileLabelColor = drawerColorScheme.onSurface
                            val tileMergedLabelStyle = remember(tileLabelStyle, tileLabelColor) {
                                tileLabelStyle.copy(
                                    color = tileLabelColor,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            val tileBadgeColor = drawerColorScheme.primary
                            val tileBadgeBorderColor = drawerColorScheme.surface
                            val isScrollingOrBusy = remember(listState, pagerState, processesAvailable) {
                                {
                                    listState.isScrollInProgress ||
                                        (processesAvailable && pagerState.isScrollInProgress) ||
                                        pullingDrawerDown ||
                                        isScrubbingAlphabet ||
                                        currentClosedFractionProvider() > 0.12f
                                }
                            }

                            LazyColumn(
                                state = listState,
                                contentPadding = gridContentPadding,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(listState) {
                                        awaitEachGesture {
                                            awaitFirstDown(
                                                requireUnconsumed = false,
                                                pass = PointerEventPass.Initial,
                                            )
                                            gestureStartedAtTop =
                                                !listState.canScrollBackward ||
                                                (listState.firstVisibleItemIndex == 0 &&
                                                    listState.firstVisibleItemScrollOffset <= 12)
                                            pullingDrawerDown = false
                                        }
                                    }
                                    .nestedScroll(nestedScrollConnection),
                            ) {
                                if (suggestedEntries.isNotEmpty()) {
                                    item(
                                        key = "suggested_header",
                                        contentType = "header",
                                    ) {
                                        Text(
                                            text = stringResource(R.string.pixel_drawer_suggested),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = drawerColorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .then(
                                                    if (isScrubFading) {
                                                        Modifier.graphicsLayer {
                                                            val focused = activeScrubLetter == null
                                                            val a = if (focused) 1f else scrubOthersAlphaState.value
                                                            alpha = a
                                                            val s = if (focused) 1f else (0.90f + 0.10f * a)
                                                            scaleX = s
                                                            scaleY = s
                                                        }
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                .padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                    item(
                                        key = "suggested_row",
                                        contentType = "app_row",
                                    ) {
                                        val rowCoordsHolder = remember { DrawerRowCoordsHolder() }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .onPlaced { rowCoordsHolder.coords = it },
                                        ) {
                                            for (colIdx in 0 until clampedCols) {
                                                val entry = suggestedEntries.getOrNull(colIdx)
                                                if (entry != null) {
                                                    val scrubMod = if (isScrubFading) {
                                                        Modifier.graphicsLayer {
                                                            val focused = activeScrubLetter == null
                                                            val a = if (focused) 1f else scrubOthersAlphaState.value
                                                            alpha = a
                                                            val s = if (focused) 1f else (0.88f + 0.12f * a)
                                                            scaleX = s
                                                            scaleY = s
                                                        }
                                                    } else {
                                                        Modifier
                                                    }
                                                    PixelDrawerAppTile(
                                                        app = entry.app,
                                                        displayName = entry.displayName,
                                                        mergedLabelStyle = tileMergedLabelStyle,
                                                        badgeColor = tileBadgeColor,
                                                        badgeBorderColor = tileBadgeBorderColor,
                                                        clampedIconSize = clampedIconSize,
                                                        dragThresholdPx = tileDragThresholdPx,
                                                        longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                                                        touchSlop = viewConfig.touchSlop,
                                                        view = view,
                                                        rowCoordsHolder = rowCoordsHolder,
                                                        colIndex = colIdx,
                                                        colCount = clampedCols,
                                                        hasNotification = showAppNotifications &&
                                                            !notificationsByPackage[entry.app.packageName].isNullOrEmpty(),
                                                        hapticsEnabled = hapticsEnabled,
                                                        isScrollingProvider = isScrollingOrBusy,
                                                        onClickApp = handleTileClick,
                                                        onLongClickApp = handleTileLongClick,
                                                        onDragStartAppToHome = handleTileDragToHome,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .then(scrubMod),
                                                    )
                                                } else {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                    item(
                                        key = "suggested_divider",
                                        contentType = "divider",
                                    ) {
                                        Column(
                                            modifier = if (isScrubFading) {
                                                Modifier.graphicsLayer {
                                                    val focused = activeScrubLetter == null
                                                    val a = if (focused) 1f else scrubOthersAlphaState.value
                                                    alpha = a
                                                    val s = if (focused) 1f else (0.90f + 0.10f * a)
                                                    scaleX = s
                                                    scaleY = s
                                                }
                                            } else {
                                                Modifier
                                            },
                                        ) {
                                            HorizontalDivider(
                                                color = drawerColorScheme.onSurface.copy(alpha = 0.1f),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                            Text(
                                                text = stringResource(R.string.pixel_drawer_all_apps),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = drawerColorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }

                                items(
                                    items = drawerAppRows,
                                    key = { it.key },
                                    contentType = { "app_row" },
                                ) { row ->
                                    val rowCoordsHolder = remember { DrawerRowCoordsHolder() }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .onPlaced { rowCoordsHolder.coords = it },
                                    ) {
                                        for (colIdx in 0 until clampedCols) {
                                            val entry = row.entries.getOrNull(colIdx)
                                            if (entry != null) {
                                                val scrubMod = if (isScrubFading) {
                                                    Modifier.graphicsLayer {
                                                        val target = activeScrubLetter
                                                        val focused = target == null || entry.letter == target
                                                        val a = if (focused) 1f else scrubOthersAlphaState.value
                                                        alpha = a
                                                        val s = if (focused) 1f else (0.88f + 0.12f * a)
                                                        scaleX = s
                                                        scaleY = s
                                                    }
                                                } else {
                                                    Modifier
                                                }
                                                PixelDrawerAppTile(
                                                    app = entry.app,
                                                    displayName = entry.displayName,
                                                    mergedLabelStyle = tileMergedLabelStyle,
                                                    badgeColor = tileBadgeColor,
                                                    badgeBorderColor = tileBadgeBorderColor,
                                                    clampedIconSize = clampedIconSize,
                                                    dragThresholdPx = tileDragThresholdPx,
                                                    longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                                                    touchSlop = viewConfig.touchSlop,
                                                    view = view,
                                                    rowCoordsHolder = rowCoordsHolder,
                                                    colIndex = colIdx,
                                                    colCount = clampedCols,
                                                    hasNotification = showAppNotifications &&
                                                        !notificationsByPackage[entry.app.packageName].isNullOrEmpty(),
                                                    hapticsEnabled = hapticsEnabled,
                                                    isScrollingProvider = isScrollingOrBusy,
                                                    onClickApp = handleTileClick,
                                                    onLongClickApp = handleTileLongClick,
                                                    onDragStartAppToHome = handleTileDragToHome,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .then(scrubMod),
                                                )
                                            } else {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Isolated A-Z Fast Scrubber below the floating search bar
                if (!(filteredApps.isEmpty() && searchQuery.isNotBlank())) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = gridTopPaddingDp)
                            .onSizeChanged { gridBoxHeightPx = it.height.coerceAtLeast(1) },
                    ) {
                        if (scrubberLetters.size > 1 && searchQuery.isBlank()) {
                            PixelAlphabetScrubberOverlay(
                                scrubberLetters = scrubberLetters,
                                letterIndexMap = letterIndexMap,
                                listState = listState,
                                gridBoxHeightPx = gridBoxHeightPx,
                                hapticsEnabled = hapticsEnabled,
                                isGlassActive = isDrawerGlassActive,
                                onScrubbingChanged = { isScrubbingAlphabet = it },
                                onActiveLetterChanged = { activeScrubLetter = it },
                            )
                        }
                    }
                }

                // Subtle Pixel drag handle above the floating search bar (zero apps behind it)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .pointerInput(viewportHeightPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                val velocityTracker = VelocityTracker().apply {
                                    addPointerInputChange(down)
                                }
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        val vh = viewportHeightPx.toFloat().coerceAtLeast(1f)
                                        val vy = velocityTracker.calculateVelocity().y
                                        val velFrac = vy / vh
                                        val shouldClose = when {
                                            vy > 550f -> true
                                            vy < -550f -> false
                                            else -> currentClosedFractionProvider() > 0.22f
                                        }
                                        onSettleDrawer(!shouldClose, velFrac)
                                        break
                                    }
                                    velocityTracker.addPointerInputChange(change)
                                    val deltaY = change.position.y - change.previousPosition.y
                                    change.consume()
                                    onDragFractionDeltaPx(deltaY)
                                }
                            }
                        }
                        .padding(top = handleTopDp, bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(drawerColorScheme.onSurface.copy(alpha = 0.25f)),
                    )
                }

                // Floating Top Pixel Search Bar Pill
                ScopedThemeIdOverride(drawerSearchThemeId) {
                    val pillColorScheme = MaterialTheme.colorScheme
                    val pillOledActive = LocalOledThemeActive.current
                    val pillGlassActive = LocalGlassThemeActive.current
                    val searchPillShape = RoundedCornerShape(25.dp)
                    val searchPillContent: @Composable () -> Unit = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 16.dp, end = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = pillColorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.pixel_drawer_search_hint),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = pillColorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = pillColorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(pillColorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            val first = filteredApps.firstOrNull()
                                            if (first != null) {
                                                onLaunch(first, null)
                                            } else {
                                                focusManager.clearFocus()
                                            }
                                        },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Filled.Clear,
                                        contentDescription = stringResource(R.string.pixel_clear_search),
                                        tint = pillColorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Box {
                                IconButton(onClick = { overflowMenuOpen = true }) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreVert,
                                        contentDescription = stringResource(R.string.app_list_menu_more),
                                        tint = pillColorScheme.onSurfaceVariant,
                                    )
                                }
                                DropdownMenu(
                                    expanded = overflowMenuOpen,
                                    onDismissRequest = { overflowMenuOpen = false },
                                ) {
                                    if (processesAvailable) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.app_list_menu_processes)) },
                                            leadingIcon = { Icon(Icons.Filled.Memory, contentDescription = null) },
                                            onClick = {
                                                overflowMenuOpen = false
                                                scope.launch { pagerState.animateScrollToPage(1) }
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.app_list_menu_search)) },
                                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                        onClick = {
                                            overflowMenuOpen = false
                                            onOpenSearch()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.app_list_menu_network)) },
                                        leadingIcon = { Icon(Icons.Filled.Wifi, contentDescription = null) },
                                        onClick = {
                                            overflowMenuOpen = false
                                            onOpenNetworkMonitor()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.home_option_wallpaper)) },
                                        leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null) },
                                        onClick = {
                                            overflowMenuOpen = false
                                            onOpenWallpapers()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.app_list_menu_settings)) },
                                        leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                                        onClick = {
                                            overflowMenuOpen = false
                                            onOpenSettings()
                                        },
                                    )
                                }
                            }
                        }
                    }

                    val pillBaseModifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = pillTopDp)
                        .onPlaced { searchPillPosInBackdrop = it.positionInParent() }
                        .height(pillHeightDp)

                    if (useLiveLiquidGlass) {
                        LiveBackdropGlassPill(
                            backdropLayer = drawerBackdropLayer,
                            backdropSizePx = backdropSizePx,
                            pillPositionInBackdrop = { searchPillPosInBackdrop },
                            scrollInvalidationProvider = {
                                listState.firstVisibleItemIndex * 100_000 +
                                    listState.firstVisibleItemScrollOffset +
                                    filteredApps.size * 7 +
                                    (scrubOthersAlphaState.value * 1000f).toInt() +
                                    (activeScrubLetter?.code ?: 0) * 13
                            },
                            cornerDp = 25.dp,
                            isGlassThemeActive = pillGlassActive,
                            modifier = pillBaseModifier,
                        ) {
                            searchPillContent()
                        }
                    } else {
                        Surface(
                            shape = searchPillShape,
                            color = if (pillOledActive) Color.Black else pillColorScheme.surfaceVariant.copy(alpha = 0.84f),
                            border = BorderStroke(
                                1.dp,
                                if (pillOledActive) Color(0xFF262626) else dynamicBorderColor(alpha = 0.16f),
                            ),
                            tonalElevation = 0.dp,
                            modifier = pillBaseModifier,
                        ) {
                            searchPillContent()
                        }
                    }
                }
            }
        }

        if (processesAvailable) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isScrubbingAlphabet,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (page == 0) {
                    appsPageContent()
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (useLiveLiquidGlass && !isDrawerGlassActive) Modifier.background(surfaceBg)
                                else Modifier,
                            ),
                    ) {
                        if (isDrawerGlassActive && useLiveLiquidGlass) {
                            GlassSurface(
                                modifier = Modifier.matchParentSize(),
                                topCornerPx = 0f,
                                bottomCornerPx = 0f,
                                style = drawerGlassStyle,
                                tintOpacity = if (isDark) 50 else 60,
                                surfaceColor = dynamicSurfaceColor(alpha = 1f).toArgb(),
                                positionInWindowOverride = {
                                    Offset(0f, currentClosedFractionProvider() * viewportHeightPx)
                                },
                            ) {}
                        }
                        ProcessesPageContent(
                            allApps = visibleApps,
                            dimAlpha = dimWallpaperAlpha,
                            isActivePage = visible && pagerState.currentPage == 1,
                            onNavigateBackToApps = {
                                scope.launch { pagerState.animateScrollToPage(0) }
                            },
                            onInspectApp = { appInfo, label, bounds ->
                                inspectorTarget = AppInspectionTarget(
                                    app = appInfo,
                                    displayName = label,
                                    anchorBounds = bounds,
                                )
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        } else {
            appsPageContent()
        }

        // Long-press App Context Menu (including Add to Home)
        menuForApp?.let { target ->
            val displayName = nameOverrides[target.key] ?: target.label
            val isFavorite = target.key in favoriteKeys
            ScopedThemeOverride(LauncherThemeObject.MENUS_DIALOGS.key) {
                AppMenuDialog(
                    app = target,
                    displayName = displayName,
                    onDismissRequest = { menuForApp = null },
                    items = buildList {
                        add(
                            AppMenuItem(
                                title = stringResource(R.string.pixel_menu_add_to_home),
                                icon = Icons.Filled.AddToHomeScreen,
                                onClick = {
                                    menuForApp = null
                                    onAddToHome(target)
                                },
                            ),
                        )
                        add(
                            AppMenuItem(
                                title = stringResource(
                                    if (isFavorite) R.string.applist_remove_favorite else R.string.applist_add_favorite,
                                ),
                                icon = Icons.Filled.Star,
                                onClick = {
                                    menuForApp = null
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
                                        menuForApp = null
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
                                    menuForApp = null
                                    editAppTarget = target
                                },
                            ),
                        )
                        add(
                            AppMenuItem(
                                title = stringResource(R.string.applist_hide),
                                icon = Icons.Filled.VisibilityOff,
                                onClick = {
                                    menuForApp = null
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
                                    menuForApp = null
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
                                    menuForApp = null
                                    AppUninstallManager.uninstallStandard(context, target.packageName)
                                },
                                isDestructive = true,
                            ),
                        )
                    },
                )
            }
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
}

/**
 * Isolated A-Z fast scrubber rail + floating preview bubble.
 * Keeping scrubber position and animation state inside its own composable guarantees that
 * scrubbing at 120Hz never triggers recomposition of the LazyVerticalGrid or its app tiles.
 */
@Composable
private fun BoxScope.PixelAlphabetScrubberOverlay(
    scrubberLetters: List<Char>,
    letterIndexMap: Map<Char, Int>,
    listState: LazyListState,
    gridBoxHeightPx: Int,
    hapticsEnabled: Boolean,
    isGlassActive: Boolean,
    onScrubbingChanged: (Boolean) -> Unit,
    onActiveLetterChanged: (Char?) -> Unit,
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val currentHaptics by rememberUpdatedState(hapticsEnabled)
    val currentOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    val currentOnActiveLetterChanged by rememberUpdatedState(onActiveLetterChanged)

    var activeScrubLetter by remember { mutableStateOf<Char?>(null) }
    var activeScrubCenterYPx by remember { mutableFloatStateOf(0f) }
    var railHeightPx by remember { mutableIntStateOf(1) }
    var railTopInBoxPx by remember { mutableFloatStateOf(0f) }
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    val railInnerPadPx = with(density) { 8.dp.toPx() }

    fun updateScrubAtY(localY: Float) {
        val usableH = (railHeightPx - railInnerPadPx * 2f).coerceAtLeast(1f)
        val clamped = (localY - railInnerPadPx).coerceIn(0f, usableH)
        val idx = ((clamped / usableH) * scrubberLetters.size)
            .toInt()
            .coerceIn(0, scrubberLetters.lastIndex)
        val ch = scrubberLetters[idx]
        val letterCenterLocal = railInnerPadPx + ((idx + 0.5f) / scrubberLetters.size) * usableH
        activeScrubCenterYPx = railTopInBoxPx + letterCenterLocal
        if (activeScrubLetter != ch) {
            activeScrubLetter = ch
            currentOnActiveLetterChanged(ch)
            HapticUtil.tick(view, currentHaptics)
            letterIndexMap[ch]?.let { targetIdx ->
                scrollJob?.cancel()
                scrollJob = scope.launch { listState.scrollToItem(targetIdx) }
            }
        }
    }

    Box(
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight(0.82f)
            .width(26.dp)
            .onGloballyPositioned { coords ->
                railTopInBoxPx = coords.positionInParent().y
                railHeightPx = coords.size.height.coerceAtLeast(1)
            }
            .pointerInput(scrubberLetters, letterIndexMap) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    currentOnScrubbingChanged(true)
                    try {
                        updateScrubAtY(down.position.y)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            updateScrubAtY(change.position.y)
                        }
                    } finally {
                        activeScrubLetter = null
                        currentOnActiveLetterChanged(null)
                        currentOnScrubbingChanged(false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // Each letter occupies an equal weight(1f) vertical slot so layout never overflows usableH
        // and the highlighted letter always aligns precisely with the user's finger.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 8.dp),
        ) {
            scrubberLetters.forEach { ch ->
                val isSelected = activeScrubLetter == ch
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = ch.toString(),
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) {
                            colorScheme.primary
                        } else {
                            colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        },
                        modifier = Modifier.graphicsLayer {
                            val s = if (isSelected) 1.25f else 1f
                            scaleX = s
                            scaleY = s
                        },
                    )
                }
            }
        }
    }

    // Floating Letter Scrubber Bubble positioned beside the active letter
    val bubbleSizePx = with(density) { 64.dp.toPx() }
    val bubbleMarginPx = with(density) { 8.dp.toPx() }
    val targetBubbleTopPx = (activeScrubCenterYPx - bubbleSizePx * 0.5f)
        .coerceIn(
            bubbleMarginPx,
            (gridBoxHeightPx - bubbleSizePx - bubbleMarginPx).coerceAtLeast(bubbleMarginPx),
        )
    val animatedBubbleTopPx by animateFloatAsState(
        targetValue = targetBubbleTopPx,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "scrubberBubbleY",
    )
    AnimatedVisibility(
        visible = activeScrubLetter != null,
        enter = fadeIn(tween(80)) + scaleIn(initialScale = 0.82f),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.82f),
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset { IntOffset(0, animatedBubbleTopPx.roundToInt()) }
            .padding(end = 44.dp),
    ) {
        if (isGlassActive) {
            GlassSurface(
                cornerFraction = 0.5f,
                style = GlassStyle.DEFAULT,
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = activeScrubLetter?.toString().orEmpty(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onSurface,
                    )
                }
            }
        } else {
            Surface(
                shape = CircleShape,
                color = colorScheme.primaryContainer,
                tonalElevation = 6.dp,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = activeScrubLetter?.toString().orEmpty(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Immutable
private data class DrawerAppEntry(
    val app: AppInfo,
    val displayName: String,
    val letter: Char,
)

@Immutable
private data class DrawerAppRow(
    val key: String,
    val entries: List<DrawerAppEntry>,
)

private class DrawerRowCoordsHolder {
    var coords: LayoutCoordinates? = null

    fun tileBoundsInWindow(colIndex: Int, colCount: Int): Rect? {
        val rowRect = coords?.takeIf { it.isAttached }?.boundsInWindow() ?: return null
        val safeCols = colCount.coerceAtLeast(1)
        val cellW = rowRect.width / safeCols
        val left = rowRect.left + cellW * colIndex
        return Rect(left.toInt(), rowRect.top.toInt(), (left + cellW).toInt(), rowRect.bottom.toInt())
    }
}

private class DrawerTileHolder(
    var app: AppInfo,
    var isScrolling: () -> Boolean,
    var onClick: (AppInfo, Rect?) -> Unit,
    var onLongClick: (AppInfo) -> Unit,
    var onDragStartToHome: (AppInfo, Offset) -> Unit,
    var hapticsEnabled: Boolean,
    var rowCoordsHolder: DrawerRowCoordsHolder,
    var colIndex: Int,
    var colCount: Int,
)

@Composable
private fun PixelDrawerAppTile(
    app: AppInfo,
    displayName: String,
    mergedLabelStyle: TextStyle,
    badgeColor: Color,
    badgeBorderColor: Color,
    clampedIconSize: Int,
    dragThresholdPx: Float,
    longPressTimeoutMillis: Long,
    touchSlop: Float,
    view: View,
    rowCoordsHolder: DrawerRowCoordsHolder,
    colIndex: Int,
    colCount: Int,
    hasNotification: Boolean,
    hapticsEnabled: Boolean,
    isScrollingProvider: () -> Boolean,
    onClickApp: (AppInfo, Rect?) -> Unit,
    onLongClickApp: (AppInfo) -> Unit,
    onDragStartAppToHome: (AppInfo, Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val holder = remember {
        DrawerTileHolder(
            app = app,
            isScrolling = isScrollingProvider,
            onClick = onClickApp,
            onLongClick = onLongClickApp,
            onDragStartToHome = onDragStartAppToHome,
            hapticsEnabled = hapticsEnabled,
            rowCoordsHolder = rowCoordsHolder,
            colIndex = colIndex,
            colCount = colCount,
        )
    }
    holder.app = app
    holder.isScrolling = isScrollingProvider
    holder.onClick = onClickApp
    holder.onLongClick = onLongClickApp
    holder.onDragStartToHome = onDragStartAppToHome
    holder.hapticsEnabled = hapticsEnabled
    holder.rowCoordsHolder = rowCoordsHolder
    holder.colIndex = colIndex
    holder.colCount = colCount

    var isHolding by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .then(
                if (isHolding) {
                    Modifier.graphicsLayer {
                        scaleX = 1.08f
                        scaleY = 1.08f
                    }
                } else {
                    Modifier
                },
            )
            // Stable Unit key prevents destroying/rebuilding 5 pointerInput nodes on every recycled row during fling.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.isConsumed || holder.isScrolling()) {
                        return@awaitEachGesture
                    }
                    val outcome = awaitLongPressOutcome(
                        down = down,
                        longPressTimeoutMillis = longPressTimeoutMillis,
                        touchSlop = touchSlop,
                        pass = PointerEventPass.Main,
                        shouldCancel = { holder.isScrolling() },
                    )

                    when (outcome) {
                        TileGestureOutcome.TAP -> {
                            if (!holder.isScrolling()) {
                                val rect = holder.rowCoordsHolder.tileBoundsInWindow(holder.colIndex, holder.colCount)
                                holder.onClick(holder.app, rect)
                            }
                            return@awaitEachGesture
                        }
                        TileGestureOutcome.MOVED -> return@awaitEachGesture
                        TileGestureOutcome.LONG_PRESS -> Unit
                    }

                    HapticUtil.tick(view, holder.hapticsEnabled)
                    isHolding = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                holder.onLongClick(holder.app)
                                break
                            }
                            change.consume()
                            val dist = (change.position - down.position).getDistance()
                            if (dist >= dragThresholdPx) {
                                isHolding = false
                                val rect = holder.rowCoordsHolder.tileBoundsInWindow(holder.colIndex, holder.colCount)
                                val currentRoot = if (rect != null) {
                                    Offset(rect.left + change.position.x, rect.top + change.position.y)
                                } else {
                                    change.position
                                }
                                holder.onDragStartToHome(holder.app, currentRoot)
                                break
                            }
                        }
                    } finally {
                        isHolding = false
                    }
                }
            }
            .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        if (hasNotification) {
            Box {
                AppIcon(
                    app = app,
                    sizeDp = clampedIconSize,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(badgeColor)
                        .border(1.5.dp, badgeBorderColor, CircleShape),
                )
            }
        } else {
            AppIcon(
                app = app,
                sizeDp = clampedIconSize,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        BasicText(
            text = displayName,
            style = mergedLabelStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
