// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AgendaRecurrenceServiceTest {

    private val service = AgendaRecurrenceService()

    private fun baseTask(
        id: String = "task-1",
        title: String = "Take medicine",
        date: String = "2026-12-07",
        startTime: LocalTime? = LocalTime.of(9, 0),
        rule: String? = null,
        type: AgendaActivityType = AgendaActivityType.TASK,
        excludedDates: List<String> = emptyList(),
        excludedInstances: List<String> = emptyList(),
    ) = AgendaActivity(
        id = id,
        title = title,
        date = date,
        startTime = startTime,
        isAllDay = startTime == null,
        activityType = type,
        recurrenceRule = rule,
        excludedDates = excludedDates,
        excludedInstances = excludedInstances
    )

    @Test
    fun simpleHourlyGeneratesMultipleInstancesOnSameDayAndHonorsExcludedInstancesOnly() {
        val hourly = baseTask(
            id = "h1",
            date = "2026-12-07",
            startTime = LocalTime.of(8, 0),
            rule = "HOURLY",
            excludedInstances = listOf("h1_2026-12-07_10:00")
        )

        val instances = service.generateRecurringInstances(
            hourly,
            LocalDate.of(2026, 12, 7),
            LocalDate.of(2026, 12, 7)
        )

        val times = instances.mapNotNull { it.startTime?.hour }
        assertTrue(8 in times)
        assertTrue(9 in times)
        assertFalse("Completed 10:00 hour must be excluded", 10 in times)
        assertTrue("Later hour 11:00 on same day must remain active", 11 in times)
        assertTrue(23 in times)
    }

    @Test
    fun customHourlyRespectsIntervalAndCountIncludingBaseOccurrence() {
        val hourly = baseTask(
            id = "h2",
            date = "2026-12-07",
            startTime = LocalTime.of(8, 0),
            rule = "FREQ=HOURLY;INTERVAL=4;COUNT=3"
        )

        val instances = service.generateRecurringInstances(
            hourly,
            LocalDate.of(2026, 12, 7),
            LocalDate.of(2026, 12, 9)
        )

        // Base (08:00) + 12:00 + 16:00 = 3 total occurrences
        assertEquals(listOf(LocalTime.of(8, 0), LocalTime.of(12, 0), LocalTime.of(16, 0)), instances.map { it.startTime })
    }

    @Test
    fun dailyWithCountAndBrazilianUntilDateWorksAccurately() {
        val countTask = baseTask(
            id = "d1",
            date = "2026-12-07",
            rule = "FREQ=DAILY;INTERVAL=2;COUNT=3"
        )
        val countDates = service.generateRecurringInstances(
            countTask,
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 20)
        ).map { it.date }
        assertEquals(listOf("2026-12-07", "2026-12-09", "2026-12-11"), countDates)

        val untilTask = baseTask(
            id = "d2",
            date = "2026-12-07",
            rule = "FREQ=DAILY;INTERVAL=1;UNTIL=09/12/2026"
        )
        val untilDates = service.generateRecurringInstances(
            untilTask,
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 20)
        ).map { it.date }
        assertEquals(listOf("2026-12-07", "2026-12-08", "2026-12-09"), untilDates)
    }

    @Test
    fun weeklyWithByDayGeneratesOnlyRequestedWeekdays() {
        val task = baseTask(
            id = "w1",
            date = "2026-12-07", // Monday
            rule = "FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,WE,FR"
        )

        val dates = service.generateRecurringInstances(
            task,
            LocalDate.of(2026, 12, 7),
            LocalDate.of(2026, 12, 13)
        ).map { it.date }

        assertEquals(listOf("2026-12-07", "2026-12-09", "2026-12-11"), dates)
    }

    @Test
    fun monthlyAndYearlyClampEndOfMonthDaysSafely() {
        val monthly = baseTask(
            id = "m1",
            date = "2026-01-31",
            rule = "MONTHLY"
        )
        val monthlyDates = service.generateRecurringInstances(
            monthly,
            LocalDate.of(2026, 2, 1),
            LocalDate.of(2026, 4, 30)
        ).map { it.date }
        assertEquals(listOf("2026-02-28", "2026-03-31", "2026-04-30"), monthlyDates)

        val yearly = baseTask(
            id = "y1",
            date = "2024-02-29",
            rule = "YEARLY"
        )
        val yearlyDates = service.generateRecurringInstances(
            yearly,
            LocalDate.of(2025, 1, 1),
            LocalDate.of(2025, 12, 31)
        ).map { it.date }
        assertEquals(listOf("2025-02-28"), yearlyDates)
    }

    @Test
    fun birthdayRepeatsAnnuallyAndRespectsExcludedDate() {
        val birthday = baseTask(
            id = "b1",
            date = "2025-12-08",
            startTime = null,
            rule = null,
            type = AgendaActivityType.BIRTHDAY,
            excludedDates = listOf("2026-12-08")
        )

        val hiddenIn2026 = service.getActivitiesForDate(LocalDate.of(2026, 12, 8), listOf(birthday))
        assertTrue(hiddenIn2026.isEmpty())

        val shownIn2027 = service.getActivitiesForDate(LocalDate.of(2027, 12, 8), listOf(birthday))
        assertEquals(1, shownIn2027.size)
        assertEquals("b1_2027-12-08", shownIn2027[0].id)
    }
}
