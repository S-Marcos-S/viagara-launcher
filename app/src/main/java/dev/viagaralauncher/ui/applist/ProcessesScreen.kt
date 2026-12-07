// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.applist

import android.content.ComponentName
import android.graphics.Rect
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.viagaralauncher.R
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.root.AppRootInspector
import dev.viagaralauncher.root.PowerImpactLevel
import dev.viagaralauncher.root.PrivilegeBackend
import dev.viagaralauncher.root.ProcessConfidence
import dev.viagaralauncher.root.RunningTasksSnapshot
import dev.viagaralauncher.root.ShizukuBridge
import dev.viagaralauncher.root.ShizukuStatus
import dev.viagaralauncher.root.SystemTaskInspector
import dev.viagaralauncher.root.TaskProcessItem
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassCard
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Full-featured Processes screen ported from MAY Task Manager, hosted side-by-side inside
 * Viagara Launcher's App Drawer so swiping sideways reveals live process telemetry & controls.
 */
@Composable
fun ProcessesPageContent(
    allApps: List<AppInfo>,
    dimAlpha: Float,
    isActivePage: Boolean,
    onNavigateBackToApps: () -> Unit,
    onInspectApp: (AppInfo, String, Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val currentAllApps by rememberUpdatedState(allApps)
    val shizukuStatus by ShizukuBridge.status.collectAsState()

    var isAutoRefreshEnabled by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var tasksSnapshot by remember { mutableStateOf<RunningTasksSnapshot?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSystemProcesses by remember { mutableStateOf(false) }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            focusManager.clearFocus()
        } else {
            ShizukuBridge.refreshStatus(context)
        }
    }

    fun refreshTasks(showSpinner: Boolean = false) {
        scope.launch {
            if (showSpinner) isRefreshing = true
            tasksSnapshot = SystemTaskInspector.getRunningTasks(context, currentAllApps)
            isRefreshing = false
        }
    }

    LaunchedEffect(isActivePage, isAutoRefreshEnabled, shizukuStatus) {
        if (!isActivePage) return@LaunchedEffect
        while (isActive) {
            tasksSnapshot = SystemTaskInspector.getRunningTasks(context, currentAllApps)
            if (!isAutoRefreshEnabled) break
            delay(1500L)
        }
    }

    val query = searchQuery.trim().lowercase(Locale.ROOT)
    val filteredFg = tasksSnapshot?.foregroundApps?.filter {
        query.isEmpty() ||
            it.appName.lowercase(Locale.ROOT).contains(query) ||
            it.packageName.lowercase(Locale.ROOT).contains(query) ||
            it.pid.toString().contains(query)
    } ?: emptyList()

    val filteredBg = tasksSnapshot?.backgroundApps?.filter {
        query.isEmpty() ||
            it.appName.lowercase(Locale.ROOT).contains(query) ||
            it.packageName.lowercase(Locale.ROOT).contains(query) ||
            it.pid.toString().contains(query)
    } ?: emptyList()

    val filteredSys = tasksSnapshot?.systemProcesses?.filter {
        query.isEmpty() ||
            it.processName.lowercase(Locale.ROOT).contains(query) ||
            it.pid.toString().contains(query)
    } ?: emptyList()

    val runningPackages = remember(tasksSnapshot) {
        val set = HashSet<String>()
        tasksSnapshot?.foregroundApps?.forEach { set.add(it.packageName.substringBefore(":")) }
        tasksSnapshot?.backgroundApps?.forEach { set.add(it.packageName.substringBefore(":")) }
        set
    }

    val matchingInstalledApps = remember(query, allApps, runningPackages) {
        if (query.isNotEmpty()) {
            allApps
                .distinctBy { it.packageName }
                .filter { app ->
                    !runningPackages.contains(app.packageName) &&
                        (app.label.lowercase(Locale.ROOT).contains(query) ||
                            app.packageName.lowercase(Locale.ROOT).contains(query))
                }
        } else {
            emptyList()
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = maxOf(dimAlpha, 0.52f)))
            .statusBarsPadding(),
    ) {
        // Header Bar matching Viagara & MAY Expressive style
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onNavigateBackToApps,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = Color.White,
                )
            }

            Spacer(Modifier.width(4.dp))

            Text(
                text = stringResource(R.string.task_manager_tab_processes),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )

            Spacer(Modifier.width(8.dp))

            if (isAutoRefreshEnabled) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF10B981).copy(alpha = 0.18f))
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.task_manager_live_badge),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF10B981),
                    )
                }
            }

            val backendLabel = when (tasksSnapshot?.backend) {
                PrivilegeBackend.ROOT -> "ROOT" to colorScheme.primary
                PrivilegeBackend.SHIZUKU -> "SHIZUKU" to Color(0xFF06B6D4)
                else -> null
            }
            if (backendLabel != null) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(backendLabel.second.copy(alpha = 0.16f))
                        .border(1.dp, backendLabel.second.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = backendLabel.first,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = backendLabel.second,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            IconButton(
                onClick = { isAutoRefreshEnabled = !isAutoRefreshEnabled },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = if (isAutoRefreshEnabled) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(19.dp),
                )
            }

            IconButton(
                onClick = { refreshTasks(showSpinner = true) },
                modifier = Modifier.size(36.dp),
            ) {
                if (isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.primary,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = navBarBottom + 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                // Expressive Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            text = stringResource(R.string.task_manager_search_hint),
                            fontSize = 13.sp,
                            color = colorScheme.onSurface.copy(alpha = 0.55f),
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = stringResource(R.string.agenda_search_clear),
                                    tint = colorScheme.onSurface.copy(alpha = 0.6f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colorScheme.primary,
                        unfocusedBorderColor = colorScheme.outline.copy(alpha = 0.25f),
                        focusedContainerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                        unfocusedContainerColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.45f),
                    ),
                    singleLine = true,
                )

                Spacer(Modifier.height(8.dp))

                // Quick Stats Banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.72f))
                        .border(1.dp, colorScheme.outline.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ProcessStatBadge(
                        label = stringResource(R.string.task_manager_badge_foreground),
                        count = filteredFg.size,
                        color = Color(0xFF10B981),
                    )
                    ProcessStatBadge(
                        label = stringResource(R.string.task_manager_badge_background),
                        count = filteredBg.size,
                        color = Color(0xFF3B82F6),
                    )
                    ProcessStatBadge(
                        label = stringResource(R.string.task_manager_badge_system),
                        count = filteredSys.size,
                        color = colorScheme.onSurface.copy(alpha = 0.7f),
                    )
                }

                val diagnostic = tasksSnapshot?.diagnosticMessage
                if (tasksSnapshot?.isTelemetryLimited == true && !diagnostic.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.secondaryContainer.copy(alpha = 0.88f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = diagnostic,
                                fontSize = 11.5.sp,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            if (shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                                TextButton(
                                    onClick = { ShizukuBridge.requestPermission() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.request_shizuku),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            } else if (shizukuStatus == ShizukuStatus.NOT_RUNNING) {
                                TextButton(
                                    onClick = { ShizukuBridge.openShizukuApp(context) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.shizuku_open_app),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (tasksSnapshot == null) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = colorScheme.primary)
                    }
                }
            }

            // 1. FOREGROUND APPS
            if (filteredFg.isNotEmpty()) {
                item(key = "header_fg") {
                    ProcessSectionHeader(
                        title = stringResource(R.string.task_manager_group_foreground),
                        count = filteredFg.size,
                        indicatorColor = Color(0xFF10B981),
                    )
                }
                items(filteredFg, key = { "fg_${it.pid}_${it.packageName}" }) { item ->
                    ProcessRowCard(
                        item = item,
                        onInspect = { bounds ->
                            val basePkg = item.packageName.substringBefore(":")
                            val targetApp = item.appInfo
                                ?: currentAllApps.firstOrNull { it.packageName == basePkg || it.packageName == item.packageName }
                                ?: AppInfo(
                                    componentName = ComponentName(basePkg, ""),
                                    label = item.appName.ifBlank { basePkg },
                                )
                            onInspectApp(targetApp, targetApp.label, bounds)
                        },
                        onKill = {
                            scope.launch {
                                val killed = AppRootInspector.killProcess(item.pid, packageNameHint = item.packageName)
                                Toast.makeText(
                                    context,
                                    if (killed) {
                                        context.getString(R.string.root_inspector_toast_kill_success, item.pid)
                                    } else {
                                        context.getString(R.string.root_inspector_toast_kill_error)
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                                if (killed) refreshTasks(showSpinner = false)
                            }
                        },
                        onForceStop = {
                            scope.launch {
                                val basePkg = item.packageName.substringBefore(":")
                                val stopped = AppRootInspector.forceStopApp(basePkg)
                                Toast.makeText(
                                    context,
                                    if (stopped) {
                                        context.getString(R.string.root_inspector_toast_stopped)
                                    } else {
                                        context.getString(R.string.root_inspector_toast_kill_error)
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                                if (stopped) refreshTasks(showSpinner = false)
                            }
                        },
                    )
                }
            }

            // 2. BACKGROUND APPS
            if (filteredBg.isNotEmpty()) {
                item(key = "header_bg") {
                    ProcessSectionHeader(
                        title = stringResource(R.string.task_manager_group_background),
                        count = filteredBg.size,
                        indicatorColor = Color(0xFF3B82F6),
                    )
                }
                items(filteredBg, key = { "bg_${it.pid}_${it.packageName}" }) { item ->
                    ProcessRowCard(
                        item = item,
                        onInspect = { bounds ->
                            val basePkg = item.packageName.substringBefore(":")
                            val targetApp = item.appInfo
                                ?: currentAllApps.firstOrNull { it.packageName == basePkg || it.packageName == item.packageName }
                                ?: AppInfo(
                                    componentName = ComponentName(basePkg, ""),
                                    label = item.appName.ifBlank { basePkg },
                                )
                            onInspectApp(targetApp, targetApp.label, bounds)
                        },
                        onKill = {
                            scope.launch {
                                val killed = AppRootInspector.killProcess(item.pid, packageNameHint = item.packageName)
                                Toast.makeText(
                                    context,
                                    if (killed) {
                                        context.getString(R.string.root_inspector_toast_kill_success, item.pid)
                                    } else {
                                        context.getString(R.string.root_inspector_toast_kill_error)
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                                if (killed) refreshTasks(showSpinner = false)
                            }
                        },
                        onForceStop = {
                            scope.launch {
                                val basePkg = item.packageName.substringBefore(":")
                                val stopped = AppRootInspector.forceStopApp(basePkg)
                                Toast.makeText(
                                    context,
                                    if (stopped) {
                                        context.getString(R.string.root_inspector_toast_stopped)
                                    } else {
                                        context.getString(R.string.root_inspector_toast_kill_error)
                                    },
                                    Toast.LENGTH_SHORT,
                                ).show()
                                if (stopped) refreshTasks(showSpinner = false)
                            }
                        },
                    )
                }
            }

            // 3. SYSTEM PROCESSES (Collapsible - available under both Root and Shizuku)
            if ((tasksSnapshot?.backend != null && tasksSnapshot?.backend != PrivilegeBackend.NONE) || filteredSys.isNotEmpty()) {
                item(key = "header_sys") {
                    CollapsibleSystemHeader(
                        count = filteredSys.size,
                        expanded = showSystemProcesses,
                        onToggle = { showSystemProcesses = !showSystemProcesses },
                    )
                }

                if (showSystemProcesses && filteredSys.isNotEmpty()) {
                    items(filteredSys, key = { "sys_${it.pid}_${it.processName}" }) { item ->
                        ProcessRowCard(
                            item = item,
                            isSystem = true,
                            onInspect = { bounds ->
                                val basePkg = item.packageName.substringBefore(":")
                                val targetApp = AppInfo(
                                    componentName = ComponentName(basePkg, ""),
                                    label = item.appName.ifBlank { basePkg },
                                )
                                onInspectApp(targetApp, targetApp.label, bounds)
                            },
                            onKill = {
                                scope.launch {
                                    val killed = AppRootInspector.killProcess(item.pid, packageNameHint = item.packageName)
                                    Toast.makeText(
                                        context,
                                        if (killed) {
                                            context.getString(R.string.root_inspector_toast_kill_success, item.pid)
                                        } else {
                                            context.getString(R.string.root_inspector_toast_kill_error)
                                        },
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    if (killed) refreshTasks(showSpinner = false)
                                }
                            },
                            onForceStop = {},
                        )
                    }
                }
            }

            // 4. INSTALLED APPS (NOT RUNNING - SEARCH RESULTS)
            if (matchingInstalledApps.isNotEmpty()) {
                item(key = "header_installed") {
                    ProcessSectionHeader(
                        title = stringResource(R.string.task_manager_group_installed),
                        count = matchingInstalledApps.size,
                        indicatorColor = Color(0xFFF59E0B),
                    )
                }
                items(matchingInstalledApps, key = { "installed_${it.key}" }) { app ->
                    InstalledAppSearchCard(
                        app = app,
                        onClick = { bounds -> onInspectApp(app, app.label, bounds) },
                    )
                }
            }
        }
    }
}

@Composable
private fun InstalledAppSearchCard(
    app: AppInfo,
    onClick: (Rect?) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val cardBounds = remember { Rect() }

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val b = coords.boundsInWindow()
                    cardBounds.set(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                }
            },
        cornerRadiusDp = 16.dp,
        fallbackColor = dynamicSurfaceColor(alpha = 0.72f, tintFraction = 0.18f),
        border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.25f, tintFraction = 0.30f)),
        onClick = { onClick(Rect(cardBounds)) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(
                app = app,
                sizeDp = 38,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
            )

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = app.label,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(colorScheme.outline.copy(alpha = 0.14f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.task_manager_status_inactive),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.task_manager_inactive_tap_to_analyze),
                    fontSize = 11.sp,
                    color = colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(8.dp))

            Text(
                text = stringResource(R.string.performance_card_settings_action),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colorScheme.primary.copy(alpha = 0.12f))
                    .clickable { onClick(Rect(cardBounds)) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ProcessSectionHeader(
    title: String,
    count: Int,
    indicatorColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(indicatorColor),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "($count)",
            fontSize = 11.5.sp,
            color = Color.White.copy(alpha = 0.6f),
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun CollapsibleSystemHeader(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colorScheme.surfaceContainerHigh.copy(alpha = 0.5f))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = null,
            tint = colorScheme.onSurface.copy(alpha = 0.75f),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.task_manager_group_system),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface.copy(alpha = 0.9f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "($count)",
            fontSize = 11.sp,
            color = colorScheme.onSurface.copy(alpha = 0.55f),
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = if (expanded) stringResource(R.string.action_hide) else stringResource(R.string.action_show),
            fontSize = 11.sp,
            color = colorScheme.primary,
            fontWeight = FontWeight.Medium,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ProcessRowCard(
    item: TaskProcessItem,
    onInspect: (Rect?) -> Unit,
    onKill: () -> Unit,
    onForceStop: () -> Unit,
    isSystem: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val cardBounds = remember { Rect() }
    var showContextMenu by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val b = coords.boundsInWindow()
                        cardBounds.set(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                    }
                },
            cornerRadiusDp = 16.dp,
            fallbackColor = dynamicSurfaceColor(alpha = 0.74f, tintFraction = 0.18f),
            border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.25f, tintFraction = 0.30f)),
            onClick = null,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onInspect(Rect(cardBounds)) },
                        onLongClick = { showContextMenu = true },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val appInfo = item.appInfo
                val canLoadPackageIcon = !isSystem && !item.isSystemProcess &&
                    item.packageName.isNotBlank() && item.packageName.contains(".")
                if (appInfo != null) {
                    AppIcon(
                        app = appInfo,
                        sizeDp = 38,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                    )
                } else if (canLoadPackageIcon) {
                    val fallbackAppInfo = remember(item.packageName, item.appName) {
                        AppInfo(
                            componentName = ComponentName(item.packageName.substringBefore(":"), ""),
                            label = item.appName,
                        )
                    }
                    AppIcon(
                        app = fallbackAppInfo,
                        sizeDp = 38,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, colorScheme.outline.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSystem) colorScheme.outline.copy(alpha = 0.15f) else colorScheme.primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isSystem) Icons.Filled.Security else Icons.Filled.Memory,
                            contentDescription = null,
                            tint = if (isSystem) colorScheme.onSurface.copy(alpha = 0.65f) else colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.appName,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.isForeground) {
                            Spacer(Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF10B981).copy(alpha = 0.18f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            ) {
                                Text(
                                    text = "FOCO",
                                    color = Color(0xFF10B981),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "PID: ${item.pid} • ${item.packageName}",
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = colorScheme.onSurface.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    val cpuColor = when {
                        item.cpuPercent == null || item.confidence == ProcessConfidence.UNAVAILABLE ->
                            colorScheme.onSurface.copy(alpha = 0.45f)
                        item.cpuPercent > 20.0 -> Color(0xFFEF4444)
                        item.cpuPercent > 5.0 -> Color(0xFFF59E0B)
                        else -> colorScheme.onSurface.copy(alpha = 0.8f)
                    }
                    Text(
                        text = if (item.cpuPercent != null) {
                            stringResource(R.string.task_process_cpu_format, item.cpuPercent)
                        } else {
                            stringResource(R.string.task_process_cpu_unavailable)
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = cpuColor,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${String.format(Locale.US, "%.1f", item.ramMb)} MB",
                        fontSize = 11.sp,
                        color = Color(0xFF6366F1),
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                    )
                    Spacer(Modifier.height(2.dp))
                    val (impactColor, impactText) = when (item.powerImpact) {
                        PowerImpactLevel.VERY_HIGH -> Color(0xFFEF4444) to stringResource(R.string.power_impact_very_high)
                        PowerImpactLevel.HIGH -> Color(0xFFF97316) to stringResource(R.string.power_impact_high)
                        PowerImpactLevel.MEDIUM -> Color(0xFFF59E0B) to stringResource(R.string.power_impact_medium)
                        PowerImpactLevel.LOW -> Color(0xFF10B981) to stringResource(R.string.power_impact_low)
                        PowerImpactLevel.MINIMAL -> colorScheme.onSurface.copy(alpha = 0.5f) to stringResource(R.string.power_impact_minimal)
                        PowerImpactLevel.UNAVAILABLE, null -> colorScheme.onSurface.copy(alpha = 0.38f) to stringResource(R.string.power_impact_unavailable)
                    }
                    Text(
                        text = impactText,
                        fontSize = 9.5.sp,
                        color = impactColor,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                Spacer(Modifier.width(6.dp))

                IconButton(
                    onClick = onKill,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.task_manager_end_task),
                        tint = colorScheme.error.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        DropdownMenu(
            expanded = showContextMenu,
            onDismissRequest = { showContextMenu = false },
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.root_inspector_action_show_more)) },
                leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    onInspect(Rect(cardBounds))
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.task_manager_end_task)) },
                leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null) },
                onClick = {
                    showContextMenu = false
                    onKill()
                },
            )
            if (!isSystem && !item.isSystemProcess && item.packageName.contains(".")) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.root_inspector_action_force_stop)) },
                    leadingIcon = { Icon(Icons.Filled.StopCircle, contentDescription = null) },
                    onClick = {
                        showContextMenu = false
                        onForceStop()
                    },
                )
            }
        }
    }
}

@Composable
private fun ProcessStatBadge(
    label: String,
    count: Int,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "$label: ",
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
        )
        Text(
            text = "$count",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}
