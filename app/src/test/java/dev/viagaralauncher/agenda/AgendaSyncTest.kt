// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class AgendaSyncTest {

    @Test
    fun nullBytesStringTrimmedCorrectly() {
        val corruptedContent = "\u0000\u0000\u0000   \u0000\u0000"
        val cleaned = corruptedContent.trim { it <= ' ' || it == '\u0000' }
        assertTrue(cleaned.isEmpty())
    }

    @Test
    fun validJsonTrimmedCorrectlyEvenWithNullPadding() {
        val json = "\u0000{\"backupVersion\":\"1.1\",\"activities\":[]}\u0000"
        val cleaned = json.trim { it <= ' ' || it == '\u0000' }
        assertEquals("{\"backupVersion\":\"1.1\",\"activities\":[]}", cleaned)
        assertTrue(cleaned.startsWith("{"))
    }

    @Test
    fun agendaActivityFromJsonHandlesExcludedDatesAndNullStringsSafely() {
        val json = JSONObject().apply {
            put("id", "test_id")
            put("title", "Test Title")
            put("description", "null")
            put("wikipediaLink", "https://pt.wikipedia.org/wiki/Test")
            put("date", "2026-10-29")
            put("excludedDates", JSONArray().apply {
                put("2026-10-30")
                put("")
                put("null")
            })
            put("excludedInstances", JSONArray().apply {
                put("instance_1")
            })
        }

        val activity = AgendaActivity.fromJson(json)
        assertNotNull(activity)
        assertEquals("test_id", activity.id)
        assertNull(activity.description)
        assertEquals("https://pt.wikipedia.org/wiki/Test", activity.wikipediaLink)
        assertEquals(1, activity.excludedDates.size)
        assertEquals("2026-10-30", activity.excludedDates[0])
        assertEquals(1, activity.excludedInstances.size)
        assertEquals("instance_1", activity.excludedInstances[0])
    }

    @Test
    fun mergeMovesActiveToCompletedWhenCompletedRemotely() {
        val localActive = AgendaActivity(
            id = "task-1",
            title = "Pay bills",
            date = "2026-12-07",
            rollover = true,
            lastModified = 1000L
        )
        val remoteCompleted = localActive.copy(
            isCompleted = true,
            showInCalendar = false,
            rollover = false,
            lastModified = 2000L
        )

        val result = AgendaRepository.mergeAgendaStates(
            curActive = listOf(localActive),
            curComp = emptyList(),
            curDeletedIds = emptySet(),
            curDeletedTimestamps = emptyMap(),
            parsedActive = emptyList(),
            parsedComp = listOf(AgendaRepository.ParsedSyncActivity(remoteCompleted, hasRolloverKey = false)),
            parsedDeletedIds = emptySet(),
            now = 3000L
        )

        assertTrue(result.active.isEmpty())
        assertEquals(1, result.completed.size)
        assertEquals("task-1", result.completed[0].id)
        assertTrue(result.completed[0].rollover)
        assertEquals(1, result.newlyCompleted.size)
    }

    @Test
    fun mergeDoesNotResurrectLocallyDeletedActivityWithOlderTimestamp() {
        val staleRemote = AgendaActivity(
            id = "deleted-1",
            title = "Old Task",
            date = "2026-12-07",
            lastModified = 1000L
        )

        val result = AgendaRepository.mergeAgendaStates(
            curActive = emptyList(),
            curComp = emptyList(),
            curDeletedIds = setOf("deleted-1"),
            curDeletedTimestamps = mapOf("deleted-1" to 2000L),
            parsedActive = listOf(AgendaRepository.ParsedSyncActivity(staleRemote, hasRolloverKey = false)),
            parsedComp = emptyList(),
            parsedDeletedIds = emptySet(),
            now = 3000L
        )

        assertTrue(result.active.isEmpty())
        assertTrue("deleted-1" in result.deletedIds)
    }

    @Test
    fun mergePreservesLocalRolloverWhenMissingFromRemoteJson() {
        val localActive = AgendaActivity(
            id = "task-2",
            title = "Rollover task",
            date = "2026-12-07",
            rollover = true,
            lastModified = 1000L
        )
        val remoteUpdated = localActive.copy(
            title = "Rollover task edited",
            rollover = false,
            lastModified = 2000L
        )

        val result = AgendaRepository.mergeAgendaStates(
            curActive = listOf(localActive),
            curComp = emptyList(),
            curDeletedIds = emptySet(),
            curDeletedTimestamps = emptyMap(),
            parsedActive = listOf(AgendaRepository.ParsedSyncActivity(remoteUpdated, hasRolloverKey = false)),
            parsedComp = emptyList(),
            parsedDeletedIds = emptySet(),
            now = 3000L
        )

        assertEquals(1, result.active.size)
        assertEquals("Rollover task edited", result.active[0].title)
        assertTrue(result.active[0].rollover)
    }

    @Test
    fun normalizeCategoryColorSupportsEightDigitHex() {
        assertEquals("2", AgendaRepository.normalizeCategoryColor("#FF2196F3"))
        assertEquals("3", AgendaRepository.normalizeCategoryColor("#FFFFC107"))
        assertEquals("4", AgendaRepository.normalizeCategoryColor("#FFF44336"))
        assertEquals("1", AgendaRepository.normalizeCategoryColor("#FFFFFFFF"))
        assertEquals("3", AgendaRepository.normalizeCategoryColor("3"))
    }

    @Test
    fun saintsJsonParsesEntriesByMonthDay() {
        val sampleJson = """
            [
              {
                "name": "São Sebastião",
                "date": "01-20",
                "summary": "Soldado romano e mártir.",
                "wikipediaLink": "https://pt.wikipedia.org/wiki/S%C3%A3o_Sebasti%C3%A3o"
              }
            ]
        """.trimIndent()

        val parsed = AgendaCalendarInfoRepository.parseSaintsJson(sampleJson)
        val saints = parsed["01-20"].orEmpty()
        assertEquals(1, saints.size)
        assertEquals("São Sebastião", saints[0].name)
        assertEquals(AgendaHolidayType.SAINT, saints[0].type)
        assertEquals("Soldado romano e mártir.", saints[0].summary)
    }

    @Test
    fun nationalHolidaysCalculateEasterMovableDates() {
        val holidays2026 = AgendaCalendarInfoRepository.getNationalHolidays(2026)
        // Easter 2026 is April 5 -> Good Friday is 2026-04-03, Corpus Christi is 2026-06-04
        assertTrue(holidays2026.any { it.name == "Paixão de Cristo" && it.date == "2026-04-03" })
        assertTrue(holidays2026.any { it.name == "Corpus Christi" && it.date == "2026-06-04" })
    }

    @Test
    fun recurrenceServiceProjectsBirthdaysAnnuallyAndSortsByPriority() {
        val service = AgendaRecurrenceService()
        val birthday = AgendaActivity(
            id = "bday-1",
            title = "Maria",
            date = "1995-12-07",
            activityType = AgendaActivityType.BIRTHDAY
        )
        val lowPriority = AgendaActivity(
            id = "task-low",
            title = "Low",
            date = "2026-12-07",
            startTime = LocalTime.of(10, 0),
            isAllDay = false,
            categoryColor = "1",
            activityType = AgendaActivityType.TASK
        )
        val highPriority = AgendaActivity(
            id = "task-high",
            title = "High",
            date = "2026-12-07",
            startTime = LocalTime.of(10, 0),
            isAllDay = false,
            categoryColor = "4",
            activityType = AgendaActivityType.TASK
        )
        val note = AgendaActivity(
            id = "note-1",
            title = "Note",
            date = "2026-12-07",
            activityType = AgendaActivityType.NOTE
        )

        val result = service.getActivitiesForDate(
            targetDate = LocalDate.of(2026, 12, 7),
            allActivities = listOf(lowPriority, highPriority, birthday, note),
            includeNotes = false
        )

        assertEquals(3, result.size)
        assertEquals("task-high", result[0].id)
        assertEquals("task-low", result[1].id)
        assertEquals("bday-1_2026-12-07", result[2].id)
    }

    @Test
    fun checklistHelperDetectsAndTogglesItems() {
        val desc = "[ ] Buy milk\n[x] Call mom\nPlain note"
        assertTrue(AgendaChecklistHelper.hasChecklistItems(desc))
        assertTrue(AgendaChecklistHelper.hasUncheckedChecklistItems(desc))

        val toggled = AgendaChecklistHelper.toggleLine(desc, 0)
        assertFalse(AgendaChecklistHelper.hasUncheckedChecklistItems(toggled))
        assertTrue(toggled.startsWith("[x] Buy milk"))
    }

    @Test
    fun splitInstanceIdPreservesUnderscoresInBaseId() {
        val parsed = AgendaRepository.splitInstanceId("ai_task_123_2026-12-07")
        assertNotNull(parsed)
        assertEquals("ai_task_123", parsed!!.first)
        assertEquals("2026-12-07", parsed.second)

        val hourlyParsed = AgendaRepository.splitInstanceId("base_1_2026-12-07_09:00")
        assertNotNull(hourlyParsed)
        assertEquals("base_1", hourlyParsed!!.first)
        assertEquals("2026-12-07", hourlyParsed.second)

        assertNull(AgendaRepository.splitInstanceId("ai_task_123"))
    }
}
