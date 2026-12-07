// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

class AgendaRecurrenceService {

    /**
     * Returns all occurrences of [allActivities] falling on [targetDate], handling birthdays
     * annually by month/day, recurring instances, and exclusions.
     */
    fun getActivitiesForDate(
        targetDate: LocalDate,
        allActivities: List<AgendaActivity>,
        includeNotes: Boolean = false
    ): List<AgendaActivity> {
        val result = mutableListOf<AgendaActivity>()
        val targetDateStr = targetDate.toString()

        allActivities.forEach { activity ->
            if (!includeNotes && activity.activityType == AgendaActivityType.NOTE) {
                return@forEach
            }
            if (activity.location?.startsWith("JSON_IMPORTED_") == true) {
                return@forEach
            }

            try {
                val activityDate = LocalDate.parse(activity.date)

                if (activity.activityType == AgendaActivityType.BIRTHDAY) {
                    if (activityDate.month == targetDate.month &&
                        activityDate.dayOfMonth == targetDate.dayOfMonth &&
                        !activityDate.isAfter(targetDate) &&
                        !activity.excludedDates.contains(targetDateStr)
                    ) {
                        val instance = if (activityDate.isEqual(targetDate)) {
                            activity
                        } else {
                            activity.copy(id = "${activity.id}_$targetDateStr", date = targetDateStr)
                        }
                        result.add(instance)
                    }
                    return@forEach
                }

                if (isRecurring(activity)) {
                    val occurrences = generateRecurringInstances(activity, targetDate, targetDate)
                    occurrences.forEach { occ ->
                        if (occ.date == targetDateStr) {
                            result.add(occ)
                        }
                    }
                } else if (activityDate.isEqual(targetDate)) {
                    result.add(activity)
                }
            } catch (_: Exception) {
                // Skip activities with malformed dates
            }
        }

        result.sortWith(
            compareBy<AgendaActivity> { it.startTime ?: LocalTime.MAX }
                .thenByDescending { it.categoryColor.toIntOrNull() ?: 0 }
                .thenBy { it.title }
        )
        return result
    }

    fun generateRecurringInstances(
        baseActivity: AgendaActivity,
        startDate: LocalDate,
        endDate: LocalDate
    ): List<AgendaActivity> {
        val recurrenceRule = baseActivity.recurrenceRule ?: return listOf(baseActivity)

        if (recurrenceRule.isEmpty() || recurrenceRule == "NONE") {
            return listOf(baseActivity)
        }

        val instances = mutableListOf<AgendaActivity>()
        val baseDate = try {
            LocalDate.parse(baseActivity.date)
        } catch (_: Exception) {
            LocalDate.now()
        }

        // Include the base activity itself if it falls within the range and is not excluded
        if (!baseDate.isBefore(startDate) && !baseDate.isAfter(endDate)) {
            val isHourlyRule = recurrenceRule == "HOURLY" || recurrenceRule.startsWith("FREQ=HOURLY")
            val isExcluded = if (isHourlyRule) {
                val timeString = baseActivity.startTime?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "00:00"
                baseActivity.excludedInstances.contains("${baseActivity.id}_${baseDate}_$timeString") ||
                    baseActivity.excludedDates.contains(baseDate.toString())
            } else {
                baseActivity.excludedDates.contains(baseDate.toString())
            }
            if (!isExcluded) {
                instances.add(baseActivity)
            }
        }

        when (recurrenceRule) {
            "HOURLY" -> generateCustomHourlyInstancesWithCount(baseActivity, baseDate, startDate, endDate, 1, null, instances)
            "DAILY" -> generateDailyInstances(baseActivity, baseDate, startDate, endDate, instances)
            "WEEKLY" -> generateWeeklyInstances(baseActivity, baseDate, startDate, endDate, instances)
            "MONTHLY" -> generateMonthlyInstances(baseActivity, baseDate, startDate, endDate, instances)
            "YEARLY" -> generateYearlyInstances(baseActivity, baseDate, startDate, endDate, instances)
            else -> parseCustomRecurrenceRule(baseActivity, baseDate, startDate, endDate, instances)
        }

        return instances
    }

    private fun generateHourlyInstances(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        instances: MutableList<AgendaActivity>
    ) {
        val interval = parseIntervalFromRule(baseActivity.recurrenceRule ?: "HOURLY")
        val hoursPerDay = 24
        val daysPerInterval = if (interval > 0) (interval.toDouble() / hoursPerDay).toInt().coerceAtLeast(1) else 1

        var currentDate = baseDate.plusDays(daysPerInterval.toLong())
        while (!currentDate.isAfter(endDate)) {
            if (!currentDate.isBefore(startDate) && !baseActivity.excludedDates.contains(currentDate.toString())) {
                instances.add(createRecurringInstance(baseActivity, currentDate))
            }
            currentDate = currentDate.plusDays(daysPerInterval.toLong())
        }
    }

    private fun generateDailyInstances(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        instances: MutableList<AgendaActivity>
    ) {
        var currentDate = if (startDate.isAfter(baseDate.plusDays(1))) {
            startDate
        } else {
            baseDate.plusDays(1)
        }
        while (!currentDate.isAfter(endDate)) {
            if (!baseActivity.excludedDates.contains(currentDate.toString())) {
                instances.add(createRecurringInstance(baseActivity, currentDate))
            }
            currentDate = currentDate.plusDays(1)
        }
    }

    private fun generateWeeklyInstances(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        instances: MutableList<AgendaActivity>
    ) {
        var currentDate = baseDate.plusWeeks(1)
        while (!currentDate.isAfter(endDate)) {
            if (!currentDate.isBefore(startDate) && !baseActivity.excludedDates.contains(currentDate.toString())) {
                instances.add(createRecurringInstance(baseActivity, currentDate))
            }
            currentDate = currentDate.plusWeeks(1)
        }
    }

    private fun generateMonthlyInstances(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        instances: MutableList<AgendaActivity>
    ) {
        var monthsToAdd = 1L
        if (startDate.isAfter(baseDate.plusMonths(1))) {
            val diff = ChronoUnit.MONTHS.between(baseDate, startDate)
            if (diff > 1) monthsToAdd = diff
        }
        var currentDate = baseDate.plusMonths(monthsToAdd)
        while (!currentDate.isAfter(endDate)) {
            val targetDay = minOf(baseDate.dayOfMonth, currentDate.lengthOfMonth())
            val adjustedDate = currentDate.withDayOfMonth(targetDay)

            if (!adjustedDate.isBefore(startDate) && !adjustedDate.isAfter(endDate) &&
                !baseActivity.excludedDates.contains(adjustedDate.toString())
            ) {
                instances.add(createRecurringInstance(baseActivity, adjustedDate))
            }
            monthsToAdd++
            currentDate = baseDate.plusMonths(monthsToAdd)
        }
    }

    private fun generateYearlyInstances(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        instances: MutableList<AgendaActivity>
    ) {
        var currentDate = baseDate.plusYears(1)
        while (!currentDate.isAfter(endDate)) {
            val targetDay = minOf(baseDate.dayOfMonth, currentDate.lengthOfMonth())
            val adjustedDate = currentDate.withDayOfMonth(targetDay)
            if (!adjustedDate.isBefore(startDate) && !adjustedDate.isAfter(endDate) &&
                !baseActivity.excludedDates.contains(adjustedDate.toString())
            ) {
                instances.add(createRecurringInstance(baseActivity, adjustedDate))
            }
            currentDate = currentDate.plusYears(1)
        }
    }

    private fun parseCustomRecurrenceRule(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        instances: MutableList<AgendaActivity>
    ) {
        try {
            val rule = baseActivity.recurrenceRule ?: return
            val parts = rule.split(";")
            val freq = parts.find { it.startsWith("FREQ=") }?.substringAfter("=")
            val interval = parts.find { it.startsWith("INTERVAL=") }?.substringAfter("=")?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val until = parts.find { it.startsWith("UNTIL=") }?.substringAfter("=")?.let {
                try {
                    if (it.contains("/")) LocalDate.parse(it, DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    else LocalDate.parse(it)
                } catch (_: Exception) { null }
            }
            val count = parts.find { it.startsWith("COUNT=") }?.substringAfter("=")?.toIntOrNull()
            val byDay = parts.find { it.startsWith("BYDAY=") }?.substringAfter("=")

            val actualEndDate = when {
                until != null && until.isBefore(endDate) -> until
                else -> endDate
            }

            when (freq) {
                "HOURLY" -> generateCustomHourlyInstancesWithCount(baseActivity, baseDate, startDate, actualEndDate, interval, count, instances)
                "DAILY" -> generateCustomDailyInstancesWithCount(baseActivity, baseDate, startDate, actualEndDate, interval, count, instances)
                "WEEKLY" -> generateCustomWeeklyInstancesWithCount(baseActivity, baseDate, startDate, actualEndDate, interval, count, byDay, instances)
                "MONTHLY" -> generateCustomMonthlyInstancesWithCount(baseActivity, baseDate, startDate, actualEndDate, interval, count, instances)
                "YEARLY" -> generateCustomYearlyInstancesWithCount(baseActivity, baseDate, startDate, actualEndDate, interval, count, instances)
            }
        } catch (_: Exception) {
        }
    }

    private fun generateCustomHourlyInstancesWithCount(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        interval: Int,
        count: Int?,
        instances: MutableList<AgendaActivity>
    ) {
        val baseTime = baseActivity.startTime ?: LocalTime.of(0, 0)
        var currentDateTime = baseDate.atTime(baseTime).plusHours(interval.toLong())
        var occurrenceCount = 1 // Base activity counts as the first occurrence

        while (!currentDateTime.toLocalDate().isAfter(endDate) && (count == null || occurrenceCount < count)) {
            val currentDate = currentDateTime.toLocalDate()
            val currentTime = currentDateTime.toLocalTime()
            occurrenceCount++

            val instanceId = "${baseActivity.id}_${currentDate}_${currentTime.format(DateTimeFormatter.ofPattern("HH:mm"))}"
            if (!currentDate.isBefore(startDate) &&
                !baseActivity.excludedInstances.contains(instanceId) &&
                !baseActivity.excludedDates.contains(currentDate.toString())
            ) {
                instances.add(createRecurringInstanceWithTime(baseActivity, currentDate, currentTime))
            }
            currentDateTime = currentDateTime.plusHours(interval.toLong())
        }
    }

    private fun generateCustomDailyInstancesWithCount(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        interval: Int,
        count: Int?,
        instances: MutableList<AgendaActivity>
    ) {
        var currentDate = baseDate.plusDays(interval.toLong())
        var occurrenceCount = 1 // Base activity counts as the first occurrence
        while (!currentDate.isAfter(endDate) && (count == null || occurrenceCount < count)) {
            occurrenceCount++
            if (!currentDate.isBefore(startDate) && !baseActivity.excludedDates.contains(currentDate.toString())) {
                instances.add(createRecurringInstance(baseActivity, currentDate))
            }
            currentDate = currentDate.plusDays(interval.toLong())
        }
    }

    private fun generateCustomWeeklyInstancesWithCount(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        interval: Int,
        count: Int?,
        byDay: String?,
        instances: MutableList<AgendaActivity>
    ) {
        if (byDay.isNullOrEmpty()) {
            var currentDate = baseDate.plusWeeks(interval.toLong())
            var occurrenceCount = 1 // Base activity counts as the first occurrence
            while (!currentDate.isAfter(endDate) && (count == null || occurrenceCount < count)) {
                occurrenceCount++
                if (!currentDate.isBefore(startDate) && !baseActivity.excludedDates.contains(currentDate.toString())) {
                    instances.add(createRecurringInstance(baseActivity, currentDate))
                }
                currentDate = currentDate.plusWeeks(interval.toLong())
            }
            return
        }

        val targetDays = byDay.split(",").mapNotNull { day ->
            when (day.trim()) {
                "SU" -> 7
                "MO" -> 1
                "TU" -> 2
                "WE" -> 3
                "TH" -> 4
                "FR" -> 5
                "SA" -> 6
                else -> null
            }
        }.sorted()

        if (targetDays.isEmpty()) return
        var occurrenceCount = 1 // Base activity counts as the first occurrence
        var currentWeekStart = baseDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        while (!currentWeekStart.isAfter(endDate) && (count == null || occurrenceCount < count)) {
            for (targetDay in targetDays) {
                val targetDate = currentWeekStart.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(targetDay)))
                if (!targetDate.isAfter(baseDate)) continue
                if (targetDate.isAfter(endDate) || (count != null && occurrenceCount >= count)) break
                occurrenceCount++
                if (!targetDate.isBefore(startDate) && !baseActivity.excludedDates.contains(targetDate.toString())) {
                    instances.add(createRecurringInstance(baseActivity, targetDate))
                }
            }
            currentWeekStart = currentWeekStart.plusWeeks(interval.toLong())
        }
    }

    private fun generateCustomMonthlyInstancesWithCount(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        interval: Int,
        count: Int?,
        instances: MutableList<AgendaActivity>
    ) {
        var step = 1L
        var currentDate = baseDate.plusMonths(interval.toLong())
        var occurrenceCount = 1 // Base activity counts as the first occurrence
        while (!currentDate.isAfter(endDate) && (count == null || occurrenceCount < count)) {
            occurrenceCount++
            val targetDay = minOf(baseDate.dayOfMonth, currentDate.lengthOfMonth())
            val adjustedDate = currentDate.withDayOfMonth(targetDay)
            if (!adjustedDate.isBefore(startDate) && !adjustedDate.isAfter(endDate) &&
                !baseActivity.excludedDates.contains(adjustedDate.toString())
            ) {
                instances.add(createRecurringInstance(baseActivity, adjustedDate))
            }
            step++
            currentDate = baseDate.plusMonths(step * interval.toLong())
        }
    }

    private fun generateCustomYearlyInstancesWithCount(
        baseActivity: AgendaActivity,
        baseDate: LocalDate,
        startDate: LocalDate,
        endDate: LocalDate,
        interval: Int,
        count: Int?,
        instances: MutableList<AgendaActivity>
    ) {
        var currentDate = baseDate.plusYears(interval.toLong())
        var occurrenceCount = 1 // Base activity counts as the first occurrence
        while (!currentDate.isAfter(endDate) && (count == null || occurrenceCount < count)) {
            occurrenceCount++
            val targetDay = minOf(baseDate.dayOfMonth, currentDate.lengthOfMonth())
            val adjustedDate = currentDate.withDayOfMonth(targetDay)
            if (!adjustedDate.isBefore(startDate) && !adjustedDate.isAfter(endDate) &&
                !baseActivity.excludedDates.contains(adjustedDate.toString())
            ) {
                instances.add(createRecurringInstance(baseActivity, adjustedDate))
            }
            currentDate = currentDate.plusYears(interval.toLong())
        }
    }

    private fun createRecurringInstanceWithTime(baseActivity: AgendaActivity, date: LocalDate, time: LocalTime): AgendaActivity {
        return baseActivity.copy(
            id = "${baseActivity.id}_${date}_${time.format(DateTimeFormatter.ofPattern("HH:mm"))}",
            date = date.toString(),
            startTime = time
        )
    }

    private fun createRecurringInstance(baseActivity: AgendaActivity, date: LocalDate): AgendaActivity {
        return baseActivity.copy(
            id = "${baseActivity.id}_$date",
            date = date.toString()
        )
    }

    private fun parseIntervalFromRule(rule: String): Int {
        return try {
            val intervalMatch = Regex("INTERVAL=(\\d+)").find(rule)
            intervalMatch?.groupValues?.get(1)?.toInt() ?: 1
        } catch (_: Exception) {
            1
        }
    }

    fun isRecurring(activity: AgendaActivity): Boolean {
        val rule = activity.recurrenceRule ?: return false
        return rule.isNotEmpty() && rule != "NONE"
    }

    fun isHourly(activity: AgendaActivity): Boolean {
        val rule = activity.recurrenceRule ?: return false
        return rule == "HOURLY" || rule.startsWith("FREQ=HOURLY")
    }

    fun getNextOccurrence(baseActivity: AgendaActivity, afterDate: LocalDate): LocalDate? {
        val futureRangeEnd = afterDate.plusYears(1)
        val instances = generateRecurringInstances(baseActivity, afterDate.plusDays(1), futureRangeEnd)
        return instances
            .mapNotNull { try { LocalDate.parse(it.date) } catch (_: Exception) { null } }
            .filter { it.isAfter(afterDate) }
            .minOrNull()
    }
}
