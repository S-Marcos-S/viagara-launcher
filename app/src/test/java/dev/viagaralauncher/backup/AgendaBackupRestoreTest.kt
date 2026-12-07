// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.backup

import dev.viagaralauncher.agenda.AgendaActivity
import dev.viagaralauncher.agenda.AgendaActivityType
import dev.viagaralauncher.agenda.AgendaNotificationSettings
import dev.viagaralauncher.agenda.AgendaNotificationType
import dev.viagaralauncher.agenda.AgendaRepository
import dev.viagaralauncher.agenda.AgendaVisibilityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class AgendaBackupRestoreTest {

    @Test
    fun agendaBackupRoundTripPreservesRecurringRulesExclusionsNotificationsVisibilityAndSettings() {
        val recurringTask = AgendaActivity(
            id = "rec-1",
            title = "Reunião Semanal",
            description = "Alinhamento de equipe",
            date = "2026-12-01",
            startTime = LocalTime.of(10, 30),
            endTime = LocalTime.of(11, 30),
            isAllDay = false,
            location = "Sala 2",
            categoryColor = "3",
            activityType = AgendaActivityType.EVENT,
            recurrenceRule = "FREQ=WEEKLY;INTERVAL=1;BYDAY=TU,TH",
            notificationSettings = AgendaNotificationSettings(
                isEnabled = true,
                notificationTime = null,
                notificationType = AgendaNotificationType.CUSTOM,
                customMinutesBefore = 25
            ),
            isCompleted = false,
            visibility = AgendaVisibilityLevel.HIGH,
            showInCalendar = true,
            excludedDates = listOf("2026-12-03"),
            excludedInstances = listOf("rec-1_2026-12-03_10:30"),
            rollover = false,
            lastModified = 123456L
        )
        val completedInstance = recurringTask.copy(
            id = "rec-1_2026-12-03",
            date = "2026-12-03",
            isCompleted = true,
            showInCalendar = false,
            lastModified = 123999L
        )
        val settings = AgendaRepository.AgendaSettingsSnapshot(
            hideRecurring = true,
            showSaints = false,
            showHolidays = true,
            showCompletedInline = false
        )

        val exported = AgendaRepository.buildExportJson(
            active = listOf(recurringTask),
            completed = listOf(completedInstance),
            deletedIds = setOf("old-1"),
            deletedTimestamps = mapOf("old-1" to 9999L),
            settings = settings
        )

        val restored = AgendaRepository.parseAgendaBackupSnapshot(exported)
        assertNotNull(restored)
        val snapshot = restored!!

        assertEquals(1, snapshot.active.size)
        val rAct = snapshot.active[0]
        assertEquals("rec-1", rAct.id)
        assertEquals("FREQ=WEEKLY;INTERVAL=1;BYDAY=TU,TH", rAct.recurrenceRule)
        assertEquals(listOf("2026-12-03"), rAct.excludedDates)
        assertEquals(listOf("rec-1_2026-12-03_10:30"), rAct.excludedInstances)
        assertEquals(AgendaVisibilityLevel.HIGH, rAct.visibility)
        assertTrue(rAct.notificationSettings.isEnabled)
        assertEquals(AgendaNotificationType.CUSTOM, rAct.notificationSettings.notificationType)
        assertEquals(25, rAct.notificationSettings.customMinutesBefore)
        assertEquals(LocalTime.of(10, 30), rAct.startTime)

        assertEquals(1, snapshot.completed.size)
        assertEquals("rec-1_2026-12-03", snapshot.completed[0].id)
        assertTrue(snapshot.completed[0].isCompleted)

        assertEquals(setOf("old-1"), snapshot.deletedIds)
        assertEquals(mapOf("old-1" to 9999L), snapshot.deletedTimestamps)

        assertNotNull(snapshot.settings)
        assertTrue(snapshot.settings!!.hideRecurring)
        assertFalse(snapshot.settings!!.showSaints)
        assertTrue(snapshot.settings!!.showHolidays)
        assertFalse(snapshot.settings!!.showCompletedInline)
    }

    @Test
    fun pruneSelectsOldestViagaraBackupsRegardlessOfCursorOrderAndSkipsJsonFiles() {
        val candidates = listOf(
            // Deliberately unsorted / oldest first, plus external .json export
            BackupManager.PruneCandidate("1", "viagara_autobackup_20261201.viagarabackup", 100L, true),
            BackupManager.PruneCandidate("2", "TBCalendar_Sync_Data.json", 50L, false),
            BackupManager.PruneCandidate("3", "viagara_backup_20261205.viagarabackup", 300L, true),
            BackupManager.PruneCandidate("4", "viagara_autobackup_20261207.viagarabackup", 500L, true),
            BackupManager.PruneCandidate("5", "viagara_autobackup_20261203.viagarabackup", 200L, true)
        )

        val toDelete = BackupManager.selectPruneIds(
            candidates = candidates,
            maxKeep = 2,
            protectedId = "4"
        )

        // Newest 2 archives are id="4" (500) and id="3" (300); oldest 2 ("5" @ 200, "1" @ 100) are pruned.
        // External JSON id="2" is never touched.
        assertEquals(listOf("5", "1"), toDelete)
    }
}
