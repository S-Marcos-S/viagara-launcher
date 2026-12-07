// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher

import android.app.Activity
import android.app.Application
import android.os.Bundle
import dev.viagaralauncher.data.AppRepository
import dev.viagaralauncher.data.IconPackRepository
import dev.viagaralauncher.data.Prefs
import dev.viagaralauncher.telemetry.TelemetryManager
import dev.viagaralauncher.widget.ViagaraAppWidgetHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference

class ViagaraApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var prefs: Prefs
        private set
    lateinit var appRepository: AppRepository
        private set
    lateinit var iconPackRepository: IconPackRepository
        private set
    lateinit var widgetHost: ViagaraAppWidgetHost
        private set

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                currentActivity = WeakReference(activity)
            }
            override fun onActivityStarted(activity: Activity) {
                currentActivity = WeakReference(activity)
            }
            override fun onActivityResumed(activity: Activity) {
                currentActivity = WeakReference(activity)
            }
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {
                if (currentActivity?.get() == activity) {
                    currentActivity = null
                }
            }
        })
        dev.viagaralauncher.update.UpdateManager.init(this)
        dev.viagaralauncher.update.UpdateManager.cleanupDownloadedApk(this)
        dev.viagaralauncher.visualizer.AudioVisualizerManager.killAnyOrphanDaemon()
        dev.viagaralauncher.root.ShizukuBridge.init(this)
        prefs = Prefs(this)
        appScope.launch {
            val enabled = prefs.telemetryEnabled.first()
            TelemetryManager.applyConsent(this@ViagaraApp, enabled)
        }
        appRepository = AppRepository(this)
        iconPackRepository = IconPackRepository(this)
        widgetHost = ViagaraAppWidgetHost(this, HOST_ID)
        dev.viagaralauncher.backup.BackupAlarmReceiver.schedulePeriodicCheck(this)
        appScope.launch {
            val dailyEnabled = prefs.autoDailyWallpaperEnabled.first()
            val notifEnabled = prefs.wallpaperNotificationsEnabled.first()
            if (dailyEnabled) {
                dev.viagaralauncher.wallpaper.WallpaperCheckAlarmReceiver.scheduleDailyChange(this@ViagaraApp)
            }
            if (dailyEnabled || notifEnabled) {
                dev.viagaralauncher.wallpaper.WallpaperSyncWorker.schedule(this@ViagaraApp)
            }
        }
        dev.viagaralauncher.wallpaper.DailyWallpaperManager.checkAndAdvanceIfNewDay(this, appScope)
        dev.viagaralauncher.battery.AdvancedDrainTracker.getInstance(this).start()
        if (dev.viagaralauncher.battery.DrainNotificationManager.isNotificationEnabled(this)) {
            dev.viagaralauncher.battery.DrainNotificationManager.getInstance(this).startNotification()
        }
        dev.viagaralauncher.battery.BatteryCycleRepository.getInstance(this)
        if (dev.viagaralauncher.network.NetSpeedSettings(this).isEnabled) {
            dev.viagaralauncher.network.SpeedMonitorService.start(this)
        }
    }

    companion object {
        const val HOST_ID = 1024
        var currentActivity: WeakReference<Activity>? = null
            private set
    }
}