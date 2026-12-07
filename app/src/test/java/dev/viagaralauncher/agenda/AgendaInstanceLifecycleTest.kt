// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AgendaInstanceLifecycleTest {

    private val recurrenceService = AgendaRecurrenceService()

    @Test
    fun completingDailyInstanceMarksOnlySelectedDateAndKeepsOtherDaysActive() {
        val baseSeries = AgendaActivity(
            id = "daily-1",
            title = "Daily Reading",
            date = "2026-12-07",
            startTime = LocalTime.of(8, 0),
            isAllDay = false,
            activityType = AgendaActivityType.TASK,
            recurrenceRule = "DAILY"
        )

        val plan = AgendaRepository.computeCompletionPlan(
            curActive = listOf(baseSeries),
            curComp = emptyList(),
            activityId = "daily-1_2026-12-08",
            now = 5000L
        )

        assertNotNull(plan)
        val result = plan!!
        assertEquals(1, result.active.size)
        assertEquals(listOf("2026-12-08"), result.active[0].excludedDates)
        assertEquals(1, result.completed.size)
        assertEquals("daily-1_2026-12-08", result.completed[0].id)
        assertTrue(result.completed[0].isCompleted)

        // Verify Dec 7 and Dec 9 still appear while Dec 8 is hidden from active occurrences
        val dec7 = recurrenceService.getActivitiesForDate(LocalDate.of(2026, 12, 7), result.active)
        val dec8 = recurrenceService.getActivitiesForDate(LocalDate.of(2026, 12, 8), result.active)
        val dec9 = recurrenceService.getActivitiesForDate(LocalDate.of(2026, 12, 9), result.active)
        assertEquals(1, dec7.size)
        assertTrue(dec8.isEmpty())
        assertEquals(1, dec9.size)
    }

    @Test
    fun completingHourlyInstanceExcludesOnlyThatHourWithoutHidingSiblingHours() {
        val baseHourly = AgendaActivity(
            id = "hourly-1",
            title = "Hydrate",
            date = "2026-12-07",
            startTime = LocalTime.of(8, 0),
            isAllDay = false,
            activityType = AgendaActivityType.TASK,
            recurrenceRule = "HOURLY"
        )

        val plan = AgendaRepository.computeCompletionPlan(
            curActive = listOf(baseHourly),
            curComp = emptyList(),
            activityId = "hourly-1_2026-12-08_10:00",
            now = 6000L
        )!!

        assertTrue("Hourly completion must NOT exclude entire date", plan.active[0].excludedDates.isEmpty())
        assertEquals(listOf("hourly-1_2026-12-08_10:00"), plan.active[0].excludedInstances)
        assertEquals("hourly-1_2026-12-08_10:00", plan.completed[0].id)

        val dec8 = recurrenceService.getActivitiesForDate(LocalDate.of(2026, 12, 8), plan.active)
        val hours = dec8.mapNotNull { it.startTime?.hour }
        assertFalse(10 in hours)
        assertTrue(9 in hours)
        assertTrue(11 in hours)
    }

    @Test
    fun completingBaseOccurrenceOfRecurringTaskConvertsToSingleInstanceExclusion() {
        val baseWeekly = AgendaActivity(
            id = "weekly-1",
            title = "Team Sync",
            date = "2026-12-07",
            startTime = LocalTime.of(10, 0),
            isAllDay = false,
            activityType = AgendaActivityType.TASK,
            recurrenceRule = "WEEKLY"
        )

        val plan = AgendaRepository.computeCompletionPlan(
            curActive = listOf(baseWeekly),
            curComp = emptyList(),
            activityId = "weekly-1",
            now = 7000L
        )!!

        assertEquals(1, plan.active.size)
        assertEquals(listOf("2026-12-07"), plan.active[0].excludedDates)
        assertEquals("weekly-1_2026-12-07", plan.completed[0].id)
    }

    @Test
    fun revertingDailyAndHourlyCompletedInstancesRestoresOnlyThoseOccurrences() {
        val activeHourly = AgendaActivity(
            id = "hourly-1",
            title = "Hydrate",
            date = "2026-12-07",
            startTime = LocalTime.of(8, 0),
            isAllDay = false,
            activityType = AgendaActivityType.TASK,
            recurrenceRule = "HOURLY",
            excludedInstances = listOf("hourly-1_2026-12-08_10:00", "hourly-1_2026-12-08_11:00")
        )
        val completedTenAm = activeHourly.copy(
            id = "hourly-1_2026-12-08_10:00",
            date = "2026-12-08",
            startTime = LocalTime.of(10, 0),
            isCompleted = true,
            showInCalendar = false
        )

        val revertPlan = AgendaRepository.computeRevertPlan(
            curActive = listOf(activeHourly),
            curComp = listOf(completedTenAm),
            target = completedTenAm,
            now = 8000L
        )

        assertTrue(revertPlan.completed.isEmpty())
        assertEquals(listOf("hourly-1_2026-12-08_11:00"), revertPlan.active[0].excludedInstances)
    }

    @Test
    fun editingGeneratedRecurringInstanceUpdatesBaseSeriesInsteadOfDuplicating() {
        val baseSeries = AgendaActivity(
            id = "daily-edit",
            title = "Original Title",
            date = "2026-12-07",
            startTime = LocalTime.of(9, 0),
            isAllDay = false,
            activityType = AgendaActivityType.TASK,
            recurrenceRule = "DAILY",
            excludedDates = listOf("2026-12-08")
        )
        val editedOccurrence = baseSeries.copy(
            id = "daily-edit_2026-12-09",
            title = "Updated Title",
            date = "2026-12-09",
            visibility = AgendaVisibilityLevel.HIGH
        )

        val saved = AgendaRepository.resolveActivityForSave(
            curActive = listOf(baseSeries),
            curComp = emptyList(),
            candidate = editedOccurrence,
            now = 9000L
        )

        assertEquals(1, saved.active.size)
        assertEquals("daily-edit", saved.active[0].id)
        assertEquals("2026-12-07", saved.active[0].date)
        assertEquals("Updated Title", saved.active[0].title)
        assertEquals(AgendaVisibilityLevel.HIGH, saved.active[0].visibility)
        assertEquals(listOf("2026-12-08"), saved.active[0].excludedDates)
    }

    @Test
    fun deletingCompletedInstanceKeepsActiveSeriesWhileDeletingSeriesRemovesBoth() {
        val baseSeries = AgendaActivity(
            id = "s1",
            title = "Series",
            date = "2026-12-07",
            recurrenceRule = "DAILY",
            excludedDates = listOf("2026-12-08")
        )
        val completedChild = baseSeries.copy(
            id = "s1_2026-12-08",
            date = "2026-12-08",
            isCompleted = true,
            showInCalendar = false
        )

        val deleteSingleCompleted = AgendaRepository.computeDeletePlan(
            curActive = listOf(baseSeries),
            curComp = listOf(completedChild),
            curDeletedIds = emptySet(),
            curDeletedTs = emptyMap(),
            activityId = "s1_2026-12-08",
            now = 1000L
        )
        assertEquals(1, deleteSingleCompleted.active.size)
        assertTrue(deleteSingleCompleted.completed.isEmpty())
        assertNull("Should not cancel active series alarms", deleteSingleCompleted.wholeActivityToCancel)

        val deleteEntireSeries = AgendaRepository.computeDeletePlan(
            curActive = listOf(baseSeries),
            curComp = listOf(completedChild),
            curDeletedIds = emptySet(),
            curDeletedTs = emptyMap(),
            activityId = "s1",
            now = 2000L
        )
        assertTrue(deleteEntireSeries.active.isEmpty())
        assertTrue(deleteEntireSeries.completed.isEmpty())
        assertNotNull(deleteEntireSeries.wholeActivityToCancel)
    }

    @Test
    fun visibilityPolicyResolvesExpectedPresentationModes() {
        assertEquals(
            VisibilityPresentationMode.STANDARD_NOTIFICATION,
            AgendaVisibilityPolicy.resolvePresentationMode(AgendaVisibilityLevel.LOW, hasOverlayPermission = true)
        )
        assertEquals(
            VisibilityPresentationMode.OVERLAY_MEDIUM_BANNER,
            AgendaVisibilityPolicy.resolvePresentationMode(AgendaVisibilityLevel.MEDIUM, hasOverlayPermission = true)
        )
        assertEquals(
            VisibilityPresentationMode.STANDARD_NOTIFICATION,
            AgendaVisibilityPolicy.resolvePresentationMode(AgendaVisibilityLevel.MEDIUM, hasOverlayPermission = false)
        )
        assertEquals(
            VisibilityPresentationMode.HIGH_VISIBILITY_FULLSCREEN,
            AgendaVisibilityPolicy.resolvePresentationMode(AgendaVisibilityLevel.HIGH, hasOverlayPermission = false)
        )
    }
}
