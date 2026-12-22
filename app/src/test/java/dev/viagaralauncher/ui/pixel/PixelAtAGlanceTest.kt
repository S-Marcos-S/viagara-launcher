// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import dev.viagaralauncher.agenda.AgendaActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class PixelAtAGlanceTest {

    @Test
    fun `playing media appears first followed by today's upcoming events`() {
        val events = listOf(
            AgendaActivity(
                id = "e1",
                title = "Standup",
                date = "2026-12-22",
                startTime = LocalTime.of(10, 0),
                isAllDay = false,
            ),
            AgendaActivity(
                id = "e2",
                title = "Lunch",
                date = "2026-12-22",
                startTime = LocalTime.of(12, 30),
                isAllDay = false,
            ),
            AgendaActivity(
                id = "done",
                title = "Completed task",
                date = "2026-12-22",
                startTime = LocalTime.of(11, 0),
                isAllDay = false,
                isCompleted = true,
            ),
        )

        val pages = buildAtAGlancePages(
            todayEvents = events,
            currentTime = LocalTime.of(9, 30),
            nowPlayingTitle = "Time",
            nowPlayingArtist = "Pink Floyd",
            nowPlayingIsPlaying = true,
            nowPlayingEnabled = true,
        )

        assertEquals(3, pages.size)
        assertEquals(AtAGlancePage.Media("Time", "Pink Floyd", isPlaying = true), pages[0])
        assertEquals(AtAGlancePage.Event("e1", "Standup", "10:00", isAllDay = false), pages[1])
        assertEquals(AtAGlancePage.Event("e2", "Lunch", "12:30", isAllDay = false), pages[2])
    }

    @Test
    fun `paused media appears after agenda events and keeps structural equality across ticks`() {
        val event = AgendaActivity(
            id = "e1",
            title = "Gym",
            date = "2026-12-22",
            startTime = LocalTime.of(18, 0),
            isAllDay = false,
        )

        val firstTick = buildAtAGlancePages(
            todayEvents = listOf(event),
            currentTime = LocalTime.of(15, 0),
            nowPlayingTitle = "Bohemian Rhapsody",
            nowPlayingArtist = "Queen",
            nowPlayingIsPlaying = false,
            nowPlayingEnabled = true,
        )
        val secondTick = buildAtAGlancePages(
            todayEvents = listOf(event),
            currentTime = LocalTime.of(15, 0),
            nowPlayingTitle = "Bohemian Rhapsody",
            nowPlayingArtist = "Queen",
            nowPlayingIsPlaying = false,
            nowPlayingEnabled = true,
        )

        assertEquals(2, firstTick.size)
        assertTrue(firstTick[0] is AtAGlancePage.Event)
        assertTrue(firstTick[1] is AtAGlancePage.Media)
        assertEquals(firstTick, secondTick)
    }

    @Test
    fun `returns idle card when no events or media are available`() {
        val pages = buildAtAGlancePages(
            todayEvents = emptyList(),
            currentTime = LocalTime.of(10, 0),
            nowPlayingTitle = null,
            nowPlayingArtist = null,
            nowPlayingIsPlaying = false,
            nowPlayingEnabled = true,
        )

        assertEquals(listOf(AtAGlancePage.Idle), pages)
    }
}
