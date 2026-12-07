// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AgendaSearchServiceTest {

    private val searchService = AgendaSearchService()
    private val today = LocalDate.of(2026, 6, 1)

    @Test
    fun matchesHolidayWithoutAccentsOrCedilla() {
        val holidays = listOf(
            AgendaHolidayInfo(
                name = "Paixão de Cristo",
                date = "2026-04-03",
                type = AgendaHolidayType.NATIONAL,
                summary = "Sexta-feira Santa"
            ),
            AgendaHolidayInfo(
                name = "Dia Nacional de Zumbi e da Consciência Negra",
                date = "2026-11-20",
                type = AgendaHolidayType.NATIONAL
            )
        )

        val passionResults = searchService.search(
            query = "paixao de cristo",
            activeActivities = emptyList(),
            completedActivities = emptyList(),
            calendarInfos = holidays,
            today = today
        )
        assertTrue(passionResults.any { it.title == "Paixão de Cristo" })

        val conscienciaResults = searchService.search(
            query = "consciencia",
            activeActivities = emptyList(),
            completedActivities = emptyList(),
            calendarInfos = holidays,
            today = today
        )
        assertTrue(conscienciaResults.any { it.title == "Dia Nacional de Zumbi e da Consciência Negra" })
    }

    @Test
    fun matchesGrammarMistakesAndTypoVariations() {
        val activities = listOf(
            AgendaActivity(
                id = "a1",
                title = "Consulta Médica",
                description = "Revisão de rotina no consultório",
                date = "2026-09-15",
                activityType = AgendaActivityType.EVENT
            ),
            AgendaActivity(
                id = "a2",
                title = "Aniversário do João",
                date = "2025-04-10",
                activityType = AgendaActivityType.BIRTHDAY
            )
        )

        val typoMedical = searchService.search(
            query = "conslta medika",
            activeActivities = activities,
            completedActivities = emptyList(),
            calendarInfos = emptyList(),
            today = today
        )
        assertTrue(typoMedical.any { it.title == "Consulta Médica" })

        val phoneticBirthday = searchService.search(
            query = "aniverssario joao",
            activeActivities = activities,
            completedActivities = emptyList(),
            calendarInfos = emptyList(),
            today = today
        )
        assertTrue(phoneticBirthday.any { it.title == "Aniversário do João" })
    }

    @Test
    fun searchesAcrossAllDatesBeyondWindowAndCompletedItems() {
        val farFuture = AgendaActivity(
            id = "far1",
            title = "Viagem Anual",
            date = "2027-03-20",
            activityType = AgendaActivityType.EVENT
        )
        val completed = AgendaActivity(
            id = "comp1",
            title = "PagamentoIPTU",
            date = "2026-02-10",
            isCompleted = true,
            showInCalendar = false,
            activityType = AgendaActivityType.TASK
        )

        val resFar = searchService.search(
            query = "viagem",
            activeActivities = listOf(farFuture),
            completedActivities = listOf(completed),
            calendarInfos = emptyList(),
            today = today
        )
        assertEquals(1, resFar.size)
        assertEquals(LocalDate.of(2027, 3, 20), resFar[0].sortDate)

        val resComp = searchService.search(
            query = "iptu",
            activeActivities = listOf(farFuture),
            completedActivities = listOf(completed),
            calendarInfos = emptyList(),
            today = today
        )
        assertEquals(1, resComp.size)
        val compItem = resComp[0] as AgendaSearchService.ResultItem.ActivityResult
        assertTrue(compItem.activity.isCompleted)
    }

    @Test
    fun searchesByDateIncludingRecurringOccurrences() {
        val daily = AgendaActivity(
            id = "daily-1",
            title = "Estudar Inglês",
            date = "2026-05-01",
            startTime = LocalTime.of(19, 0),
            isAllDay = false,
            recurrenceRule = "DAILY",
            activityType = AgendaActivityType.TASK
        )
        val commemorative = AgendaHolidayInfo(
            name = "Dia dos Namorados",
            date = "2026-06-12",
            type = AgendaHolidayType.COMMEMORATIVE
        )

        val byDate = searchService.search(
            query = "12/06",
            activeActivities = listOf(daily),
            completedActivities = emptyList(),
            calendarInfos = listOf(commemorative),
            today = today
        )
        assertEquals(2, byDate.size)
        val actResult = byDate.filterIsInstance<AgendaSearchService.ResultItem.ActivityResult>().first()
        assertEquals("daily-1_2026-06-12", actResult.activity.id)
    }

    @Test
    fun recurringSearchResolvesNextNonExcludedUpcomingOccurrence() {
        val daily = AgendaActivity(
            id = "daily-2",
            title = "Tomar Vitamina",
            date = "2026-05-01",
            startTime = LocalTime.of(8, 0),
            isAllDay = false,
            recurrenceRule = "DAILY",
            excludedDates = listOf("2026-06-01"),
            activityType = AgendaActivityType.TASK
        )

        val results = searchService.search(
            query = "vitamina",
            activeActivities = listOf(daily),
            completedActivities = emptyList(),
            calendarInfos = emptyList(),
            today = today
        )
        assertEquals(1, results.size)
        val result = results[0] as AgendaSearchService.ResultItem.ActivityResult
        assertEquals("daily-2_2026-06-02", result.activity.id)
        assertEquals(LocalDate.of(2026, 6, 2), result.displayDate)
    }
}
