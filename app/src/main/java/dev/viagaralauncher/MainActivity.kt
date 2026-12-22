// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import dev.viagaralauncher.data.AppFont
import dev.viagaralauncher.data.IconShape
import dev.viagaralauncher.data.IconThemeRepository
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.service.StatusBarFader
import dev.viagaralauncher.ui.ViagaraNavHost
import dev.viagaralauncher.ui.common.IconConfig
import dev.viagaralauncher.ui.common.LocalIconConfig
import dev.viagaralauncher.ui.theme.ViagaraTheme
import dev.viagaralauncher.widget.AgendaListWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long a pull-down keeps the status bar on screen before it fades away again. */
private const val STATUS_BAR_PEEK_MS = 5000L

class MainActivity : ComponentActivity() {

    /** Bumped whenever HOME is pressed while we're already showing, so overlays can close. */
    private var homeIntentTick by mutableStateOf(0)
    private var latestHideStatusBar: Boolean? = null
    private var isStatusBarPeekActive: Boolean = false

    private val wallpaperChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (context != null) {
                lifecycleScope.launch(Dispatchers.IO) {
                    dev.viagaralauncher.wallpaper.DailyWallpaperManager.checkExternalWallpaperChanges(context)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dev.viagaralauncher.ui.transition.AppLaunchTransitionManager.handleGestureContract(this, intent)
        handleUpdateIntent(intent)
        handleBatteryStatsIntent(intent)
        handleNetworkStatsIntent(intent)
        handleWallpaperIntent(intent)
        handleClockIntent(intent)
        handleAgendaIntent(intent)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            window.attributes = lp
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        val app = application as ViagaraApp

        setContent {
            val hideStatusBarPref by app.prefs.hideStatusBar.collectAsState(initial = null)
            val hideStatusBar = hideStatusBarPref ?: false
            // A short pull-down peeks the status bar, then it slides away again.
            var statusBarPeek by remember { mutableStateOf(false) }
            LaunchedEffect(statusBarPeek) {
                isStatusBarPeekActive = statusBarPeek
                if (statusBarPeek) {
                    delay(STATUS_BAR_PEEK_MS)
                    statusBarPeek = false
                }
            }
            LaunchedEffect(hideStatusBarPref, statusBarPeek) {
                val resolvedHide = hideStatusBarPref ?: return@LaunchedEffect
                latestHideStatusBar = resolvedHide
                StatusBarFader.setVisible(window, visible = !resolvedHide || statusBarPeek)
            }

            val font by app.prefs.font.collectAsState(initial = AppFont.SYSTEM)
            val iconPackPackage by app.prefs.iconPackPackage.collectAsState(initial = null)
            val iconOverrides by app.prefs.iconOverrides.collectAsState(initial = emptyMap())
            val themedIcons by app.prefs.themedIcons.collectAsState(initial = false)
            val themedIconStyle by app.prefs.themedIconStyle.collectAsState(initial = ThemedIconStyle.MATERIAL_YOU)
            val remoteIconThemeId by app.prefs.remoteIconThemeId.collectAsState(initial = null)
            remember { IconThemeRepository.ensureLocalLoaded(this@MainActivity); true }
            val remoteIconThemes by IconThemeRepository.themes.collectAsState()
            LaunchedEffect(Unit) {
                IconThemeRepository.refreshCatalog(this@MainActivity, force = false)
            }
            val activeRemoteIconTheme = remember(remoteIconThemeId, remoteIconThemes) {
                remoteIconThemeId?.let { id -> remoteIconThemes.firstOrNull { it.id == id } }
            }
            val iconShape by app.prefs.iconShape.collectAsState(initial = IconShape.MATERIAL_YOU)
            val activeThemeId by app.prefs.activeThemeId.collectAsState(initial = "system_dynamic")
            val objectThemes by app.prefs.objectThemes.collectAsState(initial = emptyMap())
            val iconConfig = remember(
                iconPackPackage,
                iconOverrides,
                themedIcons,
                themedIconStyle,
                iconShape,
                activeRemoteIconTheme,
            ) {
                IconConfig(
                    pack = iconPackPackage,
                    overrides = iconOverrides,
                    themedIcons = themedIcons,
                    themedIconStyle = themedIconStyle,
                    iconShape = iconShape,
                    remoteIconTheme = activeRemoteIconTheme,
                )
            }

            ViagaraTheme(
                font = font,
                activeThemeId = activeThemeId,
                objectThemes = objectThemes,
            ) {
                CompositionLocalProvider(LocalIconConfig provides iconConfig) {
                    ViagaraNavHost(
                        app = app,
                        homeIntentTick = homeIntentTick,
                        font = font,
                        hideStatusBar = hideStatusBar,
                        iconPackPackage = iconPackPackage,
                        iconOverrides = iconOverrides,
                        onPeekStatusBar = { statusBarPeek = true },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val isExplicitAction = intent.action == dev.viagaralauncher.update.UpdateManager.ACTION_OPEN_UPDATE_CHANGELOG ||
            intent.getBooleanExtra(dev.viagaralauncher.update.UpdateManager.EXTRA_OPEN_UPDATE, false) ||
            intent.getBooleanExtra("open_agenda", false) ||
            intent.action == dev.viagaralauncher.wallpaper.WallpaperNotificationManager.ACTION_OPEN_WALLPAPERS ||
            intent.getBooleanExtra(dev.viagaralauncher.wallpaper.WallpaperNotificationManager.EXTRA_OPEN_WALLPAPERS, false) ||
            intent.action == dev.viagaralauncher.clock.ClockNotificationManager.ACTION_OPEN_CLOCKS ||
            intent.getBooleanExtra(dev.viagaralauncher.clock.ClockNotificationManager.EXTRA_OPEN_CLOCKS, false) ||
            intent.action == dev.viagaralauncher.battery.DrainNotificationManager.ACTION_OPEN_BATTERY_STATS ||
            intent.getBooleanExtra(dev.viagaralauncher.battery.DrainNotificationManager.EXTRA_OPEN_BATTERY_STATS, false) ||
            intent.action == "dev.viagaralauncher.action.OPEN_NETWORK_STATS" ||
            intent.getBooleanExtra("open_network_stats", false)

        dev.viagaralauncher.ui.transition.AppLaunchTransitionManager.handleGestureContract(this, intent)
        if (!isExplicitAction) {
            // Pressing HOME re-delivers the intent to us; treat it as "go back to the home screen".
            dev.viagaralauncher.ui.transition.AppLaunchTransitionManager.onHomeIntentReceived()
            homeIntentTick++
        }
        handleUpdateIntent(intent)
        handleBatteryStatsIntent(intent)
        handleNetworkStatsIntent(intent)
        handleWallpaperIntent(intent)
        handleClockIntent(intent)
        handleAgendaIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (latestHideStatusBar == true && !isStatusBarPeekActive) {
            StatusBarFader.applyImmediate(window, visible = false)
        }
        dev.viagaralauncher.ui.transition.AppLaunchTransitionManager.onLauncherResume(this)
        dev.viagaralauncher.visualizer.AudioVisualizerManager.onLauncherResume(this)
        if (dev.viagaralauncher.wallpaper.DailyWallpaperManager.isLiveWallpaperPickerActive) {
            dev.viagaralauncher.wallpaper.DailyWallpaperManager.onLiveWallpaperReturned(this)
        } else {
            dev.viagaralauncher.wallpaper.DailyWallpaperManager.checkAndAdvanceIfNewDay(this, lifecycleScope)
        }
        dev.viagaralauncher.ui.theme.glass.WallpaperGlassProvider.refreshWallpaper(this)
        lifecycleScope.launch(Dispatchers.IO) {
            dev.viagaralauncher.agenda.AgendaRepository(this@MainActivity).performRollover()
            dev.viagaralauncher.agenda.AgendaNotificationService(this@MainActivity).scheduleMidnightRollover()
            if (dev.viagaralauncher.agenda.AgendaSyncService.isBigCalendarInstalled(this@MainActivity)) {
                dev.viagaralauncher.agenda.AgendaSyncService(this@MainActivity).syncWithLocalFileWithStatus(notifyBigCalendar = false)
            }
            IconThemeRepository.refreshCatalog(this@MainActivity, force = false)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && latestHideStatusBar == true && !isStatusBarPeekActive) {
            StatusBarFader.applyImmediate(window, visible = false)
        }
    }

    override fun onPause() {
        dev.viagaralauncher.ui.transition.AppLaunchTransitionManager.onLauncherPause()
        dev.viagaralauncher.visualizer.AudioVisualizerManager.onLauncherPause()
        super.onPause()
    }

    override fun onDestroy() {
        dev.viagaralauncher.ui.transition.AppLaunchTransitionManager.onLauncherDestroy()
        super.onDestroy()
    }

    private fun handleWallpaperIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == dev.viagaralauncher.wallpaper.WallpaperNotificationManager.ACTION_OPEN_WALLPAPERS ||
            intent.getBooleanExtra(dev.viagaralauncher.wallpaper.WallpaperNotificationManager.EXTRA_OPEN_WALLPAPERS, false)
        ) {
            dev.viagaralauncher.wallpaper.WallpaperEvents.open()
        }
    }

    private fun handleClockIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == dev.viagaralauncher.clock.ClockNotificationManager.ACTION_OPEN_CLOCKS ||
            intent.getBooleanExtra(dev.viagaralauncher.clock.ClockNotificationManager.EXTRA_OPEN_CLOCKS, false)
        ) {
            dev.viagaralauncher.clock.ClockEvents.open()
        }
    }

    private fun handleAgendaIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra("open_agenda", false)) {
            val createTask = intent.getBooleanExtra("create_agenda_task", false)
            intent.removeExtra("open_agenda")
            intent.removeExtra("create_agenda_task")
            dev.viagaralauncher.agenda.AgendaEvents.openAgenda(createTask = createTask)
        }
    }

    private fun handleUpdateIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == dev.viagaralauncher.update.UpdateManager.ACTION_OPEN_UPDATE_CHANGELOG ||
            intent.getBooleanExtra(dev.viagaralauncher.update.UpdateManager.EXTRA_OPEN_UPDATE, false)
        ) {
            intent.removeExtra(dev.viagaralauncher.update.UpdateManager.EXTRA_OPEN_UPDATE)
            if (intent.action == dev.viagaralauncher.update.UpdateManager.ACTION_OPEN_UPDATE_CHANGELOG) {
                intent.action = null
            }
            dev.viagaralauncher.update.UpdateManager.requestShowUpdateChangelog()
        }
    }

    private fun handleBatteryStatsIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == dev.viagaralauncher.battery.DrainNotificationManager.ACTION_OPEN_BATTERY_STATS ||
            intent.getBooleanExtra(dev.viagaralauncher.battery.DrainNotificationManager.EXTRA_OPEN_BATTERY_STATS, false) ||
            intent.getBooleanExtra("open_battery_stats", false)
        ) {
            dev.viagaralauncher.battery.BatteryStatsEvents.open()
        }
    }

    private fun handleNetworkStatsIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == "dev.viagaralauncher.action.OPEN_NETWORK_STATS" ||
            intent.getBooleanExtra("open_network_stats", false)
        ) {
            dev.viagaralauncher.ui.network.NetworkStatsEvents.open()
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching {
            ContextCompat.registerReceiver(
                this,
                wallpaperChangeReceiver,
                IntentFilter(Intent.ACTION_WALLPAPER_CHANGED),
                ContextCompat.RECEIVER_EXPORTED,
            )
        }
        val app = application as ViagaraApp
        app.widgetHost.startListening()
        lifecycleScope.launch(Dispatchers.IO) {
            val appWidgetManager = android.appwidget.AppWidgetManager.getInstance(this@MainActivity)
            app.prefs.pruneInvalidWidgetIds { id ->
                runCatching { appWidgetManager.getAppWidgetInfo(id) != null }.getOrDefault(false)
            }
            dev.viagaralauncher.backup.BackupManager.checkAndRunAutoBackup(this@MainActivity, app.prefs)
        }
        lifecycleScope.launch(Dispatchers.IO) {
            // Re-bind the built-in Agenda widget once AppWidgetHostViews have mounted so
            // RemoteViewsService recovers immediately after an in-place launcher update.
            delay(350L)
            AgendaListWidgetProvider.notifyDataChanged(this@MainActivity)
        }
    }

    override fun onStop() {
        runCatching {
            unregisterReceiver(wallpaperChangeReceiver)
        }
        (application as ViagaraApp).widgetHost.stopListening()
        // The fader holds a static controller for this window; don't outlive the Activity.
        StatusBarFader.release()
        super.onStop()
    }
}