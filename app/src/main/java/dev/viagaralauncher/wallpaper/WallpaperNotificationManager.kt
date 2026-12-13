// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.wallpaper

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.viagaralauncher.MainActivity
import dev.viagaralauncher.R
import org.json.JSONObject

object WallpaperNotificationManager {

    const val CHANNEL_ID = "wallpapers_channel"
    const val NOTIFICATION_ID = 4004
    const val ACTION_OPEN_WALLPAPERS = "dev.viagaralauncher.action.OPEN_WALLPAPERS"
    const val EXTRA_OPEN_WALLPAPERS = "open_wallpapers"

    private const val PREFS_NAME = "wallpaper_notifications_prefs"
    private const val KEY_KNOWN_IDS = "known_wallpaper_ids"
    private const val KEY_INITIALIZED = "known_wallpapers_initialized"
    private const val KEY_LAST_NOTIFIED_ID = "last_notified_notification_id"

    fun getLastNotifiedId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LAST_NOTIFIED_ID, "") ?: ""
    }

    fun isInitialized(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_INITIALIZED, false)
    }

    fun parseNotificationJson(jsonText: String): WallpaperNotificationInfo? {
        return runCatching {
            val root = JSONObject(jsonText)
            val notif = root.optJSONObject("latest_notification") ?: root
            val rawId = notif.optString("id", "").trim()
            if (rawId.isBlank()) return@runCatching null

            val idsArray = notif.optJSONArray("wallpaper_ids")
            val notifIds = mutableListOf<String>()
            if (idsArray != null) {
                for (i in 0 until idsArray.length()) {
                    notifIds.add(idsArray.getString(i))
                }
            }
            val rawTitle = notif.optString("title", "").trim()
            val rawMessage = notif.optString("message", "").trim()

            WallpaperNotificationInfo(
                id = rawId,
                title = rawTitle.takeIf { it.isNotBlank() },
                message = rawMessage.takeIf { it.isNotBlank() },
                count = notif.optInt("count", notifIds.size),
                wallpaperIds = notifIds,
                timestamp = notif.optLong("timestamp", 0L),
                generatedBy = notif.optString("generated_by", "fallback"),
            )
        }.getOrNull()
    }

    fun checkAndNotifyNewWallpapers(context: Context, catalog: WallpaperCatalog) {
        val appCtx = context.applicationContext
        val currentWallpapers = catalog.wallpapers
        if (currentWallpapers.isEmpty()) return

        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isInitialized = prefs.getBoolean(KEY_INITIALIZED, false)
        val currentIds = currentWallpapers.map { it.id }.toSet()

        if (!isInitialized) {
            // First time initialized: store existing catalog IDs so we don't spam on clean install
            prefs.edit()
                .putStringSet(KEY_KNOWN_IDS, currentIds)
                .putBoolean(KEY_INITIALIZED, true)
                .putString(KEY_LAST_NOTIFIED_ID, catalog.latestNotification?.id ?: "")
                .apply()
            return
        }

        val knownIds = prefs.getStringSet(KEY_KNOWN_IDS, emptySet()) ?: emptySet()
        val newWallpapers = currentWallpapers.filter { it.id !in knownIds }

        if (newWallpapers.isNotEmpty()) {
            val latestNotif = catalog.latestNotification
            val lastNotifiedId = prefs.getString(KEY_LAST_NOTIFIED_ID, "")

            val hasGeminiText = latestNotif != null &&
                    latestNotif.id.isNotBlank() &&
                    latestNotif.id != lastNotifiedId &&
                    latestNotif.generatedBy.equals("gemini", ignoreCase = true) &&
                    !latestNotif.title.isNullOrBlank() &&
                    !latestNotif.message.isNullOrBlank()

            if (hasGeminiText && latestNotif != null) {
                postWallpaperNotification(
                    context = appCtx,
                    title = latestNotif.title!!,
                    text = latestNotif.message!!
                )
                prefs.edit().putString(KEY_LAST_NOTIFIED_ID, latestNotif.id).apply()
            } else {
                val title = appCtx.getString(R.string.wallpaper_new_notification_title)
                val text = if (newWallpapers.size == 1) {
                    appCtx.getString(R.string.wallpaper_new_notification_single)
                } else {
                    appCtx.getString(R.string.wallpaper_new_notification_multiple, newWallpapers.size)
                }
                postWallpaperNotification(context = appCtx, title = title, text = text)
                if (latestNotif != null && latestNotif.id.isNotBlank()) {
                    prefs.edit().putString(KEY_LAST_NOTIFIED_ID, latestNotif.id).apply()
                }
            }

            val updated = HashSet(knownIds).apply { addAll(currentIds) }
            prefs.edit()
                .putStringSet(KEY_KNOWN_IDS, updated)
                .apply()
        }
    }

    private fun postWallpaperNotification(context: Context, title: String, text: String) {
        runCatching {
            val appCtx = context.applicationContext
            val notificationManager = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    appCtx.getString(R.string.wallpaper_notification_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = appCtx.getString(R.string.wallpaper_notification_channel_desc)
                }
                notificationManager.createNotificationChannel(channel)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasPermission = ContextCompat.checkSelfPermission(
                    appCtx,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPermission) return
            }

            val intent = Intent(appCtx, MainActivity::class.java).apply {
                action = ACTION_OPEN_WALLPAPERS
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_WALLPAPERS, true)
            }

            val pendingIntent = PendingIntent.getActivity(
                appCtx,
                NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val appIconBitmap: Bitmap? = runCatching {
                val drawable = ContextCompat.getDrawable(appCtx, R.mipmap.ic_launcher) ?: return@runCatching null
                if (drawable is BitmapDrawable && drawable.bitmap != null) {
                    drawable.bitmap
                } else {
                    val width = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else 192
                    val height = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else 192
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    drawable.setBounds(0, 0, canvas.width, canvas.height)
                    drawable.draw(canvas)
                    bitmap
                }
            }.getOrNull()

            val builder = NotificationCompat.Builder(appCtx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setGroup("dev.viagaralauncher.group.WALLPAPER")
                .setGroupSummary(false)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (appIconBitmap != null) {
                builder.setLargeIcon(appIconBitmap)
            }

            val notification = builder.build()

            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    fun cancelNotification(context: Context) {
        runCatching {
            val notificationManager = context.applicationContext
                .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.cancel(NOTIFICATION_ID)
        }
    }
}
