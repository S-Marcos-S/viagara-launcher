// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.Calendar

class DailyQuoteManagerTest {

    @Test
    fun `currentDayKey changes across consecutive days`() {
        val dayOne = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 23, 59, 59)
            set(Calendar.MILLISECOND, 0)
        }
        val dayTwo = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 11, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        assertNotEquals(
            DailyQuoteManager.currentDayKey(dayOne),
            DailyQuoteManager.currentDayKey(dayTwo),
        )
    }

    @Test
    fun `currentDayKey remains identical within the same calendar day`() {
        val morning = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 8, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val night = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 22, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }

        assertEquals(
            DailyQuoteManager.currentDayKey(morning),
            DailyQuoteManager.currentDayKey(night),
        )
    }

    @Test
    fun `getQuoteForToday changes across days of the week and across weeks`() {
        val thursday = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 12, 0, 0)
        }
        val friday = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 11, 12, 0, 0)
        }
        val nextThursday = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 17, 12, 0, 0)
        }

        assertNotEquals(
            DailyQuoteManager.getQuoteForToday(thursday),
            DailyQuoteManager.getQuoteForToday(friday),
        )
        assertNotEquals(
            DailyQuoteManager.getQuoteForToday(thursday),
            DailyQuoteManager.getQuoteForToday(nextThursday),
        )
    }

    @Test
    fun `getQuoteForDate matches getQuoteForToday for the same date`() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 9, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }

        assertEquals(
            DailyQuoteManager.getQuoteForToday(calendar),
            DailyQuoteManager.getQuoteForDate(calendar.time),
        )
        assertEquals(
            DailyQuoteManager.currentDayKey(calendar),
            DailyQuoteManager.currentDayKey(calendar.time),
        )
    }
}
