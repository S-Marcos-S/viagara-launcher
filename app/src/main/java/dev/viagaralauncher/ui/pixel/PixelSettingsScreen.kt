// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.viagaralauncher.R
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.IconPackRepository
import dev.viagaralauncher.data.IconShape
import dev.viagaralauncher.data.PixelGridSize
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.settings.labelRes
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassSurface

/**
 * Dedicated settings destination for configuring Pixel Launcher mode grid size,
 * At a Glance header, bottom search bar, icon labels, app drawer suggestions, gestures,
 * and home layout reset.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PixelSettingsScreen(
    gridSize: PixelGridSize,
    previewApps: List<AppInfo>,
    iconPacks: List<IconPackRepository.IconPackInfo>,
    iconPackPackage: String?,
    iconSizeDp: Int,
    iconShape: IconShape,
    themedIcons: Boolean,
    themedIconStyle: ThemedIconStyle,
    showAtAGlance: Boolean,
    showSearchBar: Boolean,
    showHomeLabels: Boolean,
    showDockLabels: Boolean,
    showSuggestedApps: Boolean,
    swipeDownShade: Boolean,
    onSetGridSize: (PixelGridSize) -> Unit,
    onSetIconPack: (String?) -> Unit,
    onSetIconSize: (Int) -> Unit,
    onSetIconShape: (IconShape) -> Unit,
    onSetThemedIcons: (Boolean) -> Unit,
    onSetThemedIconStyle: (ThemedIconStyle) -> Unit,
    onSetShowAtAGlance: (Boolean) -> Unit,
    onSetShowSearchBar: (Boolean) -> Unit,
    onSetShowHomeLabels: (Boolean) -> Unit,
    onSetShowDockLabels: (Boolean) -> Unit,
    onSetShowSuggestedApps: (Boolean) -> Unit,
    onSetSwipeDownShade: (Boolean) -> Unit,
    onResetLayout: () -> Unit,
    onBack: () -> Unit,
) {
    val isGlassActive = LocalGlassThemeActive.current
    val colorScheme = MaterialTheme.colorScheme
    var confirmReset by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.pixel_settings_title),
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent,
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            item {
                PixelSettingsSection(
                    title = stringResource(R.string.pixel_settings_section_grid),
                    isGlassActive = isGlassActive,
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = stringResource(R.string.pixel_settings_grid_size),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PixelGridSize.entries.forEach { size ->
                                FilterChip(
                                    selected = gridSize == size,
                                    onClick = { onSetGridSize(size) },
                                    label = { Text(size.label) },
                                )
                            }
                        }
                    }
                    PixelRowDivider()
                    PixelSwitchRow(
                        label = stringResource(R.string.pixel_settings_at_a_glance),
                        detail = stringResource(R.string.pixel_settings_at_a_glance_detail),
                        checked = showAtAGlance,
                        onCheckedChange = onSetShowAtAGlance,
                    )
                    PixelRowDivider()
                    PixelSwitchRow(
                        label = stringResource(R.string.pixel_settings_search_bar),
                        detail = stringResource(R.string.pixel_settings_search_bar_detail),
                        checked = showSearchBar,
                        onCheckedChange = onSetShowSearchBar,
                    )
                }
            }

            item {
                PixelSettingsSection(
                    title = stringResource(R.string.pixel_settings_section_icons),
                    isGlassActive = isGlassActive,
                ) {
                    if (previewApps.isNotEmpty()) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = stringResource(R.string.settings_preview),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurface.copy(alpha = 0.65f),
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
                        PixelRowDivider()
                    }
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = stringResource(R.string.settings_icon_pack),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            FilterChip(
                                selected = iconPackPackage == null,
                                onClick = { onSetIconPack(null) },
                                label = { Text(stringResource(R.string.settings_icon_pack_default)) },
                            )
                            iconPacks.forEach { pack ->
                                FilterChip(
                                    selected = iconPackPackage == pack.packageName,
                                    onClick = { onSetIconPack(pack.packageName) },
                                    label = { Text(pack.label) },
                                )
                            }
                        }
                        if (iconPacks.isEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.settings_icon_pack_none),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                    }
                    PixelRowDivider()
                    PixelSwitchRow(
                        label = stringResource(R.string.settings_themed_icons),
                        detail = stringResource(R.string.settings_themed_icons_detail),
                        checked = themedIcons,
                        onCheckedChange = onSetThemedIcons,
                    )
                    if (themedIcons) {
                        PixelRowDivider()
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = stringResource(R.string.settings_themed_icons_style),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ThemedIconStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = themedIconStyle == style,
                                        onClick = { onSetThemedIconStyle(style) },
                                        label = { Text(stringResource(style.labelRes())) },
                                    )
                                }
                            }
                        }
                    }
                    PixelRowDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.settings_icon_size),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { onSetIconSize((iconSizeDp - 2).coerceIn(36, 96)) },
                                enabled = iconSizeDp > 36,
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.settings_less))
                            }
                            Text(
                                text = "${iconSizeDp}dp",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.primary,
                            )
                            IconButton(
                                onClick = { onSetIconSize((iconSizeDp + 2).coerceIn(36, 96)) },
                                enabled = iconSizeDp < 96,
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.settings_more))
                            }
                        }
                        Slider(
                            value = iconSizeDp.toFloat().coerceIn(36f, 96f),
                            onValueChange = { onSetIconSize(it.toInt().coerceIn(36, 96)) },
                            valueRange = 36f..96f,
                            colors = SliderDefaults.colors(
                                thumbColor = colorScheme.primary,
                                activeTrackColor = colorScheme.primary,
                            ),
                        )
                    }
                    PixelRowDivider()
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Text(
                            text = stringResource(R.string.settings_icon_shape),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            IconShape.entries.forEach { shape ->
                                FilterChip(
                                    selected = iconShape == shape,
                                    onClick = { onSetIconShape(shape) },
                                    label = { Text(stringResource(shape.labelRes())) },
                                )
                            }
                        }
                    }
                    PixelRowDivider()
                    PixelSwitchRow(
                        label = stringResource(R.string.pixel_settings_home_labels),
                        detail = stringResource(R.string.pixel_settings_home_labels_detail),
                        checked = showHomeLabels,
                        onCheckedChange = onSetShowHomeLabels,
                    )
                    PixelRowDivider()
                    PixelSwitchRow(
                        label = stringResource(R.string.pixel_settings_dock_labels),
                        detail = stringResource(R.string.pixel_settings_dock_labels_detail),
                        checked = showDockLabels,
                        onCheckedChange = onSetShowDockLabels,
                    )
                }
            }

            item {
                PixelSettingsSection(
                    title = stringResource(R.string.pixel_settings_section_drawer),
                    isGlassActive = isGlassActive,
                ) {
                    PixelSwitchRow(
                        label = stringResource(R.string.pixel_settings_suggested_apps),
                        detail = stringResource(R.string.pixel_settings_suggested_apps_detail),
                        checked = showSuggestedApps,
                        onCheckedChange = onSetShowSuggestedApps,
                    )
                    PixelRowDivider()
                    PixelSwitchRow(
                        label = stringResource(R.string.pixel_settings_swipe_down_shade),
                        detail = stringResource(R.string.pixel_settings_swipe_down_shade_detail),
                        checked = swipeDownShade,
                        onCheckedChange = onSetSwipeDownShade,
                    )
                }
            }

            item {
                PixelSettingsSection(
                    title = stringResource(R.string.pixel_settings_section_layout),
                    isGlassActive = isGlassActive,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { confirmReset = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = null,
                            tint = colorScheme.error,
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.pixel_settings_reset_layout),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.error,
                            )
                            Text(
                                text = stringResource(R.string.pixel_settings_reset_layout_detail),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurface.copy(alpha = 0.65f),
                            )
                        }
                    }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.pixel_settings_reset_layout)) },
            text = { Text(stringResource(R.string.pixel_settings_reset_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        onResetLayout()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.pixel_settings_reset_action),
                        color = colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }
}

@Composable
private fun PixelSettingsSection(
    title: String,
    isGlassActive: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        val shape = RoundedCornerShape(22.dp)
        if (isGlassActive) {
            val cornerPx = with(LocalDensity.current) { 22.dp.toPx() }
            GlassSurface(
                cornerPx = cornerPx,
                modifier = Modifier.fillMaxWidth().clip(shape),
                content = { Column(modifier = Modifier.fillMaxWidth(), content = content) },
            )
        } else {
            Surface(
                shape = shape,
                color = dynamicSurfaceColor(alpha = 0.85f),
                border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.14f)),
                modifier = Modifier.fillMaxWidth().clip(shape),
            ) {
                Column(modifier = Modifier.fillMaxWidth(), content = content)
            }
        }
    }
}

@Composable
private fun PixelSwitchRow(
    label: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PixelRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}
