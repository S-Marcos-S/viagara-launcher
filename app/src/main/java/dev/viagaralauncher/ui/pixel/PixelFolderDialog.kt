// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.content.Intent
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import dev.viagaralauncher.R
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.Folder
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.notification.AppNotificationItem
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.common.AppMenuDialog
import dev.viagaralauncher.ui.common.AppMenuItem
import dev.viagaralauncher.ui.common.FolderIconImage
import dev.viagaralauncher.ui.common.LocalIconConfig
import dev.viagaralauncher.ui.common.toComposeShape
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassDialogContainer
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface

/**
 * Pixel-style circular folder icon displaying either a user custom icon override
 * or a 2x2 miniature grid of up to four member app icons inside a frosted container.
 */
@Composable
fun PixelFolderIcon(
    folder: Folder,
    appsByKey: Map<String, AppInfo>,
    sizeDp: Int,
    hasNotification: Boolean = false,
    isDropTarget: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val scale by animateFloatAsState(
        targetValue = if (isDropTarget) 1.14f else 1f,
        animationSpec = tween(durationMillis = 140),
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

            if (iconConfig.themedIcons && iconConfig.themedIconStyle == ThemedIconStyle.GLASS) {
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
                val containerColor = if (iconConfig.themedIcons) {
                    when (iconConfig.themedIconStyle) {
                        ThemedIconStyle.MATERIAL_YOU -> colorScheme.secondaryContainer.copy(alpha = 0.88f)
                        ThemedIconStyle.MINIMALIST -> colorScheme.secondaryContainer.copy(alpha = 0.24f)
                        ThemedIconStyle.OLED_DARK -> Color.Black
                        ThemedIconStyle.GLASS -> colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    }
                } else {
                    colorScheme.surfaceVariant.copy(alpha = 0.72f)
                }
                val containerBorderColor = when {
                    isDropTarget -> colorScheme.primary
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

/**
 * Floating Pixel folder popup dialog with inline folder title editing, multi-column app grid,
 * notification badges, and member removal / dissolve folder controls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PixelFolderDialog(
    folder: Folder,
    appsByKey: Map<String, AppInfo>,
    nameOverrides: Map<String, String>,
    notificationsByPackage: Map<String, List<AppNotificationItem>>,
    showAppNotifications: Boolean,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onLaunchApp: (AppInfo, Rect?) -> Unit,
    onRenameFolder: (Folder, String) -> Unit,
    onRemoveAppFromFolder: (Folder, AppInfo) -> Unit,
    onMoveAppOutToHome: (Folder, AppInfo) -> Unit,
    onDissolveFolder: (Folder) -> Unit,
    sourceBoundsInWindow: androidx.compose.ui.geometry.Rect? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current

    var editingTitle by remember(folder.id) { mutableStateOf(false) }
    var draftTitle by remember(folder.id, folder.name) { mutableStateOf(folder.name) }
    var menuForApp by remember { mutableStateOf<AppInfo?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var isDismissing by remember { mutableStateOf(false) }

    // HyperOS / ColorOS spring-zoom opening animation anchored to the folder's tile bounds
    val openProgress = remember(folder.id) { Animatable(0f) }
    LaunchedEffect(folder.id) {
        openProgress.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.78f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    fun dismissAnimated() {
        if (isDismissing) return
        isDismissing = true
        if (editingTitle && draftTitle.isNotBlank() && draftTitle != folder.name) {
            onRenameFolder(folder, draftTitle.trim())
        }
        scope.launch {
            openProgress.animateTo(0f, animationSpec = tween(durationMillis = 150))
            onDismiss()
        }
    }

    val memberApps = remember(folder.apps, appsByKey) {
        folder.apps.mapNotNull { appsByKey[it] }
    }

    DisposableEffect(view) {
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dialogWindow != null) {
            dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val params = dialogWindow.attributes
            params.blurBehindRadius = 36
            dialogWindow.attributes = params
        }
        onDispose {}
    }

    Dialog(
        onDismissRequest = { dismissAnimated() },
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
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
                            color = colorScheme.surfaceVariant.copy(alpha = 0.65f),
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
                                        val finalName = draftTitle.trim().ifEmpty { folder.name }
                                        onRenameFolder(folder, finalName)
                                        editingTitle = false
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = {
                                val finalName = draftTitle.trim().ifEmpty { folder.name }
                                onRenameFolder(folder, finalName)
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
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { editingTitle = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                        IconButton(onClick = { editingTitle = true }) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.pixel_folder_rename),
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(onClick = { dismissAnimated() }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_close),
                                tint = colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (memberApps.isEmpty()) {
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
                        contentPadding = PaddingValues(vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                    ) {
                        items(memberApps, key = { it.key }) { app ->
                            var itemBounds by remember { mutableStateOf<Rect?>(null) }
                            val label = nameOverrides[app.key] ?: app.label
                            val hasNotif = showAppNotifications &&
                                !notificationsByPackage[app.packageName].isNullOrEmpty()

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .onGloballyPositioned { coords ->
                                        itemBounds = coords.boundsInWindow().let {
                                            Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt())
                                        }
                                    }
                                    .combinedClickable(
                                        onClick = {
                                            onDismiss()
                                            onLaunchApp(app, itemBounds)
                                        },
                                        onLongClick = {
                                            HapticUtil.tick(view, hapticsEnabled)
                                            menuForApp = app
                                        },
                                    )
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

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { containerSize = it }
                .background(Color.Black.copy(alpha = (0.36f * openProgress.value).coerceIn(0f, 0.36f)))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissAnimated() },
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .padding(horizontal = 8.dp)
                    .graphicsLayer {
                        val p = openProgress.value.coerceIn(0f, 1.15f)
                        val scale = 0.42f + 0.58f * p
                        scaleX = scale
                        scaleY = scale
                        alpha = (p * 1.4f).coerceIn(0f, 1f)
                        if (sourceBoundsInWindow != null &&
                            sourceBoundsInWindow != androidx.compose.ui.geometry.Rect.Zero &&
                            containerSize.width > 0 &&
                            containerSize.height > 0
                        ) {
                            val inv = (1f - p).coerceIn(-0.15f, 1f)
                            translationX = (sourceBoundsInWindow.center.x - containerSize.width * 0.5f) * inv
                            translationY = (sourceBoundsInWindow.center.y - containerSize.height * 0.5f) * inv
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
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
                        color = dynamicSurfaceColor(alpha = 0.94f),
                        border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.16f)),
                        tonalElevation = 8.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        cardContent()
                    }
                }
            }
        }
    }

    menuForApp?.let { target ->
        val displayName = nameOverrides[target.key] ?: target.label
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
