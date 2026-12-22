// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.settings

import android.app.WallpaperManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import dev.viagaralauncher.service.HapticUtil
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.ui.platform.LocalContext
import dev.viagaralauncher.root.AppRootInspector
import dev.viagaralauncher.root.ShizukuBridge
import dev.viagaralauncher.root.ShizukuStatus
import dev.viagaralauncher.update.RootInstaller
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.viagaralauncher.data.AppFont
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.ClockStyle
import dev.viagaralauncher.data.EdgeSide
import dev.viagaralauncher.data.IconPackRepository
import dev.viagaralauncher.data.IconShape
import dev.viagaralauncher.data.IconThemeRepository
import dev.viagaralauncher.data.LauncherMode
import dev.viagaralauncher.data.LauncherThemeObject
import dev.viagaralauncher.data.PixelGridSize
import dev.viagaralauncher.data.RemoteIconThemeDefinition
import dev.viagaralauncher.data.TextColorMode
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.data.Prefs
import androidx.compose.runtime.collectAsState
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.theme.toFontFamily
import dev.viagaralauncher.BuildConfig
import dev.viagaralauncher.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.LocalOledThemeActive
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassDialogContainer
import dev.viagaralauncher.ui.theme.glass.GlassStyle
import dev.viagaralauncher.ui.theme.glass.GlassSurface
import dev.viagaralauncher.ui.theme.glass.WallpaperGlassProvider

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    hiddenCount: Int,
    iconPacks: List<IconPackRepository.IconPackInfo>,
    iconPackPackage: String?,
    previewApp: AppInfo?,
    iconSizeDp: Int,
    labelSizeSp: Int,
    itemSpacingDp: Int,
    font: AppFont,
    hideStatusBar: Boolean,
    dimWallpaperAlpha: Float,
    hapticsEnabled: Boolean,
    dimHomeAlpha: Float,
    showFavoriteLabels: Boolean,
    textColorMode: TextColorMode,
    doubleTapToLock: Boolean,
    edgeSide: EdgeSide,
    alwaysShowAz: Boolean,
    showAlphabet: Boolean,
    alignRight: Boolean,
    nowPlayingEnabled: Boolean,
    nowPlayingListenerEnabled: Boolean,
    onSetIconPack: (String?) -> Unit,
    onSetIconSize: (Int) -> Unit,
    onSetLabelSize: (Int) -> Unit,
    onSetItemSpacing: (Int) -> Unit,
    onSetFont: (AppFont) -> Unit,
    onSetHideStatusBar: (Boolean) -> Unit,
    onSetDimWallpaper: (Float) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetDimHome: (Float) -> Unit,
    onSetShowFavoriteLabels: (Boolean) -> Unit,
    onSetTextColorMode: (TextColorMode) -> Unit,
    onSetDoubleTapToLock: (Boolean) -> Unit,
    onSetEdgeSide: (EdgeSide) -> Unit,
    onSetAlwaysShowAz: (Boolean) -> Unit,
    onSetShowAlphabet: (Boolean) -> Unit,
    onSetAlignRight: (Boolean) -> Unit,
    onSetNowPlayingEnabled: (Boolean) -> Unit,
    audioVisualizerEnabled: Boolean = false,
    onSetAudioVisualizerEnabled: (Boolean) -> Unit = {},
    audioVisualizerSpeed: Float = 0.50f,
    onSetAudioVisualizerSpeed: (Float) -> Unit = {},
    showAppNotifications: Boolean,
    onSetShowAppNotifications: (Boolean) -> Unit,
    folderWindowPopup: Boolean,
    onSetFolderWindowPopup: (Boolean) -> Unit,
    shadeGestureReady: Boolean,
    clockStyle: ClockStyle = ClockStyle.CLASSIC,
    onOpenClockStyle: () -> Unit = {},
    themedIcons: Boolean = false,
    themedIconStyle: ThemedIconStyle = ThemedIconStyle.MATERIAL_YOU,
    remoteIconThemeId: String? = null,
    onSetThemedIcons: (Boolean) -> Unit = {},
    onSetThemedIconStyle: (ThemedIconStyle) -> Unit = {},
    onSetRemoteIconThemeId: (String?) -> Unit = {},
    iconShape: IconShape = IconShape.MATERIAL_YOU,
    onSetIconShape: (IconShape) -> Unit = {},
    activeThemeId: String = "system_dynamic",
    onSetActiveThemeId: (String) -> Unit = {},
    objectThemes: Map<String, String> = emptyMap(),
    onSetObjectTheme: (String, String?) -> Unit = { _, _ -> },
    onClearObjectThemes: () -> Unit = {},
    onOpenAccessibilitySettings: () -> Unit,
    onOpenHiddenApps: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenDynamicButtonSettings: () -> Unit,
    onOpenSearchSettings: () -> Unit = {},
    isDefaultLauncher: Boolean = false,
    onOpenDefaultLauncherSettings: () -> Unit = {},
    onOpenBackupSettings: () -> Unit = {},
    launcherMode: LauncherMode = LauncherMode.MINIMAL,
    onSetLauncherMode: (LauncherMode) -> Unit = {},
    previewApps: List<AppInfo> = emptyList(),
    pixelGridSize: PixelGridSize = PixelGridSize.GRID_5X5,
    onSetPixelGridSize: (PixelGridSize) -> Unit = {},
    pixelShowAtAGlance: Boolean = true,
    onSetPixelShowAtAGlance: (Boolean) -> Unit = {},
    pixelAtAGlanceStyleName: String = "Pixel Classic",
    onOpenPixelAtAGlanceStyle: () -> Unit = {},
    pixelShowSearchBar: Boolean = true,
    onSetPixelShowSearchBar: (Boolean) -> Unit = {},
    pixelShowHomeLabels: Boolean = true,
    onSetPixelShowHomeLabels: (Boolean) -> Unit = {},
    pixelShowDockLabels: Boolean = false,
    onSetPixelShowDockLabels: (Boolean) -> Unit = {},
    pixelShowSuggestedApps: Boolean = true,
    onSetPixelShowSuggestedApps: (Boolean) -> Unit = {},
    pixelSwipeDownShade: Boolean = true,
    onSetPixelSwipeDownShade: (Boolean) -> Unit = {},
    pixelDrawerLiquidGlass: Boolean = false,
    onSetPixelDrawerLiquidGlass: (Boolean) -> Unit = {},
    onResetPixelLayout: () -> Unit = {},
    isBetaTester: Boolean = false,
    onSetIsBetaTester: (Boolean) -> Unit = {},
    telemetryEnabled: Boolean = false,
    onSetTelemetryEnabled: (Boolean) -> Unit = {},
    onBack: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    val isDark = isSystemInDarkTheme()
    val isGlassActive = LocalGlassThemeActive.current || activeThemeId == "glass"
    val backgroundColor = if (isGlassActive) {
        if (isDark) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.45f)
    } else {
        surface
    }
    val topBarColor = if (isGlassActive) Color.Transparent else surface
    val isRootAvailable = remember { RootInstaller.isRootAvailable() }
    val settingsContext = LocalContext.current
    val prefs = remember(settingsContext) { Prefs(settingsContext) }
    val shizukuStatus by ShizukuBridge.status.collectAsState()
    val remoteIconThemes by IconThemeRepository.themes.collectAsState()
    LaunchedEffect(Unit) {
        ShizukuBridge.refreshStatus(settingsContext)
        IconThemeRepository.refreshCatalog(settingsContext, force = true)
    }
    val hasPrivilegeOrShizuku = remember(isRootAvailable, shizukuStatus) {
        isRootAvailable || AppRootInspector.isPrivilegePossible(settingsContext)
    }

    val isPixelMode = launcherMode == LauncherMode.PIXEL
    val wallpaperTick by WallpaperGlassProvider.wallpaperTick.collectAsState()
    val isLiveWallpaper = remember(settingsContext, wallpaperTick) {
        runCatching { WallpaperManager.getInstance(settingsContext).wallpaperInfo != null }.getOrDefault(false)
    }
    var confirmResetPixelLayout by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = topBarColor,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxWidth(),
        ) {
            item {
                Section(stringResource(R.string.settings_section_launcher_mode), isGlassActive = isGlassActive) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = stringResource(R.string.settings_launcher_mode_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.settings_launcher_mode_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        )
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledChip(
                                label = stringResource(R.string.settings_launcher_mode_minimal),
                                selected = launcherMode == LauncherMode.MINIMAL,
                                onClick = { onSetLauncherMode(LauncherMode.MINIMAL) },
                            )
                            FilledChip(
                                label = stringResource(R.string.settings_launcher_mode_pixel),
                                selected = launcherMode == LauncherMode.PIXEL,
                                onClick = { onSetLauncherMode(LauncherMode.PIXEL) },
                            )
                        }
                    }
                }
            }
            if (isPixelMode) {
                item {
                    Section(stringResource(R.string.pixel_settings_section_grid), isGlassActive = isGlassActive) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = stringResource(R.string.pixel_settings_grid_size),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PixelGridSize.entries.forEach { size ->
                                    FilledChip(
                                        label = size.label,
                                        selected = pixelGridSize == size,
                                        onClick = { onSetPixelGridSize(size) },
                                    )
                                }
                            }
                        }
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.pixel_settings_at_a_glance),
                            detail = stringResource(R.string.pixel_settings_at_a_glance_detail),
                            checked = pixelShowAtAGlance,
                            onCheckedChange = onSetPixelShowAtAGlance,
                        )
                        if (pixelShowAtAGlance) {
                            RowDivider()
                            NavigationRow(
                                label = stringResource(R.string.pixel_settings_at_a_glance_style),
                                detail = pixelAtAGlanceStyleName,
                                onClick = onOpenPixelAtAGlanceStyle,
                            )
                        }
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.pixel_settings_search_bar),
                            detail = stringResource(R.string.pixel_settings_search_bar_detail),
                            checked = pixelShowSearchBar,
                            onCheckedChange = onSetPixelShowSearchBar,
                        )
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.pixel_settings_drawer_liquid_glass),
                            detail = stringResource(
                                if (isLiveWallpaper) R.string.pixel_settings_drawer_liquid_glass_live_blocked
                                else R.string.pixel_settings_drawer_liquid_glass_detail,
                            ),
                            checked = !isLiveWallpaper && pixelDrawerLiquidGlass,
                            enabled = !isLiveWallpaper,
                            onCheckedChange = { enabled ->
                                if (!isLiveWallpaper) onSetPixelDrawerLiquidGlass(enabled)
                            },
                        )
                    }
                }
            }
            item {
                Section(stringResource(R.string.settings_section_appearance), isGlassActive = isGlassActive) {
                    ThemeColorPaletteRow(
                        activeThemeId = activeThemeId,
                        hapticsEnabled = hapticsEnabled,
                        onSelectTheme = onSetActiveThemeId,
                    )
                    RowDivider()
                    ObjectThemesAccordionRow(
                        activeThemeId = activeThemeId,
                        objectThemes = objectThemes,
                        isPixelMode = isPixelMode,
                        hapticsEnabled = hapticsEnabled,
                        onSetObjectTheme = onSetObjectTheme,
                        onClearObjectThemes = onClearObjectThemes,
                    )
                    RowDivider()
                    if (isPixelMode) {
                        PixelIconsPreview(previewApps = previewApps, iconSizeDp = iconSizeDp)
                    } else {
                        // Live preview of exactly how a home row will render.
                        RowPreview(previewApp, iconSizeDp, labelSizeSp, font)
                    }
                    RowDivider()
                    IconPackRow(iconPacks, iconPackPackage, onSetIconPack)
                    RowDivider()
                    IconShapeRow(iconShape, onSetIconShape)
                    RowDivider()
                    SwitchRowWithDetail(
                        label = stringResource(R.string.settings_themed_icons),
                        detail = stringResource(R.string.settings_themed_icons_detail),
                        checked = themedIcons,
                        onCheckedChange = onSetThemedIcons,
                    )
                    if (themedIcons) {
                        RowDivider()
                        ThemedIconStyleRow(
                            selected = themedIconStyle,
                            selectedRemoteId = remoteIconThemeId,
                            remoteThemes = remoteIconThemes,
                            onSelectBuiltIn = onSetThemedIconStyle,
                            onSelectRemote = { remote -> onSetRemoteIconThemeId(remote.id) },
                        )
                    }
                    RowDivider()
                    val iconMin = if (isPixelMode) 36f else 32f
                    SliderRow(
                        label = stringResource(R.string.settings_icon_size),
                        value = iconSizeDp.toFloat().coerceIn(iconMin, 96f),
                        range = iconMin..96f,
                        valueLabel = "${iconSizeDp.coerceIn(iconMin.toInt(), 96)}dp",
                        onValueChange = { onSetIconSize(it.toInt()) },
                    )
                    if (!isPixelMode) {
                        RowDivider()
                        SliderRow(
                            label = stringResource(R.string.settings_text_size),
                            value = labelSizeSp.toFloat(),
                            range = 10f..28f,
                            valueLabel = "${labelSizeSp}sp",
                            onValueChange = { onSetLabelSize(it.toInt()) },
                        )
                        RowDivider()
                        SliderRow(
                            label = stringResource(R.string.settings_favorite_spacing),
                            value = itemSpacingDp.toFloat(),
                            range = 0f..40f,
                            valueLabel = "${itemSpacingDp}dp",
                            onValueChange = { onSetItemSpacing(it.toInt()) },
                        )
                    }
                    RowDivider()
                    FontRow(font, onSetFont)
                    RowDivider()
                    TextColorRow(textColorMode, onSetTextColorMode)
                    if (!isPixelMode) {
                        RowDivider()
                        NavigationRow(
                            label = stringResource(R.string.settings_clock_style),
                            detail = stringResource(clockStyle.labelRes()),
                            onClick = onOpenClockStyle,
                        )
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.settings_right_handed),
                            detail = stringResource(R.string.settings_right_handed_detail),
                            checked = alignRight,
                            onCheckedChange = onSetAlignRight,
                        )
                        RowDivider()
                        SwitchRow(stringResource(R.string.settings_show_names), showFavoriteLabels, onSetShowFavoriteLabels)
                    } else {
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.pixel_settings_home_labels),
                            detail = stringResource(R.string.pixel_settings_home_labels_detail),
                            checked = pixelShowHomeLabels,
                            onCheckedChange = onSetPixelShowHomeLabels,
                        )
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.pixel_settings_dock_labels),
                            detail = stringResource(R.string.pixel_settings_dock_labels_detail),
                            checked = pixelShowDockLabels,
                            onCheckedChange = onSetPixelShowDockLabels,
                        )
                    }
                    RowDivider()
                    SwitchRow(stringResource(R.string.settings_hide_status_bar), hideStatusBar, onSetHideStatusBar)
                    RowDivider()
                    SliderRow(
                        label = stringResource(R.string.settings_dim_home),
                        value = dimHomeAlpha,
                        range = 0f..0.85f,
                        valueLabel = "${(dimHomeAlpha * 100).toInt()}%",
                        onValueChange = onSetDimHome,
                        step = 0.05f,
                    )
                    RowDivider()
                    SliderRow(
                        label = stringResource(R.string.settings_dim_applist),
                        value = dimWallpaperAlpha,
                        range = 0f..0.85f,
                        valueLabel = "${(dimWallpaperAlpha * 100).toInt()}%",
                        onValueChange = onSetDimWallpaper,
                        step = 0.05f,
                    )
                }
            }

            item {
                Section(stringResource(R.string.settings_section_behavior), isGlassActive = isGlassActive) {
                    NavigationRow(
                        label = stringResource(R.string.settings_default_launcher),
                        detail = stringResource(
                            if (isDefaultLauncher) R.string.settings_default_launcher_is_default
                            else R.string.settings_default_launcher_set
                        ),
                        onClick = onOpenDefaultLauncherSettings,
                    )
                    RowDivider()
                    SwitchRowWithDetail(
                        label = stringResource(R.string.settings_haptics),
                        detail = stringResource(R.string.settings_haptics_detail),
                        checked = hapticsEnabled,
                        onCheckedChange = onSetHaptics,
                    )
                    if (!isPixelMode) {
                        RowDivider()
                        EdgeSideRow(edgeSide, onSetEdgeSide)
                    }
                    RowDivider()
                    // App Inspector toggle (Root or Shizuku)
                    if (hasPrivilegeOrShizuku) {
                        val inspectorEnabled by prefs.appInspectorEnabled.collectAsState(initial = false)
                        SwitchRowWithDetail(
                            label = stringResource(R.string.settings_app_inspector_title),
                            detail = stringResource(R.string.settings_app_inspector_summary),
                            checked = inspectorEnabled,
                            onCheckedChange = { enabled ->
                                prefs.setAppInspectorEnabled(enabled)
                            },
                        )
                        RowDivider()
                    }
                    val canLockScreen = remember(shadeGestureReady, isRootAvailable) {
                        shadeGestureReady || isRootAvailable
                    }
                    SwitchRowWithDetail(
                        label = stringResource(R.string.settings_double_tap_lock),
                        detail = stringResource(
                            if (doubleTapToLock && !canLockScreen) R.string.settings_double_tap_lock_not_ready
                            else R.string.settings_double_tap_lock_detail
                        ),
                        checked = doubleTapToLock,
                        onCheckedChange = { enable ->
                            onSetDoubleTapToLock(enable)
                            if (enable && !canLockScreen) {
                                onOpenAccessibilitySettings()
                            }
                        },
                    )
                    if (doubleTapToLock && !canLockScreen) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            FilledChip(
                                label = stringResource(R.string.settings_enable),
                                selected = false,
                                onClick = onOpenAccessibilitySettings,
                            )
                        }
                    }
                    if (!isPixelMode) {
                        RowDivider()
                        SwitchRow(stringResource(R.string.settings_always_show_az), alwaysShowAz, onSetAlwaysShowAz)
                    } else {
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.pixel_settings_swipe_down_shade),
                            detail = stringResource(R.string.pixel_settings_swipe_down_shade_detail),
                            checked = pixelSwipeDownShade,
                            onCheckedChange = onSetPixelSwipeDownShade,
                        )
                    }
                    RowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_shade_gesture), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(
                                    if (shadeGestureReady) R.string.settings_shade_ready
                                    else R.string.settings_shade_not_ready
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                        if (!shadeGestureReady) {
                            FilledChip(stringResource(R.string.settings_enable), selected = false, onClick = onOpenAccessibilitySettings)
                        }
                    }
                    if (!isPixelMode) {
                        RowDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenDynamicButtonSettings)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_dynamic_button), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    stringResource(R.string.settings_dynamic_button_detail),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = null,
                                modifier = Modifier.padding(4.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            )
                        }
                    }
                    RowDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenSearchSettings)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_search_title), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(R.string.settings_search_detail),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        )
                    }
                }
            }

            item {
                Section(stringResource(R.string.settings_section_now_playing), isGlassActive = isGlassActive) {
                    SwitchRow(stringResource(R.string.settings_now_playing_show), nowPlayingEnabled, onSetNowPlayingEnabled)
                    RowDivider()
                    SwitchRowWithDetail(
                        label = "Visualizador de música",
                        detail = "Exibe um espectro animado baseado no áudio reproduzido pelo sistema. Requer acesso root.",
                        checked = audioVisualizerEnabled,
                        onCheckedChange = onSetAudioVisualizerEnabled,
                    )
                    if (audioVisualizerEnabled) {
                        RowDivider()
                        val speedPercent = (audioVisualizerSpeed * 100).toInt()
                        val speedDesc = when {
                            audioVisualizerSpeed <= 0.20f -> "Ultra suave"
                            audioVisualizerSpeed <= 0.40f -> "Suave"
                            audioVisualizerSpeed <= 0.70f -> "Equilibrado"
                            audioVisualizerSpeed <= 0.90f -> "Dinâmico"
                            else -> "Rápido"
                        }
                        SliderRow(
                            label = "Velocidade do visualizador",
                            value = audioVisualizerSpeed,
                            range = 0.10f..1.00f,
                            valueLabel = "$speedPercent% ($speedDesc)",
                            onValueChange = onSetAudioVisualizerSpeed,
                            step = 0.10f,
                        )
                    }
                    RowDivider()
                    SwitchRowWithDetail(
                        label = stringResource(R.string.settings_show_notifications),
                        detail = stringResource(R.string.settings_show_notifications_detail),
                        checked = showAppNotifications,
                        onCheckedChange = onSetShowAppNotifications,
                    )
                    if (nowPlayingEnabled || showAppNotifications) {
                        RowDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(
                                        if (nowPlayingListenerEnabled) R.string.settings_notification_access_granted
                                        else R.string.settings_notification_access_missing
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    stringResource(R.string.settings_notification_access_detail),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                )
                            }
                            FilledChip(stringResource(R.string.settings_open_settings), selected = false, onClick = onOpenNotificationSettings)
                        }
                    }
                }
            }

            item {
                Section(stringResource(R.string.settings_section_apps), isGlassActive = isGlassActive) {
                    if (!isPixelMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenFavorites)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.settings_favorites), style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    stringResource(R.string.settings_favorites_detail),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForwardIos,
                                contentDescription = null,
                                modifier = Modifier.padding(4.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                            )
                        }
                        RowDivider()
                    } else {
                        SwitchRowWithDetail(
                            label = stringResource(R.string.pixel_settings_suggested_apps),
                            detail = stringResource(R.string.pixel_settings_suggested_apps_detail),
                            checked = pixelShowSuggestedApps,
                            onCheckedChange = onSetPixelShowSuggestedApps,
                        )
                        RowDivider()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenHiddenApps)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_hidden_apps), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (hiddenCount == 0) stringResource(R.string.settings_hidden_none)
                                else stringResource(R.string.settings_hidden_count, hiddenCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForwardIos,
                            contentDescription = null,
                            modifier = Modifier.padding(4.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        )
                    }
                    if (!isPixelMode) {
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.settings_folder_window_popup),
                            detail = stringResource(R.string.settings_folder_window_popup_detail),
                            checked = folderWindowPopup,
                            onCheckedChange = onSetFolderWindowPopup,
                        )
                    } else {
                        RowDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { confirmResetPixelLayout = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.pixel_settings_reset_layout),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                                Text(
                                    text = stringResource(R.string.pixel_settings_reset_layout_detail),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Section(stringResource(R.string.settings_section_backup), isGlassActive = isGlassActive) {
                    NavigationRow(
                        label = stringResource(R.string.settings_backup_title),
                        detail = stringResource(R.string.settings_backup_subtitle),
                        onClick = onOpenBackupSettings,
                    )
                }
            }

            item {
                Section(stringResource(R.string.settings_section_about), isGlassActive = isGlassActive) {
                    var showCurrentChangelog by remember { mutableStateOf(false) }
                    val context = LocalContext.current
                    val appVersionName = remember(context) {
                        runCatching {
                            context.packageManager.getPackageInfo(context.packageName, 0).versionName
                        }.getOrNull() ?: "0.59.64"
                    }
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            stringResource(R.string.settings_version, appVersionName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "O que há de novo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { showCurrentChangelog = true }.padding(vertical = 4.dp)
                        )
                    }
                    if (BuildConfig.ENABLE_SELF_UPDATER) {
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.settings_beta_tester_title),
                            detail = stringResource(R.string.settings_beta_tester_detail),
                            checked = isBetaTester,
                            onCheckedChange = onSetIsBetaTester,
                        )
                    }
                    if (BuildConfig.ENABLE_TELEMETRY) {
                        RowDivider()
                        SwitchRowWithDetail(
                            label = stringResource(R.string.settings_telemetry_title),
                            detail = stringResource(R.string.settings_telemetry_detail),
                            checked = telemetryEnabled,
                            onCheckedChange = onSetTelemetryEnabled,
                        )
                    }

                    if (showCurrentChangelog) {
                        var changelogText by remember { mutableStateOf("") }
                        val context = LocalContext.current
                        LaunchedEffect(Unit) {
                            changelogText = runCatching {
                                context.assets.open("CHANGELOG_LATEST.md").bufferedReader().use { it.readText() }
                            }.getOrDefault("Changelog indisponível.")
                        }

                        androidx.compose.ui.window.Dialog(
                            onDismissRequest = { showCurrentChangelog = false },
                            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { showCurrentChangelog = false },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                GlassDialogContainer(
                                    modifier = Modifier
                                        .fillMaxWidth(0.9f)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {},
                                        ),
                                    cornerRadiusDp = 24.dp,
                                    isGlassActive = isGlassActive,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(22.dp),
                                    ) {
                                        Text(
                                            text = "O que há de novo na v$appVersionName",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Spacer(Modifier.height(16.dp))
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 260.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
                                                .padding(14.dp)
                                                .verticalScroll(rememberScrollState()),
                                        ) {
                                            dev.viagaralauncher.ui.common.ChangelogMarkdownViewer(
                                                markdown = changelogText,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                        Spacer(Modifier.height(20.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            TextButton(onClick = { showCurrentChangelog = false }) {
                                                Text(stringResource(R.string.action_close))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    RowDivider()
                    val isPrivilegeReady = isRootAvailable || shizukuStatus == ShizukuStatus.READY
                    val privilegeSubtitle = when {
                        isRootAvailable -> stringResource(R.string.settings_root_available)
                        shizukuStatus == ShizukuStatus.READY -> stringResource(R.string.settings_privilege_shizuku_ready)
                        shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.settings_privilege_shizuku_permission)
                        shizukuStatus == ShizukuStatus.NOT_RUNNING -> stringResource(R.string.settings_privilege_shizuku_stopped)
                        else -> stringResource(R.string.settings_root_unavailable)
                    }
                    val privilegeBadge = when {
                        isRootAvailable -> stringResource(R.string.settings_root_badge_detected)
                        shizukuStatus == ShizukuStatus.READY -> stringResource(R.string.shizuku)
                        shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.settings_privilege_badge_authorize)
                        shizukuStatus == ShizukuStatus.NOT_RUNNING -> stringResource(R.string.settings_privilege_badge_start)
                        else -> stringResource(R.string.settings_root_badge_none)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                enabled = !isRootAvailable && (
                                    shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED ||
                                        shizukuStatus == ShizukuStatus.NOT_RUNNING
                                    ),
                            ) {
                                when (shizukuStatus) {
                                    ShizukuStatus.PERMISSION_REQUIRED -> ShizukuBridge.requestPermission()
                                    ShizukuStatus.NOT_RUNNING -> ShizukuBridge.openShizukuApp(settingsContext)
                                    else -> Unit
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_privilege_access),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = privilegeSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isPrivilegeReady || shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                },
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isPrivilegeReady || shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                            },
                        ) {
                            Text(
                                text = privilegeBadge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isPrivilegeReady || shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmResetPixelLayout) {
        AlertDialog(
            onDismissRequest = { confirmResetPixelLayout = false },
            title = { Text(stringResource(R.string.pixel_settings_reset_layout)) },
            text = { Text(stringResource(R.string.pixel_settings_reset_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmResetPixelLayout = false
                        onResetPixelLayout()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.pixel_settings_reset_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetPixelLayout = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

@Composable
private fun PixelIconsPreview(previewApps: List<AppInfo>, iconSizeDp: Int) {
    if (previewApps.isEmpty()) return
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            text = stringResource(R.string.settings_preview),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            previewApps.take(4).forEach { sampleApp ->
                AppIcon(
                    app = sampleApp,
                    sizeDp = iconSizeDp.coerceIn(36, 64),
                )
            }
        }
    }
}

@Composable
private fun Section(
    title: String,
    isGlassActive: Boolean = LocalGlassThemeActive.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        SectionLabel(title)
        val shape = RoundedCornerShape(20.dp)
        if (isGlassActive) {
            val isDark = isSystemInDarkTheme()
            val density = LocalDensity.current
            val cornerPx = with(density) { 20.dp.toPx() }
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape),
                cornerPx = cornerPx,
                style = GlassStyle.DIALOG,
                tintOpacity = if (isDark) 50 else 60,
                surfaceColor = dynamicSurfaceColor(alpha = 1f).toArgb(),
            ) {
                Column(content = content)
            }
        } else {
            val isOledActive = LocalOledThemeActive.current
            Surface(
                shape = shape,
                color = if (isOledActive) Color.Black else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = if (isOledActive) BorderStroke(1.dp, Color(0xFF242424)) else null,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(content = content)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
private fun SwitchRowWithDetail(
    label: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.48f),
            )
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 0.6f else 0.45f),
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = if (enabled) onCheckedChange else null,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}

/** Slider plus a pair of steppers, since dragging to an exact value is fiddly. */
@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onValueChange: (Float) -> Unit,
    step: Float = 1f,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            IconButton(
                onClick = { onValueChange((value - step).coerceIn(range)) },
                enabled = value > range.start,
            ) {
                Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.settings_less))
            }
            Text(
                valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            IconButton(
                onClick = { onValueChange((value + step).coerceIn(range)) },
                enabled = value < range.endInclusive,
            ) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.settings_more))
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconPackRow(packs: List<IconPackRepository.IconPackInfo>, selected: String?, onSelect: (String?) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.settings_icon_pack), style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilledChip(stringResource(R.string.settings_icon_pack_default), selected == null) { onSelect(null) }
            packs.forEach { pack ->
                FilledChip(pack.label, selected == pack.packageName) { onSelect(pack.packageName) }
            }
        }
        if (packs.isEmpty()) {
            Text(
                stringResource(R.string.settings_icon_pack_none),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IconShapeRow(selected: IconShape, onSelect: (IconShape) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.settings_icon_shape), style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconShape.entries.forEach { shape ->
                FilledChip(stringResource(shape.labelRes()), selected == shape) { onSelect(shape) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemedIconStyleRow(
    selected: ThemedIconStyle,
    selectedRemoteId: String?,
    remoteThemes: List<RemoteIconThemeDefinition>,
    onSelectBuiltIn: (ThemedIconStyle) -> Unit,
    onSelectRemote: (RemoteIconThemeDefinition) -> Unit,
) {
    val isPortuguese = remember {
        java.util.Locale.getDefault().language.equals("pt", ignoreCase = true)
    }
    val activeRemoteId = remember(selectedRemoteId, remoteThemes) {
        selectedRemoteId?.takeIf { id -> remoteThemes.any { it.id == id } }
    }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.settings_themed_icons_style), style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThemedIconStyle.entries.forEach { style ->
                FilledChip(
                    label = stringResource(style.labelRes()),
                    selected = activeRemoteId == null && selected == style,
                ) { onSelectBuiltIn(style) }
            }
            remoteThemes.forEach { remote ->
                FilledChip(
                    label = remote.localizedName(isPortuguese),
                    selected = activeRemoteId == remote.id,
                ) { onSelectRemote(remote) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FontRow(selected: AppFont, onSelect: (AppFont) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.settings_font), style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AppFont.entries.forEach { f ->
                // Each chip is rendered in the font it selects, so the choice previews itself.
                FilledChip(
                    label = stringResource(f.labelRes()),
                    selected = selected == f,
                    fontFamily = f.toFontFamily(),
                    onClick = { onSelect(f) },
                )
            }
        }
    }
}

@Composable
private fun RowPreview(app: AppInfo?, iconSizeDp: Int, labelSizeSp: Int, font: AppFont) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            stringResource(R.string.settings_preview),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (app != null) {
                AppIcon(app = app, sizeDp = iconSizeDp)
                Spacer(Modifier.width(16.dp))
                Text(app.label, fontSize = labelSizeSp.sp, fontFamily = font.toFontFamily())
            } else {
                Text(stringResource(R.string.settings_preview_sample), fontSize = labelSizeSp.sp, fontFamily = font.toFontFamily())
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TextColorRow(selected: TextColorMode, onSelect: (TextColorMode) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.settings_text_colour), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.settings_text_colour_detail),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextColorMode.entries.forEach { mode ->
                FilledChip(stringResource(mode.labelRes()), selected == mode) { onSelect(mode) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EdgeSideRow(selected: EdgeSide, onSelect: (EdgeSide) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.settings_edge_side), style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EdgeSide.entries.forEach { side ->
                FilledChip(stringResource(side.labelRes()), selected == side) { onSelect(side) }
            }
        }
    }
}

@Composable
private fun FilledChip(
    label: String,
    selected: Boolean,
    fontFamily: FontFamily? = null,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            label,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = fontFamily,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun NavigationRow(
    label: String,
    detail: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (!detail.isNullOrBlank()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            modifier = Modifier.padding(4.dp),
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
        )
    }
}

private data class ThemeColorDotOption(
    val id: String,
    val nameRes: Int,
    val color: Color,
    val borderColor: Color,
    val checkmarkColor: Color,
)

@Composable
private fun rememberThemeDotOptions(): List<ThemeColorDotOption> {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = isSystemInDarkTheme()
    return remember(colorScheme, isDark) {
        listOf(
            ThemeColorDotOption(
                id = "system_dynamic",
                nameRes = R.string.theme_system_dynamic_title,
                color = colorScheme.primary,
                borderColor = colorScheme.outlineVariant.copy(alpha = 0.5f),
                checkmarkColor = colorScheme.onPrimary,
            ),
            ThemeColorDotOption(
                id = "glass",
                nameRes = R.string.theme_glass_title,
                color = if (isDark) Color(0x667FD1E0) else Color(0x88A0D0E8),
                borderColor = Color.White.copy(alpha = 0.85f),
                checkmarkColor = Color.White,
            ),
            ThemeColorDotOption(
                id = "oled_black",
                nameRes = R.string.theme_oled_black_title,
                color = Color.Black,
                borderColor = Color(0xFF333333),
                checkmarkColor = Color(0xFFEDEDED),
            ),
            ThemeColorDotOption(
                id = "dark_modern",
                nameRes = R.string.theme_dark_modern_title,
                color = Color(0xFF1B2733),
                borderColor = Color(0xFF384755),
                checkmarkColor = Color(0xFF7FD1E0),
            ),
            ThemeColorDotOption(
                id = "light_clean",
                nameRes = R.string.theme_light_clean_title,
                color = Color(0xFFF3F6F8),
                borderColor = Color(0xFFB0BCC7),
                checkmarkColor = Color(0xFF10707F),
            ),
        )
    }
}

@Composable
private fun ObjectThemesAccordionRow(
    activeThemeId: String,
    objectThemes: Map<String, String>,
    isPixelMode: Boolean,
    hapticsEnabled: Boolean,
    onSetObjectTheme: (String, String?) -> Unit,
    onClearObjectThemes: () -> Unit,
) {
    val view = LocalView.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val options = rememberThemeDotOptions()
    val targets = remember(isPixelMode) {
        buildList {
            add(LauncherThemeObject.FOLDERS to R.string.object_theme_folders)
            add(LauncherThemeObject.HOME_SEARCH to R.string.object_theme_home_search)
            add(LauncherThemeObject.DRAWER_SEARCH to R.string.object_theme_drawer_search)
            add(LauncherThemeObject.DRAWER_BACKGROUND to R.string.object_theme_drawer_background)
            add(LauncherThemeObject.MENUS_DIALOGS to R.string.object_theme_menus_dialogs)
            if (!isPixelMode) {
                add(LauncherThemeObject.DYNAMIC_BUTTON to R.string.object_theme_dynamic_button)
            }
        }
    }
    val activeOverridesCount = remember(objectThemes, targets) {
        targets.count { (obj, _) -> objectThemes.containsKey(obj.key) }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    HapticUtil.tick(view, hapticsEnabled)
                    expanded = !expanded
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.object_themes_title),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = if (activeOverridesCount > 0) {
                        stringResource(R.string.object_themes_detail_count, activeOverridesCount)
                    } else {
                        stringResource(R.string.object_themes_detail_global)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (activeOverridesCount > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    },
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, bottom = 10.dp),
            ) {
                targets.forEach { (obj, labelRes) ->
                    val overrideId = objectThemes[obj.key]
                    val effectiveId = overrideId ?: activeThemeId
                    val effectiveOption = options.firstOrNull { it.id == effectiveId } ?: options.first()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (overrideId != null) {
                                    stringResource(effectiveOption.nameRes)
                                } else {
                                    stringResource(R.string.object_theme_global_label)
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (overrideId != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            options.forEach { option ->
                                val isSelected = effectiveId == option.id
                                val isCustom = overrideId == option.id
                                CompactObjectThemeDot(
                                    option = option,
                                    isSelected = isSelected,
                                    isCustomOverride = isCustom,
                                    onClick = {
                                        HapticUtil.tick(view, hapticsEnabled)
                                        if (isCustom) {
                                            onSetObjectTheme(obj.key, null)
                                        } else {
                                            onSetObjectTheme(obj.key, option.id)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                if (activeOverridesCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                HapticUtil.tick(view, hapticsEnabled)
                                onClearObjectThemes()
                            },
                        ) {
                            Text(
                                text = stringResource(R.string.object_themes_reset),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactObjectThemeDot(
    option: ThemeColorDotOption,
    isSelected: Boolean,
    isCustomOverride: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Box(
                modifier = Modifier
                    .size(27.dp)
                    .border(
                        width = if (isCustomOverride) 2.dp else 1.2.dp,
                        color = if (isCustomOverride) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        },
                        shape = CircleShape,
                    ),
            )
        }
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(option.color)
                .border(1.dp, option.borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = stringResource(option.nameRes),
                    tint = option.checkmarkColor,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

@Composable
private fun ThemeColorPaletteRow(
    activeThemeId: String,
    hapticsEnabled: Boolean,
    onSelectTheme: (String) -> Unit,
) {
    val view = LocalView.current
    val options = rememberThemeDotOptions()

    val activeOption = options.firstOrNull { it.id == activeThemeId } ?: options.first()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(activeOption.nameRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(end = 8.dp),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected = activeThemeId == option.id
                ThemeColorDot(
                    option = option,
                    isSelected = isSelected,
                    onClick = {
                        if (!isSelected) {
                            HapticUtil.tick(view, hapticsEnabled)
                            onSelectTheme(option.id)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ThemeColorDot(
    option: ThemeColorDotOption,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.05f else 0.85f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "dotScale",
    )
    val ringSize by animateDpAsState(
        targetValue = if (isSelected) 36.dp else 26.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "dotRingSize",
    )
    val ringAlpha by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "dotRingAlpha",
    )

    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (ringAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .size(ringSize)
                    .graphicsLayer { alpha = ringAlpha }
                    .border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = ringAlpha),
                        shape = CircleShape,
                    ),
            )
        }

        Box(
            modifier = Modifier
                .size(26.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(option.color)
                .border(1.dp, option.borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(
                visible = isSelected,
                enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(tween(150)),
                exit = scaleOut(tween(150)) + fadeOut(tween(150)),
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = stringResource(option.nameRes),
                    tint = option.checkmarkColor,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}