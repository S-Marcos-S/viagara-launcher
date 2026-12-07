// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Receiver for protected system agenda/boot/time broadcasts.
 */
class AgendaNotificationReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> AgendaBroadcastHandler.dispatch(context, intent, goAsync())
        }
    }
}

/**
 * Non-exported receiver for internal agenda alarms and notification action PendingIntents.
 */
class AgendaActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AgendaNotificationService.ACTION_VIEW_ACTIVITY,
            AgendaNotificationService.ACTION_SNOOZE,
            AgendaNotificationService.ACTION_DISMISS,
            AgendaNotificationService.ACTION_MIDNIGHT_ROLLOVER -> AgendaBroadcastHandler.dispatch(context, intent, goAsync())
        }
    }
}

private object AgendaBroadcastHandler {
    private const val TAG = "AgendaReceiver"

    fun dispatch(context: Context, intent: Intent, pendingResult: BroadcastReceiver.PendingResult) {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                when (intent.action) {
                    AgendaNotificationService.ACTION_VIEW_ACTIVITY -> handleViewActivity(context, intent)
                    AgendaNotificationService.ACTION_SNOOZE -> handleSnooze(context, intent)
                    AgendaNotificationService.ACTION_DISMISS -> handleDismiss(context, intent)
                    Intent.ACTION_BOOT_COMPLETED -> handleBootCompleted(context)
                    AgendaNotificationService.ACTION_MIDNIGHT_ROLLOVER,
                    Intent.ACTION_DATE_CHANGED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED -> {
                        val repository = AgendaRepository(context)
                        repository.performRollover()
                        AgendaNotificationService(context).scheduleMidnightRollover()
                        dev.viagaralauncher.widget.AgendaListWidgetProvider.notifyDataChanged(context)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling broadcast: ${intent.action}", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleViewActivity(context: Context, intent: Intent) {
        val activityId = intent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_ID) ?: return
        val activityDate = intent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_DATE)

        val repository = AgendaRepository(context)
        val activities = repository.activities.first()

        val parsedId = AgendaRepository.parseInstanceId(activityId)
        val baseId = parsedId?.baseId ?: if (activityId.contains("_")) activityId.split("_")[0] else activityId
        val baseActivity = activities.find { it.id == baseId }

        if (baseActivity == null || baseActivity.isCompleted) {
            AgendaNotificationService(context).cancelNotification(activityId)
            return
        }

        if (!baseActivity.notificationSettings.isEnabled ||
            baseActivity.notificationSettings.notificationType == AgendaNotificationType.NONE
        ) {
            AgendaNotificationService(context).cancelNotification(activityId)
            return
        }

        val recurrenceService = AgendaRecurrenceService()
        val isRecurring = recurrenceService.isRecurring(baseActivity)
        val alarmDate = parsedId?.date ?: activityDate ?: baseActivity.date

        if (!isRecurring && baseActivity.activityType != AgendaActivityType.BIRTHDAY) {
            if (alarmDate.isNotBlank() && alarmDate != baseActivity.date) {
                AgendaNotificationService(context).cancelNotification(activityId)
                return
            }
        } else {
            val isHourlyExcluded = recurrenceService.isHourly(baseActivity) &&
                baseActivity.excludedInstances.contains(activityId)
            val isDateExcluded = alarmDate.isNotBlank() && baseActivity.excludedDates.contains(alarmDate)
            if (isHourlyExcluded || isDateExcluded) {
                AgendaNotificationService(context).cancelNotification(activityId)
                return
            }
        }

        val parsedTime = parsedId?.time?.let { runCatching { java.time.LocalTime.parse(it) }.getOrNull() }
        val realActivity = if (isRecurring || baseActivity.activityType == AgendaActivityType.BIRTHDAY) {
            baseActivity.copy(
                id = activityId,
                date = alarmDate,
                startTime = parsedTime ?: baseActivity.startTime
            )
        } else {
            baseActivity
        }

        val notificationService = AgendaNotificationService(context)
        withContext(Dispatchers.Main) {
            notificationService.showNotification(realActivity)
        }

        if (isRecurring) {
            val currentLocalDate = try {
                LocalDate.parse(alarmDate)
            } catch (_: Exception) {
                LocalDate.now()
            }
            if (recurrenceService.isHourly(baseActivity)) {
                val nowMs = System.currentTimeMillis()
                val nextHourly = recurrenceService
                    .generateRecurringInstances(baseActivity, currentLocalDate, currentLocalDate.plusDays(7))
                    .filter { occ ->
                        occ.id != activityId &&
                            notificationService.getNotificationTriggerTimeMillis(occ) > nowMs
                    }
                    .minByOrNull { occ ->
                        notificationService.getNotificationTriggerTimeMillis(occ)
                    }
                if (nextHourly != null) {
                    notificationService.scheduleNotification(nextHourly)
                }
            } else {
                val nextOccurrence = recurrenceService.getNextOccurrence(baseActivity, currentLocalDate)
                if (nextOccurrence != null) {
                    val nextActivity = baseActivity.copy(
                        id = "${baseActivity.id}_$nextOccurrence",
                        date = nextOccurrence.toString()
                    )
                    notificationService.scheduleNotification(nextActivity)
                }
            }
        } else if (baseActivity.activityType == AgendaActivityType.BIRTHDAY) {
            val currentLocalDate = try {
                LocalDate.parse(alarmDate)
            } catch (_: Exception) {
                LocalDate.now()
            }
            val nextYear = currentLocalDate.year + 1
            val maxDay = LocalDate.of(nextYear, currentLocalDate.month, 1).lengthOfMonth()
            val nextBirthdayDate = LocalDate.of(nextYear, currentLocalDate.month, minOf(currentLocalDate.dayOfMonth, maxDay))
            if (!baseActivity.excludedDates.contains(nextBirthdayDate.toString())) {
                val nextActivity = baseActivity.copy(
                    id = "${baseActivity.id}_$nextBirthdayDate",
                    date = nextBirthdayDate.toString()
                )
                notificationService.scheduleNotification(nextActivity)
            }
        }
    }

    private suspend fun handleSnooze(context: Context, intent: Intent) {
        val activityId = intent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_ID) ?: return
        val snoozeMinutes = intent.getIntExtra("snooze_minutes", 5)

        val notificationService = AgendaNotificationService(context)
        notificationService.cancelNotification(activityId)

        val repository = AgendaRepository(context)
        val activities = repository.activities.first()
        val baseId = if (activityId.contains("_")) activityId.split("_")[0] else activityId
        val activity = activities.find { it.id == baseId } ?: return

        val snoozedTime = java.time.LocalTime.now().plusMinutes(snoozeMinutes.toLong())
        val snoozedActivity = activity.copy(
            startTime = snoozedTime,
            isAllDay = false,
            notificationSettings = activity.notificationSettings.copy(
                isEnabled = true,
                notificationType = AgendaNotificationType.BEFORE_ACTIVITY
            )
        )
        notificationService.scheduleNotification(snoozedActivity)
    }

    private suspend fun handleDismiss(context: Context, intent: Intent) {
        val activityId = intent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_ID) ?: return
        AgendaNotificationService(context).cancelNotification(activityId)
        AgendaRepository(context).markAsCompleted(activityId)
    }

    private suspend fun handleBootCompleted(context: Context) {
        val repository = AgendaRepository(context)
        val notificationService = AgendaNotificationService(context)
        val activities = repository.activities.first()

        activities.forEach { act ->
            if (act.notificationSettings.isEnabled &&
                act.notificationSettings.notificationType != AgendaNotificationType.NONE &&
                !act.isCompleted
            ) {
                notificationService.scheduleNotification(act)
            }
        }

        repository.performRollover()
        notificationService.scheduleMidnightRollover()
        dev.viagaralauncher.widget.AgendaListWidgetProvider.notifyDataChanged(context)
    }
}
