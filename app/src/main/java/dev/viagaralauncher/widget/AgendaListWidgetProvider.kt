// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import dev.viagaralauncher.MainActivity
import dev.viagaralauncher.R
import dev.viagaralauncher.agenda.AgendaRepository
import dev.viagaralauncher.agenda.AgendaSyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AgendaListWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val TAG = "AgendaListWidget"
        const val ACTION_REFRESH_WIDGET = "dev.viagaralauncher.widget.ACTION_REFRESH_AGENDA_WIDGET"
        const val ACTION_ITEM_CLICK = "dev.viagaralauncher.widget.ACTION_AGENDA_ITEM_CLICK"
        const val EXTRA_ITEM_ACTION = "extra_item_action"
        const val EXTRA_ACTIVITY_ID = "extra_activity_id"
        const val ITEM_ACTION_OPEN = "open"
        const val ITEM_ACTION_COMPLETE = "complete"
        const val PREFS_NAME = "agenda_widget_prefs"

        fun refreshWidget(context: Context, appWidgetId: Int) {
            runCatching {
                val appCtx = context.applicationContext
                val appWidgetManager = AppWidgetManager.getInstance(appCtx)
                updateAppWidget(appCtx, appWidgetManager, appWidgetId)
            }.onFailure { e ->
                Log.e(TAG, "Error refreshing agenda widget $appWidgetId", e)
            }
        }

        fun notifyDataChanged(context: Context) {
            runCatching {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val componentName = ComponentName(context, AgendaListWidgetProvider::class.java)
                val ids = appWidgetManager.getAppWidgetIds(componentName)
                if (ids.isNotEmpty()) {
                    for (id in ids) {
                        updateAppWidget(context, appWidgetManager, id)
                    }
                    appWidgetManager.notifyAppWidgetViewDataChanged(ids, R.id.agenda_widget_list)
                }
            }.onFailure { e ->
                Log.e(TAG, "Error notifying agenda widgets", e)
            }
        }

        internal fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.agenda_list_widget)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val transparency = prefs.getFloat("transparency_$appWidgetId", 0.25f)

            val alpha = ((1.0f - transparency) * 255).toInt().coerceIn(0, 255)
            val backgroundColor = Color.argb(alpha, 30, 31, 34)
            views.setInt(R.id.agenda_widget_layout, "setBackgroundColor", backgroundColor)

            val serviceIntent = Intent(context, AgendaListWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            views.setRemoteAdapter(R.id.agenda_widget_list, serviceIntent)
            views.setEmptyView(R.id.agenda_widget_list, R.id.agenda_widget_empty)

            // Title click -> open Agenda sheet
            val openAgendaIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_agenda", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val openAgendaPending = PendingIntent.getActivity(
                context,
                appWidgetId + 1000,
                openAgendaIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.agenda_widget_title, openAgendaPending)

            // Add (+) button -> open Agenda sheet in Create Task mode
            val createTaskIntent = Intent(context, MainActivity::class.java).apply {
                putExtra("open_agenda", true)
                putExtra("create_agenda_task", true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val createTaskPending = PendingIntent.getActivity(
                context,
                appWidgetId + 2000,
                createTaskIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.agenda_widget_add_button, createTaskPending)

            // Refresh button -> sync & reload widget
            val refreshIntent = Intent(context, AgendaListWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId + 3000,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.agenda_widget_refresh_button, refreshPending)

            // ListView item click template (mutable so fillInIntent extras are preserved)
            val templateIntent = Intent(context, AgendaListWidgetProvider::class.java).apply {
                action = ACTION_ITEM_CLICK
            }
            val mutableFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val templatePending = PendingIntent.getBroadcast(
                context,
                appWidgetId + 4000,
                templateIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
            )
            views.setPendingIntentTemplate(R.id.agenda_widget_list, templatePending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.agenda_widget_list)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH_WIDGET -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val repo = AgendaRepository(context)
                        repo.performRollover()
                        AgendaSyncService(context).syncWithLocalFileWithStatus(notifyBigCalendar = false)
                        notifyDataChanged(context)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            ACTION_ITEM_CLICK -> {
                val itemAction = intent.getStringExtra(EXTRA_ITEM_ACTION) ?: ITEM_ACTION_OPEN
                val activityId = intent.getStringExtra(EXTRA_ACTIVITY_ID)
                if (itemAction == ITEM_ACTION_COMPLETE && !activityId.isNullOrBlank()) {
                    val pendingResult = goAsync()
                    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                        try {
                            AgendaRepository(context).markAsCompleted(activityId)
                        } finally {
                            pendingResult.finish()
                        }
                    }
                } else {
                    val openIntent = Intent(context, MainActivity::class.java).apply {
                        putExtra("open_agenda", true)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    context.startActivity(openIntent)
                }
            }
        }
    }
}
