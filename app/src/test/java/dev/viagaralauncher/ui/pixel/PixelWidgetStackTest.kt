// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelWidgetStackTest {

    @Test
    fun `upward and downward flicks advance by at most one page and clamp at boundaries`() {
        assertEquals(
            1,
            computeWidgetStackTargetPage(startPage = 0, pageCount = 3, currentOffset = 0.10f, velocityY = -800f),
        )
        assertEquals(
            2,
            computeWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = 0.08f, velocityY = -1200f),
        )
        assertEquals(
            2,
            computeWidgetStackTargetPage(startPage = 2, pageCount = 3, currentOffset = 0.0f, velocityY = -1200f),
        )
        assertEquals(
            0,
            computeWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = -0.10f, velocityY = 900f),
        )
        assertEquals(
            0,
            computeWidgetStackTargetPage(startPage = 0, pageCount = 3, currentOffset = 0.0f, velocityY = 900f),
        )
    }

    @Test
    fun `mid-drag reversal flick settles back on start page instead of jumping across two pages`() {
        // User dragged upward toward page 2 (offset > +0.15) then flicked downward to cancel
        assertEquals(
            1,
            computeWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = 0.35f, velocityY = 700f),
        )
        // User dragged downward toward page 0 (offset < -0.15) then flicked upward to cancel
        assertEquals(
            1,
            computeWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = -0.35f, velocityY = -700f),
        )
    }

    @Test
    fun `slow drag past 22 percent threshold advances while tiny drag snaps back`() {
        assertEquals(
            1,
            computeWidgetStackTargetPage(startPage = 0, pageCount = 3, currentOffset = 0.25f, velocityY = 0f),
        )
        assertEquals(
            0,
            computeWidgetStackTargetPage(startPage = 0, pageCount = 3, currentOffset = 0.15f, velocityY = 0f),
        )
        assertEquals(
            0,
            computeWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = -0.25f, velocityY = 0f),
        )
        assertEquals(
            1,
            computeWidgetStackTargetPage(startPage = 1, pageCount = 3, currentOffset = -0.10f, velocityY = 0f),
        )
    }

    @Test
    fun `external sync ignores delayed DataStore echoes from rapid consecutive swipes`() {
        // User rapidly swiped 0 -> 1 -> 2; pending queue holds [1, 2], pager is now on page 2.
        val (targetAfterFirstEcho, remainingAfterFirst) = resolveExternalStackSync(
            externalIndex = 1,
            currentPage = 2,
            pageCount = 3,
            pendingLocalUpdates = listOf(1, 2),
            widgetIdsChanged = false,
        )
        assertNull(targetAfterFirstEcho)
        assertEquals(listOf(2), remainingAfterFirst)

        val (targetAfterSecondEcho, remainingAfterSecond) = resolveExternalStackSync(
            externalIndex = 2,
            currentPage = 2,
            pageCount = 3,
            pendingLocalUpdates = remainingAfterFirst,
            widgetIdsChanged = false,
        )
        assertNull(targetAfterSecondEcho)
        assertTrue(remainingAfterSecond.isEmpty())
    }

    @Test
    fun `external sync animates when stack editor selects another page or widget list changes`() {
        val (editorTarget, pendingAfterEditor) = resolveExternalStackSync(
            externalIndex = 0,
            currentPage = 2,
            pageCount = 3,
            pendingLocalUpdates = emptyList(),
            widgetIdsChanged = false,
        )
        assertEquals(0, editorTarget)
        assertTrue(pendingAfterEditor.isEmpty())

        val (addedWidgetTarget, pendingAfterAdd) = resolveExternalStackSync(
            externalIndex = 3,
            currentPage = 1,
            pageCount = 4,
            pendingLocalUpdates = listOf(1),
            widgetIdsChanged = true,
        )
        assertEquals(3, addedWidgetTarget)
        assertTrue(pendingAfterAdd.isEmpty())
    }
}
