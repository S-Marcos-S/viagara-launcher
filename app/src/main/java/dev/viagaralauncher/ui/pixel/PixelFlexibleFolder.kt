// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.graphics.Rect
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.Folder
import dev.viagaralauncher.data.PixelGridItem
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.notification.AppNotificationItem
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.common.LocalIconConfig
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface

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
    onBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    onHoldingAnyChanged: (Boolean) -> Unit,
    onOpenFolder: (androidx.compose.ui.geometry.Rect) -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onDragStarted: (Offset) -> Unit,
    onDragEnded: () -> Unit,
    onLongPressMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val viewConfig = LocalViewConfiguration.current
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current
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

    if (!isExpanded) {
        // Compact 1x1 folder tile
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    val win = coords.boundsInWindow()
                    rootBounds = win
                    currentOnBoundsChanged(win)
                }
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
                                    currentOnDragStarted(
                                        Offset(
                                            rootBounds.left + change.position.x,
                                            rootBounds.top + change.position.y,
                                        ),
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
                .padding(horizontal = 2.dp, vertical = 2.dp),
        ) {
            PixelFolderIcon(
                folder = folder,
                appsByKey = appsByKey,
                sizeDp = iconSizeDp.coerceIn(36, 96),
                hasNotification = anyHasNotification,
                isDropTarget = isDropTarget,
                springLoadProgress = springLoadProgress,
                modifier = Modifier.graphicsLayer {
                    scaleX = containerScale
                    scaleY = containerScale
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
        return
    }

    // Expanded HyperOS / ColorOS Flux Flexible Folder (2x1, 1x2, 2x2, 3x2, 3x3, 4x2, ...)
    val cornerRadius by animateDpAsState(
        targetValue = if (item.spanX == 1 || item.spanY == 1) 24.dp else 26.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
        label = "folderCornerRadius",
    )
    val folderShape = RoundedCornerShape(cornerRadius)
    val cornerPx = with(density) { cornerRadius.toPx() }
    val useGlass = isGlassActive || (iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.GLASS)
    val glassStyle = remember { GlassStyle.DIALOG.copy(shadow = 0.35f) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val win = coords.boundsInWindow()
                rootBounds = win
                currentOnBoundsChanged(win)
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        val cardModifier = Modifier
            .weight(1f)
            .fillMaxWidth()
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
                                currentOnDragStarted(
                                    Offset(
                                        rootBounds.left + change.position.x,
                                        rootBounds.top + change.position.y,
                                    ),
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
                val (innerCols, innerRows) = computeFlexibleFolderGrid(spanX, spanY)
                val totalSlots = innerCols * innerRows
                val hasOverflow = memberApps.size > totalSlots
                val directCount = if (hasOverflow) (totalSlots - 1).coerceAtLeast(1) else memberApps.size.coerceAtMost(totalSlots)
                val directApps = memberApps.take(directCount)
                val overflowApps = if (hasOverflow) memberApps.drop(directCount) else emptyList()

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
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
                        val computedIconDp = (minOf(slotW.value, slotH.value) * 0.74f)
                            .toInt()
                            .coerceIn(30, iconSizeDp.coerceIn(36, 72))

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
                                                        iconSizeDp = computedIconDp,
                                                        hasNotification = hasNotif,
                                                        onLaunch = onLaunchApp,
                                                    )
                                                }

                                                hasOverflow && slotIndex == totalSlots - 1 -> {
                                                    val overflowHasNotif = showAppNotifications &&
                                                        overflowApps.any { !notificationsByPackage[it.packageName].isNullOrEmpty() }
                                                    OverflowMiniClusterSlot(
                                                        overflowApps = overflowApps.take(4),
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
                iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.OLED_DARK ->
                    Color(0xE80A0A0A)
                iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.MATERIAL_YOU ->
                    colorScheme.secondaryContainer.copy(alpha = 0.76f)
                else -> dynamicSurfaceColor(alpha = 0.68f)
            }
            val borderCol = when {
                isDropTarget -> colorScheme.primary
                iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.OLED_DARK ->
                    Color(0xFF2A2A2A)
                else -> dynamicBorderColor(alpha = 0.24f)
            }
            Surface(
                shape = folderShape,
                color = bgColor,
                border = BorderStroke(1.dp, borderCol),
                modifier = cardModifier,
            ) {
                cardContainerContent()
            }
        }

        if (showLabel) {
            Spacer(modifier = Modifier.height(3.dp))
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
private fun DirectFolderAppSlot(
    app: AppInfo,
    iconSizeDp: Int,
    hasNotification: Boolean,
    onLaunch: (AppInfo, Rect?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val viewConfig = LocalViewConfiguration.current
    var itemBounds by remember { mutableStateOf<Rect?>(null) }
    var pressed by remember { mutableStateOf(false) }
    val currentOnLaunch by rememberUpdatedState(onLaunch)
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "directAppPressScale",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .onGloballyPositioned { coords ->
                val win = coords.boundsInWindow()
                itemBounds = Rect(win.left.toInt(), win.top.toInt(), win.right.toInt(), win.bottom.toInt())
            }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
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
                            currentOnLaunch(app, itemBounds)
                        }
                    } finally {
                        pressed = false
                    }
                }
            }
            .padding(2.dp),
    ) {
        AppIcon(app = app, sizeDp = iconSizeDp)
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
    overflowApps: List<AppInfo>,
    slotSizeDp: Int,
    hasNotification: Boolean,
    onOpenFolder: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val viewConfig = LocalViewConfiguration.current
    var pressed by remember { mutableStateOf(false) }
    val currentOnOpen by rememberUpdatedState(onOpenFolder)
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "overflowClusterPressScale",
    )
    val miniIconSize = ((slotSizeDp * 0.42f).toInt()).coerceIn(13, 24)
    val clusterShape = RoundedCornerShape((slotSizeDp * 0.28f).dp)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(slotSizeDp.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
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
