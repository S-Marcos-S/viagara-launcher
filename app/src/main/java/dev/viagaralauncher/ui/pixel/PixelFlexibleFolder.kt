// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.graphics.Rect
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.Folder
import dev.viagaralauncher.data.LauncherThemeObject
import dev.viagaralauncher.data.PixelGridItem
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.notification.AppNotificationItem
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.common.LocalIconConfig
import dev.viagaralauncher.ui.common.resolveIconThemeColor
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.LocalOledThemeActive
import dev.viagaralauncher.ui.theme.ScopedThemeOverride
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface
import dev.viagaralauncher.ui.transition.AppLaunchTransitionManager
import dev.viagaralauncher.ui.transition.TargetSurface
import dev.viagaralauncher.ui.transition.rememberFolderReturnPulse
import dev.viagaralauncher.ui.transition.rememberIconReturnVisuals
import kotlinx.coroutines.launch

/**
 * Computes the inner direct-launch icon grid dimensions (cols x rows) for an enlarged
 * HyperOS / ColorOS Flux flexible folder spanning [spanX] x [spanY] workspace cells.
 */
internal fun computeFlexibleFolderGrid(spanX: Int, spanY: Int): Pair<Int, Int> {
    val sx = spanX.coerceAtLeast(1)
    val sy = spanY.coerceAtLeast(1)
    return when {
        sx == 2 && sy == 1 -> 3 to 1
        sx == 1 && sy == 2 -> 1 to 3
        else -> sx to sy
    }
}

/**
 * HyperOS / ColorOS Flux flexible-size folder tile supporting any footprint from 1x1 compact
 * to 2x1 / 1x2 pill strips, 2x2 Super Folders, and 3x2 / 3x3 / 4x2 XXL folders.
 *
 * Enlarged folders support one-tap direct app launching, a 2x2 mini overflow cluster to open
 * the full folder popup, full frosted GlassSurface rendering, and live spring-morph animations.
 */
@Composable
fun PixelFlexibleFolderTile(
    item: PixelGridItem,
    folder: Folder,
    appsByKey: Map<String, AppInfo>,
    notificationsByPackage: Map<String, List<AppNotificationItem>>,
    showAppNotifications: Boolean,
    iconSizeDp: Int,
    showLabel: Boolean,
    labelColor: Color,
    isDropTarget: Boolean,
    springLoadProgress: Float = 0f,
    hapticsEnabled: Boolean,
    showPermanentResizeHandle: Boolean = false,
    isDirectResizing: Boolean = false,
    pageIndex: Int = 0,
    registerTransitionTargets: Boolean = true,
    onDirectResizeStart: () -> Unit = {},
    onDirectResizeDrag: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onDirectResizeEnd: () -> Unit = {},
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onHoldingAnyChanged: (Boolean) -> Unit,
    onOpenFolder: (androidx.compose.ui.geometry.Rect) -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onDragStarted: (pointerInWin: Offset, widthPx: Float, heightPx: Float, grabOffsetFromCenter: Offset) -> Unit,
    onDragEnded: () -> Unit,
    onLongPressMenu: () -> Unit,
    modifier: Modifier = Modifier,
) = ScopedThemeOverride(LauncherThemeObject.FOLDERS.key) {
    val density = LocalDensity.current
    val view = LocalView.current
    val viewConfig = LocalViewConfiguration.current
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current
    val isOledActive = LocalOledThemeActive.current
    val isDark = isSystemInDarkTheme()
    val iconConfig = LocalIconConfig.current

    val isExpanded = item.spanX > 1 || item.spanY > 1
    var rootBounds by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var isHolding by remember { mutableStateOf(false) }
    val dragThresholdPx = with(density) { 10.dp.toPx() }

    val memberApps = remember(folder.apps, appsByKey) {
        folder.apps.mapNotNull { appsByKey[it] }
    }
    val anyHasNotification = remember(memberApps, notificationsByPackage, showAppNotifications) {
        showAppNotifications && memberApps.any { !notificationsByPackage[it.packageName].isNullOrEmpty() }
    }

    val containerScale by animateFloatAsState(
        targetValue = when {
            springLoadProgress > 0f -> if (isExpanded) 1.035f + 0.03f * springLoadProgress else 1.12f
            isDropTarget -> if (isExpanded) 1.035f else 1.12f
            isHolding -> if (isExpanded) 1.03f else 1.08f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "flexibleFolderScale",
    )

    val textShadow = remember(labelColor) {
        val darkText = (labelColor.red * 0.299f + labelColor.green * 0.587f + labelColor.blue * 0.114f) < 0.5f
        Shadow(
            color = if (darkText) Color.White.copy(alpha = 0.2f) else Color.Black.copy(alpha = 0.5f),
            offset = Offset(0f, 1.5f),
            blurRadius = 3.5f,
        )
    }

    val currentOnOpenFolder by rememberUpdatedState(onOpenFolder)
    val currentOnBoundsChanged by rememberUpdatedState(onBoundsChanged)
    val currentOnDragStarted by rememberUpdatedState(onDragStarted)
    val currentOnDragEnded by rememberUpdatedState(onDragEnded)
    val currentOnLongPressMenu by rememberUpdatedState(onLongPressMenu)
    val currentOnHoldingAnyChanged by rememberUpdatedState(onHoldingAnyChanged)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)

    val isHorizontalStrip = item.spanY == 1 && item.spanX > 1
    val hasManualName = folder.name.isNotBlank()
    val clampedCompactIconDp = iconSizeDp.coerceIn(36, 96)
    val cornerRadius by animateDpAsState(
        targetValue = when {
            isHorizontalStrip -> 20.dp
            item.spanX == 1 || item.spanY == 1 -> 22.dp
            else -> 26.dp
        },
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "folderCornerRadius",
    )
    val folderShape = RoundedCornerShape(cornerRadius)
    val cornerPx = with(density) { cornerRadius.toPx() }
    val remoteIconTheme = iconConfig.remoteIconTheme
    val useGlass = isGlassActive || (iconConfig.themedIcons && (
        (remoteIconTheme == null && iconConfig.themedIconStyle == ThemedIconStyle.GLASS) ||
            remoteIconTheme?.renderMode == "glass"
        ))
    val glassStyle = remember { GlassStyle.DIALOG.copy(shadow = 0.35f) }

    // Persistent root container so the permanent corner resize handle survives 1x1 <-> 2x1 <-> 2x2 morphs mid-drag
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val win = coords.boundsInWindow()
                rootBounds = win
                currentOnBoundsChanged(win)
            },
    ) {
        val (stripCols, _) = computeFlexibleFolderGrid(item.spanX, item.spanY)
        val availStripInnerWidthDp = (maxWidth.value - 6f - 12f).coerceAtLeast(36f)
        val stripTargetIconDp = minOf(
            (availStripInnerWidthDp / stripCols) * 0.90f,
            iconSizeDp.coerceIn(36, 76).toFloat() * 0.96f,
        ).toInt().coerceAtLeast(32)
        val stripExtraHeightDp = if (hasManualName) 22 else 10
        val stripLabelSpacerDp = if (showLabel) 16.dp else 0.dp
        val maxStripCardHeight = (maxHeight - stripLabelSpacerDp - 4.dp).coerceAtLeast(42.dp)
        // Tight pill height hugging the icon height with minimal ~5dp top/bottom margins (or room for inner top title)
        val stripCardHeight = (stripTargetIconDp + stripExtraHeightDp).dp.coerceAtMost(maxStripCardHeight)

        if (!isExpanded) {
            // Compact 1x1 folder tile
            val compactFolderContainerId = "pixel_folder_${item.id}"
            val compactFolderPrefix = "${compactFolderContainerId}_"
            val compactReturnPulse = if (registerTransitionTargets) {
                rememberFolderReturnPulse(compactFolderContainerId)
            } else {
                1f
            }
            if (registerTransitionTargets) {
                DisposableEffect(compactFolderPrefix, memberApps, folder.icon, pageIndex) {
                    onDispose {
                        AppLaunchTransitionManager.unregisterTargetsByPrefix(compactFolderPrefix)
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.id, folder.id) {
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
                                    currentOnOpenFolder(rootBounds)
                                    return@awaitEachGesture
                                }
                                TileGestureOutcome.MOVED -> return@awaitEachGesture
                                TileGestureOutcome.LONG_PRESS -> Unit
                            }
                            HapticUtil.tick(view, currentHaptics)
                            isHolding = true
                            currentOnHoldingAnyChanged(true)
                            var maxDist = 0f
                            var handedOff = false
                            var endedCleanly = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        endedCleanly = true
                                        isHolding = false
                                        currentOnHoldingAnyChanged(false)
                                        if (handedOff) currentOnDragEnded() else currentOnLongPressMenu()
                                        break
                                    }
                                    val dist = (change.position - down.position).getDistance()
                                    if (dist > maxDist) maxDist = dist
                                    change.consume()
                                    if (maxDist >= dragThresholdPx) {
                                        handedOff = true
                                        endedCleanly = true
                                        isHolding = false
                                        currentOnHoldingAnyChanged(false)
                                        val ptrWin = Offset(
                                            rootBounds.left + change.position.x,
                                            rootBounds.top + change.position.y,
                                        )
                                        currentOnDragStarted(ptrWin, 0f, 0f, Offset.Zero)
                                        break
                                    }
                                }
                            } finally {
                                isHolding = false
                                currentOnHoldingAnyChanged(false)
                                if (!endedCleanly && handedOff) currentOnDragEnded()
                            }
                        }
                    }
                    .padding(horizontal = 2.dp, vertical = 2.dp),
            ) {
                PixelFolderIcon(
                    folder = folder,
                    appsByKey = appsByKey,
                    sizeDp = clampedCompactIconDp,
                    hasNotification = anyHasNotification,
                    isDropTarget = isDropTarget,
                    springLoadProgress = springLoadProgress,
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            if (registerTransitionTargets && coords.isAttached) {
                                val win = coords.boundsInWindow()
                                val iconRect = Rect(
                                    win.left.toInt(),
                                    win.top.toInt(),
                                    win.right.toInt(),
                                    win.bottom.toInt(),
                                )
                                val hasCustom = !folder.icon.isNullOrBlank()
                                memberApps.forEachIndexed { idx, memberApp ->
                                    val subRect = AppLaunchTransitionManager.computeFolderPreviewSubRect(
                                        folderIconRect = iconRect,
                                        memberIndex = idx,
                                        hasCustomIcon = hasCustom,
                                    )
                                    AppLaunchTransitionManager.registerTarget(
                                        targetId = "${compactFolderPrefix}${memberApp.key}",
                                        packageName = memberApp.packageName,
                                        componentKey = memberApp.key,
                                        surface = TargetSurface.HOME_FOLDER,
                                        page = pageIndex,
                                        bounds = subRect,
                                        alwaysVisible = false,
                                        folderContainerId = compactFolderContainerId,
                                    )
                                }
                            }
                        }
                        .graphicsLayer {
                            val totalScale = containerScale * compactReturnPulse
                            scaleX = totalScale
                            scaleY = totalScale
                        },
                )
                if (showLabel) {
                    if (hasManualName) {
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
                        // Preserve row icon alignment with adjacent named apps while keeping folder nameless
                        Spacer(modifier = Modifier.height(17.dp))
                    }
                }
            }
        } else {
            // Expanded HyperOS / ColorOS Flux Flexible Folder (2x1, 1x2, 2x2, 3x2, 3x3, 4x2, ...)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (isHorizontalStrip) Arrangement.Center else Arrangement.Top,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isHorizontalStrip) 3.dp else 4.dp,
                        vertical = if (isHorizontalStrip) 2.dp else 4.dp,
                    ),
            ) {
                val cardSizeModifier = if (isHorizontalStrip) {
                    Modifier
                        .fillMaxWidth()
                        .height(stripCardHeight)
                } else {
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                }
                val cardModifier = cardSizeModifier
                    .graphicsLayer {
                        scaleX = containerScale
                        scaleY = containerScale
                    }
                    .clip(folderShape)
                    .then(
                        if (isDropTarget) {
                            Modifier.border(2.dp, colorScheme.primary, folderShape)
                        } else {
                            Modifier
                        },
                    )
                    // Intercept long-press/drag cleanly while letting quick taps reach individual direct-launch icons
                    .pointerInput(item.id, folder.id, item.spanX, item.spanY) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val outcome = awaitLongPressOutcome(
                                down = down,
                                longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                                touchSlop = viewConfig.touchSlop,
                                pass = PointerEventPass.Initial,
                            )
                            if (outcome != TileGestureOutcome.LONG_PRESS) return@awaitEachGesture

                            HapticUtil.tick(view, currentHaptics)
                            isHolding = true
                            currentOnHoldingAnyChanged(true)
                            var maxDist = 0f
                            var handedOff = false
                            var endedCleanly = false
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    event.changes.forEach { it.consume() }
                                    if (!change.pressed) {
                                        endedCleanly = true
                                        isHolding = false
                                        currentOnHoldingAnyChanged(false)
                                        if (handedOff) currentOnDragEnded() else currentOnLongPressMenu()
                                        break
                                    }
                                    val dist = (change.position - down.position).getDistance()
                                    if (dist > maxDist) maxDist = dist
                                    if (maxDist >= dragThresholdPx) {
                                        handedOff = true
                                        endedCleanly = true
                                        isHolding = false
                                        currentOnHoldingAnyChanged(false)
                                        val ptrWin = Offset(
                                            rootBounds.left + change.position.x,
                                            rootBounds.top + change.position.y,
                                        )
                                        val grabOffset = ptrWin - rootBounds.center
                                        currentOnDragStarted(
                                            ptrWin,
                                            rootBounds.width,
                                            rootBounds.height,
                                            grabOffset,
                                        )
                                        break
                                    }
                                }
                            } finally {
                                isHolding = false
                                currentOnHoldingAnyChanged(false)
                                if (!endedCleanly && handedOff) currentOnDragEnded()
                            }
                        }
                    }

                val gridInnerContent: @Composable () -> Unit = {
                    AnimatedContent(
                        targetState = item.spanX to item.spanY,
                        transitionSpec = {
                            (fadeIn(tween(170)) + scaleIn(
                                initialScale = 0.90f,
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                            )).togetherWith(
                                fadeOut(tween(110)) + scaleOut(targetScale = 0.92f),
                            )
                        },
                        label = "flexibleFolderGridMorph",
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(folder.id) {
                                // Tapping empty space inside the expanded folder opens the full folder popup
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = true)
                                    val outcome = awaitLongPressOutcome(
                                        down = down,
                                        longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                                        touchSlop = viewConfig.touchSlop,
                                        pass = PointerEventPass.Main,
                                    )
                                    if (outcome == TileGestureOutcome.TAP) {
                                        currentOnOpenFolder(rootBounds)
                                    }
                                }
                            },
                    ) { (spanX, spanY) ->
                        val isStrip = spanY == 1 && spanX > 1
                        val (innerCols, innerRows) = computeFlexibleFolderGrid(spanX, spanY)
                        val totalSlots = innerCols * innerRows
                        val hasOverflow = memberApps.size > totalSlots
                        val directCount = if (hasOverflow) (totalSlots - 1).coerceAtLeast(1) else memberApps.size.coerceAtMost(totalSlots)
                        val directApps = memberApps.take(directCount)
                        val overflowApps = if (hasOverflow) memberApps.drop(directCount) else emptyList()

                        Box(modifier = Modifier.fillMaxSize()) {
                            // Optional manual folder name anchored cleanly inside the top of the folder card
                            if (hasManualName) {
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = if (isStrip) 10.sp else 11.5.sp,
                                        lineHeight = if (isStrip) 11.5.sp else 13.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = colorScheme.onSurface.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .padding(
                                            top = if (isStrip) 3.dp else 7.dp,
                                            start = 12.dp,
                                            end = 12.dp,
                                        ),
                                )
                            }

                            // Symmetric padding keeps the app icons strictly centered even when a top name is shown
                            val gridTopPad = when {
                                isStrip && hasManualName -> 16.dp
                                isStrip -> 4.dp
                                hasManualName -> 22.dp
                                else -> 8.dp
                            }
                            val gridBottomPad = when {
                                isStrip && hasManualName -> 5.dp
                                isStrip -> 4.dp
                                hasManualName -> 22.dp
                                else -> 8.dp
                            }

                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(
                                        start = if (isStrip) 6.dp else 10.dp,
                                        end = if (isStrip) 6.dp else 10.dp,
                                        top = gridTopPad,
                                        bottom = gridBottomPad,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (memberApps.isEmpty()) {
                                    Icon(
                                        imageVector = Icons.Filled.FolderOpen,
                                        contentDescription = null,
                                        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(34.dp),
                                    )
                                } else {
                                    val slotW = maxWidth / innerCols
                                    val slotH = maxHeight / innerRows
                                    val fillRatio = if (isStrip) 0.92f else 0.78f
                                    val computedIconDp = (minOf(slotW.value, slotH.value) * fillRatio)
                                        .toInt()
                                        .coerceIn(32, iconSizeDp.coerceIn(36, 76))

                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.SpaceEvenly,
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        for (r in 0 until innerRows) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceEvenly,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                for (c in 0 until innerCols) {
                                                    val slotIndex = r * innerCols + c
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxHeight(),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        when {
                                                            slotIndex < directApps.size -> {
                                                                val directApp = directApps[slotIndex]
                                                                val hasNotif = showAppNotifications &&
                                                                    !notificationsByPackage[directApp.packageName].isNullOrEmpty()
                                                                DirectFolderAppSlot(
                                                                    app = directApp,
                                                                    targetId = "pixel_flex_direct_${item.id}_${directApp.key}",
                                                                    pageIndex = pageIndex,
                                                                    registerTransitionTarget = registerTransitionTargets,
                                                                    iconSizeDp = computedIconDp,
                                                                    hasNotification = hasNotif,
                                                                    compactPadding = isStrip,
                                                                    onLaunch = onLaunchApp,
                                                                )
                                                            }

                                                            hasOverflow && slotIndex == totalSlots - 1 -> {
                                                                val overflowHasNotif = showAppNotifications &&
                                                                    overflowApps.any { !notificationsByPackage[it.packageName].isNullOrEmpty() }
                                                                OverflowMiniClusterSlot(
                                                                    itemId = item.id,
                                                                    pageIndex = pageIndex,
                                                                    registerTransitionTargets = registerTransitionTargets,
                                                                    allOverflowApps = overflowApps,
                                                                    slotSizeDp = computedIconDp,
                                                                    hasNotification = overflowHasNotif,
                                                                    onOpenFolder = { currentOnOpenFolder(rootBounds) },
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val cardContainerContent: @Composable () -> Unit = {
                    Box(modifier = Modifier.fillMaxSize()) {
                        gridInnerContent()
                        if (springLoadProgress > 0.01f) {
                            val glowColor = colorScheme.primary
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val p = springLoadProgress.coerceIn(0f, 1f)
                                val strokePx = (2.dp + 2.dp * p).toPx()
                                val pad = strokePx * 0.5f
                                drawRoundRect(
                                    color = glowColor.copy(alpha = 0.08f + 0.14f * p),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                )
                                drawRoundRect(
                                    color = glowColor.copy(alpha = 0.55f + 0.45f * p),
                                    topLeft = Offset(pad, pad),
                                    size = Size(size.width - strokePx, size.height - strokePx),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                                    style = Stroke(width = strokePx),
                                )
                            }
                        }
                    }
                }

                if (useGlass) {
                    GlassSurface(
                        cornerPx = cornerPx,
                        style = glassStyle,
                        tintOpacity = if (isDark) 36 else 44,
                        surfaceColor = dynamicSurfaceColor(alpha = 1f).toArgb(),
                        modifier = cardModifier,
                    ) {
                        cardContainerContent()
                    }
                } else {
                    val bgColor = when {
                        isOledActive -> Color.Black
                        iconConfig.themedIcons && remoteIconTheme != null -> resolveIconThemeColor(
                            spec = remoteIconTheme.folderBackgroundColor ?: remoteIconTheme.backgroundColor,
                            colorScheme = colorScheme,
                            isDark = isDark,
                            fallback = colorScheme.secondaryContainer,
                        ).copy(alpha = remoteIconTheme.folderBackgroundAlpha)
                        iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.OLED_DARK ->
                            Color.Black
                        iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.MATERIAL_YOU ->
                            colorScheme.secondaryContainer.copy(alpha = 0.76f)
                        else -> dynamicSurfaceColor(alpha = 0.68f)
                    }
                    val borderCol = when {
                        isDropTarget -> colorScheme.primary
                        isOledActive -> Color(0xFF262626)
                        iconConfig.themedIcons && remoteIconTheme != null -> resolveIconThemeColor(
                            spec = remoteIconTheme.folderBorderColor ?: remoteIconTheme.borderColor ?: remoteIconTheme.glyphColor,
                            colorScheme = colorScheme,
                            isDark = isDark,
                            fallback = colorScheme.primary,
                        ).copy(alpha = remoteIconTheme.folderBorderAlpha)
                        iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.OLED_DARK ->
                            Color(0xFF2A2A2A)
                        else -> dynamicBorderColor(alpha = 0.24f)
                    }
                    Surface(
                        shape = folderShape,
                        color = bgColor,
                        border = BorderStroke(1.dp, borderCol),
                        tonalElevation = 0.dp,
                        modifier = cardModifier,
                    ) {
                        cardContainerContent()
                    }
                }

                if (showLabel && isHorizontalStrip) {
                    // Keep 2x1 pill vertically aligned with adjacent named app icons on the same row
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        // Permanent slim curved corner resize handle — stays mounted across all span transitions
        // so grabbing and dragging directly resizes the folder in a single uninterrupted gesture.
        if (showPermanentResizeHandle) {
            val targetEndInset = when {
                !isExpanded -> ((maxWidth - clampedCompactIconDp.dp) * 0.5f - 4.dp).coerceAtLeast(0.dp)
                isHorizontalStrip -> 1.dp
                else -> 2.dp
            }
            val targetBottomInset = when {
                !isExpanded -> {
                    val labelH = if (showLabel) 17.dp else 0.dp
                    val centeredTop = ((maxHeight - (clampedCompactIconDp.dp + labelH)) * 0.5f).coerceAtLeast(0.dp)
                    (maxHeight - centeredTop - clampedCompactIconDp.dp - 4.dp).coerceAtLeast(0.dp)
                }
                isHorizontalStrip -> {
                    val centeredTop = ((maxHeight - (stripCardHeight + stripLabelSpacerDp)) * 0.5f).coerceAtLeast(0.dp)
                    (maxHeight - centeredTop - stripCardHeight - 2.dp).coerceAtLeast(0.dp)
                }
                else -> 2.dp
            }
            val animEndInset by animateDpAsState(
                targetValue = targetEndInset,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                label = "folderHandleEndInset",
            )
            val animBottomInset by animateDpAsState(
                targetValue = targetBottomInset,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                label = "folderHandleBottomInset",
            )
            PermanentFolderCornerHandle(
                itemId = item.id,
                active = isDirectResizing,
                accentColor = colorScheme.primary,
                onDragStart = onDirectResizeStart,
                onDrag = onDirectResizeDrag,
                onDragEnd = onDirectResizeEnd,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .zIndex(6f)
                    .padding(end = animEndInset, bottom = animBottomInset),
            )
        }
    }
}

/**
 * Permanent slim corner arc resize handle on workspace folders.
 * Renders thin and subtle while idle, then thickens and illuminates smoothly when grabbed
 * to resize the folder directly without opening a menu.
 */
@Composable
private fun PermanentFolderCornerHandle(
    itemId: String,
    active: Boolean,
    accentColor: Color,
    onDragStart: () -> Unit,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    val strokeWidthDp by animateDpAsState(
        targetValue = if (active) 4.4.dp else 2.0.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "permanentHandleStroke",
    )
    val handleScale by animateFloatAsState(
        targetValue = if (active) 1.24f else 1f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = Spring.StiffnessMedium),
        label = "permanentHandleScale",
    )

    Box(
        contentAlignment = Alignment.BottomEnd,
        modifier = modifier
            .size(30.dp)
            .pointerInput(itemId) {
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
            .padding(2.dp),
    ) {
        Canvas(
            modifier = Modifier
                .size(if (active) 24.dp else 18.dp)
                .graphicsLayer {
                    scaleX = handleScale
                    scaleY = handleScale
                },
        ) {
            val strokePx = strokeWidthDp.toPx()
            val arcDiameter = size.minDimension * 1.45f
            val topLeft = Offset(
                x = size.width - arcDiameter - strokePx * 0.5f,
                y = size.height - arcDiameter - strokePx * 0.5f,
            )
            val arcSize = Size(arcDiameter, arcDiameter)

            if (active) {
                drawArc(
                    color = accentColor.copy(alpha = 0.42f),
                    startAngle = 4f,
                    sweepAngle = 82f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 8.5.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = Color.White,
                    startAngle = 6f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx + 2.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = accentColor,
                    startAngle = 6f,
                    sweepAngle = 78f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            } else {
                // Subtle shadow contrast rim so the slim idle arc stays crisp on bright or dark backgrounds
                drawArc(
                    color = Color.Black.copy(alpha = 0.28f),
                    startAngle = 8f,
                    sweepAngle = 74f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx + 1.2.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = Color.White.copy(alpha = 0.78f),
                    startAngle = 8f,
                    sweepAngle = 74f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
private fun DirectFolderAppSlot(
    app: AppInfo,
    targetId: String,
    pageIndex: Int,
    registerTransitionTarget: Boolean,
    iconSizeDp: Int,
    hasNotification: Boolean,
    compactPadding: Boolean = false,
    onLaunch: (AppInfo, Rect?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val viewConfig = LocalViewConfiguration.current
    var itemBounds by remember { mutableStateOf<Rect?>(null) }
    var pressed by remember { mutableStateOf(false) }
    val currentOnLaunch by rememberUpdatedState(onLaunch)
    val pressScope = rememberCoroutineScope()
    val pressScale = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        pressScale.animateTo(
            targetValue = if (pressed) 0.88f else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
        )
    }
    val (returnAlpha, returnScale) = if (registerTransitionTarget) {
        rememberIconReturnVisuals(targetId)
    } else {
        1f to 1f
    }
    if (registerTransitionTarget) {
        DisposableEffect(targetId, pageIndex) {
            onDispose { AppLaunchTransitionManager.unregisterTarget(targetId) }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .graphicsLayer {
                alpha = returnAlpha
                scaleX = pressScale.value * returnScale
                scaleY = pressScale.value * returnScale
            }
            .pointerInput(app.key) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    try {
                        val outcome = awaitLongPressOutcome(
                            down = down,
                            longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                            touchSlop = viewConfig.touchSlop,
                            pass = PointerEventPass.Main,
                        )
                        if (outcome == TileGestureOutcome.TAP) {
                            down.consume()
                            pressed = false
                            pressScope.launch { pressScale.snapTo(1f) }
                            currentOnLaunch(app, itemBounds)
                        }
                    } finally {
                        pressed = false
                    }
                }
            }
            .padding(if (compactPadding) 0.dp else 2.dp),
    ) {
        AppIcon(
            app = app,
            sizeDp = iconSizeDp,
            modifier = Modifier.onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val win = coords.boundsInWindow()
                    val r = Rect(win.left.toInt(), win.top.toInt(), win.right.toInt(), win.bottom.toInt())
                    itemBounds = r
                    if (registerTransitionTarget) {
                        AppLaunchTransitionManager.registerTarget(
                            targetId = targetId,
                            packageName = app.packageName,
                            componentKey = app.key,
                            surface = TargetSurface.HOME_ICON,
                            page = pageIndex,
                            bounds = r,
                            alwaysVisible = false,
                        )
                    }
                }
            },
        )
        if (hasNotification) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 1.dp, y = (-1).dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary)
                    .border(1.5.dp, Color.White, CircleShape),
            )
        }
    }
}

@Composable
private fun OverflowMiniClusterSlot(
    itemId: String,
    pageIndex: Int,
    registerTransitionTargets: Boolean,
    allOverflowApps: List<AppInfo>,
    slotSizeDp: Int,
    hasNotification: Boolean,
    onOpenFolder: () -> Unit,
) {
    val overflowApps = remember(allOverflowApps) { allOverflowApps.take(4) }
    val colorScheme = MaterialTheme.colorScheme
    val viewConfig = LocalViewConfiguration.current
    var pressed by remember { mutableStateOf(false) }
    val currentOnOpen by rememberUpdatedState(onOpenFolder)
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "overflowClusterPressScale",
    )
    val clusterContainerId = "pixel_flex_overflow_$itemId"
    val clusterPrefix = "${clusterContainerId}_"
    val clusterReturnPulse = if (registerTransitionTargets) {
        rememberFolderReturnPulse(clusterContainerId)
    } else {
        1f
    }
    if (registerTransitionTargets) {
        DisposableEffect(clusterPrefix, allOverflowApps, pageIndex) {
            onDispose { AppLaunchTransitionManager.unregisterTargetsByPrefix(clusterPrefix) }
        }
    }
    val miniIconSize = ((slotSizeDp * 0.42f).toInt()).coerceIn(13, 24)
    val clusterShape = RoundedCornerShape((slotSizeDp * 0.28f).dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(slotSizeDp.dp)
            .onGloballyPositioned { coords ->
                if (registerTransitionTargets && coords.isAttached) {
                    val win = coords.boundsInWindow()
                    val clusterRect = Rect(win.left.toInt(), win.top.toInt(), win.right.toInt(), win.bottom.toInt())
                    allOverflowApps.forEachIndexed { idx, overflowApp ->
                        val subRect = AppLaunchTransitionManager.computeFolderPreviewSubRect(
                            folderIconRect = clusterRect,
                            memberIndex = idx,
                            hasCustomIcon = false,
                        )
                        AppLaunchTransitionManager.registerTarget(
                            targetId = "${clusterPrefix}${overflowApp.key}",
                            packageName = overflowApp.packageName,
                            componentKey = overflowApp.key,
                            surface = TargetSurface.HOME_FOLDER,
                            page = pageIndex,
                            bounds = subRect,
                            alwaysVisible = false,
                            folderContainerId = clusterContainerId,
                        )
                    }
                }
            }
            .graphicsLayer {
                val totalScale = pressScale * clusterReturnPulse
                scaleX = totalScale
                scaleY = totalScale
            }
            .clip(clusterShape)
            .background(colorScheme.onSurface.copy(alpha = 0.10f))
            .border(0.75.dp, colorScheme.onSurface.copy(alpha = 0.16f), clusterShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    try {
                        val outcome = awaitLongPressOutcome(
                            down = down,
                            longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                            touchSlop = viewConfig.touchSlop,
                            pass = PointerEventPass.Main,
                        )
                        if (outcome == TileGestureOutcome.TAP) {
                            down.consume()
                            currentOnOpen()
                        }
                    } finally {
                        pressed = false
                    }
                }
            }
            .padding(3.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.size(miniIconSize.dp), contentAlignment = Alignment.Center) {
                    overflowApps.getOrNull(0)?.let { AppIcon(it, sizeDp = miniIconSize) }
                }
                Box(Modifier.size(miniIconSize.dp), contentAlignment = Alignment.Center) {
                    overflowApps.getOrNull(1)?.let { AppIcon(it, sizeDp = miniIconSize) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(Modifier.size(miniIconSize.dp), contentAlignment = Alignment.Center) {
                    overflowApps.getOrNull(2)?.let { AppIcon(it, sizeDp = miniIconSize) }
                }
                Box(Modifier.size(miniIconSize.dp), contentAlignment = Alignment.Center) {
                    overflowApps.getOrNull(3)?.let { AppIcon(it, sizeDp = miniIconSize) }
                }
            }
        }
        if (hasNotification) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary)
                    .border(1.dp, Color.White, CircleShape),
            )
        }
    }
}
