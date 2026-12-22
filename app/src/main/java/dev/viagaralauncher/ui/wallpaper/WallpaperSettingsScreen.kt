// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.wallpaper

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.viagaralauncher.R
import dev.viagaralauncher.data.Prefs
import dev.viagaralauncher.service.HapticUtil
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.glass.GlassCard
import dev.viagaralauncher.util.StorageStats
import dev.viagaralauncher.util.StorageUtil
import dev.viagaralauncher.wallpaper.AvoidedPreferenceChip
import dev.viagaralauncher.wallpaper.AvoidedPreferenceKind
import dev.viagaralauncher.wallpaper.DailyWallpaperManager
import dev.viagaralauncher.wallpaper.DailyWallpaperTarget
import dev.viagaralauncher.wallpaper.WallpaperRepository
import dev.viagaralauncher.wallpaper.WallpaperSyncWorker
import dev.viagaralauncher.wallpaper.WallpaperTasteStore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WallpaperSettingsScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val prefs = remember { Prefs(context) }
    val colorScheme = MaterialTheme.colorScheme
    val isGlassActive = LocalGlassThemeActive.current

    val hapticsEnabled by prefs.hapticsEnabled.collectAsState(initial = true)
    val isAutoDailyEnabled by prefs.autoDailyWallpaperEnabled.collectAsState(initial = false)
    val dailyWallpaperTargetId by prefs.dailyWallpaperTarget.collectAsState(initial = "both")
    val dailyWallpaperTarget = remember(dailyWallpaperTargetId) {
        DailyWallpaperTarget.fromId(dailyWallpaperTargetId)
    }
    val stopOnExternalChange by prefs.dailyWallpaperStopOnExternalChange.collectAsState(initial = true)
    remember {
        WallpaperTasteStore.getProfile(context)
        WallpaperRepository.initDisliked(context)
        true
    }
    val tasteProfile by WallpaperTasteStore.profile.collectAsState()
    val dislikedIds by WallpaperRepository.dislikedIds.collectAsState()
    val avoidedChips = remember(tasteProfile) { tasteProfile.topAvoidedChips(limit = 12) }
    val wallpaperNotificationsFlow by prefs.wallpaperNotificationsEnabled.collectAsState(initial = true)
    var isWallpaperNotificationsEnabled by remember(wallpaperNotificationsFlow) {
        mutableStateOf(wallpaperNotificationsFlow)
    }

    var storageStats by remember { mutableStateOf(StorageStats(0L, 0L)) }
    var isClearingCache by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        storageStats = StorageUtil.getStorageStats(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.wallpaper_settings_title),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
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
                ),
            )
        },
        containerColor = if (isGlassActive) Color.Transparent else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Section: Daily Wallpaper
            item {
                Text(
                    text = stringResource(R.string.settings_section_daily_wallpaper),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            item {
                DailyWallpaperSettingsCard(
                    isEnabled = isAutoDailyEnabled,
                    target = dailyWallpaperTarget,
                    stopOnExternalChange = stopOnExternalChange,
                    onToggleEnabled = { enabled ->
                        scope.launch {
                            DailyWallpaperManager.setEnabled(context, enabled)
                        }
                    },
                    onSelectTarget = { newTarget ->
                        scope.launch {
                            prefs.setDailyWallpaperTarget(newTarget.id)
                        }
                    },
                    onToggleStopOnExternalChange = { stop ->
                        scope.launch {
                            prefs.setDailyWallpaperStopOnExternalChange(stop)
                        }
                    },
                    avoidedChips = avoidedChips,
                    dislikedCount = dislikedIds.size,
                    onRemoveAvoidedChip = { chip ->
                        HapticUtil.tick(view, hapticsEnabled)
                        when (chip.kind) {
                            AvoidedPreferenceKind.CATEGORY -> WallpaperTasteStore.removeAvoidedCategory(context, chip.key)
                            AvoidedPreferenceKind.TAG -> WallpaperTasteStore.removeAvoidedTag(context, chip.key)
                        }
                    },
                    onResetPreferences = {
                        HapticUtil.tick(view, hapticsEnabled)
                        WallpaperTasteStore.clearAll(context)
                        WallpaperRepository.clearDisliked(context)
                        Toast.makeText(context, R.string.daily_wallpaper_preferences_reset_feedback, Toast.LENGTH_SHORT).show()
                    },
                    hapticsEnabled = hapticsEnabled,
                )
            }

            // Section: Notifications
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_section_notifications),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadiusDp = 14.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_wallpaper_notifications_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_wallpaper_notifications_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }

                        Switch(
                            checked = isWallpaperNotificationsEnabled,
                            onCheckedChange = { checked ->
                                isWallpaperNotificationsEnabled = checked
                                scope.launch {
                                    prefs.setWallpaperNotificationsEnabled(checked)
                                }
                                if (checked || isAutoDailyEnabled) {
                                    WallpaperSyncWorker.schedule(context)
                                } else {
                                    WallpaperSyncWorker.cancel(context)
                                }
                                HapticUtil.tick(view, hapticsEnabled)
                            },
                        )
                    }
                }
            }

            // Section: Storage
            item {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.settings_section_storage),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

            item {
                StorageSettingsCard(
                    stats = storageStats,
                    isClearing = isClearingCache,
                    onClearCache = {
                        scope.launch {
                            isClearingCache = true
                            StorageUtil.clearWallpaperCache(context)
                            storageStats = StorageUtil.getStorageStats(context)
                            isClearingCache = false
                            HapticUtil.tick(view, hapticsEnabled)
                            Toast.makeText(context, R.string.settings_storage_cache_cleared, Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DailyWallpaperSettingsCard(
    isEnabled: Boolean,
    target: DailyWallpaperTarget,
    stopOnExternalChange: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectTarget: (DailyWallpaperTarget) -> Unit,
    onToggleStopOnExternalChange: (Boolean) -> Unit,
    avoidedChips: List<AvoidedPreferenceChip>,
    dislikedCount: Int,
    onRemoveAvoidedChip: (AvoidedPreferenceChip) -> Unit,
    onResetPreferences: () -> Unit,
    hapticsEnabled: Boolean,
) {
    val view = LocalView.current
    val colorScheme = MaterialTheme.colorScheme

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadiusDp = 14.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Main switch row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isEnabled) colorScheme.primary else colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = if (isEnabled) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Column {
                        Text(
                            text = stringResource(R.string.daily_wallpaper_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.daily_wallpaper_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Switch(
                    checked = isEnabled,
                    onCheckedChange = { checked ->
                        HapticUtil.tick(view, hapticsEnabled)
                        onToggleEnabled(checked)
                    },
                )
            }

            AnimatedVisibility(
                visible = isEnabled,
                enter = fadeIn(tween(200)) + expandVertically(),
                exit = fadeOut(tween(150)) + shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider(
                        color = colorScheme.outlineVariant.copy(alpha = 0.25f),
                        thickness = 0.5.dp,
                    )

                    // Target screens selector
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.daily_wallpaper_target_title),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = colorScheme.onSurfaceVariant,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val options = listOf(
                                DailyWallpaperTarget.BOTH to R.string.daily_wallpaper_target_both,
                                DailyWallpaperTarget.HOME to R.string.daily_wallpaper_target_home,
                                DailyWallpaperTarget.LOCK to R.string.daily_wallpaper_target_lock,
                            )

                            options.forEach { (optionTarget, labelRes) ->
                                val isSelected = target == optionTarget
                                val bgColor by animateColorAsState(
                                    targetValue = if (isSelected) colorScheme.primary else colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
                                    animationSpec = tween(150),
                                    label = "targetBgColor",
                                )
                                val textColor by animateColorAsState(
                                    targetValue = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                                    animationSpec = tween(150),
                                    label = "targetTextColor",
                                )

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(bgColor)
                                        .clickable {
                                            if (!isSelected) {
                                                HapticUtil.tick(view, hapticsEnabled)
                                                onSelectTarget(optionTarget)
                                            }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = textColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        color = colorScheme.outlineVariant.copy(alpha = 0.25f),
                        thickness = 0.5.dp,
                    )

                    // Pause if changed externally switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.daily_wallpaper_stop_external_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.daily_wallpaper_stop_external_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                            )
                        }

                        Switch(
                            checked = stopOnExternalChange,
                            onCheckedChange = { checked ->
                                HapticUtil.tick(view, hapticsEnabled)
                                onToggleStopOnExternalChange(checked)
                            },
                        )
                    }

                    if (avoidedChips.isNotEmpty() || dislikedCount > 0) {
                        HorizontalDivider(
                            color = colorScheme.outlineVariant.copy(alpha = 0.25f),
                            thickness = 0.5.dp,
                        )

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.daily_wallpaper_avoided_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.daily_wallpaper_avoided_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = onResetPreferences) {
                                    Text(
                                        text = stringResource(R.string.daily_wallpaper_avoided_reset),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }

                            if (avoidedChips.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    avoidedChips.forEach { chip ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                                                .clickable { onRemoveAvoidedChip(chip) }
                                                .padding(horizontal = 10.dp, vertical = 5.dp),
                                        ) {
                                            Text(
                                                text = chip.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colorScheme.onSurfaceVariant,
                                            )
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = null,
                                                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                                modifier = Modifier.size(12.dp),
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

@Composable
private fun StorageSettingsCard(
    stats: StorageStats,
    isClearing: Boolean,
    onClearCache: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadiusDp = 14.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Storage,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column {
                    Text(
                        text = stringResource(R.string.settings_storage_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = "${stringResource(R.string.settings_storage_cache_label)}: ${stats.formattedCacheSize} • ${stringResource(R.string.settings_storage_total_label)}: ${stats.formattedTotalSize}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(
                onClick = onClearCache,
                enabled = !isClearing && stats.cacheSizeBytes > 0L,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(),
                modifier = Modifier.height(34.dp),
            ) {
                if (isClearing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.primary,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.settings_storage_clear_cache),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
