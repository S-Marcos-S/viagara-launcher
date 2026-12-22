// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.wallpaper

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.viagaralauncher.data.Prefs
import dev.viagaralauncher.security.SecurityValidators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class WallpaperSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val prefs = Prefs(applicationContext)
            val isNotifEnabled = prefs.wallpaperNotificationsEnabled.first()
            val isDailyEnabled = prefs.autoDailyWallpaperEnabled.first()

            if (!isNotifEnabled && !isDailyEnabled) {
                return@withContext Result.success()
            }

            // If daily wallpaper is active, prefetch candidate for tomorrow while connected and battery is healthy
            if (isDailyEnabled) {
                DailyWallpaperManager.prefetchNextWallpaper(applicationContext)
            }

            if (!isNotifEnabled) {
                return@withContext Result.success()
            }

            // Quick check against lightweight notification.json (~561 bytes)
            val remoteNotif = fetchRemoteNotification()
            val lastNotifiedId = WallpaperNotificationManager.getLastNotifiedId(applicationContext)
            val isInit = WallpaperNotificationManager.isInitialized(applicationContext)

            // If already initialized and remote notification ID matches what we notified, no action needed
            if (isInit && remoteNotif != null && remoteNotif.id.isNotBlank() && remoteNotif.id == lastNotifiedId) {
                return@withContext Result.success()
            }

            // Fetch latest catalog to sync local cache and dispatch notification if new wallpapers exist
            val catalog = WallpaperRepository.loadCatalog(applicationContext)
            if (catalog.wallpapers.isNotEmpty()) {
                Result.success()
            } else {
                Result.retry()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Wallpaper sync background check failed", e)
            Result.retry()
        }
    }

    private fun fetchRemoteNotification(): WallpaperNotificationInfo? {
        val candidates = WallpaperRepository.REMOTE_SOURCES.mapNotNull { source ->
            fetchSingleNotification(source.notificationUrl)
        }
        return WallpaperRepository.selectLatestNotification(candidates)
    }

    private fun fetchSingleNotification(notificationUrl: String): WallpaperNotificationInfo? {
        return runCatching {
            val urlWithBuster = "$notificationUrl?t=${System.currentTimeMillis()}"
            val conn = SecurityValidators.openHttpsWithRedirects(
                urlString = urlWithBuster,
                connectTimeoutMs = 6000,
                readTimeoutMs = 6000,
                headers = mapOf(
                    "Cache-Control" to "no-cache",
                    "Pragma" to "no-cache",
                    "User-Agent" to "ViagaraLauncher",
                ),
            )
            try {
                if (conn.responseCode == 200) {
                    val bytes = conn.inputStream.use { SecurityValidators.readStreamBounded(it, 512 * 1024L) }
                    WallpaperNotificationManager.parseNotificationJson(String(bytes, Charsets.UTF_8))
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        private const val TAG = "WallpaperSyncWorker"
        const val WORK_NAME = "dev.viagaralauncher.wallpaper.sync_worker"

        /**
         * Enqueues periodic sync with battery and network friendly constraints.
         * Runs every 3 hours with flex interval of 30 minutes.
         */
        fun schedule(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresBatteryNotLow(true)
                    .build()

                val syncRequest = PeriodicWorkRequestBuilder<WallpaperSyncWorker>(
                    3, TimeUnit.HOURS,
                    30, TimeUnit.MINUTES,
                )
                    .setConstraints(constraints)
                    .build()

                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    syncRequest,
                )
            }
        }

        /**
         * Cancels periodic background check.
         */
        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
