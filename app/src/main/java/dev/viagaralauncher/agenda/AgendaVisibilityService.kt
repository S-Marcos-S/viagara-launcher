// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import dev.viagaralauncher.MainActivity
import java.time.format.DateTimeFormatter

enum class VisibilityPresentationMode {
    STANDARD_NOTIFICATION,
    OVERLAY_MEDIUM_BANNER,
    HIGH_VISIBILITY_FULLSCREEN
}

object AgendaVisibilityPolicy {

    /**
     * Resolves the runtime presentation mode for a scheduled activity alert based on its
     * configured [AgendaVisibilityLevel] and whether system overlay permission is granted.
     */
    fun resolvePresentationMode(
        visibility: AgendaVisibilityLevel,
        hasOverlayPermission: Boolean
    ): VisibilityPresentationMode {
        return when (visibility) {
            AgendaVisibilityLevel.LOW -> VisibilityPresentationMode.STANDARD_NOTIFICATION
            AgendaVisibilityLevel.MEDIUM -> if (hasOverlayPermission) {
                VisibilityPresentationMode.OVERLAY_MEDIUM_BANNER
            } else {
                VisibilityPresentationMode.STANDARD_NOTIFICATION
            }
            AgendaVisibilityLevel.HIGH -> VisibilityPresentationMode.HIGH_VISIBILITY_FULLSCREEN
        }
    }
}

class AgendaVisibilityService(private val context: Context) {

    companion object {
        const val HIGH_VISIBILITY_CHANNEL_ID = "agenda_high_visibility_channel"
        private const val HIGH_VISIBILITY_CHANNEL_NAME = "Alertas de Alta Visibilidade"
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun buildOverlayPermissionIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun showMediumOverlayBanner(activity: AgendaActivity, onFallbackNotification: () -> Unit) {
        if (!hasOverlayPermission()) {
            onFallbackNotification()
            return
        }

        val postBanner = Runnable {
            try {
                playDefaultNotificationSound()
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val density = context.resources.displayMetrics.density
                fun dp(value: Int): Int = (value * density).toInt()

                val container = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(18), dp(14), dp(18), dp(14))
                    background = GradientDrawable().apply {
                        setColor(Color.parseColor("#E61C1D22"))
                        cornerRadius = dp(18).toFloat()
                        setStroke(dp(1), Color.parseColor("#40FFFFFF"))
                    }
                }

                val timeLabel = activity.startTime?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "Hoje"
                val titleView = TextView(context).apply {
                    text = activity.title
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
                val subtitleView = TextView(context).apply {
                    text = activity.description?.takeIf { it.isNotBlank() } ?: "Lembrete programado · $timeLabel"
                    setTextColor(Color.parseColor("#CCFFFFFF"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    maxLines = 2
                }
                container.addView(titleView)
                container.addView(subtitleView)

                val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                    y = dp(48)
                }

                container.setOnClickListener {
                    runCatching { wm.removeView(container) }
                    runCatching {
                        context.startActivity(
                            Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra("open_agenda", true)
                                putExtra("selected_activity_id", activity.id)
                            }
                        )
                    }
                }

                wm.addView(container, params)
                container.postDelayed({
                    runCatching { wm.removeView(container) }
                }, 6000L)
            } catch (_: Throwable) {
                onFallbackNotification()
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            postBanner.run()
        } else {
            Handler(Looper.getMainLooper()).post(postBanner)
        }
    }

    fun showHighVisibilityAlert(
        activity: AgendaActivity,
        contentIntent: PendingIntent,
        dismissIntent: PendingIntent?,
        snooze5Intent: PendingIntent?,
        snooze30Intent: PendingIntent?
    ) {
        ensureHighVisibilityChannel()

        val alertIntent = Intent(context, AgendaHighVisibilityActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(AgendaNotificationService.EXTRA_ACTIVITY_ID, activity.id)
            putExtra(AgendaNotificationService.EXTRA_ACTIVITY_TITLE, activity.title)
            putExtra(AgendaNotificationService.EXTRA_ACTIVITY_DATE, activity.date)
            putExtra(AgendaNotificationService.EXTRA_ACTIVITY_TIME, activity.startTime?.toString() ?: "")
            putExtra(AgendaHighVisibilityActivity.EXTRA_ACTIVITY_DESCRIPTION, activity.description ?: "")
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            (activity.id + "_high_vis").hashCode(),
            alertIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeText = activity.startTime?.let {
            " às " + it.format(DateTimeFormatter.ofPattern("HH:mm"))
        } ?: ""
        val descText = activity.description?.takeIf { it.isNotBlank() }
            ?: "Alerta de alta visibilidade$timeText"

        val builder = NotificationCompat.Builder(context, HIGH_VISIBILITY_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(activity.title)
            .setContentText(descText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(descText))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)

        if (dismissIntent != null) {
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Concluir", dismissIntent)
        }
        if (snooze5Intent != null) {
            builder.addAction(android.R.drawable.ic_menu_revert, "Adiar 5m", snooze5Intent)
        }
        if (snooze30Intent != null) {
            builder.addAction(android.R.drawable.ic_menu_revert, "Adiar 30m", snooze30Intent)
        }

        notificationManager.notify(activity.id.hashCode(), builder.build())

        if (hasOverlayPermission()) {
            runCatching { context.startActivity(alertIntent) }
        }
    }

    private fun ensureHighVisibilityChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                HIGH_VISIBILITY_CHANNEL_ID,
                HIGH_VISIBILITY_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alertas urgentes de alta visibilidade da agenda"
                enableVibration(true)
                enableLights(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun playDefaultNotificationSound() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
            RingtoneManager.getRingtone(context, uri)?.play()
        }
    }
}
