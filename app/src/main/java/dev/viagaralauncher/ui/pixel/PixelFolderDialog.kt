// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.viagaralauncher.R
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.Folder
import dev.viagaralauncher.data.LauncherThemeObject
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.notification.AppNotificationItem
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.common.AppMenuDialog
import dev.viagaralauncher.ui.common.AppMenuItem
import dev.viagaralauncher.ui.common.FolderIconImage
import dev.viagaralauncher.ui.common.LocalIconConfig
import dev.viagaralauncher.ui.common.resolveIconThemeColor
import dev.viagaralauncher.ui.common.toComposeShape
import dev.viagaralauncher.ui.theme.LocalActiveThemeId
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.LocalObjectThemeOverrides
import dev.viagaralauncher.ui.theme.LocalOledThemeActive
import dev.viagaralauncher.ui.theme.ScopedThemeIdOverride
import dev.viagaralauncher.ui.theme.ScopedThemeOverride
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassDialogContainer
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface

/**
 * Pixel-style folder icon displaying either a user custom icon override or a 2x2 miniature
 * grid of up to four member app icons, with an optional sweeping spring-load progress ring
 * when dragging an app over the folder for 500ms.
 */
@Composable
fun PixelFolderIcon(
    folder: Folder,
    appsByKey: Map<String, AppInfo>,
    sizeDp: Int,
    hasNotification: Boolean = false,
    isDropTarget: Boolean = false,
    springLoadProgress: Float = 0f,
    modifier: Modifier = Modifier,
) = ScopedThemeOverride(LauncherThemeObject.FOLDERS.key) {
    val colorScheme = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        targetValue = when {
            springLoadProgress > 0f -> 1.14f + 0.08f * springLoadProgress
            isDropTarget -> 1.14f
            else -> 1f
        },
        animationSpec = tween(durationMillis = 120),
        label = "folderDropScale",
    )

    val containerSize = sizeDp.dp
    val previewApps = remember(folder.apps, appsByKey) {
        folder.apps.mapNotNull { appsByKey[it] }.take(4)
    }

    Box(
        modifier = modifier
            .size(containerSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        val customIconRendered = if (!folder.icon.isNullOrBlank()) {
            FolderIconImage(
                override = folder.icon,
                sizeDp = sizeDp,
            )
        } else {
            false
        }

        if (!customIconRendered) {
            val iconConfig = LocalIconConfig.current
            val iconShape = iconConfig.iconShape
            val folderShape = remember(iconShape) { iconShape.toComposeShape() }
            val miniSize = ((sizeDp * 0.36f).toInt()).coerceIn(14, 34)
            val folderGridContent: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding((sizeDp * 0.14f).dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (previewApps.isEmpty()) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = when {
                                iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.OLED_DARK ->
                                    Color(0xFFEDEDED)
                                iconConfig.themedIcons -> colorScheme.primary
                                else -> colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            },
                            modifier = Modifier.size((sizeDp * 0.45f).dp),
                        )
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Box(Modifier.size(miniSize.dp), contentAlignment = Alignment.Center) {
                                    previewApps.getOrNull(0)?.let { AppIcon(it, sizeDp = miniSize) }
                                }
                                Box(Modifier.size(miniSize.dp), contentAlignment = Alignment.Center) {
                                    previewApps.getOrNull(1)?.let { AppIcon(it, sizeDp = miniSize) }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                Box(Modifier.size(miniSize.dp), contentAlignment = Alignment.Center) {
                                    previewApps.getOrNull(2)?.let { AppIcon(it, sizeDp = miniSize) }
                                }
                                Box(Modifier.size(miniSize.dp), contentAlignment = Alignment.Center) {
                                    previewApps.getOrNull(3)?.let { AppIcon(it, sizeDp = miniSize) }
                                }
                            }
                        }
                    }
                }
            }

            val remoteIconTheme = iconConfig.remoteIconTheme
            val useGlassFolder = iconConfig.themedIcons && (
                (remoteIconTheme == null && iconConfig.themedIconStyle == ThemedIconStyle.GLASS) ||
                    remoteIconTheme?.renderMode == "glass"
                )
            if (useGlassFolder) {
                GlassSurface(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (isDropTarget) Modifier.border(2.dp, colorScheme.primary, folderShape)
                            else Modifier,
                        ),
                    cornerFraction = iconShape.cornerFraction,
                    style = GlassStyle.ICON,
                ) {
                    folderGridContent()
                }
            } else {
                val isOledActive = LocalOledThemeActive.current
                val isDarkTheme = isSystemInDarkTheme()
                val containerColor = when {
                    isOledActive -> Color.Black
                    iconConfig.themedIcons && remoteIconTheme != null -> resolveIconThemeColor(
                        spec = remoteIconTheme.folderBackgroundColor ?: remoteIconTheme.backgroundColor,
                        colorScheme = colorScheme,
                        isDark = isDarkTheme,
                        fallback = colorScheme.secondaryContainer,
                    ).copy(alpha = remoteIconTheme.folderBackgroundAlpha)
                    iconConfig.themedIcons -> when (iconConfig.themedIconStyle) {
                        ThemedIconStyle.MATERIAL_YOU -> colorScheme.secondaryContainer.copy(alpha = 0.88f)
                        ThemedIconStyle.MINIMALIST -> colorScheme.secondaryContainer.copy(alpha = 0.24f)
                        ThemedIconStyle.OLED_DARK -> Color.Black
                        ThemedIconStyle.GLASS -> colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    }
                    else -> colorScheme.surfaceVariant.copy(alpha = 0.72f)
                }
                val containerBorderColor = when {
                    isDropTarget -> colorScheme.primary
                    isOledActive -> Color(0xFF262626)
                    iconConfig.themedIcons && remoteIconTheme != null -> resolveIconThemeColor(
                        spec = remoteIconTheme.folderBorderColor ?: remoteIconTheme.borderColor ?: remoteIconTheme.glyphColor,
                        colorScheme = colorScheme,
                        isDark = isDarkTheme,
                        fallback = colorScheme.primary,
                    ).copy(alpha = remoteIconTheme.folderBorderAlpha)
                    iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.OLED_DARK ->
                        Color(0xFF262626)
                    iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.MINIMALIST ->
                        colorScheme.primary.copy(alpha = 0.35f)
                    iconConfig.themedIcons -> colorScheme.primary.copy(alpha = 0.28f)
                    else -> Color.White.copy(alpha = 0.25f)
                }
                Surface(
                    shape = folderShape,
                    color = containerColor,
                    border = BorderStroke(
                        width = if (isDropTarget) 2.dp else 1.dp,
                        color = containerBorderColor,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    folderGridContent()
                }
            }
        }

        // Sweeping 500ms spring-load progress arc ring
        if (springLoadProgress > 0.01f) {
            val ringColor = colorScheme.primary
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 3.dp.toPx()
                val pad = strokePx * 0.5f
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                drawArc(
                    color = Color.White.copy(alpha = 0.35f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = 360f * springLoadProgress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        if (hasNotification) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 1.dp, y = (-1).dp)
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary)
                    .border(1.5.dp, colorScheme.surface, CircleShape),
            )
        }
    }
}

private sealed interface FolderOverlaySlot {
    val stableKey: String
    data class AppSlot(val app: AppInfo) : FolderOverlaySlot {
        override val stableKey: String = "app_${app.key}"
    }
    data class Placeholder(val appKey: String) : FolderOverlaySlot {
        override val stableKey: String = "placeholder_$appKey"
    }
}

/**
 * Single-window in-root HyperOS / ColorOS / Launcher3 folder overlay rendered directly inside
 * the launcher root [Box] (below the floating drag ghost) so a single continuous finger gesture
 * can smoothly reorder icons inside the folder, drag an icon out of the folder onto the home
 * screen/dock/another folder, or spring-load open a folder after hovering for 500ms.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PixelFolderOverlay(
    activeFolder: Folder?,
    appsByKey: Map<String, AppInfo>,
    nameOverrides: Map<String, String>,
    notificationsByPackage: Map<String, List<AppNotificationItem>>,
    showAppNotifications: Boolean,
    hapticsEnabled: Boolean,
    sourceBoundsInWindow: androidx.compose.ui.geometry.Rect?,
    draggedAppKey: String?,
    dragPointerInWindow: Offset?,
    isSpringLoadGrace: Boolean = false,
    onStartDragAppFromFolder: (Folder, AppInfo, Offset) -> Unit,
    onFolderCardBoundsChanged: (androidx.compose.ui.geometry.Rect) -> Unit,
    onHoverSlotChanged: (Int?) -> Unit,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onRenameFolder: (Folder, String) -> Unit,
    onRemoveAppFromFolder: (Folder, AppInfo) -> Unit,
    onMoveAppOutToHome: (Folder, AppInfo) -> Unit,
    onDissolveFolder: (Folder) -> Unit,
    modifier: Modifier = Modifier,
) = ScopedThemeOverride(LauncherThemeObject.FOLDERS.key) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current
    val isOledActive = LocalOledThemeActive.current

    // Keep the closing folder rendered until its reverse spring-collapse finishes
    var renderedFolder by remember { mutableStateOf(activeFolder) }
    var renderedSourceBounds by remember { mutableStateOf(sourceBoundsInWindow) }
    val openProgress = remember { Animatable(0f) }

    LaunchedEffect(activeFolder) {
        if (activeFolder != null) {
            renderedFolder = activeFolder
        }
    }

    LaunchedEffect(activeFolder?.id) {
        if (activeFolder != null) {
            renderedFolder = activeFolder
            renderedSourceBounds = sourceBoundsInWindow
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        } else if (renderedFolder != null) {
            onHoverSlotChanged(null)
            onFolderCardBoundsChanged(androidx.compose.ui.geometry.Rect.Zero)
            openProgress.animateTo(0f, animationSpec = tween(durationMillis = 150))
            renderedFolder = null
            renderedSourceBounds = null
        }
    }

    val folder = activeFolder ?: renderedFolder ?: return@ScopedThemeOverride
    val menuThemeId = LocalObjectThemeOverrides.current[LauncherThemeObject.MENUS_DIALOGS.key]
        ?: LocalActiveThemeId.current
    val isShowing = activeFolder != null

    var editingTitle by remember(folder.id) { mutableStateOf(false) }
    var draftTitle by remember(folder.id, folder.name) { mutableStateOf(folder.name) }
    var menuForApp by remember { mutableStateOf<AppInfo?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var cardBoundsInWindow by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var gridBoundsInWindow by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }

    val gridState = rememberLazyGridState()
    val dragThresholdPx = with(density) { 10.dp.toPx() }
    val fallbackRowStridePx = with(density) { 94.dp.toPx() }
    val verticalSpacingPx = with(density) { 14.dp.toPx() }

    val memberApps = remember(folder.apps, appsByKey) {
        folder.apps.mapNotNull { appsByKey[it] }
    }
    val baseApps = remember(memberApps, draggedAppKey) {
        if (draggedAppKey == null) memberApps else memberApps.filterNot { it.key == draggedAppKey }
    }

    // Live slot index computation whenever an app is dragged inside the open folder card
    val liveHoverIndex: Int? = remember(
        isShowing,
        draggedAppKey,
        dragPointerInWindow,
        isSpringLoadGrace,
        cardBoundsInWindow,
        gridBoundsInWindow,
        baseApps.size,
        gridState.firstVisibleItemIndex,
        gridState.firstVisibleItemScrollOffset,
    ) {
        if (!isShowing || draggedAppKey == null || dragPointerInWindow == null) {
            null
        } else if (cardBoundsInWindow == androidx.compose.ui.geometry.Rect.Zero ||
            !cardBoundsInWindow.contains(dragPointerInWindow)
        ) {
            if (isSpringLoadGrace) baseApps.size else null
        } else if (gridBoundsInWindow == androidx.compose.ui.geometry.Rect.Zero || baseApps.isEmpty()) {
            0
        } else {
            val cols = 4
            val cellW = (gridBoundsInWindow.width / cols).coerceAtLeast(1f)
            val measuredItemH = gridState.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height?.toFloat()
            val rowStride = if (measuredItemH != null && measuredItemH > 10f) {
                measuredItemH + verticalSpacingPx
            } else {
                fallbackRowStridePx
            }
            val scrollPx = (gridState.firstVisibleItemIndex / cols) * rowStride +
                gridState.firstVisibleItemScrollOffset.toFloat()
            val relX = (dragPointerInWindow.x - gridBoundsInWindow.left).coerceIn(0f, gridBoundsInWindow.width - 1f)
            val relY = (dragPointerInWindow.y - gridBoundsInWindow.top + scrollPx).coerceAtLeast(0f)
            val col = (relX / cellW).toInt().coerceIn(0, cols - 1)
            val row = (relY / rowStride).toInt().coerceAtLeast(0)
            (row * cols + col).coerceIn(0, baseApps.size)
        }
    }

    // Report live hover slot to PixelHomeScreen + play tactile tick on each reorder shift
    var lastTickedHoverSlot by remember(folder.id, draggedAppKey) { mutableIntStateOf(-1) }
    LaunchedEffect(liveHoverIndex, isShowing) {
        onHoverSlotChanged(if (isShowing) liveHoverIndex else null)
        if (isShowing && liveHoverIndex != null) {
            if (lastTickedHoverSlot != -1 && lastTickedHoverSlot != liveHoverIndex) {
                HapticUtil.tick(view, hapticsEnabled)
            }
            lastTickedHoverSlot = liveHoverIndex
        } else {
            lastTickedHoverSlot = -1
        }
    }

    val displaySlots = remember(baseApps, draggedAppKey, liveHoverIndex) {
        buildList<FolderOverlaySlot> {
            baseApps.forEach { add(FolderOverlaySlot.AppSlot(it)) }
            if (draggedAppKey != null && liveHoverIndex != null) {
                val safeIdx = liveHoverIndex.coerceIn(0, size)
                add(safeIdx, FolderOverlaySlot.Placeholder(draggedAppKey))
            }
        }
    }

    fun requestClose() {
        val trimmed = draftTitle.trim()
        if (editingTitle && trimmed != folder.name) {
            onRenameFolder(folder, trimmed)
        }
        editingTitle = false
        menuForApp = null
        onDismiss()
    }

    BackHandler(enabled = isShowing) {
        requestClose()
    }

    val currentFolder by rememberUpdatedState(folder)
    val currentOnStartDrag by rememberUpdatedState(onStartDragAppFromFolder)
    val currentOnLaunch by rememberUpdatedState(onLaunchApp)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)

    val cardContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            // Header: Folder Name / Inline Editor
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (editingTitle) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isOledActive) Color(0xFF0E0E0E) else colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.weight(1f),
                    ) {
                        BasicTextField(
                            value = draftTitle,
                            onValueChange = { draftTitle = it.take(28) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                color = colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            cursorBrush = SolidColor(colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    onRenameFolder(folder, draftTitle.trim())
                                    editingTitle = false
                                },
                            ),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (draftTitle.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.pixel_folder_rename),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            onRenameFolder(folder, draftTitle.trim())
                            editingTitle = false
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = stringResource(R.string.action_done),
                            tint = colorScheme.primary,
                        )
                    }
                } else {
                    val hasManualName = folder.name.isNotBlank()
                    Text(
                        text = if (hasManualName) folder.name else stringResource(R.string.pixel_folder_rename),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = if (hasManualName) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (hasManualName) colorScheme.onSurface else colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = draggedAppKey == null) { editingTitle = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                    if (draggedAppKey == null) {
                        IconButton(onClick = { editingTitle = true }) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.pixel_folder_rename),
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = { requestClose() }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (displaySlots.isEmpty()) {
                Text(
                    text = stringResource(R.string.home_folder_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    state = gridState,
                    userScrollEnabled = draggedAppKey == null,
                    contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 104.dp, max = 336.dp)
                        .onGloballyPositioned { gridBoundsInWindow = it.boundsInWindow() },
                ) {
                    items(displaySlots, key = { it.stableKey }) { slot ->
                        when (slot) {
                            is FolderOverlaySlot.Placeholder -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(74.dp)
                                        .animateItem(
                                            fadeInSpec = tween(140),
                                            fadeOutSpec = tween(110),
                                            placementSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(colorScheme.primary.copy(alpha = 0.16f))
                                        .border(
                                            width = 1.8.dp,
                                            color = colorScheme.primary.copy(alpha = 0.78f),
                                            shape = RoundedCornerShape(18.dp),
                                        ),
                                )
                            }

                            is FolderOverlaySlot.AppSlot -> {
                                val app = slot.app
                                var itemBounds by remember { mutableStateOf<Rect?>(null) }
                                var tileBoundsInWin by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
                                var isHoldingTile by remember { mutableStateOf(false) }
                                val holdScale by animateFloatAsState(
                                    targetValue = if (isHoldingTile) 1.10f else 1f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                    label = "folderMemberHoldScale",
                                )
                                val label = nameOverrides[app.key] ?: app.label
                                val hasNotif = showAppNotifications &&
                                    !notificationsByPackage[app.packageName].isNullOrEmpty()

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = tween(140),
                                            fadeOutSpec = tween(110),
                                            placementSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                        .clip(RoundedCornerShape(14.dp))
                                        .onGloballyPositioned { coords ->
                                            val win = coords.boundsInWindow()
                                            tileBoundsInWin = win
                                            itemBounds = Rect(
                                                win.left.toInt(),
                                                win.top.toInt(),
                                                win.right.toInt(),
                                                win.bottom.toInt(),
                                            )
                                        }
                                        .graphicsLayer {
                                            scaleX = holdScale
                                            scaleY = holdScale
                                        }
                                        .pointerInput(folder.id, app.key) {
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
                                                        requestClose()
                                                        currentOnLaunch(app, itemBounds)
                                                        return@awaitEachGesture
                                                    }
                                                    TileGestureOutcome.MOVED -> return@awaitEachGesture
                                                    TileGestureOutcome.LONG_PRESS -> Unit
                                                }

                                                HapticUtil.tick(view, currentHaptics)
                                                isHoldingTile = true
                                                var maxDist = 0f
                                                var startedDrag = false
                                                try {
                                                    while (true) {
                                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!change.pressed) {
                                                            if (!startedDrag) {
                                                                menuForApp = app
                                                            }
                                                            break
                                                        }
                                                        change.consume()
                                                        val dist = (change.position - down.position).getDistance()
                                                        if (dist > maxDist) maxDist = dist
                                                        if (maxDist >= dragThresholdPx) {
                                                            startedDrag = true
                                                            isHoldingTile = false
                                                            val ptrWin = Offset(
                                                                tileBoundsInWin.left + change.position.x,
                                                                tileBoundsInWin.top + change.position.y,
                                                            )
                                                            currentOnStartDrag(currentFolder, app, ptrWin)
                                                            break
                                                        }
                                                    }
                                                } finally {
                                                    isHoldingTile = false
                                                }
                                            }
                                        }
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                ) {
                                    Box {
                                        AppIcon(app = app, sizeDp = 46)
                                        if (hasNotif) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 2.dp, y = (-2).dp)
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(colorScheme.primary)
                                                    .border(1.5.dp, colorScheme.surface, CircleShape),
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (draggedAppKey == null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            onDissolveFolder(folder)
                            onDismiss()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.pixel_folder_dissolve))
                    }
                }
            }
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .background(Color.Black.copy(alpha = (0.42f * openProgress.value).coerceIn(0f, 0.42f)))
            .then(
                if (isShowing && draggedAppKey == null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { requestClose() },
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        val cardScaleDragBoost by animateFloatAsState(
            targetValue = if (draggedAppKey != null && liveHoverIndex != null) 1.02f else 1f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
            label = "folderCardDragBoost",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .padding(horizontal = 8.dp)
                .onGloballyPositioned { coords ->
                    val bounds = coords.boundsInWindow()
                    cardBoundsInWindow = bounds
                    if (isShowing) {
                        onFolderCardBoundsChanged(bounds)
                    }
                }
                .graphicsLayer {
                    val p = openProgress.value.coerceIn(0f, 1.15f)
                    val scale = (0.40f + 0.60f * p) * cardScaleDragBoost
                    scaleX = scale
                    scaleY = scale
                    alpha = (p * 1.35f).coerceIn(0f, 1f)
                    val src = renderedSourceBounds
                    if (src != null &&
                        src != androidx.compose.ui.geometry.Rect.Zero &&
                        containerSize.width > 0 &&
                        containerSize.height > 0
                    ) {
                        val inv = (1f - p).coerceIn(-0.15f, 1f)
                        translationX = (src.center.x - containerSize.width * 0.5f) * inv
                        translationY = (src.center.y - containerSize.height * 0.5f) * inv
                    }
                }
                .then(
                    if (isShowing && draggedAppKey == null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (isGlassActive) {
                GlassDialogContainer(
                    cornerRadiusDp = 28.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    cardContent()
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = if (isOledActive) Color.Black else dynamicSurfaceColor(alpha = 0.94f),
                    border = BorderStroke(
                        width = if (draggedAppKey != null && liveHoverIndex != null) 1.8.dp else 1.dp,
                        color = if (draggedAppKey != null && liveHoverIndex != null) {
                            colorScheme.primary.copy(alpha = 0.65f)
                        } else if (isOledActive) {
                            Color(0xFF262626)
                        } else {
                            dynamicBorderColor(alpha = 0.16f)
                        },
                    ),
                    tonalElevation = if (isOledActive) 0.dp else 8.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    cardContent()
                }
            }
        }
    }

    menuForApp?.let { target ->
        val displayName = nameOverrides[target.key] ?: target.label
        ScopedThemeIdOverride(menuThemeId) {
            AppMenuDialog(
                app = target,
                displayName = displayName,
                onDismissRequest = { menuForApp = null },
                items = listOf(
                    AppMenuItem(
                        title = stringResource(R.string.pixel_folder_move_out),
                        icon = Icons.Filled.AddToHomeScreen,
                        onClick = {
                            menuForApp = null
                            onMoveAppOutToHome(folder, target)
                        },
                    ),
                    AppMenuItem(
                        title = stringResource(R.string.pixel_folder_remove_app),
                        icon = Icons.Filled.RemoveCircleOutline,
                        onClick = {
                            menuForApp = null
                            onRemoveAppFromFolder(folder, target)
                        },
                        isDestructive = true,
                    ),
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
                ),
            )
        }
    }
}
