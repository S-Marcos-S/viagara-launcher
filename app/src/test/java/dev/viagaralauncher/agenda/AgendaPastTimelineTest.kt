// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AgendaPastTimelineTest {

    @Test
    fun `includes all past non-recurring activities regardless of age and excludes today or future`() {
        val today = LocalDate.of(2026, 6, 15)
        val oldPast = AgendaActivity(
            id = "old_past",
            title = "Dentist",
            date = "2026-01-10",
            activityType = AgendaActivityType.EVENT
        )
        val yesterday = AgendaActivity(
            id = "yesterday",
            title = "Pay bill",
            date = "2026-06-14",
            activityType = AgendaActivityType.TASK
        )
        val todayAct = AgendaActivity(
            id = "today_act",
            title = "Standup",
            date = "2026-06-15",
            activityType = AgendaActivityType.EVENT
        )
        val futureAct = AgendaActivity(
            id = "future_act",
            title = "Flight",
            date = "2026-06-20",
            activityType = AgendaActivityType.EVENT
        )

        val result = collectPastAgendaOccurrences(
            rawActivities = listOf(oldPast, yesterday, todayAct, futureAct),
            completedActivities = emptyList(),
            today = today,
            lookbackDays = 30
        )

        val ids = result.map { it.id }.toSet()
        assertEquals(setOf("old_past", "yesterday"), ids)
    }

    @Test
    fun `respects showCompletedInline for past completed items and ignores today completed items`() {
        val today = LocalDate.of(2026, 6, 15)
        val completedPast = AgendaActivity(
            id = "comp_past",
            title = "Done yesterday",
            date = "2026-06-14",
            isCompleted = true,
            showInCalendar = false
        )
        val completedToday = AgendaActivity(
            id = "comp_today",
            title = "Done today",
            date = "2026-06-15",
            isCompleted = true,
            showInCalendar = false
        )

        val withCompleted = collectPastAgendaOccurrences(
            rawActivities = emptyList(),
            completedActivities = listOf(completedPast, completedToday),
            today = today,
            showCompletedInline = true
        )
        assertEquals(listOf("comp_past"), withCompleted.map { it.id })

        val withoutCompleted = collectPastAgendaOccurrences(
            rawActivities = emptyList(),
            completedActivities = listOf(completedPast, completedToday),
            today = today,
            showCompletedInline = false
        )
        assertTrue(withoutCompleted.isEmpty())
    }

    @Test
    fun `generates past recurring instances within lookback window and honors hideRecurring and exclusions`() {
        val today = LocalDate.of(2026, 6, 15)
        val daily = AgendaActivity(
            id = "daily_standup",
            title = "Daily",
            date = "2026-06-01",
            recurrenceRule = "DAILY",
            excludedDates = listOf("2026-06-13")
        )

        val shown = collectPastAgendaOccurrences(
            rawActivities = listOf(daily),
            completedActivities = emptyList(),
            today = today,
            lookbackDays = 5,
            hideRecurring = false
        )
        val dates = shown.map { it.date }.toSet()
        assertEquals(
            setOf("2026-06-10", "2026-06-11", "2026-06-12", "2026-06-14"),
            dates
        )
        assertFalse(dates.contains("2026-06-13"))
        assertFalse(dates.contains("2026-06-15"))

        val hidden = collectPastAgendaOccurrences(
            rawActivities = listOf(daily),
            completedActivities = emptyList(),
            today = today,
            lookbackDays = 5,
            hideRecurring = true
        )
        assertTrue(hidden.isEmpty())
    }

    @Test
    fun `includes past birthdays across year boundary within lookback window`() {
        val today = LocalDate.of(2026, 1, 10)
        val decBirthday = AgendaActivity(
            id = "bday_1",
            title = "Ana Birthday",
            date = "1995-12-28",
            activityType = AgendaActivityType.BIRTHDAY
        )

        val result = collectPastAgendaOccurrences(
            rawActivities = listOf(decBirthday),
            completedActivities = emptyList(),
            today = today,
            lookbackDays = 30
        )

        assertEquals(1, result.size)
        assertEquals("2025-12-28", result.first().date)
    }

    @Test
    fun `groups past activities newest date first and prioritizes pending items before completed`() {
        val today = LocalDate.of(2026, 6, 15)
        val older = AgendaActivity(
            id = "older",
            title = "Older Event",
            date = "2026-06-10",
            startTime = LocalTime.of(9, 0)
        )
        val yesterdayCompleted = AgendaActivity(
            id = "y_comp",
            title = "Completed",
            date = "2026-06-14",
            isCompleted = true,
            startTime = LocalTime.of(8, 0)
        )
        val yesterdayPending = AgendaActivity(
            id = "y_pend",
            title = "Pending",
            date = "2026-06-14",
            isCompleted = false,
            startTime = LocalTime.of(14, 0)
        )
        val todayIgnored = AgendaActivity(
            id = "today_ignored",
            title = "Today",
            date = "2026-06-15"
        )

        val grouped = groupPastAgendaActivitiesByDate(
            activities = listOf(older, yesterdayCompleted, yesterdayPending, todayIgnored),
            today = today
        )

        assertEquals(
            listOf(LocalDate.of(2026, 6, 14), LocalDate.of(2026, 6, 10)),
            grouped.keys.toList()
        )
        assertEquals(
            listOf("y_pend", "y_comp"),
            grouped[LocalDate.of(2026, 6, 14)]?.map { it.id }
        )
    }

    @Test
    fun `collects past holidays in descending date order within lookback window`() {
        val today = LocalDate.of(2026, 5, 10)
        val holidays = collectPastCalendarInfoByDate(today = today, lookbackDays = 30)

        assertTrue(holidays.containsKey(LocalDate.of(2026, 5, 1)))
        assertTrue(holidays.containsKey(LocalDate.of(2026, 4, 21)))
        val dates = holidays.keys.toList()
        assertEquals(dates.sortedDescending(), dates)
    }
}
