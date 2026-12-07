// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import dev.viagaralauncher.R
import dev.viagaralauncher.agenda.AgendaActivity
import dev.viagaralauncher.agenda.AgendaActivityType
import dev.viagaralauncher.agenda.AgendaRecurrenceService
import dev.viagaralauncher.agenda.AgendaRepository
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class AgendaListRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<AgendaActivity> = emptyList()
    private var todayCount: Int = 0
    private lateinit var repository: AgendaRepository
    private val recurrenceService = AgendaRecurrenceService()

    override fun onCreate() {
        repository = AgendaRepository(context)
    }

    override fun onDataSetChanged() {
        runBlocking {
            val today = LocalDate.now()
            val tomorrow = today.plusDays(1)
            val allActivities = repository.activities.firstOrNull() ?: emptyList()

            val todayItems = recurrenceService.getActivitiesForDate(today, allActivities, includeNotes = false)
            val tomorrowItems = if (isNightTime(LocalTime.now())) {
                recurrenceService.getActivitiesForDate(tomorrow, allActivities, includeNotes = false)
            } else {
                emptyList()
            }

            todayCount = todayItems.size
            items = todayItems + tomorrowItems
        }
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        if (position !in items.indices) {
            return RemoteViews(context.packageName, R.layout.agenda_list_widget_item)
        }

        val activity = items[position]
        val views = RemoteViews(context.packageName, R.layout.agenda_list_widget_item)

        val isTomorrow = position >= todayCount
        val tomorrowTag = if (isTomorrow) {
            "[${context.getString(R.string.agenda_widget_tomorrow)}] "
        } else {
            ""
        }

        val typePrefix = when {
            activity.activityType == AgendaActivityType.BIRTHDAY -> "🎂 "
            activity.startTime != null -> "${activity.startTime.format(DateTimeFormatter.ofPattern("HH:mm"))} "
            else -> ""
        }

        views.setTextViewText(R.id.agenda_item_title, "$tomorrowTag$typePrefix${activity.title}")

        val subtitle = activity.description?.replace("\n", " · ")?.takeIf { it.isNotBlank() } ?: ""
        views.setTextViewText(R.id.agenda_item_subtitle, subtitle)
        views.setViewVisibility(R.id.agenda_item_subtitle, if (subtitle.isEmpty()) View.GONE else View.VISIBLE)

        val dotColor = when (activity.categoryColor) {
            "2" -> Color.parseColor("#2196F3")
            "3" -> Color.parseColor("#FFC107")
            "4" -> Color.parseColor("#F44336")
            else -> when (activity.activityType) {
                AgendaActivityType.BIRTHDAY -> Color.parseColor("#FF9800")
                AgendaActivityType.EVENT -> Color.parseColor("#64B5F6")
                else -> Color.WHITE
            }
        }
        views.setTextColor(R.id.agenda_item_dot, dotColor)

        val openFillIntent = Intent().apply {
            putExtra(AgendaListWidgetProvider.EXTRA_ITEM_ACTION, AgendaListWidgetProvider.ITEM_ACTION_OPEN)
            putExtra(AgendaListWidgetProvider.EXTRA_ACTIVITY_ID, activity.id)
        }
        views.setOnClickFillInIntent(R.id.agenda_item_text_container, openFillIntent)

        if (activity.activityType == AgendaActivityType.TASK && !activity.isCompleted) {
            views.setViewVisibility(R.id.agenda_item_complete_btn, View.VISIBLE)
            val completeFillIntent = Intent().apply {
                putExtra(AgendaListWidgetProvider.EXTRA_ITEM_ACTION, AgendaListWidgetProvider.ITEM_ACTION_COMPLETE)
                putExtra(AgendaListWidgetProvider.EXTRA_ACTIVITY_ID, activity.id)
            }
            views.setOnClickFillInIntent(R.id.agenda_item_complete_btn, completeFillIntent)
        } else {
            views.setViewVisibility(R.id.agenda_item_complete_btn, View.GONE)
        }

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = position.toLong()

    override fun hasStableIds(): Boolean = true

    private fun isNightTime(currentTime: LocalTime): Boolean {
        val month = LocalDate.now().monthValue
        val sunsetTime = when (month) {
            in 12..2 -> LocalTime.of(19, 30)
            in 3..5 -> LocalTime.of(18, 30)
            in 6..8 -> LocalTime.of(17, 30)
            else -> LocalTime.of(18, 0)
        }
        return currentTime.isAfter(sunsetTime)
    }
}
